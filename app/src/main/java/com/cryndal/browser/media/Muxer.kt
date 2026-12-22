/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.app.Activity
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.Trace
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object Muxer {
    private const val CHUNK = 4L * 1024L * 1024L

    fun start(
        activity: Activity?,
        context: Context,
        id: String?,
        rows: List<TubeStream>,
        from: Int,
        name: String
    ) {
        val appCtx = context.applicationContext
        Lang.init(appCtx, PrefsStore.prefs(appCtx))
        if (from !in rows.indices) return

        val task = Downloader.Task(name, "video/mp4")
        task.total = sizeOf(rows[from].sizeText)
        Downloader.addTask(task)
        DownloadService.start(appCtx)
        Notify.start(appCtx, task)
        toast(appCtx, Lang.t("ডাউনলোড শুরু হয়েছে: ") + name)

        Thread {
            run(activity, appCtx, id, rows, from, name, task)
        }.start()
    }

    private fun run(
        activity: Activity?,
        ctx: Context,
        id: String?,
        rows: List<TubeStream>,
        from: Int,
        name: String,
        task: Downloader.Task
    ) {
        Pot.warm(activity, id)
        Tube.scanClients(id)
        val notes = StringBuilder()
        var lastFail: String? = null
        for (i in from until rows.size) {
            if (task.stop) break
            val row = rows[i]
            task.total = sizeOf(row.sizeText)
            task.done = 0L
            task.speed = 0L
            Downloader.publishSnapshots()
            try {
                Trace.w("dl", "quality ${row.quality} start, size text ${row.sizeText}")
                val saved = save(activity, ctx, id, row, name, task)
                Downloader.removeTask(task)
                Notify.done(ctx, task, saved, task.mime)
                Downloader.emitCompleted(task.name, saved, task.mime, false)
                return
            } catch (e: Exception) {
                if (task.stop) break
                lastFail = reason(e)
                Trace.w("dl", "quality ${row.quality} failed: $lastFail")
                if (notes.isNotEmpty()) notes.append(", ")
                notes.append("${row.quality}: $lastFail")
                task.phase = "${row.quality} · ${Lang.t("হল না")} · $lastFail"
                Notify.tick(ctx, task)
                Downloader.publishSnapshots()
            }
        }
        Downloader.removeTask(task)
        if (task.stop) {
            Notify.cancel(ctx)
            toast(ctx, Lang.t("ডাউনলোড বাতিল হয়েছে"))
            return
        }
        Notify.fail(ctx, name, lastFail ?: "")
        toast(ctx, Lang.t("ডাউনলোড হয়নি") + if (notes.isEmpty()) "" else " ($notes)")
    }

    private fun save(
        activity: Activity?,
        ctx: Context,
        id: String?,
        row: TubeStream,
        name: String,
        task: Downloader.Task
    ): Uri? {
        var vf: File? = null
        var af: File? = null
        var mf: File? = null
        try {
            vf = File.createTempFile("hyper-v", ".mp4", ctx.cacheDir)
            task.phase = Lang.t("ভিডিও নামছে")
            Downloader.publishSnapshots()
            val good = Tube.goodLink(id, Tube.itagOf(row.url))
            fetch(
                id, true, good?.first ?: row.url,
                good?.second ?: uaFor(row.url), vf, task, activity, ctx
            )

            if (row.audioUrl.isNotEmpty()) {
                af = File.createTempFile("hyper-a", ".m4a", ctx.cacheDir)
                task.phase = Lang.t("আওয়াজ নামছে")
                Downloader.publishSnapshots()
                val goodAudio = Tube.goodLink(id, Tube.itagOf(row.audioUrl))
                fetch(
                    id, false, goodAudio?.first ?: row.audioUrl,
                    goodAudio?.second ?: uaFor(row.audioUrl), af, task, activity, ctx
                )
            }
            if (task.stop) throw Exception("stop")

            mf = File.createTempFile("hyper-m", ".mp4", ctx.cacheDir)
            if (af != null) {
                task.phase = Lang.t("ছবি আর আওয়াজ জোড়া লাগছে")
                Notify.tick(ctx, task)
                Downloader.publishSnapshots()
                join(vf, af, mf)
            } else {
                mf.delete()
                mf = vf
                vf = null
            }

            val out = Downloader.publishFile(ctx, mf, name, "video/mp4")
            PrefsStore.addDownloadRecord(ctx, name, out?.toString().orEmpty(), "video/mp4", mf.length())
            task.done = mf.length()
            Downloader.publishSnapshots()
            return out
        } finally {
            try { vf?.delete() } catch (_: Exception) {}
            try { af?.delete() } catch (_: Exception) {}
            try { mf?.delete() } catch (_: Exception) {}
        }
    }

    private fun fetch(
        id: String?,
        video: Boolean,
        startUrl: String,
        startUa: String,
        out: File,
        task: Downloader.Task,
        activity: Activity?,
        ctx: Context
    ) {
        val base = task.done
        val probe = probeSize(startUrl, startUa)
        val total = probe.first
        val rangeSupported = probe.second

        if (total <= 0 || !rangeSupported) {
            fetchSequential(startUrl, startUa, out, total, base, video, task, ctx)
            return
        }

        val done = AtomicLong()
        val urlRef = AtomicReference(startUrl)
        val uaRef = AtomicReference(startUa)
        val pageTried = AtomicBoolean(false)
        val fatal = AtomicReference<Exception?>(null)
        val linkLock = Any()
        val attempt = AtomicLong()

        val workers = 4
        val latch = CountDownLatch(workers)
        val part = (total + workers - 1) / workers

        for (w in 0 until workers) {
            val from = w * part
            val to = minOf(total - 1, from + part - 1)
            if (from > to) {
                latch.countDown()
                continue
            }
            Thread {
                try {
                    work(
                        out, from, to, id, video, urlRef, uaRef, pageTried,
                        fatal, linkLock, attempt, done, task, activity, ctx
                    )
                } catch (e: Exception) {
                    fatal.compareAndSet(null, e)
                } finally {
                    latch.countDown()
                }
            }.start()
        }

        var lastDone = 0L
        var lastTime = System.currentTimeMillis()
        while (true) {
            val finished = latch.await(400, TimeUnit.MILLISECONDS)
            val now = System.currentTimeMillis()
            val d = done.get()
            task.done = base + d
            if (task.paused) {
                task.speed = 0L
                task.phase = Lang.t("বিরতি দেওয়া হয়েছে")
                Notify.tick(ctx, task)
                Downloader.publishSnapshots()
            } else if (now - lastTime >= 600) {
                task.speed = (d - lastDone) * 1000L / (now - lastTime).coerceAtLeast(1)
                lastDone = d
                lastTime = now
                val head = if (video) Lang.t("ভিডিও নামছে") else Lang.t("আওয়াজ নামছে")
                task.phase = "$head ${d * 100L / total.coerceAtLeast(1)}%"
                Notify.tick(ctx, task)
                Downloader.publishSnapshots()
            }
            if (task.stop || finished || fatal.get() != null) break
        }
        task.done = base + done.get()

        if (task.stop) throw Exception("stop")
        fatal.get()?.let { throw it }
        if (done.get() < total) throw Exception("stopped ${done.get()}/$total")
    }

    private fun fetchSequential(
        url: String,
        ua: String,
        out: File,
        knownTotal: Long,
        base: Long,
        video: Boolean,
        task: Downloader.Task,
        ctx: Context
    ) {
        var cn: HttpURLConnection? = null
        try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 20000
                readTimeout = 45000
                setRequestProperty("User-Agent", ua)
                if ("c=MWEB" in url || "c=WEB" in url) {
                    setRequestProperty("Referer", "https://www.youtube.com/")
                }
            }
            val code = cn.responseCode
            if (code !in 200..299) throw Exception("HTTP $code")
            val cl = cn.contentLengthLongCompat()
            val total = if (cl > 0) cl else knownTotal
            if (total > 0 && task.total <= 0) task.total = base + total
            var downloaded = 0L
            var lastDone = 0L
            var lastTime = System.currentTimeMillis()
            FileOutputStream(out).use { fos ->
                cn.inputStream.use { input ->
                    val buf = ByteArray(65536)
                    while (!task.stop) {
                        while (task.paused && !task.stop) {
                            task.speed = 0L
                            sleep(250)
                        }
                        if (task.stop) break
                        val n = input.read(buf)
                        if (n <= 0) break
                        fos.write(buf, 0, n)
                        downloaded += n
                        task.done = base + downloaded
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= 600) {
                            task.speed = (downloaded - lastDone) * 1000L / (now - lastTime).coerceAtLeast(1)
                            lastDone = downloaded
                            lastTime = now
                            val head = if (video) Lang.t("ভিডিও নামছে") else Lang.t("আওয়াজ নামছে")
                            task.phase = if (total > 0) "$head ${downloaded * 100L / total}%" else head
                            Notify.tick(ctx, task)
                            Downloader.publishSnapshots()
                        }
                    }
                }
            }
            if (task.stop) throw Exception("stop")
            if (downloaded <= 0L) throw Exception("empty stream")
        } finally {
            cn?.disconnect()
        }
    }

    private fun HttpURLConnection.contentLengthLongCompat(): Long {
        return getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: -1L
    }

    private fun work(
        out: File,
        from: Long,
        to: Long,
        id: String?,
        video: Boolean,
        urlRef: AtomicReference<String>,
        uaRef: AtomicReference<String>,
        pageTried: AtomicBoolean,
        fatal: AtomicReference<Exception?>,
        linkLock: Any,
        attempt: AtomicLong,
        done: AtomicLong,
        task: Downloader.Task,
        activity: Activity?,
        ctx: Context
    ) {
        RandomAccessFile(out, "rw").use { raf ->
            var pos = from
            var stalls = 0
            var refusals = 0
            var noProgress = 0
            while (pos <= to) {
                while (task.paused && !task.stop) {
                    sleep(250)
                }
                if (task.stop) throw Exception("stop")
                if (fatal.get() != null) return
                val end = minOf(to, pos + CHUNK - 1)
                val url = urlRef.get()
                val ua = uaRef.get()
                var cn: HttpURLConnection? = null
                var got = 0L
                var failure: String? = null
                try {
                    cn = (URL(url).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 20000
                        readTimeout = 45000
                        setRequestProperty("User-Agent", ua)
                        if ("c=MWEB" in url || "c=WEB" in url) {
                            setRequestProperty("Referer", "https://www.youtube.com/")
                        }
                        setRequestProperty("Range", "bytes=$pos-$end")
                    }
                    val code = cn.responseCode
                    if (code == 401 || code == 403 || code == 410 || code >= 500) {
                        failure = "HTTP $code"
                    } else if (code !in 200..399) {
                        throw Exception("HTTP $code")
                    } else {
                        cn.inputStream.use { input ->
                            val buf = ByteArray(65536)
                            while (!task.stop && !task.paused) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                raf.seek(pos + got)
                                raf.write(buf, 0, n)
                                got += n
                                done.addAndGet(n.toLong())
                            }
                        }
                    }
                } catch (_: IOException) {
                    failure = Lang.t("নেট থেমে গেছে")
                } finally {
                    cn?.disconnect()
                }
                if (task.stop) throw Exception("stop")

                if (got > 0) {
                    pos += got
                    stalls = 0
                    refusals = 0
                    noProgress = 0
                    if (failure == null) continue
                }
                if (task.paused) continue
                if (failure != null && failure.startsWith("HTTP")) {
                    noProgress++
                    if (noProgress >= 10 || refusals >= 6) throw Exception(failure)
                    refusals++
                    switchLink(id, video, urlRef, uaRef, pageTried, linkLock, attempt, activity, ctx, task)
                    sleep(1200L * refusals)
                } else {
                    noProgress++
                    if (noProgress >= 14 || stalls >= 12) {
                        throw Exception(failure ?: Lang.t("নেট থেমে গেছে"))
                    }
                    stalls++
                    if (stalls == 3) {
                        switchLink(id, video, urlRef, uaRef, pageTried, linkLock, attempt, activity, ctx, task)
                    }
                    sleep(1500)
                }
            }
        }
    }

    private fun switchLink(
        id: String?,
        video: Boolean,
        urlRef: AtomicReference<String>,
        uaRef: AtomicReference<String>,
        pageTried: AtomicBoolean,
        lock: Any,
        attempt: AtomicLong,
        activity: Activity?,
        ctx: Context,
        task: Downloader.Task
    ) {
        synchronized(lock) {
            val cur = urlRef.get()
            val itag = Tube.itagOf(cur)
            val good = Tube.goodLink(id, itag)
            if (good != null && good.first != cur) {
                urlRef.set(good.first)
                uaRef.set(good.second)
                return
            }
            if (itag > 0 && !pageTried.getAndSet(true)) {
                task.phase = Lang.t("টোকেন আনা হচ্ছে")
                Notify.tick(ctx, task)
                Downloader.publishSnapshots()
                val alt = Pot.waitLink(activity, id, itag, 30000)
                if (alt != null) {
                    urlRef.set(alt)
                    uaRef.set(Pot.ua())
                    return
                }
            }
            val next = linkFor(id, itag, video, attempt.getAndIncrement().toInt())
            if (!next.isNullOrEmpty()) {
                urlRef.set(next)
                uaRef.set(uaFor(next))
            }
        }
    }

    private fun linkFor(id: String?, itag: Int, video: Boolean, attempt: Int): String? {
        if (id == null || id.length != 11 || itag <= 0) return null
        try {
            for (r in Tube.resolveClient(id, kotlin.math.abs(attempt) % 4)) {
                val u = if (video) r.url else r.audioUrl
                if (u.isNotEmpty() && Tube.itagOf(u) == itag) return u
            }
            for (r in Tube.resolve(id)) {
                val u = if (video) r.url else r.audioUrl
                if (u.isNotEmpty() && Tube.itagOf(u) == itag) return u
            }
        } catch (_: Exception) {}
        return null
    }

    private fun probeSize(url: String, ua: String): Pair<Long, Boolean> {
        for (i in 0 until 3) {
            var cn: HttpURLConnection? = null
            try {
                cn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("User-Agent", ua)
                    if ("c=MWEB" in url || "c=WEB" in url) {
                        setRequestProperty("Referer", "https://www.youtube.com/")
                    }
                    setRequestProperty("Range", "bytes=0-0")
                }
                val code = cn.responseCode
                if (code == 401 || code == 403 || code == 410) return 0L to false
                val cr = cn.getHeaderField("Content-Range")
                var n = totalOf(cr)
                val rangeOk = code == 206 || cr != null
                if (n <= 0 && code == 200) {
                    n = cn.getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: 0L
                }
                return n to rangeOk
            } catch (_: Exception) {
                sleep(1000L * (i + 1))
            } finally {
                cn?.disconnect()
            }
        }
        return 0L to false
    }

    private fun sleep(ms: Long) {
        try { Thread.sleep(ms) } catch (_: Exception) {}
    }

    private fun reason(e: Exception?): String {
        val m = e?.message
        return if (m.isNullOrEmpty()) Lang.t("কারণ পাওয়া যায়নি") else m
    }

    private fun uaFor(url: String?): String = Tube.uaForUrl(url)

    private fun totalOf(contentRange: String?): Long {
        if (contentRange == null) return 0
        val slash = contentRange.indexOf('/')
        if (slash < 0) return 0
        return contentRange.substring(slash + 1).trim().toLongOrNull() ?: 0L
    }

    fun sizeOf(text: String?): Long {
        if (text == null) return 0
        return try {
            var s = text.trim().uppercase(Locale.US)
            var mul = 1.0
            when {
                s.endsWith("KB") -> { mul = 1024.0; s = s.dropLast(2) }
                s.endsWith("MB") -> { mul = 1048576.0; s = s.dropLast(2) }
                s.endsWith("GB") -> { mul = 1073741824.0; s = s.dropLast(2) }
                s.endsWith("B") -> s = s.dropLast(1)
            }
            (s.trim().toDouble() * mul).toLong()
        } catch (_: Exception) {
            0L
        }
    }

    private fun join(video: File, audio: File, out: File) {
        val ve = MediaExtractor()
        val ae = MediaExtractor()
        var mux: MediaMuxer? = null
        try {
            ve.setDataSource(video.absolutePath)
            ae.setDataSource(audio.absolutePath)
            val vTrack = track(ve, "video/")
            val aTrack = track(ae, "audio/")
            if (vTrack < 0) throw Exception("video track")
            mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vOut = mux.addTrack(ve.getTrackFormat(vTrack))
            val aOut = if (aTrack >= 0) mux.addTrack(ae.getTrackFormat(aTrack)) else -1
            mux.start()
            copy(ve, vTrack, mux, vOut)
            if (aOut >= 0) copy(ae, aTrack, mux, aOut)
            mux.stop()
        } finally {
            try { mux?.release() } catch (_: Exception) {}
            try { ve.release() } catch (_: Exception) {}
            try { ae.release() } catch (_: Exception) {}
        }
    }

    private fun track(ex: MediaExtractor, prefix: String): Int {
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun copy(ex: MediaExtractor, track: Int, mux: MediaMuxer, outTrack: Int) {
        ex.selectTrack(track)
        val buf = ByteBuffer.allocateDirect(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val size = ex.readSampleData(buf, 0)
            if (size < 0) break
            info.offset = 0
            info.size = size
            info.presentationTimeUs = ex.sampleTime
            info.flags = ex.sampleFlags
            mux.writeSampleData(outTrack, buf, info)
            ex.advance()
        }
    }

    private fun toast(ctx: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            try { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
        }
    }
}

/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.widget.Toast
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale
import java.util.UUID

data class ActiveDownloadSnapshot(
    val id: String,
    val name: String,
    val mime: String,
    val url: String,
    val total: Long,
    val done: Long,
    val speed: Long,
    val phase: String,
    val percent: Int,
    val isPaused: Boolean,
    val etaText: String
)

data class DownloadCompletedEvent(
    val name: String,
    val uri: Uri?,
    val mime: String,
    val selfUpdate: Boolean
)

object Downloader {
    class Task(
        val name: String,
        mime: String?,
        val url: String = "",
        val id: String = UUID.randomUUID().toString()
    ) {
        val mime: String = mime ?: ""
        @Volatile var total: Long = 0L
        @Volatile var done: Long = 0L
        @Volatile var speed: Long = 0L
        @Volatile var notified: Int = -1
        @Volatile var notifiedPhase: String = ""
        @Volatile var notifiedPaused: Boolean = false
        @Volatile var selfUpdate: Boolean = false
        @Volatile var stop: Boolean = false
        @Volatile var paused: Boolean = false
        @Volatile var phase: String = Lang.t("সংযোগ হচ্ছে…")

        fun percent(): Int = if (total <= 0) 0 else ((done * 100L) / total).toInt().coerceIn(0, 100)

        fun etaText(): String {
            if (paused || total <= 0L || speed <= 0L || done >= total) return ""
            val secs = ((total - done) / speed).coerceAtLeast(1L)
            return when {
                secs < 60L -> "${secs}s ${Lang.t("বাকি ")}"
                secs < 3600L -> "${secs / 60L}m ${secs % 60L}s"
                else -> "${secs / 3600L}h ${(secs % 3600L) / 60L}m"
            }.trim()
        }

        fun snapshot() = ActiveDownloadSnapshot(
            id = id,
            name = name,
            mime = mime,
            url = url,
            total = total,
            done = done,
            speed = speed,
            phase = phase,
            percent = percent(),
            isPaused = paused,
            etaText = etaText()
        )
    }

    private val activeList = Collections.synchronizedList(mutableListOf<Task>())
    private val _activeFlow = MutableStateFlow<List<ActiveDownloadSnapshot>>(emptyList())
    val activeFlow: StateFlow<List<ActiveDownloadSnapshot>> = _activeFlow.asStateFlow()

    private val _completedEvents = MutableSharedFlow<DownloadCompletedEvent>(extraBufferCapacity = 8)
    val completedEvents: SharedFlow<DownloadCompletedEvent> = _completedEvents.asSharedFlow()

    fun activeCount(): Int = activeList.size

    fun primaryTask(): Task? = synchronized(activeList) { activeList.firstOrNull() }

    fun publishSnapshots() {
        synchronized(activeList) {
            _activeFlow.value = activeList.map { it.snapshot() }
        }
    }

    fun pause(context: Context, id: String) {
        var target: Task? = null
        synchronized(activeList) {
            target = activeList.firstOrNull { it.id == id }
            target?.let {
                it.paused = true
                it.speed = 0L
                it.phase = Lang.t("বিরতি দেওয়া হয়েছে")
            }
        }
        publishSnapshots()
        target?.let { Notify.tick(context.applicationContext, it) }
    }

    fun resume(context: Context, id: String) {
        var target: Task? = null
        synchronized(activeList) {
            target = activeList.firstOrNull { it.id == id }
            target?.let {
                it.paused = false
                it.phase = Lang.t("সংযোগ হচ্ছে…")
            }
        }
        publishSnapshots()
        target?.let { Notify.tick(context.applicationContext, it) }
    }

    fun togglePause(context: Context, id: String) {
        val pausedNow = synchronized(activeList) {
            activeList.firstOrNull { it.id == id }?.paused
        } ?: return
        if (pausedNow) resume(context, id) else pause(context, id)
    }

    fun cancel(id: String) {
        synchronized(activeList) {
            activeList.firstOrNull { it.id == id }?.let {
                it.stop = true
                it.paused = false
            }
        }
        publishSnapshots()
    }

    fun cancel(context: Context, id: String) {
        cancel(id)
        val primary = primaryTask()
        if (primary != null) {
            Notify.postProgress(context.applicationContext, primary)
        } else {
            Notify.cancel(context.applicationContext)
        }
    }

    fun addTask(task: Task) {
        activeList.add(task)
        publishSnapshots()
    }

    fun removeTask(task: Task) {
        activeList.remove(task)
        publishSnapshots()
    }

    fun emitCompleted(name: String, uri: Uri?, mime: String, selfUpdate: Boolean) {
        _completedEvents.tryEmit(DownloadCompletedEvent(name, uri, mime, selfUpdate))
    }

    fun sizeText(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
    }

    @Suppress("DEPRECATION")
    fun publishFile(context: Context, src: File, name: String, mime: String?): Uri? {
        var publicUri: Uri? = null
        var file: File? = null
        val safeMime = if (mime.isNullOrEmpty()) "application/octet-stream" else mime
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put("_display_name", name)
                put("mime_type", safeMime)
                put("relative_path", Environment.DIRECTORY_DOWNLOADS)
                put("is_pending", 1)
            }
            publicUri = context.contentResolver.insert(Uri.parse("content://media/external/downloads"), cv)
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            var candidate = File(dir, name)
            var n = 1
            while (candidate.exists()) {
                candidate = File(dir, numbered(name, n++))
            }
            file = candidate
        }
        val out: OutputStream? = if (publicUri != null) {
            context.contentResolver.openOutputStream(publicUri)
        } else {
            FileOutputStream(file)
        }
        FileInputStream(src).use { input ->
            out?.use { o ->
                val buf = ByteArray(65536)
                var read: Int
                while (input.read(buf).also { read = it } > 0) o.write(buf, 0, read)
            }
        }
        if (publicUri != null) {
            val done = ContentValues().apply { put("is_pending", 0) }
            context.contentResolver.update(publicUri, done, null, null)
            return publicUri
        }
        return file?.let { Uri.fromFile(it) }
    }

    fun saveDataUrl(
        context: Context,
        dataUrl: String,
        suggestedName: String?,
        fallbackMime: String?
    ) {
        val appCtx = context.applicationContext
        Lang.init(appCtx, PrefsStore.prefs(appCtx))
        Thread {
            try {
                val comma = dataUrl.indexOf(',')
                if (comma < 0) return@Thread
                val header = dataUrl.substring(5, comma)
                val payload = dataUrl.substring(comma + 1)
                val isBase64 = ";base64" in header.lowercase(Locale.US)
                val parsedMime = header.substringBefore(';').trim().ifEmpty {
                    fallbackMime.orEmpty().ifEmpty { "application/octet-stream" }
                }
                val bytes = if (isBase64) {
                    android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
                } else {
                    URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
                }
                val name = suggestedName?.takeIf { it.isNotBlank() }
                    ?: fileName("download", null, parsedMime)
                val temp = File(appCtx.cacheDir, "dl_blob_${System.currentTimeMillis()}.tmp")
                FileOutputStream(temp).use { it.write(bytes) }
                val uri = publishFile(appCtx, temp, name, parsedMime)
                temp.delete()
                PrefsStore.addDownloadRecord(
                    context = appCtx,
                    name = name,
                    uri = uri?.toString().orEmpty(),
                    mime = parsedMime,
                    size = bytes.size.toLong(),
                    sourceUrl = ""
                )
                emitCompleted(name, uri, parsedMime, false)
                toast(appCtx, Lang.t("ডাউনলোড সম্পন্ন") + ": " + name)
            } catch (_: Exception) {
                toast(appCtx, Lang.t("নেটওয়ার্ক সমস্যা, ফাইলটা নামানো যায়নি"))
            }
        }.start()
    }

    fun start(
        context: Context,
        url: String,
        ua: String?,
        contentDisposition: String?,
        mime: String?,
        len: Long,
        referer: String? = null
    ) {
        val appCtx = context.applicationContext
        Lang.init(appCtx, PrefsStore.prefs(appCtx))
        val task = Task(fileName(url, contentDisposition, mime), mime, url)
        task.total = if (len > 0) len else 0L
        task.selfUpdate = isAppUpdate(url, task.name)
        addTask(task)
        DownloadService.start(appCtx)
        Notify.start(appCtx, task)
        toast(appCtx, Lang.t("ডাউনলোড শুরু হয়েছে: ") + task.name)

        Thread {
            runDownload(appCtx, url, ua, task, referer)
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun runDownload(
        ctx: Context,
        url: String,
        ua: String?,
        task: Task,
        referer: String?
    ) {
        var publicUri: Uri? = null
        var file: File? = null
        var fail: String? = null

        try {
            while (!task.stop) {
                while (task.paused && !task.stop) {
                    try { Thread.sleep(250) } catch (_: Exception) {}
                }
                if (task.stop) break

                val resumeFrom = task.done
                var cn: HttpURLConnection? = null
                var pausedMidStream = false
                try {
                    cn = (URL(url).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 20000
                        readTimeout = 30000
                        setRequestProperty(
                            "User-Agent",
                            if (ua.isNullOrEmpty()) "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/122 Mobile Safari/537.36" else ua
                        )
                        val cookie = try { CookieManager.getInstance().getCookie(url) } catch (_: Exception) { null }
                        if (!cookie.isNullOrEmpty()) setRequestProperty("Cookie", cookie)
                        if (!referer.isNullOrEmpty()) setRequestProperty("Referer", referer)
                        setRequestProperty("Accept", "*/*")
                        if (resumeFrom > 0L) {
                            setRequestProperty("Range", "bytes=$resumeFrom-")
                        }
                    }

                    val code = cn.responseCode
                    if (code !in 200..399) {
                        fail = "${Lang.t("সার্ভার ফাইলটা দিচ্ছে না (")}$code)"
                        break
                    }

                    val appendMode = resumeFrom > 0L && code == 206
                    if (resumeFrom > 0L && code == 200) {
                        // Server rejected Range; restart cleanly into existing target
                        task.done = 0L
                    }

                    cn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()?.let { parsed ->
                        if (parsed > 0) {
                            task.total = if (appendMode) resumeFrom + parsed else parsed
                        }
                    }

                    if (publicUri == null && file == null) {
                        if (Build.VERSION.SDK_INT >= 29) {
                            val cv = ContentValues().apply {
                                put("_display_name", task.name)
                                put("mime_type", task.mime.ifEmpty { "application/octet-stream" })
                                put("relative_path", Environment.DIRECTORY_DOWNLOADS)
                                put("is_pending", 1)
                            }
                            publicUri = ctx.contentResolver.insert(Uri.parse("content://media/external/downloads"), cv)
                            if (publicUri == null) {
                                fail = Lang.t("ফোনে ফাইল রাখার জায়গা পাওয়া যায়নি")
                                break
                            }
                        } else {
                            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                            if (!dir.exists()) dir.mkdirs()
                            var candidate = File(dir, task.name)
                            var n = 1
                            while (candidate.exists()) candidate = File(dir, numbered(task.name, n++))
                            file = candidate
                        }
                    }

                    val out: OutputStream? = if (publicUri != null) {
                        val mode = if (appendMode) "wa" else "w"
                        ctx.contentResolver.openOutputStream(publicUri!!, mode)
                    } else {
                        FileOutputStream(file, appendMode)
                    }
                    if (out == null) {
                        fail = Lang.t("ফাইল লেখা যাচ্ছে না")
                        break
                    }

                    out.use { o ->
                        cn.inputStream.use { input ->
                            val buf = ByteArray(32768)
                            var lastTime = System.currentTimeMillis()
                            var lastBytes = task.done
                            task.phase = Lang.t("চলছে")
                            Notify.tick(ctx, task)
                            publishSnapshots()
                            while (!task.stop && !task.paused) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                o.write(buf, 0, n)
                                task.done += n
                                val now = System.currentTimeMillis()
                                if (now - lastTime >= 350) {
                                    task.speed = (task.done - lastBytes) * 1000L / (now - lastTime).coerceAtLeast(1)
                                    lastBytes = task.done
                                    lastTime = now
                                    Notify.tick(ctx, task)
                                    publishSnapshots()
                                }
                            }
                            o.flush()
                            if (task.paused && !task.stop) {
                                pausedMidStream = true
                            }
                        }
                    }
                    if (!pausedMidStream) {
                        break
                    }
                } finally {
                    try { cn?.disconnect() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {
            if (!task.stop) {
                fail = Lang.t("নেটওয়ার্ক সমস্যা, ফাইলটা নামানো যায়নি")
            }
        }

        if (task.stop) {
            removeTask(task)
            deleteTarget(ctx, publicUri, file)
            Notify.cancel(ctx)
            toast(ctx, Lang.t("ডাউনলোড বাতিল হয়েছে"))
            return
        }

        if (fail != null) {
            removeTask(task)
            deleteTarget(ctx, publicUri, file)
            Notify.fail(ctx, task.name, fail)
            toast(ctx, fail)
            return
        }

        if (publicUri != null) {
            try {
                val cv = ContentValues().apply { put("is_pending", 0) }
                ctx.contentResolver.update(publicUri!!, cv, null, null)
            } catch (_: Exception) {}
        }

        val record = publicUri ?: file?.let { Uri.fromFile(it) }
        PrefsStore.addDownloadRecord(
            context = ctx,
            name = task.name,
            uri = record?.toString().orEmpty(),
            mime = task.mime,
            size = task.done,
            sourceUrl = task.url
        )
        removeTask(task)
        Notify.done(ctx, task, record, task.mime)
        emitCompleted(task.name, record, task.mime, task.selfUpdate)
    }

    private fun isAppUpdate(url: String?, name: String?): Boolean {
        val u = url?.lowercase(Locale.US).orEmpty()
        val n = name?.lowercase(Locale.US).orEmpty()
        val ourRepo = "/hyper-/" in u && u.endsWith(".apk")
        val ourFile = (n.startsWith("hyperbrowser-") || n.startsWith("hyper-") || n.startsWith("skyblebrowser-")) && n.endsWith(".apk")
        return ourRepo || ourFile
    }

    private fun toast(ctx: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            try { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
        }
    }

    private fun deleteTarget(ctx: Context, uri: Uri?, file: File?) {
        try { if (uri != null) ctx.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
        try { file?.delete() } catch (_: Exception) {}
    }

    private fun numbered(name: String, n: Int): String {
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) "$name ($n)" else "${name.substring(0, dot)} ($n)${name.substring(dot)}"
    }

    fun fileName(url: String?, cd: String?, mime: String?): String {
        var name: String? = null
        try {
            if (cd != null) {
                val i = cd.lowercase(Locale.US).indexOf("filename=")
                if (i >= 0) {
                    name = cd.substring(i + 9).trim()
                    if (name.startsWith("\"")) {
                        name = name.substring(1)
                        val q = name.indexOf('"')
                        if (q > 0) name = name.substring(0, q)
                    } else {
                        val sc = name.indexOf(';')
                        if (sc > 0) name = name.substring(0, sc).trim()
                    }
                    try { name = URLDecoder.decode(name, "UTF-8") } catch (_: Exception) {}
                }
            }
            if (name.isNullOrEmpty() && url != null) {
                name = Uri.parse(url).lastPathSegment
            }
        } catch (_: Exception) {}
        var out = if (name.isNullOrEmpty()) "download" else name
        out = out.replace("/", "_").replace("\\", "_").replace("..", "_")
        if (out.length > 90) {
            val dot = out.lastIndexOf('.')
            val ext = if (dot > 0) out.substring(dot) else ""
            out = out.substring(0, 80) + ext
        }
        if ('.' !in out) {
            val m = mime?.lowercase(Locale.US).orEmpty()
            out += when {
                "pdf" in m -> ".pdf"
                "png" in m -> ".png"
                "webp" in m -> ".webp"
                "gif" in m -> ".gif"
                "avif" in m -> ".avif"
                m.startsWith("image/") -> ".jpg"
                m.startsWith("audio/") && "mp4" in m -> ".m4a"
                "aac" in m -> ".aac"
                "ogg" in m -> ".ogg"
                "wav" in m -> ".wav"
                "flac" in m -> ".flac"
                m.startsWith("audio/") -> ".mp3"
                m.startsWith("video/") && "webm" in m -> ".webm"
                m.startsWith("video/") -> ".mp4"
                "zip" in m -> ".zip"
                "android.package-archive" in m -> ".apk"
                else -> ""
            }
        }
        return out
    }
}

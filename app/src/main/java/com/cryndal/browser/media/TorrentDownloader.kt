package com.cryndal.browser.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.PrefsStore
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.alerts.AddTorrentAlert
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import java.io.File
import java.net.URLDecoder

/**
 * Baixador de torrent do Hyper, no estilo UC/ADM: reconhece link
 * magnetico, baixa pelo motor libtorrent e mostra o progresso na mesma
 * lista de Downloads. Ao terminar, para de enviar (sem seed) e publica
 * os arquivos na pasta de downloads escolhida.
 */
object TorrentDownloader {

    @Volatile
    private var session: SessionManager? = null
    private val handles = mutableMapOf<String, TorrentHandle>()

    fun isMagnet(url: String): Boolean =
        url.trim().startsWith("magnet:?", ignoreCase = true)

    private fun magnetName(magnet: String): String {
        return try {
            val dn = Uri.parse(magnet).getQueryParameter("dn")
            val decoded = dn?.let { URLDecoder.decode(it, "UTF-8") }?.trim()
            if (!decoded.isNullOrEmpty()) decoded else "Torrent"
        } catch (_: Exception) {
            "Torrent"
        }
    }

    @Synchronized
    private fun ensureSession(): SessionManager {
        session?.let { return it }
        val created = SessionManager()
        created.start()
        session = created
        return created
    }

    fun start(context: Context, magnet: String) {
        val appCtx = context.applicationContext
        val link = magnet.trim()
        if (!isMagnet(link)) {
            toast(appCtx, "Link magnético inválido.")
            return
        }
        val folder = DownloadFolder.current(appCtx)
        if (!DownloadFolder.hasChosen(folder)) {
            toast(appCtx, "Escolha uma pasta de destino para baixar.")
            return
        }
        val task = Downloader.Task(magnetName(link), "", link)
        task.folder = DownloadFolder.normalize(folder)
        task.phase = "Procurando fontes do torrent…"
        Downloader.addTask(task)
        DownloadService.start(appCtx)
        Notify.start(appCtx, task)
        toast(appCtx, "Torrent adicionado: " + task.name)

        Thread {
            runTorrent(appCtx, link, task)
        }.apply {
            name = "hyper-torrent"
            isDaemon = true
            setUncaughtExceptionHandler { _, error ->
                CrashLog.record(appCtx, "torrent-thread", error)
                Downloader.removeTask(task)
                Notify.fail(appCtx, task.name, "Não foi possível baixar o torrent.")
            }
            start()
        }
    }

    private fun runTorrent(ctx: Context, magnet: String, task: Downloader.Task) {
        val saveDir = File(ctx.getExternalFilesDir(null), "torrents/" + task.id)
        try {
            saveDir.mkdirs()
            val sm = ensureSession()
            var handle: TorrentHandle? = null
            val listener = object : AlertListener {
                override fun types(): IntArray? = null
                override fun alert(alert: Alert<*>) {
                    if (alert.type() == AlertType.ADD_TORRENT) {
                        val h = (alert as AddTorrentAlert).handle()
                        try {
                            if (handle == null) {
                                handle = h
                                synchronized(handles) { handles[task.id] = h }
                                h.resume()
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            sm.addListener(listener)
            try {
                // Magnet nao traz os dados do torrent: primeiro busca os
                // metadados nas fontes, depois baixa o conteudo.
                val data = sm.fetchMagnet(magnet, 60, saveDir)
                    ?: throw IllegalStateException("sem metadados do torrent")
                sm.download(TorrentInfo(data), saveDir)
                var lastTick = 0L
                while (!task.stop) {
                    val h = handle
                    if (h != null && h.isValid()) {
                        try {
                            if (task.paused) h.pause() else h.resume()
                            val status = h.status()
                            task.total = status.totalWanted()
                            task.done = status.totalWantedDone()
                            task.speed = if (task.paused) 0L else status.downloadRate().toLong()
                            val torrentName: String = try { status.name() ?: "" } catch (_: Exception) { "" }
                            if (torrentName.isNotEmpty()) task.name = torrentName
                            task.phase = when {
                                task.paused -> "Pausado"
                                task.total <= 0L -> "Procurando fontes do torrent…"
                                else -> "Baixando torrent · " + status.numPeers() + " fontes"
                            }
                            if (status.isFinished() || status.isSeeding()) break
                        } catch (_: Exception) {
                        }
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastTick >= 500) {
                        lastTick = now
                        Downloader.publishSnapshots()
                        Notify.tick(ctx, task)
                    }
                    Thread.sleep(400)
                }
            } finally {
                try { sm.removeListener(listener) } catch (_: Exception) {}
            }

            val h = handle
            // Termina sem seed: remove da sessao assim que acaba ou cancela.
            if (h != null) {
                try { sm.remove(h) } catch (_: Exception) {}
            }
            synchronized(handles) { handles.remove(task.id) }

            if (task.stop) {
                Downloader.removeTask(task)
                try { saveDir.deleteRecursively() } catch (_: Exception) {}
                Notify.cancel(ctx)
                toast(ctx, "Torrent cancelado.")
                return
            }

            publishTorrentFiles(ctx, saveDir, task)
        } catch (e: Throwable) {
            CrashLog.record(ctx, "torrent", e)
            Downloader.removeTask(task)
            Notify.fail(ctx, task.name, "Não foi possível baixar o torrent.")
            toast(ctx, "Não foi possível baixar o torrent.")
        }
    }

    private fun publishTorrentFiles(ctx: Context, saveDir: File, task: Downloader.Task) {
        val files = saveDir.walkTopDown().filter { it.isFile && it.length() > 0 }.toList()
        if (files.isEmpty()) {
            Downloader.removeTask(task)
            Notify.fail(ctx, task.name, "Torrent terminou sem arquivos.")
            return
        }
        var lastUri: Uri? = null
        var published = 0
        for (file in files) {
            val uri = Downloader.publishFile(ctx, file, file.name, null, task.folder)
            if (uri != null) {
                published++
                lastUri = uri
                PrefsStore.addDownloadRecord(
                    context = ctx,
                    name = file.name,
                    uri = uri.toString(),
                    mime = "",
                    size = file.length(),
                    sourceUrl = task.url
                )
            }
        }
        try { saveDir.deleteRecursively() } catch (_: Exception) {}
        Downloader.removeTask(task)
        if (published > 0) {
            Notify.done(ctx, task, lastUri, null)
            Downloader.emitCompleted(task.name, lastUri, "", false)
            toast(ctx, "Torrent concluído: " + task.name)
        } else {
            Notify.fail(ctx, task.name, "Não foi possível salvar os arquivos do torrent.")
        }
    }

    private fun toast(ctx: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            try { Toast.makeText(ctx, message, Toast.LENGTH_LONG).show() } catch (_: Exception) {}
        }
    }
}

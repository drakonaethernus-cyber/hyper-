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
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.swig.settings_pack
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.alerts.AddTorrentAlert
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.swig.torrent_flags_t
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
        // Configurar ANTES de ligar: depois de ligada, desligar o DHT
        // nao pega e ele continua resolvendo nomes e crashando.
        val params = SessionParams()
        val settings = params.settings
        settings.listenInterfaces("0.0.0.0:6881")
        settings.setEnableDht(false)
        settings.connectionsLimit(60)
        settings.setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), false)
        settings.setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), false)
        settings.setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), false)
        // So TCP com as fontes: uTP (UDP) e o caminho que crasha
        // logo depois de receber a lista de peers neste aparelho.
        settings.setBoolean(settings_pack.bool_types.enable_outgoing_utp.swigValue(), false)
        settings.setBoolean(settings_pack.bool_types.enable_incoming_utp.swigValue(), false)
        // Disco POSIX em vez de mmap: a documentacao da biblioteca
        // indica isso para aparelhos Android onde o mmap crasha.
        params.setPosixDiskIO()
        created.start(params)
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
        val saveDir = File(ctx.filesDir, "torrents/" + task.id)
        try {
            saveDir.mkdirs()
            CrashLog.recordMessage(ctx, "torrent", "iniciando sessao")
            val sm = ensureSession()
            CrashLog.recordMessage(ctx, "torrent", "sessao ligada")
            var handle: TorrentHandle? = null
            var finished = false
            val listener = object : AlertListener {
                override fun types(): IntArray = intArrayOf(
                    AlertType.ADD_TORRENT.swig(),
                    AlertType.TORRENT_FINISHED.swig(),
                    AlertType.TORRENT_ERROR.swig(),
                    AlertType.METADATA_RECEIVED.swig(),
                    AlertType.TRACKER_REPLY.swig(),
                    AlertType.TRACKER_ERROR.swig()
                )
                override fun alert(alert: Alert<*>) {
                    // So alertas importantes no diagnostico; conexao de
                    // peer e ruido e enche o historico.
                    val tipo = alert.type()
                    if (tipo != AlertType.PEER_CONNECT &&
                        tipo != AlertType.PEER_DISCONNECTED
                    ) {
                        try {
                            CrashLog.recordMessage(ctx, "torrent-alerta", tipo.toString() + ": " + alert.message())
                        } catch (_: Exception) {
                        }
                    }
                    if (alert.type() == AlertType.TORRENT_FINISHED) {
                        finished = true
                    }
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
                CrashLog.recordMessage(ctx, "torrent", "adicionando magnet")
                sm.download(magnet, saveDir, torrent_flags_t())
                CrashLog.recordMessage(ctx, "torrent", "magnet adicionado")
                var lastPaused: Boolean? = null
                var infoLida = false
                var lastTick = 0L
                var lastDone = 0L
                var lastSpeedAt = System.currentTimeMillis()
                while (!task.stop && !finished) {
                    val h = handle
                    if (h != null) {
                        try {
                            if (lastPaused != task.paused) {
                                lastPaused = task.paused
                                if (task.paused) h.pause() else h.resume()
                            }
                            if (!infoLida) {
                                val info = h.torrentFile()
                                if (info != null) {
                                    infoLida = true
                                    task.total = info.totalSize()
                                    val torrentName = info.name() ?: ""
                                    if (torrentName.isNotEmpty()) task.name = torrentName
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                    val doneNow = saveDir.walkTopDown()
                        .filter { it.isFile }
                        .sumOf { it.length() }
                    if (task.total > 0L) task.done = minOf(doneNow, task.total)
                    val now = System.currentTimeMillis()
                    if (now - lastSpeedAt >= 1000) {
                        task.speed = if (task.paused) 0L
                            else maxOf(0L, (doneNow - lastDone) * 1000 / (now - lastSpeedAt))
                        lastDone = doneNow
                        lastSpeedAt = now
                    }
                    task.phase = when {
                        task.paused -> "Pausado"
                        task.total <= 0L -> "Procurando fontes do torrent…"
                        else -> "Baixando torrent"
                    }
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

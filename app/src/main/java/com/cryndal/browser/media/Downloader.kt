/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.content.ContentValues
import android.content.pm.PackageManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.widget.Toast
import com.cryndal.browser.core.CrashLog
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
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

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
    private val slots = java.util.concurrent.Semaphore(2)
    class Task(
        var name: String,
        mime: String?,
        val url: String = "",
        val id: String = UUID.randomUUID().toString()
    ) {
        @Volatile var mime: String = mime ?: ""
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
        @Volatile var folder: String = ""
        @Volatile var pageUrl: String = ""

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

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearLastError() {
        _lastError.value = null
    }

    private fun reportError(context: Context, tag: String, message: String) {
        _lastError.value = message
        CrashLog.recordMessage(context, tag, message)
    }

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
        _lastError.value = null
        _completedEvents.tryEmit(DownloadCompletedEvent(name, uri, mime, selfUpdate))
    }

    fun sizeText(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
    }

    private var lastPublishError: Throwable? = null
    private var lastPublishDetail: String = ""

    fun publishFile(
        context: Context,
        src: File,
        name: String,
        mime: String?,
        folder: String = DownloadFolder.current(context)
    ): Uri? {
        lastPublishError = null
        lastPublishDetail = ""
        val target = DownloadFolder.normalize(folder)
        if (!DownloadFolder.hasChosen(target)) {
            val msg = "Escolha uma pasta de destino para baixar."
            _lastError.value = msg
            CrashLog.recordDetails(
                context, "download-sem-pasta",
                "etapa=salvar; pasta=nenhuma; permissao=nao-aplicavel;" +
                    " extensao=${name.substringAfterLast('.', "?")}; mime=${mime.orEmpty()};" +
                    " bytes=${src.length()}; android=${Build.VERSION.SDK_INT}",
                IllegalStateException("nenhuma pasta de destino escolhida")
            )
            return null
        }
        val uri = publishFileInternal(context, src, name, mime, target)
        if (uri != null) {
            _lastError.value = null
            return uri
        }
        val error = lastPublishError
        val detail = lastPublishDetail
        _lastError.value =
            "Não foi possível salvar o arquivo baixado. Verifique a pasta de destino."
        val diagnostic =
            "etapa=salvar; estrategia=$detail; pasta=" +
                "${if (DownloadFolder.isSystemDownloads(target)) "downloads-sistema" else "escolhida"};" +
                " rotulo=${DownloadFolder.label(context, target)};" +
                " permissaoEscrita=${DownloadFolder.hasWritePermission(context, target)};" +
                " extensao=${name.substringAfterLast('.', "?")};" +
                " mime=${mime.orEmpty()}; bytes=${src.length()};" +
                " android=${Build.VERSION.SDK_INT}"
        if (error != null) {
            CrashLog.recordDetails(context, "download-salvar", diagnostic, error)
        } else {
            CrashLog.recordMessage(
                context, "download-salvar",
                "Falha ao salvar sem exceção: $diagnostic"
            )
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun publishFileInternal(
        context: Context,
        src: File,
        name: String,
        mime: String?,
        folder: String = ""
    ): Uri? {
        val safeMime = when {
            name.endsWith(".apk", true) -> "application/vnd.android.package-archive"
            mime.isNullOrEmpty() -> "application/octet-stream"
            else -> mime.substringBefore(';').trim().ifEmpty { "application/octet-stream" }
        }
        val expected = src.length()
        if (expected <= 0L) {
            lastPublishError = IllegalStateException("arquivo temporário vazio")
            lastPublishDetail = "temporário vazio"
            return null
        }
        if (DownloadFolder.isSystemDownloads(folder)) {
            return publishToSystemDownloads(context, src, name, safeMime, expected)
        }
        if (DownloadFolder.isTree(folder)) {
            return publishToTree(context, src, name, safeMime, folder, expected)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val collections = when {
                folder.startsWith("Pictures") ->
                    listOf(Uri.parse("content://media/external/images/media"))
                folder.startsWith("Movies") ->
                    listOf(Uri.parse("content://media/external/video/media"))
                else -> listOf(
                    Uri.parse("content://media/external/downloads"),
                    Uri.parse("content://media/external/file")
                )
            }
            // Strategy chain: some OEM MediaStore builds reject one shape
            // (relative_path / pending / mime) and accept another. Try each
            // and keep the last real exception for Diagnóstico.
            for (collection in collections) {
                for (withRelative in listOf(true, false)) {
                    for (withPending in listOf(true, false)) {
                        val uri = tryPublishMediaStore(
                            context, src, name, safeMime, folder, expected,
                            collection, withRelative, withPending
                        )
                        if (uri != null) return uri
                    }
                }
            }
            return null
        }
        val dir = File(Environment.getExternalStorageDirectory(), folder)
        if (!dir.exists()) dir.mkdirs()
        var candidate = File(dir, name)
        var n = 1
        while (candidate.exists()) candidate = File(dir, numbered(name, n++))
        var copied = 0L
        try {
            FileInputStream(src).use { input ->
                FileOutputStream(candidate).use { o ->
                    val buf = ByteArray(65536)
                    var read: Int
                    while (input.read(buf).also { read = it } > 0) {
                        o.write(buf, 0, read)
                        copied += read
                    }
                    o.flush()
                    try { o.fd.sync() } catch (_: Exception) {}
                }
            }
        } catch (e: Throwable) {
            lastPublishError = e
            lastPublishDetail = "escrita direta pasta=$folder"
            try { candidate.delete() } catch (_: Exception) {}
            return null
        }
        if (copied != expected || candidate.length() != expected) {
            lastPublishError = IllegalStateException(
                "cópia incompleta $copied de $expected bytes"
            )
            lastPublishDetail = "escrita direta incompleta"
            try { candidate.delete() } catch (_: Exception) {}
            return null
        }
        return Uri.fromFile(candidate)
    }

    private fun tryPublishMediaStore(
        context: Context,
        src: File,
        name: String,
        mime: String,
        folder: String,
        expected: Long,
        collection: Uri,
        withRelative: Boolean,
        withPending: Boolean
    ): Uri? {
        val detail = "MediaStore ${collection.lastPathSegment} relative=$withRelative" +
            " pending=$withPending pasta=$folder"
        var uri: Uri? = null
        try {
            val finalName = uniqueDisplayName(context, collection, folder, name)
            val cv = ContentValues().apply {
                put("_display_name", finalName)
                put("mime_type", mime)
                if (withRelative) put("relative_path", folder.trimEnd('/') + "/")
                if (withPending) put("is_pending", 1)
            }
            uri = context.contentResolver.insert(collection, cv)
                ?: throw IllegalStateException("MediaStore insert retornou nulo")
            var copied = 0L
            val out = context.contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("openOutputStream retornou nulo")
            FileInputStream(src).use { input ->
                out.use { o ->
                    val buf = ByteArray(65536)
                    var read: Int
                    while (input.read(buf).also { read = it } > 0) {
                        o.write(buf, 0, read)
                        copied += read
                    }
                    o.flush()
                }
            }
            if (copied != expected) {
                throw IllegalStateException("cópia incompleta $copied de $expected bytes")
            }
            if (withPending) {
                val done = ContentValues().apply { put("is_pending", 0) }
                context.contentResolver.update(uri, done, null, null)
            }
            return uri
        } catch (e: Throwable) {
            lastPublishError = e
            lastPublishDetail = detail
            if (uri != null) {
                try { context.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
            }
            return null
        }
    }


    /**
     * Downloads do sistema pelo MediaStore, só quando o usuário escolhe
     * esse destino. Confere nomes existentes e, se o registro rejeitar
     * por arquivo único, tenta o próximo número: nome, nome (1), nome (2).
     */
    private fun publishToSystemDownloads(
        context: Context,
        src: File,
        name: String,
        mime: String,
        expected: Long
    ): Uri? {
        if (Build.VERSION.SDK_INT < 29) {
            lastPublishError = IllegalStateException("MediaStore Downloads exige Android 10 ou mais novo")
            lastPublishDetail = "downloads-sistema android-antigo"
            return null
        }
        val collections = listOf(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )
        val existing = existingDisplayNames(context, collections, name)
        var attempt = 0
        var number = 0
        while (attempt < 100) {
            var candidate = if (number == 0) name else numbered(name, number)
            while (candidate.lowercase(Locale.US) in existing) {
                number++
                candidate = numbered(name, number)
            }
            attempt++
            var uri: Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, candidate)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS
                    )
                }
                uri = context.contentResolver.insert(collections[0], values)
                    ?: throw IllegalStateException("MediaStore Downloads insert retornou nulo")
                var copied = 0L
                val out = context.contentResolver.openOutputStream(uri, "w")
                    ?: throw IllegalStateException("openOutputStream Downloads retornou nulo")
                FileInputStream(src).use { input ->
                    out.use { o ->
                        val buf = ByteArray(65536)
                        var read: Int
                        while (input.read(buf).also { read = it } > 0) {
                            o.write(buf, 0, read)
                            copied += read
                        }
                        o.flush()
                    }
                }
                if (copied != expected) {
                    throw IllegalStateException("cópia incompleta $copied de $expected bytes")
                }
                lastPublishDetail =
                    "downloads-sistema nomeFinal=$candidate tentativas=$attempt " +
                        "existentes=${existing.size} relative=${Environment.DIRECTORY_DOWNLOADS}"
                return uri
            } catch (e: Throwable) {
                lastPublishError = e
                lastPublishDetail =
                    "downloads-sistema nomeTentado=$candidate tentativas=$attempt " +
                        "existentes=${existing.size} relative=${Environment.DIRECTORY_DOWNLOADS}"
                if (uri != null) {
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
                }
                val msg = e.message.orEmpty().lowercase(Locale.US)
                val uniqueConflict = "unique" in msg || "already exists" in msg ||
                    "failed to build unique file" in msg
                if (!uniqueConflict) return null
                existing += candidate.lowercase(Locale.US)
                number++
            }
        }
        lastPublishError = IllegalStateException("sem nome livre em Downloads após 100 tentativas")
        lastPublishDetail = "downloads-sistema tentativas=100 existentes=${existing.size}"
        return null
    }

    private fun existingDisplayNames(
        context: Context,
        collections: List<Uri>,
        name: String
    ): MutableSet<String> {
        val existing = mutableSetOf<String>()
        val dot = name.lastIndexOf('.')
        val base = if (dot <= 0) name else name.substring(0, dot)
        for (collection in collections) {
            try {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                    arrayOf("$base%"),
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.getString(0)?.let { existing += it.lowercase(Locale.US) }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return existing
    }

    private fun publishToTree(
        context: Context,
        src: File,
        name: String,
        mime: String,
        folder: String,
        expected: Long
    ): Uri? {
        val treeUri = DownloadFolder.decode(folder)
        if (treeUri == null) {
            lastPublishError = IllegalStateException("URI da pasta escolhida inválida")
            lastPublishDetail = "pasta escolhida URI inválida"
            return null
        }
        val hasWrite = context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isWritePermission
        }
        if (!hasWrite) {
            lastPublishError = SecurityException("sem permissão persistente de escrita na pasta")
            lastPublishDetail = "pasta escolhida sem permissão de escrita"
            return null
        }
        return try {
            val resolver = context.contentResolver
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val existing = HashSet<String>()
            try {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                resolver.query(
                    childrenUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null, null, null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.getString(0)?.let { existing.add(it) }
                    }
                }
            } catch (_: Throwable) {
            }
            var finalName = name
            var n = 1
            while (finalName in existing) finalName = numbered(name, n++)
            val docUri = DocumentsContract.createDocument(resolver, parentUri, mime, finalName)
                ?: DocumentsContract.createDocument(
                    resolver, parentUri, "application/octet-stream", finalName
                )
                ?: throw IllegalStateException("createDocument retornou nulo")
            var copied = 0L
            try {
                val out = resolver.openOutputStream(docUri, "wt")
                    ?: resolver.openOutputStream(docUri, "w")
                    ?: throw IllegalStateException("openOutputStream da pasta retornou nulo")
                FileInputStream(src).use { input ->
                    out.use { o ->
                        val buf = ByteArray(65536)
                        var read: Int
                        while (input.read(buf).also { read = it } > 0) {
                            o.write(buf, 0, read)
                            copied += read
                        }
                        o.flush()
                    }
                }
            } catch (e: Throwable) {
                try { DocumentsContract.deleteDocument(resolver, docUri) } catch (_: Throwable) {}
                throw e
            }
            if (copied != expected) {
                try { DocumentsContract.deleteDocument(resolver, docUri) } catch (_: Throwable) {}
                throw IllegalStateException("cópia incompleta $copied de $expected bytes")
            }
            docUri
        } catch (e: Throwable) {
            lastPublishError = e
            lastPublishDetail = "pasta escolhida (SAF)"
            null
        }
    }

    private fun uniqueDisplayName(context: Context, collection: Uri, folder: String, name: String): String {
        fun exists(candidate: String): Boolean {
            return try {
                context.contentResolver.query(
                    collection,
                    arrayOf("_id"),
                    "_display_name=? AND relative_path=?",
                    arrayOf(candidate, folder.trimEnd('/') + "/"),
                    null
                )?.use { it.moveToFirst() } ?: false
            } catch (_: Exception) {
                false
            }
        }
        if (!exists(name)) return name
        var n = 1
        while (true) {
            val candidate = numbered(name, n++)
            if (!exists(candidate)) return candidate
        }
    }

    fun publishedName(context: Context, uri: Uri?, fallback: String): String {
        if (uri == null) return fallback
        return try {
            context.contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } ?: fallback else fallback
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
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
                val name = withExtension(
                    suggestedName?.takeIf { it.isNotBlank() }
                        ?: fileName("download", null, parsedMime),
                    parsedMime
                )
                val temp = File(appCtx.cacheDir, "dl_blob_${System.currentTimeMillis()}.tmp")
                FileOutputStream(temp).use { it.write(bytes) }
                val folder = DownloadFolder.current(appCtx)
                val uri = publishFile(appCtx, temp, name, parsedMime, folder)
                temp.delete()
                if (uri == null) {
                    toast(
                        appCtx,
                        if (DownloadFolder.hasChosen(folder)) {
                            "Não foi possível salvar o arquivo baixado."
                        } else {
                            "Escolha uma pasta de destino em Configurações, Downloads."
                        }
                    )
                    return@Thread
                }
                _lastError.value = null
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
            } catch (e: Exception) {
                CrashLog.recordDetails(
                    appCtx, "download-dados",
                    "etapa=salvar-dados; pasta=${if (DownloadFolder.hasChosen(DownloadFolder.current(appCtx))) "escolhida" else "nenhuma"};" +
                        " android=${Build.VERSION.SDK_INT}",
                    e
                )
                _lastError.value = "Não foi possível salvar o arquivo baixado. Tente de novo."
                toast(appCtx, "Não foi possível salvar o arquivo baixado. Tente de novo.")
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
        referer: String? = null,
        folder: String = DownloadFolder.current(context)
    ) {
        val appCtx = context.applicationContext
        var task: Task? = null
        try {
            Lang.init(appCtx, PrefsStore.prefs(appCtx))
            val created = Task(fileName(url, contentDisposition, mime), mime, url)
            task = created
            created.total = if (len > 0) len else 0L
            created.selfUpdate = isAppUpdate(url, created.name)
            created.folder = DownloadFolder.normalize(folder)
            created.pageUrl = referer.orEmpty()
            if (!DownloadFolder.hasChosen(created.folder)) {
                val msg = "Escolha uma pasta de destino para baixar."
                _lastError.value = msg
                CrashLog.recordDetails(
                    appCtx, "download-sem-pasta",
                    "etapa=iniciar; pasta=nenhuma; extensao=${created.name.substringAfterLast('.', "?")};" +
                        " mime=${mime.orEmpty()}; bytesEsperados=$len; android=${Build.VERSION.SDK_INT}",
                    IllegalStateException("nenhuma pasta de destino escolhida")
                )
                toast(appCtx, msg)
                return
            }
            _lastError.value = null
            addTask(created)
            DownloadService.start(appCtx)
            Notify.start(appCtx, created)
            toast(appCtx, Lang.t("ডাউনলোড শুরু হয়েছে: ") + created.name)

            val worker = Thread {
                // Fila: no maximo 2 downloads ao mesmo tempo, resto espera.
                slots.acquire()
                try {
                    runDownload(appCtx, url, ua, created, referer)
                } finally {
                    slots.release()
                }
            }
            worker.name = "hyper-download"
            worker.setUncaughtExceptionHandler { _, error ->
                // Falha da thread de download não derruba o navegador.
                CrashLog.record(appCtx, "download-thread", error)
                removeTask(created)
                try {
                    Notify.fail(appCtx, created.name, "Não foi possível concluir o download.")
                } catch (_: Throwable) {
                }
                _lastError.value = "Não foi possível concluir o download. Tente de novo."
                toast(appCtx, "Não foi possível concluir o download. Tente de novo.")
            }
            worker.start()
        } catch (e: Throwable) {
            CrashLog.record(appCtx, "download-inicio", e)
            task?.let { removeTask(it) }
            _lastError.value = "Não foi possível iniciar o download. Tente de novo."
            toast(appCtx, "Não foi possível iniciar o download. Tente de novo.")
        }
    }


    private fun openDownloadConnection(
        url: String,
        ua: String?,
        referer: String?,
        range: String?
    ): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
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
            setRequestProperty("Accept-Encoding", "identity")
            if (!range.isNullOrEmpty()) setRequestProperty("Range", range)
        }
    }

    /**
     * Download em varias conexoes: cada thread baixa um pedaco do arquivo
     * (Range) e grava na posicao certa do temporario. Servidor que limita
     * velocidade por conexao deixa de ser o gargalo.
     * Retorna (tratado, erro): tratado=false pede o caminho de 1 conexao.
     */
    private fun trySegmentedDownload(
        ctx: Context,
        url: String,
        ua: String?,
        task: Task,
        referer: String?,
        temp: File
    ): Pair<Boolean, String?> {
        // Sonda: servidor aceita Range e informa o tamanho total?
        var total = task.total
        try {
            val probe = openDownloadConnection(url, ua, referer, "bytes=0-0")
            try {
                if (probe.responseCode != 206) return false to null
                applyResponseName(task, probe)
                val rangeTotal = probe.getHeaderField("Content-Range")
                    ?.substringAfter('/', "")?.trim()?.toLongOrNull()
                if (rangeTotal != null && rangeTotal > 0L) total = rangeTotal
                try { probe.inputStream.readBytes() } catch (_: Exception) {}
            } finally {
                try { probe.disconnect() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            return false to null
        }
        if (total < 8L * 1024 * 1024) return false to null
        task.total = total

        val segments = when {
            total >= 64L * 1024 * 1024 -> 8
            total >= 16L * 1024 * 1024 -> 6
            else -> 4
        }
        val segSize = (total + segments - 1) / segments
        val downloaded = AtomicLong(0L)
        val segDone = LongArray(segments)
        val segError = arrayOfNulls<String>(segments)
        val connections = Collections.synchronizedList(mutableListOf<HttpURLConnection>())

        try {
            RandomAccessFile(temp, "rw").use { it.setLength(total) }
        } catch (_: Exception) {
            return false to null
        }

        task.phase = Lang.t("চলছে")
        Notify.tick(ctx, task)
        publishSnapshots()

        val threads = (0 until segments).map { index ->
            val start = index * segSize
            val end = minOf(total - 1, start + segSize - 1)
            Thread {
                var attempts = 0
                while (!task.stop && segDone[index] < end - start + 1) {
                    while (task.paused && !task.stop) {
                        try { Thread.sleep(250) } catch (_: Exception) {}
                    }
                    if (task.stop) break
                    var cn: HttpURLConnection? = null
                    try {
                        val from = start + segDone[index]
                        cn = openDownloadConnection(url, ua, referer, "bytes=$from-$end")
                        connections.add(cn)
                        val code = cn.responseCode
                        if (code != 206) {
                            segError[index] = "servidor recusou download em partes ($code)"
                            break
                        }
                        RandomAccessFile(temp, "rw").use { raf ->
                            raf.seek(from)
                            cn.inputStream.use { input ->
                                val buf = ByteArray(131072)
                                while (!task.stop && !task.paused) {
                                    val remaining = end - start + 1 - segDone[index]
                                    if (remaining <= 0L) break
                                    val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                                    if (n <= 0) break
                                    raf.write(buf, 0, n)
                                    segDone[index] += n
                                    downloaded.addAndGet(n.toLong())
                                }
                            }
                        }
                        if (segDone[index] < end - start + 1 && !task.stop && !task.paused) {
                            attempts++
                            if (attempts > 4) {
                                segError[index] = "parte ${index + 1} incompleta"
                                break
                            }
                            try { Thread.sleep(800) } catch (_: Exception) {}
                        }
                    } catch (e: Exception) {
                        if (task.stop) break
                        attempts++
                        if (attempts > 4) {
                            segError[index] = e.message ?: "falha de rede"
                            break
                        }
                        try { Thread.sleep(800) } catch (_: Exception) {}
                    } finally {
                        if (cn != null) {
                            connections.remove(cn)
                            try { cn.disconnect() } catch (_: Exception) {}
                        }
                    }
                }
            }.apply {
                name = "hyper-download-parte-${index + 1}"
                isDaemon = true
            }
        }
        threads.forEach { it.start() }

        var lastTime = System.currentTimeMillis()
        var lastBytes = 0L
        while (threads.any { it.isAlive }) {
            if (task.stop) {
                synchronized(connections) {
                    connections.forEach { try { it.disconnect() } catch (_: Exception) {} }
                }
            }
            task.done = downloaded.get()
            val now = System.currentTimeMillis()
            if (now - lastTime >= 350) {
                task.speed = if (task.paused) 0L else
                    (task.done - lastBytes) * 1000L / (now - lastTime).coerceAtLeast(1)
                lastBytes = task.done
                lastTime = now
                Notify.tick(ctx, task)
                publishSnapshots()
            }
            try { Thread.sleep(200) } catch (_: Exception) {}
        }
        threads.forEach { try { it.join(1000) } catch (_: Exception) {} }
        task.done = downloaded.get()
        task.speed = 0L

        if (task.stop) return true to null
        val firstError = segError.firstOrNull { it != null }
        if (task.done >= total) return true to null
        // Nenhum progresso: deixa o caminho de 1 conexao tentar.
        if (task.done == 0L) {
            try { temp.delete() } catch (_: Exception) {}
            return false to null
        }
        return true to ("Download incompleto: chegou " + sizeText(task.done) +
            " de " + sizeText(total) + ". Tente baixar de novo." +
            if (firstError != null) " ($firstError)" else "")
    }

    private fun runDownload(
        ctx: Context,
        url: String,
        ua: String?,
        task: Task,
        referer: String?
    ) {
        // Baixa sempre para arquivo temporário privado. O destino público só
        // recebe o arquivo depois da conferência de tamanho, para nunca
        // marcar como concluído nem abrir instalador com arquivo parcial.
        val temp = File(ctx.cacheDir, "dl_" + task.id + ".part")
        var fail: String? = null
        var failCause: Throwable? = null
        var httpCode: Int? = null
        var incompleteAttempts = 0
        val maxIncompleteAttempts = 4

        try {
            if (temp.exists()) temp.delete()
            val (segmentedHandled, segmentedError) =
                trySegmentedDownload(ctx, url, ua, task, referer, temp)
            if (segmentedHandled) {
                if (segmentedError != null) fail = segmentedError
            }
            while (!segmentedHandled && !task.stop) {
                while (task.paused && !task.stop) {
                    try { Thread.sleep(250) } catch (_: Exception) {}
                }
                if (task.stop) break

                task.done = if (temp.exists()) temp.length() else 0L
                val resumeFrom = task.done
                var cn: HttpURLConnection? = null
                var pausedMidStream = false
                var streamEnded = false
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
                        setRequestProperty("Accept-Encoding", "identity")
                        if (resumeFrom > 0L) {
                            setRequestProperty("Range", "bytes=$resumeFrom-")
                        }
                    }

                    val code = cn.responseCode
                    httpCode = code
                    if (code == 416 && task.total > 0L && resumeFrom >= task.total) {
                        streamEnded = true
                    } else if (code !in 200..399) {
                        fail = "${Lang.t("সার্ভার ফাইলটা দিচ্ছে না (")}$code)"
                        break
                    } else {
                        val appendMode = resumeFrom > 0L && code == 206
                        if (resumeFrom > 0L && code == 200) {
                            // Servidor recusou a retomada: recomeça do zero no temporário.
                            task.done = 0L
                        }

                        applyResponseName(task, cn)
                        cn.getHeaderField("Content-Range")?.let { range ->
                            val totalPart = range.substringAfter('/', "").trim().toLongOrNull()
                            if (totalPart != null && totalPart > 0L) task.total = totalPart
                        }
                        if (task.total <= 0L || !appendMode) {
                            cn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()?.let { parsed ->
                                if (parsed > 0L) {
                                    task.total = if (appendMode) resumeFrom + parsed else parsed
                                }
                            }
                        }

                        FileOutputStream(temp, appendMode).use { o ->
                            cn.inputStream.use { input ->
                                val buf = ByteArray(131072)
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
                                try { o.fd.sync() } catch (_: Exception) {}
                                if (task.paused && !task.stop) {
                                    pausedMidStream = true
                                } else if (!task.stop) {
                                    streamEnded = true
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    failCause = e
                    if (task.stop) break
                    // Queda de rede no meio: tenta retomar do ponto gravado.
                    streamEnded = true
                } finally {
                    try { cn?.disconnect() } catch (_: Exception) {}
                }

                if (task.stop) break
                if (pausedMidStream) continue
                if (!streamEnded) continue

                task.done = if (temp.exists()) temp.length() else 0L
                if (task.total > 0L && task.done > task.total) {
                    fail = "Download corrompido: tamanho recebido maior que o esperado. Tente baixar de novo."
                    break
                }
                if (task.total > 0L && task.done < task.total) {
                    incompleteAttempts++
                    if (incompleteAttempts > maxIncompleteAttempts) {
                        fail = "Download incompleto: chegou " + sizeText(task.done) +
                            " de " + sizeText(task.total) + ". Tente baixar de novo."
                        break
                    }
                    task.phase = "Retomando download…"
                    Notify.tick(ctx, task)
                    publishSnapshots()
                    try { Thread.sleep(800) } catch (_: Exception) {}
                    continue
                }
                break
            }
        } catch (e: Exception) {
            failCause = e
            if (!task.stop && fail == null) {
                fail = "Não foi possível concluir o download. Tente de novo."
            }
        }

        if (task.stop) {
            removeTask(task)
            try { temp.delete() } catch (_: Exception) {}
            Notify.cancel(ctx)
            toast(ctx, Lang.t("ডাউনলোড বাতিল হয়েছে"))
            return
        }

        if (fail == null) {
            task.done = if (temp.exists()) temp.length() else 0L
            if (!temp.exists() || task.done <= 0L ||
                (task.total > 0L && task.done != task.total)
            ) {
                fail = if (task.total > 0L) {
                    "Download incompleto: chegou " + sizeText(task.done) +
                        " de " + sizeText(task.total) + ". Tente baixar de novo."
                } else {
                    "Download incompleto. Tente baixar de novo."
                }
            }
        }

        if (fail != null) {
            removeTask(task)
            try { temp.delete() } catch (_: Exception) {}
            _lastError.value = fail
            val diagnostic =
                "etapa=baixar; pasta=escolhida; rotulo=${DownloadFolder.label(ctx, task.folder)};" +
                    " permissaoEscrita=${DownloadFolder.hasWritePermission(ctx, task.folder)};" +
                    " http=${httpCode ?: "sem-resposta"}; recebido=${task.done};" +
                    " esperado=${task.total}; tentativasRetomada=$incompleteAttempts;" +
                    " extensao=${task.name.substringAfterLast('.', "?")};" +
                    " mime=${task.mime}; android=${Build.VERSION.SDK_INT}"
            if (failCause != null) {
                CrashLog.recordDetails(ctx, "download-falhou", diagnostic, failCause!!)
            } else {
                CrashLog.recordMessage(ctx, "download-falhou", "$fail; $diagnostic")
            }
            Notify.fail(ctx, task.name, fail)
            toast(ctx, fail)
            return
        }

        try {
            // Última rede: nome ainda sem extensão, mas o conteúdo é um APK
            // de verdade (servidor mandou octet-stream sem nome) -> .apk.
            if (!hasExtension(task.name)) {
                val isApk = try {
                    @Suppress("DEPRECATION")
                    ctx.packageManager.getPackageArchiveInfo(
                        temp.absolutePath, PackageManager.GET_META_DATA
                    )?.packageName != null
                } catch (_: Throwable) {
                    false
                }
                if (isApk) {
                    task.name += ".apk"
                    task.mime = "application/vnd.android.package-archive"
                } else {
                    task.name = withExtension(task.name, task.mime)
                }
            }
            task.name = versionedHyperName(ctx, temp, task)
            val record = publishFile(ctx, temp, task.name, task.mime, task.folder)
            if (record != null) {
                try { temp.delete() } catch (_: Exception) {}
            }
            if (record == null) {
                removeTask(task)
                val msg = "Não foi possível salvar o arquivo baixado. Tente de novo."
                _lastError.value = msg
                Notify.fail(ctx, task.name, msg)
                toast(ctx, msg)
                return
            }

            _lastError.value = null
            task.name = publishedName(ctx, record, task.name)
            PrefsStore.addDownloadRecord(
                context = ctx,
                name = task.name,
                uri = record.toString(),
                mime = task.mime,
                size = task.done,
                sourceUrl = task.url,
                pageUrl = task.pageUrl
            )
            removeTask(task)
            Notify.done(ctx, task, record, task.mime)
            emitCompleted(task.name, record, task.mime, task.selfUpdate)
        } catch (e: Throwable) {
            CrashLog.record(ctx, "download-final", e)
            removeTask(task)
            try { temp.delete() } catch (_: Throwable) {}
            val msg = "Não foi possível salvar o arquivo baixado. Tente de novo."
            _lastError.value = msg
            try { Notify.fail(ctx, task.name, msg) } catch (_: Throwable) {}
            toast(ctx, msg)
        }
    }


    /**
     * APK do próprio Hyper salva com a versão real do manifesto:
     * hyper-vX.Y.Z.apk. Nome único em repetição fica com a publicação
     * no destino escolhido ou Downloads do sistema.
     */
    private fun versionedHyperName(ctx: Context, temp: File, task: Task): String {
        if (!task.name.endsWith(".apk", true)) return task.name
        return try {
            @Suppress("DEPRECATION")
            val info = ctx.packageManager.getPackageArchiveInfo(
                temp.absolutePath,
                PackageManager.GET_META_DATA
            )
            if (info?.packageName != "com.hyper.browser") return task.name
            val version = info.versionName?.trim()
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?.takeIf { it.isNotBlank() }
                ?: return task.name
            "hyper-v$version.apk"
        } catch (e: Throwable) {
            CrashLog.record(ctx, "download-versao-apk", e)
            task.name
        }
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

    private fun numbered(name: String, n: Int): String {
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) "$name ($n)" else "${name.substring(0, dot)} ($n)${name.substring(dot)}"
    }

    /** Extensão conhecida do mime, sem ponto. Null se não der pra saber. */
    private fun extensionForMime(mime: String?): String? {
        val m = mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (m.isEmpty() || m == "application/octet-stream" || m == "binary/octet-stream") {
            return null
        }
        val known = when {
            "android.package-archive" in m -> "apk"
            "pdf" in m -> "pdf"
            "png" in m -> "png"
            "webp" in m -> "webp"
            "gif" in m -> "gif"
            "avif" in m -> "avif"
            m.startsWith("image/") -> "jpg"
            m.startsWith("audio/") && "mp4" in m -> "m4a"
            "aac" in m -> "aac"
            "ogg" in m -> "ogg"
            "wav" in m -> "wav"
            "flac" in m -> "flac"
            m.startsWith("audio/") -> "mp3"
            m.startsWith("video/") && "webm" in m -> "webm"
            m.startsWith("video/") && "matroska" in m -> "mkv"
            m.startsWith("video/") -> "mp4"
            "zip" in m -> "zip"
            "x-rar" in m -> "rar"
            "7z" in m -> "7z"
            "epub" in m -> "epub"
            "msword" in m || "wordprocessingml" in m -> "docx"
            "spreadsheetml" in m || "ms-excel" in m -> "xlsx"
            "presentationml" in m || "ms-powerpoint" in m -> "pptx"
            m == "text/plain" -> "txt"
            m == "text/html" -> "html"
            "json" in m -> "json"
            else -> null
        }
        if (known != null) return known
        return try {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(m)
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasExtension(name: String): Boolean {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return false
        val ext = name.substring(dot + 1)
        return ext.length in 1..10 && ext.all { it.isLetterOrDigit() }
    }

    /** Nome sem extensão ganha a extensão do mime, sempre que der pra saber. */
    private fun withExtension(name: String, mime: String?): String {
        val clean = name.trim().trimEnd('.')
        if (clean.isEmpty() || hasExtension(clean)) return name
        val ext = extensionForMime(mime) ?: return clean
        return "$clean.$ext"
    }

    /** filename= ou filename*=UTF-8'' de um Content-Disposition. */
    private fun dispositionFileName(cd: String?): String? {
        if (cd.isNullOrEmpty()) return null
        val lower = cd.lowercase(Locale.US)
        var i = lower.indexOf("filename*=")
        var raw: String? = null
        if (i >= 0) {
            raw = cd.substring(i + 10).substringBefore(';').trim().trim('"')
            // RFC 5987: charset'lang'valor-percent-encoded
            val parts = raw.split("'", limit = 3)
            if (parts.size == 3) raw = parts[2]
        } else {
            i = lower.indexOf("filename=")
            if (i < 0) return null
            raw = cd.substring(i + 9).trim()
            if (raw.startsWith("\"")) {
                raw = raw.substring(1)
                val q = raw.indexOf('"')
                if (q > 0) raw = raw.substring(0, q)
            } else {
                raw = raw.substringBefore(';').trim()
            }
        }
        val decoded = try {
            URLDecoder.decode(raw.orEmpty(), "UTF-8")
        } catch (_: Exception) {
            raw.orEmpty()
        }
        return decoded.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * A resposta final (depois dos redirects) sabe o nome e o tipo reais:
     * Content-Disposition/Content-Type dela corrigem o nome congelado no
     * início. Sem isso, link do GitHub vira o UUID do release-assets,
     * sem extensão nenhuma.
     */
    private fun applyResponseName(task: Task, cn: HttpURLConnection) {
        try {
            val contentType = cn.contentType?.substringBefore(';')?.trim()
            if (!contentType.isNullOrEmpty() &&
                (task.mime.isEmpty() || task.mime == "application/octet-stream")
            ) {
                task.mime = contentType
            }
            val serverName = dispositionFileName(cn.getHeaderField("Content-Disposition"))
            when {
                !serverName.isNullOrEmpty() && !hasExtension(task.name) ->
                    task.name = withExtension(sanitizeName(serverName), contentType ?: task.mime)
                !hasExtension(task.name) -> {
                    val finalSegment = try {
                        Uri.parse(cn.url.toString()).lastPathSegment
                    } catch (_: Exception) {
                        null
                    }
                    task.name = if (!finalSegment.isNullOrEmpty() && hasExtension(finalSegment)) {
                        sanitizeName(finalSegment)
                    } else {
                        withExtension(task.name, contentType ?: task.mime)
                    }
                }
            }
            publishSnapshots()
        } catch (_: Exception) {
        }
    }

    private fun sanitizeName(name: String): String {
        var out = name.replace("/", "_").replace("\\", "_").replace("..", "_").trim()
        if (out.length > 90) {
            val dot = out.lastIndexOf('.')
            val ext = if (dot > 0) out.substring(dot) else ""
            out = out.substring(0, 80) + ext
        }
        return out.ifEmpty { "download" }
    }

    fun fileName(url: String?, cd: String?, mime: String?): String {
        var name: String? = dispositionFileName(cd)
        var effectiveMime = mime
        try {
            if (url != null) {
                val uri = Uri.parse(url)
                // URL assinada (GitHub/Azure): o caminho é um UUID e o nome
                // real vai nos parâmetros rscd/response-content-disposition,
                // o tipo em rsct/response-content-type.
                if (name.isNullOrEmpty()) {
                    name = dispositionFileName(uri.getQueryParameter("rscd"))
                        ?: dispositionFileName(uri.getQueryParameter("response-content-disposition"))
                }
                if (effectiveMime.isNullOrEmpty() ||
                    effectiveMime == "application/octet-stream"
                ) {
                    effectiveMime = uri.getQueryParameter("rsct")
                        ?: uri.getQueryParameter("response-content-type")
                        ?: effectiveMime
                }
                if (name.isNullOrEmpty()) {
                    name = uri.lastPathSegment?.let {
                        try { URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
                    }
                }
            }
        } catch (_: Exception) {}
        val out = sanitizeName(if (name.isNullOrEmpty()) "download" else name)
        return withExtension(out, effectiveMime)
    }
}

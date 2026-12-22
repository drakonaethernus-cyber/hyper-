/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.security

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.extensions.ExtensionsEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class BackupOptions(
    val settings: Boolean = true,
    val profile: Boolean = true,
    val passwords: Boolean = true,
    val bookmarksAndSites: Boolean = true,
    val history: Boolean = true,
    val tabsAndAi: Boolean = true,
    val siteLogins: Boolean = true
) {
    fun hasAny(): Boolean =
        settings || profile || passwords || bookmarksAndSites || history || tabsAndAi || siteLogins

    fun allSelected(): Boolean =
        settings && profile && passwords && bookmarksAndSites && history && tabsAndAi && siteLogins
}

object Backup {
    // Chave interna fixa: o usuário não cria nem digita frase secreta.
    // O arquivo continua criptografado, mas quem tiver o arquivo e o app
    // consegue restaurar — guarde o backup em lugar confiável (Drive).
    const val INTERNAL_PASS = "hyper-backup-interno-v1-9f3k7"
    private const val MAX_AVATAR = 2L * 1024L * 1024L
    private const val MAX_WEBVIEW_BACKUP_BYTES = 12L * 1024L * 1024L
    private const val MAX_SAVED_PAGES_BYTES = 12L * 1024L * 1024L
    private const val MAX_SINGLE_FILE_BYTES = 6L * 1024L * 1024L
    private const val PREF_PENDING_WEBVIEW_RESTORE = "pending_webview_restore"

    private val PROFILE_KEYS = setOf("profile.name", "profile_name")
    private val BOOKMARK_SITE_KEYS = setOf("bookmarks", "sites", "sites_rev")
    private val HISTORY_KEYS = setOf("history")
    private val TABS_AI_KEYS = setOf(
        "session_tabs",
        "session_active",
        "saved_pages_list",
        "ai_chat_sessions_v1",
        "ai_active_chat_id"
    )

    fun save(context: Context, out: OutputStream, passphrase: String) {
        save(context, out, passphrase, BackupOptions())
    }

    fun save(context: Context, out: OutputStream, passphrase: String, options: BackupOptions) {
        if (options.siteLogins) {
            flushCookiesSync()
        }

        val payload = JSONObject()
        val settings = JSONObject()
        val p = PrefsStore.prefs(context)
        val all = p.all
        for ((k, v) in all) {
            if (k == PREF_PENDING_WEBVIEW_RESTORE) continue
            val includeKey = when {
                k in PROFILE_KEYS -> options.profile
                k in BOOKMARK_SITE_KEYS -> options.bookmarksAndSites
                k in HISTORY_KEYS -> options.history
                k in TABS_AI_KEYS -> options.tabsAndAi
                else -> options.settings
            }
            if (!includeKey) continue
            if (v is Boolean || v is Int || v is Long || v is Float || v is String) {
                settings.put(k, v)
            }
        }
        if (options.profile) {
            val profName = p.getString("profile.name", "").orEmpty()
                .ifEmpty { p.getString("profile_name", "").orEmpty() }
            if (profName.isNotEmpty()) {
                settings.put("profile.name", profName)
                payload.put("profile_name", profName)
            }
            val avatar = existingAvatarFile(context)
            if (avatar != null && avatar.length() in 1..MAX_AVATAR) {
                readFile(avatar)?.let { data ->
                    payload.put("avatar", Base64.encodeToString(data, Base64.NO_WRAP))
                }
            }
        }
        payload.put("prefs", settings)

        if (options.passwords) {
            payload.put("vault", Creds.exportArray(context))
        }

        if (options.tabsAndAi) {
            val savedPageFiles = exportSavedPagesFiles(context)
            if (savedPageFiles.length() > 0) {
                payload.put("saved_pages_files", savedPageFiles)
            }
        }

        if (options.siteLogins) {
            exportWebSessions(context, all, payload)
        }

        if (options.settings) {
            payload.put("extensions", ExtensionsEngine.exportBackupJson(context))
        }

        Creds.writeWrapped(out, "full", payload, passphrase)
    }

    fun restore(context: Context, input: InputStream, passphrase: String): IntArray {
        val o = Creds.readWrapped(input, passphrase)
        if (o is JSONArray) {
            return intArrayOf(Creds.mergeArray(context, o), 0, 0, 0, 0)
        }
        if (o !is JSONObject) throw IllegalArgumentException("unknown backup format")

        val savedPagesDir = File(context.filesDir, "saved_pages").apply { mkdirs() }
        val savedPagesFiles = o.optJSONObject("saved_pages_files")
        var restoredSavedFiles = false
        if (savedPagesFiles != null) {
            val fileKeys = savedPagesFiles.keys()
            while (fileKeys.hasNext()) {
                val fn = fileKeys.next()
                val safeName = File(fn).name
                if (safeName.isEmpty() || safeName == "." || safeName == "..") continue
                val b64 = savedPagesFiles.optString(fn, "")
                if (b64.isEmpty()) continue
                try {
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    if (bytes.isNotEmpty() && bytes.size <= MAX_SINGLE_FILE_BYTES) {
                        FileOutputStream(File(savedPagesDir, safeName)).use { it.write(bytes) }
                        restoredSavedFiles = true
                    }
                } catch (_: Exception) {
                }
            }
        }

        val settings = o.optJSONObject("prefs")
        val prefs = PrefsStore.prefs(context)
        val ed = prefs.edit()
        if (settings != null) {
            val keys = settings.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == PREF_PENDING_WEBVIEW_RESTORE) continue
                when (val v = settings.opt(k)) {
                    is Boolean -> ed.putBoolean(k, v)
                    is Int -> {
                        if (k == "update.checked") ed.putLong(k, v.toLong()) else ed.putInt(k, v)
                    }
                    is Long -> {
                        if (k == "zoom" || k == "sites_rev" || k == "session_active") {
                            ed.putInt(k, v.toInt())
                        } else {
                            ed.putLong(k, v)
                        }
                    }
                    is Double -> ed.putFloat(k, v.toFloat())
                    is Float -> ed.putFloat(k, v)
                    is Number -> {
                        if (k == "update.checked") ed.putLong(k, v.toLong()) else ed.putInt(k, v.toInt())
                    }
                    null -> {}
                    else -> {
                        val strVal = if (k == "saved_pages_list" && restoredSavedFiles) {
                            remapSavedPagesList(v.toString(), savedPagesDir)
                        } else {
                            v.toString()
                        }
                        ed.putString(k, strVal)
                    }
                }
            }
        }

        val explicitProfName = o.optString("profile_name", "")
        if (explicitProfName.isNotEmpty()) {
            ed.putString("profile.name", explicitProfName)
        }
        val tabsCount = countIn(settings, "session_tabs")
        if (tabsCount > 0) {
            ed.putBoolean("restore", true)
        }
        ed.commit()

        Lang.init(context, prefs)

        val vault = o.optJSONArray("vault")
        val passwords = if (vault == null) 0 else Creds.mergeArray(context, vault)

        val avatar = o.optString("avatar", "")
        if (avatar.isNotEmpty()) {
            try {
                val data = Base64.decode(avatar, Base64.NO_WRAP)
                if (data != null && data.isNotEmpty() && data.size <= MAX_AVATAR) {
                    FileOutputStream(avatarFile(context)).use { it.write(data) }
                    File(context.filesDir, "avatar.jpg").delete()
                }
            } catch (_: Exception) {
            }
        }

        val restoredCookies = restoreWebSessions(context, o)

        o.optJSONObject("extensions")?.let { extJson ->
            ExtensionsEngine.restoreBackupJson(context, extJson)
        }

        return intArrayOf(
            passwords,
            countIn(settings, "bookmarks"),
            countIn(settings, "history"),
            tabsCount,
            restoredCookies
        )
    }

    fun applyPendingWebViewRestore(context: Context) {
        try {
            val prefs = PrefsStore.prefs(context)
            if (!prefs.getBoolean(PREF_PENDING_WEBVIEW_RESTORE, false)) return
            prefs.edit().remove(PREF_PENDING_WEBVIEW_RESTORE).commit()

            val stagingDir = File(context.filesDir, "pending_webview_restore/Default")
            if (!stagingDir.exists() || !stagingDir.isDirectory) return

            val targetDir = File(webViewDefaultDir(context).absolutePath).apply { mkdirs() }
            // Clear stale WAL/journal/lock files so Chromium opens the restored Cookies/leveldb cleanly
            listOf(
                "Cookies",
                "Cookies-wal",
                "Cookies-shm",
                "Cookies-journal"
            ).forEach { name ->
                File(targetDir, name).delete()
            }
            val stagedLevelDb = File(stagingDir, "Local Storage/leveldb")
            if (stagedLevelDb.exists() && stagedLevelDb.isDirectory) {
                val targetLevelDb = File(targetDir, "Local Storage/leveldb")
                deleteRecursive(targetLevelDb)
                targetLevelDb.mkdirs()
            }

            copyTree(stagingDir, targetDir)
            deleteRecursive(File(context.filesDir, "pending_webview_restore"))
        } catch (_: Throwable) {
        }
    }

    fun avatarFile(context: Context): File = File(context.filesDir, "avatar.png")

    fun existingAvatarFile(context: Context): File? {
        val png = File(context.filesDir, "avatar.png")
        if (png.exists() && png.length() > 0L) return png
        val jpg = File(context.filesDir, "avatar.jpg")
        if (jpg.exists() && jpg.length() > 0L) return jpg
        return null
    }

    private fun exportSavedPagesFiles(context: Context): JSONObject {
        val out = JSONObject()
        val savedDir = File(context.filesDir, "saved_pages")
        if (!savedDir.exists() || !savedDir.isDirectory) return out
        var total = 0L
        val files = savedDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return out
        for (f in files) {
            if (!f.isFile || f.length() <= 0L || f.length() > MAX_SINGLE_FILE_BYTES) continue
            if (total + f.length() > MAX_SAVED_PAGES_BYTES) break
            val bytes = readFile(f) ?: continue
            out.put(f.name, Base64.encodeToString(bytes, Base64.NO_WRAP))
            total += bytes.size
        }
        return out
    }

    private fun remapSavedPagesList(raw: String, savedPagesDir: File): String {
        return try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val oldPath = item.optString("p", "")
                if (oldPath.isNotEmpty()) {
                    val fileName = File(oldPath).name
                    if (fileName.isNotEmpty()) {
                        item.put("p", File(savedPagesDir, fileName).absolutePath)
                    }
                }
            }
            arr.toString()
        } catch (_: Exception) {
            raw
        }
    }

    private fun exportWebSessions(context: Context, prefsMap: Map<String, *>, payload: JSONObject) {
        val hosts = linkedSetOf<String>()
        for (entry in Creds.list(context)) {
            addHostAndApex(hosts, entry.host)
        }
        listOf("bookmarks", "history", "sites", "session_tabs", "saved_pages_list").forEach { key ->
            val raw = prefsMap[key] as? String ?: return@forEach
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("u", "").ifEmpty { o.optString("url", "") }
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        val h = Uri.parse(u).host
                        if (!h.isNullOrEmpty()) addHostAndApex(hosts, h)
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Snapshot WebView Cookies DB to discover every domain with stored cookies
        val wvDefault = webViewDefaultDir(context)
        val cookieRows = JSONArray()
        val cookiesDb = File(wvDefault, "Cookies")
        if (cookiesDb.exists() && cookiesDb.length() > 0L) {
            val snapDir = File(context.cacheDir, "backup_cookies_snap").apply {
                deleteRecursive(this)
                mkdirs()
            }
            try {
                listOf("Cookies", "Cookies-wal", "Cookies-shm", "Cookies-journal").forEach { name ->
                    val src = File(wvDefault, name)
                    if (src.exists() && src.isFile) {
                        copyFile(src, File(snapDir, name))
                    }
                }
                val snapDbFile = File(snapDir, "Cookies")
                if (snapDbFile.exists()) {
                    var db: SQLiteDatabase? = null
                    try {
                        db = SQLiteDatabase.openDatabase(
                            snapDbFile.absolutePath,
                            null,
                            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                        )
                        db.rawQuery("SELECT DISTINCT host_key FROM cookies", null).use { c ->
                            while (c.moveToNext()) {
                                val hk = c.getString(0)?.trim().orEmpty().trimStart('.')
                                if (hk.isNotEmpty()) addHostAndApex(hosts, hk)
                            }
                        }
                        db.rawQuery(
                            "SELECT host_key, name, value, path, expires_utc, is_secure, is_httponly FROM cookies WHERE value != '' LIMIT 3000",
                            null
                        ).use { c ->
                            while (c.moveToNext()) {
                                val v = c.getString(2).orEmpty()
                                if (v.isEmpty()) continue
                                cookieRows.put(JSONObject().apply {
                                    put("hk", c.getString(0).orEmpty())
                                    put("n", c.getString(1).orEmpty())
                                    put("v", v)
                                    put("p", c.getString(3).orEmpty().ifEmpty { "/" })
                                    put("ex", c.getLong(4))
                                    put("sec", c.getInt(5) != 0)
                                    put("ho", c.getInt(6) != 0)
                                })
                            }
                        }
                    } catch (_: Throwable) {
                    } finally {
                        try {
                            db?.close()
                        } catch (_: Throwable) {
                        }
                    }
                }
            } finally {
                deleteRecursive(snapDir)
            }
        }

        // Capture live CookieManager headers for every discovered host
        val webCookies = JSONObject()
        try {
            val cm = CookieManager.getInstance()
            for (host in hosts) {
                if (webCookies.length() >= 1500) break
                val httpsUrl = "https://$host/"
                val httpsCookie = cm.getCookie(httpsUrl).orEmpty()
                if (httpsCookie.isNotEmpty()) {
                    webCookies.put(httpsUrl, httpsCookie)
                } else {
                    val httpUrl = "http://$host/"
                    val httpCookie = cm.getCookie(httpUrl).orEmpty()
                    if (httpCookie.isNotEmpty()) {
                        webCookies.put(httpUrl, httpCookie)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        if (webCookies.length() > 0) {
            payload.put("web_cookies", webCookies)
        }
        if (cookieRows.length() > 0) {
            payload.put("cookie_rows", cookieRows)
        }

        // Capture raw WebView storage files (Cookies DB + Local Storage leveldb for SPA auth tokens)
        if (wvDefault.exists() && wvDefault.isDirectory) {
            val webviewFiles = JSONObject()
            var total = 0L
            val candidates = mutableListOf<Pair<String, File>>()
            listOf("Cookies", "Cookies-wal", "Cookies-shm", "Cookies-journal").forEach { name ->
                val f = File(wvDefault, name)
                if (f.exists() && f.isFile) candidates.add(name to f)
            }
            val levelDbDir = File(wvDefault, "Local Storage/leveldb")
            if (levelDbDir.exists() && levelDbDir.isDirectory) {
                levelDbDir.listFiles()?.sortedBy { it.name }?.forEach { f ->
                    if (f.isFile && f.name != "LOCK" && f.name != "LOG.old") {
                        candidates.add("Local Storage/leveldb/${f.name}" to f)
                    }
                }
            }
            for ((relPath, f) in candidates) {
                if (f.length() <= 0L || f.length() > MAX_SINGLE_FILE_BYTES) continue
                if (total + f.length() > MAX_WEBVIEW_BACKUP_BYTES) continue
                val bytes = readFile(f) ?: continue
                webviewFiles.put(relPath, Base64.encodeToString(bytes, Base64.NO_WRAP))
                total += bytes.size
            }
            if (webviewFiles.length() > 0) {
                payload.put("webview_files", webviewFiles)
            }
        }
    }

    private fun restoreWebSessions(context: Context, o: JSONObject): Int {
        var appliedDomains = 0
        val webCookies = o.optJSONObject("web_cookies")
        val cookieRows = o.optJSONArray("cookie_rows")
        val webviewFiles = o.optJSONObject("webview_files")

        if (webviewFiles != null && webviewFiles.length() > 0) {
            val stagingRoot = File(context.filesDir, "pending_webview_restore")
            deleteRecursive(stagingRoot)
            val stagingDefault = File(stagingRoot, "Default").apply { mkdirs() }
            var stagedCount = 0
            val keys = webviewFiles.keys()
            while (keys.hasNext()) {
                val rel = keys.next()
                if (rel.contains("..")) continue
                val b64 = webviewFiles.optString(rel, "")
                if (b64.isEmpty()) continue
                try {
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    if (bytes.isNotEmpty() && bytes.size <= MAX_SINGLE_FILE_BYTES) {
                        val dest = File(stagingDefault, rel)
                        dest.parentFile?.mkdirs()
                        FileOutputStream(dest).use { it.write(bytes) }
                        stagedCount++
                    }
                } catch (_: Exception) {
                }
            }
            if (stagedCount > 0) {
                PrefsStore.prefs(context).edit().putBoolean(PREF_PENDING_WEBVIEW_RESTORE, true).commit()
            }
        }

        val hasLiveCookies = (webCookies != null && webCookies.length() > 0) ||
            (cookieRows != null && cookieRows.length() > 0)
        if (hasLiveCookies) {
            val done = CountDownLatch(1)
            val applyTask = Runnable {
                try {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    if (webCookies != null) {
                        val urlKeys = webCookies.keys()
                        while (urlKeys.hasNext()) {
                            val url = urlKeys.next()
                            val rawHeader = webCookies.optString(url, "")
                            if (rawHeader.isEmpty()) continue
                            val isHttps = url.startsWith("https://", ignoreCase = true)
                            val parts = rawHeader.split(";")
                            var setAny = false
                            for (part in parts) {
                                val trimmed = part.trim()
                                val eq = trimmed.indexOf('=')
                                if (eq <= 0) continue
                                val cookieSpec = buildString {
                                    append(trimmed)
                                    append("; Path=/; Max-Age=2592000")
                                    if (isHttps) append("; Secure")
                                }
                                cm.setCookie(url, cookieSpec)
                                setAny = true
                            }
                            if (setAny) appliedDomains++
                        }
                    }
                    if (cookieRows != null) {
                        for (i in 0 until cookieRows.length()) {
                            val row = cookieRows.optJSONObject(i) ?: continue
                            val hk = row.optString("hk", "").trim()
                            val name = row.optString("n", "")
                            val value = row.optString("v", "")
                            if (hk.isEmpty() || name.isEmpty()) continue
                            val cleanHost = hk.trimStart('.')
                            val sec = row.optBoolean("sec", true)
                            val path = row.optString("p", "/").ifEmpty { "/" }
                            val ho = row.optBoolean("ho", false)
                            val scheme = if (sec) "https" else "http"
                            val url = "$scheme://$cleanHost$path"
                            val spec = buildString {
                                append(name).append('=').append(value)
                                if (hk.startsWith(".")) append("; Domain=").append(hk)
                                append("; Path=").append(path)
                                append("; Max-Age=2592000")
                                if (sec) append("; Secure")
                                if (ho) append("; HttpOnly")
                            }
                            cm.setCookie(url, spec)
                        }
                    }
                    cm.flush()
                } catch (_: Throwable) {
                } finally {
                    done.countDown()
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyTask.run()
            } else {
                Handler(Looper.getMainLooper()).post(applyTask)
                try {
                    done.await(3000L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                }
            }
        }
        return maxOf(appliedDomains, webCookies?.length() ?: 0)
    }

    private fun flushCookiesSync() {
        val done = CountDownLatch(1)
        val task = Runnable {
            try {
                CookieManager.getInstance().flush()
            } catch (_: Throwable) {
            } finally {
                done.countDown()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run()
        } else {
            Handler(Looper.getMainLooper()).post(task)
            try {
                done.await(1500L, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun webViewDefaultDir(context: Context): File {
        return File(context.applicationInfo.dataDir, "app_webview/Default")
    }

    private fun addHostAndApex(hosts: MutableSet<String>, rawHost: String) {
        val h = rawHost.trim().trimStart('.').lowercase(Locale.ROOT)
        if (h.isEmpty() || h.contains(' ')) return
        hosts.add(h)
        val parts = h.split('.')
        if (parts.size > 2) {
            val apex = parts.takeLast(2).joinToString(".")
            if (apex.length >= 4 && !apex.startsWith("co.") && !apex.startsWith("com.")) {
                hosts.add(apex)
            } else if (parts.size > 3) {
                hosts.add(parts.takeLast(3).joinToString("."))
            }
        }
    }

    private fun countIn(settings: JSONObject?, key: String): Int {
        if (settings == null) return 0
        return try {
            val raw = settings.optString(key, "")
            if (raw.isEmpty()) 0 else JSONArray(raw).length()
        } catch (_: Exception) {
            0
        }
    }

    private fun readFile(file: File): ByteArray? {
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                var n: Int
                while (input.read(tmp).also { n = it } != -1) buf.write(tmp, 0, n)
                buf.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun copyFile(src: File, dst: File) {
        try {
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun copyTree(src: File, dst: File) {
        val children = src.listFiles() ?: return
        for (child in children) {
            val target = File(dst, child.name)
            if (child.isDirectory) {
                target.mkdirs()
                copyTree(child, target)
            } else if (child.isFile) {
                copyFile(child, target)
            }
        }
    }

    private fun deleteRecursive(target: File) {
        if (!target.exists()) return
        if (target.isDirectory) {
            target.listFiles()?.forEach { deleteRecursive(it) }
        }
        target.delete()
    }
}

/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.cryndal.browser.core.PrefsStore
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.regex.Pattern

data class UpdateCheckResult(
    val version: String?,
    val apkUrl: String?,
    val notes: String,
    val releaseUrl: String,
    val failed: Boolean
)

object Updater {
    private const val REPO = "https://github.com/drakonaethernus-cyber/hyper-"
    const val RELEASES = "$REPO/releases/latest"
    private const val API_LATEST = "https://api.github.com/repos/drakonaethernus-cyber/hyper-/releases/latest"
    private const val ATOM = "$REPO/releases.atom"
    private const val UA = "Hyper-Updater/1.0 (Android)"
    private const val EVERY = 60L * 60 * 1000

    private val TAG = Pattern.compile("releases/tag/([A-Za-z0-9._-]+)")
    private val APK_LINK = Pattern.compile("href=\"([^\"]+\\.apk)\"", Pattern.CASE_INSENSITIVE)

    fun due(context: Context): Boolean {
        val p = PrefsStore.prefs(context)
        return System.currentTimeMillis() - p.getLong("update.checked", 0L) > EVERY
    }

    fun currentVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (_: Exception) {
            "0"
        }
    }

    fun check(
        context: Context,
        current: String,
        cb: (version: String?, apkUrl: String?, failed: Boolean) -> Unit
    ) {
        checkDetailed(context, current) { res ->
            cb(res.version, res.apkUrl, res.failed)
        }
    }

    fun checkDetailed(
        context: Context,
        current: String,
        cb: (UpdateCheckResult) -> Unit
    ) {
        val ui = Handler(Looper.getMainLooper())
        val appCtx = context.applicationContext
        Thread {
            val base = baseVersion(current)
            var version: String? = null
            var apk: String? = null
            var notes = ""
            var releaseUrl = RELEASES
            var failed = true

            try {
                val apiMeta = fromGitHubApi()
                if (apiMeta != null) {
                    failed = false
                    val clean = apiMeta.tag.removePrefix("v").removePrefix("V").trim()
                    releaseUrl = apiMeta.htmlUrl.ifEmpty { RELEASES }
                    if (newer(clean, base) || sameAsTestBase(clean, current)) {
                        version = clean
                        apk = apiMeta.apkUrl ?: apkFor(apiMeta.tag)
                        notes = apiMeta.notes.trim()
                    }
                } else {
                    var tag = tagFromRedirect()
                    if (tag == null) tag = tagFromAtom()
                    if (tag != null) {
                        failed = false
                        val clean = tag.removePrefix("v").removePrefix("V").trim()
                        if (newer(clean, base) || sameAsTestBase(clean, current)) {
                            version = clean
                            apk = apkFor(tag)
                            releaseUrl = "$REPO/releases/tag/$tag"
                        }
                    }
                }
            } catch (_: Exception) {
            }

            if (!failed) {
                PrefsStore.prefs(appCtx).edit()
                    .putLong("update.checked", System.currentTimeMillis())
                    .apply()
            }

            val result = UpdateCheckResult(
                version = version,
                apkUrl = apk,
                notes = notes,
                releaseUrl = releaseUrl,
                failed = failed
            )
            ui.post {
                try {
                    cb(result)
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private data class ApiRelease(
        val tag: String,
        val apkUrl: String?,
        val notes: String,
        val htmlUrl: String
    )

    private fun fromGitHubApi(): ApiRelease? {
        val raw = get(API_LATEST, accept = "application/vnd.github+json") ?: return null
        return try {
            val obj = JSONObject(raw)
            val tag = obj.optString("tag_name", "").trim()
            if (tag.isEmpty()) return null
            val htmlUrl = obj.optString("html_url", "")
            val notes = obj.optString("body", "")
            var apkUrl: String? = null
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val dl = asset.optString("browser_download_url", "")
                    val low = dl.lowercase(Locale.US)
                    if (low.endsWith(".apk") && !low.contains("tube")) {
                        apkUrl = dl
                        break
                    }
                }
            }
            ApiRelease(tag = tag, apkUrl = apkUrl, notes = notes, htmlUrl = htmlUrl)
        } catch (_: Exception) {
            null
        }
    }

    private fun tagFromRedirect(): String? {
        var cn: HttpURLConnection? = null
        return try {
            var url = RELEASES
            for (i in 0 until 6) {
                cn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", UA)
                }
                val code = cn.responseCode
                if (code in 300..399) {
                    val loc = cn.getHeaderField("Location")
                    cn.disconnect()
                    cn = null
                    if (loc == null) return null
                    url = URL(URL(url), loc).toString()
                    continue
                }
                return if (code == 200) firstTag(url) else null
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    private fun tagFromAtom(): String? {
        val body = get(ATOM) ?: return null
        return firstTag(body)
    }

    private fun firstTag(text: String): String? {
        val m = TAG.matcher(text)
        return if (m.find()) m.group(1) else null
    }

    private fun apkFor(tag: String): String? {
        val body = get("$REPO/releases/expanded_assets/$tag") ?: return null
        val m = APK_LINK.matcher(body)
        while (m.find()) {
            var href = m.group(1) ?: continue
            if (href.lowercase(Locale.US).contains("tube")) continue
            if (href.startsWith("/")) href = "https://github.com$href"
            return href
        }
        return null
    }

    private fun get(url: String, accept: String? = null): String? {
        var cn: HttpURLConnection? = null
        return try {
            var u = url
            for (i in 0 until 6) {
                cn = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", UA)
                    if (!accept.isNullOrEmpty()) {
                        setRequestProperty("Accept", accept)
                    }
                }
                val code = cn.responseCode
                if (code in 300..399) {
                    val loc = cn.getHeaderField("Location")
                    cn.disconnect()
                    cn = null
                    if (loc == null) return null
                    u = URL(URL(u), loc).toString()
                    continue
                }
                if (code != 200) return null
                cn.inputStream.use { input ->
                    val bos = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var n: Int
                    while (input.read(buf).also { n = it } > 0) bos.write(buf, 0, n)
                    return bos.toString("UTF-8")
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    fun baseVersion(v: String?): String {
        if (v == null) return "0"
        val t = v.lowercase(Locale.US).indexOf("test")
        val base = (if (t > 0) v.substring(0, t) else v).trim()
        return base.ifEmpty { v }
    }

    fun sameAsTestBase(release: String?, current: String?): Boolean {
        if (current == null || release == null) return false
        if (!current.lowercase(Locale.US).contains("test")) return false
        return baseVersion(current).equals(release.trim(), ignoreCase = true)
    }

    fun newer(a: String, b: String): Boolean {
        val x = parts(a)
        val y = parts(b)
        val len = maxOf(x.size, y.size)
        for (i in 0 until len) {
            val p = if (i < x.size) x[i] else 0
            val q = if (i < y.size) y[i] else 0
            if (p != q) return p > q
        }
        return false
    }

    private fun parts(v: String?): IntArray {
        if (v == null) return IntArray(0)
        val clean = v.trim().replace(Regex("[^0-9.]"), "")
        if (clean.isEmpty()) return IntArray(0)
        val bits = clean.split(".")
        return IntArray(bits.size) { i ->
            bits[i].toIntOrNull() ?: 0
        }
    }
}

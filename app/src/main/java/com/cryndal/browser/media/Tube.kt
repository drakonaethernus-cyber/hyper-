/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.Trace
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.Random
import java.util.regex.Pattern

data class TubeStream(
    val url: String,
    val quality: String,
    val sizeText: String,
    val audioUrl: String
)

object Tube {
    private const val KEY = "AIzaSyA8eiZmM1FaDVjRy-df2KTyQ_vz_yYM39w"

    private const val ANDROID_UA =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
    private const val VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3 Build/SQ3A.220605.009.A1) gzip"
    private const val TS_UA =
        "com.google.android.youtube/1.9 (Linux; U; Android 11) gzip"

    private const val VOS_UA =
        "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; US)"
    private const val GAPIS = "https://youtubei.googleapis.com/youtubei/v1/"

    private const val IOS_UA =
        "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private const val MOB_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private const val COBALT_UA =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold"

    private val HOSTS = arrayOf(
        "https://api.piped.private.coffee",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.reallyaweso.me",
        "https://pipedapi.drgns.space"
    )
    private val INV_HOSTS = arrayOf(
        "https://inv.nadeko.net",
        "https://invidious.f5.si",
        "https://yewtu.be"
    )
    private const val INV_LIST = "https://api.invidious.io/instances.json?sort_by=health"

    private val V_PARAM = Pattern.compile("[?&]v=([A-Za-z0-9_-]{11})")
    private val SHORTS = Pattern.compile("/(?:shorts|embed|live|v)/([A-Za-z0-9_-]{11})")
    private val BARE = Pattern.compile("^[A-Za-z0-9_-]{11}$")
    private const val T_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    @Volatile
    var lastError: String = ""

    @Volatile
    private var visitorCache: String? = null

    @Volatile
    private var visionVisitorCache: String? = null

    private val goodLinks = HashMap<String, HashMap<Int, Pair<String, String>>>()
    private val scanned = HashSet<String>()

    fun friendlyError(): String {
        val e = lastError.lowercase(Locale.US)
        if ("bot" in e || "sign in" in e) {
            return "YouTube asked for a robot check. Try again later or on another network."
        }
        if (e.isEmpty()) return ""
        return "YouTube will not hand this video to another app. That happens with some music and licensed videos."
    }

    fun isYouTube(url: String?): Boolean {
        if (url == null) return false
        val u = url.lowercase(Locale.US)
        return "youtube.com" in u || "youtu.be" in u || "youtube-nocookie.com" in u
    }

    fun videoId(url: String?): String? {
        if (url == null) return null
        var u = url.trim()
        if (!isYouTube(u)) return null
        var m = V_PARAM.matcher(u)
        if (m.find()) return m.group(1)
        m = SHORTS.matcher(u)
        if (m.find()) return m.group(1)
        val q = u.indexOf('?')
        if (q > 0) u = u.substring(0, q)
        val h = u.indexOf('#')
        if (h > 0) u = u.substring(0, h)
        val tail = u.substring(u.lastIndexOf('/') + 1)
        return if (BARE.matcher(tail).matches()) tail else null
    }

    fun isBareId(id: String?): Boolean = !id.isNullOrEmpty() && BARE.matcher(id).matches()

    fun parsePlayerJson(resp: String?): List<TubeStream> = parsePlayer(resp, "WEBVIEW")

    fun resolve(id: String?): List<TubeStream> {
        val out = mutableListOf<TubeStream>()
        val unverified = mutableListOf<TubeStream>()
        lastError = ""
        if (id == null || id.length != 11) return out
        val deadline = System.currentTimeMillis() + 12000

        try {
            if (innertube(id, out, unverified)) return out
        } catch (_: Exception) {}

        for (host in HOSTS) {
            if (System.currentTimeMillis() > deadline) break
            if (tryPiped(host, id, out)) return out
        }
        for (host in INV_HOSTS) {
            if (System.currentTimeMillis() > deadline) break
            if (tryInvidious(host, id, out)) return out
        }
        if (System.currentTimeMillis() <= deadline) {
            for (host in invidiousFromList()) {
                if (System.currentTimeMillis() > deadline) break
                if (tryInvidious(host, id, out)) return out
            }
        }
        if (out.isEmpty() && unverified.isNotEmpty()) {
            out.addAll(unverified)
        }
        return out
    }

    private fun androidClient(visitor: String?): String =
        """{"clientName":"ANDROID","clientVersion":"20.10.38","androidSdkVersion":34,"osName":"Android","osVersion":"14","hl":"en","gl":"US","utcOffsetMinutes":0${if (visitor == null) "" else ""","visitorData":"$visitor""""}}"""

    private fun vrClient(): String =
        """{"clientName":"ANDROID_VR","clientVersion":"1.60.19","deviceMake":"Oculus","deviceModel":"Quest 3","osName":"Android","osVersion":"12","androidSdkVersion":32,"hl":"en","gl":"US","utcOffsetMinutes":0}"""

    private fun testsuiteClient(visitor: String?): String =
        """{"clientName":"ANDROID_TESTSUITE","clientVersion":"1.9","androidSdkVersion":30,"osName":"Android","osVersion":"11","hl":"en","gl":"US"${if (visitor == null) "" else ""","visitorData":"$visitor""""}}"""

    fun uaForUrl(url: String?): String {
        if (url == null) return ANDROID_UA
        return when {
            "c=VISIONOS" in url -> VOS_UA
            "c=ANDROID_VR" in url -> VR_UA
            "c=ANDROID_TESTSUITE" in url -> TS_UA
            "c=IOS" in url -> IOS_UA
            "c=MWEB" in url -> MOB_UA
            "c=WEB_EMBEDDED_PLAYER" in url -> WEB_UA
            "c=TVHTML5" in url -> COBALT_UA
            "c=WEB" in url -> WEB_UA
            else -> ANDROID_UA
        }
    }

    private fun quickVerify(url: String, ua: String): Boolean {
        if (url.isEmpty()) return false
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", ua)
                if ("c=MWEB" in url || "c=WEB" in url) {
                    setRequestProperty("Referer", "https://www.youtube.com/")
                }
                setRequestProperty("Range", "bytes=0-0")
            }
            val code = cn.responseCode
            code == 200 || code == 206
        } catch (_: Exception) {
            false
        } finally {
            cn?.disconnect()
        }
    }

    private fun innertube(
        id: String,
        out: MutableList<TubeStream>,
        unverified: MutableList<TubeStream>
    ): Boolean {
        val vos = playerVisionOs(id)
        if (vos.isNotEmpty()) {
            val top = vos[0]
            if (quickVerify(top.url, VOS_UA)) {
                out.addAll(vos)
                addProgressiveFallback(id, out)
                return true
            }
            unverified.addAll(vos)
        }
        val vd = visitorData()
        val iosClient = """{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}"""
        val mwebClient = """{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"${if (vd == null) "" else ""","visitorData":"$vd""""}}"""
        val webEmbedClient = """{"clientName":"WEB_EMBEDDED_PLAYER","clientVersion":"1.20250310.01.00","clientScreen":"EMBED","hl":"en","gl":"US"}"""
        val tvEmbedClient = """{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","clientScreen":"EMBED","hl":"en","gl":"US"}"""
        val clients = arrayOf(
            arrayOf(androidClient(vd), "3", "20.10.38", ANDROID_UA, null),
            arrayOf(vrClient(), "28", "1.60.19", VR_UA, null),
            arrayOf(iosClient, "5", "20.10.4", IOS_UA, null),
            arrayOf(webEmbedClient, "56", "1.20250310.01.00", WEB_UA, """"thirdParty":{"embedUrl":"https://www.youtube.com/"}"""),
            arrayOf(tvEmbedClient, "85", "2.0", COBALT_UA, """"thirdParty":{"embedUrl":"https://www.youtube.com/"}"""),
            arrayOf(testsuiteClient(vd), "30", "1.9", TS_UA, null),
            arrayOf(mwebClient, "2", "2.20250312.01.00", MOB_UA, null)
        )
        for (c in clients) {
            val got = player(id, c[0]!!, c[1]!!, c[2]!!, c[3]!!, c[4])
            if (got.isEmpty()) continue
            if (quickVerify(got[0].url, c[3]!!)) {
                out.addAll(got)
                return true
            }
            if (unverified.isEmpty()) unverified.addAll(got)
        }
        return false
    }

    fun resolveClient(id: String?, which: Int): List<TubeStream> {
        val out = mutableListOf<TubeStream>()
        if (id == null || id.length != 11) return out
        if (which == 0) {
            try { out.addAll(playerVisionOs(id)) } catch (_: Exception) {}
            if (out.isNotEmpty()) return out
        }
        val vd = visitorData()
        val iosClient = """{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}"""
        val clients = arrayOf(
            arrayOf(androidClient(vd), "3", "20.10.38", ANDROID_UA),
            arrayOf(vrClient(), "28", "1.60.19", VR_UA),
            arrayOf(iosClient, "5", "20.10.4", IOS_UA),
            arrayOf(testsuiteClient(vd), "30", "1.9", TS_UA)
        )
        val c = clients[(which - 1).coerceIn(0, clients.size - 1)]
        try { out.addAll(player(id, c[0], c[1], c[2], c[3])) } catch (_: Exception) {}
        return out
    }

    private fun addProgressiveFallback(id: String, out: MutableList<TubeStream>) {
        try {
            var lowest = Int.MAX_VALUE
            for (r in out) {
                val rk = rank(r.quality)
                if (rk in 1 until lowest) lowest = rk
            }
            val vd = visitorData()
            for (r in player(id, androidClient(vd), "3", "20.10.38", ANDROID_UA)) {
                if (r.audioUrl.isNotEmpty()) continue
                val rk = rank(r.quality)
                if (rk <= 0 || rk >= lowest) continue
                out.add(r)
            }
        } catch (_: Exception) {}
    }

    private fun visitorData(): String? {
        visitorCache?.let { return it.ifEmpty { null } }
        visitorCache = ""
        val resp = post(
            "https://www.youtube.com/youtubei/v1/visitor_id?key=$KEY",
            """{"context":{"client":${androidClient(null)}}}""",
            ANDROID_UA, "3", "20.10.38"
        ) ?: return null
        try {
            val o = JSONObject(resp)
            var vd = o.optJSONObject("responseContext")?.optString("visitorData", "").orEmpty()
            if (vd.isEmpty()) vd = o.optString("visitorData", "")
            if (vd.isNotEmpty()) visitorCache = vd
        } catch (_: Exception) {}
        return visitorCache?.ifEmpty { null }
    }

    private fun player(
        id: String,
        clientJson: String,
        clientName: String,
        clientVersion: String,
        ua: String,
        extraCtx: String? = null
    ): List<TubeStream> {
        val extra = if (extraCtx.isNullOrEmpty()) "" else ",$extraCtx"
        val body =
            """{"context":{"client":$clientJson,"user":{"lockedSafetyMode":false},"request":{"useSsl":true}$extra},"videoId":"$id","contentCheckOk":true,"racyCheckOk":true}"""
        val resp = post(
            "https://www.youtube.com/youtubei/v1/player?key=$KEY",
            body, ua, clientName, clientVersion
        )
        return parsePlayer(resp, clientName)
    }

    private fun parsePlayer(resp: String?, clientName: String): List<TubeStream> {
        val found = mutableListOf<TubeStream>()
        if (resp == null) return found
        try {
            val o = JSONObject(resp)
            val status = o.optJSONObject("playabilityStatus")
            if (status != null && status.optString("status") != "OK") {
                val reason = status.optString("reason", "")
                if (reason.isNotEmpty()) lastError = reason
                Trace.w("tube", "client $clientName status=${status.optString("status")} reason=$reason")
                return found
            }
            val sd = o.optJSONObject("streamingData") ?: return found

            var audio: String? = null
            var audioLen = 0L
            val adaptive = sd.optJSONArray("adaptiveFormats")
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    if (!f.optString("mimeType", "").startsWith("audio/mp4")) continue
                    val u = f.optString("url", "")
                    if (u.isEmpty()) continue
                    val len = f.optLong("contentLength", 0L)
                    if (audio == null || f.optInt("itag", 0) == 140) {
                        audio = u
                        audioLen = len
                        if (f.optInt("itag", 0) == 140) break
                    }
                }
            }

            val fm = sd.optJSONArray("formats")
            if (fm != null) {
                for (i in 0 until fm.length()) {
                    val f = fm.optJSONObject(i) ?: continue
                    val u = f.optString("url", "")
                    if (u.isEmpty()) continue
                    if (!f.optString("mimeType", "").startsWith("video/mp4")) continue
                    val q = f.optString("qualityLabel", "360p")
                    found.add(TubeStream(u, cleanQuality(q), sizeText(f.optLong("contentLength", 0L)), ""))
                }
            }

            if (adaptive != null && audio != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType", "")
                    if (!mime.startsWith("video/mp4") || "avc1" !in mime) continue
                    val h = f.optInt("height", 0)
                    var label = f.optString("qualityLabel", "")
                    val okHeight = if (rank(label) > 0) rank(label) >= 360 else h >= 360
                    if (!okHeight) continue
                    val u = f.optString("url", "")
                    if (u.isEmpty()) continue
                    val len = f.optLong("contentLength", 0L)
                    if (label.isEmpty()) label = "${h}p"
                    found.add(TubeStream(u, cleanQuality(label), sizeText(len + audioLen), audio))
                }
            }

            if (found.isEmpty()) return found
            found.sortByDescending { rank(it.quality) }
            val trimmed = mutableListOf<TubeStream>()
            val seen = HashSet<String>()
            for (f in found) {
                if (seen.add(f.quality)) {
                    trimmed.add(f)
                    if (trimmed.size >= 5) break
                }
            }
            return trimmed
        } catch (_: Exception) {
            return found
        }
    }

    private fun visionClient(visitor: String?): String =
        """{"clientName":"VISIONOS","clientVersion":"1.04","clientScreen":"WATCH","platform":"MOBILE","deviceMake":"Apple","deviceModel":"RealityDevice17,1","osName":"visionOS","osVersion":"26.6.0.23O770","hl":"en","gl":"US","utcOffsetMinutes":0${if (visitor == null) "" else ""","visitorData":"$visitor""""}}"""

    private fun visionCtx(visitor: String?): String =
        """{"client":${visionClient(visitor)},"request":{"internalExperimentFlags":[],"useSsl":true},"user":{"lockedSafetyMode":false}}"""

    private fun visionVisitor(fresh: Boolean): String? {
        if (!fresh) visionVisitorCache?.let { return it.ifEmpty { null } }
        visionVisitorCache = ""
        val resp = postGapis(
            "${GAPIS}visitor_id?prettyPrint=false",
            """{"context":${visionCtx(null)}}"""
        ) ?: return null
        try {
            val ctx = JSONObject(resp).optJSONObject("responseContext")
            val vd = ctx?.optString("visitorData", "").orEmpty()
            if (vd.isNotEmpty()) visionVisitorCache = vd
        } catch (_: Exception) {}
        return visionVisitorCache?.ifEmpty { null }
    }

    private fun tParam(): String {
        val r = Random()
        return buildString(12) {
            repeat(12) { append(T_ALPHABET[r.nextInt(T_ALPHABET.length)]) }
        }
    }

    private fun playerVisionOs(id: String): List<TubeStream> {
        for (tryNo in 0 until 2) {
            val vd = visionVisitor(tryNo > 0) ?: return emptyList()
            val body =
                """{"context":${visionCtx(vd)},"videoId":"$id","contentCheckOk":true,"racyCheckOk":true}"""
            val resp = postGapis("${GAPIS}player?prettyPrint=false&t=${tParam()}&id=$id", body)
                ?: return emptyList()
            val got = parsePlayer(resp, "101")
            if (got.isNotEmpty()) return got
            val e = lastError.lowercase(Locale.US)
            if ("bot" !in e && "sign in" !in e) return got
        }
        return emptyList()
    }

    private fun postGapis(url: String, body: String): String? {
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 9000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", VOS_UA)
                setRequestProperty("X-Goog-Api-Format-Version", "2")
            }
            cn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = cn.responseCode
            if (code !in 200..299) return null
            BufferedReader(InputStreamReader(cn.inputStream, Charsets.UTF_8)).use { r ->
                val sb = StringBuilder()
                val buf = CharArray(16384)
                var n: Int
                while (r.read(buf).also { n = it } > 0) {
                    sb.append(buf, 0, n)
                    if (sb.length > 8000000) break
                }
                sb.toString().ifEmpty { null }
            }
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    private fun post(
        url: String,
        body: String,
        ua: String,
        clientName: String,
        clientVersion: String
    ): String? {
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 5000
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", ua)
                setRequestProperty("X-YouTube-Client-Name", clientName)
                setRequestProperty("X-YouTube-Client-Version", clientVersion)
            }
            cn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (cn.responseCode !in 200..299) return null
            BufferedReader(InputStreamReader(cn.inputStream, Charsets.UTF_8)).use { r ->
                val sb = StringBuilder()
                val buf = CharArray(16384)
                var n: Int
                while (r.read(buf).also { n = it } > 0) {
                    sb.append(buf, 0, n)
                    if (sb.length > 8000000) break
                }
                sb.toString().ifEmpty { null }
            }
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    private fun tryPiped(host: String, id: String, out: MutableList<TubeStream>): Boolean {
        val body = get("$host/streams/${URLEncoder.encode(id, "UTF-8")}") ?: return false
        return addPiped(body, out)
    }

    private fun tryInvidious(host: String, id: String, out: MutableList<TubeStream>): Boolean {
        val body = get("$host/api/v1/videos/${URLEncoder.encode(id, "UTF-8")}?fields=title,formatStreams")
            ?: return false
        return addInvidious(body, out)
    }

    private fun invidiousFromList(): List<String> {
        val hosts = mutableListOf<String>()
        try {
            val body = get(INV_LIST) ?: return hosts
            val arr = JSONArray(body)
            var i = 0
            while (i < arr.length() && hosts.size < 4) {
                val pair = arr.optJSONArray(i)
                val info = pair?.optJSONObject(1)
                if (info != null && info.optBoolean("api", false)) {
                    val uri = info.optString("uri", "")
                    if (uri.length > 8) hosts.add(uri.trimEnd('/'))
                }
                i++
            }
        } catch (_: Exception) {}
        return hosts
    }

    private fun addPiped(body: String, out: MutableList<TubeStream>): Boolean {
        return try {
            val o = JSONObject(body)
            if (o.has("error") && !o.isNull("error")) return false
            val arr = o.optJSONArray("videoStreams") ?: return false
            val found = mutableListOf<TubeStream>()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                if (s.optBoolean("videoOnly", true)) continue
                val url = s.optString("url", "")
                val mime = s.optString("mimeType", "")
                if (url.isEmpty() || !mime.startsWith("video/mp4") || !downloadable(url)) continue
                val q = s.optString("quality", "").ifEmpty { s.optString("qualityLabel", "") }
                val len = try { s.optLong("contentLength", 0L) } catch (_: Exception) { 0L }
                found.add(TubeStream(url, cleanQuality(q), if (len > 0) sizeText(len) else "", ""))
            }
            finish(found, out)
        } catch (_: Exception) {
            false
        }
    }

    private fun addInvidious(body: String, out: MutableList<TubeStream>): Boolean {
        return try {
            val o = JSONObject(body)
            val arr = o.optJSONArray("formatStreams") ?: return false
            val found = mutableListOf<TubeStream>()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val url = s.optString("url", "")
                val type = s.optString("container", s.optString("type", ""))
                if (url.isEmpty() || !downloadable(url) || "webm" in type.lowercase(Locale.US)) continue
                val q = s.optString("qualityLabel", s.optString("resolution", ""))
                found.add(TubeStream(url, cleanQuality(q), "", ""))
            }
            finish(found, out)
        } catch (_: Exception) {
            false
        }
    }

    private fun finish(found: MutableList<TubeStream>, out: MutableList<TubeStream>): Boolean {
        if (found.isEmpty()) return false
        found.sortByDescending { rank(it.quality) }
        val seen = HashSet<String>()
        for (f in found) {
            if (seen.add(f.quality)) {
                out.add(f)
                if (out.size >= 6) break
            }
        }
        return out.isNotEmpty()
    }

    private fun downloadable(url: String): Boolean {
        return try {
            val host = URI.create(url).host?.lowercase(Locale.US) ?: return false
            host.endsWith("googlevideo.com") || "piped" in host || "invidious" in host || host.endsWith("youtube.com")
        } catch (_: Exception) {
            false
        }
    }

    private fun rank(q: String?): Int {
        if (q == null) return 0
        val digits = q.replace(Regex("[^0-9]"), "")
        if (digits.isEmpty()) return 0
        return digits.take(4).toIntOrNull() ?: 0
    }

    private fun cleanQuality(q: String?): String {
        if (q.isNullOrEmpty()) return Lang.t("ভিডিও")
        val s = q.replace("p60", "p").replace("p30", "p").replace("p25", "p").trim()
        return if (s.length > 14) s.substring(0, 14) else s
    }

    private fun sizeText(bytes: Long): String {
        if (bytes <= 0) return ""
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
    }

    private fun get(url: String): String? {
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 4000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Hyper/1.1")
            }
            if (cn.responseCode !in 200..299) return null
            BufferedReader(InputStreamReader(cn.inputStream, Charsets.UTF_8)).use { r ->
                val sb = StringBuilder()
                var guard = 0
                var line: String?
                while (r.readLine().also { line = it } != null && guard++ < 4000) sb.append(line)
                sb.toString().ifEmpty { null }
            }
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    fun goodLink(id: String?, itag: Int): Pair<String, String>? {
        if (id == null) return null
        synchronized(goodLinks) {
            return goodLinks[id]?.get(itag)
        }
    }

    fun scanClients(id: String?) {
        if (id == null || id.length != 11) return
        synchronized(scanned) {
            if (!scanned.add(id)) return
        }
        Thread {
            try { scan(id) } catch (_: Exception) {}
        }.start()
    }

    private fun scan(id: String) {
        val vd = visitorData()
        val clients = arrayOf(
            arrayOf(androidClient(vd), "3", "20.10.38", ANDROID_UA, null),
            arrayOf(
                """{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","hl":"en","gl":"US"}""",
                "5", "20.10.4", IOS_UA, null
            ),
            arrayOf(
                """{"clientName":"MWEB","clientVersion":"2.20250312.01.00","hl":"en","gl":"US"${if (vd == null) "" else ""","visitorData":"$vd""""}}""",
                "2", "2.20250312.01.00", MOB_UA, null
            ),
            arrayOf(
                """{"clientName":"WEB_EMBEDDED_PLAYER","clientVersion":"1.20250310.01.00","clientScreen":"EMBED","hl":"en","gl":"US"}""",
                "56", "1.20250310.01.00", WEB_UA, """"thirdParty":{"embedUrl":"https://www.youtube.com/"}"""
            ),
            arrayOf(
                """{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","clientScreen":"EMBED","hl":"en","gl":"US"}""",
                "85", "2.0", COBALT_UA, """"thirdParty":{"embedUrl":"https://www.youtube.com/"}"""
            ),
            arrayOf(
                """{"clientName":"TVHTML5","clientVersion":"7.20250312.16.00","hl":"en","gl":"US"}""",
                "7", "7.20250312.16.00", COBALT_UA, null
            )
        )
        val best = HashMap<Int, Pair<String, String>>()
        for (c in clients) {
            val got = try {
                player(id, c[0]!!, c[1]!!, c[2]!!, c[3]!!, c[4])
            } catch (_: Exception) {
                continue
            }
            if (got.isEmpty()) continue
            val top = got[0]
            val size = Muxer.sizeOf(top.sizeText)
            val code = deepProbe(top.url, c[3]!!, size)
            if (code == 206) {
                for (r in got) {
                    val v = itagOf(r.url)
                    val a = itagOf(r.audioUrl)
                    if (v > 0) best[v] = r.url to c[3]!!
                    if (a > 0) best[a] = r.audioUrl to c[3]!!
                }
            }
        }
        synchronized(goodLinks) { goodLinks[id] = best }
    }

    private fun deepProbe(url: String, ua: String, size: Long): Int {
        if (url.isEmpty() || size <= 0) return 0
        val off = (size * 0.6).toLong()
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Range", "bytes=$off-$off")
            }
            cn.responseCode
        } catch (_: Exception) {
            -1
        } finally {
            cn?.disconnect()
        }
    }

    fun itagOf(url: String?): Int {
        if (url == null) return 0
        val i = url.indexOf("itag=")
        if (i < 0) return 0
        var j = i + 5
        while (j < url.length && url[j].isDigit()) j++
        return if (j > i + 5) url.substring(i + 5, j).toIntOrNull() ?: 0 else 0
    }
}

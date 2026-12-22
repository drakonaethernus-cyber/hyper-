/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.extensions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import com.cryndal.browser.core.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

enum class RunAtPhase {
    DOCUMENT_START,
    DOCUMENT_END,
    DOCUMENT_IDLE
}

data class BuiltInAddon(
    val id: String,
    val nameBn: String,
    val nameEn: String,
    val descBn: String,
    val descEn: String,
    val category: String,
    val defaultEnabled: Boolean,
    val matchPatterns: List<String>,
    val runAt: RunAtPhase = RunAtPhase.DOCUMENT_END
)

data class UserScriptEntry(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val matches: List<String>,
    val excludes: List<String>,
    val grants: List<String>,
    val runAt: RunAtPhase,
    val sourceUrl: String,
    val code: String,
    val enabled: Boolean,
    val isChromeContentAddon: Boolean = false,
    val cssCode: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class PendingScriptInstall(
    val sourceUrl: String,
    val rawCode: String,
    val parsed: UserScriptEntry
)

object ExtensionsEngine {
    private const val PREFS_NAME = "cryndal_extensions"
    private const val KEY_ADDONS = "enabled_addons_v1"
    private const val KEY_USERSCRIPTS = "userscripts_v1"
    private const val KEY_GM_PREFIX = "gm_val_"
    private const val MAX_SCRIPT_CHARS = 512 * 1024

    val builtInAddons: List<BuiltInAddon> = listOf(
        BuiltInAddon(
            id = "cookie_blocker",
            nameBn = "কুকি ব্যানার অটো-রিজেক্ট",
            nameEn = "Cookie Banner Auto-Reject",
            descBn = "ওয়েবসাইটের বিরক্তিকর কুকি পপ-আপ ও কনসেন্ট ব্যানার স্বয়ংক্রিয়ভাবে বন্ধ বা রিজেক্ট করে।",
            descEn = "Automatically rejects or dismisses annoying cookie consent banners.",
            category = "Privacy",
            defaultEnabled = true,
            matchPatterns = listOf("*://*/*")
        ),
        BuiltInAddon(
            id = "yt_skip",
            nameBn = "YouTube অ্যাড ও স্পনসর স্কিপার",
            nameEn = "YouTube Ad & Sponsor Skipper",
            descBn = "YouTube-এর স্কিপ অ্যাড অটো-ক্লিক করে এবং SponsorBlock দিয়ে ভিডিওর স্পনসর অংশ স্কিপ করে।",
            descEn = "Auto-clicks Skip Ad and skips SponsorBlock segments on YouTube.",
            category = "YouTube",
            defaultEnabled = true,
            matchPatterns = listOf("*://*.youtube.com/*", "*://youtube.com/*", "*://m.youtube.com/*")
        ),
        BuiltInAddon(
            id = "yt_dislike",
            nameBn = "Return YouTube Dislike",
            nameEn = "Return YouTube Dislike",
            descBn = "YouTube ভিডিওতে ডিসলাইক সংখ্যা ফিরিয়ে আনে (ReturnYouTubeDislike API থেকে)।",
            descEn = "Restores dislike counts on YouTube videos using the RYD public API.",
            category = "YouTube",
            defaultEnabled = false,
            matchPatterns = listOf("*://*.youtube.com/*", "*://m.youtube.com/*")
        ),
        BuiltInAddon(
            id = "redirect_clean",
            nameBn = "ট্র্যাকিং ও রিডাইরেক্ট ক্লিনার",
            nameEn = "Tracking & Redirect Cleaner",
            descBn = "লিংকের utm/fbclid/gclid ট্র্যাকিং বাদ দেয় এবং Facebook/Google রিডাইরেক্ট র‍্যাপার বাইপাস করে।",
            descEn = "Strips utm/fbclid tracking tags and unwraps Facebook/Google redirect links.",
            category = "Privacy",
            defaultEnabled = true,
            matchPatterns = listOf("*://*/*")
        ),
        BuiltInAddon(
            id = "unlock_copy",
            nameBn = "কপি, সিলেক্ট ও পেস্ট আনলক",
            nameEn = "Unlock Copy, Select & Paste",
            descBn = "যেসব সাইট লেখা কপি, সিলেক্ট বা লং-প্রেস বন্ধ রাখে, সেখানে তা আনলক করে।",
            descEn = "Re-enables text selection, copying, pasting and context menus on locked sites.",
            category = "Utility",
            defaultEnabled = false,
            matchPatterns = listOf("*://*/*")
        ),
        BuiltInAddon(
            id = "anti_overlay",
            nameBn = "অ্যাপ প্রোমো ও পপ-আপ রিমুভার",
            nameEn = "App Promo & Overlay Remover",
            descBn = "\"Open in App\" ব্যানার, স্ক্রল লক ও জোরপূর্বক পপ-আপ ওভারলে সরিয়ে দেয়।",
            descEn = "Removes sticky 'Open in App' prompts, scroll locks and nuisance overlays.",
            category = "Annoyances",
            defaultEnabled = false,
            matchPatterns = listOf("*://*/*")
        ),
        BuiltInAddon(
            id = "yt_enhancer",
            nameBn = "YouTube ব্যাকগ্রাউন্ড ও স্পিড (4x)",
            nameEn = "YouTube Background & 4x Speed",
            descBn = "ট্যাব বদলালেও YouTube প্লেব্যাক চালু রাখে এবং 2.5x–4x ভিডিও স্পিড বাটন যোগ করে।",
            descEn = "Prevents pause on tab switch and adds quick 1x–4x speed pills on videos.",
            category = "YouTube",
            defaultEnabled = false,
            matchPatterns = listOf("*://*.youtube.com/*", "*://m.youtube.com/*")
        ),
        BuiltInAddon(
            id = "dev_enhancer",
            nameBn = "GitHub ও কোড ভিউ এনহ্যান্সার",
            nameEn = "GitHub & Code Enhancer",
            descBn = "GitHub, StackOverflow ও ডক্স সাইটে ১-ক্লিক কোড কপি বাটন ও পরিষ্কার স্ক্রল যোগ করে।",
            descEn = "Adds crisp code copy helpers and horizontal scroll polish on developer sites.",
            category = "Developer",
            defaultEnabled = false,
            matchPatterns = listOf("*://github.com/*", "*://*.github.com/*", "*://stackoverflow.com/*", "*://*.stackexchange.com/*")
        ),
        BuiltInAddon(
            id = "amoled_boost",
            nameBn = "AMOLED পিওর ব্ল্যাক বুস্টার",
            nameEn = "AMOLED Pure Black Booster",
            descBn = "ডার্ক সাইটগুলোর ব্যাকগ্রাউন্ড আরও গভীর পিওর কালো (#000000) করে ব্যাটারি সাশ্রয় করে।",
            descEn = "Turns dark-themed pages into true OLED pure black to save battery.",
            category = "Appearance",
            defaultEnabled = false,
            matchPatterns = listOf("*://*/*")
        ),
        BuiltInAddon(
            id = "auto_pager",
            nameBn = "স্মার্ট রিডিং স্পেসিং",
            nameEn = "Comfortable Reading Typography",
            descBn = "আর্টিকেল ও ব্লগ সাইটের লেখার লাইন-হাইট ও প্রস্থ মোবাইলে পড়ার উপযোগী করে।",
            descEn = "Improves article typography, line spacing and mobile reading comfort.",
            category = "Appearance",
            defaultEnabled = false,
            matchPatterns = listOf("*://*/*")
        )
    )

    private val _enabledAddons = MutableStateFlow<Set<String>>(emptySet())
    val enabledAddons: StateFlow<Set<String>> = _enabledAddons.asStateFlow()

    private val _userScripts = MutableStateFlow<List<UserScriptEntry>>(emptyList())
    val userScripts: StateFlow<List<UserScriptEntry>> = _userScripts.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val addonSet = if (p.contains(KEY_ADDONS)) {
                p.getStringSet(KEY_ADDONS, emptySet())?.toSet() ?: emptySet()
            } else {
                val defaults = builtInAddons.filter { it.defaultEnabled }.map { it.id }.toSet()
                p.edit().putStringSet(KEY_ADDONS, defaults).apply()
                defaults
            }
            _enabledAddons.value = addonSet
            _userScripts.value = loadUserScriptsFromPrefs(p)
            initialized = true
        }
    }

    fun reload(context: Context) {
        val p = prefs(context)
        val addonSet = if (p.contains(KEY_ADDONS)) {
            p.getStringSet(KEY_ADDONS, emptySet())?.toSet() ?: emptySet()
        } else {
            builtInAddons.filter { it.defaultEnabled }.map { it.id }.toSet()
        }
        _enabledAddons.value = addonSet
        _userScripts.value = loadUserScriptsFromPrefs(p)
        initialized = true
    }

    fun exportBackupJson(context: Context): JSONObject {
        init(context)
        val p = prefs(context)
        val root = JSONObject()
        root.put("addons", JSONArray(_enabledAddons.value.toList()))
        root.put("scripts", p.getString(KEY_USERSCRIPTS, "[]") ?: "[]")
        val gmObj = JSONObject()
        for ((k, v) in p.all) {
            if (k.startsWith(KEY_GM_PREFIX) && v is String) {
                gmObj.put(k, v)
            }
        }
        root.put("gm", gmObj)
        return root
    }

    fun restoreBackupJson(context: Context, root: JSONObject?) {
        if (root == null) return
        val p = prefs(context)
        val ed = p.edit()
        root.optJSONArray("addons")?.let { arr ->
            val set = HashSet<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "")
                if (id.isNotEmpty()) set.add(id)
            }
            ed.putStringSet(KEY_ADDONS, set)
        }
        val scriptsRaw = root.optString("scripts", "")
        if (scriptsRaw.isNotEmpty()) {
            ed.putString(KEY_USERSCRIPTS, scriptsRaw)
        }
        root.optJSONObject("gm")?.let { gmObj ->
            val keys = gmObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k.startsWith(KEY_GM_PREFIX)) {
                    ed.putString(k, gmObj.optString(k, ""))
                }
            }
        }
        ed.commit()
        reload(context)
    }

    fun toggleAddon(context: Context, addonId: String, enabled: Boolean) {
        init(context)
        val next = _enabledAddons.value.toMutableSet()
        if (enabled) next.add(addonId) else next.remove(addonId)
        _enabledAddons.value = next
        prefs(context).edit().putStringSet(KEY_ADDONS, next).apply()
    }

    fun addOrUpdateUserScript(context: Context, entry: UserScriptEntry) {
        init(context)
        val current = _userScripts.value.toMutableList()
        val idx = current.indexOfFirst { it.id == entry.id || (entry.sourceUrl.isNotEmpty() && it.sourceUrl == entry.sourceUrl) }
        val normalized = if (idx >= 0) {
            entry.copy(id = current[idx].id, updatedAt = System.currentTimeMillis())
        } else {
            entry.copy(updatedAt = System.currentTimeMillis())
        }
        if (idx >= 0) current[idx] = normalized else current.add(0, normalized)
        saveUserScripts(context, current)
    }

    fun toggleUserScript(context: Context, id: String, enabled: Boolean) {
        init(context)
        val next = _userScripts.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        saveUserScripts(context, next)
    }

    fun deleteUserScript(context: Context, id: String) {
        init(context)
        val next = _userScripts.value.filterNot { it.id == id }
        saveUserScripts(context, next)
        prefs(context).edit().remove("$KEY_GM_PREFIX$id").apply()
    }

    fun activeCount(context: Context): Int {
        init(context)
        return _enabledAddons.value.size + _userScripts.value.count { it.enabled }
    }

    fun looksLikeUserScriptUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)
        return clean.endsWith(".user.js")
    }

    fun parseUserScript(rawCode: String, sourceUrl: String = ""): UserScriptEntry {
        val clipped = if (rawCode.length > MAX_SCRIPT_CHARS) rawCode.substring(0, MAX_SCRIPT_CHARS) else rawCode
        var name = ""
        var version = "1.0"
        var author = ""
        var description = ""
        val matches = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        val grants = mutableListOf<String>()
        var runAt = RunAtPhase.DOCUMENT_END

        val headerMatch = Regex("""//\s*==UserScript==([\s\S]*?)//\s*==/UserScript==""").find(clipped)
        val header = headerMatch?.groupValues?.getOrNull(1).orEmpty()
        if (header.isNotEmpty()) {
            val lineRegex = Regex("""^\s*//\s*@([A-Za-z0-9_-]+)\s+(.*)$""", RegexOption.MULTILINE)
            lineRegex.findAll(header).forEach { m ->
                val key = m.groupValues[1].lowercase(Locale.ROOT)
                val value = m.groupValues[2].trim()
                if (value.isEmpty()) return@forEach
                when (key) {
                    "name" -> if (name.isEmpty()) name = value
                    "version" -> version = value
                    "author" -> if (author.isEmpty()) author = value
                    "description" -> if (description.isEmpty()) description = value
                    "match", "include" -> matches.add(value)
                    "exclude", "exclude-match" -> excludes.add(value)
                    "grant" -> grants.add(value)
                    "run-at" -> {
                        runAt = when (value.lowercase(Locale.ROOT)) {
                            "document-start" -> RunAtPhase.DOCUMENT_START
                            "document-idle" -> RunAtPhase.DOCUMENT_IDLE
                            else -> RunAtPhase.DOCUMENT_END
                        }
                    }
                }
            }
        }
        if (name.isEmpty()) {
            val fromUrl = sourceUrl.substringAfterLast('/').substringBefore('?').removeSuffix(".user.js")
            name = fromUrl.ifBlank { "Custom Userscript" }
        }
        if (matches.isEmpty()) {
            matches.add("*://*/*")
        }
        return UserScriptEntry(
            id = UUID.randomUUID().toString(),
            name = name,
            version = version,
            author = author,
            description = description,
            matches = matches.distinct(),
            excludes = excludes.distinct(),
            grants = grants.distinct(),
            runAt = runAt,
            sourceUrl = sourceUrl,
            code = clipped,
            enabled = true
        )
    }

    fun parseChromeZipExtension(input: InputStream, fileName: String = "extension.zip"): Result<UserScriptEntry> {
        return try {
            val files = LinkedHashMap<String, String>()
            var total = 0
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val cleanName = entry.name.trimStart('/')
                        if (cleanName == "manifest.json" ||
                            cleanName.endsWith(".js", ignoreCase = true) ||
                            cleanName.endsWith(".css", ignoreCase = true)
                        ) {
                            val buf = ByteArrayOutputStream()
                            val tmp = ByteArray(4096)
                            var n: Int
                            while (zis.read(tmp).also { n = it } != -1) {
                                total += n
                                if (total > MAX_SCRIPT_CHARS * 2) break
                                buf.write(tmp, 0, n)
                            }
                            files[cleanName] = String(buf.toByteArray(), StandardCharsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // Support zips where files are nested inside one top-level folder
            val manifestEntry = files.entries.firstOrNull {
                it.key == "manifest.json" || it.key.endsWith("/manifest.json")
            } ?: return Result.failure(IllegalArgumentException("No manifest.json found in zip"))

            val prefix = manifestEntry.key.removeSuffix("manifest.json")
            val manifest = JSONObject(manifestEntry.value)
            val extName = manifest.optString("name", fileName.removeSuffix(".zip")).ifBlank { "Web Extension" }
            val extVer = manifest.optString("version", "1.0")
            val extDesc = manifest.optString("description", "")
            val extAuthor = manifest.optString("author", "")

            val contentScripts = manifest.optJSONArray("content_scripts")
            if (contentScripts == null || contentScripts.length() == 0) {
                return Result.failure(
                    IllegalStateException("This extension uses background/native browser APIs without page content_scripts, which Android WebView does not support.")
                )
            }

            val allMatches = mutableListOf<String>()
            val allExcludes = mutableListOf<String>()
            val jsBuilder = StringBuilder()
            val cssBuilder = StringBuilder()
            var runAt = RunAtPhase.DOCUMENT_END

            for (i in 0 until contentScripts.length()) {
                val cs = contentScripts.optJSONObject(i) ?: continue
                cs.optJSONArray("matches")?.let { arr ->
                    for (j in 0 until arr.length()) allMatches.add(arr.optString(j))
                }
                cs.optJSONArray("exclude_matches")?.let { arr ->
                    for (j in 0 until arr.length()) allExcludes.add(arr.optString(j))
                }
                when (cs.optString("run_at", "")) {
                    "document_start" -> runAt = RunAtPhase.DOCUMENT_START
                    "document_idle" -> runAt = RunAtPhase.DOCUMENT_IDLE
                }
                cs.optJSONArray("js")?.let { jsArr ->
                    for (j in 0 until jsArr.length()) {
                        val rel = jsArr.optString(j).trimStart('/')
                        val content = files["$prefix$rel"] ?: files[rel] ?: continue
                        jsBuilder.append("\n;(function(){\n").append(content).append("\n})();\n")
                    }
                }
                cs.optJSONArray("css")?.let { cssArr ->
                    for (j in 0 until cssArr.length()) {
                        val rel = cssArr.optString(j).trimStart('/')
                        val content = files["$prefix$rel"] ?: files[rel] ?: continue
                        cssBuilder.append("\n").append(content).append("\n")
                    }
                }
            }

            if (jsBuilder.isEmpty() && cssBuilder.isEmpty()) {
                return Result.failure(IllegalStateException("No injectable JS or CSS scripts found in manifest content_scripts."))
            }

            Result.success(
                UserScriptEntry(
                    id = UUID.randomUUID().toString(),
                    name = extName,
                    version = extVer,
                    author = extAuthor,
                    description = extDesc,
                    matches = allMatches.filter { it.isNotBlank() }.distinct().ifEmpty { listOf("*://*/*") },
                    excludes = allExcludes.filter { it.isNotBlank() }.distinct(),
                    grants = listOf("chrome.storage", "chrome.runtime"),
                    runAt = runAt,
                    sourceUrl = "",
                    code = jsBuilder.toString(),
                    enabled = true,
                    isChromeContentAddon = true,
                    cssCode = cssBuilder.toString()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun attachBridge(webView: WebView, onOpenNewTab: (String) -> Unit) {
        val ctx = webView.context.applicationContext
        init(ctx)
        webView.addJavascriptInterface(
            HyperExtBridge(ctx, webView, onOpenNewTab),
            "__HyperExtBridge"
        )
    }

    fun injectForPhase(context: Context, webView: WebView, url: String, phase: RunAtPhase) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        init(context)

        val enabledIds = _enabledAddons.value
        val activeAddons = builtInAddons.filter {
            it.id in enabledIds && it.runAt == phase && matchesPatterns(url, it.matchPatterns, emptyList())
        }
        val activeScripts = _userScripts.value.filter {
            it.enabled && it.runAt == phase && matchesPatterns(url, it.matches, it.excludes)
        }
        if (activeAddons.isEmpty() && activeScripts.isEmpty()) return

        for (addon in activeAddons) {
            val js = addonJs(addon.id)
            if (js.isNotEmpty()) {
                webView.evaluateJavascript(js, null)
            }
        }

        for (script in activeScripts) {
            val wrapped = buildScriptPayload(context, script)
            webView.evaluateJavascript(wrapped, null)
        }
    }

    private fun buildScriptPayload(context: Context, script: UserScriptEntry): String {
        val storeRaw = prefs(context).getString("$KEY_GM_PREFIX${script.id}", "{}") ?: "{}"
        val safeStoreJson = try {
            JSONObject(storeRaw).toString()
        } catch (_: Exception) {
            "{}"
        }
        val scriptIdJson = JSONObject.quote(script.id)
        val nameJson = JSONObject.quote(script.name)
        val verJson = JSONObject.quote(script.version)
        val cssInject = if (script.cssCode.isNotBlank()) {
            "GM_addStyle(${JSONObject.quote(script.cssCode)});"
        } else {
            ""
        }

        return """
            (function(){
              try {
                var __sid = $scriptIdJson;
                var __store = $safeStoreJson;
                var __cbMap = window.__hyperGmCbs = window.__hyperGmCbs || {};
                window.__hyperGmDispatch = window.__hyperGmDispatch || function(cid, ok, payloadJson) {
                  var cb = __cbMap[cid];
                  if (!cb) return;
                  delete __cbMap[cid];
                  try {
                    var res = JSON.parse(payloadJson);
                    if (ok) { if (cb.onload) cb.onload(res); }
                    else { if (cb.onerror) cb.onerror(res); }
                  } catch(e) {
                    if (cb.onerror) cb.onerror({error: String(e)});
                  }
                };
                function __syncStore() {
                  try {
                    if (window.__HyperExtBridge) {
                      window.__HyperExtBridge.saveStore(__sid, JSON.stringify(__store));
                    }
                  } catch(e) {}
                }
                var unsafeWindow = window;
                var GM_info = {
                  scriptHandler: 'Hyper Userscripts',
                  version: '3.0',
                  script: { name: $nameJson, version: $verJson }
                };
                function GM_addStyle(css) {
                  try {
                    var s = document.createElement('style');
                    s.textContent = css || '';
                    (document.head || document.documentElement).appendChild(s);
                    return s;
                  } catch(e) { return null; }
                }
                function GM_getValue(k, def) {
                  return Object.prototype.hasOwnProperty.call(__store, k) ? __store[k] : def;
                }
                function GM_setValue(k, v) {
                  __store[k] = v;
                  __syncStore();
                }
                function GM_deleteValue(k) {
                  delete __store[k];
                  __syncStore();
                }
                function GM_listValues() {
                  return Object.keys(__store);
                }
                function GM_setClipboard(text) {
                  try { if (window.__HyperExtBridge) window.__HyperExtBridge.copyText(String(text || '')); } catch(e) {}
                }
                function GM_openInTab(u) {
                  try { if (window.__HyperExtBridge && u) window.__HyperExtBridge.openTab(String(u)); } catch(e) {}
                }
                function GM_notification(details, title) {
                  try {
                    var msg = typeof details === 'string' ? details : (details && (details.text || details.title) || title || '');
                    if (window.__HyperExtBridge && msg) window.__HyperExtBridge.notify(String(msg));
                  } catch(e) {}
                }
                function GM_xmlhttpRequest(details) {
                  if (!details || !details.url) return;
                  var cid = 'gm_' + Math.random().toString(36).slice(2);
                  __cbMap[cid] = { onload: details.onload, onerror: details.onerror };
                  try {
                    if (window.__HyperExtBridge) {
                      window.__HyperExtBridge.httpRequest(
                        cid,
                        String(details.method || 'GET'),
                        String(details.url),
                        JSON.stringify(details.headers || {}),
                        details.data != null ? String(details.data) : ''
                      );
                    }
                  } catch(e) {
                    if (details.onerror) details.onerror({ error: String(e) });
                  }
                }
                var GM = {
                  info: GM_info,
                  addStyle: GM_addStyle,
                  getValue: function(k, d){ return Promise.resolve(GM_getValue(k, d)); },
                  setValue: function(k, v){ GM_setValue(k, v); return Promise.resolve(); },
                  deleteValue: function(k){ GM_deleteValue(k); return Promise.resolve(); },
                  listValues: function(){ return Promise.resolve(GM_listValues()); },
                  setClipboard: GM_setClipboard,
                  openInTab: GM_openInTab,
                  notification: GM_notification,
                  xmlHttpRequest: GM_xmlhttpRequest
                };
                var chrome = window.chrome || {};
                chrome.runtime = chrome.runtime || {
                  id: __sid,
                  getURL: function(p){ return String(p || ''); }
                };
                chrome.storage = chrome.storage || {
                  local: {
                    get: function(keys, cb) {
                      var out = {};
                      if (!keys) out = Object.assign({}, __store);
                      else if (typeof keys === 'string') { if (keys in __store) out[keys] = __store[keys]; }
                      else if (Array.isArray(keys)) { keys.forEach(function(k){ if (k in __store) out[k] = __store[k]; }); }
                      else if (typeof keys === 'object') { Object.keys(keys).forEach(function(k){ out[k] = (k in __store) ? __store[k] : keys[k]; }); }
                      if (cb) cb(out);
                      return Promise.resolve(out);
                    },
                    set: function(items, cb) {
                      if (items && typeof items === 'object') {
                        Object.keys(items).forEach(function(k){ __store[k] = items[k]; });
                        __syncStore();
                      }
                      if (cb) cb();
                      return Promise.resolve();
                    },
                    remove: function(keys, cb) {
                      var arr = Array.isArray(keys) ? keys : [keys];
                      arr.forEach(function(k){ delete __store[k]; });
                      __syncStore();
                      if (cb) cb();
                      return Promise.resolve();
                    }
                  }
                };
                $cssInject
                ${script.code}
              } catch(e) {}
            })();
        """.trimIndent()
    }

    private fun addonJs(id: String): String = when (id) {
        "cookie_blocker" -> """
            (function(){
              if(window.__hyperCookieBlk) return; window.__hyperCookieBlk=1;
              function rejectCookies(){
                try{
                  var btns=document.querySelectorAll('button, a[role="button"], [type="button"]');
                  for(var i=0;i<btns.length;i++){
                    var t=(btns[i].innerText||btns[i].getAttribute('aria-label')||'').trim().toLowerCase();
                    if(!t||t.length>40) continue;
                    if(t==='reject all'||t==='decline all'||t==='deny all'||t==='only necessary'||t==='necessary only'||t==='refuse all'||t==='reject non-essential'){
                      var parent=btns[i].closest('[id*="cookie" i],[class*="cookie" i],[id*="consent" i],[class*="consent" i],[id*="gdpr" i],[role="dialog"]');
                      if(parent){ btns[i].click(); return; }
                    }
                  }
                  var sels=['#onetrust-banner-sdk','.qc-cmp2-container','#CybotCookiebotDialog','.fc-consent-root','[aria-label*="cookie" i][role="dialog"]'];
                  sels.forEach(function(s){
                    document.querySelectorAll(s).forEach(function(el){
                      if(el.innerText && el.innerText.length < 3000) el.style.setProperty('display','none','important');
                    });
                  });
                }catch(e){}
              }
              rejectCookies();
              setTimeout(rejectCookies, 900);
              setTimeout(rejectCookies, 2400);
            })();
        """.trimIndent()

        "yt_skip" -> """
            (function(){
              if(window.__hyperYtSkip) return; window.__hyperYtSkip=1;
              var __sbVid='', __sbSegs=[];
              function skipAds(){
                try{
                  var skip=document.querySelector('.ytp-skip-ad-button,.ytp-ad-skip-button,.ytp-ad-skip-button-modern');
                  if(skip) skip.click();
                  var adOverlay=document.querySelector('.ytp-ad-overlay-close-button');
                  if(adOverlay) adOverlay.click();
                  var player=document.querySelector('.html5-video-player');
                  var v=document.querySelector('video');
                  if(player && player.classList.contains('ad-showing') && v && isFinite(v.duration) && v.duration>0){
                    v.muted=true;
                    if(v.currentTime < v.duration - 0.3) v.currentTime = v.duration - 0.1;
                  }
                  document.querySelectorAll('ytd-ad-slot-renderer,ytm-promoted-sparkles-web-renderer,.ytp-ad-module').forEach(function(el){
                    el.style.setProperty('display','none','important');
                  });
                }catch(e){}
              }
              function loadSponsor(){
                try{
                  var u=new URL(location.href);
                  var vid=u.searchParams.get('v');
                  if(!vid && location.pathname.indexOf('/shorts/')===0) vid=location.pathname.split('/')[2];
                  if(!vid || vid===__sbVid) return;
                  __sbVid=vid; __sbSegs=[];
                  fetch('https://sponsor.ajay.app/api/skipSegments?videoID='+encodeURIComponent(vid)+'&categories=["sponsor","selfpromo","interaction"]')
                    .then(function(r){ return r.ok ? r.json() : []; })
                    .then(function(arr){ if(Array.isArray(arr)) __sbSegs=arr; })
                    .catch(function(){});
                }catch(e){}
              }
              function checkSponsor(){
                try{
                  if(!__sbSegs.length) return;
                  var v=document.querySelector('video');
                  if(!v || v.paused) return;
                  var t=v.currentTime;
                  for(var i=0;i<__sbSegs.length;i++){
                    var seg=__sbSegs[i].segment;
                    if(seg && t>=seg[0] && t<seg[1]-0.4){ v.currentTime=seg[1]; break; }
                  }
                }catch(e){}
              }
              setInterval(function(){ skipAds(); loadSponsor(); checkSponsor(); }, 700);
            })();
        """.trimIndent()

        "yt_dislike" -> """
            (function(){
              if(window.__hyperYtDislike) return; window.__hyperYtDislike=1;
              var lastVid='';
              function fmt(n){
                if(n>=1e6) return (n/1e6).toFixed(1).replace(/\.0$/,'')+'M';
                if(n>=1e3) return (n/1e3).toFixed(1).replace(/\.0$/,'')+'K';
                return String(n);
              }
              function run(){
                try{
                  var u=new URL(location.href);
                  var vid=u.searchParams.get('v');
                  if(!vid && location.pathname.indexOf('/shorts/')===0) vid=location.pathname.split('/')[2];
                  if(!vid || vid===lastVid) return;
                  lastVid=vid;
                  fetch('https://returnyoutubedislikeapi.com/votes?videoId='+encodeURIComponent(vid))
                    .then(function(r){ return r.ok ? r.json() : null; })
                    .then(function(d){
                      if(!d || typeof d.dislikes!=='number') return;
                      var txt=fmt(d.dislikes);
                      var btn=document.querySelector('dislike-button-view-model button, ytd-segmented-like-dislike-button-renderer #segmented-dislike-button button, button[aria-label*="dislike" i]');
                      if(btn){
                        var span=btn.querySelector('.hyper-ryd')||document.createElement('span');
                        span.className='hyper-ryd';
                        span.style.cssText='margin-left:6px;font-size:12px;font-weight:600;';
                        span.textContent=txt;
                        if(!span.parentNode) btn.appendChild(span);
                      }
                    }).catch(function(){});
                }catch(e){}
              }
              setInterval(run, 1500);
            })();
        """.trimIndent()

        "redirect_clean" -> """
            (function(){
              if(window.__hyperRedirClean) return; window.__hyperRedirClean=1;
              var stripParams=['utm_source','utm_medium','utm_campaign','utm_term','utm_content','fbclid','gclid','igshid','mc_cid','mc_eid','ref_src'];
              function cleanHref(href){
                try{
                  var u=new URL(href, location.href);
                  if((u.hostname==='l.facebook.com'||u.hostname==='lm.facebook.com')&&u.searchParams.get('u')) return cleanHref(u.searchParams.get('u'));
                  if(u.hostname.indexOf('google.')!==-1 && u.pathname==='/url' && (u.searchParams.get('q')||u.searchParams.get('url'))) return cleanHref(u.searchParams.get('q')||u.searchParams.get('url'));
                  if(u.hostname==='www.youtube.com' && u.pathname==='/redirect' && u.searchParams.get('q')) return cleanHref(u.searchParams.get('q'));
                  stripParams.forEach(function(p){ u.searchParams.delete(p); });
                  return u.toString();
                }catch(e){ return href; }
              }
              document.addEventListener('click', function(e){
                var a=e.target && e.target.closest ? e.target.closest('a[href]') : null;
                if(!a) return;
                var next=cleanHref(a.href);
                if(next && next!==a.href) a.href=next;
              }, true);
            })();
        """.trimIndent()

        "unlock_copy" -> """
            (function(){
              if(window.__hyperUnlockCopy) return; window.__hyperUnlockCopy=1;
              var s=document.createElement('style');
              s.textContent='*,*::before,*::after{-webkit-user-select:text!important;user-select:text!important;-webkit-touch-callout:default!important;}';
              (document.head||document.documentElement).appendChild(s);
              ['copy','cut','paste','contextmenu','selectstart'].forEach(function(ev){
                window.addEventListener(ev, function(e){ e.stopPropagation(); }, true);
              });
            })();
        """.trimIndent()

        "anti_overlay" -> """
            (function(){
              if(window.__hyperAntiOverlay) return; window.__hyperAntiOverlay=1;
              function clean(){
                try{
                  if(document.body) document.body.style.setProperty('overflow','auto','important');
                  document.documentElement.style.setProperty('overflow','auto','important');
                  var els=document.querySelectorAll('[class*="app-banner" i],[class*="open-in-app" i],[id*="branch-banner" i],[class*="smartbanner" i]');
                  els.forEach(function(el){ el.style.setProperty('display','none','important'); });
                }catch(e){}
              }
              clean();
              setTimeout(clean, 1000);
            })();
        """.trimIndent()

        "yt_enhancer" -> """
            (function(){
              if(window.__hyperYtEnh) return; window.__hyperYtEnh=1;
              try{
                Object.defineProperty(document,'hidden',{get:function(){return false;},configurable:true});
                Object.defineProperty(document,'visibilityState',{get:function(){return 'visible';},configurable:true});
                window.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation();},true);
              }catch(e){}
              function addSpeedPill(){
                if(document.getElementById('hyper-spd-pill')) return;
                var v=document.querySelector('video'); if(!v) return;
                var bar=document.createElement('div');
                bar.id='hyper-spd-pill';
                bar.style.cssText='position:fixed;bottom:74px;right:12px;z-index:999999;display:flex;gap:4px;background:rgba(15,15,20,.78);padding:4px 6px;border-radius:999px;backdrop-filter:blur(6px);';
                [1,1.5,2,3,4].forEach(function(sp){
                  var b=document.createElement('button');
                  b.textContent=sp+'x';
                  b.style.cssText='border:none;background:transparent;color:#fff;font-size:11px;font-weight:700;padding:4px 6px;border-radius:999px;';
                  b.onclick=function(){ var vid=document.querySelector('video'); if(vid) vid.playbackRate=sp; };
                  bar.appendChild(b);
                });
                document.body.appendChild(bar);
              }
              setTimeout(addSpeedPill, 1500);
            })();
        """.trimIndent()

        "dev_enhancer" -> """
            (function(){
              if(window.__hyperDevEnh) return; window.__hyperDevEnh=1;
              var s=document.createElement('style');
              s.textContent='pre{overflow-x:auto!important;-webkit-overflow-scrolling:touch!important;} .hyper-copy-btn{position:absolute;top:6px;right:6px;z-index:5;border:1px solid rgba(128,128,128,.4);background:rgba(20,24,30,.85);color:#fff;border-radius:6px;padding:3px 8px;font-size:11px;}';
              (document.head||document.documentElement).appendChild(s);
              document.querySelectorAll('pre').forEach(function(pre){
                if(pre.querySelector('.hyper-copy-btn')) return;
                if(getComputedStyle(pre).position==='static') pre.style.position='relative';
                var btn=document.createElement('button');
                btn.className='hyper-copy-btn';
                btn.textContent='Copy';
                btn.onclick=function(e){
                  e.stopPropagation();
                  var txt=pre.innerText.replace(/Copy$/,'').trim();
                  if(window.__HyperExtBridge) window.__HyperExtBridge.copyText(txt);
                  btn.textContent='Copied!';
                  setTimeout(function(){ btn.textContent='Copy'; }, 1200);
                };
                pre.appendChild(btn);
              });
            })();
        """.trimIndent()

        "amoled_boost" -> """
            (function(){
              if(window.__hyperAmoled) return; window.__hyperAmoled=1;
              var s=document.createElement('style');
              s.textContent='@media(prefers-color-scheme:dark){html,body{background-color:#000000!important;}}';
              (document.head||document.documentElement).appendChild(s);
            })();
        """.trimIndent()

        "auto_pager" -> """
            (function(){
              if(window.__hyperReadTypo) return; window.__hyperReadTypo=1;
              var s=document.createElement('style');
              s.textContent='article p, main p{line-height:1.72!important;letter-spacing:0.01em!important;}';
              (document.head||document.documentElement).appendChild(s);
            })();
        """.trimIndent()

        else -> ""
    }

    private fun matchesPatterns(url: String, matches: List<String>, excludes: List<String>): Boolean {
        if (excludes.any { matchSinglePattern(url, it) }) return false
        if (matches.isEmpty()) return true
        return matches.any { matchSinglePattern(url, it) }
    }

    private fun matchSinglePattern(url: String, patternRaw: String): Boolean {
        val pattern = patternRaw.trim()
        if (pattern.isEmpty()) return false
        if (pattern == "*" || pattern == "<all_urls>" || pattern == "*://*/*") return true
        if (pattern.startsWith("/") && pattern.endsWith("/") && pattern.length > 2) {
            return try {
                Regex(pattern.substring(1, pattern.length - 1)).containsMatchIn(url)
            } catch (_: Exception) {
                false
            }
        }
        return try {
            val regexStr = buildString {
                append('^')
                var i = 0
                while (i < pattern.length) {
                    val c = pattern[i]
                    if (c == '*') {
                        append(".*")
                    } else if (c in "\\.+?^$[]{}()|") {
                        append('\\').append(c)
                    } else {
                        append(c)
                    }
                    i++
                }
                append('$')
            }
            Regex(regexStr, RegexOption.IGNORE_CASE).matches(url)
        } catch (_: Exception) {
            false
        }
    }

    private fun loadUserScriptsFromPrefs(p: SharedPreferences): List<UserScriptEntry> {
        val out = mutableListOf<UserScriptEntry>()
        val raw = p.getString(KEY_USERSCRIPTS, "[]") ?: "[]"
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val matches = mutableListOf<String>()
                o.optJSONArray("matches")?.let { m ->
                    for (j in 0 until m.length()) matches.add(m.optString(j))
                }
                val excludes = mutableListOf<String>()
                o.optJSONArray("excludes")?.let { m ->
                    for (j in 0 until m.length()) excludes.add(m.optString(j))
                }
                val grants = mutableListOf<String>()
                o.optJSONArray("grants")?.let { m ->
                    for (j in 0 until m.length()) grants.add(m.optString(j))
                }
                val phase = RunAtPhase.entries.firstOrNull { it.name == o.optString("runAt") }
                    ?: RunAtPhase.DOCUMENT_END
                out.add(
                    UserScriptEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name", "Script"),
                        version = o.optString("version", "1.0"),
                        author = o.optString("author", ""),
                        description = o.optString("description", ""),
                        matches = matches.ifEmpty { listOf("*://*/*") },
                        excludes = excludes,
                        grants = grants,
                        runAt = phase,
                        sourceUrl = o.optString("sourceUrl", ""),
                        code = o.optString("code", ""),
                        enabled = o.optBoolean("enabled", true),
                        isChromeContentAddon = o.optBoolean("isChrome", false),
                        cssCode = o.optString("cssCode", ""),
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun saveUserScripts(context: Context, list: List<UserScriptEntry>) {
        _userScripts.value = list
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("version", s.version)
                put("author", s.author)
                put("description", s.description)
                put("matches", JSONArray(s.matches))
                put("excludes", JSONArray(s.excludes))
                put("grants", JSONArray(s.grants))
                put("runAt", s.runAt.name)
                put("sourceUrl", s.sourceUrl)
                put("code", s.code)
                put("enabled", s.enabled)
                put("isChrome", s.isChromeContentAddon)
                put("cssCode", s.cssCode)
                put("updatedAt", s.updatedAt)
            })
        }
        prefs(context).edit().putString(KEY_USERSCRIPTS, arr.toString()).apply()
    }

    private class HyperExtBridge(
        private val context: Context,
        private val webView: WebView,
        private val onOpenNewTab: (String) -> Unit
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun saveStore(scriptId: String, json: String) {
            if (scriptId.isBlank() || json.length > 256 * 1024) return
            prefs(context).edit().putString("$KEY_GM_PREFIX$scriptId", json).apply()
        }

        @JavascriptInterface
        fun copyText(text: String) {
            mainHandler.post {
                try {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("hyper", text))
                    Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun openTab(url: String) {
            if (url.startsWith("http://") || url.startsWith("https://")) {
                mainHandler.post { onOpenNewTab(url) }
            }
        }

        @JavascriptInterface
        fun notify(msg: String) {
            mainHandler.post {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun httpRequest(callbackId: String, method: String, urlStr: String, headersJson: String, body: String) {
            if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) return
            Thread {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = method.uppercase(Locale.US).ifBlank { "GET" }
                        connectTimeout = 10000
                        readTimeout = 12000
                        setRequestProperty("User-Agent", "HyperBrowser/3.0")
                    }
                    try {
                        val hObj = JSONObject(headersJson)
                        val keys = hObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            conn.setRequestProperty(k, hObj.optString(k, ""))
                        }
                    } catch (_: Exception) {
                    }
                    if (body.isNotEmpty() && (conn.requestMethod == "POST" || conn.requestMethod == "PUT" || conn.requestMethod == "PATCH")) {
                        conn.doOutput = true
                        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                    }
                    val status = conn.responseCode
                    val stream = try {
                        if (status in 200..399) conn.inputStream else conn.errorStream
                    } catch (_: Exception) {
                        null
                    }
                    val respText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                    val resultObj = JSONObject().apply {
                        put("status", status)
                        put("statusText", conn.responseMessage.orEmpty())
                        put("responseText", respText)
                        put("finalUrl", conn.url?.toString() ?: urlStr)
                    }
                    val js = "window.__hyperGmDispatch && window.__hyperGmDispatch(${JSONObject.quote(callbackId)}, true, ${JSONObject.quote(resultObj.toString())});"
                    mainHandler.post { webView.evaluateJavascript(js, null) }
                } catch (e: Exception) {
                    val errObj = JSONObject().apply {
                        put("error", e.message ?: "Request failed")
                    }
                    val js = "window.__hyperGmDispatch && window.__hyperGmDispatch(${JSONObject.quote(callbackId)}, false, ${JSONObject.quote(errObj.toString())});"
                    mainHandler.post { webView.evaluateJavascript(js, null) }
                } finally {
                    conn?.disconnect()
                }
            }.start()
        }
    }
}

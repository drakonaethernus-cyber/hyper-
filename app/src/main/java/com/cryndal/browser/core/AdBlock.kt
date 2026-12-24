/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.core

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class AdRequestType(val bit: Int) {
    OTHER(1),
    SCRIPT(2),
    IMAGE(4),
    STYLESHEET(8),
    SUBDOCUMENT(16),
    XHR(32),
    MEDIA(64),
    DOCUMENT(128),
    POPUP(256)
}

data class AdBlockDecision(
    val blocked: Boolean,
    val reason: String = "",
    val isException: Boolean = false
)

data class FilterSubscription(
    val id: String,
    val name: String,
    val url: String,
    val isBuiltIn: Boolean,
    val enabled: Boolean,
    val ruleCount: Int = 0,
    val lastUpdatedMs: Long = 0L,
    val lastError: String = ""
)

data class AdBlockStats(
    val totalRules: Int = 0,
    val hostRules: Int = 0,
    val filterRules: Int = 0,
    val cosmeticRules: Int = 0,
    val myFilterRules: Int = 0,
    val subscriptions: List<FilterSubscription> = emptyList(),
    val allowlistedHosts: Set<String> = emptySet(),
    val redirectAllowlistedHosts: Set<String> = emptySet(),
    val isUpdating: Boolean = false,
    val blockedPopups: Int = 0
)

object AdBlock {
    private const val ASSET = "adblock.txt"
    private const val LISTS_DIR = "adblock_lists"
    private const val MY_FILTERS_FILE = "adblock_my_filters.txt"

    const val PREF_MASTER = "adblock"
    const val PREF_POPUP_POLICY = "adblock_popup_policy"
    const val PREF_REDIRECT_GUARD = "adblock_redirect_guard"
    const val PREF_COSMETIC = "adblock_cosmetic"
    const val PREF_SCRIPTLETS = "adblock_scriptlets"
    const val PREF_WIFI_UPDATE = "adblock_wifi_update"
    private const val PREF_SUBS_META = "adblock_subs_meta"
    private const val PREF_ALLOWLIST = "adblock_allowlist"
    private const val PREF_REDIRECT_ALLOWLIST = "adblock_redirect_allowlist"
    private const val PREF_MIGRATED_LEGACY = "adblock_legacy_migrated"
    private const val PREF_BUILTIN_LISTS_V2 = "adblock_builtin_lists_v2"
    private const val PREF_POPUP_ALLOW_SITES = "adblock_popup_allow_sites"
    private const val PREF_POPUP_BLOCK_SITES = "adblock_popup_block_sites"
    private const val PREF_EXTERNAL_ALLOW_SITES = "adblock_external_allow_sites"
    private const val PREF_EXTERNAL_BLOCK_SITES = "adblock_external_block_sites"
    private const val PREF_BLOCKED_POPUPS = "adblock_blocked_popups_total"

    const val POPUP_BLOCK = "block"
    const val POPUP_ASK = "ask"
    const val POPUP_ALLOW = "allow"

    private const val MAX_LINES_PER_LIST = 250_000
    private const val MAX_DOWNLOAD_BYTES = 12 * 1024 * 1024
    private const val MAX_GENERIC_COSMETIC = 500
    private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private val BUILT_IN_SUBS = listOf(
        FilterSubscription(
            id = "easylist",
            name = "EasyList",
            url = "https://easylist.to/easylist/easylist.txt",
            isBuiltIn = true,
            enabled = true
        ),
        FilterSubscription(
            id = "easyprivacy",
            name = "EasyPrivacy",
            url = "https://easylist.to/easylist/easyprivacy.txt",
            isBuiltIn = true,
            enabled = true
        ),
        FilterSubscription(
            id = "peterlowe",
            name = "Peter Lowe's Ad & Tracking List",
            url = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext",
            isBuiltIn = true,
            enabled = true
        ),
        FilterSubscription(
            id = "annoyances",
            name = "Fanboy's Annoyance & Popup List",
            url = "https://secure.fanboy.co.nz/fanboy-annoyance.txt",
            isBuiltIn = true,
            enabled = true
        )
    )

    private val TWO_LEVEL_TLDS = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        "co.in", "net.in", "org.in",
        "com.bd", "net.bd", "org.bd", "edu.bd",
        "com.br", "net.br", "org.br",
        "com.vn", "net.vn", "org.vn",
        "co.id", "or.id", "web.id",
        "com.my", "com.ph", "com.tr", "com.sg",
        "co.kr", "com.cn", "com.tw", "com.hk",
        "co.za", "com.mx", "com.ar", "co.nz"
    )

    private val TOKEN_REGEX = Regex("[a-z0-9]{3,}")
    private val HOST_ONLY_REGEX = Regex("^(?:[a-z0-9-]+\\.)+[a-z]{2,}$")
    private val SAFE_CSS_REJECT = Regex("[{}<>]")

    private val compileLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loaded = false

    @Volatile
    private var engine = CompiledEngine()

    private val _stats = MutableStateFlow(AdBlockStats(subscriptions = BUILT_IN_SUBS))
    val statsFlow: StateFlow<AdBlockStats> = _stats.asStateFlow()

    private class NetRule(
        val raw: String,
        val source: String,
        val isException: Boolean,
        val domainAnchor: String?,
        val pattern: String,
        val anchorStart: Boolean,
        val anchorEnd: Boolean,
        val typeMask: Int, // 0 = all types
        val thirdParty: Boolean?, // null = any, true = 3p only, false = 1p only
        val includeDomains: List<String>?,
        val excludeDomains: List<String>?,
        val important: Boolean = false
    ) {
        private var compiledRegex: Regex? = null
        private var regexReady = false

        fun matches(
            urlLower: String,
            hostLower: String,
            pageHostLower: String,
            reqType: AdRequestType,
            isThirdParty: Boolean
        ): Boolean {
            if (typeMask != 0 && (typeMask and reqType.bit) == 0) return false
            if (pageHostLower.isEmpty() && (thirdParty != null || includeDomains != null || excludeDomains != null)) {
                return false
            }
            if (thirdParty != null && thirdParty != isThirdParty) return false
            if (includeDomains != null && includeDomains.none { hostMatches(pageHostLower, it) }) return false
            if (excludeDomains != null && excludeDomains.any { hostMatches(pageHostLower, it) }) return false
            if (domainAnchor != null && !hostMatches(hostLower, domainAnchor)) return false
            if (pattern.isEmpty()) return true
            if (!pattern.contains('*') && !pattern.contains('^') && !anchorStart && !anchorEnd) {
                return urlLower.contains(pattern)
            }
            val rx = getRegex() ?: return false
            return rx.containsMatchIn(urlLower)
        }

        private fun getRegex(): Regex? {
            if (regexReady) return compiledRegex
            val sb = StringBuilder()
            if (anchorStart) sb.append('^')
            else if (domainAnchor != null) sb.append("^https?://([^/]+\\.)?").append(Regex.escape(domainAnchor))
            for (ch in pattern) {
                when (ch) {
                    '*' -> sb.append(".*")
                    '^' -> sb.append("(?:[^a-zA-Z0-9_.%-]|$)")
                    else -> sb.append(Regex.escape(ch.toString()))
                }
            }
            if (anchorEnd) sb.append('$')
            compiledRegex = try {
                Regex(sb.toString())
            } catch (_: Throwable) {
                null
            }
            regexReady = true
            return compiledRegex
        }
    }

    private class CompiledEngine(
        val blockedHosts: Set<String> = emptySet(),
        val exceptionHosts: Set<String> = emptySet(),
        val hostRules: Map<String, List<NetRule>> = emptyMap(),
        val tokenRules: Map<String, List<NetRule>> = emptyMap(),
        val fallbackRules: List<NetRule> = emptyList(),
        val exceptionHostRules: Map<String, List<NetRule>> = emptyMap(),
        val exceptionTokenRules: Map<String, List<NetRule>> = emptyMap(),
        val exceptionFallbackRules: List<NetRule> = emptyList(),
        val genericCosmetic: List<String> = emptyList(),
        val hostCosmetic: Map<String, List<String>> = emptyMap(),
        val hostCosmeticExceptions: Map<String, Set<String>> = emptyMap(),
        val allowlistedHosts: Set<String> = emptySet(),
        val redirectAllowlistedHosts: Set<String> = emptySet(),
        val filterRuleCount: Int = 0,
        val cosmeticRuleCount: Int = 0,
        val myFilterRuleCount: Int = 0
    )

    // ---- Public Initialization & Reload ----

    fun init(context: Context?) {
        if (context == null) return
        val app = context.applicationContext
        appContext = app
        if (loaded) return
        synchronized(compileLock) {
            if (loaded) return
            migrateLegacyAdRules(app)
            migrateBuiltinListsV2(app)
            rebuildLocked(app)
            loaded = true
        }
    }

    fun reload(context: Context? = appContext) {
        val app = context?.applicationContext ?: return
        appContext = app
        synchronized(compileLock) {
            rebuildLocked(app)
            loaded = true
        }
    }

    suspend fun reloadAsync(context: Context? = appContext) = withContext(Dispatchers.IO) {
        reload(context)
    }

    // ---- Hot-Path Request Evaluation ----

    fun isBlocked(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = cleanHost(host)
        if (h.isEmpty()) return false
        val e = engine
        if (matchesHostSet(h, e.allowlistedHosts) || matchesHostSet(h, e.exceptionHosts)) return false
        return matchesHostSet(h, e.blockedHosts)
    }

    fun evaluateRequest(
        requestUrl: String,
        requestHost: String?,
        pageUrl: String?,
        acceptHeader: String? = null,
        isMainFrame: Boolean = false,
        isPopup: Boolean = false
    ): AdBlockDecision {
        val e = engine
        if (!pageUrl.isNullOrBlank()) {
            val pl = pageUrl.lowercase(Locale.US)
            if (pl.startsWith("file:///android_asset/") || pl.startsWith("hyper://") || pl.startsWith("about:")) {
                return AdBlockDecision(false, "Internal page", isException = true)
            }
        }
        val reqHost = cleanHost(requestHost ?: try { Uri.parse(requestUrl).host } catch (_: Exception) { null })
        if (reqHost.isEmpty()) return AdBlockDecision(false)

        val pageHost = cleanHost(try { if (!pageUrl.isNullOrBlank()) Uri.parse(pageUrl).host else null } catch (_: Exception) { null })

        // Per-site allowlist skips all blocking
        if (pageHost.isNotEmpty() && matchesHostSet(pageHost, e.allowlistedHosts)) {
            return AdBlockDecision(false, "Site allowlisted", isException = true)
        }
        if (isPopup && matchesHostSet(reqHost, e.allowlistedHosts)) {
            return AdBlockDecision(false, "Site allowlisted", isException = true)
        }

        val urlLower = requestUrl.lowercase(Locale.US)
        val reqType = when {
            isPopup -> AdRequestType.POPUP
            isMainFrame -> AdRequestType.DOCUMENT
            else -> inferRequestType(urlLower, acceptHeader)
        }
        val isThirdParty = if (pageHost.isNotEmpty()) {
            registrableDomain(reqHost) != registrableDomain(pageHost)
        } else {
            false
        }

        // Check exception hosts first (pure @@||domain^)
        if (!isPopup && matchesHostSet(reqHost, e.exceptionHosts)) {
            return AdBlockDecision(false, "@@||$reqHost^", isException = true)
        }

        val tokens by lazy(LazyThreadSafetyMode.NONE) { extractTokens(urlLower) }

        // Check exception filter rules
        val matchedException = findMatchingRule(
            e.exceptionHostRules,
            e.exceptionTokenRules,
            e.exceptionFallbackRules,
            urlLower,
            reqHost,
            pageHost,
            reqType,
            isThirdParty
        ) { tokens }

        // If exception matched and no $important block rule overrides, allow
        val matchedBlock = findMatchingRule(
            e.hostRules,
            e.tokenRules,
            e.fallbackRules,
            urlLower,
            reqHost,
            pageHost,
            reqType,
            isThirdParty
        ) { tokens }

        if (matchedBlock != null && matchedBlock.important) {
            return AdBlockDecision(true, "${matchedBlock.source}: ${matchedBlock.raw.take(64)}")
        }
        if (matchedException != null) {
            return AdBlockDecision(false, "${matchedException.source}: ${matchedException.raw.take(64)}", isException = true)
        }
        if (matchedBlock != null) {
            return AdBlockDecision(true, "${matchedBlock.source}: ${matchedBlock.raw.take(64)}")
        }

        // Pure hostname blocklist (bundled adblock.txt + hosts lists)
        if (!isMainFrame && matchesHostSet(reqHost, e.blockedHosts)) {
            return AdBlockDecision(true, "Hosts list: $reqHost")
        }
        if (isPopup && matchesHostSet(reqHost, e.blockedHosts)) {
            return AdBlockDecision(true, "Popup host: $reqHost")
        }
        return AdBlockDecision(false)
    }

    private fun findMatchingRule(
        byHost: Map<String, List<NetRule>>,
        byToken: Map<String, List<NetRule>>,
        fallback: List<NetRule>,
        urlLower: String,
        reqHost: String,
        pageHost: String,
        reqType: AdRequestType,
        isThirdParty: Boolean,
        tokensProvider: () -> List<String>
    ): NetRule? {
        if (byHost.isNotEmpty()) {
            var h = reqHost
            var step = 0
            while (h.isNotEmpty() && step < 6) {
                byHost[h]?.let { rules ->
                    for (rule in rules) {
                        if (rule.matches(urlLower, reqHost, pageHost, reqType, isThirdParty)) return rule
                    }
                }
                val dot = h.indexOf('.')
                if (dot < 0) break
                h = h.substring(dot + 1)
                step++
            }
        }
        if (byToken.isNotEmpty()) {
            val tokens = tokensProvider()
            for (tok in tokens) {
                byToken[tok]?.let { rules ->
                    for (rule in rules) {
                        if (rule.matches(urlLower, reqHost, pageHost, reqType, isThirdParty)) return rule
                    }
                }
            }
        }
        if (fallback.isNotEmpty()) {
            for (rule in fallback) {
                if (rule.matches(urlLower, reqHost, pageHost, reqType, isThirdParty)) return rule
            }
        }
        return null
    }

    // ---- Stage 3: Cosmetic Filtering CSS ----

    fun cosmeticCssForHost(host: String?): String {
        val e = engine
        val h = cleanHost(host)
        if (h.isEmpty()) return ""
        if (matchesHostSet(h, e.allowlistedHosts)) return ""

        val exceptions = HashSet<String>()
        var cur = h
        var step = 0
        while (cur.isNotEmpty() && step < 6) {
            e.hostCosmeticExceptions[cur]?.let { exceptions.addAll(it) }
            val dot = cur.indexOf('.')
            if (dot < 0) break
            cur = cur.substring(dot + 1)
            step++
        }

        val selectors = LinkedHashSet<String>()
        for (sel in e.genericCosmetic) {
            if (sel !in exceptions) selectors.add(sel)
            if (selectors.size >= MAX_GENERIC_COSMETIC) break
        }
        cur = h
        step = 0
        while (cur.isNotEmpty() && step < 6) {
            e.hostCosmetic[cur]?.forEach { sel ->
                if (sel !in exceptions) selectors.add(sel)
            }
            val dot = cur.indexOf('.')
            if (dot < 0) break
            cur = cur.substring(dot + 1)
            step++
        }
        if (selectors.isEmpty()) return ""
        return selectors.joinToString(",") + "{display:none!important;visibility:hidden!important}"
    }

    // ---- Policy & Allowlist Helpers ----

    fun popupPolicy(prefs: SharedPreferences): String {
        return when (prefs.getString(PREF_POPUP_POLICY, POPUP_BLOCK)) {
            POPUP_ASK -> POPUP_ASK
            POPUP_ALLOW -> POPUP_ALLOW
            else -> POPUP_BLOCK
        }
    }

    fun isRedirectGuardEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(PREF_REDIRECT_GUARD, true)

    fun isCosmeticEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(PREF_COSMETIC, true)

    fun isScriptletsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(PREF_SCRIPTLETS, true)

    fun isWifiAutoUpdateEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(PREF_WIFI_UPDATE, true)

    fun isSiteAllowlisted(host: String?): Boolean {
        val h = cleanHost(host)
        return h.isNotEmpty() && matchesHostSet(h, engine.allowlistedHosts)
    }

    fun isRedirectAllowedForSite(host: String?): Boolean {
        val h = cleanHost(host)
        return h.isNotEmpty() && matchesHostSet(h, engine.redirectAllowlistedHosts)
    }

    fun setSiteAllowlisted(context: Context, host: String, allow: Boolean) {
        val h = cleanHost(host)
        if (h.isEmpty()) return
        val prefs = PrefsStore.prefs(context)
        val set = readHostSet(prefs, PREF_ALLOWLIST).toMutableSet()
        if (allow) set.add(h) else set.remove(h)
        writeHostSet(prefs, PREF_ALLOWLIST, set)
        reload(context)
    }

    fun setRedirectAllowedForSite(context: Context, host: String, allowRedirects: Boolean) {
        val h = cleanHost(host)
        if (h.isEmpty()) return
        val prefs = PrefsStore.prefs(context)
        val set = readHostSet(prefs, PREF_REDIRECT_ALLOWLIST).toMutableSet()
        if (allowRedirects) set.add(h) else set.remove(h)
        writeHostSet(prefs, PREF_REDIRECT_ALLOWLIST, set)
        reload(context)
    }

    // ---- Popup site decisions & counter ----

    fun isPopupAllowedForSite(host: String?): Boolean {
        val h = cleanHost(host)
        if (h.isEmpty()) return false
        val prefs = appContext?.let { PrefsStore.prefs(it) } ?: return false
        return matchesHostSet(h, readHostSet(prefs, PREF_POPUP_ALLOW_SITES))
    }

    fun isPopupBlockedForSite(host: String?): Boolean {
        val h = cleanHost(host)
        if (h.isEmpty()) return false
        val prefs = appContext?.let { PrefsStore.prefs(it) } ?: return false
        return matchesHostSet(h, readHostSet(prefs, PREF_POPUP_BLOCK_SITES))
    }

    fun setPopupDecisionForSite(context: Context, host: String, allow: Boolean) {
        val h = cleanHost(host)
        if (h.isEmpty()) return
        val prefs = PrefsStore.prefs(context)
        val allowSet = readHostSet(prefs, PREF_POPUP_ALLOW_SITES).toMutableSet()
        val blockSet = readHostSet(prefs, PREF_POPUP_BLOCK_SITES).toMutableSet()
        if (allow) { allowSet.add(h); blockSet.remove(h) } else { blockSet.add(h); allowSet.remove(h) }
        writeHostSet(prefs, PREF_POPUP_ALLOW_SITES, allowSet)
        writeHostSet(prefs, PREF_POPUP_BLOCK_SITES, blockSet)
    }

    // ---- External-app site decisions (banner Permitir/Bloquear) ----

    fun isExternalAppAllowedForSite(host: String?): Boolean {
        val h = cleanHost(host)
        if (h.isEmpty()) return false
        val prefs = appContext?.let { PrefsStore.prefs(it) } ?: return false
        return matchesHostSet(h, readHostSet(prefs, PREF_EXTERNAL_ALLOW_SITES))
    }

    fun isExternalAppBlockedForSite(host: String?): Boolean {
        val h = cleanHost(host)
        if (h.isEmpty()) return false
        val prefs = appContext?.let { PrefsStore.prefs(it) } ?: return false
        return matchesHostSet(h, readHostSet(prefs, PREF_EXTERNAL_BLOCK_SITES))
    }

    fun setExternalAppDecisionForSite(context: Context, host: String, allow: Boolean) {
        val h = cleanHost(host)
        if (h.isEmpty()) return
        val prefs = PrefsStore.prefs(context)
        val allowSet = readHostSet(prefs, PREF_EXTERNAL_ALLOW_SITES).toMutableSet()
        val blockSet = readHostSet(prefs, PREF_EXTERNAL_BLOCK_SITES).toMutableSet()
        if (allow) { allowSet.add(h); blockSet.remove(h) } else { blockSet.add(h); allowSet.remove(h) }
        writeHostSet(prefs, PREF_EXTERNAL_ALLOW_SITES, allowSet)
        writeHostSet(prefs, PREF_EXTERNAL_BLOCK_SITES, blockSet)
    }

    fun blockedPopupsTotal(context: Context): Int =
        PrefsStore.prefs(context).getInt(PREF_BLOCKED_POPUPS, 0)

    fun noteBlockedPopup(context: Context): Int {
        val prefs = PrefsStore.prefs(context)
        val next = prefs.getInt(PREF_BLOCKED_POPUPS, 0) + 1
        prefs.edit().putInt(PREF_BLOCKED_POPUPS, next).apply()
        _stats.value = _stats.value.copy(blockedPopups = next)
        return next
    }

    // First download of enabled lists must not wait for Wi-Fi: without the
    // cached files the filter/cosmetic rules stay at zero.
    suspend fun ensureEnabledListsDownloaded(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!PrefsStore.prefs(app).getBoolean(PREF_MASTER, true)) return@withContext
        val missing = loadSubscriptionsMeta(PrefsStore.prefs(app)).filter {
            it.enabled && (!subscriptionFile(app, it.id).exists() || subscriptionFile(app, it.id).length() == 0L)
        }
        for (sub in missing) {
            updateSubscription(app, sub.id)
        }
    }

    private fun migrateBuiltinListsV2(context: Context) {
        val prefs = PrefsStore.prefs(context)
        if (prefs.getBoolean(PREF_BUILTIN_LISTS_V2, false)) return
        // Built-in lists shipped disabled, leaving Filters/Cosmetic at zero.
        // Enable them once; a later manual toggle is respected.
        val updated = loadSubscriptionsMeta(prefs).map {
            if (it.isBuiltIn) it.copy(enabled = true) else it
        }
        saveSubscriptionsMeta(prefs, updated)
        prefs.edit().putBoolean(PREF_BUILTIN_LISTS_V2, true).apply()
    }

    // ---- My Filters Editor & Mark as Ad ----

    fun getMyFilters(context: Context): String {
        val f = File(context.filesDir, MY_FILTERS_FILE)
        if (!f.exists()) return ""
        return try {
            f.readText(StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }

    fun saveMyFilters(context: Context, content: String) {
        try {
            val f = File(context.filesDir, MY_FILTERS_FILE)
            val tmp = File(context.filesDir, "$MY_FILTERS_FILE.tmp")
            tmp.writeText(content.trimEnd() + if (content.isBlank()) "" else "\n", StandardCharsets.UTF_8)
            if (f.exists()) f.delete()
            tmp.renameTo(f)
        } catch (_: Throwable) {
        }
        reload(context)
    }

    fun addMyFilterRule(context: Context, host: String, selector: String) {
        val h = cleanHost(host)
        val sel = selector.trim()
        if (sel.isEmpty() || SAFE_CSS_REJECT.containsMatchIn(sel)) return
        val line = if (h.isNotEmpty()) "$h##$sel" else "##$sel"
        val current = getMyFilters(context)
        val existingLines = current.lineSequence().map { it.trim() }.toSet()
        if (line in existingLines) {
            reload(context)
            return
        }
        val next = buildString {
            if (current.isNotBlank()) {
                append(current.trimEnd())
                append('\n')
            }
            append(line)
            append('\n')
        }
        saveMyFilters(context, next)
    }

    fun clearMyFilters(context: Context) {
        try {
            File(context.filesDir, MY_FILTERS_FILE).delete()
        } catch (_: Throwable) {
        }
        reload(context)
    }

    // ---- Filter Subscriptions ----

    fun getSubscriptions(context: Context): List<FilterSubscription> {
        val prefs = PrefsStore.prefs(context)
        return loadSubscriptionsMeta(prefs)
    }

    fun setSubscriptionEnabled(context: Context, id: String, enabled: Boolean) {
        val prefs = PrefsStore.prefs(context)
        val updated = loadSubscriptionsMeta(prefs).map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        saveSubscriptionsMeta(prefs, updated)
        reload(context)
    }

    fun addCustomSubscription(context: Context, name: String, rawUrl: String): Boolean {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        val prefs = PrefsStore.prefs(context)
        val list = loadSubscriptionsMeta(prefs).toMutableList()
        if (list.any { it.url.equals(cleanUrl, ignoreCase = true) }) return true
        val id = "custom_${System.currentTimeMillis()}"
        val label = name.trim().ifBlank {
            try { Uri.parse(cleanUrl).host.orEmpty() } catch (_: Exception) { "Custom list" }
        }
        list.add(
            FilterSubscription(
                id = id,
                name = label,
                url = cleanUrl,
                isBuiltIn = false,
                enabled = true
            )
        )
        saveSubscriptionsMeta(prefs, list)
        reload(context)
        return true
    }

    fun removeCustomSubscription(context: Context, id: String) {
        val prefs = PrefsStore.prefs(context)
        val current = loadSubscriptionsMeta(prefs)
        val target = current.firstOrNull { it.id == id && !it.isBuiltIn } ?: return
        val updated = current.filterNot { it.id == target.id }
        saveSubscriptionsMeta(prefs, updated)
        try {
            subscriptionFile(context, target.id).delete()
        } catch (_: Throwable) {
        }
        reload(context)
    }

    suspend fun updateSubscription(context: Context, id: String): Result<Int> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = PrefsStore.prefs(app)
        val subs = loadSubscriptionsMeta(prefs)
        val target = subs.firstOrNull { it.id == id }
            ?: return@withContext Result.failure(IllegalArgumentException("List not found"))
        _stats.value = _stats.value.copy(isUpdating = true)
        try {
            val content = downloadText(target.url)
            val linesCount = countValidLines(content)
            val dir = File(app.filesDir, LISTS_DIR)
            if (!dir.exists()) dir.mkdirs()
            val outFile = subscriptionFile(app, target.id)
            val tmp = File(dir, "${outFile.name}.tmp")
            FileOutputStream(tmp).use { it.write(content.toByteArray(StandardCharsets.UTF_8)) }
            if (outFile.exists()) outFile.delete()
            tmp.renameTo(outFile)

            val updated = loadSubscriptionsMeta(prefs).map {
                if (it.id == id) {
                    it.copy(
                        ruleCount = linesCount,
                        lastUpdatedMs = System.currentTimeMillis(),
                        lastError = ""
                    )
                } else it
            }
            saveSubscriptionsMeta(prefs, updated)
            reload(app)
            Result.success(linesCount)
        } catch (t: Throwable) {
            val errMsg = t.message?.take(80).orEmpty().ifBlank { "Download failed" }
            val updated = loadSubscriptionsMeta(prefs).map {
                if (it.id == id) it.copy(lastError = errMsg) else it
            }
            saveSubscriptionsMeta(prefs, updated)
            _stats.value = _stats.value.copy(subscriptions = updated)
            Result.failure(t)
        } finally {
            _stats.value = _stats.value.copy(isUpdating = false)
        }
    }

    suspend fun updateAllEnabledSubscriptions(context: Context): Int = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val enabled = loadSubscriptionsMeta(PrefsStore.prefs(app)).filter { it.enabled }
        if (enabled.isEmpty()) return@withContext 0
        var okCount = 0
        for (sub in enabled) {
            if (updateSubscription(app, sub.id).isSuccess) okCount++
        }
        okCount
    }

    suspend fun maybeAutoUpdateOnWifi(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = PrefsStore.prefs(app)
        if (!prefs.getBoolean(PREF_MASTER, true) || !isWifiAutoUpdateEnabled(prefs)) return@withContext
        if (!isOnUnmeteredNetwork(app)) return@withContext
        val now = System.currentTimeMillis()
        val stale = loadSubscriptionsMeta(prefs).filter {
            it.enabled && (now - it.lastUpdatedMs) > AUTO_UPDATE_INTERVAL_MS
        }
        for (sub in stale) {
            updateSubscription(app, sub.id)
        }
    }

    fun size(): Int {
        val e = engine
        return e.blockedHosts.size + e.filterRuleCount + e.cosmeticRuleCount
    }

    // ---- Domain Utilities ----

    fun cleanHost(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var h = raw.trim().lowercase(Locale.US)
        if (h.endsWith('.')) h = h.dropLast(1)
        if (h.startsWith("www.")) h = h.substring(4)
        return h
    }

    fun registrableDomain(host: String?): String {
        val h = cleanHost(host)
        if (h.isEmpty()) return ""
        val parts = h.split('.')
        if (parts.size <= 2) return h
        val tail2 = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (tail2 in TWO_LEVEL_TLDS && parts.size >= 3) {
            "${parts[parts.size - 3]}.$tail2"
        } else {
            tail2
        }
    }

    private fun hostMatches(hostLower: String, target: String): Boolean {
        if (hostLower.isEmpty() || target.isEmpty()) return false
        return hostLower == target || hostLower.endsWith(".$target")
    }

    private fun matchesHostSet(hostLower: String, set: Set<String>): Boolean {
        if (set.isEmpty() || hostLower.isEmpty()) return false
        if (set.contains(hostLower)) return true
        var h = hostLower
        var dot = h.indexOf('.')
        var step = 0
        while (dot >= 0 && step < 5) {
            h = h.substring(dot + 1)
            if (h.isEmpty()) return false
            if (set.contains(h)) return true
            dot = h.indexOf('.')
            step++
        }
        return false
    }

    // ---- Internal Compiler ----

    private fun rebuildLocked(context: Context) {
        val prefs = PrefsStore.prefs(context)
        val allowlist = readHostSet(prefs, PREF_ALLOWLIST)
        val redirectAllowlist = readHostSet(prefs, PREF_REDIRECT_ALLOWLIST)
        val subs = loadSubscriptionsMeta(prefs)

        val blockedHosts = HashSet<String>(8192)
        val exceptionHosts = HashSet<String>()
        val hostRules = HashMap<String, MutableList<NetRule>>()
        val tokenRules = HashMap<String, MutableList<NetRule>>()
        val fallbackRules = ArrayList<NetRule>()
        val exceptionHostRules = HashMap<String, MutableList<NetRule>>()
        val exceptionTokenRules = HashMap<String, MutableList<NetRule>>()
        val exceptionFallbackRules = ArrayList<NetRule>()
        val genericCosmetic = ArrayList<String>()
        val genericCosmeticSeen = HashSet<String>()
        val hostCosmetic = HashMap<String, MutableList<String>>()
        val hostCosmeticExceptions = HashMap<String, MutableSet<String>>()

        var filterCount = 0
        var cosmeticCount = 0
        var myFilterCount = 0

        fun addLine(rawLine: String, source: String, isMyFilter: Boolean) {
            val line = rawLine.trim()
            if (line.isEmpty() || line[0] == '!' || line[0] == '#') return
            if (line[0] == '[') return // [Adblock Plus 2.0] header

            // Skip extended/procedural/scriptlet injection syntax unsupported by plain CSS injector
            if (line.contains("#?#") || line.contains("#$#") || line.contains("#$?#") ||
                line.contains("#@?#") || line.contains("#@$#")
            ) return

            // Cosmetic rule: ## or #@#
            val excIdx = line.indexOf("#@#")
            if (excIdx >= 0) {
                val domPart = line.substring(0, excIdx)
                val sel = line.substring(excIdx + 3).trim()
                if (sel.isEmpty() || SAFE_CSS_REJECT.containsMatchIn(sel)) return
                if (domPart.isBlank()) return
                domPart.split(',').forEach { rawDom ->
                    val d = cleanHost(rawDom)
                    if (d.isNotEmpty() && !d.startsWith("~")) {
                        hostCosmeticExceptions.getOrPut(d) { HashSet() }.add(sel)
                    }
                }
                return
            }
            val cosIdx = line.indexOf("##")
            if (cosIdx >= 0) {
                val domPart = line.substring(0, cosIdx)
                val sel = line.substring(cosIdx + 2).trim()
                // Skip ABP scriptlet/extended procedural syntax in CSS injector safely
                if (sel.isEmpty() || sel.startsWith("+js(") || sel.startsWith("^") ||
                    sel.contains(":has-text(") || sel.contains(":xpath(") ||
                    sel.contains(":matches-css(") || sel.contains(":matches-path(") ||
                    sel.contains(":upward(") || sel.contains(":remove(") ||
                    sel.contains(":style(") || sel.contains(":-abp-") ||
                    sel.contains(":watch-attr(") || sel.contains(":others(") ||
                    sel.contains(":nth-ancestor(") || SAFE_CSS_REJECT.containsMatchIn(sel)
                ) return
                if (domPart.isBlank()) {
                    if (genericCosmetic.size < MAX_GENERIC_COSMETIC && genericCosmeticSeen.add(sel)) {
                        genericCosmetic.add(sel)
                        cosmeticCount++
                        if (isMyFilter) myFilterCount++
                    }
                } else {
                    domPart.split(',').forEach { rawDom ->
                        val d = cleanHost(rawDom)
                        if (d.isNotEmpty() && !d.startsWith("~")) {
                            hostCosmetic.getOrPut(d) { ArrayList() }.add(sel)
                            cosmeticCount++
                            if (isMyFilter) myFilterCount++
                        }
                    }
                }
                return
            }

            // Hosts file format (0.0.0.0 domain.com / 127.0.0.1 domain.com / plain domain.com)
            val hostsToken = parseHostsLine(line)
            if (hostsToken != null) {
                blockedHosts.add(hostsToken)
                if (isMyFilter) myFilterCount++
                return
            }

            // ABP network rule
            val rule = parseNetworkRule(line, source) ?: return
            if (isMyFilter) myFilterCount++

            // Fast path for pure ||domain^ without modifiers
            if (rule.pattern.isEmpty() && rule.domainAnchor != null && rule.typeMask == 0 &&
                rule.thirdParty == null && rule.includeDomains == null && rule.excludeDomains == null &&
                !rule.important
            ) {
                if (rule.isException) exceptionHosts.add(rule.domainAnchor)
                else blockedHosts.add(rule.domainAnchor)
                filterCount++
                return
            }

            val hMap = if (rule.isException) exceptionHostRules else hostRules
            val tMap = if (rule.isException) exceptionTokenRules else tokenRules
            val fbList = if (rule.isException) exceptionFallbackRules else fallbackRules

            if (rule.domainAnchor != null) {
                hMap.getOrPut(rule.domainAnchor) { ArrayList() }.add(rule)
            } else {
                val tok = pickBestToken(rule.pattern)
                if (tok != null) {
                    tMap.getOrPut(tok) { ArrayList() }.add(rule)
                } else {
                    fbList.add(rule)
                }
            }
            filterCount++
        }

        // 1. Bundled adblock.txt
        try {
            BufferedReader(
                InputStreamReader(context.assets.open(ASSET), StandardCharsets.UTF_8)
            ).use { reader ->
                var line: String?
                var count = 0
                while (reader.readLine().also { line = it } != null && count < MAX_LINES_PER_LIST) {
                    addLine(line.orEmpty(), "Built-in", false)
                    count++
                }
            }
        } catch (_: Throwable) {
        }

        // 2. Enabled cached subscriptions
        for (sub in subs) {
            if (!sub.enabled) continue
            val f = subscriptionFile(context, sub.id)
            if (!f.exists() || f.length() == 0L) continue
            try {
                BufferedReader(
                    InputStreamReader(FileInputStream(f), StandardCharsets.UTF_8)
                ).use { reader ->
                    var line: String?
                    var count = 0
                    while (reader.readLine().also { line = it } != null && count < MAX_LINES_PER_LIST) {
                        addLine(line.orEmpty(), sub.name, false)
                        count++
                    }
                }
            } catch (_: Throwable) {
            }
        }

        // 3. My filters (user rules & Mark as Ad cosmetic rules)
        val myFile = File(context.filesDir, MY_FILTERS_FILE)
        if (myFile.exists() && myFile.length() > 0L) {
            try {
                BufferedReader(
                    InputStreamReader(FileInputStream(myFile), StandardCharsets.UTF_8)
                ).use { reader ->
                    var line: String?
                    var count = 0
                    while (reader.readLine().also { line = it } != null && count < 50_000) {
                        addLine(line.orEmpty(), "My filters", true)
                        count++
                    }
                }
            } catch (_: Throwable) {
            }
        }

        engine = CompiledEngine(
            blockedHosts = blockedHosts,
            exceptionHosts = exceptionHosts,
            hostRules = hostRules,
            tokenRules = tokenRules,
            fallbackRules = fallbackRules,
            exceptionHostRules = exceptionHostRules,
            exceptionTokenRules = exceptionTokenRules,
            exceptionFallbackRules = exceptionFallbackRules,
            genericCosmetic = genericCosmetic,
            hostCosmetic = hostCosmetic,
            hostCosmeticExceptions = hostCosmeticExceptions,
            allowlistedHosts = allowlist,
            redirectAllowlistedHosts = redirectAllowlist,
            filterRuleCount = filterCount,
            cosmeticRuleCount = cosmeticCount,
            myFilterRuleCount = myFilterCount
        )

        _stats.value = _stats.value.copy(
            totalRules = blockedHosts.size + filterCount + cosmeticCount,
            hostRules = blockedHosts.size,
            filterRules = filterCount,
            cosmeticRules = cosmeticCount,
            myFilterRules = myFilterCount,
            subscriptions = subs,
            allowlistedHosts = allowlist,
            redirectAllowlistedHosts = redirectAllowlist,
            blockedPopups = prefs.getInt(PREF_BLOCKED_POPUPS, 0)
        )
    }

    private fun parseHostsLine(line: String): String? {
        if (line.contains('$') || line.contains('/') || line.contains('*') || line.contains('^')) {
            return null
        }
        val clean = line.substringBefore('#').trim().lowercase(Locale.US)
        if (clean.isEmpty()) return null
        val host = when {
            clean.startsWith("0.0.0.0 ") -> clean.removePrefix("0.0.0.0 ").trim()
            clean.startsWith("127.0.0.1 ") -> clean.removePrefix("127.0.0.1 ").trim()
            clean.startsWith("::1 ") -> clean.removePrefix("::1 ").trim()
            else -> clean
        }
        if (host.startsWith("localhost") || !HOST_ONLY_REGEX.matches(host)) return null
        return host.removePrefix("www.")
    }

    private fun parseNetworkRule(rawLine: String, source: String): NetRule? {
        var line = rawLine
        var isException = false
        if (line.startsWith("@@")) {
            isException = true
            line = line.substring(2)
        }
        if (line.isEmpty()) return null

        // Split options after last unescaped '$'
        var body = line
        var optsPart = ""
        val dollarIdx = line.lastIndexOf('$')
        if (dollarIdx >= 0) {
            body = line.substring(0, dollarIdx)
            optsPart = line.substring(dollarIdx + 1)
        }
        if (body.isEmpty() || body.startsWith("/") && body.endsWith("/") && body.length > 2) {
            // Skip raw regex rules to keep hot-path lightweight
            return null
        }

        var typeMask = 0
        var thirdParty: Boolean? = null
        var important = false
        var includeDomains: MutableList<String>? = null
        var excludeDomains: MutableList<String>? = null

        if (optsPart.isNotEmpty()) {
            for (rawOpt in optsPart.split(',')) {
                val opt = rawOpt.trim().lowercase(Locale.US)
                if (opt.isEmpty()) continue
                when {
                    opt == "third-party" || opt == "3p" -> thirdParty = true
                    opt == "~third-party" || opt == "first-party" || opt == "1p" -> thirdParty = false
                    opt == "important" -> important = true
                    opt == "script" -> typeMask = typeMask or AdRequestType.SCRIPT.bit
                    opt == "image" -> typeMask = typeMask or AdRequestType.IMAGE.bit
                    opt == "stylesheet" || opt == "css" -> typeMask = typeMask or AdRequestType.STYLESHEET.bit
                    opt == "subdocument" || opt == "frame" -> typeMask = typeMask or AdRequestType.SUBDOCUMENT.bit
                    opt == "xmlhttprequest" || opt == "xhr" -> typeMask = typeMask or AdRequestType.XHR.bit
                    opt == "media" -> typeMask = typeMask or AdRequestType.MEDIA.bit
                    opt == "document" -> typeMask = typeMask or AdRequestType.DOCUMENT.bit
                    opt == "popup" -> typeMask = typeMask or AdRequestType.POPUP.bit
                    opt.startsWith("domain=") -> {
                        for (dom in opt.removePrefix("domain=").split('|')) {
                            val d = dom.trim()
                            if (d.startsWith("~")) {
                                val clean = cleanHost(d.substring(1))
                                if (clean.isNotEmpty()) {
                                    if (excludeDomains == null) excludeDomains = ArrayList()
                                    excludeDomains!!.add(clean)
                                }
                            } else {
                                val clean = cleanHost(d)
                                if (clean.isNotEmpty()) {
                                    if (includeDomains == null) includeDomains = ArrayList()
                                    includeDomains!!.add(clean)
                                }
                            }
                        }
                    }
                    // Skip any rule with unsupported modifiers ($badfilter, $generichide, $elemhide,
                    // $csp=, $removeparam=, $redirect=, $denyallow=, $header=, $ping, $font, etc.)
                    // so they never degrade into overly broad full-domain block rules.
                    else -> return null
                }
            }
        }

        var pattern = body.lowercase(Locale.US)
        var anchorStart = false
        var anchorEnd = false
        var domainAnchor: String? = null

        if (pattern.endsWith("|")) {
            anchorEnd = true
            pattern = pattern.dropLast(1)
        }
        if (pattern.startsWith("||")) {
            val rest = pattern.substring(2)
            val sepIdx = rest.indexOfFirst { it == '^' || it == '/' || it == '*' || it == '?' }
            val hostPart = if (sepIdx >= 0) rest.substring(0, sepIdx) else rest
            val cleanedHost = cleanHost(hostPart)
            if (cleanedHost.isNotEmpty() && HOST_ONLY_REGEX.matches(cleanedHost)) {
                domainAnchor = cleanedHost
                pattern = if (sepIdx >= 0) rest.substring(sepIdx).removePrefix("^") else ""
            } else {
                pattern = rest
            }
        } else if (pattern.startsWith("|")) {
            anchorStart = true
            pattern = pattern.substring(1)
        }

        // Never compile an empty match-all network rule
        if (domainAnchor == null && pattern.isEmpty()) return null

        return NetRule(
            raw = rawLine,
            source = source,
            isException = isException,
            domainAnchor = domainAnchor,
            pattern = pattern,
            anchorStart = anchorStart,
            anchorEnd = anchorEnd,
            typeMask = typeMask,
            thirdParty = thirdParty,
            includeDomains = includeDomains,
            excludeDomains = excludeDomains,
            important = important
        )
    }

    private fun extractTokens(urlLower: String): List<String> {
        val out = ArrayList<String>(12)
        for (m in TOKEN_REGEX.findAll(urlLower)) {
            out.add(m.value)
            if (out.size >= 24) break
        }
        return out
    }

    private fun pickBestToken(pattern: String): String? {
        var best: String? = null
        for (m in TOKEN_REGEX.findAll(pattern)) {
            val t = m.value
            if (t == "http" || t == "https" || t == "www" || t == "com" || t == "org" || t == "net") continue
            if (best == null || t.length > best.length) best = t
        }
        return best
    }

    private fun inferRequestType(urlLower: String, acceptHeader: String?): AdRequestType {
        val path = urlLower.substringBefore('?').substringBefore('#')
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> AdRequestType.SCRIPT
            path.endsWith(".css") -> AdRequestType.STYLESHEET
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                path.endsWith(".ico") -> AdRequestType.IMAGE
            path.endsWith(".mp4") || path.endsWith(".m3u8") || path.endsWith(".mpd") ||
                path.endsWith(".webm") || path.endsWith(".mp3") -> AdRequestType.MEDIA
            acceptHeader?.contains("text/css", ignoreCase = true) == true -> AdRequestType.STYLESHEET
            acceptHeader?.contains("image/", ignoreCase = true) == true -> AdRequestType.IMAGE
            acceptHeader?.contains("text/html", ignoreCase = true) == true -> AdRequestType.SUBDOCUMENT
            acceptHeader?.contains("application/json", ignoreCase = true) == true -> AdRequestType.XHR
            acceptHeader?.contains("javascript", ignoreCase = true) == true -> AdRequestType.SCRIPT
            else -> AdRequestType.OTHER
        }
    }

    private fun migrateLegacyAdRules(context: Context) {
        val prefs = PrefsStore.prefs(context)
        if (prefs.getBoolean(PREF_MIGRATED_LEGACY, false)) return
        val lines = ArrayList<String>()
        for ((k, v) in prefs.all) {
            if (!k.startsWith("ad_rules_")) continue
            val host = cleanHost(k.removePrefix("ad_rules_"))
            val raw = v as? String ?: continue
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val sel = arr.optString(i).trim()
                    if (sel.isNotEmpty() && !SAFE_CSS_REJECT.containsMatchIn(sel)) {
                        lines.add(if (host.isNotEmpty()) "$host##$sel" else "##$sel")
                    }
                }
            } catch (_: Throwable) {
            }
        }
        if (lines.isNotEmpty()) {
            val f = File(context.filesDir, MY_FILTERS_FILE)
            val existing = if (f.exists()) f.readText(StandardCharsets.UTF_8) else ""
            val merged = (existing.lineSequence().map { it.trim() }.filter { it.isNotEmpty() } + lines)
                .distinct()
                .joinToString("\n") + "\n"
            f.writeText(merged, StandardCharsets.UTF_8)
        }
        prefs.edit().putBoolean(PREF_MIGRATED_LEGACY, true).apply()
    }

    private fun loadSubscriptionsMeta(prefs: SharedPreferences): List<FilterSubscription> {
        val raw = prefs.getString(PREF_SUBS_META, null)
        val savedById = HashMap<String, FilterSubscription>()
        val customs = ArrayList<FilterSubscription>()
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sub = FilterSubscription(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        url = o.optString("url"),
                        isBuiltIn = o.optBoolean("builtIn", false),
                        enabled = o.optBoolean("enabled", false),
                        ruleCount = o.optInt("count", 0),
                        lastUpdatedMs = o.optLong("updated", 0L),
                        lastError = o.optString("error", "")
                    )
                    if (sub.id.isBlank() || sub.url.isBlank()) continue
                    if (sub.isBuiltIn) savedById[sub.id] = sub else customs.add(sub)
                }
            } catch (_: Throwable) {
            }
        }
        val builtIns = BUILT_IN_SUBS.map { def ->
            val saved = savedById[def.id]
            if (saved != null) {
                def.copy(
                    enabled = saved.enabled,
                    ruleCount = saved.ruleCount,
                    lastUpdatedMs = saved.lastUpdatedMs,
                    lastError = saved.lastError
                )
            } else def
        }
        return builtIns + customs
    }

    private fun saveSubscriptionsMeta(prefs: SharedPreferences, subs: List<FilterSubscription>) {
        val arr = JSONArray()
        for (s in subs) {
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("url", s.url)
                put("builtIn", s.isBuiltIn)
                put("enabled", s.enabled)
                put("count", s.ruleCount)
                put("updated", s.lastUpdatedMs)
                put("error", s.lastError)
            })
        }
        prefs.edit().putString(PREF_SUBS_META, arr.toString()).apply()
    }

    private fun subscriptionFile(context: Context, id: String): File {
        val safe = id.replace(Regex("[^a-zA-Z0-9_-]"), "").ifEmpty { "list" }
        return File(File(context.filesDir, LISTS_DIR), "$safe.txt")
    }

    private fun readHostSet(prefs: SharedPreferences, key: String): Set<String> {
        val raw = prefs.getString(key, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            val set = LinkedHashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val h = cleanHost(arr.optString(i))
                if (h.isNotEmpty()) set.add(h)
            }
            set
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun writeHostSet(prefs: SharedPreferences, key: String, hosts: Set<String>) {
        val arr = JSONArray()
        hosts.sorted().forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun downloadText(rawUrl: String): String {
        val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HyperBrowser/3.1 FilterUpdater")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            val sb = StringBuilder()
            var totalBytes = 0
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                val buf = CharArray(8192)
                var read: Int
                while (reader.read(buf).also { read = it } != -1) {
                    totalBytes += read
                    if (totalBytes > MAX_DOWNLOAD_BYTES) break
                    sb.append(buf, 0, read)
                }
            }
            return sb.toString()
        } finally {
            conn.disconnect()
        }
    }

    private fun countValidLines(content: String): Int {
        var count = 0
        for (line in content.lineSequence()) {
            val t = line.trim()
            if (t.isNotEmpty() && t[0] != '!' && t[0] != '#' && t[0] != '[') count++
        }
        return count
    }

    private fun isOnUnmeteredNetwork(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_WIFI
            }
        } catch (_: Throwable) {
            false
        }
    }
}

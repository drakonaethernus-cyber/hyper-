/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.browser

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebView
import com.cryndal.browser.media.DownloadApps

data class TabSnapshot(
    val id: String,
    val url: String,
    val title: String,
    val isIncognito: Boolean,
    val isLoading: Boolean,
    val progress: Int,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val blockedAds: Int = 0,
    val blockedPopups: Int = 0,
    val blockedRedirects: Int = 0,
    val thumb: Bitmap? = null
)

data class ClosedTabRecord(
    val url: String,
    val title: String
)

data class ReaderData(
    val url: String,
    val title: String,
    val byline: String,
    val siteName: String,
    val paragraphs: List<String>,
    val minutes: Int
)

data class SavedSite(
    val name: String,
    val url: String
)

data class PageRecord(
    val title: String,
    val url: String,
    val visits: Int = 1,
    val lastAt: Long = 0L
)

data class SuggestItem(
    val kind: String, // "public", "search", "history", "star"
    val title: String,
    val subtitle: String?,
    val target: String
)

data class AutofillPrompt(
    val host: String,
    val user: String,
    val pass: String
)

data class LinkSheetData(
    val link: String,
    val text: String,
    val video: String
)

data class DownloadConfirmData(
    val url: String,
    val ua: String?,
    val cd: String?,
    val mime: String?,
    val length: Long,
    val fileName: String,
    val folder: String
)

data class DownloadPickerData(
    val url: String,
    val ua: String?,
    val cd: String?,
    val mime: String?,
    val length: Long,
    val apps: List<DownloadApps.App>
)

data class TubePickerData(
    val pageUrl: String,
    val videoId: String?,
    val fileName: String
)

sealed class TubeInstallPhase {
    data object Idle : TubeInstallPhase()
    data object Fetching : TubeInstallPhase()
    data class Downloading(
        val version: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : TubeInstallPhase()
    data class ReadyToInstall(
        val version: String,
        val apkUri: String
    ) : TubeInstallPhase()
    data class Error(val message: String) : TubeInstallPhase()
}

data class PendingSslWarning(
    val url: String,
    val handler: SslErrorHandler
)

enum class JsDialogKind {
    ALERT,
    CONFIRM,
    PROMPT,
    BEFORE_UNLOAD
}

data class JsDialogPrompt(
    val kind: JsDialogKind,
    val url: String,
    val message: String,
    val defaultValue: String = "",
    val jsResult: JsResult? = null,
    val jsPromptResult: JsPromptResult? = null
)

data class SitePermissionPrompt(
    val origin: String,
    val resources: List<String>,
    val request: PermissionRequest
)

data class WebNotificationPermissionPrompt(
    val requestId: String,
    val origin: String,
    val host: String,
    val pageUrl: String,
    val tabId: String,
    val isIncognito: Boolean
)

data class UndoClosedTabBanner(
    val url: String,
    val title: String
)

data class UpdatePromptData(
    val version: String,
    val apkUrl: String?,
    val notes: String = "",
    val releaseUrl: String = ""
)

data class DoneBannerData(
    val name: String,
    val uriString: String,
    val mime: String
)

data class NetworkLogEntry(
    val id: String,
    val url: String,
    val host: String,
    val isMainFrame: Boolean,
    val blocked: Boolean,
    val timestamp: Long,
    val reason: String = "",
    val kind: String = ""
)

data class BlockedNavBanner(
    val url: String,
    val host: String,
    val reason: String,
    val isPopup: Boolean,
    val originHost: String = "",
    val needsDecision: Boolean = false
)

data class SniffedResource(
    val url: String,
    val kind: String, // "video", "audio", "image", "script", "doc", "other"
    val label: String
)

data class SavedOfflinePage(
    val id: String,
    val title: String,
    val url: String,
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val savedAt: Long
)

data class AdRuleCandidate(
    val host: String,
    val selector: String
)

data class ReadAloudState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val title: String = "",
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val speed: Float = 1.0f
)

enum class UserAgentPreset(val id: String, val label: String, val ua: String?) {
    MOBILE("mobile", "Android celular (padrão)", null),
    DESKTOP(
        "desktop",
        "Chrome para computador (Linux)",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    ),
    TABLET(
        "tablet",
        "Android Tablet",
        "Mozilla/5.0 (Linux; Android 14; Pixel Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    ),
    IPHONE(
        "iphone",
        "iPhone Safari",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"
    ),
    CUSTOM("custom", "Agente do usuário personalizado", null)
}

enum class OrientationMode(val id: String, val label: String, val androidOrientation: Int) {
    AUTO("auto", "Girar automaticamente", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT("portrait", "Vertical", ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT),
    LANDSCAPE("landscape", "Horizontal", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
}

enum class HideBarsMode(val id: String) {
    BOTH("both"),
    TOP_ONLY("top"),
    BOTTOM_ONLY("bottom"),
    NONE("none");

    companion object {
        fun fromId(id: String?): HideBarsMode = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class MenuActionId(val defaultTitle: String) {
    // Page 1
    AI_ASSISTANT("IA"),
    NIGHT_MODE("Modo noturno"),
    BOOKMARKS("Favoritos"),
    HISTORY("Histórico"),
    DOWNLOADS("Downloads"),
    INCOGNITO("Modo anônimo"),
    SHARE("Compartilhar"),
    DESKTOP_SITE("Site para computador"),
    EXTENSIONS("Extensões"),
    SETTINGS("Configurações"),

    // Page 2
    ADD_BOOKMARK("Adicionar favorito"),
    FIND_IN_PAGE("Localizar na página"),
    SAVE_PAGE("Salvar"),
    SAVED_PAGES("Páginas salvas"),
    TRANSLATE("Traduzir"),
    VIEW_SOURCE("Ver código-fonte"),
    FULLSCREEN("Tela cheia"),
    SHOW_IMAGES("Mostrar imagens"),
    RESOURCE_SNIFFER("Farejador de mídia"),
    USER_AGENT("Agente do usuário"),
    NETWORK_LOG("Registro de rede"),

    // Page 3
    SCAN_QR("Ler código QR"),
    ADD_TO_HOME("Adicionar à tela inicial"),
    READ_ALOUD("Ler em voz alta"),
    ORIENTATION("Orientação"),
    AD_BLOCKING("Bloqueio de anúncios"),
    MARK_AS_AD("Marcar como anúncio"),
    TEXT_SIZE("Tamanho do texto"),
    CLEAR_DATA("Limpar dados"),
    DEFAULT_BROWSER("Navegador padrão"),
    CUSTOMIZE_MENU("Personalizar menu")
}

data class MenuConfigItem(
    val id: MenuActionId,
    val visible: Boolean = true
)

data class TabHolder(
    val id: String,
    var url: String,
    var title: String = "",
    val isIncognito: Boolean = false,
    var isLoading: Boolean = false,
    var progress: Int = 0,
    @Volatile var blockedAds: Int = 0,
    var lastGood: String? = null,
    var lastErrorUrl: String? = null,
    var skipInitialLoad: Boolean = false,
    var openerTabId: String? = null,
    var openerUrl: String? = null,
    var returnUrl: String? = null,
    var openedWithoutGesture: Boolean = false,
    var webView: WebView? = null,
    var thumb: Bitmap? = null,
    var lastThumbUrl: String = "",
    @Volatile var blockedPopups: Int = 0,
    @Volatile var blockedRedirects: Int = 0,
    var lastRedirectHopAtMs: Long = 0L,
    var redirectHopCount: Int = 0,
    var redirectBaseDomain: String = "",
    var lastApprovedRedirectDomain: String = "",
    var pageCommittedAtMs: Long = 0L,
    var urlChangedAtMs: Long = 0L,
    var lastJsAlertAtMs: Long = 0L,
    var lastActivatedAtMs: Long = 0L,
    var savedWebState: Bundle? = null,
    var savedScrollX: Int = 0,
    var savedScrollY: Int = 0,
    var pendingScrollRestore: Boolean = false
)

enum class BrowserToolId {
    READER_MODE,
    PLAY_VIDEO,
    PRINT_PAGE,
    PAGE_QR,
    COPY_CLEAN_URL,
    FORCE_COPY,
    PAGE_STATS,
    SCROLL_TOP,
    SCROLL_BOTTOM,
    REOPEN_TAB,
    AUTOFILL_LOGIN,
    CLEAR_SITE_COOKIES,
    AUTO_SCROLL,
    EYE_CARE_FILTER,
    PAGE_SCREENSHOT,
    EXTRACT_LINKS
}

data class AutoScrollState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val speedMultiplier: Float = 1f
)

data class ExtractedLinkItem(
    val title: String,
    val url: String
)

data class PageStatsData(
    val title: String,
    val url: String,
    val words: Int,
    val readMinutes: Int,
    val links: Int,
    val images: Int,
    val scripts: Int,
    val isHttps: Boolean
)

enum class BrowserOverlay {
    NONE,
    TABS,
    MENU,
    READER,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    SAVED_PAGES,
    RESOURCE_SNIFFER,
    NETWORK_LOG,
    AI_ASSISTANT
}

object StartupMode {
    const val PREF_MODE = "startup_mode"
    const val PREF_CUSTOM_URL = "startup_custom_url"
    const val PREF_PREFER_WEB = "startup_prefer_web"

    const val CONTINUE = "continue"
    const val HOME = "home"
    const val CUSTOM = "custom"

    fun resolve(prefs: android.content.SharedPreferences): String {
        val explicit = prefs.getString(PREF_MODE, null)
        return when (explicit) {
            CONTINUE, HOME, CUSTOM -> explicit
            else -> if (prefs.getBoolean("restore", true)) CONTINUE else HOME
        }
    }

    fun normalizeCustomUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val candidate = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val uri = android.net.Uri.parse(candidate)
            val host = uri.host.orEmpty()
            if (host.isBlank() || (!host.contains('.') && host != "localhost")) null else candidate
        } catch (_: Throwable) {
            null
        }
    }
}

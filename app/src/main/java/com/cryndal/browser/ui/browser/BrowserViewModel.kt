/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.net.http.SslError
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.PowerManager
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.util.Log
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cryndal.browser.BuildConfig
import com.cryndal.browser.MainActivity
import com.cryndal.browser.R
import com.cryndal.browser.ai.AiAttachment
import com.cryndal.browser.ai.AiAttachmentHelper
import com.cryndal.browser.ai.AiChatSession
import com.cryndal.browser.ai.AiConfigState
import com.cryndal.browser.ai.AiMessage
import com.cryndal.browser.ai.AiRepository
import com.cryndal.browser.ai.AiThinkingLevel
import com.cryndal.browser.ai.HyperAiRepository
import com.cryndal.browser.ai.CustomApiProvider
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.AdBlockDecision
import com.cryndal.browser.core.ApkProvider
import com.cryndal.browser.core.BrowserRole
import com.cryndal.browser.core.DownloadRecord
import com.cryndal.browser.core.Favicon
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.Langs
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.WebEngine
import com.cryndal.browser.extensions.ExtensionsEngine
import com.cryndal.browser.extensions.PendingScriptInstall
import com.cryndal.browser.extensions.RunAtPhase
import com.cryndal.browser.media.DownloadApps
import com.cryndal.browser.media.DownloadFolder
import com.cryndal.browser.media.Downloader
import com.cryndal.browser.media.MediaCandidate
import com.cryndal.browser.media.MediaFinder
import com.cryndal.browser.media.Notify
import com.cryndal.browser.media.Pot
import com.cryndal.browser.media.Tube
import com.cryndal.browser.media.TubeInstaller
import com.cryndal.browser.media.Updater
import com.cryndal.browser.media.VideoHunter
import com.cryndal.browser.security.Autofill
import com.cryndal.browser.security.Creds
import com.cryndal.browser.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

data class ThemeHexSpec(
    val bgHex: String = "ffffff",
    val surfaceHex: String = "f3f7f5",
    val surface2Hex: String = "e9f0ec",
    val textHex: String = "0d1412",
    val mutedHex: String = "667471",
    val accentHex: String = "007a5a",
    val onAccentHex: String = "ffffff",
    val lineHex: String = "e4ebe7",
    val isDark: Boolean = false
)

data class PlayerLaunchRequest(
    val url: String,
    val title: String,
    val cookie: String,
    val referer: String,
    val agent: String,
    val audioUrl: String = "",
    val origin: String = "",
    val pageUrl: String = "",
    val qualitiesJson: String = "",
    val nextEpisodeUrl: String = ""
)

private data class MediaRequestMeta(
    val referer: String = "",
    val origin: String = "",
    val userAgent: String = ""
)

data class PendingDownloadPerm(
    val url: String,
    val ua: String?,
    val cd: String?,
    val mime: String?,
    val length: Long
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        const val HOME_ASSET = "file:///android_asset/home.html"
        const val MAX_TABS = 50
        private const val SITES_REV = 5
        private val OLD_SITE_URLS = setOf(
            "https://www.youtube.com",
            "https://en.m.wikipedia.org",
            "https://www.bbc.com/bengali",
            "https://www.bbc.com/news",
            "https://www.prothomalo.com",
            "https://bn.wikipedia.org",
            "https://translate.google.com"
        )
        private val TUBE_PKGS = arrayOf("com.cryndal.tube", "com.skyble.tube", "com.skyble.tube.plugin")
        private val TUBE_ACTIONS = arrayOf(
            "com.cryndal.tube.OPEN",
            "com.skyble.tube.OPEN",
            "com.skyble.tube.plugin.OPEN"
        )
        private val MEDIA_EXT = arrayOf(".m3u8", ".mpd", ".mp4", ".m4v", ".webm", ".mkv", ".mp3", ".m4a")
    }

    private val appCtx: Context = application.applicationContext
    private val prefs = PrefsStore.prefs(appCtx)

    private val holders = mutableListOf<TabHolder>()
    private val sniffed = Collections.synchronizedMap(WeakHashMap<WebView, LinkedHashMap<String, Long>>())
    private val sniffedMeta = Collections.synchronizedMap(HashMap<String, MediaRequestMeta>())
    private val inlineFallbackHosts = Collections.synchronizedSet(HashSet<String>())
    private val retriedSubframes = Collections.synchronizedMap(HashMap<String, Long>())
    private var lastPlayerOpenUrl: String = ""
    private var lastPlayerOpenAt: Long = 0L
    private val badAds = HashSet<String>()

    private var themeHex = ThemeHexSpec()
    private var uaMobile: String = ""
    private var uaDesktop: String =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    private var uaTablet: String =
        "Mozilla/5.0 (Linux; Android 14; Pixel Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    private var suggestJob: Job? = null
    private var thumbJob: Job? = null
    private var publishTabsJob: Job? = null
    private var undoBannerJob: Job? = null
    private var thumbCaptureInFlight = false
    private var suggestRemoteQuery = ""
    private var suggestRemote = emptyList<String>()

    private var lastAutoHost = ""
    private var lastUpdateShown: String? = null
    private var updateCheckedAt = 0L
    private var startupUpdateChecked = false
    private var startupDefaultPromptChecked = false
    private var scrollDeltaAccum = 0
    private var lastBarToggleAtMs = 0L

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var customViewToken: Long = 0L
    private var skipNextSessionSaveOnPause: Boolean = false
    private var lastActiveNormalTabId: String? = null

    private val _tabs = MutableStateFlow<List<TabSnapshot>>(emptyList())
    val tabs: StateFlow<List<TabSnapshot>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    // Tabs whose WebView stays attached (hidden behind the active one) so
    // switching back does not reload the page or re-run site verification.
    private val _retainedTabIds = MutableStateFlow<List<String>>(emptyList())
    val retainedTabIds: StateFlow<List<String>> = _retainedTabIds.asStateFlow()

    private val _addressText = MutableStateFlow("")
    val addressText: StateFlow<String> = _addressText.asStateFlow()

    private val _isUrlFocused = MutableStateFlow(false)
    val isUrlFocused: StateFlow<Boolean> = _isUrlFocused.asStateFlow()

    private val _overlay = MutableStateFlow(BrowserOverlay.NONE)
    val overlay: StateFlow<BrowserOverlay> = _overlay.asStateFlow()

    private val _suggestions = MutableStateFlow<List<SuggestItem>>(emptyList())
    val suggestions: StateFlow<List<SuggestItem>> = _suggestions.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<PageRecord>>(emptyList())
    val bookmarks: StateFlow<List<PageRecord>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<PageRecord>>(emptyList())
    val history: StateFlow<List<PageRecord>> = _history.asStateFlow()

    private val _sites = MutableStateFlow<List<SavedSite>>(emptyList())
    val sites: StateFlow<List<SavedSite>> = _sites.asStateFlow()

    val activeDownloads = Downloader.activeFlow
    val downloadLastError = Downloader.lastError
    val downloadHistory: StateFlow<List<DownloadRecord>> = PrefsStore.records

    private val _doneBanner = MutableStateFlow<DoneBannerData?>(null)
    val doneBanner: StateFlow<DoneBannerData?> = _doneBanner.asStateFlow()

    private val _autofillPrompt = MutableStateFlow<AutofillPrompt?>(null)
    val autofillPrompt: StateFlow<AutofillPrompt?> = _autofillPrompt.asStateFlow()

    private val _saveCredPrompt = MutableStateFlow<AutofillPrompt?>(null)
    val saveCredPrompt: StateFlow<AutofillPrompt?> = _saveCredPrompt.asStateFlow()

    private val _pendingSsl = MutableStateFlow<PendingSslWarning?>(null)
    val pendingSsl: StateFlow<PendingSslWarning?> = _pendingSsl.asStateFlow()

    private val _jsDialogPrompt = MutableStateFlow<JsDialogPrompt?>(null)
    val jsDialogPrompt: StateFlow<JsDialogPrompt?> = _jsDialogPrompt.asStateFlow()

    private val _sitePermissionPrompt = MutableStateFlow<SitePermissionPrompt?>(null)
    val sitePermissionPrompt: StateFlow<SitePermissionPrompt?> = _sitePermissionPrompt.asStateFlow()

    private val _webNotificationPrompt = MutableStateFlow<WebNotificationPermissionPrompt?>(null)
    val webNotificationPrompt: StateFlow<WebNotificationPermissionPrompt?> = _webNotificationPrompt.asStateFlow()

    private val incognitoNotifPerms = ConcurrentHashMap<String, String>()
    private var pendingWebNotifPromptAfterOsPerm: WebNotificationPermissionPrompt? = null
    private var pendingSiteNotifToggle: Triple<String, String, Boolean>? = null

    private val _siteNotifVersion = MutableStateFlow(0)
    val siteNotifVersion: StateFlow<Int> = _siteNotifVersion.asStateFlow()

    private val _undoClosedBanner = MutableStateFlow<UndoClosedTabBanner?>(null)
    val undoClosedBanner: StateFlow<UndoClosedTabBanner?> = _undoClosedBanner.asStateFlow()

    private val _pullToRefreshEnabled = MutableStateFlow(prefs.getBoolean("pull_refresh", true))
    val pullToRefreshEnabled: StateFlow<Boolean> = _pullToRefreshEnabled.asStateFlow()

    private val _profileHeader = MutableStateFlow<Pair<String, ImageBitmap?>>(Pair("", null))
    val profileHeader: StateFlow<Pair<String, ImageBitmap?>> = _profileHeader.asStateFlow()

    private val _linkSheet = MutableStateFlow<LinkSheetData?>(null)
    val linkSheet: StateFlow<LinkSheetData?> = _linkSheet.asStateFlow()

    private val _mediaPicker = MutableStateFlow<List<MediaCandidate>?>(null)
    val mediaPicker: StateFlow<List<MediaCandidate>?> = _mediaPicker.asStateFlow()
    private val _mediaResolveStatus = MutableStateFlow<String?>(null)
    val mediaResolveStatus: StateFlow<String?> = _mediaResolveStatus.asStateFlow()
    private val _mediaResolvingUrl = MutableStateFlow<String?>(null)
    val mediaResolvingUrl: StateFlow<String?> = _mediaResolvingUrl.asStateFlow()

    private val _videoPlayerPicker = MutableStateFlow<List<MediaCandidate>?>(null)
    val videoPlayerPicker: StateFlow<List<MediaCandidate>?> = _videoPlayerPicker.asStateFlow()

    private val _tubePicker = MutableStateFlow<TubePickerData?>(null)
    val tubePicker: StateFlow<TubePickerData?> = _tubePicker.asStateFlow()

    private val _tubeInstallPhase = MutableStateFlow<TubeInstallPhase>(TubeInstallPhase.Idle)
    val tubeInstallPhase: StateFlow<TubeInstallPhase> = _tubeInstallPhase.asStateFlow()
    private var tubeDownloadJob: Job? = null

    private val _downloadPicker = MutableStateFlow<DownloadPickerData?>(null)
    val downloadPicker: StateFlow<DownloadPickerData?> = _downloadPicker.asStateFlow()
    private val _downloadConfirm = MutableStateFlow<DownloadConfirmData?>(null)
    val downloadConfirm: StateFlow<DownloadConfirmData?> = _downloadConfirm.asStateFlow()

    private val _translateSheet = MutableStateFlow(false)
    val translateSheet: StateFlow<Boolean> = _translateSheet.asStateFlow()

    private val _langPickerSheet = MutableStateFlow(false)
    val langPickerSheet: StateFlow<Boolean> = _langPickerSheet.asStateFlow()

    private val _siteEditor = MutableStateFlow<Pair<Boolean, SavedSite?>?>(null)
    val siteEditor: StateFlow<Pair<Boolean, SavedSite?>?> = _siteEditor.asStateFlow()

    private val _updatePrompt = MutableStateFlow<UpdatePromptData?>(null)
    val updatePrompt: StateFlow<UpdatePromptData?> = _updatePrompt.asStateFlow()

    private val _knownUpdate = MutableStateFlow<UpdatePromptData?>(null)
    val knownUpdate: StateFlow<UpdatePromptData?> = _knownUpdate.asStateFlow()

    private val _networkCheckText = MutableStateFlow<String?>(null)
    val networkCheckText: StateFlow<String?> = _networkCheckText.asStateFlow()

    private val _aboutDialog = MutableStateFlow(false)
    val aboutDialog: StateFlow<Boolean> = _aboutDialog.asStateFlow()

    private val _isDefaultBrowser = MutableStateFlow(false)
    val isDefaultBrowser: StateFlow<Boolean> = _isDefaultBrowser.asStateFlow()

    private val _defaultBrowserPromptVisible = MutableStateFlow(false)
    val defaultBrowserPromptVisible: StateFlow<Boolean> = _defaultBrowserPromptVisible.asStateFlow()

    private val _findVisible = MutableStateFlow(false)
    val findVisible: StateFlow<Boolean> = _findVisible.asStateFlow()

    private val _findQuery = MutableStateFlow("")
    val findQuery: StateFlow<String> = _findQuery.asStateFlow()

    private val _findMatchText = MutableStateFlow("")
    val findMatchText: StateFlow<String> = _findMatchText.asStateFlow()

    private val _fullscreenView = MutableStateFlow<View?>(null)
    val fullscreenView: StateFlow<View?> = _fullscreenView.asStateFlow()

    private val _desktopMode = MutableStateFlow(false)
    val desktopMode: StateFlow<Boolean> = _desktopMode.asStateFlow()

    private val _forceDark = MutableStateFlow(false)
    val forceDark: StateFlow<Boolean> = _forceDark.asStateFlow()

    private val _adBlockEnabled = MutableStateFlow(prefs.getBoolean("adblock", true))
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()

    private val _jsEnabled = MutableStateFlow(prefs.getBoolean("js", true))
    val jsEnabled: StateFlow<Boolean> = _jsEnabled.asStateFlow()

    private val _imagesEnabled = MutableStateFlow(prefs.getBoolean("images", true))
    val imagesEnabled: StateFlow<Boolean> = _imagesEnabled.asStateFlow()

    private val _sessionBlockedAds = MutableStateFlow(0)
    val sessionBlockedAds: StateFlow<Int> = _sessionBlockedAds.asStateFlow()

    private val _closedTabs = MutableStateFlow<List<ClosedTabRecord>>(emptyList())
    val closedTabs: StateFlow<List<ClosedTabRecord>> = _closedTabs.asStateFlow()

    private val _siteSecurityVisible = MutableStateFlow(false)
    val siteSecurityVisible: StateFlow<Boolean> = _siteSecurityVisible.asStateFlow()

    private val _pageSourceText = MutableStateFlow<Pair<String, String>?>(null)
    val pageSourceText: StateFlow<Pair<String, String>?> = _pageSourceText.asStateFlow()

    private val _readerData = MutableStateFlow<ReaderData?>(null)
    val readerData: StateFlow<ReaderData?> = _readerData.asStateFlow()

    private val _pageQrUrl = MutableStateFlow<String?>(null)
    val pageQrUrl: StateFlow<String?> = _pageQrUrl.asStateFlow()

    private val _pageStats = MutableStateFlow<PageStatsData?>(null)
    val pageStats: StateFlow<PageStatsData?> = _pageStats.asStateFlow()

    private val tabNetworkLogs = ConcurrentHashMap<String, MutableList<NetworkLogEntry>>()
    private val aiRepository: AiRepository = HyperAiRepository()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsChunks: List<String> = emptyList()
    private var ttsIndex = 0
    private var pendingTtsSpeak = false

    private val _themeMode = MutableStateFlow(prefs.getString("theme", ThemeMode.DEFAULT) ?: ThemeMode.DEFAULT)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _materialYou = MutableStateFlow(prefs.getBoolean("materialyou", false))
    val materialYou: StateFlow<Boolean> = _materialYou.asStateFlow()

    private val _profileVersion = MutableStateFlow(0)
    val profileVersion: StateFlow<Int> = _profileVersion.asStateFlow()

    private val _webViewEpoch = MutableStateFlow(0)
    val webViewEpoch: StateFlow<Int> = _webViewEpoch.asStateFlow()

    private val _isFullscreenBrowser = MutableStateFlow(false)
    val isFullscreenBrowser: StateFlow<Boolean> = _isFullscreenBrowser.asStateFlow()

    private val _hideBarsMode = MutableStateFlow(
        HideBarsMode.fromId(prefs.getString("hide_bars_mode", HideBarsMode.NONE.id))
    )
    val hideBarsMode: StateFlow<HideBarsMode> = _hideBarsMode.asStateFlow()

    private val _topBarVisible = MutableStateFlow(true)
    val topBarVisible: StateFlow<Boolean> = _topBarVisible.asStateFlow()

    private val _bottomBarVisible = MutableStateFlow(true)
    val bottomBarVisible: StateFlow<Boolean> = _bottomBarVisible.asStateFlow()

    private val _showBottomAiButton = MutableStateFlow(prefs.getBoolean("bottom_bar_ai", true))
    val showBottomAiButton: StateFlow<Boolean> = _showBottomAiButton.asStateFlow()

    private val _userAgentPreset = MutableStateFlow(
        UserAgentPreset.entries.firstOrNull { it.id == prefs.getString("ua_preset", "mobile") }
            ?: UserAgentPreset.MOBILE
    )
    val userAgentPreset: StateFlow<UserAgentPreset> = _userAgentPreset.asStateFlow()

    private val _customUserAgent = MutableStateFlow(prefs.getString("custom_ua", "") ?: "")
    val customUserAgent: StateFlow<String> = _customUserAgent.asStateFlow()

    private val _orientationMode = MutableStateFlow(
        OrientationMode.entries.firstOrNull { it.id == prefs.getString("orientation", "auto") }
            ?: OrientationMode.AUTO
    )
    val orientationMode: StateFlow<OrientationMode> = _orientationMode.asStateFlow()

    private val _textZoom = MutableStateFlow(prefs.getInt("zoom", 100))
    val textZoom: StateFlow<Int> = _textZoom.asStateFlow()

    private val _savedPages = MutableStateFlow<List<SavedOfflinePage>>(emptyList())
    val savedPages: StateFlow<List<SavedOfflinePage>> = _savedPages.asStateFlow()

    private val _sniffedResources = MutableStateFlow<List<SniffedResource>>(emptyList())
    val sniffedResources: StateFlow<List<SniffedResource>> = _sniffedResources.asStateFlow()

    private val _networkLogs = MutableStateFlow<List<NetworkLogEntry>>(emptyList())
    val networkLogs: StateFlow<List<NetworkLogEntry>> = _networkLogs.asStateFlow()

    private val _readAloud = MutableStateFlow(ReadAloudState())
    val readAloud: StateFlow<ReadAloudState> = _readAloud.asStateFlow()

    private val _markAdActive = MutableStateFlow(false)
    val markAdActive: StateFlow<Boolean> = _markAdActive.asStateFlow()

    private val _pendingAdRule = MutableStateFlow<AdRuleCandidate?>(null)
    val pendingAdRule: StateFlow<AdRuleCandidate?> = _pendingAdRule.asStateFlow()

    private val _blockedNavBanner = MutableStateFlow<BlockedNavBanner?>(null)
    val blockedNavBanner: StateFlow<BlockedNavBanner?> = _blockedNavBanner.asStateFlow()
    private var blockedBannerJob: Job? = null

    private val _aiChatSessions = MutableStateFlow<List<AiChatSession>>(emptyList())
    val aiChatSessions: StateFlow<List<AiChatSession>> = _aiChatSessions.asStateFlow()

    private val _activeAiChatId = MutableStateFlow("")
    val activeAiChatId: StateFlow<String> = _activeAiChatId.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiMessage>> = _aiMessages.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiStreamingText = MutableStateFlow("")
    val aiStreamingText: StateFlow<String> = _aiStreamingText.asStateFlow()

    private val _aiConfig = MutableStateFlow(loadAiConfig())
    val aiConfig: StateFlow<AiConfigState> = _aiConfig.asStateFlow()

    private val _aiAvailableModels = MutableStateFlow(_aiConfig.value.customProvider.quickModels)
    val aiAvailableModels: StateFlow<List<String>> = _aiAvailableModels.asStateFlow()

    private val _aiModelsLoading = MutableStateFlow(false)
    val aiModelsLoading: StateFlow<Boolean> = _aiModelsLoading.asStateFlow()

    private val _aiModelsStatus = MutableStateFlow<String?>(null)
    val aiModelsStatus: StateFlow<String?> = _aiModelsStatus.asStateFlow()

    private val _aiAttachments = MutableStateFlow<List<AiAttachment>>(emptyList())
    val aiAttachments: StateFlow<List<AiAttachment>> = _aiAttachments.asStateFlow()

    private val _aiIncludePageContext = MutableStateFlow(true)
    val aiIncludePageContext: StateFlow<Boolean> = _aiIncludePageContext.asStateFlow()

    private val _menuItems = MutableStateFlow<List<MenuConfigItem>>(emptyList())
    val menuItems: StateFlow<List<MenuConfigItem>> = _menuItems.asStateFlow()

    private val _userAgentDialog = MutableStateFlow(false)
    val userAgentDialog: StateFlow<Boolean> = _userAgentDialog.asStateFlow()

    private val _qrScannerDialog = MutableStateFlow(false)
    val qrScannerDialog: StateFlow<Boolean> = _qrScannerDialog.asStateFlow()

    private val _addToHomeDialog = MutableStateFlow(false)
    val addToHomeDialog: StateFlow<Boolean> = _addToHomeDialog.asStateFlow()

    private val _orientationDialog = MutableStateFlow(false)
    val orientationDialog: StateFlow<Boolean> = _orientationDialog.asStateFlow()

    private val _textSizeDialog = MutableStateFlow(false)
    val textSizeDialog: StateFlow<Boolean> = _textSizeDialog.asStateFlow()

    private val _clearDataDialog = MutableStateFlow(false)
    val clearDataDialog: StateFlow<Boolean> = _clearDataDialog.asStateFlow()

    private val _customizeMenuDialog = MutableStateFlow(false)
    val customizeMenuDialog: StateFlow<Boolean> = _customizeMenuDialog.asStateFlow()

    private val _autoScroll = MutableStateFlow(AutoScrollState())
    val autoScroll: StateFlow<AutoScrollState> = _autoScroll.asStateFlow()
    private var autoScrollJob: Job? = null

    private val _eyeCareEnabled = MutableStateFlow(prefs.getBoolean("eye_care", false))
    val eyeCareEnabled: StateFlow<Boolean> = _eyeCareEnabled.asStateFlow()

    private val _extractedLinks = MutableStateFlow<List<ExtractedLinkItem>?>(null)
    val extractedLinks: StateFlow<List<ExtractedLinkItem>?> = _extractedLinks.asStateFlow()

    private val _pageScreenshot = MutableStateFlow<Pair<String, Bitmap>?>(null)
    val pageScreenshot: StateFlow<Pair<String, Bitmap>?> = _pageScreenshot.asStateFlow()

    private val _pendingScriptInstall = MutableStateFlow<PendingScriptInstall?>(null)
    val pendingScriptInstall: StateFlow<PendingScriptInstall?> = _pendingScriptInstall.asStateFlow()

    private val _activeExtensionsCount = MutableStateFlow(0)
    val activeExtensionsCount: StateFlow<Int> = _activeExtensionsCount.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val nextEpisodeByPage = mutableMapOf<String, String>()
    private val _playerEvents = MutableSharedFlow<PlayerLaunchRequest>(extraBufferCapacity = 4)
    val playerEvents: SharedFlow<PlayerLaunchRequest> = _playerEvents.asSharedFlow()

    private val _apkInstallEvents = MutableSharedFlow<Uri>(extraBufferCapacity = 4)
    val apkInstallEvents: SharedFlow<Uri> = _apkInstallEvents.asSharedFlow()

    private val _fileChooserEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val fileChooserEvents: SharedFlow<Intent> = _fileChooserEvents.asSharedFlow()

    private val _permissionEvents = MutableSharedFlow<PendingDownloadPerm>(extraBufferCapacity = 4)
    val permissionEvents: SharedFlow<PendingDownloadPerm> = _permissionEvents.asSharedFlow()

    private val _webNotifPermissionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val webNotifPermissionEvents: SharedFlow<Unit> = _webNotifPermissionEvents.asSharedFlow()

    init {
        Lang.init(appCtx, prefs)
        val rawUa = try {
            WebSettings.getDefaultUserAgent(appCtx)
        } catch (_: Exception) {
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        }
        uaMobile = cleanWebViewUserAgent(rawUa)
        val chromeVer = Regex("Chrome/(\\d+\\.\\d+\\.\\d+\\.\\d+)").find(uaMobile)?.groupValues?.getOrNull(1)
            ?: "134.0.0.0"
        uaDesktop = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
        uaTablet = "Mozilla/5.0 (Linux; Android 14; Pixel Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"

        configureServiceWorkers()
        refreshProfileHeader()
        reloadPrefsLists()
        loadAiChatSessions()
        _savedPages.value = loadSavedPages()
        _menuItems.value = loadMenuConfig()
        PrefsStore.refreshDownloads(appCtx)
        syncYouTubeTheme()
        // Hyper: extensions/userscripts disabled by user choice.
        _activeExtensionsCount.value = 0

        viewModelScope.launch(Dispatchers.IO) {
            AdBlock.init(appCtx)
            AdBlock.ensureEnabledListsDownloaded(appCtx)
            AdBlock.maybeAutoUpdateOnWifi(appCtx)
        }

        viewModelScope.launch {
            Downloader.completedEvents.collect { ev ->
                if (ev.selfUpdate && ev.uri != null) {
                    _apkInstallEvents.tryEmit(ev.uri)
                } else {
                    _doneBanner.value = DoneBannerData(
                        name = ev.name,
                        uriString = ev.uri?.toString().orEmpty(),
                        mime = ev.mime
                    )
                    delay(9000)
                    if (_doneBanner.value?.name == ev.name) {
                        _doneBanner.value = null
                    }
                }
            }
        }

        restoreSessionOrOpenHome()
    }

    // GitHub live updates (Actions status) break when the blocker or the
    // injected shield/cosmetic/translate scripts touch the page or its
    // polling requests, so GitHub domains bypass site controls entirely.
    private fun isGitHubHost(host: String?): Boolean {
        val h = host?.lowercase(Locale.US).orEmpty()
        return h == "github.com" || h.endsWith(".github.com") ||
            h.endsWith(".githubusercontent.com") || h.endsWith(".githubassets.com") ||
            h == "githubassets.com"
    }

    private fun isGitHubUrl(url: String?): Boolean =
        isGitHubHost(try { Uri.parse(url.orEmpty()).host } catch (_: Exception) { null })

    // Endereço de arquivo para baixar, não de página: tocar nele não pode
    // substituir a página atual (GitHub builds -> release-assets tela preta).
    private fun isDownloadUrl(url: String?): Boolean {
        val uri = try { Uri.parse(url.orEmpty()) } catch (_: Exception) { return false }
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.startsWith("release-assets.")) return true
        val path = uri.path?.lowercase(Locale.US).orEmpty()
        if (path.contains("/releases/download/")) return true
        val ext = path.substringAfterLast('.', "")
        return ext in setOf(
            "apk", "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "exe", "msi",
            "dmg", "iso", "img", "deb", "rpm", "epub", "mobi", "docx", "xlsx", "pptx"
        )
    }

    private fun downloadMimeFor(url: String): String? {
        val ext = try {
            Uri.parse(url).path?.substringAfterLast('.', "")?.lowercase(Locale.US)
        } catch (_: Exception) { null }
        if (ext == "apk") return "application/vnd.android.package-archive"
        return ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
    }

    private fun cleanWebViewUserAgent(raw: String): String {
        return raw
            .replace("; wv)", ")")
            .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    private fun newBlankResponse(): WebResourceResponse {
        val empty = ByteArrayInputStream(ByteArray(0))
        return if (Build.VERSION.SDK_INT >= 21) {
            WebResourceResponse("text/plain", "UTF-8", 200, "OK", emptyMap(), empty)
        } else {
            WebResourceResponse("text/plain", "UTF-8", empty)
        }
    }

    private fun configureServiceWorkers() {
        if (Build.VERSION.SDK_INT < 24) return
        try {
            val sw = ServiceWorkerController.getInstance()
            sw.serviceWorkerWebSettings.apply {
                allowContentAccess = true
                allowFileAccess = true
                blockNetworkLoads = false
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            sw.setServiceWorkerClient(object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest?): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    val u = uri.toString()
                    // Never break streaming manifests/media via SW interceptor without page context
                    val mediaKind = MediaFinder.classifyUrl(u)
                    if (mediaKind == "stream" || mediaKind == "video" || mediaKind == "audio") {
                        return null
                    }
                    if (prefs.getBoolean("adblock", true) && !isGitHubHost(uri.host)) {
                        val decision = AdBlock.evaluateRequest(
                            requestUrl = u,
                            requestHost = uri.host,
                            pageUrl = null,
                            acceptHeader = request?.requestHeaders?.get("Accept")
                                ?: request?.requestHeaders?.get("accept"),
                            isMainFrame = false
                        )
                        if (decision.blocked) return newBlankResponse()
                    }
                    return null
                }
            })
        } catch (_: Throwable) {
        }
    }

    private fun refreshProfileHeader() {
        viewModelScope.launch(Dispatchers.IO) {
            val name = prefs.getString("profile.name", "").orEmpty()
                .ifEmpty { prefs.getString("profile_name", "").orEmpty() }
            val bmp = com.cryndal.browser.security.Backup.existingAvatarFile(appCtx)?.let { file ->
                try {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val targetPx = 128
                    var sample = 1
                    while (opts.outWidth / sample > targetPx * 2 || opts.outHeight / sample > targetPx * 2) {
                        sample *= 2
                    }
                    BitmapFactory.Options().apply { inSampleSize = sample }.let {
                        BitmapFactory.decodeFile(file.absolutePath, it)?.asImageBitmap()
                    }
                } catch (_: Throwable) {
                    null
                }
            }
            _profileHeader.value = name to bmp
        }
    }

    fun onStartupUpdateCheck() {
        // Hyper: upstream Cryndal update checker disabled. Updates come
        // only from the Hyper repository, never from Cryndal releases.
        startupUpdateChecked = true
        _knownUpdate.value = null
        _updatePrompt.value = null
    }

    fun refreshDefaultBrowserStatus(showResultToast: Boolean = false) {
        viewModelScope.launch {
            val isDef = withContext(Dispatchers.IO) { BrowserRole.isDefault(appCtx) }
            _isDefaultBrowser.value = isDef
            if (isDef) {
                _defaultBrowserPromptVisible.value = false
            }
            if (_tubeInstallPhase.value is TubeInstallPhase.ReadyToInstall && isTubeHelperInstalled()) {
                _tubePicker.value = null
                _tubeInstallPhase.value = TubeInstallPhase.Idle
            }
            if (showResultToast) {
                _toastEvents.tryEmit(
                    if (isDef) Lang.t("ডিফল্ট ব্রাউজার সেট হয়েছে")
                    else Lang.t("ডিফল্ট ব্রাউজার সেট হয়নি")
                )
            }
        }
    }

    fun checkDefaultBrowserOnStartup() {
        if (startupDefaultPromptChecked) return
        startupDefaultPromptChecked = true
        viewModelScope.launch {
            val isDef = withContext(Dispatchers.IO) { BrowserRole.isDefault(appCtx) }
            _isDefaultBrowser.value = isDef
            // Hyper: never nag on startup. Setting the default browser
            // stays available only in Settings.
            _defaultBrowserPromptVisible.value = false
        }
    }

    fun dismissDefaultBrowserPrompt(neverAskAgain: Boolean = false) {
        _defaultBrowserPromptVisible.value = false
        if (neverAskAgain) {
            prefs.edit().putBoolean("default_browser_prompt_suppress", true).apply()
        }
    }

    fun onSettingsUpdated() {
        Lang.init(appCtx, prefs)
        _themeMode.value = prefs.getString("theme", ThemeMode.DEFAULT) ?: ThemeMode.DEFAULT
        _forceDark.value = _themeMode.value == ThemeMode.FORCE
        _materialYou.value = prefs.getBoolean("materialyou", false)
        _adBlockEnabled.value = prefs.getBoolean("adblock", true)
        _jsEnabled.value = prefs.getBoolean("js", true)
        _imagesEnabled.value = prefs.getBoolean("images", true)
        _textZoom.value = prefs.getInt("zoom", 100)
        _showBottomAiButton.value = prefs.getBoolean("bottom_bar_ai", true)
        _pullToRefreshEnabled.value = prefs.getBoolean("pull_refresh", true)
        _hideBarsMode.value = HideBarsMode.fromId(prefs.getString("hide_bars_mode", HideBarsMode.NONE.id))
        if (_hideBarsMode.value == HideBarsMode.NONE) {
            showBars()
        } else {
            if (_hideBarsMode.value == HideBarsMode.TOP_ONLY) _bottomBarVisible.value = true
            if (_hideBarsMode.value == HideBarsMode.BOTTOM_ONLY) _topBarVisible.value = true
        }
        _profileVersion.value++
        refreshProfileHeader()
        reloadPrefsLists()
        syncYouTubeTheme()
        refreshExtensionsState()
        holders.forEach { h ->
            if (isHomeUrl(h.url)) {
                h.url = homeUrl()
                h.title = Lang.t("হোম")
            }
            h.webView?.let { wv ->
                applyWebSettings(wv, h.url)
                if (isHomeUrl(h.url)) {
                    wv.loadUrl(homeUrl())
                    injectTheme(wv)
                    injectVersion(wv)
                    injectSites(wv)
                    injectRecent(wv)
                } else if (isRealPage(h.url)) {
                    injectNotify(wv)
                    if (prefs.getBoolean("video_player", true)) {
                        injectPlayer(wv)
                    } else {
                        wv.evaluateJavascript("window.__bbPlayerDisabled = 1;", null)
                    }
                }
            }
        }
        publishTabs()
    }

    fun updateThemeHex(spec: ThemeHexSpec) {
        if (themeHex == spec) return
        themeHex = spec
        syncYouTubeTheme()
        holders.forEach { h ->
            h.webView?.let { wv ->
                try {
                    wv.setBackgroundColor(android.graphics.Color.parseColor("#${spec.bgHex}"))
                } catch (_: Exception) {
                }
                if (isHomeUrl(h.url)) {
                    applyWebSettings(wv, h.url)
                    injectTheme(wv)
                }
            }
        }
    }

    private fun homeUrl(): String {
        val l = Lang.code()
        return "$HOME_ASSET#lang=$l" +
            (if (themeHex.isDark) "&dark" else "") +
            "&bg=${themeHex.bgHex}&sf=${themeHex.surfaceHex}&sf2=${themeHex.surface2Hex}" +
            "&tx=${themeHex.textHex}&mu=${themeHex.mutedHex}&ac=${themeHex.accentHex}" +
            "&oa=${themeHex.onAccentHex}&ln=${themeHex.lineHex}"
    }

    private fun activeHolder(): TabHolder? = holders.firstOrNull { it.id == _activeTabId.value }

    fun activeWebView(): WebView? = activeHolder()?.webView

    fun webViewForTab(tabId: String): WebView? =
        holders.firstOrNull { it.id == tabId }?.webView

    private fun retainedTabLimit(): Int {
        val power = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power?.isPowerSaveMode == true) return 2
        val battery = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
        if (!charging && pct <= 20) return 2
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 3
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.lowMemory || info.availMem < 700L * 1024 * 1024) return 2
        val totalGb = info.totalMem.toDouble() / (1024.0 * 1024 * 1024)
        return when {
            totalGb >= 5.5 && info.availMem >= 1200L * 1024 * 1024 -> 4
            totalGb >= 3.5 -> 3
            else -> 2
        }
    }

    private fun pauseHiddenMedia(w: WebView) {
        try {
            w.evaluateJavascript(
                "document.querySelectorAll('video,audio').forEach(function(m){try{if(!m.paused)m.pause()}catch(e){}});",
                null
            )
        } catch (_: Exception) {
        }
    }

    // Keep the active tab plus the most recently used ones alive and attached.
    // Older WebViews are evicted only past the memory/battery limit, after
    // saving history/form state and scroll so returning restores as much as
    // Android allows instead of starting from a bare URL.
    private fun refreshRetainedTabs() {
        val activeId = _activeTabId.value
        holders.firstOrNull { it.id == activeId }?.lastActivatedAtMs =
            System.currentTimeMillis()
        val limit = retainedTabLimit()
        val recent = holders
            .filter { it.id != activeId && it.webView != null }
            .sortedByDescending { it.lastActivatedAtMs }
            .take((limit - 1).coerceAtLeast(0))
            .map { it.id }
        val keep = (recent + activeId).filter { it.isNotEmpty() }
        holders.forEach { h ->
            val w = h.webView ?: return@forEach
            if (h.id == activeId) {
                try { w.onResume() } catch (_: Exception) {}
            } else if (h.id in keep) {
                pauseHiddenMedia(w)
            } else {
                try {
                    val state = Bundle()
                    w.saveState(state)
                    h.savedWebState = state
                    h.savedScrollX = w.scrollX
                    h.savedScrollY = w.scrollY
                    h.pendingScrollRestore = true
                } catch (_: Exception) {
                }
                destroyWebView(w, h.isIncognito)
                h.webView = null
            }
        }
        _retainedTabIds.value = keep
    }

    fun isHomeUrl(url: String?): Boolean = url != null && url.startsWith(HOME_ASSET)

    fun isRealPage(url: String?): Boolean =
        url != null && (url.startsWith("http://") || url.startsWith("https://"))

    fun isCurrentBookmarked(): Boolean {
        val u = activeHolder()?.url ?: return false
        return _bookmarks.value.any { it.url == u }
    }

    private fun schedulePublishTabs(delayMs: Long = 120L) {
        if (publishTabsJob?.isActive == true) return
        publishTabsJob = viewModelScope.launch {
            delay(delayMs)
            publishTabs()
        }
    }

    private fun publishTabs() {
        publishTabsJob?.cancel()
        _tabs.value = holders.map { h ->
            TabSnapshot(
                id = h.id,
                url = h.url,
                title = h.title,
                isIncognito = h.isIncognito,
                isLoading = h.isLoading,
                progress = h.progress,
                // Voltar é só desta aba: histórico da própria WebView ou a
                // origem guardada nela. Nada de aba que abriu nem do
                // histórico global (páginas de outras janelas).
                canGoBack = (h.webView?.canGoBack() ?: false) ||
                    !h.returnUrl.isNullOrEmpty(),
                canGoForward = h.webView?.canGoForward() ?: false,
                blockedAds = h.blockedAds,
                blockedPopups = h.blockedPopups,
                blockedRedirects = h.blockedRedirects,
                thumb = h.thumb
            )
        }
        val active = activeHolder()
        if (active != null && !_isUrlFocused.value) {
            _addressText.value = if (isHomeUrl(active.url)) "" else active.url
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(context: Context, tabId: String): WebView {
        val h = holders.firstOrNull { it.id == tabId }
            ?: holders.first()
        h.webView?.let { return it }

        val web = HyperWebView(context).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            try {
                setBackgroundColor(android.graphics.Color.parseColor("#${themeHex.bgHex}"))
            } catch (_: Exception) {
                setBackgroundColor(android.graphics.Color.WHITE)
            }
            fitsSystemWindows = false
            setPadding(0, 0, 0, 0)
            ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
            setLayerType(View.LAYER_TYPE_NONE, null)
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = false
            applyWebSettings(this, h.url)
            addJavascriptInterface(TranslateBridge(this), "BBTranslate")
            addJavascriptInterface(HomeBridge(this), "BBHome")
            addJavascriptInterface(PlayerBridge(this), "BBPlayer")
            addJavascriptInterface(AdMarkBridge(this), "BBAdMark")
            addJavascriptInterface(BlobDownloadBridge(), "BBBlob")
            addJavascriptInterface(NotifyBridge(h), "BBNotify")
            addJavascriptInterface(ShieldBridge(h), "BBShield")
            if (!h.isIncognito) {
                addJavascriptInterface(CredsBridge(this), "BBCreds")
            }
            setOnLongClickListener { v ->
                val wv = v as? WebView
                val res = wv?.hitTestResult
                if (isHomeUrl(wv?.url ?: h.url)) {
                    val type = res?.type ?: WebView.HitTestResult.UNKNOWN_TYPE
                    return@setOnLongClickListener type != WebView.HitTestResult.EDIT_TEXT_TYPE
                }
                if (res != null) {
                    val type = res.type
                    val extra = res.extra
                    if (!extra.isNullOrEmpty() && (
                            type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                                type == WebView.HitTestResult.IMAGE_TYPE
                            )
                    ) {
                        _linkSheet.value = LinkSheetData(extra, "", "")
                        return@setOnLongClickListener true
                    }
                }
                false
            }
            setDownloadListener { dlUrl, ua, cd, mime, len ->
                if (!dlUrl.isNullOrEmpty()) {
                    if (dlUrl.startsWith("data:", ignoreCase = true) || dlUrl.startsWith("blob:", ignoreCase = true)) {
                        handleBlobOrDataDownload(this, dlUrl, cd, mime)
                    } else {
                        askDownload(dlUrl, ua, cd, mime, len)
                        // Se a navegação já trocou a página pelo endereço do
                        // arquivo, volta para a origem: download não vira aba morta.
                        val current = url
                        if (current != null && (current == dlUrl || isDownloadUrl(current))) {
                            val origin = h.lastGood
                            post {
                                if (canGoBack()) {
                                    goBack()
                                } else if (!origin.isNullOrEmpty() && origin != current && !isDownloadUrl(origin)) {
                                    loadUrl(origin)
                                } else {
                                    loadUrl(homeUrl())
                                }
                            }
                        }
                    }
                }
            }
            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                _findMatchText.value = if (_findQuery.value.isEmpty()) {
                    ""
                } else if (numberOfMatches == 0) {
                    "0/0"
                } else {
                    "${activeMatchOrdinal + 1}/$numberOfMatches"
                }
            }
            webViewClient = createWebClient(h)
            webChromeClient = createChromeClient(h)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    onWebScroll(this, scrollY - oldScrollY, scrollY)
                }
            } else {
                val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
                var downY = 0f
                var lastY = 0f
                var dragging = false
                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downY = event.y
                            lastY = event.y
                            dragging = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dyFromDown = event.y - downY
                            if (!dragging && kotlin.math.abs(dyFromDown) > touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                val step = (lastY - event.y).toInt()
                                lastY = event.y
                                onWebScroll(this, step, v.scrollY)
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            dragging = false
                        }
                    }
                    false
                }
            }
        }
        h.webView = web
        if (h.skipInitialLoad) {
            h.skipInitialLoad = false
        } else {
            val restored = h.savedWebState?.let { state ->
                try { web.restoreState(state) } catch (_: Exception) { null }
            }
            h.savedWebState = null
            if (restored == null && h.url.isNotEmpty()) {
                val target = if (h.url == "home" || isHomeUrl(h.url)) homeUrl() else h.url
                h.url = target
                web.loadUrl(target)
            }
        }
        refreshRetainedTabs()
        publishTabs()
        return web
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebSettings(web: WebView, targetUrl: String = web.url.orEmpty()) {
        val s = web.settings
        val onHome = isHomeUrl(targetUrl)
        s.javaScriptEnabled = prefs.getBoolean("js", true)
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.loadsImagesAutomatically = prefs.getBoolean("images", true)
        s.blockNetworkImage = !prefs.getBoolean("images", true)
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically =
            !prefs.getBoolean("adblock", true) || AdBlock.popupPolicy(prefs) == AdBlock.POPUP_ALLOW
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.textZoom = _textZoom.value
        s.userAgentString = when (_userAgentPreset.value) {
            UserAgentPreset.MOBILE -> if (_desktopMode.value) uaDesktop else uaMobile
            UserAgentPreset.DESKTOP -> uaDesktop
            UserAgentPreset.TABLET -> uaTablet
            UserAgentPreset.IPHONE -> UserAgentPreset.IPHONE.ua ?: uaMobile
            UserAgentPreset.CUSTOM -> _customUserAgent.value.ifBlank { uaMobile }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            s.safeBrowsingEnabled = true
        }
        if (Build.VERSION.SDK_INT >= 33) {
            s.isAlgorithmicDarkeningAllowed =
                !onHome && !isGitHubUrl(targetUrl) && themeHex.isDark && prefs.getBoolean("darkpages", true)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
    }

    private fun createWebClient(tab: TabHolder): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val uri = request?.url ?: return false
            val u = uri.toString()
            if (u.startsWith("hyper://reload")) {
                val target = tab.lastErrorUrl ?: tab.lastGood
                target?.let { view?.loadUrl(it) } ?: view?.loadUrl(homeUrl())
                return true
            }
            if (u.startsWith("hyper://search")) {
                val q = uri.getQueryParameter("q").orEmpty()
                val eng = uri.getQueryParameter("engine")
                if (q.isNotEmpty()) {
                    if (!eng.isNullOrBlank()) searchWithEngine(q, eng) else go(q)
                }
                return true
            }
            if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("file://") ||
                u.startsWith("blob:") || u.startsWith("data:") || u == "about:blank"
            ) {
                val isMain = request?.isForMainFrame == true
                val hasGesture = request?.hasGesture() == true
                if (isMain && (u.startsWith("http://") || u.startsWith("https://")) && isDownloadUrl(u)) {
                    // Baixar sem sair da página atual: a aba continua na origem
                    // (builds do GitHub) e voltar segue funcionando.
                    askDownload(u, view?.settings?.userAgentString, null, downloadMimeFor(u), -1L)
                    return true
                }
                if (isMain && isRealPage(u) && isRealPage(tab.url) && !isHomeUrl(tab.url)) {
                    val fromDom = AdBlock.registrableDomain(try { Uri.parse(tab.url).host } catch (_: Exception) { null })
                    val toDom = AdBlock.registrableDomain(uri.host)
                    if (toDom.isNotEmpty() && toDom != fromDom && !isLegitPopupTarget(
                            try { Uri.parse(tab.url).host } catch (_: Exception) { null }, uri.host, u
                        )
                    ) {
                        // Origem para voltar se popup/redirect prender em tela preta.
                        tab.returnUrl = tab.url
                    }
                    if (shouldBlockTapRedirect(tab, u, uri.host, hasGesture)) {
                        return true
                    }
                }
                return false
            }
            // Quadro interno (anúncio em iframe) tentando app externo:
            // bloqueia em silêncio, sem banner nem trocar a página.
            if (request?.isForMainFrame == false) return true
            // App externo nunca abre sozinho, venha de onde vier (página,
            // anúncio, popup ou aba nova com esquema externo): com versão
            // web (fallback) fica no Hyper; sem ela, só abre se o usuário
            // confirmar no banner. Exceção: link de contato tocado por ele
            // (ligar/e-mail/SMS/mapa), que já é a confirmação.
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            if (request?.hasGesture() == true &&
                scheme in setOf("tel", "mailto", "sms", "smsto", "geo")
            ) {
                return try {
                    val i = Intent(Intent.ACTION_VIEW, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    appCtx.startActivity(i)
                    true
                } catch (_: Exception) {
                    true
                }
            }
            val fallback = externalFallbackUrl(u)
            if (!fallback.isNullOrEmpty()) {
                if (isRealPage(tab.url) && tab.url != fallback) {
                    tab.returnUrl = tab.url
                }
                view?.loadUrl(fallback)
                return true
            }
            return requestExternalAppConfirmation(tab, u)
        }

        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            val uri = request?.url ?: return null
            val u = uri.toString()
            noteMedia(view, u, request?.requestHeaders, tab.url)
            val isMain = request?.isForMainFrame ?: false
            val accept = request?.requestHeaders?.get("Accept")
                ?: request?.requestHeaders?.get("accept")
            val onInternalPage = isHomeUrl(tab.url) || !isRealPage(tab.url) || u.startsWith("file:///android_asset/")
            val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
            val decision = if (prefs.getBoolean("adblock", true) && !isMain && !onInternalPage && !isGitHubHost(uri.host) && !isGitHubHost(pageHost)) {
                AdBlock.evaluateRequest(
                    requestUrl = u,
                    requestHost = uri.host,
                    pageUrl = tab.url,
                    acceptHeader = accept,
                    isMainFrame = false,
                    isPopup = tab.openedWithoutGesture
                )
            } else {
                AdBlockDecision(false)
            }
            val blocked = decision.blocked

            if (u.startsWith("http://") || u.startsWith("https://")) {
                recordNetworkLog(
                    tab.id,
                    NetworkLogEntry(
                        id = UUID.randomUUID().toString(),
                        url = u,
                        host = uri.host.orEmpty(),
                        isMainFrame = isMain,
                        blocked = blocked,
                        timestamp = System.currentTimeMillis(),
                        reason = decision.reason,
                        kind = if (isMain) "DOCUMENT" else "RESOURCE"
                    )
                )
            }

            if (blocked) {
                tab.blockedAds += 1
                _sessionBlockedAds.update { it + 1 }
                if (tab.id == _activeTabId.value) {
                    schedulePublishTabs()
                }
                return newBlankResponse()
            }
            return null
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val u = url ?: return
            if (tab.openedWithoutGesture && isRealPage(u)) {
                val targetHost = try { Uri.parse(u).host } catch (_: Exception) { null }
                val popupDecision = if (prefs.getBoolean("adblock", true)) {
                    AdBlock.evaluateRequest(
                        requestUrl = u,
                        requestHost = targetHost,
                        pageUrl = holders.firstOrNull { it.id == tab.openerTabId }?.url,
                        isPopup = true
                    )
                } else AdBlockDecision(false)
                val targetDom = AdBlock.registrableDomain(targetHost)
                val openerHolder = holders.firstOrNull { it.id == tab.openerTabId }
                val fromHome = openerHolder != null && (isHomeUrl(openerHolder.url) || !isRealPage(openerHolder.url))
                val approved = fromHome || (openerHolder?.lastApprovedRedirectDomain == targetDom && targetDom.isNotEmpty())
                val policy = AdBlock.popupPolicy(prefs)
                val openerHost = try { Uri.parse(openerHolder?.url.orEmpty()).host } catch (_: Exception) { null }
                val crossDomain = targetDom.isNotEmpty() &&
                    targetDom != AdBlock.registrableDomain(openerHost)
                val legit = isLegitPopupTarget(openerHost, targetHost, u)
                val siteDecisionAllow = AdBlock.isPopupAllowedForSite(openerHost)
                val siteDecisionBlock = AdBlock.isPopupBlockedForSite(openerHost)
                val gateBlocks = !approved && !legit && !siteDecisionAllow &&
                    prefs.getBoolean("adblock", true) && policy != AdBlock.POPUP_ALLOW &&
                    (popupDecision.blocked || siteDecisionBlock ||
                        (crossDomain && (policy == AdBlock.POPUP_BLOCK || policy == AdBlock.POPUP_ASK)))
                if (gateBlocks) {
                    val needsDecision = policy == AdBlock.POPUP_ASK && !popupDecision.blocked && !siteDecisionBlock
                    val reason = popupDecision.reason.ifBlank { "Popup blocked" }
                    val opener = tab.openerTabId
                    if (openerHolder != null) {
                        openerHolder.blockedPopups += 1
                        AdBlock.noteBlockedPopup(appCtx)
                        recordNetworkLog(
                            openerHolder.id,
                            NetworkLogEntry(
                                id = UUID.randomUUID().toString(),
                                url = u,
                                host = targetHost.orEmpty(),
                                isMainFrame = true,
                                blocked = true,
                                timestamp = System.currentTimeMillis(),
                                reason = reason,
                                kind = "POPUP"
                            )
                        )
                    }
                    closeTab(tab.id, showUndo = false)
                    if (opener != null && holders.any { it.id == opener }) {
                        performSelectTab(opener)
                    }
                    showBlockedNavBanner(
                        u, targetHost.orEmpty(), reason, isPopup = true,
                        originHost = openerHost.orEmpty(), needsDecision = needsDecision
                    )
                    return
                }
            }
            tab.lastErrorUrl = null
            if (u != tab.url) {
                // Candidato de video da pagina anterior nao pode vazar
                // para a nova: era isso que fazia o player abrir o
                // video A depois de navegar para o video B.
                clearSniffed(view)
                tab.urlChangedAtMs = System.currentTimeMillis()
                tab.blockedAds = 0
                tab.blockedPopups = 0
                tab.blockedRedirects = 0
                tabNetworkLogs.remove(tab.id)
                if (tab.id == _activeTabId.value) {
                    _networkLogs.value = emptyList()
                }
            }
            if (view != null && Build.VERSION.SDK_INT >= 33) {
                view.settings.isAlgorithmicDarkeningAllowed =
                    !isHomeUrl(u) && !isGitHubUrl(u) && themeHex.isDark && prefs.getBoolean("darkpages", true)
            }
            tab.url = u
            tab.isLoading = true
            tab.progress = 10
            if (tab.id == _activeTabId.value) {
                _autofillPrompt.value = null
                _markAdActive.value = false
                _pendingAdRule.value = null
                showBars()
            }
            publishTabs()
        }

        @RequiresApi(Build.VERSION_CODES.M)
        override fun onPageCommitVisible(view: WebView?, url: String?) {
            super.onPageCommitVisible(view, url)
            if (view != null && url != null && !isHomeUrl(url)) {
                tab.pageCommittedAtMs = System.currentTimeMillis()
                injectCosmeticAndShield(view, url)
                injectPlayer(view)
                scanNextEpisode(view, url!!)
                if (prefs.getBoolean("js", true)) {
                    if (isRealPage(url)) {
                        injectNotify(view)
                    }
                }
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val u = url ?: return
            tab.url = u
            tab.isLoading = false
            tab.progress = 100
            if (isRealPage(u) && !isDownloadUrl(u)) tab.lastGood = u

            if (isHomeUrl(u) && view != null) {
                tab.title = Lang.t("হোম")
                if (tab.id == _activeTabId.value) showBars()
                applyWebSettings(view, u)
                injectTheme(view)
                injectVersion(view)
                injectSites(view)
                injectRecent(view)
            } else if (view != null) {
                val t = view.title
                if (!t.isNullOrBlank()) tab.title = t
                if (isRealPage(u) && !isDownloadUrl(u) && !tab.isIncognito) {
                    recordHistory(tab.title.ifBlank { prettyUrl(u) }, u)
                }
                if (!tab.isIncognito && prefs.getBoolean("js", true) && !isGitHubUrl(u)) {
                    Autofill.injectSave(view)
                    if (tab.id == _activeTabId.value) {
                        checkAutofillOnPage(view, u)
                    }
                }
                injectCosmeticAndShield(view, u)
                injectNotify(view)
                injectPlayer(view)
                injectDark(view)
                injectTranslate(view)
                scanNextEpisode(view, u)
                view.postDelayed({ scanNextEpisode(view, u) }, 2500)
                if (!tab.isIncognito && !isGitHubUrl(u)) maybePreloadNext(view, u)
                if (prefs.getBoolean("js", true)) {
                }
            }
            if (tab.pendingScrollRestore && view != null) {
                tab.pendingScrollRestore = false
                view.post { view.scrollTo(tab.savedScrollX, tab.savedScrollY) }
            }
            publishTabs()
            if (tab.id == _activeTabId.value) {
                scheduleThumbCapture(tab.id, if (isHomeUrl(u)) 280L else 420L)
            }
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            val u = url ?: return
            if (u == "about:blank") return
            val changed = u != tab.url
            if (changed && !isReload && isRealPage(u)) {
                // Navegacao interna (SPA) tambem troca o video: limpa os
                // candidatos antigos, guardando so os ultimos instantes
                // que ja podem ser do video novo.
                clearSniffed(view, keepRecentMs = 1500L)
                tab.urlChangedAtMs = System.currentTimeMillis()
            }
            tab.url = u
            if (isRealPage(u) && !isDownloadUrl(u)) tab.lastGood = u
            if (isHomeUrl(u) && tab.id == _activeTabId.value) showBars()
            val t = view?.title
            if (!t.isNullOrBlank() && !isHomeUrl(u)) tab.title = t
            if (changed && isRealPage(u) && !isDownloadUrl(u) && !tab.isIncognito && !isReload) {
                recordHistory(tab.title.ifBlank { prettyUrl(u) }, u)
            }
            publishTabs()
            if (changed && tab.id == _activeTabId.value && !isHomeUrl(u)) {
                scheduleThumbCapture(tab.id, 550L)
            }
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            if (handler == null) return
            val failing = error?.url ?: tab.url
            _pendingSsl.value = PendingSslWarning(failing, handler)
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            if (request == null) return
            val failing = request.url?.toString().orEmpty()
            val code = error?.errorCode ?: -1
            val desc = error?.description?.toString().orEmpty()
            // Ignore aborted SPA navigations / OAuth redirects / blank frame transitions
            if (code == -3 || desc.contains("ERR_ABORTED", ignoreCase = true) ||
                failing.isEmpty() || failing == "about:blank"
            ) {
                return
            }
            if (!request.isForMainFrame) {
                val isTransientDns = code == ERROR_HOST_LOOKUP || code == ERROR_CONNECT || code == ERROR_TIMEOUT ||
                    desc.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true)
                if (isTransientDns && view != null && failing.startsWith("http")) {
                    val fHost = try { Uri.parse(failing).host?.lowercase(Locale.US).orEmpty() } catch (_: Exception) { "" }
                    if (fHost.isNotEmpty() && !AdBlock.isBlocked(fHost)) {
                        val key = "${tab.id}:$fHost"
                        val now = System.currentTimeMillis()
                        val prev = retriedSubframes[key] ?: 0L
                        if (now - prev > 15_000L) {
                            retriedSubframes[key] = now
                            viewModelScope.launch(Dispatchers.Main) {
                                delay(1600L)
                                val quotedHost = JSONObject.quote(fHost)
                                view.evaluateJavascript(
                                    """(function(){try{var h=$quotedHost;var fs=document.querySelectorAll('iframe');for(var i=0;i<fs.length;i++){var s=fs[i].getAttribute('src')||fs[i].src||'';if(s&&s.toLowerCase().indexOf(h)>=0){var u=s;fs[i].src='about:blank';setTimeout(function(el,url){try{el.src=url;}catch(e){}},80,fs[i],u);}}}catch(e){}})();""",
                                    null
                                )
                            }
                        }
                    }
                }
                return
            }
            if (recoverFromAd(view, failing)) return
            if (tryPlainHttp(view, failing, code, desc)) return
            tab.lastErrorUrl = failing
            showErrorPage(view, failing, code, desc)
        }

        @SuppressLint("NewApi")
        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?
        ): Boolean {
            val crashed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && detail?.didCrash() == true
            Log.w("HyperWebView", "WebView render process gone (crashed=$crashed) for tab=${tab.id}")
            if (tab.webView === view) {
                tab.webView = null
            }
            tab.isLoading = false
            destroyWebView(view)
            publishTabs()
            if (tab.id == _activeTabId.value) {
                _webViewEpoch.update { it + 1 }
            }
            return true
        }
    }

    private fun createChromeClient(tab: TabHolder): WebChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            tab.progress = newProgress
            tab.isLoading = newProgress in 1..99
            publishTabs()
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrBlank() && !isHomeUrl(tab.url)) {
                tab.title = title
                publishTabs()
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null) return
            val wv = tab.webView
            val pageUrl = wv?.url ?: tab.url
            val inlineOnly = isInlinePlaybackFallback(pageUrl) || isWebOnlyVideoHost(pageUrl)
            if (!prefs.getBoolean("video_player", true) || inlineOnly || wv == null || !isRealPage(pageUrl)) {
                customViewToken++
                customViewCallback?.onCustomViewHidden()
                customViewCallback = callback
                _fullscreenView.value = view
                return
            }
            val token = ++customViewToken
            launchFullscreenInPlayer(wv, tab, view, callback, token)
        }

        override fun onHideCustomView() {
            customViewToken++
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            _fullscreenView.value = null
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            val href = view?.hitTestResult?.extra
            // Janela nova apontando para app externo: não cria aba em
            // branco nem abre o app. Com fallback web, a versão web abre
            // em aba nova; sem fallback, pede confirmação no banner.
            if (!href.isNullOrEmpty() && !href.startsWith("http://") &&
                !href.startsWith("https://") && href != "about:blank"
            ) {
                val fallback = externalFallbackUrl(href)
                if (!fallback.isNullOrEmpty()) {
                    openTab(fallback, tab.isIncognito)
                    return true
                }
                requestExternalAppConfirmation(tab, href)
                return false
            }
            val adBlockOn = prefs.getBoolean("adblock", true)
            val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
            val fromHome = isHomeUrl(tab.url) || !isRealPage(tab.url)
            val siteAllowed = fromHome || !adBlockOn || AdBlock.isSiteAllowlisted(pageHost)
            val policy = AdBlock.popupPolicy(prefs)
            val targetHost = try { if (!href.isNullOrEmpty()) Uri.parse(href).host else null } catch (_: Exception) { null }
            val targetDom = AdBlock.registrableDomain(targetHost)
            val approved = targetDom.isNotEmpty() && tab.lastApprovedRedirectDomain == targetDom

            if (!siteAllowed && !approved && policy != AdBlock.POPUP_ALLOW) {
                val verdict = popupGateVerdict(tab, href, pageHost)
                if (verdict != PopupVerdict.ALLOW) {
                    recordBlockedPopup(
                        tab, href.orEmpty(), targetHost.orEmpty(),
                        if (verdict == PopupVerdict.ASK) "Popup needs confirmation" else "Popup blocked",
                        originHost = pageHost.orEmpty(),
                        needsDecision = verdict == PopupVerdict.ASK && !href.isNullOrEmpty()
                    )
                    return false
                }
            }

            val transport = resultMsg?.obj as? WebView.WebViewTransport
            if (transport != null && view != null && holders.size < MAX_TABS) {
                val newId = UUID.randomUUID().toString()
                val childHolder = TabHolder(
                    id = newId,
                    url = href.orEmpty(),
                    title = if (!href.isNullOrEmpty()) prettyUrl(href) else Lang.t("নতুন ট্যাব"),
                    isIncognito = tab.isIncognito,
                    skipInitialLoad = true,
                    openerTabId = tab.id,
                    openerUrl = tab.url,
                    openedWithoutGesture = !isUserGesture
                )
                holders.add(childHolder)
                _activeTabId.value = newId
                _overlay.value = BrowserOverlay.NONE
                _autofillPrompt.value = null
                _markAdActive.value = false
                _pendingAdRule.value = null
                stopAutoScroll()
                showBars()
                val childWeb = getOrCreateWebView(view.context, newId)
                transport.webView = childWeb
                resultMsg.sendToTarget()
                refreshRetainedTabs()
                refreshNetworkLogs()
                publishTabs()
                return true
            }
            if (!href.isNullOrEmpty() && isUserGesture) {
                openTab(href, tab.isIncognito)
                return true
            }
            return false
        }

        override fun onCloseWindow(window: WebView?) {
            val target = holders.firstOrNull { it.webView === window } ?: return
            val opener = target.openerTabId
            closeTab(target.id, showUndo = false)
            if (opener != null && holders.any { it.id == opener }) {
                performSelectTab(opener)
            }
        }

        override fun onJsAlert(
            view: WebView?,
            url: String?,
            message: String?,
            result: JsResult?
        ): Boolean {
            if (result == null) return false
            val nowAlert = System.currentTimeMillis()
            if (prefs.getBoolean("adblock", true) &&
                AdBlock.popupPolicy(prefs) != AdBlock.POPUP_ALLOW &&
                nowAlert - tab.lastJsAlertAtMs in 1..8000L
            ) {
                result.cancel()
                return true
            }
            tab.lastJsAlertAtMs = nowAlert
            _jsDialogPrompt.value?.let {
                it.jsResult?.cancel()
                it.jsPromptResult?.cancel()
            }
            _jsDialogPrompt.value = JsDialogPrompt(
                kind = JsDialogKind.ALERT,
                url = url ?: tab.url,
                message = message.orEmpty(),
                jsResult = result
            )
            return true
        }

        override fun onJsConfirm(
            view: WebView?,
            url: String?,
            message: String?,
            result: JsResult?
        ): Boolean {
            if (result == null) return false
            _jsDialogPrompt.value?.let {
                it.jsResult?.cancel()
                it.jsPromptResult?.cancel()
            }
            _jsDialogPrompt.value = JsDialogPrompt(
                kind = JsDialogKind.CONFIRM,
                url = url ?: tab.url,
                message = message.orEmpty(),
                jsResult = result
            )
            return true
        }

        override fun onJsPrompt(
            view: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: JsPromptResult?
        ): Boolean {
            if (result == null) return false
            _jsDialogPrompt.value?.let {
                it.jsResult?.cancel()
                it.jsPromptResult?.cancel()
            }
            _jsDialogPrompt.value = JsDialogPrompt(
                kind = JsDialogKind.PROMPT,
                url = url ?: tab.url,
                message = message.orEmpty(),
                defaultValue = defaultValue.orEmpty(),
                jsPromptResult = result
            )
            return true
        }

        override fun onJsBeforeUnload(
            view: WebView?,
            url: String?,
            message: String?,
            result: JsResult?
        ): Boolean {
            if (result == null) return false
            _jsDialogPrompt.value?.let {
                it.jsResult?.cancel()
                it.jsPromptResult?.cancel()
            }
            _jsDialogPrompt.value = JsDialogPrompt(
                kind = JsDialogKind.BEFORE_UNLOAD,
                url = url ?: tab.url,
                message = message.orEmpty(),
                jsResult = result
            )
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            if (request == null) return
            val origin = request.origin?.toString().orEmpty()
            val requested = request.resources?.toList().orEmpty()
            val grantable = requested.filter { res ->
                when (res) {
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                        ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                        ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    else -> true
                }
            }
            if (grantable.isEmpty()) {
                try { request.deny() } catch (_: Exception) {}
                return
            }
            _sitePermissionPrompt.value?.let { prev ->
                try { prev.request.deny() } catch (_: Exception) {}
            }
            _sitePermissionPrompt.value = SitePermissionPrompt(
                origin = origin,
                resources = grantable,
                request = request
            )
        }

        override fun onPermissionRequestCanceled(request: PermissionRequest?) {
            if (_sitePermissionPrompt.value?.request === request) {
                _sitePermissionPrompt.value = null
            }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?
        ) {
            callback?.invoke(origin, false, false)
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            fileChooserCallback?.onReceiveValue(null)
            fileChooserCallback = filePathCallback
            val intent = try {
                fileChooserParams?.createIntent()
            } catch (_: Exception) {
                null
            } ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            _fileChooserEvents.tryEmit(intent)
            return true
        }
    }

    fun resolveJsDialog(confirmed: Boolean, input: String? = null) {
        val pending = _jsDialogPrompt.value ?: return
        _jsDialogPrompt.value = null
        try {
            if (pending.kind == JsDialogKind.PROMPT) {
                if (confirmed) pending.jsPromptResult?.confirm(input.orEmpty())
                else pending.jsPromptResult?.cancel()
            } else {
                if (confirmed) pending.jsResult?.confirm() else pending.jsResult?.cancel()
            }
        } catch (_: Exception) {
        }
    }

    fun resolveSitePermission(allow: Boolean) {
        val pending = _sitePermissionPrompt.value ?: return
        _sitePermissionPrompt.value = null
        try {
            if (allow) pending.request.grant(pending.resources.toTypedArray())
            else pending.request.deny()
        } catch (_: Exception) {
        }
    }

    fun deliverFileChooserResult(uris: Array<Uri>?) {
        fileChooserCallback?.onReceiveValue(uris)
        fileChooserCallback = null
    }

    fun exitFullscreenVideo() {
        customViewToken++
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        _fullscreenView.value = null
    }

    fun resolveSslWarning(proceed: Boolean) {
        val pending = _pendingSsl.value ?: return
        _pendingSsl.value = null
        if (proceed) pending.handler.proceed() else pending.handler.cancel()
    }

    // Versão web de um link de app externo (intent:// ou esquema próprio
    // tipo meli://), quando o próprio link traz uma. Só http/https vale.
    private fun externalFallbackUrl(url: String): String? {
        val candidates = mutableListOf<String?>()
        if (url.startsWith("intent://")) {
            candidates += try {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    .getStringExtra("browser_fallback_url")
            } catch (_: Exception) {
                null
            }
        }
        candidates += try {
            Uri.parse(url).getQueryParameter("S.browser_fallback_url")
        } catch (_: Exception) {
            null
        }
        candidates += try {
            Uri.parse(url).getQueryParameter("browser_fallback_url")
        } catch (_: Exception) {
            null
        }
        return candidates.firstOrNull { c ->
            c != null && (c.startsWith("http://") || c.startsWith("https://"))
        }
    }

    // Não abre o app: mostra o banner e só openBlockedNavAnyway (toque do
    // usuário em "Permitir") lança o intent de verdade.
    private fun requestExternalAppConfirmation(tab: TabHolder, url: String): Boolean {
        val scheme = url.substringBefore(':').lowercase(Locale.US)
        val pkg = if (url.startsWith("intent://")) {
            try {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME).`package`
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val originHost = try {
            Uri.parse(tab.url).host
        } catch (_: Exception) {
            null
        } ?: try {
            Uri.parse(tab.openerUrl.orEmpty()).host
        } catch (_: Exception) {
            null
        }
        // Decisão salva no banner (Permitir/Bloquear sem "só essa vez"):
        // respeita sem perguntar de novo. Sem decisão, pergunta sempre.
        if (AdBlock.isExternalAppAllowedForSite(originHost)) {
            if (url.startsWith("intent://")) return handleIntentUrl(url)
            try {
                appCtx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
            return true
        }
        if (AdBlock.isExternalAppBlockedForSite(originHost)) return true
        recordBlockedPopup(
            tab, url, pkg?.takeIf { it.isNotBlank() } ?: scheme,
            "External app needs confirmation",
            originHost = originHost.orEmpty(),
            needsDecision = true
        )
        return true
    }

    private fun handleIntentUrl(url: String): Boolean {
        return try {
            val i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val fallback = i.getStringExtra("browser_fallback_url")
            try {
                appCtx.startActivity(i)
                true
            } catch (_: Exception) {
                if (!fallback.isNullOrEmpty()) {
                    activeWebView()?.loadUrl(fallback)
                }
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun recoverFromAd(view: WebView?, url: String): Boolean {
        val host = Uri.parse(url).host?.lowercase(Locale.US) ?: return false
        if (!AdBlock.isBlocked(host)) return false
        if (!badAds.add(host)) return false
        val target = activeHolder()?.lastGood ?: return false
        view?.loadUrl(target)
        return true
    }

    private fun tryPlainHttp(view: WebView?, url: String, code: Int, desc: String): Boolean {
        if (!url.startsWith("https://")) return false
        if (code != -6 && code != -11 && !"ERR_CONNECTION_REFUSED".equals(desc, true)) return false
        val http = "http://" + url.substring(8)
        view?.loadUrl(http)
        return true
    }

    private fun showErrorPage(view: WebView?, url: String, code: Int, desc: String) {
        if (view == null) return
        val bg = "#${themeHex.bgHex}"
        val tx = "#${themeHex.textHex}"
        val mu = "#${themeHex.mutedHex}"
        val ac = "#${themeHex.accentHex}"
        val oa = "#${themeHex.onAccentHex}"
        val info = if (desc.isNotEmpty()) "$desc ($code)" else ""
        val titleText = Lang.t("পেজ লোড হয়নি")
        val bodyText = Lang.t("ইন্টারনেট সংযোগ দেখুন, তারপর আবার চেষ্টা করুন।")
        val retryText = Lang.t("আবার চেষ্টা করুন")
        val html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>" +
            "<style>body{background:$bg;color:$tx;font-family:sans-serif;text-align:center;padding:64px 24px}" +
            "p{color:$mu;font-size:14px;line-height:1.5}code{display:block;margin:14px auto;font-size:12px;color:$mu;word-break:break-all}" +
            "a{display:inline-block;margin-top:20px;padding:12px 24px;border-radius:999px;background:$ac;color:$oa;text-decoration:none;font-weight:600}</style></head>" +
            "<body><div style='font-size:40px'>📡</div><h2>$titleText</h2>" +
            "<p>$bodyText</p>" +
            (if (info.isNotEmpty()) "<code>${info.replace("<", "&lt;")}</code>" else "") +
            "<code>${url.replace("<", "&lt;")}</code>" +
            "<a href='hyper://reload'>$retryText</a></body></html>"
        view.loadDataWithBaseURL(url, html, "text/html", "UTF-8", url)
    }

    private fun injectTheme(view: WebView) {
        if (!prefs.getBoolean("js", true)) return
        val js = "window.BBTheme&&window.BBTheme('#${themeHex.bgHex}','#${themeHex.surfaceHex}'," +
            "'#${themeHex.surface2Hex}','#${themeHex.textHex}','#${themeHex.mutedHex}'," +
            "'#${themeHex.accentHex}','#${themeHex.onAccentHex}','#${themeHex.lineHex}'," +
            "${themeHex.isDark});"
        view.evaluateJavascript(js, null)
    }

    private fun injectVersion(view: WebView) {
        view.evaluateJavascript(
            "window.setVersion && window.setVersion('${BuildConfig.VERSION_NAME.replace("'", "")}');",
            null
        )
    }

    private fun injectSites(view: WebView) {
        val arr = JSONArray()
        for (s in _sites.value) {
            arr.put(JSONObject().apply {
                put("n", Lang.t(s.name))
                put("u", s.url)
            })
        }
        view.evaluateJavascript("window.setSites && window.setSites($arr);", null)
    }

    private fun injectRecent(view: WebView) {
        val arr = JSONArray()
        for (r in _history.value.take(6)) {
            arr.put(JSONObject().apply {
                put("t", r.title)
                put("u", r.url)
            })
        }
        view.evaluateJavascript("window.setRecent && window.setRecent($arr);", null)
    }

    private fun injectPlayer(view: WebView) {
        if (isGitHubUrl(view.url)) return
        if (!prefs.getBoolean("js", true) || !prefs.getBoolean("video_player", true)) return
        val js = readAsset("player.js") ?: return
        view.evaluateJavascript(VideoHunter.HOOK_JS, null)
        view.evaluateJavascript("window.__bbPlayerDisabled=0;$js", null)
    }

    private fun injectNotify(view: WebView) {
        if (isGitHubUrl(view.url)) return
        if (!prefs.getBoolean("js", true)) return
        val js = readAsset("notify.js") ?: return
        view.evaluateJavascript(js, null)
    }

    private fun injectDark(view: WebView) {
        if (isGitHubUrl(view.url)) return
        if (!prefs.getBoolean("js", true)) return
        if (!_forceDark.value && !(themeHex.isDark && prefs.getBoolean("darkpages", true))) return
        val js = readAsset("dark.js") ?: return
        view.evaluateJavascript("window.__bbForceDark=${if (_forceDark.value) 1 else 0};$js", null)
    }

    fun injectTranslate(view: WebView? = activeWebView(), forceRun: Boolean = false) {
        if (view == null || !prefs.getBoolean("js", true)) return
        val u = view.url ?: return
        if (!isRealPage(u)) return
        if (isGitHubHost(try { Uri.parse(u).host } catch (_: Exception) { null })) return
        val js = readAsset("translate.js") ?: return
        val auto = prefs.getBoolean("autotranslate", false)
        val tl = prefs.getString("translang", Lang.defaultTranslateCode()) ?: Lang.defaultTranslateCode()
        val tname = Langs.nameForApp(tl)
        val cfg = "window.__bbTrCfg={tl:${JSONObject.quote(tl)},auto:$auto,name:${JSONObject.quote(tname)}};"
        view.evaluateJavascript(cfg + js + if (forceRun) ";window.__bbTranslateNow&&window.__bbTranslateNow();" else ";window.__bbTrBoot&&window.__bbTrBoot();", null)
    }


    // Pré-carregamento local da próxima página: sem servidor intermediário.
    // Acha link evidente de próxima página/episódio/capítulo, busca o HTML
    // e as primeiras imagens com limite de quantidade e tamanho, aquecendo
    // conexão e cache de miniaturas. Não é prerender: não promete instantâneo.
    private var preloadJob: Job? = null
    private var preloadForUrl: String = ""

    private fun maybePreloadNext(view: WebView, pageUrl: String) {
        val mode = prefs.getString("preload_mode", "wifi") ?: "wifi"
        if (mode == "off" || !isRealPage(pageUrl)) return
        if (mode == "wifi") {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return
            if (!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) return
        }
        if (preloadForUrl == pageUrl && preloadJob?.isActive == true) return
        preloadForUrl = pageUrl
        val js = """(function(){
          var sel='link[rel~="next"][href],a[rel~="next"][href]';
          var el=document.querySelector(sel);
          if(el&&el.href)return el.href;
          var words=['próximo','proximo','seguinte','next','next episode','next chapter','próximo episódio','proximo episodio','próximo capítulo','proximo capitulo','›','»','→'];
          var as=document.querySelectorAll('a[href]');
          for(var i=0;i<as.length;i++){
            var t=(as[i].textContent||'').replace(/\s+/g,' ').trim().toLowerCase();
            var al=(as[i].getAttribute('aria-label')||'').toLowerCase();
            for(var j=0;j<words.length;j++){
              if(t===words[j]||al.indexOf(words[j])>=0)return as[i].href;
            }
          }
          return '';
        })();"""
        view.evaluateJavascript(js) { raw ->
            val next = try {
                org.json.JSONTokener(raw ?: "\"\"").nextValue() as? String ?: ""
            } catch (_: Exception) { "" }
            if (next.isBlank() || next == pageUrl) return@evaluateJavascript
            val lower = next.lowercase()
            val banned = listOf(
                "login", "signin", "sign-in", "checkout", "pagamento", "payment",
                "download", ".mp4", ".mkv", ".zip", ".apk", ".pdf"
            )
            if (banned.any { lower.contains(it) }) return@evaluateJavascript
            val pageHost = try { Uri.parse(pageUrl).host.orEmpty() } catch (_: Exception) { "" }
            val nextHost = try { Uri.parse(next).host.orEmpty() } catch (_: Exception) { "" }
            if (nextHost.isBlank() || AdBlock.isBlocked(nextHost)) return@evaluateJavascript
            if (pageHost.isNotBlank() && nextHost != pageHost &&
                !nextHost.endsWith(".$pageHost") && !pageHost.endsWith(".$nextHost")
            ) return@evaluateJavascript
            val ua = try { view.settings.userAgentString.orEmpty() } catch (_: Exception) { "" }
            preloadJob?.cancel()
            preloadJob = viewModelScope.launch(Dispatchers.IO) {
                try {
                    delay(2500)
                    if (!isActive) return@launch
                    val html = fetchTextCapped(next, pageUrl, ua, 1_500_000) ?: return@launch
                    val imgs = Regex(
                        """<img[^>]+(?:src|data-src|data-lazy-src)\s*=\s*["']([^"']+)["']""",
                        RegexOption.IGNORE_CASE
                    ).findAll(html).map { it.groupValues[1] }
                        .map { resolveUrl(next, it) }
                        .filter { it.startsWith("http") }
                        .distinct()
                        .take(12)
                        .toList()
                    var budget = 8_000_000L
                    for (chunk in imgs.chunked(3)) {
                        if (!isActive || budget <= 0) break
                        val jobs = chunk.map { img ->
                            launch {
                                val host = try { Uri.parse(img).host } catch (_: Exception) { null }
                                if (AdBlock.isBlocked(host)) return@launch
                                val bmp = loadMediaBitmap(img, next, ua, maxDim = 900)
                                if (bmp != null) MediaThumbCache.cache.put(img, bmp)
                            }
                        }
                        jobs.forEach { it.join() }
                        budget -= 2_000_000L
                    }
                } catch (_: CancellationException) {
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun resolveUrl(base: String, ref: String): String = try {
        URL(URL(base), ref).toString()
    } catch (_: Exception) {
        ref
    }

    private fun fetchTextCapped(url: String, referer: String, ua: String, cap: Int): String? {
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                if (ua.isNotBlank()) setRequestProperty("User-Agent", ua)
                if (referer.isNotBlank()) setRequestProperty("Referer", referer)
                val cookie = try {
                    android.webkit.CookieManager.getInstance().getCookie(url)
                } catch (_: Exception) { null }
                if (!cookie.isNullOrEmpty()) setRequestProperty("Cookie", cookie)
            }
            if (cn.responseCode !in 200..299) return null
            val buf = ByteArray(cap)
            var total = 0
            cn.inputStream.use { input ->
                while (total < cap) {
                    val n = input.read(buf, total, cap - total)
                    if (n < 0) break
                    total += n
                }
            }
            String(buf, 0, total, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            cn?.disconnect()
        }
    }

    fun revertTranslation() {
        activeWebView()?.evaluateJavascript("window.__bbOriginal&&window.__bbOriginal();", null)
    }

    private fun readAsset(name: String): String? {
        return try {
            appCtx.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    // ---- Tab Management ----

    fun openTab(url: String?, incognito: Boolean = false) {
        if (holders.size >= MAX_TABS) {
            _toastEvents.tryEmit(Lang.t("একসাথে সর্বোচ্চ ") + MAX_TABS + Lang.t(" ট্যাব খোলা যায়"))
            return
        }
        performOpenTab(url, incognito)
    }

    private fun dismissPendingWebPrompts() {
        _jsDialogPrompt.value?.let { pending ->
            _jsDialogPrompt.value = null
            try {
                pending.jsResult?.cancel()
                pending.jsPromptResult?.cancel()
            } catch (_: Exception) {
            }
        }
        _sitePermissionPrompt.value?.let { pending ->
            _sitePermissionPrompt.value = null
            try {
                pending.request.deny()
            } catch (_: Exception) {
            }
        }
        _webNotificationPrompt.value?.let { pending ->
            _webNotificationPrompt.value = null
            pendingWebNotifPromptAfterOsPerm = null
            deliverWebNotifPermissionJs(pending.tabId, pending.requestId, "denied")
        }
    }

    private fun performOpenTab(url: String?, incognito: Boolean) {
        if (holders.size >= MAX_TABS) {
            _toastEvents.tryEmit(Lang.t("একসাথে সর্বোচ্চ ") + MAX_TABS + Lang.t(" ট্যাব খোলা যায়"))
            return
        }
        dismissPendingWebPrompts()
        activeHolder()?.let { cur ->
            cur.webView?.let { w ->
                if (_overlay.value == BrowserOverlay.NONE && cur.thumb == null && w.width > 0 && w.height > 0) {
                    val scale = 320f / w.width.toFloat()
                    drawFallbackThumb(w, cur, 320, (w.height * scale).toInt().coerceIn(120, 640), scale)
                }
            }
        }
        val id = UUID.randomUUID().toString()
        val startUrl = if (url.isNullOrBlank() || isHomeUrl(url)) homeUrl() else url
        val holder = TabHolder(
            id = id,
            url = startUrl,
            title = if (isHomeUrl(startUrl)) Lang.t("হোম") else prettyUrl(startUrl),
            isIncognito = incognito
        )
        holders.add(holder)
        _activeTabId.value = id
        if (!incognito) lastActiveNormalTabId = id
        _overlay.value = BrowserOverlay.NONE
        _autofillPrompt.value = null
        _markAdActive.value = false
        _pendingAdRule.value = null
        stopAutoScroll()
        showBars()
        refreshRetainedTabs()
        refreshNetworkLogs()
        publishTabs()
        saveSession()
    }

    fun selectTab(id: String) {
        if (_activeTabId.value == id) {
            _overlay.value = BrowserOverlay.NONE
            return
        }
        performSelectTab(id)
    }

    fun switchAdjacentTab(delta: Int): Boolean {
        if (holders.size <= 1) return false
        val idx = holders.indexOfFirst { it.id == _activeTabId.value }
        if (idx < 0) return false
        val nextIdx = (idx + delta).coerceIn(0, holders.lastIndex)
        if (nextIdx == idx) return false
        performSelectTab(holders[nextIdx].id)
        return true
    }

    private fun performSelectTab(id: String) {
        if (holders.none { it.id == id }) return
        dismissPendingWebPrompts()
        activeHolder()?.let { cur ->
            cur.webView?.let { w ->
                if (_overlay.value == BrowserOverlay.NONE && cur.thumb == null && w.width > 0 && w.height > 0) {
                    val scale = 320f / w.width.toFloat()
                    drawFallbackThumb(w, cur, 320, (w.height * scale).toInt().coerceIn(120, 640), scale)
                }
            }
        }
        _activeTabId.value = id
        if (holders.firstOrNull { it.id == id }?.isIncognito == false) {
            lastActiveNormalTabId = id
        }
        _overlay.value = BrowserOverlay.NONE
        _autofillPrompt.value = null
        _markAdActive.value = false
        _pendingAdRule.value = null
        stopAutoScroll()
        showBars()
        refreshRetainedTabs()
        refreshNetworkLogs()
        publishTabs()
    }

    fun closeTab(id: String, showUndo: Boolean = true) {
        val idx = holders.indexOfFirst { it.id == id }
        if (idx < 0) return
        val removed = holders.removeAt(idx)
        val wasIncognito = removed.isIncognito
        if (!wasIncognito && removed.url.isNotBlank() && !isHomeUrl(removed.url)) {
            val tabTitle = removed.title.ifBlank { prettyUrl(removed.url) }
            val rec = ClosedTabRecord(
                url = removed.url,
                title = tabTitle
            )
            _closedTabs.update { listOf(rec) + it.filterNot { r -> r.url == rec.url }.take(14) }
            if (showUndo) {
                undoBannerJob?.cancel()
                _undoClosedBanner.value = UndoClosedTabBanner(removed.url, tabTitle)
                undoBannerJob = viewModelScope.launch {
                    delay(4500L)
                    _undoClosedBanner.value = null
                }
            }
        }
        destroyWebView(removed.webView, wasIncognito)
        if (wasIncognito) {
            incognitoNotifPerms.keys.removeIf { it.startsWith("$id|") }
            if (_webNotificationPrompt.value?.tabId == id) {
                _webNotificationPrompt.value = null
            }
            if (holders.none { it.isIncognito }) {
                clearIncognitoFootprint()
            }
        }
        if (!wasIncognito) {
            deleteThumbFileAsync(id)
        }
        tabNetworkLogs.remove(id)
        if (holders.isEmpty()) {
            openTab(null, false)
            return
        }
        if (_activeTabId.value == id) {
            val nextIdx = (idx - 1).coerceIn(0, holders.lastIndex)
            val next = holders[nextIdx]
            _activeTabId.value = next.id
            if (!next.isIncognito) lastActiveNormalTabId = next.id
        }
        if (lastActiveNormalTabId == id) {
            lastActiveNormalTabId = holders.firstOrNull { !it.isIncognito }?.id
        }
        refreshRetainedTabs()
        refreshNetworkLogs()
        publishTabs()
        saveSession()
    }

    fun moveTab(fromId: String, toId: String) {
        if (fromId == toId) return
        val fromIdx = holders.indexOfFirst { it.id == fromId }
        val toIdx = holders.indexOfFirst { it.id == toId }
        if (fromIdx < 0 || toIdx < 0 || fromIdx == toIdx) return
        val moved = holders.removeAt(fromIdx)
        holders.add(toIdx, moved)
        publishTabs()
        saveSession()
    }

    fun dismissUndoClosedBanner() {
        undoBannerJob?.cancel()
        _undoClosedBanner.value = null
    }

    fun undoClosedTabBanner() {
        val banner = _undoClosedBanner.value ?: return
        dismissUndoClosedBanner()
        _closedTabs.update { list -> list.filterNot { it.url == banner.url } }
        openTab(banner.url, incognito = false)
    }

    fun reopenLastClosedTab() {
        val list = _closedTabs.value
        val first = list.firstOrNull() ?: return
        _closedTabs.value = list.drop(1)
        openTab(first.url, incognito = false)
    }

    fun closeAllTabs() {
        stopAutoScroll()
        dismissUndoClosedBanner()
        val hadIncognito = holders.any { it.isIncognito }
        holders.forEach { destroyWebView(it.webView, it.isIncognito) }
        holders.clear()
        clearAllThumbFilesAsync()
        if (hadIncognito) clearIncognitoFootprint()
        openTab(null, false)
    }

    fun pauseWebViews() {
        holders.forEach { h ->
            try {
                h.webView?.onPause()
            } catch (_: Exception) {
            }
        }
    }

    fun resumeWebViews() {
        try {
            activeWebView()?.onResume()
            refreshRetainedTabs()
        } catch (_: Exception) {
        }
    }

    private fun destroyWebView(wv: WebView?, clearEphemeral: Boolean = false) {
        if (wv == null) return
        try {
            wv.stopLoading()
            wv.onPause()
            if (clearEphemeral) {
                wv.clearHistory()
                wv.clearFormData()
                wv.clearCache(false)
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.loadUrl("about:blank")
            wv.removeAllViews()
            wv.destroy()
        } catch (_: Exception) {
        }
    }

    private fun clearIncognitoFootprint() {
        incognitoNotifPerms.clear()
        try {
            val cm = CookieManager.getInstance()
            cm.removeSessionCookies(null)
            cm.flush()
            WebViewDatabase.getInstance(appCtx).clearHttpAuthUsernamePassword()
        } catch (_: Exception) {
        }
    }

    private tailrec fun findActivity(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> findActivity(ctx.baseContext)
        else -> null
    }

    private fun scheduleThumbCapture(tabId: String, delayMs: Long = 380L) {
        thumbJob?.cancel()
        thumbJob = viewModelScope.launch {
            delay(delayMs)
            if (_activeTabId.value == tabId && _overlay.value == BrowserOverlay.NONE) {
                val h = activeHolder()
                if (h != null && h.id == tabId && !h.isLoading) {
                    captureThumb()
                }
            }
        }
    }

    fun captureThumb(onComplete: (() -> Unit)? = null) {
        val h = activeHolder()
        val w = h?.webView
        if (h == null || w == null || _overlay.value != BrowserOverlay.NONE ||
            !w.isAttachedToWindow || w.windowVisibility != View.VISIBLE ||
            w.width <= 0 || w.height <= 0
        ) {
            onComplete?.invoke()
            return
        }
        val targetW = 320
        val scale = targetW.toFloat() / w.width.toFloat()
        val bw = targetW.coerceIn(120, 360)
        val bh = (w.height * scale).toInt().coerceIn(120, 640)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val window = findActivity(w.context)?.window
            val loc = IntArray(2)
            w.getLocationInWindow(loc)
            val rect = Rect(loc[0], loc[1], loc[0] + w.width, loc[1] + w.height)
            val decor = window?.decorView
            if (decor != null && decor.width > 0 && decor.height > 0) {
                rect.intersect(0, 0, decor.width, decor.height)
            }
            if (window == null || rect.width() <= 0 || rect.height() <= 0) {
                drawFallbackThumb(w, h, bw, bh, scale)
                onComplete?.invoke()
                return
            }
            val mainHandler = Handler(Looper.getMainLooper())
            val completed = java.util.concurrent.atomic.AtomicBoolean(false)
            val timeoutGuard = Runnable {
                if (completed.compareAndSet(false, true)) {
                    drawFallbackThumb(w, h, bw, bh, scale)
                    onComplete?.invoke()
                }
            }
            mainHandler.postDelayed(timeoutGuard, 160L)
            try {
                val bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                PixelCopy.request(
                    window,
                    rect,
                    bm,
                    { result ->
                        mainHandler.removeCallbacks(timeoutGuard)
                        if (result == PixelCopy.SUCCESS) {
                            h.thumb = bm
                            h.lastThumbUrl = h.url
                            if (!h.isIncognito) {
                                persistThumbAsync(h.id, bm)
                            }
                            publishTabs()
                        } else {
                            bm.recycle()
                            if (_overlay.value == BrowserOverlay.NONE) {
                                drawFallbackThumb(w, h, bw, bh, scale)
                            }
                        }
                        if (completed.compareAndSet(false, true)) {
                            onComplete?.invoke()
                        }
                    },
                    mainHandler
                )
            } catch (_: Throwable) {
                mainHandler.removeCallbacks(timeoutGuard)
                drawFallbackThumb(w, h, bw, bh, scale)
                if (completed.compareAndSet(false, true)) {
                    onComplete?.invoke()
                }
            }
        } else {
            drawFallbackThumb(w, h, bw, bh, scale)
            onComplete?.invoke()
        }
    }

    private fun drawFallbackThumb(
        w: WebView,
        h: TabHolder,
        bw: Int,
        bh: Int,
        scale: Float,
        force: Boolean = false
    ) {
        if (!w.isAttachedToWindow || w.width <= 0 || w.height <= 0) return
        if (!force && h.thumb != null && h.lastThumbUrl == h.url) return
        try {
            val bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.RGB_565)
            val c = Canvas(bm)
            c.scale(scale, scale)
            w.draw(c)
            h.thumb = bm
            h.lastThumbUrl = h.url
            if (!h.isIncognito) {
                persistThumbAsync(h.id, bm)
            }
            publishTabs()
        } catch (_: Throwable) {
        }
    }

    private fun tabThumbsDir(): File = File(appCtx.filesDir, "tab_thumbs")

    private fun thumbFile(tabId: String): File {
        val safe = tabId.replace(Regex("[^a-zA-Z0-9_-]"), "").ifEmpty { "tab" }
        return File(tabThumbsDir(), "$safe.jpg")
    }

    private fun persistThumbAsync(tabId: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        val copy = try {
            bitmap.copy(Bitmap.Config.RGB_565, false)
        } catch (_: Throwable) {
            null
        } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dir = tabThumbsDir()
                if (!dir.exists()) dir.mkdirs()
                val target = thumbFile(tabId)
                val tmp = File(dir, "${target.name}.tmp")
                FileOutputStream(tmp).use { out ->
                    copy.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    out.flush()
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            } catch (_: Throwable) {
            } finally {
                try {
                    if (!copy.isRecycled) copy.recycle()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun loadSavedThumbsAsync(validIds: List<String>) {
        if (validIds.isEmpty()) return
        val validSet = validIds.map { it.replace(Regex("[^a-zA-Z0-9_-]"), "") }.toSet()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val dir = tabThumbsDir()
                if (!dir.exists()) return@withContext emptyMap<String, Bitmap>()
                // Prune orphan files belonging to closed tabs
                dir.listFiles()?.forEach { file ->
                    val base = file.name.removeSuffix(".jpg").removeSuffix(".tmp")
                    if (!file.name.endsWith(".jpg") || base !in validSet) {
                        try {
                            file.delete()
                        } catch (_: Throwable) {
                        }
                    }
                }
                val map = HashMap<String, Bitmap>(validIds.size)
                for (id in validIds) {
                    val f = thumbFile(id)
                    if (!f.exists() || f.length() == 0L) continue
                    try {
                        val bm = BitmapFactory.decodeFile(f.absolutePath)
                        if (bm != null) map[id] = bm
                    } catch (_: Throwable) {
                    }
                }
                map
            }
            if (loaded.isEmpty()) return@launch
            var updated = false
            for (h in holders) {
                if (h.isIncognito || h.thumb != null) continue
                val bm = loaded[h.id] ?: continue
                h.thumb = bm
                h.lastThumbUrl = h.url
                updated = true
            }
            if (updated) publishTabs()
        }
    }

    private fun deleteThumbFileAsync(tabId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val f = thumbFile(tabId)
                if (f.exists()) f.delete()
            } catch (_: Throwable) {
            }
        }
    }

    private fun clearAllThumbFilesAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dir = tabThumbsDir()
                if (dir.exists()) {
                    dir.listFiles()?.forEach { it.delete() }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun tryOpenInCustomTab(url: String): Boolean {
        if (!isRealPage(url)) return false
        val toolbarColor = try {
            android.graphics.Color.parseColor("#${themeHex.surfaceHex}")
        } catch (_: Throwable) {
            null
        }
        val launched = WebEngine.openCustomTab(appCtx, url, toolbarColor)
        if (!launched) {
            _toastEvents.tryEmit(Lang.t("Chrome Custom Tab পাওয়া যায়নি — বিল্ট-ইন WebView ব্যবহার হচ্ছে"))
        }
        return launched
    }

    // ---- Navigation ----

    fun go(rawInput: String) {
        val input = rawInput.trim()
        if (input.isEmpty()) return
        val url = toUrlOrSearch(input)
        val active = activeHolder()
        if (active != null && !active.isIncognito && isRealPage(url) &&
            WebEngine.isCustomTabMode(prefs)
        ) {
            _isUrlFocused.value = false
            _suggestions.value = emptyList()
            if (tryOpenInCustomTab(url)) return
        }
        val wv = active?.webView ?: activeWebView() ?: return
        _isUrlFocused.value = false
        _suggestions.value = emptyList()
        _addressText.value = if (isHomeUrl(url)) "" else url
        showBars()
        wv.loadUrl(url)
    }

    fun reloadOrStop() {
        val h = activeHolder() ?: return
        val wv = h.webView ?: return
        if (h.isLoading) {
            wv.stopLoading()
        } else if (!h.lastErrorUrl.isNullOrEmpty()) {
            val target = h.lastErrorUrl!!
            h.lastErrorUrl = null
            wv.loadUrl(target)
        } else {
            wv.reload()
        }
    }

    fun refreshActivePage() {
        val h = activeHolder() ?: return
        val wv = h.webView ?: return
        if (!h.lastErrorUrl.isNullOrEmpty()) {
            val target = h.lastErrorUrl!!
            h.lastErrorUrl = null
            wv.loadUrl(target)
        } else {
            wv.reload()
        }
    }

    fun goBack(): Boolean {
        val h = activeHolder() ?: return false
        val wv = h.webView ?: return false
        // Voltar nunca troca de aba/janela: só anda no histórico desta
        // aba. Aba popup não fecha nem volta para a aba que a abriu, e o
        // histórico global (páginas de outras janelas) não entra aqui.
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        // Origem guardada nesta mesma aba (redirect/intent que substituiu
        // a página): volta para ela sem sair da aba.
        val origin = h.returnUrl
        if (!origin.isNullOrEmpty() && origin != h.url && isRealPage(origin)) {
            h.returnUrl = null
            wv.loadUrl(origin)
            return true
        }
        // Fim do histórico desta aba: quem chamou decide (sair do app).
        return false
    }

    fun goForward() {
        activeWebView()?.let { if (it.canGoForward()) it.goForward() }
    }

    fun goHome() {
        _isUrlFocused.value = false
        _suggestions.value = emptyList()
        showBars()
        activeWebView()?.loadUrl(homeUrl())
    }

    fun searchWithEngine(query: String, engine: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val enc = try { URLEncoder.encode(q, "UTF-8") } catch (_: Exception) { q }
        val url = when (engine) {
            "google_ai" -> {
                if (looksLikeDirectUrl(q)) toDirectUrl(q)
                else "https://www.google.com/search?udm=50&q=$enc"
            }
            "duckduckgo", "ddg" -> "https://duckduckgo.com/?q=$enc"
            "bing" -> "https://www.bing.com/search?q=$enc"
            "startpage" -> "https://www.startpage.com/do/search?query=$enc"
            "brave" -> "https://search.brave.com/search?q=$enc"
            else -> "https://www.google.com/search?q=$enc"
        }
        val wv = activeWebView() ?: return
        _isUrlFocused.value = false
        _suggestions.value = emptyList()
        _addressText.value = url
        wv.loadUrl(url)
    }

    private fun looksLikeDirectUrl(input: String): Boolean {
        val lower = input.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://")) {
            return true
        }
        return ' ' !in input && ('.' in input || lower.startsWith("localhost"))
    }

    private fun toDirectUrl(input: String): String {
        val lower = input.lowercase(Locale.US)
        return if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://")) {
            input
        } else {
            "https://$input"
        }
    }

    private fun toUrlOrSearch(input: String): String {
        if (looksLikeDirectUrl(input)) {
            return toDirectUrl(input)
        }
        val enc = try { URLEncoder.encode(input, "UTF-8") } catch (_: Exception) { input }
        return when (prefs.getString("search", "google")) {
            "google_ai" -> "https://www.google.com/search?udm=50&q=$enc"
            "duckduckgo", "ddg" -> "https://duckduckgo.com/?q=$enc"
            "bing" -> "https://www.bing.com/search?q=$enc"
            "startpage" -> "https://www.startpage.com/do/search?query=$enc"
            "brave" -> "https://search.brave.com/search?q=$enc"
            else -> "https://www.google.com/search?q=$enc"
        }
    }

    fun prettyUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        if (isHomeUrl(url)) return Lang.t("হোম")
        return try {
            val h = Uri.parse(url).host ?: return url
            if (h.startsWith("www.")) h.substring(4) else h
        } catch (_: Exception) {
            url
        }
    }

    // ---- Search Suggestions ----

    fun onAddressFocusChanged(focused: Boolean) {
        _isUrlFocused.value = focused
        if (focused) {
            showBars()
            val curUrl = activeHolder()?.url.orEmpty()
            _addressText.value = if (isHomeUrl(curUrl)) "" else curUrl
            updateSuggestions(_addressText.value)
        } else {
            _suggestions.value = emptyList()
            val curUrl = activeHolder()?.url.orEmpty()
            _addressText.value = if (isHomeUrl(curUrl)) "" else curUrl
        }
    }

    fun showBars() {
        scrollDeltaAccum = 0
        if (!_topBarVisible.value) _topBarVisible.value = true
        if (!_bottomBarVisible.value) _bottomBarVisible.value = true
    }

    private fun onWebScroll(view: WebView, deltaY: Int, scrollY: Int) {
        if (view !== activeWebView()) return
        val mode = _hideBarsMode.value
        val curUrl = activeHolder()?.url
        if (mode == HideBarsMode.NONE || isHomeUrl(curUrl) || _isUrlFocused.value || _findVisible.value || _isFullscreenBrowser.value) {
            showBars()
            return
        }
        if (scrollY <= 16 && deltaY <= 0) {
            showBars()
            return
        }
        if (kotlin.math.abs(deltaY) < 2) return
        if ((deltaY > 0 && scrollDeltaAccum < 0) || (deltaY < 0 && scrollDeltaAccum > 0)) {
            scrollDeltaAccum = 0
        }
        scrollDeltaAccum += deltaY
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastBarToggleAtMs < 140L) return

        val hideThreshold = 96
        val showThreshold = -32
        if (scrollDeltaAccum > hideThreshold) {
            scrollDeltaAccum = 0
            var changed = false
            if (mode == HideBarsMode.BOTH || mode == HideBarsMode.TOP_ONLY) {
                if (_topBarVisible.value) {
                    _topBarVisible.value = false
                    changed = true
                }
            }
            if (mode == HideBarsMode.BOTH || mode == HideBarsMode.BOTTOM_ONLY) {
                if (_bottomBarVisible.value) {
                    _bottomBarVisible.value = false
                    changed = true
                }
            }
            if (changed) lastBarToggleAtMs = now
        } else if (scrollDeltaAccum < showThreshold) {
            if (!_topBarVisible.value || !_bottomBarVisible.value) {
                lastBarToggleAtMs = now
            }
            showBars()
        }
    }

    fun onAddressChanged(q: String) {
        _addressText.value = q
        updateSuggestions(q)
    }

    private fun updateSuggestions(raw: String) {
        val q = raw.trim()
        if (!_isUrlFocused.value || q.isEmpty()) {
            _suggestions.value = emptyList()
            return
        }
        buildSuggestionList(q)
        if (q.length >= 2 && "://" !in q && ' ' in q || q.length >= 2 && '.' !in q) {
            suggestJob?.cancel()
            suggestJob = viewModelScope.launch {
                delay(220)
                val remote = fetchRemoteSuggestions(q)
                if (_isUrlFocused.value && _addressText.value.trim().equals(q, ignoreCase = true)) {
                    suggestRemote = remote
                    suggestRemoteQuery = q
                    buildSuggestionList(q)
                }
            }
        }
    }

    private fun buildSuggestionList(q: String) {
        val lower = q.lowercase(Locale.US)
        val out = mutableListOf<SuggestItem>()
        if ('.' in q && ' ' !in q) {
            val url = if (lower.startsWith("http")) q else "https://$q"
            out.add(SuggestItem("public", url, null, url))
        }
        out.add(SuggestItem("search", q, null, q))

        if (suggestRemoteQuery.equals(q, ignoreCase = true)) {
            for (term in suggestRemote.take(4)) {
                if (!term.equals(q, ignoreCase = true)) {
                    out.add(SuggestItem("search", term, null, term))
                }
            }
        }
        for (b in _bookmarks.value) {
            if (b.title.lowercase(Locale.US).contains(lower) || b.url.lowercase(Locale.US).contains(lower)) {
                out.add(SuggestItem("star", b.title, prettyUrl(b.url), b.url))
                if (out.size >= 8) break
            }
        }
        val rankedHistory = _history.value.sortedByDescending {
            it.visits * 10 + if (System.currentTimeMillis() - it.lastAt < 86_400_000L) 5 else 0
        }
        for (h in rankedHistory) {
            if (h.title.lowercase(Locale.US).contains(lower) || h.url.lowercase(Locale.US).contains(lower)) {
                if (out.none { it.target == h.url }) {
                    out.add(SuggestItem("history", h.title, prettyUrl(h.url), h.url))
                }
                if (out.size >= 9) break
            }
        }
        _suggestions.value = out.take(8)
    }

    private suspend fun fetchRemoteSuggestions(q: String): List<String> = withContext(Dispatchers.IO) {
        var cn: HttpURLConnection? = null
        try {
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&q=${URLEncoder.encode(q, "UTF-8")}"
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (cn.responseCode != 200) return@withContext emptyList()
            val body = cn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(body).optJSONArray(1) ?: return@withContext emptyList()
            (0 until minOf(arr.length(), 6)).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() } }
        } catch (_: Exception) {
            emptyList()
        } finally {
            cn?.disconnect()
        }
    }

    // ---- Bookmarks / History / Sites / Session ----

    private fun reloadPrefsLists() {
        _bookmarks.value = loadPageList("bookmarks")
        _history.value = loadPageList("history")
        _sites.value = loadSitesList()
    }

    private fun loadPageList(key: String): List<PageRecord> {
        val out = mutableListOf<PageRecord>()
        try {
            val arr = JSONArray(prefs.getString(key, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(PageRecord(o.optString("t", ""), o.optString("u", ""), o.optInt("v", 1), o.optLong("l", 0L)))
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun savePageList(key: String, list: List<PageRecord>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("t", it.title)
                put("u", it.url)
                put("v", it.visits)
                put("l", it.lastAt)
            })
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    // Hyper: no default quick links. Only sites the user adds.
    private fun defaultSites(): List<SavedSite> = emptyList()

    private val formerDefaultSiteUrls = setOf(
        "https://www.google.com", "https://m.facebook.com",
        "https://www.instagram.com", "https://mail.google.com",
        "https://github.com", "https://m.youtube.com",
        "https://stackoverflow.com", "https://developer.mozilla.org"
    )

    private fun loadSitesList(): List<SavedSite> {
        if (prefs.getInt("sites_rev", 1) < SITES_REV) {
            val old = loadRawSites()
            val merged = if (prefs.contains("sites") && old.isEmpty()) {
                mutableListOf()
            } else {
                defaultSites().toMutableList()
            }
            for (row in old) {
                if (row.url in OLD_SITE_URLS || row.url in formerDefaultSiteUrls) continue
                if (merged.none { it.url == row.url }) merged.add(row)
            }
            saveSitesList(merged)
            prefs.edit().putInt("sites_rev", SITES_REV).apply()
            return merged
        }
        return loadRawSites()
    }

    private fun loadRawSites(): List<SavedSite> {
        val out = mutableListOf<SavedSite>()
        try {
            val arr = JSONArray(prefs.getString("sites", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(SavedSite(o.optString("n", ""), o.optString("u", "")))
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun saveSitesList(list: List<SavedSite>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("n", it.name)
                put("u", it.url)
            })
        }
        prefs.edit().putString("sites", arr.toString()).apply()
        _sites.value = list
        holders.forEach { h ->
            if (isHomeUrl(h.url)) h.webView?.let { injectSites(it) }
        }
    }

    fun toggleBookmark() {
        val h = activeHolder() ?: return
        val u = h.url
        if (!isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("এই পেজ বুকমার্ক করা যায় না"))
            return
        }
        val cur = _bookmarks.value.toMutableList()
        val idx = cur.indexOfFirst { it.url == u }
        if (idx >= 0) {
            cur.removeAt(idx)
            _toastEvents.tryEmit(Lang.t("বুকমার্ক সরানো হয়েছে"))
        } else {
            cur.add(0, PageRecord(h.title.ifBlank { prettyUrl(u) }, u))
            _toastEvents.tryEmit(Lang.t("বুকমার্ক সেভ হয়েছে"))
        }
        _bookmarks.value = cur
        savePageList("bookmarks", cur)
    }

    fun watchHistory(): List<PageRecord> {
        val out = mutableListOf<PageRecord>()
        try {
            val arr = JSONArray(prefs.getString("watch_history", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(PageRecord(o.optString("t", ""), o.optString("u", ""), 1, o.optLong("at", 0L)))
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun removeBookmark(url: String) {
        val next = _bookmarks.value.filterNot { it.url == url }
        _bookmarks.value = next
        savePageList("bookmarks", next)
    }

    private fun recordHistory(title: String, url: String) {
        // Histórico inteligente: conta visitas, guarda quando foi a
        // última e não registra host de anúncio/redirecionamento.
        val host = try { Uri.parse(url).host } catch (_: Exception) { null }
        if (!host.isNullOrEmpty() && AdBlock.isBlocked(host)) return
        val old = _history.value.firstOrNull { it.url == url }
        val next = _history.value.filterNot { it.url == url }.toMutableList()
        next.add(
            0,
            PageRecord(
                title.ifBlank { old?.title ?: prettyUrl(url) },
                url,
                (old?.visits ?: 0) + 1,
                System.currentTimeMillis()
            )
        )
        val trimmed = next.take(300)
        _history.value = trimmed
        savePageList("history", trimmed)
    }

    fun removeHistoryItem(url: String) {
        val next = _history.value.filterNot { it.url == url }
        _history.value = next
        savePageList("history", next)
    }

    fun clearHistory() {
        _history.value = emptyList()
        savePageList("history", emptyList())
    }

    fun addCurrentToHome() {
        val h = activeHolder() ?: return
        val u = h.url
        if (!isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("এই পেজটা হোমে যোগ করা যায় না"))
            return
        }
        val cur = _sites.value.toMutableList()
        if (cur.any { it.url == u }) {
            _toastEvents.tryEmit(Lang.t("সাইটটা আগেই হোমে আছে"))
            return
        }
        var name = h.title.ifBlank { prettyUrl(u) }
        if (name.length > 24) name = name.substring(0, 24).trim() + "…"
        cur.add(SavedSite(name, u))
        saveSitesList(cur)
        _toastEvents.tryEmit(Lang.t("হোমে যোগ হয়েছে"))
    }

    fun openSiteEditor(forHomeAdd: Boolean, site: SavedSite? = null) {
        _siteEditor.value = forHomeAdd to site
    }

    fun closeSiteEditor() {
        _siteEditor.value = null
    }

    fun saveSiteFromEditor(oldUrl: String?, name: String, rawUrl: String) {
        val u = rawUrl.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val n = name.trim().ifEmpty { prettyUrl(u) }
        val cur = _sites.value.toMutableList()
        if (oldUrl != null) {
            val idx = cur.indexOfFirst { it.url == oldUrl }
            if (idx >= 0) cur[idx] = SavedSite(n, u) else cur.add(SavedSite(n, u))
        } else {
            if (cur.none { it.url == u }) cur.add(SavedSite(n, u))
        }
        saveSitesList(cur)
        _siteEditor.value = null
    }

    fun removeSite(url: String) {
        val next = _sites.value.filterNot { it.url == url }
        saveSitesList(next)
        _toastEvents.tryEmit(Lang.t("হোম থেকে সরানো হয়েছে"))
    }

    fun saveSiteOrder(json: String) {
        try {
            val arr = JSONArray(json)
            val have = _sites.value.toMutableList()
            val out = mutableListOf<SavedSite>()
            for (i in 0 until arr.length()) {
                val u = arr.optString(i, "")
                val idx = have.indexOfFirst { it.url == u }
                if (idx >= 0) out.add(have.removeAt(idx))
            }
            out.addAll(have)
            saveSitesList(out)
        } catch (_: Exception) {
        }
    }

    fun prepareForBackup() {
        saveSession()
        try {
            CookieManager.getInstance().flush()
        } catch (_: Throwable) {
        }
    }

    fun markRestoredForRestart() {
        skipNextSessionSaveOnPause = true
    }

    fun saveSession(sync: Boolean = false) {
        if (skipNextSessionSaveOnPause) return
        try {
            val active = activeHolder()
            val activeWv = active?.webView
            if (active != null && !active.isIncognito && activeWv != null &&
                _overlay.value == BrowserOverlay.NONE &&
                activeWv.isAttachedToWindow && activeWv.windowVisibility == View.VISIBLE &&
                activeWv.width > 0 && activeWv.height > 0 &&
                (active.thumb == null || (active.lastThumbUrl != active.url && !active.isLoading))
            ) {
                val scale = 320f / activeWv.width.toFloat()
                drawFallbackThumb(
                    activeWv,
                    active,
                    320,
                    (activeWv.height * scale).toInt().coerceIn(120, 640),
                    scale,
                    force = active.thumb == null
                )
            }
            val arr = JSONArray()
            val targetActiveId = when {
                active != null && !active.isIncognito -> active.id
                !lastActiveNormalTabId.isNullOrEmpty() -> lastActiveNormalTabId
                else -> holders.firstOrNull { !it.isIncognito }?.id
            }
            var activeUrlIdx = 0
            var curIdx = 0
            for (h in holders) {
                if (h.isIncognito) continue
                val cleanUrl = when {
                    isRealPage(h.url) -> h.url
                    isHomeUrl(h.url) -> "home"
                    isRealPage(h.lastGood) -> h.lastGood!!
                    else -> "home"
                }
                val cleanTitle = if (cleanUrl == "home") Lang.t("হোম") else h.title
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("u", cleanUrl)
                    put("t", cleanTitle)
                })
                val curThumb = h.thumb
                if (curThumb != null && !curThumb.isRecycled && !thumbFile(h.id).exists()) {
                    persistThumbAsync(h.id, curThumb)
                }
                if (h.id == targetActiveId) activeUrlIdx = curIdx
                curIdx++
            }
            val editor = prefs.edit()
                .putString("session_tabs", arr.toString())
                .putInt("session_active", activeUrlIdx)
            if (sync) editor.commit() else editor.apply()
        } catch (_: Exception) {
        }
    }

    private fun restoreSessionOrOpenHome() {
        _isUrlFocused.value = false
        val mode = StartupMode.resolve(prefs)
        if (mode == StartupMode.CUSTOM) {
            val customUrl = StartupMode.normalizeCustomUrl(
                prefs.getString(StartupMode.PREF_CUSTOM_URL, "").orEmpty()
            )
            if (customUrl != null) {
                clearAllThumbFilesAsync()
                val tabId = UUID.randomUUID().toString()
                holders.add(
                    TabHolder(
                        id = tabId,
                        url = customUrl,
                        title = prettyUrl(customUrl)
                    )
                )
                _activeTabId.value = tabId
                lastActiveNormalTabId = tabId
                _addressText.value = customUrl
                publishTabs()
                return
            }
        }
        if (mode == StartupMode.HOME) {
            clearAllThumbFilesAsync()
            openTab(null, false)
            return
        }
        // mode == StartupMode.CONTINUE: restore tabs & focus last active website cleanly
        try {
            val raw = prefs.getString("session_tabs", null)
            if (!raw.isNullOrEmpty()) {
                val arr = JSONArray(raw)
                val activeIdx = prefs.getInt("session_active", 0)
                val usedIds = HashSet<String>()
                if (arr.length() > 0) {
                    for (i in 0 until minOf(arr.length(), MAX_TABS)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val u = o.optString("u", "home").trim()
                        val t = o.optString("t", "")
                        val savedId = o.optString("id", "").takeIf { it.isNotBlank() && it !in usedIds }
                        val tabId = savedId ?: UUID.randomUUID().toString()
                        usedIds.add(tabId)
                        val resolved = when {
                            u.isEmpty() || u == "home" || u == "about:blank" || isHomeUrl(u) -> homeUrl()
                            u.startsWith("http://") || u.startsWith("https://") -> u
                            else -> homeUrl()
                        }
                        holders.add(
                            TabHolder(
                                id = tabId,
                                url = resolved,
                                title = t.ifBlank { if (isHomeUrl(resolved)) Lang.t("হোম") else prettyUrl(resolved) }
                            )
                        )
                    }
                    if (holders.isNotEmpty()) {
                        var safeIdx = activeIdx.coerceIn(0, holders.lastIndex)
                        val preferWeb = prefs.getBoolean(StartupMode.PREF_PREFER_WEB, true)
                        if (preferWeb && isHomeUrl(holders[safeIdx].url)) {
                            val lastRealIdx = holders.indexOfLast { isRealPage(it.url) }
                            if (lastRealIdx >= 0) safeIdx = lastRealIdx
                        }
                        val chosen = holders[safeIdx]
                        _activeTabId.value = chosen.id
                        lastActiveNormalTabId = chosen.id
                        _addressText.value = if (isHomeUrl(chosen.url)) "" else chosen.url
                        publishTabs()
                        loadSavedThumbsAsync(holders.map { it.id })
                        return
                    }
                }
            }
        } catch (_: Exception) {
        }
        openTab(null, false)
    }

    // ---- Page & Tools ----

    fun setOverlay(target: BrowserOverlay) {
        if (target == BrowserOverlay.TABS && _overlay.value == BrowserOverlay.NONE) {
            val h = activeHolder()
            val w = h?.webView
            if (h != null && w != null && w.width > 0 && w.height > 0 &&
                (h.thumb == null || (h.lastThumbUrl != h.url && !h.isLoading))
            ) {
                val scale = 320f / w.width.toFloat()
                drawFallbackThumb(
                    w,
                    h,
                    320,
                    (w.height * scale).toInt().coerceIn(120, 640),
                    scale,
                    force = h.thumb == null
                )
            }
            _overlay.value = BrowserOverlay.TABS
            return
        }
        if (target == BrowserOverlay.NETWORK_LOG) refreshNetworkLogs()
        _overlay.value = target
    }

    fun toggleNightMode() {
        val next = if (themeHex.isDark) ThemeMode.LIGHT else ThemeMode.DARK
        prefs.edit().putString("theme", next).apply()
        onSettingsUpdated()
    }

    fun toggleDesktopMode() {
        _desktopMode.value = !_desktopMode.value
        if (_desktopMode.value) {
            _userAgentPreset.value = UserAgentPreset.DESKTOP
        } else if (_userAgentPreset.value == UserAgentPreset.DESKTOP) {
            _userAgentPreset.value = UserAgentPreset.MOBILE
        }
        activeWebView()?.let { wv ->
            applyWebSettings(wv, activeHolder()?.url.orEmpty())
            wv.reload()
        }
        _toastEvents.tryEmit(
            if (_desktopMode.value) Lang.t("ডেস্কটপ মোড চালু") else Lang.t("মোবাইল মোড চালু")
        )
    }

    fun toggleForceDark() {
        _forceDark.value = !_forceDark.value
        activeWebView()?.reload()
    }

    fun openFindInPage() {
        _overlay.value = BrowserOverlay.NONE
        _findVisible.value = true
    }

    fun updateFindQuery(q: String) {
        _findQuery.value = q
        if (q.isEmpty()) {
            activeWebView()?.clearMatches()
            _findMatchText.value = ""
        } else {
            activeWebView()?.findAllAsync(q)
        }
    }

    fun stepFind(forward: Boolean) {
        activeWebView()?.findNext(forward)
    }

    fun closeFind() {
        _findVisible.value = false
        _findQuery.value = ""
        _findMatchText.value = ""
        activeWebView()?.clearMatches()
    }

    fun printPage(activity: Activity?) {
        val wv = activeWebView() ?: return
        if (activity == null) return
        try {
            val pm = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
            val jobName = (activeHolder()?.title ?: "Page").take(40)
            pm.print(jobName, wv.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
        } catch (_: Exception) {
            _toastEvents.tryEmit(Lang.t("এই ফোনে প্রিন্ট চালু নেই"))
        }
    }

    fun dismissDoneBanner() {
        _doneBanner.value = null
    }

    fun dismissLinkSheet() {
        _linkSheet.value = null
    }

    fun dismissMediaPicker() {
        _mediaPicker.value = null
        if (hunterJob?.isActive != true) {
            _mediaResolveStatus.value = null
            _mediaResolvingUrl.value = null
        }
    }

    fun dismissVideoPlayerPicker() {
        _videoPlayerPicker.value = null
    }

    fun dismissTubePicker() {
        tubeDownloadJob?.cancel()
        tubeDownloadJob = null
        _tubeInstallPhase.value = TubeInstallPhase.Idle
        _tubePicker.value = null
        try {
            val part = File(appCtx.cacheDir, "hyper-tube-latest.apk.part")
            if (part.exists()) part.delete()
        } catch (_: Exception) {
        }
    }

    fun dismissDownloadPicker() {
        _downloadPicker.value = null
    }

    fun setTranslateSheet(visible: Boolean) {
        _translateSheet.value = visible
    }

    fun setLangPickerSheet(visible: Boolean) {
        _langPickerSheet.value = visible
    }

    fun dismissUpdatePrompt() {
        _updatePrompt.value = null
    }

    fun dismissNetworkCheck() {
        _networkCheckText.value = null
    }

    fun setAboutDialog(visible: Boolean) {
        _aboutDialog.value = visible
    }

    fun setSiteSecurityVisible(visible: Boolean) {
        _siteSecurityVisible.value = visible
    }

    fun toggleAdBlockPref() {
        val next = !_adBlockEnabled.value
        prefs.edit().putBoolean("adblock", next).apply()
        _adBlockEnabled.value = next
        activeWebView()?.reload()
    }

    fun toggleJsPref() {
        val next = !_jsEnabled.value
        prefs.edit().putBoolean("js", next).apply()
        _jsEnabled.value = next
        holders.forEach { it.webView?.let { wv -> applyWebSettings(wv) } }
        activeWebView()?.reload()
    }

    fun toggleImagesPref() {
        val next = !_imagesEnabled.value
        prefs.edit().putBoolean("images", next).apply()
        _imagesEnabled.value = next
        holders.forEach { it.webView?.let { wv -> applyWebSettings(wv) } }
        activeWebView()?.reload()
    }

    fun clearSiteCookies(url: String) {
        val host = try { Uri.parse(url).host?.lowercase(Locale.US) } catch (_: Exception) { null }
        if (host.isNullOrEmpty()) return
        try {
            val cm = CookieManager.getInstance()
            val origins = listOf("https://$host", "http://$host", "https://.$host")
            for (origin in origins) {
                val raw = cm.getCookie(origin) ?: continue
                raw.split(";").forEach { part ->
                    val name = part.substringBefore("=").trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(origin, "$name=; Max-Age=0; path=/")
                        cm.setCookie(origin, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=$host; path=/")
                        cm.setCookie(origin, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=.$host; path=/")
                    }
                }
            }
            cm.flush()
            _toastEvents.tryEmit(Lang.t("সাইটের কুকি মোছা হয়েছে"))
        } catch (_: Exception) {
        }
    }

    fun dismissPageQr() {
        _pageQrUrl.value = null
    }

    fun dismissPageStats() {
        _pageStats.value = null
    }

    fun runBrowserTool(tool: BrowserToolId, activity: Activity?) {
        val tab = activeHolder()
        val url = tab?.url.orEmpty()
        val wv = tab?.webView
        when (tool) {
            BrowserToolId.READER_MODE -> openReaderMode()
            BrowserToolId.PLAY_VIDEO -> playInPlayer()
            BrowserToolId.PRINT_PAGE -> printPage(activity)
            BrowserToolId.PAGE_QR -> {
                if (!isRealPage(url)) {
                    _toastEvents.tryEmit(Lang.t("এই পেজের লিংক নেই"))
                    return
                }
                _pageQrUrl.value = url
            }
            BrowserToolId.COPY_CLEAN_URL -> {
                if (!isRealPage(url)) {
                    _toastEvents.tryEmit(Lang.t("এই পেজের লিংক নেই"))
                    return
                }
                val clean = stripTrackingParams(url)
                val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("url", clean))
                _toastEvents.tryEmit(Lang.t("ক্লিন লিংক কপি হয়েছে"))
            }
            BrowserToolId.FORCE_COPY -> {
                if (wv == null || !isRealPage(url)) {
                    _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
                    return
                }
                val js = """
                    (function(){
                      try {
                        var st = document.getElementById('hyper-unlock-copy') || document.createElement('style');
                        st.id = 'hyper-unlock-copy';
                        st.textContent = '*{user-select:text !important;-webkit-user-select:text !important;-webkit-touch-callout:default !important;}';
                        (document.head || document.documentElement).appendChild(st);
                        ['copy','cut','selectstart','contextmenu','mousedown'].forEach(function(ev){
                          document['on'+ev] = null;
                          if (document.body) document.body['on'+ev] = null;
                          window.addEventListener(ev, function(e){ e.stopPropagation(); }, true);
                        });
                      } catch(e){}
                    })();
                """.trimIndent()
                wv.evaluateJavascript(js, null)
                _toastEvents.tryEmit(Lang.t("টেক্সট সিলেকশন চালু হয়েছে"))
            }
            BrowserToolId.PAGE_STATS -> inspectCurrentPage(wv, tab)
            BrowserToolId.SCROLL_TOP -> {
                showBars()
                wv?.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'});", null)
            }
            BrowserToolId.SCROLL_BOTTOM -> {
                wv?.evaluateJavascript(
                    "window.scrollTo({top:Math.max(document.body.scrollHeight||0,document.documentElement.scrollHeight||0),behavior:'smooth'});",
                    null
                )
            }
            BrowserToolId.REOPEN_TAB -> reopenLastClosedTab()
            BrowserToolId.AUTOFILL_LOGIN -> triggerManualAutofill(wv, url)
            BrowserToolId.CLEAR_SITE_COOKIES -> {
                if (!isRealPage(url)) {
                    _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
                    return
                }
                clearSiteCookies(url)
            }
            BrowserToolId.AUTO_SCROLL -> toggleAutoScroll()
            BrowserToolId.EYE_CARE_FILTER -> toggleEyeCareFilter()
            BrowserToolId.PAGE_SCREENSHOT -> capturePageScreenshot()
            BrowserToolId.EXTRACT_LINKS -> extractPageLinks(wv, url)
        }
    }

    // ---- Standout Browser Tools (Auto-Scroll, Eye-Care, Screenshot, Links) ----

    fun toggleAutoScroll() {
        if (_autoScroll.value.isActive) {
            stopAutoScroll()
            return
        }
        val tab = activeHolder()
        if (tab?.webView == null || !isRealPage(tab.url)) {
            _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
            return
        }
        _autoScroll.value = AutoScrollState(isActive = true, isPaused = false, speedMultiplier = _autoScroll.value.speedMultiplier)
        startAutoScrollLoop()
    }

    fun toggleAutoScrollPause() {
        if (!_autoScroll.value.isActive) return
        _autoScroll.update { it.copy(isPaused = !it.isPaused) }
    }

    fun setAutoScrollSpeed(speed: Float) {
        _autoScroll.update { it.copy(speedMultiplier = speed) }
    }

    fun stopAutoScroll() {
        autoScrollJob?.cancel()
        autoScrollJob = null
        if (_autoScroll.value.isActive) {
            _autoScroll.value = _autoScroll.value.copy(isActive = false, isPaused = false)
        }
    }

    private fun startAutoScrollLoop() {
        autoScrollJob?.cancel()
        autoScrollJob = viewModelScope.launch(Dispatchers.Main) {
            var frac = 0f
            var atBottomTicks = 0
            while (_autoScroll.value.isActive) {
                delay(16L)
                val state = _autoScroll.value
                if (state.isPaused || _overlay.value != BrowserOverlay.NONE) continue
                val wv = activeWebView() ?: continue
                if (!wv.canScrollVertically(1)) {
                    atBottomTicks++
                    if (atBottomTicks >= 30) {
                        atBottomTicks = 0
                        _autoScroll.update { it.copy(isPaused = true) }
                    }
                    continue
                }
                atBottomTicks = 0
                frac += state.speedMultiplier * 1.85f
                val step = frac.toInt()
                if (step >= 1) {
                    frac -= step
                    wv.scrollBy(0, step)
                }
            }
        }
    }

    fun toggleEyeCareFilter() {
        val next = !_eyeCareEnabled.value
        _eyeCareEnabled.value = next
        prefs.edit().putBoolean("eye_care", next).apply()
        _toastEvents.tryEmit(
            if (next) Lang.t("আই-কেয়ার ফিল্টার চালু হয়েছে")
            else Lang.t("আই-কেয়ার ফিল্টার বন্ধ হয়েছে")
        )
    }

    fun dismissExtractedLinks() {
        _extractedLinks.value = null
    }

    private fun extractPageLinks(wv: WebView?, url: String) {
        if (wv == null || !isRealPage(url)) {
            _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
            return
        }
        val js = """
            (function(){
              try {
                var anchors = document.querySelectorAll('a[href]');
                var seen = {};
                var out = [];
                for (var i = 0; i < anchors.length; i++) {
                  var a = anchors[i];
                  var href = (a.href || '').trim();
                  if (!href || (href.indexOf('http://') !== 0 && href.indexOf('https://') !== 0)) continue;
                  if (seen[href]) continue;
                  seen[href] = 1;
                  var label = (a.innerText || a.getAttribute('aria-label') || a.title || '').replace(/\s+/g, ' ').trim();
                  if (!label) label = href;
                  out.push({t: label.slice(0, 120), u: href});
                  if (out.length >= 250) break;
                }
                return JSON.stringify(out);
              } catch(e) { return '[]'; }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            try {
                val decoded = JSONTokener(raw).nextValue() as? String ?: "[]"
                val arr = JSONArray(decoded)
                val list = ArrayList<ExtractedLinkItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val linkUrl = o.optString("u", "")
                    if (linkUrl.isEmpty()) continue
                    list.add(
                        ExtractedLinkItem(
                            title = o.optString("t", "").ifBlank { prettyUrl(linkUrl) },
                            url = linkUrl
                        )
                    )
                }
                if (list.isEmpty()) {
                    _toastEvents.tryEmit(Lang.t("কোনো লিংক পাওয়া যায়নি"))
                } else {
                    _extractedLinks.value = list
                }
            } catch (_: Exception) {
                _toastEvents.tryEmit(Lang.t("কোনো লিংক পাওয়া যায়নি"))
            }
        }
    }

    fun dismissPageScreenshot() {
        _pageScreenshot.value = null
    }

    fun capturePageScreenshot() {
        val h = activeHolder()
        val w = h?.webView
        if (h == null || w == null || !w.isAttachedToWindow || w.width <= 0 || w.height <= 0) {
            _toastEvents.tryEmit(Lang.t("স্ক্রিনশট তোলা যায়নি"))
            return
        }
        val title = h.title.ifBlank { prettyUrl(h.url) }
        viewModelScope.launch(Dispatchers.Main) {
            // Allow bottom sheet / menu overlay dismissal animation to finish cleanly
            delay(220L)
            val wv = activeHolder()?.webView ?: run {
                _toastEvents.tryEmit(Lang.t("স্ক্রিনশট তোলা যায়নি"))
                return@launch
            }
            if (!wv.isAttachedToWindow || wv.width <= 0 || wv.height <= 0) {
                _toastEvents.tryEmit(Lang.t("স্ক্রিনশট তোলা যায়নি"))
                return@launch
            }
            val scale = if (wv.width > 1080) 1080f / wv.width.toFloat() else 1f
            val bw = (wv.width * scale).toInt().coerceAtLeast(1)
            val bh = (wv.height * scale).toInt().coerceAtLeast(1)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val window = findActivity(wv.context)?.window
                val loc = IntArray(2)
                wv.getLocationInWindow(loc)
                val rect = Rect(loc[0], loc[1], loc[0] + wv.width, loc[1] + wv.height)
                val decor = window?.decorView
                if (decor != null && decor.width > 0 && decor.height > 0) {
                    rect.intersect(0, 0, decor.width, decor.height)
                }
                if (window != null && rect.width() > 0 && rect.height() > 0) {
                    try {
                        val bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                        val mainHandler = Handler(Looper.getMainLooper())
                        PixelCopy.request(
                            window,
                            rect,
                            bm,
                            { result ->
                                if (result == PixelCopy.SUCCESS) {
                                    _pageScreenshot.value = title to bm
                                } else {
                                    bm.recycle()
                                    val fallback = captureFallbackBitmap(wv, bw, bh, scale)
                                    if (fallback != null) {
                                        _pageScreenshot.value = title to fallback
                                    } else {
                                        _toastEvents.tryEmit(Lang.t("স্ক্রিনশট তোলা যায়নি"))
                                    }
                                }
                            },
                            mainHandler
                        )
                        return@launch
                    } catch (_: Throwable) {
                    }
                }
            }
            val fallback = captureFallbackBitmap(wv, bw, bh, scale)
            if (fallback != null) {
                _pageScreenshot.value = title to fallback
            } else {
                _toastEvents.tryEmit(Lang.t("স্ক্রিনশট তোলা যায়নি"))
            }
        }
    }

    private fun captureFallbackBitmap(wv: WebView, bw: Int, bh: Int, scale: Float): Bitmap? {
        return try {
            val bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            c.scale(scale, scale)
            wv.draw(c)
            bm
        } catch (_: Throwable) {
            null
        }
    }

    fun saveScreenshotToGallery(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = "Hyper_${System.currentTimeMillis()}.png"
            val saved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hyper")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = appCtx.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@launch _toastEvents.tryEmit(Lang.t("স্ক্রিনশট সেভ করা যায়নি")).let {}
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                } else {
                    @Suppress("DEPRECATION")
                    val hasLegacyPerm = ContextCompat.checkSelfPermission(
                        appCtx,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                    @Suppress("DEPRECATION")
                    val base = if (hasLegacyPerm) {
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    } else {
                        appCtx.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: appCtx.filesDir
                    }
                    val dir = File(base, "Hyper").apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                    if (hasLegacyPerm) {
                        @Suppress("DEPRECATION")
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DATA, file.absolutePath)
                            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        }
                        appCtx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    }
                    true
                }
            } catch (_: Exception) {
                false
            }
            _toastEvents.tryEmit(
                if (saved) Lang.t("স্ক্রিনশট গ্যালারিতে সেভ হয়েছে") else Lang.t("স্ক্রিনশট সেভ করা যায়নি")
            )
        }
    }

    fun shareScreenshot(context: Context, bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fileName = "hyper-shot-${System.currentTimeMillis()}.png"
                val file = File(appCtx.cacheDir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                withContext(Dispatchers.Main) {
                    ApkProvider.shared = file
                    val uri = Uri.parse("content://${ApkProvider.AUTHORITY}/$fileName")
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(i, Lang.t("শেয়ার করুন")))
                }
            } catch (_: Exception) {
                _toastEvents.tryEmit(Lang.t("শেয়ার করা যায়নি"))
            }
        }
    }

    private fun stripTrackingParams(rawUrl: String): String {
        return try {
            val uri = Uri.parse(rawUrl)
            val names = uri.queryParameterNames
            if (names.isEmpty()) return rawUrl
            val trackers = setOf(
                "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid",
                "yclid", "mc_cid", "mc_eid", "igshid", "si", "ref_src", "spm"
            )
            val kept = names.filter { name ->
                val low = name.lowercase(Locale.US)
                !low.startsWith("utm_") && low !in trackers
            }
            if (kept.size == names.size) return rawUrl
            val builder = uri.buildUpon().clearQuery()
            for (k in kept) {
                for (v in uri.getQueryParameters(k)) {
                    builder.appendQueryParameter(k, v)
                }
            }
            builder.build().toString()
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun inspectCurrentPage(wv: WebView?, tab: TabHolder?) {
        val url = tab?.url.orEmpty()
        if (wv == null || !isRealPage(url)) {
            _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
            return
        }
        val js = """
            (function(){
              try {
                var txt = (document.body && document.body.innerText) ? document.body.innerText.trim() : '';
                var words = txt ? txt.split(/\s+/).filter(Boolean).length : 0;
                return JSON.stringify({
                  title: document.title || '',
                  words: words,
                  links: document.querySelectorAll('a[href]').length,
                  images: document.querySelectorAll('img').length,
                  scripts: document.querySelectorAll('script').length
                });
              } catch(e) { return ''; }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            try {
                val decoded = JSONTokener(raw).nextValue() as? String ?: ""
                if (decoded.isBlank()) return@evaluateJavascript
                val obj = JSONObject(decoded)
                val words = obj.optInt("words", 0)
                val mins = ((words + 199) / 200).coerceAtLeast(if (words > 0) 1 else 0)
                _pageStats.value = PageStatsData(
                    title = obj.optString("title", tab?.title.orEmpty()).ifBlank { url },
                    url = url,
                    words = words,
                    readMinutes = mins,
                    links = obj.optInt("links", 0),
                    images = obj.optInt("images", 0),
                    scripts = obj.optInt("scripts", 0),
                    isHttps = url.startsWith("https://", ignoreCase = true)
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun triggerManualAutofill(wv: WebView?, url: String) {
        val host = Creds.hostOf(url)
        if (wv == null || !isRealPage(url) || host == null) {
            _toastEvents.tryEmit(Lang.t("এই পেজে লগইন ফর্ম পাওয়া যায়নি"))
            return
        }
        val entry = Creds.find(appCtx, host)
        if (entry == null) {
            _toastEvents.tryEmit(Lang.t("এই সাইটের সেভ করা পাসওয়ার্ড নেই"))
            return
        }
        wv.evaluateJavascript(Autofill.fillScript(entry.user, entry.pass)) { res ->
            when {
                res?.contains("ok") == true -> _toastEvents.tryEmit(Lang.t("পাসওয়ার্ড বসানো হয়েছে"))
                res?.contains("user") == true -> _toastEvents.tryEmit(Lang.t("ইউজারনেম বসানো হয়েছে"))
                else -> _toastEvents.tryEmit(Lang.t("এই পেজে লগইন ফর্ম পাওয়া যায়নি"))
            }
        }
    }

    fun openReaderMode() {
        val wv = activeWebView()
        val u = activeHolder()?.url
        if (wv == null || !isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("এই পেজ রিডার মোডে খোলা যায়নি"))
            return
        }
        val js = """
            (function(){
              var root = document.querySelector('article') || document.querySelector('[role="main"]') || document.querySelector('main');
              if (!root) {
                var best = null, bestLen = 0;
                var blocks = document.querySelectorAll('div, section');
                for (var i = 0; i < blocks.length; i++) {
                  var pCount = blocks[i].querySelectorAll('p').length;
                  if (pCount < 2) continue;
                  var len = (blocks[i].innerText || '').length;
                  if (len > bestLen) { bestLen = len; best = blocks[i]; }
                }
                root = best || document.body;
              }
              var titleEl = document.querySelector('h1') || document.querySelector('meta[property="og:title"]');
              var title = titleEl ? (titleEl.content || titleEl.innerText || '') : (document.title || '');
              var authorEl = document.querySelector('meta[name="author"]') || document.querySelector('[rel="author"]') || document.querySelector('.author');
              var byline = authorEl ? (authorEl.content || authorEl.innerText || '') : '';
              var siteEl = document.querySelector('meta[property="og:site_name"]');
              var siteName = siteEl ? (siteEl.content || '') : (location.hostname || '');
              var nodes = root ? root.querySelectorAll('h2, h3, p, blockquote, li') : [];
              var paras = [];
              var seen = {};
              for (var j = 0; j < nodes.length; j++) {
                var n = nodes[j];
                if (n.closest && n.closest('nav, header, footer, aside')) continue;
                var txt = (n.innerText || '').replace(/\s+/g, ' ').trim();
                var tag = n.tagName ? n.tagName.toLowerCase() : 'p';
                var minLen = (tag === 'h2' || tag === 'h3') ? 8 : 35;
                if (txt.length >= minLen && !seen[txt]) {
                  seen[txt] = 1;
                  paras.push((tag === 'h2' || tag === 'h3') ? ('## ' + txt) : txt);
                }
                if (paras.length >= 160) break;
              }
              return JSON.stringify({title: title.trim(), byline: byline.trim(), siteName: siteName.trim(), paragraphs: paras});
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            try {
                if (raw.isNullOrEmpty() || raw == "null") {
                    _toastEvents.tryEmit(Lang.t("এই পেজ রিডার মোডে খোলা যায়নি"))
                    return@evaluateJavascript
                }
                val jsonStr = JSONArray("[$raw]").optString(0, "")
                val obj = JSONObject(jsonStr)
                val arr = obj.optJSONArray("paragraphs") ?: JSONArray()
                val paras = mutableListOf<String>()
                var words = 0
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i, "").trim()
                    if (p.isNotEmpty()) {
                        paras.add(p)
                        words += p.split(Regex("\\s+")).size
                    }
                }
                if (paras.isEmpty()) {
                    _toastEvents.tryEmit(Lang.t("এই পেজ রিডার মোডে খোলা যায়নি"))
                    return@evaluateJavascript
                }
                val title = obj.optString("title", "").ifBlank { activeHolder()?.title.orEmpty().ifBlank { prettyUrl(u) } }
                val byline = obj.optString("byline", "")
                val siteName = obj.optString("siteName", "").ifBlank { prettyUrl(u) }
                val mins = (words / 200).coerceAtLeast(1)
                _readerData.value = ReaderData(
                    url = u.orEmpty(),
                    title = title,
                    byline = byline,
                    siteName = siteName,
                    paragraphs = paras,
                    minutes = mins
                )
                _overlay.value = BrowserOverlay.READER
            } catch (_: Exception) {
                _toastEvents.tryEmit(Lang.t("এই পেজ রিডার মোডে খোলা যায়নি"))
            }
        }
    }

    fun openPageSource() {
        val wv = activeWebView()
        val u = activeHolder()?.url
        if (wv == null || !isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("এই পেজের লিংক নেই"))
            return
        }
        wv.evaluateJavascript("(function(){return document.documentElement?document.documentElement.outerHTML:'';})();") { raw ->
            try {
                val html = if (!raw.isNullOrEmpty() && raw != "null") {
                    JSONArray("[$raw]").optString(0, "")
                } else ""
                val clipped = if (html.length > 100_000) {
                    html.take(100_000) + "\n\n... (truncated at 100 KB)"
                } else {
                    html
                }
                _pageSourceText.value = u.orEmpty() to clipped
            } catch (_: Exception) {
            }
        }
    }

    fun dismissPageSource() {
        _pageSourceText.value = null
    }

    fun savePageOffline(context: Context) {
        val wv = activeWebView()
        val h = activeHolder()
        if (wv == null || h == null || !isRealPage(h.url)) {
            _toastEvents.tryEmit(Lang.t("পেজ অফলাইনে সেভ করা যায়নি"))
            return
        }
        val pageUrl = h.url
        val pageTitle = h.title.ifBlank { prettyUrl(pageUrl) }
        val cleanTitle = pageTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        val fileName = (if (cleanTitle.isEmpty()) "page" else cleanTitle.take(50)) + ".mht"
        val savedDir = File(appCtx.filesDir, "saved_pages").apply { mkdirs() }
        val archiveFile = File(savedDir, "page_${System.currentTimeMillis()}.mht")
        wv.saveWebArchive(archiveFile.absolutePath, false) { savedPath ->
            if (savedPath == null) {
                _toastEvents.tryEmit(Lang.t("পেজ অফলাইনে সেভ করা যায়নি"))
                return@saveWebArchive
            }
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val src = File(savedPath)
                    if (!src.exists() || src.length() == 0L) {
                        _toastEvents.tryEmit(Lang.t("পেজ অফলাইনে সেভ করা যায়নি"))
                        return@launch
                    }
                    val size = src.length()
                    val rec = SavedOfflinePage(
                        id = UUID.randomUUID().toString(),
                        title = pageTitle,
                        url = pageUrl,
                        fileName = fileName,
                        filePath = src.absolutePath,
                        sizeBytes = size,
                        savedAt = System.currentTimeMillis()
                    )
                    val nextList = listOf(rec) + _savedPages.value
                    saveSavedPages(nextList)
                    val uri = Downloader.publishFile(appCtx, src, fileName, "multipart/related")
                    PrefsStore.addDownloadRecord(appCtx, fileName, uri?.toString().orEmpty(), "multipart/related", size)
                    withContext(Dispatchers.Main) {
                        _toastEvents.tryEmit(Lang.t("পেজ অফলাইনে সেভ হয়েছে"))
                        _doneBanner.value = DoneBannerData(fileName, uri?.toString().orEmpty(), "multipart/related")
                    }
                } catch (_: Exception) {
                    _toastEvents.tryEmit(Lang.t("পেজ অফলাইনে সেভ করা যায়নি"))
                }
            }
        }
    }

    // ---- Saved Pages, Fullscreen, User-Agent, Resource Sniffer, Network Log ----

    fun openSavedPagesOverlay() {
        _savedPages.value = loadSavedPages()
        _overlay.value = BrowserOverlay.SAVED_PAGES
    }

    fun openSavedOfflinePage(page: SavedOfflinePage) {
        val f = File(page.filePath)
        if (!f.exists()) {
            _toastEvents.tryEmit(Lang.t("ফাইলটা পাওয়া যায়নি"))
            return
        }
        _overlay.value = BrowserOverlay.NONE
        val wv = activeWebView() ?: return
        wv.loadUrl(Uri.fromFile(f).toString())
    }

    fun deleteSavedOfflinePage(page: SavedOfflinePage) {
        try {
            File(page.filePath).delete()
        } catch (_: Exception) {
        }
        saveSavedPages(_savedPages.value.filterNot { it.id == page.id })
    }

    fun shareSavedOfflinePage(context: Context, page: SavedOfflinePage) {
        val f = File(page.filePath)
        if (!f.exists()) {
            shareCurrentPage(context, page.url)
            return
        }
        try {
            ApkProvider.shared = f
            val uri = Uri.parse("content://${ApkProvider.AUTHORITY}/${page.fileName}")
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "multipart/related"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(i, Lang.t("শেয়ার করুন")))
        } catch (_: Exception) {
            shareCurrentPage(context, page.url)
        }
    }

    private fun loadSavedPages(): List<SavedOfflinePage> {
        val out = mutableListOf<SavedOfflinePage>()
        try {
            val arr = JSONArray(prefs.getString("saved_pages_list", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val path = o.optString("p", "")
                if (path.isEmpty() || !File(path).exists()) continue
                out.add(
                    SavedOfflinePage(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("t", "Page"),
                        url = o.optString("u", ""),
                        fileName = o.optString("fn", "page.mht"),
                        filePath = path,
                        sizeBytes = o.optLong("s", 0L),
                        savedAt = o.optLong("ts", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun saveSavedPages(list: List<SavedOfflinePage>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("t", p.title)
                put("u", p.url)
                put("fn", p.fileName)
                put("p", p.filePath)
                put("s", p.sizeBytes)
                put("ts", p.savedAt)
            })
        }
        prefs.edit().putString("saved_pages_list", arr.toString()).apply()
        _savedPages.value = list
    }

    fun toggleFullscreenBrowser() {
        _isFullscreenBrowser.value = !_isFullscreenBrowser.value
    }

    fun exitFullscreenBrowser() {
        _isFullscreenBrowser.value = false
    }

    fun setUserAgentDialog(visible: Boolean) {
        _userAgentDialog.value = visible
    }

    fun applyUserAgent(preset: UserAgentPreset, customString: String? = null) {
        _userAgentPreset.value = preset
        _desktopMode.value = preset == UserAgentPreset.DESKTOP
        if (preset == UserAgentPreset.CUSTOM && customString != null) {
            _customUserAgent.value = customString.trim()
            prefs.edit().putString("custom_ua", customString.trim()).apply()
        }
        prefs.edit().putString("ua_preset", preset.id).apply()
        holders.forEach { h -> h.webView?.let { applyWebSettings(it, h.url) } }
        activeWebView()?.reload()
        _userAgentDialog.value = false
    }

    fun openResourceSniffer() {
        val wv = activeWebView()
        if (wv == null) {
            _sniffedResources.value = emptyList()
            _overlay.value = BrowserOverlay.RESOURCE_SNIFFER
            return
        }
        val netItems = synchronized(tabNetworkLogs) {
            tabNetworkLogs[_activeTabId.value]?.toList().orEmpty()
        }
        val js = """
            (function(){
              var out = [];
              var seen = {};
              function push(u, k, l) {
                if (!u || seen[u] || u.indexOf('data:') === 0) return;
                seen[u] = 1;
                out.push({u: u, k: k, l: (l || '').slice(0, 60)});
              }
              var vids = document.querySelectorAll('video, video source');
              for (var i = 0; i < vids.length; i++) push(vids[i].currentSrc || vids[i].src, 'video', 'Video');
              var auds = document.querySelectorAll('audio, audio source');
              for (var i = 0; i < auds.length; i++) push(auds[i].currentSrc || auds[i].src, 'audio', 'Audio');
              var imgs = document.querySelectorAll('img');
              for (var i = 0; i < imgs.length && out.length < 100; i++) push(imgs[i].currentSrc || imgs[i].src, 'image', imgs[i].alt || 'Image');
              var scs = document.querySelectorAll('script[src]');
              for (var i = 0; i < scs.length && out.length < 130; i++) push(scs[i].src, 'script', 'Script');
              var links = document.querySelectorAll('a[href]');
              for (var i = 0; i < links.length && out.length < 160; i++) {
                var h = links[i].href || '';
                if (/\.(pdf|zip|apk|mp4|mp3|webm|m4a|m3u8)(\?|$)/i.test(h)) {
                  push(h, 'doc', links[i].innerText || 'File');
                }
              }
              return JSON.stringify(out);
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            val merged = LinkedHashMap<String, SniffedResource>()
            for (u in sniffedList(wv)) {
                merged[u] = SniffedResource(u, classifyResourceKind(u), prettyUrl(u))
            }
            for (n in netItems) {
                if (!n.blocked && n.url !in merged) {
                    val kind = classifyResourceKind(n.url)
                    if (kind != "other") {
                        merged[n.url] = SniffedResource(n.url, kind, n.host.ifEmpty { prettyUrl(n.url) })
                    }
                }
            }
            try {
                if (!raw.isNullOrEmpty() && raw != "null") {
                    val jsonStr = JSONArray("[$raw]").optString(0, "[]")
                    val arr = JSONArray(jsonStr)
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val u = o.optString("u", "")
                        if (u.isNotEmpty() && u !in merged) {
                            merged[u] = SniffedResource(
                                url = u,
                                kind = o.optString("k", "other"),
                                label = o.optString("l", "").ifBlank { prettyUrl(u) }
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
            _sniffedResources.value = merged.values.toList()
            _overlay.value = BrowserOverlay.RESOURCE_SNIFFER
        }
    }

    private fun classifyResourceKind(url: String): String {
        val p = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        return when {
            p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".mkv") || p.endsWith(".m4v") || p.endsWith(".m3u8") || p.endsWith(".mpd") -> "video"
            p.endsWith(".mp3") || p.endsWith(".m4a") || p.endsWith(".aac") || p.endsWith(".ogg") || p.endsWith(".wav") -> "audio"
            p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") || p.endsWith(".webp") || p.endsWith(".gif") || p.endsWith(".svg") -> "image"
            p.endsWith(".js") -> "script"
            p.endsWith(".pdf") || p.endsWith(".zip") || p.endsWith(".apk") -> "doc"
            else -> "other"
        }
    }

    private fun recordNetworkLog(tabId: String, entry: NetworkLogEntry) {
        val list = tabNetworkLogs.getOrPut(tabId) { Collections.synchronizedList(mutableListOf()) }
        synchronized(list) {
            list.add(0, entry)
            while (list.size > 150) {
                list.removeAt(list.lastIndex)
            }
        }
        if (_overlay.value == BrowserOverlay.NETWORK_LOG && tabId == _activeTabId.value) {
            viewModelScope.launch(Dispatchers.Main) { refreshNetworkLogs() }
        }
    }

    fun refreshNetworkLogs() {
        val list = tabNetworkLogs[_activeTabId.value]
        _networkLogs.value = if (list == null) emptyList() else synchronized(list) { list.toList() }
    }

    fun clearNetworkLogs() {
        tabNetworkLogs.remove(_activeTabId.value)
        _networkLogs.value = emptyList()
    }

    // ---- Page 3 Features: QR, Add to Home Screen, Read Aloud, AI, Orientation, Mark as Ad, Text Size, Clear Data, Customize Menu ----

    fun setQrScannerDialog(visible: Boolean) {
        _qrScannerDialog.value = visible
    }

    fun handleQrResult(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        _qrScannerDialog.value = false
        go(text)
    }

    fun setAddToHomeDialog(visible: Boolean) {
        _addToHomeDialog.value = visible
    }

    fun pinToAndroidHomeScreen() {
        _addToHomeDialog.value = false
        val h = activeHolder()
        val u = h?.url
        if (u == null || !isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("এই পেজটা হোমে যোগ করা যায় না"))
            return
        }
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(appCtx)) {
            addCurrentToHome()
            return
        }
        val label = h.title.ifBlank { prettyUrl(u) }.take(28)
        val launchIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(u)
        }
        val shortcut = ShortcutInfoCompat.Builder(appCtx, "web_${u.hashCode()}")
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(appCtx, R.mipmap.ic_launcher))
            .setIntent(launchIntent)
            .build()
        val ok = ShortcutManagerCompat.requestPinShortcut(appCtx, shortcut, null)
        _toastEvents.tryEmit(
            if (ok) Lang.t("হোমে যোগ হয়েছে") else Lang.t("এই পেজটা হোমে যোগ করা যায় না")
        )
    }

    fun startReadAloud() {
        val wv = activeWebView()
        val h = activeHolder()
        if (wv == null || h == null || !isRealPage(h.url)) {
            _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
            return
        }
        val js = """
            (function(){
              var root = document.querySelector('article') || document.querySelector('main') || document.body;
              if (!root) return '';
              var clone = root.cloneNode(true);
              var skip = clone.querySelectorAll('script,style,nav,footer,aside');
              for (var i = 0; i < skip.length; i++) skip[i].remove();
              return (document.title ? document.title + '. ' : '') + (clone.innerText || '');
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            val text = try {
                if (raw.isNullOrEmpty() || raw == "null") "" else JSONArray("[$raw]").optString(0, "")
            } catch (_: Exception) {
                ""
            }.replace(Regex("\\s+"), " ").trim()
            if (text.length < 10) {
                _toastEvents.tryEmit(Lang.t("এই পেজে পড়ার মতো লেখা নেই"))
                return@evaluateJavascript
            }
            val chunks = splitTtsChunks(text)
            ttsChunks = chunks
            ttsIndex = 0
            _readAloud.value = ReadAloudState(
                isActive = true,
                isPaused = false,
                title = h.title.ifBlank { prettyUrl(h.url) },
                currentChunk = 1,
                totalChunks = chunks.size,
                speed = _readAloud.value.speed
            )
            ensureTtsAndSpeak()
        }
    }

    private fun splitTtsChunks(text: String): List<String> {
        val out = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty() && out.size < 80) {
            if (remaining.length <= 320) {
                out.add(remaining)
                break
            }
            var cut = remaining.lastIndexOf('.', 320)
            if (cut < 120) cut = remaining.lastIndexOf(' ', 320)
            if (cut < 80) cut = 320
            out.add(remaining.substring(0, cut + 1).trim())
            remaining = remaining.substring(cut + 1).trim()
        }
        return out
    }

    private fun ensureTtsAndSpeak() {
        val current = tts
        if (current == null) {
            pendingTtsSpeak = true
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            viewModelScope.launch(Dispatchers.Main) {
                                if (!_readAloud.value.isActive || _readAloud.value.isPaused) return@launch
                                if (ttsIndex + 1 < ttsChunks.size) {
                                    ttsIndex++
                                    speakCurrentChunk()
                                } else {
                                    stopReadAloud()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            viewModelScope.launch(Dispatchers.Main) { stopReadAloud() }
                        }
                    })
                    if (pendingTtsSpeak) {
                        pendingTtsSpeak = false
                        speakCurrentChunk()
                    }
                } else {
                    viewModelScope.launch(Dispatchers.Main) {
                        _toastEvents.tryEmit(Lang.t("স্পিচ ইঞ্জিন চালু করা যায়নি"))
                        stopReadAloud()
                    }
                }
            }
        } else if (ttsReady) {
            speakCurrentChunk()
        } else {
            pendingTtsSpeak = true
        }
    }

    private fun speakCurrentChunk() {
        val engine = tts ?: return
        val chunk = ttsChunks.getOrNull(ttsIndex) ?: return
        engine.setSpeechRate(_readAloud.value.speed)
        _readAloud.update {
            it.copy(isActive = true, isPaused = false, currentChunk = ttsIndex + 1, totalChunks = ttsChunks.size)
        }
        engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, "hyper_tts_$ttsIndex")
    }

    fun toggleReadAloudPause() {
        val st = _readAloud.value
        if (!st.isActive) return
        if (st.isPaused) {
            _readAloud.update { it.copy(isPaused = false) }
            speakCurrentChunk()
        } else {
            tts?.stop()
            _readAloud.update { it.copy(isPaused = true) }
        }
    }

    fun setReadAloudSpeed(speed: Float) {
        _readAloud.update { it.copy(speed = speed) }
        if (_readAloud.value.isActive && !_readAloud.value.isPaused) {
            speakCurrentChunk()
        }
    }

    fun stopReadAloud() {
        pendingTtsSpeak = false
        tts?.stop()
        ttsChunks = emptyList()
        ttsIndex = 0
        _readAloud.update { ReadAloudState(speed = it.speed) }
    }

    private fun loadAiConfig(): AiConfigState {
        val provider = CustomApiProvider.fromId(prefs.getString("ai_custom_provider", CustomApiProvider.OPENAI.id))
        val apiKey = prefs.getString("ai_custom_key", "").orEmpty()
            .ifBlank { prefs.getString("ai_key_${provider.id}", "").orEmpty() }
        val modelId = prefs.getString("ai_custom_model", "").orEmpty()
            .ifBlank { prefs.getString("ai_model_${provider.id}", "").orEmpty() }
            .ifBlank { provider.defaultModel }
        val baseUrl = prefs.getString("ai_custom_base_url", "").orEmpty()
            .ifBlank { prefs.getString("ai_url_${provider.id}", "").orEmpty() }
            .ifBlank { provider.defaultBaseUrl }
        val thinking = AiThinkingLevel.fromId(prefs.getString("ai_thinking_level", AiThinkingLevel.MEDIUM.id))
        return AiConfigState(
            customProvider = provider,
            customApiKey = apiKey,
            customModelId = modelId,
            customBaseUrl = baseUrl,
            thinkingLevel = thinking
        )
    }

    fun savedProviderCredentials(provider: CustomApiProvider): Triple<String, String, String> {
        val current = _aiConfig.value
        val key = prefs.getString("ai_key_${provider.id}", null)
            ?: if (current.customProvider == provider) current.customApiKey else ""
        val model = prefs.getString("ai_model_${provider.id}", null)
            ?.ifBlank { null }
            ?: if (current.customProvider == provider) current.customModelId else provider.defaultModel
        val baseUrl = prefs.getString("ai_url_${provider.id}", null)
            ?.ifBlank { null }
            ?: if (current.customProvider == provider) current.customBaseUrl else provider.defaultBaseUrl
        return Triple(key, model, baseUrl)
    }

    fun selectAiModel(modelId: String) {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        val provider = _aiConfig.value.customProvider
        _aiConfig.update { it.copy(customModelId = cleanModel) }
        prefs.edit()
            .putString("ai_custom_model", cleanModel)
            .putString("ai_model_${provider.id}", cleanModel)
            .apply()
    }

    fun setAiThinkingLevel(level: AiThinkingLevel) {
        _aiConfig.update { it.copy(thinkingLevel = level) }
        prefs.edit().putString("ai_thinking_level", level.id).apply()
    }

    fun setAiIncludePageContext(include: Boolean) {
        _aiIncludePageContext.value = include
    }

    fun saveCustomApiConfig(
        provider: CustomApiProvider,
        apiKey: String,
        modelId: String,
        baseUrl: String
    ) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.trim().ifEmpty { provider.defaultModel }
        val cleanBaseUrl = baseUrl.trim().ifEmpty { provider.defaultBaseUrl }
        val updated = _aiConfig.value.copy(
            customProvider = provider,
            customApiKey = cleanKey,
            customModelId = cleanModel,
            customBaseUrl = cleanBaseUrl
        )
        _aiConfig.value = updated
        prefs.edit()
            .putString("ai_custom_provider", provider.id)
            .putString("ai_custom_key", cleanKey)
            .putString("ai_custom_model", cleanModel)
            .putString("ai_custom_base_url", cleanBaseUrl)
            .putString("ai_key_${provider.id}", cleanKey)
            .putString("ai_model_${provider.id}", cleanModel)
            .putString("ai_url_${provider.id}", cleanBaseUrl)
            .apply()
        _toastEvents.tryEmit(Lang.t("সেভ হয়েছে"))
        refreshAiModels(updated)
    }

    fun openFreeApiProviderPage(provider: CustomApiProvider) {
        val (savedKey, savedModel, savedUrl) = savedProviderCredentials(provider)
        val cleanModel = savedModel.trim().ifEmpty { provider.defaultModel }
        val cleanUrl = savedUrl.trim().ifEmpty { provider.defaultBaseUrl }
        val updated = _aiConfig.value.copy(
            customProvider = provider,
            customApiKey = savedKey,
            customModelId = cleanModel,
            customBaseUrl = cleanUrl
        )
        _aiConfig.value = updated
        prefs.edit()
            .putString("ai_custom_provider", provider.id)
            .putString("ai_custom_key", savedKey)
            .putString("ai_custom_model", cleanModel)
            .putString("ai_custom_base_url", cleanUrl)
            .apply()
        _aiAvailableModels.value = provider.quickModels
        _aiModelsStatus.value = null

        val targetUrl = provider.freeApiKeyUrl
        if (targetUrl.isNotBlank()) {
            _overlay.value = BrowserOverlay.NONE
            if (isHomeUrl(activeHolder()?.url)) {
                go(targetUrl)
            } else {
                openTab(targetUrl, incognito = false)
            }
        }
    }

    fun refreshAiModels(overrideConfig: AiConfigState? = null) {
        val cfg = overrideConfig ?: _aiConfig.value
        viewModelScope.launch {
            _aiModelsLoading.value = true
            _aiModelsStatus.value = null
            val res = aiRepository.fetchAvailableModels(cfg)
            _aiAvailableModels.value = res.models.ifEmpty { cfg.customProvider.quickModels }
            _aiModelsStatus.value = res.errorMessage
            _aiModelsLoading.value = false
        }
    }

    fun addAiAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val prepared = uris.mapNotNull { uri ->
                AiAttachmentHelper.prepareAttachment(appCtx, uri)
            }
            if (prepared.isNotEmpty()) {
                _aiAttachments.update { existing ->
                    (existing + prepared).distinctBy { it.uriString }.take(5)
                }
            } else {
                _toastEvents.tryEmit(Lang.t("ফাইলটি পড়া যায়নি"))
            }
        }
    }

    fun removeAiAttachment(id: String) {
        _aiAttachments.update { list -> list.filterNot { it.id == id } }
    }

    fun openAiAssistant() {
        _overlay.value = BrowserOverlay.AI_ASSISTANT
        val cfg = _aiConfig.value
        if (cfg.customApiKey.isNotBlank() ||
            !cfg.customProvider.requiresApiKey ||
            cfg.customProvider == CustomApiProvider.OPENROUTER ||
            cfg.customProvider == CustomApiProvider.KILO_GATEWAY
        ) {
            refreshAiModels(cfg)
        } else {
            _aiAvailableModels.value = cfg.customProvider.quickModels
        }
    }

    fun sendAiPrompt(prompt: String) {
        val rawPrompt = prompt.trim()
        val attachments = _aiAttachments.value
        if ((rawPrompt.isEmpty() && attachments.isEmpty()) || _aiLoading.value) return
        val q = rawPrompt.ifEmpty { Lang.t("এই সংযুক্ত ফাইল বা ছবিটি বিশ্লেষণ করো") }

        val cfg = _aiConfig.value
        if (cfg.customProvider.requiresApiKey && cfg.customApiKey.isBlank()) {
            updateActiveAiChatMessages {
                it + AiMessage(isUser = true, text = q, attachmentNames = attachments.map { a -> a.displayName }) + AiMessage(
                    isUser = false,
                    text = Lang.t("API কী দিয়ে মডেল চালাতে উপরে আপনার Provider ও API Key দিন।"),
                    isError = true
                )
            }
            return
        }

        val priorHistory = _aiMessages.value
        val userMsg = AiMessage(
            isUser = true,
            text = q,
            attachmentNames = attachments.map { it.displayName }
        )
        updateActiveAiChatMessages { it + userMsg }
        _aiAttachments.value = emptyList()
        _aiStreamingText.value = ""
        _aiLoading.value = true

        val wv = activeWebView()
        val h = activeHolder()
        val title = h?.title.orEmpty()
        val url = h?.url.orEmpty()
        val includePage = _aiIncludePageContext.value

        val extractAndRun: (String) -> Unit = { pageText ->
            viewModelScope.launch {
                try {
                    val reply = aiRepository.askPageAssistant(
                        config = cfg,
                        title = title,
                        url = url,
                        pageText = pageText,
                        history = priorHistory,
                        prompt = q,
                        attachments = attachments,
                        includePageContext = includePage,
                        onStreamChunk = { partial ->
                            _aiStreamingText.value = partial
                        }
                    )
                    updateActiveAiChatMessages {
                        it + AiMessage(
                            isUser = false,
                            text = reply.text,
                            modelLabel = reply.modelLabel,
                            thinkingText = reply.thinkingText
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.e("HyperAi", "AI request timed out", e)
                    updateActiveAiChatMessages {
                        it + AiMessage(
                            isUser = false,
                            text = Lang.t("সময় শেষ হয়ে গেছে, আবার চেষ্টা করুন।"),
                            isError = true
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("HyperAi", "AI request failed", e)
                    updateActiveAiChatMessages {
                        it + AiMessage(
                            isUser = false,
                            text = e.localizedMessage ?: Lang.t("এআই উত্তর পাওয়া যায়নি"),
                            isError = true
                        )
                    }
                } finally {
                    _aiStreamingText.value = ""
                    _aiLoading.value = false
                }
            }
        }

        if (includePage && wv != null && isRealPage(url)) {
            wv.evaluateJavascript("(function(){return document.body?(document.body.innerText||'').slice(0,6500):'';})();") { raw ->
                val txt = try {
                    if (raw.isNullOrEmpty() || raw == "null") "" else JSONArray("[$raw]").optString(0, "")
                } catch (_: Exception) {
                    ""
                }
                extractAndRun(txt)
            }
        } else {
            extractAndRun("")
        }
    }

    fun clearAiMessages() {
        updateActiveAiChatMessages { emptyList() }
        _aiStreamingText.value = ""
    }

    fun startNewAiChat() {
        if (_aiLoading.value) return
        val existingEmpty = _aiChatSessions.value.firstOrNull { it.messages.isEmpty() }
        if (existingEmpty != null) {
            _activeAiChatId.value = existingEmpty.id
            _aiMessages.value = emptyList()
            _aiAttachments.value = emptyList()
            _aiStreamingText.value = ""
            prefs.edit().putString("ai_active_chat_id", existingEmpty.id).apply()
            return
        }
        val fresh = AiChatSession()
        _aiChatSessions.update { current ->
            listOf(fresh) + current.filter { it.messages.isNotEmpty() }.take(39)
        }
        _activeAiChatId.value = fresh.id
        _aiMessages.value = emptyList()
        _aiAttachments.value = emptyList()
        _aiStreamingText.value = ""
        persistAiChatSessions()
    }

    fun selectAiChat(sessionId: String) {
        if (_aiLoading.value) return
        val target = _aiChatSessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeAiChatId.value = target.id
        _aiMessages.value = target.messages
        _aiAttachments.value = emptyList()
        _aiStreamingText.value = ""
        prefs.edit().putString("ai_active_chat_id", target.id).apply()
    }

    fun deleteAiChat(sessionId: String) {
        if (_aiLoading.value && _activeAiChatId.value == sessionId) return
        val remaining = _aiChatSessions.value.filterNot { it.id == sessionId }
        val updatedList = remaining.ifEmpty { listOf(AiChatSession()) }
        _aiChatSessions.value = updatedList
        if (_activeAiChatId.value == sessionId || updatedList.none { it.id == _activeAiChatId.value }) {
            val next = updatedList.first()
            _activeAiChatId.value = next.id
            _aiMessages.value = next.messages
            _aiAttachments.value = emptyList()
            _aiStreamingText.value = ""
        }
        persistAiChatSessions()
    }

    private fun updateActiveAiChatMessages(transform: (List<AiMessage>) -> List<AiMessage>) {
        val currentId = _activeAiChatId.value.ifBlank { UUID.randomUUID().toString() }
        val nextMsgs = transform(_aiMessages.value)
        _aiMessages.value = nextMsgs
        val now = System.currentTimeMillis()
        _aiChatSessions.update { list ->
            val existing = list.firstOrNull { it.id == currentId }
            val derivedTitle = existing?.title?.takeIf { it.isNotBlank() && nextMsgs.isNotEmpty() }
                ?: nextMsgs.firstOrNull { it.isUser }?.text
                    ?.replace('\n', ' ')
                    ?.trim()
                    ?.take(46)
                    .orEmpty()
            val updatedSession = AiChatSession(
                id = currentId,
                title = derivedTitle,
                updatedAt = now,
                messages = nextMsgs
            )
            val others = list.filterNot { it.id == currentId }
            (listOf(updatedSession) + others)
                .sortedByDescending { it.updatedAt }
                .take(40)
        }
        _activeAiChatId.value = currentId
        persistAiChatSessions()
    }

    private fun loadAiChatSessions() {
        val raw = prefs.getString("ai_chat_sessions_v1", null)
        val loaded = mutableListOf<AiChatSession>()
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val title = obj.optString("title", "")
                    val updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    val msgArr = obj.optJSONArray("messages") ?: JSONArray()
                    val msgs = mutableListOf<AiMessage>()
                    for (j in 0 until msgArr.length()) {
                        val m = msgArr.optJSONObject(j) ?: continue
                        val attArr = m.optJSONArray("attachments")
                        val atts = mutableListOf<String>()
                        if (attArr != null) {
                            for (k in 0 until attArr.length()) {
                                val s = attArr.optString(k)
                                if (s.isNotBlank()) atts.add(s)
                            }
                        }
                        msgs.add(
                            AiMessage(
                                id = m.optString("id").ifBlank { UUID.randomUUID().toString() },
                                isUser = m.optBoolean("isUser", false),
                                text = m.optString("text", ""),
                                modelLabel = m.optString("modelLabel", ""),
                                thinkingText = m.optString("thinkingText", ""),
                                attachmentNames = atts,
                                isError = m.optBoolean("isError", false)
                            )
                        )
                    }
                    loaded.add(AiChatSession(id = id, title = title, updatedAt = updatedAt, messages = msgs))
                }
            } catch (_: Exception) {
                loaded.clear()
            }
        }
        val finalSessions = if (loaded.isEmpty()) listOf(AiChatSession()) else loaded
        val savedActiveId = prefs.getString("ai_active_chat_id", null)
        val activeSession = finalSessions.firstOrNull { it.id == savedActiveId } ?: finalSessions.first()
        _aiChatSessions.value = finalSessions
        _activeAiChatId.value = activeSession.id
        _aiMessages.value = activeSession.messages
    }

    private fun persistAiChatSessions() {
        try {
            val arr = JSONArray()
            _aiChatSessions.value.take(40).forEach { session ->
                if (session.messages.isEmpty() && session.id != _activeAiChatId.value) return@forEach
                val msgArr = JSONArray()
                session.messages.takeLast(80).forEach { msg ->
                    val attArr = JSONArray()
                    msg.attachmentNames.forEach { attArr.put(it) }
                    msgArr.put(
                        JSONObject()
                            .put("id", msg.id)
                            .put("isUser", msg.isUser)
                            .put("text", msg.text)
                            .put("modelLabel", msg.modelLabel)
                            .put("thinkingText", msg.thinkingText)
                            .put("attachments", attArr)
                            .put("isError", msg.isError)
                    )
                }
                arr.put(
                    JSONObject()
                        .put("id", session.id)
                        .put("title", session.title)
                        .put("updatedAt", session.updatedAt)
                        .put("messages", msgArr)
                )
            }
            prefs.edit()
                .putString("ai_chat_sessions_v1", arr.toString())
                .putString("ai_active_chat_id", _activeAiChatId.value)
                .apply()
        } catch (_: Exception) {
        }
    }

    fun setOrientationDialog(visible: Boolean) {
        _orientationDialog.value = visible
    }

    fun setOrientationMode(mode: OrientationMode) {
        _orientationMode.value = mode
        prefs.edit().putString("orientation", mode.id).apply()
        _orientationDialog.value = false
    }

    fun startMarkAsAd() {
        val wv = activeWebView()
        val u = activeHolder()?.url
        if (wv == null || !isRealPage(u)) {
            _toastEvents.tryEmit(Lang.t("আগে কোনো পেজ খুলুন"))
            return
        }
        _markAdActive.value = true
        _pendingAdRule.value = null
        val js = """
            (function(){
              if (window.__bbAdClick) document.removeEventListener('click', window.__bbAdClick, true);
              window.__bbAdClick = function(e) {
                e.preventDefault();
                e.stopPropagation();
                if (e.stopImmediatePropagation) e.stopImmediatePropagation();
                var el = e.target;
                if (!el || el === document.body || el === document.documentElement) return;
                var prevOutline = el.style.outline;
                el.style.outline = '2px dashed #e11d48';
                setTimeout(function(){ if (el) el.style.outline = prevOutline; }, 1200);
                var sel = '';
                if (el.id && /^[A-Za-z_][\w-]*$/.test(el.id)) {
                  sel = '#' + el.id;
                } else {
                  var tag = (el.tagName || 'div').toLowerCase();
                  var cls = '';
                  if (el.className && typeof el.className === 'string') {
                    var parts = el.className.trim().split(/\s+/).filter(function(c){ return /^[A-Za-z_][\w-]*$/.test(c); }).slice(0, 2);
                    if (parts.length) cls = '.' + parts.join('.');
                  }
                  sel = tag + cls;
                  if (sel === tag && el.parentElement) {
                    var pt = (el.parentElement.tagName || 'div').toLowerCase();
                    sel = pt + ' > ' + tag;
                  }
                }
                if (window.BBAdMark) window.BBAdMark.onPicked(sel);
              };
              document.addEventListener('click', window.__bbAdClick, true);
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun stopMarkAsAd() {
        _markAdActive.value = false
        _pendingAdRule.value = null
        activeWebView()?.evaluateJavascript(
            "if(window.__bbAdClick){document.removeEventListener('click',window.__bbAdClick,true);window.__bbAdClick=null;}",
            null
        )
    }

    fun confirmPendingAdRule() {
        val rule = _pendingAdRule.value ?: return
        AdBlock.addMyFilterRule(appCtx, rule.host, rule.selector)
        activeWebView()?.let { wv ->
            val escaped = JSONObject.quote(rule.selector)
            wv.evaluateJavascript(
                "(function(){var s=document.createElement('style');s.textContent=$escaped+'{display:none!important;visibility:hidden!important}';document.head.appendChild(s);})();",
                null
            )
        }
        stopMarkAsAd()
        _toastEvents.tryEmit(Lang.t("বিজ্ঞাপন নিয়ম সেভ হয়েছে"))
    }

    private fun shouldBlockTapRedirect(tab: TabHolder, url: String, targetHost: String?, hasGesture: Boolean = true): Boolean {
        if (!prefs.getBoolean("adblock", true) || !AdBlock.isRedirectGuardEnabled(prefs)) return false
        if (isHomeUrl(tab.url) || !isRealPage(tab.url)) return false
        val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
        if (AdBlock.isSiteAllowlisted(pageHost) || AdBlock.isRedirectAllowedForSite(pageHost)) return false

        val targetDom = AdBlock.registrableDomain(targetHost)
        val pageDom = AdBlock.registrableDomain(pageHost)
        if (targetDom.isEmpty() || targetDom == pageDom) {
            tab.redirectHopCount = 0
            return false
        }
        if (tab.lastApprovedRedirectDomain == targetDom) {
            return false
        }

        // 1. Check explicit filter / hosts blocklist match on target domain
        val decision = AdBlock.evaluateRequest(
            requestUrl = url,
            requestHost = targetHost,
            pageUrl = tab.url,
            isMainFrame = true,
            isPopup = tab.openedWithoutGesture
        )
        if (decision.blocked) {
            recordBlockedRedirect(tab, url, targetHost.orEmpty(), decision.reason)
            return true
        }
        if (!decision.isException && AdBlock.isBlocked(targetHost)) {
            recordBlockedRedirect(tab, url, targetHost.orEmpty(), "Blocked host: ${targetHost.orEmpty()}")
            return true
        }

        // 2. Check rapid multi-hop redirect chain across distinct domains within 2.5s
        val now = System.currentTimeMillis()
        if (now - tab.lastRedirectHopAtMs <= 2500L && tab.redirectBaseDomain != targetDom) {
            tab.redirectHopCount += 1
            tab.redirectBaseDomain = targetDom
        } else {
            tab.redirectHopCount = 1
            tab.redirectBaseDomain = targetDom
        }
        tab.lastRedirectHopAtMs = now

        if (tab.redirectHopCount >= 2) {
            tab.redirectHopCount = 0
            recordBlockedRedirect(tab, url, targetHost.orEmpty(), "Rapid redirect chain blocked")
            return true
        }
        // Cross-domain jump right after the page appears, without a tap,
        // is the classic delayed ad redirect. Login/payment/video exempt.
        val sinceCommit = now - tab.pageCommittedAtMs
        if (!hasGesture && tab.pageCommittedAtMs > 0L && sinceCommit in 0..1500L &&
            !isLegitPopupTarget(pageHost, targetHost, url) &&
            !AdBlock.isPopupAllowedForSite(pageHost)
        ) {
            recordBlockedRedirect(tab, url, targetHost.orEmpty(), "Redirect without tap blocked")
            return true
        }
        return false
    }

    private enum class PopupVerdict { ALLOW, BLOCK, ASK }

    private fun isLegitPopupTarget(pageHost: String?, targetHost: String?, url: String?): Boolean {
        val targetDom = AdBlock.registrableDomain(targetHost)
        if (targetDom.isEmpty()) return false
        if (targetDom == AdBlock.registrableDomain(pageHost)) return true
        val host = AdBlock.cleanHost(targetHost)
        val legitHosts = listOf(
            "accounts.google.com", "login.microsoftonline.com", "appleid.apple.com",
            "www.paypal.com", "paypal.com", "checkout.stripe.com", "js.stripe.com",
            "www.mercadopago.com.br", "www.mercadolivre.com.br", "pagseguro.uol.com.br",
            "secure.pagseguro.uol.com.br", "www.google.com", "www.youtube.com",
            "youtube.com", "www.facebook.com", "facebook.com", "www.instagram.com"
        )
        if (legitHosts.any { host == it || host.endsWith(".$it") }) return true
        val path = try { Uri.parse(url.orEmpty()).path.orEmpty().lowercase(Locale.US) } catch (_: Exception) { "" }
        val legitPath = listOf(
            "/login", "/signin", "/sign-in", "/oauth", "/auth", "/checkout",
            "/payment", "/pay", "/captcha", "/verify", "/account"
        )
        return legitPath.any { path.contains(it) }
    }

    // One gate for window.open, target=_blank, forms and iframe popups.
    // A tap alone does not approve a cross-domain popup: invisible
    // overlays and delayed popunders also carry a user gesture.
    private fun popupGateVerdict(tab: TabHolder, href: String?, pageHost: String?): PopupVerdict {
        if (!prefs.getBoolean("adblock", true)) return PopupVerdict.ALLOW
        val policy = AdBlock.popupPolicy(prefs)
        if (policy == AdBlock.POPUP_ALLOW) return PopupVerdict.ALLOW
        if (AdBlock.isSiteAllowlisted(pageHost)) return PopupVerdict.ALLOW
        if (AdBlock.isPopupAllowedForSite(pageHost)) return PopupVerdict.ALLOW
        if (AdBlock.isPopupBlockedForSite(pageHost)) return PopupVerdict.BLOCK
        val target = href.orEmpty().trim()
        if (target.isEmpty() || target == "about:blank") return PopupVerdict.BLOCK
        if (!target.startsWith("http://") && !target.startsWith("https://")) {
            return if (policy == AdBlock.POPUP_ASK) PopupVerdict.ASK else PopupVerdict.BLOCK
        }
        val targetHost = try { Uri.parse(target).host } catch (_: Exception) { null }
        if (isLegitPopupTarget(pageHost, targetHost, target)) return PopupVerdict.ALLOW
        val decision = AdBlock.evaluateRequest(
            requestUrl = target,
            requestHost = targetHost,
            pageUrl = tab.url,
            isPopup = true
        )
        if (decision.blocked) return PopupVerdict.BLOCK
        val crossDomain = AdBlock.registrableDomain(targetHost) != AdBlock.registrableDomain(pageHost)
        if (!crossDomain) return PopupVerdict.ALLOW
        return if (policy == AdBlock.POPUP_ASK) PopupVerdict.ASK else PopupVerdict.BLOCK
    }

    private fun recordBlockedPopup(
        tab: TabHolder,
        url: String,
        host: String,
        reason: String,
        originHost: String = "",
        needsDecision: Boolean = false
    ) {
        tab.blockedPopups += 1
        AdBlock.noteBlockedPopup(appCtx)
        _sessionBlockedAds.update { it + 1 }
        recordNetworkLog(
            tab.id,
            NetworkLogEntry(
                id = UUID.randomUUID().toString(),
                url = url.ifBlank { "popup://blocked" },
                host = host.ifBlank { prettyUrl(tab.url) },
                isMainFrame = false,
                blocked = true,
                timestamp = System.currentTimeMillis(),
                reason = reason,
                kind = "POPUP"
            )
        )
        if (tab.id == _activeTabId.value) {
            schedulePublishTabs()
            if (url.isNotBlank()) {
                showBlockedNavBanner(url, host, reason, isPopup = true, originHost = originHost, needsDecision = needsDecision)
            }
        }
    }

    private fun recordBlockedRedirect(tab: TabHolder, url: String, host: String, reason: String) {
        tab.blockedRedirects += 1
        _sessionBlockedAds.update { it + 1 }
        recordNetworkLog(
            tab.id,
            NetworkLogEntry(
                id = UUID.randomUUID().toString(),
                url = url,
                host = host,
                isMainFrame = true,
                blocked = true,
                timestamp = System.currentTimeMillis(),
                reason = reason,
                kind = "REDIRECT"
            )
        )
        if (tab.id == _activeTabId.value) {
            schedulePublishTabs()
            showBlockedNavBanner(
                url, host, reason, isPopup = false,
                originHost = try { Uri.parse(tab.url).host.orEmpty() } catch (_: Exception) { "" },
                needsDecision = true
            )
        }
    }

    private fun showBlockedNavBanner(
        url: String,
        host: String,
        reason: String,
        isPopup: Boolean,
        originHost: String = "",
        needsDecision: Boolean = false
    ) {
        blockedBannerJob?.cancel()
        _blockedNavBanner.value = BlockedNavBanner(
            url = url,
            host = host.ifBlank { prettyUrl(url) },
            reason = reason,
            isPopup = isPopup,
            originHost = originHost,
            needsDecision = needsDecision
        )
        blockedBannerJob = viewModelScope.launch {
            delay(15000L)
            _blockedNavBanner.value = null
        }
    }

    // Bloquear (sem "só essa vez"): grava a decisão pro site de origem.
    fun blockPopupForSite() {
        val banner = _blockedNavBanner.value ?: return
        persistBlockedNavDecision(banner, allow = false)
        dismissBlockedNavBanner()
    }

    // Bloquear só essa vez (menu ⋮): fecha o banner, não grava nada.
    fun blockBlockedNavOnce() {
        dismissBlockedNavBanner()
    }

    private fun isExternalNavUrl(url: String): Boolean =
        !url.startsWith("http://") && !url.startsWith("https://")

    private fun persistBlockedNavDecision(banner: BlockedNavBanner, allow: Boolean) {
        if (banner.originHost.isBlank()) return
        when {
            isExternalNavUrl(banner.url) ->
                AdBlock.setExternalAppDecisionForSite(appCtx, banner.originHost, allow)
            !banner.isPopup ->
                AdBlock.setRedirectAllowedForSite(appCtx, banner.originHost, allow)
            else ->
                AdBlock.setPopupDecisionForSite(appCtx, banner.originHost, allow)
        }
    }

    fun dismissBlockedNavBanner() {
        blockedBannerJob?.cancel()
        _blockedNavBanner.value = null
    }

    // Permitir (sem "só essa vez"): abre e grava a decisão pro site.
    fun openBlockedNavAnyway() = openBlockedNav(persistDecision = true)

    // Permitir só essa vez (menu ⋮): abre uma vez, não grava nada.
    fun openBlockedNavOnce() = openBlockedNav(persistDecision = false)

    private fun openBlockedNav(persistDecision: Boolean) {
        val banner = _blockedNavBanner.value ?: return
        dismissBlockedNavBanner()
        if (persistDecision) persistBlockedNavDecision(banner, allow = true)
        val dom = AdBlock.registrableDomain(banner.host)
        activeHolder()?.let { it.lastApprovedRedirectDomain = dom }
        when {
            banner.url.startsWith("intent://") -> handleIntentUrl(banner.url)
            banner.url.startsWith("http://") || banner.url.startsWith("https://") -> {
                if (banner.isPopup) {
                    openTab(banner.url, activeHolder()?.isIncognito == true)
                } else {
                    activeWebView()?.loadUrl(banner.url)
                }
            }
            else -> try {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(banner.url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appCtx.startActivity(i)
            } catch (_: Exception) {
            }
        }
    }

    fun toggleSiteAllowlist() {
        val u = activeHolder()?.url ?: return
        val host = try { Uri.parse(u).host } catch (_: Exception) { null } ?: return
        val nextAllow = !AdBlock.isSiteAllowlisted(host)
        AdBlock.setSiteAllowlisted(appCtx, host, nextAllow)
        _toastEvents.tryEmit(
            if (nextAllow) Lang.t("এই সাইটে অ্যাডব্লক বন্ধ করা হয়েছে")
            else Lang.t("এই সাইটে অ্যাডব্লক চালু করা হয়েছে")
        )
        activeWebView()?.reload()
    }

    fun toggleSiteRedirectGuard() {
        val u = activeHolder()?.url ?: return
        val host = try { Uri.parse(u).host } catch (_: Exception) { null } ?: return
        val nextAllowRedirects = !AdBlock.isRedirectAllowedForSite(host)
        AdBlock.setRedirectAllowedForSite(appCtx, host, nextAllowRedirects)
        _toastEvents.tryEmit(
            if (nextAllowRedirects) Lang.t("এই সাইটে রিডাইরেক্ট গার্ড বন্ধ করা হয়েছে")
            else Lang.t("এই সাইটে রিডাইরেক্ট গার্ড চালু করা হয়েছে")
        )
    }

    private fun injectCosmeticAndShield(view: WebView, url: String) {
        if (!prefs.getBoolean("adblock", true) || !isRealPage(url)) return
        val host = try { Uri.parse(url).host?.lowercase(Locale.US) } catch (_: Exception) { null } ?: return
        if (isGitHubHost(host)) return
        if (AdBlock.isSiteAllowlisted(host)) return

        if (AdBlock.isCosmeticEnabled(prefs) && prefs.getBoolean("js", true)) {
            val css = AdBlock.cosmeticCssForHost(host)
            if (css.isNotEmpty()) {
                val quoted = JSONObject.quote(css)
                val js = """
                    (function(){
                      var css=$quoted;
                      function apply(){
                        if(!document.getElementById('hyper-cosmetic')){
                          var s=document.createElement('style');
                          s.id='hyper-cosmetic';
                          s.textContent=css;
                          (document.head||document.documentElement).appendChild(s);
                        }
                      }
                      apply();
                      if(!window.__hyperCosmeticObs && window.MutationObserver){
                        window.__hyperCosmeticObs=new MutationObserver(function(){apply();});
                        if(document.documentElement){
                          window.__hyperCosmeticObs.observe(document.documentElement,{childList:true,subtree:false});
                        }
                      }
                    })();
                """.trimIndent()
                view.evaluateJavascript(js, null)
            }
        }
        if (AdBlock.isScriptletsEnabled(prefs) && prefs.getBoolean("js", true)) {
            val js = cachedShieldJs ?: readAsset("shield.js")?.also { cachedShieldJs = it }
            if (js != null) {
                view.evaluateJavascript(js, null)
            }
        }
    }

    @Volatile private var cachedShieldJs: String? = null

    private inner class ShieldBridge(private val tab: TabHolder) {
        @JavascriptInterface
        fun onPopupBlocked(url: String?, reason: String?) {
            viewModelScope.launch {
                val u = url.orEmpty()
                val host = try { if (u.isNotBlank()) Uri.parse(u).host.orEmpty() else "" } catch (_: Exception) { "" }
                val pageHost = try { Uri.parse(tab.url).host.orEmpty() } catch (_: Exception) { "" }
                recordBlockedPopup(
                    tab, u, host, reason.orEmpty().ifBlank { "Scripted popup blocked" },
                    originHost = pageHost,
                    needsDecision = AdBlock.popupPolicy(prefs) == AdBlock.POPUP_ASK &&
                        (u.startsWith("http://") || u.startsWith("https://"))
                )
            }
        }

        // Synchronous verdict for window.open / target=_blank in shield.js,
        // before anything opens. Returns allow, block or ask.
        @JavascriptInterface
        fun popupVerdict(url: String?): String {
            val pageHost = try { Uri.parse(tab.url).host } catch (_: Exception) { null }
            if (isHomeUrl(tab.url) || !isRealPage(tab.url)) return "allow"
            return when (popupGateVerdict(tab, url, pageHost)) {
                PopupVerdict.ALLOW -> "allow"
                PopupVerdict.ASK -> "ask"
                PopupVerdict.BLOCK -> "block"
            }
        }
    }

    fun setTextSizeDialog(visible: Boolean) {
        _textSizeDialog.value = visible
    }

    fun setTextZoom(percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        _textZoom.value = clamped
        prefs.edit().putInt("zoom", clamped).apply()
        holders.forEach { h ->
            h.webView?.settings?.textZoom = clamped
        }
    }

    fun setClearDataDialog(visible: Boolean) {
        _clearDataDialog.value = visible
    }

    fun clearSelectedData(
        history: Boolean,
        cookiesAndCache: Boolean,
        bookmarks: Boolean,
        savedPages: Boolean,
        customAdRules: Boolean
    ) {
        if (history) clearHistory()
        if (bookmarks) {
            _bookmarks.value = emptyList()
            savePageList("bookmarks", emptyList())
        }
        if (cookiesAndCache) {
            try {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                activeWebView()?.clearCache(true)
            } catch (_: Exception) {
            }
        }
        if (savedPages) {
            _savedPages.value.forEach { try { File(it.filePath).delete() } catch (_: Exception) {} }
            saveSavedPages(emptyList())
        }
        if (customAdRules) {
            val edit = prefs.edit()
            prefs.all.keys.filter { it.startsWith("ad_rules_") }.forEach { edit.remove(it) }
            edit.apply()
            AdBlock.clearMyFilters(appCtx)
        }
        _clearDataDialog.value = false
        _toastEvents.tryEmit(Lang.t("মুছে ফেলা হয়েছে"))
    }

    fun setCustomizeMenuDialog(visible: Boolean) {
        _customizeMenuDialog.value = visible
    }

    private fun loadMenuConfig(): List<MenuConfigItem> {
        val defaults = MenuActionId.entries.filter { it != MenuActionId.EXTENSIONS }.map { MenuConfigItem(it, true) }
        val rawV2 = prefs.getString("menu_config_v2", null)
        if (rawV2 != null) {
            return parseMenuConfig(rawV2, defaults)
        }
        val rawV1 = prefs.getString("menu_config_v1", null) ?: return defaults
        // Promote AI_ASSISTANT to the very front on migration so existing users see it on Page 1.
        val migrated = parseMenuConfig(rawV1, defaults)
            .filter { it.id != MenuActionId.AI_ASSISTANT }
            .toMutableList()
        val aiItem = parseMenuConfig(rawV1, defaults)
            .firstOrNull { it.id == MenuActionId.AI_ASSISTANT }
            ?: MenuConfigItem(MenuActionId.AI_ASSISTANT, true)
        migrated.add(0, aiItem.copy(visible = true))
        saveMenuConfig(migrated)
        return migrated
    }

    private fun parseMenuConfig(raw: String, defaults: List<MenuConfigItem>): List<MenuConfigItem> {
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<MenuConfigItem>()
            val seen = HashSet<MenuActionId>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = MenuActionId.entries.firstOrNull { it.name == o.optString("id") && it != MenuActionId.EXTENSIONS } ?: continue
                if (seen.add(id)) {
                    out.add(MenuConfigItem(id, o.optBoolean("v", true)))
                }
            }
            defaults.forEach { d -> if (d.id !in seen) out.add(d) }
            out
        } catch (_: Exception) {
            defaults
        }
    }

    fun saveMenuConfig(items: List<MenuConfigItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id.name)
                put("v", it.visible)
            })
        }
        prefs.edit().putString("menu_config_v2", arr.toString()).apply()
        _menuItems.value = items
    }

    fun resetMenuConfig() {
        prefs.edit().remove("menu_config_v2").remove("menu_config_v1").apply()
        _menuItems.value = MenuActionId.entries.map { MenuConfigItem(it, true) }
    }

    // ---- Extensions & Userscripts ----

    fun refreshExtensionsState() {
        ExtensionsEngine.reload(appCtx)
        _activeExtensionsCount.value = ExtensionsEngine.activeCount(appCtx)
    }

    fun promptInstallUserScript(scriptUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(scriptUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 12000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", uaMobile.ifBlank { "HyperBrowser/3.0" })
                }
                if (conn.responseCode !in 200..299) {
                    _toastEvents.tryEmit(Lang.t("লিংক থেকে স্ক্রিপ্ট আনা যায়নি"))
                    return@launch
                }
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = ExtensionsEngine.parseUserScript(raw, scriptUrl)
                _pendingScriptInstall.value = PendingScriptInstall(
                    sourceUrl = scriptUrl,
                    rawCode = raw,
                    parsed = parsed
                )
            } catch (_: Exception) {
                _toastEvents.tryEmit(Lang.t("লিংক থেকে স্ক্রিপ্ট আনা যায়নি"))
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun confirmPendingUserScriptInstall() {
        val pending = _pendingScriptInstall.value ?: return
        _pendingScriptInstall.value = null
        ExtensionsEngine.addOrUpdateUserScript(appCtx, pending.parsed)
        _activeExtensionsCount.value = ExtensionsEngine.activeCount(appCtx)
        _toastEvents.tryEmit("${Lang.t("ইনস্টল হয়েছে")}: ${pending.parsed.name}")
        val wv = activeWebView()
        val url = wv?.url.orEmpty()
        if (wv != null && isRealPage(url) && prefs.getBoolean("js", true)) {
        }
    }

    fun dismissPendingUserScriptInstall() {
        _pendingScriptInstall.value = null
    }

    // ---- Autofill & Vault ----

    private fun checkAutofillOnPage(web: WebView, url: String) {
        val host = Creds.hostOf(url) ?: return
        if (host == lastAutoHost) return
        val entry = Creds.find(appCtx, host) ?: return
        web.evaluateJavascript(Autofill.loginQuery()) { res ->
            if (res?.contains("1") == true) {
                lastAutoHost = host
                _autofillPrompt.value = AutofillPrompt(entry.host, entry.user, entry.pass)
            }
        }
    }

    fun applyAutofill(prompt: AutofillPrompt) {
        val wv = activeWebView() ?: return
        wv.evaluateJavascript(Autofill.fillScript(prompt.user, prompt.pass)) { res ->
            if (res?.contains("ok") == true) {
                _toastEvents.tryEmit(Lang.t("পাসওয়ার্ড বসানো হয়েছে"))
            } else if (res?.contains("user") == true) {
                _toastEvents.tryEmit(Lang.t("ইউজারনেম বসানো হয়েছে"))
            }
        }
        _autofillPrompt.value = null
    }

    fun dismissAutofill() {
        _autofillPrompt.value = null
    }

    fun resolveSaveCredPrompt(save: Boolean) {
        val p = _saveCredPrompt.value ?: return
        _saveCredPrompt.value = null
        if (save) {
            Creds.save(appCtx, p.host, p.user, p.pass)
            _toastEvents.tryEmit(Lang.t("পাসওয়ার্ড সেভ হয়েছে"))
        }
    }

    // ---- Media, YouTube & Downloads ----

    fun requestDownloadMedia() {
        val wv = activeWebView() ?: return
        val holderUrl = activeHolder()?.url.orEmpty()
        val liveUrl = wv.url.orEmpty()
        if (Tube.isYouTube(holderUrl) || Tube.isYouTube(liveUrl)) {
            startYouTubeDownload(liveUrl.ifEmpty { holderUrl })
            return
        }
        val netItems = synchronized(tabNetworkLogs) {
            tabNetworkLogs[_activeTabId.value]?.toList().orEmpty()
        }
        _toastEvents.tryEmit(Lang.t("ছবি, ভিডিও ও অডিও খোঁজা হচ্ছে…"))
        wv.evaluateJavascript(MediaFinder.JS) { value ->
            val seen = LinkedHashSet<String>()
            val list = mutableListOf<MediaCandidate>()
            for (u in sniffedList(wv)) {
                val k = MediaFinder.classifyUrl(u) ?: "video"
                if (seen.add(u)) {
                    list.add(MediaCandidate(u, k, prettyUrl(u), ""))
                }
            }
            for (m in MediaFinder.parse(value)) {
                if (seen.add(m.url)) list.add(m)
            }
            for (n in netItems) {
                if (n.blocked) continue
                val k = MediaFinder.classifyUrl(n.url) ?: continue
                if (seen.add(n.url)) {
                    list.add(MediaCandidate(n.url, k, prettyUrl(n.url), ""))
                }
            }
            _mediaPicker.value = onlyMainVideo(list, activeHolder()?.title.orEmpty())
        }
    }

    /**
     * A Mídia do site mostra um único vídeo: o principal da página atual.
     * Prévias de relacionados, trailers e variantes de qualidade ficam
     * fora. Fotos, áudios e arquivos continuam como estavam.
     * O principal é escolhido por sinais gerais: tamanho do player na
     * tela, duração, estar tocando, controles, og:video da página e
     * qualidade/manifesto do endereço capturado na rede.
     */
    private fun onlyMainVideo(items: List<MediaCandidate>, pageTitle: String): List<MediaCandidate> {
        val videos = items.filter {
            val k = MediaFinder.normalizeKind(it.kind, it.url)
            (k == "video" || k == "stream") && !VideoHunter.isRejected(it.url)
        }
        if (videos.isEmpty()) return items
        fun rank(item: MediaCandidate): Int {
            val kind = MediaFinder.normalizeKind(item.kind, item.url)
            var score = item.mainScore
            score += VideoHunter.score(
                item.url,
                kind,
                item.source.ifBlank { "rede" }
            )
            if (kind == "stream") score += streamMasterScore(item.url)
            when (item.source) {
                "video" -> score += 140
                "meta-video" -> score += 170
                "link" -> score -= 120
                "resource" -> score -= 40
            }
            when {
                item.durationSec >= 600 -> score += 180
                item.durationSec >= 120 -> score += 130
                item.durationSec >= 60 -> score += 80
                item.durationSec in 1..29 -> score -= 180
            }
            if (item.sizeBytes > 0) {
                score += minOf(120L, item.sizeBytes / (10L * 1024L * 1024L)).toInt()
            }
            val low = item.url.lowercase(Locale.US)
            if (Regex("[/_-](preview|trailer|sample|teaser|thumb|related|recommend)([/_.-]|$)")
                    .containsMatchIn(low)
            ) {
                score -= 320
            }
            return score
        }
        val main = videos.maxByOrNull { rank(it) } ?: return items
        val cleanTitle = pageTitle.trim()
        val labelLooksLikeHost = main.label.isBlank() ||
            (!main.label.contains(' ') && main.label.contains('.'))
        val chosen = if (cleanTitle.isNotEmpty() && labelLooksLikeHost) {
            main.copy(label = cleanTitle)
        } else {
            main
        }
        val rest = items.filter {
            val k = MediaFinder.normalizeKind(it.kind, it.url)
            k != "video" && k != "stream"
        }
        return listOf(chosen) + rest
    }

    fun playMediaCandidate(item: MediaCandidate) {
        if (item.kind == "episode") {
            // Não fecha a Mídia: retorno visual fica na lista até resolver,
            // falhar com diagnóstico ou abrir o player.
            _mediaResolvingUrl.value = item.url
            _mediaResolveStatus.value = "Procurando vídeo nas camadas de ${item.label}…"
            resolveVideoHidden(item.url)
        } else {
            dismissMediaPicker()
            openPlayer(item.url, item.label)
        }
    }

    fun downloadMediaCandidate(item: MediaCandidate) {
        if (item.kind == "episode") {
            playMediaCandidate(item)
            return
        }
        askDownload(item.url, uaMobile, null, mediaMime(item.url, item.kind), 0L)
    }

    // Exact User-Agent of the active page session. Image hosts behind
    // hotlink/anti-bot protection bind their clearance cookie to this
    // value, so thumbnails must not use a generic agent.
    fun mediaUserAgent(): String =
        activeWebView()?.settings?.userAgentString?.takeIf { it.isNotBlank() } ?: uaMobile

    fun playInPlayer() {
        val wv = activeWebView() ?: return
        if (isWebOnlyVideoHost(activeHolder()?.url) || isWebOnlyVideoHost(wv.url)) {
            _toastEvents.tryEmit(Lang.t("এই পেজের ভিডিও ব্রাউজারেই চলবে"))
            return
        }
        val pageUrl = wv.url?.takeIf { isRealPage(it) } ?: activeHolder()?.url.orEmpty()
        _mediaResolveStatus.value = "Procurando vídeo nas camadas da página…"
        _toastEvents.tryEmit("Procurando vídeo nas camadas da página…")
        wv.evaluateJavascript(VideoHunter.HOOK_JS + VideoHunter.AUTOPLAY_JS, null)
        wv.evaluateJavascript(MediaFinder.JS) { value ->
            val seen = LinkedHashSet<String>()
            val vids = mutableListOf<MediaCandidate>()
            for (f in VideoHunter.candidates(pageUrl)) {
                if (seen.add(f.url)) vids.add(MediaCandidate(f.url, f.kind, prettyUrl(f.url), "", source = f.source))
            }
            for (u in sniffedList(wv)) {
                val k = MediaFinder.classifyUrl(u) ?: continue
                if ((k == "video" || k == "stream") && !VideoHunter.isRejected(u) && seen.add(u)) {
                    VideoHunter.record(u, "rede", pageUrl)
                    vids.add(MediaCandidate(u, k, prettyUrl(u), ""))
                }
            }
            for (m in MediaFinder.parse(value)) {
                if ((m.kind == "video" || m.kind == "stream") && !VideoHunter.isRejected(m.url) && seen.add(m.url)) {
                    VideoHunter.record(m.url, "dom", pageUrl)
                    vids.add(m)
                }
            }
            val ranked = vids.sortedByDescending {
                VideoHunter.score(it.url, it.kind, it.source.ifBlank { "dom" })
            }
            val best = ranked.firstOrNull()
            val second = ranked.getOrNull(1)
            when {
                best == null -> resolveVideoHidden(pageUrl)
                best.kind == "stream" || second == null ||
                    VideoHunter.score(best.url, best.kind, best.source) >=
                    VideoHunter.score(second.url, second.kind, second.source) + 80 ->
                    openPlayer(best.url, null)
                else -> _videoPlayerPicker.value = ranked
            }
        }
    }

    /**
     * Resolvedor escondido: WebView fora da tela com a mesma sessão,
     * seguindo servidor/iframe e tocando o player sem play manual.
     * Intercepta a rede e entrega o manifesto/vídeo ao player próprio.
     * DRM forte não é contornado: fica na página.
     */
    private var hunterJob: Job? = null
    private fun resolveVideoHidden(pageUrl: String) {
        if (!isRealPage(pageUrl)) {
            _mediaResolveStatus.value = "Não foi possível resolver este episódio. Diagnóstico registrado."
            _mediaResolvingUrl.value = null
            return
        }
        hunterJob?.cancel()
        VideoHunter.noteLayer(pageUrl, "resolvedor escondido iniciado")
        hunterJob = viewModelScope.launch(Dispatchers.Main) {
            var hidden: WebView? = null
            var iframeDocUrl: String? = null
            var iframeHops = 0
            var lastIframeTarget: String? = null
            var lastHopAt = System.currentTimeMillis()
            try {
                val active = activeWebView()
                hidden = WebView(appCtx).apply {
                    applyWebSettings(this, pageUrl)
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    active?.settings?.userAgentString?.let { settings.userAgentString = it }
                    addJavascriptInterface(PlayerBridge(this), "BBPlayer")
                    webChromeClient = object : WebChromeClient() {}
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val u = request?.url?.toString().orEmpty()
                            // Resolvedor não sai para app externo nem anúncio.
                            if (!u.startsWith("http://") && !u.startsWith("https://")) return true
                            val host = try { Uri.parse(u).host } catch (_: Exception) { null }
                            if (request?.isForMainFrame == true && AdBlock.isBlocked(host)) {
                                VideoHunter.noteLayer(pageUrl, "navegação de anúncio recusada")
                                return true
                            }
                            return false
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val u = request?.url?.toString().orEmpty()
                            if (u.startsWith("http")) {
                                noteMedia(view, u, request?.requestHeaders, pageUrl)
                                VideoHunter.record(u, "rede", pageUrl)
                                // Documento de quadro interno (servidor/player):
                                // camada seguinte para atravessar se nada tocar.
                                val accept = request?.requestHeaders?.get("Accept")
                                    ?: request?.requestHeaders?.get("accept")
                                if (request?.isForMainFrame == false &&
                                    accept?.contains("text/html", ignoreCase = true) == true
                                ) {
                                    val host = try { Uri.parse(u).host } catch (_: Exception) { null }
                                    val pageHost = try { Uri.parse(pageUrl).host } catch (_: Exception) { null }
                                    if (!host.isNullOrEmpty() && host != pageHost && !AdBlock.isBlocked(host)) {
                                        iframeDocUrl = u
                                    }
                                }
                            }
                            return null
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            VideoHunter.noteLayer(pageUrl, "camada carregada")
                            view?.evaluateJavascript(
                                VideoHunter.HOOK_JS + VideoHunter.AUTOPLAY_JS,
                                null
                            )
                        }
                    }
                }
                val startedAt = System.currentTimeMillis()
                hidden.loadUrl(pageUrl)
                var deadline = startedAt + 30_000L
                var found: VideoHunter.Found? = null
                while (System.currentTimeMillis() < deadline) {
                    delay(700L)
                    hidden.evaluateJavascript(
                        VideoHunter.HOOK_JS + VideoHunter.AUTOPLAY_JS,
                        null
                    )
                    val elapsed = System.currentTimeMillis() - startedAt
                    found = VideoHunter.candidates(pageUrl, startedAt).firstOrNull {
                        it.kind == "stream" || it.score >= 380 || elapsed > 5_000L
                    }
                    if (found != null) break
                    // Servidor em quadro interno de outra origem: abre esse
                    // documento como página do resolvedor e clica o play lá.
                    // Player costuma vir aninhado: pagina -> quadro do
                    // servidor -> quadro do player (ex.: embed). Atravessa
                    // ate 3 camadas, uma a cada 5s sem candidato.
                    val iframeTarget = iframeDocUrl
                    if (iframeHops < 3 && iframeTarget != null &&
                        iframeTarget != lastIframeTarget &&
                        System.currentTimeMillis() - lastHopAt > 5_000L &&
                        VideoHunter.candidates(pageUrl, startedAt).isEmpty()
                    ) {
                        iframeHops++
                        lastIframeTarget = iframeTarget
                        lastHopAt = System.currentTimeMillis()
                        val host = iframeTarget.substringAfter("://")
                            .substringBefore('/').take(40)
                        VideoHunter.noteLayer(pageUrl, "quadro $iframeHops -> $host")
                        deadline = System.currentTimeMillis() + 25_000L
                        hidden.loadUrl(iframeTarget)
                    }
                }
                val best = found ?: VideoHunter.candidates(pageUrl, startedAt).firstOrNull()
                if (best != null) {
                    VideoHunter.noteLayer(pageUrl, "resolvido por ${best.source}")
                    _mediaResolveStatus.value = null
                    _mediaResolvingUrl.value = null
                    dismissMediaPicker()
                    openPlayer(best.url, null)
                } else {
                    val diag = VideoHunter.diagnostic(pageUrl)
                    CrashLog.recordMessage(appCtx, "cacador-video", diag)
                    val msg = if (VideoHunter.drmDetected) {
                        "Vídeo protegido: reproduz só na página. Diagnóstico registrado."
                    } else {
                        "Vídeo não encontrado nas camadas. Diagnóstico em Configurações, Sobre, Diagnóstico."
                    }
                    _mediaResolveStatus.value = msg
                    _mediaResolvingUrl.value = null
                    _toastEvents.tryEmit(msg)
                }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                CrashLog.record(appCtx, "cacador-video", e)
                val msg = "Falha ao resolver o episódio. Diagnóstico em Configurações, Sobre, Diagnóstico."
                _mediaResolveStatus.value = msg
                _mediaResolvingUrl.value = null
                _toastEvents.tryEmit(msg)
            } finally {
                try {
                    hidden?.stopLoading()
                    hidden?.destroy()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun markInlinePlaybackFallback(pageUrl: String?) {
        val host = try {
            if (!pageUrl.isNullOrBlank()) Uri.parse(pageUrl).host?.lowercase(Locale.US) else null
        } catch (_: Exception) {
            null
        } ?: try {
            activeHolder()?.url?.let { Uri.parse(it).host?.lowercase(Locale.US) }
        } catch (_: Exception) {
            null
        }
        if (!host.isNullOrBlank()) {
            inlineFallbackHosts.add(host)
        }
        activeWebView()?.evaluateJavascript("window.__bbPlayerDisabled=1;", null)
        _toastEvents.tryEmit(Lang.t("এই পেজের ভিডিও ব্রাউজারেই চলবে"))
    }

    fun isInlinePlaybackFallback(pageUrl: String?): Boolean {
        val host = try {
            if (!pageUrl.isNullOrBlank()) Uri.parse(pageUrl).host?.lowercase(Locale.US) else null
        } catch (_: Exception) {
            null
        } ?: return false
        return inlineFallbackHosts.contains(host)
    }

    fun openPlayer(
        url: String,
        title: String?,
        audioUrl: String = "",
        customAgent: String? = null,
        qualitiesJson: String = ""
    ) {
        val remote = url.startsWith("http://") || url.startsWith("https://")
        val local = url.startsWith("content://") || url.startsWith("file://")
        if (!remote && !local) return
        if (remote && isWebOnlyStreamOrHost(url)) {
            // Nunca falhar em silêncio: o toque no play precisa de resposta.
            _toastEvents.tryEmit("Este vídeo só reproduz na página do site")
            return
        }

        // If handed a single-quality child .m3u8/.mpd (e.g. 360p/index.m3u8) while a master
        // playlist from the same host was already sniffed, upgrade to the master playlist so
        // ExoPlayer receives all qualities (1080p/720p/480p/360p).
        val activeWv = activeWebView()
        var targetUrl = url
        if (remote && MediaFinder.classifyUrl(url) == "stream" && qualitiesJson.isEmpty()) {
            val best = sniffedBest(activeWv)
            if (!best.isNullOrEmpty() && best != url && MediaFinder.classifyUrl(best) == "stream") {
                val bestHost = try { Uri.parse(best).host } catch (_: Exception) { null }
                val curHost = try { Uri.parse(url).host } catch (_: Exception) { null }
                if (bestHost != null && bestHost.equals(curHost, ignoreCase = true) &&
                    sameStreamFamily(url, best) &&
                    streamMasterScore(best) >= streamMasterScore(url) + 40
                ) {
                    targetUrl = best
                }
            }
        }

        val now = System.currentTimeMillis()
        if (targetUrl == lastPlayerOpenUrl && now - lastPlayerOpenAt < 1200L) return
        lastPlayerOpenUrl = targetUrl
        lastPlayerOpenAt = now

        val finalQualitiesJson = if (qualitiesJson.isNotEmpty()) {
            qualitiesJson
        } else if (remote && MediaFinder.classifyUrl(targetUrl) == "video") {
            buildSiblingQualitiesJson(targetUrl, sniffedList(activeWv))
        } else {
            ""
        }

        val pageUrl = activeHolder()?.url.orEmpty()
        val meta = synchronized(sniffedMeta) { sniffedMeta[targetUrl] ?: sniffedMeta[url] }
        val ref = if (remote) {
            meta?.referer?.takeIf { it.startsWith("http") }
                ?: pageUrl.takeIf { it.startsWith("http") }
                ?: targetUrl
        } else ""
        val origin = if (remote) {
            meta?.origin?.takeIf { it.startsWith("http") }
                ?: try {
                    val u = Uri.parse(ref)
                    if (!u.scheme.isNullOrEmpty() && !u.authority.isNullOrEmpty()) "${u.scheme}://${u.authority}" else ""
                } catch (_: Exception) {
                    ""
                }
        } else ""
        val ck = if (remote) {
            val streamCookie = try { CookieManager.getInstance().getCookie(targetUrl).orEmpty() } catch (_: Exception) { "" }
            val refHost = try { Uri.parse(ref).host } catch (_: Exception) { null }
            val streamHost = try { Uri.parse(targetUrl).host } catch (_: Exception) { null }
            if (streamCookie.isNotEmpty()) {
                streamCookie
            } else if (AdBlock.registrableDomain(refHost) == AdBlock.registrableDomain(streamHost) && ref.startsWith("http")) {
                try { CookieManager.getInstance().getCookie(ref).orEmpty() } catch (_: Exception) { "" }
            } else {
                ""
            }
        } else ""
        val ua = customAgent ?: meta?.userAgent?.takeIf { it.isNotBlank() } ?: uaMobile
        val name = title?.takeIf { it.isNotBlank() } ?: activeHolder()?.title.orEmpty()
        _playerEvents.tryEmit(
            PlayerLaunchRequest(
                url = targetUrl,
                title = name,
                cookie = ck,
                referer = ref,
                agent = ua,
                audioUrl = audioUrl,
                origin = origin,
                pageUrl = pageUrl,
                qualitiesJson = finalQualitiesJson,
                nextEpisodeUrl = nextEpisodeByPage[pageUrl].orEmpty()
            )
        )
    }

    private fun scanNextEpisode(view: WebView, pageUrl: String) {
        val m = Regex("""episodio[-_/]?(\d+)""", RegexOption.IGNORE_CASE).find(pageUrl) ?: return
        val cur = m.groupValues[1].toIntOrNull() ?: return
        val season = Regex("""(\d+)a-temporada""", RegexOption.IGNORE_CASE)
            .find(pageUrl)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        val js = """(function(){var cur=$cur;var season=$season;var as=document.querySelectorAll('a[href]');
          for(var i=0;i<as.length;i++){var h=as[i].href;var mm=h.match(/episodio[-_/]?(\d+)/i);
          var tx=(as[i].textContent||'');var mt=tx.match(/episodio\s*(\d+)/i);var ms=h.match(/(\d+)a-temporada/i);var okSeason=(season<0||!ms||parseInt(ms[1],10)===season);if(okSeason && ((mm && parseInt(mm[1],10)===cur+1)||(mt && parseInt(mt[1],10)===cur+1 && /episodio/i.test(h)))) return h;} return '';})()"""
        try {
            view.evaluateJavascript(js) { raw ->
                val href = raw?.trim()?.removeSurrounding("\"")?.replace("\\/", "/").orEmpty()
                if (href.startsWith("http") && href != pageUrl) {
                    nextEpisodeByPage[pageUrl] = href
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun launchFullscreenInPlayer(
        wv: WebView,
        tab: TabHolder,
        view: View,
        callback: WebChromeClient.CustomViewCallback?,
        token: Long
    ) {
        fun fallbackToWebFullscreen() {
            if (token != customViewToken) {
                try { callback?.onCustomViewHidden() } catch (_: Exception) {}
                return
            }
            customViewCallback?.onCustomViewHidden()
            customViewCallback = callback
            _fullscreenView.value = view
        }

        fun handOffToPlayer(
            videoUrl: String,
            title: String?,
            audioUrl: String = "",
            customAgent: String? = null,
            qualitiesJson: String = ""
        ) {
            if (token != customViewToken) {
                try { callback?.onCustomViewHidden() } catch (_: Exception) {}
                return
            }
            customViewToken++
            try { callback?.onCustomViewHidden() } catch (_: Exception) {}
            if (customViewCallback === callback) customViewCallback = null
            _fullscreenView.value = null
            try {
                wv.evaluateJavascript(
                    "(function(){try{var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo)mp.pauseVideo();document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});if(document.fullscreenElement&&document.exitFullscreen)document.exitFullscreen();else if(document.webkitFullscreenElement&&document.webkitExitFullscreen)document.webkitExitFullscreen();}catch(e){}})();",
                    null
                )
            } catch (_: Exception) {}
            openPlayer(
                videoUrl,
                title,
                audioUrl = audioUrl,
                customAgent = customAgent,
                qualitiesJson = qualitiesJson
            )
        }

        val currentUrl = wv.url ?: tab.url
        if (isWebOnlyVideoHost(currentUrl)) {
            fallbackToWebFullscreen()
            return
        }

        val fsCutoffMs = tab.urlChangedAtMs
        val fsInspectJs = """(function(){try{
            var cutoffMs = $fsCutoffMs;
            function direct(u){
                if(!u)return '';
                u=String(u).trim();
                if(/^(blob|data|mediasource|filesystem|about|javascript):/i.test(u))return '';
                try{u=new URL(u,location.href).href;}catch(e){return '';}
                return /^https?:\/\//i.test(u)?u:'';
            }
            function pickFromVideo(v){
                if(!v)return '';
                var attrs=['currentSrc','src'];
                for(var i=0;i<attrs.length;i++){var u=direct(v[attrs[i]]);if(u)return u;}
                var dAttrs=['data-hls','data-mp4','data-video-src','data-src','data-url'];
                for(var j=0;j<dAttrs.length;j++){var d=direct(v.getAttribute&&v.getAttribute(dAttrs[j]));if(d)return d;}
                var ss=v.querySelectorAll?v.querySelectorAll('source'):[];
                for(var k=0;k<ss.length;k++){
                    var su=direct(ss[k].src||(ss[k].getAttribute&&(ss[k].getAttribute('src')||ss[k].getAttribute('data-src'))));
                    if(su)return su;
                }
                return '';
            }
            var vids=[];
            var hasIframe=false;
            function collect(root){
                if(!root)return;
                try{
                    var els=root.querySelectorAll('*');
                    for(var i=0;i<els.length;i++){
                        var el=els[i];
                        var t=(el.tagName||'').toLowerCase();
                        if(t==='video')vids.push(el);
                        if(t==='iframe')hasIframe=true;
                        if(el.shadowRoot)collect(el.shadowRoot);
                    }
                }catch(e){}
            }
            var fs=document.fullscreenElement||document.webkitFullscreenElement;
            if(fs){
                if((fs.tagName||'').toLowerCase()==='video')vids.push(fs);
                if((fs.tagName||'').toLowerCase()==='iframe')hasIframe=true;
                collect(fs);
            }
            collect(document);
            try{
                var iframes=document.querySelectorAll('iframe');
                for(var f=0;f<iframes.length&&f<8;f++){
                    try{if(iframes[f].contentDocument)collect(iframes[f].contentDocument);}catch(e){}
                }
            }catch(e){}
            var bestUrl='';
            for(var i=0;i<vids.length;i++){
                if(!vids[i].paused){bestUrl=pickFromVideo(vids[i]);if(bestUrl)break;}
            }
            if(!bestUrl){
                for(var i=0;i<vids.length;i++){
                    bestUrl=pickFromVideo(vids[i]);if(bestUrl)break;
                }
            }
            var perfUrl='';
            try{
                var entries=performance.getEntriesByType('resource');
                var bestStream='';
                var bestStreamScore=-99999;
                var bestVideo='';
                var bestVideoRank=-1;
                var bestVideoSize=-1;
                var seen={};
                function resRank(s){
                    s=String(s||'').toLowerCase();
                    if(/(?:^|[^\d])(2160|4k)(?:p|[^\d]|$)/i.test(s))return 2160;
                    if(/(?:^|[^\d])1440(?:p|[^\d]|$)/i.test(s))return 1440;
                    if(/(?:^|[^\d])1080(?:p|[^\d]|$)/i.test(s))return 1080;
                    if(/(?:^|[^\d])720(?:p|[^\d]|$)/i.test(s))return 720;
                    if(/(?:^|[^\d])540(?:p|[^\d]|$)/i.test(s))return 540;
                    if(/(?:^|[^\d])480(?:p|[^\d]|$)/i.test(s))return 480;
                    if(/(?:^|[^\d])360(?:p|[^\d]|$)/i.test(s))return 360;
                    if(/(?:^|[^\d])240(?:p|[^\d]|$)/i.test(s))return 240;
                    if(/(?:^|[^\d])144(?:p|[^\d]|$)/i.test(s))return 144;
                    return 0;
                }
                function masterScore(u){
                    var low=String(u||'').toLowerCase();
                    var p=low.split('?')[0].split('#')[0];
                    var sc=0;
                    if(/(?:^|\/)(master|main|manifest)(?:[._\/-]|$)/i.test(p))sc+=120;
                    if(/(?:^|[\/_-])(abr|auto|multi|all)(?:[._\/-]|$)/i.test(p))sc+=50;
                    if(/(?:^|\/)playlist(?:[._\/-]|$)/i.test(p))sc+=35;
                    if(/\.mpd$/i.test(p))sc+=30;
                    if(/(?:^|[\/_-])(audio|sound|sub|subs|subtitle|caption|vtt|a\d+|index-a\d*)(?:[._\/-]|$)/i.test(p))sc-=200;
                    if(/(chunklist|level_\d|variant|index-v\d|v\d+-a\d|_b\d{5,}|bw\d{5,}|prog_index|media-\d)/i.test(low))sc-=100;
                    if(/(?:^|[\/_-])(144|240|360|480|540|720|1080|1440|2160)p?(?:[._\/-]|$)/i.test(p))sc-=70;
                    if(/(?:^|[\/_-])(low|tiny|mobile|small)(?:[._\/-]|$)/i.test(p))sc-=50;
                    sc-=p.split('/').length*2;
                    return sc;
                }
                for(var i=0;i<entries.length;i++){
                    var en=entries[i];
                    if(cutoffMs>0 && en && (performance.timeOrigin+en.startTime)<cutoffMs-1500)continue;
                    var u=direct(en&&en.name);
                    if(!u||seen[u])continue;
                    seen[u]=1;
                    var low=u.toLowerCase();var path=low.split('?')[0].split('#')[0];
                    if(/\.(ts|m4s|cmfv|cmfa|vtt|srt|jpg|jpeg|png|webp|gif|js|css|json)$/i.test(path))continue;
                    if(/googlevideo\.com\/videoplayback/i.test(low)&&/[?&]range=/i.test(low))continue;
                    if(/\.(m3u8|mpd)$/i.test(path)||/[?&](format|ext|type)=(m3u8|hls|mpd|dash)\b/i.test(low)){
                        var s=masterScore(u);
                        if(s>=bestStreamScore){bestStreamScore=s;bestStream=u;}
                        continue;
                    }
                    if(/\.(mp4|m4v|webm|mkv|mov)$/i.test(path)||en.initiatorType==='video'){
                        var r=resRank(u);var sz=en.transferSize||en.encodedBodySize||0;
                        if(r>bestVideoRank||(r===bestVideoRank&&sz>=bestVideoSize)){bestVideoRank=r;bestVideoSize=sz;bestVideo=u;}
                    }
                }
                perfUrl=bestStream||bestVideo;
            }catch(e){}
            var metaUrl='';
            var mt=document.querySelector('meta[property="og:video"],meta[property="og:video:url"],meta[property="og:video:secure_url"],meta[name="twitter:player:stream"]');
            if(mt)metaUrl=direct(mt.getAttribute('content')||'');
            return JSON.stringify({
                url:bestUrl,
                perf:perfUrl,
                meta:metaUrl,
                hasMedia:(vids.length>0||hasIframe),
                title:document.title||''
            });
        }catch(e){return '';}})();"""

        wv.evaluateJavascript(fsInspectJs) { raw ->
            if (token != customViewToken) return@evaluateJavascript
            var url = ""
            var perf = ""
            var meta = ""
            var hasMedia = false
            var title = tab.title
            try {
                val decoded = if (raw != null) JSONTokener(raw).nextValue() as? String else null
                if (!decoded.isNullOrEmpty()) {
                    val o = JSONObject(decoded)
                    url = o.optString("url", "")
                    perf = o.optString("perf", "")
                    meta = o.optString("meta", "")
                    hasMedia = o.optBoolean("hasMedia", false)
                    title = o.optString("title", title).ifBlank { tab.title }
                }
            } catch (_: Exception) {}

            val sniffedUrl = sniffedBest(wv).orEmpty()
            val bestStreamCandidate = listOf(sniffedUrl, perf, url)
                .filter { it.startsWith("http") && MediaFinder.classifyUrl(it) == "stream" }
                .filter {
                    url.isEmpty() || MediaFinder.classifyUrl(url) != "stream" ||
                        it == url || sameStreamFamily(url, it)
                }
                .maxByOrNull { streamMasterScore(it) }
                .orEmpty()
            val candidate = when {
                // O video que esta tocando na pagina e a verdade: manifesto
                // capturado na rede so substitui quando o direto tambem e
                // manifesto (variante de qualidade) ou nao existe. Antes,
                // um manifesto do video anterior vencia o video atual.
                url.startsWith("http") && MediaFinder.classifyUrl(url) != "stream" -> url
                bestStreamCandidate.isNotEmpty() -> bestStreamCandidate
                url.startsWith("http") -> url
                sniffedUrl.startsWith("http") -> sniffedUrl
                perf.startsWith("http") -> perf
                hasMedia && meta.startsWith("http") -> meta
                else -> ""
            }
            if (candidate.isNotEmpty()) {
                handOffToPlayer(candidate, title)
            } else if (hasMedia) {
                viewModelScope.launch {
                    delay(260L)
                    if (token != customViewToken) return@launch
                    val late = sniffedBest(wv).orEmpty()
                    if (late.startsWith("http")) {
                        handOffToPlayer(late, title)
                    } else {
                        fallbackToWebFullscreen()
                    }
                }
            } else {
                fallbackToWebFullscreen()
            }
        }
    }

    fun startYouTubeDownload(pageUrl: String) {
        val wv = activeWebView()
        if (wv == null) {
            val directId = Tube.videoId(pageUrl)
            if (directId == null) {
                _toastEvents.tryEmit(Lang.t("আগে কোনো ইউটিউব ভিডিও খুলুন"))
                return
            }
            val cleanTitle = activeHolder()?.title.orEmpty().replace(" - YouTube", "").trim()
            openInTube(canonicalYouTubeUrl(pageUrl, directId), directId, cleanTitle)
            return
        }

        val inspectJs = """(function(){try{
            var href=location.href||'';
            var canon=(document.querySelector('link[rel="canonical"]')||{}).href||'';
            var meta=(document.querySelector('meta[itemprop="videoId"]')||{}).content||'';
            var vid='';
            var title='';
            var mp=document.getElementById('movie_player');
            var pr=null;
            if(mp&&mp.getPlayerResponse){try{pr=mp.getPlayerResponse();}catch(e){}}
            if((!pr||!pr.videoDetails)&&window.ytInitialPlayerResponse){pr=window.ytInitialPlayerResponse;}
            if(pr&&pr.videoDetails){
                if(pr.videoDetails.videoId)vid=String(pr.videoDetails.videoId);
                if(pr.videoDetails.title)title=String(pr.videoDetails.title);
            }
            if(!title){
                var mt=document.querySelector('meta[name="title"]');
                title=(mt&&mt.content)||document.title||'';
            }
            return JSON.stringify({href:href,canon:canon,meta:meta,vid:vid,title:title});
        }catch(e){return '';}})();"""

        wv.evaluateJavascript(inspectJs) { raw ->
            var href = wv.url.orEmpty().ifEmpty { pageUrl }
            var canon = ""
            var meta = ""
            var vid = ""
            var videoTitle = ""
            try {
                val decoded = if (raw != null) JSONTokener(raw).nextValue() as? String else null
                if (!decoded.isNullOrEmpty()) {
                    val o = JSONObject(decoded)
                    href = o.optString("href", href).ifEmpty { href }
                    canon = o.optString("canon", "")
                    meta = o.optString("meta", "")
                    vid = o.optString("vid", "")
                    videoTitle = o.optString("title", "")
                }
            } catch (_: Exception) {
            }

            val holder = activeHolder()
            if (holder != null && isRealPage(href) && href != holder.url) {
                holder.url = href
                if (videoTitle.isNotBlank()) holder.title = videoTitle
                publishTabs()
            }

            val id = Tube.videoId(href)
                ?: Tube.videoId(pageUrl)
                ?: Tube.videoId(canon)
                ?: vid.takeIf { Tube.isBareId(it) }
                ?: meta.takeIf { Tube.isBareId(it) }

            if (id == null) {
                _toastEvents.tryEmit(Lang.t("আগে কোনো ইউটিউব ভিডিও খুলুন"))
                return@evaluateJavascript
            }

            val cleanTitle = videoTitle
                .replace(" - YouTube", "")
                .trim()
                .ifEmpty { holder?.title?.replace(" - YouTube", "")?.trim().orEmpty() }

            openInTube(canonicalYouTubeUrl(href, id), id, cleanTitle)
        }
    }

    private fun canonicalYouTubeUrl(rawUrl: String, videoId: String): String {
        val rawId = Tube.videoId(rawUrl)
        if (rawId == videoId && (rawUrl.contains("/watch") || rawUrl.contains("/shorts/"))) {
            return rawUrl
        }
        return if (rawUrl.contains("/shorts/")) {
            "https://m.youtube.com/shorts/$videoId"
        } else {
            "https://m.youtube.com/watch?v=$videoId"
        }
    }

    private fun openInTube(videoUrl: String, videoId: String, title: String) {
        val idx = tubeAppIndex()
        if (idx >= 0) {
            if (!launchTubePopup(idx, videoUrl, title)) {
                _toastEvents.tryEmit(Lang.t("Tube অ্যাপ খোলা যায়নি"))
                _tubePicker.value = TubePickerData(
                    pageUrl = videoUrl,
                    videoId = videoId,
                    fileName = title
                )
            }
        } else {
            _tubePicker.value = TubePickerData(
                pageUrl = videoUrl,
                videoId = videoId,
                fileName = title
            )
        }
    }

    private fun launchTubePopup(idx: Int, videoUrl: String, title: String): Boolean {
        val pkg = TUBE_PKGS[idx]
        val pm = appCtx.packageManager
        val candidates = buildList {
            // Cryndal Tube uses ACTION_SEND (text/plain) for its Share-Over-App floating download popup
            add(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, videoUrl)
                    if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            add(
                Intent(TUBE_ACTIONS[idx]).apply {
                    setPackage(pkg)
                    putExtra("url", videoUrl)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            add(
                Intent(Intent.ACTION_VIEW, Uri.parse(videoUrl)).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            pm.getLaunchIntentForPackage(pkg)?.apply {
                putExtra("url", videoUrl)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }?.let { add(it) }
        }

        for (intent in candidates) {
            try {
                if (intent.resolveActivity(pm) != null) {
                    appCtx.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
            }
        }
        return false
    }

    fun isTubeHelperInstalled(): Boolean = tubeAppIndex() >= 0

    private fun tubeAppIndex(): Int {
        for (i in TUBE_PKGS.indices) {
            try {
                appCtx.packageManager.getPackageInfo(TUBE_PKGS[i], 0)
                return i
            } catch (_: Exception) {
            }
        }
        return -1
    }

    private fun isWebOnlyVideoHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (Tube.isYouTube(url)) return true
        val host = try {
            Uri.parse(url).host?.lowercase(Locale.US).orEmpty()
        } catch (_: Exception) {
            ""
        }
        return host == "netflix.com" || host.endsWith(".netflix.com")
    }

    private fun isWebOnlyStreamOrHost(url: String?): Boolean {
        if (isWebOnlyVideoHost(url)) return true
        val host = try {
            Uri.parse(url).host?.lowercase(Locale.US).orEmpty()
        } catch (_: Exception) {
            ""
        }
        // googlevideo.com NÃO é web-only: embeds tipo Blogger servem o
        // episódio por ele e o player nativo reproduz. Só a página do
        // YouTube em si fica na web (isWebOnlyVideoHost). Netflix é DRM.
        return host == "nflxvideo.net" || host.endsWith(".nflxvideo.net") ||
            host == "nflxso.net" || host.endsWith(".nflxso.net")
    }

    fun launchOrDownloadTubeHelper(pageUrl: String, title: String = "") {
        val idx = tubeAppIndex()
        if (idx >= 0) {
            _tubePicker.value = null
            _tubeInstallPhase.value = TubeInstallPhase.Idle
            if (!launchTubePopup(idx, pageUrl, title)) {
                _toastEvents.tryEmit(Lang.t("Tube অ্যাপ খোলা যায়নি"))
            }
        } else {
            startTubeInstall()
        }
    }

    fun startTubeInstall() {
        if (tubeDownloadJob?.isActive == true) return
        _tubeInstallPhase.value = TubeInstallPhase.Fetching
        tubeDownloadJob = viewModelScope.launch {
            val release = withContext(Dispatchers.IO) {
                TubeInstaller.resolveLatestRelease()
            }
            if (release == null) {
                _tubeInstallPhase.value = TubeInstallPhase.Error(
                    Lang.t("ক্রিন্ডাল টিউব ডাউনলোড করা যায়নি।")
                )
                return@launch
            }
            _tubeInstallPhase.value = TubeInstallPhase.Downloading(
                version = release.version,
                downloadedBytes = 0L,
                totalBytes = -1L
            )
            val apkFile = withContext(Dispatchers.IO) {
                TubeInstaller.downloadApk(
                    context = appCtx,
                    apkUrl = release.apkUrl,
                    isCancelled = { !coroutineContext.isActive },
                    onProgress = { downloaded, total ->
                        _tubeInstallPhase.value = TubeInstallPhase.Downloading(
                            version = release.version,
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    }
                )
            }
            if (!isActive) return@launch
            if (apkFile == null) {
                _tubeInstallPhase.value = TubeInstallPhase.Error(
                    Lang.t("ক্রিন্ডাল টিউব ডাউনলোড করা যায়নি।")
                )
                return@launch
            }
            ApkProvider.shared = apkFile
            val installUri = Uri.parse("content://${ApkProvider.AUTHORITY}/hyper-tube.apk")
            _tubeInstallPhase.value = TubeInstallPhase.ReadyToInstall(
                version = release.version,
                apkUri = installUri.toString()
            )
            _apkInstallEvents.tryEmit(installUri)
        }
    }

    fun relaunchTubeApkInstall(apkUriString: String) {
        try {
            val file = File(appCtx.cacheDir, "hyper-tube-latest.apk")
            if (file.exists()) {
                ApkProvider.shared = file
                _apkInstallEvents.tryEmit(Uri.parse(apkUriString))
            } else {
                startTubeInstall()
            }
        } catch (_: Exception) {
            startTubeInstall()
        }
    }

    fun handleBlobOrDataDownload(webView: WebView, url: String, cd: String?, mime: String?) {
        val suggested = Downloader.fileName(url, cd, mime)
        if (url.startsWith("data:", ignoreCase = true)) {
            Downloader.saveDataUrl(appCtx, url, suggested, mime)
            return
        }
        val js = """
            (function(){
              try {
                fetch(${JSONObject.quote(url)})
                  .then(function(r){ return r.blob(); })
                  .then(function(b){
                    var rd = new FileReader();
                    rd.onloadend = function(){
                      if (window.BBBlob && rd.result) {
                        window.BBBlob.onData(String(rd.result), ${JSONObject.quote(suggested)}, String(b.type || ${JSONObject.quote(mime.orEmpty())}));
                      }
                    };
                    rd.readAsDataURL(b);
                  })
                  .catch(function(){
                    if (window.BBBlob) window.BBBlob.onFail();
                  });
              } catch(e) {
                if (window.BBBlob) window.BBBlob.onFail();
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun askDownload(url: String, ua: String?, cd: String?, mime: String?, length: Long) {
        if (url.startsWith("data:", ignoreCase = true)) {
            Downloader.saveDataUrl(appCtx, url, Downloader.fileName(url, cd, mime), mime)
            return
        }
        if (url.startsWith("blob:", ignoreCase = true)) {
            activeWebView()?.let { wv ->
                handleBlobOrDataDownload(wv, url, cd, mime)
            } ?: _toastEvents.tryEmit(Lang.t("নেটওয়ার্ক সমস্যা, ফাইলটা নামানো যায়নি"))
            return
        }
        val folder = DownloadFolder.current(appCtx)
        if (prefs.getBoolean("confirm_download", true) || !DownloadFolder.hasChosen(folder)) {
            _downloadConfirm.value = DownloadConfirmData(
                url, ua, cd, mime, length,
                Downloader.fileName(url, cd, mime),
                folder
            )
            return
        }
        startDownloadChecked(url, ua, cd, mime, length, folder)
    }

    fun confirmDownload(folder: String) {
        val data = _downloadConfirm.value ?: return
        if (!DownloadFolder.hasChosen(folder)) return
        _downloadConfirm.value = null
        pendingDownloadFolder = DownloadFolder.normalize(folder)
        startDownloadChecked(data.url, data.ua, data.cd, data.mime, data.length, pendingDownloadFolder)
    }

    fun dismissDownloadConfirm() {
        _downloadConfirm.value = null
        pendingPageUrl = null
    }

    private fun startDownloadChecked(url: String, ua: String?, cd: String?, mime: String?, length: Long, folder: String) {
        if (!DownloadFolder.hasChosen(folder)) {
            _downloadConfirm.value = DownloadConfirmData(
                url, ua, cd, mime, length,
                Downloader.fileName(url, cd, mime),
                ""
            )
            return
        }
        // Notificação é opcional: sem permissão o download começa igual,
        // só sem aviso na barra. Só o armazenamento legado bloqueia.
        if (!hasStoragePermissionForLegacyDownload()) {
            pendingDownloadFolder = folder
            _permissionEvents.tryEmit(PendingDownloadPerm(url, ua, cd, mime, length))
            return
        }
        proceedDownload(url, ua, cd, mime, length, folder)
    }

    private var pendingDownloadFolder: String = ""

    // Página de origem quando o download é um "baixar novamente" da lista:
    // sem isso o registro novo herdaria a página aberta na hora, errada.
    private var pendingPageUrl: String? = null

    fun redownloadRecord(record: DownloadRecord) {
        if (!record.sourceUrl.startsWith("http", ignoreCase = true)) return
        pendingPageUrl = record.pageUrl.ifEmpty { null }
        askDownload(
            record.sourceUrl, null,
            "attachment; filename=\"${record.name.replace("\"", "")}\"",
            record.mime.ifEmpty { null }, record.size
        )
    }

    fun proceedDownload(url: String, ua: String?, cd: String?, mime: String?, length: Long, folder: String = pendingDownloadFolder) {
        if (!DownloadFolder.hasChosen(folder)) return
        try {
            val pref = prefs.getString("dlmgr", "builtin") ?: "builtin"
            val apps = DownloadApps.list(appCtx, url, mime)
            if (pref == "builtin" || pref == "internal" || apps.isEmpty()) {
                Downloader.start(appCtx, url, ua, cd, mime, length, pendingPageUrl ?: activeHolder()?.url, folder)
                pendingPageUrl = null
                return
            }
            if (pref != "ask") {
                if (DownloadApps.open(appCtx, pref, url, mime)) {
                    pendingPageUrl = null
                    return
                }
            }
            _downloadPicker.value = DownloadPickerData(url, ua, cd, mime, length, apps)
        } catch (e: Throwable) {
            CrashLog.record(appCtx, "download-confirmar", e)
            _toastEvents.tryEmit("Não foi possível iniciar o download. Tente de novo.")
        }
    }


    fun togglePauseDownload(id: String) {
        Downloader.togglePause(appCtx, id)
    }

    fun cancelDownload(id: String) {
        Downloader.cancel(appCtx, id)
    }

    fun removeDownloadRecord(record: DownloadRecord) {
        PrefsStore.removeDownloadRecord(appCtx, record)
    }

    fun chooseDownloadTarget(data: DownloadPickerData, pkg: String?) {
        _downloadPicker.value = null
        if (pkg == null) {
            Downloader.start(appCtx, data.url, data.ua, data.cd, data.mime, data.length, pendingPageUrl ?: activeHolder()?.url, pendingDownloadFolder)
        } else {
            DownloadApps.open(appCtx, pkg, data.url, data.mime)
        }
        pendingPageUrl = null
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            appCtx, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasStoragePermissionForLegacyDownload(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) return true
        return ContextCompat.checkSelfPermission(
            appCtx, Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun mediaMime(url: String?, kind: String?): String {
        val u = url?.lowercase(Locale.US).orEmpty().substringBefore('?').substringBefore('#')
        return when {
            u.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            u.endsWith(".mpd") -> "application/dash+xml"
            u.endsWith(".mp4") || u.endsWith(".m4v") -> "video/mp4"
            u.endsWith(".webm") -> "video/webm"
            u.endsWith(".mkv") -> "video/x-matroska"
            u.endsWith(".mov") -> "video/quicktime"
            u.endsWith(".3gp") -> "video/3gpp"
            u.endsWith(".mp3") -> "audio/mpeg"
            u.endsWith(".m4a") -> "audio/mp4"
            u.endsWith(".aac") -> "audio/aac"
            u.endsWith(".ogg") || u.endsWith(".opus") -> "audio/ogg"
            u.endsWith(".wav") -> "audio/wav"
            u.endsWith(".flac") -> "audio/flac"
            u.endsWith(".jpg") || u.endsWith(".jpeg") -> "image/jpeg"
            u.endsWith(".png") -> "image/png"
            u.endsWith(".webp") -> "image/webp"
            u.endsWith(".gif") -> "image/gif"
            u.endsWith(".avif") -> "image/avif"
            u.endsWith(".bmp") -> "image/bmp"
            u.endsWith(".pdf") -> "application/pdf"
            u.endsWith(".zip") -> "application/zip"
            u.endsWith(".apk") -> "application/vnd.android.package-archive"
            kind == "audio" -> "audio/*"
            kind == "photo" || kind == "image" -> "image/*"
            kind == "file" -> "application/octet-stream"
            else -> "video/*"
        }
    }

    // ATENCAO: chamado de shouldInterceptRequest e de @JavascriptInterface,
    // que rodam FORA da thread principal. Nunca chamar metodo da WebView
    // aqui (view.url, view.settings...): a URL da pagina vem por parametro.
    private fun noteMedia(
        view: WebView?,
        url: String?,
        headers: Map<String, String>? = null,
        pageUrl: String? = null
    ) {
        if (view == null || url == null) return
        val pageRef = pageUrl?.takeIf { it.startsWith("http") }
            ?: headers?.get("Referer") ?: headers?.get("referer") ?: ""
        val u = url.substringBefore('#')
        val low = u.lowercase(Locale.US)
        val path = low.substringBefore('?')
        if (path.endsWith(".ts") || path.endsWith(".m4s") || path.endsWith(".cmfv") || path.endsWith(".cmfa")) {
            VideoHunter.noteLayer(pageRef, "segmento visto, manifesto procurado")
            return
        }
        if ("googlevideo.com/videoplayback" in low && ("&range=" in low || "?range=" in low)) return
        val kind = MediaFinder.classifyUrl(u)
        val isPlayableMedia = kind == "video" || kind == "stream" || kind == "audio"
        if (!isPlayableMedia && MEDIA_EXT.none { path.endsWith(it) }) return
        if (!headers.isNullOrEmpty()) {
            val ref = headers["Referer"] ?: headers["referer"].orEmpty()
            val org = headers["Origin"] ?: headers["origin"].orEmpty()
            val ua = headers["User-Agent"] ?: headers["user-agent"].orEmpty()
            if (ref.isNotEmpty() || org.isNotEmpty() || ua.isNotEmpty()) {
                synchronized(sniffedMeta) {
                    if (sniffedMeta.size > 160) {
                        val firstKey = sniffedMeta.keys.firstOrNull()
                        if (firstKey != null) sniffedMeta.remove(firstKey)
                    }
                    sniffedMeta[u] = MediaRequestMeta(referer = ref, origin = org, userAgent = ua)
                }
            }
        }
        VideoHunter.record(u, "rede", pageRef)
        synchronized(sniffed) {
            val map = sniffed.getOrPut(view) { LinkedHashMap() }
            map.remove(u)
            map[u] = System.currentTimeMillis()
            while (map.size > 40) {
                val first = map.keys.firstOrNull { k ->
                    val kp = k.lowercase(Locale.US).substringBefore('?')
                    !kp.endsWith(".m3u8") && !kp.endsWith(".mpd")
                } ?: map.keys.firstOrNull() ?: break
                map.remove(first)
            }
        }
    }

    private fun clearSniffed(view: WebView?, keepRecentMs: Long = 0L) {
        if (view == null) return
        synchronized(sniffed) {
            val map = sniffed[view] ?: return
            if (keepRecentMs <= 0L) {
                map.clear()
            } else {
                val cutoff = System.currentTimeMillis() - keepRecentMs
                map.entries.removeAll { it.value < cutoff }
            }
        }
    }

    private fun sniffedList(view: WebView?): List<String> {
        if (view == null) return emptyList()
        synchronized(sniffed) {
            val map = sniffed[view] ?: return emptyList()
            return map.keys.toList().asReversed()
        }
    }

    private fun mediaQualityRank(raw: String?): Int {
        val s = raw.orEmpty().lowercase(Locale.US)
        return when {
            Regex("(?:^|[^\\d])(2160|4k)(?:p|[^\\d]|$)").containsMatchIn(s) -> 2160
            Regex("(?:^|[^\\d])1440(?:p|[^\\d]|$)").containsMatchIn(s) -> 1440
            Regex("(?:^|[^\\d])1080(?:p|[^\\d]|$)").containsMatchIn(s) -> 1080
            Regex("(?:^|[^\\d])720(?:p|[^\\d]|$)").containsMatchIn(s) -> 720
            Regex("(?:^|[^\\d])540(?:p|[^\\d]|$)").containsMatchIn(s) -> 540
            Regex("(?:^|[^\\d])480(?:p|[^\\d]|$)").containsMatchIn(s) -> 480
            Regex("(?:^|[^\\d])360(?:p|[^\\d]|$)").containsMatchIn(s) -> 360
            Regex("(?:^|[^\\d])240(?:p|[^\\d]|$)").containsMatchIn(s) -> 240
            Regex("(?:^|[^\\d])144(?:p|[^\\d]|$)").containsMatchIn(s) -> 144
            else -> 0
        }
    }

    private fun streamMasterScore(url: String): Int {
        val low = url.lowercase(Locale.US)
        val path = low.substringBefore('?').substringBefore('#')
        var score = 0
        if (Regex("(?:^|/)(master|main|manifest)(?:[._/-]|$)").containsMatchIn(path)) score += 120
        if (Regex("(?:^|[/_-])(abr|auto|multi|all)(?:[._/-]|$)").containsMatchIn(path)) score += 50
        if (Regex("(?:^|/)playlist(?:[._/-]|$)").containsMatchIn(path)) score += 35
        if (path.endsWith(".mpd")) score += 30
        if (Regex("(?:^|[/_-])(audio|sound|sub|subs|subtitle|caption|vtt|a\\d+|index-a\\d*)(?:[._/-]|$)").containsMatchIn(path)) {
            score -= 200
        }
        if (Regex("(chunklist|level_\\d|variant|index-v\\d|v\\d+-a\\d|_b\\d{5,}|bw\\d{5,}|prog_index|media-\\d)").containsMatchIn(low)) {
            score -= 100
        }
        if (Regex("(?:^|[/_-])(144|240|360|480|540|720|1080|1440|2160)p?(?:[._/-]|$)").containsMatchIn(path)) {
            score -= 70
        }
        if (Regex("(?:^|[/_-])(low|tiny|mobile|small)(?:[._/-]|$)").containsMatchIn(path)) {
            score -= 50
        }
        score -= path.count { it == '/' } * 2
        return score
    }

    private fun buildQualitiesJsonFromTube(streams: List<com.cryndal.browser.media.TubeStream>): String {
        if (streams.size <= 1) return ""
        val arr = JSONArray()
        for (s in streams) {
            if (!s.url.startsWith("http")) continue
            arr.put(JSONObject().apply {
                put("label", s.quality)
                put("detail", s.sizeText)
                put("url", s.url)
                put("audioUrl", s.audioUrl)
                put("height", mediaQualityRank(s.quality))
                put("agent", Tube.uaForUrl(s.url))
            })
        }
        return if (arr.length() > 1) arr.toString() else ""
    }

    private fun buildSiblingQualitiesJson(selectedUrl: String, allSniffed: List<String>): String {
        val selHost = try { Uri.parse(selectedUrl).host } catch (_: Exception) { null } ?: return ""
        val selRank = mediaQualityRank(selectedUrl)
        if (selRank == 0) return ""
        val candidates = allSniffed.filter { u ->
            if (!u.startsWith("http")) return@filter false
            if (MediaFinder.classifyUrl(u) != "video") return@filter false
            val h = try { Uri.parse(u).host } catch (_: Exception) { null }
            h != null && h.equals(selHost, ignoreCase = true) && mediaQualityRank(u) > 0 &&
                sameStreamFamily(selectedUrl, u)
        }.distinctBy { mediaQualityRank(it) }
            .sortedByDescending { mediaQualityRank(it) }
        if (candidates.size <= 1) return ""
        val arr = JSONArray()
        for (u in candidates) {
            val h = mediaQualityRank(u)
            arr.put(JSONObject().apply {
                put("label", if (h >= 2160) "4K (${h}p)" else "${h}p")
                put("detail", "")
                put("url", u)
                put("audioUrl", "")
                put("height", h)
                put("agent", "")
            })
        }
        return if (arr.length() > 1) arr.toString() else ""
    }

    // Manifesto mestre so substitui variante do MESMO video: mesmo
    // diretorio ou trecho longo de caminho em comum. Mesmo host nao
    // basta, senao o mestre do video anterior troca o video atual.
    private fun sameStreamFamily(a: String, b: String): Boolean {
        fun parts(u: String): List<String> = try {
            Uri.parse(u).pathSegments.orEmpty().map { it.lowercase(Locale.US) }
        } catch (_: Exception) {
            emptyList()
        }
        val pa = parts(a)
        val pb = parts(b)
        if (pa.isEmpty() || pb.isEmpty()) return false
        val dirA = pa.dropLast(1)
        val dirB = pb.dropLast(1)
        if (dirA.isNotEmpty() && dirA == dirB) return true
        val common = pa.toSet().intersect(pb.toSet())
        return common.any { seg ->
            seg.length >= 8 && seg.any { it.isDigit() } &&
                seg !in setOf("playlist", "manifest", "master.m3u8", "index.m3u8")
        }
    }

    private fun sniffedBest(view: WebView?): String? {
        // Chronological (oldest first) so ties favor the master playlist loaded before child variants
        val chrono = sniffedList(view).asReversed()
        val streams = chrono.filter { u ->
            MediaFinder.classifyUrl(u) == "stream"
        }
        if (streams.isNotEmpty()) {
            var best = streams.first()
            var bestScore = streamMasterScore(best)
            for (i in 1 until streams.size) {
                val u = streams[i]
                val s = streamMasterScore(u)
                if (s >= bestScore) {
                    best = u
                    bestScore = s
                }
            }
            return best
        }
        val videos = chrono.filter { u ->
            val low = u.lowercase(Locale.US)
            if ("googlevideo.com/videoplayback" in low) return@filter false
            MediaFinder.classifyUrl(u) == "video"
        }
        if (videos.isEmpty()) return null
        // Pick highest resolution hint, preferring most recent on tie
        return videos.asReversed().maxByOrNull { mediaQualityRank(it) }
    }

    private fun syncYouTubeTheme() {
        try {
            val cm = CookieManager.getInstance()
            val cur = cm.getCookie("https://m.youtube.com").orEmpty()
            val f6 = if (themeHex.isDark) "400" else "800"
            if ("f6=$f6" in cur) return
            cm.setCookie("https://m.youtube.com", "PREF=f6=$f6; domain=.youtube.com; path=/; Secure")
            cm.setCookie("https://www.youtube.com", "PREF=f6=$f6; domain=.youtube.com; path=/; Secure")
            cm.flush()
        } catch (_: Exception) {
        }
    }

    // ---- Updates & Network Check ----

    fun checkUpdates(manual: Boolean) {
        // Hyper: upstream Cryndal update checker disabled.
        _knownUpdate.value = null
        _updatePrompt.value = null
        lastUpdateShown = null
    }

    fun openUpdatePromptFromPill() {
        _knownUpdate.value = null
        _updatePrompt.value = null
    }

    fun runNetworkCheck() {
        val wvVer = try {
            appCtx.packageManager.getPackageInfo("com.google.android.webview", 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
        val head = "Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT}\nWebView $wvVer\n\n"
        _networkCheckText.value = head + Lang.t("দেখা হচ্ছে…")
        val urls = arrayOf("https://www.google.com/", "https://www.prothomalo.com/", "http://example.com/")
        viewModelScope.launch(Dispatchers.IO) {
            val sb = StringBuilder(head)
            for (u in urls) {
                sb.append(probeUrl(u)).append("\n")
                _networkCheckText.value = sb.toString()
            }
        }
    }

    private fun probeUrl(url: String): String {
        var cn: HttpURLConnection? = null
        return try {
            cn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", uaMobile.ifEmpty { "HyperBrowser" })
            }
            "$url  →  ${cn.responseCode}"
        } catch (e: Exception) {
            val m = e.message?.take(70).orEmpty()
            "$url  →  ${e.javaClass.simpleName}${if (m.isEmpty()) "" else ": $m"}"
        } finally {
            cn?.disconnect()
        }
    }

    fun shareCurrentPage(context: Context, targetUrl: String? = null) {
        val u = targetUrl ?: activeHolder()?.url
        if (!isRealPage(u) && targetUrl == null) {
            _toastEvents.tryEmit(Lang.t("এই পেজের লিংক নেই"))
            return
        }
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, u.orEmpty())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(i, Lang.t("শেয়ার করুন")))
        } catch (_: Exception) {
            _toastEvents.tryEmit(Lang.t("শেয়ার করা যায়নি"))
        }
    }

    fun buildApkInstallIntent(apkUri: Uri): Intent? {
        return try {
            var installUri = apkUri
            if ("content" == apkUri.scheme && apkUri.authority != ApkProvider.AUTHORITY) {
                val tmp = File(appCtx.cacheDir, "hyper-update.apk")
                appCtx.contentResolver.openInputStream(apkUri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                ApkProvider.shared = tmp
                installUri = Uri.parse("content://${ApkProvider.AUTHORITY}/update.apk")
            }
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(installUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---- JS Bridges ----

    private inner class HomeBridge(private val page: WebView) {
        private fun onHome(): Boolean = isHomeUrl(page.url)

        @JavascriptInterface
        fun add() {
            viewModelScope.launch(Dispatchers.Main) {
                if (onHome()) openSiteEditor(forHomeAdd = true)
            }
        }

        @JavascriptInterface
        fun edit(url: String?) {
            viewModelScope.launch(Dispatchers.Main) {
                if (!onHome() || url == null) return@launch
                val s = _sites.value.firstOrNull { it.url == url } ?: SavedSite(prettyUrl(url), url)
                openSiteEditor(forHomeAdd = false, site = s)
            }
        }

        @JavascriptInterface
        fun remove(url: String?) {
            viewModelScope.launch(Dispatchers.Main) {
                if (onHome() && url != null) removeSite(url)
            }
        }

        @JavascriptInterface
        fun order(json: String?) {
            viewModelScope.launch(Dispatchers.Main) {
                if (onHome() && json != null) saveSiteOrder(json)
            }
        }
    }

    private inner class CredsBridge(private val page: WebView) {
        @JavascriptInterface
        fun offer(user: String?, pass: String?) {
            if (!prefs.getBoolean("savecreds", true)) return
            val p = pass ?: return
            if (p.isEmpty() || p.length > 200) return
            viewModelScope.launch(Dispatchers.Main) {
                val host = Creds.hostOf(page.url) ?: return@launch
                val u = user?.trim().orEmpty()
                val existing = Creds.find(appCtx, host)
                if (existing != null && existing.user == u && existing.pass == p) return@launch
                _saveCredPrompt.value = AutofillPrompt(host, u, p)
            }
        }

        @JavascriptInterface
        fun login() {
            viewModelScope.launch(Dispatchers.Main) {
                val url = page.url ?: return@launch
                val host = Creds.hostOf(url) ?: return@launch
                val entry = Creds.find(appCtx, host) ?: return@launch
                if (activeWebView() == page) {
                    lastAutoHost = host
                    _autofillPrompt.value = AutofillPrompt(entry.host, entry.user, entry.pass)
                }
            }
        }
    }

    private inner class PlayerBridge(private val page: WebView) {
        @JavascriptInterface
        fun report(url: String?, source: String?, pageUrl: String?) {
            val src = source.orEmpty()
            // Thread do JS: page.url/page.settings aqui derrubam o app.
            val pageRef = pageUrl?.takeIf { it.startsWith("http") }
                ?: activeHolder()?.url.orEmpty()
            if (src.startsWith("mediasource:") || src.startsWith("blob:")) {
                VideoHunter.noteLayer(pageRef, "$src sem endereço direto")
                return
            }
            val found = VideoHunter.record(url, src.ifBlank { "dom" }, pageRef) ?: return
            noteMedia(page, found.url, mapOf(
                "Referer" to pageRef,
                "Origin" to (originKeyOf(pageRef) ?: ""),
                "User-Agent" to uaMobile
            ), pageRef)
        }

        @JavascriptInterface
        fun drm(pageUrl: String?) {
            VideoHunter.noteDrm(pageUrl ?: activeHolder()?.url.orEmpty())
        }

        @JavascriptInterface
        fun open(url: String?, title: String?): Boolean {
            if (!prefs.getBoolean("video_player", true)) return false
            if (url == null) return false
            val currentPage = activeHolder()?.url
            if (isInlinePlaybackFallback(currentPage) ||
                isWebOnlyVideoHost(currentPage) ||
                isWebOnlyStreamOrHost(url)
            ) return false
            var u = url
            if (u.startsWith("blob:") || u.startsWith("mediasource:")) {
                u = sniffedBest(page) ?: sniffedBest(activeWebView()) ?: return false
            }
            if (!u.startsWith("https://") && !u.startsWith("http://")) return false
            val target = u
            val name = title.orEmpty()
            viewModelScope.launch(Dispatchers.Main) {
                openPlayer(target, name)
            }
            return true
        }
    }

    private inner class AdMarkBridge(private val page: WebView) {
        @JavascriptInterface
        fun onPicked(selector: String?) {
            val sel = selector?.trim().orEmpty()
            if (sel.isEmpty()) return
            viewModelScope.launch(Dispatchers.Main) {
                val host = try { Uri.parse(page.url).host?.lowercase(Locale.US) } catch (_: Exception) { null }
                    ?: return@launch
                _pendingAdRule.value = AdRuleCandidate(host, sel)
            }
        }
    }

    private inner class BlobDownloadBridge {
        @JavascriptInterface
        fun onData(dataUrl: String?, name: String?, mime: String?) {
            if (dataUrl.isNullOrEmpty()) return
            Downloader.saveDataUrl(appCtx, dataUrl, name, mime)
        }

        @JavascriptInterface
        fun onFail() {
            _toastEvents.tryEmit(Lang.t("নেটওয়ার্ক সমস্যা, ফাইলটা নামানো যায়নি"))
        }
    }

    // ---- Website Notifications ----

    private fun originKeyOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return null
            val port = uri.port
            if (port > 0 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
                "$scheme://$host:$port"
            } else {
                "$scheme://$host"
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun webNotifPermissionFor(origin: String?, tabId: String, isIncognito: Boolean): String {
        if (!prefs.getBoolean("web_notifications", true)) return "denied"
        if (origin.isNullOrBlank()) return "denied"
        return if (isIncognito) {
            incognitoNotifPerms["$tabId|$origin"] ?: "default"
        } else {
            prefs.getString("web_notif_perm_$origin", "default") ?: "default"
        }
    }

    private fun saveWebNotifPermission(origin: String, tabId: String, isIncognito: Boolean, status: String) {
        if (isIncognito) {
            incognitoNotifPerms["$tabId|$origin"] = status
        } else {
            prefs.edit().putString("web_notif_perm_$origin", status).apply()
        }
        _siteNotifVersion.update { it + 1 }
    }

    fun isSiteNotificationsAllowed(url: String, isIncognito: Boolean): Boolean {
        val origin = originKeyOf(url) ?: return false
        val tabId = activeHolder()?.id.orEmpty()
        return webNotifPermissionFor(origin, tabId, isIncognito) == "granted" && Notify.allowed(appCtx)
    }

    fun toggleSiteNotifications(url: String, isIncognito: Boolean) {
        val tab = activeHolder() ?: return
        val origin = originKeyOf(url) ?: return
        val currentlyAllowed = isSiteNotificationsAllowed(url, isIncognito)
        if (currentlyAllowed) {
            saveWebNotifPermission(origin, tab.id, isIncognito, "denied")
            _toastEvents.tryEmit(Lang.t("এই সাইটের নোটিফিকেশন বন্ধ করা হয়েছে"))
            return
        }
        if (!prefs.getBoolean("web_notifications", true)) {
            prefs.edit().putBoolean("web_notifications", true).apply()
        }
        if (Build.VERSION.SDK_INT >= 33 && !Notify.allowed(appCtx)) {
            pendingSiteNotifToggle = Triple(origin, tab.id, isIncognito)
            _webNotifPermissionEvents.tryEmit(Unit)
            return
        }
        saveWebNotifPermission(origin, tab.id, isIncognito, "granted")
        _toastEvents.tryEmit(Lang.t("এই সাইটের নোটিফিকেশন চালু হয়েছে"))
    }

    fun resolveWebNotificationPrompt(allow: Boolean) {
        val pending = _webNotificationPrompt.value ?: return
        _webNotificationPrompt.value = null
        if (!allow) {
            saveWebNotifPermission(pending.origin, pending.tabId, pending.isIncognito, "denied")
            deliverWebNotifPermissionJs(pending.tabId, pending.requestId, "denied")
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !Notify.allowed(appCtx)) {
            pendingWebNotifPromptAfterOsPerm = pending
            _webNotifPermissionEvents.tryEmit(Unit)
            return
        }
        saveWebNotifPermission(pending.origin, pending.tabId, pending.isIncognito, "granted")
        deliverWebNotifPermissionJs(pending.tabId, pending.requestId, "granted")
    }

    fun onSystemNotificationPermissionResult(granted: Boolean) {
        pendingWebNotifPromptAfterOsPerm?.let { pending ->
            pendingWebNotifPromptAfterOsPerm = null
            val status = if (granted) "granted" else "denied"
            saveWebNotifPermission(pending.origin, pending.tabId, pending.isIncognito, status)
            deliverWebNotifPermissionJs(pending.tabId, pending.requestId, status)
            if (!granted) {
                _toastEvents.tryEmit(Lang.t("নোটিফিকেশনের অনুমতি দেওয়া হয়নি"))
            }
        }
        pendingSiteNotifToggle?.let { (origin, tabId, isIncog) ->
            pendingSiteNotifToggle = null
            if (granted) {
                saveWebNotifPermission(origin, tabId, isIncog, "granted")
                _toastEvents.tryEmit(Lang.t("এই সাইটের নোটিফিকেশন চালু হয়েছে"))
            } else {
                _toastEvents.tryEmit(Lang.t("নোটিফিকেশনের অনুমতি দেওয়া হয়নি"))
            }
        }
    }

    private fun deliverWebNotifPermissionJs(tabId: String, requestId: String, status: String) {
        val wv = holders.firstOrNull { it.id == tabId }?.webView ?: return
        val qReq = JSONObject.quote(requestId)
        val qStat = JSONObject.quote(status)
        wv.post {
            wv.evaluateJavascript("window.__bbNotifyResolve&&window.__bbNotifyResolve($qReq,$qStat);", null)
        }
    }

    fun openFromNotification(url: String) {
        if (!isRealPage(url)) return
        val match = holders.firstOrNull { !it.isIncognito && it.url == url }
            ?: holders.firstOrNull { !it.isIncognito && originKeyOf(it.url) == originKeyOf(url) }
        if (match != null) {
            performSelectTab(match.id)
            if (match.url != url) {
                match.webView?.loadUrl(url)
            }
        } else {
            openTab(url, incognito = false)
        }
    }

    private inner class NotifyBridge(
        private val tab: TabHolder
    ) {
        @JavascriptInterface
        fun permission(): String {
            val origin = originKeyOf(tab.url)
            return webNotifPermissionFor(origin, tab.id, tab.isIncognito)
        }

        @JavascriptInterface
        fun requestPermission(requestId: String?) {
            val reqId = requestId.orEmpty()
            if (reqId.isEmpty()) return
            viewModelScope.launch(Dispatchers.Main) {
                val pageUrl = tab.webView?.url ?: tab.url
                val origin = originKeyOf(pageUrl)
                if (origin == null) {
                    deliverWebNotifPermissionJs(tab.id, reqId, "denied")
                    return@launch
                }
                val current = webNotifPermissionFor(origin, tab.id, tab.isIncognito)
                if (current == "granted" || current == "denied") {
                    deliverWebNotifPermissionJs(tab.id, reqId, current)
                    return@launch
                }
                // Notification spam right after the page opens, or with
                // pop-ups set to block, is denied quietly without a prompt.
                // Not saved: the user can still enable it per site.
                val pageHost = try { Uri.parse(pageUrl).host } catch (_: Exception) { null }
                val sinceCommit = System.currentTimeMillis() - tab.pageCommittedAtMs
                if (prefs.getBoolean("adblock", true) &&
                    (AdBlock.popupPolicy(prefs) == AdBlock.POPUP_BLOCK ||
                        AdBlock.isPopupBlockedForSite(pageHost) ||
                        (tab.pageCommittedAtMs > 0L && sinceCommit in 0..4000L))
                ) {
                    deliverWebNotifPermissionJs(tab.id, reqId, "denied")
                    return@launch
                }
                val host = try { Uri.parse(pageUrl).host.orEmpty() } catch (_: Exception) { origin }
                _webNotificationPrompt.value?.let { prev ->
                    deliverWebNotifPermissionJs(prev.tabId, prev.requestId, "denied")
                }
                _webNotificationPrompt.value = WebNotificationPermissionPrompt(
                    requestId = reqId,
                    origin = origin,
                    host = host.ifEmpty { origin },
                    pageUrl = pageUrl,
                    tabId = tab.id,
                    isIncognito = tab.isIncognito
                )
            }
        }

        @JavascriptInterface
        fun show(
            jsId: String?,
            title: String?,
            body: String?,
            tag: String?,
            @Suppress("UNUSED_PARAMETER") icon: String?
        ): Boolean {
            val id = jsId.orEmpty()
            val pageUrl = tab.url
            val origin = originKeyOf(pageUrl) ?: return false
            if (webNotifPermissionFor(origin, tab.id, tab.isIncognito) != "granted") return false
            val host = try { Uri.parse(pageUrl).host.orEmpty() } catch (_: Exception) { origin }
            return Notify.postWebNotification(
                context = appCtx,
                jsId = id,
                originHost = host.ifEmpty { origin },
                pageUrl = pageUrl,
                title = title.orEmpty(),
                body = body.orEmpty(),
                tag = tag.orEmpty()
            )
        }

        @JavascriptInterface
        fun close(jsId: String?) {
            val id = jsId.orEmpty()
            if (id.isEmpty()) return
            val host = try { Uri.parse(tab.url).host.orEmpty() } catch (_: Exception) { "" }
            Notify.cancelWebNotification(appCtx, host, id)
        }
    }

    private inner class TranslateBridge(private val view: WebView) {
        // Assíncrono de propósito: a chamada síncrona antiga segurava a thread
        // principal da página durante toda a requisição HTTP, congelando a
        // rolagem a cada lote quando o fetch da página era bloqueado.
        @JavascriptInterface
        fun getAsync(url: String?, id: Int) {
            viewModelScope.launch(Dispatchers.IO) {
                var body = ""
                if (url != null && url.startsWith("https://translate.googleapis.com/")) {
                    var cn: HttpURLConnection? = null
                    body = try {
                        cn = (URL(url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 8000
                            readTimeout = 12000
                            setRequestProperty(
                                "User-Agent",
                                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                            )
                        }
                        if (cn.responseCode != 200) "" else cn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    } catch (_: Exception) {
                        ""
                    } finally {
                        cn?.disconnect()
                    }
                }
                withContext(Dispatchers.Main) {
                    view.evaluateJavascript(
                        "window.__bbTrBridgeCb&&window.__bbTrBridgeCb($id,${JSONObject.quote(body)});",
                        null
                    )
                }
            }
        }
    }

    override fun onCleared() {
        autoScrollJob?.cancel()
        publishTabsJob?.cancel()
        undoBannerJob?.cancel()
        thumbJob?.cancel()
        suggestJob?.cancel()
        dismissPendingWebPrompts()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        holders.forEach { destroyWebView(it.webView, it.isIncognito) }
        holders.clear()
        super.onCleared()
    }
}

private class HyperWebView(context: Context) : WebView(context) {
    init {
        fitsSystemWindows = false
        setPadding(0, 0, 0, 0)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
    }

    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        return consumedPlatformInsets(insets)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        return consumedPlatformInsets(insets)
    }

    @Suppress("DEPRECATION")
    override fun fitSystemWindows(insets: Rect?): Boolean {
        setPadding(0, 0, 0, 0)
        return true
    }

    private fun consumedPlatformInsets(insets: WindowInsets): WindowInsets {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsets.CONSUMED
        } else {
            @Suppress("DEPRECATION")
            insets.consumeSystemWindowInsets()
        }
    }
}

/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * The MPL-2.0 also grants the rights of the GNU GPL, LGPL and AGPL
 * licences under its Secondary Licences terms. Distributed as is,
 * without warranty of any kind. Cryndal Software, the Cryndal name and
 * the Cryndal logo are trademarks of Cryndal Software.
 */

package com.cryndal.browser.ui.player

import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.TextureView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.CookieManager
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets as ComposeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.cryndal.browser.R
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.RefreshRate
import com.cryndal.browser.media.Downloader
import com.cryndal.browser.media.MediaFinder
import com.cryndal.browser.ui.theme.HyperTheme
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import com.cryndal.browser.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.util.Locale

private enum class AspectMode(val labelKey: String) {
    FIT("ফিট"),
    FILL("ভরাট"),
    STRETCH("টান"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3")
}

private enum class RotationMode(val labelKey: String, val orientation: Int, val iconGlyph: String) {
    AUTO("অটো", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, "⟳"),
    LANDSCAPE("ল্যান্ডস্কেপ", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, "▭"),
    PORTRAIT("পোর্ট্রেট", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, "▯")
}

private enum class DecoderMode(val label: String) {
    AUTO("Auto (HW → SW)"),
    HW("HW"),
    SW("SW"),
    LEGACY("Legacy")
}

private enum class StreamFormat(val label: String, val mime: String?) {
    AUTO("Auto", null),
    HLS("HLS (m3u8)", MimeTypes.APPLICATION_M3U8),
    DASH("DASH (mpd)", MimeTypes.APPLICATION_MPD),
    PROGRESSIVE("MP4 / Direct", null)
}

private data class TrackOption(
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val supported: Boolean,
    val selected: Boolean
)

private data class VideoQualityOption(
    val label: String,
    val detail: String,
    val shortEdge: Int,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val frameRate: Float,
    val groupIndex: Int,
    val trackIndex: Int,
    val supported: Boolean,
    val selected: Boolean
)

private data class ExternalQualityOption(
    val label: String,
    val detail: String,
    val height: Int,
    val url: String,
    val audioUrl: String,
    val agent: String
)

private data class PlaybackErrorInfo(
    val title: String,
    val detail: String,
    val code: String
)

private data class HudOverlay(
    val icon: String,
    val text: String,
    val level: Float = -1f // 0..1 for bar indicator
)

@UnstableApi
class PlayerActivity : ComponentActivity() {

    companion object {
        const val RESULT_FALLBACK_WEB = 4201
        const val RESULT_NEXT_EPISODE = 4202
        private const val QUALITY_AUTO = 0
        private const val QUALITY_HIGHEST = -1
        private const val DEFAULT_INITIAL_BITRATE_BPS = 12_000_000L
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRetry: Runnable? = null

    private var url: String = ""
    private var audioUrl: String = ""
    private var videoTitle: String = ""
    private var cookie: String = ""
    private var referer: String = ""
    private var origin: String = ""
    private var pageUrl: String = ""
    private var agent: String = ""

    private var exoPlayer: ExoPlayer? = null
    private var videoSurfaceView: TextureView? = null
    private var legacyVideoView: VideoView? = null

    private var decoderMode by mutableStateOf(DecoderMode.AUTO)
    private var streamFormat by mutableStateOf(StreamFormat.AUTO)
    private var activeSw by mutableStateOf(false)
    private var autoSwitchedToSw by mutableStateOf(false)
    private var useLegacy by mutableStateOf(false)
    private var stripOriginHeader by mutableStateOf(false)

    // Recovery step guards to prevent infinite loops
    private var triedStripOrigin = false
    private var triedHls = false
    private var triedDash = false
    private var triedSw = false
    private var triedLegacy = false

    private var isPlaying by mutableStateOf(false)
    private var isBuffering by mutableStateOf(true)
    private var isMuted by mutableStateOf(false)
    private var isLooping by mutableStateOf(false)
    private var isLocked by mutableStateOf(false)
    private var inPipMode by mutableStateOf(false)
    private var rotationMode by mutableStateOf(RotationMode.AUTO)
    private var holdSpeedActive by mutableStateOf(false)

    private var durationMs by mutableLongStateOf(0L)
    private var positionMs by mutableLongStateOf(0L)
    private var bufferedMs by mutableLongStateOf(0L)
    private var lastShownPos by mutableLongStateOf(0L)
    private var lastSeekAt by mutableLongStateOf(0L)
    private var videoWidth by mutableIntStateOf(0)
    private var videoHeight by mutableIntStateOf(0)
    private var videoCodecLabel by mutableStateOf("")
    private var audioCodecLabel by mutableStateOf("")
    private var speed by mutableFloatStateOf(1f)
    private var aspectMode by mutableStateOf(AspectMode.FIT)
    private var showRemainingTime by mutableStateOf(false)
    private var audioTracks by mutableStateOf<List<TrackOption>>(emptyList())
    private var subtitleTracks by mutableStateOf<List<TrackOption>>(emptyList())
    private var videoQualities by mutableStateOf<List<VideoQualityOption>>(emptyList())
    private var externalQualities by mutableStateOf<List<ExternalQualityOption>>(emptyList())
    private var activeExternalUrl by mutableStateOf("")
    private var selectedQualityTarget by mutableIntStateOf(QUALITY_AUTO)
    private var appliedQualityOverrideOnce = false
    private var autoPortugueseAudioApplied = false
    private var playbackError by mutableStateOf<PlaybackErrorInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RefreshRate.apply(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = PrefsStore.prefs(this)
        Lang.init(this, prefs)
        val themeMode = prefs.getString("theme", ThemeMode.DEFAULT) ?: ThemeMode.DEFAULT
        val materialYou = prefs.getBoolean("materialyou", false)
        val savedDecoder = prefs.getString("player_decoder_mode", DecoderMode.AUTO.name)
        decoderMode = DecoderMode.entries.firstOrNull { it.name == savedDecoder } ?: DecoderMode.AUTO
        val savedRotation = prefs.getString("player_rotation_mode", RotationMode.AUTO.name)
        rotationMode = RotationMode.entries.firstOrNull { it.name == savedRotation } ?: RotationMode.AUTO
        requestedOrientation = rotationMode.orientation
        selectedQualityTarget = prefs.getInt("player_quality_target", QUALITY_AUTO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        url = intent.getStringExtra("url").orEmpty().trim()
        audioUrl = intent.getStringExtra("audioUrl").orEmpty().trim()
        videoTitle = intent.getStringExtra("title").orEmpty()
        cookie = intent.getStringExtra("cookie").orEmpty()
        referer = intent.getStringExtra("referer").orEmpty().trim()
        origin = intent.getStringExtra("origin").orEmpty().trim().ifEmpty { deriveOrigin(referer) }
        pageUrl = intent.getStringExtra("pageUrl").orEmpty().ifEmpty { referer }
        agent = intent.getStringExtra("agent").orEmpty().ifBlank { DEFAULT_UA }
        externalQualities = parseExternalQualities(intent.getStringExtra("qualitiesJson"))
        if (url.isEmpty()) {
            finish()
            return
        }
        activeExternalUrl = url
        // If user previously pinned a specific resolution and we have separate stream URLs, match it on open
        if (selectedQualityTarget > 0 && externalQualities.size > 1) {
            val matched = externalQualities.firstOrNull { it.height == selectedQualityTarget }
                ?: externalQualities.filter { it.height in 1..selectedQualityTarget }.maxByOrNull { it.height }
            if (matched != null && matched.url.startsWith("http")) {
                url = matched.url
                audioUrl = matched.audioUrl
                if (matched.agent.isNotBlank()) agent = matched.agent
                activeExternalUrl = matched.url
            }
        }

        immersive()
        resetRecoveryFlags()
        val savedPos = prefs.getLong("watch_pos_" + watchKey(), 0L)
        startFromCurrentConfig(resumeMs = if (savedPos > 30_000L) savedPos else 0L)

        setContent {
            HyperTheme(themeMode = themeMode, materialYou = materialYou) {
                PlayerScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!inPipMode) immersive()
    }

    // launchMode singleTop: abrir outro video com o player ainda vivo
    // (ex.: PiP) entrega o intent novo aqui. Sem isto, o player
    // continuava mostrando o video anterior.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val newUrl = intent.getStringExtra("url").orEmpty().trim()
        if (newUrl.isEmpty()) return
        saveWatchPosition()
        setIntent(intent)
        cancelPendingRetry()
        url = newUrl
        audioUrl = intent.getStringExtra("audioUrl").orEmpty().trim()
        videoTitle = intent.getStringExtra("title").orEmpty()
        cookie = intent.getStringExtra("cookie").orEmpty()
        referer = intent.getStringExtra("referer").orEmpty().trim()
        origin = intent.getStringExtra("origin").orEmpty().trim().ifEmpty { deriveOrigin(referer) }
        pageUrl = intent.getStringExtra("pageUrl").orEmpty().ifEmpty { referer }
        agent = intent.getStringExtra("agent").orEmpty().ifBlank { DEFAULT_UA }
        externalQualities = parseExternalQualities(intent.getStringExtra("qualitiesJson"))
        activeExternalUrl = url
        durationMs = 0L
        positionMs = 0L
        bufferedMs = 0L
        lastShownPos = 0L
        videoWidth = 0
        videoHeight = 0
        videoCodecLabel = ""
        audioCodecLabel = ""
        audioTracks = emptyList()
        subtitleTracks = emptyList()
        videoQualities = emptyList()
        appliedQualityOverrideOnce = false
        useLegacy = decoderMode == DecoderMode.LEGACY
        resetRecoveryFlags()
        val prefs = PrefsStore.prefs(this)
        val savedPos = prefs.getLong("watch_pos_" + watchKey(), 0L)
        startFromCurrentConfig(resumeMs = if (savedPos > 30_000L) savedPos else 0L)
        immersive()
    }

    private fun watchKey(): String =
        (pageUrl.ifBlank { url }).hashCode().toString()

    private fun saveWatchPosition() {
        try {
            val pos = exoPlayer?.currentPosition ?: positionMs
            val dur = exoPlayer?.duration ?: durationMs
            val prefs = PrefsStore.prefs(this)
            if (pos > 30_000L && (dur <= 0L || pos < dur - 60_000L)) {
                prefs.edit()
                    .putLong("watch_pos_" + watchKey(), pos)
                    .putString("watch_title_" + watchKey(), videoTitle)
                    .putString("watch_page_" + watchKey(), pageUrl)
                    .putLong("watch_at_" + watchKey(), System.currentTimeMillis())
                    .apply()
            }
            if (pageUrl.startsWith("http") && videoTitle.isNotBlank()) {
                val arr = try { JSONArray(prefs.getString("watch_history", "[]")) } catch (_: Exception) { JSONArray() }
                val out = JSONArray()
                out.put(org.json.JSONObject().apply {
                    put("t", videoTitle); put("u", pageUrl)
                    put("at", System.currentTimeMillis())
                })
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("u") != pageUrl && out.length() < 50) out.put(o)
                }
                prefs.edit().putString("watch_history", out.toString()).apply()
            }
            if (dur > 0L && pos >= dur - 60_000L) {
                prefs.edit().remove("watch_pos_" + watchKey()).apply()
            }
        } catch (_: Exception) {
        }
    }

    override fun onPause() {
        saveWatchPosition()
        super.onPause()
        val pip = Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode
        if (!pip) {
            try {
                exoPlayer?.pause()
                if (legacyVideoView?.isPlaying == true) legacyVideoView?.pause()
            } catch (_: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
        if (!isInPictureInPictureMode) immersive()
    }

    override fun onDestroy() {
        cancelPendingRetry()
        releasePlayer()
        super.onDestroy()
    }

    private fun deriveOrigin(ref: String): String {
        if (!ref.startsWith("http")) return ""
        return try {
            val u = Uri.parse(ref)
            if (!u.scheme.isNullOrEmpty() && !u.authority.isNullOrEmpty()) "${u.scheme}://${u.authority}" else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun resetRecoveryFlags() {
        triedStripOrigin = false
        triedHls = false
        triedDash = false
        triedSw = false
        triedLegacy = false
        autoSwitchedToSw = false
        stripOriginHeader = false
        playbackError = null
    }

    private fun cancelPendingRetry() {
        pendingRetry?.let { mainHandler.removeCallbacks(it) }
        pendingRetry = null
    }

    private fun postRecovery(action: () -> Unit) {
        cancelPendingRetry()
        val r = Runnable {
            pendingRetry = null
            if (!isFinishing && !isDestroyed) action()
        }
        pendingRetry = r
        mainHandler.post(r)
    }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let { ic ->
                ic.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                ic.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    private fun startFromCurrentConfig(resumeMs: Long) {
        playbackError = null
        when (decoderMode) {
            DecoderMode.LEGACY -> startLegacy()
            DecoderMode.SW -> {
                activeSw = true
                startExo(resumeMs = resumeMs, forceSw = true)
            }
            DecoderMode.HW -> {
                activeSw = false
                startExo(resumeMs = resumeMs, forceSw = false)
            }
            DecoderMode.AUTO -> {
                activeSw = triedSw
                startExo(resumeMs = resumeMs, forceSw = triedSw)
            }
        }
    }

    private fun buildHeaders(includeOrigin: Boolean): HashMap<String, String> {
        val headers = HashMap<String, String>()
        val mergedCookie = cookie.ifBlank {
            if (url.startsWith("http")) {
                try { CookieManager.getInstance().getCookie(url).orEmpty() } catch (_: Exception) { "" }
            } else ""
        }
        if (mergedCookie.isNotEmpty()) headers["Cookie"] = mergedCookie
        if (referer.startsWith("http")) headers["Referer"] = referer
        if (includeOrigin && origin.startsWith("http")) headers["Origin"] = origin
        headers["Accept"] = "*/*"
        headers["Accept-Language"] = "en-US,en;q=0.9"
        return headers
    }

    private fun resolveMime(): String? {
        return when (streamFormat) {
            StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
            StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
            StreamFormat.PROGRESSIVE -> null
            StreamFormat.AUTO -> MediaFinder.inferPlayerMime(url)
        }
    }

    private fun startExo(resumeMs: Long, forceSw: Boolean) {
        cancelPendingRetry()
        releasePlayer()
        useLegacy = false
        activeSw = forceSw
        isBuffering = true
        playbackError = null
        lastShownPos = resumeMs
        positionMs = resumeMs

        val headers = buildHeaders(includeOrigin = !stripOriginHeader)
        val httpFactory = DefaultHttpDataSource.Factory().apply {
            setUserAgent(agent.ifBlank { DEFAULT_UA })
            setAllowCrossProtocolRedirects(true)
            setKeepPostFor302Redirects(true)
            setConnectTimeoutMs(15_000)
            setReadTimeoutMs(15_000)
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
        }
        val dsFactory = DefaultDataSource.Factory(this, httpFactory)

        val renderersFactory = DefaultRenderersFactory(this).apply {
            setEnableDecoderFallback(true)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            if (forceSw) {
                setMediaCodecSelector(swOnlySelector())
                forceDisableMediaCodecAsynchronousQueueing()
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(dsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Start with a high initial bandwidth estimate and uncapped viewport/resolution
        // so adaptive 1080p/1440p/4K streams do not get stuck at 360p (especially in portrait).
        val bandwidthMeter = DefaultBandwidthMeter.Builder(this)
            .setInitialBitrateEstimate(DEFAULT_INITIAL_BITRATE_BPS)
            .build()
        val adaptiveFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 2_000,
            /* maxDurationForQualityDecreaseMs = */ 15_000,
            /* minDurationToRetainAfterDiscardMs = */ 8_000,
            /* bandwidthFraction = */ 0.85f
        )
        val trackSelector = DefaultTrackSelector(this, adaptiveFactory).apply {
            parameters = buildUponParameters()
                .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(false)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setForceHighestSupportedBitrate(selectedQualityTarget == QUALITY_HIGHEST)
                .setPreferredAudioLanguage("pt")
                .build()
        }
        appliedQualityOverrideOnce = false
        autoPortugueseAudioApplied = false

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(bandwidthMeter)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0L)
                    playbackError = null
                }
                isPlaying = player.isPlaying
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                    if (!inPipMode && Build.VERSION.SDK_INT >= 26) {
                        try {
                            val r = Rational(size.width.coerceIn(1, 2390), size.height.coerceIn(1, 2390))
                            val ratio = r.toFloat()
                            if (ratio in 0.42f..2.39f) {
                                setPictureInPictureParams(
                                    PictureInPictureParams.Builder().setAspectRatio(r).build()
                                )
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                var portugueseAudio: Pair<Int, Int>? = null
                val aOpts = mutableListOf<TrackOption>()
                val tOpts = mutableListOf<TrackOption>()
                val rawVOpts = mutableListOf<VideoQualityOption>()
                var aCount = 0
                var tCount = 0
                var vCodec = ""
                var aCodec = ""
                for (gIdx in 0 until tracks.groups.size) {
                    val g = tracks.groups[gIdx]
                    when (g.type) {
                        C.TRACK_TYPE_VIDEO -> {
                            for (tIdx in 0 until g.length) {
                                val fmt = g.getTrackFormat(tIdx)
                                val w = fmt.width.coerceAtLeast(0)
                                val h = fmt.height.coerceAtLeast(0)
                                val shortEdge = when {
                                    w > 0 && h > 0 -> minOf(w, h)
                                    h > 0 -> h
                                    else -> 0
                                }
                                val br = fmt.bitrate.coerceAtLeast(0)
                                val fps = fmt.frameRate.takeIf { it > 0f } ?: 0f
                                val selected = g.isTrackSelected(tIdx)
                                if (selected) {
                                    val mimeShort = fmt.sampleMimeType?.substringAfter("/")?.uppercase(Locale.US).orEmpty()
                                    val fpsStr = if (fps > 0f) " ${fps.toInt()}fps" else ""
                                    vCodec = "$mimeShort$fpsStr".trim()
                                }
                                if (shortEdge > 0) {
                                    val baseLabel = when {
                                        shortEdge >= 2160 -> "4K (${shortEdge}p)"
                                        else -> "${shortEdge}p"
                                    }
                                    val label = if (fps >= 48f) "$baseLabel ${fps.toInt()}fps" else baseLabel
                                    val detail = buildString {
                                        if (w > 0 && h > 0) append("${w}×${h}")
                                        if (br > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append(formatBitrate(br))
                                        }
                                        if (!g.isTrackSupported(tIdx)) {
                                            if (isNotEmpty()) append(" · ")
                                            append(Lang.t("চলবে না"))
                                        }
                                    }
                                    rawVOpts.add(
                                        VideoQualityOption(
                                            label = label,
                                            detail = detail,
                                            shortEdge = shortEdge,
                                            width = w,
                                            height = h,
                                            bitrate = br,
                                            frameRate = fps,
                                            groupIndex = gIdx,
                                            trackIndex = tIdx,
                                            supported = g.isTrackSupported(tIdx),
                                            selected = selected
                                        )
                                    )
                                }
                            }
                        }
                        C.TRACK_TYPE_AUDIO -> {
                            for (tIdx in 0 until g.length) {
                                aCount++
                                val fmt = g.getTrackFormat(tIdx)
                                if (g.isTrackSelected(tIdx) && aCodec.isEmpty()) {
                                    aCodec = fmt.sampleMimeType?.substringAfter("/")?.uppercase(Locale.US).orEmpty()
                                }
                                val rawLang = fmt.language.orEmpty().lowercase(Locale.US)
                                if (portugueseAudio == null &&
                                    (rawLang.startsWith("pt") || rawLang == "por" || rawLang == "pob")
                                ) {
                                    portugueseAudio = gIdx to tIdx
                                }
                                val lang = fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotEmpty() }
                                    ?: "${Lang.t("অডিও")} $aCount"
                                val label = buildString {
                                    append(lang)
                                    if (fmt.channelCount > 2) append(" · ${fmt.channelCount}ch")
                                    if (!g.isTrackSupported(tIdx)) append(" (${Lang.t("চলবে না")})")
                                }
                                aOpts.add(
                                    TrackOption(
                                        label = label,
                                        groupIndex = gIdx,
                                        trackIndex = tIdx,
                                        supported = g.isTrackSupported(tIdx),
                                        selected = g.isTrackSelected(tIdx)
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (tIdx in 0 until g.length) {
                                tCount++
                                val fmt = g.getTrackFormat(tIdx)
                                val lang = fmt.label?.takeIf { it.isNotBlank() }
                                    ?: fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotEmpty() }
                                    ?: "${Lang.t("সাবটাইটেল")} $tCount"
                                tOpts.add(
                                    TrackOption(
                                        label = lang,
                                        groupIndex = gIdx,
                                        trackIndex = tIdx,
                                        supported = g.isTrackSupported(tIdx),
                                        selected = g.isTrackSelected(tIdx)
                                    )
                                )
                            }
                        }
                    }
                }
                // Deduplicate video qualities by (shortEdge, fps bucket, supported) keeping selected or highest bitrate
                val dedupedVOpts = rawVOpts
                    .groupBy { Triple(it.shortEdge, if (it.frameRate >= 48f) 60 else 30, it.supported) }
                    .values
                    .map { group ->
                        group.firstOrNull { it.selected } ?: group.maxByOrNull { it.bitrate } ?: group.first()
                    }
                    .sortedWith(
                        compareByDescending<VideoQualityOption> { it.supported }
                            .thenByDescending { it.shortEdge }
                            .thenByDescending { it.frameRate }
                            .thenByDescending { it.bitrate }
                    )
                audioTracks = aOpts
                subtitleTracks = tOpts
                // Dublagem automatica: se o video traz faixa em portugues,
                // abre nela. Troca manual depois continua valendo, porque
                // isto roda uma vez por video.
                if (!autoPortugueseAudioApplied && portugueseAudio != null) {
                    autoPortugueseAudioApplied = true
                    val (gIdx, tIdx) = portugueseAudio
                    val g = player.currentTracks.groups.getOrNull(gIdx)
                    if (g != null && !g.isTrackSelected(tIdx) && g.isTrackSupported(tIdx)) {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, tIdx))
                            .build()
                    }
                }
                videoQualities = dedupedVOpts
                if (vCodec.isNotEmpty()) videoCodecLabel = vCodec
                if (aCodec.isNotEmpty()) audioCodecLabel = aCodec

                // Re-apply a previously pinned resolution target once after player start / HW->SW switch
                if (!appliedQualityOverrideOnce && selectedQualityTarget > 0 && dedupedVOpts.isNotEmpty()) {
                    appliedQualityOverrideOnce = true
                    val supportedOpts = dedupedVOpts.filter { it.supported }
                    val exact = supportedOpts.firstOrNull { it.shortEdge == selectedQualityTarget }
                        ?: supportedOpts.filter { it.shortEdge <= selectedQualityTarget }.maxByOrNull { it.shortEdge }
                    if (exact != null && !exact.selected) {
                        val g = player.currentTracks.groups.getOrNull(exact.groupIndex)
                        if (g != null) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setForceHighestSupportedBitrate(false)
                                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, exact.trackIndex))
                                .build()
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val curPos = try { player.currentPosition.coerceAtLeast(0L) } catch (_: Exception) { 0L }
                postRecovery { handleExoError(error, curPos) }
            }
        })

        exoPlayer = player
        videoSurfaceView?.let { player.setVideoTextureView(it) }

        val inferredMime = resolveMime()
        val videoItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { if (!inferredMime.isNullOrBlank()) setMimeType(inferredMime) }
            .build()

        if (audioUrl.isNotEmpty()) {
            val vSrc = mediaSourceFactory.createMediaSource(videoItem)
            val aSrc = mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(audioUrl)))
            player.setMediaSource(MergingMediaSource(vSrc, aSrc))
        } else {
            player.setMediaItem(videoItem)
        }
        val targetSpeed = if (holdSpeedActive) 2.0f else speed
        player.playbackParameters = PlaybackParameters(targetSpeed)
        player.volume = if (isMuted) 0f else 1f
        if (resumeMs > 0) player.seekTo(resumeMs)
        player.prepare()
        player.playWhenReady = true
    }

    private fun handleExoError(error: PlaybackException, resumeMs: Long) {
        val code = error.errorCode
        val msg = error.message.orEmpty()
        val httpCode = Regex("Response code: (\\d{3})").find(error.cause?.message.orEmpty() + " " + msg)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()

        val isHttpBlocked = httpCode == 403 || httpCode == 401 || httpCode == 400
        val isParseError = code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        val isDecoderError = code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED

        val lowerPath = url.substringBefore('?').lowercase(Locale.US)
        val clearlyDirectFile = lowerPath.endsWith(".mp4") || lowerPath.endsWith(".mkv") || lowerPath.endsWith(".webm")

        // 1. Retry once without Origin header if server rejects cross-origin preflight/header
        if (isHttpBlocked && !triedStripOrigin && origin.isNotEmpty()) {
            triedStripOrigin = true
            stripOriginHeader = true
            startExo(resumeMs, forceSw = activeSw)
            return
        }

        // 2. Retry obfuscated URL as HLS playlist
        if (isParseError && !triedHls && !clearlyDirectFile && streamFormat == StreamFormat.AUTO) {
            triedHls = true
            streamFormat = StreamFormat.HLS
            startExo(resumeMs, forceSw = activeSw)
            return
        }

        // 3. Retry as DASH manifest
        if (isParseError && !triedDash && !clearlyDirectFile && streamFormat != StreamFormat.DASH) {
            triedDash = true
            streamFormat = StreamFormat.DASH
            startExo(resumeMs, forceSw = activeSw)
            return
        }

        // 4. AUTOMATIC HW -> SW fallback (on decoder error or general failure while in HW)
        if (!activeSw && !triedSw && decoderMode != DecoderMode.LEGACY && !isHttpBlocked && httpCode != 404) {
            triedSw = true
            autoSwitchedToSw = true
            Toast.makeText(
                this,
                Lang.t("HW ডিকোডার ব্যর্থ — স্বয়ংক্রিয়ভাবে SW ডিকোডারে চলছে"),
                Toast.LENGTH_SHORT
            ).show()
            startExo(resumeMs, forceSw = true)
            return
        }

        // 5. Fallback to legacy Android MediaPlayer once for direct non-DASH streams
        if (!triedLegacy && streamFormat != StreamFormat.DASH && !isHttpBlocked && httpCode != 404 && audioUrl.isEmpty()) {
            triedLegacy = true
            if (isDecoderError || isParseError || code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED) {
                startLegacy()
                return
            }
        }

        // 6. All automatic fallbacks exhausted — show actionable Error & Recovery overlay
        isBuffering = false
        playbackError = describePlaybackError(error, httpCode)
    }

    private fun describePlaybackError(error: PlaybackException, httpCode: Int?): PlaybackErrorInfo {
        val codeLabel = if (httpCode != null) "HTTP $httpCode" else error.errorCodeName
        return when {
            httpCode == 403 || httpCode == 401 -> PlaybackErrorInfo(
                title = Lang.t("এই ভিডিওটা চালানো যাচ্ছে না"),
                detail = Lang.t("সার্ভার সরাসরি স্ট্রিম ব্লক করেছে (403/401)। ব্রাউজারে চালান বা আবার চেষ্টা করুন।"),
                code = codeLabel
            )
            httpCode == 404 || httpCode == 410 -> PlaybackErrorInfo(
                title = Lang.t("ভিডিও লিংক পাওয়া যায়নি"),
                detail = Lang.t("লিংকটি মেয়াদোত্তীর্ণ বা সরানো হয়েছে। পেজটি রিফ্রেশ করে আবার চেষ্টা করুন।"),
                code = codeLabel
            )
            error.errorCode == PlaybackException.ERROR_CODE_DRM_UNSPECIFIED ||
                error.errorCode == PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED -> PlaybackErrorInfo(
                title = Lang.t("DRM সুরক্ষিত ভিডিও"),
                detail = Lang.t("এই ভিডিওটি শুধুমাত্র ব্রাউজারের নিজস্ব প্লেয়ারে চালানো যাবে।"),
                code = codeLabel
            )
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> PlaybackErrorInfo(
                title = Lang.t("কোডেক সাপোর্ট নেই"),
                detail = Lang.t("SW ডিকোডার, ব্রাউজার প্লেয়ার অথবা বাহ্যিক প্লেয়ার (VLC/MX) দিয়ে চেষ্টা করুন।"),
                code = codeLabel
            )
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PlaybackErrorInfo(
                title = Lang.t("নেটওয়ার্ক সংযোগ সমস্যা"),
                detail = Lang.t("ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"),
                code = codeLabel
            )
            else -> PlaybackErrorInfo(
                title = Lang.t("এই ভিডিওটা চালানো যাচ্ছে না"),
                detail = Lang.t("ফরম্যাট বা সার্ভার সমস্যার কারণে স্ট্রিম চালু হয়নি। ব্রাউজার বা অন্য প্লেয়ারে চেষ্টা করুন।"),
                code = codeLabel
            )
        }
    }

    private fun swOnlySelector(): MediaCodecSelector {
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            val c2Sw = ArrayList<MediaCodecInfo>()
            val omxSw = ArrayList<MediaCodecInfo>()
            val otherSw = ArrayList<MediaCodecInfo>()
            for (info in all) {
                val n = info.name.lowercase(Locale.US)
                val isSw = info.softwareOnly ||
                    (Build.VERSION.SDK_INT >= 29 && !info.hardwareAccelerated) ||
                    n.startsWith("c2.android.") ||
                    n.startsWith("omx.google.") ||
                    n.contains(".sw.") ||
                    n.contains("ffmpeg")
                if (!isSw) continue
                when {
                    n.startsWith("c2.android.") -> c2Sw.add(info)
                    n.startsWith("omx.google.") -> omxSw.add(info)
                    else -> otherSw.add(info)
                }
            }
            val ordered = ArrayList<MediaCodecInfo>(c2Sw.size + omxSw.size + otherSw.size)
            ordered.addAll(c2Sw)
            ordered.addAll(omxSw)
            ordered.addAll(otherSw)
            ordered.ifEmpty { all }
        }
    }

    private fun startLegacy() {
        cancelPendingRetry()
        releasePlayer()
        useLegacy = true
        activeSw = false
        isBuffering = true
        playbackError = null
    }

    private fun releasePlayer() {
        try {
            exoPlayer?.let { p ->
                videoSurfaceView?.let { p.clearVideoTextureView(it) }
                p.release()
            }
        } catch (_: Exception) {
        }
        exoPlayer = null
        try {
            legacyVideoView?.stopPlayback()
        } catch (_: Exception) {
        }
    }

    private fun nextEpisodeUrl(): String? {
        val scanned = intent.getStringExtra("nextEpisodeUrl").orEmpty()
        if (scanned.startsWith("http")) return scanned
        val src = pageUrl.ifEmpty { referer }
        if (!src.startsWith("http")) return null
        val patterns = listOf(
            Regex("""(episodio[-_/]?)(\d+)""", RegexOption.IGNORE_CASE),
            Regex("""(episode[-_/]?)(\d+)""", RegexOption.IGNORE_CASE),
            Regex("""([-_/]ep[-_/]?)(\d+)""", RegexOption.IGNORE_CASE)
        )
        for (rx in patterns) {
            val m = rx.find(src) ?: continue
            val num = m.groupValues[2]
            val next = (num.toIntOrNull() ?: continue) + 1
            val padded = if (num.length > 1) next.toString().padStart(num.length, '0') else next.toString()
            return src.replaceRange(m.range, m.groupValues[1] + padded)
        }
        return null
    }

    private fun openNextEpisode() {
        val next = nextEpisodeUrl() ?: return
        saveWatchPosition()
        setResult(RESULT_NEXT_EPISODE, Intent().putExtra("pageUrl", next))
        finish()
    }

    private fun openInBrowserFallback() {
        val data = Intent().putExtra("pageUrl", pageUrl.ifEmpty { referer })
        setResult(RESULT_FALLBACK_WEB, data)
        finish()
    }

    private fun openExternalPlayer() {
        try {
            val mime = MediaFinder.inferPlayerMime(url) ?: "video/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), mime)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (videoTitle.isNotEmpty()) putExtra("title", videoTitle)
                val hdrs = buildHeaders(includeOrigin = true)
                if (hdrs.isNotEmpty()) {
                    val flat = ArrayList<String>(hdrs.size * 2)
                    for ((k, v) in hdrs) {
                        flat.add(k)
                        flat.add(v)
                    }
                    putExtra("headers", flat.toTypedArray())
                }
            }
            startActivity(Intent.createChooser(intent, Lang.t("বাহ্যিক প্লেয়ারে চালান")))
        } catch (_: Exception) {
            Toast.makeText(this, Lang.t("কোনো ভিডিও প্লেয়ার অ্যাপ পাওয়া যায়নি"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun downloadVideo() {
        val target = activeExternalUrl.ifEmpty { url }
        if (!target.startsWith("http")) {
            Toast.makeText(this, "Este vídeo não tem link direto para baixar", Toast.LENGTH_SHORT).show()
            return
        }
        val mime = MediaFinder.inferPlayerMime(target)
        val ext = when {
            target.substringBefore('?').endsWith(".m3u8", true) -> "mp4"
            target.substringBefore('?').endsWith(".mpd", true) -> "mp4"
            else -> target.substringBefore('?').substringAfterLast('.', "mp4").take(5)
        }
        val cd = if (videoTitle.isNotBlank()) {
            val cleanTitle = videoTitle
                .replace(Regex("""\s*[-|]\s*(RedeCanais|Animes Online|Assistir Online).*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ").trim()
            val safe = cleanTitle.replace(Regex("[\\/:*?\"<>|]"), " ").trim().take(90)
            "attachment; filename=\"$safe.$ext\""
        } else null
        Downloader.start(this, target, agent.ifBlank { null }, cd, mime, 0L, referer.ifEmpty { pageUrl })
        Toast.makeText(this, "Download iniciado", Toast.LENGTH_SHORT).show()
    }

    private fun copyStreamUrl() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("video_url", url))
        Toast.makeText(this, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val builder = PictureInPictureParams.Builder()
            if (videoWidth > 0 && videoHeight > 0) {
                val r = Rational(videoWidth.coerceIn(1, 2390), videoHeight.coerceIn(1, 2390))
                if (r.toFloat() in 0.42f..2.39f) builder.setAspectRatio(r)
            }
            enterPictureInPictureMode(builder.build())
        } catch (_: Exception) {
        }
    }

    private fun applyRotationMode(mode: RotationMode) {
        rotationMode = mode
        requestedOrientation = mode.orientation
        PrefsStore.prefs(this).edit().putString("player_rotation_mode", mode.name).apply()
    }

    private fun saveQualityTarget(target: Int) {
        selectedQualityTarget = target
        PrefsStore.prefs(this).edit().putInt("player_quality_target", target).apply()
    }

    private fun applyQualityAuto() {
        saveQualityTarget(QUALITY_AUTO)
        if (externalQualities.size > 1) {
            val best = externalQualities.first()
            if (activeExternalUrl != best.url) {
                switchExternalQuality(best, saveTarget = false)
            }
            return
        }
        val p = exoPlayer ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setForceHighestSupportedBitrate(false)
            .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .build()
    }

    private fun applyQualityHighest() {
        saveQualityTarget(QUALITY_HIGHEST)
        if (externalQualities.size > 1) {
            val best = externalQualities.first()
            if (activeExternalUrl != best.url) {
                switchExternalQuality(best, saveTarget = false)
            }
            return
        }
        val p = exoPlayer ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setForceHighestSupportedBitrate(true)
            .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .build()
    }

    private fun applyQualityOption(opt: VideoQualityOption) {
        saveQualityTarget(opt.shortEdge)
        val p = exoPlayer ?: return
        val g = p.currentTracks.groups.getOrNull(opt.groupIndex) ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setForceHighestSupportedBitrate(false)
            .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, opt.trackIndex))
            .build()
    }

    private fun parseExternalQualities(raw: String?): List<ExternalQualityOption> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<ExternalQualityOption>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url", "")
                if (!u.startsWith("http")) continue
                val h = o.optInt("height", 0)
                val label = o.optString("label", if (h > 0) "${h}p" else "HD").ifBlank { if (h > 0) "${h}p" else "HD" }
                list.add(
                    ExternalQualityOption(
                        label = label,
                        detail = o.optString("detail", ""),
                        height = h,
                        url = u,
                        audioUrl = o.optString("audioUrl", ""),
                        agent = o.optString("agent", "")
                    )
                )
            }
            list.sortedByDescending { it.height }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun switchExternalQuality(opt: ExternalQualityOption, saveTarget: Boolean = true) {
        val resume = currentPos()
        url = opt.url
        audioUrl = opt.audioUrl
        if (opt.agent.isNotBlank()) agent = opt.agent
        activeExternalUrl = opt.url
        if (saveTarget && opt.height > 0) saveQualityTarget(opt.height)
        streamFormat = StreamFormat.AUTO
        resetRecoveryFlags()
        startFromCurrentConfig(resumeMs = resume)
    }

    private fun qualityPillLabel(): String {
        val current = resolutionBadge()
        return when (selectedQualityTarget) {
            QUALITY_HIGHEST -> if (current.isNotEmpty()) current else Lang.t("সর্বোচ্চ")
            QUALITY_AUTO -> if (current.isNotEmpty()) current else Lang.t("কোয়ালিটি")
            else -> "${selectedQualityTarget}p"
        }
    }

    private fun formatBitrate(bps: Int): String {
        return if (bps >= 1_000_000) {
            String.format(Locale.US, "%.1f Mbps", bps / 1_000_000f)
        } else {
            "${(bps / 1000).coerceAtLeast(1)} kbps"
        }
    }

    private fun currentPos(): Long {
        return if (useLegacy) {
            (legacyVideoView?.currentPosition ?: 0).toLong()
        } else {
            exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        }
    }

    private fun totalDur(): Long {
        return if (useLegacy) {
            (legacyVideoView?.duration ?: 0).coerceAtLeast(0).toLong()
        } else {
            exoPlayer?.duration?.coerceAtLeast(0L) ?: durationMs
        }
    }

    private fun seekTo(pos: Long) {
        val dur = totalDur()
        val target = if (dur > 0) pos.coerceIn(0L, dur) else pos.coerceAtLeast(0L)
        lastSeekAt = System.currentTimeMillis()
        lastShownPos = target
        positionMs = target
        if (useLegacy) {
            legacyVideoView?.seekTo(target.toInt())
        } else {
            exoPlayer?.seekTo(target)
        }
    }

    private fun togglePlay() {
        if (useLegacy) {
            val vv = legacyVideoView ?: return
            if (vv.isPlaying) {
                vv.pause()
                isPlaying = false
            } else {
                vv.start()
                isPlaying = true
            }
        } else {
            val p = exoPlayer ?: return
            if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0L)
                p.play()
            } else if (p.isPlaying) {
                p.pause()
            } else {
                p.play()
            }
        }
    }

    private fun resolutionBadge(): String {
        val h = minOf(videoWidth, videoHeight).takeIf { it > 0 } ?: videoHeight
        return when {
            h >= 2160 -> "4K"
            h >= 1440 -> "1440p"
            h >= 1080 -> "1080p"
            h >= 720 -> "720p"
            h >= 480 -> "480p"
            h >= 360 -> "360p"
            h > 0 -> "${h}p"
            streamFormat == StreamFormat.HLS || url.lowercase(Locale.US).contains(".m3u8") -> "HLS"
            streamFormat == StreamFormat.DASH || url.lowercase(Locale.US).contains(".mpd") -> "DASH"
            else -> ""
        }
    }

    private fun decoderBadge(): String = when {
        useLegacy -> "LEG"
        activeSw && autoSwitchedToSw -> "SW*"
        activeSw -> "SW"
        else -> "HW"
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun PlayerScreen() {
        var controlsVisible by remember { mutableStateOf(true) }
        var showAudioDialog by remember { mutableStateOf(false) }
        var showSubtitleDialog by remember { mutableStateOf(false) }
        var showQualityDialog by remember { mutableStateOf(false) }
        var showDownloadConfirm by remember { mutableStateOf(false) }
        var showSpeedDialog by remember { mutableStateOf(false) }
        var showDecoderDialog by remember { mutableStateOf(false) }
        var showRotationDialog by remember { mutableStateOf(false) }
        var showInfoDialog by remember { mutableStateOf(false) }
        var showMoreMenu by remember { mutableStateOf(false) }
        var hudOverlay by remember { mutableStateOf<HudOverlay?>(null) }
        var doubleTapFlash by remember { mutableIntStateOf(0) } // -1 left, 1 right
        var containerSize by remember { mutableStateOf(IntSize.Zero) }
        var userDraggingSlider by remember { mutableStateOf(false) }
        var sliderFraction by remember { mutableFloatStateOf(0f) }

        val audioManager = remember { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        val density = LocalDensity.current
        val cs = MaterialTheme.colorScheme

        BackHandler(enabled = isLocked || controlsVisible) {
            if (isLocked) {
                controlsVisible = !controlsVisible
            } else {
                controlsVisible = false
            }
        }

        LaunchedEffect(controlsVisible, isPlaying, isLocked, showMoreMenu) {
            if (controlsVisible && (isPlaying || isLocked) && !showMoreMenu && playbackError == null) {
                delay(if (isLocked) 2400L else 3800L)
                controlsVisible = false
            }
        }

        LaunchedEffect(hudOverlay) {
            if (hudOverlay != null) {
                delay(900L)
                hudOverlay = null
            }
        }

        LaunchedEffect(doubleTapFlash) {
            if (doubleTapFlash != 0) {
                delay(650L)
                doubleTapFlash = 0
            }
        }

        LaunchedEffect(Unit) {
            while (true) {
                delay(250L)
                val dur = totalDur()
                if (dur > 0) durationMs = dur
                if (!useLegacy) {
                    bufferedMs = exoPlayer?.bufferedPosition?.coerceAtLeast(0L) ?: 0L
                }
                if (!userDraggingSlider) {
                    val raw = currentPos()
                    val now = System.currentTimeMillis()
                    if (now - lastSeekAt < 1200L) {
                        lastShownPos = maxOf(lastShownPos, raw)
                    } else if (raw >= lastShownPos || lastShownPos - raw > 2500L) {
                        lastShownPos = raw
                    }
                    positionMs = lastShownPos
                }
            }
        }

        val barGuardPx = with(density) { 96.dp.toPx() }
        var dragMode by remember { mutableStateOf(0) } // 1=brightness, 2=volume, 3=seek
        var dragStartX by remember { mutableFloatStateOf(0f) }
        var dragStartY by remember { mutableFloatStateOf(0f) }
        var startBright by remember { mutableFloatStateOf(0.5f) }
        var startVol by remember { mutableIntStateOf(0) }
        var startSeekPos by remember { mutableLongStateOf(0L) }
        var seekPreview by remember { mutableLongStateOf(-1L) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { containerSize = it }
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (isLocked || playbackError != null) return@detectTapGestures
                            if (offset.x < containerSize.width / 2f) {
                                seekTo(currentPos() - 10_000L)
                                doubleTapFlash = -1
                                hudOverlay = HudOverlay("↺", "-10s")
                            } else {
                                seekTo(currentPos() + 10_000L)
                                doubleTapFlash = 1
                                hudOverlay = HudOverlay("↻", "+10s")
                            }
                        },
                        onLongPress = {
                            if (isLocked || useLegacy || playbackError != null || !isPlaying) return@detectTapGestures
                            holdSpeedActive = true
                            exoPlayer?.playbackParameters = PlaybackParameters(2.0f)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (holdSpeedActive) {
                                holdSpeedActive = false
                                exoPlayer?.playbackParameters = PlaybackParameters(speed)
                            }
                        }
                    )
                }
                .pointerInput(containerSize, isLocked) {
                    if (isLocked) return@pointerInput
                    detectDragGestures(
                        onDragStart = { start ->
                            dragMode = 0
                            dragStartX = start.x
                            dragStartY = start.y
                            if (playbackError != null || (controlsVisible && start.y > containerSize.height - barGuardPx)) {
                                dragMode = -1
                                return@detectDragGestures
                            }
                            val curBright = window.attributes.screenBrightness
                            startBright = if (curBright < 0f) 0.5f else curBright
                            startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            startSeekPos = currentPos()
                            seekPreview = -1L
                        },
                        onDrag = { change, _ ->
                            if (dragMode == -1) return@detectDragGestures
                            val dx = change.position.x - dragStartX
                            val dy = change.position.y - dragStartY
                            if (dragMode == 0 && (kotlin.math.abs(dx) > 22f || kotlin.math.abs(dy) > 22f)) {
                                dragMode = when {
                                    kotlin.math.abs(dx) > kotlin.math.abs(dy) -> 3
                                    dragStartX < containerSize.width / 2f -> 1
                                    else -> 2
                                }
                            }
                            when (dragMode) {
                                1 -> {
                                    val delta = -dy / containerSize.height.coerceAtLeast(1) * 1.4f
                                    val b = (startBright + delta).coerceIn(0.02f, 1f)
                                    val lp = window.attributes
                                    lp.screenBrightness = b
                                    window.attributes = lp
                                    hudOverlay = HudOverlay("☀", "${(b * 100).toInt()}%", level = b)
                                }
                                2 -> {
                                    val delta = -dy / containerSize.height.coerceAtLeast(1) * maxVolume * 1.4f
                                    val v = (startVol + delta.toInt()).coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                    hudOverlay = HudOverlay(if (v == 0) "🔇" else "🔊", "${v * 100 / maxVolume}%", level = v.toFloat() / maxVolume)
                                }
                                3 -> {
                                    val dur = totalDur()
                                    if (dur > 0) {
                                        val deltaMs = (dx / containerSize.width.coerceAtLeast(1) * 90_000f).toLong()
                                        val next = (startSeekPos + deltaMs).coerceIn(0L, dur)
                                        seekPreview = next
                                        val sign = if (deltaMs >= 0) "+" else "-"
                                        hudOverlay = HudOverlay("⇄", "$sign${formatTime(kotlin.math.abs(deltaMs))}  •  ${formatTime(next)} / ${formatTime(dur)}")
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            if (dragMode == 3 && seekPreview >= 0) {
                                seekTo(seekPreview)
                            }
                            dragMode = 0
                            seekPreview = -1L
                        },
                        onDragCancel = {
                            dragMode = 0
                            seekPreview = -1L
                        }
                    )
                }
        ) {
            // Video surface sized according to aspectMode
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val vw = if (videoWidth > 0) videoWidth.toFloat() else maxW
                val vh = if (videoHeight > 0) videoHeight.toFloat() else maxH
                val videoRatio = vw / vh
                val boxRatio = maxW / maxH

                val (targetW, targetH) = when (aspectMode) {
                    AspectMode.FIT -> {
                        if (videoRatio > boxRatio) maxW to (maxW / videoRatio)
                        else (maxH * videoRatio) to maxH
                    }
                    AspectMode.FILL -> {
                        if (videoRatio > boxRatio) (maxH * videoRatio) to maxH
                        else maxW to (maxW / videoRatio)
                    }
                    AspectMode.STRETCH -> maxW to maxH
                    AspectMode.RATIO_16_9 -> {
                        val r = 16f / 9f
                        if (r > boxRatio) maxW to (maxW / r) else (maxH * r) to maxH
                    }
                    AspectMode.RATIO_4_3 -> {
                        val r = 4f / 3f
                        if (r > boxRatio) maxW to (maxW / r) else (maxH * r) to maxH
                    }
                }

                val wDp = with(density) { targetW.toDp() }
                val hDp = with(density) { targetH.toDp() }

                if (useLegacy) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                legacyVideoView = this
                                val headers = buildHeaders(includeOrigin = !stripOriginHeader)
                                if (agent.isNotBlank()) headers["User-Agent"] = agent
                                setVideoURI(Uri.parse(url), headers)
                                setOnPreparedListener { mp ->
                                    isBuffering = false
                                    playbackError = null
                                    durationMs = duration.toLong().coerceAtLeast(0L)
                                    if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                                        videoWidth = mp.videoWidth
                                        videoHeight = mp.videoHeight
                                    }
                                    mp.isLooping = isLooping
                                    start()
                                    this@PlayerActivity.isPlaying = true
                                }
                                setOnErrorListener { _, what, extra ->
                                    isBuffering = false
                                    playbackError = PlaybackErrorInfo(
                                        title = Lang.t("এই ভিডিওটা চালানো যাচ্ছে না"),
                                        detail = Lang.t("ব্রাউজার প্লেয়ার অথবা বাহ্যিক প্লেয়ার (VLC/MX) দিয়ে চেষ্টা করুন।"),
                                        code = "MEDIA $what/$extra"
                                    )
                                    true
                                }
                            }
                        },
                        modifier = Modifier.size(wDp, hDp)
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).also { tv ->
                                videoSurfaceView = tv
                                exoPlayer?.setVideoTextureView(tv)
                            }
                        },
                        update = { tv ->
                            videoSurfaceView = tv
                            val p = exoPlayer
                            if (p != null) {
                                p.setVideoTextureView(tv)
                            }
                        },
                        modifier = Modifier.size(wDp, hDp)
                    )
                }
            }

            // Double-tap left/right feedback pill
            AnimatedVisibility(
                visible = doubleTapFlash != 0,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
                modifier = Modifier
                    .align(if (doubleTapFlash < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 42.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = if (doubleTapFlash < 0) "↺ 10s" else "10s ↻",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            }

            // Hold-to-2x speed pill
            AnimatedVisibility(
                visible = holdSpeedActive && !inPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(
                        ComposeWindowInsets.statusBars
                            .union(ComposeWindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(top = 64.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.primary.copy(alpha = 0.92f)
                ) {
                    Text(
                        text = "2.0x ▸▸",
                        color = cs.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            // Gesture HUD (with vertical bar for brightness/volume)
            hudOverlay?.let { hud ->
                Surface(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.Black.copy(alpha = 0.74f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${hud.icon}  ${hud.text}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (hud.level >= 0f) {
                            Box(
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(hud.level.coerceIn(0f, 1f))
                                        .clip(CircleShape)
                                        .background(cs.primary)
                                )
                            }
                        }
                    }
                }
            }

            // Standalone buffering spinner when controls hidden or loading
            if (isBuffering && playbackError == null && (!controlsVisible || inPipMode)) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = cs.primary,
                    strokeWidth = 3.dp
                )
            }

            // Playback Error & Smart Recovery Overlay
            playbackError?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.86f))
                        .windowInsetsPadding(
                            ComposeWindowInsets.statusBars
                                .union(ComposeWindowInsets.navigationBars)
                                .union(ComposeWindowInsets.displayCutout)
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .testTag("player_error_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(22.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(cs.errorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_info),
                                    contentDescription = null,
                                    tint = cs.onErrorContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = err.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = err.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = cs.surfaceContainerHighest
                            ) {
                                Text(
                                    text = "${err.code} · ${decoderBadge()} · ${streamFormat.name}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        resetRecoveryFlags()
                                        startFromCurrentConfig(0L)
                                    },
                                    modifier = Modifier.testTag("player_error_retry")
                                ) {
                                    Text(Lang.t("আবার চেষ্টা করুন"))
                                }
                                FilledTonalButton(
                                    onClick = {
                                        decoderMode = DecoderMode.SW
                                        streamFormat = StreamFormat.AUTO
                                        autoSwitchedToSw = false
                                        startExo(currentPos(), forceSw = true)
                                    },
                                    modifier = Modifier.testTag("player_error_sw")
                                ) {
                                    Text(Lang.t("SW ডিকোডার"))
                                }
                                FilledTonalButton(
                                    onClick = {
                                        streamFormat = StreamFormat.HLS
                                        startExo(0L, forceSw = activeSw)
                                    },
                                    modifier = Modifier.testTag("player_error_hls")
                                ) {
                                    Text("HLS")
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pageUrl.startsWith("http")) {
                                    OutlinedButton(
                                        onClick = { openInBrowserFallback() },
                                        modifier = Modifier.testTag("player_error_webview")
                                    ) {
                                        Text(Lang.t("ব্রাউজারে চালান"))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { openExternalPlayer() },
                                    modifier = Modifier.testTag("player_error_external")
                                ) {
                                    Text(Lang.t("অন্য প্লেয়ারে"))
                                }
                                TextButton(onClick = { copyStreamUrl() }) {
                                    Text(Lang.t("লিংক কপি"))
                                }
                            }
                            TextButton(onClick = { finish() }) {
                                Text(Lang.t("বন্ধ"))
                            }
                        }
                    }
                }
            }

            // Locked-screen floating Unlock button
            AnimatedVisibility(
                visible = isLocked && controlsVisible && !inPipMode && playbackError == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(
                        ComposeWindowInsets.displayCutout.only(WindowInsetsSides.Start)
                    )
                    .padding(start = 24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            isLocked = false
                            controlsVisible = true
                            hudOverlay = HudOverlay("🔓", Lang.t("আনলক হয়েছে"))
                        }
                        .testTag("player_unlock_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = Lang.t("আনলক"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = Lang.t("আনলক"),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Main Modern Controls Chrome
            AnimatedVisibility(
                visible = controlsVisible && !isLocked && !inPipMode && playbackError == null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Bar (clears camera notch/cutout in both portrait and landscape)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.84f), Color.Black.copy(alpha = 0.38f), Color.Transparent)
                                )
                            )
                            .windowInsetsPadding(
                                ComposeWindowInsets.statusBars
                                    .union(ComposeWindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { finish() },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.cd_back),
                                tint = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = videoTitle.ifEmpty { Lang.t("ভিডিও") },
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val badge = resolutionBadge()
                            if (badge.isNotEmpty() || videoCodecLabel.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (badge.isNotEmpty()) {
                                        Text(
                                            text = "$badge ▾",
                                            maxLines = 1,
                                            softWrap = false,
                                            color = cs.primary,
                                            fontSize = 11.sp,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { showQualityDialog = true }
                                                .padding(horizontal = 2.dp, vertical = 1.dp)
                                                .testTag("player_quality_badge")
                                        )
                                    }
                                    if (videoCodecLabel.isNotEmpty()) {
                                        Text(
                                            text = videoCodecLabel,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 11.sp,
                                            fontFamily = JetBrainsMonoFamily
                                        )
                                    }
                                }
                            }
                        }

                        // Interactive Decoder Pill (HW / SW / SW* / LEG)
                        Surface(
                            color = if (activeSw) cs.primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (activeSw) cs.primary.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showDecoderDialog = true }
                                .testTag("player_decoder_button")
                        ) {
                            Text(
                                text = decoderBadge(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                isLocked = true
                                controlsVisible = true
                                hudOverlay = HudOverlay("🔒", Lang.t("স্ক্রিন লক হয়েছে"))
                            },
                            modifier = Modifier.testTag("player_lock_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock),
                                contentDescription = Lang.t("লক"),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { showRotationDialog = true },
                            modifier = Modifier.testTag("player_rotate_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_screen_rotation),
                                contentDescription = Lang.t("রোটেশন"),
                                tint = if (rotationMode != RotationMode.AUTO) cs.primary else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (Build.VERSION.SDK_INT >= 26) {
                            IconButton(
                                onClick = { enterPip() },
                                modifier = Modifier.testTag("player_pip_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_fullscreen_exit),
                                    contentDescription = "PiP",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("player_more_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_more_vert),
                                    contentDescription = Lang.t("আরো"),
                                    tint = Color.White
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("${Lang.t("কোয়ালিটি")}: ${qualityPillLabel()}") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                                    onClick = { showMoreMenu = false; showQualityDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("${Lang.t("রোটেশন")}: ${Lang.t(rotationMode.labelKey)}") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_screen_rotation), contentDescription = null) },
                                    onClick = { showMoreMenu = false; showRotationDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(Lang.t("ভিডিও তথ্য")) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
                                    onClick = { showMoreMenu = false; showInfoDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(Lang.t("বাহ্যিক প্লেয়ারে চালান")) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null) },
                                    onClick = { showMoreMenu = false; openExternalPlayer() }
                                )
                                if (nextEpisodeUrl() != null) {
                                    DropdownMenuItem(
                                        text = { Text("Próximo episódio") },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
                                        onClick = { showMoreMenu = false; openNextEpisode() }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Baixar vídeo") },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
                                    onClick = { showMoreMenu = false; showDownloadConfirm = true }
                                )
                                if (pageUrl.startsWith("http")) {
                                    DropdownMenuItem(
                                        text = { Text(Lang.t("ব্রাউজারে চালান")) },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_public), contentDescription = null) },
                                        onClick = { showMoreMenu = false; openInBrowserFallback() }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(Lang.t("লিংক কপি")) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null) },
                                    onClick = { showMoreMenu = false; copyStreamUrl() }
                                )
                            }
                        }
                    }

                    // Center playback controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.50f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.size(54.dp)
                        ) {
                            IconButton(
                                onClick = { seekTo(currentPos() - 10_000L) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("player_rewind_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_replay_10),
                                    contentDescription = stringResource(R.string.cd_rewind),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.size(72.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = { togglePlay() },
                                modifier = Modifier
                                    .size(70.dp)
                                    .background(cs.primary, CircleShape)
                                    .testTag("player_play_pause_button")
                            ) {
                                Icon(
                                    painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(76.dp),
                                    color = Color.White,
                                    strokeWidth = 3.dp
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.50f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.size(54.dp)
                        ) {
                            IconButton(
                                onClick = { seekTo(currentPos() + 10_000L) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("player_forward_button")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_forward_10),
                                    contentDescription = stringResource(R.string.cd_fast_forward),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    // Bottom Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                                )
                            )
                            .windowInsetsPadding(
                                ComposeWindowInsets.navigationBars
                                    .union(ComposeWindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val effectiveDuration = durationMs.coerceAtLeast(1L)
                        val fraction = if (userDraggingSlider) {
                            sliderFraction
                        } else {
                            (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                        }
                        val bufFraction = (bufferedMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = formatTime(
                                    if (userDraggingSlider) (sliderFraction * effectiveDuration).toLong() else positionMs
                                ),
                                color = Color.White,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                // Buffered track behind slider
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(bufFraction)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.45f))
                                    )
                                }
                                Slider(
                                    value = fraction,
                                    onValueChange = {
                                        userDraggingSlider = true
                                        sliderFraction = it
                                    },
                                    onValueChangeFinished = {
                                        userDraggingSlider = false
                                        seekTo((sliderFraction * effectiveDuration).toLong())
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = cs.primary,
                                        activeTrackColor = cs.primary,
                                        inactiveTrackColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("player_seek_slider")
                                )
                            }
                            Text(
                                text = if (showRemainingTime && durationMs > 0) {
                                    "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}"
                                } else {
                                    formatTime(durationMs)
                                },
                                color = Color.White,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { showRemainingTime = !showRemainingTime }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("player_duration_toggle")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    exoPlayer?.volume = if (isMuted) 0f else 1f
                                },
                                modifier = Modifier.testTag("player_mute_button")
                            ) {
                                Icon(
                                    painter = painterResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                                    contentDescription = stringResource(R.string.cd_mute),
                                    tint = if (isMuted) cs.error else Color.White
                                )
                            }
                            ControlPill(
                                iconRes = R.drawable.ic_settings,
                                text = qualityPillLabel(),
                                active = selectedQualityTarget != QUALITY_AUTO,
                                tag = "player_quality_button",
                                onClick = { showQualityDialog = true }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_audiotrack,
                                text = Lang.t("অডিও"),
                                active = audioTracks.size > 1,
                                tag = "player_audio_button",
                                onClick = { showAudioDialog = true }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_layers,
                                text = "CC",
                                active = subtitleTracks.any { it.selected },
                                tag = "player_subtitle_button",
                                onClick = { showSubtitleDialog = true }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_speed,
                                text = "${formatSpeed(speed)}x",
                                active = speed != 1.0f,
                                tag = "player_speed_button",
                                onClick = { showSpeedDialog = true }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_aspect_ratio,
                                text = Lang.t(aspectMode.labelKey),
                                active = aspectMode != AspectMode.FIT,
                                tag = "player_aspect_button",
                                onClick = {
                                    val all = AspectMode.entries
                                    aspectMode = all[(aspectMode.ordinal + 1) % all.size]
                                    hudOverlay = HudOverlay("⤢", Lang.t(aspectMode.labelKey))
                                }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_screen_rotation,
                                text = Lang.t(rotationMode.labelKey),
                                active = rotationMode != RotationMode.AUTO,
                                tag = "player_rotation_pill",
                                onClick = { showRotationDialog = true }
                            )
                            ControlPill(
                                iconRes = R.drawable.ic_refresh,
                                text = Lang.t("লুপ"),
                                active = isLooping,
                                tag = "player_loop_button",
                                onClick = {
                                    isLooping = !isLooping
                                    exoPlayer?.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                    hudOverlay = HudOverlay("∞", if (isLooping) Lang.t("লুপ চালু") else Lang.t("লুপ বন্ধ"))
                                }
                            )
                        }
                    }
                }
            }
        }

        // Video Quality / Resolution Dialog
        if (showDownloadConfirm) {
            AlertDialog(
                onDismissRequest = { showDownloadConfirm = false },
                title = { Text("Baixar vídeo?") },
                text = { Text("Quer baixar este vídeo agora? Ele entra na lista de Downloads.") },
                confirmButton = {
                    TextButton(onClick = { showDownloadConfirm = false; downloadVideo() }) { Text("Baixar") }
                },
                dismissButton = {
                    TextButton(onClick = { showDownloadConfirm = false }) { Text("Cancelar") }
                }
            )
        }

        if (showQualityDialog) {
            AlertDialog(
                onDismissRequest = { showQualityDialog = false },
                title = { Text(Lang.t("ভিডিও কোয়ালিটি")) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Auto (High initial bitrate, adapts smoothly)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    applyQualityAuto()
                                    showQualityDialog = false
                                    hudOverlay = HudOverlay("HD", Lang.t("অটো (উচ্চ মান)"))
                                }
                                .padding(vertical = 11.dp, horizontal = 12.dp)
                                .testTag("player_quality_auto"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Lang.t("অটো (উচ্চ মান)"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selectedQualityTarget == QUALITY_AUTO) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Text(
                                    text = Lang.t("নেটওয়ার্ক অনুযায়ী সেরা মান চালাবে"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            if (selectedQualityTarget == QUALITY_AUTO) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Highest supported (locked max)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    applyQualityHighest()
                                    showQualityDialog = false
                                    hudOverlay = HudOverlay("4K", Lang.t("সর্বোচ্চ"))
                                }
                                .padding(vertical = 11.dp, horizontal = 12.dp)
                                .testTag("player_quality_highest"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Lang.t("সর্বোচ্চ"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selectedQualityTarget == QUALITY_HIGHEST) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Text(
                                    text = Lang.t("সবসময় সর্বোচ্চ রেজোলিউশনে রাখবে"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            if (selectedQualityTarget == QUALITY_HIGHEST) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (externalQualities.size > 1) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            externalQualities.forEach { opt ->
                                val isActive = activeExternalUrl == opt.url
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            switchExternalQuality(opt)
                                            showQualityDialog = false
                                            hudOverlay = HudOverlay("HD", opt.label)
                                        }
                                        .padding(vertical = 11.dp, horizontal = 12.dp)
                                        .testTag("player_quality_ext_${opt.height}p"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            color = cs.onSurface
                                        )
                                        if (opt.detail.isNotEmpty()) {
                                            Text(
                                                text = opt.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isActive) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        } else if (videoQualities.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            videoQualities.forEach { opt ->
                                val isPinned = selectedQualityTarget == opt.shortEdge
                                val isActive = isPinned || (selectedQualityTarget != QUALITY_AUTO && selectedQualityTarget != QUALITY_HIGHEST && opt.selected)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = opt.supported) {
                                            applyQualityOption(opt)
                                            showQualityDialog = false
                                            hudOverlay = HudOverlay("HD", opt.label)
                                        }
                                        .padding(vertical = 11.dp, horizontal = 12.dp)
                                        .testTag("player_quality_${opt.shortEdge}p"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (opt.supported) cs.onSurface else cs.onSurfaceVariant
                                        )
                                        if (opt.detail.isNotEmpty()) {
                                            Text(
                                                text = opt.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isActive || (selectedQualityTarget == QUALITY_AUTO && opt.selected)) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            tint = if (isActive) cs.primary else cs.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (videoQualities.size == 1) {
                                Text(
                                    text = Lang.t("এই ভিডিওতে একটি মাত্র কোয়ালিটি আছে"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            Text(
                                text = Lang.t("কোনো আলাদা কোয়ালিটি ট্র্যাক পাওয়া যায়নি"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showQualityDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Rotation Mode Dialog (Auto / Landscape / Portrait)
        if (showRotationDialog) {
            AlertDialog(
                onDismissRequest = { showRotationDialog = false },
                title = { Text(Lang.t("স্ক্রিন রোটেশন")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RotationMode.entries.forEach { mode ->
                            val desc = when (mode) {
                                RotationMode.AUTO -> Lang.t("ফোন ঘোরালে অটো ঘুরবে")
                                RotationMode.LANDSCAPE -> Lang.t("সর্বদা ল্যান্ডস্কেপে রাখবে")
                                RotationMode.PORTRAIT -> Lang.t("সর্বদা পোর্ট্রেটে রাখবে")
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        applyRotationMode(mode)
                                        showRotationDialog = false
                                        hudOverlay = HudOverlay(mode.iconGlyph, Lang.t(mode.labelKey))
                                    }
                                    .padding(vertical = 12.dp, horizontal = 12.dp)
                                    .testTag("player_rotation_${mode.name.lowercase(Locale.US)}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${mode.iconGlyph}  ${Lang.t(mode.labelKey)}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (mode == rotationMode) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                if (mode == rotationMode) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showRotationDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Decoder & Stream Format Dialog
        if (showDecoderDialog) {
            AlertDialog(
                onDismissRequest = { showDecoderDialog = false },
                title = { Text(Lang.t("ডিকোডার ও ফরম্যাট")) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Lang.t("ডিকোডার"),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary
                        )
                        DecoderMode.entries.forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        decoderMode = m
                                        PrefsStore.prefs(this@PlayerActivity).edit()
                                            .putString("player_decoder_mode", m.name)
                                            .apply()
                                        autoSwitchedToSw = false
                                        showDecoderDialog = false
                                        startFromCurrentConfig(currentPos())
                                    }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(m.label)
                                if (m == decoderMode) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                        Text(
                            text = Lang.t("স্ট্রিম ফরম্যাট"),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary
                        )
                        StreamFormat.entries.forEach { f ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        streamFormat = f
                                        showDecoderDialog = false
                                        startExo(currentPos(), forceSw = activeSw)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(f.label)
                                if (f == streamFormat) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDecoderDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Speed Dialog
        if (showSpeedDialog) {
            val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
            AlertDialog(
                onDismissRequest = { showSpeedDialog = false },
                title = { Text(Lang.t("গতি")) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        speeds.forEach { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        speed = s
                                        exoPlayer?.playbackParameters = PlaybackParameters(s)
                                        showSpeedDialog = false
                                    }
                                    .padding(vertical = 11.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${formatSpeed(s)}x", fontFamily = JetBrainsMonoFamily)
                                if (s == speed) {
                                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSpeedDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Audio Track Dialog
        if (showAudioDialog) {
            AlertDialog(
                onDismissRequest = { showAudioDialog = false },
                title = { Text(Lang.t("অডিও ট্র্যাক")) },
                text = {
                    if (audioTracks.isEmpty()) {
                        Text(Lang.t("অডিও ট্র্যাক নেই"))
                    } else {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            audioTracks.forEach { opt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = opt.supported) {
                                            val p = exoPlayer ?: return@clickable
                                            val g = p.currentTracks.groups.getOrNull(opt.groupIndex) ?: return@clickable
                                            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                                                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, opt.trackIndex))
                                                .build()
                                            showAudioDialog = false
                                        }
                                        .padding(vertical = 12.dp, horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = opt.label,
                                        color = if (opt.supported) cs.onSurface else cs.onSurfaceVariant
                                    )
                                    if (opt.selected) {
                                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAudioDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Subtitles / Captions Dialog
        if (showSubtitleDialog) {
            AlertDialog(
                onDismissRequest = { showSubtitleDialog = false },
                title = { Text(Lang.t("সাবটাইটেল")) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val p = exoPlayer
                                    if (p != null) {
                                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                            .build()
                                    }
                                    showSubtitleDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(Lang.t("বন্ধ"))
                            if (subtitleTracks.none { it.selected }) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (subtitleTracks.isEmpty()) {
                            Text(
                                text = Lang.t("সাবটাইটেল নেই"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        } else {
                            subtitleTracks.forEach { opt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = opt.supported) {
                                            val p = exoPlayer ?: return@clickable
                                            val g = p.currentTracks.groups.getOrNull(opt.groupIndex) ?: return@clickable
                                            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, opt.trackIndex))
                                                .build()
                                            showSubtitleDialog = false
                                        }
                                        .padding(vertical = 12.dp, horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(opt.label)
                                    if (opt.selected) {
                                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSubtitleDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }

        // Video Technical Info Dialog
        if (showInfoDialog) {
            AlertDialog(
                onDismissRequest = { showInfoDialog = false },
                title = { Text(Lang.t("ভিডিও তথ্য")) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InfoLine(Lang.t("ডিকোডার"), "${decoderBadge()} (${decoderMode.label})")
                        if (videoWidth > 0 && videoHeight > 0) {
                            InfoLine(Lang.t("রেজোলিউশন"), "${videoWidth}×${videoHeight}")
                        }
                        if (videoCodecLabel.isNotEmpty()) InfoLine(Lang.t("ভিডিও কোডেক"), videoCodecLabel)
                        if (audioCodecLabel.isNotEmpty()) InfoLine(Lang.t("অডিও কোডেক"), audioCodecLabel)
                        InfoLine(Lang.t("স্ট্রিম ফরম্যাট"), streamFormat.label)
                        InfoLine("URL", url)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { copyStreamUrl() }) { Text(Lang.t("লিংক কপি")) }
                },
                dismissButton = {
                    TextButton(onClick = { showInfoDialog = false }) { Text(Lang.t("বন্ধ")) }
                }
            )
        }
    }

    @Composable
    private fun ControlPill(
        iconRes: Int,
        text: String,
        active: Boolean,
        tag: String,
        onClick: () -> Unit
    ) {
        val cs = MaterialTheme.colorScheme
        Surface(
            color = if (active) cs.primary.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(
                1.dp,
                if (active) cs.primary.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.18f)
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onClick)
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = text,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    @Composable
    private fun InfoLine(label: String, value: String) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    private fun formatSpeed(s: Float): String {
        return if (s == s.toInt().toFloat()) s.toInt().toString()
        else String.format(Locale.US, "%.2f", s).trimEnd('0').trimEnd('.')
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hrs = totalSec / 3600L
        val min = (totalSec % 3600L) / 60L
        val sec = totalSec % 60L
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, min, sec)
        } else {
            String.format(Locale.US, "%d:%02d", min, sec)
        }
    }
}

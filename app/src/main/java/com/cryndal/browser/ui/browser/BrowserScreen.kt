/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.browser

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets as PlatformWindowInsets
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cryndal.browser.R
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.BrowserRole
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.media.Downloader
import com.cryndal.browser.media.Tube
import com.cryndal.browser.media.Updater
import com.cryndal.browser.ui.extensions.PendingUserScriptInstallDialog
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import com.cryndal.browser.ui.theme.toBareHex6
import java.util.Locale

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    isDarkTheme: Boolean,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPasswords: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenAdBlock: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val focusManager = LocalFocusManager.current

    val isEn by Lang.isEnFlow.collectAsState()
    val langCode by Lang.langFlow.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val retainedTabIds by viewModel.retainedTabIds.collectAsState()
    val addressText by viewModel.addressText.collectAsState()
    val isUrlFocused by viewModel.isUrlFocused.collectAsState()
    val overlay by viewModel.overlay.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val downloadLastError by viewModel.downloadLastError.collectAsState()
    val downloadHistory by viewModel.downloadHistory.collectAsState()
    val doneBanner by viewModel.doneBanner.collectAsState()
    val autofillPrompt by viewModel.autofillPrompt.collectAsState()
    val saveCredPrompt by viewModel.saveCredPrompt.collectAsState()
    val pendingSsl by viewModel.pendingSsl.collectAsState()
    val linkSheet by viewModel.linkSheet.collectAsState()
    val mediaPicker by viewModel.mediaPicker.collectAsState()
    val mediaResolveStatus by viewModel.mediaResolveStatus.collectAsState()
    val mediaResolvingUrl by viewModel.mediaResolvingUrl.collectAsState()
    val videoPlayerPicker by viewModel.videoPlayerPicker.collectAsState()
    val tubePicker by viewModel.tubePicker.collectAsState()
    val tubeInstallPhase by viewModel.tubeInstallPhase.collectAsState()
    val downloadPicker by viewModel.downloadPicker.collectAsState()
    val downloadConfirm by viewModel.downloadConfirm.collectAsState()
    val pendingTorrent by viewModel.pendingTorrent.collectAsState()
    val translateSheet by viewModel.translateSheet.collectAsState()
    val langPickerSheet by viewModel.langPickerSheet.collectAsState()
    val siteEditor by viewModel.siteEditor.collectAsState()
    val updatePrompt by viewModel.updatePrompt.collectAsState()
    val knownUpdate by viewModel.knownUpdate.collectAsState()
    val networkCheckText by viewModel.networkCheckText.collectAsState()
    val aboutDialog by viewModel.aboutDialog.collectAsState()
    val isDefaultBrowser by viewModel.isDefaultBrowser.collectAsState()
    val defaultBrowserPromptVisible by viewModel.defaultBrowserPromptVisible.collectAsState()
    val findVisible by viewModel.findVisible.collectAsState()
    val findQuery by viewModel.findQuery.collectAsState()
    val findMatchText by viewModel.findMatchText.collectAsState()
    val fullscreenView by viewModel.fullscreenView.collectAsState()
    val desktopMode by viewModel.desktopMode.collectAsState()
    val forceDark by viewModel.forceDark.collectAsState()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val jsEnabled by viewModel.jsEnabled.collectAsState()
    val imagesEnabled by viewModel.imagesEnabled.collectAsState()
    val sessionBlockedAds by viewModel.sessionBlockedAds.collectAsState()
    val closedTabs by viewModel.closedTabs.collectAsState()
    val siteSecurityVisible by viewModel.siteSecurityVisible.collectAsState()
    val pageSourceText by viewModel.pageSourceText.collectAsState()
    val readerData by viewModel.readerData.collectAsState()
    val pageQrUrl by viewModel.pageQrUrl.collectAsState()
    val pageStats by viewModel.pageStats.collectAsState()
    val profileHeader by viewModel.profileHeader.collectAsState()
    val pullToRefreshEnabled by viewModel.pullToRefreshEnabled.collectAsState()
    val undoClosedBanner by viewModel.undoClosedBanner.collectAsState()
    val blockedNavBanner by viewModel.blockedNavBanner.collectAsState()
    val jsDialogPrompt by viewModel.jsDialogPrompt.collectAsState()
    val sitePermissionPrompt by viewModel.sitePermissionPrompt.collectAsState()
    val webNotificationPrompt by viewModel.webNotificationPrompt.collectAsState()
    val siteNotifVersion by viewModel.siteNotifVersion.collectAsState()
    val webViewEpoch by viewModel.webViewEpoch.collectAsState()
    val isFullscreenBrowser by viewModel.isFullscreenBrowser.collectAsState()
    val hideBarsMode by viewModel.hideBarsMode.collectAsState()
    val topBarVisible by viewModel.topBarVisible.collectAsState()
    val bottomBarVisible by viewModel.bottomBarVisible.collectAsState()
    val showBottomAiButton by viewModel.showBottomAiButton.collectAsState()
    val userAgentPreset by viewModel.userAgentPreset.collectAsState()
    val customUserAgent by viewModel.customUserAgent.collectAsState()
    val orientationMode by viewModel.orientationMode.collectAsState()
    val textZoom by viewModel.textZoom.collectAsState()
    val savedPages by viewModel.savedPages.collectAsState()
    val sniffedResources by viewModel.sniffedResources.collectAsState()
    val networkLogs by viewModel.networkLogs.collectAsState()
    val readAloud by viewModel.readAloud.collectAsState()
    val markAdActive by viewModel.markAdActive.collectAsState()
    val pendingAdRule by viewModel.pendingAdRule.collectAsState()
    val aiChatSessions by viewModel.aiChatSessions.collectAsState()
    val activeAiChatId by viewModel.activeAiChatId.collectAsState()
    val aiMessages by viewModel.aiMessages.collectAsState()
    val aiLoading by viewModel.aiLoading.collectAsState()
    val aiStreamingText by viewModel.aiStreamingText.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val aiAvailableModels by viewModel.aiAvailableModels.collectAsState()
    val aiModelsLoading by viewModel.aiModelsLoading.collectAsState()
    val aiModelsStatus by viewModel.aiModelsStatus.collectAsState()
    val aiAttachments by viewModel.aiAttachments.collectAsState()
    val aiIncludePageContext by viewModel.aiIncludePageContext.collectAsState()
    val menuItems by viewModel.menuItems.collectAsState()
    val userAgentDialog by viewModel.userAgentDialog.collectAsState()
    val qrScannerDialog by viewModel.qrScannerDialog.collectAsState()
    val addToHomeDialog by viewModel.addToHomeDialog.collectAsState()
    val orientationDialog by viewModel.orientationDialog.collectAsState()
    val textSizeDialog by viewModel.textSizeDialog.collectAsState()
    val clearDataDialog by viewModel.clearDataDialog.collectAsState()
    val customizeMenuDialog by viewModel.customizeMenuDialog.collectAsState()
    val autoScroll by viewModel.autoScroll.collectAsState()
    val eyeCareEnabled by viewModel.eyeCareEnabled.collectAsState()
    val extractedLinks by viewModel.extractedLinks.collectAsState()
    val pageScreenshot by viewModel.pageScreenshot.collectAsState()
    val pendingScriptInstall by viewModel.pendingScriptInstall.collectAsState()
    val activeExtensionsCount by viewModel.activeExtensionsCount.collectAsState()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val cs = MaterialTheme.colorScheme

    val defaultBrowserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDefaultBrowserStatus(showResultToast = true)
    }

    val webNotifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onSystemNotificationPermissionResult(granted)
    }

    fun launchDefaultBrowserSetup() {
        if (BrowserRole.isDefault(context)) {
            viewModel.refreshDefaultBrowserStatus()
            Toast.makeText(
                context,
                Lang.t("ক্রিন্ডাল ব্রাউজার এখনই ডিফল্ট ব্রাউজার"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val roleIntent = BrowserRole.requestIntent(context)
        if (roleIntent != null) {
            try {
                defaultBrowserLauncher.launch(roleIntent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    Lang.t("এই ফোনে সেটিংস খোলা যায়নি"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            Toast.makeText(
                context,
                Lang.t("এই ফোনে সেটিংস খোলা যায়নি"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkDefaultBrowserOnStartup()
    }

    LaunchedEffect(Unit) {
        viewModel.webNotifPermissionEvents.collect {
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.onSystemNotificationPermissionResult(true)
                } else {
                    webNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                viewModel.onSystemNotificationPermissionResult(true)
            }
        }
    }

    LaunchedEffect(orientationMode) {
        activity?.requestedOrientation = orientationMode.androidOrientation
    }

    LaunchedEffect(isFullscreenBrowser) {
        val win = activity?.window ?: return@LaunchedEffect
        val ctrl = WindowCompat.getInsetsController(win, view)
        if (isFullscreenBrowser) {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        viewModel.resumeWebViews()
        onDispose {
            viewModel.pauseWebViews()
        }
    }

    LaunchedEffect(
        cs.background,
        cs.surfaceContainerLow,
        cs.surfaceContainerHigh,
        cs.onBackground,
        cs.onSurfaceVariant,
        cs.primary,
        cs.onPrimary,
        cs.outlineVariant,
        isDarkTheme
    ) {
        viewModel.updateThemeHex(
            ThemeHexSpec(
                bgHex = cs.background.toBareHex6(),
                surfaceHex = cs.surfaceContainerLow.toBareHex6(),
                surface2Hex = cs.surfaceContainerHigh.toBareHex6(),
                textHex = cs.onBackground.toBareHex6(),
                mutedHex = cs.onSurfaceVariant.toBareHex6(),
                accentHex = cs.primary.toBareHex6(),
                onAccentHex = cs.onPrimary.toBareHex6(),
                lineHex = cs.outlineVariant.toBareHex6(),
                isDark = isDarkTheme
            )
        )
    }

    LaunchedEffect(isDarkTheme) {
        val win = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(win, view).apply {
            isAppearanceLightStatusBars = !isDarkTheme
            isAppearanceLightNavigationBars = !isDarkTheme
        }
    }

    LaunchedEffect(Unit) {
        if (isUrlFocused) {
            focusManager.clearFocus()
            viewModel.onAddressFocusChanged(false)
        }
    }

    var lastBackAt by remember { mutableLongStateOf(0L) }
    BackHandler {
        when {
            fullscreenView != null -> viewModel.exitFullscreenVideo()
            markAdActive -> viewModel.stopMarkAsAd()
            isFullscreenBrowser -> viewModel.exitFullscreenBrowser()
            findVisible -> viewModel.closeFind()
            isUrlFocused -> {
                focusManager.clearFocus()
                viewModel.onAddressFocusChanged(false)
            }
            overlay != BrowserOverlay.NONE -> viewModel.setOverlay(BrowserOverlay.NONE)
            viewModel.goBack() -> Unit
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000L) {
                    viewModel.saveSession(sync = true)
                    activity?.finish()
                } else {
                    lastBackAt = now
                    Toast.makeText(context, Lang.t("বের হতে আবার Back চাপুন"), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Main Browser Layout (docked bars placed directly in Column flow so zero gap can occur)
    val density = LocalDensity.current
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    var floatingTopCardHeightPx by remember { mutableIntStateOf(0) }
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val onHomePage = viewModel.isHomeUrl(activeTab?.url)
    val topAutoHides = hideBarsMode == HideBarsMode.BOTH || hideBarsMode == HideBarsMode.TOP_ONLY
    val bottomAutoHides = hideBarsMode == HideBarsMode.BOTH || hideBarsMode == HideBarsMode.BOTTOM_ONLY
    val topDocked = !topAutoHides || onHomePage
    val bottomDocked = !bottomAutoHides || onHomePage

    val effectiveTopVisible = !isFullscreenBrowser &&
        (onHomePage || topBarVisible || findVisible || isUrlFocused || activeTab?.isLoading == true)
    val effectiveBottomVisible = !isFullscreenBrowser && !findVisible && !isImeVisible && (onHomePage || bottomBarVisible)

    val topFractionState = animateFloatAsState(
        targetValue = if (effectiveTopVisible) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "top_bar_slide"
    )

    val floatingTopCardHeightDp = with(density) { floatingTopCardHeightPx.toDp() }
    val isAiOpen = overlay == BrowserOverlay.AI_ASSISTANT
    val isAiReady = !aiConfig.customProvider.requiresApiKey || aiConfig.customApiKey.isNotBlank()

    val topBarBody: @Composable () -> Unit = {
        if (findVisible) {
            FindInPageBar(
                query = findQuery,
                matchText = findMatchText,
                onQueryChange = viewModel::updateFindQuery,
                onPrev = { viewModel.stepFind(false) },
                onNext = { viewModel.stepFind(true) },
                onClose = viewModel::closeFind
            )
        } else {
            TopAddressBar(
                tab = activeTab,
                tabCount = tabs.size,
                addressText = addressText,
                isFocused = isUrlFocused,
                knownUpdateVersion = knownUpdate?.version,
                isEn = isEn,
                onFocusChanged = viewModel::onAddressFocusChanged,
                onAddressChange = viewModel::onAddressChanged,
                onSubmit = {
                    focusManager.clearFocus()
                    viewModel.go(addressText)
                },
                onSwitchTab = { delta -> viewModel.switchAdjacentTab(delta) },
                onSecurityClick = { viewModel.setSiteSecurityVisible(true) },
                onTubeClick = { viewModel.startYouTubeDownload(activeTab?.url.orEmpty()) },
                onUpdateClick = { viewModel.openUpdatePromptFromPill() },
                onMediaDownloadClick = { viewModel.requestDownloadMedia() },
                onReloadStopClick = { viewModel.reloadOrStop() }
            )
        }
    }

    val bottomBarBody: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = cs.outlineVariant.copy(alpha = 0.45f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = { viewModel.goBack() },
                    enabled = activeTab?.canGoBack == true,
                    modifier = Modifier.testTag("nav_back_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.cd_back),
                        tint = if (activeTab?.canGoBack == true) cs.onSurface else cs.onSurface.copy(alpha = 0.28f),
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.goForward() },
                    enabled = activeTab?.canGoForward == true,
                    modifier = Modifier.testTag("nav_forward_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = stringResource(R.string.cd_forward),
                        tint = if (activeTab?.canGoForward == true) cs.onSurface else cs.onSurface.copy(alpha = 0.28f),
                        modifier = Modifier.size(21.dp)
                    )
                }

                if (showBottomAiButton) {
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("nav_ai_button")
                            .clickable {
                                if (isAiOpen) viewModel.setOverlay(BrowserOverlay.NONE)
                                else viewModel.openAiAssistant()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(15.dp),
                            color = if (isAiOpen) cs.tertiaryContainer else cs.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isAiOpen) cs.tertiary.copy(alpha = 0.65f) else cs.primary.copy(alpha = 0.30f)
                            ),
                            modifier = Modifier.size(width = 50.dp, height = 38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_ai_assistant),
                                        contentDescription = stringResource(R.string.cd_ai),
                                        tint = if (isAiOpen) cs.onTertiaryContainer else cs.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "AI",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.2.sp,
                                        color = if (isAiOpen) cs.onTertiaryContainer else cs.primary,
                                        maxLines = 1
                                    )
                                }
                                if (isAiReady && !isAiOpen) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 4.dp, end = 4.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(cs.primary)
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("nav_home_button")
                        .clickable { viewModel.goHome() },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = if (onHomePage) cs.primaryContainer else cs.surfaceContainerHigh,
                        modifier = Modifier.size(width = 46.dp, height = 38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_home),
                                contentDescription = stringResource(R.string.cd_home),
                                tint = if (onHomePage) cs.onPrimaryContainer else cs.onSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("nav_tabs_button")
                        .clickable { viewModel.setOverlay(BrowserOverlay.TABS) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(
                            2.dp,
                            if (activeTab?.isIncognito == true) cs.tertiary else cs.onSurface
                        ),
                        color = if (activeTab?.isIncognito == true) cs.tertiaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                        modifier = Modifier.size(23.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tabs.size.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (activeTab?.isIncognito == true) cs.tertiary else cs.onSurface
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("nav_menu_button")
                        .clickable { viewModel.setOverlay(BrowserOverlay.MENU) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_menu),
                        contentDescription = stringResource(R.string.cd_menu),
                        tint = cs.onSurface,
                        modifier = Modifier.size(23.dp)
                    )
                    if (activeDownloads.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(cs.primary)
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isFullscreenBrowser) {
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    } else {
                        Modifier
                    }
                )
        ) {
            // Docked Top Bar (flush Chrome Android 56dp toolbar directly above WebView)
            if (!isFullscreenBrowser && topDocked) {
                Surface(
                    shape = RectangleShape,
                    color = cs.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                    ) {
                        topBarBody()
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = cs.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                        if (activeTab?.isLoading == true) {
                            LinearProgressIndicator(
                                progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .align(Alignment.BottomCenter),
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHighest.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            // WebView & Page Overlay Layer
            val consumedWebViewInsets = if (isFullscreenBrowser) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .union(WindowInsets.navigationBars)
                    .union(WindowInsets.ime)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (!isFullscreenBrowser && !topDocked) Modifier.statusBarsPadding() else Modifier)
                    .consumeWindowInsets(consumedWebViewInsets)
            ) {
                // Active WebView Host (isolated so progress/badge updates never recompose WebView)
                val hostContext = activity ?: context
                if (activeTabId.isNotEmpty()) {
                    WebViewContainerHost(
                        hostContext = hostContext,
                        activeTabId = activeTabId,
                        retainedTabIds = retainedTabIds,
                        webViewEpoch = webViewEpoch,
                        pullToRefreshEnabled = pullToRefreshEnabled &&
                            !onHomePage &&
                            !isFullscreenBrowser &&
                            overlay == BrowserOverlay.NONE &&
                            !isUrlFocused &&
                            !findVisible,
                        onRefresh = viewModel::refreshActivePage,
                        viewModel = viewModel,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Warm Eye-Care Comfort Tint Overlay (non-touch-blocking)
                if (eyeCareEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x28FF9E2C))
                    )
                }

                val isRealActivePage = activeTab?.url?.let {
                    it.startsWith("http://") || it.startsWith("https://")
                } == true

                // Live Search Suggestions Dropdown + Current Page Quick Actions + Search Engine Switcher
                androidx.compose.animation.AnimatedVisibility(
                    visible = isUrlFocused && (suggestions.isNotEmpty() || isRealActivePage),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = if (!topDocked && floatingTopCardHeightPx > 0) floatingTopCardHeightDp + 10.dp else 6.dp,
                            start = 12.dp,
                            end = 12.dp
                        )
                ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Column {
                        if (isRealActivePage && activeTab != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(cs.surfaceContainerHighest.copy(alpha = 0.55f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeTab.title.ifBlank { viewModel.prettyUrl(activeTab.url) },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = viewModel.prettyUrl(activeTab.url),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("url", activeTab.url))
                                        focusManager.clearFocus()
                                        viewModel.onAddressFocusChanged(false)
                                        Toast.makeText(context, Lang.t("লিংক কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("omnibox_copy_url_button")
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_content_copy),
                                        contentDescription = Lang.t("কপি"),
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.onAddressFocusChanged(false)
                                        viewModel.shareCurrentPage(context, activeTab.url)
                                    },
                                    modifier = Modifier.testTag("omnibox_share_url_button")
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_share),
                                        contentDescription = Lang.t("শেয়ার"),
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                        }
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                            items(suggestions) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            focusManager.clearFocus()
                                            viewModel.go(item.target)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val iconRes = when (item.kind) {
                                        "star" -> R.drawable.ic_star
                                        "history" -> R.drawable.ic_history
                                        "public" -> R.drawable.ic_public
                                        else -> R.drawable.ic_search
                                    }
                                    Icon(painterResource(iconRes), contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        if (!item.subtitle.isNullOrEmpty()) {
                                            Text(
                                                item.subtitle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            }
                        }

                        if (addressText.trim().isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    "google_ai" to "Google AI",
                                    "google" to "Google",
                                    "duckduckgo" to "DuckDuckGo",
                                    "bing" to "Bing",
                                    "startpage" to "Startpage",
                                    "brave" to "Brave"
                                ).forEach { (id, label) ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = cs.surfaceContainerLowest,
                                        border = BorderStroke(1.dp, cs.outlineVariant),
                                        modifier = Modifier.clickable {
                                            focusManager.clearFocus()
                                            viewModel.searchWithEngine(addressText, id)
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = cs.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Autofill Floating Pill
            autofillPrompt?.let { prompt ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.primaryContainer,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_key), contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (prompt.user.isNotEmpty()) prompt.user else prompt.host,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = cs.onPrimaryContainer,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        FilledTonalButton(
                            onClick = { viewModel.applyAutofill(prompt) },
                            modifier = Modifier.testTag("autofill_use_button")
                        ) {
                            Text(Lang.t("বসান"))
                        }
                        IconButton(onClick = { viewModel.dismissAutofill() }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_close), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Download Done Banner
            doneBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.secondaryContainer,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .widthIn(max = 540.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(Lang.t("ডাউনলোড সম্পন্ন"), style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer)
                            Text(banner.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = cs.onSecondaryContainer)
                        }
                        TextButton(
                            onClick = {
                                viewModel.dismissDoneBanner()
                                val m = banner.mime.lowercase(Locale.US)
                                val isMedia = m.startsWith("video/") || m.startsWith("audio/") ||
                                    banner.name.endsWith(".mp4", true) || banner.name.endsWith(".mp3", true)
                                if (isMedia && banner.uriString.isNotEmpty()) {
                                    viewModel.openPlayer(banner.uriString, banner.name)
                                } else if (banner.uriString.isNotEmpty()) {
                                    try {
                                        val i = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(banner.uriString), banner.mime.ifEmpty { "*/*" })
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(i)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, Lang.t("খোলার মতো অ্যাপ নেই"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Text(Lang.t("ওপেন"))
                        }
                        IconButton(onClick = viewModel::dismissDoneBanner) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_close))
                        }
                    }
                }
            }
            // Fullscreen Exit Pill
            if (isFullscreenBrowser) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceContainerHigh.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .testTag("exit_fullscreen_pill")
                        .clickable { viewModel.exitFullscreenBrowser() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_fullscreen_exit),
                            contentDescription = "Exit full-screen",
                            tint = cs.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Exit full-screen",
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurface
                        )
                    }
                }
            }

            // Read Aloud Floating Mini-Player
            if (readAloud.isActive) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .widthIn(max = 560.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_read_aloud),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = readAloud.title.ifBlank { "Ler em voz alta" },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Part ${readAloud.currentChunk} of ${readAloud.totalChunks}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.primaryContainer,
                            modifier = Modifier.clickable {
                                val nextSpeed = when (readAloud.speed) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    else -> 1.0f
                                }
                                viewModel.setReadAloudSpeed(nextSpeed)
                            }
                        ) {
                            Text(
                                text = "${readAloud.speed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(onClick = viewModel::toggleReadAloudPause) {
                            Icon(
                                painter = painterResource(if (readAloud.isPaused) R.drawable.ic_play_arrow else R.drawable.ic_pause),
                                contentDescription = stringResource(R.string.cd_play_pause)
                            )
                        }
                        IconButton(onClick = viewModel::stopReadAloud) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cd_close)
                            )
                        }
                    }
                }
            }

            // Auto-Scroll Hands-Free Floating Controller
            if (autoScroll.isActive && !readAloud.isActive) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .testTag("auto_scroll_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        listOf(0.5f to "0.5x", 1f to "1x", 2f to "2x", 3f to "3x").forEach { (spd, lbl) ->
                            val selected = kotlin.math.abs(autoScroll.speedMultiplier - spd) < 0.05f
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) cs.primary else cs.surfaceContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { viewModel.setAutoScrollSpeed(spd) }
                            ) {
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = viewModel::toggleAutoScrollPause,
                            modifier = Modifier.testTag("auto_scroll_pause_button")
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (autoScroll.isPaused) R.drawable.ic_play_arrow else R.drawable.ic_pause
                                ),
                                contentDescription = stringResource(R.string.cd_play_pause),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = viewModel::stopAutoScroll,
                            modifier = Modifier.testTag("auto_scroll_stop_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cd_close),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Mark as Ad Floating Banner / Selector Confirmation
            if (markAdActive) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.errorContainer,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .widthIn(max = 560.dp)
                ) {
                    val rule = pendingAdRule
                    if (rule != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Block this element on ${rule.host}?",
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onErrorContainer
                            )
                            Text(
                                text = rule.selector,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = cs.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = viewModel::stopMarkAsAd) {
                                    Text(Lang.t("বাতিল"), color = cs.onErrorContainer)
                                }
                                Spacer(Modifier.width(6.dp))
                                Button(onClick = viewModel::confirmPendingAdRule) {
                                    Text("Bloquear")
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ad_mark),
                                contentDescription = null,
                                tint = cs.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Toque em um banner ou elemento da página para ocultá-lo",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::stopMarkAsAd) {
                                Text("Concluir", color = cs.onErrorContainer)
                            }
                        }
                    }
                }
            }

            // Floating Undo Closed Tab Banner (Chrome-style)
            undoClosedBanner?.let { banner ->
                if (!findVisible && !isFullscreenBrowser && overlay == BrowserOverlay.NONE &&
                    !readAloud.isActive && !autoScroll.isActive && !markAdActive && doneBanner == null
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.inverseSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .widthIn(max = 520.dp)
                            .testTag("undo_closed_tab_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Lang.t("ট্যাব বন্ধ হয়েছে"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.inverseOnSurface.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = banner.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.inverseOnSurface
                                )
                            }
                            TextButton(
                                onClick = viewModel::undoClosedTabBanner,
                                modifier = Modifier.testTag("undo_closed_tab_action")
                            ) {
                                Text(
                                    text = Lang.t("ফিরিয়ে আনুন"),
                                    color = cs.inversePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = viewModel::dismissUndoClosedBanner) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = cs.inverseOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Floating Blocked Popup / Redirect Banner with "Open anyway"
            blockedNavBanner?.let { banner ->
                if (!findVisible && !isFullscreenBrowser && overlay == BrowserOverlay.NONE &&
                    !readAloud.isActive && !autoScroll.isActive && !markAdActive &&
                    doneBanner == null && undoClosedBanner == null
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.inverseSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .widthIn(max = 520.dp)
                            .testTag("blocked_nav_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield),
                                contentDescription = null,
                                tint = cs.inversePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (banner.isPopup) Lang.t("পপআপ ব্লক হয়েছে") else Lang.t("রিডাইরেক্ট ব্লক হয়েছে"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.inverseOnSurface.copy(alpha = 0.82f)
                                )
                                Text(
                                    text = if (banner.originHost.isNotBlank() && banner.originHost != banner.host) {
                                        banner.originHost + " \u2192 " + banner.host
                                    } else banner.host,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.inverseOnSurface
                                )
                                if (banner.reason.isNotBlank()) {
                                    Text(
                                        text = banner.reason,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.inverseOnSurface.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            if (banner.needsDecision) {
                                TextButton(
                                    onClick = viewModel::blockPopupForSite,
                                    modifier = Modifier.testTag("blocked_nav_block_site")
                                ) {
                                    Text(
                                        text = Lang.t("ব্লক করুন"),
                                        color = cs.inverseOnSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            TextButton(
                                onClick = viewModel::openBlockedNavAnyway,
                                modifier = Modifier.testTag("blocked_nav_open_anyway")
                            ) {
                                Text(
                                    text = if (banner.needsDecision) Lang.t("অনুমতি দিন") else Lang.t("তবুও খুলুন"),
                                    color = cs.inversePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = viewModel::dismissBlockedNavBanner,
                                modifier = Modifier.testTag("blocked_nav_dismiss")
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = cs.inverseOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            }

            // Bottom Bar in Column flow so it never overlaps website bottom/login buttons
            if (!isFullscreenBrowser && !findVisible) {
                if (bottomDocked) {
                    if (!isImeVisible) {
                        Surface(
                            shape = RectangleShape,
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            bottomBarBody()
                        }
                    }
                } else {
                    AnimatedVisibility(
                        visible = effectiveBottomVisible,
                        enter = expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = tween(180)
                        ) + fadeIn(tween(150)),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = tween(160)
                        ) + fadeOut(tween(130))
                    ) {
                        Surface(
                            shape = RectangleShape,
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            bottomBarBody()
                        }
                    }
                }
            }
        }

        // Floating Top Bar (only when top auto-hide is enabled on web pages)
        if (!isFullscreenBrowser && !topDocked) {
            AnimatedTopBarContainer(
                visible = true,
                fractionState = topFractionState,
                topBarHeightPx = topBarHeightPx,
                onMeasuredHeight = { topBarHeightPx = it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = cs.surfaceContainerLowest.copy(alpha = 0.98f),
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { floatingTopCardHeightPx = it.height }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        topBarBody()
                        if (activeTab?.isLoading == true) {
                            LinearProgressIndicator(
                                progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .height(2.dp)
                                    .align(Alignment.BottomCenter),
                                color = cs.primary,
                                trackColor = Color.Transparent
                            )
                        }
                    }
                }
            }
        }
    }

    // Overlays
    when (overlay) {
        BrowserOverlay.TABS -> TabSwitcherOverlay(
            tabs = tabs,
            activeTabId = activeTabId,
            canReopenClosedTab = closedTabs.isNotEmpty(),
            onSelectTab = viewModel::selectTab,
            onCloseTab = viewModel::closeTab,
            onMoveTab = viewModel::moveTab,
            onNewTab = { incognito -> viewModel.openTab(null, incognito) },
            onReopenClosedTab = viewModel::reopenLastClosedTab,
            onCloseAll = viewModel::closeAllTabs,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.MENU -> {
            val isRealPage = activeTab?.url?.let { it.startsWith("http://") || it.startsWith("https://") } == true
            MainMenuSheet(
                profileHeader = profileHeader,
                menuItems = menuItems,
                isRealPage = isRealPage,
                isDarkTheme = isDarkTheme,
                isIncognito = activeTab?.isIncognito == true,
                isBookmarked = activeTab?.url?.let { u -> bookmarks.any { it.url == u } } == true,
                desktopMode = desktopMode,
                isFullscreen = isFullscreenBrowser,
                imagesEnabled = imagesEnabled,
                adBlockEnabled = adBlockEnabled,
                readAloudActive = readAloud.isActive,
                markAdActive = markAdActive,
                autoScrollActive = autoScroll.isActive,
                eyeCareActive = eyeCareEnabled,
                isAiReady = !aiConfig.customProvider.requiresApiKey || aiConfig.customApiKey.isNotBlank(),
                canReopenClosedTab = closedTabs.isNotEmpty(),
                activeDownloadCount = activeDownloads.size,
                activeExtensionsCount = activeExtensionsCount,
                isDefaultBrowser = isDefaultBrowser,
                onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) },
                onOpenProfile = onOpenProfile,
                onExitApp = {
                    viewModel.saveSession()
                    activity?.finish()
                },
                onTool = { tool -> viewModel.runBrowserTool(tool, activity) },
                onAction = { action ->
                    when (action) {
                        MenuActionId.NIGHT_MODE -> viewModel.toggleNightMode()
                        MenuActionId.BOOKMARKS -> viewModel.setOverlay(BrowserOverlay.BOOKMARKS)
                        MenuActionId.HISTORY -> viewModel.setOverlay(BrowserOverlay.HISTORY)
                        MenuActionId.DOWNLOADS -> viewModel.setOverlay(BrowserOverlay.DOWNLOADS)
                        MenuActionId.INCOGNITO -> viewModel.openTab(null, incognito = true)
                        MenuActionId.SHARE -> viewModel.shareCurrentPage(context)
                        MenuActionId.ADD_BOOKMARK -> viewModel.toggleBookmark()
                        MenuActionId.DESKTOP_SITE -> viewModel.toggleDesktopMode()
                        MenuActionId.EXTENSIONS -> onOpenExtensions()
                        MenuActionId.SETTINGS -> onOpenSettings()
                        MenuActionId.FIND_IN_PAGE -> viewModel.openFindInPage()
                        MenuActionId.SAVE_PAGE -> viewModel.savePageOffline(context)
                        MenuActionId.SAVED_PAGES -> viewModel.openSavedPagesOverlay()
                        MenuActionId.TRANSLATE -> viewModel.setTranslateSheet(true)
                        MenuActionId.VIEW_SOURCE -> viewModel.openPageSource()
                        MenuActionId.FULLSCREEN -> viewModel.toggleFullscreenBrowser()
                        MenuActionId.SHOW_IMAGES -> viewModel.toggleImagesPref()
                        MenuActionId.RESOURCE_SNIFFER -> viewModel.openResourceSniffer()
                        MenuActionId.USER_AGENT -> viewModel.setUserAgentDialog(true)
                        MenuActionId.NETWORK_LOG -> viewModel.setOverlay(BrowserOverlay.NETWORK_LOG)
                        MenuActionId.SCAN_QR -> viewModel.setQrScannerDialog(true)
                        MenuActionId.ADD_TO_HOME -> viewModel.setAddToHomeDialog(true)
                        MenuActionId.READ_ALOUD -> {
                            if (readAloud.isActive) viewModel.stopReadAloud() else viewModel.startReadAloud()
                        }
                        MenuActionId.AI_ASSISTANT -> viewModel.openAiAssistant()
                        MenuActionId.ORIENTATION -> viewModel.setOrientationDialog(true)
                        MenuActionId.AD_BLOCKING -> viewModel.toggleAdBlockPref()
                        MenuActionId.MARK_AS_AD -> {
                            if (markAdActive) viewModel.stopMarkAsAd() else viewModel.startMarkAsAd()
                        }
                        MenuActionId.TEXT_SIZE -> viewModel.setTextSizeDialog(true)
                        MenuActionId.CLEAR_DATA -> viewModel.setClearDataDialog(true)
                        MenuActionId.DEFAULT_BROWSER -> launchDefaultBrowserSetup()
                        MenuActionId.CUSTOMIZE_MENU -> viewModel.setCustomizeMenuDialog(true)
                    }
                }
            )
        }

        BrowserOverlay.READER -> readerData?.let { reader ->
            ReaderOverlay(
                data = reader,
                onShare = { viewModel.shareCurrentPage(context, reader.url) },
                onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
            )
        }

        BrowserOverlay.BOOKMARKS -> BookmarksSheet(
            items = bookmarks,
            onOpenUrl = { u ->
                viewModel.setOverlay(BrowserOverlay.NONE)
                viewModel.go(u)
            },
            onDelete = viewModel::removeBookmark,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.HISTORY -> HistorySheet(
            items = history,
            videos = viewModel.watchHistory(),
            onOpenUrl = { u ->
                viewModel.setOverlay(BrowserOverlay.NONE)
                viewModel.go(u)
            },
            onDeleteItem = viewModel::removeHistoryItem,
            onClearAll = viewModel::clearHistory,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.DOWNLOADS -> DownloadsSheet(
            active = activeDownloads,
            records = downloadHistory,
            lastError = downloadLastError,
            onTogglePauseActive = viewModel::togglePauseDownload,
            onCancelActive = viewModel::cancelDownload,
            onDeleteRecord = viewModel::removeDownloadRecord,
            onPlayMedia = { uri, name ->
                viewModel.setOverlay(BrowserOverlay.NONE)
                viewModel.openPlayer(uri, name)
            },
            onClearRecords = { PrefsStore.clearDownloads(context) },
            onAddMagnet = viewModel::startTorrent,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.SAVED_PAGES -> SavedPagesSheet(
            pages = savedPages,
            onOpen = viewModel::openSavedOfflinePage,
            onShare = { page -> viewModel.shareSavedOfflinePage(context, page) },
            onDelete = viewModel::deleteSavedOfflinePage,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.RESOURCE_SNIFFER -> ResourceSnifferSheet(
            items = sniffedResources,
            onPlay = { res ->
                viewModel.setOverlay(BrowserOverlay.NONE)
                viewModel.openPlayer(res.url, res.label)
            },
            onDownload = { res ->
                viewModel.setOverlay(BrowserOverlay.NONE)
                viewModel.askDownload(res.url, null, null, viewModel.mediaMime(res.url, res.kind), 0L)
            },
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.NETWORK_LOG -> NetworkLogSheet(
            logs = networkLogs,
            onClear = viewModel::clearNetworkLogs,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        BrowserOverlay.AI_ASSISTANT -> AiAssistantSheet(
            pageTitle = activeTab?.title.orEmpty(),
            pageUrl = activeTab?.url.orEmpty(),
            chatSessions = aiChatSessions,
            activeChatId = activeAiChatId,
            messages = aiMessages,
            streamingText = aiStreamingText,
            isLoading = aiLoading,
            aiConfig = aiConfig,
            availableModels = aiAvailableModels,
            modelsLoading = aiModelsLoading,
            modelsStatus = aiModelsStatus,
            attachments = aiAttachments,
            includePageContext = aiIncludePageContext,
            getSavedProviderCreds = viewModel::savedProviderCredentials,
            onNewChat = viewModel::startNewAiChat,
            onSelectChat = viewModel::selectAiChat,
            onDeleteChat = viewModel::deleteAiChat,
            onSelectModel = viewModel::selectAiModel,
            onSelectThinkingLevel = viewModel::setAiThinkingLevel,
            onTogglePageContext = viewModel::setAiIncludePageContext,
            onRefreshModels = { viewModel.refreshAiModels() },
            onAddAttachments = viewModel::addAiAttachments,
            onRemoveAttachment = viewModel::removeAiAttachment,
            onSaveCustomConfig = viewModel::saveCustomApiConfig,
            onOpenFreeApiProvider = viewModel::openFreeApiProviderPage,
            onSendPrompt = viewModel::sendAiPrompt,
            onClear = viewModel::clearAiMessages,
            onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
        )

        else -> Unit
    }

    // Fullscreen HTML5 Video
    fullscreenView?.let { custom ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = {
                    FrameLayout(context).apply {
                        (custom.parent as? ViewGroup)?.removeView(custom)
                        addView(
                            custom,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // Dialogs & Pickers
    if (siteSecurityVisible) {
        val activeUrl = activeTab?.url.orEmpty()
        val activeHost = remember(activeUrl) {
            try { Uri.parse(activeUrl).host } catch (_: Exception) { null }
        }
        val adStats by AdBlock.statsFlow.collectAsState()
        val siteAllowlisted = remember(activeHost, adStats.allowlistedHosts) {
            AdBlock.isSiteAllowlisted(activeHost)
        }
        val redirectsAllowed = remember(activeHost, adStats.redirectAllowlistedHosts) {
            AdBlock.isRedirectAllowedForSite(activeHost)
        }
        val siteNotifAllowed = remember(activeUrl, activeTab?.isIncognito, siteNotifVersion) {
            viewModel.isSiteNotificationsAllowed(
                url = activeUrl,
                isIncognito = activeTab?.isIncognito == true
            )
        }
        SiteSecuritySheet(
            url = activeUrl,
            isIncognito = activeTab?.isIncognito == true,
            blockedAdsOnTab = activeTab?.blockedAds ?: 0,
            blockedPopupsOnTab = activeTab?.blockedPopups ?: 0,
            blockedRedirectsOnTab = activeTab?.blockedRedirects ?: 0,
            sessionBlockedAds = sessionBlockedAds,
            adBlockEnabled = adBlockEnabled,
            siteAllowlisted = siteAllowlisted,
            redirectsAllowedOnSite = redirectsAllowed,
            jsEnabled = jsEnabled,
            imagesEnabled = imagesEnabled,
            desktopMode = desktopMode,
            notificationsAllowed = siteNotifAllowed,
            onToggleAdBlock = viewModel::toggleAdBlockPref,
            onToggleSiteAllowlist = viewModel::toggleSiteAllowlist,
            onToggleSiteRedirects = viewModel::toggleSiteRedirectGuard,
            onOpenAdBlockSettings = {
                viewModel.setSiteSecurityVisible(false)
                onOpenAdBlock()
            },
            onToggleJs = viewModel::toggleJsPref,
            onToggleImages = viewModel::toggleImagesPref,
            onToggleDesktop = viewModel::toggleDesktopMode,
            onToggleNotifications = {
                viewModel.toggleSiteNotifications(
                    url = activeUrl,
                    isIncognito = activeTab?.isIncognito == true
                )
            },
            onOpenReader = viewModel::openReaderMode,
            onOpenSource = viewModel::openPageSource,
            onSaveOffline = { viewModel.savePageOffline(context) },
            onClearSiteCookies = { viewModel.clearSiteCookies(activeUrl) },
            onDismiss = { viewModel.setSiteSecurityVisible(false) }
        )
    }

    pageSourceText?.let { (url, src) ->
        PageSourceDialog(
            url = url,
            source = src,
            onDismiss = viewModel::dismissPageSource
        )
    }

    pendingSsl?.let { ssl ->
        SslWarningDialog(
            warning = ssl,
            onContinue = { viewModel.resolveSslWarning(true) },
            onBack = { viewModel.resolveSslWarning(false) }
        )
    }

    linkSheet?.let { sheet ->
        LinkContextSheet(
            data = sheet,
            onOpenNewTab = { url, priv -> viewModel.openTab(url, priv) },
            onDownload = { url -> viewModel.askDownload(url, null, null, viewModel.mediaMime(url, null), 0L) },
            onShare = { url -> viewModel.shareCurrentPage(context, url) },
            onDismiss = viewModel::dismissLinkSheet
        )
    }

    mediaPicker?.let { items ->
        MediaPickerSheet(
            pageUrl = activeTab?.url.orEmpty(),
            userAgent = viewModel.mediaUserAgent(),
            items = items,
            resolveStatus = mediaResolveStatus,
            resolvingUrl = mediaResolvingUrl,
            onDownload = { m -> viewModel.downloadMediaCandidate(m) },
            onPlay = { m -> viewModel.playMediaCandidate(m) },
            onRescan = { viewModel.requestDownloadMedia() },
            onDismiss = viewModel::dismissMediaPicker
        )
    }

    videoPlayerPicker?.let { items ->
        MediaPickerDialog(
            title = Lang.t("ভিডিও বাছুন"),
            items = items,
            onSelect = { m ->
                viewModel.dismissVideoPlayerPicker()
                viewModel.openPlayer(m.url, m.label)
            },
            onDismiss = viewModel::dismissVideoPlayerPicker
        )
    }

    tubePicker?.let { data ->
        TubePickerDialog(
            data = data,
            tubeInstalled = viewModel.isTubeHelperInstalled(),
            installPhase = tubeInstallPhase,
            onHelperApp = { viewModel.launchOrDownloadTubeHelper(data.pageUrl, data.fileName) },
            onRetryInstall = viewModel::startTubeInstall,
            onInstallApk = viewModel::relaunchTubeApkInstall,
            onShare = { viewModel.shareCurrentPage(context, data.pageUrl) },
            onDismiss = viewModel::dismissTubePicker
        )
    }

    downloadConfirm?.let { confirm ->
        DownloadConfirmDialog(
            data = confirm,
            onConfirm = viewModel::confirmDownload,
            onDismiss = viewModel::dismissDownloadConfirm
        )
    }

    pendingTorrent?.let {
        // Mesma escolha de pasta da janela de download normal.
        var folder by remember(pendingTorrent) {
            mutableStateOf(
                com.cryndal.browser.media.DownloadFolder.normalize(
                    com.cryndal.browser.media.DownloadFolder.current(context)
                )
            )
        }
        var favorites by remember(pendingTorrent) {
            mutableStateOf(com.cryndal.browser.media.DownloadFolder.favorites(context))
        }
        val folderPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            if (uri != null) {
                folder = com.cryndal.browser.media.DownloadFolder.remember(context, uri)
                favorites = com.cryndal.browser.media.DownloadFolder.favorites(context)
            }
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissTorrent,
            title = { Text("Baixar torrent?") },
            text = {
                val name = try {
                    android.net.Uri.parse(pendingTorrent).getQueryParameter("dn")
                        ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                } catch (_: Exception) { null }
                Column {
                    if (!name.isNullOrBlank()) {
                        Text(name, fontWeight = FontWeight.Bold, maxLines = 2)
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        "Tamanho e arquivos só aparecem depois de achar as fontes. " +
                            "Enquanto baixa, ele também envia pedaços pra outros; ao terminar, para de enviar."
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Pasta de destino", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                folder = com.cryndal.browser.media.DownloadFolder.rememberValue(
                                    context,
                                    com.cryndal.browser.media.DownloadFolder.SYSTEM_DOWNLOADS
                                )
                            }
                            .height(38.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = com.cryndal.browser.media.DownloadFolder
                                .isSystemDownloads(folder),
                            onClick = {
                                folder = com.cryndal.browser.media.DownloadFolder.rememberValue(
                                    context,
                                    com.cryndal.browser.media.DownloadFolder.SYSTEM_DOWNLOADS
                                )
                            },
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            com.cryndal.browser.media.DownloadFolder.SYSTEM_DOWNLOADS_LABEL,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                    }
                    favorites.forEach { favorite ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    folder = com.cryndal.browser.media.DownloadFolder
                                        .rememberValue(context, favorite.folder)
                                }
                                .height(38.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = folder == favorite.folder,
                                onClick = {
                                    folder = com.cryndal.browser.media.DownloadFolder
                                        .rememberValue(context, favorite.folder)
                                },
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                favorite.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clickable { folderPicker.launch(null) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Escolher pasta…",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        com.cryndal.browser.media.DownloadFolder.rememberValue(context, folder)
                        viewModel.confirmTorrent()
                    },
                    enabled = folder.isNotEmpty()
                ) { Text("Baixar") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissTorrent) { Text("Cancelar") }
            }
        )
    }

    downloadPicker?.let { picker ->
        DownloadManagerPickerDialog(
            data = picker,
            onChoose = { pkg -> viewModel.chooseDownloadTarget(picker, pkg) },
            onDismiss = viewModel::dismissDownloadPicker
        )
    }

    saveCredPrompt?.let { prompt ->
        SavePasswordDialog(
            prompt = prompt,
            onSave = { viewModel.resolveSaveCredPrompt(true) },
            onDismiss = { viewModel.resolveSaveCredPrompt(false) }
        )
    }

    siteEditor?.let { (isAdd, site) ->
        SiteEditorDialog(
            isAdd = isAdd,
            initial = site,
            onSave = viewModel::saveSiteFromEditor,
            onDismiss = viewModel::closeSiteEditor
        )
    }

    if (translateSheet) {
        TranslateOptionsDialog(
            onTranslateNow = { viewModel.injectTranslate(forceRun = true) },
            onOriginal = viewModel::revertTranslation,
            onPickLanguage = { viewModel.setLangPickerSheet(true) },
            onDismiss = { viewModel.setTranslateSheet(false) }
        )
    }

    if (langPickerSheet) {
        TranslateLanguagePickerDialog(
            onPicked = {
                viewModel.setLangPickerSheet(false)
                viewModel.injectTranslate(forceRun = true)
            },
            onDismiss = { viewModel.setLangPickerSheet(false) }
        )
    }

    updatePrompt?.let { up ->
        UpdateAvailableDialog(
            data = up,
            onDownload = { data ->
                viewModel.dismissUpdatePrompt()
                if (data.apkUrl != null) {
                    viewModel.askDownload(data.apkUrl, null, null, "application/vnd.android.package-archive", 0L)
                } else {
                    val target = data.releaseUrl.ifEmpty { Updater.RELEASES }
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                    } catch (_: Exception) {}
                }
            },
            onDismiss = viewModel::dismissUpdatePrompt
        )
    }

    networkCheckText?.let { text ->
        NetworkCheckDialog(
            text = text,
            onDismiss = viewModel::dismissNetworkCheck
        )
    }

    if (aboutDialog) {
        AboutDialog(
            onCheckUpdates = { viewModel.checkUpdates(manual = true) },
            onNetworkCheck = viewModel::runNetworkCheck,
            onDismiss = { viewModel.setAboutDialog(false) }
        )
    }

    if (userAgentDialog) {
        UserAgentDialog(
            currentPreset = userAgentPreset,
            customUa = customUserAgent,
            onSelect = viewModel::applyUserAgent,
            onDismiss = { viewModel.setUserAgentDialog(false) }
        )
    }

    if (qrScannerDialog) {
        QrScannerDialog(
            onResult = viewModel::handleQrResult,
            onDismiss = { viewModel.setQrScannerDialog(false) }
        )
    }

    if (addToHomeDialog) {
        AddToHomeChoiceDialog(
            onPinToLauncher = viewModel::pinToAndroidHomeScreen,
            onAddToHyperGrid = viewModel::addCurrentToHome,
            onDismiss = { viewModel.setAddToHomeDialog(false) }
        )
    }

    if (orientationDialog) {
        OrientationDialog(
            current = orientationMode,
            onSelect = viewModel::setOrientationMode,
            onDismiss = { viewModel.setOrientationDialog(false) }
        )
    }

    if (textSizeDialog) {
        TextSizeDialog(
            currentZoom = textZoom,
            onChangeZoom = viewModel::setTextZoom,
            onDismiss = { viewModel.setTextSizeDialog(false) }
        )
    }

    if (clearDataDialog) {
        ClearDataDialog(
            onClear = viewModel::clearSelectedData,
            onDismiss = { viewModel.setClearDataDialog(false) }
        )
    }

    if (customizeMenuDialog) {
        CustomizeMenuDialog(
            items = menuItems,
            onSave = viewModel::saveMenuConfig,
            onReset = viewModel::resetMenuConfig,
            onDismiss = { viewModel.setCustomizeMenuDialog(false) }
        )
    }

    pendingScriptInstall?.let { pending ->
        PendingUserScriptInstallDialog(
            pending = pending,
            onInstall = viewModel::confirmPendingUserScriptInstall,
            onDismiss = viewModel::dismissPendingUserScriptInstall
        )
    }

    pageQrUrl?.let { qrUrl ->
        PageQrDialog(
            url = qrUrl,
            onShare = { u -> viewModel.shareCurrentPage(context, u) },
            onDismiss = viewModel::dismissPageQr
        )
    }

    pageStats?.let { stats ->
        PageStatsDialog(
            stats = stats,
            onDismiss = viewModel::dismissPageStats
        )
    }

    extractedLinks?.let { links ->
        ExtractedLinksSheet(
            links = links,
            onOpenInNewTab = { url ->
                viewModel.dismissExtractedLinks()
                viewModel.openTab(url, activeTab?.isIncognito == true)
            },
            onDismiss = viewModel::dismissExtractedLinks
        )
    }

    pageScreenshot?.let { (shotTitle, shotBitmap) ->
        PageScreenshotDialog(
            title = shotTitle,
            bitmap = shotBitmap,
            onSaveToGallery = { viewModel.saveScreenshotToGallery(shotBitmap) },
            onShare = { viewModel.shareScreenshot(context, shotBitmap) },
            onDismiss = viewModel::dismissPageScreenshot
        )
    }

    jsDialogPrompt?.let { prompt ->
        JsWebDialog(
            prompt = prompt,
            onConfirm = { input -> viewModel.resolveJsDialog(true, input) },
            onCancel = { viewModel.resolveJsDialog(false) }
        )
    }

    sitePermissionPrompt?.let { prompt ->
        SitePermissionDialog(
            prompt = prompt,
            onAllow = { viewModel.resolveSitePermission(true) },
            onDeny = { viewModel.resolveSitePermission(false) }
        )
    }

    webNotificationPrompt?.let { prompt ->
        WebNotificationPermissionDialog(
            prompt = prompt,
            onAllow = { viewModel.resolveWebNotificationPrompt(true) },
            onBlock = { viewModel.resolveWebNotificationPrompt(false) }
        )
    }

    if (defaultBrowserPromptVisible) {
        DefaultBrowserPromptDialog(
            onSetDefault = {
                viewModel.dismissDefaultBrowserPrompt(neverAskAgain = false)
                launchDefaultBrowserSetup()
            },
            onLater = {
                viewModel.dismissDefaultBrowserPrompt(neverAskAgain = false)
            },
            onNeverAskAgain = {
                viewModel.dismissDefaultBrowserPrompt(neverAskAgain = true)
            }
        )
    }
}

@Composable
private fun WebViewContainerHost(
    hostContext: Context,
    activeTabId: String,
    retainedTabIds: List<String>,
    webViewEpoch: Int,
    pullToRefreshEnabled: Boolean,
    onRefresh: () -> Unit,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val triggerPx = remember(density) { with(density) { 112.dp.toPx() } }

    var pullDistancePx by remember { mutableFloatStateOf(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }
    val animatedPullPx by animateFloatAsState(
        targetValue = pullDistancePx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pull_refresh_offset"
    )
    val progress = (animatedPullPx / triggerPx).coerceIn(0f, 1.25f)

    Box(modifier = modifier) {
        AndroidView(
            factory = {
                PullRefreshWebContainer(hostContext).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { container ->
                @Suppress("UNUSED_VARIABLE")
                val epoch = webViewEpoch
                container.pullEnabled = pullToRefreshEnabled
                container.maxPullPx = triggerPx * 1.45f
                container.triggerPx = triggerPx
                container.onPullOffset = { px ->
                    pullDistancePx = px
                    if (px >= triggerPx && !triggeredHaptic) {
                        triggeredHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (px < triggerPx * 0.85f) {
                        triggeredHaptic = false
                    }
                }
                container.onTriggeredRefresh = {
                    pullDistancePx = 0f
                    triggeredHaptic = false
                    onRefresh()
                }
                // Keep recent tabs attached behind the active one. Detaching a
                // WebView on every switch made pages reload and re-verify;
                // hidden retained tabs stay alive, active stays on top.
                val activeWebView = viewModel.getOrCreateWebView(hostContext, activeTabId)
                val orderedIds = retainedTabIds.filter { it != activeTabId } + activeTabId
                val wanted = orderedIds.mapNotNull { id ->
                    if (id == activeTabId) activeWebView else viewModel.webViewForTab(id)
                }.distinct()
                val current = (0 until container.childCount).map { container.getChildAt(it) }
                if (current != wanted) {
                    wanted.forEach { wv ->
                        (wv.parent as? ViewGroup)?.let { parent ->
                            if (parent !== container) parent.removeView(wv)
                        }
                    }
                    container.removeAllViews()
                    wanted.forEach { wv ->
                        container.addView(
                            wv,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
                wanted.forEach { wv ->
                    wv.fitsSystemWindows = false
                    wv.setPadding(0, 0, 0, 0)
                    ViewCompat.setOnApplyWindowInsetsListener(wv) { _, _ ->
                        WindowInsetsCompat.CONSUMED
                    }
                    val isActive = wv === activeWebView
                    wv.visibility = if (isActive) View.VISIBLE else View.INVISIBLE
                    wv.isClickable = isActive
                    wv.isFocusable = isActive
                    wv.importantForAccessibility = if (isActive) {
                        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    } else {
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    }
                }
                activeWebView.bringToFront()
                activeWebView.onResume()
            },
            onRelease = { container ->
                container.removeAllViews()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (animatedPullPx > 4f) {
            val ready = progress >= 1f
            Surface(
                shape = CircleShape,
                color = if (ready) cs.primaryContainer else cs.surfaceContainerHigh,
                shadowElevation = 6.dp,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, if (ready) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(42.dp)
                    .graphicsLayer {
                        translationY = (animatedPullPx * 0.72f) - 24f
                        val scale = (0.72f + progress * 0.28f).coerceIn(0.72f, 1.05f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (progress * 1.35f).coerceIn(0f, 1f)
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (ready) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = cs.primary
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = Lang.t("রিলোড"),
                            tint = cs.primary,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    rotationZ = progress * 270f
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopAddressBar(
    tab: TabSnapshot?,
    tabCount: Int,
    addressText: String,
    isFocused: Boolean,
    knownUpdateVersion: String?,
    isEn: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onAddressChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onSwitchTab: (Int) -> Boolean,
    onSecurityClick: () -> Unit,
    onTubeClick: () -> Unit,
    onUpdateClick: () -> Unit,
    onMediaDownloadClick: () -> Unit,
    onReloadStopClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 46.dp.toPx() } }

    val url = tab?.url.orEmpty()
    val isIncognito = tab?.isIncognito == true
    val blockedCount = tab?.blockedAds ?: 0
    val isReal = url.startsWith("http://") || url.startsWith("https://")
    val isHttps = url.startsWith("https://")
    val isYt = Tube.isYouTube(url)

    var textFieldValue by remember { mutableStateOf(TextFieldValue(addressText)) }
    var wasFocused by remember { mutableStateOf(false) }
    LaunchedEffect(addressText) {
        if (addressText != textFieldValue.text) {
            textFieldValue = textFieldValue.copy(
                text = addressText,
                selection = if (isFocused) TextRange(addressText.length) else TextRange.Zero
            )
        }
    }

    val urlVisualTransformation = remember(isFocused, isReal, cs.onSurface, cs.onSurfaceVariant) {
        if (isFocused || !isReal) {
            VisualTransformation.None
        } else {
            VisualTransformation { original ->
                val raw = original.text
                val schemeIdx = raw.indexOf("://")
                if (schemeIdx >= 0) {
                    val hostStart = schemeIdx + 3
                    val slashIdx = raw.indexOf('/', hostStart)
                    val hostEnd = if (slashIdx > hostStart) slashIdx else raw.length
                    val muted = cs.onSurfaceVariant.copy(alpha = 0.68f)
                    val annotated = buildAnnotatedString {
                        append(raw)
                        addStyle(SpanStyle(color = muted), 0, hostStart)
                        addStyle(SpanStyle(color = cs.onSurface, fontWeight = FontWeight.Medium), hostStart, hostEnd)
                        if (hostEnd < raw.length) {
                            addStyle(SpanStyle(color = muted), hostEnd, raw.length)
                        }
                    }
                    TransformedText(annotated, OffsetMapping.Identity)
                } else {
                    TransformedText(original, OffsetMapping.Identity)
                }
            }
        }
    }

    var pillSwipePx by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = when {
                isIncognito -> cs.tertiaryContainer.copy(alpha = 0.55f)
                isFocused -> cs.surfaceContainerLowest
                else -> cs.surfaceContainer
            },
            border = BorderStroke(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> cs.primary
                    isIncognito -> cs.tertiary.copy(alpha = 0.5f)
                    else -> cs.outlineVariant.copy(alpha = 0.55f)
                }
            ),
            tonalElevation = if (isFocused) 2.dp else 0.dp,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .graphicsLayer {
                    translationX = (pillSwipePx * 0.25f).coerceIn(-28f, 28f)
                }
                .pointerInput(isFocused, tabCount) {
                    if (isFocused || tabCount <= 1) return@pointerInput
                    var accum = 0f
                    var switched = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            accum = 0f
                            switched = false
                        },
                        onDragEnd = {
                            pillSwipePx = 0f
                            accum = 0f
                            switched = false
                        },
                        onDragCancel = {
                            pillSwipePx = 0f
                            accum = 0f
                            switched = false
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            accum += dragAmount
                            pillSwipePx = accum
                            if (!switched && kotlin.math.abs(accum) >= swipeThresholdPx) {
                                val delta = if (accum > 0f) -1 else 1
                                if (onSwitchTab(delta)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                switched = true
                                pillSwipePx = 0f
                            }
                        }
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 5.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(width = 36.dp, height = 44.dp)
                        .testTag("security_icon_button")
                        .clickable(onClick = onSecurityClick),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isIncognito -> cs.tertiaryContainer
                            isHttps -> cs.primaryContainer
                            isReal -> cs.errorContainer.copy(alpha = 0.65f)
                            else -> cs.surfaceContainerHigh
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val iconRes = when {
                                isIncognito -> R.drawable.ic_privacy_tip
                                isHttps -> R.drawable.ic_lock
                                else -> R.drawable.ic_public
                            }
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = stringResource(R.string.cd_security),
                                tint = when {
                                    isIncognito -> cs.onTertiaryContainer
                                    isHttps -> cs.onPrimaryContainer
                                    isReal -> cs.onErrorContainer
                                    else -> cs.onSurfaceVariant
                                },
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = Lang.t("লিখুন বা সার্চ করুন"),
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { next ->
                            textFieldValue = next
                            if (next.text != addressText) {
                                onAddressChange(next.text)
                            }
                        },
                        singleLine = true,
                        visualTransformation = urlVisualTransformation,
                        textStyle = TextStyle(
                            color = cs.onSurface,
                            fontFamily = if (isFocused) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                            fontWeight = if (isFocused) FontWeight.Normal else FontWeight.Medium,
                            fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Go,
                            keyboardType = KeyboardType.Uri
                        ),
                        keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input")
                            .onFocusChanged { focusState ->
                                val now = focusState.isFocused
                                if (now && !wasFocused) {
                                    val t = textFieldValue.text
                                    textFieldValue = textFieldValue.copy(
                                        text = t,
                                        selection = TextRange(0, t.length)
                                    )
                                }
                                wasFocused = now
                                onFocusChanged(now)
                            }
                    )
                }

                if (!isFocused && blockedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.9f),
                        modifier = Modifier
                            .padding(end = 3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onSecurityClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield),
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = blockedCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isFocused && addressText.isNotEmpty()) {
                    IconButton(onClick = { onAddressChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.cd_clear),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else if (isReal) {
                    IconButton(
                        onClick = onReloadStopClick,
                        modifier = Modifier.testTag("reload_stop_button")
                    ) {
                        Icon(
                            painter = painterResource(if (tab?.isLoading == true) R.drawable.ic_close else R.drawable.ic_refresh),
                            contentDescription = if (tab?.isLoading == true) stringResource(R.string.cd_stop) else stringResource(R.string.cd_reload),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (isYt) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tube_pill_button")
                    .clickable(onClick = onTubeClick),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.primary,
                    shadowElevation = 1.dp,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = Lang.t("ডাউনলোড করুন"),
                            tint = cs.onPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        } else if (isReal) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toolbar_download_button")
                    .clickable(onClick = onMediaDownloadClick),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_play_arrow),
                            contentDescription = Lang.t("প্লে"),
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        if (knownUpdateVersion != null && !isFocused) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.tertiaryContainer,
                border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("update_pill_button")
                    .clickable(onClick = onUpdateClick)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "↑ $knownUpdateVersion",
                        color = cs.onTertiaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FindInPageBar(
    query: String,
    matchText: String,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainerHigh,
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(17.dp), tint = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(Lang.t("পেজে খুঁজুন"), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("find_in_page_input")
                    )
                }
                if (matchText.isNotEmpty()) {
                    Text(matchText, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
        }
        IconButton(onClick = onPrev, modifier = Modifier.testTag("find_prev_button")) {
            Icon(painterResource(R.drawable.ic_keyboard_arrow_up), contentDescription = Lang.t("আগের"))
        }
        IconButton(onClick = onNext, modifier = Modifier.testTag("find_next_button")) {
            Icon(painterResource(R.drawable.ic_keyboard_arrow_down), contentDescription = Lang.t("পরের"))
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("find_close_button")) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_close))
        }
    }
}

@Composable
private fun AnimatedTopBarContainer(
    visible: Boolean,
    fractionState: State<Float>,
    topBarHeightPx: Int,
    onMeasuredHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shouldCompose by remember { derivedStateOf { fractionState.value > 0.01f } }
    if (!visible || !shouldCompose) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeight(it.height) }
            .graphicsLayer {
                val f = fractionState.value
                translationY = -(1f - f) * (topBarHeightPx + 32f)
                alpha = f
            }
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        content()
    }
}

private class PullRefreshWebContainer(context: Context) : FrameLayout(context) {
    var pullEnabled: Boolean = true
    var triggerPx: Float = 280f
    var maxPullPx: Float = 400f
    var onPullOffset: ((Float) -> Unit)? = null
    var onTriggeredRefresh: (() -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val startPullPx = maxOf(touchSlop * 4.5f, context.resources.displayMetrics.density * 36f)
    private var downX = 0f
    private var downY = 0f
    private var minYDuringGesture = 0f
    private var downScrollY = 0
    private var lastPullPx = 0f
    private var dragging = false
    private var blockedByAngle = false
    private var domCheckState = DOM_CLEAR
    private var gestureToken = 0

    init {
        fitsSystemWindows = false
        setPadding(0, 0, 0, 0)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
    }

    private fun canChildScrollUp(): Boolean {
        val child = if (childCount > 0) getChildAt(0) else return true
        return child.scrollY > 2 || child.canScrollVertically(-1)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!pullEnabled) {
            resetDrag()
            return false
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                minYDuringGesture = ev.y
                lastPullPx = 0f
                dragging = false
                gestureToken++
                val child = if (childCount > 0) getChildAt(0) else null
                downScrollY = child?.scrollY ?: 0
                blockedByAngle = canChildScrollUp()
                if (!blockedByAngle && child is WebView && child.settings.javaScriptEnabled) {
                    domCheckState = DOM_PENDING
                    val token = gestureToken
                    val px = ev.x
                    val py = ev.y
                    val js = "(function(px,py){try{" +
                        "var dpr=window.devicePixelRatio||1;" +
                        "var se=document.scrollingElement||document.documentElement;" +
                        "if((window.scrollY||0)>2||(se&&se.scrollTop>2))return 1;" +
                        "var el=document.elementFromPoint(px/dpr,py/dpr);" +
                        "while(el&&el!==document.documentElement){" +
                        "if(el.tagName==='IFRAME'||el.tagName==='CANVAS'||el.tagName==='VIDEO')return 2;" +
                        "if(el.scrollTop>2)return 1;" +
                        "var st=getComputedStyle(el);var oy=st.overflowY;" +
                        "if((oy==='auto'||oy==='scroll'||oy==='overlay')&&el.scrollHeight>el.clientHeight+4){" +
                        "if(el.scrollTop>1)return 1;" +
                        "if(st.overscrollBehaviorY==='contain'||st.overscrollBehaviorY==='none')return 2;" +
                        "}" +
                        "if(st.touchAction==='none'||st.touchAction==='pan-x')return 2;" +
                        "el=el.parentElement;" +
                        "}" +
                        "var b=document.body?getComputedStyle(document.body):null;" +
                        "var de=getComputedStyle(document.documentElement);" +
                        "if((b&&(b.overscrollBehaviorY==='contain'||b.overscrollBehaviorY==='none'))||" +
                        "(de&&(de.overscrollBehaviorY==='contain'||de.overscrollBehaviorY==='none')))return 2;" +
                        "return 0;}catch(e){return 0;}})($px,$py)"
                    try {
                        child.evaluateJavascript(js) { res ->
                            if (gestureToken == token) {
                                val trimmed = res?.trim()?.trim('"')
                                domCheckState = if (trimmed == "0") DOM_CLEAR else DOM_BLOCKED
                            }
                        }
                    } catch (_: Throwable) {
                        domCheckState = DOM_CLEAR
                    }
                } else {
                    domCheckState = if (blockedByAngle) DOM_BLOCKED else DOM_CLEAR
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                resetDrag()
                blockedByAngle = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.y < minYDuringGesture) minYDuringGesture = ev.y
                if (blockedByAngle || ev.pointerCount > 1) return false
                val curScrollY = if (childCount > 0) getChildAt(0).scrollY else 0
                if (curScrollY != downScrollY || canChildScrollUp()) {
                    blockedByAngle = true
                    return false
                }
                if (minYDuringGesture < downY - touchSlop) {
                    blockedByAngle = true
                    return false
                }
                if (domCheckState == DOM_BLOCKED) {
                    blockedByAngle = true
                    return false
                }
                if (domCheckState == DOM_PENDING) {
                    return false
                }
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (kotlin.math.abs(dx) > touchSlop && kotlin.math.abs(dx) * 1.6f > kotlin.math.abs(dy)) {
                    blockedByAngle = true
                    return false
                }
                if (dy > startPullPx && dy > kotlin.math.abs(dx) * 2.2f) {
                    dragging = true
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetDrag()
            }
        }
        return dragging
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!dragging) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dy = (ev.y - downY - startPullPx).coerceAtLeast(0f)
                val damped = (dy * 0.42f).coerceAtMost(maxPullPx)
                lastPullPx = damped
                onPullOffset?.invoke(damped)
            }
            MotionEvent.ACTION_UP -> {
                val fired = lastPullPx >= triggerPx
                resetDrag()
                if (fired) {
                    onTriggeredRefresh?.invoke()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                resetDrag()
            }
        }
        return true
    }

    private fun resetDrag() {
        if (dragging || lastPullPx > 0f) {
            onPullOffset?.invoke(0f)
        }
        dragging = false
        blockedByAngle = false
        domCheckState = DOM_CLEAR
        lastPullPx = 0f
    }

    companion object {
        private const val DOM_PENDING = 0
        private const val DOM_CLEAR = 1
        private const val DOM_BLOCKED = 2
    }

    override fun dispatchApplyWindowInsets(insets: PlatformWindowInsets): PlatformWindowInsets {
        return consumedPlatformInsets(insets)
    }

    override fun onApplyWindowInsets(insets: PlatformWindowInsets): PlatformWindowInsets {
        return consumedPlatformInsets(insets)
    }

    private fun consumedPlatformInsets(insets: PlatformWindowInsets): PlatformWindowInsets {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PlatformWindowInsets.CONSUMED
        } else {
            @Suppress("DEPRECATION")
            insets.consumeSystemWindowInsets()
        }
    }
}


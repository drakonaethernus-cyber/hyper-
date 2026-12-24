/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.browser

import android.content.ClipData
import android.content.ContentValues
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cryndal.browser.R
import com.cryndal.browser.ai.AiAttachment
import com.cryndal.browser.ai.AiChatSession
import com.cryndal.browser.ai.AiConfigState
import com.cryndal.browser.ai.AiMessage
import com.cryndal.browser.ai.AiThinkingLevel
import com.cryndal.browser.ai.CustomApiProvider
import com.cryndal.browser.core.DownloadRecord
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.media.ActiveDownloadSnapshot
import com.cryndal.browser.media.Downloader
import com.cryndal.browser.security.Backup
import com.cryndal.browser.ui.theme.InterFamily
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen panel for menu lists (media, downloads, history, bookmarks
 * and the other list panels). The phone back button/gesture closes only
 * the panel, never the tab or the app. Small confirmations stay dialogs.
 */
@Composable
internal fun FullScreenPanel(
    onDismiss: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    BackHandler { onDismiss() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                content()
            }
        }
    }
}

@Composable
fun TabSwitcherOverlay(
    tabs: List<TabSnapshot>,
    activeTabId: String,
    canReopenClosedTab: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onMoveTab: (String, String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onReopenClosedTab: () -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var filter by remember { mutableStateOf("") }
    val visibleTabs = remember(tabs, filter) {
        val q = filter.trim().lowercase(Locale.US)
        if (q.isEmpty()) tabs else tabs.filter {
            it.title.lowercase(Locale.US).contains(q) || it.url.lowercase(Locale.US).contains(q)
        }
    }
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var draggedTabId by remember { mutableStateOf<String?>(null) }
    var dragStartCenter by remember { mutableStateOf(Offset.Zero) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val latestOnMoveTab by rememberUpdatedState(onMoveTab)
    val latestDraggedId by rememberUpdatedState(draggedTabId)

    LaunchedEffect(tabs) {
        val cur = draggedTabId
        if (cur != null && tabs.none { it.id == cur }) {
            draggedTabId = null
            dragOffset = Offset.Zero
        }
    }
    LaunchedEffect(activeTabId) {
        val idx = visibleTabs.indexOfFirst { it.id == activeTabId }
        if (idx >= 0) {
            gridState.scrollToItem(idx)
        }
    }

    val reorderEnabled = filter.isBlank() && visibleTabs.size > 1

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${tabs.size} ${Lang.t("ট্যাব")}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canReopenClosedTab) {
                        IconButton(
                            onClick = onReopenClosedTab,
                            modifier = Modifier.testTag("reopen_closed_tab_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_undo),
                                contentDescription = Lang.t("বন্ধ ট্যাব ফিরিয়ে আনুন")
                            )
                        }
                    }
                    TextButton(
                        onClick = onCloseAll,
                        modifier = Modifier.testTag("close_all_tabs_button")
                    ) {
                        Text(Lang.t("সব বন্ধ করুন"))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_tab_switcher_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }
            }

            if (tabs.size > 1) {
                Text(
                    text = Lang.t("ট্যাব ধরে রেখে সাজান · ডানে স্লাইড করে বন্ধ করুন"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (tabs.size > 4) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text(Lang.t("ট্যাব খুঁজুন")) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (filter.isNotEmpty()) {
                            IconButton(onClick = { filter = "" }) {
                                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_clear), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 152.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleTabs, key = { it.id }) { tab ->
                    val selected = tab.id == activeTabId
                    val isDragged = draggedTabId == tab.id
                    val cardScale by animateFloatAsState(
                        targetValue = if (isDragged) 1.05f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "tabCardScale"
                    )
                    val swipeAnim = remember(tab.id) { Animatable(0f) }
                    var cardWidthPx by remember(tab.id) { mutableFloatStateOf(0f) }
                    var thresholdCrossed by remember(tab.id) { mutableStateOf(false) }

                    val currentItemInfo = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == tab.id }
                    val dragTranslation = if (isDragged && currentItemInfo != null) {
                        val currentCenter = Offset(
                            currentItemInfo.offset.x + currentItemInfo.size.width / 2f,
                            currentItemInfo.offset.y + currentItemInfo.size.height / 2f
                        )
                        val pointerCenter = dragStartCenter + dragOffset
                        pointerCenter - currentCenter
                    } else {
                        Offset.Zero
                    }

                    val border = when {
                        isDragged -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                        selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        tab.isIncognito -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    }

                    val swipeProgress = if (cardWidthPx > 0f) {
                        (swipeAnim.value / (cardWidthPx * 0.35f)).coerceIn(0f, 1f)
                    } else 0f

                    val itemContainerModifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.95f)
                        .zIndex(if (isDragged) 10f else 0f)
                        .let { base -> if (isDragged) base else base.animateItem() }
                        .onSizeChanged { cardWidthPx = it.width.toFloat() }
                        .pointerInput(tab.id, reorderEnabled) {
                            if (!reorderEnabled) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    val info = gridState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == tab.id }
                                    if (info != null) {
                                        draggedTabId = tab.id
                                        dragStartCenter = Offset(
                                            info.offset.x + info.size.width / 2f,
                                            info.offset.y + info.size.height / 2f
                                        )
                                        dragOffset = Offset.Zero
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    if (latestDraggedId != tab.id) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffset += dragAmount
                                    val pointerCenter = dragStartCenter + dragOffset
                                    val hovered = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        pointerCenter.x >= item.offset.x &&
                                            pointerCenter.x <= item.offset.x + item.size.width &&
                                            pointerCenter.y >= item.offset.y &&
                                            pointerCenter.y <= item.offset.y + item.size.height
                                    }
                                    val targetId = hovered?.key as? String
                                    if (targetId != null && targetId != tab.id) {
                                        latestOnMoveTab(tab.id, targetId)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = {
                                    draggedTabId = null
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = {
                                    draggedTabId = null
                                    dragOffset = Offset.Zero
                                }
                            )
                        }
                        .pointerInput(tab.id) {
                            var totalDrag = 0f
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    totalDrag = swipeAnim.value
                                    thresholdCrossed = false
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (latestDraggedId != null) return@detectHorizontalDragGestures
                                    val next = (totalDrag + dragAmount).coerceAtLeast(0f)
                                    if (next > 0f || totalDrag > 0f) {
                                        change.consume()
                                        totalDrag = next
                                        scope.launch { swipeAnim.snapTo(next) }
                                        val threshold = (cardWidthPx * 0.35f).coerceAtLeast(72f)
                                        val over = next >= threshold
                                        if (over && !thresholdCrossed) {
                                            thresholdCrossed = true
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else if (!over && thresholdCrossed) {
                                            thresholdCrossed = false
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (latestDraggedId != null) return@detectHorizontalDragGestures
                                    val threshold = (cardWidthPx * 0.35f).coerceAtLeast(72f)
                                    if (swipeAnim.value >= threshold) {
                                        val exitX = (cardWidthPx * 1.25f).coerceAtLeast(360f)
                                        scope.launch {
                                            swipeAnim.animateTo(
                                                targetValue = exitX,
                                                animationSpec = tween(durationMillis = 180)
                                            )
                                            onCloseTab(tab.id)
                                        }
                                    } else {
                                        scope.launch {
                                            swipeAnim.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        swipeAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            )
                        }

                    Box(
                        modifier = itemContainerModifier
                    ) {
                        if (swipeAnim.value > 2f && !isDragged) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        MaterialTheme.colorScheme.errorContainer.copy(
                                            alpha = 0.35f + 0.65f * swipeProgress
                                        )
                                    )
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.alpha(0.35f + 0.65f * swipeProgress)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = Lang.t("বন্ধ করুন"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = if (isDragged) dragTranslation.x else swipeAnim.value
                                    translationY = if (isDragged) dragTranslation.y else 0f
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    shape = RoundedCornerShape(18.dp)
                                    shadowElevation = if (isDragged) 16.dp.toPx() else 0f
                                    alpha = if (!isDragged && cardWidthPx > 0f && swipeAnim.value > 0f) {
                                        (1f - (swipeAnim.value / (cardWidthPx * 1.1f)) * 0.55f)
                                            .coerceIn(0.35f, 1f)
                                    } else 1f
                                }
                                .testTag("tab_card_${tab.id}")
                                .clickable(enabled = !isDragged) { onSelectTab(tab.id) },
                            shape = RoundedCornerShape(18.dp),
                            border = border,
                            colors = CardDefaults.cardColors(
                                containerColor = if (tab.isIncognito) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                }
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 0.dp, top = 0.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (tab.isIncognito) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_privacy_tip),
                                            contentDescription = stringResource(R.string.cd_private_badge),
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = tab.title.ifBlank { Lang.t("নতুন ট্যাব") },
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCloseTab(tab.id) },
                                        modifier = Modifier.testTag("close_tab_${tab.id}")
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = stringResource(R.string.cd_close),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = tab.thumb
                                    if (thumb != null && !thumb.isRecycled) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = null,
                                            alignment = Alignment.TopCenter,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = if (tab.url.startsWith("file://")) Lang.t("হোম") else tab.url.take(36),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { onNewTab(true) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("new_private_tab_button")
                ) {
                    Icon(painterResource(R.drawable.ic_privacy_tip), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Lang.t("ব্যক্তিগত ট্যাব"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { onNewTab(false) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("new_tab_button")
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Lang.t("নতুন ট্যাব"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
}
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainMenuSheet(
    profileHeader: Pair<String, ImageBitmap?>,
    menuItems: List<MenuConfigItem>,
    isRealPage: Boolean,
    isDarkTheme: Boolean,
    isIncognito: Boolean,
    isBookmarked: Boolean,
    desktopMode: Boolean,
    isFullscreen: Boolean,
    imagesEnabled: Boolean,
    adBlockEnabled: Boolean,
    readAloudActive: Boolean,
    markAdActive: Boolean,
    autoScrollActive: Boolean,
    eyeCareActive: Boolean,
    isAiReady: Boolean,
    canReopenClosedTab: Boolean,
    activeDownloadCount: Int,
    activeExtensionsCount: Int = 0,
    isDefaultBrowser: Boolean,
    onDismiss: () -> Unit,
    onOpenProfile: () -> Unit,
    onExitApp: () -> Unit,
    onTool: (BrowserToolId) -> Unit,
    onAction: (MenuActionId) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profileName = profileHeader.first
    val avatarBitmap = profileHeader.second

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showToolsHub by remember { mutableStateOf(false) }

    val visibleActions = remember(menuItems) {
        val visible = menuItems.filter { it.visible }.map { it.id }
        if (visible.isEmpty()) MenuActionId.entries else visible
    }
    val pages = remember(visibleActions) { visibleActions.chunked(10) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size.coerceAtLeast(1) })

    BackHandler(enabled = showToolsHub) {
        showToolsHub = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            // Drag pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(cs.outlineVariant)
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (showToolsHub) {
                ToolsHubHeader(
                    onBack = { showToolsHub = false },
                    onClose = onDismiss
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToolsHubContent(
                    isRealPage = isRealPage,
                    autoScrollActive = autoScrollActive,
                    eyeCareActive = eyeCareActive,
                    canReopenClosedTab = canReopenClosedTab,
                    onPick = { tool ->
                        showToolsHub = false
                        onDismiss()
                        onTool(tool)
                    }
                )
            } else {
                // Modern Header Card: Profile on left, Quick status / page chips on right
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .testTag("menu_profile_row")
                                .clickable {
                                    onDismiss()
                                    onOpenProfile()
                                }
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(cs.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (avatarBitmap != null) {
                                    Image(
                                        bitmap = avatarBitmap,
                                        contentDescription = stringResource(R.string.cd_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_backup),
                                        contentDescription = stringResource(R.string.cd_avatar),
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Backups e Senhas",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Senhas, histórico e favoritos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isIncognito) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .background(cs.tertiaryContainer, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = Lang.t("প্রাইভেট"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onTertiaryContainer
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerHigh, CircleShape)
                                .testTag("menu_collapse_button")
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cd_close),
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .testTag("main_menu_pager")
                ) { pageIndex ->
                    val pageItems = pages.getOrElse(pageIndex) { emptyList() }
                    val row1 = pageItems.take(5)
                    val row2 = pageItems.drop(5).take(5)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MenuGridRow(
                            items = row1,
                            isRealPage = isRealPage,
                            isDarkTheme = isDarkTheme,
                            isIncognito = isIncognito,
                            isBookmarked = isBookmarked,
                            desktopMode = desktopMode,
                            isFullscreen = isFullscreen,
                            imagesEnabled = imagesEnabled,
                            adBlockEnabled = adBlockEnabled,
                            readAloudActive = readAloudActive,
                            markAdActive = markAdActive,
                            isAiReady = isAiReady,
                            activeDownloadCount = activeDownloadCount,
                            activeExtensionsCount = activeExtensionsCount,
                            isDefaultBrowser = isDefaultBrowser,
                            modifier = Modifier.weight(1f),
                            onTileClick = { id ->
                                onDismiss()
                                onAction(id)
                            }
                        )
                        MenuGridRow(
                            items = row2,
                            isRealPage = isRealPage,
                            isDarkTheme = isDarkTheme,
                            isIncognito = isIncognito,
                            isBookmarked = isBookmarked,
                            desktopMode = desktopMode,
                            isFullscreen = isFullscreen,
                            imagesEnabled = imagesEnabled,
                            adBlockEnabled = adBlockEnabled,
                            readAloudActive = readAloudActive,
                            markAdActive = markAdActive,
                            isAiReady = isAiReady,
                            activeDownloadCount = activeDownloadCount,
                            activeExtensionsCount = activeExtensionsCount,
                            isDefaultBrowser = isDefaultBrowser,
                            modifier = Modifier.weight(1f),
                            onTileClick = { id ->
                                onDismiss()
                                onAction(id)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Page Dots + Footer Quick Actions
                if (pages.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pages.size) { index ->
                            val selected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (selected) 22.dp else 7.dp,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "menu_dot"
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(7.dp)
                                    .width(dotWidth)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) cs.primary else cs.outlineVariant
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val toolsShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(toolsShape)
                            .background(cs.primaryContainer.copy(alpha = 0.72f), toolsShape)
                            .testTag("menu_tools_hub_pill")
                            .clickable { showToolsHub = true }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tools),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = Lang.t("ব্রাউজার টুলস"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(toolsShape)
                            .background(cs.surfaceContainer, toolsShape)
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), toolsShape)
                            .clickable {
                                onDismiss()
                                onAction(MenuActionId.CUSTOMIZE_MENU)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_customize_grid),
                            contentDescription = Lang.t("Customize menu"),
                            tint = cs.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(toolsShape)
                            .background(cs.errorContainer.copy(alpha = 0.6f), toolsShape)
                            .testTag("menu_exit_button")
                            .clickable {
                                onDismiss()
                                onExitApp()
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_exit_power),
                            contentDescription = "Sair do navegador",
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsHubHeader(
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = cs.surfaceContainer,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                    tint = cs.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = Lang.t("ব্রাউজার টুলস"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = cs.surfaceContainer,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cd_close),
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private data class ToolEntry(
    val tool: BrowserToolId,
    @DrawableRes val iconRes: Int,
    val title: String,
    val subtitle: String,
    val enabled: Boolean = true,
    val active: Boolean = false
)

@Composable
private fun ToolsHubContent(
    isRealPage: Boolean,
    autoScrollActive: Boolean,
    eyeCareActive: Boolean,
    canReopenClosedTab: Boolean,
    onPick: (BrowserToolId) -> Unit
) {
    val readingAndMediaTools = listOf(
        ToolEntry(
            BrowserToolId.AUTO_SCROLL,
            R.drawable.ic_speed,
            Lang.t("অটো স্ক্রল"),
            Lang.t("হাত না লাগিয়েই পেজ ধীরে ধীরে স্ক্রল করে"),
            enabled = isRealPage,
            active = autoScrollActive
        ),
        ToolEntry(
            BrowserToolId.EYE_CARE_FILTER,
            R.drawable.ic_palette,
            Lang.t("আই-কেয়ার ফিল্টার"),
            Lang.t("চোখের আরামের জন্য নরম ওয়ার্ম স্ক্রিন টিণ্ট"),
            active = eyeCareActive
        ),
        ToolEntry(
            BrowserToolId.READER_MODE,
            R.drawable.ic_reader,
            Lang.t("রিডার মোড"),
            "Clean distraction-free article view",
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.PLAY_VIDEO,
            R.drawable.ic_play_circle,
            Lang.t("প্লেয়ারে চালান"),
            "Watch page media in built-in player",
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.PAGE_SCREENSHOT,
            R.drawable.ic_camera,
            Lang.t("ওয়েবপেজ স্ক্রিনশট"),
            Lang.t("বর্তমান পেজের পরিষ্কার ছবি তুলে সেভ বা শেয়ার করুন"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.PRINT_PAGE,
            R.drawable.ic_print,
            Lang.t("প্রিন্ট"),
            "Print webpage or export as PDF",
            enabled = isRealPage
        )
    )
    val linkAndSharingTools = listOf(
        ToolEntry(
            BrowserToolId.EXTRACT_LINKS,
            R.drawable.ic_public,
            Lang.t("পেজের সব লিংক"),
            Lang.t("এই পেজের সব লিংক এক জায়গায় দেখুন ও কপি করুন"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.COPY_CLEAN_URL,
            R.drawable.ic_content_copy,
            Lang.t("ক্লিন লিংক কপি"),
            Lang.t("ট্র্যাকিং প্যারামিটার বাদ দিয়ে লিংক কপি করে"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.PAGE_QR,
            R.drawable.ic_qr_scanner,
            Lang.t("পেজের QR কোড"),
            Lang.t("অন্য ফোনে স্ক্যান করে খুলুন"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.PAGE_STATS,
            R.drawable.ic_info,
            Lang.t("পেজ ইনস্পেক্টর"),
            Lang.t("শব্দ সংখ্যা, লিংক, ছবি ও পড়ার সময় দেখুন"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.FORCE_COPY,
            R.drawable.ic_format_size,
            Lang.t("টেক্সট কপি আনলক"),
            Lang.t("কপি ব্লক করা সাইটে সিলেক্ট ও কপি চালু করে"),
            enabled = isRealPage
        )
    )
    val tabAndSiteTools = listOf(
        ToolEntry(
            BrowserToolId.SCROLL_TOP,
            R.drawable.ic_keyboard_arrow_up,
            Lang.t("একদম উপরে যান"),
            "Rolagem suave até o topo da página"
        ),
        ToolEntry(
            BrowserToolId.SCROLL_BOTTOM,
            R.drawable.ic_keyboard_arrow_down,
            Lang.t("একদম নিচে যান"),
            "Rolagem suave até o fim da página"
        ),
        ToolEntry(
            BrowserToolId.REOPEN_TAB,
            R.drawable.ic_undo,
            Lang.t("বন্ধ ট্যাব ফিরিয়ে আনুন"),
            "Restaura a guia fechada recentemente",
            enabled = canReopenClosedTab
        ),
        ToolEntry(
            BrowserToolId.AUTOFILL_LOGIN,
            R.drawable.ic_key,
            Lang.t("সংরক্ষিত লগইন বসান"),
            Lang.t("এই সাইটের সেভ করা ইউজারনেম/পাসওয়ার্ড খোঁজে"),
            enabled = isRealPage
        ),
        ToolEntry(
            BrowserToolId.CLEAR_SITE_COOKIES,
            R.drawable.ic_cookie,
            Lang.t("এই সাইটের কুকি মুছুন"),
            "Limpa os cookies só do site atual",
            enabled = isRealPage
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ToolsHubSection(Lang.t("পড়ুন ও মিডিয়া"), readingAndMediaTools, onPick)
        ToolsHubSection(Lang.t("লিংক ও শেয়ারিং"), linkAndSharingTools, onPick)
        ToolsHubSection(Lang.t("ট্যাব ও সাইট ইউটিলিটি"), tabAndSiteTools, onPick)
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ToolsHubSection(
    title: String,
    items: List<ToolEntry>,
    onPick: (BrowserToolId) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = cs.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainer,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                items.forEachIndexed { idx, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (entry.enabled) 1f else 0.45f)
                            .clickable(enabled = entry.enabled) { onPick(entry.tool) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (entry.active) cs.primary else cs.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(entry.iconRes),
                                    contentDescription = entry.title,
                                    tint = if (entry.active) cs.onPrimary else cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = entry.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (entry.active) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.primaryContainer
                            ) {
                                Text(
                                    text = Lang.t("চালু"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            color = cs.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuGridRow(
    items: List<MenuActionId>,
    isRealPage: Boolean,
    isDarkTheme: Boolean,
    isIncognito: Boolean,
    isBookmarked: Boolean,
    desktopMode: Boolean,
    isFullscreen: Boolean,
    imagesEnabled: Boolean,
    adBlockEnabled: Boolean,
    readAloudActive: Boolean,
    markAdActive: Boolean,
    isAiReady: Boolean,
    activeDownloadCount: Int,
    activeExtensionsCount: Int,
    isDefaultBrowser: Boolean,
    modifier: Modifier = Modifier,
    onTileClick: (MenuActionId) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (slot in 0 until 5) {
            val id = items.getOrNull(slot)
            if (id == null) {
                Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
            } else {
                val (iconRes, label, active, enabled, badge) = menuVisualFor(
                    id = id,
                    isRealPage = isRealPage,
                    isDarkTheme = isDarkTheme,
                    isIncognito = isIncognito,
                    isBookmarked = isBookmarked,
                    desktopMode = desktopMode,
                    isFullscreen = isFullscreen,
                    imagesEnabled = imagesEnabled,
                    adBlockEnabled = adBlockEnabled,
                    readAloudActive = readAloudActive,
                    markAdActive = markAdActive,
                    isAiReady = isAiReady,
                    activeDownloadCount = activeDownloadCount,
                    activeExtensionsCount = activeExtensionsCount,
                    isDefaultBrowser = isDefaultBrowser
                )
                MenuGridTile(
                    iconRes = iconRes,
                    label = label,
                    active = active,
                    enabled = enabled,
                    badge = badge,
                    tag = "menu_tile_${id.name.lowercase(Locale.US)}",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onTileClick(id) }
                )
            }
        }
    }
}

private data class MenuTileVisual(
    @DrawableRes val iconRes: Int,
    val label: String,
    val active: Boolean,
    val enabled: Boolean,
    val badge: String? = null
)

private fun menuVisualFor(
    id: MenuActionId,
    isRealPage: Boolean,
    isDarkTheme: Boolean,
    isIncognito: Boolean,
    isBookmarked: Boolean,
    desktopMode: Boolean,
    isFullscreen: Boolean,
    imagesEnabled: Boolean,
    adBlockEnabled: Boolean,
    readAloudActive: Boolean,
    markAdActive: Boolean,
    isAiReady: Boolean,
    activeDownloadCount: Int,
    activeExtensionsCount: Int,
    isDefaultBrowser: Boolean
): MenuTileVisual = when (id) {
    MenuActionId.NIGHT_MODE -> MenuTileVisual(R.drawable.ic_dark_mode, Lang.t("Night mode"), isDarkTheme, true)
    MenuActionId.BOOKMARKS -> MenuTileVisual(R.drawable.ic_star_border, Lang.t("বুকমার্ক"), false, true)
    MenuActionId.HISTORY -> MenuTileVisual(R.drawable.ic_history, Lang.t("ইতিহাস"), false, true)
    MenuActionId.DOWNLOADS -> MenuTileVisual(
        R.drawable.ic_download,
        Lang.t("ডাউনলোড"),
        activeDownloadCount > 0,
        true,
        if (activeDownloadCount > 0) activeDownloadCount.toString() else null
    )
    MenuActionId.INCOGNITO -> MenuTileVisual(R.drawable.ic_incognito, Lang.t("Incognito mode"), isIncognito, true)
    MenuActionId.SHARE -> MenuTileVisual(R.drawable.ic_share, Lang.t("শেয়ার"), false, isRealPage)
    MenuActionId.ADD_BOOKMARK -> MenuTileVisual(
        if (isBookmarked) R.drawable.ic_star else R.drawable.ic_bookmark_add,
        Lang.t("Add bookmark"),
        isBookmarked,
        isRealPage
    )
    MenuActionId.DESKTOP_SITE -> MenuTileVisual(R.drawable.ic_desktop, Lang.t("ডেস্কটপ সাইট"), desktopMode, true)
    MenuActionId.EXTENSIONS -> MenuTileVisual(
        R.drawable.ic_extension,
        Lang.t("এক্সটেনশন"),
        activeExtensionsCount > 0,
        true,
        if (activeExtensionsCount > 0) activeExtensionsCount.toString() else null
    )
    MenuActionId.SETTINGS -> MenuTileVisual(R.drawable.ic_settings, Lang.t("সেটিংস"), false, true)

    MenuActionId.FIND_IN_PAGE -> MenuTileVisual(R.drawable.ic_find_in_page, Lang.t("পেজে খুঁজুন"), false, true)
    MenuActionId.SAVE_PAGE -> MenuTileVisual(R.drawable.ic_save, Lang.t("সেভ"), false, isRealPage)
    MenuActionId.SAVED_PAGES -> MenuTileVisual(R.drawable.ic_layers, Lang.t("Saved pages"), false, true)
    MenuActionId.TRANSLATE -> MenuTileVisual(R.drawable.ic_translate, Lang.t("অনুবাদ"), false, isRealPage)
    MenuActionId.VIEW_SOURCE -> MenuTileVisual(R.drawable.ic_code, Lang.t("View source"), false, isRealPage)
    MenuActionId.FULLSCREEN -> MenuTileVisual(
        if (isFullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
        Lang.t("Full-screen"),
        isFullscreen,
        true
    )
    MenuActionId.SHOW_IMAGES -> MenuTileVisual(R.drawable.ic_image, Lang.t("Show images"), imagesEnabled, true)
    MenuActionId.RESOURCE_SNIFFER -> MenuTileVisual(R.drawable.ic_resource_sniffer, Lang.t("Resource sniffer"), false, true)
    MenuActionId.USER_AGENT -> MenuTileVisual(R.drawable.ic_user_agent, Lang.t("User-agent"), desktopMode, true)
    MenuActionId.NETWORK_LOG -> MenuTileVisual(R.drawable.ic_network_log, Lang.t("Network log"), false, true)

    MenuActionId.SCAN_QR -> MenuTileVisual(R.drawable.ic_qr_scanner, Lang.t("Scan QR code"), false, true)
    MenuActionId.ADD_TO_HOME -> MenuTileVisual(R.drawable.ic_add_to_home, Lang.t("Add to home screen"), false, isRealPage)
    MenuActionId.READ_ALOUD -> MenuTileVisual(R.drawable.ic_read_aloud, Lang.t("Read aloud"), readAloudActive, isRealPage)
    MenuActionId.AI_ASSISTANT -> MenuTileVisual(R.drawable.ic_ai_assistant, Lang.t("এআই"), isAiReady, true)
    MenuActionId.ORIENTATION -> MenuTileVisual(R.drawable.ic_screen_rotation, Lang.t("Orientation"), false, true)
    MenuActionId.AD_BLOCKING -> MenuTileVisual(R.drawable.ic_block, Lang.t("Ad blocking"), adBlockEnabled, true)
    MenuActionId.MARK_AS_AD -> MenuTileVisual(R.drawable.ic_ad_mark, Lang.t("Mark as ad"), markAdActive, isRealPage)
    MenuActionId.TEXT_SIZE -> MenuTileVisual(R.drawable.ic_text_size, Lang.t("লেখার আকার"), false, true)
    MenuActionId.CLEAR_DATA -> MenuTileVisual(R.drawable.ic_delete, Lang.t("Clear data"), false, true)
    MenuActionId.DEFAULT_BROWSER -> MenuTileVisual(R.drawable.ic_public, Lang.t("ডিফল্ট ব্রাউজার"), isDefaultBrowser, true)
    MenuActionId.CUSTOMIZE_MENU -> MenuTileVisual(R.drawable.ic_customize_grid, Lang.t("Customize menu"), false, true)
}

@Composable
private fun MenuGridTile(
    @DrawableRes iconRes: Int,
    label: String,
    active: Boolean,
    enabled: Boolean,
    badge: String?,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val iconTint = when {
        !enabled -> cs.onSurface.copy(alpha = 0.34f)
        active -> cs.onPrimaryContainer
        else -> cs.onSurface
    }
    val textTint = when {
        !enabled -> cs.onSurface.copy(alpha = 0.36f)
        active -> cs.primary
        else -> cs.onSurface
    }
    val tileBg = when {
        !enabled -> cs.surfaceContainer.copy(alpha = 0.45f)
        active -> cs.primaryContainer
        else -> cs.surfaceContainerHigh.copy(alpha = 0.85f)
    }

    val tileShape = RoundedCornerShape(17.dp)
    val borderColor = if (active && enabled) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.45f)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag(tag)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .alpha(if (enabled) 1f else 0.72f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .background(tileBg, tileShape)
                    .border(1.dp, borderColor, tileShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (badge != null) {
                Badge(containerColor = cs.primary, contentColor = cs.onPrimary) {
                    Text(badge, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.5.sp,
            fontWeight = if (active && enabled) FontWeight.Bold else FontWeight.Medium,
            color = textTint,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
fun ReaderOverlay(
    data: ReaderData,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    var paperMode by remember { mutableIntStateOf(0) } // 0 = Light, 1 = Sepia, 2 = Dark
    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var useSerif by remember { mutableStateOf(true) }

    val bgColor = when (paperMode) {
        1 -> Color(0xFFF5ECD8)
        2 -> Color(0xFF121417)
        else -> MaterialTheme.colorScheme.background
    }
    val textColor = when (paperMode) {
        1 -> Color(0xFF3E2E1E)
        2 -> Color(0xFFE4E8EE)
        else -> MaterialTheme.colorScheme.onBackground
    }
    val mutedColor = when (paperMode) {
        1 -> Color(0xFF7B6750)
        2 -> Color(0xFF9AA4B2)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val barBg = when (paperMode) {
        1 -> Color(0xFFE9DEC5)
        2 -> Color(0xFF1C2026)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("reader_close_button")) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.cd_back), tint = textColor)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Lang.t("রিডার মোড"),
                        style = MaterialTheme.typography.titleSmall,
                        color = textColor
                    )
                    Text(
                        text = "${data.siteName} · ${data.minutes} min read",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        val full = buildString {
                            appendLine(data.title)
                            appendLine()
                            data.paragraphs.forEach {
                                appendLine(it.removePrefix("## "))
                                appendLine()
                            }
                        }
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("article", full))
                        Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(painterResource(R.drawable.ic_content_copy), contentDescription = Lang.t("কপি"), tint = textColor)
                }
                IconButton(onClick = onShare) {
                    Icon(painterResource(R.drawable.ic_share), contentDescription = Lang.t("শেয়ার"), tint = textColor)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = data.title,
                    fontFamily = if (useSerif) FontFamily.Serif else InterFamily,
                    fontSize = (fontSizeSp + 7f).sp,
                    lineHeight = (fontSizeSp + 14f).sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
                if (data.byline.isNotBlank()) {
                    Text(
                        text = data.byline,
                        style = MaterialTheme.typography.labelLarge,
                        color = mutedColor
                    )
                }
                HorizontalDivider(color = mutedColor.copy(alpha = 0.25f))

                data.paragraphs.forEach { block ->
                    val isSubhead = block.startsWith("## ")
                    val content = if (isSubhead) block.removePrefix("## ") else block
                    Text(
                        text = content,
                        fontFamily = if (useSerif) FontFamily.Serif else InterFamily,
                        fontSize = if (isSubhead) (fontSizeSp + 2f).sp else fontSizeSp.sp,
                        lineHeight = if (isSubhead) (fontSizeSp + 8f).sp else (fontSizeSp * 1.6f).sp,
                        fontWeight = if (isSubhead) FontWeight.Bold else FontWeight.Normal,
                        color = textColor
                    )
                }
                Spacer(Modifier.height(24.dp))
            }

            // Reader typography & paper controls
            Surface(
                color = barBg,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Light", 1 to "Sepia", 2 to "Dark").forEach { (idx, name) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (paperMode == idx) MaterialTheme.colorScheme.primary else Color.Transparent,
                                border = BorderStroke(1.dp, mutedColor.copy(alpha = 0.35f)),
                                modifier = Modifier.clickable { paperMode = idx }
                            ) {
                                Text(
                                    text = name,
                                    color = if (paperMode == idx) MaterialTheme.colorScheme.onPrimary else textColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(13f) }) {
                            Text("A-", color = textColor, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(26f) }) {
                            Text("A+", color = textColor, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { useSerif = !useSerif }) {
                            Text(if (useSerif) "Serif" else "Sans", color = textColor)
                        }
                    }
                }
            }
        }
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    items: List<PageRecord>,
    onOpenUrl: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(items, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) items else items.filter {
            it.title.lowercase(Locale.US).contains(q) || it.url.lowercase(Locale.US).contains(q)
        }
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "${Lang.t("বুকমার্ক")} (${items.size})",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(Lang.t("ইতিহাস ও বুকমার্ক খুঁজুন")) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = Lang.t("এখনো কিছু নেই"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.url }) { rec ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(rec.url) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.title.ifBlank { rec.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(rec.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDelete(rec.url) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = Lang.t("মুছে ফেলুন"), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(
    items: List<PageRecord>,
    videos: List<PageRecord> = emptyList(),
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showVideos by remember { mutableStateOf(false) }
    val filtered = remember(items, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) items else items.filter {
            it.title.lowercase(Locale.US).contains(q) || it.url.lowercase(Locale.US).contains(q)
        }
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (showVideos) "Vídeos assistidos" else "${Lang.t("ইতিহাস")} (${items.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = { showVideos = !showVideos }) {
                    Icon(
                        painterResource(
                            if (showVideos) R.drawable.ic_history else R.drawable.ic_play_circle
                        ),
                        contentDescription = "Vídeos assistidos",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                if (items.isNotEmpty()) {
                    TextButton(onClick = onClearAll, modifier = Modifier.testTag("clear_history_button")) {
                        Text(Lang.t("সব মুছুন"))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(Lang.t("ইতিহাস ও বুকমার্ক খুঁজুন")) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (showVideos) {
                if (videos.isEmpty()) {
                    Text("Nenhum vídeo assistido ainda.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 32.dp))
                } else {
                    LazyColumn(modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(videos, key = { it.url + it.lastAt }) { rec ->
                            Surface(shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { onOpenUrl(rec.url) }) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(rec.title.ifBlank { rec.url }, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(rec.url, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                Text(
                    text = Lang.t("ইতিহাস খালি।\nকোনো সাইটে গেলে সেটা এখানে জমা হবে।"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.url }) { rec ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(rec.url) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.title.ifBlank { rec.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(rec.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteItem(rec.url) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = Lang.t("ইতিহাস থেকে মুছুন"), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DownloadsSheet(
    active: List<ActiveDownloadSnapshot>,
    records: List<DownloadRecord>,
    lastError: String? = null,
    onTogglePauseActive: (String) -> Unit,
    onCancelActive: (String) -> Unit,
    onDeleteRecord: (DownloadRecord) -> Unit,
    onPlayMedia: (uriString: String, name: String) -> Unit,
    onClearRecords: () -> Unit,
    onRedownload: (DownloadRecord) -> Unit,
    onVisitSite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Active, 2 = Completed
    var pendingDelete by remember { mutableStateOf<DownloadRecord?>(null) }
    var pendingClear by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBulkDelete by remember { mutableStateOf(false) }
    var menuKey by remember { mutableStateOf<String?>(null) }
    var pendingDeleteFileToo by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<DownloadRecord?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingDetails by remember { mutableStateOf<DownloadRecord?>(null) }
    fun recKey(rec: DownloadRecord) = "${rec.uri}-${rec.timestamp}"
    fun deleteFile(rec: DownloadRecord) {
        try {
            val uri = Uri.parse(rec.uri)
            if (uri.scheme == "content") context.contentResolver.delete(uri, null, null)
            else if (uri.scheme == "file") uri.path?.let { java.io.File(it).delete() }
        } catch (_: Exception) { }
    }
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale("pt", "BR")) }
    val fmtFull = remember { SimpleDateFormat("d 'de' MMM 'de' yyyy, HH:mm", Locale("pt", "BR")) }
    fun openWith(rec: DownloadRecord) {
        try {
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(rec.uri), rec.mime.ifEmpty { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(i, "Abrir com"))
        } catch (_: Exception) {
            Toast.makeText(context, "Nenhum app para abrir este arquivo", Toast.LENGTH_SHORT).show()
        }
    }
    fun shareRecord(rec: DownloadRecord) {
        try {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = rec.mime.ifEmpty { "*/*" }
                putExtra(Intent.EXTRA_STREAM, Uri.parse(rec.uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, "Compartilhar"))
        } catch (_: Exception) {
            Toast.makeText(context, "Não foi possível compartilhar", Toast.LENGTH_SHORT).show()
        }
    }
    fun copyUrl(rec: DownloadRecord) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("url", rec.sourceUrl))
        Toast.makeText(context, "URL copiada", Toast.LENGTH_SHORT).show()
    }
    fun renameRecord(rec: DownloadRecord, rawName: String) {
        val newName = rawName.trim()
        if (newName.isEmpty() || '/' in newName || '\\' in newName) {
            Toast.makeText(context, "Nome inválido", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            var newUri: String? = null
            try {
                val uri = Uri.parse(rec.uri)
                when (uri.scheme) {
                    "file" -> {
                        val src = java.io.File(uri.path.orEmpty())
                        val dst = java.io.File(src.parentFile, newName)
                        if (src.exists() && !dst.exists() && src.renameTo(dst)) {
                            newUri = Uri.fromFile(dst).toString()
                        }
                    }
                    "content" -> {
                        if (DocumentsContract.isDocumentUri(context, uri)) {
                            newUri = DocumentsContract.renameDocument(
                                context.contentResolver, uri, newName
                            )?.toString()
                        }
                        if (newUri == null) {
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                            }
                            if (context.contentResolver.update(uri, values, null, null) > 0) {
                                newUri = rec.uri
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
            // Nome real depois do rename (o provedor pode ajustar em conflito).
            var finalName = newName
            if (newUri != null) {
                try {
                    context.contentResolver.query(
                        Uri.parse(newUri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { c ->
                        if (c.moveToFirst()) {
                            c.getString(0)?.takeIf { it.isNotBlank() }?.let { finalName = it }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            Handler(Looper.getMainLooper()).post {
                if (newUri != null) {
                    PrefsStore.updateDownloadRecord(context, rec, finalName, newUri)
                    Toast.makeText(context, "Renomeado para $finalName", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        context,
                        "Não foi possível renomear. O arquivo pode ter sido movido ou apagado.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = Lang.t("ডাউনলোড"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "${active.size} ${Lang.t("চলছে")} · ${records.size} ${Lang.t("সম্পন্ন হয়েছে")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1
                )
                if (records.isNotEmpty() && !selecting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { selecting = true; selectedKeys = emptySet() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Selecionar", maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = { pendingClear = true },
                            modifier = Modifier.testTag("clear_downloads_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(Lang.t("তালিকা মুছুন"), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to "${Lang.t("সব")} (${active.size + records.size})",
                    1 to "${Lang.t("চলছে")} (${active.size})",
                    2 to "${Lang.t("সম্পন্ন হয়েছে")} (${records.size})"
                ).forEach { (idx, label) ->
                    FilterChip(
                        selected = filterTab == idx,
                        onClick = { filterTab = idx },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (selecting) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${selectedKeys.size} selecionado(s)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(
                            onClick = { selectedKeys = records.map { recKey(it) }.toSet() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) { Text("Todos", maxLines = 1, softWrap = false) }
                        TextButton(
                            onClick = { if (selectedKeys.isNotEmpty()) pendingBulkDelete = true },
                            enabled = selectedKeys.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) { Text("Excluir", maxLines = 1, softWrap = false) }
                        TextButton(
                            onClick = { selecting = false; selectedKeys = emptySet() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) { Text("Cancelar", maxLines = 1, softWrap = false) }
                    }
                }
            }

            if (!lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "Download não concluído",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onErrorContainer
                        )
                        Text(
                            text = lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer
                        )
                        Text(
                            text = "Detalhe em Configurações, Sobre, Diagnóstico.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val showActive = if (filterTab == 2) emptyList() else active
            val showRecords = if (filterTab == 1) emptyList() else records

            if (showActive.isEmpty() && showRecords.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = Lang.t("এখনো কোনো ডাউনলোড নেই।\nকোনো পেজ থেকে ফাইল নামালে সেটা এখানে দেখা যাবে।"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(showActive, key = { it.id }) { task ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (task.isPaused) cs.secondaryContainer.copy(alpha = 0.45f) else cs.primaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(
                                1.dp,
                                if (task.isPaused) cs.secondary.copy(alpha = 0.35f) else cs.primary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (task.isPaused) cs.secondaryContainer else cs.primaryContainer,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(fileIconFor(task.name, task.mime)),
                                                contentDescription = null,
                                                tint = if (task.isPaused) cs.onSecondaryContainer else cs.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (task.isPaused) Lang.t("বিরতি দেওয়া হয়েছে") else task.phase,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (task.isPaused) cs.secondaryContainer else cs.primary
                                    ) {
                                        Text(
                                            text = if (task.total > 0) "${task.percent}%" else "···",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (task.isPaused) cs.onSecondaryContainer else cs.onPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                if (task.total > 0) {
                                    LinearProgressIndicator(
                                        progress = { task.percent / 100f },
                                        color = if (task.isPaused) cs.secondary else cs.primary,
                                        trackColor = cs.surfaceContainerHighest,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(CircleShape)
                                    )
                                } else if (!task.isPaused) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(CircleShape)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                val totalText = if (task.total > 0) Downloader.sizeText(task.total) else Lang.t("অজানা")
                                val doneText = Downloader.sizeText(task.done)
                                val speedText = if (task.isPaused) "0 B/s" else "${Downloader.sizeText(task.speed)}/s"
                                val remainText = when {
                                    task.isPaused -> Lang.t("বিরতি দেওয়া হয়েছে")
                                    task.etaText.isNotEmpty() -> task.etaText
                                    task.total > 0L -> Lang.t("হিসাব হচ্ছে…")
                                    else -> Lang.t("অজানা")
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = cs.surfaceContainerLowest.copy(alpha = 0.85f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            DownloadMetricCell(
                                                label = Lang.t("ডাউনলোড হয়েছে"),
                                                value = doneText,
                                                modifier = Modifier.weight(1f)
                                            )
                                            DownloadMetricCell(
                                                label = Lang.t("ফাইলের আকার"),
                                                value = totalText,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            DownloadMetricCell(
                                                label = Lang.t("গতিবেগ"),
                                                value = speedText,
                                                modifier = Modifier.weight(1f)
                                            )
                                            DownloadMetricCell(
                                                label = Lang.t("বাকি সময়"),
                                                value = remainText,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (task.url.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("url", task.url))
                                                Toast.makeText(context, Lang.t("লিংক কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_content_copy),
                                                contentDescription = Lang.t("লিংক কপি"),
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.weight(1f))
                                    }
                                    FilledTonalButton(
                                        onClick = { onTogglePauseActive(task.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(if (task.isPaused) R.drawable.ic_play_arrow else R.drawable.ic_pause),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = if (task.isPaused) Lang.t("চালিয়ে যান") else Lang.t("বিরতি"),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { onCancelActive(task.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = null,
                                            tint = cs.error,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = Lang.t("বাতিল"),
                                            color = cs.error,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(showRecords, key = { "${it.uri}-${it.timestamp}" }) { rec ->
                        val openAction = {
                            val m = rec.mime.lowercase(Locale.US)
                            val isMedia = m.startsWith("video/") || m.startsWith("audio/") ||
                                rec.name.endsWith(".mp4", true) || rec.name.endsWith(".mp3", true) ||
                                rec.name.endsWith(".mkv", true) || rec.name.endsWith(".webm", true)
                            if (isMedia && rec.uri.isNotEmpty()) {
                                onPlayMedia(rec.uri, rec.name)
                            } else if (rec.uri.isNotEmpty()) {
                                try {
                                    val i = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(rec.uri), rec.mime.ifEmpty { "*/*" })
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(i)
                                } catch (_: Exception) {
                                    Toast.makeText(context, Lang.t("খোলার মতো অ্যাপ নেই"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainer,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (selecting) {
                                            val k = recKey(rec)
                                            selectedKeys = if (k in selectedKeys) selectedKeys - k else selectedKeys + k
                                        } else openAction()
                                    },
                                    onLongClick = {
                                        selecting = true
                                        selectedKeys = selectedKeys + recKey(rec)
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selecting) {
                                    Checkbox(
                                        checked = recKey(rec) in selectedKeys,
                                        onCheckedChange = { checked ->
                                            val k = recKey(rec)
                                            selectedKeys = if (checked) selectedKeys + k else selectedKeys - k
                                        }
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = cs.surfaceContainerHigh,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(fileIconFor(rec.name, rec.mime)),
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val whenTxt = if (rec.timestamp > 0L) " · ${fmt.format(Date(rec.timestamp))}" else ""
                                    Text(
                                        text = "${Downloader.sizeText(rec.size)}$whenTxt",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!selecting) {
                                    Box {
                                        IconButton(
                                            onClick = { menuKey = recKey(rec) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_more_vert),
                                                contentDescription = "Mais opções",
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuKey == recKey(rec),
                                            onDismissRequest = { menuKey = null }
                                        ) {
                                            if (rec.uri.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Abrir com", maxLines = 1, softWrap = false) },
                                                    onClick = { menuKey = null; openWith(rec) }
                                                )
                                            }
                                            if (rec.sourceUrl.startsWith("http", ignoreCase = true)) {
                                                DropdownMenuItem(
                                                    text = { Text("Baixar novamente", maxLines = 1, softWrap = false) },
                                                    onClick = { menuKey = null; onRedownload(rec) }
                                                )
                                            }
                                            if (rec.pageUrl.startsWith("http", ignoreCase = true)) {
                                                DropdownMenuItem(
                                                    text = { Text("Visitar o site", maxLines = 1, softWrap = false) },
                                                    onClick = { menuKey = null; onVisitSite(rec.pageUrl) }
                                                )
                                            }
                                            if (rec.sourceUrl.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Copiar URL", maxLines = 1, softWrap = false) },
                                                    onClick = { menuKey = null; copyUrl(rec) }
                                                )
                                            }
                                            if (rec.uri.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Excluir arquivo", maxLines = 1, softWrap = false) },
                                                    onClick = {
                                                        menuKey = null
                                                        pendingDeleteFileToo = true
                                                        pendingDelete = rec
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Excluir registro", maxLines = 1, softWrap = false) },
                                                onClick = {
                                                    menuKey = null
                                                    pendingDeleteFileToo = false
                                                    pendingDelete = rec
                                                }
                                            )
                                            if (rec.uri.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Renomear", maxLines = 1, softWrap = false) },
                                                    onClick = {
                                                        menuKey = null
                                                        renameText = rec.name
                                                        pendingRename = rec
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Compartilhar", maxLines = 1, softWrap = false) },
                                                    onClick = { menuKey = null; shareRecord(rec) }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Detalhes", maxLines = 1, softWrap = false) },
                                                onClick = { menuKey = null; pendingDetails = rec }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (pendingDeleteFileToo) "Excluir arquivo?" else "Excluir registro?") },
            text = {
                Text(
                    if (pendingDeleteFileToo) {
                        "\"${rec.name}\" será apagado do aparelho e sai da lista."
                    } else {
                        "\"${rec.name}\" sai da lista. O arquivo continua no aparelho."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pendingDeleteFileToo) deleteFile(rec)
                        onDeleteRecord(rec)
                        pendingDelete = null
                    }
                ) { Text("Excluir", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            }
        )
    }

    pendingRename?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text("Renomear") },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text("Nome do arquivo") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Manter a extensão no fim do nome (ex.: .apk, .mp4) evita o arquivo parar de abrir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRename = null
                        renameRecord(rec, renameText)
                    }
                ) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) { Text("Cancelar") }
            }
        )
    }

    pendingDetails?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDetails = null },
            title = { Text("Detalhes") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DownloadDetailRow("Nome", rec.name)
                    DownloadDetailRow(
                        "Tamanho",
                        if (rec.size > 0) "${Downloader.sizeText(rec.size)} (${rec.size} bytes)" else "Desconhecido"
                    )
                    if (rec.timestamp > 0L) {
                        DownloadDetailRow("Baixado em", fmtFull.format(Date(rec.timestamp)))
                    }
                    DownloadDetailRow("Tipo", rec.mime.ifEmpty { "Desconhecido" })
                    if (rec.sourceUrl.isNotEmpty()) {
                        DownloadDetailRow("URL de origem", rec.sourceUrl)
                    }
                    if (rec.pageUrl.isNotEmpty()) {
                        DownloadDetailRow("Página de origem", rec.pageUrl)
                    }
                    if (rec.uri.isNotEmpty()) {
                        DownloadDetailRow("Local", Uri.decode(rec.uri))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingDetails = null }) { Text("Fechar") }
            }
        )
    }

    if (pendingBulkDelete) {
        val chosen = records.filter { recKey(it) in selectedKeys }
        AlertDialog(
            onDismissRequest = { pendingBulkDelete = false },
            title = { Text("Excluir ${chosen.size} download(s)?") },
            text = {
                Column {
                    Text("Você pode excluir os arquivos do aparelho ou só tirar da lista.")
                    Spacer(Modifier.height(16.dp))
                    TextButton(
                        onClick = {
                            chosen.forEach { deleteFile(it); onDeleteRecord(it) }
                            pendingBulkDelete = false
                            selecting = false
                            selectedKeys = emptySet()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Excluir arquivos do aparelho") }
                    TextButton(
                        onClick = {
                            chosen.forEach { onDeleteRecord(it) }
                            pendingBulkDelete = false
                            selecting = false
                            selectedKeys = emptySet()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Excluir só da lista") }
                    TextButton(
                        onClick = { pendingBulkDelete = false },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Cancelar") }
                }
            },
            confirmButton = {}
        )
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            title = { Text("Limpar lista de downloads?") },
            text = {
                Column {
                    Text("Limpar só a lista mantém os arquivos no aparelho.")
                    Spacer(Modifier.height(16.dp))
                    TextButton(
                        onClick = {
                            records.forEach { deleteFile(it) }
                            onClearRecords()
                            pendingClear = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Limpar lista e excluir arquivos") }
                    TextButton(
                        onClick = {
                            onClearRecords()
                            pendingClear = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Limpar só a lista") }
                    TextButton(
                        onClick = { pendingClear = false },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Cancelar") }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun DownloadDetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@DrawableRes
private fun fileIconFor(name: String, mime: String): Int {
    val n = name.lowercase(Locale.US)
    val m = mime.lowercase(Locale.US)
    return when {
        m.startsWith("video/") || n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") -> R.drawable.ic_play_circle
        m.startsWith("audio/") || n.endsWith(".mp3") || n.endsWith(".m4a") -> R.drawable.ic_audiotrack
        m.startsWith("image/") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") -> R.drawable.ic_image
        "android.package-archive" in m || n.endsWith(".apk") -> R.drawable.ic_code
        "pdf" in m || n.endsWith(".pdf") -> R.drawable.ic_reader
        else -> R.drawable.ic_download
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPagesSheet(
    pages: List<SavedOfflinePage>,
    onOpen: (SavedOfflinePage) -> Unit,
    onShare: (SavedOfflinePage) -> Unit,
    onDelete: (SavedOfflinePage) -> Unit,
    onDismiss: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale("pt", "BR")) }
    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("${Lang.t("Saved pages")} (${pages.size})", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            if (pages.isEmpty()) {
                Text(
                    text = Lang.t("No saved offline pages yet.\nUse Save in the Tools menu to save a webpage for offline reading."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pages, key = { it.id }) { p ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${Downloader.sizeText(p.sizeBytes)} · ${fmt.format(Date(p.savedAt))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onShare(p) }) {
                                    Icon(painterResource(R.drawable.ic_share), contentDescription = Lang.t("শেয়ার"), modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onDelete(p) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = Lang.t("মুছে ফেলুন"), modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourceSnifferSheet(
    items: List<SniffedResource>,
    onPlay: (SniffedResource) -> Unit,
    onDownload: (SniffedResource) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf("all") }
    val filtered = remember(items, filter) {
        if (filter == "all") items else items.filter { it.kind == filter }
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("${Lang.t("Resource sniffer")} (${items.size})", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "all" to "All",
                    "video" to "Video",
                    "audio" to "Audio",
                    "image" to "Images",
                    "doc" to "Files",
                    "script" to "Scripts"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = Lang.t("No matching resources detected on this page."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.url }) { res ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = res.kind.uppercase(Locale.US),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(
                                        res.url,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (res.kind == "video" || res.kind == "audio") {
                                    IconButton(onClick = { onPlay(res) }) {
                                        Icon(painterResource(R.drawable.ic_play_arrow), contentDescription = "Reproduzir", modifier = Modifier.size(20.dp))
                                    }
                                }
                                IconButton(onClick = { onDownload(res) }) {
                                    Icon(painterResource(R.drawable.ic_download), contentDescription = Lang.t("ডাউনলোড"), modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("url", res.url))
                                        Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(painterResource(R.drawable.ic_content_copy), contentDescription = Lang.t("কপি"), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkLogSheet(
    logs: List<NetworkLogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${Lang.t("Network log")} (${logs.size})", style = MaterialTheme.typography.titleLarge)
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text(Lang.t("সব মুছুন"))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (logs.isEmpty()) {
                Text(
                    text = Lang.t("No network requests recorded on this tab yet."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("url", entry.url))
                                    Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (entry.blocked) cs.errorContainer else cs.primaryContainer
                                    ) {
                                        Text(
                                            text = if (entry.blocked) "BLOCKED" else "ALLOWED",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (entry.blocked) cs.onErrorContainer else cs.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    val kindLabel = entry.kind.ifBlank {
                                        if (entry.isMainFrame) "DOCUMENT" else "RESOURCE"
                                    }
                                    val isSpecialNav = kindLabel == "POPUP" || kindLabel == "REDIRECT"
                                    if (isSpecialNav) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = cs.tertiaryContainer
                                        ) {
                                            Text(
                                                text = kindLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = cs.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = kindLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = entry.host,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (entry.reason.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = entry.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.blocked) cs.error else cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.url,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    pageTitle: String,
    pageUrl: String,
    chatSessions: List<AiChatSession>,
    activeChatId: String,
    messages: List<AiMessage>,
    streamingText: String,
    isLoading: Boolean,
    aiConfig: AiConfigState,
    availableModels: List<String>,
    modelsLoading: Boolean,
    modelsStatus: String?,
    attachments: List<AiAttachment>,
    includePageContext: Boolean,
    getSavedProviderCreds: (CustomApiProvider) -> Triple<String, String, String>,
    onNewChat: () -> Unit,
    onSelectChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectThinkingLevel: (AiThinkingLevel) -> Unit,
    onTogglePageContext: (Boolean) -> Unit,
    onRefreshModels: () -> Unit,
    onAddAttachments: (List<android.net.Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSaveCustomConfig: (CustomApiProvider, String, String, String) -> Unit,
    onOpenFreeApiProvider: (CustomApiProvider) -> Unit,
    onSendPrompt: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val langCode by Lang.langFlow.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    val isRealPage = remember(pageUrl) {
        pageUrl.startsWith("http://", ignoreCase = true) ||
            pageUrl.startsWith("https://", ignoreCase = true)
    }

    var input by remember { mutableStateOf("") }
    var showApiSetup by remember(aiConfig.customProvider, aiConfig.customApiKey) {
        mutableStateOf(aiConfig.customProvider.requiresApiKey && aiConfig.customApiKey.isBlank())
    }
    var showChatList by remember { mutableStateOf(false) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
    var showProviderPickerDialog by remember { mutableStateOf(false) }
    var showFreeProvidersDialog by remember { mutableStateOf(false) }
    var showThinkingMenu by remember { mutableStateOf(false) }

    var draftProvider by remember(aiConfig.customProvider) { mutableStateOf(aiConfig.customProvider) }
    var draftApiKey by remember(aiConfig.customApiKey) { mutableStateOf(aiConfig.customApiKey) }
    var draftModel by remember(aiConfig.customModelId) { mutableStateOf(aiConfig.customModelId) }
    var draftBaseUrl by remember(aiConfig.customBaseUrl) { mutableStateOf(aiConfig.customBaseUrl) }
    var revealKey by remember { mutableStateOf(false) }

    BackHandler(enabled = showChatList) {
        showChatList = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddAttachments(uris)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAddAttachments(listOf(uri))
        }
    }

    LaunchedEffect(messages.size, streamingText.length, isLoading, showChatList) {
        if (!showChatList && (messages.isNotEmpty() || streamingText.isNotBlank() || isLoading)) {
            val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.animateScrollToItem(lastIdx)
        }
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            // Header (fixed top)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_assistant),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            showChatList = false
                            showApiSetup = !showApiSetup
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = Lang.t("এআই সহকারী"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = aiConfig.customProvider.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showChatList = !showChatList },
                    modifier = Modifier.testTag("ai_chat_list_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_history),
                        contentDescription = Lang.t("চ্যাট তালিকা"),
                        tint = if (showChatList) cs.primary else cs.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        showChatList = false
                        onNewChat()
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("ai_new_chat_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = Lang.t("নতুন চ্যাট"),
                        tint = cs.primary
                    )
                }
                IconButton(
                    onClick = {
                        showChatList = false
                        showApiSetup = !showApiSetup
                    },
                    modifier = Modifier.testTag("ai_custom_toggle_config")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_key),
                        contentDescription = Lang.t("কাস্টমাইজ করুন"),
                        tint = if (showApiSetup && !showChatList) cs.primary else cs.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_close_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.cd_close)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val shortcuts = remember(isRealPage, includePageContext, langCode) {
                if (isRealPage && includePageContext) {
                    listOf(
                        Lang.t("পেজ সারসংক্ষেপ") to Lang.t("এই ওয়েবপেজের মূল বিষয়গুলো সংক্ষেপে বুঝিয়ে বলো।"),
                        Lang.t("মূল পয়েন্ট") to Lang.t("এই পেজের গুরুত্বপূর্ণ পয়েন্টগুলো তালিকা আকারে দাও।"),
                        Lang.t("সহজ ব্যাখ্যা") to Lang.t("এই পেজের বিষয়টি একদম সহজ ভাষায় বুঝিয়ে দাও।"),
                        Lang.t("মূল পেজ অনুবাদ") to Lang.t("এই পেজের মূল লেখাটি আমার ভাষায় অনুবাদ ও সারসংক্ষেপ করো।"),
                        Lang.t("তথ্য ও উপাত্ত") to Lang.t("এই পেজ থেকে সব গুরুত্বপূর্ণ তথ্য, সংখ্যা, তারিখ ও নাম বের করে দাও।"),
                        Lang.t("ভালো-মন্দ বিশ্লেষণ") to Lang.t("এই পেজের তথ্যের ভালো দিক, সীমাবদ্ধতা ও নির্ভরযোগ্যতা বিশ্লেষণ করো।")
                    )
                } else {
                    listOf(
                        Lang.t("নতুন আইডিয়া") to Lang.t("এই বিষয়ে কিছু নতুন ও কার্যকর আইডিয়া দাও: "),
                        Lang.t("কোড লিখুন") to Lang.t("এই কাজের জন্য পরিষ্কার কোড লিখে দাও: "),
                        Lang.t("লেখা সংক্ষেপ") to Lang.t("নিচের লেখাটি সংক্ষেপে বুঝিয়ে দাও:"),
                        Lang.t("ইমেইল লিখুন") to Lang.t("এই বিষয়ে একটি সুন্দর ইমেইল লিখে দাও: ")
                    )
                }
            }

            // Fixed Controls Bar: Model Selection + Thinking Level (ALWAYS visible and never scrolls out of sight)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Provider Model Selector Chip (Fixed)
                val activeModelLabel = aiConfig.customModelId.ifBlank { aiConfig.customProvider.defaultModel }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.secondaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("ai_model_picker_chip")
                        .clickable { showModelPickerDialog = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (modelsLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = cs.onSecondaryContainer
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_ai_assistant),
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = activeModelLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                            contentDescription = Lang.t("মডেল বাছুন"),
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Thinking Level Selector Chip + DropdownMenu (Fixed)
                Box {
                    val thinkingText = when (aiConfig.thinkingLevel) {
                        AiThinkingLevel.OFF -> Lang.t("বন্ধ আছে")
                        AiThinkingLevel.LOW -> Lang.t("কম")
                        AiThinkingLevel.MEDIUM -> Lang.t("মাঝারি")
                        AiThinkingLevel.HIGH -> Lang.t("বেশি")
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (aiConfig.thinkingLevel == AiThinkingLevel.OFF) {
                            cs.surfaceContainerHigh
                        } else {
                            cs.tertiaryContainer
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .defaultMinSize(minWidth = 104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("ai_thinking_level_chip")
                            .clickable { showThinkingMenu = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_psychology),
                                contentDescription = null,
                                tint = if (aiConfig.thinkingLevel == AiThinkingLevel.OFF) {
                                    cs.onSurfaceVariant
                                } else {
                                    cs.onTertiaryContainer
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = thinkingText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (aiConfig.thinkingLevel == AiThinkingLevel.OFF) {
                                    cs.onSurface
                                } else {
                                    cs.onTertiaryContainer
                                },
                                maxLines = 1
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                                contentDescription = Lang.t("চিন্তা স্তর"),
                                tint = if (aiConfig.thinkingLevel == AiThinkingLevel.OFF) {
                                    cs.onSurfaceVariant
                                } else {
                                    cs.onTertiaryContainer
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showThinkingMenu,
                        onDismissRequest = { showThinkingMenu = false }
                    ) {
                        AiThinkingLevel.entries.forEach { level ->
                            val lbl = when (level) {
                                AiThinkingLevel.OFF -> Lang.t("বন্ধ আছে")
                                AiThinkingLevel.LOW -> Lang.t("কম")
                                AiThinkingLevel.MEDIUM -> Lang.t("মাঝারি")
                                AiThinkingLevel.HIGH -> Lang.t("বেশি")
                            }
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = lbl,
                                            fontWeight = if (aiConfig.thinkingLevel == level) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (aiConfig.thinkingLevel == level) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                tint = cs.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    showThinkingMenu = false
                                    onSelectThinkingLevel(level)
                                },
                                modifier = Modifier.testTag("ai_thinking_option_${level.id}")
                            )
                        }
                    }
                }
            }

            if (showChatList) {
                val timeFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
                val savedChats = remember(chatSessions) {
                    chatSessions.sortedByDescending { it.updatedAt }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Lang.t("চ্যাট তালিকা"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                showChatList = false
                                onNewChat()
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("ai_chat_list_new_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(Lang.t("নতুন চ্যাট"), fontSize = 12.sp)
                        }
                        TextButton(onClick = { showChatList = false }) {
                            Text(Lang.t("ফিরে যান"), fontSize = 12.sp)
                        }
                    }

                    if (savedChats.isEmpty() || (savedChats.size == 1 && savedChats.first().messages.isEmpty())) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = Lang.t("কোনো সংরক্ষিত চ্যাট নেই"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(savedChats, key = { it.id }) { session ->
                            val isActive = session.id == activeChatId
                            val titleText = session.title.ifBlank { Lang.t("নতুন চ্যাট") }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) cs.secondaryContainer else cs.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("ai_chat_item_${session.id}")
                                    .clickable {
                                        onSelectChat(session.id)
                                        showChatList = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_ai_assistant),
                                        contentDescription = null,
                                        tint = if (isActive) cs.primary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = titleText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isActive) cs.onSecondaryContainer else cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${session.messages.size} ${Lang.t("বার্তা")} · ${timeFmt.format(Date(session.updatedAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) cs.onSecondaryContainer.copy(alpha = 0.78f) else cs.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteChat(session.id) },
                                        enabled = !(isLoading && isActive),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ai_chat_delete_${session.id}")
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete),
                                            contentDescription = Lang.t("সরান"),
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
            // Middle scrollable body (weighted so Header + Controls + Typing Bar NEVER shrink under IME)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            // Expandable Custom API Provider Configure Card
            if (showApiSetup) {
                item(key = "api_setup_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Lang.t("API প্রোভাইডার ও কী সেটআপ"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = { showProviderPickerDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("ai_open_all_providers")
                            ) {
                                Text("${Lang.t("সব প্রোভাইডার")} (${CustomApiProvider.entries.size})", fontSize = 12.sp)
                            }
                        }

                        // Popular providers quick row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomApiProvider.entries.forEach { provider ->
                                FilterChip(
                                    selected = draftProvider == provider,
                                    onClick = {
                                        draftProvider = provider
                                        val (k, m, u) = getSavedProviderCreds(provider)
                                        draftApiKey = k
                                        draftModel = m
                                        draftBaseUrl = u
                                    },
                                    label = { Text(provider.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        // Get Free API Key button inside API Configure screen
                        OutlinedButton(
                            onClick = { showFreeProvidersDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_get_free_key_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = Lang.t("ফ্রি API কী নিন"),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary
                            )
                        }

                        if (draftProvider.requiresApiKey) {
                            OutlinedTextField(
                                value = draftApiKey,
                                onValueChange = { draftApiKey = it },
                                label = { Text("${draftProvider.label} API Key") },
                                singleLine = true,
                                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { revealKey = !revealKey }) {
                                        Icon(
                                            painter = painterResource(
                                                if (revealKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_custom_key_input")
                            )
                        }

                        OutlinedTextField(
                            value = draftModel,
                            onValueChange = { draftModel = it },
                            label = { Text(Lang.t("মডেল")) },
                            placeholder = { Text(draftProvider.defaultModel) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_model_input")
                        )

                        OutlinedTextField(
                            value = draftBaseUrl,
                            onValueChange = { draftBaseUrl = it },
                            label = { Text("API Base URL") },
                            placeholder = { Text(draftProvider.defaultBaseUrl) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_url_input")
                        )

                        Button(
                            onClick = {
                                onSaveCustomConfig(
                                    draftProvider,
                                    draftApiKey,
                                    draftModel,
                                    draftBaseUrl
                                )
                                if (!draftProvider.requiresApiKey || draftApiKey.trim().isNotEmpty()) {
                                    showApiSetup = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_custom_save_button")
                        ) {
                            Text(Lang.t("সেভ করুন এবং মডেল আনুন"))
                        }
                    }
                }
                }
            }

            // Active Website Context Bar & Website Shortcuts (when a real webpage is open)
            if (isRealPage) {
                item(key = "website_context_bar") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_public),
                            contentDescription = null,
                            tint = if (includePageContext) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Lang.t("খোলা ওয়েবসাইট কনটেক্সট"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = pageTitle.ifBlank { pageUrl },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = includePageContext,
                            onCheckedChange = onTogglePageContext,
                            modifier = Modifier.testTag("ai_page_context_switch")
                        )
                    }
                }
                }
            }

            if (messages.isEmpty() || isRealPage) {
                item(key = "shortcuts_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isRealPage && messages.isEmpty()) {
                            Text(
                                text = Lang.t("ওয়েবসাইট শর্টকাট"),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            shortcuts.forEach { (label, promptText) ->
                                FilledTonalButton(
                                    onClick = {
                                        if (isRealPage && includePageContext) {
                                            onSendPrompt(promptText)
                                        } else {
                                            input = promptText
                                        }
                                    },
                                    enabled = !isLoading,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                ) {
                                    Text(label, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

                if (messages.isEmpty() && streamingText.isBlank() && !isLoading) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isRealPage) {
                                    Lang.t("উপরে ওয়েবসাইট শর্টকাট চাপুন অথবা খোলা পেজ, ছবি বা ফাইল নিয়ে যেকোনো প্রশ্ন করুন।")
                                } else {
                                    Lang.t("উপরে আপনার পছন্দের API প্রোভাইডার ও মডেল বেছে নিন, ছবি বা ফাইল যোগ করুন এবং যেকোনো প্রশ্ন করুন।")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    var showThinking by remember(msg.id) { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                msg.isError -> cs.errorContainer
                                msg.isUser -> cs.primaryContainer
                                else -> cs.surfaceContainerHigh
                            },
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (!msg.isUser && msg.modelLabel.isNotBlank()) {
                                    Text(
                                        text = msg.modelLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (msg.isError) cs.onErrorContainer else cs.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (msg.attachmentNames.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        msg.attachmentNames.forEach { name ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = cs.surface.copy(alpha = 0.65f)
                                            ) {
                                                Text(
                                                    text = name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        .widthIn(max = 140.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (!msg.isUser && msg.thinkingText.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = cs.surface.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showThinking = !showThinking }
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_psychology),
                                                    contentDescription = null,
                                                    tint = cs.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = Lang.t("চিন্তা প্রক্রিয়া"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = cs.primary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(
                                                    painter = painterResource(
                                                        if (showThinking) R.drawable.ic_keyboard_arrow_up
                                                        else R.drawable.ic_keyboard_arrow_down
                                                    ),
                                                    contentDescription = null,
                                                    tint = cs.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (showThinking) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = msg.thinkingText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = cs.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        msg.isError -> cs.onErrorContainer
                                        msg.isUser -> cs.onPrimaryContainer
                                        else -> cs.onSurface
                                    }
                                )
                                if (!msg.isUser && !msg.isError && msg.text.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("ai_reply", msg.text))
                                                Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_content_copy),
                                                contentDescription = Lang.t("কপি"),
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (streamingText.isNotBlank()) {
                    item(key = "streaming_bubble") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier.widthIn(max = 320.dp)
                            ) {
                                Text(
                                    text = streamingText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                } else if (isLoading) {
                    item(key = "loading_indicator") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = Lang.t("চিন্তা করছে…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Fixed Bottom Typing Area (Unweighted so it ALWAYS preserves full 54dp+ height under IME)
            Column(modifier = Modifier.fillMaxWidth()) {
                // Attachments preview strip
                if (attachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachments.forEach { att ->
                            val previewBitmap = remember(att.id, att.base64Data) {
                                if (att.isImage && !att.base64Data.isNullOrBlank()) {
                                    try {
                                        val bytes = Base64.decode(att.base64Data, Base64.DEFAULT)
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                    } catch (_: Exception) {
                                        null
                                    }
                                } else {
                                    null
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceContainerHigh,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap,
                                            contentDescription = att.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_attach_file),
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 110.dp)
                                    )
                                    IconButton(
                                        onClick = { onRemoveAttachment(att.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = Lang.t("সরান"),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_attach_photo_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_image),
                            contentDescription = Lang.t("ছবি যোগ করুন"),
                            tint = cs.primary
                        )
                    }
                    IconButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_attach_file_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_attach_file),
                            contentDescription = Lang.t("ফাইল যোগ করুন"),
                            tint = cs.primary
                        )
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = {
                            Text(
                                text = if (isRealPage) {
                                    Lang.t("ওয়েবসাইট বা ফাইল নিয়ে প্রশ্ন করুন...")
                                } else {
                                    Lang.t("যেকোনো প্রশ্ন করুন...")
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("ai_prompt_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val txt = input.trim()
                            if (txt.isNotEmpty() || attachments.isNotEmpty()) {
                                input = ""
                                onSendPrompt(txt)
                            }
                        },
                        enabled = (input.trim().isNotEmpty() || attachments.isNotEmpty()) && !isLoading,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .defaultMinSize(minWidth = 64.dp)
                            .testTag("ai_send_button")
                    ) {
                        Text(Lang.t("জিজ্ঞাসা"), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            } // end if (!showChatList)
        }
    }

    // Searchable Live Model Picker Dialog
    if (showModelPickerDialog) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredModels = remember(availableModels, searchQuery, aiConfig.customModelId) {
            val base = (listOf(aiConfig.customModelId) + availableModels)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val q = searchQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) base else base.filter { it.lowercase(Locale.US).contains(q) }
        }
        AlertDialog(
            onDismissRequest = { showModelPickerDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Lang.t("মডেল বাছুন"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${aiConfig.customProvider.label} · ${availableModels.size} models",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshModels,
                        enabled = !modelsLoading,
                        modifier = Modifier.testTag("ai_refresh_models_button")
                    ) {
                        if (modelsLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = Lang.t("সব মডেল রিলোড")
                            )
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(Lang.t("মডেল খুঁজুন বা আইডি লিখুন...")) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!modelsStatus.isNullOrBlank()) {
                        Text(
                            text = modelsStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val typed = searchQuery.trim()
                        if (typed.isNotEmpty() && filteredModels.none { it.equals(typed, ignoreCase = true) }) {
                            item(key = "custom_typed_model") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = cs.primaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectModel(typed)
                                            draftModel = typed
                                            showModelPickerDialog = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Use \"$typed\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = cs.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                        items(filteredModels, key = { it }) { modelId ->
                            val isSelected = modelId == aiConfig.customModelId
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) cs.secondaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectModel(modelId)
                                        draftModel = modelId
                                        showModelPickerDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = modelId,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) cs.onSecondaryContainer else cs.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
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
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModelPickerDialog = false }) {
                    Text(Lang.t("বন্ধ"))
                }
            }
        )
    }

    // Worldwide API Provider Picker Dialog
    if (showProviderPickerDialog) {
        var providerQuery by remember { mutableStateOf("") }
        val filteredProviders = remember(providerQuery) {
            val q = providerQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) CustomApiProvider.entries else CustomApiProvider.entries.filter {
                it.label.lowercase(Locale.US).contains(q) || it.id.lowercase(Locale.US).contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showProviderPickerDialog = false },
            title = {
                Text(
                    text = Lang.t("API প্রোভাইডার বাছুন"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = providerQuery,
                        onValueChange = { providerQuery = it },
                        placeholder = { Text(Lang.t("প্রোভাইডার খুঁজুন...")) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredProviders, key = { it.id }) { p ->
                            val isSelected = p == draftProvider
                            val (savedK, _, _) = remember(p) { getSavedProviderCreds(p) }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) cs.secondaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        draftProvider = p
                                        val (k, m, u) = getSavedProviderCreds(p)
                                        draftApiKey = k
                                        draftModel = m
                                        draftBaseUrl = u
                                        showProviderPickerDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = if (savedK.isNotBlank()) Lang.t("API কী সেভ আছে") else p.defaultBaseUrl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (savedK.isNotBlank()) cs.primary else cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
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
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProviderPickerDialog = false }) {
                    Text(Lang.t("বন্ধ"))
                }
            }
        )
    }

    // Free Tier API Key Providers Dialog
    if (showFreeProvidersDialog) {
        var freeQuery by remember { mutableStateOf("") }
        val freeProviders = remember(freeQuery) {
            val allFree = CustomApiProvider.entries.filter { it.freeApiKeyUrl.isNotBlank() }
            val q = freeQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) allFree else allFree.filter {
                it.label.lowercase(Locale.US).contains(q) ||
                    it.id.lowercase(Locale.US).contains(q) ||
                    it.freeTierNote.lowercase(Locale.US).contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showFreeProvidersDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${Lang.t("ফ্রি API কী প্রোভাইডার")} (${CustomApiProvider.entries.count { it.freeApiKeyUrl.isNotBlank() }})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = Lang.t("যেকোনো প্রোভাইডারে ক্লিক করলে Cryndal ব্রাউজারে ওই সাইট খুলবে—লগইন করে API Key কপি করে এখানে বসান।"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = freeQuery,
                        onValueChange = { freeQuery = it },
                        placeholder = { Text(Lang.t("ফ্রি প্রোভাইডার খুঁজুন...")) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_free_providers_search")
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(freeProviders, key = { it.id }) { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceContainerHigh,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .testTag("ai_free_provider_${p.id}")
                                    .clickable {
                                        showFreeProvidersDialog = false
                                        draftProvider = p
                                        val (k, m, u) = getSavedProviderCreds(p)
                                        draftApiKey = k
                                        draftModel = m
                                        draftBaseUrl = u
                                        if (!p.requiresApiKey) {
                                            onSaveCustomConfig(p, "", p.defaultModel, p.defaultBaseUrl)
                                            showApiSetup = false
                                        } else {
                                            onOpenFreeApiProvider(p)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = p.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (!p.requiresApiKey) cs.primaryContainer else cs.secondaryContainer
                                            ) {
                                                Text(
                                                    text = if (!p.requiresApiKey) Lang.t("কী লাগবে না") else Lang.t("ফ্রি টিয়ার"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (!p.requiresApiKey) cs.onPrimaryContainer else cs.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (p.freeTierNote.isNotBlank()) {
                                            Text(
                                                text = p.freeTierNote,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = p.freeApiKeyUrl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        painter = painterResource(
                                            if (!p.requiresApiKey) R.drawable.ic_check else R.drawable.ic_open_in_new
                                        ),
                                        contentDescription = Lang.t("ফ্রি API কী নিন"),
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFreeProvidersDialog = false }) {
                    Text(Lang.t("বন্ধ"))
                }
            }
        )
    }
}

@Composable
private fun DownloadMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractedLinksSheet(
    links: List<ExtractedLinkItem>,
    onOpenInNewTab: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(links, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) links else links.filter {
            it.title.lowercase(Locale.US).contains(q) || it.url.lowercase(Locale.US).contains(q)
        }
    }

    FullScreenPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${Lang.t("পেজের সব লিংক")} (${links.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (filtered.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            val all = filtered.joinToString("\n") { it.url }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("links", all))
                            Toast.makeText(context, Lang.t("সব লিংক কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text(Lang.t("কপি"))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(Lang.t("খুঁজুন")) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = Lang.t("এখনো কোনো লিংক পাওয়া যায়নি"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 28.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.url }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainer,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onOpenInNewTab(item.url)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { item.url },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = item.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("url", item.url))
                                        Toast.makeText(context, Lang.t("লিংক কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_content_copy),
                                        contentDescription = Lang.t("লিংক কপি"),
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


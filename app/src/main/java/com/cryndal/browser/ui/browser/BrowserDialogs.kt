/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.browser

import kotlin.math.absoluteValue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cryndal.browser.BuildConfig
import com.cryndal.browser.R
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.Langs
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.QrHelper
import com.cryndal.browser.media.DownloadFolder
import com.cryndal.browser.media.MediaCandidate
import com.cryndal.browser.media.MediaFinder
import com.cryndal.browser.media.Updater
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Semaphore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SslWarningDialog(
    warning: PendingSslWarning,
    onContinue: () -> Unit,
    onBack: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(Lang.t("সতর্কতা — এই সাইটের নিরাপত্তা শংসাপত্র ঠিক নেই")) },
        text = {
            Text(
                "${warning.url}\n\n${Lang.t("এই সাইটটি নিরাপদ নাও হতে পারে। তবু কি ঢুকতে চান?")}",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onContinue, modifier = Modifier.testTag("ssl_continue_button")) {
                Text(Lang.t("তবু এগোন"))
            }
        },
        dismissButton = {
            TextButton(onClick = onBack, modifier = Modifier.testTag("ssl_back_button")) {
                Text(Lang.t("ফিরে যান"))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkContextSheet(
    data: LinkSheetData,
    onOpenNewTab: (String, Boolean) -> Unit,
    onDownload: (String) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = data.link,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            SheetAction(Lang.t("নতুন ট্যাবে খুলুন")) {
                onDismiss()
                onOpenNewTab(data.link, false)
            }
            SheetAction(Lang.t("ব্যক্তিগত ট্যাবে খুলুন")) {
                onDismiss()
                onOpenNewTab(data.link, true)
            }
            SheetAction(Lang.t("ডাউনলোড করুন")) {
                onDismiss()
                onDownload(data.link)
            }
            SheetAction(Lang.t("লিংক কপি করুন")) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("url", data.link))
                Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            SheetAction(Lang.t("লিংক শেয়ার")) {
                onDismiss()
                onShare(data.link)
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )
    }
}

private enum class MediaPickerSection { VIDEO, PHOTO, AUDIO, FILE }

internal object MediaThumbCache {
    val cache = LruCache<String, Bitmap>(28)
    val previewCache = LruCache<String, Bitmap>(6)
    // Comic pages are full-size images; loading a whole grid at once
    // saturates the connection and every thumbnail times out together.
    val gate = Semaphore(4)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPickerSheet(
    pageUrl: String,
    userAgent: String = "",
    items: List<MediaCandidate>,
    onDownload: (MediaCandidate) -> Unit,
    onPlay: (MediaCandidate) -> Unit,
    onRescan: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pageHost = remember(pageUrl) {
        try { Uri.parse(pageUrl).host.orEmpty() } catch (_: Exception) { "" }
    }

    val videos = remember(items) {
        items.filter {
            val k = MediaFinder.normalizeKind(it.kind, it.url)
            k == "video" || k == "stream"
        }
    }
    val photos = remember(items) {
        val raw = items.filter { MediaFinder.normalizeKind(it.kind, it.url) == "photo" }
        val seenStems = mutableSetOf<String>()
        val main = mutableListOf<MediaCandidate>()
        val demoted = mutableListOf<MediaCandidate>()
        for (item in raw) {
            val file = item.url.substringBefore('?').substringAfterLast('/').lowercase()
            val stem = file.substringBeforeLast('.')
            val isSiteArt = listOf("banner", "logo", "header", "avatar", "sprite", "favicon")
                .any { it in file }
            val isDuplicate = stem.isNotBlank() && !seenStems.add(stem)
            if (isSiteArt || isDuplicate) demoted.add(item) else main.add(item)
        }
        main + demoted
    }
    val audios = remember(items) {
        items.filter { MediaFinder.normalizeKind(it.kind, it.url) == "audio" }
    }
    val files = remember(items) {
        items.filter { MediaFinder.normalizeKind(it.kind, it.url) == "file" }
    }

    var selectedSection by remember(items) {
        mutableStateOf(
            when {
                videos.isNotEmpty() -> MediaPickerSection.VIDEO
                photos.isNotEmpty() -> MediaPickerSection.PHOTO
                audios.isNotEmpty() -> MediaPickerSection.AUDIO
                files.isNotEmpty() -> MediaPickerSection.FILE
                else -> MediaPickerSection.VIDEO
            }
        )
    }
    var queuedUrls by remember(pageUrl) { mutableStateOf(setOf<String>()) }
    var previewIndex by remember(pageUrl) { mutableStateOf<Int?>(null) }

    fun triggerDownload(item: MediaCandidate) {
        queuedUrls = queuedUrls + item.url
        onDownload(item)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_play_circle),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Lang.t("ওয়েবসাইট মিডিয়া"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (pageHost.isNotEmpty()) {
                        Text(
                            text = pageHost,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onRescan,
                    modifier = Modifier.testTag("media_rescan_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = Lang.t("পুনরায় খুঁজুন"),
                        tint = cs.primary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("media_close_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = Lang.t("বন্ধ করুন")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Dedicated Video / Photo / Audio section switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MediaSectionTabPill(
                    selected = selectedSection == MediaPickerSection.VIDEO,
                    iconRes = R.drawable.ic_play_circle,
                    label = Lang.t("ভিডিও"),
                    count = videos.size,
                    tag = "media_tab_video",
                    onClick = { selectedSection = MediaPickerSection.VIDEO }
                )
                MediaSectionTabPill(
                    selected = selectedSection == MediaPickerSection.PHOTO,
                    iconRes = R.drawable.ic_image,
                    label = Lang.t("ছবি"),
                    count = photos.size,
                    tag = "media_tab_photo",
                    onClick = { selectedSection = MediaPickerSection.PHOTO }
                )
                MediaSectionTabPill(
                    selected = selectedSection == MediaPickerSection.AUDIO,
                    iconRes = R.drawable.ic_audiotrack,
                    label = Lang.t("অডিও"),
                    count = audios.size,
                    tag = "media_tab_audio",
                    onClick = { selectedSection = MediaPickerSection.AUDIO }
                )
                if (files.isNotEmpty()) {
                    MediaSectionTabPill(
                        selected = selectedSection == MediaPickerSection.FILE,
                        iconRes = R.drawable.ic_attach_file,
                        label = Lang.t("ফাইল"),
                        count = files.size,
                        tag = "media_tab_file",
                        onClick = { selectedSection = MediaPickerSection.FILE }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            when (selectedSection) {
                MediaPickerSection.VIDEO -> {
                    if (videos.isEmpty()) {
                        MediaSectionEmptyState(
                            iconRes = R.drawable.ic_play_circle,
                            title = Lang.t("কোনো ভিডিও পাওয়া যায়নি"),
                            subtitle = Lang.t("পেজ স্ক্রল করুন বা মিডিয়া চালু করে রিফ্রেশ চাপুন।"),
                            onRescan = onRescan
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(videos, key = { it.url }) { m ->
                                MediaAudioVideoCard(
                                    item = m,
                                    kind = MediaFinder.normalizeKind(m.kind, m.url),
                                    isQueued = m.url in queuedUrls,
                                    canPlay = true,
                                    onPlay = { onPlay(m) },
                                    onDownload = { triggerDownload(m) }
                                )
                            }
                        }
                    }
                }

                MediaPickerSection.PHOTO -> {
                    if (photos.isEmpty()) {
                        MediaSectionEmptyState(
                            iconRes = R.drawable.ic_image,
                            title = Lang.t("কোনো ছবি পাওয়া যায়নি"),
                            subtitle = Lang.t("পেজ স্ক্রল করুন বা মিডিয়া চালু করে রিফ্রেশ চাপুন।"),
                            onRescan = onRescan
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 400.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            gridItems(photos, key = { it.url }) { m ->
                                MediaPhotoCard(
                                    item = m,
                                    referer = pageUrl,
                                    userAgent = userAgent,
                                    isQueued = m.url in queuedUrls,
                                    onPreview = { previewIndex = photos.indexOf(m).coerceAtLeast(0) },
                                    onDownload = { triggerDownload(m) }
                                )
                            }
                        }
                    }
                }

                MediaPickerSection.AUDIO -> {
                    if (audios.isEmpty()) {
                        MediaSectionEmptyState(
                            iconRes = R.drawable.ic_audiotrack,
                            title = Lang.t("কোনো অডিও পাওয়া যায়নি"),
                            subtitle = Lang.t("পেজ স্ক্রল করুন বা মিডিয়া চালু করে রিফ্রেশ চাপুন।"),
                            onRescan = onRescan
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(audios, key = { it.url }) { m ->
                                MediaAudioVideoCard(
                                    item = m,
                                    kind = "audio",
                                    isQueued = m.url in queuedUrls,
                                    canPlay = true,
                                    onPlay = { onPlay(m) },
                                    onDownload = { triggerDownload(m) }
                                )
                            }
                        }
                    }
                }

                MediaPickerSection.FILE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(files, key = { it.url }) { m ->
                            MediaAudioVideoCard(
                                item = m,
                                kind = "file",
                                isQueued = m.url in queuedUrls,
                                canPlay = false,
                                onPlay = {},
                                onDownload = { triggerDownload(m) }
                            )
                        }
                    }
                }
            }
        }
    }

    previewIndex?.let { index ->
        MediaPhotoPreview(
            items = photos,
            initialIndex = index,
            referer = pageUrl,
            userAgent = userAgent,
            queuedUrls = queuedUrls,
            onDownload = { triggerDownload(it) },
            onDismiss = { previewIndex = null }
        )
    }
}

@Composable
private fun MediaSectionTabPill(
    selected: Boolean,
    @DrawableRes iconRes: Int,
    label: String,
    count: Int,
    tag: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) cs.primaryContainer else cs.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag(tag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) cs.onPrimaryContainer else cs.onSurface
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) cs.primary else cs.surfaceContainerHigh
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun MediaAudioVideoCard(
    item: MediaCandidate,
    kind: String,
    isQueued: Boolean,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val label = MediaFinder.titleFor(kind, item.label)
    val host = remember(item.url) {
        try { Uri.parse(item.url).host.orEmpty() } catch (_: Exception) { "" }
    }
    val badge = remember(item.url, kind) { MediaFinder.badgeFor(item.url, kind) }
    val sub = remember(host, item.sizeText) {
        buildString {
            if (host.isNotEmpty()) append(host)
            if (item.sizeText.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append(item.sizeText)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = if (canPlay) onPlay else onDownload)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when (kind) {
                    "audio" -> cs.tertiaryContainer
                    "file" -> cs.secondaryContainer
                    else -> cs.primaryContainer
                },
                modifier = Modifier.size(width = 48.dp, height = 40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = when (kind) {
                            "audio" -> cs.onTertiaryContainer
                            "file" -> cs.onSecondaryContainer
                            else -> cs.onPrimaryContainer
                        },
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (sub.isNotEmpty()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (canPlay) {
                IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
                    Icon(
                        painter = painterResource(if (isQueued) R.drawable.ic_check else R.drawable.ic_download),
                        contentDescription = Lang.t("ডাউনলোড"),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = cs.primary,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = if (canPlay) onPlay else onDownload)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(if (canPlay) R.drawable.ic_play_arrow else if (isQueued) R.drawable.ic_check else R.drawable.ic_download),
                        contentDescription = if (canPlay) Lang.t("প্লে") else Lang.t("ডাউনলোড"),
                        tint = cs.onPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPhotoCard(
    item: MediaCandidate,
    referer: String,
    userAgent: String,
    isQueued: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val label = MediaFinder.titleFor("photo", item.label)
    val badge = remember(item.url) { MediaFinder.badgeFor(item.url, "photo") }
    var retry by remember(item.url) { mutableIntStateOf(0) }
    var thumb by remember(item.url) { mutableStateOf(MediaThumbCache.cache.get(item.url)) }
    var failed by remember(item.url) { mutableStateOf(false) }
    LaunchedEffect(item.url, retry) {
        if (thumb == null) {
            failed = false
            val bmp = withContext(Dispatchers.IO) {
                loadMediaBitmap(item.url, referer, userAgent, maxDim = 420)
            }
            if (bmp != null) {
                MediaThumbCache.cache.put(item.url, bmp)
                thumb = bmp
            } else {
                failed = true
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPreview)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(122.dp)
                    .background(cs.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumb
                when {
                    bmp != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.url, isCurrent) {
                        if (!isCurrent) return@pointerInput
                        awaitEachGesture {
                            var pinch = false
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size >= 2) pinch = true
                                if (pinch || scale > 1.01f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        scale = (scale * zoom).coerceIn(1f, 5f)
                                        offset = if (scale <= 1.01f) Offset.Zero else offset + pan
                                        onZoomedChange(scale > 1.01f)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (scale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                                onZoomedChange(false)
                            }
                        }
                    }
            ) {
                if (pageOffset > 0.01f && scale <= 1.01f) {
                    // Folha virando de verdade: a imagem é fatiada em
                    // faixas verticais e cada faixa dobra em volta de um
                    // cilindro imaginário junto da dobra, que acompanha o
                    // arrasto. Faixa que passa da metade vira o verso
                    // espelhado com tinta creme; sombra na dobra, brilho
                    // no topo da curva e textura fina de papel por cima.
                    val img = bmp.asImageBitmap()
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fit = min(size.width / img.width, size.height / img.height)
                        val dw = img.width * fit
                        val dh = img.height * fit
                        val dx = (size.width - dw) / 2f
                        val dy = (size.height - dh) / 2f
                        val o = pageOffset.coerceIn(0f, 1f)
                        val foldX = dx + dw * (1f - o * 0.92f)
                        val radius = dw * 0.16f
                        // Sombra suave sobre a parte já revelada.
                        val shadowW = dw * 0.30f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.38f * o)
                                ),
                                startX = foldX - shadowW,
                                endX = foldX
                            ),
                            topLeft = Offset(foldX - shadowW, dy),
                            size = Size(shadowW, dh)
                        )
                        val strips = 36
                        val stripW = dw / strips
                        val srcStripW = img.width / strips
                        for (i in 0 until strips) {
                            val srcX = i * srcStripW
                            val srcW = if (i == strips - 1) img.width - srcX else srcStripW
                            val cx = dx + i * stripW + stripW / 2f
                            if (cx <= foldX) {
                                drawImage(
                                    image = img,
                                    srcOffset = IntOffset(srcX, 0),
                                    srcSize = IntSize(srcW, img.height),
                                    dstOffset = IntOffset(
                                        (dx + i * stripW).roundToInt(), dy.roundToInt()
                                    ),
                                    dstSize = IntSize(
                                        stripW.roundToInt().coerceAtLeast(1),
                                        dh.roundToInt().coerceAtLeast(1)
                                    )
                                )
                            } else {
                                val theta = ((cx - foldX) / radius)
                                    .coerceAtMost(PI.toFloat())
                                val cosT = cos(theta)
                                val sinT = sin(theta)
                                val destW = (stripW * cosT.absoluteValue)
                                    .coerceAtLeast(1f)
                                val destX = foldX + radius * sinT - destW / 2f
                                val destH = dh * (1f - 0.05f * sinT)
                                val destY = dy + (dh - destH) / 2f
                                drawImage(
                                    image = img,
                                    srcOffset = IntOffset(srcX, 0),
                                    srcSize = IntSize(srcW, img.height),
                                    dstOffset = IntOffset(
                                        destX.roundToInt(), destY.roundToInt()
                                    ),
                                    dstSize = IntSize(
                                        destW.roundToInt().coerceAtLeast(1),
                                        destH.roundToInt().coerceAtLeast(1)
                                    )
                                )
                                // Luz da curva: brilho no topo, verso
                                // creme depois da metade da dobra.
                                val shade = when {
                                    theta > PI.toFloat() / 2f -> Color(0xFFF5ECD6)
                                        .copy(
                                            alpha = 0.55f *
                                                ((theta - PI.toFloat() / 2f) /
                                                    (PI.toFloat() / 2f))
                                        )
                                    else -> Color.White.copy(alpha = 0.16f * sinT)
                                }
                                drawRect(
                                    color = shade,
                                    topLeft = Offset(destX, destY),
                                    size = Size(destW, destH)
                                )
                                // Escurecimento junto da dobra.
                                drawRect(
                                    color = Color.Black.copy(
                                        alpha = 0.20f * (1f - cosT.absoluteValue)
                                    ),
                                    topLeft = Offset(destX, destY),
                                    size = Size(destW, destH)
                                )
                            }
                        }
                        // Textura de papel sobre a folha.
                        val step = 7.dp.toPx()
                        var tx = dx + step
                        while (tx < dx + dw) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.045f * o),
                                start = Offset(tx, dy),
                                end = Offset(tx, dy + dh),
                                strokeWidth = 1f
                            )
                            tx += step
                        }
                    }
                } else {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }
            }
            failed -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_image),
                            contentDescription = null,
                            tint = cs.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = Lang.t("ছবি লোড করা যায়নি"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        TextButton(onClick = { retry++ }) {
                            Text(Lang.t("আবার চেষ্টা করুন"), color = cs.primary)
                        }
                    }
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = cs.primary,
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = Lang.t("ছবি লোড হচ্ছে…"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        painter = painterResource(if (isQueued) R.drawable.ic_check else R.drawable.ic_download),
                        contentDescription = Lang.t("ডাউনলোড"),
                        tint = if (isQueued) cs.secondary else cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPhotoPreview(
    items: List<MediaCandidate>,
    initialIndex: Int,
    referer: String,
    userAgent: String,
    queuedUrls: Set<String>,
    onDownload: (MediaCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size.coerceAtLeast(1) }
    )
    var zoomed by remember { mutableStateOf(false) }
    val current = items.getOrNull(pagerState.currentPage) ?: return
    val label = MediaFinder.titleFor("photo", current.label)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${items.size}",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = { onDownload(current) }) {
                        Icon(
                            painter = painterResource(
                                if (current.url in queuedUrls) R.drawable.ic_check else R.drawable.ic_download
                            ),
                            contentDescription = Lang.t("ডাউনলোড"),
                            tint = cs.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = Lang.t("বন্ধ করুন"),
                            tint = Color.White
                        )
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !zoomed,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    // Efeito de página de revista virando: a folha gira em
                    // torno da borda oposta ao arrasto acompanhando o dedo,
                    // opaca como papel, com sombra na dobra, faixa de
                    // brilho, textura sutil e o verso creme aparecendo na
                    // segunda metade da virada. A página que está sendo
                    // revelada recebe a sombra projetada da folha.
                    val offset = ((pagerState.currentPage - page) +
                        pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                    val turn = offset.absoluteValue
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationY = if (offset > 0f) 0f else -offset * 45f
                                transformOrigin = TransformOrigin(
                                    pivotFractionX = if (offset > 0f) 1f else 0f,
                                    pivotFractionY = 0.5f
                                )
                                cameraDistance = 14f * density
                                scaleX = 1f - turn * 0.05f
                                scaleY = 1f - turn * 0.045f
                                shadowElevation = turn * 36f
                            }
                            .clip(RoundedCornerShape((2f + turn * 10f).dp))
                    ) {
                        MediaPhotoPage(
                            item = items[page],
                            referer = referer,
                            userAgent = userAgent,
                            isCurrent = page == pagerState.currentPage,
                            pageOffset = offset,
                            onZoomedChange = { if (page == pagerState.currentPage) zoomed = it }
                        )
                        if (offset < -0.01f && !zoomed) {
                            PageTurnOverlay(offset = offset)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Luz e textura da folha virando, desenhadas por cima da foto.
 *
 * offset > 0: página saindo (folha levantada). Sombra cresce junto da
 * dobra, uma faixa de brilho corre ao lado dela e, depois da metade da
 * virada, o verso creme do papel aparece por cima da imagem.
 * offset < 0: página entrando (sendo revelada). Recebe a sombra
 * projetada da folha que está virando por cima dela.
 *
 * Só gradientes e linhas finas: custo baixo, sem travar o arrasto.
 */
@Composable
private fun PageTurnOverlay(offset: Float) {
    val turn = offset.absoluteValue.coerceIn(0f, 1f)
    val leaving = offset > 0f
    Box(modifier = Modifier.fillMaxSize()) {
        if (leaving) {
            // Sombra da dobra: escurece em direção à borda que gira.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.55f to Color.Transparent,
                                0.82f to Color.Black.copy(alpha = 0.18f * turn),
                                1f to Color.Black.copy(alpha = 0.45f * turn)
                            )
                        )
                    )
            )
            // Faixa de brilho do papel curvado, logo antes da dobra.
            val shineCenter = 0.98f - turn * 0.55f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                (shineCenter - 0.16f).coerceIn(0f, 1f) to Color.Transparent,
                                shineCenter.coerceIn(0f, 1f) to
                                    Color.White.copy(alpha = 0.22f * turn),
                                (shineCenter + 0.10f).coerceIn(0f, 1f) to Color.Transparent
                            )
                        )
                    )
            )
            // Verso da folha: creme translúcido depois da metade.
            val backAlpha = ((turn - 0.35f) / 0.65f).coerceIn(0f, 1f)
            if (backAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.45f to Color(0xFFF3E9D2).copy(alpha = 0.25f * backAlpha),
                                    1f to Color(0xFFF7EFDB).copy(alpha = 0.75f * backAlpha)
                                )
                            )
                        )
                )
            }
        } else {
            // Sombra projetada sobre a página que está aparecendo.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.55f * turn),
                                0.35f to Color.Black.copy(alpha = 0.22f * turn),
                                0.7f to Color.Transparent,
                                1f to Color.Transparent
                            )
                        )
                    )
            )
        }
        // Textura de papel: linhas verticais bem finas e fracas.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 7.dp.toPx()
            val lineAlpha = 0.05f * turn
            var x = step
            while (x < size.width) {
                drawLine(
                    color = Color.White.copy(alpha = lineAlpha),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                drawLine(
                    color = Color.Black.copy(alpha = lineAlpha * 0.8f),
                    start = Offset(x + 1.5f, 0f),
                    end = Offset(x + 1.5f, size.height),
                    strokeWidth = 1f
                )
                x += step
            }
        }
    }
}

@Composable
private fun MediaPhotoPage(
    item: MediaCandidate,
    referer: String,
    userAgent: String,
    isCurrent: Boolean,
    pageOffset: Float = 0f,
    onZoomedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val label = MediaFinder.titleFor("photo", item.label)
    var retry by remember(item.url) { mutableIntStateOf(0) }
    var bitmap by remember(item.url) {
        mutableStateOf(MediaThumbCache.previewCache.get(item.url))
    }
    var failed by remember(item.url) { mutableStateOf(false) }
    var scale by remember(item.url) { mutableFloatStateOf(1f) }
    var offset by remember(item.url) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(item.url, retry) {
        if (bitmap == null) {
            failed = false
            val bmp = withContext(Dispatchers.IO) {
                loadMediaBitmap(item.url, referer, userAgent, maxDim = 1800)
            }
            if (bmp != null) {
                MediaThumbCache.previewCache.put(item.url, bmp)
                bitmap = bmp
            } else {
                failed = true
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap ?: MediaThumbCache.cache.get(item.url)
        when {
            bmp != null -> Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.url, isCurrent) {
                        if (!isCurrent) return@pointerInput
                        awaitEachGesture {
                            var pinch = false
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size >= 2) pinch = true
                                if (pinch || scale > 1.01f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        scale = (scale * zoom).coerceIn(1f, 5f)
                                        offset = if (scale <= 1.01f) Offset.Zero else offset + pan
                                        onZoomedChange(scale > 1.01f)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (scale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                                onZoomedChange(false)
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
            failed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_image),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = Lang.t("ছবি লোড করা যায়নি"),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = { retry++ }) {
                    Text(Lang.t("আবার চেষ্টা করুন"), color = cs.primary)
                }
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = cs.primary)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = Lang.t("ছবি লোড হচ্ছে…"),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (bitmap == null && !failed && bmp != null) {
            CircularProgressIndicator(
                color = cs.primary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(18.dp)
                    .size(26.dp),
                strokeWidth = 3.dp
            )
        }
    }
}

// Loads a captured image with the page session itself: exact User-Agent,
// Referer, Origin and the cookies scoped to the image URL. Sites with
// hotlink/anti-bot protection bind their clearance cookie to the session
// agent, so a generic agent gets refused while the page and the download
// (which already used the session agent) work. Cookies stay on device.
internal fun loadMediaBitmap(
    url: String,
    referer: String,
    userAgent: String,
    maxDim: Int
): Bitmap? {
    MediaThumbCache.gate.acquire()
    try {
        var current = url
        repeat(6) {
            var cn: HttpURLConnection? = null
            try {
                cn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 12000
                    readTimeout = 20000
                    setRequestProperty(
                        "User-Agent",
                        userAgent.ifBlank {
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                        }
                    )
                    val cookie = try {
                        CookieManager.getInstance().getCookie(current)
                    } catch (_: Exception) {
                        null
                    }
                    if (!cookie.isNullOrEmpty()) setRequestProperty("Cookie", cookie)
                    if (referer.isNotEmpty()) {
                        setRequestProperty("Referer", referer)
                        val ref = try { Uri.parse(referer) } catch (_: Exception) { null }
                        val scheme = ref?.scheme
                        val host = ref?.host
                        if (!scheme.isNullOrEmpty() && !host.isNullOrEmpty()) {
                            setRequestProperty("Origin", "$scheme://$host")
                        }
                        val imgHost = try { Uri.parse(current).host } catch (_: Exception) { null }
                        setRequestProperty(
                            "Sec-Fetch-Site",
                            if (!imgHost.isNullOrEmpty() && imgHost == host) "same-origin" else "cross-site"
                        )
                    }
                    setRequestProperty(
                        "Accept",
                        "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
                    )
                    setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                    setRequestProperty("Sec-Fetch-Dest", "image")
                    setRequestProperty("Sec-Fetch-Mode", "no-cors")
                }
                val code = cn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = cn.getHeaderField("Location") ?: return null
                    current = URL(URL(current), location).toString()
                    return@repeat
                }
                if (code !in 200..299) return null
                val contentType = cn.contentType?.lowercase(Locale.US).orEmpty()
                if (contentType.startsWith("text/html")) return null
                val out = ByteArrayOutputStream()
                cn.inputStream.use { input ->
                    val buf = ByteArray(32768)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        if (out.size() > 32 * 1024 * 1024) return null
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest / sample > maxDim) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } catch (_: Exception) {
                return null
            } finally {
                try { cn?.disconnect() } catch (_: Exception) {}
            }
        }
        return null
    } finally {
        MediaThumbCache.gate.release()
    }
}

@Composable
private fun MediaSectionEmptyState(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onRescan: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = cs.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(onClick = onRescan) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(Lang.t("পুনরায় খুঁজুন"))
            }
        }
    }
}

@Composable
fun MediaPickerDialog(
    title: String,
    items: List<MediaCandidate>,
    onSelect: (MediaCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items) { m ->
                    val label = MediaFinder.titleFor(m.kind, m.label).take(46)
                    val host = try { Uri.parse(m.url).host.orEmpty() } catch (_: Exception) { "" }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(m) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            val sub = buildString {
                                if (host.isNotEmpty()) append(host)
                                if (m.sizeText.isNotEmpty()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(m.sizeText)
                                }
                            }
                            if (sub.isNotEmpty()) {
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun TubePickerDialog(
    data: TubePickerData,
    tubeInstalled: Boolean,
    installPhase: TubeInstallPhase,
    onHelperApp: () -> Unit,
    onRetryInstall: () -> Unit,
    onInstallApk: (String) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBusy = installPhase is TubeInstallPhase.Fetching ||
        installPhase is TubeInstallPhase.Downloading

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_download),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(Lang.t("ক্রিন্ডাল টিউব")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (installPhase) {
                    TubeInstallPhase.Idle -> {
                        Text(
                            text = Lang.t("ইউটিউব ভিডিও ডাউনলোড করতে ক্রিন্ডাল টিউব অ্যাপ লাগবে। ইনস্টল করার পর ডাউনলোড বাটনে চাপলেই পপআপ চালু হবে।"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (data.fileName.isNotBlank()) {
                            Text(
                                text = data.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    TubeInstallPhase.Fetching -> {
                        Text(
                            text = Lang.t("সর্বশেষ সংস্করণ খোঁজা হচ্ছে…"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tube_install_progress")
                        )
                    }

                    is TubeInstallPhase.Downloading -> {
                        val hasTotal = installPhase.totalBytes > 0L
                        val fraction = if (hasTotal) {
                            (installPhase.downloadedBytes.toFloat() / installPhase.totalBytes.toFloat())
                                .coerceIn(0f, 1f)
                        } else 0f
                        val percent = (fraction * 100f).toInt()
                        val versionLabel = if (installPhase.version.isNotBlank()) {
                            "Cryndal Tube v${installPhase.version}"
                        } else {
                            Lang.t("ক্রিন্ডাল টিউব")
                        }
                        Text(
                            text = "${Lang.t("ডাউনলোড হচ্ছে…")} ($versionLabel)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (hasTotal) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tube_install_progress")
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tube_install_progress")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (hasTotal) {
                                    "${formatMegabytes(installPhase.downloadedBytes)} / ${formatMegabytes(installPhase.totalBytes)}"
                                } else {
                                    formatMegabytes(installPhase.downloadedBytes)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasTotal) {
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    is TubeInstallPhase.ReadyToInstall -> {
                        Text(
                            text = Lang.t("ডাউনলোড সম্পন্ন, ইনস্টল করার জন্য প্রস্তুত"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (installPhase.version.isNotBlank()) {
                            Text(
                                text = "Cryndal Tube v${installPhase.version}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is TubeInstallPhase.Error -> {
                        Text(
                            text = installPhase.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (installPhase) {
                TubeInstallPhase.Idle -> {
                    TextButton(
                        onClick = onHelperApp,
                        modifier = Modifier.testTag("tube_helper_button")
                    ) {
                        Text(if (tubeInstalled) Lang.t("Tube অ্যাপে খোলো") else Lang.t("ক্রিন্ডাল টিউব ইনস্টল"))
                    }
                }

                TubeInstallPhase.Fetching, is TubeInstallPhase.Downloading -> {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("tube_cancel_download_button")
                    ) {
                        Text(Lang.t("বাতিল"))
                    }
                }

                is TubeInstallPhase.ReadyToInstall -> {
                    TextButton(
                        onClick = { onInstallApk(installPhase.apkUri) },
                        modifier = Modifier.testTag("tube_install_apk_button")
                    ) {
                        Text(Lang.t("ইনস্টল"))
                    }
                }

                is TubeInstallPhase.Error -> {
                    TextButton(
                        onClick = onRetryInstall,
                        modifier = Modifier.testTag("tube_retry_button")
                    ) {
                        Text(Lang.t("আবার চেষ্টা করুন"))
                    }
                }
            }
        },
        dismissButton = {
            if (!isBusy) {
                Row {
                    if (installPhase is TubeInstallPhase.Idle || installPhase is TubeInstallPhase.Error) {
                        TextButton(onClick = onShare, modifier = Modifier.testTag("tube_share_button")) {
                            Text(Lang.t("লিংক শেয়ার"))
                        }
                    }
                    TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
                }
            }
        }
    )
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun DownloadConfirmDialog(
    data: DownloadConfirmData,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var folder by remember(data) { mutableStateOf(data.folder) }
    var chosenLabel by remember(data) {
        mutableStateOf(
            if (DownloadFolder.isTree(data.folder)) DownloadFolder.label(context, data.folder) else null
        )
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            folder = DownloadFolder.remember(context, uri)
            chosenLabel = DownloadFolder.label(context, folder)
        }
    }
    val origin = remember(data.url) {
        try { android.net.Uri.parse(data.url).host ?: data.url } catch (_: Exception) { data.url }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Baixar arquivo?") },
        text = {
            Column {
                Text(data.fileName, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Origem: $origin", style = MaterialTheme.typography.bodySmall)
                if (data.length > 0) {
                    Text(
                        "Tamanho: " + com.cryndal.browser.media.Downloader.sizeText(data.length),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Pasta de destino", style = MaterialTheme.typography.labelLarge)
                val options = buildList {
                    add("Download" to "Downloads")
                    if (DownloadFolder.isTree(folder)) {
                        add(folder to (chosenLabel ?: "Pasta escolhida"))
                    }
                }
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { folder = value }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = folder == value, onClick = { folder = value })
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { folderPicker.launch(null) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Escolher pasta…",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(folder) }) { Text("Baixar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun DownloadManagerPickerDialog(
    data: DownloadPickerData,
    onChoose: (pkg: String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("কিসে নামাবেন?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dl_internal_choice")
                        .clickable { onChoose(null) }
                ) {
                    Text(
                        text = Lang.t("এই ব্রাউজারেই"),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
                data.apps.forEach { app ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoose(app.pkg) }
                    ) {
                        Text(
                            text = app.label,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun SavePasswordDialog(
    prompt: AutofillPrompt,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("পাসওয়ার্ড সেভ করবেন?")) },
        text = {
            Text(
                buildString {
                    append(prompt.host)
                    if (prompt.user.isNotEmpty()) append("\n${prompt.user}")
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onSave, modifier = Modifier.testTag("save_cred_confirm")) {
                Text(Lang.t("সেভ করুন"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("save_cred_dismiss")) {
                Text(Lang.t("এখন না"))
            }
        }
    )
}

@Composable
fun SiteEditorDialog(
    isAdd: Boolean,
    initial: SavedSite?,
    onSave: (oldUrl: String?, name: String, url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAdd) Lang.t("+ নতুন সাইট যোগ করুন") else Lang.t("সাইট")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(Lang.t("সাইটের নাম")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(Lang.t("সাইটের ঠিকানা")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (url.trim().isNotEmpty()) {
                        onSave(initial?.url, name, url)
                    }
                },
                modifier = Modifier.testTag("site_editor_save")
            ) {
                Text(Lang.t("সেভ করুন"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun TranslateOptionsDialog(
    onTranslateNow: () -> Unit,
    onOriginal: () -> Unit,
    onPickLanguage: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { PrefsStore.prefs(context) }
    var auto by remember { mutableStateOf(prefs.getBoolean("autotranslate", false)) }
    val curCode = prefs.getString("translang", Lang.defaultTranslateCode()) ?: Lang.defaultTranslateCode()
    val curName = Langs.nameForApp(curCode)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("অনুবাদ")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetAction("${Lang.t("এখন অনুবাদ করুন")} ($curName)") {
                    onDismiss()
                    onTranslateNow()
                }
                SheetAction(Lang.t("আসল পেজ দেখুন")) {
                    onDismiss()
                    onOriginal()
                }
                SheetAction("${Lang.t("অনুবাদের ভাষা")} · $curName") {
                    onDismiss()
                    onPickLanguage()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Lang.t("আপনাআপনি অনুবাদ"), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = auto,
                        onCheckedChange = {
                            auto = it
                            prefs.edit().putBoolean("autotranslate", it).apply()
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বন্ধ")) }
        }
    )
}

@Composable
fun TranslateLanguagePickerDialog(
    onPicked: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { PrefsStore.prefs(context) }
    val cur = prefs.getString("translang", Lang.defaultTranslateCode()) ?: Lang.defaultTranslateCode()
    var search by remember { mutableStateOf("") }
    val all = remember { Langs.all }
    val filtered = remember(search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) all else all.filter {
            it.displayPt().lowercase(Locale.US).contains(q) ||
                it.enName.lowercase(Locale.US).contains(q) ||
                it.bnName.lowercase(Locale.US).contains(q) ||
                it.code.lowercase(Locale.US).contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("অনুবাদের ভাষা")) },
        text = {
            Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(Lang.t("ভাষা খুঁজুন")) },
                    leadingIcon = {
                        Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(filtered, key = { it.code }) { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    prefs.edit().putString("translang", lang.code).apply()
                                    onPicked(lang.code)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = cur == lang.code, onClick = null)
                            Text(
                                text = if (Lang.code() == "pt") lang.displayPt() else lang.display(Lang.isEn()),
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    data: UpdatePromptData,
    onDownload: (UpdatePromptData) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val curVer = remember { Updater.currentVersion(context) }
    val notes = remember(data.notes) { data.notes.trim().take(1200) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(Lang.t("নতুন সংস্করণ পাওয়া গেছে"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "v$curVer → v${data.version}",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = Lang.t("ক্রিন্ডাল ব্রাউজারের নতুন সংস্করণ v%s ডাউনলোড ও ইনস্টলের জন্য প্রস্তুত।")
                        .replace("%s", data.version),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (notes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainer,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownload(data) },
                modifier = Modifier.testTag("update_download_button")
            ) {
                Text(Lang.t("ডাউনলোড করুন"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("update_later_button")) {
                Text(Lang.t("পরে"))
            }
        }
    )
}

@Composable
fun NetworkCheckDialog(
    text: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("নেটওয়ার্ক পরীক্ষা")) },
        text = { Text(text, style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("ঠিক আছে")) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SiteSecuritySheet(
    url: String,
    isIncognito: Boolean,
    blockedAdsOnTab: Int,
    blockedPopupsOnTab: Int = 0,
    blockedRedirectsOnTab: Int = 0,
    sessionBlockedAds: Int,
    adBlockEnabled: Boolean,
    siteAllowlisted: Boolean = false,
    redirectsAllowedOnSite: Boolean = false,
    jsEnabled: Boolean,
    imagesEnabled: Boolean,
    desktopMode: Boolean,
    notificationsAllowed: Boolean = false,
    onToggleAdBlock: () -> Unit,
    onToggleSiteAllowlist: () -> Unit = {},
    onToggleSiteRedirects: () -> Unit = {},
    onOpenAdBlockSettings: () -> Unit = {},
    onToggleJs: () -> Unit,
    onToggleImages: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleNotifications: () -> Unit = {},
    onOpenReader: () -> Unit,
    onOpenSource: () -> Unit,
    onSaveOffline: () -> Unit,
    onClearSiteCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isReal = url.startsWith("http://") || url.startsWith("https://")
    val isHttps = url.startsWith("https://")
    val host = remember(url) {
        if (!isReal) Lang.t("হোম পেজ")
        else try { Uri.parse(url).host.orEmpty().ifEmpty { url } } catch (_: Exception) { url }
    }
    val statusTitle = when {
        isIncognito -> Lang.t("ব্যক্তিগত ট্যাব — ইতিহাস বা কুকি রাখা হবে না")
        isHttps -> Lang.t("সংযোগ এনক্রিপ্ট করা আছে (HTTPS)")
        url.startsWith("http://") -> Lang.t("এই সাইটে HTTPS নেই")
        else -> Lang.t("হোম পেজ")
    }
    val statusIcon = when {
        isIncognito -> R.drawable.ic_privacy_tip
        isHttps -> R.drawable.ic_lock
        else -> R.drawable.ic_public
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Security status header
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isHttps) cs.primaryContainer.copy(alpha = 0.55f) else cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (isHttps) cs.primary else cs.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(statusIcon),
                            contentDescription = null,
                            tint = if (isHttps) cs.onPrimary else cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = host,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Shield statistics pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shield),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Lang.t("বিজ্ঞাপন ও ট্র্যাকার ব্লক হয়েছে"),
                            style = MaterialTheme.typography.labelLarge
                        )
                        val adStats by AdBlock.statsFlow.collectAsState()
                        val breakdown = if (blockedPopupsOnTab > 0 || blockedRedirectsOnTab > 0) {
                            " · " + Lang.t("পপআপ") + ": " + blockedPopupsOnTab + " · " + Lang.t("রিডাইরেক্ট") + ": " + blockedRedirectsOnTab
                        } else ""
                        Text(
                            text = Lang.t("এই পেজে: %1\$s · সেশনে: %2\$s · %3\$s নিয়ম সক্রিয়")
                                .replace("%1\$s", blockedAdsOnTab.toString())
                                .replace("%2\$s", sessionBlockedAds.toString())
                                .replace("%3\$s", adStats.totalRules.toString()) + breakdown,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Live page shields toggles
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    ShieldToggleRow(
                        iconRes = R.drawable.ic_shield,
                        label = Lang.t("বিজ্ঞাপন ব্লক"),
                        checked = adBlockEnabled,
                        tag = "shield_adblock_switch",
                        onToggle = onToggleAdBlock
                    )
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                    ShieldToggleRow(
                        iconRes = R.drawable.ic_javascript,
                        label = Lang.t("জাভাস্ক্রিপ্ট"),
                        checked = jsEnabled,
                        tag = "shield_js_switch",
                        onToggle = onToggleJs
                    )
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                    ShieldToggleRow(
                        iconRes = R.drawable.ic_image,
                        label = Lang.t("ছবি লোড"),
                        checked = imagesEnabled,
                        tag = "shield_images_switch",
                        onToggle = onToggleImages
                    )
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                    ShieldToggleRow(
                        iconRes = R.drawable.ic_desktop,
                        label = Lang.t("ডেস্কটপ সাইট"),
                        checked = desktopMode,
                        tag = "shield_desktop_switch",
                        onToggle = onToggleDesktop
                    )
                    if (isReal) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                        ShieldToggleRow(
                            iconRes = R.drawable.ic_shield,
                            label = Lang.t("এই সাইটে বিজ্ঞাপন ব্লক বন্ধ"),
                            checked = siteAllowlisted,
                            tag = "shield_site_allowlist_switch",
                            onToggle = onToggleSiteAllowlist
                        )
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                        ShieldToggleRow(
                            iconRes = R.drawable.ic_public,
                            label = Lang.t("এই সাইটে রিডাইরেক্ট চালু"),
                            checked = redirectsAllowedOnSite,
                            tag = "shield_site_redirect_switch",
                            onToggle = onToggleSiteRedirects
                        )
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                        ShieldToggleRow(
                            iconRes = R.drawable.ic_notifications,
                            label = Lang.t("নোটিফিকেশন"),
                            checked = notificationsAllowed,
                            tag = "shield_notifications_switch",
                            onToggle = onToggleNotifications
                        )
                    }
                }
            }

            if (isReal) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = { onDismiss(); onOpenAdBlockSettings() },
                        label = { Text(Lang.t("ব্লক সেটিংস")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_shield), contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("shield_open_adblock_settings")
                    )
                    AssistChip(
                        onClick = { onDismiss(); onOpenReader() },
                        label = { Text(Lang.t("রিডার মোড")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_reader), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { onDismiss(); onOpenSource() },
                        label = { Text(Lang.t("পেজের সোর্স কোড")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_code), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { onDismiss(); onSaveOffline() },
                        label = { Text(Lang.t("অফলাইনে সেভ করুন")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_save), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { onDismiss(); onClearSiteCookies() },
                        label = { Text(Lang.t("এই সাইটের কুকি মুছুন")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_cookie), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("url", url))
                            Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        label = { Text(Lang.t("লিংক কপি করুন")) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShieldToggleRow(
    @DrawableRes iconRes: Int,
    label: String,
    checked: Boolean,
    tag: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
fun PageSourceDialog(
    url: String,
    source: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(Lang.t("পেজের সোর্স কোড"))
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                Box(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = source,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = cs.onSurface
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বন্ধ")) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("html", source))
                    Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                }
            ) {
                Text(Lang.t("কপি"))
            }
        }
    )
}

@Composable
fun AboutDialog(
    onCheckUpdates: () -> Unit,
    onNetworkCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    fun openExternal(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.hyper_launcher),
                    contentDescription = "Hyper",
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Hyper",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = Lang.t("ম্যাটেরিয়াল ইউ থিম, অ্যাড-ব্লকিং, স্বয়ংক্রিয় অনুবাদ, এনক্রিপ্টেড ভল্ট এবং ব্যাকগ্রাউন্ড ইউটিউব ও মিডিয়া ডাউনলোডারসহ দ্রুত ও আধুনিক ওপেন-সোর্স ব্রাউজার।"),
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Copyright © 2026 Cryndal Software",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Lang.t("Mozilla Public License 2.0 (MPL-2.0)-এর অধীনে উন্মুক্ত। Android System WebView এবং Media3 ExoPlayer দ্বারা চালিত।"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                AboutLinkRow(
                    iconRes = R.drawable.ic_code,
                    title = Lang.t("সোর্স কোড"),
                    subtitle = "github.com/drakonaethernus-cyber/hyper- (MPL-2.0)",
                    onClick = { openExternal("https://github.com/drakonaethernus-cyber/hyper-") }
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                AboutLinkRow(
                    iconRes = R.drawable.ic_shield,
                    title = Lang.t("নেটওয়ার্ক পরীক্ষা"),
                    subtitle = "WebView & connectivity status",
                    onClick = { onDismiss(); onNetworkCheck() }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("ঠিক আছে")) }
        }
    )
}

@Composable
private fun AboutLinkRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = cs.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun QrScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        val decoded = QrHelper.decodeBitmap(bitmap)
        if (!decoded.isNullOrBlank()) {
            textInput = decoded
            statusText = "QR code detected"
        } else {
            statusText = "No QR code found in photo. Try a clearer angle or choose an image."
        }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val decoded = QrHelper.decodeUri(context, uri)
        if (!decoded.isNullOrBlank()) {
            textInput = decoded
            statusText = "QR code detected"
        } else {
            statusText = "No QR code found in selected image."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_qr_scanner),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text("Ler código QR")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Scan a QR code with your camera, decode a QR image from your gallery, or paste a link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { cameraLauncher.launch(null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_camera_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_camera),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Camera", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_gallery_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_image),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery", maxLines = 1)
                    }
                }
                if (statusText.isNotEmpty()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusText.startsWith("QR")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("URL ou texto do QR") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qr_result_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onResult(textInput.trim()) },
                enabled = textInput.trim().isNotEmpty(),
                modifier = Modifier.testTag("qr_open_button")
            ) {
                Text(Lang.t("ওপেন"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun AddToHomeChoiceDialog(
    onPinToLauncher: () -> Unit,
    onAddToHyperGrid: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar à tela inicial") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetAction("Fixar atalho na tela inicial do celular") {
                    onPinToLauncher()
                }
                SheetAction("Fixar na grade de atalhos do Hyper") {
                    onDismiss()
                    onAddToHyperGrid()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun UserAgentDialog(
    currentPreset: UserAgentPreset,
    customUa: String,
    onSelect: (UserAgentPreset, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(currentPreset) { mutableStateOf(currentPreset) }
    var customText by remember(customUa) { mutableStateOf(customUa) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agente do usuário") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                UserAgentPreset.entries.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = preset }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == preset, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (selected == UserAgentPreset.CUSTOM) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        label = { Text("Texto personalizado do agente do usuário") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_ua_input")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSelect(selected, if (selected == UserAgentPreset.CUSTOM) customText else null) },
                modifier = Modifier.testTag("ua_apply_button")
            ) {
                Text(Lang.t("ঠিক আছে"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
fun OrientationDialog(
    current: OrientationMode,
    onSelect: (OrientationMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Orientação") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OrientationMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(mode) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = current == mode, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বন্ধ")) }
        }
    )
}

@Composable
fun TextSizeDialog(
    currentZoom: Int,
    onChangeZoom: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var localZoom by remember(currentZoom) { mutableIntStateOf(currentZoom.coerceIn(50, 200)) }
    val cs = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("লেখার আকার")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$localZoom%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Slider(
                    value = localZoom.toFloat(),
                    onValueChange = {
                        val snapped = ((it / 5f).roundToInt() * 5).coerceIn(50, 200)
                        localZoom = snapped
                        onChangeZoom(snapped)
                    },
                    valueRange = 50f..200f,
                    steps = 29
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(85, 100, 125, 150).forEach { preset ->
                        AssistChip(
                            onClick = {
                                localZoom = preset
                                onChangeZoom(preset)
                            },
                            label = { Text("$preset%") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("সম্পন্ন")) }
        }
    )
}

@Composable
fun ClearDataDialog(
    onClear: (history: Boolean, cookies: Boolean, bookmarks: Boolean, savedPages: Boolean, adRules: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearBookmarks by remember { mutableStateOf(false) }
    var clearSavedPages by remember { mutableStateOf(false) }
    var clearAdRules by remember { mutableStateOf(false) }

    val anySelected = clearHistory || clearCookies || clearBookmarks || clearSavedPages || clearAdRules

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Limpar dados") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ClearCheckRow("Histórico de navegação", clearHistory) { clearHistory = it }
                ClearCheckRow("Cookies e cache dos sites", clearCookies) { clearCookies = it }
                ClearCheckRow("Favoritos", clearBookmarks) { clearBookmarks = it }
                ClearCheckRow("Páginas offline salvas", clearSavedPages) { clearSavedPages = it }
                ClearCheckRow("Regras personalizadas de filtro de anúncios", clearAdRules) { clearAdRules = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { onClear(clearHistory, clearCookies, clearBookmarks, clearSavedPages, clearAdRules) },
                enabled = anySelected,
                modifier = Modifier.testTag("clear_data_confirm")
            ) {
                Text("Limpar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

@Composable
private fun ClearCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CustomizeMenuDialog(
    items: List<MenuConfigItem>,
    onSave: (List<MenuConfigItem>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var editable by remember(items) { mutableStateOf(items) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Personalizar menu") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(editable, key = { _, item -> item.id.name }) { idx, item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.id.defaultTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val next = editable.toMutableList()
                                        val tmp = next[idx - 1]
                                        next[idx - 1] = next[idx]
                                        next[idx] = tmp
                                        editable = next
                                    }
                                },
                                enabled = idx > 0
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_keyboard_arrow_up),
                                    contentDescription = "Mover para cima",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (idx < editable.lastIndex) {
                                        val next = editable.toMutableList()
                                        val tmp = next[idx + 1]
                                        next[idx + 1] = next[idx]
                                        next[idx] = tmp
                                        editable = next
                                    }
                                },
                                enabled = idx < editable.lastIndex
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                                    contentDescription = "Mover para baixo",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Switch(
                                checked = item.visible,
                                onCheckedChange = { checked ->
                                    if (!checked && editable.count { it.visible } <= 1) return@Switch
                                    editable = editable.mapIndexed { i, cur ->
                                        if (i == idx) cur.copy(visible = checked) else cur
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(editable)
                    onDismiss()
                },
                modifier = Modifier.testTag("customize_menu_save")
            ) {
                Text(Lang.t("সেভ করুন"))
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        onReset()
                        onDismiss()
                    }
                ) {
                    Text(Lang.t("ফিরিয়ে আনো"))
                }
                TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
            }
        }
    )
}

@Composable
fun PageQrDialog(
    url: String,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val qrBitmap = remember(url) { QrHelper.encodeBitmap(url, 512) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_qr_scanner),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(Lang.t("পেজের QR কোড"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.size(216.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = Lang.t("পেজের QR কোড"),
                                modifier = Modifier.size(188.dp)
                            )
                        }
                    }
                }
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("url", url))
                        Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(Lang.t("কপি"))
                }
                Button(onClick = { onDismiss(); onShare(url) }) {
                    Text(Lang.t("শেয়ার"))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বন্ধ")) }
        }
    )
}

@Composable
fun PageStatsDialog(
    stats: PageStatsData,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val host = remember(stats.url) {
        try { Uri.parse(stats.url).host.orEmpty().ifBlank { stats.url } } catch (_: Exception) { stats.url }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = Lang.t("পেজ তথ্য ও পরিসংখ্যান"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stats.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (stats.isHttps) "HTTPS · $host" else "HTTP · $host",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (stats.isHttps) cs.primary else cs.error
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBox(
                        label = Lang.t("শব্দ"),
                        value = stats.words.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = Lang.t("পড়ার সময়"),
                        value = "${stats.readMinutes} min",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBox(
                        label = Lang.t("Links"),
                        value = stats.links.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = Lang.t("Images"),
                        value = stats.images.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatBox(
                        label = Lang.t("স্ক্রিপ্ট"),
                        value = stats.scripts.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("ঠিক আছে")) }
        }
    )
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.primaryContainer.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cs.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PageScreenshotDialog(
    title: String,
    bitmap: Bitmap,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_image),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Lang.t("ওয়েবপেজ স্ক্রিনশট"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = Lang.t("ওয়েবপেজ স্ক্রিনশট"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("screenshot_share_button")
                ) {
                    Text(Lang.t("শেয়ার"))
                }
                Button(
                    onClick = {
                        onSaveToGallery()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("screenshot_save_button")
                ) {
                    Text(Lang.t("গ্যালারিতে সেভ"))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Lang.t("বন্ধ"))
            }
        }
    )
}

@Composable
fun JsWebDialog(
    prompt: JsDialogPrompt,
    onConfirm: (String?) -> Unit,
    onCancel: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var inputValue by remember(prompt) { mutableStateOf(prompt.defaultValue) }
    val hostLabel = remember(prompt.url) {
        try {
            Uri.parse(prompt.url).host?.takeIf { it.isNotBlank() } ?: prompt.url
        } catch (_: Exception) {
            prompt.url
        }
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Column {
                Text(
                    text = when (prompt.kind) {
                        JsDialogKind.BEFORE_UNLOAD -> Lang.t("পেজ ছাড়তে চান?")
                        JsDialogKind.PROMPT -> Lang.t("তথ্য দিন")
                        JsDialogKind.CONFIRM -> Lang.t("নিশ্চিত করুন")
                        JsDialogKind.ALERT -> Lang.t("বার্তা")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (hostLabel.isNotBlank()) {
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (prompt.message.isNotBlank()) {
                    Text(
                        text = prompt.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                if (prompt.kind == JsDialogKind.PROMPT) {
                    OutlinedTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("js_prompt_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(if (prompt.kind == JsDialogKind.PROMPT) inputValue else null) },
                modifier = Modifier.testTag("js_dialog_confirm")
            ) {
                Text(
                    text = if (prompt.kind == JsDialogKind.BEFORE_UNLOAD) Lang.t("ছেড়ে যান")
                    else Lang.t("ঠিক আছে")
                )
            }
        },
        dismissButton = if (prompt.kind != JsDialogKind.ALERT) {
            {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("js_dialog_cancel")
                ) {
                    Text(Lang.t("বাতিল"))
                }
            }
        } else null
    )
}

@Composable
fun SitePermissionDialog(
    prompt: SitePermissionPrompt,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val originHost = remember(prompt.origin) {
        try {
            Uri.parse(prompt.origin).host?.takeIf { it.isNotBlank() } ?: prompt.origin
        } catch (_: Exception) {
            prompt.origin
        }
    }
    val resourceLabels = remember(prompt.resources) {
        prompt.resources.map { res ->
            when (res) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Lang.t("মাইক্রোফোন")
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Lang.t("ক্যামেরা")
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> Lang.t("সুরক্ষিত মিডিয়া প্লেব্যাক")
                PermissionRequest.RESOURCE_MIDI_SYSEX -> "MIDI"
                else -> res
            }
        }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDeny,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = Lang.t("সাইটের অনুমতি"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = originHost.ifBlank { Lang.t("এই সাইট") },
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Lang.t("অনুরোধ করা হয়েছে")}: ${resourceLabels.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                modifier = Modifier.testTag("site_perm_allow")
            ) {
                Text(Lang.t("অনুমতি দিন"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeny,
                modifier = Modifier.testTag("site_perm_deny")
            ) {
                Text(Lang.t("বাতিল"))
            }
        }
    )
}

@Composable
fun WebNotificationPermissionDialog(
    prompt: WebNotificationPermissionPrompt,
    onAllow: () -> Unit,
    onBlock: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onBlock,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = cs.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_notifications),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = Lang.t("ওয়েবসাইট নোটিফিকেশন"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = prompt.host.ifBlank { prompt.origin },
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Lang.t("এই সাইটটি আপনাকে নোটিফিকেশন পাঠাতে চায়"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                modifier = Modifier.testTag("web_notif_allow")
            ) {
                Text(Lang.t("অনুমতি দিন"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onBlock,
                modifier = Modifier.testTag("web_notif_block")
            ) {
                Text(Lang.t("ব্লক করুন"))
            }
        }
    )
}

@Composable
fun DefaultBrowserPromptDialog(
    onSetDefault: () -> Unit,
    onLater: () -> Unit,
    onNeverAskAgain: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Surface(
                shape = CircleShape,
                color = cs.primaryContainer,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_public),
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = Lang.t("ডিফল্ট ব্রাউজার সেট করুন"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = Lang.t("লিংক, সার্চ আর ওয়েবপেজ সরাসরি Cryndal ব্রাউজারে খুলতে এটিকে ডিফল্ট ব্রাউজার হিসেবে সেট করুন।"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                TextButton(
                    onClick = onNeverAskAgain,
                    modifier = Modifier.testTag("default_browser_never_button")
                ) {
                    Text(
                        text = Lang.t("আর দেখাবেন না"),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSetDefault,
                modifier = Modifier.testTag("default_browser_confirm_button")
            ) {
                Text(Lang.t("সেট করুন"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier.testTag("default_browser_later_button")
            ) {
                Text(Lang.t("পরে"))
            }
        }
    )
}






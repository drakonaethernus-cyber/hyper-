/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.settings

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cryndal.browser.BuildConfig
import com.cryndal.browser.MainActivity
import com.cryndal.browser.R
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.ApkProvider
import com.cryndal.browser.core.AppLanguage
import com.cryndal.browser.core.BrowserRole
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.Langs
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.RefreshRate
import com.cryndal.browser.core.Trace
import com.cryndal.browser.core.WebEngine
import com.cryndal.browser.extensions.ExtensionsEngine
import com.cryndal.browser.media.DownloadApps
import com.cryndal.browser.media.DownloadFolder
import com.cryndal.browser.media.Downloader
import com.cryndal.browser.media.Updater
import com.cryndal.browser.security.Backup
import com.cryndal.browser.security.BackupOptions
import com.cryndal.browser.security.Creds
import com.cryndal.browser.ui.browser.HideBarsMode
import com.cryndal.browser.ui.browser.StartupMode
import com.cryndal.browser.ui.browser.UpdateAvailableDialog
import com.cryndal.browser.ui.browser.UpdatePromptData
import com.cryndal.browser.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenPasswords: () -> Unit,
    onSettingsChanged: () -> Unit,
    onPrepareBackup: () -> Unit = {},
    onBackupRestored: () -> Unit = {},
    onOpenExtensions: () -> Unit = {},
    onOpenAdBlock: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val cs = MaterialTheme.colorScheme
    val prefs = remember { PrefsStore.prefs(context) }
    val isEn by Lang.isEnFlow.collectAsState()
    val langCode by Lang.langFlow.collectAsState()

    var themeMode by remember { mutableStateOf(prefs.getString("theme", ThemeMode.DEFAULT) ?: ThemeMode.DEFAULT) }
    var materialYou by remember { mutableStateOf(prefs.getBoolean("materialyou", false)) }
    var darkPages by remember { mutableStateOf(prefs.getBoolean("darkpages", true)) }
    val scope = rememberCoroutineScope()
    var hideBarsMode by remember {
        mutableStateOf(
            prefs.getString("hide_bars_mode", HideBarsMode.NONE.id) ?: HideBarsMode.NONE.id
        )
    }
    var showBottomAiButton by remember { mutableStateOf(prefs.getBoolean("bottom_bar_ai", true)) }
    var maxRefresh by remember { mutableStateOf(prefs.getBoolean("maxrefresh", true)) }
    var searchEngine by remember { mutableStateOf(prefs.getString("search", "google") ?: "google") }
    var dlMgr by remember { mutableStateOf(prefs.getString("dlmgr", "builtin") ?: "builtin") }
    var confirmDownload by remember { mutableStateOf(prefs.getBoolean("confirm_download", true)) }
    var downloadFolder by remember { mutableStateOf(DownloadFolder.normalize(prefs.getString("download_folder", null))) }
    var downloadFavorites by remember { mutableStateOf(DownloadFolder.favorites(context)) }
    var showDownloadFolderDialog by remember { mutableStateOf(false) }
    val downloadFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            downloadFolder = DownloadFolder.remember(context, uri)
            downloadFavorites = DownloadFolder.favorites(context)
            showDownloadFolderDialog = false
            onSettingsChanged()
        }
    }
    var savePasswords by remember { mutableStateOf(prefs.getBoolean("savecreds", true)) }
    var jsEnabled by remember { mutableStateOf(prefs.getBoolean("js", true)) }
    var adBlock by remember { mutableStateOf(prefs.getBoolean("adblock", true)) }
    var loadImages by remember { mutableStateOf(prefs.getBoolean("images", true)) }
    var autoTranslate by remember { mutableStateOf(prefs.getBoolean("autotranslate", false)) }
    var transLang by remember {
        mutableStateOf(
            prefs.getString("translang", Lang.defaultTranslateCode()) ?: Lang.defaultTranslateCode()
        )
    }
    var textZoom by remember { mutableIntStateOf(prefs.getInt("zoom", 100)) }
    var openNewTab by remember { mutableStateOf(prefs.getBoolean("newtab", true)) }
    var startupMode by remember { mutableStateOf(StartupMode.resolve(prefs)) }
    var startupCustomUrl by remember {
        mutableStateOf(prefs.getString(StartupMode.PREF_CUSTOM_URL, "").orEmpty())
    }
    var startupPreferWeb by remember {
        mutableStateOf(prefs.getBoolean(StartupMode.PREF_PREFER_WEB, true))
    }
    var pullToRefresh by remember { mutableStateOf(prefs.getBoolean("pull_refresh", true)) }
    var videoPlayerEnabled by remember { mutableStateOf(prefs.getBoolean("video_player", true)) }
    var webNotifications by remember { mutableStateOf(prefs.getBoolean("web_notifications", true)) }
    var browserEngine by remember { mutableStateOf(WebEngine.currentMode(prefs)) }
    var webViewProvider by remember { mutableStateOf("Android WebView") }
    var chromeInstalled by remember { mutableStateOf(false) }
    var autoUpdateCheck by remember { mutableStateOf(prefs.getBoolean("auto_update_check", true)) }
    var isDefaultBrowser by remember { mutableStateOf(false) }
    var credCount by remember { mutableIntStateOf(0) }
    var maxHz by remember { mutableFloatStateOf(0f) }
    val enabledAddonIds by ExtensionsEngine.enabledAddons.collectAsState()
    val installedScripts by ExtensionsEngine.userScripts.collectAsState()
    val activeExtCount = enabledAddonIds.size + installedScripts.count { it.enabled }

    LaunchedEffect(Unit) {
        ExtensionsEngine.init(context)
        val (def, cnt, hz) = withContext(Dispatchers.IO) {
            Triple(
                BrowserRole.isDefault(context),
                Creds.count(context),
                RefreshRate.max(activity)
            )
        }
        val (provider, hasChrome) = withContext(Dispatchers.IO) {
            WebEngine.currentProviderLabel(context) to WebEngine.isChromeInstalled(context)
        }
        isDefaultBrowser = def
        credCount = cnt
        maxHz = hz
        webViewProvider = provider
        chromeInstalled = hasChrome
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showHideBarsDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showZoomDialog by remember { mutableStateOf(false) }
    var showLangDialog by remember { mutableStateOf(false) }
    var showTransLangDialog by remember { mutableStateOf(false) }
    var showPreloadDialog by remember { mutableStateOf(false) }
    var preloadMode by remember { mutableStateOf(prefs.getString("preload_mode", "wifi") ?: "wifi") }
    var showDlMgrDialog by remember { mutableStateOf(false) }
    var showEngineDialog by remember { mutableStateOf(false) }
    var showStartupDialog by remember { mutableStateOf(false) }
    var confirmClearKey by remember { mutableStateOf<String?>(null) }
    var diagDialogText by remember { mutableStateOf<String?>(null) }
    var showCrashLog by remember { mutableStateOf(false) }
    var pendingUpdatePrompt by remember { mutableStateOf<UpdatePromptData?>(null) }

    var showCreateBackupDialog by remember { mutableStateOf(false) }
    var backupOptions by remember { mutableStateOf(BackupOptions()) }
    var pendingSavePass by remember { mutableStateOf("") }
    var pendingSaveOptions by remember { mutableStateOf(BackupOptions()) }
    var pendingPassphraseFor by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var backupPass by remember { mutableStateOf("") }
    var showBugReportDialog by remember { mutableStateOf(false) }
    var bugReportNote by remember { mutableStateOf("") }
    var bugAttachLog by remember { mutableStateOf(true) }

    fun openExternal(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        scope.launch {
            isDefaultBrowser = withContext(Dispatchers.IO) { BrowserRole.isDefault(context) }
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val passToUse = pendingSavePass
        val optsToUse = pendingSaveOptions
        pendingSavePass = ""
        if (uri != null && passToUse.length >= 6) {
            Thread {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        Backup.save(context, out, passToUse, optsToUse)
                    }
                    activity?.runOnUiThread {
                        Toast.makeText(context, Lang.t("ব্যাকআপ সেভ হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    activity?.runOnUiThread {
                        Toast.makeText(context, Lang.t("ব্যাকআপ করা যায়নি"), Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            backupPass = ""
            pendingPassphraseFor = "restore"
        }
    }

    val webNotifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            webNotifications = true
            prefs.edit().putBoolean("web_notifications", true).apply()
            onSettingsChanged()
        } else {
            webNotifications = false
            prefs.edit().putBoolean("web_notifications", false).apply()
            Toast.makeText(
                context,
                Lang.t("নোটিফিকেশনের অনুমতি দেওয়া হয়নি"),
                Toast.LENGTH_SHORT
            ).show()
            onSettingsChanged()
        }
    }

    Scaffold(
        containerColor = cs.surface,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface),
                    title = {
                        Text(
                            text = Lang.t("সেটিংস"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    }
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "top_spacer") { Spacer(Modifier.height(4.dp)) }

                item(key = "sec_appearance") {
                    SettingsSection(Lang.t("চেহারা")) {
                        SettingsRow(
                            iconRes = R.drawable.ic_dark_mode,
                            title = Lang.t("থিম"),
                            subtitle = themeLabel(themeMode),
                            tag = "settings_theme_row",
                            trailingChevron = true,
                            onClick = { showThemeDialog = true }
                        )
                        if (Build.VERSION.SDK_INT >= 31) {
                            SectionDivider()
                            SettingsSwitchRow(
                                iconRes = R.drawable.ic_palette,
                                title = Lang.t("ওয়ালপেপারের রঙ"),
                                subtitle = Lang.t("ম্যাটেরিয়াল ইউ — ফোনের ওয়ালপেপার থেকে রঙ নেয়"),
                                checked = materialYou,
                                tag = "settings_material_you_switch",
                                onCheckedChange = {
                                    materialYou = it
                                    prefs.edit().putBoolean("materialyou", it).apply()
                                    onSettingsChanged()
                                }
                            )
                        }
                        SectionDivider()
                        val currentAppLang = remember(langCode) { Lang.currentLanguage() }
                        SettingsRow(
                            iconRes = R.drawable.ic_language,
                            title = Lang.t("অ্যাপের ভাষা"),
                            subtitle = if (currentAppLang.nativeName == currentAppLang.englishName) {
                                currentAppLang.nativeName
                            } else {
                                "${currentAppLang.nativeName} · ${currentAppLang.englishName}"
                            },
                            tag = "settings_language_row",
                            trailingChevron = true,
                            onClick = { showLangDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_dark_mode,
                            title = Lang.t("ওয়েবপেজও কালো"),
                            subtitle = Lang.t("ওয়েবপেজও কালো হয়ে যায়"),
                            checked = darkPages,
                            tag = "settings_dark_pages_switch",
                            onCheckedChange = {
                                darkPages = it
                                prefs.edit().putBoolean("darkpages", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_aspect_ratio,
                            title = Lang.t("স্ক্রল করলে বার লুকান"),
                            subtitle = hideBarsLabel(hideBarsMode),
                            tag = "settings_hide_bars_row",
                            trailingChevron = true,
                            onClick = { showHideBarsDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_ai_assistant,
                            title = Lang.t("বটম বারে AI বাটন"),
                            subtitle = Lang.t("হোম বাটনের বাম পাশে AI শর্টকাট দেখান"),
                            checked = showBottomAiButton,
                            tag = "settings_bottom_ai_switch",
                            onCheckedChange = {
                                showBottomAiButton = it
                                prefs.edit().putBoolean("bottom_bar_ai", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_speed,
                            title = Lang.t("সর্বোচ্চ রিফ্রেশ রেট"),
                            subtitle = if (maxHz > 0f) {
                                "${maxHz.toInt()} Hz · ${Lang.t("১২০Hz স্ক্রিনে ১২০Hz-এ চলে")}"
                            } else {
                                Lang.t("১২০Hz স্ক্রিনে ১২০Hz-এ চলে")
                            },
                            checked = maxRefresh,
                            tag = "settings_refresh_rate_switch",
                            onCheckedChange = {
                                maxRefresh = it
                                prefs.edit().putBoolean("maxrefresh", it).apply()
                                RefreshRate.apply(activity)
                                onSettingsChanged()
                            }
                        )
                    }
                }

                item(key = "sec_general") {
                    SettingsSection(Lang.t("সাধারণ")) {
                        SettingsRow(
                            iconRes = R.drawable.ic_search,
                            title = Lang.t("সার্চ ইঞ্জিন"),
                            subtitle = searchLabel(searchEngine),
                            tag = "settings_search_engine_row",
                            trailingChevron = true,
                            onClick = { showSearchDialog = true }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_download,
                            title = Lang.t("ডাউনলোড ম্যানেজার"),
                            subtitle = when (dlMgr) {
                                "ask" -> Lang.t("প্রতিবার জিজ্ঞাসা")
                                "builtin" -> Lang.t("ক্রিন্ডাল ডাউনলোডার")
                                else -> DownloadApps.label(context, dlMgr)
                            },
                            tag = "settings_download_manager_row",
                            trailingChevron = true,
                            onClick = { showDlMgrDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_download,
                            title = "Confirmar antes de baixar",
                            subtitle = "Mostra nome, origem, tamanho e pasta antes do download",
                            checked = confirmDownload,
                            tag = "settings_confirm_download_switch",
                            onCheckedChange = {
                                confirmDownload = it
                                prefs.edit().putBoolean("confirm_download", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_download,
                            title = "Pasta padrão de downloads",
                            subtitle = DownloadFolder.label(context, downloadFolder),
                            tag = "settings_download_folder_row",
                            trailingChevron = true,
                            onClick = { showDownloadFolderDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_key,
                            title = Lang.t("পাসওয়ার্ড সেভ"),
                            subtitle = Lang.t("লগইন করলে সেভ করার কথা জিজ্ঞাসা করে"),
                            checked = savePasswords,
                            tag = "settings_save_passwords_switch",
                            onCheckedChange = {
                                savePasswords = it
                                prefs.edit().putBoolean("savecreds", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_lock,
                            title = Lang.t("সংরক্ষিত পাসওয়ার্ড"),
                            subtitle = "$credCount · ${Lang.t("এই ফোনে সংরক্ষিত। কোনো সার্ভারে যায় না।")}",
                            tag = "settings_passwords_vault_row",
                            trailingChevron = true,
                            onClick = onOpenPasswords
                        )
                    }
                }

                item(key = "sec_browsing") {
                    SettingsSection(Lang.t("ব্রাউজিং")) {
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_javascript,
                            title = Lang.t("জাভাস্ক্রিপ্ট"),
                            subtitle = Lang.onOff(jsEnabled),
                            checked = jsEnabled,
                            tag = "settings_js_switch",
                            onCheckedChange = {
                                jsEnabled = it
                                prefs.edit().putBoolean("js", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        val adBlockStats by AdBlock.statsFlow.collectAsState()
                        SettingsRow(
                            iconRes = R.drawable.ic_shield,
                            title = Lang.t("বিজ্ঞাপন ও ট্র্যাকার ব্লক"),
                            subtitle = (if (adBlock) Lang.t("চালু") else Lang.t("বন্ধ আছে")) +
                                " · ${adBlockStats.totalRules} ${Lang.t("নিয়ম সক্রিয়")}",
                            tag = "settings_adblock_row",
                            trailingChevron = true,
                            onClick = onOpenAdBlock
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_image,
                            title = Lang.t("ছবি লোড"),
                            subtitle = Lang.onOff(loadImages),
                            checked = loadImages,
                            tag = "settings_images_switch",
                            onCheckedChange = {
                                loadImages = it
                                prefs.edit().putBoolean("images", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_translate,
                            title = Lang.t("অটো অনুবাদ"),
                            subtitle = Lang.t("ইংরেজি ছাড়া অন্য ভাষার পেজ নিজে থেকেই অনুবাদ হয়"),
                            checked = autoTranslate,
                            tag = "settings_auto_translate_switch",
                            onCheckedChange = {
                                autoTranslate = it
                                prefs.edit().putBoolean("autotranslate", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_translate,
                            title = Lang.t("অনুবাদের ভাষা"),
                            subtitle = Langs.nameForApp(transLang),
                            tag = "settings_translate_lang_row",
                            trailingChevron = true,
                            onClick = { showTransLangDialog = true }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_tab,
                            title = "Pré-carregar próxima página",
                            subtitle = when (preloadMode) {
                                "off" -> "Desligado"
                                "always" -> "Sempre"
                                else -> "Somente Wi-Fi"
                            },
                            tag = "settings_preload_row",
                            trailingChevron = true,
                            onClick = { showPreloadDialog = true }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_format_size,
                            title = Lang.t("লেখার আকার"),
                            subtitle = zoomLabel(textZoom),
                            tag = "settings_text_size_row",
                            trailingChevron = true,
                            onClick = { showZoomDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_tab,
                            title = Lang.t("লিংক নতুন ট্যাবে"),
                            subtitle = Lang.t("নতুন ট্যাব খুলবে"),
                            checked = openNewTab,
                            tag = "settings_new_tab_switch",
                            onCheckedChange = {
                                openNewTab = it
                                prefs.edit().putBoolean("newtab", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        val startupSubtitle = when (startupMode) {
                            StartupMode.HOME -> Lang.t("হোম পেজ খুলুন")
                            StartupMode.CUSTOM -> startupCustomUrl.ifBlank { Lang.t("নির্দিষ্ট ওয়েবসাইট খুলুন") }
                            else -> Lang.t("আগের ওয়েবসাইট ও ট্যাব চালু করুন")
                        }
                        SettingsRow(
                            iconRes = R.drawable.ic_home,
                            title = Lang.t("স্টার্টআপ পেজ"),
                            subtitle = startupSubtitle,
                            tag = "settings_startup_page_row",
                            trailingChevron = true,
                            onClick = { showStartupDialog = true }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_refresh,
                            title = Lang.t("টেনে রিফ্রেশ"),
                            subtitle = Lang.t("পেজের উপরে নিচে টানলে পেজ রিলোড হয়"),
                            checked = pullToRefresh,
                            tag = "settings_pull_refresh_switch",
                            onCheckedChange = {
                                pullToRefresh = it
                                prefs.edit().putBoolean("pull_refresh", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_play_circle,
                            title = Lang.t("বিল্ট-ইন ভিডিও প্লেয়ার"),
                            subtitle = Lang.t("ওয়েবসাইটের ভিডিও ও ফুলস্ক্রিন ভিডিও অ্যাপের নিজস্ব প্লেয়ারে চালায়"),
                            checked = videoPlayerEnabled,
                            tag = "settings_video_player_switch",
                            onCheckedChange = {
                                videoPlayerEnabled = it
                                prefs.edit().putBoolean("video_player", it).apply()
                                onSettingsChanged()
                            }
                        )
                        SectionDivider()
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_notifications,
                            title = Lang.t("ওয়েবসাইট নোটিফিকেশন"),
                            subtitle = Lang.t("ওয়েবসাইটগুলোকে নোটিফিকেশন পাঠানোর অনুমতি জিজ্ঞাসা করতে দিন"),
                            checked = webNotifications,
                            tag = "settings_web_notifications_switch",
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    webNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    webNotifications = enabled
                                    prefs.edit().putBoolean("web_notifications", enabled).apply()
                                    onSettingsChanged()
                                }
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_restore,
                            title = Lang.t("ব্যাকআপ ফিরিয়ে আনুন"),
                            subtitle = Lang.t("নতুন ফোনে সব ডেটা, সেটিংস ও সাইট লগইনসহ ফিরিয়ে আনুন"),
                            tag = "settings_restore_all_row",
                            onClick = { openBackupLauncher.launch(arrayOf("*/*")) }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_bug_report,
                            title = Lang.t("ডিবাগ লগ"),
                            subtitle = Lang.t("সমস্যা হলে পাঠাও"),
                            tag = "settings_debug_log_row",
                            onClick = {
                                val f = Trace.file(context)
                                if (f == null || !f.exists() || f.length() == 0L) {
                                    Toast.makeText(context, Lang.t("লগ এখনো খালি"), Toast.LENGTH_SHORT).show()
                                } else {
                                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                    val name = "hyper-debug-$stamp.txt"
                                    try {
                                        Downloader.publishFile(context, f, name, "text/plain")
                                        Toast.makeText(
                                            context,
                                            Lang.t("লগ সেভ হয়েছে, Downloads ফোল্ডারে দেখো: ") + name,
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } catch (_: Exception) {
                                        Toast.makeText(context, Lang.t("লগ সেভ করা যায়নি"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_bug_report,
                            title = Lang.t("বাগ রিপোর্ট করুন"),
                            subtitle = "github.com/drakonaethernus-cyber/hyper-/issues",
                            tag = "settings_bug_report_row",
                            trailingChevron = true,
                            onClick = {
                                bugReportNote = ""
                                bugAttachLog = true
                                showBugReportDialog = true
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_history,
                            title = Lang.t("ইতিহাস মুছুন"),
                            tag = "settings_clear_history_row",
                            onClick = { confirmClearKey = "history" }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_star_border,
                            title = Lang.t("বুকমার্ক মুছুন"),
                            tag = "settings_clear_bookmarks_row",
                            onClick = { confirmClearKey = "bookmarks" }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_cookie,
                            title = Lang.t("কুকি ও ক্যাশে মুছুন"),
                            tag = "settings_clear_cookies_row",
                            onClick = { confirmClearKey = "cookies" }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_delete,
                            title = Lang.t("সব ডেটা মুছুন"),
                            isDestructive = true,
                            tag = "settings_clear_all_row",
                            onClick = { confirmClearKey = "all" }
                        )
                    }
                }

                item(key = "sec_about") {
                    SettingsSection(Lang.t("অ্যাপ সম্পর্কে")) {
                        val aboutShape = RoundedCornerShape(18.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .background(cs.primaryContainer.copy(alpha = 0.28f), aboutShape)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.hyper_launcher),
                                    contentDescription = stringResource(R.string.app_full_name),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Hyper",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Copyright © 2026 Cryndal Software · MPL-2.0",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_code,
                            title = Lang.t("সোর্স কোড"),
                            subtitle = "github.com/drakonaethernus-cyber/hyper- (MPL-2.0)",
                            tag = "settings_source_code_row",
                            trailingChevron = true,
                            onClick = { openExternal("https://github.com/drakonaethernus-cyber/hyper-") }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_shield,
                            title = Lang.t("নেটওয়ার্ক পরীক্ষা"),
                            subtitle = "Verificação de WebView e conexão",
                            tag = "settings_network_check_row",
                            onClick = {
                                val wvVer = try {
                                    context.packageManager.getPackageInfo("com.google.android.webview", 0).versionName ?: "?"
                                } catch (_: Exception) {
                                    "?"
                                }
                                val head = "Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT}\nWebView $wvVer\n\n"
                                diagDialogText = head + Lang.t("দেখা হচ্ছে…")
                                Thread {
                                    val urls = arrayOf(
                                        "https://www.google.com/",
                                        "https://www.github.com/",
                                        "https://github.com/"
                                    )
                                    val sb = StringBuilder(head)
                                    for (u in urls) {
                                        var cn: HttpURLConnection? = null
                                        val line = try {
                                            cn = (URL(u).openConnection() as HttpURLConnection).apply {
                                                connectTimeout = 8000
                                                readTimeout = 8000
                                                setRequestProperty("User-Agent", "HyperBrowser")
                                            }
                                            "$u → ${cn.responseCode}"
                                        } catch (e: Exception) {
                                            "$u → ${e.javaClass.simpleName}"
                                        } finally {
                                            cn?.disconnect()
                                        }
                                        sb.append(line).append("\n")
                                        val txt = sb.toString()
                                        activity?.runOnUiThread { diagDialogText = txt }
                                    }
                                }.start()
                            }
                        )
                        SectionDivider()
                        SettingsRow(
                            iconRes = R.drawable.ic_bug_report,
                            title = "Diagnóstico",
                            subtitle = "Registro da última falha",
                            tag = "settings_crash_log_row",
                            trailingChevron = true,
                            onClick = { showCrashLog = true }
                        )
                    }
                }

                item(key = "bottom_spacer") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }


    if (showThemeDialog) {
        val options = listOf(
            ThemeMode.DEFAULT to "Padrão",
            ThemeMode.SYSTEM to Lang.t("সিস্টেম সেটিং"),
            ThemeMode.LIGHT to Lang.t("হালকা"),
            ThemeMode.DARK to Lang.t("রাতের"),
            ThemeMode.FORCE to Lang.t("জোর করে কালো")
        )
        SingleChoiceDialog(
            title = Lang.t("থিম"),
            options = options,
            selected = themeMode,
            onSelect = {
                themeMode = it
                prefs.edit().putString("theme", it).apply()
                showThemeDialog = false
                onSettingsChanged()
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showHideBarsDialog) {
        val options = listOf(
            HideBarsMode.BOTH.id to Lang.t("টপ ও বটম উভয় বার"),
            HideBarsMode.TOP_ONLY.id to Lang.t("শুধু টপ বার"),
            HideBarsMode.BOTTOM_ONLY.id to Lang.t("শুধু বটম বার"),
            HideBarsMode.NONE.id to Lang.t("সবসময় দেখাও")
        )
        SingleChoiceDialog(
            title = Lang.t("স্ক্রল করলে বার লুকান"),
            options = options,
            selected = hideBarsMode,
            onSelect = {
                hideBarsMode = it
                prefs.edit().putString("hide_bars_mode", it).apply()
                showHideBarsDialog = false
                onSettingsChanged()
            },
            onDismiss = { showHideBarsDialog = false }
        )
    }

    if (showSearchDialog) {
        val options = listOf(
            "google" to "Google",
            "google_ai" to Lang.t("গুগল এআই মোড"),
            "duckduckgo" to "DuckDuckGo",
            "bing" to "Bing",
            "startpage" to "Startpage"
        )
        SingleChoiceDialog(
            title = Lang.t("সার্চ ইঞ্জিন"),
            options = options,
            selected = searchEngine,
            onSelect = {
                searchEngine = it
                prefs.edit().putString("search", it).apply()
                showSearchDialog = false
                onSettingsChanged()
            },
            onDismiss = { showSearchDialog = false }
        )
    }

    if (showEngineDialog) {
        AlertDialog(
            onDismissRequest = { showEngineDialog = false },
            title = { Text(Lang.t("ব্রাউজার ইঞ্জিন / WebView")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                browserEngine = WebEngine.ENGINE_WEBVIEW
                                prefs.edit().putString(WebEngine.PREF_KEY, WebEngine.ENGINE_WEBVIEW).apply()
                                onSettingsChanged()
                                showEngineDialog = false
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("engine_option_webview"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = browserEngine == WebEngine.ENGINE_WEBVIEW, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hyper WebView",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Lang.t("বিল্ট-ইন (অ্যাডব্লক, এক্সটেনশন ও ইউজারস্ক্রিপ্ট সাপোর্ট করে)"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                browserEngine = WebEngine.ENGINE_CUSTOM_TAB
                                prefs.edit().putString(WebEngine.PREF_KEY, WebEngine.ENGINE_CUSTOM_TAB).apply()
                                onSettingsChanged()
                                showEngineDialog = false
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("engine_option_custom_tab"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = browserEngine == WebEngine.ENGINE_CUSTOM_TAB, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chrome Custom Tab",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (chromeInstalled) {
                                    Lang.t("Chrome দিয়ে পেজ খুলবে (অ্যাডব্লক ও এক্সটেনশন কাজ করবে না)")
                                } else {
                                    Lang.t("ডিভাইসে Chrome পাওয়া যায়নি — না থাকলে WebView ব্যবহার হবে")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "${Lang.t("সিস্টেম WebView")}: $webViewProvider",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = Lang.t("সিস্টেম WebView পরিবর্তন করতে Android Developer Options থেকে বাছতে হয়"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = {
                            val opened = WebEngine.openSystemWebViewSettings(context)
                            if (!opened) {
                                Toast.makeText(
                                    context,
                                    Lang.t("আগে ফোনের Developer Options চালু করুন"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_system_webview_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Lang.t("সিস্টেম WebView পরিবর্তন করুন"),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEngineDialog = false }) {
                    Text(Lang.t("বন্ধ করুন"))
                }
            }
        )
    }

    if (showStartupDialog) {
        var draftMode by remember(showStartupDialog) { mutableStateOf(startupMode) }
        var draftUrl by remember(showStartupDialog) { mutableStateOf(startupCustomUrl) }
        var draftPreferWeb by remember(showStartupDialog) { mutableStateOf(startupPreferWeb) }
        var urlError by remember(showStartupDialog) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showStartupDialog = false },
            title = { Text(Lang.t("স্টার্টআপ পেজ")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                draftMode = StartupMode.CONTINUE
                                urlError = false
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("startup_option_continue"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = draftMode == StartupMode.CONTINUE, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Lang.t("আগের ওয়েবসাইট ও ট্যাব চালু করুন"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Lang.t("শেষবার খোলা ট্যাব ও ওয়েবসাইট সরাসরি ফিরে আসবে"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (draftMode == StartupMode.CONTINUE) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { draftPreferWeb = !draftPreferWeb }
                                .testTag("startup_prefer_web_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Lang.t("আগে দেখা ওয়েবসাইট সবার আগে খুলুন"),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = Lang.t("শেষ ট্যাব হোম হলে খোলা ওয়েবসাইটে যাবে"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = draftPreferWeb,
                                    onCheckedChange = { draftPreferWeb = it },
                                    modifier = Modifier.testTag("startup_prefer_web_switch")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                draftMode = StartupMode.HOME
                                urlError = false
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("startup_option_home"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = draftMode == StartupMode.HOME, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Lang.t("হোম পেজ খুলুন"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Lang.t("প্রতিবার চালু হলে নতুন হোম ট্যাব খুলবে"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { draftMode = StartupMode.CUSTOM }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("startup_option_custom"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = draftMode == StartupMode.CUSTOM, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Lang.t("নির্দিষ্ট ওয়েবসাইট খুলুন"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Lang.t("প্রতিবার আপনার পছন্দের সাইটটি সরাসরি খুলবে"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (draftMode == StartupMode.CUSTOM) {
                        OutlinedTextField(
                            value = draftUrl,
                            onValueChange = {
                                draftUrl = it
                                urlError = false
                            },
                            singleLine = true,
                            label = { Text(Lang.t("ওয়েবসাইটের ঠিকানা")) },
                            placeholder = { Text("https://example.com") },
                            isError = urlError,
                            supportingText = if (urlError) {
                                { Text(Lang.t("সঠিক ওয়েবসাইটের ঠিকানা লিখুন")) }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("startup_custom_url_input")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draftMode == StartupMode.CUSTOM) {
                            val normalized = StartupMode.normalizeCustomUrl(draftUrl)
                            if (normalized == null) {
                                urlError = true
                                return@TextButton
                            }
                            startupMode = StartupMode.CUSTOM
                            startupCustomUrl = normalized
                            startupPreferWeb = draftPreferWeb
                            prefs.edit()
                                .putString(StartupMode.PREF_MODE, StartupMode.CUSTOM)
                                .putString(StartupMode.PREF_CUSTOM_URL, normalized)
                                .putBoolean(StartupMode.PREF_PREFER_WEB, draftPreferWeb)
                                .putBoolean("restore", false)
                                .apply()
                        } else {
                            startupMode = draftMode
                            startupPreferWeb = draftPreferWeb
                            prefs.edit()
                                .putString(StartupMode.PREF_MODE, draftMode)
                                .putBoolean(StartupMode.PREF_PREFER_WEB, draftPreferWeb)
                                .putBoolean("restore", draftMode == StartupMode.CONTINUE)
                                .apply()
                        }
                        onSettingsChanged()
                        showStartupDialog = false
                    },
                    modifier = Modifier.testTag("startup_save_button")
                ) {
                    Text(Lang.t("সংরক্ষণ করুন"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartupDialog = false }) {
                    Text(Lang.t("বাতিল"))
                }
            }
        )
    }

    if (showZoomDialog) {
        val options = listOf(
            85 to Lang.t("ছোট (৮৫%)"),
            100 to Lang.t("স্বাভাবিক (১০০%)"),
            115 to Lang.t("বড় (১১৫%)"),
            130 to Lang.t("আরও বড় (১৩০%)")
        )
        AlertDialog(
            onDismissRequest = { showZoomDialog = false },
            title = { Text(Lang.t("লেখার আকার")) },
            text = {
                Column {
                    options.forEach { (valInt, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    textZoom = valInt
                                    prefs.edit().putInt("zoom", valInt).apply()
                                    showZoomDialog = false
                                    onSettingsChanged()
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = textZoom == valInt, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showZoomDialog = false }) { Text(Lang.t("বন্ধ")) }
            }
        )
    }

    if (showLangDialog) {
        AppLanguagePickerDialog(
            selectedCode = langCode,
            onSelect = { code ->
                prefs.edit().putString("lang", code).apply()
                Lang.init(context, prefs)
                showLangDialog = false
                onSettingsChanged()
            },
            onDismiss = { showLangDialog = false }
        )
    }

    if (showDlMgrDialog) {
        val apps by produceState(initialValue = emptyList<DownloadApps.App>(), key1 = context) {
            value = withContext(Dispatchers.IO) {
                DownloadApps.list(context, "https://example.com/file.mp4", "video/mp4")
            }
        }
        val options = remember(apps, isEn) {
            buildList {
                add("builtin" to Lang.t("ক্রিন্ডাল ডাউনলোডার"))
                add("ask" to Lang.t("প্রতিবার জিজ্ঞাসা"))
                apps.forEach { add(it.pkg to it.label) }
            }
        }
        SingleChoiceDialog(
            title = Lang.t("ডাউনলোড ম্যানেজার"),
            options = options,
            selected = dlMgr,
            onSelect = {
                dlMgr = it
                prefs.edit().putString("dlmgr", it).apply()
                showDlMgrDialog = false
                onSettingsChanged()
            },
            onDismiss = { showDlMgrDialog = false }
        )
    }

    if (showDownloadFolderDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadFolderDialog = false },
            title = { Text("Pasta padrão de downloads") },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                downloadFolder = DownloadFolder.rememberValue(
                                    context,
                                    DownloadFolder.SYSTEM_DOWNLOADS
                                )
                                showDownloadFolderDialog = false
                                onSettingsChanged()
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(DownloadFolder.SYSTEM_DOWNLOADS_LABEL)
                        if (DownloadFolder.isSystemDownloads(downloadFolder)) {
                            Text("✓", color = cs.primary)
                        }
                    }
                    if (downloadFavorites.isNotEmpty()) {
                        downloadFavorites.forEach { favorite ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        downloadFolder = DownloadFolder.rememberValue(
                                            context,
                                            favorite.folder
                                        )
                                        showDownloadFolderDialog = false
                                        onSettingsChanged()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(favorite.label)
                                if (downloadFolder == favorite.folder) {
                                    Text("✓", color = cs.primary)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { downloadFolderPicker.launch(null) }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            "Escolher pasta…",
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadFolderDialog = false }) { Text(Lang.t("বন্ধ")) }
            }
        )
    }

    if (showPreloadDialog) {
        AlertDialog(
            onDismissRequest = { showPreloadDialog = false },
            title = { Text("Pré-carregar próxima página") },
            text = {
                Column {
                    listOf(
                        "off" to "Desligado",
                        "wifi" to "Somente Wi-Fi",
                        "always" to "Sempre"
                    ).forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    preloadMode = mode
                                    prefs.edit().putString("preload_mode", mode).apply()
                                    showPreloadDialog = false
                                    onSettingsChanged()
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label)
                            if (preloadMode == mode) Text("✓", color = cs.primary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreloadDialog = false }) { Text(Lang.t("বন্ধ")) }
            }
        )
    }

    if (showTransLangDialog) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(query, isEn) {
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) Langs.all
            else Langs.all.filter {
                it.displayPt().lowercase(Locale.ROOT).contains(q) ||
                    it.display(isEn).lowercase(Locale.ROOT).contains(q) ||
                    it.code.lowercase(Locale.ROOT).startsWith(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showTransLangDialog = false },
            title = { Text(Lang.t("অনুবাদের ভাষা")) },
            text = {
                Column(modifier = Modifier.height(380.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(Lang.t("ভাষা খুঁজুন")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn {
                        items(filtered, key = { it.code }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        transLang = item.code
                                        prefs.edit().putString("translang", item.code).apply()
                                        showTransLangDialog = false
                                        onSettingsChanged()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (Lang.code() == "pt") item.displayPt() else item.display(isEn))
                                if (item.code.equals(transLang, ignoreCase = true)) {
                                    Text("✓", color = cs.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTransLangDialog = false }) { Text(Lang.t("বন্ধ")) }
            }
        )
    }

    if (confirmClearKey != null) {
        val key = confirmClearKey!!
        val (title, msg) = when (key) {
            "history" -> Lang.t("ইতিহাস মুছবেন?") to Lang.t("এটা ফিরিয়ে আনা যাবে না।")
            "bookmarks" -> Lang.t("তালিকা মুছবেন?") to Lang.t("এটা ফিরিয়ে আনা যাবে না।")
            "cookies" -> Lang.t("কুকি ও ক্যাশে মুছবেন?") to Lang.t("সব সাইট থেকে লগআউট হয়ে যাবে।")
            else -> Lang.t("সব ডেটা মুছবেন?") to Lang.t("সব সাইট থেকে লগআউট হয়ে যাবে।")
        }
        AlertDialog(
            onDismissRequest = { confirmClearKey = null },
            title = { Text(title) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (key) {
                            "history" -> {
                                prefs.edit().remove("history").apply()
                                Toast.makeText(context, Lang.t("মুছে ফেলা হয়েছে"), Toast.LENGTH_SHORT).show()
                            }
                            "bookmarks" -> {
                                prefs.edit().remove("bookmarks").apply()
                                Toast.makeText(context, Lang.t("মুছে ফেলা হয়েছে"), Toast.LENGTH_SHORT).show()
                            }
                            "cookies" -> {
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                WebStorage.getInstance().deleteAllData()
                                try {
                                    WebView(context).apply {
                                        clearCache(true)
                                        destroy()
                                    }
                                } catch (_: Exception) {}
                                Toast.makeText(context, Lang.t("কুকি ও ক্যাশে মোছা হয়েছে"), Toast.LENGTH_SHORT).show()
                            }
                            else -> {
                                prefs.edit().remove("history").remove("bookmarks").apply()
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                WebStorage.getInstance().deleteAllData()
                                try {
                                    WebView(context).apply {
                                        clearCache(true)
                                        destroy()
                                    }
                                } catch (_: Exception) {}
                                Toast.makeText(context, Lang.t("সব ডেটা মোছা হয়েছে"), Toast.LENGTH_SHORT).show()
                            }
                        }
                        confirmClearKey = null
                        onSettingsChanged()
                    }
                ) {
                    Text(Lang.t("মুছুন"), color = cs.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearKey = null }) { Text(Lang.t("না")) }
            }
        )
    }

    if (showCreateBackupDialog) {
        BackupCreateDialog(
            options = backupOptions,
            onOptionsChange = { backupOptions = it },
            passphrase = backupPass,
            onPassphraseChange = { backupPass = it },
            onDismiss = { showCreateBackupDialog = false },
            onConfirm = {
                pendingSavePass = backupPass
                pendingSaveOptions = backupOptions
                showCreateBackupDialog = false
                onPrepareBackup()
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                createBackupLauncher.launch("hyper-backup-$stamp.cryndal")
            }
        )
    }

    if (pendingPassphraseFor != null && pendingRestoreUri != null) {
        val mode = pendingPassphraseFor!!
        val uri = pendingRestoreUri!!
        val minLen = if (mode == "save") 6 else 4
        AlertDialog(
            onDismissRequest = { pendingPassphraseFor = null },
            title = { Text(if (mode == "save") Lang.t("সব কিছু ব্যাকআপ নিন") else Lang.t("ব্যাকআপ ফিরিয়ে আনুন")) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.primaryContainer.copy(alpha = 0.42f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = Lang.t("AES-256-GCM এনক্রিপ্টেড সম্পূর্ণ ব্যাকআপ"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Lang.t("এতে আপনার সব সেটিংস, প্রোফাইল, পাসওয়ার্ড, বুকমার্ক, ইতিহাস, স্পিড ডায়াল, খোলা ট্যাব, এআই চ্যাট, সেভ করা পেজ ও ওয়েবসাইট লগইন সেশন (কুকি) সুরক্ষিত থাকবে।"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = Lang.t("পরামর্শ: শক্তিশালী পাসফ্রেজ দিন, পাসফ্রেজ মনে রাখুন এবং এই ব্যাকআপ ফাইলটি কখনো কারো সাথে শেয়ার করবেন না—এতে আপনার লগইন সেশন ও পাসওয়ার্ড রয়েছে।"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = cs.error
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = backupPass,
                        onValueChange = { backupPass = it },
                        label = {
                            Text(
                                if (mode == "save") Lang.t("পাসফ্রেজ (কমপক্ষে ৬ অক্ষর)")
                                else Lang.t("পাসফ্রেজ (কমপক্ষে ৪ অক্ষর)")
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_passphrase_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (backupPass.length < minLen) {
                            Toast.makeText(
                                context,
                                if (mode == "save") Lang.t("কমপক্ষে ৬ অক্ষরের শক্তিশালী পাসফ্রেজ লিখুন")
                                else Lang.t("কমপক্ষে ৪ অক্ষর লিখুন"),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@TextButton
                        }
                        if (mode == "save") {
                            onPrepareBackup()
                        }
                        val passToUse = backupPass
                        pendingPassphraseFor = null
                        Thread {
                            try {
                                if (mode == "save") {
                                    context.contentResolver.openOutputStream(uri)?.use { out ->
                                        Backup.save(context, out, passToUse)
                                    }
                                    activity?.runOnUiThread {
                                        Toast.makeText(context, Lang.t("ব্যাকআপ সেভ হয়েছে"), Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    val counts = context.contentResolver.openInputStream(uri)?.use { input ->
                                        Backup.restore(context, input, passToUse)
                                    } ?: intArrayOf(0, 0, 0, 0, 0)
                                    activity?.runOnUiThread {
                                        onBackupRestored()
                                        val pw = counts.getOrElse(0) { 0 }
                                        val bm = counts.getOrElse(1) { 0 }
                                        val tabs = counts.getOrElse(3) { 0 }
                                        val logins = counts.getOrElse(4) { 0 }
                                        Toast.makeText(
                                            context,
                                            "${Lang.t("ব্যাকআপ ফিরিয়ে আনা হয়েছে")} ($pw ${Lang.t("পাসওয়ার্ড")}, $bm ${Lang.t("বুকমার্ক")}, $tabs ${Lang.t("ট্যাব")}, $logins ${Lang.t("সাইট লগইন")})",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        val restart = Intent(context, MainActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                        }
                                        context.startActivity(restart)
                                    }
                                }
                            } catch (_: Exception) {
                                activity?.runOnUiThread {
                                    Toast.makeText(
                                        context,
                                        if (mode == "save") Lang.t("ব্যাকআপ করা যায়নি")
                                        else Lang.t("পাসফ্রেজ ভুল বা ফাইলটি পড়া যায়নি"),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }.start()
                    }
                ) {
                    Text(Lang.t("ঠিক আছে"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPassphraseFor = null }) { Text(Lang.t("বাতিল")) }
            }
        )
    }

    if (showBugReportDialog) {
        val logFile = remember(showBugReportDialog) { Trace.file(context) }
        val hasLog = logFile != null && logFile.exists() && logFile.length() > 0L
        AlertDialog(
            onDismissRequest = { showBugReportDialog = false },
            title = { Text(Lang.t("বাগ রিপোর্ট করুন")) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "github.com/drakonaethernus-cyber/hyper-/issues",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSecondaryContainer
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = Lang.t("অ্যাপে কোনো সমস্যা, বাগ বা ক্র্যাশ দেখলে নিচে লিখে ইমেইল পাঠান। ডিভাইস ও ব্রাউজারের তথ্য স্বয়ংক্রিয়ভাবে যুক্ত হবে।"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bugReportNote,
                        onValueChange = { bugReportNote = it },
                        label = { Text(Lang.t("সমস্যার বিবরণ লিখুন")) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bug_report_note_input")
                    )
                    if (hasLog) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { bugAttachLog = !bugAttachLog }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = bugAttachLog,
                                onCheckedChange = { bugAttachLog = it }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = Lang.t("ডিবাগ লগ যুক্ত করুন"),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val wvVer = try {
                            context.packageManager.getPackageInfo("com.google.android.webview", 0).versionName ?: "?"
                        } catch (_: Exception) {
                            "?"
                        }
                        val note = bugReportNote.trim().ifEmpty { "(No description provided)" }
                        val subject = "Hyper v${BuildConfig.VERSION_NAME} Bug Report"
                        val body = buildString {
                            appendLine(note)
                            appendLine()
                            appendLine("--- Diagnostics ---")
                            appendLine("App: Hyper v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                            appendLine("WebView: $wvVer")
                        }
                        val logUri: Uri? = if (bugAttachLog && hasLog && logFile != null) {
                            ApkProvider.shared = logFile
                            Uri.parse("content://${ApkProvider.AUTHORITY}/hyper-bug-report-log.txt")
                        } else {
                            null
                        }
                        showBugReportDialog = false
                        try {
                            val emailSelector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                selector = emailSelector
                                putExtra(Intent.EXTRA_EMAIL, arrayOf("github.com/drakonaethernus-cyber/hyper-/issues"))
                                putExtra(Intent.EXTRA_SUBJECT, subject)
                                putExtra(Intent.EXTRA_TEXT, body)
                                if (logUri != null) {
                                    putExtra(Intent.EXTRA_STREAM, logUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                            context.startActivity(Intent.createChooser(sendIntent, Lang.t("বাগ রিপোর্ট করুন")))
                        } catch (_: Exception) {
                            try {
                                val mailtoUri = Uri.parse(
                                    "mailto:github.com/drakonaethernus-cyber/hyper-/issues?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
                                )
                                context.startActivity(Intent(Intent.ACTION_SENDTO, mailtoUri))
                            } catch (_: Exception) {
                                Toast.makeText(context, Lang.t("কোনো ইমেইল অ্যাপ পাওয়া যায়নি"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("bug_report_send_button")
                ) {
                    Text(Lang.t("ইমেইল পাঠান"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBugReportDialog = false }) { Text(Lang.t("বাতিল")) }
            }
        )
    }

    if (showCrashLog) {
        val crashText = remember(showCrashLog) {
            CrashLog.read(context) ?: "Nenhuma falha registrada."
        }
        AlertDialog(
            onDismissRequest = { showCrashLog = false },
            title = { Text("Diagnóstico") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(crashText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("hyper-diagnostico", crashText))
                        Toast.makeText(context, "Diagnóstico copiado", Toast.LENGTH_SHORT).show()
                    } catch (_: Throwable) {
                    }
                }) { Text("Copiar") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        CrashLog.clear(context)
                        showCrashLog = false
                    }) { Text("Limpar") }
                    TextButton(onClick = { showCrashLog = false }) { Text("Fechar") }
                }
            }
        )
    }

    diagDialogText?.let { text ->
        AlertDialog(
            onDismissRequest = { diagDialogText = null },
            title = { Text(Lang.t("নেটওয়ার্ক পরীক্ষা")) },
            text = { Text(text, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = { diagDialogText = null }) { Text(Lang.t("ঠিক আছে")) }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(22.dp)
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = cs.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp, bottom = 8.dp, top = 2.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cs.surfaceContainerLow, cardShape)
                .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), cardShape),
            content = content
        )
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 66.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    isDestructive: Boolean = false,
    trailingChevron: Boolean = false,
    tag: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val badgeBg: Color = if (isDestructive) {
        cs.errorContainer.copy(alpha = 0.55f)
    } else {
        cs.primaryContainer.copy(alpha = 0.45f)
    }
    val iconTint: Color = if (isDestructive) cs.error else cs.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(badgeBg, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (isDestructive) cs.error else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    if (checked) cs.primaryContainer.copy(alpha = 0.65f) else cs.surfaceContainerHigh,
                    RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (checked) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(key) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == key, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label)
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
private fun AppLanguagePickerDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered: List<AppLanguage> = remember(query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            Lang.supportedLanguages
        } else {
            Lang.supportedLanguages.filter { lang ->
                lang.nativeName.lowercase(Locale.ROOT).contains(q) ||
                    lang.englishName.lowercase(Locale.ROOT).contains(q) ||
                    lang.code.lowercase(Locale.ROOT).startsWith(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("অ্যাপের ভাষা")) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(Lang.t("ভাষা খুঁজুন")) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lang_search_input")
                )
                Spacer(Modifier.height(10.dp))
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Lang.t("কোনো ভাষা পাওয়া যায়নি"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filtered, key = { it.code }) { lang ->
                            val isSelected = lang.code == selectedCode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) {
                                            cs.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable { onSelect(lang.code) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("lang_option_${lang.code}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lang.nativeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (lang.englishName != lang.nativeName) {
                                        Text(
                                            text = lang.englishName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Lang.t("বাতিল"))
            }
        }
    )
}

private fun themeLabel(mode: String): String = when (mode) {
    ThemeMode.DEFAULT -> "Padrão"
    ThemeMode.LIGHT -> Lang.t("হালকা")
    ThemeMode.DARK -> Lang.t("রাতের")
    ThemeMode.FORCE -> Lang.t("জোর করে কালো")
    else -> Lang.t("সিস্টেম সেটিং")
}

private fun hideBarsLabel(mode: String): String = when (mode) {
    HideBarsMode.TOP_ONLY.id -> Lang.t("শুধু টপ বার")
    HideBarsMode.BOTTOM_ONLY.id -> Lang.t("শুধু বটম বার")
    HideBarsMode.NONE.id -> Lang.t("সবসময় দেখাও")
    else -> Lang.t("টপ ও বটম উভয় বার")
}

private fun searchLabel(engine: String): String = when (engine) {
    "google_ai" -> Lang.t("গুগল এআই মোড")
    "duckduckgo" -> "DuckDuckGo"
    "bing" -> "Bing"
    "startpage" -> "Startpage"
    else -> "Google"
}

private fun zoomLabel(zoom: Int): String = when (zoom) {
    85 -> Lang.t("ছোট (৮৫%)")
    115 -> Lang.t("বড় (১১৫%)")
    130 -> Lang.t("আরও বড় (১৩০%)")
    else -> Lang.t("স্বাভাবিক (১০০%)")
}

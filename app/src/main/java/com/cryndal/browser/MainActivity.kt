/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.RefreshRate
import com.cryndal.browser.media.Notify
import com.cryndal.browser.media.Pot
import com.cryndal.browser.ui.AdBlockRoute
import com.cryndal.browser.ui.BrowserRoute
import com.cryndal.browser.ui.ExtensionsRoute
import com.cryndal.browser.ui.PasswordsRoute
import com.cryndal.browser.ui.ProfileRoute
import com.cryndal.browser.ui.SettingsRoute
import com.cryndal.browser.ui.adblock.AdBlockScreen
import com.cryndal.browser.ui.browser.BrowserScreen
import com.cryndal.browser.ui.browser.BrowserViewModel
import com.cryndal.browser.ui.browser.PendingDownloadPerm
import com.cryndal.browser.ui.extensions.ExtensionsScreen
import com.cryndal.browser.ui.passwords.PasswordsScreen
import com.cryndal.browser.ui.player.PlayerActivity
import com.cryndal.browser.ui.profile.ProfileScreen
import com.cryndal.browser.ui.settings.SettingsScreen
import com.cryndal.browser.ui.theme.HyperTheme
import com.cryndal.browser.ui.theme.resolveHyperColors

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RefreshRate.apply(this)
        Pot.setHostActivity(this)
        handleIncomingIntent(intent, isLaunch = true)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val materialYou by viewModel.materialYou.collectAsState()
            val langCode by Lang.langFlow.collectAsState()
            val (_, isDark) = resolveHyperColors(themeMode, materialYou)

            var pendingPermDownload by remember { mutableStateOf<PendingDownloadPerm?>(null) }

            val fileChooserLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { res ->
                val uris = WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data)
                viewModel.deliverFileChooserResult(uris)
            }

            val permLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { _ ->
                val pending = pendingPermDownload
                pendingPermDownload = null
                if (pending != null) {
                    val storageOk = Build.VERSION.SDK_INT >= 29 ||
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                    if (storageOk) {
                        viewModel.proceedDownload(
                            pending.url,
                            pending.ua,
                            pending.cd,
                            pending.mime,
                            pending.length
                        )
                    } else {
                        Toast.makeText(
                            this,
                            Lang.t("সেভ করার অনুমতি দিন, তারপর নামান"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.onStartupUpdateCheck()
            }

            LaunchedEffect(Unit) {
                viewModel.toastEvents.collect { msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                }
            }

            val playerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { res ->
                if (res.resultCode == PlayerActivity.RESULT_FALLBACK_WEB) {
                    val pageUrl = res.data?.getStringExtra("pageUrl")
                    viewModel.markInlinePlaybackFallback(pageUrl)
                } else if (res.resultCode == PlayerActivity.RESULT_NEXT_EPISODE) {
                    val next = res.data?.getStringExtra("pageUrl")
                    if (!next.isNullOrBlank()) viewModel.go(next)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.playerEvents.collect { req ->
                    val i = Intent(this@MainActivity, PlayerActivity::class.java).apply {
                        putExtra("url", req.url)
                        if (req.audioUrl.isNotEmpty()) putExtra("audioUrl", req.audioUrl)
                        putExtra("title", req.title)
                        putExtra("cookie", req.cookie)
                        putExtra("referer", req.referer)
                        putExtra("origin", req.origin)
                        putExtra("pageUrl", req.pageUrl)
                        if (req.nextEpisodeUrl.isNotEmpty()) putExtra("nextEpisodeUrl", req.nextEpisodeUrl)
                        putExtra("agent", req.agent)
                        if (req.qualitiesJson.isNotEmpty()) putExtra("qualitiesJson", req.qualitiesJson)
                        if (req.url.startsWith("content://") || req.url.startsWith("file://")) {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    try {
                        playerLauncher.launch(i)
                    } catch (_: Exception) {
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.apkInstallEvents.collect { uri ->
                    viewModel.buildApkInstallIntent(uri)?.let { installIntent ->
                        try {
                            startActivity(installIntent)
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.fileChooserEvents.collect { chooserIntent ->
                    try {
                        fileChooserLauncher.launch(chooserIntent)
                    } catch (_: Exception) {
                        viewModel.deliverFileChooserResult(null)
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.permissionEvents.collect { pending ->
                    pendingPermDownload = pending
                    val req = buildList {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (Build.VERSION.SDK_INT < 29 &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    }
                    if (req.isNotEmpty()) {
                        permLauncher.launch(req.toTypedArray())
                    } else {
                        pendingPermDownload = null
                        viewModel.proceedDownload(
                            pending.url,
                            pending.ua,
                            pending.cd,
                            pending.mime,
                            pending.length
                        )
                    }
                }
            }

            HyperTheme(themeMode = themeMode, materialYou = materialYou) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (Lang.isRtl(langCode)) {
                        LayoutDirection.Rtl
                    } else {
                        LayoutDirection.Ltr
                    }
                ) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = BrowserRoute,
                        enterTransition = {
                            slideInHorizontally(tween(160)) { it / 6 } + fadeIn(tween(140))
                        },
                        exitTransition = { fadeOut(tween(120)) },
                        popEnterTransition = { fadeIn(tween(140)) },
                        popExitTransition = {
                            slideOutHorizontally(tween(150)) { it / 6 } + fadeOut(tween(130))
                        }
                    ) {
                        composable<BrowserRoute> {
                            BrowserScreen(
                                viewModel = viewModel,
                                isDarkTheme = isDark,
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                onOpenProfile = { navController.navigate(ProfileRoute) },
                                onOpenPasswords = { navController.navigate(PasswordsRoute) },
                                onOpenExtensions = { navController.navigate(ExtensionsRoute) },
                                onOpenAdBlock = { navController.navigate(AdBlockRoute) }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                onBack = { navController.popBackStack() },
                                onOpenPasswords = { navController.navigate(PasswordsRoute) },
                                onSettingsChanged = { viewModel.onSettingsUpdated() },
                                onPrepareBackup = { viewModel.prepareForBackup() },
                                onBackupRestored = { viewModel.markRestoredForRestart() },
                                onOpenExtensions = { navController.navigate(ExtensionsRoute) },
                                onOpenAdBlock = { navController.navigate(AdBlockRoute) }
                            )
                        }

                        composable<ProfileRoute> {
                            ProfileScreen(
                                onBack = { navController.popBackStack() },
                                onOpenPasswords = { navController.navigate(PasswordsRoute) },
                                onProfileUpdated = { viewModel.onSettingsUpdated() },
                                onPrepareBackup = { viewModel.prepareForBackup() },
                                onBackupRestored = { viewModel.markRestoredForRestart() }
                            )
                        }

                        composable<PasswordsRoute> {
                            PasswordsScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<ExtensionsRoute> {
                            ExtensionsScreen(
                                onBack = { navController.popBackStack() },
                                onOpenUrlInBrowser = { url -> viewModel.openTab(url, incognito = false) },
                                onExtensionsChanged = { viewModel.refreshExtensionsState() }
                            )
                        }

                        composable<AdBlockRoute> {
                            AdBlockScreen(
                                onBack = { navController.popBackStack() },
                                onSettingsChanged = { viewModel.onSettingsUpdated() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent, isLaunch = false)
    }

    override fun onResume() {
        super.onResume()
        RefreshRate.apply(this)
        viewModel.resumeWebViews()
        viewModel.refreshDefaultBrowserStatus()
    }

    override fun onPause() {
        viewModel.saveSession(sync = true)
        viewModel.pauseWebViews()
        super.onPause()
    }

    override fun onDestroy() {
        Pot.setHostActivity(null)
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?, isLaunch: Boolean) {
        if (intent == null) return
        if (intent.action == Notify.ACTION_OPEN_WEB_NOTIFICATION) {
            val notifUrl = intent.getStringExtra(Notify.EXTRA_WEB_NOTIF_URL).orEmpty()
            if (notifUrl.startsWith("http://") || notifUrl.startsWith("https://")) {
                viewModel.openFromNotification(notifUrl)
            }
            return
        }
        if (intent.action != Intent.ACTION_VIEW) return
        val data: Uri = intent.data ?: return
        val url = data.toString()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val prefs = PrefsStore.prefs(this)
        if (!isLaunch && !prefs.getBoolean("newtab", true)) {
            viewModel.go(url)
        } else {
            viewModel.openTab(url, incognito = false)
        }
    }
}

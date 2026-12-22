/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.adblock

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cryndal.browser.R
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.FilterSubscription
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdBlockScreen(
    onBack: () -> Unit,
    onSettingsChanged: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val prefs = remember { PrefsStore.prefs(context) }
    val stats by AdBlock.statsFlow.collectAsState()

    var masterEnabled by remember { mutableStateOf(prefs.getBoolean(AdBlock.PREF_MASTER, true)) }
    var popupPolicy by remember { mutableStateOf(AdBlock.popupPolicy(prefs)) }
    var redirectGuard by remember { mutableStateOf(AdBlock.isRedirectGuardEnabled(prefs)) }
    var cosmeticEnabled by remember { mutableStateOf(AdBlock.isCosmeticEnabled(prefs)) }
    var scriptletsEnabled by remember { mutableStateOf(AdBlock.isScriptletsEnabled(prefs)) }
    var wifiAutoUpdate by remember { mutableStateOf(AdBlock.isWifiAutoUpdateEnabled(prefs)) }
    var myFiltersText by remember { mutableStateOf("") }
    var myFiltersDirty by remember { mutableStateOf(false) }

    var showPopupPolicyDialog by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showAddAllowDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { AdBlock.init(context) }
        myFiltersText = withContext(Dispatchers.IO) { AdBlock.getMyFilters(context) }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)
                        ?.use { it.readText() }
                } catch (_: Throwable) {
                    null
                }
            }
            if (content != null) {
                myFiltersText = content
                withContext(Dispatchers.IO) { AdBlock.saveMyFilters(context, content) }
                myFiltersDirty = false
                onSettingsChanged()
                Toast.makeText(context, Lang.t("ফিল্টার ইমপোর্ট হয়েছে"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, Lang.t("ফাইল পড়া যায়নি"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(myFiltersText.toByteArray(StandardCharsets.UTF_8))
                        out.flush()
                    }
                    true
                } catch (_: Throwable) {
                    false
                }
            }
            Toast.makeText(
                context,
                if (ok) Lang.t("ফিল্টার এক্সপোর্ট হয়েছে") else Lang.t("ফাইল সেভ করা যায়নি"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = Lang.t("বিজ্ঞাপন ও ট্র্যাকার ব্লক"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("adblock_back_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (stats.isUpdating) return@IconButton
                            scope.launch {
                                val updated = AdBlock.updateAllEnabledSubscriptions(context)
                                onSettingsChanged()
                                Toast.makeText(
                                    context,
                                    if (updated > 0) "${updated} ${Lang.t("লিস্ট আপডেট হয়েছে")}"
                                    else Lang.t("আগে কোনো লিস্ট চালু করুন"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.testTag("adblock_update_all_button")
                    ) {
                        if (stats.isUpdating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = Lang.t("সব লিস্ট আপডেট")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Master shield summary card
                item(key = "shield_summary") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (masterEnabled) cs.primaryContainer.copy(alpha = 0.65f) else cs.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(if (masterEnabled) cs.primary else cs.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_shield),
                                        contentDescription = null,
                                        tint = if (masterEnabled) cs.onPrimary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (masterEnabled) Lang.t("সুরক্ষা চালু আছে") else Lang.t("সুরক্ষা বন্ধ আছে"),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${stats.totalRules} ${Lang.t("নিয়ম সক্রিয়")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = masterEnabled,
                                    onCheckedChange = {
                                        masterEnabled = it
                                        prefs.edit().putBoolean(AdBlock.PREF_MASTER, it).apply()
                                        onSettingsChanged()
                                    },
                                    modifier = Modifier.testTag("adblock_master_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatMiniPill(Lang.t("হোস্ট"), stats.hostRules, Modifier.weight(1f))
                                StatMiniPill(Lang.t("ফিল্টার"), stats.filterRules, Modifier.weight(1f))
                                StatMiniPill(Lang.t("কসমেটিক"), stats.cosmeticRules, Modifier.weight(1f))
                            }
                        }
                    }
                }

                item(key = "blocked_popups_counter") {
                    Text(
                        text = Lang.t("ব্লক করা পপআপ") + ": " + stats.blockedPopups,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                // Popup, redirect & cosmetic protection
                item(key = "protection_policies") {
                    SectionCard(title = Lang.t("পপআপ ও রিডাইরেক্ট সুরক্ষা")) {
                        val policyLabel = when (popupPolicy) {
                            AdBlock.POPUP_ASK -> Lang.t("আগে জিজ্ঞাসা করুন")
                            AdBlock.POPUP_ALLOW -> Lang.t("অনুমতি দিন")
                            else -> Lang.t("অজানা পপআপ ব্লক করুন")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { showPopupPolicyDialog = true }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("adblock_popup_policy_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(Lang.t("পপআপ নীতি"), style = MaterialTheme.typography.bodyLarge)
                                Text(policyLabel, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = cs.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        PolicySwitchRow(
                            title = Lang.t("ট্যাপ রিডাইরেক্ট গার্ড"),
                            subtitle = Lang.t("ভিডিও বা পেজে ট্যাপে অজানা ডোমেইনে রিডাইরেক্ট আটকে দেয়"),
                            checked = redirectGuard,
                            tag = "adblock_redirect_guard_switch"
                        ) {
                            redirectGuard = it
                            prefs.edit().putBoolean(AdBlock.PREF_REDIRECT_GUARD, it).apply()
                            onSettingsChanged()
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        PolicySwitchRow(
                            title = Lang.t("কসমেটিক ফিল্টারিং"),
                            subtitle = Lang.t("পেজ লোডেই ফাঁকা অ্যাড বক্স ও ওভারলে লুকায়"),
                            checked = cosmeticEnabled,
                            tag = "adblock_cosmetic_switch"
                        ) {
                            cosmeticEnabled = it
                            prefs.edit().putBoolean(AdBlock.PREF_COSMETIC, it).apply()
                            onSettingsChanged()
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        PolicySwitchRow(
                            title = Lang.t("নিরাপদ স্ক্রিপ্টলেট"),
                            subtitle = Lang.t("ক্রস-অরিজিন iframe window.open ও পপআন্ডার আটকায়"),
                            checked = scriptletsEnabled,
                            tag = "adblock_scriptlets_switch"
                        ) {
                            scriptletsEnabled = it
                            prefs.edit().putBoolean(AdBlock.PREF_SCRIPTLETS, it).apply()
                            onSettingsChanged()
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        PolicySwitchRow(
                            title = Lang.t("Wi-Fi-তে অটো আপডেট"),
                            subtitle = Lang.t("দৈনিক একবার চালু থাকা লিস্ট আপডেট করবে"),
                            checked = wifiAutoUpdate,
                            tag = "adblock_wifi_update_switch"
                        ) {
                            wifiAutoUpdate = it
                            prefs.edit().putBoolean(AdBlock.PREF_WIFI_UPDATE, it).apply()
                        }
                    }
                }

                // Filter list subscriptions
                item(key = "subscriptions") {
                    SectionCard(title = Lang.t("ফিল্টার লিস্ট সাবস্ক্রিপশন")) {
                        stats.subscriptions.forEachIndexed { idx, sub ->
                            if (idx > 0) HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            SubscriptionRow(
                                sub = sub,
                                isUpdating = stats.isUpdating,
                                onToggle = { enabled ->
                                    AdBlock.setSubscriptionEnabled(context, sub.id, enabled)
                                    onSettingsChanged()
                                    if (enabled && sub.lastUpdatedMs == 0L) {
                                        scope.launch {
                                            val res = AdBlock.updateSubscription(context, sub.id)
                                            Toast.makeText(
                                                context,
                                                if (res.isSuccess) "${sub.name}: ${res.getOrNull()} rules"
                                                else "${sub.name}: ${res.exceptionOrNull()?.message ?: "Failed"}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            onSettingsChanged()
                                        }
                                    }
                                },
                                onRefresh = {
                                    scope.launch {
                                        val res = AdBlock.updateSubscription(context, sub.id)
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "${sub.name}: ${res.getOrNull()} rules"
                                            else "${sub.name}: ${res.exceptionOrNull()?.message ?: "Failed"}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onSettingsChanged()
                                    }
                                },
                                onDelete = if (!sub.isBuiltIn) {
                                    {
                                        AdBlock.removeCustomSubscription(context, sub.id)
                                        onSettingsChanged()
                                    }
                                } else null
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        Box(modifier = Modifier.padding(12.dp)) {
                            FilledTonalButton(
                                onClick = { showAddSubDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("adblock_add_subscription_button")
                            ) {
                                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(Lang.t("URL দিয়ে লিস্ট যোগ করুন"))
                            }
                        }
                    }
                }

                // My filters editor
                item(key = "my_filters") {
                    SectionCard(title = "${Lang.t("আমার ফিল্টার")} (${stats.myFilterRules})") {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = Lang.t("ABP / EasyList নিয়ম লিখুন (যেমন ||ads.example.com^, /banner/*, example.com##.ad)। Mark as Ad-এর নিয়মও এখানে সেভ হয়।"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = myFiltersText,
                                onValueChange = {
                                    myFiltersText = it
                                    myFiltersDirty = true
                                },
                                placeholder = {
                                    Text(
                                        "||ads.example.com^\n/popup.js\$script\nexample.com##.ad-banner",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp
                                    )
                                },
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    color = cs.onSurface
                                ),
                                minLines = 5,
                                maxLines = 12,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("adblock_my_filters_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                AdBlock.saveMyFilters(context, myFiltersText)
                                            }
                                            myFiltersDirty = false
                                            onSettingsChanged()
                                            Toast.makeText(context, Lang.t("সংরক্ষিত হয়েছে"), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = myFiltersDirty,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("adblock_save_filters_button")
                                ) {
                                    Text(Lang.t("সংরক্ষণ করুন"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { importLauncher.launch(arrayOf("text/*", "*/*")) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("adblock_import_filters_button")
                                ) {
                                    Text("Import", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { exportLauncher.launch("hyper-filters.txt") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("adblock_export_filters_button")
                                ) {
                                    Text("Export", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Allowlist section
                item(key = "allowlist") {
                    SectionCard(title = Lang.t("অনুমোদিত সাইট (Allowlist)")) {
                        if (stats.allowlistedHosts.isEmpty() && stats.redirectAllowlistedHosts.isEmpty()) {
                            Text(
                                text = Lang.t("এখনো কোনো সাইট অনুমোদিত তালিকায় নেই।"),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        } else {
                            stats.allowlistedHosts.forEach { host ->
                                AllowHostRow(
                                    host = host,
                                    badge = Lang.t("অ্যাডব্লক বন্ধ"),
                                    onRemove = {
                                        AdBlock.setSiteAllowlisted(context, host, false)
                                        onSettingsChanged()
                                    }
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                            }
                            stats.redirectAllowlistedHosts.forEach { host ->
                                AllowHostRow(
                                    host = host,
                                    badge = Lang.t("রিডাইরেক্ট চালু"),
                                    onRemove = {
                                        AdBlock.setRedirectAllowedForSite(context, host, false)
                                        onSettingsChanged()
                                    }
                                )
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                        Box(modifier = Modifier.padding(12.dp)) {
                            OutlinedButton(
                                onClick = { showAddAllowDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("adblock_add_allowlist_button")
                            ) {
                                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(Lang.t("সাইট যোগ করুন"))
                            }
                        }
                    }
                }
                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showPopupPolicyDialog) {
        val options = listOf(
            AdBlock.POPUP_BLOCK to Lang.t("অজানা পপআপ ব্লক করুন"),
            AdBlock.POPUP_ASK to Lang.t("আগে জিজ্ঞাসা করুন"),
            AdBlock.POPUP_ALLOW to Lang.t("অনুমতি দিন")
        )
        AlertDialog(
            onDismissRequest = { showPopupPolicyDialog = false },
            title = { Text(Lang.t("পপআপ নীতি")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    popupPolicy = id
                                    prefs.edit().putString(AdBlock.PREF_POPUP_POLICY, id).apply()
                                    onSettingsChanged()
                                    showPopupPolicyDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = popupPolicy == id, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPopupPolicyDialog = false }) {
                    Text(Lang.t("বন্ধ করুন"))
                }
            }
        )
    }

    if (showAddSubDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var err by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddSubDialog = false },
            title = { Text(Lang.t("URL দিয়ে লিস্ট যোগ করুন")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text(Lang.t("নাম (ঐচ্ছিক)")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            err = false
                        },
                        singleLine = true,
                        label = { Text("https://...txt") },
                        isError = err,
                        supportingText = if (err) {
                            { Text(Lang.t("সঠিক ওয়েবসাইটের ঠিকানা লিখুন")) }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = AdBlock.addCustomSubscription(context, name, url)
                    if (!ok) {
                        err = true
                        return@TextButton
                    }
                    showAddSubDialog = false
                    onSettingsChanged()
                    scope.launch {
                        AdBlock.updateAllEnabledSubscriptions(context)
                        onSettingsChanged()
                    }
                }) {
                    Text(Lang.t("সংরক্ষণ করুন"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubDialog = false }) {
                    Text(Lang.t("বাতিল"))
                }
            }
        )
    }

    if (showAddAllowDialog) {
        var hostInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAllowDialog = false },
            title = { Text(Lang.t("সাইট যোগ করুন")) },
            text = {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    singleLine = true,
                    placeholder = { Text("example.com") },
                    label = { Text(Lang.t("ডোমেইন")) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = AdBlock.cleanHost(
                        hostInput.removePrefix("https://").removePrefix("http://").substringBefore('/')
                    )
                    if (clean.isNotEmpty()) {
                        AdBlock.setSiteAllowlisted(context, clean, true)
                        onSettingsChanged()
                    }
                    showAddAllowDialog = false
                }) {
                    Text(Lang.t("সংরক্ষণ করুন"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAllowDialog = false }) {
                    Text(Lang.t("বাতিল"))
                }
            }
        )
    }
}

@Composable
private fun StatMiniPill(label: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun PolicySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SubscriptionRow(
    sub: FilterSubscription,
    isUpdating: Boolean,
    onToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale("pt", "BR")) }
    val statusLine = when {
        sub.lastError.isNotBlank() -> sub.lastError
        sub.lastUpdatedMs > 0L -> "${sub.ruleCount} rules · ${fmt.format(Date(sub.lastUpdatedMs))}"
        sub.enabled -> Lang.t("আপডেট করতে রিফ্রেশ চাপুন")
        else -> Lang.t("বন্ধ আছে")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sub.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = if (sub.lastError.isNotBlank()) cs.error else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = Lang.t("মুছুন"),
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        IconButton(onClick = onRefresh, enabled = !isUpdating) {
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = Lang.t("আপডেট"),
                tint = cs.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Switch(
            checked = sub.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag("sub_switch_${sub.id}")
        )
    }
}

@Composable
private fun AllowHostRow(host: String, badge: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(host, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onRemove) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = Lang.t("মুছুন"),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

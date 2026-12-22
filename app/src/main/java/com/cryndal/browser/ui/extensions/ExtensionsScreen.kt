/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.extensions

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cryndal.browser.R
import com.cryndal.browser.core.Lang
import com.cryndal.browser.extensions.BuiltInAddon
import com.cryndal.browser.extensions.ExtensionsEngine
import com.cryndal.browser.extensions.PendingScriptInstall
import com.cryndal.browser.extensions.UserScriptEntry
import com.cryndal.browser.ui.theme.JetBrainsMonoFamily
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    onBack: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onExtensionsChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val cs = MaterialTheme.colorScheme
    val isEn by Lang.isEnFlow.collectAsState()
    val langCode by Lang.langFlow.collectAsState()

    LaunchedEffect(Unit) {
        ExtensionsEngine.init(context)
    }

    val enabledAddons by ExtensionsEngine.enabledAddons.collectAsState()
    val userScripts by ExtensionsEngine.userScripts.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf("All") }

    var editingScript by remember { mutableStateOf<UserScriptEntry?>(null) }
    var showNewScriptDialog by remember { mutableStateOf(false) }
    var showInstallUrlDialog by remember { mutableStateOf(false) }
    var installUrlInput by remember { mutableStateOf("") }
    var isFetchingUrl by remember { mutableStateOf(false) }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        Thread {
            try {
                val displayName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                val isZip = displayName.lowercase(Locale.ROOT).endsWith(".zip") ||
                    (context.contentResolver.getType(uri)?.contains("zip", ignoreCase = true) == true)
                if (isZip) {
                    val res = context.contentResolver.openInputStream(uri)?.use { input ->
                        ExtensionsEngine.parseChromeZipExtension(input, displayName.ifEmpty { "extension.zip" })
                    }
                    activity?.runOnUiThread {
                        if (res != null && res.isSuccess) {
                            ExtensionsEngine.addOrUpdateUserScript(context, res.getOrThrow())
                            onExtensionsChanged()
                            selectedTab = 1
                            Toast.makeText(context, Lang.t("এক্সটেনশন ইনস্টল হয়েছে"), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                context,
                                res?.exceptionOrNull()?.message ?: Lang.t("ফাইলটি পড়া যায়নি"),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    val text = context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(StandardCharsets.UTF_8).readText()
                    }.orEmpty()
                    if (text.isBlank()) {
                        activity?.runOnUiThread {
                            Toast.makeText(context, Lang.t("ফাইলটি পড়া যায়নি"), Toast.LENGTH_SHORT).show()
                        }
                        return@Thread
                    }
                    val parsed = ExtensionsEngine.parseUserScript(text, displayName)
                    activity?.runOnUiThread {
                        ExtensionsEngine.addOrUpdateUserScript(context, parsed)
                        onExtensionsChanged()
                        selectedTab = 1
                        Toast.makeText(context, "${parsed.name} ${Lang.t("ইনস্টল হয়েছে")}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(context, Lang.t("ফাইলটি পড়া যায়নি"), Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    Scaffold(
        containerColor = cs.surface,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface),
                    title = {
                        Column {
                            Text(
                                text = Lang.t("এক্সটেনশন ও ইউজারস্ক্রিপ্ট"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${enabledAddons.size + userScripts.count { it.enabled }} ${Lang.t("চালু আছে")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("extensions_back_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    }
                )
                SecondaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("${Lang.t("অ্যাড-অন")} (${ExtensionsEngine.builtInAddons.size})") },
                        modifier = Modifier.testTag("extensions_tab_addons")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${Lang.t("ইউজারস্ক্রিপ্ট")} (${userScripts.size})") },
                        modifier = Modifier.testTag("extensions_tab_scripts")
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (selectedTab == 0) {
                val categories = remember {
                    listOf("All") + ExtensionsEngine.builtInAddons.map { it.category }.distinct()
                }
                val filteredAddons = remember(selectedCategory) {
                    if (selectedCategory == "All") ExtensionsEngine.builtInAddons
                    else ExtensionsEngine.builtInAddons.filter { it.category == selectedCategory }
                }

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "cat_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(if (cat == "All") Lang.t("সব") else Lang.t(cat)) }
                                )
                            }
                        }
                    }

                    items(filteredAddons, key = { it.id }) { addon ->
                        val active = addon.id in enabledAddons
                        AddonCard(
                            addon = addon,
                            checked = active,
                            onToggle = { on ->
                                ExtensionsEngine.toggleAddon(context, addon.id, on)
                                onExtensionsChanged()
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "actions_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cs.primaryContainer.copy(alpha = 0.38f),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = Lang.t("Tampermonkey / GreasyFork ও এক্সটেনশন (.zip)"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = Lang.t("GreasyFork থেকে যেকোনো .user.js লিংকে ট্যাপ করলেই সরাসরি ইনস্টল হবে, অথবা ফাইল/লিংক থেকে অ্যাড করুন।"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            onBack()
                                            onOpenUrlInBrowser("https://greasyfork.org/en/scripts")
                                        },
                                        modifier = Modifier.testTag("ext_open_greasyfork_button")
                                    ) {
                                        Icon(painterResource(R.drawable.ic_public), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("GreasyFork")
                                    }
                                    OutlinedButton(
                                        onClick = { importFileLauncher.launch(arrayOf("*/*")) },
                                        modifier = Modifier.testTag("ext_import_file_button")
                                    ) {
                                        Icon(painterResource(R.drawable.ic_attach_file), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(Lang.t("ফাইল ইমপোর্ট (.js/.zip)"))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            installUrlInput = ""
                                            showInstallUrlDialog = true
                                        },
                                        modifier = Modifier.testTag("ext_import_url_button")
                                    ) {
                                        Text(Lang.t("লিংক থেকে"))
                                    }
                                    OutlinedButton(
                                        onClick = { showNewScriptDialog = true },
                                        modifier = Modifier.testTag("ext_new_script_button")
                                    ) {
                                        Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(Lang.t("নতুন স্ক্রিপ্ট"))
                                    }
                                }
                            }
                        }
                    }

                    if (userScripts.isEmpty()) {
                        item(key = "empty_scripts") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cs.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_extension),
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = Lang.t("এখনো কোনো ইউজারস্ক্রিপ্ট ইনস্টল করা নেই"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(userScripts, key = { it.id }) { script ->
                            UserScriptCard(
                                script = script,
                                onToggle = { on ->
                                    ExtensionsEngine.toggleUserScript(context, script.id, on)
                                    onExtensionsChanged()
                                },
                                onEdit = { editingScript = script },
                                onDelete = {
                                    ExtensionsEngine.deleteUserScript(context, script.id)
                                    onExtensionsChanged()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInstallUrlDialog) {
        AlertDialog(
            onDismissRequest = { if (!isFetchingUrl) showInstallUrlDialog = false },
            title = { Text(Lang.t("লিংক থেকে ইউজারস্ক্রিপ্ট ইনস্টল")) },
            text = {
                Column {
                    Text(
                        text = Lang.t("সরাসরি .user.js লিংক দিন (যেমন GreasyFork বা GitHub Raw লিংক)।"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = installUrlInput,
                        onValueChange = { installUrlInput = it },
                        placeholder = { Text("https://update.greasyfork.org/scripts/.../script.user.js") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isFetchingUrl && installUrlInput.trim().startsWith("http"),
                    onClick = {
                        val urlStr = installUrlInput.trim()
                        isFetchingUrl = true
                        Thread {
                            var conn: HttpURLConnection? = null
                            try {
                                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 10000
                                    readTimeout = 12000
                                    setRequestProperty("User-Agent", "HyperBrowser/3.0")
                                }
                                val code = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                                val parsed = ExtensionsEngine.parseUserScript(code, urlStr)
                                activity?.runOnUiThread {
                                    isFetchingUrl = false
                                    showInstallUrlDialog = false
                                    ExtensionsEngine.addOrUpdateUserScript(context, parsed)
                                    onExtensionsChanged()
                                    Toast.makeText(context, "${parsed.name} ${Lang.t("ইনস্টল হয়েছে")}", Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: Exception) {
                                activity?.runOnUiThread {
                                    isFetchingUrl = false
                                    Toast.makeText(context, Lang.t("ফাইলটি পড়া যায়নি"), Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                conn?.disconnect()
                            }
                        }.start()
                    }
                ) {
                    Text(if (isFetchingUrl) Lang.t("সংযোগ হচ্ছে…") else Lang.t("ইনস্টল"))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isFetchingUrl,
                    onClick = { showInstallUrlDialog = false }
                ) { Text(Lang.t("বাতিল")) }
            }
        )
    }

    if (showNewScriptDialog || editingScript != null) {
        val current = editingScript
        var rawText by remember(current) {
            mutableStateOf(
                current?.code ?: """
                    // ==UserScript==
                    // @name         My Custom Script
                    // @version      1.0
                    // @description  Custom page helper
                    // @match        *://*/*
                    // @run-at       document-end
                    // ==/UserScript==

                    // Write your JavaScript here
                """.trimIndent()
            )
        }
        AlertDialog(
            onDismissRequest = {
                showNewScriptDialog = false
                editingScript = null
            },
            title = { Text(if (current == null) Lang.t("নতুন স্ক্রিপ্ট") else current.name) },
            text = {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    minLines = 8,
                    maxLines = 14,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (rawText.isBlank()) return@TextButton
                        val parsed = ExtensionsEngine.parseUserScript(rawText, current?.sourceUrl.orEmpty())
                        val toSave = if (current != null) parsed.copy(id = current.id, enabled = current.enabled) else parsed
                        ExtensionsEngine.addOrUpdateUserScript(context, toSave)
                        onExtensionsChanged()
                        showNewScriptDialog = false
                        editingScript = null
                        Toast.makeText(context, Lang.t("সেভ হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(Lang.t("সেভ"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNewScriptDialog = false
                        editingScript = null
                    }
                ) { Text(Lang.t("বাতিল")) }
            }
        )
    }
}

@Composable
private fun AddonCard(
    addon: BuiltInAddon,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) cs.primary.copy(alpha = 0.4f) else cs.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onToggle(!checked) }
            .testTag("addon_card_${addon.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (checked) cs.primaryContainer else cs.surfaceContainerHigh,
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_extension),
                    contentDescription = null,
                    tint = if (checked) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Lang.t(addon.nameBn),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = Lang.t(addon.category),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = Lang.t(addon.descBn),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = checked,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
private fun UserScriptCard(
    script: UserScriptEntry,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (script.enabled) cs.primary.copy(alpha = 0.4f) else cs.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = script.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (script.isChromeContentAddon) cs.tertiaryContainer else cs.primaryContainer
                        ) {
                            Text(
                                text = if (script.isChromeContentAddon) "Web Ext" else "v${script.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (script.isChromeContentAddon) cs.onTertiaryContainer else cs.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (script.author.isNotBlank()) {
                        Text(
                            text = "by ${script.author}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = script.enabled,
                    onCheckedChange = onToggle
                )
            }
            if (script.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = script.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = script.matches.take(3).joinToString(", "),
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = cs.outlineVariant.copy(alpha = 0.4f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) {
                    Text(Lang.t("কোড দেখুন/এডিট"))
                }
                TextButton(onClick = onDelete) {
                    Text(Lang.t("মুছুন"), color = cs.error)
                }
            }
        }
    }
}

@Composable
fun PendingUserScriptInstallDialog(
    pending: PendingScriptInstall,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val s = pending.parsed
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("ইউজারস্ক্রিপ্ট ইনস্টল করবেন?")) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = s.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        Text(
                            text = buildString {
                                append("v${s.version}")
                                if (s.author.isNotBlank()) append(" · by ${s.author}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        if (s.description.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = s.description,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${Lang.t("সাইট")}: ${s.matches.take(3).joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pending.rawCode.take(700) + if (pending.rawCode.length > 700) "\n…" else "",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onInstall,
                modifier = Modifier.testTag("userscript_install_confirm")
            ) {
                Text(Lang.t("ইনস্টল"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Lang.t("বাতিল")) }
        }
    )
}

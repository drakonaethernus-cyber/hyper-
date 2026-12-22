/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ui.passwords

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cryndal.browser.R
import com.cryndal.browser.core.Favicon
import com.cryndal.browser.core.Lang
import com.cryndal.browser.security.Creds
import com.cryndal.browser.security.Lock
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val _langCode by Lang.langFlow.collectAsState()

    var unlocked by remember { mutableStateOf(!Lock.hasLock(context)) }
    var unlockedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var entries by remember { mutableStateOf<List<Creds.Entry>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<Creds.Entry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    var vaultDialogMode by remember { mutableStateOf<String?>(null) } // "backup" or "restore"
    var vaultUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var vaultPass by remember { mutableStateOf("") }
    var pendingSecretAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun reload() {
        entries = Creds.list(context)
    }

    val legacyLockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            unlocked = true
            unlockedAt = System.currentTimeMillis()
            reload()
            pendingSecretAction?.invoke()
        } else if (pendingSecretAction == null) {
            unlocked = false
        }
        pendingSecretAction = null
    }

    fun requestUnlock() {
        if (activity == null) {
            unlocked = true
            reload()
            return
        }
        Lock.run(
            activity = activity,
            onLegacyConfirm = { intent -> legacyLockLauncher.launch(intent) },
            onOk = {
                unlocked = true
                unlockedAt = System.currentTimeMillis()
                reload()
            },
            onCancel = { unlocked = false }
        )
    }

    fun verifyForSecret(action: () -> Unit) {
        if (activity == null || !Lock.hasLock(context)) {
            action()
            return
        }
        pendingSecretAction = action
        Lock.run(
            activity = activity,
            onLegacyConfirm = { intent -> legacyLockLauncher.launch(intent) },
            onOk = {
                unlockedAt = System.currentTimeMillis()
                val act = pendingSecretAction
                pendingSecretAction = null
                act?.invoke()
            },
            onCancel = { pendingSecretAction = null }
        )
    }

    LaunchedEffect(Unit) {
        if (!unlocked) requestUnlock() else reload()
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && unlocked && Lock.hasLock(context)) {
                if (System.currentTimeMillis() - unlockedAt > 60_000L) {
                    unlocked = false
                    requestUnlock()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        Thread {
            try {
                val n = context.contentResolver.openInputStream(uri)?.use {
                    Creds.importChromeCsv(context, it)
                } ?: 0
                activity?.runOnUiThread {
                    reload()
                    Toast.makeText(context, "${Lang.t("পাসওয়ার্ড আনা হয়েছে")} ($n)", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(context, Lang.t("ফাইলটি পড়া যায়নি"), Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            vaultUri = uri
            vaultPass = ""
            vaultDialogMode = "backup"
        }
    }

    val backupOpenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vaultUri = uri
            vaultPass = ""
            vaultDialogMode = "restore"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Lang.t("সংরক্ষিত পাসওয়ার্ড")) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("passwords_back_button")
                    ) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (unlocked) {
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("passwords_more_button")
                            ) {
                                Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.cd_menu))
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(Lang.t("Chrome থেকে পাসওয়ার্ড আনুন")) },
                                    onClick = {
                                        showMoreMenu = false
                                        csvLauncher.launch(arrayOf("text/*", "*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(Lang.t("শুধু পাসওয়ার্ডের ব্যাকআপ")) },
                                    onClick = {
                                        showMoreMenu = false
                                        backupCreateLauncher.launch("hyper-passwords.cryndalpass")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(Lang.t("শুধু পাসওয়ার্ড ফিরিয়ে আনুন")) },
                                    onClick = {
                                        showMoreMenu = false
                                        backupOpenLauncher.launch(arrayOf("*/*"))
                                    }
                                )
                                if (entries.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(Lang.t("সব পাসওয়ার্ড মুছুন"), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showMoreMenu = false
                                            showClearConfirm = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (unlocked) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("passwords_add_fab")
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = Lang.t("নতুন পাসওয়ার্ড"))
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!unlocked) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = Lang.t("পাসওয়ার্ড দেখুন"),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = Lang.t("ফোনের লক দিয়ে যাচাই করুন"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { requestUnlock() },
                        modifier = Modifier.testTag("passwords_unlock_button")
                    ) {
                        Text(Lang.t("ফোনের লক দিয়ে যাচাই করুন"))
                    }
                }
            } else {
                val filtered = remember(entries, search) {
                    val q = search.trim().lowercase(Locale.ROOT)
                    if (q.isEmpty()) entries
                    else entries.filter {
                        it.host.lowercase(Locale.ROOT).contains(q) ||
                            it.user.lowercase(Locale.ROOT).contains(q)
                    }
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = Lang.t("পাসওয়ার্ড শুধু এই ফোনে থাকে। ব্যাকআপ ফাইল পাসফ্রেজ দিয়ে এনক্রিপ্ট থাকে."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        placeholder = { Text(Lang.t("খুঁজুন")) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("passwords_search_input")
                    )

                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = Lang.t("এখনো কোনো পাসওয়ার্ড নেই।\nকোনো সাইটে লগইন করলে ব্রাউজার জিজ্ঞাসা করবে।"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { entry ->
                                CredentialRow(entry = entry, onClick = { selectedEntry = entry })
                            }
                            item { Spacer(Modifier.height(84.dp)) }
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        var showPass by remember(entry.id) { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { selectedEntry = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(entry.host, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))

                Text(Lang.t("ইউজারনেম"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(entry.user.ifEmpty { "—" }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { copyText(context, Lang.t("ইউজারনেম"), entry.user) }) {
                        Icon(painterResource(R.drawable.ic_content_copy), contentDescription = Lang.t("কপি"))
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(Lang.t("পাসওয়ার্ড"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showPass) entry.pass else "•".repeat(entry.pass.length.coerceIn(6, 16)),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    IconButton(onClick = {
                        if (showPass) {
                            showPass = false
                        } else {
                            verifyForSecret { showPass = true }
                        }
                    }) {
                        Icon(
                            painter = painterResource(if (showPass) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                            contentDescription = null
                        )
                    }
                    IconButton(onClick = {
                        verifyForSecret { copyText(context, Lang.t("পাসওয়ার্ড"), entry.pass) }
                    }) {
                        Icon(painterResource(R.drawable.ic_content_copy), contentDescription = Lang.t("কপি"))
                    }
                }

                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = {
                        Creds.remove(context, entry.id)
                        selectedEntry = null
                        reload()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(Lang.t("মুছুন"), color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showAddDialog) {
        var host by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(Lang.t("নতুন পাসওয়ার্ড")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text(Lang.t("সাইট")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text(Lang.t("ইউজারনেম")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text(Lang.t("পাসওয়ার্ড")) },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(painterResource(if (showPass) R.drawable.ic_visibility_off else R.drawable.ic_visibility), contentDescription = null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (host.trim().isEmpty() || pass.isEmpty()) {
                            Toast.makeText(context, Lang.t("সব ঘর পূরণ করুন"), Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        Creds.save(context, host.trim(), user.trim(), pass)
                        showAddDialog = false
                        reload()
                        Toast.makeText(context, Lang.t("পাসওয়ার্ড সেভ হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                ) { Text(Lang.t("সেভ")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(Lang.t("বাতিল")) }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(Lang.t("সব পাসওয়ার্ড মুছুন")) },
            text = { Text(Lang.t("এটা ফিরিয়ে আনা যাবে না।")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        Creds.clear(context)
                        showClearConfirm = false
                        reload()
                        Toast.makeText(context, Lang.t("মুছে ফেলা হয়েছে"), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(Lang.t("মুছুন"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(Lang.t("না")) }
            }
        )
    }

    if (vaultDialogMode != null && vaultUri != null) {
        val mode = vaultDialogMode!!
        val uri = vaultUri!!
        AlertDialog(
            onDismissRequest = { vaultDialogMode = null },
            title = { Text(if (mode == "backup") Lang.t("শুধু পাসওয়ার্ডের ব্যাকআপ") else Lang.t("শুধু পাসওয়ার্ড ফিরিয়ে আনুন")) },
            text = {
                OutlinedTextField(
                    value = vaultPass,
                    onValueChange = { vaultPass = it },
                    label = { Text(Lang.t("পাসফ্রেজ (কমপক্ষে ৪ অক্ষর)")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (vaultPass.length < 4) {
                            Toast.makeText(context, Lang.t("কমপক্ষে ৪ অক্ষর লিখুন"), Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        vaultDialogMode = null
                        Thread {
                            try {
                                if (mode == "backup") {
                                    context.contentResolver.openOutputStream(uri)?.use { out ->
                                        Creds.backup(context, out, vaultPass)
                                    }
                                    activity?.runOnUiThread {
                                        Toast.makeText(context, Lang.t("ব্যাকআপ সেভ হয়েছে"), Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    val n = context.contentResolver.openInputStream(uri)?.use { input ->
                                        Creds.restore(context, input, vaultPass)
                                    } ?: 0
                                    activity?.runOnUiThread {
                                        reload()
                                        Toast.makeText(context, "${Lang.t("পাসওয়ার্ড ফিরে এসেছে")} ($n)", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } catch (_: Exception) {
                                activity?.runOnUiThread {
                                    Toast.makeText(context, Lang.t("পাসফ্রেজ ভুল বা ফাইলটি পড়া যায়নি"), Toast.LENGTH_LONG).show()
                                }
                            }
                        }.start()
                    }
                ) { Text(Lang.t("ঠিক আছে")) }
            },
            dismissButton = {
                TextButton(onClick = { vaultDialogMode = null }) { Text(Lang.t("বাতিল")) }
            }
        )
    }
}

@Composable
private fun CredentialRow(
    entry: Creds.Entry,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var favicon by remember(entry.host) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry.host) {
        favicon = Favicon.load(context, "https://${entry.host}")
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                val bm = favicon
                if (bm != null) {
                    Image(
                        bitmap = bm.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = entry.host.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.host,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.user.ifEmpty { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, Lang.t("কপি হয়েছে"), Toast.LENGTH_SHORT).show()
}

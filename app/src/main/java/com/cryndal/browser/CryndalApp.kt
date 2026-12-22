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

package com.cryndal.browser

import android.app.Application
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.Trace
import com.cryndal.browser.security.Backup

class HyperApp : Application() {

    // Backup automático semanal/mensal: roda ao abrir o app quando vence,
    // grava arquivo criptografado com a senha do usuário e guarda os 4
    // mais recentes na pasta de backups do app.
    private fun runAutoBackupIfDue() {
        try {
            val prefs = PrefsStore.prefs(this)
            val periodDays = prefs.getInt("auto_backup_period_days", 0)
            if (periodDays <= 0) return
            val pass = prefs.getString("auto_backup_pass", "").orEmpty()
            if (pass.length < 6) return
            val last = prefs.getLong("auto_backup_last_at", 0L)
            val now = System.currentTimeMillis()
            if (now - last < periodDays * 86_400_000L) return
            val dir = java.io.File(getExternalFilesDir(null), "backups").apply { mkdirs() }
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
                .format(java.util.Date(now))
            val file = java.io.File(dir, "hyper-auto-$stamp.backup")
            java.io.FileOutputStream(file).use { out -> Backup.save(this, out, pass) }
            prefs.edit().putLong("auto_backup_last_at", now).apply()
            dir.listFiles { f -> f.name.startsWith("hyper-auto-") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(4)
                ?.forEach { it.delete() }
        } catch (_: Throwable) {
        }
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        PrefsStore.migrateLegacyData(this)
        Backup.applyPendingWebViewRestore(this)
        Trace.init(this)
        Lang.init(this, PrefsStore.prefs(this))
        Thread { AdBlock.init(this) }.start()
        Thread { runAutoBackupIfDue() }.start()
    }
}

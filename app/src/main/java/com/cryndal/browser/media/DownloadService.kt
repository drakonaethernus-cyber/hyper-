/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore

class DownloadService : Service() {

    companion object {
        const val ACTION_START_OR_SYNC = "com.cryndal.browser.download.START_OR_SYNC"
        const val ACTION_PAUSE_RESUME = "com.cryndal.browser.download.PAUSE_RESUME"
        const val ACTION_CANCEL = "com.cryndal.browser.download.CANCEL"
        const val ACTION_STOP_DETACH = "com.cryndal.browser.download.STOP_DETACH"
        const val ACTION_STOP_REMOVE = "com.cryndal.browser.download.STOP_REMOVE"
        const val EXTRA_TASK_ID = "task_id"

        @Volatile
        private var running = false

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, DownloadService::class.java).apply {
                action = ACTION_START_OR_SYNC
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (e: Throwable) {
                // Sem cair para startService: serviço iniciado em segundo
                // plano sem promoção derruba o app. O download continua na
                // thread própria, só sem o serviço em primeiro plano.
                CrashLog.record(appCtx, "download-servico-inicio", e)
            }
        }

        fun sync(context: Context, keepNotification: Boolean) {
            val appCtx = context.applicationContext
            if (Downloader.activeCount() > 0) {
                val primary = Downloader.primaryTask()
                if (primary != null && running) {
                    Notify.postProgress(appCtx, primary)
                } else {
                    start(appCtx)
                }
                return
            }
            if (!running) return
            val intent = Intent(appCtx, DownloadService::class.java).apply {
                action = if (keepNotification) ACTION_STOP_DETACH else ACTION_STOP_REMOVE
            }
            try {
                appCtx.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun pauseResumeIntent(context: Context, taskId: String): Intent =
            Intent(context.applicationContext, DownloadService::class.java).apply {
                action = ACTION_PAUSE_RESUME
                putExtra(EXTRA_TASK_ID, taskId)
            }

        fun cancelIntent(context: Context, taskId: String): Intent =
            Intent(context.applicationContext, DownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Lang.init(this, PrefsStore.prefs(this))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Lang.init(this, PrefsStore.prefs(this))
        val action = intent?.action
        val taskId = intent?.getStringExtra(EXTRA_TASK_ID).orEmpty()

        when (action) {
            ACTION_PAUSE_RESUME -> {
                if (taskId.isNotEmpty()) {
                    Downloader.togglePause(this, taskId)
                }
            }
            ACTION_CANCEL -> {
                if (taskId.isNotEmpty()) {
                    Downloader.cancel(this, taskId)
                }
            }
        }

        val activeTask = Downloader.primaryTask()
        if (activeTask != null) {
            val promoted = try {
                promoteForeground(Notify.buildProgressNotification(this, activeTask))
            } catch (e: Throwable) {
                CrashLog.record(this, "download-servico-notificacao", e)
                false
            }
            if (!promoted) {
                // Serviço iniciado como primeiro plano que não promove
                // derruba o processo inteiro. Encerra o serviço; a thread
                // do download segue sem ele.
                running = false
                stopSelf()
                return START_NOT_STICKY
            }
            running = true
            return START_STICKY
        }

        if (!running) {
            try {
                promoteForeground(Notify.buildIdleNotification(this))
            } catch (e: Throwable) {
                CrashLog.record(this, "download-servico-ocioso", e)
            }
        }
        val detach = action == ACTION_STOP_DETACH
        ServiceCompat.stopForeground(
            this,
            if (detach) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE
        )
        running = false
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun promoteForeground(notification: Notification): Boolean {
        val type = if (Build.VERSION.SDK_INT >= 29) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(this, Notify.ID, notification, type)
            true
        } catch (e: Throwable) {
            CrashLog.record(this, "download-servico-promocao", e)
            try {
                startForeground(Notify.ID, notification)
                true
            } catch (e2: Throwable) {
                CrashLog.record(this, "download-servico-promocao", e2)
                false
            }
        }
    }
}

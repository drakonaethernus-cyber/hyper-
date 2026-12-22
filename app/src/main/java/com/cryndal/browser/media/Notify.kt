/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.cryndal.browser.MainActivity
import com.cryndal.browser.R
import com.cryndal.browser.core.Lang
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object Notify {
    private const val CHANNEL = "downloads"
    private const val WEB_CHANNEL = "web_sites"
    const val ID = 7401
    const val ACTION_OPEN_WEB_NOTIFICATION = "com.cryndal.browser.OPEN_WEB_NOTIFICATION"
    const val EXTRA_WEB_NOTIF_URL = "com.cryndal.browser.EXTRA_WEB_NOTIF_URL"

    private val webNotifIds = ConcurrentHashMap<String, Int>()

    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return try {
            context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            true
        }
    }

    fun start(context: Context, task: Downloader.Task) {
        postProgress(context, task)
    }

    fun tick(context: Context, task: Downloader.Task) {
        val p = task.percent()
        val phase = task.phase
        val paused = task.paused
        if (p == task.notified && phase == task.notifiedPhase && paused == task.notifiedPaused) return
        task.notified = p
        task.notifiedPhase = phase
        task.notifiedPaused = paused
        postProgress(context, task)
    }

    fun postProgress(context: Context, task: Downloader.Task) {
        if (!allowed(context)) return
        try {
            val nm = manager(context) ?: return
            nm.notify(ID, buildProgressNotification(context, task))
        } catch (_: Exception) {
        }
    }

    fun done(context: Context, task: Downloader.Task, uri: Uri?, mime: String?) {
        finish(context, task.name, Lang.t("ডাউনলোড সম্পন্ন"), uri, mime)
        DownloadService.sync(context, keepNotification = false)
    }

    fun fail(context: Context, name: String, why: String?) {
        val suffix = if (why.isNullOrEmpty()) "" else " · $why"
        finish(context, name, Lang.t("ডাউনলোড হয়নি") + suffix, null, null)
        DownloadService.sync(context, keepNotification = false)
    }

    fun cancel(context: Context) {
        try {
            manager(context)?.cancel(ID)
        } catch (_: Exception) {
        }
        DownloadService.sync(context, keepNotification = false)
    }

    fun postWebNotification(
        context: Context,
        jsId: String,
        originHost: String,
        pageUrl: String,
        title: String,
        body: String,
        tag: String
    ): Boolean {
        if (!allowed(context)) return false
        return try {
            val nm = webManager(context) ?: return false
            val notifId = if (tag.isNotEmpty()) {
                9000 + (abs("$originHost|$tag".hashCode()) % 40000)
            } else {
                9000 + (abs("$originHost|$jsId|${System.nanoTime()}".hashCode()) % 40000)
            }
            webNotifIds["$originHost|$jsId"] = notifId

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_WEB_NOTIFICATION
                putExtra(EXTRA_WEB_NOTIF_URL, pageUrl)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            @Suppress("DEPRECATION")
            val b = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(context, WEB_CHANNEL)
            } else {
                Notification.Builder(context).setPriority(Notification.PRIORITY_DEFAULT)
            }
            val cleanTitle = title.trim().ifEmpty { originHost.ifEmpty { "Hyper" } }
            val cleanBody = body.trim()
            b.setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(cleanTitle)
                .setAutoCancel(true)
                .setContentIntent(pi)
            if (originHost.isNotEmpty()) {
                b.setSubText(originHost)
            }
            if (cleanBody.isNotEmpty()) {
                b.setContentText(cleanBody)
                b.setStyle(Notification.BigTextStyle().bigText(cleanBody))
            } else if (originHost.isNotEmpty()) {
                b.setContentText(originHost)
            }
            nm.notify(notifId, b.build())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun cancelWebNotification(context: Context, originHost: String, jsId: String) {
        val notifId = webNotifIds.remove("$originHost|$jsId") ?: return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notifId)
        } catch (_: Exception) {
        }
    }

    fun buildIdleNotification(context: Context): Notification {
        manager(context)
        return builder(context)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Hyper")
            .setContentText(Lang.t("ডাউনলোড"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()
    }

    @Suppress("DEPRECATION")
    fun buildProgressNotification(context: Context, task: Downloader.Task): Notification {
        manager(context)
        val count = Downloader.activeCount()
        val percent = if (task.total > 0) task.percent() else -1
        val title = if (count > 1) "${task.name} (+${count - 1})" else task.name

        val sizeProgress = if (task.total > 0) {
            "${Downloader.sizeText(task.done)} / ${Downloader.sizeText(task.total)}"
        } else if (task.done > 0) {
            Downloader.sizeText(task.done)
        } else {
            ""
        }
        val speedPart = if (!task.paused && task.speed > 0) " · ${Downloader.sizeText(task.speed)}/s" else ""
        val etaPart = if (!task.paused && task.etaText().isNotEmpty()) " · ${task.etaText()}" else ""

        val content = when {
            task.paused -> buildString {
                append(Lang.t("বিরতি দেওয়া হয়েছে"))
                if (percent >= 0) append(" · $percent%")
                if (sizeProgress.isNotEmpty()) append(" · $sizeProgress")
            }
            percent >= 0 -> buildString {
                append("$percent%")
                if (sizeProgress.isNotEmpty()) append(" · $sizeProgress")
                append(speedPart)
                append(etaPart)
            }
            else -> buildString {
                append(task.phase.ifEmpty { Lang.t("চলছে") })
                if (sizeProgress.isNotEmpty()) append(" · $sizeProgress")
                append(speedPart)
            }
        }

        val pauseLabel = if (task.paused) Lang.t("চালিয়ে যান") else Lang.t("বিরতি")
        val pauseIcon = if (task.paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        val pausePi = serviceActionPendingIntent(
            context = context,
            requestCode = 101,
            intent = DownloadService.pauseResumeIntent(context, task.id)
        )
        val cancelPi = serviceActionPendingIntent(
            context = context,
            requestCode = 102,
            intent = DownloadService.cancelIntent(context, task.id)
        )

        return builder(context)
            .setSmallIcon(
                if (task.paused) android.R.drawable.ic_media_pause else android.R.drawable.stat_sys_download
            )
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setProgress(100, percent.coerceAtLeast(0), !task.paused && percent < 0)
            .setContentIntent(openIntent(context))
            .addAction(pauseIcon, pauseLabel, pausePi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("বাতিল"), cancelPi)
            .build()
    }

    private fun finish(context: Context, name: String, text: String, uri: Uri?, mime: String?) {
        if (!allowed(context)) return
        try {
            val nm = manager(context) ?: return
            if (Downloader.activeCount() == 0) {
                nm.cancel(ID)
            }
            val doneId = 7500 + (abs(name.hashCode()) % 400)
            val b = builder(context)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(name)
                .setContentText(text)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent(context))
            if (uri != null) {
                try {
                    val view = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, if (mime.isNullOrEmpty()) "*/*" else mime)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val pi = PendingIntent.getActivity(
                        context,
                        doneId,
                        view,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    @Suppress("DEPRECATION")
                    b.addAction(android.R.drawable.ic_menu_view, Lang.t("ওপেন"), pi)
                } catch (_: Exception) {
                }
            }
            nm.notify(doneId, b.build())
        } catch (_: Exception) {
        }
    }

    private fun serviceActionPendingIntent(
        context: Context,
        requestCode: Int,
        intent: Intent
    ): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= 26) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }

    private fun manager(context: Context): NotificationManager? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
        return nm
    }

    private fun webManager(context: Context): NotificationManager? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(
                WEB_CHANNEL,
                Lang.t("ওয়েবসাইট নোটিফিকেশন"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setShowBadge(true)
            }
            nm.createNotificationChannel(ch)
        }
        return nm
    }

    @Suppress("DEPRECATION")
    private fun builder(context: Context): Notification.Builder {
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL)
        } else {
            Notification.Builder(context).setPriority(Notification.PRIORITY_LOW)
        }
    }

    private fun openIntent(context: Context): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            context,
            0,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

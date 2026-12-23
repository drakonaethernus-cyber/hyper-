/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.core

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro local da última falha, para diagnóstico por print.
 * Sem dados pessoais: sem URL, sem cookie, sem token, sem caminho de
 * arquivo do usuário. Só versão, Android, thread, exceção e quadros
 * do próprio app.
 */
object CrashLog {
    private const val FILE_NAME = "hyper-crash.txt"
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(appCtx, "crash", thread, error)
            } catch (_: Throwable) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    fun record(context: Context, tag: String, error: Throwable) {
        record(context, tag, Thread.currentThread(), error)
    }

    fun record(context: Context, tag: String, thread: Thread, error: Throwable) {
        try {
            val appCtx = context.applicationContext
            val version = try {
                val info = appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
                "${info.versionName} (${info.longVersionCode})"
            } catch (_: Throwable) {
                "?"
            }
            val text = buildString {
                appendLine("Hyper $version")
                appendLine("Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT}")
                appendLine(
                    "Data: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                )
                appendLine("Tipo: $tag")
                appendLine("Thread: ${thread.name}")
                var current: Throwable? = error
                var depth = 0
                while (current != null && depth < 3) {
                    if (depth > 0) appendLine("Causa:")
                    appendLine("${current.javaClass.name}: ${sanitize(current.message)}")
                    val frames = current.stackTrace
                        .filter { it.className.startsWith("com.cryndal.browser") }
                        .take(14)
                    val shown = if (frames.isNotEmpty()) frames else current.stackTrace.take(8).toList()
                    for (frame in shown) {
                        appendLine(
                            "  ${frame.className.substringAfterLast('.')}.${frame.methodName}" +
                                " (${frame.fileName ?: "?"}:${frame.lineNumber})"
                        )
                    }
                    current = current.cause
                    depth++
                }
            }
            // Historico: registro novo no topo, antigos embaixo, com teto.
            // Crash nativo nao registra nada, entao o ultimo passo gravado
            // antes dele continua visivel em vez de um erro velho travado.
            val file = File(appCtx.filesDir, FILE_NAME)
            val previous = try {
                if (file.exists()) file.readText(Charsets.UTF_8) else ""
            } catch (_: Throwable) {
                ""
            }
            val combined = (text + "\n-----\n" + previous).take(60000)
            val tmp = File(appCtx.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(combined, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(combined, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    fun recordDetails(context: Context, tag: String, details: String, error: Throwable) {
        val wrapped = IllegalStateException(sanitize(details))
        wrapped.initCause(error)
        record(context, tag, Thread.currentThread(), wrapped)
    }

    fun recordMessage(context: Context, tag: String, message: String) {
        record(context, tag, Thread.currentThread(), IllegalStateException(sanitize(message)))
    }

    fun read(context: Context): String? {
        return try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (!file.exists() || file.length() == 0L) null
            else file.readText(Charsets.UTF_8).take(60000)
        } catch (_: Throwable) {
            null
        }
    }

    fun clear(context: Context) {
        try {
            File(context.applicationContext.filesDir, FILE_NAME).delete()
        } catch (_: Throwable) {
        }
    }

    private fun sanitize(message: String?): String {
        if (message.isNullOrBlank()) return "(sem mensagem)"
        var out = message
        out = out.replace(Regex("https?://\\S+"), "[endereço removido]")
        out = out.replace(Regex("(?i)(token|cookie|senha|password|authorization)\\s*[:=]\\s*\\S+"), "$1=[removido]")
        out = out.replace(Regex("/storage/\\S+"), "[caminho removido]")
        out = out.replace(Regex("/data/\\S+"), "[caminho removido]")
        return out.take(2000)
    }
}

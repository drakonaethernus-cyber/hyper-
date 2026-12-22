/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.PrefsStore

/**
 * Pasta de download escolhida no gerenciador de arquivos do sistema
 * (OpenDocumentTree). Guardada como "tree:<uri>" na mesma preferência
 * das pastas pré-definidas, com permissão persistente de leitura e
 * escrita para continuar valendo depois de fechar o app.
 */
object DownloadFolder {
    private const val PREFIX = "tree:"
    const val KEY_LABEL = "download_folder_label"

    fun isTree(folder: String?): Boolean = folder?.startsWith(PREFIX) == true

    fun encode(uri: Uri): String = PREFIX + uri.toString()

    fun decode(folder: String?): Uri? {
        if (!isTree(folder)) return null
        return try {
            Uri.parse(folder!!.removePrefix(PREFIX))
        } catch (_: Throwable) {
            null
        }
    }

    /** Pastas pré-definidas antigas com nome Hyper não existem mais. */
    fun normalize(folder: String?): String = when (folder) {
        "Download/Hyper", "Downloads/Hyper", "Pictures/Hyper", "Imagens/Hyper", "Movies/Hyper", "Vídeos/Hyper", null, "" -> "Download"
        else -> folder
    }

    fun label(context: Context, folder: String?): String {
        return when (val f = normalize(folder)) {
            "Download" -> "Downloads"
            else -> if (isTree(f)) {
                PrefsStore.prefs(context).getString(KEY_LABEL, null)
                    ?.takeIf { it.isNotBlank() }
                    ?: treeName(context, decode(f))
                    ?: "Pasta escolhida"
            } else {
                f
            }
        }
    }

    fun treeName(context: Context, treeUri: Uri?): String? {
        if (treeUri == null) return null
        return try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            } ?: Uri.decode(treeUri.lastPathSegment.orEmpty())
                .substringAfterLast(':')
                .substringAfterLast('/')
                .takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    /** Guarda a opção selecionada como preferência, sem voltar para pasta antiga. */
    fun rememberValue(context: Context, folder: String): String {
        val value = normalize(folder)
        try {
            PrefsStore.prefs(context.applicationContext).edit()
                .putString("download_folder", value)
                .apply()
        } catch (e: Throwable) {
            CrashLog.record(context.applicationContext, "download-pasta-guardar", e)
        }
        return value
    }

    /** Guarda a pasta escolhida como padrão e mantém a permissão. */
    fun remember(context: Context, treeUri: Uri): String {
        val appCtx = context.applicationContext
        try {
            appCtx.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Throwable) {
            CrashLog.record(appCtx, "download-pasta-permissao", e)
        }
        val value = encode(treeUri)
        val name = treeName(appCtx, treeUri) ?: "Pasta escolhida"
        try {
            PrefsStore.prefs(appCtx).edit()
                .putString("download_folder", value)
                .putString(KEY_LABEL, name)
                .apply()
        } catch (e: Throwable) {
            CrashLog.record(appCtx, "download-pasta-guardar", e)
        }
        return value
    }
}

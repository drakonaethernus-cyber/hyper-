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
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pasta de download escolhida no gerenciador de arquivos do sistema
 * (OpenDocumentTree). Guardada como "tree:<uri>" na mesma preferência
 * das pastas pré-definidas, com permissão persistente de leitura e
 * escrita para continuar valendo depois de fechar o app.
 */
object DownloadFolder {
    private const val PREFIX = "tree:"
    const val SYSTEM_DOWNLOADS = "system:downloads"
    const val SYSTEM_DOWNLOADS_LABEL = "Downloads do sistema"
    const val KEY_LABEL = "download_folder_label"
    private const val KEY_FAVORITES = "download_folder_favorites"
    private const val MAX_FAVORITES = 3

    data class Favorite(val folder: String, val label: String)

    fun isTree(folder: String?): Boolean = folder?.startsWith(PREFIX) == true

    fun isSystemDownloads(folder: String?): Boolean = folder == SYSTEM_DOWNLOADS

    fun encode(uri: Uri): String = PREFIX + uri.toString()

    fun decode(folder: String?): Uri? {
        if (!isTree(folder)) return null
        return try {
            Uri.parse(folder!!.removePrefix(PREFIX))
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Sem pasta predefinida automática: só vale destino escolhido pelo
     * usuário, seja pasta do gerenciador ou Downloads do sistema.
     * Valores antigos como Download/Downloads/Hyper viram nenhuma pasta.
     */
    fun normalize(folder: String?): String = when {
        isSystemDownloads(folder) -> SYSTEM_DOWNLOADS
        isTree(folder) && decode(folder) != null -> folder!!
        else -> ""
    }

    fun current(context: Context): String =
        normalize(PrefsStore.prefs(context.applicationContext).getString("download_folder", null))

    fun hasChosen(folder: String?): Boolean = normalize(folder).isNotEmpty()

    fun hasWritePermission(context: Context, folder: String?): Boolean {
        if (isSystemDownloads(folder)) return true
        val treeUri = decode(folder) ?: return false
        return context.applicationContext.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isWritePermission
        }
    }

    fun label(context: Context, folder: String?): String {
        val f = normalize(folder)
        if (f.isEmpty()) return "Nenhuma pasta escolhida"
        if (isSystemDownloads(f)) return SYSTEM_DOWNLOADS_LABEL
        return favorites(context).firstOrNull { it.folder == f }?.label
            ?.takeIf { it.isNotBlank() }
            ?: treeName(context, decode(f))
            ?: "Pasta escolhida"
    }

    /** Favoritas em fila: máximo 3, a mais antiga sai quando entra outra. */
    fun favorites(context: Context): List<Favorite> {
        val prefs = PrefsStore.prefs(context.applicationContext)
        val raw = prefs.getString(KEY_FAVORITES, null)
        val parsed = mutableListOf<Favorite>()
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val folder = normalize(item.optString("folder"))
                    if (isTree(folder) && parsed.none { it.folder == folder }) {
                        parsed += Favorite(
                            folder,
                            item.optString("label").takeIf { it.isNotBlank() }
                                ?: treeName(context, decode(folder))
                                ?: "Pasta escolhida"
                        )
                    }
                }
            } catch (e: Throwable) {
                CrashLog.record(context.applicationContext, "download-favoritas-ler", e)
            }
        }
        if (parsed.isEmpty()) {
            val current = current(context)
            if (isTree(current)) {
                parsed += Favorite(
                    current,
                    prefs.getString(KEY_LABEL, null)?.takeIf { it.isNotBlank() }
                        ?: treeName(context, decode(current))
                        ?: "Pasta escolhida"
                )
            }
        }
        return parsed.takeLast(MAX_FAVORITES)
    }

    private fun saveFavorites(context: Context, favorites: List<Favorite>) {
        val array = JSONArray()
        favorites.takeLast(MAX_FAVORITES).forEach { favorite ->
            array.put(
                JSONObject()
                    .put("folder", favorite.folder)
                    .put("label", favorite.label)
            )
        }
        PrefsStore.prefs(context.applicationContext).edit()
            .putString(KEY_FAVORITES, array.toString())
            .apply()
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

    /** Última pasta usada vira preferência; favorita existente não muda de lugar na fila. */
    fun rememberValue(context: Context, folder: String): String {
        val value = normalize(folder)
        try {
            val edit = PrefsStore.prefs(context.applicationContext).edit()
            if (value.isEmpty()) {
                edit.remove("download_folder").remove(KEY_LABEL)
            } else {
                edit.putString("download_folder", value)
                    .putString(KEY_LABEL, label(context, value))
            }
            edit.apply()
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
            val queue = favorites(appCtx).toMutableList()
            if (queue.none { it.folder == value }) {
                queue += Favorite(value, name)
                while (queue.size > MAX_FAVORITES) queue.removeAt(0)
                saveFavorites(appCtx, queue)
            }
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

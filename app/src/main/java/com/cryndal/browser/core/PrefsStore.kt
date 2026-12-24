/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DownloadRecord(
    val name: String,
    val uri: String,
    val mime: String,
    val size: Long,
    val timestamp: Long,
    val sourceUrl: String = "",
    // Página de onde o download saiu ("Visitar o site"). Registros antigos
    // não têm; fica vazio e a opção some do menu.
    val pageUrl: String = ""
)

object PrefsStore {
    const val PREFS_NAME = "cryndal_browser"
    const val KEY_DOWNLOADS = "downloads"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Hyper data schema. The previous Hyper base (EinkBro) used the same
    // applicationId, so updating over it kept its data directory: default
    // shared preferences, the einkbro_db Room database, hyper_* preference
    // files and the WebView profile. The new base reads none of those
    // formats. On the first open with schema < 1 we deliberately discard
    // exactly those legacy artifacts, once, and record the schema. Data
    // created by the new base (this preferences file) is never touched,
    // and the WebView profile is only discarded when legacy markers are
    // present and no new-base data exists yet (a true base-change update).
    private const val KEY_SCHEMA = "hyper_schema_version"
    private const val SCHEMA_VERSION = 1

    fun migrateLegacyData(context: Context) {
        val p = prefs(context)
        if (p.getInt(KEY_SCHEMA, 0) >= SCHEMA_VERSION) return
        val dataDir = context.dataDir
        val prefsDir = File(dataDir, "shared_prefs")
        val legacyPrefs = listOf(
            "${context.packageName}_preferences.xml",
            "hyper_downloads.xml", "hyper_drive_sync.xml",
            "hyper_room.xml", "hyper_web_cleaner.xml", "hyper_home.xml"
        ).map { File(prefsDir, it) }.filter { it.exists() }
        val legacyDb = listOf("einkbro_db", "einkbro_db-wal", "einkbro_db-shm", "einkbro_db-journal")
            .map { File(File(dataDir, "databases"), it) }.filter { it.exists() }
        val hasLegacy = legacyPrefs.isNotEmpty() || legacyDb.isNotEmpty()
        val hasNewBaseData = p.all.isNotEmpty()
        legacyPrefs.forEach { it.delete() }
        legacyDb.forEach { it.delete() }
        if (hasLegacy && !hasNewBaseData) {
            File(dataDir, "app_webview").deleteRecursively()
            File(dataDir, "cache").deleteRecursively()
        }
        p.edit().putInt(KEY_SCHEMA, SCHEMA_VERSION).apply()
    }

    private val _records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    fun refreshDownloads(context: Context) {
        _records.value = loadDownloads(context)
    }

    fun loadDownloads(context: Context): List<DownloadRecord> {
        val out = mutableListOf<DownloadRecord>()
        try {
            val raw = prefs(context).getString(KEY_DOWNLOADS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    DownloadRecord(
                        name = o.optString("n", "file"),
                        uri = o.optString("u", ""),
                        mime = o.optString("m", ""),
                        size = o.optLong("s", 0L),
                        timestamp = o.optLong("t", 0L),
                        sourceUrl = o.optString("src", ""),
                        pageUrl = o.optString("page", "")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun addDownloadRecord(
        context: Context,
        name: String,
        uri: String,
        mime: String?,
        size: Long,
        sourceUrl: String = "",
        pageUrl: String = ""
    ) {
        try {
            val p = prefs(context)
            val arr = JSONArray(p.getString(KEY_DOWNLOADS, "[]") ?: "[]")
            val entry = JSONObject().apply {
                put("n", name)
                put("u", uri)
                put("m", mime ?: "")
                put("s", size)
                put("t", System.currentTimeMillis())
                if (sourceUrl.isNotEmpty()) put("src", sourceUrl)
                if (pageUrl.isNotEmpty()) put("page", pageUrl)
            }
            val next = JSONArray()
            next.put(entry)
            var i = 0
            while (i < arr.length() && i < 99) {
                next.put(arr.get(i))
                i++
            }
            p.edit().putString(KEY_DOWNLOADS, next.toString()).apply()
            refreshDownloads(context)
        } catch (_: Exception) {
        }
    }

    fun removeDownloadRecord(context: Context, record: DownloadRecord) {
        try {
            val p = prefs(context)
            val arr = JSONArray(p.getString(KEY_DOWNLOADS, "[]") ?: "[]")
            val next = JSONArray()
            var removed = false
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val matches = !removed &&
                    o.optLong("t", -1L) == record.timestamp &&
                    o.optString("u", "") == record.uri
                if (matches) {
                    removed = true
                    continue
                }
                next.put(o)
            }
            p.edit().putString(KEY_DOWNLOADS, next.toString()).apply()
            refreshDownloads(context)
        } catch (_: Exception) {
        }
    }

    /** Atualiza nome/uri de um registro (renomear arquivo). */
    fun updateDownloadRecord(context: Context, record: DownloadRecord, newName: String, newUri: String) {
        try {
            val p = prefs(context)
            val arr = JSONArray(p.getString(KEY_DOWNLOADS, "[]") ?: "[]")
            var done = false
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (!done && o.optLong("t", -1L) == record.timestamp && o.optString("u", "") == record.uri) {
                    o.put("n", newName)
                    o.put("u", newUri)
                    done = true
                }
            }
            if (done) {
                p.edit().putString(KEY_DOWNLOADS, arr.toString()).apply()
                refreshDownloads(context)
            }
        } catch (_: Exception) {
        }
    }

    fun clearDownloads(context: Context) {
        prefs(context).edit().remove(KEY_DOWNLOADS).apply()
        _records.value = emptyList()
    }
}

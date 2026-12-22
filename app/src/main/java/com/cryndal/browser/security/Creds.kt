/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.security

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Creds {
    private const val PREFS = "cryndal_vault"
    private const val KEY = "entries"
    private const val BLOB = "blob"
    private const val BLOB_TAG = "v1:"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KS_ALIAS = "cryndal_vault_key"
    private const val MAX_ENTRIES = 2000
    private const val PBKDF2_ITER = 120000
    private const val PBKDF2_ITER_V2 = 210000
    private const val PBKDF2_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val SALT_BYTES = 16

    data class Entry(
        var id: String = "",
        var host: String = "",
        var user: String = "",
        var pass: String = "",
        var updated: Long = 0L
    )

    fun hostOf(url: String?): String? {
        if (url == null) return null
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val u = URL(trimmed)
            val proto = u.protocol
            if (!"http".equals(proto, ignoreCase = true) && !"https".equals(proto, ignoreCase = true)) {
                return null
            }
            val h = u.host
            if (h.isNullOrEmpty()) null else normalize(h)
        } catch (_: Exception) {
            null
        }
    }

    private fun normalize(rawHost: String?): String? {
        if (rawHost == null) return null
        var host: String = rawHost
        val scheme = host.indexOf("://")
        if (scheme >= 0) host = host.substring(scheme + 3)
        for (i in host.indices) {
            val ch = host[i]
            if (ch == '/' || ch == '?' || ch == '#') {
                host = host.substring(0, i)
                break
            }
        }
        if ('[' !in host) {
            val port = host.lastIndexOf(':')
            if (port >= 0) {
                val p = host.substring(port + 1)
                if (p == "80" || p == "443") host = host.substring(0, port)
            }
        }
        host = host.trim().lowercase(Locale.ROOT)
        if (host.startsWith("www.")) host = host.substring(4)
        return host.ifEmpty { null }
    }

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun vaultKey(): SecretKey? {
        if (Build.VERSION.SDK_INT < 23) return null
        val ks = KeyStore.getInstance(KEYSTORE)
        ks.load(null)
        if (ks.containsAlias(KS_ALIAS)) {
            val entry = ks.getEntry(KS_ALIAS, null)
            if (entry is KeyStore.SecretKeyEntry) {
                return entry.secretKey
            }
        }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        kg.init(
            KeyGenParameterSpec.Builder(
                KS_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    private fun seal(plain: String): String? {
        return try {
            val key = vaultKey() ?: return null
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key)
            val iv = c.iv
            val ct = c.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
            val out = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(ct, 0, out, iv.size, ct.size)
            BLOB_TAG + Base64.encodeToString(out, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    private fun unseal(blob: String?): String? {
        if (blob == null || !blob.startsWith(BLOB_TAG)) return null
        return try {
            val key = vaultKey() ?: return null
            val all = Base64.decode(blob.substring(BLOB_TAG.length), Base64.NO_WRAP)
            if (all.size < 13) return null
            val iv = all.copyOfRange(0, 12)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val pt = c.doFinal(all, 12, all.size - 12)
            String(pt, StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parse(json: String?): MutableList<Entry> {
        val out = mutableListOf<Entry>()
        if (json.isNullOrEmpty()) return out
        try {
            val o = JSONTokener(json).nextValue() as? JSONArray ?: return out
            for (i in 0 until o.length()) {
                val ob = o.optJSONObject(i) ?: continue
                val h = ob.optString("h", "")
                val u = ob.optString("u", "")
                out.add(
                    Entry(
                        id = "$h|$u",
                        host = h,
                        user = u,
                        pass = ob.optString("p", ""),
                        updated = ob.optLong("t", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun read(c: Context): MutableList<Entry> {
        val p = prefs(c)
        val blob = p.getString(BLOB, null)
        if (!blob.isNullOrEmpty()) {
            val json = unseal(blob)
            if (json != null) return parse(json)
        }
        val plain = p.getString(KEY, null)
        if (!plain.isNullOrEmpty()) {
            val out = parse(plain)
            if (out.isNotEmpty()) write(c, out) else p.edit().remove(KEY).apply()
            return out
        }
        return mutableListOf()
    }

    fun isEncrypted(c: Context): Boolean {
        val blob = prefs(c).getString(BLOB, null)
        return blob != null && blob.startsWith(BLOB_TAG)
    }

    private fun write(c: Context, all: List<Entry>) {
        val arr = JSONArray()
        for (e in all) {
            arr.put(
                JSONObject().apply {
                    put("h", e.host)
                    put("u", e.user)
                    put("p", e.pass)
                    put("t", e.updated)
                }
            )
        }
        val ed = prefs(c).edit().remove(KEY)
        val json = arr.toString()
        val blob = seal(json)
        if (blob != null) ed.putString(BLOB, blob) else ed.putString(KEY, json)
        ed.apply()
    }

    fun list(c: Context): List<Entry> = read(c).sortedByDescending { it.updated }

    fun find(c: Context, host: String?): Entry? {
        val h = normalize(host) ?: return null
        val all = list(c)
        var bestSub: Entry? = null
        for (e in all) {
            if (h == e.host) return e
            if (e.host.endsWith(".$h") || h.endsWith(".${e.host}")) {
                if (bestSub == null) bestSub = e
            }
        }
        return bestSub
    }

    fun save(c: Context, host: String?, user: String?, pass: String?) {
        val h = normalize(host) ?: return
        val u = user?.trim().orEmpty()
        val p = pass.orEmpty()
        val t = System.currentTimeMillis()
        var all = read(c)
        val existing = all.firstOrNull { it.host == h && it.user == u }
        if (existing != null) {
            existing.pass = p
            existing.updated = t
            existing.id = "$h|$u"
            write(c, all)
            return
        }
        all.add(Entry(id = "$h|$u", host = h, user = u, pass = p, updated = t))
        if (all.size > MAX_ENTRIES) {
            all = all.sortedBy { it.updated }.takeLast(MAX_ENTRIES).toMutableList()
        }
        write(c, all)
    }

    fun remove(c: Context, id: String?) {
        if (id == null) return
        val all = read(c)
        if (all.removeAll { it.id == id }) {
            write(c, all)
        }
    }

    fun count(c: Context): Int = read(c).size

    fun clear(c: Context) {
        prefs(c).edit().remove(KEY).remove(BLOB).apply()
    }

    fun importChromeCsv(c: Context, input: InputStream?): Int {
        if (input == null) return 0
        val buf = ByteArrayOutputStream()
        val tmp = ByteArray(8192)
        var n: Int
        while (input.read(tmp).also { n = it } != -1) buf.write(tmp, 0, n)
        var csv = String(buf.toByteArray(), StandardCharsets.UTF_8)
        if (csv.startsWith("\uFEFF")) csv = csv.substring(1)
        val rows = parseCsv(csv)
        if (rows.isEmpty()) return 0
        val header = rows[0]
        var urlIdx = -1
        var userIdx = -1
        var passIdx = -1
        for (i in header.indices) {
            when (header[i].trim().lowercase(Locale.ROOT)) {
                "url" -> urlIdx = i
                "username" -> userIdx = i
                "password" -> passIdx = i
            }
        }
        if (urlIdx < 0 || passIdx < 0) return 0
        var count = 0
        for (i in 1 until rows.size) {
            val row = rows[i]
            val url = row.getOrNull(urlIdx)
            val pass = row.getOrNull(passIdx)
            if (url.isNullOrEmpty() || pass.isNullOrEmpty()) continue
            val h = hostOf(url) ?: continue
            val u = row.getOrNull(userIdx).orEmpty()
            save(c, h, u, pass)
            count++
        }
        return count
    }

    private fun parseCsv(csv: String): List<Array<String>> {
        val rows = mutableListOf<Array<String>>()
        var fields = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = csv.length
        while (i < len) {
            val ch = csv[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && csv[i + 1] == '"') {
                        cur.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = false
                    i++
                    continue
                }
                cur.append(ch)
                i++
                continue
            }
            when (ch) {
                '"' -> {
                    inQuotes = true
                    i++
                }
                ',' -> {
                    fields.add(cur.toString())
                    cur.setLength(0)
                    i++
                }
                '\r' -> {
                    fields.add(cur.toString())
                    cur.setLength(0)
                    rows.add(fields.toTypedArray())
                    fields = mutableListOf()
                    if (i + 1 < len && csv[i + 1] == '\n') i++
                    i++
                }
                '\n' -> {
                    fields.add(cur.toString())
                    cur.setLength(0)
                    rows.add(fields.toTypedArray())
                    fields = mutableListOf()
                    i++
                }
                else -> {
                    cur.append(ch)
                    i++
                }
            }
        }
        if (cur.isNotEmpty() || fields.isNotEmpty()) {
            fields.add(cur.toString())
            rows.add(fields.toTypedArray())
        }
        return rows
    }

    fun backup(c: Context, out: OutputStream, passphrase: String) {
        writeWrapped(out, "passwords", exportArray(c), passphrase)
    }

    internal fun exportArray(c: Context): JSONArray {
        val arr = JSONArray()
        for (e in list(c)) {
            arr.put(
                JSONObject().apply {
                    put("h", e.host)
                    put("u", e.user)
                    put("p", e.pass)
                    put("t", e.updated)
                }
            )
        }
        return arr
    }

    private fun deriveBackupKey(passphrase: String, salt: ByteArray, kdf: String, iter: Int): Pair<SecretKeySpec, String> {
        val chosen = if (kdf == "PBKDF2WithHmacSHA256" && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA1"
        } else {
            kdf
        }
        val factory = try {
            SecretKeyFactory.getInstance(chosen) to chosen
        } catch (_: NoSuchAlgorithmException) {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1") to "PBKDF2WithHmacSHA1"
        }
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iter, PBKDF2_KEY_BITS)
        val raw = factory.first.generateSecret(spec)
        return SecretKeySpec(raw.encoded, "AES") to factory.second
    }

    internal fun writeWrapped(out: OutputStream, kind: String, payload: Any, passphrase: String) {
        val rawJson = payload.toString().toByteArray(StandardCharsets.UTF_8)
        val gzBuf = ByteArrayOutputStream()
        GZIPOutputStream(gzBuf).use { it.write(rawJson) }
        val plainBytes = gzBuf.toByteArray()

        val rnd = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rnd.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rnd.nextBytes(it) }
        val preferredKdf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA256"
        } else {
            "PBKDF2WithHmacSHA1"
        }
        val (key, actualKdf) = deriveBackupKey(passphrase, salt, preferredKdf, PBKDF2_ITER_V2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val enc = cipher.doFinal(plainBytes)
        val wrap = JSONObject().apply {
            put("app", "hyper-browser")
            put("kind", kind)
            put("v", 2)
            put("cipher", "AES-256-GCM")
            put("comp", "gzip")
            put("kdf", actualKdf)
            put("iter", PBKDF2_ITER_V2)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(enc, Base64.NO_WRAP))
        }
        out.write(wrap.toString().toByteArray(StandardCharsets.UTF_8))
        out.flush()
    }

    internal fun readWrapped(input: InputStream?, passphrase: String): Any {
        requireNotNull(input) { "no input stream" }
        val buf = ByteArrayOutputStream()
        val tmp = ByteArray(8192)
        var n: Int
        while (input.read(tmp).also { n = it } != -1) buf.write(tmp, 0, n)
        val text = String(buf.toByteArray(), StandardCharsets.UTF_8)
        val wrap = JSONObject(JSONTokener(text))
        val appTag = wrap.optString("app", "")
        if (appTag != "hyper-browser" && appTag != "cryndal-browser") {
            throw IllegalArgumentException("unknown backup format")
        }
        val ver = (wrap.opt("v") as? Number)?.toInt() ?: 0
        if (ver != 1 && ver != 2) {
            throw IllegalArgumentException("unknown backup format")
        }
        val salt = Base64.decode(wrap.optString("salt", ""), Base64.NO_WRAP)
        val iv = Base64.decode(wrap.optString("iv", ""), Base64.NO_WRAP)
        val enc = Base64.decode(wrap.optString("data", ""), Base64.NO_WRAP)
        val kdf = wrap.optString("kdf", "PBKDF2WithHmacSHA1").ifBlank { "PBKDF2WithHmacSHA1" }
        val iter = wrap.optInt("iter", if (ver == 2) PBKDF2_ITER_V2 else PBKDF2_ITER).coerceIn(10000, 1000000)
        val comp = wrap.optString("comp", "")
        val decrypted: String = try {
            val (key, _) = deriveBackupKey(passphrase, salt, kdf, iter)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(enc)
            if (comp == "gzip") {
                GZIPInputStream(ByteArrayInputStream(plain)).use { gz ->
                    val outBytes = ByteArrayOutputStream()
                    val gTmp = ByteArray(8192)
                    var gn: Int
                    while (gz.read(gTmp).also { gn = it } != -1) outBytes.write(gTmp, 0, gn)
                    String(outBytes.toByteArray(), StandardCharsets.UTF_8)
                }
            } else {
                String(plain, StandardCharsets.UTF_8)
            }
        } catch (e: GeneralSecurityException) {
            throw GeneralSecurityException("wrong passphrase or corrupt backup file", e)
        }
        val o = JSONTokener(decrypted).nextValue()
        if (o !is JSONArray && o !is JSONObject) {
            throw IllegalArgumentException("corrupt backup data")
        }
        return o
    }

    internal fun mergeArray(c: Context, arr: JSONArray): Int {
        var all = read(c)
        var added = 0
        for (i in 0 until arr.length()) {
            val ob = arr.optJSONObject(i) ?: continue
            val h = ob.optString("h", "")
            val u = ob.optString("u", "")
            val p = ob.optString("p", "")
            val t = ob.optLong("t", 0L)
            val existing = all.firstOrNull { it.host == h && it.user == u }
            if (existing != null) {
                if (t >= existing.updated) {
                    existing.pass = p
                    existing.updated = t
                }
                existing.id = "$h|$u"
            } else {
                all.add(Entry(id = "$h|$u", host = h, user = u, pass = p, updated = t))
            }
            added++
        }
        if (all.size > MAX_ENTRIES) {
            all = all.sortedBy { it.updated }.takeLast(MAX_ENTRIES).toMutableList()
        }
        write(c, all)
        return added
    }

    fun restore(c: Context, input: InputStream, passphrase: String): Int {
        val o = readWrapped(input, passphrase)
        if (o is JSONObject) {
            val vault = o.optJSONArray("vault") ?: return 0
            return mergeArray(c, vault)
        }
        if (o !is JSONArray) throw IllegalArgumentException("unknown backup format")
        return mergeArray(c, o)
    }
}

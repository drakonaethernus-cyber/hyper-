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

package com.cryndal.browser.core

import java.util.Locale

data class TranslateLanguage(
    val code: String,
    val enName: String,
    val bnName: String
) {
    fun display(isEn: Boolean): String = if (isEn) enName else bnName

    fun displayPt(): String = Langs.namePt(code)
}

object Langs {
    val CODES = arrayOf(
        "af", "sq", "am", "ar", "hy", "as", "ay", "az", "bm", "eu", "be", "bn", "bho",
        "bs", "bg", "ca", "ceb", "zh-CN", "zh-TW", "co", "hr", "cs", "da", "dv", "doi",
        "nl", "en", "eo", "et", "ee", "tl", "fi", "fr", "fy", "gl", "ka", "de", "el",
        "gn", "gu", "ht", "ha", "haw", "he", "hi", "hmn", "hu", "is", "ig", "ilo", "id",
        "ga", "it", "ja", "jv", "kn", "kk", "km", "rw", "gom", "ko", "kri", "ku", "ckb",
        "ky", "lo", "la", "lv", "ln", "lt", "lg", "lb", "mk", "mai", "mg", "ms", "ml",
        "mt", "mi", "mr", "mni-Mtei", "lus", "mn", "my", "ne", "no", "ny", "or", "om",
        "ps", "fa", "pl", "pt", "pa", "qu", "ro", "ru", "sm", "sa", "gd", "nso", "sr",
        "st", "sn", "sd", "si", "sk", "sl", "so", "es", "su", "sw", "sv", "tg", "ta",
        "tt", "te", "th", "ti", "ts", "tr", "tk", "ak", "uk", "ur", "ug", "uz", "vi",
        "cy", "xh", "yi", "yo", "zu"
    )

    val EN = arrayOf(
        "Afrikaans", "Albanian", "Amharic", "Arabic", "Armenian", "Assamese", "Aymara",
        "Azerbaijani", "Bambara", "Basque", "Belarusian", "Bengali", "Bhojpuri",
        "Bosnian", "Bulgarian", "Catalan", "Cebuano", "Chinese (Simplified)",
        "Chinese (Traditional)", "Corsican", "Croatian", "Czech", "Danish", "Dhivehi",
        "Dogri", "Dutch", "English", "Esperanto", "Estonian", "Ewe", "Filipino",
        "Finnish", "French", "Frisian", "Galician", "Georgian", "German", "Greek",
        "Guarani", "Gujarati", "Haitian Creole", "Hausa", "Hawaiian", "Hebrew", "Hindi",
        "Hmong", "Hungarian", "Icelandic", "Igbo", "Ilocano", "Indonesian", "Irish",
        "Italian", "Japanese", "Javanese", "Kannada", "Kazakh", "Khmer", "Kinyarwanda",
        "Konkani", "Korean", "Krio", "Kurdish (Kurmanji)", "Kurdish (Sorani)", "Kyrgyz",
        "Lao", "Latin", "Latvian", "Lingala", "Lithuanian", "Luganda",
        "Luxembourgish", "Macedonian", "Maithili", "Malagasy", "Malay", "Malayalam",
        "Maltese", "Maori", "Marathi", "Meiteilon (Manipuri)", "Mizo", "Mongolian",
        "Myanmar (Burmese)", "Nepali", "Norwegian", "Chichewa", "Odia (Oriya)", "Oromo",
        "Pashto", "Persian", "Polish", "Portuguese", "Punjabi", "Quechua", "Romanian",
        "Russian", "Samoan", "Sanskrit", "Scots Gaelic", "Sepedi", "Serbian", "Sesotho",
        "Shona", "Sindhi", "Sinhala", "Slovak", "Slovenian", "Somali", "Spanish",
        "Sundanese", "Swahili", "Swedish", "Tajik", "Tamil", "Tatar", "Telugu", "Thai",
        "Tigrinya", "Tsonga", "Turkish", "Turkmen", "Twi", "Ukrainian", "Urdu", "Uyghur",
        "Uzbek", "Vietnamese", "Welsh", "Xhosa", "Yiddish", "Yoruba", "Zulu"
    )

    val BN = arrayOf(
        "আফ্রিকান", "আলবেনীয়", "আমহারিক", "আরবি", "আর্মেনীয়", "অসমীয়া", "আইমারা",
        "আজারবাইজানি", "বামবারা", "বাস্ক", "বেলারুশীয়", "বাংলা", "ভোজপুরি",
        "বসনীয়", "বুলগেরীয়", "কাতালান", "সেবুয়ানো", "চীনা (সরলীকৃত)",
        "চীনা (প্রথাগত)", "কর্সিকান", "ক্রোয়েশীয়", "চেক", "ডেনিশ", "দিভেহি",
        "ডোগরি", "ডাচ", "ইংরেজি", "এস্পেরান্তো", "এস্তোনীয়", "এভে", "ফিলিপিনো",
        "ফিনিশ", "ফরাসি", "ফ্রিসীয়", "গ্যালিশীয়", "জর্জীয়", "জার্মান", "গ্রিক",
        "গুয়ারানি", "গুজরাটি", "হাইতিয়ান ক্রেওল", "হাউসা", "হাওয়াইয়ান", "হিব্রু", "হিন্দি",
        "হমং", "হাঙ্গেরীয়", "আইসল্যান্ডীয়", "ইগবো", "ইলোকানো", "ইন্দোনেশীয়", "আইরিশ",
        "ইতালীয়", "জাপানি", "জাভানীয়", "কন্নড়", "কাজাখ", "খমের", "কিনিয়ারোয়ান্ডা",
        "কোঙ্কনি", "কোরীয়", "ক্রিও", "কুর্দি (কুরমানজি)", "কুর্দি (সোরানি)", "কিরগিজ",
        "লাও", "ল্যাটিন", "লাটভিয়ান", "লিঙ্গালা", "লিথুয়ানীয়", "লুগান্ডা",
        "লুক্সেমবার্গীয়", "ম্যাসিডোনীয়", "মৈথিলি", "মালাগাসি", "মালয়", "মালায়ালাম",
        "মাল্টীয়", "মাওরি", "মারাঠি", "মৈতৈলোন (মণিপুরি)", "মিজো", "মঙ্গোলীয়",
        "বার্মিজ", "নেপালি", "নরওয়েজীয়", "চিচেওয়া", "ওড়িয়া", "ওরোমো",
        "পশতু", "ফারসি", "পোলিশ", "পর্তুগিজ", "পাঞ্জাবি", "কেচুয়া", "রোমানীয়",
        "রুশ", "সামোয়ান", "সংস্কৃত", "স্কটিশ গ্যালিক", "সেপেদি", "সার্বীয়", "সেসোথো",
        "শোনা", "সিন্ধি", "সিংহলি", "স্লোভাক", "স্লোভেনীয়", "সোমালি", "স্পেনীয়",
        "সুন্দানীয়", "সোয়াহিলি", "সুইডিশ", "তাজিক", "তামিল", "তাতার", "তেলুগু", "থাই",
        "তিগ্রিনিয়া", "সোঙ্গা", "তুর্কি", "তুর্কমেন", "তুই", "ইউক্রেনীয়", "উর্দু", "উইঘুর",
        "উজবেক", "ভিয়েতনামি", "ওয়েলশ", "খোসা", "ইডিশ", "ইওরুবা", "জুলু"
    )

    val all: List<TranslateLanguage> by lazy {
        CODES.indices.map { i -> TranslateLanguage(CODES[i], EN[i], BN[i]) }
    }

    fun name(code: String?, en: Boolean): String {
        if (code == null) return ""
        val idx = CODES.indexOfFirst { it.equals(code, ignoreCase = true) }
        return if (idx >= 0) (if (en) EN[idx] else BN[idx]) else code
    }

    fun namePt(code: String?): String {
        if (code.isNullOrBlank()) return ""
        if (code.equals("pt", ignoreCase = true)) return "Português"
        val ptBr = Locale("pt", "BR")
        val raw = Locale.forLanguageTag(code).getDisplayLanguage(ptBr)
        if (raw.isBlank() || raw.equals(code, ignoreCase = true)) {
            return name(code, true)
        }
        return raw.replaceFirstChar { it.titlecase(ptBr) }
    }

    fun nameForApp(code: String?): String =
        if (Lang.code() == "pt") namePt(code) else name(code, Lang.isEn())
}

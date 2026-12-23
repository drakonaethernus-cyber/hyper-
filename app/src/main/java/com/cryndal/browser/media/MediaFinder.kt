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

package com.cryndal.browser.media

import com.cryndal.browser.core.Lang
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

data class MediaCandidate(
    val url: String,
    val kind: String,
    val label: String,
    val sizeText: String,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val displayWidth: Int = 0,
    val displayHeight: Int = 0,
    val domIndex: Int = -1,
    val pageTop: Int = -1,
    val source: String = "",
    val context: String = "",
    val durationSec: Int = 0,
    val mainScore: Int = 0
)

data class ComicPhotoInfo(
    val item: MediaCandidate,
    val pageNumber: Int?,
    val isComicPage: Boolean,
    val isCover: Boolean,
    val score: Int
)

object MediaFinder {
    private val VIDEO_EXT = listOf(".mp4", ".m4v", ".webm", ".mkv", ".mov", ".avi", ".3gp", ".flv", ".wmv", ".ogv", ".ts")
    private val STREAM_EXT = listOf(".m3u8", ".mpd", ".m3u", ".ism", ".f4m")
    private val AUDIO_EXT = listOf(".mp3", ".m4a", ".aac", ".ogg", ".wav", ".flac", ".opus", ".weba")
    private val PHOTO_EXT = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".bmp")
    private val FILE_EXT = listOf(".pdf", ".zip", ".apk", ".rar", ".7z")

    const val JS = """(function(){
  try {
    var out = [];
    var seen = {};
    var photoCount = 0;
    var MAX_TOTAL = 360;
    var MAX_PHOTOS = 300;
    function skip(u){
      return !u || /^blob:|^data:|^about:|^javascript:/i.test(u) || /1x1|spacer|blank\.gif|pixel\.gif|\/favicon/i.test(u);
    }
    function baseName(u){
      try {
        var x = new URL(u, location.href);
        var p = x.pathname;
        var i = p.lastIndexOf('/');
        return i >= 0 ? p.slice(i + 1) : p;
      } catch (e) { return ''; }
    }
    function extOf(u){
      try {
        var x = new URL(u, location.href);
        var p = x.pathname.toLowerCase();
        var i = p.lastIndexOf('.');
        return i >= 0 ? p.slice(i) : '';
      } catch (e) { return ''; }
    }
    var videoExts = ['.mp4','.m4v','.webm','.mkv','.mov','.avi','.3gp'];
    var streamExts = ['.m3u8','.mpd'];
    var audioExts = ['.mp3','.m4a','.aac','.ogg','.wav','.flac','.opus','.weba'];
    var photoExts = ['.jpg','.jpeg','.png','.webp','.gif','.avif','.bmp'];
    var fileExts = ['.pdf','.zip','.apk'];
    function kindFromUrl(u){
      var e = extOf(u);
      if (videoExts.indexOf(e) >= 0) return 'video';
      if (streamExts.indexOf(e) >= 0) return 'stream';
      if (audioExts.indexOf(e) >= 0) return 'audio';
      if (photoExts.indexOf(e) >= 0) return 'photo';
      if (fileExts.indexOf(e) >= 0) return 'file';
      var low = String(u || '').toLowerCase();
      if (/[?&/](mime|mime_type|type|content-type)=video(%2f|\/)/i.test(low) || /[?&](format|ext)=mp4\b/i.test(low)) return 'video';
      if (/[?&/](mime|mime_type|type|content-type)=audio(%2f|\/)/i.test(low) || /[?&](format|ext)=(mp3|m4a|aac|ogg)\b/i.test(low)) return 'audio';
      if (/[?&/](mime|mime_type|type|content-type)=image(%2f|\/)/i.test(low) || /[?&](format|fm|ext)=(jpg|jpeg|png|webp)\b/i.test(low)) return 'photo';
      return '';
    }
    function pickSrcset(ss){
      if (!ss) return '';
      var parts = String(ss).split(',');
      var best = '';
      var bestScore = -1;
      for (var i = 0; i < parts.length; i++) {
        var tok = parts[i].trim().split(/\s+/);
        if (!tok[0]) continue;
        var score = 0;
        if (tok[1]) {
          var v = parseFloat(tok[1]);
          if (isFinite(v)) score = v;
        }
        if (score >= bestScore) { bestScore = score; best = tok[0]; }
      }
      return best;
    }
    function add(u, k, l, s, baseUri, meta){
      if (!u) return;
      try { u = new URL(String(u).trim(), baseUri || location.href).href; } catch (e) { return; }
      if (!/^https?:\/\//i.test(u) || skip(u)) return;
      if (seen[u]) return;
      if (out.length >= MAX_TOTAL) return;
      if (k === 'photo') {
        if (photoCount >= MAX_PHOTOS) return;
        photoCount++;
      }
      seen[u] = true;
      l = String(l == null ? '' : l).replace(/[\r\n\t]+/g, ' ').trim();
      if (!l) l = baseName(u);
      if (l.length > 72) l = l.slice(0, 72);
      var n = Number(s); if (!isFinite(n) || n < 0) n = 0;
      meta = meta || {};
      out.push({u: String(u), k: String(k), l: l, s: n,
        w: Number(meta.w) || 0, h: Number(meta.h) || 0,
        dw: Number(meta.dw) || 0, dh: Number(meta.dh) || 0,
        di: (meta.di == null ? -1 : Number(meta.di)),
        top: (meta.top == null ? -1 : Number(meta.top)),
        src: String(meta.src || ''), ctx: String(meta.ctx || '').slice(0, 160),
        dur: Number(meta.dur) || 0, main: Number(meta.main) || 0});
    }
    function collectAll(root, acc){
      try {
        var els = root.querySelectorAll('*');
        for (var i = 0; i < els.length; i++) {
          acc.push(els[i]);
          if (els[i].shadowRoot) collectAll(els[i].shadowRoot, acc);
        }
      } catch (e) {}
    }
    function scanDoc(doc, baseUri){
      if (!doc) return;
      var all = [];
      collectAll(doc, all);
      for (var i = 0; i < all.length; i++) {
        var el = all[i];
        var tag = (el.tagName || '').toLowerCase();
        if (tag === 'video' || tag === 'audio') {
          var kind = tag === 'audio' ? 'audio' : 'video';
          var label = el.getAttribute('title') || el.getAttribute('aria-label') || '';
          var mediaRect = null;
          try { mediaRect = el.getBoundingClientRect(); } catch (e) {}
          var mediaCtx = '';
          try {
            var mediaPar = el.parentElement;
            mediaCtx = [el.id || '', el.className || '',
              mediaPar ? (mediaPar.id || '') : '', mediaPar ? (mediaPar.className || '') : ''].join(' ');
          } catch (e) {}
          var mediaDur = 0;
          try { if (isFinite(el.duration)) mediaDur = Math.round(el.duration); } catch (e) {}
          var mainScore = 0;
          if (tag === 'video') {
            var vw = mediaRect ? mediaRect.width : 0;
            var vh = mediaRect ? mediaRect.height : 0;
            var viewportArea = Math.max(1, (window.innerWidth || 1) * (window.innerHeight || 1));
            mainScore += Math.min(520, Math.round((vw * vh / viewportArea) * 700));
            if (vw >= (window.innerWidth || 0) * 0.65) mainScore += 110;
            if (mediaDur >= 600) mainScore += 260;
            else if (mediaDur >= 120) mainScore += 190;
            else if (mediaDur >= 60) mainScore += 110;
            else if (mediaDur > 0 && mediaDur < 30) mainScore -= 190;
            try {
              if (!el.paused && !el.ended) mainScore += 190;
              if (el.currentTime > 1) mainScore += 80;
              if (el.controls) mainScore += 80;
              if (el.muted && el.loop) mainScore -= 170;
              if (el.autoplay && el.muted) mainScore -= 100;
            } catch (e) {}
            if (/(main|player|watch|video-player|primary)/i.test(mediaCtx)) mainScore += 80;
            if (/(preview|related|recommend|thumb|hover|card|teaser|trailer)/i.test(mediaCtx)) mainScore -= 240;
            if (mediaRect && mediaRect.top >= -80 && mediaRect.top < (window.innerHeight || 0)) mainScore += 40;
          }
          var mediaMeta = {
            w: el.videoWidth || 0, h: el.videoHeight || 0,
            dw: mediaRect ? Math.round(mediaRect.width) : 0,
            dh: mediaRect ? Math.round(mediaRect.height) : 0,
            di: i,
            top: mediaRect ? Math.round(mediaRect.top + (window.scrollY || 0)) : -1,
            src: tag, ctx: mediaCtx, dur: mediaDur, main: mainScore
          };
          var attrs = ['currentSrc','src'];
          for (var a = 0; a < attrs.length; a++) {
            try { if (el[attrs[a]]) add(el[attrs[a]], kind, label, 0, baseUri, mediaMeta); } catch (e) {}
          }
          var dAttrs = ['data-src','data-video-src','data-audio-src','data-mp4','data-hls','data-url'];
          for (var a = 0; a < dAttrs.length; a++) {
            var v = el.getAttribute(dAttrs[a]);
            if (v) add(v, kind, label, 0, baseUri, mediaMeta);
          }
          var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
          for (var j = 0; j < sources.length; j++) {
            var sUrl = sources[j].src || sources[j].getAttribute('src') || sources[j].getAttribute('data-src');
            if (sUrl) {
              var sk = kindFromUrl(sUrl) || kind;
              add(sUrl, sk === 'stream' ? 'stream' : kind, label, 0, baseUri, mediaMeta);
            }
          }
          if (tag === 'video') {
            var poster = el.getAttribute('poster');
            if (poster) add(poster, 'photo', label || 'Video poster', 0, baseUri);
          }
        } else if (tag === 'img') {
          try {
            var nw = el.naturalWidth || 0;
            var nh = el.naturalHeight || 0;
            if (nw > 0 && nh > 0 && nw < 44 && nh < 44) continue;
            var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
            if (rect && rect.width > 0 && rect.height > 0 && rect.width < 34 && rect.height < 34) continue;
          } catch (e) {}
          var imgLabel = el.getAttribute('alt') || el.getAttribute('title') || '';
          var imgRect = null;
          try { imgRect = el.getBoundingClientRect(); } catch (e) {}
          var imgCtx = '';
          try {
            var par = el.parentElement;
            imgCtx = [el.id || '', el.className || '',
              par ? (par.id || '') : '', par ? (par.className || '') : '',
              el.getAttribute('loading') || ''].join(' ');
          } catch (e) {}
          var imgMeta = {
            w: el.naturalWidth || 0, h: el.naturalHeight || 0,
            dw: imgRect ? Math.round(imgRect.width) : 0,
            dh: imgRect ? Math.round(imgRect.height) : 0,
            di: i,
            top: imgRect ? Math.round(imgRect.top + (window.scrollY || 0)) : -1,
            src: 'img', ctx: imgCtx
          };
          var bestSrc = pickSrcset(el.getAttribute('data-srcset') || el.getAttribute('srcset')) ||
            el.getAttribute('data-original') ||
            el.getAttribute('data-lazy-src') ||
            el.getAttribute('data-hi-res-src') ||
            el.getAttribute('data-src') ||
            el.getAttribute('data-url') ||
            el.currentSrc ||
            el.getAttribute('src');
          if (bestSrc) add(bestSrc, 'photo', imgLabel, 0, baseUri, imgMeta);
        } else if (tag === 'picture') {
          var pSources = el.querySelectorAll ? el.querySelectorAll('source') : [];
          for (var j = 0; j < pSources.length; j++) {
            var pUrl = pickSrcset(pSources[j].getAttribute('data-srcset') || pSources[j].getAttribute('srcset'));
            if (pUrl) add(pUrl, 'photo', '', 0, baseUri);
          }
        } else if (tag === 'a') {
          var href = el.getAttribute('href');
          if (href) {
            var k = kindFromUrl(href);
            if (k) {
              var txt = (el.textContent || '').trim();
              add(href, k, txt || baseName(href), 0, baseUri, {src:'link', di:i, main:(k === 'video' || k === 'stream') ? -120 : 0});
            }
          }
        } else if (tag === 'meta') {
          var prop = (el.getAttribute('property') || el.getAttribute('name') || '').toLowerCase();
          var content = el.getAttribute('content') || '';
          if (content) {
            if (prop === 'og:video' || prop === 'og:video:url' || prop === 'og:video:secure_url' || prop === 'twitter:player:stream') {
              add(content, 'video', doc.title || 'Video', 0, baseUri, {src:'meta-video', di:i, main:280});
            } else if (prop === 'og:audio' || prop === 'og:audio:url' || prop === 'og:audio:secure_url') {
              add(content, 'audio', doc.title || 'Audio', 0, baseUri);
            } else if (prop === 'og:image' || prop === 'og:image:secure_url' || prop === 'twitter:image' || prop === 'twitter:image:src') {
              add(content, 'photo', doc.title || 'Image', 0, baseUri, {src:'meta', di:i});
            }
          }
        } else if (tag === 'script' && (el.getAttribute('type') || '').toLowerCase() === 'application/ld+json') {
          try {
            var raw = el.textContent || '';
            var matches = raw.match(/https?:\/\/[^"'\s<>\\]+\.(mp4|m3u8|mpd|webm|mp3|m4a|jpg|jpeg|png|webp)(\?[^"'\s<>\\]*)?/gi);
            if (matches) {
              for (var m = 0; m < matches.length && m < 12; m++) {
                var mk = kindFromUrl(matches[m]);
                if (mk) add(matches[m], mk, '', 0, baseUri);
              }
            }
          } catch (e) {}
        } else if (el.style && el.style.backgroundImage) {
          try {
            var bg = el.style.backgroundImage;
            if (bg && bg.indexOf('url(') >= 0) {
              var m = bg.match(/url\(["']?([^"')]+)["']?\)/i);
              if (m && m[1]) {
                var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                if (!r || (r.width >= 60 && r.height >= 60)) {
                  add(m[1], 'photo', el.getAttribute('aria-label') || '', 0, baseUri, {src:'background', di:i, dw:r?Math.round(r.width):0, dh:r?Math.round(r.height):0, ctx:(el.id||'')+' '+(el.className||'')});
                }
              }
            }
          } catch (e) {}
        }
      }
      try {
        var iframes = doc.querySelectorAll('iframe');
        for (var f = 0; f < iframes.length && f < 6; f++) {
          try {
            var idoc = iframes[f].contentDocument;
            if (idoc) scanDoc(idoc, iframes[f].src || baseUri);
          } catch (e) {}
        }
      } catch (e) {}
    }
    scanDoc(document, location.href);
    try {
      var entries = performance.getEntriesByType('resource');
      var perf = [];
      for (var i = 0; i < entries.length; i++) {
        var en = entries[i];
        var name = en.name;
        if (!name || skip(name)) continue;
        var k = kindFromUrl(name);
        if (!k && (en.initiatorType === 'video' || en.initiatorType === 'audio')) k = en.initiatorType;
        if (!k) continue;
        var size = en.transferSize || en.encodedBodySize || en.decodedBodySize || 0;
        perf.push({name: name, k: k, size: size});
      }
      perf.sort(function(a, b){ return b.size - a.size; });
      for (var i = 0; i < perf.length; i++) {
        add(perf[i].name, perf[i].k, baseName(perf[i].name), perf[i].size, location.href, {src:'resource'});
      }
    } catch (e) {}
    return JSON.stringify(out);
  } catch (e) { return '[]'; }
})();"""

    fun classifyUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val clean = url.substringBefore('#')
        val lower = clean.lowercase(Locale.US)
        val path = lower.substringBefore('?')
        return when {
            STREAM_EXT.any { path.endsWith(it) } -> "stream"
            VIDEO_EXT.any { path.endsWith(it) } -> "video"
            AUDIO_EXT.any { path.endsWith(it) } -> "audio"
            PHOTO_EXT.any { path.endsWith(it) } -> "photo"
            FILE_EXT.any { path.endsWith(it) } -> "file"
            Regex("[?&/](mime|mime_type|type|content-type)=application(%2f|/)(vnd\\.apple\\.mpegurl|x-mpegurl)").containsMatchIn(lower) ||
                Regex("[?&](format|ext|type)=(m3u8|hls|mpd|dash)\\b").containsMatchIn(lower) ||
                Regex("\\.m3u8([?&_/-]|$)").containsMatchIn(lower) ||
                Regex("\\.mpd([?&_/-]|$)").containsMatchIn(lower) ||
                (Regex("/(hls|dash)/").containsMatchIn(path) && Regex("(master|playlist|manifest|index)").containsMatchIn(path)) -> "stream"
            Regex("[?&/](mime|mime_type|type|content-type)=video(%2f|/)").containsMatchIn(lower) ||
                Regex("[?&](format|ext)=(mp4|mkv|webm|mov)\\b").containsMatchIn(lower) -> "video"
            Regex("[?&/](mime|mime_type|type|content-type)=audio(%2f|/)").containsMatchIn(lower) ||
                Regex("[?&](format|ext)=(mp3|m4a|aac|ogg)\\b").containsMatchIn(lower) -> "audio"
            Regex("[?&/](mime|mime_type|type|content-type)=image(%2f|/)").containsMatchIn(lower) ||
                Regex("[?&](format|fm|ext)=(jpg|jpeg|png|webp)\\b").containsMatchIn(lower) -> "photo"
            else -> null
        }
    }

    fun inferPlayerMime(url: String, contentTypeHint: String? = null): String? {
        val hint = contentTypeHint?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        when {
            hint == "application/vnd.apple.mpegurl" || hint == "application/x-mpegurl" || hint == "audio/mpegurl" ->
                return "application/x-mpegURL"
            hint == "application/dash+xml" ->
                return "application/dash+xml"
            hint.startsWith("video/") -> return hint
            hint.startsWith("audio/") -> return hint
        }
        val clean = url.substringBefore('#').lowercase(Locale.US)
        val path = clean.substringBefore('?')
        return when {
            path.endsWith(".m3u8") || path.endsWith(".m3u") ||
                Regex("[?&](format|ext|type)=(m3u8|hls)\\b").containsMatchIn(clean) ||
                Regex("\\.m3u8([?&_/-]|$)").containsMatchIn(clean) ||
                (path.contains("/hls/") && (path.contains("master") || path.contains("playlist") || path.contains("index"))) ->
                "application/x-mpegURL"
            path.endsWith(".mpd") ||
                Regex("[?&](format|ext|type)=(mpd|dash)\\b").containsMatchIn(clean) ||
                Regex("\\.mpd([?&_/-]|$)").containsMatchIn(clean) ->
                "application/dash+xml"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".mov") -> "video/quicktime"
            path.endsWith(".3gp") -> "video/3gpp"
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".m4a") -> "audio/mp4"
            else -> null
        }
    }

    fun normalizeKind(kind: String?, url: String? = null): String {
        return when (kind?.lowercase(Locale.US).orEmpty()) {
            "video", "stream" -> if (kind.equals("stream", true)) "stream" else "video"
            "audio" -> "audio"
            "photo", "image" -> "photo"
            "file", "doc" -> "file"
            "episode" -> "episode"
            else -> classifyUrl(url) ?: "file"
        }
    }

    fun badgeFor(url: String, kind: String): String {
        if (kind.equals("episode", true)) return "EP"
        val path = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        val dot = path.lastIndexOf('.')
        if (dot >= 0) {
            val ext = path.substring(dot + 1)
            if (ext.length in 2..5 && ext.all { it.isLetterOrDigit() }) {
                return ext.uppercase(Locale.US)
            }
        }
        return when (normalizeKind(kind, url)) {
            "stream" -> "HLS"
            "video" -> "VIDEO"
            "audio" -> "AUDIO"
            "photo" -> "PHOTO"
            "episode" -> "EP"
            else -> "FILE"
        }
    }

    fun parse(jsResult: String?): List<MediaCandidate> {
        val out = mutableListOf<MediaCandidate>()
        try {
            val text = jsResult?.trim().orEmpty()
            if (text.isEmpty() || text == "null") return out
            val first = JSONTokener(text).nextValue()
            val json = when (first) {
                is String -> first
                JSONObject.NULL -> return out
                else -> text
            }
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u", "")
                val k = normalizeKind(o.optString("k", ""), u)
                val l = o.optString("l", "")
                val sz = o.optLong("s", 0L)
                if (u.length > 2000) continue
                if (!u.startsWith("http://") && !u.startsWith("https://")) continue
                out.add(
                    MediaCandidate(
                        url = u, kind = k, label = l,
                        sizeText = if (sz > 0) humanSize(sz) else "",
                        sizeBytes = sz,
                        width = o.optInt("w", 0), height = o.optInt("h", 0),
                        displayWidth = o.optInt("dw", 0), displayHeight = o.optInt("dh", 0),
                        domIndex = o.optInt("di", -1), pageTop = o.optInt("top", -1),
                        source = o.optString("src", ""), context = o.optString("ctx", ""),
                        durationSec = o.optInt("dur", 0), mainScore = o.optInt("main", 0)
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out
    }

    fun titleFor(kind: String?, label: String?): String {
        val trimmed = label?.trim().orEmpty()
        if (trimmed.isNotEmpty()) return trimmed
        return when (normalizeKind(kind)) {
            "video" -> Lang.t("ভিডিও")
            "audio" -> Lang.t("অডিও")
            "photo" -> Lang.t("ছবি")
            "stream" -> Lang.t("স্ট্রিম")
            else -> Lang.t("ফাইল")
        }
    }


    private fun comicStem(item: MediaCandidate): String =
        item.url.substringBefore('?').substringBefore('#')
            .substringAfterLast('/').lowercase(Locale.US)
            .substringBeforeLast('.')

    private fun comicDir(item: MediaCandidate): String =
        item.url.substringBefore('?').substringBefore('#')
            .substringBeforeLast('/', "")

    private fun extractPageNumber(item: MediaCandidate): Pair<Int, String>? {
        val stem = comicStem(item)
        val label = item.label.lowercase(Locale.US)
        val query = item.url.substringAfter('?', "").lowercase(Locale.US)
        val explicit = listOf(
            Regex("""(?:page|pagina|página|pg|p)[-_ ]?0*(\d{1,4})(?:\D|$)"""),
            Regex("""(?:page|pagina|página|pg|p)=0*(\d{1,4})(?:\D|$)""")
        )
        for (rx in explicit) {
            rx.find(stem)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                return it to stem.replace(rx, "#")
            }
            rx.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                return it to "label"
            }
            rx.find(query)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                return it to "query"
            }
        }
        // Trailing or leading number in the file name: 001.jpg, page-12,
        // chapter_03_012, 12.webp. Reject dimensions and years.
        val nums = Regex("""\d{1,4}""").findAll(stem).toList()
        val candidate = nums.lastOrNull() ?: return null
        val value = candidate.value.toIntOrNull() ?: return null
        if (value in 1900..2100 && candidate.value.length == 4) return null
        val before = stem.getOrNull(candidate.range.first - 1)
        val after = stem.getOrNull(candidate.range.last + 1)
        if (before == 'x' || after == 'x') return null
        val template = stem.replaceRange(candidate.range, "#")
        return value to template
    }

    private fun isCoverName(item: MediaCandidate): Boolean {
        val text = (comicStem(item) + " " + item.label).lowercase(Locale.US)
        return Regex("""\b(cover|capa|front[-_ ]?cover|portada)\b""").containsMatchIn(text) ||
            extractPageNumber(item)?.first == 0
    }

    /**
     * Orders captured photos as a comic when the page really is one, for any
     * page count: cover first, then pages by detected number (or reading
     * position when unnumbered), and everything that is not a comic page
     * (banner, logo, avatar, ad, duplicate) at the end, never deleted.
     * Signals: numeric sequence sharing a name template, portrait shape
     * close to the group's typical ratio, real/display size, file size,
     * position in the page and naming context.
     */
    fun orderComicPhotos(items: List<MediaCandidate>): List<ComicPhotoInfo> {
        if (items.isEmpty()) return emptyList()
        val numbers = items.associateWith { extractPageNumber(it) }
        // Strongest numeric sequence: same folder + same name template.
        val groups = items.filter { numbers[it] != null }
            .groupBy { comicDir(it) + "|" + numbers[it]!!.second }
            .values
            .map { g -> g to g.mapNotNull { numbers[it]?.first }.distinct().size }
            .filter { it.second >= 3 }
            .sortedByDescending { it.second }
        val sequenceGroup = groups.firstOrNull()?.first.orEmpty().toSet()
        val sequenceNumbers = sequenceGroup.mapNotNull { numbers[it]?.first }
        val sequenceReliable = sequenceGroup.size >= 3 &&
            sequenceNumbers.distinct().size >= 3

        val ratios = items.mapNotNull {
            val w = if (it.width > 0) it.width else it.displayWidth
            val h = if (it.height > 0) it.height else it.displayHeight
            if (w >= 240 && h >= 320) w.toDouble() / h else null
        }.filter { it in 0.4..1.05 }.sorted()
        val typicalRatio = if (ratios.size >= 3) ratios[ratios.size / 2] else null
        val sizes = items.map { it.sizeBytes }.filter { it > 0 }.sorted()
        val typicalSize = if (sizes.size >= 3) sizes[sizes.size / 2] else 0L

        val nonComicWords = listOf(
            "banner", "logo", "avatar", "sprite", "favicon", "header", "footer",
            "advert", "promo", "social", "share", "icon", "badge", "button",
            "related", "recommend", "sidebar", "menu", "nav", "popup"
        )
        val seenStems = mutableMapOf<String, MediaCandidate>()
        val duplicateUrls = mutableSetOf<String>()
        for (item in items.sortedByDescending { it.sizeBytes }) {
            val stem = comicStem(item)
            if (stem.isBlank()) continue
            val prev = seenStems[stem]
            if (prev == null) seenStems[stem] = item
            else duplicateUrls.add(item.url)
        }

        data class Scored(val info: ComicPhotoInfo, val index: Int, val sortKey: Double)
        val scored = items.mapIndexed { index, item ->
            val w = if (item.width > 0) item.width else item.displayWidth
            val h = if (item.height > 0) item.height else item.displayHeight
            val ratio = if (w > 0 && h > 0) w.toDouble() / h else null
            val text = (comicStem(item) + " " + item.label + " " + item.context)
                .lowercase(Locale.US)
            var score = 0
            if (item in sequenceGroup) score += 45
            if (isCoverName(item)) score += 30
            if (ratio != null) {
                when {
                    ratio in 0.45..0.95 && w >= 300 && h >= 400 -> score += 30
                    ratio in 0.4..1.05 && w >= 200 && h >= 260 -> score += 16
                    ratio > 1.8 -> score -= 45
                    ratio > 1.25 -> score -= 22
                    w < 160 || h < 160 -> score -= 35
                }
                if (typicalRatio != null && ratio in 0.4..1.05 &&
                    kotlin.math.abs(ratio - typicalRatio) <= 0.12
                ) score += 14
            }
            if (item.displayWidth >= 260 && item.displayHeight >= 340) score += 14
            if (typicalSize > 0 && item.sizeBytes >= typicalSize / 3) score += 8
            if (item.source == "img") score += 6
            if (item.source == "meta" || item.source == "background") score -= 18
            if (nonComicWords.any { it in text }) score -= 55
            if (item.url in duplicateUrls) score -= 70
            val page = if (sequenceReliable && item in sequenceGroup) {
                numbers[item]?.first
            } else if (isCoverName(item)) 0 else null
            Scored(
                ComicPhotoInfo(
                    item = item,
                    pageNumber = page,
                    isComicPage = false,
                    isCover = isCoverName(item),
                    score = score
                ),
                index,
                0.0
            )
        }
        val comicLike = scored.count { it.info.score >= 35 }
        val hasComic = sequenceReliable || comicLike >= 5
        if (!hasComic) {
            return scored.map { it.info }
        }
        val withComic = scored.map {
            val comic = it.info.score >= 35 || it.info.isCover && it.info.score >= 10
            it.copy(info = it.info.copy(isComicPage = comic))
        }
        // Sort key: cover 0, numbered pages by number, unnumbered comic
        // pages interpolated by reading position between numbered ones.
        val numbered = withComic.filter { it.info.isComicPage && it.info.pageNumber != null }
        fun sortKey(s: Scored): Double {
            s.info.pageNumber?.let { return it.toDouble() }
            if (s.info.isCover) return 0.0
            val pos = if (s.info.item.domIndex >= 0) s.info.item.domIndex else s.index
            val before = numbered.filter {
                (if (it.info.item.domIndex >= 0) it.info.item.domIndex else it.index) < pos
            }.maxByOrNull { it.info.pageNumber!! }
            val after = numbered.filter {
                (if (it.info.item.domIndex >= 0) it.info.item.domIndex else it.index) > pos
            }.minByOrNull { it.info.pageNumber!! }
            return when {
                before != null && after != null ->
                    (before.info.pageNumber!! + after.info.pageNumber!!) / 2.0
                before != null -> before.info.pageNumber!! + 0.5
                after != null -> after.info.pageNumber!! - 0.5
                else -> 100000.0 + pos
            }
        }
        val comic = withComic.filter { it.info.isComicPage }
            .sortedWith(compareBy<Scored> { sortKey(it) }.thenBy { it.index })
        val rest = withComic.filter { !it.info.isComicPage }
            .sortedBy { it.index }
        return (comic + rest).map { it.info }
    }

    private fun humanSize(bytes: Long): String {
        if (bytes <= 0) return ""
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
    }
}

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

/* Hyper — পেজে ভিডিও চলা শুরু হলে বা ফুলস্ক্রিন হলে অ্যাপের নিজের প্লেয়ারে নিয়ে যায়। */
(function () {
  if (window.__bbPlayerOn) {
    if (window.__bbScanVideos && !window.__bbPlayerDisabled) window.__bbScanVideos();
    return;
  }
  window.__bbPlayerOn = 1;

  var taken = 0;
  var lastHref = location.href;
  var hrefChangedAt = 0;
  var WARM = 20000;
  var lastTap = 0;
  var tries = {};
  var hookedDocs = [];

  function checkHref() {
    if (location.href !== lastHref) {
      lastHref = location.href;
      hrefChangedAt = performance.now();
      taken = 0;
    }
  }

  function isWebOnlyPlayerHost() {
    return /(^|\.)(youtube\.com|youtu\.be|youtube-nocookie\.com|netflix\.com)$/i.test(location.hostname || '');
  }

  function direct(u) {
    if (!u) return '';
    u = String(u).trim();
    if (/^(blob|data|mediasource|filesystem|about|javascript):/i.test(u)) return '';
    try {
      u = new URL(u, location.href).href;
    } catch (e) {
      return '';
    }
    if (!/^https?:\/\//i.test(u)) return '';
    return u;
  }

  function isBlob(u) {
    return !!u && /^(blob|mediasource):/i.test(String(u).trim());
  }

  function resRank(u, el) {
    var s = '';
    if (el && el.getAttribute) {
      s = (el.getAttribute('data-res') || el.getAttribute('label') || el.getAttribute('size') || el.getAttribute('res') || '') + ' ';
    }
    s += String(u || '').toLowerCase();
    if (/(?:^|[^\d])(2160|4k)(?:p|[^\d]|$)/i.test(s)) return 2160;
    if (/(?:^|[^\d])1440(?:p|[^\d]|$)/i.test(s)) return 1440;
    if (/(?:^|[^\d])1080(?:p|[^\d]|$)/i.test(s)) return 1080;
    if (/(?:^|[^\d])720(?:p|[^\d]|$)/i.test(s)) return 720;
    if (/(?:^|[^\d])540(?:p|[^\d]|$)/i.test(s)) return 540;
    if (/(?:^|[^\d])480(?:p|[^\d]|$)/i.test(s)) return 480;
    if (/(?:^|[^\d])360(?:p|[^\d]|$)/i.test(s)) return 360;
    if (/(?:^|[^\d])240(?:p|[^\d]|$)/i.test(s)) return 240;
    if (/(?:^|[^\d])144(?:p|[^\d]|$)/i.test(s)) return 144;
    return 0;
  }

  function masterScore(u) {
    var low = String(u || '').toLowerCase();
    var path = low.split('?')[0].split('#')[0];
    var score = 0;
    if (/(?:^|\/)(master|main|manifest)(?:[._/-]|$)/i.test(path)) score += 120;
    if (/(?:^|[/_-])(abr|auto|multi|all)(?:[._/-]|$)/i.test(path)) score += 50;
    if (/(?:^|\/)playlist(?:[._/-]|$)/i.test(path)) score += 35;
    if (/\.mpd$/i.test(path)) score += 30;
    // Penalize audio/subtitle-only playlists
    if (/(?:^|[/_-])(audio|sound|sub|subs|subtitle|caption|vtt|a\d+|index-a\d*)(?:[._/-]|$)/i.test(path)) score -= 200;
    // Penalize single-quality child variant playlists (e.g. 360p/index.m3u8, chunklist_b400000.m3u8)
    if (/(chunklist|level_\d|variant|index-v\d|v\d+-a\d|_b\d{5,}|bw\d{5,}|prog_index|media-\d)/i.test(low)) score -= 100;
    if (/(?:^|[/_-])(144|240|360|480|540|720|1080|1440|2160)p?(?:[._/-]|$)/i.test(path)) score -= 70;
    if (/(?:^|[/_-])(low|tiny|mobile|small)(?:[._/-]|$)/i.test(path)) score -= 50;
    // Shallower paths are typically master playlists sitting above child quality folders
    var depth = path.split('/').length;
    score -= depth * 2;
    return score;
  }

  function perfMediaUrl() {
    try {
      var entries = performance.getEntriesByType('resource');
      var bestStream = '';
      var bestStreamScore = -99999;
      var bestVideo = '';
      var bestVideoRank = -1;
      var bestVideoSize = -1;
      var seen = {};
      checkHref();
      for (var i = 0; i < entries.length; i++) {
        var en = entries[i];
        if (hrefChangedAt && en && en.startTime < hrefChangedAt - 1500) continue;
        var name = en && en.name;
        if (!name) continue;
        var u = direct(name);
        if (!u || seen[u]) continue;
        seen[u] = 1;
        var low = u.toLowerCase();
        var path = low.split('?')[0].split('#')[0];
        if (/\.(ts|m4s|cmfv|cmfa|vtt|srt|jpg|jpeg|png|webp|gif|js|css|json)$/i.test(path)) continue;
        if (/googlevideo\.com\/videoplayback/i.test(low) && /[?&]range=/i.test(low)) continue;
        var isStream = /\.(m3u8|mpd)$/i.test(path) ||
          (/[?&](format|ext|type)=(m3u8|hls|mpd|dash)\b/i.test(low));
        if (isStream) {
          var sc = masterScore(u);
          if (sc > bestStreamScore) {
            bestStreamScore = sc;
            bestStream = u;
          }
          continue;
        }
        if (/\.(mp4|m4v|webm|mkv|mov)$/i.test(path) || en.initiatorType === 'video') {
          var r = resRank(u, null);
          var sz = en.transferSize || en.encodedBodySize || 0;
          if (r > bestVideoRank || (r === bestVideoRank && sz >= bestVideoSize)) {
            bestVideoRank = r;
            bestVideoSize = sz;
            bestVideo = u;
          }
        }
      }
      return bestStream || bestVideo;
    } catch (e) {
      return '';
    }
  }

  function pickSrc(v) {
    if (!v) return '';
    var ss = v.querySelectorAll ? v.querySelectorAll('source') : [];
    var bestSource = '';
    var bestRank = -1;
    for (var k = 0; k < ss.length; k++) {
      var x = direct(ss[k].src || (ss[k].getAttribute && (ss[k].getAttribute('src') || ss[k].getAttribute('data-src'))));
      if (!x) continue;
      var sr = resRank(x, ss[k]);
      if (sr > bestRank) {
        bestRank = sr;
        bestSource = x;
      }
    }
    var cur = direct(v.currentSrc);
    if (bestSource && bestRank > 0 && (!cur || bestRank > resRank(cur, null))) {
      return bestSource;
    }
    var attrs = ['currentSrc', 'src'];
    for (var i = 0; i < attrs.length; i++) {
      var s = direct(v[attrs[i]]);
      if (s) return s;
    }
    var dAttrs = ['data-hls', 'data-mp4', 'data-video-src', 'data-src', 'data-url'];
    for (var j = 0; j < dAttrs.length; j++) {
      var ds = direct(v.getAttribute && v.getAttribute(dAttrs[j]));
      if (ds) return ds;
    }
    return bestSource;
  }

  function findVideoDeep(root) {
    if (!root) return null;
    if (root.tagName === 'VIDEO') return root;
    try {
      var vids = root.querySelectorAll ? root.querySelectorAll('video') : [];
      var best = null;
      var bestArea = -1;
      for (var i = 0; i < vids.length; i++) {
        var r = vids[i].getBoundingClientRect ? vids[i].getBoundingClientRect() : { width: 0, height: 0 };
        var area = (r.width || 0) * (r.height || 0);
        if (!vids[i].paused) return vids[i];
        if (area >= bestArea) {
          bestArea = area;
          best = vids[i];
        }
      }
      if (best) return best;
    } catch (e) { }
    return null;
  }

  function take(v, force) {
    checkHref();
    if (window.__bbPlayerDisabled || isWebOnlyPlayerHost() || !v) return false;
    if (!window.BBPlayer || !window.BBPlayer.open) return false;

    var now = Date.now();
    var cooldown = force ? 700 : 2500;
    if (v.__bbLastOpen && now - v.__bbLastOpen < cooldown) return false;

    if (!force) {
      if (taken >= 2) return false;
      if (v.muted || v.volume === 0) return false;
      var d = v.duration;
      if (isFinite(d) && d > 0 && d < 3) return false;
      var r = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
      if (r && r.width > 0 && r.height > 0 && (r.width < 90 || r.height < 54)) return false;
      if (now - lastTap > WARM) return false;
    }

    var u = pickSrc(v);
    var blob = !u && (isBlob(v.currentSrc) || isBlob(v.src));
    if (!u && blob) {
      u = perfMediaUrl();
    }
    if (!u && !blob && !force) return false;
    if (!u && !blob && force) {
      u = perfMediaUrl();
    }

    var payload = u ? u : (blob || force ? 'blob:' : '');
    if (!payload) return false;

    v.__bbLastOpen = now;
    var ok = false;
    try {
      ok = !!window.BBPlayer.open(payload, document.title || '');
    } catch (e) {
      ok = false;
    }
    if (ok) {
      try { v.pause(); } catch (e) { }
      if (!force) taken++;
      if (force) {
        try {
          if (document.fullscreenElement && document.exitFullscreen) {
            document.exitFullscreen();
          } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
            document.webkitExitFullscreen();
          }
        } catch (e) { }
      }
    } else {
      v.__bbLastOpen = 0;
    }
    return ok;
  }

  function tryLater(v, force) {
    if (window.__bbPlayerDisabled || isWebOnlyPlayerHost() || !v) return;
    if (!v.__bbId) v.__bbId = String(Math.random()).slice(2);
    if (take(v, !!force)) return;
    var n = tries[v.__bbId] || 0;
    var delays = [150, 500, 1200, 2500, 4500];
    if (n >= delays.length) return;
    tries[v.__bbId] = n + 1;
    setTimeout(function () {
      if (!v.__bbLastOpen) tryLater(v, !!force);
    }, delays[n]);
  }

  function onVideo(v, force) {
    if (!v || v.tagName !== 'VIDEO') return;
    if (!v.__bbId) v.__bbId = String(Math.random()).slice(2);
    if (force) {
      tries[v.__bbId] = 0;
    }
    tryLater(v, !!force);
  }

  function markTap() {
    lastTap = Date.now();
  }

  function hookDoc(doc) {
    if (!doc || hookedDocs.indexOf(doc) >= 0) return;
    hookedDocs.push(doc);

    doc.addEventListener('touchstart', markTap, true);
    doc.addEventListener('pointerdown', markTap, true);
    doc.addEventListener('mousedown', markTap, true);
    doc.addEventListener('click', function () {
      markTap();
      setTimeout(scanIframes, 250);
    }, true);
    doc.addEventListener('keydown', markTap, true);

    doc.addEventListener('play', function (e) {
      if (e.target && e.target.tagName === 'VIDEO') onVideo(e.target, false);
    }, true);

    doc.addEventListener('playing', function (e) {
      if (e.target && e.target.tagName === 'VIDEO') onVideo(e.target, false);
    }, true);

    doc.addEventListener('loadedmetadata', function (e) {
      var v = e.target;
      if (v && v.tagName === 'VIDEO' && !v.paused) onVideo(v, false);
    }, true);

    doc.addEventListener('volumechange', function (e) {
      var v = e.target;
      if (v && v.tagName === 'VIDEO' && !v.paused && !v.muted && v.volume > 0) {
        onVideo(v, false);
      }
    }, true);

    doc.addEventListener('webkitbeginfullscreen', function (e) {
      if (e.target && e.target.tagName === 'VIDEO') {
        if (!isWebOnlyPlayerHost()) onVideo(e.target, true);
      }
    }, true);

    function handleFs() {
      if (window.__bbPlayerDisabled || isWebOnlyPlayerHost()) return;
      var fsEl = doc.fullscreenElement || doc.webkitFullscreenElement;
      if (!fsEl) return;
      var v = findVideoDeep(fsEl) || findVideoDeep(doc);
      if (v) onVideo(v, true);
    }
    doc.addEventListener('fullscreenchange', handleFs, true);
    doc.addEventListener('webkitfullscreenchange', handleFs, true);
  }

  function scanIframes() {
    try {
      var frames = document.querySelectorAll('iframe');
      for (var i = 0; i < frames.length && i < 10; i++) {
        try {
          if (frames[i].contentDocument) hookDoc(frames[i].contentDocument);
        } catch (e) { }
      }
    } catch (e) { }
  }

  window.__bbScanVideos = function () {
    hookDoc(document);
    scanIframes();
    if (window.__bbPlayerDisabled || isWebOnlyPlayerHost()) return;
    try {
      var vids = document.querySelectorAll('video');
      for (var i = 0; i < vids.length; i++) {
        if (!vids[i].paused && !vids[i].muted) onVideo(vids[i], false);
      }
    } catch (e) { }
  };

  hookDoc(document);
  scanIframes();
  setTimeout(scanIframes, 1200);
})();

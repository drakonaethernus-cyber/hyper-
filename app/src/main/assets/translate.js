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

/* Hyper — Google-এর ফ্রি অনুবাদ।
   ইংরেজি ছাড়া অন্য ভাষার পেজ নিজে থেকেই অনুবাদ হয় (অটো চালু থাকলে),
   অটো বন্ধ থাকলে নিচে "অনুবাদ" বোতাম ভেসে ওঠে। ভাষা আসে __bbTrCfg থেকে। */
(function () {
  if (window.__bbTrOn) return;
  window.__bbTrOn = 1;

  var C = window.__bbTrCfg || {};
  var TL = String(C.tl || 'en');
  var AUTO = !!C.auto;
  var TNAME = String(C.name || TL);

  function apiUrl() {
    return 'https://translate.googleapis.com/translate_a/single' +
           '?client=gtx&dt=t&sl=auto&tl=' + encodeURIComponent(TL) + '&q=';
  }
  var MAX_CHARS = 1200;
  var WORKERS = 2;
  var MAX_BATCHES = 160;
  var MAX_NODES_RUN = 900;
  var gen = 0;

  var SKIP = {
    SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, CODE: 1, PRE: 1, KBD: 1, SAMP: 1,
    TEXTAREA: 1, INPUT: 1, SELECT: 1, OPTION: 1, IFRAME: 1, CANVAS: 1,
    TEMPLATE: 1, HEAD: 1, TITLE: 1,
    SVG: 1, VIDEO: 1, AUDIO: 1
  };

  var seen = 0, done = 0, failed = 0;
  var lastError = '';
  var stopped = false, translating = false, translated = false;
  var totalBatches = 0, doneBatches = 0, shownPercent = -1;

  /* ---------------------------------------------------------------- pill */

  var pill = null, pillTimer = null, pillHideTimer = null;

  function clearTimers() {
    if (pillTimer) { clearTimeout(pillTimer); pillTimer = null; }
    if (pillHideTimer) { clearTimeout(pillHideTimer); pillHideTimer = null; }
  }

  function showPill(text, actionLabel, onAction, closable) {
    clearTimers();
    if (!pill) {
      pill = document.createElement('div');
      pill.setAttribute('data-bb-no', '1');
      pill.style.cssText = 'position:fixed;left:12px;bottom:76px;z-index:2147483647;' +
        'display:flex;align-items:center;max-width:80vw;' +
        'background:#160404;border:1px solid #FF1E1E;color:#fff;font:600 12.5px/1.3 sans-serif;' +
        'padding:8px 10px 8px 13px;border-radius:999px;' +
        'box-shadow:0 4px 16px rgba(0,0,0,.35)';
      (document.body || document.documentElement).appendChild(pill);
    }
    pill.innerHTML = '';
    pill.style.display = 'flex';

    var t = document.createElement('span');
    t.textContent = text;
    pill.appendChild(t);

    if (actionLabel) {
      var b = document.createElement('button');
      b.type = 'button';
      b.setAttribute('data-bb-no', '1');
      b.textContent = actionLabel;
      b.style.cssText = 'border:0;margin-left:8px;background:#FF1E1E;' +
        'color:#fff;font:700 12px sans-serif;padding:5px 10px;border-radius:999px';
      b.onclick = function (e) {
        e.preventDefault();
        e.stopPropagation();
        if (onAction) onAction();
      };
      pill.appendChild(b);
    }

    if (closable) {
      var x = document.createElement('button');
      x.type = 'button';
      x.setAttribute('data-bb-no', '1');
      x.textContent = '✕';
      x.style.cssText = 'border:0;margin-left:6px;background:transparent;color:#fff;' +
        'font:700 13px sans-serif;padding:4px 6px;border-radius:999px';
      x.onclick = function (e) {
        e.preventDefault();
        e.stopPropagation();
        hidePill(0);
      };
      pill.appendChild(x);
    }
  }

  function hidePill(delay) {
    if (!pill) return;
    clearTimers();
    var p = pill;
    var fn = function () {
      if (p && p.parentNode) p.parentNode.removeChild(p);
      if (pill === p) pill = null;
    };
    if (!delay) { fn(); return; }
    pillTimer = setTimeout(fn, delay);
  }

  /* ------------------------------------------------------ ভাষা চেনা */

  function metaLang() {
    var ms = document.getElementsByTagName('meta');
    for (var i = 0; i < ms.length; i++) {
      var key = (ms[i].getAttribute('http-equiv') || ms[i].getAttribute('name') || '')
        .toLowerCase();
      if (key === 'content-language' || key === 'language') {
        var v = (ms[i].getAttribute('content') || '').toLowerCase();
        if (v) return v;
      }
    }
    return '';
  }

  function base(code) {
    if (!code) return '';
    var c = String(code).toLowerCase().split(/[-_]/)[0].replace(/[^a-z]/g, '');
    if (c === 'iw') c = 'he';
    if (c === 'in') c = 'id';
    if (c === 'jw') c = 'jv';
    if (c === 'ji') c = 'yi';
    return c;
  }

  function sameLang(a, b) {
    return !!a && !!b && base(a) === base(b);
  }

  /** পেজের ভাষা — আগে html lang, না পেলে লেখা দেখে আন্দাজ */
  function detect() {
    var t = (document.documentElement.getAttribute('lang') || '').toLowerCase();
    if (!t) t = metaLang();
    t = base(t);

    var sample = '';
    try {
      var body = document.body;
      sample = body ? (body.innerText || body.textContent || '') : '';
    } catch (e) { }
    sample = sample.slice(0, 3000);

    var latin = 0, bengali = 0, other = 0;
    for (var i = 0; i < sample.length; i++) {
      var c = sample.charCodeAt(i);
      if (c < 9) continue;
      if ((c >= 65 && c <= 90) || (c >= 97 && c <= 122) || (c >= 0xC0 && c <= 0x24F)) latin++;
      else if (c >= 0x0980 && c <= 0x09FF) bengali++;
      else if (c > 0x02FF) other++;
    }
    var latinOnly = latin > 0 && bengali === 0 && other === 0;

    if (!t || t === 'und') {
      if (bengali > latin && bengali > other) t = 'bn';
      else if (latinOnly) {
        var low = ' ' + sample.toLowerCase() + ' ';
        var ptHits = (low.match(/ (de|que|não|para|com|uma|os|as|do|da|em|por|pelo|pela|ao|mais|como) /g) || []).length;
        t = (base(TL) === 'pt' && ptHits >= 6) ? 'pt' : 'en';
      }
    }
    return { code: t, latinOnly: latinOnly };
  }

  /* ------------------------------------------------------ অনুবাদ */

  function usable(node) {
    var s = node.nodeValue;
    if (!s) return false;
    s = s.replace(/\s+/g, ' ').trim();
    if (s.length < 2 || s.length > 4000) return false;
    if (!/[A-Za-z\u00C0-\u024F\u0370-\uFFFF]/.test(s)) return false;
    return true;
  }

  function skipped(node) {
    var p = node.parentNode;
    if (!p || p.nodeType !== 1) return true;
    if (SKIP[p.nodeName.toUpperCase()]) return true;
    if (p.isContentEditable) return true;
    if (p.getAttribute && p.getAttribute('data-bb-no')) return true;
    if (p.closest && p.closest('[translate="no"],[data-bb-no],[hidden],[aria-hidden="true"]')) return true;
    return false;
  }

  var visCache = typeof WeakMap !== 'undefined' ? new WeakMap() : null;
  function visibleText(node) {
    var p = node.parentNode;
    if (!p || p.nodeType !== 1) return false;
    if (visCache && visCache.has(p)) return visCache.get(p);
    var ok = false;
    try {
      var r = p.getClientRects();
      ok = !!(r && r.length && (r[0].width > 0 || r[0].height > 0));
    } catch (e) { ok = true; }
    if (visCache) visCache.set(p, ok);
    return ok;
  }

  function collect(root, out) {
    if (!root || out.length >= MAX_NODES_RUN) return out;
    if (root.nodeType === 3) {
      if (!root.__bbSeen && !skipped(root) && usable(root) && visibleText(root)) {
        root.__bbSeen = 1;
        out.push(root);
      }
      return out;
    }
    var walk = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
    var scanned = 0;
    var n = walk.nextNode();
    while (n && out.length < MAX_NODES_RUN && scanned < 12000) {
      scanned += 1;
      if (!n.__bbSeen && !skipped(n) && usable(n) && visibleText(n)) {
        n.__bbSeen = 1;
        out.push(n);
      }
      n = walk.nextNode();
    }
    return out;
  }

  function yieldPage() {
    return new Promise(function (resolve) {
      if (window.requestIdleCallback) requestIdleCallback(function () { resolve(); }, { timeout: 120 });
      else setTimeout(resolve, 16);
    });
  }

  function parse(body, lines) {
    var d = JSON.parse(body);
    var segs = d && d[0];
    if (!segs || !segs.length) throw new Error('shape');
    var flat = '';
    for (var i = 0; i < segs.length; i++) flat += (segs[i][0] || '');
    if (flat.split('\n').length !== lines) {
      flat = segs.map(function (x) {
        return String(x[0] || '').replace(/\n+$/, '');
      }).join('\n');
    }
    return flat;
  }

  // সাইটের CSP fetch আটকালে অ্যাপের ভেতরকার ব্রিজ দিয়ে আনা হয়
  var bridged = false;

  var bridgeSeq = 0;
  var bridgeWait = {};
  window.__bbTrBridgeCb = function (id, body) {
    var w = bridgeWait[id];
    if (!w) return;
    delete bridgeWait[id];
    clearTimeout(w.timer);
    if (body) w.resolve(body); else w.reject(new Error('bridge empty'));
  };

  function viaBridge(url, lines) {
    if (!(window.BBTranslate && window.BBTranslate.getAsync)) {
      return Promise.reject(new Error('no bridge'));
    }
    var id = ++bridgeSeq;
    return new Promise(function (resolve, reject) {
      var timer = setTimeout(function () {
        delete bridgeWait[id];
        reject(new Error('bridge timeout'));
      }, 16000);
      bridgeWait[id] = {
        timer: timer,
        resolve: function (body) {
          try { resolve(parse(body, lines)); } catch (e) { reject(e); }
        },
        reject: reject
      };
      try { window.BBTranslate.getAsync(url, id); }
      catch (e) { delete bridgeWait[id]; clearTimeout(timer); reject(e); }
    });
  }

  function translate(text) {
    var url = apiUrl() + encodeURIComponent(text);
    var lines = text.split('\n').length;
    if (bridged) return viaBridge(url, lines);
    var ctrl = window.AbortController ? new AbortController() : null;
    var kill = ctrl ? setTimeout(function () { ctrl.abort(); }, 10000) : null;
    return fetch(url, { credentials: 'omit', signal: ctrl ? ctrl.signal : undefined })
      .then(function (r) {
        if (!r.ok) throw new Error('http ' + r.status);
        return r.text();
      })
      .then(function (body) { if (kill) clearTimeout(kill); return parse(body, lines); })
      .catch(function (e) {
        if (kill) clearTimeout(kill);
        lastError = String(e && e.message || e || '');
        bridged = true;
        return viaBridge(url, lines);
      });
  }

  function batches(nodes) {
    var list = [], cur = [], curText = [], len = 0;
    for (var i = 0; i < nodes.length; i++) {
      var raw = nodes[i].nodeValue;
      var s = raw.replace(/\s+/g, ' ').trim();
      if (!s) continue;
      if (cur.length && len + s.length + 1 > MAX_CHARS) {
        list.push({ nodes: cur, text: curText.join('\n') });
        cur = []; curText = []; len = 0;
      }
      cur.push(nodes[i]);
      curText.push(s);
      len += s.length + 1;
    }
    if (cur.length) list.push({ nodes: cur, text: curText.join('\n') });
    return list;
  }

  function progress() {
    // Sem porcentagem presa na tela: o indicador aparece breve no início
    // e na conclusão, o trabalho segue em segundo plano.
  }

  function applyBatch(b, myGen) {
    return translate(b.text).then(function (res) {
      if (myGen !== gen) return;
      var parts = res.split('\n');
      if (parts.length !== b.nodes.length) { failed += 1; return; }
      for (var i = 0; i < b.nodes.length; i++) {
        var node = b.nodes[i];
        if (!node.parentNode) continue;
        var src = node.nodeValue;
        var lead = (/^\s*/.exec(src) || [''])[0];
        var trail = (/\s*$/.exec(src) || [''])[0];
        if (node.__bbOrig === undefined) node.__bbOrig = src;
        node.nodeValue = lead + parts[i].trim() + trail;
      }
      done += b.nodes.length;
    }).catch(function (e) {
      lastError = String(e && e.message || e || '');
      failed += 1;
      if (failed > 8) stopped = true;
    }).then(function () {
      doneBatches += 1;
      progress();
      return yieldPage();
    });
  }

  function run(root) {
    var myGen = gen;
    if (typeof WeakMap !== 'undefined') visCache = new WeakMap();
    var nodes = [];
    if (root && root.length !== undefined && root.nodeType === undefined) {
      for (var r = 0; r < root.length && nodes.length < MAX_NODES_RUN; r++) collect(root[r], nodes);
    } else {
      collect(root || document.body, nodes);
    }
    var left = MAX_BATCHES - seen;
    if (left <= 0) return Promise.resolve(false);
    var list = batches(nodes).slice(0, left);
    if (!list.length) return Promise.resolve(false);
    seen += list.length;
    totalBatches += list.length;

    var idx = 0;
    function worker() {
      if (stopped || myGen !== gen || idx >= list.length) return Promise.resolve();
      var b = list[idx++];
      return applyBatch(b, myGen).then(worker);
    }
    var all = [];
    for (var w = 0; w < WORKERS; w++) all.push(worker());
    return Promise.all(all).then(function () { return true; });
  }

  function translateAll() {
    if (translating) return;
    // মেনু থেকে ভাষা বদলে দিলেও যাতে নতুন ভাষাতেই হয়
    var now = window.__bbTrCfg || {};
    if (now.tl) TL = String(now.tl);
    if (now.name) TNAME = String(now.name);
    translating = true;
    translated = false;
    stopped = false;
    shownPercent = -1;
    showPill('Traduzindo para ' + TNAME + '…');
    pillTimer = setTimeout(function () { hidePill(0); }, 1400);
    run(document.body).then(function (ran) {
      if (!ran && done === 0) {
        translating = false;
        showPill('Nada para traduzir nesta página');
        hidePill(2500);
        return;
      }
      translating = false;
      translated = done > 0;
      if (translated) {
        showPill('Traduziu para ' + TNAME, 'Desfazer', untranslate, false);
        pillTimer = setTimeout(function () { hidePill(0); }, 4500);
        watchChanges();
      } else {
        showPill('Não foi possível traduzir. Verifique a conexão.', 'Tentar de novo', function () {
          seen = 0; done = 0; failed = 0; totalBatches = 0; doneBatches = 0;
          var walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
          var n = walk.nextNode();
          while (n) { if (n.__bbOrig === undefined) n.__bbSeen = 0; n = walk.nextNode(); }
          translateAll();
        }, true);
      }
    });
  }

  function untranslate() {
    gen += 1;
    var walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
    var n = walk.nextNode();
    while (n) {
      if (n.__bbOrig !== undefined) {
        n.nodeValue = n.__bbOrig;
        n.__bbOrig = undefined;
        n.__bbSeen = 0;
      }
      n = walk.nextNode();
    }
    translated = false;
    translating = false;
    stopped = false;
    seen = 0; done = 0; failed = 0; totalBatches = 0; doneBatches = 0;
    hidePill(0);
    return true;
  }

  /* নতুন আসা লেখাও অনুবাদ হয় (অনন্ত স্ক্রল, কমেন্ট ইত্যাদি) */
  var timer = null;
  var watched = false;

  var autoWanted = false;
  var pendingRoots = [];
  function schedule(roots) {
    if (!translated && !autoWanted) return;
    if (roots) {
      for (var i = 0; i < roots.length && pendingRoots.length < 40; i++) pendingRoots.push(roots[i]);
    }
    if (timer) return;
    timer = setTimeout(function () {
      timer = null;
      if (translating) { schedule(); return; }
      var rootsNow = pendingRoots;
      pendingRoots = [];
      if (translated) {
        translating = true;
        run(rootsNow.length ? rootsNow : document.body).then(function () { translating = false; });
      } else if (autoWanted) translateAll();
    }, 1500);
  }

  function watchChanges() {
    if (watched || !window.MutationObserver) return;
    watched = true;
    try {
      new MutationObserver(function (records) {
        var roots = [];
        for (var i = 0; i < records.length; i++) {
          var r = records[i];
          var t = r.target;
          if (t && t.closest && t.closest('[data-bb-no]')) continue;
          if (!r.addedNodes) continue;
          for (var j = 0; j < r.addedNodes.length; j++) {
            var a = r.addedNodes[j];
            if (a.nodeType === 1 && a.getAttribute && a.getAttribute('data-bb-no')) continue;
            if (a.nodeType === 1 || a.nodeType === 3) roots.push(a);
          }
        }
        if (roots.length) schedule(roots);
      }).observe(document.body, { childList: true, subtree: true });
    } catch (e) { }
  }

  function offer() {
    showPill('Traduzir para ' + TNAME + '?', 'Traduzir', translateAll, true);
    pillTimer = setTimeout(function () { hidePill(0); }, 15000);
  }

  /* অ্যাপের মেনু থেকেও ডাকা যায় */
  window.__bbTranslateNow = function () {
    if (translating) return;
    if (translated) return;
    translateAll();
  };
  window.__bbOriginal = function () { return untranslate(); };
  window.__bbTranslated = function () { return translated; };

  var bootUrl = '';
  var bootTries = 0;
  function boot() {
    var href = String(location.href || '');
    if (window.__bbBooted && bootUrl === href) return;
    if (bootUrl && bootUrl !== href) {
      gen += 1;
      pendingRoots = [];
      translated = false; translating = false; stopped = false; autoWanted = false;
      seen = 0; done = 0; failed = 0; totalBatches = 0; doneBatches = 0;
    }
    bootUrl = href;
    window.__bbBooted = 1;
    var now = window.__bbTrCfg || {};
    if (now.tl) TL = String(now.tl);
    if (now.name) TNAME = String(now.name);
    AUTO = !!now.auto;
    var d = detect();
    var textLen = 0;
    try { textLen = (document.body.innerText || '').trim().length; } catch (e) { }
    if (!d.code && textLen < 40 && bootTries < 6) {
      bootTries += 1;
      window.__bbBooted = 0;
      setTimeout(boot, 1200);
      return;
    }
    bootTries = 0;
    if (sameLang(d.code, TL)) return;
    if (!d.code) return;
    if (AUTO) {
      autoWanted = true;
      watchChanges();
      translateAll();
    } else {
      offer();
    }
  }
  window.__bbTrBoot = boot;
  window.__bbTrStatus = function () {
    return JSON.stringify({ tl: TL, auto: AUTO, translated: translated, done: done, failed: failed, error: lastError });
  };

  if (document.body) boot();
  else document.addEventListener('DOMContentLoaded', boot, false);
})();

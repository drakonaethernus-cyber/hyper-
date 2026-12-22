/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
(function () {
  if (window.__cryndalShieldActive) return;
  window.__cryndalShieldActive = true;

  var isCrossOriginFrame = false;
  try {
    isCrossOriginFrame = (window.self !== window.top) && (window.top.location.origin !== window.location.origin);
  } catch (e) {
    isCrossOriginFrame = (window.self !== window.top);
  }

  function verdictFor(u) {
    try {
      if (window.BBShield && typeof window.BBShield.popupVerdict === 'function') {
        return String(window.BBShield.popupVerdict(u || ''));
      }
    } catch (e) {}
    return '';
  }
  function reportBlocked(u, reason) {
    try {
      if (window.BBShield && typeof window.BBShield.onPopupBlocked === 'function') {
        window.BBShield.onPopupBlocked(u || '', reason);
      }
    } catch (e) {}
  }

  var origOpen = window.open;
  if (typeof origOpen === 'function') {
    window.open = function (url, target, features) {
      var u = '';
      try { u = url ? String(url) : ''; } catch (e) { u = ''; }
      // Native gate decides before opening, gesture or not: invisible
      // overlays and delayed popunders also carry a user gesture.
      var verdict = verdictFor(u);
      if (verdict === 'block' || verdict === 'ask') {
        reportBlocked(u, verdict === 'ask' ? 'Popup needs confirmation' : 'Popup blocked');
        return null;
      }
      if (verdict === 'allow') return origOpen.apply(window, arguments);
      var activeGesture = false;
      try {
        activeGesture = !!(navigator.userActivation && navigator.userActivation.isActive);
      } catch (e) {
        activeGesture = false;
      }
      var shouldBlock = false;
      var reason = '';
      if (isCrossOriginFrame && u && /^https?:\/\//i.test(u)) {
        shouldBlock = true;
        reason = 'Cross-origin iframe window.open';
      } else if (!activeGesture && u && /^https?:\/\//i.test(u)) {
        shouldBlock = true;
        reason = 'Scripted popup without user gesture';
      } else if (u === '' || u === 'about:blank') {
        if (!activeGesture || isCrossOriginFrame) {
          shouldBlock = true;
          reason = 'Blank popunder blocked';
        }
      }
      if (shouldBlock) {
        reportBlocked(u, reason);
        return null;
      }
      return origOpen.apply(window, arguments);
    };
  }

  // target=_blank links, forms and invisible full-page overlays.
  try {
    document.addEventListener('click', function (ev) {
      var el = ev.target;
      var anchor = null;
      while (el && el !== document) {
        if (el.tagName === 'A' && el.href) { anchor = el; break; }
        el = el.parentNode;
      }
      if (!anchor) return;
      var href = '';
      try { href = String(anchor.href || ''); } catch (e) {}
      if (!/^https?:\/\//i.test(href)) return;
      var crossOrigin = false;
      try { crossOrigin = new URL(href).origin !== window.location.origin; } catch (e) {}
      if (!crossOrigin) return;
      var rect = null;
      try { rect = anchor.getBoundingClientRect(); } catch (e) {}
      var style = null;
      try { style = window.getComputedStyle(anchor); } catch (e) {}
      var coversPage = rect && rect.width >= window.innerWidth * 0.6 &&
        rect.height >= window.innerHeight * 0.5;
      var invisible = style && (parseFloat(style.opacity || '1') < 0.05 ||
        style.visibility === 'hidden' || parseFloat(style.fontSize || '16') < 2);
      var newWindow = (anchor.target || '').toLowerCase() === '_blank';
      if (!newWindow && !coversPage && !invisible) return;
      var verdict = verdictFor(href);
      if (verdict === 'block' || verdict === 'ask') {
        ev.preventDefault();
        ev.stopPropagation();
        reportBlocked(href, coversPage || invisible
          ? 'Invisible overlay popup blocked'
          : (verdict === 'ask' ? 'Popup needs confirmation' : 'Popup blocked'));
      }
    }, true);
    document.addEventListener('submit', function (ev) {
      var form = ev.target;
      if (!form || (form.target || '').toLowerCase() !== '_blank') return;
      var action = '';
      try { action = String(form.action || window.location.href); } catch (e) {}
      var verdict = verdictFor(action);
      if (verdict === 'block' || verdict === 'ask') {
        ev.preventDefault();
        reportBlocked(action, verdict === 'ask' ? 'Popup needs confirmation' : 'Popup blocked');
      }
    }, true);
  } catch (e) {}

  // Neutralize common popunder/anti-adblock window property traps safely
  try {
    if (!('__cryndalAdblockNoop' in window)) {
      window.__cryndalAdblockNoop = true;
      var noop = function () {};
      var fakeAdFlag = function () { return false; };
      ['popunder', 'betterJsPop'].forEach(function (name) {
        try {
          if (typeof window[name] === 'function') window[name] = noop;
        } catch (e) {}
      });
      try {
        if (window.canRunAds === undefined) {
          Object.defineProperty(window, 'canRunAds', { get: function () { return true; }, configurable: true });
        }
        if (window.adblockDetector === undefined) {
          Object.defineProperty(window, 'adblockDetector', { value: { check: fakeAdFlag }, configurable: true });
        }
      } catch (e) {}
    }
  } catch (e) {}
})();

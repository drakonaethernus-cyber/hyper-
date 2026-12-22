/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * The MPL-2.0 also grants the rights of the GNU GPL, LGPL and AGPL
 * licences under its Secondary Licences terms. Distributed as is, without
 * warranty of any kind. Cryndal Software, the Cryndal name and the Cryndal
 * logo are trademarks of Cryndal Software.
 */

/* Hyper — Website Notifications API bridge (Notification + Permissions + ServiceWorker) */
(function () {
  if (window.__bbNotifyReady) return;
  window.__bbNotifyReady = true;

  var bridge = window.BBNotify;
  if (!bridge) return;

  var seq = 0;
  var pendingReqs = Object.create(null);
  var activeNotifs = Object.create(null);

  function currentPermission() {
    try {
      var p = bridge.permission();
      if (p === 'granted' || p === 'denied' || p === 'default') return p;
    } catch (e) {}
    return 'default';
  }

  function permToQueryState(p) {
    return p === 'default' ? 'prompt' : p;
  }

  function emitEvent(target, type) {
    try {
      var ev = typeof Event === 'function' ? new Event(type) : { type: type };
      var handler = target['on' + type];
      if (typeof handler === 'function') {
        try { handler.call(target, ev); } catch (e) {}
      }
      var list = target.__listeners && target.__listeners[type];
      if (list && list.length) {
        for (var i = 0; i < list.length; i++) {
          try {
            if (typeof list[i] === 'function') list[i].call(target, ev);
            else if (list[i] && typeof list[i].handleEvent === 'function') list[i].handleEvent(ev);
          } catch (e) {}
        }
      }
    } catch (e) {}
  }

  function attachEventTarget(obj) {
    obj.__listeners = Object.create(null);
    obj.addEventListener = function (type, fn) {
      if (!type || !fn) return;
      var arr = obj.__listeners[type] || (obj.__listeners[type] = []);
      if (arr.indexOf(fn) === -1) arr.push(fn);
    };
    obj.removeEventListener = function (type, fn) {
      var arr = obj.__listeners[type];
      if (!arr) return;
      var idx = arr.indexOf(fn);
      if (idx >= 0) arr.splice(idx, 1);
    };
    obj.dispatchEvent = function (ev) {
      if (!ev || !ev.type) return true;
      emitEvent(obj, ev.type);
      return true;
    };
  }

  function BBNotification(title, options) {
    if (!(this instanceof BBNotification)) {
      throw new TypeError("Failed to construct 'Notification': Please use the 'new' operator.");
    }
    if (arguments.length < 1) {
      throw new TypeError("Failed to construct 'Notification': 1 argument required.");
    }

    var opts = options && typeof options === 'object' ? options : {};
    var self = this;
    attachEventTarget(self);

    self.title = String(title);
    self.body = opts.body != null ? String(opts.body) : '';
    self.tag = opts.tag != null ? String(opts.tag) : '';
    self.icon = opts.icon != null ? String(opts.icon) : '';
    self.dir = opts.dir != null ? String(opts.dir) : 'auto';
    self.lang = opts.lang != null ? String(opts.lang) : '';
    self.data = opts.data !== undefined ? opts.data : null;
    self.silent = !!opts.silent;
    self.requireInteraction = !!opts.requireInteraction;
    self.timestamp = Date.now();
    self.onclick = null;
    self.onshow = null;
    self.onclose = null;
    self.onerror = null;

    var id = 'n_' + (++seq);
    self.__bbId = id;
    var closed = false;

    self.close = function () {
      if (closed) return;
      closed = true;
      delete activeNotifs[id];
      try { bridge.close(id); } catch (e) {}
      setTimeout(function () { emitEvent(self, 'close'); }, 0);
    };

    if (currentPermission() !== 'granted') {
      setTimeout(function () { emitEvent(self, 'error'); }, 0);
      return;
    }

    activeNotifs[id] = self;
    try {
      var ok = bridge.show(id, self.title, self.body, self.tag, self.icon);
      setTimeout(function () {
        emitEvent(self, ok ? 'show' : 'error');
      }, 0);
    } catch (e) {
      delete activeNotifs[id];
      setTimeout(function () { emitEvent(self, 'error'); }, 0);
    }
  }

  Object.defineProperty(BBNotification, 'permission', {
    configurable: true,
    enumerable: true,
    get: function () {
      return currentPermission();
    }
  });

  Object.defineProperty(BBNotification, 'maxActions', {
    configurable: true,
    enumerable: true,
    get: function () {
      return 2;
    }
  });

  BBNotification.requestPermission = function (deprecatedCallback) {
    var cur = currentPermission();
    if (cur === 'granted' || cur === 'denied') {
      if (typeof deprecatedCallback === 'function') {
        setTimeout(function () {
          try { deprecatedCallback(cur); } catch (e) {}
        }, 0);
      }
      return Promise.resolve(cur);
    }
    return new Promise(function (resolve) {
      var reqId = 'r_' + (++seq);
      pendingReqs[reqId] = { resolve: resolve, cb: deprecatedCallback };
      try {
        bridge.requestPermission(reqId);
      } catch (e) {
        delete pendingReqs[reqId];
        if (typeof deprecatedCallback === 'function') {
          try { deprecatedCallback('denied'); } catch (err) {}
        }
        resolve('denied');
      }
    });
  };

  window.__bbNotifyResolve = function (reqId, status) {
    var finalStatus = status === 'granted' ? 'granted' : 'denied';
    var entry = pendingReqs[reqId];
    if (entry) {
      delete pendingReqs[reqId];
      if (typeof entry.cb === 'function') {
        try { entry.cb(finalStatus); } catch (e) {}
      }
      try { entry.resolve(finalStatus); } catch (e) {}
    }
    if (permStatusObj) {
      var nextState = permToQueryState(finalStatus);
      if (permStatusObj.state !== nextState) {
        permStatusObj.state = nextState;
        emitEvent(permStatusObj, 'change');
      }
    }
  };

  window.__bbNotifyClick = function (id) {
    var n = activeNotifs[id];
    if (n) emitEvent(n, 'click');
  };

  try {
    window.Notification = BBNotification;
  } catch (e) {}

  try {
    if (typeof ServiceWorkerRegistration !== 'undefined' && ServiceWorkerRegistration.prototype) {
      ServiceWorkerRegistration.prototype.showNotification = function (title, options) {
        if (currentPermission() !== 'granted') {
          return Promise.reject(new DOMException('No notification permission has been granted.', 'NotAllowedError'));
        }
        try {
          new BBNotification(title, options);
          return Promise.resolve();
        } catch (e) {
          return Promise.reject(e);
        }
      };
      ServiceWorkerRegistration.prototype.getNotifications = function (filter) {
        var list = [];
        var tagFilter = filter && filter.tag ? String(filter.tag) : '';
        for (var k in activeNotifs) {
          if (Object.prototype.hasOwnProperty.call(activeNotifs, k)) {
            var item = activeNotifs[k];
            if (!tagFilter || item.tag === tagFilter) list.push(item);
          }
        }
        return Promise.resolve(list);
      };
    }
  } catch (e) {}

  var permStatusObj = null;
  try {
    if (navigator.permissions && typeof navigator.permissions.query === 'function') {
      var origQuery = navigator.permissions.query.bind(navigator.permissions);
      navigator.permissions.query = function (descriptor) {
        if (descriptor && descriptor.name === 'notifications') {
          if (!permStatusObj) {
            permStatusObj = {
              name: 'notifications',
              state: permToQueryState(currentPermission()),
              onchange: null
            };
            attachEventTarget(permStatusObj);
          } else {
            permStatusObj.state = permToQueryState(currentPermission());
          }
          return Promise.resolve(permStatusObj);
        }
        return origQuery(descriptor);
      };
    }
  } catch (e) {}
})();

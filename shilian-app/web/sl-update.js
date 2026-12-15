/* 食练 · 检查更新（GitHub Releases）
 *
 * 只读公开 release：不需要服务器，也不把 token 放进 App。
 * 版本号仍以 build.gradle 的 versionName 为准（构建期注入 window.SL_VER）。
 */
(function (g) {
  'use strict';

  var API = 'https://api.github.com/repos/hojhz/shilian/releases/latest';
  var RELEASES = 'https://github.com/hojhz/shilian/releases';
  var CACHE_KEY = 'sl.update.release.v2';
  var DAY = 24 * 60 * 60 * 1000;

  function current() {
    return String(g.SL_VER || '0.0.0').replace(/^v/i, '').trim();
  }

  function nums(v) {
    return String(v || '').replace(/^v/i, '').split(/[.+-]/).map(function (x) {
      return parseInt(x, 10) || 0;
    });
  }

  function compare(a, b) {
    var x = nums(a), y = nums(b);
    for (var i = 0; i < 3; i++) {
      var xa = x[i] || 0, yb = y[i] || 0;
      if (xa !== yb) return xa > yb ? 1 : -1;
    }
    return 0;
  }

  function mb(n) {
    return n ? (n / 1048576).toFixed(1) + ' MB' : '';
  }

  function readCache() {
    try {
      var x = JSON.parse(localStorage.getItem(CACHE_KEY) || 'null');
      return x && x.version ? x : null;
    } catch (e) {
      return null;
    }
  }

  function writeCache(x) {
    try { localStorage.setItem(CACHE_KEY, JSON.stringify(x)); } catch (e) {}
  }

  function httpsUrl(u) {
    return /^https:\/\//i.test(String(u || ''));
  }

  function pickAsset(rel, ver) {
    var assets = (rel && rel.assets) || [];
    var apks = assets.filter(function (a) {
      return /\.apk$/i.test(a.name || '');
    });
    if (!apks.length) return null;
    var exact = 'shilian-' + ver + '-release.apk';
    return apks.filter(function (a) { return a.name === exact; })[0] ||
      apks.filter(function (a) { return /^shilian-.*-release\.apk$/i.test(a.name || ''); })[0] ||
      apks[0];
  }

  /* 更新说明优先用 App 内 changelog 的大白话（用户维护的那份），
   * release.body 只是技术兜底。这样用户看到的是「这版改了啥」而不是 git 术语。 */
  function notesFor(ver, rel) {
    var cl = (g.SL_CHANGELOG && Array.isArray(g.SL_CHANGELOG)) ? g.SL_CHANGELOG : [];
    for (var i = 0; i < cl.length; i++) {
      if (cl[i] && cl[i].v === ver) {
        var items = Array.isArray(cl[i].items) ? cl[i].items : [];
        if (items.length) return items.join('\n');
      }
    }
    return String((rel && rel.body) || '').replace(/\r/g, '').trim().slice(0, 600);
  }

  function fromRelease(rel) {
    var ver = String((rel && rel.tag_name) || '').replace(/^v/i, '').trim();
    if (!ver) throw new Error('bad release tag');
    var asset = pickAsset(rel, ver);
    if (!asset || !httpsUrl(asset.browser_download_url)) throw new Error('no apk asset');
    return {
      at: Date.now(),
      forVersion: current(),
      version: ver,
      url: asset.browser_download_url,
      digest: asset.digest || '',
      size: asset.size || 0,
      sizeText: mb(asset.size || 0),
      notes: notesFor(ver, rel),
      releaseUrl: rel.html_url || RELEASES
    };
  }

  function settle(x) {
    var cur = current();
    return {
      status: compare(x.version, cur) > 0 ? 'update' : 'latest',
      current: cur,
      version: x.version,
      url: x.url,
      digest: x.digest || '',
      size: x.size || 0,
      sizeText: x.sizeText || mb(x.size || 0),
      notes: x.notes || '',
      releaseUrl: x.releaseUrl || RELEASES,
      checkedAt: x.at || 0
    };
  }

  function network() {
    var f = g.fetch || (typeof fetch === 'function' ? fetch : null);
    if (!f) return Promise.reject(new Error('fetch unavailable'));
    return f(API, {
      headers: { Accept: 'application/vnd.github+json' },
      cache: 'no-store'
    }).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.json();
    }).then(function (rel) {
      var x = fromRelease(rel);
      writeCache(x);
      return settle(x);
    });
  }

  function check(force) {
    var cur = current();
    var c = readCache();
    if (!force && c && c.forVersion === cur && Date.now() - (c.at || 0) < DAY) {
      return Promise.resolve(settle(c));
    }
    return network().catch(function (err) {
      if (c && compare(c.version, cur) >= 0) return settle(c);
      return {
        status: 'error',
        current: cur,
        message: (err && err.message) || 'network',
        releaseUrl: RELEASES
      };
    });
  }

  g.SLU = {
    check: check,
    releases: RELEASES,
    current: current,
    compare: compare
  };
})(window);

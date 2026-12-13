/* 食练 · 存储层
 *
 * 把 localStorage 整体镜像到一个文件，页面代码一行都不用改：
 *   启动 → 读文件 → 灌回 localStorage → 放行页面脚本
 *   之后任何 localStorage 写入 → 防抖 400ms → 落盘
 *
 * 文件位置：Directory.Data（应用私有，无需任何权限，卸载即清）
 * 备份导出见 data-export.html / me.html，走 shell.js 的 SL.backup()
 */
(function (g) {
  'use strict';

  var FILE = 'store.json';
  var CAP = g.Capacitor;
  var FS = null;
  var native = false;

  /* ---------- 原生能力探测 ---------- */
  function detect() {
    CAP = g.Capacitor;
    if (!CAP || !CAP.isNativePlatform || !CAP.isNativePlatform()) return false;
    FS = CAP.Plugins && CAP.Plugins.Filesystem;
    return !!FS;
  }

  /* ---------- 文件读写 ---------- */
  function readFile() {
    if (!native) return Promise.resolve(null);
    return FS.readFile({ path: FILE, directory: 'DATA', encoding: 'utf8' })
      .then(function (r) { return typeof r.data === 'string' ? r.data : null; })
      .catch(function () { return null; });
  }

  function writeFile(text) {
    if (!native) return Promise.resolve();
    return FS.writeFile({
      path: FILE, data: text, directory: 'DATA', encoding: 'utf8', recursive: true
    }).catch(function (e) { console.warn('[store] 写盘失败', e); });
  }

  /* ---------- 快照 ---------- */
  function snapshot() {
    var o = {};
    for (var i = 0; i < localStorage.length; i++) {
      var k = localStorage.key(i);
      o[k] = localStorage.getItem(k);
    }
    return JSON.stringify(o);
  }

  function hydrate(text) {
    if (!text) return 0;
    var o;
    try { o = JSON.parse(text); } catch (e) { return 0; }
    if (!o || typeof o !== 'object') return 0;
    var n = 0;
    Object.keys(o).forEach(function (k) {
      try { rawSet.call(localStorage, k, String(o[k])); n++; } catch (e) {}
    });
    return n;
  }

  /* ---------- 拦截写入 ---------- */
  var rawSet = localStorage.setItem;
  var rawRemove = localStorage.removeItem;
  var rawClear = localStorage.clear;

  var timer = null;
  var dirty = false;

  function schedule() {
    dirty = true;
    if (!native) return;
    clearTimeout(timer);
    timer = setTimeout(flush, 400);
  }

  function flush() {
    if (!dirty) return Promise.resolve();
    dirty = false;
    return writeFile(snapshot());
  }

  localStorage.setItem = function (k, v) { rawSet.call(localStorage, k, v); schedule(); };
  localStorage.removeItem = function (k) { rawRemove.call(localStorage, k); schedule(); };
  localStorage.clear = function () { rawClear.call(localStorage); schedule(); };

  /* 退到后台时立刻落盘，避免被系统杀进程丢数据 */
  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'hidden') flush();
  });
  g.addEventListener('pagehide', flush);

  /* ---------- 对外接口 ---------- */
  var api = {
    native: false,
    flush: flush,
    snapshot: snapshot,

    /* 导出备份：写一份带日期的 json 到缓存目录，再调系统分享
     * 用 Cache 而不是 EXTERNAL，Android 10+ 不需要任何存储权限 */
    backup: function () {
      var text = snapshot();
      var d = new Date();
      var pad = function (n) { return (n < 10 ? '0' : '') + n; };
      var name = '食练备份-' + d.getFullYear() + pad(d.getMonth() + 1) + pad(d.getDate()) +
                 '-' + pad(d.getHours()) + pad(d.getMinutes()) + '.json';

      if (!native) {
        return Promise.resolve({ name: name, uri: null, text: text });
      }

      return FS.writeFile({
        path: name, data: text,
        directory: 'CACHE', encoding: 'utf8', recursive: true
      })
        .then(function () { return FS.getUri({ path: name, directory: 'CACHE' }); })
        .then(function (u) {
          var Share = CAP.Plugins.Share;
          if (Share) {
            return Share.share({
              title: '食练备份', files: [u.uri],
              dialogTitle: '保存或发送备份'
            })
              .catch(function () {})
              .then(function () { return { name: name, uri: u.uri, text: text }; });
          }
          return { name: name, uri: u.uri, text: text };
        });
    },

    /* 从文本恢复（data-export.html 的 <input type=file> 读到的内容） */
    restore: function (text) {
      var o;
      try { o = JSON.parse(text); } catch (e) { return Promise.reject(new Error('不是合法的 JSON')); }
      if (!o || typeof o !== 'object') return Promise.reject(new Error('备份内容为空'));
      rawClear.call(localStorage);
      var n = 0;
      Object.keys(o).forEach(function (k) { rawSet.call(localStorage, k, String(o[k])); n++; });
      dirty = true;
      return flush().then(function () { return n; });
    }
  };

  /* ---------- 启动 ---------- */
  native = detect();
  api.native = native;

  var readyResolve;
  api.ready = new Promise(function (res) { readyResolve = res; });

  function boot() {
    readFile().then(function (text) {
      var n = hydrate(text);
      if (native) console.log('[store] 水合 ' + n + ' 个键');
      readyResolve(api);
    });
  }

  if (native) {
    boot();
  } else if (CAP && CAP.isNativePlatform && CAP.isNativePlatform()) {
    /* 原生但插件还没挂上，轮询一下 */
    var tries = 0;
    var t = setInterval(function () {
      if (detect() || ++tries > 30) {
        clearInterval(t);
        native = detect();
        api.native = native;
        boot();
      }
    }, 50);
  } else {
    readyResolve(api);   // 浏览器预览：只用 localStorage
  }

  g.SL = api;
})(window);

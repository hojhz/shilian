/* 食练 · 餐照
 *
 * 拍照只干一件事：给这一餐留张影。不做识别，也不上传。
 *   - 相片落在 Directory.Data/photos/<name>.jpg（应用私有，卸载即清）
 *   - 记录里只存文件名，localStorage 不会被几百 KB 的 base64 撑爆
 *   - 显示时走 Capacitor.convertFileSrc，WebView 能直接读私有目录
 *
 * 入口：SLPH.pick()（打开相机）/ SLPH.pickAlbum()（从相册挑）→ Promise<name>
 */
(function (g) {
  'use strict';

  var CAP = g.Capacitor;
  var FS = null;
  var DIR = 'DATA';
  var SUB = 'photos';

  /* 存多大的图：长边 1280、jpeg 0.82。原图五六 MB，压完一般 150 KB 上下，
     够看清一盘菜，也不会把私有目录堆成垃圾场。 */
  var MAX_EDGE = 1280;
  var QUALITY = 0.82;

  function detect() {
    CAP = g.Capacitor;
    FS = CAP && CAP.Plugins && CAP.Plugins.Filesystem;
    return !!(FS && CAP.isNativePlatform && CAP.isNativePlatform());
  }

  function pad(n) { return n < 10 ? '0' + n : '' + n; }

  function stamp() {
    var d = new Date();
    return d.getFullYear() + pad(d.getMonth() + 1) + pad(d.getDate()) + '-' +
      pad(d.getHours()) + pad(d.getMinutes()) + pad(d.getSeconds());
  }

  /* ---------- 选图 ---------- */

  /* 动态建 input 而不是常驻在 DOM 里：
     WebView 对 <input type=file> 的点击要落在真实用户手势上，
     常驻元素在 beforerender 之后容易被自身样式遮住，点不响。 */
  function choose(capture) {
    return new Promise(function (resolve) {
      var inp = document.createElement('input');
      inp.type = 'file';
      inp.accept = 'image/*';
      if (capture) inp.setAttribute('capture', 'environment');
      inp.style.cssText = 'position:fixed;left:-9999px;top:0;opacity:0;width:1px;height:1px';

      var done = false;
      function finish(v) {
        if (done) return;
        done = true;
        inp.remove();
        resolve(v);
      }

      inp.addEventListener('change', function () {
        var f = inp.files && inp.files[0];
        if (!f) { finish(null); return; }
        finish(f);
      });

      /* 用户点了取消：change 不触发，也没有 cancel 事件可听。
         挂一次 window focus（WebView 从相机回来会触发），延迟一点再看有没有文件。 */
      var onFocus = function () {
        setTimeout(function () {
          if (done) return;
          if (!inp.files || !inp.files.length) finish(null);
        }, 900);
      };

      document.body.appendChild(inp);
      inp.click();
      setTimeout(function () {
        window.addEventListener('focus', onFocus, { once: true });
      }, 200);
    });
  }

  /* ---------- 压缩 ---------- */

  function shrink(file) {
    return new Promise(function (resolve, reject) {
      var fr = new FileReader();
      fr.onerror = function () { reject(new Error('读不了这张图')); };
      fr.onload = function () {
        var img = new Image();
        img.onerror = function () { reject(new Error('这张图打不开')); };
        img.onload = function () {
          var w = img.width || 1;
          var h = img.height || 1;
          var s = Math.min(1, MAX_EDGE / Math.max(w, h));
          var cw = Math.max(1, Math.round(w * s));
          var ch = Math.max(1, Math.round(h * s));
          var cv = document.createElement('canvas');
          cv.width = cw;
          cv.height = ch;
          var ctx = cv.getContext('2d');
          ctx.drawImage(img, 0, 0, cw, ch);
          var url;
          try { url = cv.toDataURL('image/jpeg', QUALITY); }
          catch (e) { reject(e); return; }
          resolve(url.split(',')[1] || '');
        };
        img.src = fr.result;
      };
      fr.readAsDataURL(file);
    });
  }

  /* ---------- 落盘 / 读回 ---------- */

  /* 浏览器预览没有 Filesystem，退回内存里的 data URL。
     只活在这一次会话里，刷新就没 —— 但也正是「预览」该有的样子，
     总比点了拍照什么都不出现强。 */
  var MEM = {};

  function save(name, b64) {
    if (!detect()) {
      MEM[name] = 'data:image/jpeg;base64,' + b64;
      return Promise.resolve(name);
    }
    return FS.writeFile({
      path: SUB + '/' + name,
      data: b64,
      directory: DIR,
      recursive: true
    }).then(function () { return name; });
  }

  function remove(name) {
    if (!name) return Promise.resolve();
    if (!detect()) { delete MEM[name]; return Promise.resolve(); }
    return FS.deleteFile({ path: SUB + '/' + name, directory: DIR })
      .catch(function () {});
  }

  /* 把文件名换成 WebView 能显示的地址。
     Android 上返回 https://localhost/_capacitor_file_/data/... 的代理路径，
     https 的页面里也能正常显示，不用开 fileAccess。 */
  function url(name) {
    if (!name) return Promise.resolve('');
    if (!detect()) return Promise.resolve(MEM[name] || '');
    return FS.getUri({ path: SUB + '/' + name, directory: DIR })
      .then(function (r) { return CAP.convertFileSrc(r.uri); })
      .catch(function () { return ''; });
  }

  /* 一次性批量解析：{[name]: url} */
  function urls(names) {
    var out = {};
    var list = (names || []).filter(function (n) { return n && !out[n]; });
    if (!detect() || !list.length) return Promise.resolve(out);
    return Promise.all(list.map(function (n) {
      return url(n).then(function (u) { if (u) out[n] = u; });
    })).then(function () { return out; });
  }

  /* ---------- 对外 ---------- */

  /* 拍一张 → 存 → 返回文件名（失败返回 null） */
  function shot() {
    return choose(true).then(function (f) {
      if (!f) return null;
      return shrink(f).then(function (b64) {
        if (!b64) return null;
        return save('m' + stamp() + '.jpg', b64);
      });
    }).catch(function (e) {
      if (g.console) console.warn('[photo] 拍照失败', e);
      return null;
    });
  }

  /* 从相册挑一张 */
  function album() {
    return choose(false).then(function (f) {
      if (!f) return null;
      return shrink(f).then(function (b64) {
        if (!b64) return null;
        return save('p' + stamp() + '.jpg', b64);
      });
    }).catch(function (e) {
      if (g.console) console.warn('[photo] 选图失败', e);
      return null;
    });
  }

  g.SLPH = {
    native: detect,
    shot: shot,
    album: album,
    save: save,
    remove: remove,
    url: url,
    urls: urls
  };
})(window);

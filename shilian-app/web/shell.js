/* 食练 · 壳运行时
 *
 * 1. 给 <html> 打 sl-native 标记（shell.css 靠它启用安全区适配）
 * 2. 等 store 水合完，再放行页面里 type="text/sl-deferred" 的内联脚本
 * 3. 状态栏样式、返回键、震动
 */
(function (g) {
  'use strict';

  var CAP = g.Capacitor;
  var isNative = !!(CAP && CAP.isNativePlatform && CAP.isNativePlatform());
  var root = document.documentElement;

  if (isNative) root.classList.add('sl-native');

  /* ---------- 1. 启动遮罩 ---------- */
  function bootMask() {
    if (document.getElementById('slBoot')) return;
    var el = document.createElement('div');
    el.id = 'slBoot';
    el.innerHTML = '<span>食练</span>';
    (document.body || root).appendChild(el);
  }
  function bootDone() {
    var el = document.getElementById('slBoot');
    if (!el) return;
    el.setAttribute('data-done', 'true');
    setTimeout(function () { el.remove(); }, 260);
  }

  if (document.body) bootMask();
  else document.addEventListener('DOMContentLoaded', bootMask, { once: true });

  /* ---------- 2. 放行延后脚本 ---------- */
  function runDeferred() {
    var list = document.querySelectorAll('script[type="text/sl-deferred"]');
    for (var i = 0; i < list.length; i++) {
      var old = list[i];
      var s = document.createElement('script');
      if (old.src) s.src = old.src;
      else s.textContent = old.textContent;
      old.parentNode.replaceChild(s, old);
    }
  }

  /* 把页面里残留的 home-b.html 链接换掉（组件展开后才出现的那些） */
  function fixLinks() {
    var as = document.querySelectorAll('a[href="home-b.html"]');
    for (var i = 0; i < as.length; i++) as[i].setAttribute('href', 'index.html');
  }

  /* 首页顶栏左侧的日期，设计稿写死成 12 月 11 日，真机上换成今天 */
  function fixDate() {
    var el = document.querySelector('.mp-top .mp-left');
    if (!el || el.dataset.slDate) return;
    el.dataset.slDate = '1';
    var d = new Date();
    var WD = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
    el.textContent = (d.getMonth() + 1) + ' 月 ' + d.getDate() + ' 日 ' + WD[d.getDay()];
  }

  /* ---------- 2.5 全局 toast ----------
   * train-day / exercise-picker / train-edit 的内联脚本都在调 toast()，
   * 但项目里从来没有定义过它 —— 点「换日子」「加入动作」会直接 ReferenceError。
   * 这里给一份统一的：底部浮一条，2 秒后自己消失，同时来几条就排队替换。 */
  var toastEl = null, toastTimer = 0;

  g.toast = function (msg) {
    if (!msg) return;
    if (!toastEl) {
      toastEl = document.createElement('div');
      toastEl.id = 'slToast';
      toastEl.setAttribute('role', 'status');
      toastEl.setAttribute('aria-live', 'polite');
      toastEl.style.cssText =
        'position:fixed;left:50%;bottom:calc(28px + env(safe-area-inset-bottom,0px));' +
        'transform:translate(-50%,8px);z-index:9000;max-width:82%;padding:10px 16px;' +
        'border-radius:999px;background:rgba(24,24,27,.92);color:#fff;font-size:13px;' +
        'line-height:1.45;text-align:center;pointer-events:none;opacity:0;' +
        'transition:opacity .16s ease,transform .16s ease;' +
        '-webkit-backdrop-filter:blur(6px);backdrop-filter:blur(6px)';
      (document.body || root).appendChild(toastEl);
    }
    toastEl.textContent = msg;

    /* 先复位再抬起，连续点击也能看到动效 */
    toastEl.style.opacity = '0';
    toastEl.style.transform = 'translate(-50%,8px)';
    void toastEl.offsetWidth;
    toastEl.style.opacity = '1';
    toastEl.style.transform = 'translate(-50%,0)';

    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      if (!toastEl) return;
      toastEl.style.opacity = '0';
      toastEl.style.transform = 'translate(-50%,8px)';
    }, 2000);
  };

  /* ---------- 2.4 首启引导闸门 ----------
   * 没走完 onboarding.html（sl.profile.v1 里 done=0）就先跳引导页。
   * 放在 go() 最前面、放行页面脚本之前：否则首页会先按空数据画一遍
   * （0 千卡 / 空计划），闪一下再跳走。
   * 引导页自己不拦，不然会无限重定向。 */
  function gate() {
    var D = g.SLD;
    if (!D || !D.needOnboard) return false;
    var here = (location.pathname.split('/').pop() || '').toLowerCase();
    if (here === 'onboarding.html') return false;
    if (!D.needOnboard()) return false;
    if (g.SLNav) g.SLNav.go('onboarding.html', { reset: true });
    else location.replace('onboarding.html');
    return true;
  }

  /* ---------- 2.45 跨零点自动换日 ----------
   * 「第 N 天」是按日期键算的，页面只在加载时算一次。夜里开着 App
   * 或者从后台切回来时，天数会停在昨天。这里记住加载时的日期键，
   * 回到前台发现变了就整页刷新一次（本地页面，刷新几乎无感）。 */
  var bootDay = null;
  function checkDay() {
    var D = g.SLD;
    if (!D || !D.today) return;
    var now = D.today();
    if (!bootDay) { bootDay = now; return; }
    if (now !== bootDay) location.reload();
  }
  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'visible') checkDay();
  });

  function go() {
    if (gate()) return;
    checkDay();
    fixLinks();
    fixDate();
    runDeferred();
    bootDone();
  }

  var store = g.SL;
  if (store && store.ready && typeof store.ready.then === 'function') {
    store.ready.then(function () {
      if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', go, { once: true });
      } else go();
    });
  } else if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', go, { once: true });
  } else go();

  /* ---------- 3. 原生外壳 ---------- */
  if (!isNative) return;

  var P = CAP.Plugins || {};

  /* 状态栏：浅色底 + 深色图标 */
  if (P.StatusBar) {
    try {
      P.StatusBar.setStyle({ style: 'LIGHT' });
      P.StatusBar.setBackgroundColor({ color: '#FAFAF9' });
      P.StatusBar.setOverlaysWebView({ overlay: false });
    } catch (e) {}
  }

  /* 安卓返回键：统一交给 SLNav 的逻辑栈。
   * 不再用 history.back() —— 那会按 WebView 里「访问过的每一页」一步步退；
   * 现在所有跳转都走 location.replace，history 只有一条，返回由自建栈决定，
   * 一步回到上一个逻辑页，在 tab 根则退出。 */
  if (P.App) {
    P.App.addListener('backButton', function (e) {
      if (g.SLNav && typeof g.SLNav.back === 'function') {
        g.SLNav.back();
      } else if (e && e.canGoBack) {
        history.back();
      } else {
        P.App.exitApp();
      }
    });
  }

  /* ---------- 3.5 Health Connect 静默同步 ----------
   * 健康数据页上写着「开机或进入首页时自动同步最近 30 天」，这里补上真正的排程：
   * 启动一次、每次回到前台一次，全天最多每 10 分钟一次（HC 读盘不便宜）。
   * 授权没给或开关关着时 sync() 自己返回 0，不会报错也不会弹东西。 */
  var HC_GAP = 10 * 60 * 1000;
  var HC_AT_KEY = 'sl.hc.syncAt';
  function syncHC() {
    var H = g.SLH;
    if (!H || !H.isNative() || !H.enabled) return;
    var now = Date.now();
    // 时间戳落 localStorage 而不是内存变量：首页拿到新数据会 reload，
    // 内存变量重载即清零，会变成「同步→重载→再同步」的死循环。
    var last = Number(localStorage.getItem(HC_AT_KEY) || 0);
    if (now - last < HC_GAP) return;
    try { localStorage.setItem(HC_AT_KEY, String(now)); } catch (e) {}
    H.granted().then(function (r) {
      if (!r || !r.readCalories) return null;
      return H.sync(30).then(function (n) {
        try { localStorage.setItem('sl.hc.lastSync', String(Date.now())); } catch (e) {}
        // 首页是按天算的热量预算，page 脚本只画一次；拿到新数据就重载一次
        if (n > 0) {
          var here = (location.pathname.split('/').pop() || 'index.html').toLowerCase();
          if (here === 'index.html' || here === '' || here === 'home-b.html') location.reload();
        }
      });
    }).catch(function () {});
  }
  syncHC();
  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'visible') syncHC();
  });

  /* 轻震动，给按钮加手感 */
  g.SL.haptic = function (style) {
    if (P.Haptics) {
      P.Haptics.impact({ style: style || 'LIGHT' }).catch(function () {});
    }
  };

  /* ---------- 4. 备份提醒：超过 7 天没备份就在「我的」页提示 ---------- */
  g.SL.backupAge = function () {
    var last = Number(localStorage.getItem('sl.backup.at') || 0);
    if (!last) return Infinity;
    return Math.floor((Date.now() - last) / 86400000);
  };

  var rawBackup = g.SL.backup;
  g.SL.backup = function () {
    return rawBackup.apply(g.SL, arguments).then(function (r) {
      try { localStorage.setItem('sl.backup.at', String(Date.now())); } catch (e) {}
      return r;
    });
  };
})(window);

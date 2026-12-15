/* 食练 · 统一导航层 SLNav
 *
 * 根治安卓「手势返回按访问顺序一步步回退」。
 *
 * 根因：24 屏是独立 HTML，页面间用 location.href / a href 跳转，WebView 的
 * history 栈里留下「访问过的每一页」；系统手势返回走 history.back()，
 * 于是 今日→记录→搜索→加餐→选份量 点进去，就要原路退 5 次。
 *
 * 根治做法（保留各页独立 document，不硬合并 SPA）：
 *   1. 所有页内跳转统一走 location.replace —— WebView history 永远只有一条，
 *      canGoBack 恒为 false，系统返回不再逐条退 WebView 历史。
 *   2. 自己维护「返回目标栈」存 sessionStorage（同源跨页保留）。
 *      go(A→B) 把 A 压栈；back() 弹栈顶并跳过去；tab 切换清空栈。
 *   3. 系统返回键 backButton 不再 history.back()，改走 SLNav.back()。
 *   4. 全局捕获 a[href$=".html"] 统一走 go；.mp-back 视作返回。
 *
 * 栈语义：栈里存的是「当前页按返回应去哪」，栈顶就是返回目标，不含当前页。
 */
(function (g) {
  'use strict';

  var SK = 'sl.nav.stack.v1';
  var TABS = ['index.html', 'train-plan.html', 'data-trend.html', 'me.html'];
  var TRANSIENT = ['onboarding.html'];   /* 返回时跳过的瞬时页 */

  var CAP = g.Capacitor;
  var isNative = !!(CAP && CAP.isNativePlatform && CAP.isNativePlatform());
  var App = CAP && CAP.Plugins && CAP.Plugins.App;

  function file() {
    return (location.pathname.split('/').pop() || 'index.html').toLowerCase();
  }
  function full() {
    var f = location.pathname.split('/').pop() || 'index.html';
    return f + location.search;
  }
  function name(url) {
    return String(url || '').split('?')[0].split('#')[0].toLowerCase();
  }
  function isTab(url) { return TABS.indexOf(name(url)) >= 0; }

  function read() {
    try {
      var a = JSON.parse(sessionStorage.getItem(SK) || '[]');
      return Array.isArray(a) ? a : [];
    } catch (e) { return []; }
  }
  function write(stack) {
    try { sessionStorage.setItem(SK, JSON.stringify(stack)); } catch (e) {}
  }
  function nav(url) {
    if (location.replace) location.replace(url);
    else location.href = url;
  }

  /** 前进：当前页压栈作返回目标；tab 切换 / reset 则清空栈 */
  function go(url, opts) {
    opts = opts || {};
    var s = read();
    if (opts.reset || isTab(url)) {
      s = [];
    } else {
      var here = full();
      if (!s.length || s[s.length - 1] !== here) s.push(here);
    }
    write(s);
    nav(url);
  }

  /** 短路跳转：替换当前页，不改变返回目标栈 */
  function replace(url) {
    nav(url);
  }

  /** 回到流程里的某一页：目标页成为当前页，它的返回目标是栈里它前面的那一项。
   *  例：栈=[index, meal-log, meal-search]，backTo(meal-log) 后当前页是 meal-log，
   *      栈应变 [index] —— 再返回就回 index，不会退回 meal-search/meal-log 自己。 */
  function backTo(fileUrl, targetUrl) {
    var s = read();
    var fname = name(fileUrl);
    var idx = -1;
    for (var i = s.length - 1; i >= 0; i--) {
      if (name(s[i]) === fname) { idx = i; break; }
    }
    if (idx >= 0) s.length = idx;        /* 丢掉目标页本身及其后所有中间页 */
    else s = [];                         /* 栈里找不到，当前页没有更深的返回目标 */
    write(s);
    nav(targetUrl || fileUrl);
  }

  /** 返回：弹一个返回目标跳过去；栈空时 tab 根退出、其它页回首页 */
  function back() {
    var s = read();
    var prev = null;
    while (s.length) {
      var p = s.pop();
      if (TRANSIENT.indexOf(name(p)) < 0) { prev = p; break; }
    }
    write(s);
    if (prev) { nav(prev); return; }
    if (isTab(file())) {
      if (App && App.exitApp) App.exitApp();
      else history.go(-1);
    } else {
      nav('index.html');
    }
  }

  /** 页面加载时规整栈：tab 是根清空；非 tab 且栈空则给个回首页的兜底 */
  function init() {
    if (isTab(file())) write([]);
    else {
      var s = read();
      if (!s.length) { s.push('index.html'); write(s); }
    }
  }

  /** 全局捕获指向 .html 的链接，统一走导航层 */
  function bindLinks() {
    document.addEventListener('click', function (e) {
      if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
      if (!a) return;
      var href = a.getAttribute('href') || '';
      if (!/\.html(\?|#|$)/.test(href)) return;
      if (a.target && a.target !== '_self') return;
      e.preventDefault();
      if (a.classList.contains('mp-back')) back();
      else go(href);
    }, true);
  }

  g.SLNav = {
    go: go,
    replace: replace,
    backTo: backTo,
    back: back,
    init: init,
    bindLinks: bindLinks,
    isTab: isTab,
    isNative: isNative,
    stack: read,
    clear: function () { write([]); }
  };

  init();
  bindLinks();
})(window);

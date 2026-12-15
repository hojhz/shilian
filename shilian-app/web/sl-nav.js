/* 食练 · 统一导航层 SLNav（重建版）
 *
 * 目标：返回行为符合直觉，不让栈被同页操作污染。
 *
 * 关键规则：
 *   1. 所有跳转走 location.replace —— WebView history 永远一条，系统返回不逐条退网页。
 *   2. 自建「返回目标栈」存 sessionStorage，语义 = 当前页按返回去哪，不含当前页。
 *   3. 同页操作（换日期 / 换分栏 / 换周 / 同页锚点）不压栈、不清栈，只 replace 刷新数据。
 *   4. 跨 tab 才清栈；用一次性标记区分「切 tab」与「同页 reload」，reload 不清栈。
 *   5. 返回箭头 .mp-back 优先用自己声明的 href；没有才弹栈。
 *   6. 捕获阶段 preventDefault + stopImmediatePropagation，杜绝「一次点击两次导航」。
 */
(function (g) {
  'use strict';

  var SK = 'sl.nav.stack.v1';
  var MK = 'sl.nav.tabswitch.v1';       /* 一次性标记：本次加载是否由跨 tab 导航触发 */
  var TABS = ['index.html', 'train-plan.html', 'data-trend.html', 'me.html'];
  var TRANSIENT = ['onboarding.html'];

  var CAP = g.Capacitor;
  var isNative = !!(CAP && CAP.isNativePlatform && CAP.isNativePlatform());
  var App = CAP && CAP.Plugins && CAP.Plugins.App;

  function file() {
    return (location.pathname.split('/').pop() || 'index.html').toLowerCase();
  }
  function full() {
    var f = location.pathname.split('/').pop() || 'index.html';
    return f + location.search + location.hash;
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
  function markTabSwitch() {
    try { sessionStorage.setItem(MK, '1'); } catch (e) {}
  }
  function consumeTabSwitch() {
    try {
      var v = sessionStorage.getItem(MK);
      if (v) sessionStorage.removeItem(MK);
      return !!v;
    } catch (e) { return false; }
  }
  function nav(url) {
    if (location.replace) location.replace(url);
    else location.href = url;
  }

  /** 前进。同页操作不压栈；跨 tab 清栈并打标记；普通下钻压当前页。 */
  function go(url, opts) {
    opts = opts || {};
    var cur = full();
    var here = name(url);

    /* 同页锚点：只改 hash，不导航、不动栈 */
    if (here === file() && url.indexOf('#') >= 0 && url.split('#')[0].indexOf('?') < 0) {
      try { history.replaceState(null, '', url); } catch (e) { location.hash = url.split('#')[1]; }
      return;
    }
    /* 同页换参数（日期/分栏/周/动作）：replace 刷新数据，但不压栈、不清栈 */
    if (here === file()) { nav(url); return; }

    var s = read();
    if (opts.reset || isTab(url)) {
      s = [];
      if (isTab(url)) markTabSwitch();
    } else {
      if (!s.length || s[s.length - 1] !== cur) s.push(cur);
    }
    write(s);
    nav(url);
  }

  /** 短路跳转：替换当前页，不改变栈 */
  function replace(url) { nav(url); }

  /** 回到流程里的某页：目标成为当前页，它之后的中间页从栈里清掉。
   *  精确匹配完整 URL 优先，退化到文件名匹配；找不到不清空整栈。 */
  function backTo(fileUrl, targetUrl) {
    var s = read();
    var target = targetUrl || fileUrl;
    var fname = name(fileUrl);
    var idx = -1;
    for (var i = s.length - 1; i >= 0; i--) {
      if (s[i] === target) { idx = i; break; }
    }
    if (idx < 0) {
      for (var j = s.length - 1; j >= 0; j--) {
        if (name(s[j]) === fname) { idx = j; break; }
      }
    }
    if (idx >= 0) s.length = idx;          /* 丢掉目标自身及其后所有中间页 */
    /* 找不到时保留原栈，不清空 —— 避免流程上下文丢失 */
    write(s);
    nav(target);
  }

  /** 返回：弹一个返回目标。栈空时 tab 根退出，其它页回首页。 */
  function back(explicitTarget) {
    if (explicitTarget && /\.html/.test(explicitTarget)) { backTo(explicitTarget); return; }
    var s = read();
    var prev = null;
    while (s.length) {
      var p = s.pop();
      if (TRANSIENT.indexOf(name(p)) < 0) { prev = p; break; }
    }
    write(s);
    if (prev) {
      if (prev === full()) return;         /* 目标是当前页，只弹栈不导航 */
      nav(prev);
      return;
    }
    if (isTab(file())) {
      if (App && App.exitApp) App.exitApp();
      else history.go(-1);
    } else {
      nav('index.html');
    }
  }

  /** 页面加载时规整栈：只有「跨 tab 切来」才清栈；reload / 同页刷新保留栈。 */
  function init() {
    if (consumeTabSwitch()) { write([]); return; }
    var s = read();
    if (!isTab(file()) && !s.length) { s.push('index.html'); write(s); }
  }

  /** 全局捕获 .html 链接。capture + 立即停止传播，杜绝双导航。 */
  function bindLinks() {
    document.addEventListener('click', function (e) {
      if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
      if (!a) return;
      /* 这些是页面自己的交互（选食物/加入/快捷记录），交给页面处理器，
       * 导航层不插手，否则会和 pushBasket 抢导航、丢掉 date/grp。 */
      if (a.hasAttribute('data-add') || a.hasAttribute('data-pick') || a.hasAttribute('data-quick')) return;
      var href = a.getAttribute('href') || '';
      if (!/\.html(\?|#|$)/.test(href)) return;
      if (a.target && a.target !== '_self') return;
      e.preventDefault();
      e.stopImmediatePropagation();
      if (a.classList.contains('mp-back')) {
        /* 优先用箭头自己声明的目标；缺省才弹栈 */
        var hasHref = href && /\.html/.test(href) && name(href) !== file();
        back(hasHref ? href : null);
      } else {
        go(href);
      }
    }, true);
  }

  g.SLNav = {
    go: go, replace: replace, backTo: backTo, back: back,
    init: init, bindLinks: bindLinks, isTab: isTab, isNative: isNative,
    stack: read, full: full,
    clear: function () { write([]); }
  };

  init();
  bindLinks();
})(window);

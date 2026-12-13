/* 食练 · Health Connect 读取层
 *
 * 只做一件事：从系统的 Health Connect 读「活跃消耗」，按日期写进
 * sl.burn.hc.<YYYY-MM-DD>。训练模块自己估的 sl.burn.<日期> 保留原样，
 * 首页和导出取两者的较大值 —— 这样 HC 没记录时不会把已有抵扣抹成 0。
 *
 * 原生侧插件方法（见 HealthConnectPlugin.java）：
 *   status() → { available, sdk, reason }
 *   granted() → { granted: string[], readCalories: boolean }
 *   requestPermission() → Promise<{ granted: boolean }>
 *   readCalories({dates}) → Promise<{ authorized, calories: {date: kcal} }>
 *   openSettings() → Promise<void>
 */
(function () {
  'use strict';

  var KEY_PREFIX = 'sl.burn.hc.';   /* 存折算后的 kcal，供 burnFor 抵扣 */
  var KEY_STEPS = 'sl.steps.hc.';   /* 存原始步数，供界面展示 */
  var DEFAULT_WEIGHT = 60;          /* 没记录体重时的兜底 kg */
  /* 每公斤体重每步的消耗估算（kcal）。经验值：走路约 0.0005，统一起见用 0.000537，
     接近常用公式 (0.57 × 步数 × 体重kg / 100000)。见 kcalFromSteps()。 */
  var KCAL_PER_KG_PER_STEP = 0.00057;
  var MAX_DAYS = 400;
  var native = null;
  var enabled = localStorage.getItem('sl.hc.enabled') !== '0';

  function plugin() {
    if (native) return native;
    var C = window.Capacitor;
    if (!C || !C.isNativePlatform || !C.isNativePlatform()) return null;
    // Capacitor 运行时里 C.Plugins.HealthConnect 只要原生侧注册了插件就会出现，
    // 方法齐全可直接用 —— 这是首选路径。
    // 注意：C.registerPlugin 并不是每个 Capacitor 构建都挂在实例上（小米机实测为 undefined），
    // 绝不能把它当必需前置条件，否则会误判「不可用」。
    try {
      native = C.Plugins && C.Plugins.HealthConnect;
      if (!native && typeof C.registerPlugin === 'function') {
        native = C.registerPlugin('HealthConnect');
      }
      return native || null;
    } catch (e) {
      return null;
    }
  }

  function isNative() {
    return !!(window.Capacitor && window.Capacitor.isNativePlatform && window.Capacitor.isNativePlatform());
  }

  function status() {
    var p = plugin();
    if (!p) return Promise.resolve({ available: false, sdk: 0, reason: 'not_native' });
    return p.status().catch(function (e) {
      return { available: false, sdk: 0, reason: 'error', message: String(e && e.message || e) };
    });
  }

  function granted() {
    var p = plugin();
    if (!p) return Promise.resolve({ granted: [], readCalories: false, readSteps: false });
    return p.granted().catch(function () { return { granted: [], readCalories: false, readSteps: false }; });
  }

  function requestPermission() {
    var p = plugin();
    if (!p) return Promise.resolve({ granted: false });
    return p.requestPermission().catch(function () { return { granted: false }; });
  }

  function openSettings() {
    var p = plugin();
    if (!p) return Promise.resolve(false);
    return p.openSettings().then(function () { return true; }, function () { return false; });
  }

  /** 最近 N 天的日期 key（本地时区，和 sl-data.js 的 today() 一致）。 */
  function lastDays(n) {
    var out = [];
    var d = new Date();
    for (var i = Math.min(n, MAX_DAYS) - 1; i >= 0; i--) {
      var t = new Date(d.getFullYear(), d.getMonth(), d.getDate() - i);
      out.push([t.getFullYear(), String(t.getMonth() + 1).padStart(2, '0'), String(t.getDate()).padStart(2, '0')].join('-'));
    }
    return out;
  }

  /** 当前体重（kg）：取最近一条体重记录，没有就用兜底值。 */
  function curWeight() {
    try {
      var w = window.SLD && window.SLD.lastWeight ? window.SLD.lastWeight() : null;
      if (w && w.kg) return Number(w.kg);
    } catch (e) {}
    return DEFAULT_WEIGHT;
  }

  /** 步数 → 消耗 kcal：0.00057 × 体重(kg) × 步数，四舍五入。 */
  function kcalFromSteps(steps, kg) {
    var s = Number(steps) || 0;
    if (s <= 0) return 0;
    var w = Number(kg) || curWeight();
    return Math.round(KCAL_PER_KG_PER_STEP * w * s);
  }

  /** 某天记录的原始步数（没有则 0）。 */
  function stepsFor(day) {
    return Number(localStorage.getItem(KEY_STEPS + day) || 0) || 0;
  }

  /** 读最近 N 天并落 localStorage；返回本次写入的天数。
   *  优先读 HC 的「活跃消耗」；国行小米只共享步数，卡路里为空时退回「步数 × 体重折算」。 */
  function sync(days) {
    if (!enabled) return Promise.resolve(0);
    var p = plugin();
    if (!p) return Promise.resolve(0);
    var N = days || 30;
    /* 并发保护：页面加载时的后台同步和用户手点「再次同步」可能撞在一起，
       两次并发读插件会返回空、导致「写入 0 天」。同一窗口内复用同一个 Promise。 */
    if (sync._inflight && sync._inflightN === N) return sync._inflight;
    var dates = lastDays(N);
    // 先读卡路里（HC 真有就用精确值），再读步数（兜底折算）
    var promise = p.readCalories({ dates: dates }).then(function (cr) {
      var kcalByDate = (cr && cr.authorized && cr.calories) ? cr.calories : {};
      var needSteps = dates.filter(function (d) { return !(Number(kcalByDate[d] || 0) > 0); });
      if (!needSteps.length || !p.readSteps) {
        return { kcalByDate: kcalByDate, stepsByDate: {}, dates: dates };
      }
      return p.readSteps({ dates: needSteps }).then(function (sr) {
        return {
          kcalByDate: kcalByDate,
          stepsByDate: (sr && sr.authorized && sr.steps) ? sr.steps : {},
          dates: dates
        };
      });
    }).then(function (r) {
      var kg = curWeight();
      var n = 0;
      r.dates.forEach(function (day) {
        var kcal = Number(r.kcalByDate[day] || 0);
        var steps = Number(r.stepsByDate[day] || 0);
        try {
          if (steps > 0) localStorage.setItem(KEY_STEPS + day, String(Math.round(steps)));
          if (kcal <= 0 && steps > 0) kcal = kcalFromSteps(steps, kg);   /* 卡路里为空 → 步数折算 */
          if (kcal > 0) { localStorage.setItem(KEY_PREFIX + day, String(Math.round(kcal))); n++; }
        } catch (e) {}
      });
      return n;
    }).catch(function () { return 0; });
    sync._inflight = promise; sync._inflightN = N;
    promise.then(function () { if (sync._inflight === promise) sync._inflight = null; },
                 function () { if (sync._inflight === promise) sync._inflight = null; });
    return promise;
  }

  /** 某天最终用于抵扣的热量：本地训练估算 vs Health Connect，取较大者。 */
  function burnFor(day) {
    var local = Number(localStorage.getItem('sl.burn.' + day) || 0);
    var hc = enabled ? Number(localStorage.getItem(KEY_PREFIX + day) || 0) : 0;
    return Math.max(local, hc);
  }

  function setEnabled(v) {
    enabled = !!v;
    try { localStorage.setItem('sl.hc.enabled', enabled ? '1' : '0'); } catch (e) {}
  }

  window.SLH = {
    isNative: isNative,
    status: status,
    granted: granted,
    requestPermission: requestPermission,
    openSettings: openSettings,
    sync: sync,
    burnFor: burnFor,
    stepsFor: stepsFor,
    kcalFromSteps: kcalFromSteps,
    curWeight: curWeight,
    lastDays: lastDays,
    get enabled() { return enabled; },
    setEnabled: setEnabled
  };
})();

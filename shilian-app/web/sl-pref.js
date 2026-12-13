/* 食练 · 单位与格式
 *
 * settings-preference.html 存的 sl.pref.v1 原来只影响它自己的预览区，
 * 「我的」「数据」「今日」这些页还是硬写 kg / kcal。
 * 这里给所有页一个统一的取值口：
 *
 *   SLP.w(76.4)        → '76.4'    （只给数字，单位单独要）
 *   SLP.wu()           → 'kg' | 'lb' | '斤'
 *   SLP.wf(76.4)       → '76.4 kg'（数字带单位，一行搞定）
 *   SLP.k(1800)        → '1,800'
 *   SLP.ku()           → 'kcal' | 'kJ'
 *   SLP.kf(1800)       → '1,800 kcal'
 *
 * 存储里永远存 kg / kcal，只在显示时换算，切来切去不会丢精度。
 */
(function (g) {
  'use strict';

  var KEY = 'sl.pref.v1';
  var DEF = { system: 'metric', weight: 'kg', energy: 'kcal', week: 'mon' };

  function read() {
    var s = { system: DEF.system, weight: DEF.weight, energy: DEF.energy, week: DEF.week };
    try {
      var o = JSON.parse(localStorage.getItem(KEY) || 'null');
      if (o) Object.keys(s).forEach(function (k) { if (o[k]) s[k] = o[k]; });
    } catch (e) {}
    return s;
  }

  var S = read();

  /* 每次调用都重读：用户在设置页改完，回到别的页立刻生效，
     不用刷新、也不用事件总线 */
  function cur() { return read(); }

  function nf(n) {
    var v = Number(n);
    if (!isFinite(v)) return '—';
    return v.toLocaleString('en-US', { maximumFractionDigits: 1 });
  }

  /* ---------- 体重 ---------- */
  function wu() {
    var u = cur().weight;
    return u === 'lb' ? 'lb' : u === 'jin' ? '斤' : 'kg';
  }

  function w(kg) {
    var v = Number(kg);
    if (!isFinite(v)) return '—';
    var u = cur().weight;
    if (u === 'lb') return (v * 2.20462).toFixed(1);
    if (u === 'jin') return (v * 2).toFixed(1);
    return v.toFixed(1);
  }

  function wf(kg) {
    var t = w(kg);
    return t === '—' ? t : t + ' ' + wu();
  }

  /* ---------- 围度 ----------
   * 围度固定 cm，不跟体重偏好走 —— 量腰围的人不会用 lb 报腰围。
   * 英制偏好（imperial）下才换成 in，此时保留一位小数。 */
  function gu() {
    return cur().system === 'imperial' ? 'in' : 'cm';
  }

  function g(cm) {
    var v = Number(cm);
    if (!isFinite(v)) return '—';
    if (cur().system === 'imperial') return (v / 2.54).toFixed(1);
    return v.toFixed(1);
  }

  function gf(cm) {
    var t = g(cm);
    return t === '—' ? t : t + ' ' + gu();
  }

  /* ---------- 热量 ---------- */
  function ku() { return cur().energy === 'kj' ? 'kJ' : 'kcal'; }

  function k(kcal) {
    var v = Number(kcal);
    if (!isFinite(v)) return '—';
    if (cur().energy === 'kj') return nf(Math.round(v * 4.184));
    return nf(Math.round(v));
  }

  function kf(kcal) {
    var t = k(kcal);
    return t === '—' ? t : t + ' ' + ku();
  }

  /* ---------- 周起始 ---------- */
  /* 'mon' → 周一是一周第一天；'sun' → 周日。只影响展示，不影响 wd 存储（周一=0） */
  function weekStart() { return cur().week === 'sun' ? 0 : 1; }

  /* 把「周一=0」的 wd 转成按偏好排的顺序（0..6） */
  function wdOrder() {
    var out = [];
    for (var i = 0; i < 7; i++) out.push(weekStart() === 0 ? (i + 6) % 7 : i);
    return out;
  }

  g.SLP = {
    KEY: KEY, read: read,
    w: w, wu: wu, wf: wf,
    g: g, gu: gu, gf: gf,
    k: k, ku: ku, kf: kf,
    nf: nf,
    weekStart: weekStart, wdOrder: wdOrder
  };
})(window);

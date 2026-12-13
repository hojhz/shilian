/* 偏好设置（settings-preference.html）
 *
 * 设计稿的 S 是内存变量，刷新就回到默认；内联那份已经由 build-web.mjs 删掉，
 * 这里唯一一份：落到 sl.pref.v1，并让体重单位、热量单位真的影响
 * 「今日」「我的」「数据」「饮食」页的显示（那些页读 window.SLP）。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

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
  function write(s) {
    try { localStorage.setItem(KEY, JSON.stringify(s)); } catch (e) {}
  }

  var S = read();

  function fmt(n) { return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ','); }

  function render() {
    document.documentElement.dataset.system = S.system;

    /* 预览用真实数据：最近体重、今日目标、今日剩余 */
    var wKg = (D.lastWeight() || {}).kg || (D.goal().start || 76.4);
    var wTxt, wU;
    if (S.weight === 'lb') { wTxt = (wKg * 2.20462).toFixed(1); wU = 'lb'; }
    else if (S.weight === 'jin') { wTxt = (wKg * 2).toFixed(1); wU = '斤'; }
    else { wTxt = wKg.toFixed(1); wU = 'kg'; }

    var g = D.goal();
    var kcal = g.kcal || 1800;
    var left = Math.max(0, kcal - D.daySum(D.today()).total.kcal);
    var kTxt, kU, lTxt;
    if (S.energy === 'kj') {
      kTxt = fmt(Math.round(kcal * 4.184)); kU = 'kJ';
      lTxt = fmt(Math.round(left * 4.184));
    } else {
      kTxt = fmt(kcal); kU = 'kcal'; lTxt = fmt(left);
    }

    var pw = document.getElementById('pvWeight');
    if (pw) pw.innerHTML = wTxt + '<small>' + wU + '</small>';
    var pk = document.getElementById('pvKcal');
    if (pk) pk.innerHTML = kTxt + '<small>' + kU + '</small>';
    var pl = document.getElementById('pvLeft');
    if (pl) pl.innerHTML = lTxt + '<small>' + kU + '</small>';

    document.querySelectorAll('.seg button').forEach(function (b) {
      b.setAttribute('aria-selected', S[b.dataset.group] === b.dataset.val ? 'true' : 'false');
    });
  }

  document.querySelectorAll('.seg button').forEach(function (b) {
    b.addEventListener('click', function () {
      S[b.dataset.group] = b.dataset.val;

      /* 制式和体重单位联动 */
      if (b.dataset.group === 'system') {
        if (b.dataset.val === 'imperial') S.weight = 'lb';
        else if (S.weight === 'lb') S.weight = 'kg';
      }
      if (b.dataset.group === 'weight' && b.dataset.val === 'lb') S.system = 'imperial';
      if (b.dataset.group === 'weight' && b.dataset.val !== 'lb') S.system = 'metric';

      write(S);
      render();
      if (window.SL && SL.haptic) SL.haptic('LIGHT');
    });
  });

  render();
})();

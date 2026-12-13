/* 今日（index.html）—— 接真实数据
 *
 * 设计稿里的 1,024 / 776 / 62 / 74 / 24 全是写死的。
 * 这里按今天的实际记录重算：热量预算 = 目标 + 运动抵扣 − 已摄入。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var k = D.today();
  var sum = D.daySum(k);
  var goal = D.goal();
  var tot = sum.total;

  /* 运动抵扣：训练估算 vs Health Connect 读到的系统活跃消耗，取较大者。
     SLH 在 shell.js 之前注入，web 端未注册插件时 burnFor 会退回本地值。 */
  var burn = window.SLH ? window.SLH.burnFor(k) : Number(localStorage.getItem('sl.burn.' + k) || 0);

  var left = Math.max(0, goal.kcal + burn - tot.kcal);
  var pct = goal.kcal > 0 ? Math.min(100, Math.round((tot.kcal / goal.kcal) * 100)) : 0;

  /* 单位跟偏好走（kg/lb/斤、kcal/kJ），存储里始终是 kg / kcal */
  var P = window.SLP || {
    k: function (v) { return Number(v || 0).toLocaleString('en-US'); },
    ku: function () { return 'kcal'; },
    kf: function (v) { return Number(v || 0).toLocaleString('en-US') + ' kcal'; },
    wf: function (v) { return Number(v || 0).toFixed(1) + ' kg'; }
  };
  var nf = P.k;

  /* ---------- 顶部问候 ---------- */
  var h1 = document.querySelector('.hb-greet h1');
  if (h1) {
    h1.textContent = tot.kcal > 0
      ? '今天还剩 ' + P.kf(left)
      : '今天还没记，先记一餐';
  }

  var p = document.querySelector('.hb-greet p');
  if (p) {
    p.textContent = '目标 ' + P.kf(goal.kcal) + ' ｜ 已摄入 ' + P.kf(tot.kcal) +
      (burn ? ' ｜ 运动抵扣 ' + P.kf(burn) : '');
  }

  /* ---------- 热量卡 ---------- */
  var big = document.querySelector('.hb-big strong');
  if (big) big.textContent = nf(left);

  /* 「kcal 可用」那行的小单位 */
  var bigU = document.querySelector('.hb-big span');
  if (bigU) bigU.textContent = P.ku() + ' 可用';

  var meter = document.querySelector('.hb-track .meter i');
  if (meter) meter.style.width = pct + '%';

  var notes = document.querySelectorAll('.hb-note b');
  if (notes[0]) notes[0].textContent = nf(tot.kcal);
  if (notes[1]) notes[1].textContent = nf(goal.kcal);

  /* 环形进度：r=38 → 周长 238.76 */
  var ring = document.querySelector('.hb-ring circle:last-of-type');
  if (ring) {
    var C = 2 * Math.PI * 38;
    ring.setAttribute('stroke-dasharray', C.toFixed(1));
    ring.setAttribute('stroke-dashoffset', (C * (1 - pct / 100)).toFixed(1));
  }
  var pctEl = document.querySelector('.hb-pct b');
  if (pctEl) pctEl.textContent = pct + '%';

  /* ---------- 三大宏 ---------- */
  var macro = document.querySelectorAll('.hb-macro dd');
  var mset = [[tot.p, goal.p], [tot.c, goal.c], [tot.f, goal.f]];
  macro.forEach(function (dd, i) {
    var m = mset[i];
    if (!m) return;
    dd.innerHTML = D.r0(m[0]) + '<small> / ' + m[1] + ' g</small>';
  });

  /* ---------- 今日饮食 ---------- */
  var rows = document.querySelectorAll('.mp-page > .rows .row');
  var list = sum.list;

  if (rows.length && list.length) {
    var box = rows[0].parentNode;
    /* 最多显示最近 3 条，剩下的去 meal-log 看 */
    var show = list.slice(-3);
    box.innerHTML = show.map(function (m) {
      return '<a class="row" href="meal-log.html?date=' + k + '">' +
        '<time>' + m.time + '</time>' +
        '<span class="grow"><span class="nm">' + esc(m.nm) + '</span>' +
        '<span class="sub">' + D.grpName(m.grp) + '</span></span>' +
        '<span class="hb-kcal"><b>' + P.k(m.kcal) + '</b> ' + P.ku() + '</span>' +
        '</a>';
    }).join('');
  } else if (rows.length && !list.length) {
    var box2 = rows[0].parentNode;
    box2.innerHTML = '<a class="row" href="meal-add.html">' +
      '<time>—</time><span class="grow"><span class="nm">今天还没记录</span>' +
      '<span class="sub">点这里记第一餐</span></span>' +
      '<span class="hb-kcal"><b>0</b> ' + P.ku() + '</span></a>';
  }

  /* ---------- 今日训练 ---------- */
  var sess = document.querySelector('.hb-sess');
  if (sess && window.PLAN) {
    var plan = window.PLAN.load();
    var wd = (new Date().getDay() + 6) % 7;     /* 周一 = 0 */
    var day = null;
    for (var i = 0; i < plan.days.length; i++) if (plan.days[i].wd === wd) { day = plan.days[i]; break; }

    var h3 = sess.querySelector('.hb-sess-info h3');
    var info = sess.querySelector('.hb-sess-info p');
    var kk = sess.querySelector('.k');
    var stepsRow = sess.querySelector('.hb-sess-steps');

    if (day) {
      if (stepsRow) stepsRow.style.display = '';   /* 训练日显示三格 */
      if (h3) h3.textContent = day.nm;
      if (info) {
        info.textContent = day.ex.slice(0, 3).map(function (e) {
          var ex = window.PLAN.ex(e.id);
          return ex.nm + ' ' + e.sets + '×' + e.reps;
        }).join(' ｜ ');
      }
      if (kk) kk.textContent = plan.nm + ' · 今天';
      var steps = sess.querySelectorAll('.hb-sess-steps b');
      /* 第一格显示今天真练了几组，不是写死的 0/N */
      var doneSets = 0, planSets = 0;
      if (window.SLT) {
        var today = window.SLT.all()[k];
        if (today) today.ex.forEach(function (x) { doneSets += (x.log || []).length; });
      }
      day.ex.forEach(function (e) { planSets += e.sets; });
      if (steps[0]) steps[0].textContent = doneSets + '/' + planSets;
      if (steps[1]) steps[1].textContent = window.PLAN.minutes(day) + ' 分';
      if (steps[2]) steps[2].textContent = P.kf(window.PLAN.kcal(day));
      sess.setAttribute('href', 'train-day.html?d=' + encodeURIComponent(day.id));
    } else {
      if (h3) h3.textContent = '今天休息';
      if (info) info.textContent = '休息日也能走走，别把热量吃超就行';
      if (kk) kk.textContent = plan.nm + ' · 休息';
      if (stepsRow) stepsRow.style.display = 'none';   /* 休息日不显示 组/预计时长/预计消耗 */
      sess.setAttribute('href', 'train-plan.html');
    }
  }

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }
})();

/* 提醒预览（remind-preview.html）
 *
 * 设计稿是静态的「微信会推成什么样」。自用版改成拿真实数据渲染：
 * 通知文案、今天还剩多少热量、这一周的汇总，全部照当前记录算。
 */
(function () {
  'use strict';

  var D = window.SLD;
  var N = window.SLN;
  if (!D) return;

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }
  function set(id, html) {
    var el = document.getElementById(id);
    if (el) el.innerHTML = html;
  }

  var WD = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
  var NAME = { lunch: '午餐', dinner: '晚餐', train: '训练', weight: '称重', weekly: '周报' };
  var ORDER = ['lunch', 'dinner', 'train', 'weight', 'weekly'];

  var goal = D.goal();
  var today = D.today();
  var sum = D.daySum(today);
  var left = Math.max(0, goal.kcal - sum.total.kcal);
  var pLeft = Math.max(0, goal.p - sum.total.p);

  /* ---------- 1. 通知栏里的那一条：按真实状态挑最该说的一句 ---------- */
  var all = D.allMeals();
  var todayMeals = all[today] || [];
  var hasLunch = todayMeals.some(function (m) { return m.grp === 'lunch'; });
  var hasDinner = todayMeals.some(function (m) { return m.grp === 'dinner'; });

  var hhmm = (function () {
    var st = N ? N.read() : null;
    var it = st && st.items && st.items.lunch;
    return it ? D.pad(it.h) + ':' + D.pad(it.m) : '12:00';
  })();

  var items = [];

  if (!hasLunch) {
    items.push({
      t: '该记午餐了',
      m: sum.total.kcal
        ? '今天已吃 ' + nf(sum.total.kcal) + ' 千卡 · 还剩 <b>' + nf(left) + ' 千卡</b>可用'
        : '今天还没记，可用 <b>' + nf(goal.kcal) + ' 千卡</b>',
      tm: hhmm,
      to: 'meal-add.html'
    });
  } else if (!hasDinner) {
    items.push({
      t: '该记晚餐了',
      m: '午餐记过了 · 今天还剩 <b>' + nf(left) + ' 千卡</b>可用',
      tm: '18:30',
      to: 'meal-add.html'
    });
  } else {
    items.push({
      t: '今天记完了',
      m: '三餐都记了 · 共 <b>' + nf(sum.total.kcal) + ' 千卡</b>，蛋白 ' + Math.round(sum.total.p) + ' g',
      tm: '21:00',
      to: 'data-trend.html'
    });
  }

  if (pLeft > 0) {
    items.push({
      t: '蛋白还差 ' + Math.round(pLeft) + ' g',
      m: '目标 ' + goal.p + ' g，现在 ' + Math.round(sum.total.p) + ' g',
      tm: '19:30',
      to: 'meal-add.html'
    });
  }

  var svc = document.getElementById('svc');
  if (svc) {
    svc.innerHTML = items.map(function (it) {
      return '<a class="rp-svc" href="' + it.to + '">' +
        '<span class="rp-ava"><svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-flame-outline"/></svg></span>' +
        '<span class="grow">' +
        '<span class="hd"><span class="nm">食练</span><span class="tm">' + it.tm + '</span></span>' +
        '<span class="msg"><b>' + it.t + '</b> · ' + it.m + '</span>' +
        '</span></a>';
    }).join('');
  }

  /* ---------- 2. 点开之后的记录卡 ---------- */
  set('rpLunchTime', '今天 ' + hhmm);

  var bk = todayMeals.filter(function (m) { return m.grp === 'breakfast'; })[0];
  set('rpBk', bk
    ? esc(bk.nm) + ' <b>' + nf(bk.kcal) + ' kcal</b>'
    : '<span style="color:var(--color-muted)">早餐没记</span>');
  set('rpNow', hasLunch ? '午餐记过了' : '午餐还没记');
  set('rpLeft', '<b>' + nf(left) + ' kcal</b>' + (sum.total.kcal ? '' : '（今天还没开张）'));
  set('rpP', Math.round(sum.total.p) + ' / ' + goal.p + ' g');

  /* ---------- 3. 这周汇总 ---------- */
  var weekAgo = D.addDays(today, -6);
  var keys = Object.keys(all).filter(function (k) { return k >= weekAgo && k <= today; }).sort();

  var wk = { kcal: 0, p: 0, days: 0, okKcal: 0, okP: 0 };
  keys.forEach(function (k) {
    var s = D.daySum(k);
    if (!s.total.kcal) return;
    wk.days++;
    wk.kcal += s.total.kcal;
    wk.p += s.total.p;
    if (Math.abs(s.total.kcal - goal.kcal) <= goal.kcal * 0.1) wk.okKcal++;
    if (s.total.p >= goal.p * 0.9) wk.okP++;
  });

  var deficit = wk.days ? Math.round(goal.kcal * wk.days - wk.kcal) : 0;
  set('rpWeekT', wk.days
    ? (deficit > 0 ? '这周累计缺口 ' + nf(deficit) + ' 千卡' : '这周吃到目标了')
    : '这周还没记');

  var ws = D.weights();
  var w7 = ws.filter(function (w) { return w.d >= weekAgo; });
  var dW = w7.length >= 2 ? (w7[w7.length - 1].kg - w7[0].kg) : 0;

  set('rpWeekD', cn(weekAgo) + ' – ' + cn(today));
  set('rpWeekW', w7.length
    ? w7[w7.length - 1].kg.toFixed(1) + ' kg' +
      (w7.length >= 2 ? '，比 ' + cn(w7[0].d) + ' <b>' + (dW > 0 ? '+' : '') + dW.toFixed(1) + ' kg</b>' : '')
    : '<span style="color:var(--color-muted)">这周没称</span>');
  set('rpWeekN', wk.days + ' 天有记录');
  set('rpWeekOk', '热量 ' + wk.okKcal + '/' + Math.max(wk.days, 1) + ' · 蛋白 ' + wk.okP + '/' + Math.max(wk.days, 1));

  /* ---------- 4. 全部排程 ---------- */
  var list = document.getElementById('rpList');
  var cnt = document.getElementById('rpCount');
  if (list && N) {
    var st = N.read();
    var n = 0;
    var rows = ORDER.map(function (k) {
      var it = st.items[k];
      if (!it) return '';
      var days = (it.days || []).slice().sort(function (a, b) { return a - b; });
      var when = k === 'weekly'
        ? daysLabel(days)
        : D.pad(it.h) + ':' + D.pad(it.m) + ' · ' + daysLabel(days);
      if (it.on && days.length) n += days.length;
      return '<div class="rp-li' + (it.on && st.master ? '' : ' off') + '">' +
        '<span class="nm">' + NAME[k] + '</span>' +
        '<span class="val">' + (it.on && st.master ? when : '关着') + '</span></div>';
    }).filter(Boolean);
    list.innerHTML = rows.join('') || '<div class="rp-li"><span class="nm">没有提醒项</span></div>';
    if (cnt) cnt.textContent = n ? n + ' 条 · 每周重复' : '一条都没排';
  }

  /* ---------- 工具 ---------- */
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }

  function cn(k) {
    var d = D.parseKey(k);
    return (d.getMonth() + 1) + ' 月 ' + d.getDate() + ' 日';
  }

  function daysLabel(days) {
    if (!days.length) return '未选';
    if (days.length === 7) return '每天';
    if (days.join() === '1,2,3,4,5') return '工作日';
    if (days.join() === '0,6') return '周末';
    return days.map(function (d) { return WD[d]; }).join(' ');
  }
})();

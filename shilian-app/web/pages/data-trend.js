/* 数据（data-trend.html）
 *
 * 四个维度：体重 / 围度 / 热量 / 训练。
 * 体重折线按真实记录重画（不足两点就画平线），目标进度条按 goal 算。
 * 训练读 SLT 的会话记录：近 7 天练了几次、几组、多少吨位、多少消耗。
 */
(function () {
  'use strict';

  var D = window.SLD;
  var T = window.SLT;
  if (!D) return;

  var qs = new URLSearchParams(location.search);
  /* 三种写法都认：?tab=train、#train，以及预览用的 window.__SL_TAB */
  var tab = qs.get('tab') || window.__SL_TAB ||
    (location.hash ? location.hash.replace(/^#/, '') : '') || 'weight';

  var goal = D.goal();
  var ws = D.weights();
  var last = ws.length ? ws[ws.length - 1] : null;

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }

  /* 单位：显示走偏好，存储永远是 kg / kcal */
  var P = window.SLP || {
    w: function (v) { return Number(v || 0).toFixed(1); },
    wu: function () { return 'kg'; },
    wf: function (v) { return Number(v || 0).toFixed(1) + ' kg'; },
    g: function (v) { return Number(v || 0).toFixed(1); },
    gu: function () { return 'cm'; },
    gf: function (v) { return Number(v || 0).toFixed(1) + ' cm'; },
    k: nf, ku: function () { return 'kcal'; },
    kf: function (v) { return nf(v) + ' kcal'; }
  };
  function d2(s) { return String(s).slice(5).replace('-', '/'); }
  function md(k) {
    var d = D.parseKey(k);
    return (d.getMonth() + 1) + ' 月 ' + d.getDate() + ' 日';
  }

  /* ---------- 分段 ---------- */
  var seg = document.querySelector('.dt-seg');
  if (seg) {
    seg.innerHTML = [
      ['weight', '体重'], ['girth', '围度'], ['kcal', '热量'], ['train', '训练']
    ].map(function (p) {
      return '<a href="javascript:void 0" data-tab="' + p[0] + '" role="tab" aria-selected="' +
        (p[0] === tab ? 'true' : 'false') + '">' + p[1] + '</a>';
    }).join('');

    /* 页内切换，不重新加载页面 —— WebView 里 reload 会白屏一下 */
    seg.querySelectorAll('a').forEach(function (a) {
      a.addEventListener('click', function () {
        var t = a.dataset.tab;
        if (t === tab) return;
        location.hash = t;
        location.reload();
      });
    });
  }

  /* ---------- 训练统计 ---------- */
  var sessAll = T ? T.all() : {};
  var trainKeys = Object.keys(sessAll).sort();

  function trainStat(fromKey) {
    var out = { n: 0, sets: 0, vol: 0, burn: 0, min: 0 };
    trainKeys.forEach(function (k) {
      if (k < fromKey) return;
      var s = sessAll[k];
      if (!s || !s.ex) return;
      var done = T.totalDone(s);
      if (!done) return;
      out.n++;
      out.sets += done;
      s.ex.forEach(function (ex) {
        ex.log.forEach(function (lg) { out.vol += Number(lg.kg || 0) * Number(lg.reps || 0); });
      });
      out.burn += T.burn(s);
      if (s.start) out.min += Math.round(((s.end || Date.now()) - s.start) / 60000);
    });
    out.vol = Math.round(out.vol);
    return out;
  }

  var w7 = trainStat(D.addDays(D.today(), -6));
  var w30 = trainStat(D.addDays(D.today(), -29));

  /* ---------- 头部大数字 ---------- */
  var big = document.querySelector('.dt-big strong');
  var unit = document.querySelector('.dt-big span');
  var delta = document.querySelector('.dt-delta');
  var sub = document.querySelector('.dt-sub');

  if (tab === 'kcal') {
    var sum = D.daySum(D.today());
    if (big) big.textContent = P.k(sum.total.kcal);
    if (unit) unit.textContent = P.ku() + ' 今天';
    if (delta) delta.textContent = '目标 ' + P.kf(goal.kcal);
    if (sub) sub.textContent = D.today().slice(5).replace('-', ' 月 ') + ' 日';
  } else if (tab === 'girth') {
    /* 头部大数字取腰围（变化最准），没量过腰围就退到最近量过的那个部位 */
    var gp = D.girthLatest();
    var pick = gp.filter(function (x) { return x.id === 'waist' && x.last; })[0] ||
      gp.filter(function (x) { return x.last; }).sort(function (a, b) {
        return a.last.d < b.last.d ? 1 : -1;
      })[0];

    if (pick) {
      if (big) big.textContent = P.g(pick.last.cm);
      if (unit) unit.textContent = 'cm ' + pick.nm;
      if (delta) {
        if (pick.n > 1 && pick.diff !== 0) {
          delta.textContent = '较首次 ' + (pick.diff < 0 ? '−' : '+') + P.g(Math.abs(pick.diff)) + ' cm';
          delta.className = 'dt-delta ' + (pick.diff < 0 ? 'is-down' : 'is-up');
        } else if (pick.n > 1) {
          delta.textContent = '与首次持平';
          delta.className = 'dt-delta';
        } else {
          delta.textContent = '只量过这一次';
          delta.className = 'dt-delta';
        }
      }
      if (sub) sub.textContent = md(pick.last.d) + ' 量的';
    } else {
      if (big) big.textContent = '—';
      if (unit) unit.textContent = 'cm';
      if (delta) { delta.textContent = '围度还没开始记'; delta.className = 'dt-delta'; }
      if (sub) sub.textContent = '腰围变化最准';
    }
  } else if (tab === 'train') {
    if (big) big.textContent = w7.n ? nf(w7.sets) : '0';
    if (unit) unit.textContent = '组 近 7 天';
    if (delta) {
      delta.textContent = w7.n
        ? w7.n + ' 次 · ' + nf(w7.vol) + ' kg 总重 · ' + P.kf(w7.burn)
        : '近 7 天还没练';
    }
    if (sub) {
      sub.textContent = w7.min
        ? '累计 ' + w7.min + ' 分钟'
        : (trainKeys.length ? '上次 ' + md(trainKeys[trainKeys.length - 1]) : '去训练页开第一次');
    }
  } else {
    if (big) big.textContent = last ? P.w(last.kg) : '—';
    if (unit) unit.textContent = P.wu();

    /* 与上周同日比 */
    var weekAgo = D.addDays(last ? last.d : D.today(), -7);
    var prev = null;
    for (var i = ws.length - 1; i >= 0; i--) {
      if (ws[i].d <= weekAgo) { prev = ws[i]; break; }
    }
    if (delta) {
      if (last && prev && last.kg !== prev.kg) {
        var diff = last.kg - prev.kg;
        delta.textContent = '较上周 ' + (diff < 0 ? '−' : '+') + P.w(Math.abs(diff)) + ' ' + P.wu();
      } else if (last) {
        delta.textContent = '较上周持平';
      } else {
        delta.textContent = '还没有体重记录';
      }
    }
    if (sub) sub.textContent = last ? md(last.d) + ' 早上' : '去「我的」记一次';
  }

  /* ---------- 折线 ---------- */
  var chart = document.querySelector('.dt-chart');
  if (chart) {
    if (tab === 'weight' && ws.length) {
      chart.innerHTML = weightChart(ws, goal);
    } else if (tab === 'kcal') {
      chart.innerHTML = kcalChart();
    } else if (tab === 'train') {
      chart.innerHTML = trainChart();
    } else if (tab === 'girth') {
      chart.innerHTML = girthChart();
    } else {
      /* 体重 tab 但一条记录都没有 */
      chart.innerHTML = '<div style="padding:28px 0;text-align:center;color:var(--color-muted);font-size:var(--text-sm)">' +
        '记两次体重就能看趋势了</div>';
    }
  }

  /* ---------- 目标进度 ---------- */
  var gbox = document.querySelector('.dt-goal');
  if (gbox) {
    if (tab === 'weight') {
      var from = goal.start || (ws[0] ? ws[0].kg : goal.weight + 7);
      var cur = last ? last.kg : from;
      var total = from - goal.weight;
      var done = from - cur;
      var pct = total > 0 ? Math.max(0, Math.min(100, Math.round((done / total) * 100))) : 0;
      var remain = Math.max(0, cur - goal.weight);
      var weeks = goal.weekly > 0 ? Math.ceil(remain / goal.weekly) : 0;

      gbox.innerHTML =
        '<div class="dt-goal-head"><span>目标 ' + P.wf(goal.weight) + '</span>' +
        '<b>' + (remain > 0 ? '还差 ' + P.wf(remain) : '已达成') + '</b></div>' +
        '<div class="meter"><i style="width:' + pct + '%"></i></div>' +
        '<div class="dt-goal-note"><span>从 ' + P.wf(from) + ' 开始</span>' +
        '<span>' + (remain > 0 && weeks
          ? '按每周 ' + P.wf(goal.weekly) + '，约 ' + weeks + ' 周'
          : '保持就行') + '</span></div>';
    } else if (tab === 'kcal') {
      var s7 = last7();
      var avg = s7.length ? Math.round(s7.reduce(function (a, b) { return a + b; }, 0) / s7.length) : 0;
      gbox.innerHTML =
        '<div class="dt-goal-head"><span>近 7 天平均</span><b>' + P.kf(avg) + '</b></div>' +
        '<div class="meter"><i style="width:' +
        (goal.kcal > 0 ? Math.min(100, Math.round((avg / goal.kcal) * 100)) : 0) + '%"></i></div>' +
        '<div class="dt-goal-note"><span>目标 ' + P.kf(goal.kcal) + '</span>' +
        '<span>' + (avg > goal.kcal ? '超了 ' + P.kf(avg - goal.kcal) : '还在预算内') + '</span></div>';
    } else if (tab === 'train') {
      var plan0 = window.PLAN ? PLAN.load() : { days: [] };
      var targetN = plan0.days.length || 3;
      var hit = Math.min(targetN, w7.n);
      gbox.innerHTML =
        '<div class="dt-goal-head"><span>本周计划 ' + targetN + ' 练</span>' +
        '<b>' + (w7.n >= targetN ? '达标了' : '还差 ' + (targetN - w7.n) + ' 次') + '</b></div>' +
        '<div class="meter"><i style="width:' +
        (targetN ? Math.round((hit / targetN) * 100) : 0) + '%"></i></div>' +
        '<div class="dt-goal-note"><span>近 7 天 ' + w7.n + ' 次 · ' + w7.sets + ' 组</span>' +
        '<span>' + (w7.min ? '约 ' + w7.min + ' 分钟' : '还没计时') + '</span></div>';
    } else {
      gbox.remove();
    }
  }

  /* ---------- 围度 / 最近记录 ---------- */
  var secs = document.querySelectorAll('.sec');
  var girthRows = document.querySelector('.dt-girth');
  var logRows = document.querySelector('.dt-log');

  if (tab === 'girth') {
    if (secs[0]) secs[0].querySelector('h2').textContent = '围度';
    if (girthRows) {
      girthRows.innerHTML = D.girthLatest().map(function (x) {
        var right, cls;
        if (!x.last) {
          right = '<span class="val dt-flat">—</span>';
        } else if (x.n > 1 && x.diff !== 0) {
          cls = x.diff < 0 ? 'dt-down' : 'dt-up';
          right = '<span class="val ' + cls + '">' + (x.diff < 0 ? '−' : '+') +
            P.g(Math.abs(x.diff)) + ' ' + P.gu() + '</span>';
        } else {
          right = '<span class="val"><b>' + P.g(x.last.cm) + '</b> ' + P.gu() + '</span>';
        }
        var from = !x.last ? '还没量'
          : x.n > 1 ? d2(x.first.d) + ' 起 · 共 ' + x.n + ' 次'
          : d2(x.last.d) + ' 量的';
        return '<a class="row" href="javascript:void 0" data-girth="' + x.id + '">' +
          '<span class="grow"><span class="nm">' + x.nm + '</span>' +
          '<span class="dt-from">' + from + '</span></span>' +
          right +
          '<svg class="chev" width="16" height="16" aria-hidden="true">' +
          '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
      }).join('');

      /* 点哪一行就录哪个部位 */
      girthRows.querySelectorAll('[data-girth]').forEach(function (a) {
        a.addEventListener('click', function (e) {
          e.preventDefault();
          girthSheet(a.dataset.girth);
        });
      });
    }
  } else if (girthRows) {
    /* 别的 tab 下这块是围度速览：只列量过的部位，没量过的给一行入口，
     * 不铺四行「—」占地方 */
    var gl = D.girthLatest();
    var got = gl.filter(function (x) { return x.last; });
    if (!got.length) {
      girthRows.innerHTML = '<a class="row" href="javascript:void 0" data-girth="waist">' +
        '<span class="grow"><span class="nm">还没量过围度</span>' +
        '<span class="dt-from">点这里记第一次</span></span>' +
        '<span class="val dt-flat">—</span>' +
        '<svg class="chev" width="16" height="16" aria-hidden="true">' +
        '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
    } else {
      girthRows.innerHTML = got.map(function (x) {
        return '<a class="row" href="javascript:void 0" data-girth="' + x.id + '">' +
          '<span class="grow"><span class="nm">' + x.nm + '</span>' +
          '<span class="dt-from">' + d2(x.last.d) + ' 量的</span></span>' +
          '<span class="val"><b>' + P.g(x.last.cm) + '</b> ' + P.gu() + '</span>' +
          '<svg class="chev" width="16" height="16" aria-hidden="true">' +
          '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
      }).join('');
    }
    girthRows.querySelectorAll('[data-girth]').forEach(function (a) {
      a.addEventListener('click', function (e) {
        e.preventDefault();
        girthSheet(a.dataset.girth);
      });
    });
  }

  if (tab === 'kcal') {
    if (secs[0]) secs[0].querySelector('h2').textContent = '近 7 天';
    if (girthRows) {
      var days = [];
      for (var d0 = 0; d0 < 7; d0++) {
        var kk = D.addDays(D.today(), -d0);
        days.push({ k: kk, s: D.daySum(kk) });
      }
      girthRows.innerHTML = days.map(function (x) {
        return '<a class="row" href="meal-log.html?date=' + x.k + '">' +
          '<span class="grow"><span class="nm">' + (x.k === D.today() ? '今天' : d2(x.k)) + '</span>' +
          '<span class="dt-from">' + (x.s.list.length ? x.s.list.length + ' 条记录' : '没记') + '</span></span>' +
          '<span class="val"><b>' + P.k(x.s.total.kcal) + '</b> ' + P.ku() + '</span>' +
          '<svg class="chev" width="16" height="16" aria-hidden="true">' +
          '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
      }).join('');
    }
  }

  if (tab === 'train') {
    if (secs[0]) secs[0].querySelector('h2').textContent = '近 7 天训练';
    if (girthRows) {
      var daysT = [];
      for (var dt0 = 0; dt0 < 7; dt0++) {
        var kt = D.addDays(D.today(), -dt0);
        daysT.push({ k: kt, s: sessAll[kt] });
      }
      girthRows.innerHTML = daysT.map(function (x) {
        var s = x.s;
        var done = s ? T.totalDone(s) : 0;
        var plan = window.PLAN ? PLAN.load() : null;
        var dayNm = s ? s.nm : '';
        if (!s) {
          /* 没练：看看这天本来该不该练 */
          var wd = (D.parseKey(x.k).getDay() + 6) % 7;
          var pd = plan ? plan.days.filter(function (d) { return d.wd === wd; })[0] : null;
          dayNm = pd ? pd.nm + ' · 没练' : '休息';
        }
        return '<a class="row" href="' + (s ? 'train-session.html?d=' + encodeURIComponent(s.d) + '&date=' + x.k : 'train-plan.html') + '">' +
          '<span class="grow"><span class="nm">' + (x.k === D.today() ? '今天' : d2(x.k)) + '</span>' +
          '<span class="dt-from">' + dayNm + '</span></span>' +
          '<span class="val">' + (done ? '<b>' + done + '</b> 组' : '—') + '</span>' +
          '<svg class="chev" width="16" height="16" aria-hidden="true">' +
          '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
      }).join('');
    }
  }

  /* 最近体重记录 */
  if (logRows) {
    if (tab === 'train') {
      /* 训练页换成「近 30 天」汇总 */
      var lh = logRows.previousElementSibling;
      if (lh && lh.classList.contains('sec')) lh.querySelector('h2').textContent = '近 30 天';
      logRows.innerHTML =
        row('训练次数', w30.n + ' 次') +
        row('总组数', w30.sets + ' 组') +
        row('总重', nf(w30.vol) + ' kg') +
        row('运动消耗', P.k(w30.burn) + ' ' + P.ku());
      function row(k, v) {
        return '<div class="row"><span class="grow"><span class="nm">' + k + '</span></span>' +
          '<span class="val"><b>' + v.split(' ')[0] + '</b> ' + (v.split(' ')[1] || '') + '</span></div>';
      }
    } else if (tab === 'girth') {
      /* 围度页的「最近记录」列围度，不列体重 —— 原来跟体重页共用一套，
       * 切到围度还看到一排体重，看着像串了 */
      var lh2 = logRows.previousElementSibling;
      if (lh2 && lh2.classList.contains('sec')) lh2.querySelector('h2').textContent = '最近围度';

      var rec = [];
      D.GIRTH_PARTS.forEach(function (p) {
        D.girths(p.id).forEach(function (x) {
          rec.push({ d: x.d, nm: p.nm, cm: x.cm });
        });
      });
      rec.sort(function (a, b) { return a.d < b.d ? 1 : a.d > b.d ? -1 : 0; });

      if (!rec.length) {
        logRows.innerHTML = '<a class="row" href="javascript:void 0" data-girth="waist"><span class="grow">' +
          '<span class="nm">还没有围度记录</span><span class="sub">点这里记第一次</span></span>' +
          '<span class="val">—</span></a>';
      } else {
        logRows.innerHTML = rec.slice(0, 12).map(function (x, i) {
          /* 同一部位的「上一次」用来算差；列表已按日期倒序，往后找同名的就是更早那次 */
          var prev = null;
          for (var j = i + 1; j < rec.length; j++) {
            if (rec[j].nm === x.nm) { prev = rec[j]; break; }
          }
          var dlt = prev ? x.cm - prev.cm : 0;
          var subTxt = !prev ? '首次记录'
            : (Math.abs(dlt) < 0.05 ? '与上次持平'
              : '比上次 ' + (dlt < 0 ? '−' : '+') + P.g(Math.abs(dlt)) + ' ' + P.gu());
          return '<a class="row" href="javascript:void 0" data-girth="' +
            (D.girthPart(x.nm === '腰围' ? 'waist' : x.nm === '胸围' ? 'chest' : x.nm === '臀围' ? 'hip' : 'arm') || {}).id + '">' +
            '<time>' + d2(x.d) + '</time>' +
            '<span class="grow"><span class="nm">' + x.nm + '</span>' +
            '<span class="sub">' + subTxt + '</span></span>' +
            '<span class="val"><b>' + P.g(x.cm) + '</b> ' + P.gu() + '</span></a>';
        }).join('');
      }
      logRows.querySelectorAll('[data-girth]').forEach(function (a) {
        a.addEventListener('click', function (e) {
          e.preventDefault();
          if (a.dataset.girth) girthSheet(a.dataset.girth);
        });
      });
    } else {
      var recent = ws.slice().reverse().slice(0, 8);
      if (!recent.length) {
        logRows.innerHTML = '<a class="row" href="me.html"><span class="grow">' +
          '<span class="nm">还没有记录</span><span class="sub">点这里记第一次</span></span>' +
          '<span class="val">—</span></a>';
      } else {
        logRows.innerHTML = recent.map(function (w, i) {
          var prevW = recent[i + 1];
          var dlt = prevW ? (w.kg - prevW.kg) : 0;
          return '<a class="row" href="me.html">' +
            '<time>' + d2(w.d) + '</time>' +
            '<span class="grow"><span class="nm">早上空腹</span>' +
            '<span class="sub">' + (dlt === 0 ? '与前一次持平'
              : (dlt < 0 ? '比前一次 −' : '比前一次 +') + P.w(Math.abs(dlt)) + ' ' + P.wu()) + '</span></span>' +
            '<span class="val"><b>' + P.w(w.kg) + '</b> ' + P.wu() + '</span></a>';
        }).join('');
      }
    }
  }

  /* 底部按钮 */
  var cta = document.querySelector('.mp-page > .cta.block');
  if (cta) {
    if (tab === 'kcal') {
      cta.setAttribute('href', 'meal-log.html');
      cta.innerHTML = '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-flame-outline"/></svg>看饮食记录';
    } else if (tab === 'train') {
      cta.setAttribute('href', 'train-plan.html');
      cta.innerHTML = '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-activity-outline"/></svg>去训练计划';
    } else if (tab === 'girth') {
      /* 围度是弹层录入，不用跳页：去掉 href，改成按钮行为 */
      cta.setAttribute('href', 'javascript:void 0');
      cta.innerHTML = '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-plus-outline"/></svg>记录围度';
      cta.addEventListener('click', function (e) {
        e.preventDefault();
        girthSheet('waist');
      });
    } else {
      cta.setAttribute('href', 'me.html#wt');
      cta.innerHTML = '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-plus-outline"/></svg>记录体重';
    }
  }

  /* ---------- 画图 ---------- */
  function last7() {
    var out = [];
    for (var i = 6; i >= 0; i--) {
      var s = D.daySum(D.addDays(D.today(), -i));
      if (s.total.kcal > 0) out.push(s.total.kcal);
    }
    return out;
  }

  function weightChart(list, g) {
    var W = 300, H = 132;
    var top = 8, bot = 104;
    var kgs = list.map(function (x) { return x.kg; });
    var hi = Math.max.apply(null, kgs.concat([g.weight]));
    var lo = Math.min.apply(null, kgs.concat([g.weight]));
    if (hi - lo < 1) { hi += 0.5; lo -= 0.5; }
    var pad = (hi - lo) * 0.12;
    hi += pad; lo -= pad;

    function y(kg) { return bot - ((kg - lo) / (hi - lo)) * (bot - top); }
    function x(i) { return list.length === 1 ? W / 2 : (i / (list.length - 1)) * W; }

    var pts = list.map(function (p, i) { return x(i).toFixed(1) + ',' + y(p.kg).toFixed(1); }).join(' ');
    var lastPt = list[list.length - 1];
    var first = list[0];

    var grid = [top, (top + bot) / 2, bot].map(function (yy) {
      return '<line x1="0" y1="' + yy.toFixed(1) + '" x2="' + W + '" y2="' + yy.toFixed(1) + '"/>';
    }).join('');

    /* 目标线 */
    var gy = y(g.weight);
    var goalLine = gy > top && gy < bot
      ? '<line x1="0" y1="' + gy.toFixed(1) + '" x2="' + W + '" y2="' + gy.toFixed(1) +
        '" stroke="#2563EB" stroke-opacity=".28" stroke-dasharray="4 4"/>' +
        '<text x="' + (W - 2) + '" y="' + (gy - 4).toFixed(1) + '" fill="#2563EB" fill-opacity=".7"' +
        ' font-size="8.5" text-anchor="end">目标 ' + P.w(g.weight) + '</text>'
      : '';

    /* 坐标轴数字按偏好单位显示，几何仍按 kg 算（换算只是显示） */
    return '<svg viewBox="0 0 300 132" role="img" aria-label="体重折线：' +
      P.wf(first.kg) + ' 到 ' + P.wf(lastPt.kg) + '">' +
      '<g stroke="#E4E4E7" stroke-width="1">' + grid + '</g>' +
      goalLine +
      '<text x="0" y="' + (top - 2) + '" fill="#6B6B73" font-size="8.5" text-anchor="start">' + P.w(hi) + '</text>' +
      '<text x="0" y="' + (bot + 12) + '" fill="#6B6B73" font-size="8.5" text-anchor="start">' + P.w(lo) + '</text>' +
      '<polyline fill="none" stroke="#2563EB" stroke-width="2" stroke-linecap="round" ' +
      'stroke-linejoin="round" points="' + pts + '"/>' +
      '<circle cx="' + x(list.length - 1).toFixed(1) + '" cy="' + y(lastPt.kg).toFixed(1) +
      '" r="3.4" fill="#2563EB" stroke="#FFFFFF" stroke-width="2"/>' +
      '<g fill="#6B6B73" font-size="9">' +
      '<text x="0" y="124" text-anchor="start">' + d2(first.d) + '</text>' +
      '<text x="150" y="124" text-anchor="middle">' + d2(list[Math.floor(list.length / 2)].d) + '</text>' +
      '<text x="300" y="124" text-anchor="end">' + d2(lastPt.d) + '</text>' +
      '</g></svg>';
  }

  /* 围度折线：画腰围（变化最有意义），量过两次以上才画得出来 */
  function girthChart() {
    var list = D.girths('waist');
    if (list.length < 2) {
      return '<div style="padding:28px 0;text-align:center;color:var(--color-muted);' +
        'font-size:var(--text-sm)">腰围量够两次就能看变化了</div>';
    }

    var W = 300, top = 8, bot = 104;
    var cms = list.map(function (x) { return x.cm; });
    var hi = Math.max.apply(null, cms);
    var lo = Math.min.apply(null, cms);
    if (hi - lo < 2) { hi += 1; lo -= 1; }
    var pad = (hi - lo) * 0.12;
    hi += pad; lo -= pad;

    function y(v) { return bot - ((v - lo) / (hi - lo)) * (bot - top); }
    function x(i) { return (i / (list.length - 1)) * W; }

    var pts = list.map(function (p, i) { return x(i).toFixed(1) + ',' + y(p.cm).toFixed(1); }).join(' ');
    var lastPt = list[list.length - 1];
    var first = list[0];
    var diff = lastPt.cm - first.cm;

    var grid = [top, (top + bot) / 2, bot].map(function (yy) {
      return '<line x1="0" y1="' + yy.toFixed(1) + '" x2="' + W + '" y2="' + yy.toFixed(1) + '"/>';
    }).join('');

    /* 面积填充，让「在变细」这件事一眼看出来 */
    var area = 'M0,' + bot + ' L' + pts.replace(/ /g, ' L') + ' L' + W + ',' + bot + ' Z';

    return '<svg viewBox="0 0 300 132" role="img" aria-label="腰围折线：' +
      P.gf(first.cm) + ' 到 ' + P.gf(lastPt.cm) + '">' +
      '<g stroke="#E4E4E7" stroke-width="1">' + grid + '</g>' +
      '<path d="' + area + '" fill="#2563EB" fill-opacity=".07"/>' +
      '<text x="0" y="' + (top - 2) + '" fill="#6B6B73" font-size="8.5" text-anchor="start">' + P.g(hi) + '</text>' +
      '<text x="0" y="' + (bot + 12) + '" fill="#6B6B73" font-size="8.5" text-anchor="start">' + P.g(lo) + '</text>' +
      '<polyline fill="none" stroke="#2563EB" stroke-width="2" stroke-linecap="round" ' +
      'stroke-linejoin="round" points="' + pts + '"/>' +
      list.map(function (p, i) {
        return '<circle cx="' + x(i).toFixed(1) + '" cy="' + y(p.cm).toFixed(1) + '" r="2.6" ' +
          'fill="#2563EB" stroke="#FFFFFF" stroke-width="1.6"/>';
      }).join('') +
      '<circle cx="' + x(list.length - 1).toFixed(1) + '" cy="' + y(lastPt.cm).toFixed(1) +
      '" r="3.6" fill="#2563EB" stroke="#FFFFFF" stroke-width="2"/>' +
      '<g fill="#6B6B73" font-size="9">' +
      '<text x="0" y="124" text-anchor="start">' + d2(first.d) + '</text>' +
      '<text x="300" y="124" text-anchor="end">' + d2(lastPt.d) + '</text>' +
      '</g></svg>';
  }

  /* 围度录入：底部弹层，胶囊输入 + 部位切换 */
  function girthSheet(partId) {
    var parts = D.GIRTH_PARTS;
    var cur = D.girthPart(partId) || parts[0];
    var U = P.gu();

    var mask = document.createElement('div');
    mask.style.cssText = 'position:fixed;inset:0;z-index:200;background:rgba(24,24,27,.42);' +
      'display:flex;align-items:flex-end';

    function build(p) {
      var lastOne = D.lastGirth(p.id);
      var shown = lastOne ? P.g(lastOne.cm) : '';
      mask.innerHTML =
        '<div style="width:100%;background:var(--color-surface,#fff);border-radius:18px 18px 0 0;' +
        'padding:20px 20px calc(20px + env(safe-area-inset-bottom,0px))">' +
        '<div style="font-size:var(--text-lg);font-weight:600;margin-bottom:4px">记录' + p.nm + '</div>' +
        '<div style="font-size:var(--text-sm);color:var(--color-muted);margin-bottom:14px">' +
        p.hint + '，同一天再记会覆盖</div>' +
        /* 部位切换 */
        '<div style="display:flex;gap:8px;margin-bottom:14px;overflow-x:auto;-webkit-overflow-scrolling:touch">' +
        parts.map(function (q) {
          var on = q.id === p.id;
          return '<button data-part="' + q.id + '" style="flex:0 0 auto;height:44px;padding:0 16px;' +
            'border-radius:999px;font:inherit;font-size:var(--text-sm);' +
            'border:1px solid ' + (on ? 'var(--color-primary,#18181B)' : 'var(--color-line,#E4E4E7)') + ';' +
            'background:' + (on ? 'var(--color-primary,#18181B)' : 'none') + ';' +
            'color:' + (on ? 'var(--color-primary-ink,#fff)' : 'inherit') + '">' + q.nm + '</button>';
        }).join('') + '</div>' +
        '<div id="giField" style="display:flex;align-items:center;gap:8px;padding:10px 20px 10px 16px;' +
        'border-radius:999px;background:var(--color-surface-2,#F4F4F5);' +
        'border:1.5px solid transparent;transition:border-color .16s ease">' +
        '<input id="giIn" type="text" inputmode="decimal" value="' + shown + '" placeholder="' +
        (p.id === 'waist' ? '82.0' : p.id === 'chest' ? '98.0' : p.id === 'hip' ? '96.0' : '32.0') + '" ' +
        'style="flex:1;min-width:0;min-height:44px;border:0;outline:0;background:none;font:inherit;' +
        'font-size:26px;font-weight:600;text-align:right;font-variant-numeric:tabular-nums;' +
        'letter-spacing:-.02em">' +
        '<span style="color:var(--color-muted);font-size:var(--text-sm);padding-top:6px">' + U + '</span></div>' +
        '<div style="display:flex;gap:10px;margin-top:18px">' +
        '<button id="giCancel" style="flex:1;height:46px;border:1px solid var(--color-line,#E4E4E7);' +
        'border-radius:999px;background:none;font:inherit;font-size:var(--text-md)">取消</button>' +
        '<button id="giOk" style="flex:1.4;height:46px;border:0;border-radius:999px;' +
        'background:var(--color-primary,#18181B);color:var(--color-primary-ink,#fff);font:inherit;' +
        'font-size:var(--text-md);font-weight:600">保存</button></div></div>';

      var input = mask.querySelector('#giIn');
      var field = mask.querySelector('#giField');
      input.addEventListener('focus', function () {
        field.style.borderColor = 'var(--color-primary,#18181B)';
        field.style.background = 'var(--color-surface,#fff)';
      });
      input.addEventListener('blur', function () {
        field.style.borderColor = 'transparent';
        field.style.background = 'var(--color-surface-2,#F4F4F5)';
      });
      input.focus();
      input.select();

      function close() { mask.remove(); }

      mask.querySelectorAll('[data-part]').forEach(function (b) {
        b.addEventListener('click', function () {
          build(D.girthPart(b.dataset.part) || parts[0]);
        });
      });
      mask.querySelector('#giCancel').addEventListener('click', close);

      function save() {
        var v = Number(input.value);
        /* 输入按偏好单位收，落库统一 cm */
        var cm = U === 'in' ? v * 2.54 : v;
        cm = Math.round(cm * 10) / 10;
        if (!cm || cm < 10 || cm > 250) {
          input.style.color = '#DC2626';
          input.value = '';
          input.placeholder = U === 'in' ? '4–98' : '10–250';
          return;
        }
        D.addGirth(p.id, cm);
        if (window.SL && SL.haptic) SL.haptic('MEDIUM');
        close();
        location.reload();
      }

      mask.querySelector('#giOk').addEventListener('click', save);
      input.addEventListener('keydown', function (e) { if (e.key === 'Enter') save(); });
    }

    document.body.appendChild(mask);
    mask.addEventListener('click', function (e) { if (e.target === mask) mask.remove(); });
    build(cur);
  }

  /* 近 14 天：每天练了几组，柱状；没练的空着 */
  function trainChart() {
    var W = 300, top = 8, bot = 104;
    var days = [];
    for (var i = 13; i >= 0; i--) {
      var kk = D.addDays(D.today(), -i);
      var s = sessAll[kk];
      days.push({ k: kk, v: s ? T.totalDone(s) : 0 });
    }
    var max = Math.max.apply(null, days.map(function (x) { return x.v; }).concat([10]));
    var slot = W / days.length;
    var barW = slot - 6;

    var bars = days.map(function (x, i) {
      var h = max > 0 ? (x.v / max) * (bot - top) : 0;
      var xx = i * slot + 3;
      var isToday = x.k === D.today();
      return '<rect x="' + xx.toFixed(1) + '" y="' + (bot - h).toFixed(1) + '" width="' + barW.toFixed(1) +
        '" height="' + Math.max(h, x.v ? 2 : 0).toFixed(1) + '" rx="2.5" fill="#2563EB"' +
        ' fill-opacity="' + (x.v ? (isToday ? '1' : '.78') : '.16') + '"/>' +
        (i % 2 === 0 || isToday
          ? '<text x="' + (xx + barW / 2).toFixed(1) + '" y="' + (bot + 12) + '" fill="#6B6B73" font-size="8"' +
            ' text-anchor="middle">' + d2(x.k) + '</text>'
          : '');
    }).join('');

    /* 参考线：练过的那些天平均几组，看一眼就知道今天算多还是算少 */
    var trained = days.filter(function (x) { return x.v > 0; });
    var avg = trained.length
      ? trained.reduce(function (a, b) { return a + b.v; }, 0) / trained.length
      : 0;
    var refLine = avg > 0
      ? '<line x1="0" y1="' + (bot - (avg / max) * (bot - top)).toFixed(1) +
        '" x2="300" y2="' + (bot - (avg / max) * (bot - top)).toFixed(1) +
        '" stroke="#2563EB" stroke-opacity=".24" stroke-dasharray="4 4"/>' +
        '<text x="300" y="' + (bot - (avg / max) * (bot - top) - 4).toFixed(1) +
        '" fill="#2563EB" fill-opacity=".7" font-size="8.5" text-anchor="end">平均 ' +
        Math.round(avg) + ' 组</text>'
      : '';

    return '<svg viewBox="0 0 300 132" role="img" aria-label="近 14 天训练组数">' +
      '<g stroke="#E4E4E7" stroke-width="1">' +
      '<line x1="0" y1="' + top + '" x2="300" y2="' + top + '"/>' +
      '<line x1="0" y1="' + bot + '" x2="300" y2="' + bot + '"/></g>' +
      refLine + bars + '</svg>';
  }

  function kcalChart() {    var W = 300, H = 132, top = 8, bot = 104;
    var vals = [];
    for (var i = 6; i >= 0; i--) {
      var kk = D.addDays(D.today(), -i);
      vals.push({ k: kk, v: D.daySum(kk).total.kcal });
    }
    var max = Math.max.apply(null, vals.map(function (x) { return x.v; }).concat([goal.kcal]));
    var barW = W / vals.length - 6;

    var bars = vals.map(function (x, i) {
      var h = max > 0 ? (x.v / max) * (bot - top) : 0;
      var xx = i * (W / vals.length) + 3;
      var over = x.v > goal.kcal;
      return '<rect x="' + xx.toFixed(1) + '" y="' + (bot - h).toFixed(1) + '" width="' + barW.toFixed(1) +
        '" height="' + h.toFixed(1) + '" rx="3" fill="' + (over ? '#F59E0B' : '#2563EB') +
        '" fill-opacity="' + (x.v ? '.85' : '.2') + '"/>' +
        '<text x="' + (xx + barW / 2).toFixed(1) + '" y="' + (bot + 12) + '" fill="#6B6B73" font-size="8"' +
        ' text-anchor="middle">' + d2(x.k) + '</text>';
    }).join('');

    var gy = bot - (goal.kcal / max) * (bot - top);
    return '<svg viewBox="0 0 300 132" role="img" aria-label="近 7 天热量柱状图">' +
      '<g stroke="#E4E4E7" stroke-width="1">' +
      '<line x1="0" y1="' + top + '" x2="300" y2="' + top + '"/>' +
      '<line x1="0" y1="' + bot + '" x2="300" y2="' + bot + '"/></g>' +
      '<line x1="0" y1="' + gy.toFixed(1) + '" x2="300" y2="' + gy.toFixed(1) +
      '" stroke="#2563EB" stroke-opacity=".28" stroke-dasharray="4 4"/>' +
      bars + '</svg>';
  }
})();

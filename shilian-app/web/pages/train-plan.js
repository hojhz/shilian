/* 训练计划（train-plan.html）
 *
 * 设计稿把「12 月 8 日 – 14 日」「第 3 周」「今天周四」全写死了，这里按真实日历和真实计划重画：
 *   - 周条取本周一到周日，今天高亮
 *   - 训练日显示圆点，点进去是那天的动作
 *   - 今天该练哪天由计划的 wd 决定；休息日就显示休息
 *   - 动作清单显示每个动作上次练到多重（有记录才显示）
 */
(function () {
  'use strict';

  var D = window.SLD;
  var P = window.PLAN;
  var T = window.SLT;
  if (!D || !P) return;

  var $ = function (n) { return document.getElementById(n); };
  var qs = new URLSearchParams(location.search);
  var WD = P.WD;                                  /* 周一 = 0 */

  var plan = P.load();
  var todayKey = D.today();
  var todayWd = (D.parseKey(todayKey).getDay() + 6) % 7;   /* 周一 = 0 */

  /* ---------- 第几周：和「第 N 天」同一个锚点（档案 start = 安装当天） ----------
     以前从最早一次训练记录算，和 me.js 的口径不一致：
     头一天练了但没记体重，两处显示的周数/天数会互相打架。 */
  var weekNo = D.weekIndex();

  /* 要显示哪一周：?week=<该周第一天日期键> 指定就按它算，否则就是本周。
   * 第 N 周 = 从学习起点（profile.start）起第 N 个七天，和第 6.3 节的 dayIndex/weekIndex 同一套锚点。 */
  var weekParam = qs.get('week');
  var viewWeekNo = weekNo;
  if (weekParam && /^\d{4}-\d{2}-\d{2}$/.test(weekParam)) {
    var dIdx = Math.max(1, Math.round((D.parseKey(weekParam) - D.parseKey(profileStart())) / 86400000) + 1);
    viewWeekNo = Math.max(1, Math.floor((dIdx - 1) / 7) + 1);
  } else {
    weekParam = '';
  }
  /* 视图内「本周第一天」：有参数按参数，没有就按今天推 */
  function profileStart() {
    var p = D.profile ? D.profile() : null;
    return (p && p.start) ? p.start : todayKey;
  }

  /* ---------- 周切换 ---------- */
  /* 点「第 N 周」要真的切到那一周的计划，而不是跳去数据页。
   * 用 ?week=<该周第一天的日期键> 表示要看哪一周；不传就是本周。 */
  var sunStart0 = window.SLP && window.SLP.weekStart() === 0;
  var viewMon = weekParam
    ? D.addDays(weekParam, -((D.parseKey(weekParam).getDay() + 6) % 7))
    : (sunStart0 ? D.addDays(todayKey, -((todayWd + 1) % 7)) : D.addDays(todayKey, -todayWd));
  var seg = document.querySelector('.tp-seg');
  if (seg) {
    var links = seg.querySelectorAll('a');
    var labels = [viewWeekNo - 1, viewWeekNo, viewWeekNo + 1];
    /* 相对当前所在周的称呼：上一周 / 本周 / 下周。 */
    var names = ['上周', '本周', '下周'];
    for (var i = 0; i < links.length; i++) {
      var w = labels[i];
      if (w < 1) {
        /* 第 1 周没有「上一周」，直接不显示这个 tab，别留一个「—」占位 */
        links[i].style.display = 'none';
        links[i].setAttribute('aria-hidden', 'true');
        continue;
      }
      links[i].style.display = '';
      links[i].removeAttribute('aria-hidden');
      links[i].textContent = names[i];
      links[i].setAttribute('aria-selected', w === viewWeekNo ? 'true' : 'false');
      links[i].setAttribute('data-week', w);
      /* 第 w 周第一天：按当前视图那一周平移 (w - viewWeekNo) 周 */
      var wkStart = D.addDays(viewMon, (w - viewWeekNo) * 7);
      links[i].setAttribute('href', w === viewWeekNo ? 'javascript:void 0' : ('train-plan.html?week=' + wkStart));
    }
  }

  /* ---------- 计划名 ---------- */
  var nmEl = $('tpPlanNm');
  var subEl = $('tpPlanSub');
  if (nmEl) nmEl.textContent = plan.nm || '自定义计划';

  var todayDay = null;
  for (var j = 0; j < plan.days.length; j++) if (plan.days[j].wd === todayWd) { todayDay = plan.days[j]; break; }

  if (subEl) {
    subEl.textContent = '每周 ' + plan.days.length + ' 天 · 第 ' + viewWeekNo + ' 周' +
      (plan.days.length ? ' · ' + plan.days.map(function (d) { return d.nm.split(' · ')[0]; }).join(' → ') : '');
  }
  /* ---------- 周条：真实日期 ---------- */
  /* 周起始日跟偏好走：周一开头（默认）或周日开头。
     wd 存储始终是「周一=0」，这里只改周条从哪天开始画。
     看的是本周以外的某周时，高亮那天（tp-today）就只在真·本周出现。 */
  var box = $('tpDays');
  var sunStart = window.SLP && window.SLP.weekStart() === 0;
  var order = sunStart ? [6, 0, 1, 2, 3, 4, 5] : [0, 1, 2, 3, 4, 5, 6];
  var isThisWeek = viewWeekNo === weekNo;

  if (box) {
    box.innerHTML = '';
    for (var d = 0; d < 7; d++) {
      var wd = order[d];
      var k = D.addDays(viewMon, d);
      var dt = D.parseKey(k);
      var pd = null;
      for (var m = 0; m < plan.days.length; m++) if (plan.days[m].wd === wd) { pd = plan.days[m]; break; }

      var a = document.createElement('a');
      a.className = 'tp-day' + (pd ? ' is-plan' : ' tp-rest') + (isThisWeek && wd === todayWd ? ' tp-today' : '');
      if (pd) {
        a.href = 'train-day.html?d=' + encodeURIComponent(pd.id) +
          (isThisWeek ? '' : '&date=' + k);
      } else {
        a.href = 'train-edit.html';
      }
      a.setAttribute('aria-label', (dt.getMonth() + 1) + ' 月 ' + dt.getDate() + ' 日 ' +
        WD[wd] + (pd ? '：' + pd.nm : '：休息'));
      a.innerHTML = '<span class="tp-d">' + dt.getDate() + '</span>' +
        '<span class="tp-w">' + WD[wd].slice(1) + '</span><span class="tp-bar"></span>';
      box.appendChild(a);
    }
  }

  var wkHead = document.querySelector('.tp-week-head span');
  if (wkHead) {
    var e0 = D.parseKey(D.addDays(viewMon, 6));
    var s0 = D.parseKey(viewMon);
    wkHead.textContent = (s0.getMonth() + 1) + ' 月 ' + s0.getDate() + ' 日 – ' +
      (e0.getMonth() + 1) + ' 月 ' + e0.getDate() + ' 日';
  }

  /* ---------- 今天那张卡 ----------
     看本周以外的某周时，「今天那张卡」改成「那一周的今天（同星期几）」，
     训练记录的读取键也跟着换成那周同一天，避免拿真·今天的会话去顶。 */
  var viewDate = isThisWeek ? todayKey : D.addDays(viewMon, sunStart ? (todayWd + 1) % 7 : todayWd);
  var kEl = $('tpTodayK');
  var nm2 = $('tpTodayNm');
  var meta = $('tpTodayMeta');
  var cta = document.querySelector('.tp-today .cta');

  if (todayDay) {
    var no = plan.days.indexOf(todayDay) + 1;
    var dayLabel = D.parseKey(viewDate);
    if (kEl) kEl.textContent = (isThisWeek ? '' : (dayLabel.getMonth() + 1) + ' 月 ' + dayLabel.getDate() + ' 日 · ') +
      '第 ' + viewWeekNo + ' 周 · 训练日 ' + no + ' · ' + WD[todayWd];
    if (nm2) nm2.textContent = todayDay.nm;
    if (meta) {
      meta.innerHTML = '<span><b>' + todayDay.ex.length + '</b> 个动作</span>' +
        '<span><b>' + P.minutes(todayDay) + '</b> 分</span>' +
        '<span><b>' + P.kcal(todayDay) + '</b> kcal</span>';
    }
    if (cta) {
      var sess = T.get(viewDate);
      var started = sess && sess.d === todayDay.id && T.totalDone(sess) > 0;
      cta.textContent = started
        ? '继续训练 · ' + T.totalDone(sess) + '/' + T.totalTarget(sess) + ' 组'
        : (isThisWeek ? '开始训练' : '补练这一天');
      cta.href = 'train-session.html?d=' + encodeURIComponent(todayDay.id) +
        (isThisWeek ? '' : '&date=' + viewDate);
    }
  } else {
    if (kEl) kEl.textContent = '第 ' + viewWeekNo + ' 周 · ' + WD[todayWd];
    if (nm2) nm2.textContent = isThisWeek ? '今天休息' : '这一天是休息日';
    if (meta) meta.innerHTML = '<span>本周排了 <b>' + plan.days.length + '</b> 天</span>';
    if (cta) { cta.textContent = '去排训练日'; cta.href = 'train-edit.html'; }
  }

  /* ---------- 动作清单：今天该练的，或最近一个训练日 ---------- */
  var showDay = todayDay || plan.days[0];
  var listBox = $('tpEx');
  var secHead = document.querySelector('.sec h2');

  if (secHead) secHead.textContent = todayDay ? '今天要练的' : '计划里的第一个训练日';

  if (listBox) {
    listBox.innerHTML = '';
    if (!showDay || !showDay.ex.length) {
      listBox.innerHTML = '<p class="ed-empty" style="padding:16px;font-size:var(--text-sm);color:var(--color-muted)">' +
        '这天还没排动作。点下面「改今天的动作」去加。</p>';
    } else {
      showDay.ex.forEach(function (e, i) {
        var mm = P.ex(e.id);
        var last = T.lastOf(showDay.id, e.id);

        var r = document.createElement('div');
        r.className = 'tp-ex';
        r.innerHTML =
          '<span class="tp-idx">' + String(i + 1).padStart(2, '0') + '</span>' +
          '<span class="grow"><span class="nm"></span><span class="sub"></span></span>' +
          '<button class="tp-check" type="button" aria-pressed="false" aria-label="标记完成">' +
          '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-check-outline"/></svg></button>';

        r.querySelector('.nm').textContent = mm.nm;
        r.querySelector('.sub').innerHTML = e.sets + ' 组 × ' + e.reps + ' 次 · ' + e.kg + ' kg' +
          (last && last.kg ? ' · <span class="tp-prog">上次 ' + last.kg + ' kg</span>' : '') +
          (!last && e.prog ? ' · <span class="tp-prog">渐进</span>' : '');

        /* 勾选状态读今天的会话 */
        var sess = T.get(todayKey);
        var btn = r.querySelector('.tp-check');
        var doneEx = 0;
        if (sess && todayDay && sess.d === todayDay.id) {
          var hit = sess.ex.filter(function (x) { return x.id === e.id; })[0];
          doneEx = hit ? hit.log.length : 0;
          if (doneEx >= e.sets) btn.setAttribute('aria-pressed', 'true');
        }
        btn.addEventListener('click', function () {
          var on = btn.getAttribute('aria-pressed') === 'true';
          btn.setAttribute('aria-pressed', on ? 'false' : 'true');
          if (window.SL && SL.haptic) SL.haptic('LIGHT');
        });

        listBox.appendChild(r);
      });
    }
  }

  var edit = $('tpEditDay');
  if (edit) edit.href = 'train-day.html?d=' + encodeURIComponent(showDay ? showDay.id : (plan.days[0] || {}).id || '');

  /* 顶栏左侧：「第 3 周」→ 当前正在看的那一周 */
  var left = document.querySelector('.mp-top .mp-left');
  if (left) left.textContent = '第 ' + viewWeekNo + ' 周';
})();

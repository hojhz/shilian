/* 训练进行中（train-session.html）
 *
 * 设计稿是一屏写死的「杠铃卧推 第 3 组 40kg×8」。这里做成真的训练页：
 *   - ?d=训练日id 打开，没带参数就用今天该练的那天
 *   - 逐组记重量/次数，完成一组写进 sl.sess.v1，并把消耗同步到 sl.burn.<日期>
 *   - 上一组练完自动开始 90 秒休息倒计时，点一下跳过
 *   - 全部练完「结束训练」回计划页，首页的热量抵扣立刻变
 */
(function () {
  'use strict';

  var D = window.SLD;
  var P = window.PLAN;
  var T = window.SLT;
  if (!D || !P || !T) return;

  var $ = function (n) { return document.getElementById(n); };
  var qs = new URLSearchParams(location.search);
  var k = qs.get('date') || D.today();

  /* ---------- 1. 定训练日 ---------- */
  var plan = P.load();
  var dayId = qs.get('d');
  var day = null;
  for (var i = 0; i < plan.days.length; i++) if (plan.days[i].id === dayId) { day = plan.days[i]; break; }
  if (!day) {
    var wd = (D.parseKey(k).getDay() + 6) % 7;
    for (var j = 0; j < plan.days.length; j++) if (plan.days[j].wd === wd) { day = plan.days[j]; break; }
  }
  if (!day) day = plan.days[0];

  if (!day || !day.ex.length) {
    var main0 = document.querySelector('.ts-page');
    if (main0) {
      main0.innerHTML = '<div class="card" style="margin:16px;padding:20px">' +
        '<h2 style="font-size:var(--text-lg);font-weight:600">这天还没排动作</h2>' +
        '<p style="margin-top:8px;font-size:var(--text-sm);color:var(--color-muted);line-height:1.7">' +
        '先去计划里给「' + (day ? day.nm : '训练日') + '」加上动作，再回来练。</p>' +
        '<a class="cta" style="display:flex;align-items:center;justify-content:center;min-height:48px;' +
        'margin-top:16px;border-radius:var(--radius-md);background:var(--color-accent);color:#fff;' +
        'font-size:var(--text-md);text-decoration:none" href="train-day.html?d=' +
        encodeURIComponent(day ? day.id : '') + '">去排动作</a></div>';
    }
    var bar0 = document.querySelector('.mp-actionbar');
    if (bar0) bar0.remove();
    return;
  }

  /* ---------- 2. 开会话 ---------- */
  var sess = T.start(day.id, k);

  /* 当前动作：URL 带 ?ex=序号 就用它，否则用第一个没练满的 */
  var cur = qs.get('ex') != null ? Math.min(+qs.get('ex'), sess.ex.length - 1) : T.cursor(sess);

  /* 每组输入框的当前值 */
  var inp = {
    kg: sess.ex[cur].target.kg,
    reps: sess.ex[cur].target.reps
  };

  /* ---------- 3. 顶栏 ---------- */
  var title = document.querySelector('.mp-title');
  if (title) title.textContent = day.nm;
  var back = document.querySelector('.mp-back');
  if (back) back.href = 'train-plan.html';

  /* ---------- 4. 渲染 ---------- */
  function mInfo() { return P.ex(sess.ex[cur].id); }

  function render() {
    var e = sess.ex[cur];
    var m = mInfo();
    var done = T.totalDone(sess);
    var total = T.totalTarget(sess);
    var pct = total ? Math.round((done / total) * 100) : 0;

    /* 进度条 */
    var head = document.querySelector('.ts-prog-head span');
    var headB = document.querySelector('.ts-prog-head b');
    var bar = document.querySelector('.ts-prog .meter i');
    if (head) head.textContent = '第 ' + (e.log.length + 1) + ' 组 / 共 ' + e.target.sets + ' 组';
    if (headB) headB.textContent = '已完成 ' + done + ' / ' + total + ' 组';
    if (bar) bar.style.width = pct + '%';

    /* 主卡 */
    var kk = document.querySelector('.ts-main .k');
    var h1 = document.querySelector('.ts-main h1');
    if (kk) kk.textContent = '第 ' + (e.log.length + 1) + ' 组 · ' + (cur + 1) + '/' + sess.ex.length + ' 个动作';
    if (h1) h1.textContent = m.nm;

    var vals = document.querySelectorAll('.ts-main .ts-val');
    if (vals[0]) vals[0].innerHTML = fmt(inp.kg) + '<small>kg</small>';
    if (vals[1]) vals[1].innerHTML = inp.reps + '<small>次</small>';

    /* 按钮文案 */
    var cta = document.querySelector('.ts-main .cta');
    if (cta) {
      var full = e.log.length >= e.target.sets;
      cta.textContent = full
        ? (cur < sess.ex.length - 1 ? '这个动作练完了 · 下一个' : '全部练完 · 结束训练')
        : '完成这组';
    }

    /* 已完成列表 */
    var secHead = document.querySelector('.ts-sec-head span');
    if (secHead) {
      if (restLeft > 0) {
        secHead.textContent = '休息 ' + restLeft + ' 秒 · 点一下跳过';
        secHead.classList.add('is-counting');
      } else {
        secHead.textContent = '组间休息 90 秒';
        secHead.classList.remove('is-counting');
      }
    }
    var secH2 = document.querySelector('.ts-sec-head h2');
    if (secH2) secH2.textContent = '已完成 ' + done + ' 组';

    var rows = document.querySelector('.ts-sec .rows');
    if (rows) {
      var out = '';
      sess.ex.forEach(function (ex, ei) {
        var em = P.ex(ex.id);
        ex.log.forEach(function (lg, li) {
          out += '<div class="ts-set" data-ex="' + ei + '" data-gi="' + li + '">' +
            '<span class="ts-n">第 ' + (li + 1) + ' 组</span>' +
            '<span class="grow">' + em.nm + ' · ' + fmt(lg.kg) + ' kg × ' + lg.reps + '</span>' +
            '<span class="ts-st">完成 · 点撤销</span>' +
            '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-check-outline"/></svg>' +
            '</div>';
        });
      });
      if (e.log.length < e.target.sets) {
        out += '<div class="ts-set ts-doing">' +
          '<span class="ts-n">第 ' + (e.log.length + 1) + ' 组</span>' +
          '<span class="grow">' + m.nm + ' · ' + fmt(inp.kg) + ' kg × ' + inp.reps + '</span>' +
          '<span class="ts-st">进行中</span></div>';
      }
      if (!out) {
        out = '<div class="ts-set"><span class="grow" style="color:var(--color-muted)">' +
          '还没开始，练完第一组会出现在这里</span></div>';
      }
      rows.innerHTML = out;
    }

    /* 动作切换条 */
    var sw = document.querySelector('.ts-switch');
    if (!sw) {
      sw = document.createElement('div');
      sw.className = 'ts-switch';
      var page = document.querySelector('.ts-page');
      if (page) page.insertBefore(sw, page.firstChild);
    }
    sw.innerHTML = sess.ex.map(function (ex, ei) {
      var em = P.ex(ex.id);
      var okAll = ex.log.length >= ex.target.sets;
      return '<a class="ts-chip' + (ei === cur ? ' is-on' : '') + (okAll ? ' is-done' : '') + '"' +
        ' href="train-session.html?d=' + encodeURIComponent(day.id) + '&ex=' + ei +
        (k !== D.today() ? '&date=' + k : '') + '">' +
        (okAll ? '<svg class="icon" aria-hidden="true" style="width:13px;height:13px">' +
          '<use href="icons.svg#ic-tabler-check-outline"/></svg>' : '') +
        em.nm + '<span class="ts-chip-n">' + ex.log.length + '/' + ex.target.sets + '</span></a>';
    }).join('');

    /* 当前动作那个 chip 滚进可视区 */
    var onChip = sw.querySelector('.ts-chip.is-on');
    if (onChip && onChip.scrollIntoView) {
      onChip.scrollIntoView({ block: 'nearest', inline: 'center' });
    }
  }

  function fmt(n) {
    n = Number(n || 0);
    return Number.isInteger(n) ? String(n) : n.toFixed(1);
  }

  /* ---------- 5. 步进器 ---------- */
  var steppers = document.querySelectorAll('.ts-stepper');
  if (steppers[0]) {
    steppers[0].querySelectorAll('button').forEach(function (b, idx) {
      b.addEventListener('click', function () {
        var m = mInfo();
        var unit = (m.eq === '哑铃' || m.eq === '自重') ? 2 : 2.5;
        inp.kg = Math.max(0, Math.round((inp.kg + (idx === 0 ? -unit : unit)) * 10) / 10);
        if (window.SL && SL.haptic) SL.haptic('LIGHT');
        render();
      });
    });
  }
  if (steppers[1]) {
    steppers[1].querySelectorAll('button').forEach(function (b, idx) {
      b.addEventListener('click', function () {
        inp.reps = Math.min(50, Math.max(1, inp.reps + (idx === 0 ? -1 : 1)));
        if (window.SL && SL.haptic) SL.haptic('LIGHT');
        render();
      });
    });
  }

  /* ---------- 6. 休息倒计时 ---------- */
  var restLeft = 0;
  var restTimer = null;

  function startRest(sec) {
    restLeft = sec;
    clearInterval(restTimer);
    restTimer = setInterval(function () {
      restLeft--;
      if (restLeft <= 0) {
        clearInterval(restTimer);
        restLeft = 0;
        if (window.SLN && SLN.notifyNow) {
          SLN.notifyNow('休息结束', '下一组该上了 · ' + mInfo().nm);
        }
      }
      render();
    }, 1000);
  }

  /* ---------- 7. 完成这组 / 结束 ---------- */
  var cta = document.querySelector('.ts-main .cta');
  if (cta) {
    cta.addEventListener('click', function () {
      var e = sess.ex[cur];

      if (e.log.length >= e.target.sets) {
        /* 这个动作满了 → 跳到下一个；全都满了就结束 */
        var next = cur + 1;
        while (next < sess.ex.length && sess.ex[next].log.length >= sess.ex[next].target.sets) next++;
        if (next < sess.ex.length) {
          cur = next;
          inp.kg = sess.ex[cur].target.kg;
          inp.reps = sess.ex[cur].target.reps;
          if (window.SL && SL.haptic) SL.haptic('MEDIUM');
          render();
        } else {
          finish();
        }
        return;
      }

      T.addSet(sess, cur, inp.kg, inp.reps, k);
      if (window.SL && SL.haptic) SL.haptic('MEDIUM');

      /* 渐进：练满目标次数就下次加一点 */
      var doneNow = sess.ex[cur].log.length;
      if (doneNow >= e.target.sets) {
        var m = mInfo();
        if (e.target.prog && inp.reps >= e.target.reps) {
          var up = (m.eq === '哑铃' || m.eq === '自重') ? 2 : 2.5;
          toast(m.nm + ' 练满了，下次加到 ' + fmt(Math.round((e.target.kg + up) * 10) / 10) + ' kg');
        }
      }

      startRest(90);
      render();
    });
  }

  function finish() {
    T.finish(sess, k);
    var burn = T.burn(sess);
    var el = document.querySelector('.mp-actionbar .cta');
    if (el) el.textContent = '已结束 · 消耗 ' + burn + ' kcal';
    if (window.SL && SL.haptic) SL.haptic('HEAVY');
    toast('练完了 · 消耗 ' + burn + ' kcal，已计入今天');
    setTimeout(function () {
      if (window.SLNav) window.SLNav.backTo('train-plan.html'); else location.replace('train-plan.html');
    }, 900);
  }

  var endBtn = document.querySelector('.mp-actionbar .cta');
  if (endBtn) {
    endBtn.textContent = '结束训练';
    endBtn.setAttribute('href', 'javascript:void 0');
    endBtn.addEventListener('click', function (e) {
      e.preventDefault();
      finish();
    });
  }
  var skip = document.querySelector('.mp-actionbar .ghost');
  if (skip) {
    skip.textContent = '跳过这个动作';
    skip.setAttribute('href', 'javascript:void 0');
    skip.addEventListener('click', function (e) {
      e.preventDefault();
      var next = cur + 1;
      if (next < sess.ex.length) {
        cur = next;
        inp.kg = sess.ex[cur].target.kg;
        inp.reps = sess.ex[cur].target.reps;
        render();
      } else finish();
    });
  }

  /* 点休息那行可以直接跳过 */
  var secHeadWrap = document.querySelector('.ts-sec-head');
  if (secHeadWrap) {
    secHeadWrap.style.cursor = 'pointer';
    secHeadWrap.addEventListener('click', function () {
      clearInterval(restTimer);
      restLeft = 0;
      render();
    });
  }

  /* 点「已完成」里的一条可以撤销那一组 —— 用来兜底「点快了/想重记这组」。
   * 撤销后回到被撤的那一组的组号，并切到对应动作，方便立刻重练这一组。 */
  var rowBox = document.querySelector('.ts-sec .rows');
  if (rowBox) {
    rowBox.addEventListener('click', function (ev) {
      var row = ev.target && ev.target.closest ? ev.target.closest('.ts-set') : null;
      if (!row || row.classList.contains('ts-doing')) return;
      var ei = +row.getAttribute('data-ex');
      var li = +row.getAttribute('data-gi');
      if (!sess.ex[ei] || !(li >= 0)) return;
      if (sess.ex[ei].log.length !== li + 1) {
        /* 只能撤销「这一动作最近的那一组」，避免中间挖空导致组号错位 */
        toast('只能撤销这个动作最近一组，先撤销后面几组');
        return;
      }
      T.undoSet(sess, ei, k);
      cur = ei;
      inp.kg = sess.ex[ei].target.kg;
      inp.reps = sess.ex[ei].target.reps;
      clearInterval(restTimer);
      restLeft = 0;
      if (window.SL && SL.haptic) SL.haptic('LIGHT');
      toast('已撤销第 ' + (li + 1) + ' 组');
      render();
    });
  }

  function toast(msg) {
    var el = $('tsToast');
    if (!el) {
      el = document.createElement('div');
      el.id = 'tsToast';
      el.style.cssText = 'position:fixed;left:50%;bottom:calc(120px + env(safe-area-inset-bottom));' +
        'transform:translateX(-50%);max-width:86%;padding:10px 16px;border-radius:999px;' +
        'background:rgba(24,24,27,.92);color:#fff;font-size:var(--text-sm);z-index:60;' +
        'transition:opacity .2s;pointer-events:none;text-align:center;line-height:1.5';
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.style.opacity = '1';
    clearTimeout(el._t);
    el._t = setTimeout(function () { el.style.opacity = '0'; }, 2200);
  }

  render();
})();

/* 我的（me.html）
 *
 * 未登录/已登录两态是设计稿的演示态；自用版不需要账号，
 * 这里统一按「已登录 = 本机」处理，把两套 DOM 都填上真数据。
 * 另外补上体重录入：点「记录体重」弹出输入。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var goal = D.goal();
  var last = D.lastWeight();

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }

  /* 单位：显示走偏好，存储永远是 kg / kcal */
  var P = window.SLP || {
    w: function (v) { return Number(v || 0).toFixed(1); },
    wu: function () { return 'kg'; },
    wf: function (v) { return Number(v || 0).toFixed(1) + ' kg'; },
    k: nf, ku: function () { return 'kcal'; },
    kf: function (v) { return nf(v) + ' kcal'; }
  };
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }

  /* 自用版没有账号体系：固定按已登录渲染。
     注意 data-state 必须留在 <html> 上 —— 页内所有 html[data-state="user"] 规则靠它
     （原来写完又 removeAttribute 掉，导致 guest/user 两套内容同时显示）。 */
  var root = document.documentElement;
  root.setAttribute('data-state', 'user');

  /* ---------- 头部：称呼 + 减脂第几天 ---------- */
  var prof = D.profile();
  var userP = document.querySelector('.me-text-user p');
  if (userP) {
    /* 天数从档案的 start（安装当天）算，见 sl-data.js 的 dayIndex()。
       不再拿最早一条体重当起点 —— 那样会被导入的旧记录或历史假数据带偏。 */
    var days = D.dayIndex();
    userP.innerHTML = '减脂中 · 第 <b>' + days + '</b> 天';
  }

  var nameEl = document.querySelector('.me-text-user h1');
  if (nameEl) nameEl.textContent = prof.name || '我';

  var init = document.querySelector('.me-initial');
  if (init) init.textContent = (prof.name || '食').slice(0, 1);

  /* 登录按钮：自用版不需要账号，未登录态用不上，直接藏掉 */
  var login = document.querySelector('.me-login');
  if (login) login.remove();

  /* ---------- 体重卡：大号数字 + 相对起始体重的变化 ---------- */
  var wtNum = document.getElementById('wtNum');
  var wtDelta = document.getElementById('wtDelta');
  if (wtNum) {
    var cur0 = last ? last.kg : null;
    if (cur0 == null) {
      wtNum.innerHTML = '—<small>' + P.wu() + '</small>';
      if (wtDelta) wtDelta.textContent = '还没记过';
    } else {
      wtNum.innerHTML = P.w(cur0) + '<small>' + P.wu() + '</small>';
      if (wtDelta) {
        /* 差值按 kg 算，显示走偏好单位；目标起点是 goal.start */
        var base = Number(goal.start || 0);
        if (!base) {
          wtDelta.textContent = '';
        } else {
          var diffKg = cur0 - base;
          var diff = P.wu() === 'lb' ? diffKg * 2.20462 : P.wu() === '斤' ? diffKg * 2 : diffKg;
          var abs = Math.abs(diff).toFixed(1);
          if (Math.abs(diff) < 0.05) {
            wtDelta.className = 'me-wt-delta';
            wtDelta.textContent = '与起始持平';
          } else {
            wtDelta.className = 'me-wt-delta ' + (diff < 0 ? 'is-down' : 'is-up');
            wtDelta.innerHTML = '比起始 <b>' + (diff < 0 ? '−' : '+') + abs + '</b> ' + P.wu();
          }
        }
      }
    }
  }

  /* ---------- 目标卡 ---------- */
  var dl = document.querySelector('.me-goal dl');
  if (dl) {
    var cur = last ? last.kg : (goal.start || 0);
    var remain = Math.max(0, cur - goal.weight);
    dl.innerHTML =
      '<div><dt>目标体重</dt><dd><span class="me-dd-user">' + P.w(goal.weight) + '<small>' + P.wu() + '</small></span></dd></div>' +
      '<div><dt>每周减重</dt><dd><span class="me-dd-user">' + P.w(goal.weekly) + '<small>' + P.wu() + '</small></span></dd></div>' +
      '<div><dt>每日热量</dt><dd><span class="me-dd-user">' + P.k(goal.kcal) + '<small>' + P.ku() + '</small></span></dd></div>';
  }

  var goalSub = document.querySelector('.me-goal-head h2');
  if (goalSub) goalSub.textContent = last ? '目标 · 还差 ' + P.wf(remain) : '目标';

  /* ---------- 设置行 ---------- */
  var rows = document.querySelectorAll('.me-rows .row');

  /* 训练计划 */
  if (rows[0] && window.PLAN) {
    var plan = window.PLAN.load();
    var sub0 = rows[0].querySelector('.sub');
    if (sub0) sub0.textContent = plan.nm + ' · 第 ' + D.weekIndex() + ' 周 · ' + plan.days.length + ' 个训练日';
  }

  /* 提醒 */
  if (rows[1] && window.SLN) {
    var st = SLN.read();
    var sub1 = rows[1].querySelector('.sub');
    if (sub1) {
      if (!st.master) sub1.textContent = '已关闭';
      else {
        var on = [];
        ['lunch', 'dinner', 'train', 'weight', 'weekly'].forEach(function (id) {
          var it = st.items[id];
          if (!it || !it.on) return;
          var nm = { lunch: '午餐', dinner: '晚餐', train: '训练', weight: '称重', weekly: '周报' }[id];
          on.push(nm + ' ' + D.pad(it.h) + ':' + D.pad(it.m));
        });
        sub1.textContent = on.length ? on.slice(0, 3).join(' · ') : '都关着';
      }
    }
  }

  /* 健康数据：显示 Health Connect 连接状态 */
  if (rows[2] && window.SLH) {
    var sub2 = rows[2].querySelector('.sub');
    if (sub2) {
      if (!SLH.isNative()) sub2.textContent = '仅 APK 可用 · 读取活动消耗';
      else SLH.status().then(function (s) {
        if (!s.available) sub2.textContent = '未安装健康服务 · 点此查看';
        else SLH.granted().then(function (g) {
          sub2.textContent = g.readCalories ? '已连接 · 活动消耗已接入' : '点此授权读取活动消耗';
        });
      }).catch(function () { sub2.textContent = '读取活动消耗'; });
    }
  }

  /* 数据导出：把演示态的禁用去掉（健康数据行插在偏好前，索引变成 4） */
  if (rows[4]) {
    rows[4].classList.remove('is-off');
    rows[4].removeAttribute('aria-disabled');
    var sub4 = rows[4].querySelector('.sub');
    var mealDays = Object.keys(D.allMeals()).length;
    if (sub4) sub4.textContent = 'CSV · JSON 备份 · ' + mealDays + ' 天记录';
  }

  /* 关于 */
  if (rows[5]) {
    var sub5 = rows[5].querySelector('.sub');
    if (sub5) sub5.textContent = '版本 ' + (window.SL_VER || '') + ' · 本地存储';
  }

  /* 退出登录 → 清数据入口，改成「清空数据」 */
  var out = document.querySelector('.me-out a');
  if (out) {
    out.textContent = '清空所有记录';
    out.setAttribute('href', 'javascript:void 0');
    out.addEventListener('click', function (e) {
      e.preventDefault();
      if (!confirm('清空全部饮食、体重与目标数据？此操作不可撤销，建议先导出备份。')) return;
      D.clearAll();
      try { localStorage.removeItem('sl.basket.v1'); } catch (err) {}
      location.reload();
    });
  }

  var ver = document.querySelector('.me-ver');
  if (ver) ver.textContent = '食练 ' + (window.SL_VER || '') + ' · 本地版';

  /* ---------- 体重录入 ---------- */
  /* 输入框按偏好单位显示与接收，落库前统一折回 kg */
  function weightSheet() {
    var U = P.wu();
    var shown = last ? P.w(last.kg) : '';

    var mask = document.createElement('div');
    mask.style.cssText = 'position:fixed;inset:0;z-index:200;background:rgba(24,24,27,.42);' +
      'display:flex;align-items:flex-end';
    mask.innerHTML =
      '<div style="width:100%;background:var(--color-surface,#fff);border-radius:18px 18px 0 0;' +
      'padding:20px 20px calc(20px + env(safe-area-inset-bottom,0px))">' +
      '<div style="font-size:var(--text-lg);font-weight:600;margin-bottom:4px">记录体重</div>' +
      '<div style="font-size:var(--text-sm);color:var(--color-muted);margin-bottom:16px">' +
      '早上空腹称最准，同一天再记会覆盖</div>' +
      '<div id="wtField" style="display:flex;align-items:center;gap:8px;padding:10px 20px 10px 16px;' +
      'border-radius:999px;background:var(--color-surface-2,#F4F4F5);' +
      'border:1.5px solid transparent;transition:border-color .16s ease">' +
      '<input id="wtIn" type="text" inputmode="decimal" value="' + shown + '" placeholder="76.4" ' +
      'style="flex:1;min-width:0;min-height:44px;border:0;outline:0;background:none;font:inherit;' +
      'font-size:26px;font-weight:600;text-align:right;font-variant-numeric:tabular-nums;' +
      'letter-spacing:-.02em">' +
      '<span style="color:var(--color-muted);font-size:var(--text-sm);padding-top:6px">' + U + '</span></div>' +
      '<div style="display:flex;gap:10px;margin-top:18px">' +
      '<button id="wtCancel" style="flex:1;height:46px;border:1px solid var(--color-line,#E4E4E7);' +
      'border-radius:999px;background:none;font:inherit;font-size:var(--text-md)">取消</button>' +
      '<button id="wtOk" style="flex:1.4;height:46px;border:0;border-radius:999px;' +
      'background:var(--color-primary,#18181B);color:var(--color-primary-ink,#fff);font:inherit;' +
      'font-size:var(--text-md);font-weight:600">保存</button></div></div>';

    document.body.appendChild(mask);
    var input = mask.querySelector('#wtIn');
    var field = mask.querySelector('#wtField');
    /* 聚焦时给整个胶囊描一圈，别让系统 focus ring 落在 input 上把圆角切掉 */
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

    mask.querySelector('#wtCancel').addEventListener('click', close);
    mask.addEventListener('click', function (e) { if (e.target === mask) close(); });

    function save() {
      var v = Number(input.value);
      /* 折回 kg 再判断范围（20–300 kg） */
      var kg = U === 'lb' ? v / 2.20462 : U === '斤' ? v / 2 : v;
      if (!kg || kg < 20 || kg > 300) {
        input.style.color = '#DC2626';
        input.value = '';
        input.placeholder = U === 'lb' ? '44–661' : U === '斤' ? '40–600' : '20–300';
        return;
      }
      D.addWeight(Math.round(kg * 10) / 10);
      if (window.SL && SL.haptic) SL.haptic('MEDIUM');
      close();
      location.reload();
    }

    mask.querySelector('#wtOk').addEventListener('click', save);
    input.addEventListener('keydown', function (e) { if (e.key === 'Enter') save(); });
  }

  /* 体重卡整卡可点（右侧胶囊只是视觉提示，不再是小热区） */
  var wtCard = document.getElementById('wtCard');
  if (wtCard) {
    wtCard.addEventListener('click', function (e) { e.preventDefault(); weightSheet(); });
    wtCard.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); weightSheet(); }
    });
  }

  /* 从 data-trend 的「记录体重」跳过来 */
  if (location.hash === '#wt') setTimeout(weightSheet, 260);

  /* ---------- 清掉旧版假体重的提示 ---------- */
  /* 0.3.x 的 seed() 往库里写了 9 条假体重，0.5.x 按指纹清掉。
   * 用户会发现记录少了，得说一句，不然以为是丢数据。 */
  if (window.SLD && SLD.legacyWiped && SLD.legacyWiped() > 0) {
    var main0 = document.querySelector('.mp-page');
    if (main0) {
      var wtip = document.createElement('div');
      wtip.className = 'sl-backup-tip';
      wtip.dataset.show = 'true';
      wtip.innerHTML = '<span class="grow">已清掉旧版本预置的 ' + SLD.legacyWiped() +
        ' 条示例体重记录，那些不是你自己记的。</span>';
      var sec0 = main0.querySelector('.sec');
      if (sec0) main0.insertBefore(wtip, sec0);
      else main0.appendChild(wtip);
    }
  }

  /* ---------- 备份提示：超过 7 天没备份 ---------- */
  if (window.SL && SL.backupAge && SL.backupAge() > 7) {
    var main = document.querySelector('.mp-page');
    if (main) {
      var tip = document.createElement('div');
      tip.className = 'sl-backup-tip';
      tip.dataset.show = 'true';
      tip.innerHTML = '<span class="grow">上次备份是 ' +
        (SL.backupAge() === Infinity ? '从没备份过' : SL.backupAge() + ' 天前') +
        '，导一份存着更稳。</span><button type="button">去备份</button>';
      var firstSec = main.querySelector('.sec');
      if (firstSec) main.insertBefore(tip, firstSec);
      else main.appendChild(tip);
      tip.querySelector('button').addEventListener('click', function () {
        if (window.SLNav) window.SLNav.go('data-export.html'); else location.replace('data-export.html');
      });
    }
  }
})();

/* 目标设置（goal-edit.html）
 *
 * 输入：当前体重 / 目标体重 / 每周减重 / 活动水平
 * 输出：每日建议摄入 + 三大宏
 *
 * 算式：Mifflin-St Jeor 算 BMR，乘活动系数得 TDEE，
 * 再减掉「每周减 X kg」对应的每日缺口（1 kg 脂肪 ≈ 7700 kcal）。
 * 性别/年龄/身高没有界面，存在 goal 里，默认男 20 岁 175cm。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var ACT = [
    { nm: '久坐', k: 1.2, note: '几乎不动，办公室为主' },
    { nm: '轻度', k: 1.375, note: '每周动 1–3 次' },
    { nm: '中度', k: 1.55, note: '每周动 3–5 次' },
    { nm: '高强度', k: 1.725, note: '每周动 6 次以上' }
  ];

  var goal = D.goal();
  var last = D.lastWeight();

  /* 身体参数：没有就落默认值 */
  var body = goal.body || { sex: 'm', age: 20, h: 175 };
  goal.body = body;

  var state = {
    cur: last ? last.kg : (goal.start || 76.4),
    target: goal.weight || 72,
    weekly: goal.weekly || 0.5,
    act: typeof goal.act === 'number' ? goal.act : 1
  };

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }

  /* 单位：输入框按偏好单位显示与接收，算的时候折回 kg / kcal */
  var P = window.SLP || {
    w: function (v) { return Number(v || 0).toFixed(1); },
    wu: function () { return 'kg'; },
    wf: function (v) { return Number(v || 0).toFixed(1) + ' kg'; },
    k: nf, ku: function () { return 'kcal'; },
    kf: function (v) { return nf(v) + ' kcal'; }
  };
  var WU = P.wu();
  function toKg(v) {
    return WU === 'lb' ? v / 2.20462 : WU === '斤' ? v / 2 : v;
  }

  var inputs = document.querySelectorAll('.ge-field input');
  if (inputs[0]) { inputs[0].value = P.w(state.cur); }
  if (inputs[1]) { inputs[1].value = P.w(state.target); }

  /* 每周减重 seg：href 去掉，改成按钮行为 */
  var segBtns = document.querySelectorAll('.ge-block .seg a');
  segBtns.forEach(function (a, i) {
    var v = [0.25, 0.5, 0.75][i];
    a.setAttribute('href', 'javascript:void 0');
    /* 标签跟着单位走：lb 时显示 0.55 lb / 1.1 lb / 1.65 lb */
    a.textContent = P.w(v) + ' ' + WU;
    a.addEventListener('click', function (e) {
      e.preventDefault();
      state.weekly = v;
      paint();
    });
  });

  /* 活动水平 chips */
  var chips = document.querySelectorAll('.ge-block .chips .chip');
  chips.forEach(function (a, i) {
    a.setAttribute('href', 'javascript:void 0');
    a.addEventListener('click', function (e) {
      e.preventDefault();
      state.act = i;
      paint();
    });
  });

  /* 输入即时算：输入框收的是偏好单位，折回 kg 再存 */
  if (inputs[0]) {
    inputs[0].addEventListener('input', function () {
      var kg = toKg(Number(inputs[0].value));
      if (kg >= 20 && kg <= 300) { state.cur = kg; paint(); }
    });
  }
  if (inputs[1]) {
    inputs[1].addEventListener('input', function () {
      var kg = toKg(Number(inputs[1].value));
      if (kg >= 20 && kg <= 300) { state.target = kg; paint(); }
    });
  }

  /* ---------- 计算 ---------- */
  function calc() {
    var bmr = 10 * state.cur + 6.25 * body.h - 5 * body.age + (body.sex === 'f' ? -161 : 5);
    var tdee = bmr * ACT[state.act].k;
    var deficit = state.weekly * 7700 / 7;
    var kcal = Math.max(1200, Math.round((tdee - deficit) / 10) * 10);

    /* 蛋白按目标体重 1.6 g/kg；脂肪占 25%；剩下给碳水 */
    var p = Math.round(state.target * 1.6);
    var f = Math.round(kcal * 0.25 / 9);
    var c = Math.max(0, Math.round((kcal - p * 4 - f * 9) / 4));

    return {
      bmr: Math.round(bmr), tdee: Math.round(tdee),
      deficit: Math.round(deficit), kcal: kcal, p: p, c: c, f: f
    };
  }

  function paint() {
    segBtns.forEach(function (a, i) {
      a.setAttribute('aria-selected', [0.25, 0.5, 0.75][i] === state.weekly ? 'true' : 'false');
    });
    chips.forEach(function (a, i) {
      a.setAttribute('aria-selected', i === state.act ? 'true' : 'false');
    });

    var r = calc();

    var big = document.querySelector('.ge-big strong');
    if (big) big.textContent = P.k(r.kcal);

    var bigU = document.querySelector('.ge-big span');
    if (bigU) bigU.textContent = P.ku();

    var note = document.querySelector('.ge-note');
    if (note) {
      var gap = r.tdee - r.kcal;
      note.textContent = '按' + ACT[state.act].nm + '活动、每周减 ' + P.wf(state.weekly) +
        '算的，比维持体重少 ' + P.kf(gap) + '。' +
        (state.target >= state.cur ? '（目标体重不低于当前，按维持算）' : '');
    }

    var dd = document.querySelectorAll('.ge-result .macro-grid dd');
    if (dd[0]) dd[0].innerHTML = r.p + '<small> g</small>';
    if (dd[1]) dd[1].innerHTML = r.c + '<small> g</small>';
    if (dd[2]) dd[2].innerHTML = r.f + '<small> g</small>';

    /* 附加一行：维持 / 缺口，方便核对 */
    var card = document.querySelector('.ge-result');
    if (card) {
      var extra = card.querySelector('.ge-bmr');
      if (!extra) {
        extra = document.createElement('p');
        extra.className = 'ge-note ge-bmr';
        extra.style.marginTop = '6px';
        card.appendChild(extra);
      }
      extra.textContent = '基础代谢 ' + P.kf(r.bmr) + ' · 维持 ' + P.kf(r.tdee) +
        ' · 每日缺口 ' + P.kf(r.deficit);
    }
  }

  /* ---------- 保存 ---------- */
  var save = document.querySelector('.mp-actionbar .cta');
  if (save) {
    save.setAttribute('href', 'javascript:void 0');
    save.addEventListener('click', function (e) {
      e.preventDefault();
      var r = calc();
      D.setGoal({
        kcal: r.kcal, p: r.p, c: r.c, f: r.f,
        weight: state.target, weekly: state.weekly,
        start: state.cur, act: state.act, body: body
      });
      D.addWeight(state.cur);
      /* 档案跟着改：身高/性别/年龄/目标体重/速度/活动水平都是「我的」页和
         首页要读的，只写 goal 会让两处数据打架。start 不在这里动 ——
         它是安装当天，改目标不该把「第 N 天」重置。 */
      D.setProfile({
        sex: body.sex, age: body.age, h: body.h,
        target: state.target, weekly: state.weekly, act: state.act
      });
      if (window.SLN) SLN.sync();
      if (window.SLNav) window.SLNav.go('me.html'); else location.replace('me.html');
    });
  }

  paint();
})();

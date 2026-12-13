/* 食练 · 训练计划数据层（自定义计划 / 训练日 / 动作库共用） */
(function (g) {
  'use strict';

  /* 动作库：id / 名称 / 肌群 / 器械 / 每分钟热量 / 是否主项 */
  var LIB = [
    { id: 'bench', nm: '杠铃卧推', mg: '胸', eq: '杠铃', kcal: 7.5, main: true, tip: '肩胛后缩下沉，杠铃落到乳头连线' },
    { id: 'db-bench', nm: '哑铃卧推', mg: '胸', eq: '哑铃', kcal: 7.0, main: true, tip: '下落到底时肘略低于躯干' },
    { id: 'inc-db', nm: '上斜哑铃卧推', mg: '胸', eq: '哑铃', kcal: 6.8, main: false, tip: '椅背 30 度，别抬太高变成肩推' },
    { id: 'fly', nm: '绳索夹胸', mg: '胸', eq: '绳索', kcal: 5.5, main: false, tip: '肘微屈固定，用胸把把手合起来' },
    { id: 'pushup', nm: '俯卧撑', mg: '胸', eq: '自重', kcal: 6.2, main: false, tip: '身体一条线，胸口贴近地面' },
    { id: 'row', nm: '杠铃划船', mg: '背', eq: '杠铃', kcal: 7.8, main: true, tip: '髋铰链固定，拉到肚脐上方' },
    { id: 'lat', nm: '高位下拉', mg: '背', eq: '器械', kcal: 6.5, main: true, tip: '先沉肩再拉，别用二头抢力' },
    { id: 'pullup', nm: '引体向上', mg: '背', eq: '自重', kcal: 8.0, main: true, tip: '下巴过杠，下放到底不完全放松' },
    { id: 'cable-row', nm: '坐姿绳索划船', mg: '背', eq: '绳索', kcal: 6.3, main: false, tip: '腰别前后晃，肩胛后缩收尾' },
    { id: 'face-pull', nm: '面拉', mg: '背', eq: '绳索', kcal: 5.0, main: false, tip: '拉到眼睛高度，肘高于手' },
    { id: 'squat', nm: '杠铃深蹲', mg: '腿', eq: '杠铃', kcal: 9.2, main: true, tip: '蹲到大腿平行，膝盖跟脚尖同向' },
    { id: 'rdl', nm: '罗马尼亚硬拉', mg: '腿', eq: '杠铃', kcal: 8.4, main: true, tip: '膝盖微屈固定，靠髋往后坐' },
    { id: 'leg-press', nm: '腿举', mg: '腿', eq: '器械', kcal: 7.0, main: true, tip: '下放到膝角 90 度，腰别离开靠垫' },
    { id: 'leg-curl', nm: '坐姿腿弯举', mg: '腿', eq: '器械', kcal: 5.2, main: false, tip: '收尾停一秒，慢放' },
    { id: 'lunge', nm: '哑铃箭步蹲', mg: '腿', eq: '哑铃', kcal: 7.6, main: false, tip: '前脚掌踩实，后膝接近地面' },
    { id: 'calf', nm: '站姿提踵', mg: '腿', eq: '器械', kcal: 4.5, main: false, tip: '顶到最高停一秒，别弹' },
    { id: 'ohp', nm: '肩上推举', mg: '肩', eq: '杠铃', kcal: 6.8, main: true, tip: '核心收紧，别塌腰后仰' },
    { id: 'db-press', nm: '坐姿哑铃推肩', mg: '肩', eq: '哑铃', kcal: 6.2, main: false, tip: '推到手臂接近伸直不锁死' },
    { id: 'lateral', nm: '哑铃侧平举', mg: '肩', eq: '哑铃', kcal: 4.8, main: false, tip: '抬到与肩平，用肘带不要耸肩' },
    { id: 'rear-fly', nm: '俯身飞鸟', mg: '肩', eq: '哑铃', kcal: 4.6, main: false, tip: '背平，肩膀后束发力' },
    { id: 'curl', nm: '哑铃弯举', mg: '手臂', eq: '哑铃', kcal: 4.2, main: false, tip: '肘固定在身侧，别甩腰' },
    { id: 'pushdown', nm: '绳索下压', mg: '手臂', eq: '绳索', kcal: 4.4, main: false, tip: '大臂夹紧，只动前臂' },
    { id: 'dip', nm: '双杠臂屈伸', mg: '手臂', eq: '自重', kcal: 6.6, main: false, tip: '上身前倾一点，下放到肘 90 度' },
    { id: 'plank', nm: '平板支撑', mg: '核心', eq: '自重', kcal: 4.0, main: false, tip: '臀别翘，肋骨下压' },
    { id: 'crunch', nm: '卷腹', mg: '核心', eq: '自重', kcal: 4.2, main: false, tip: '下巴留一拳，靠腹卷起' },
    { id: 'deadbug', nm: '死虫式', mg: '核心', eq: '自重', kcal: 3.8, main: false, tip: '腰贴地，对侧手脚慢慢伸' }
  ];

  var MLIST = ['胸', '背', '腿', '肩', '手臂', '核心'];

  var KEY = 'sl_plan_draft_v1';

  /* 默认草稿：推拉腿 PPL，与全站「三分化 PPL」对齐 */
  function draft() {
    return {
      nm: '三分化 PPL',
      per: 3,
      days: [
        { id: 'd-push', nm: '上肢推 · 卧推日', wd: 1, ex: [
          { id: 'bench', sets: 4, reps: 8, kg: 40, prog: true },
          { id: 'ohp', sets: 3, reps: 10, kg: 20, prog: true },
          { id: 'pushdown', sets: 3, reps: 12, kg: 25, prog: false },
          { id: 'lateral', sets: 3, reps: 15, kg: 8, prog: false }
        ] },
        { id: 'd-pull', nm: '上肢拉 · 划船日', wd: 3, ex: [
          { id: 'row', sets: 4, reps: 8, kg: 45, prog: true },
          { id: 'lat', sets: 3, reps: 10, kg: 40, prog: true },
          { id: 'face-pull', sets: 3, reps: 15, kg: 15, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-legs', nm: '下肢 · 深蹲日', wd: 5, ex: [
          { id: 'squat', sets: 4, reps: 6, kg: 60, prog: true },
          { id: 'rdl', sets: 3, reps: 8, kg: 50, prog: true },
          { id: 'leg-press', sets: 3, reps: 12, kg: 80, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 30, prog: false }
        ] }
      ]
    };
  }

  function clone(o) { return JSON.parse(JSON.stringify(o)); }

  /* ================= 计划模板库 =================
   * 三分化 / 四分化是健身圈最主流的两套排法：
   *   三分化 PPL —— 推、拉、腿各一天，同一肌群一周练一次，恢复最轻松
   *   四分化上下肢 —— 上肢两天、下肢两天，同一肌群一周练两次，效率更高
   * 每套都写全动作、组数、次数、起始重量，套用后仍可在 train-edit 里改。
   */
  var TPL = [
    {
      id: 'ppl3',
      nm: '推拉腿 PPL',
      tag: '新手',
      per: 3,
      days: [
        { id: 'd-push', nm: '上肢推 · 卧推日', wd: 1, ex: [
          { id: 'bench', sets: 4, reps: 8, kg: 40, prog: true },
          { id: 'ohp', sets: 3, reps: 10, kg: 20, prog: true },
          { id: 'pushdown', sets: 3, reps: 12, kg: 25, prog: false },
          { id: 'lateral', sets: 3, reps: 15, kg: 8, prog: false }
        ] },
        { id: 'd-pull', nm: '上肢拉 · 划船日', wd: 3, ex: [
          { id: 'row', sets: 4, reps: 8, kg: 45, prog: true },
          { id: 'lat', sets: 3, reps: 10, kg: 40, prog: true },
          { id: 'face-pull', sets: 3, reps: 15, kg: 15, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-legs', nm: '下肢 · 深蹲日', wd: 5, ex: [
          { id: 'squat', sets: 4, reps: 6, kg: 60, prog: true },
          { id: 'rdl', sets: 3, reps: 8, kg: 50, prog: true },
          { id: 'leg-press', sets: 3, reps: 12, kg: 80, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 30, prog: false }
        ] }
      ]
    },
    {
      id: 'ppl6',
      nm: '推拉腿 PPL ×2',
      tag: '进阶',
      per: 6,
      days: [
        { id: 'd-push-a', nm: '推 A · 卧推为主', wd: 0, ex: [
          { id: 'bench', sets: 4, reps: 6, kg: 42.5, prog: true },
          { id: 'inc-db', sets: 3, reps: 10, kg: 16, prog: true },
          { id: 'lateral', sets: 3, reps: 15, kg: 8, prog: false },
          { id: 'pushdown', sets: 3, reps: 12, kg: 25, prog: false }
        ] },
        { id: 'd-pull-a', nm: '拉 A · 划船为主', wd: 1, ex: [
          { id: 'row', sets: 4, reps: 8, kg: 47.5, prog: true },
          { id: 'lat', sets: 3, reps: 10, kg: 42.5, prog: true },
          { id: 'face-pull', sets: 3, reps: 15, kg: 15, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-legs-a', nm: '腿 A · 深蹲为主', wd: 2, ex: [
          { id: 'squat', sets: 4, reps: 6, kg: 62.5, prog: true },
          { id: 'rdl', sets: 3, reps: 8, kg: 52.5, prog: true },
          { id: 'leg-press', sets: 3, reps: 12, kg: 85, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 32.5, prog: false }
        ] },
        { id: 'd-push-b', nm: '推 B · 肩为主', wd: 4, ex: [
          { id: 'ohp', sets: 4, reps: 8, kg: 25, prog: true },
          { id: 'db-bench', sets: 3, reps: 10, kg: 18, prog: true },
          { id: 'fly', sets: 3, reps: 12, kg: 12, prog: false },
          { id: 'dip', sets: 3, reps: 8, kg: 0, prog: false }
        ] },
        { id: 'd-pull-b', nm: '拉 B · 引体为主', wd: 5, ex: [
          { id: 'pullup', sets: 4, reps: 6, kg: 0, prog: true },
          { id: 'cable-row', sets: 3, reps: 10, kg: 45, prog: true },
          { id: 'rear-fly', sets: 3, reps: 15, kg: 6, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-legs-b', nm: '腿 B · 硬拉为主', wd: 6, ex: [
          { id: 'rdl', sets: 4, reps: 6, kg: 55, prog: true },
          { id: 'lunge', sets: 3, reps: 10, kg: 16, prog: true },
          { id: 'leg-curl', sets: 3, reps: 12, kg: 30, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 32.5, prog: false }
        ] }
      ]
    },
    {
      id: 'cut3',
      nm: '减脂三分化',
      tag: '热量缺口期',
      per: 3,
      days: [
        { id: 'd-upper', nm: '上肢 · 循环', wd: 0, ex: [
          { id: 'bench', sets: 3, reps: 10, kg: 35, prog: true },
          { id: 'lat', sets: 3, reps: 10, kg: 35, prog: true },
          { id: 'ohp', sets: 3, reps: 12, kg: 15, prog: false },
          { id: 'cable-row', sets: 3, reps: 12, kg: 35, prog: false }
        ] },
        { id: 'd-lower', nm: '下肢 · 循环', wd: 2, ex: [
          { id: 'squat', sets: 3, reps: 10, kg: 45, prog: true },
          { id: 'rdl', sets: 3, reps: 10, kg: 40, prog: true },
          { id: 'lunge', sets: 3, reps: 12, kg: 12, prog: false },
          { id: 'plank', sets: 3, reps: 45, kg: 0, prog: false }
        ] },
        { id: 'd-full', nm: '全身 · 代谢', wd: 4, ex: [
          { id: 'db-bench', sets: 3, reps: 12, kg: 14, prog: false },
          { id: 'lat', sets: 3, reps: 12, kg: 32.5, prog: false },
          { id: 'leg-press', sets: 3, reps: 15, kg: 60, prog: false },
          { id: 'crunch', sets: 3, reps: 20, kg: 0, prog: false }
        ] }
      ]
    },
    {
      id: 'ul4',
      nm: '上下肢分化 4 练',
      tag: '中阶',
      per: 4,
      days: [
        { id: 'd-ua', nm: '上肢 A', wd: 0, ex: [
          { id: 'bench', sets: 4, reps: 8, kg: 40, prog: true },
          { id: 'row', sets: 4, reps: 8, kg: 45, prog: true },
          { id: 'ohp', sets: 3, reps: 10, kg: 20, prog: false },
          { id: 'lat', sets: 3, reps: 10, kg: 40, prog: false }
        ] },
        { id: 'd-la', nm: '下肢 A', wd: 1, ex: [
          { id: 'squat', sets: 4, reps: 6, kg: 60, prog: true },
          { id: 'rdl', sets: 3, reps: 8, kg: 50, prog: true },
          { id: 'leg-press', sets: 3, reps: 12, kg: 80, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 30, prog: false }
        ] },
        { id: 'd-ub', nm: '上肢 B', wd: 3, ex: [
          { id: 'inc-db', sets: 4, reps: 8, kg: 18, prog: true },
          { id: 'cable-row', sets: 4, reps: 10, kg: 42.5, prog: true },
          { id: 'lateral', sets: 3, reps: 15, kg: 8, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-lb', nm: '下肢 B', wd: 4, ex: [
          { id: 'rdl', sets: 4, reps: 8, kg: 52.5, prog: true },
          { id: 'lunge', sets: 3, reps: 10, kg: 16, prog: false },
          { id: 'leg-curl', sets: 3, reps: 12, kg: 30, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 32.5, prog: false }
        ] }
      ]
    },
    {
      id: 'ul4p',
      nm: '上下肢加重版',
      tag: '进阶',
      per: 4,
      days: [
        { id: 'd-ua-p', nm: '上肢 A · 加重', wd: 0, ex: [
          { id: 'bench', sets: 4, reps: 6, kg: 42.5, prog: true },
          { id: 'row', sets: 4, reps: 6, kg: 47.5, prog: true },
          { id: 'ohp', sets: 3, reps: 8, kg: 22.5, prog: true },
          { id: 'lat', sets: 3, reps: 8, kg: 42.5, prog: false },
          { id: 'lateral', sets: 3, reps: 15, kg: 8, prog: false }
        ] },
        { id: 'd-la-p', nm: '下肢 A · 加重', wd: 1, ex: [
          { id: 'squat', sets: 4, reps: 5, kg: 65, prog: true },
          { id: 'rdl', sets: 3, reps: 6, kg: 55, prog: true },
          { id: 'leg-press', sets: 3, reps: 10, kg: 90, prog: false },
          { id: 'leg-curl', sets: 3, reps: 12, kg: 30, prog: false },
          { id: 'calf', sets: 4, reps: 15, kg: 32.5, prog: false }
        ] },
        { id: 'd-ub-p', nm: '上肢 B · 加重', wd: 3, ex: [
          { id: 'db-bench', sets: 4, reps: 8, kg: 20, prog: true },
          { id: 'pullup', sets: 4, reps: 6, kg: 0, prog: true },
          { id: 'dip', sets: 3, reps: 8, kg: 0, prog: false },
          { id: 'face-pull', sets: 3, reps: 15, kg: 15, prog: false },
          { id: 'curl', sets: 3, reps: 12, kg: 10, prog: false }
        ] },
        { id: 'd-lb-p', nm: '下肢 B · 加重', wd: 4, ex: [
          { id: 'squat', sets: 4, reps: 8, kg: 55, prog: true },
          { id: 'rdl', sets: 4, reps: 6, kg: 57.5, prog: true },
          { id: 'lunge', sets: 3, reps: 10, kg: 18, prog: false },
          { id: 'leg-curl', sets: 3, reps: 12, kg: 32.5, prog: false },
          { id: 'calf', sets: 4, reps: 20, kg: 32.5, prog: false }
        ] }
      ]
    }
  ];

  function tpl(id) {
    for (var i = 0; i < TPL.length; i++) if (TPL[i].id === id) return TPL[i];
    return null;
  }

  /* 套用模板：深拷贝一份写进 sl_plan_draft_v1，训练日 id 重新生成，
     免得和历史会话里同 id 的训练日混在一起 */
  function apply(id) {
    var t = tpl(id);
    if (!t) return null;
    var d = {
      nm: t.nm,
      per: t.per,
      days: t.days.map(function (day) {
        var c = clone(day);
        c.id = uid();
        c.ex = c.ex.map(function (e) {
          return { id: e.id, sets: e.sets, reps: e.reps, kg: e.kg, prog: !!e.prog };
        });
        return c;
      })
    };
    save(d);
    return d;
  }

  /* 当前用的计划是不是某个模板（名字 + 训练日数 + 动作序列全对上） */
  function isUsing(id) {
    var t = tpl(id);
    if (!t) return false;
    var d = load();
    if (d.days.length !== t.days.length) return false;
    for (var i = 0; i < t.days.length; i++) {
      var a = d.days[i].ex.map(function (e) { return e.id + ':' + e.sets; }).join(',');
      var b = t.days[i].ex.map(function (e) { return e.id + ':' + e.sets; }).join(',');
      if (a !== b) return false;
    }
    return true;
  }

  function load() {
    try {
      var raw = g.localStorage.getItem(KEY);
      if (!raw) return clone(draft());
      var d = JSON.parse(raw);
      if (!d || !d.days || !d.days.length) return clone(draft());
      return d;
    } catch (e) { return clone(draft()); }
  }

  function save(d) {
    try { g.localStorage.setItem(KEY, JSON.stringify(d)); } catch (e) {}
  }

  function clear() {
    try { g.localStorage.removeItem(KEY); } catch (e) {}
  }

  function ex(id) {
    for (var i = 0; i < LIB.length; i++) if (LIB[i].id === id) return LIB[i];
    return { id: id, nm: id, mg: '其他', eq: '', kcal: 5, main: false, tip: '' };
  }

  /* 一个训练日的预计时长：组数 × (40 秒 + 90 秒休息) + 每个动作 60 秒准备 */
  function minutes(day) {
    var s = 0;
    day.ex.forEach(function (e) { s += e.sets * 130 + 60; });
    return Math.max(1, Math.round(s / 60));
  }

  /* 一个训练日的热量：按动作每分钟消耗 × 组数折算时长 */
  function kcal(day) {
    var k = 0;
    day.ex.forEach(function (e) {
      var m = (e.sets * 130 + 60) / 60;
      k += m * ex(e.id).kcal * 0.55;
    });
    return Math.round(k);
  }

  function totalSets(day) {
    var s = 0;
    day.ex.forEach(function (e) { s += e.sets; });
    return s;
  }

  var WD = ['周一', '周二', '周三', '周四', '周五', '周六', '周日'];

  function restDays(d) {
    var used = {};
    d.days.forEach(function (x) { if (x.wd != null) used[x.wd] = 1; });
    var out = [];
    for (var i = 0; i < 7; i++) if (!used[i]) out.push(i);
    return out;
  }

  /* 休息日连成段：周一 · 周四 · 周日 */
  function restText(d) {
    var r = restDays(d);
    if (!r.length) return '没有休息日';
    if (r.length === 7) return '整周都没排训练';
    return r.map(function (i) { return WD[i]; }).join(' · ');
  }

  function uid() { return 'd' + Math.random().toString(36).slice(2, 8); }

  g.PLAN = {
    LIB: LIB, MLIST: MLIST, WD: WD, KEY: KEY, TPL: TPL,
    draft: draft, clone: clone, load: load, save: save, clear: clear,
    tpl: tpl, apply: apply, isUsing: isUsing,
    ex: ex, minutes: minutes, kcal: kcal, totalSets: totalSets,
    restDays: restDays, restText: restText, uid: uid
  };

  /* 轻提示 */
  g.toast = function (msg) {
    var el = document.getElementById('edToast');
    if (!el) {
      el = document.createElement('div');
      el.id = 'edToast';
      el.className = 'ed-toast';
      el.setAttribute('role', 'status');
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.setAttribute('data-show', 'true');
    clearTimeout(g.__tt);
    g.__tt = setTimeout(function () { el.setAttribute('data-show', 'false'); }, 1800);
  };
})(window);

/* 食练 · 数据层
 *
 * 页面只跟这一层打交道，不直接碰 localStorage。
 *   食物库 FOOD   —— 每 100g 的热量与大三宏
 *   饮食记录 meals —— { 'YYYY-MM-DD': [ {id, grp, time, items[], note, photo} ] }
 *   体重记录 weights —— [ {d, kg} ]
 *   目标     goal  —— { kcal, p, c, f, weight, weekly, start }
 *
 * 所有写入都走 localStorage（store.js 已经把它镜像到文件），
 * 页面脚本在 type="text/sl-deferred" 里执行，保证读到的是文件水合后的数据。
 */
(function (g) {
  'use strict';

  /* ================= 食物库 ================= */
  /* kcal / p / c / f 都是「每 100g」 */
  var RAW = [
    /* id, 名称, 分类, kcal, 蛋白, 碳水, 脂肪, 常用份量(g) */
    ['rice',      '米饭',         '主食', 116,  2.6, 25.9, 0.3, 200],
    ['brown-rice','糙米饭',       '主食', 112,  2.6, 24.0, 0.9, 200],
    ['oat',       '燕麦（干）',   '主食', 377, 15.0, 66.0, 7.0,  40],
    ['bread-ww',  '全麦面包',     '主食', 246,  9.0, 45.0, 3.3,  60],
    ['bread',     '白面包',       '主食', 265,  8.0, 49.0, 3.2,  60],
    ['pasta',     '意面（熟）',   '主食', 131,  5.0, 25.0, 1.1, 200],
    ['sweet-pot', '红薯',         '主食',  86,  1.6, 20.0, 0.1, 200],
    ['potato',    '土豆',         '主食',  77,  2.0, 17.0, 0.1, 200],
    ['corn',      '玉米',         '主食', 112,  4.0, 22.0, 1.2, 150],
    ['mantou',    '馒头',         '主食', 223,  7.0, 47.0, 1.1, 100],
    ['congee',    '白粥',         '主食',  46,  1.1,  9.9, 0.2, 300],
    ['soba',      '荞麦面（熟）', '主食',  99,  5.0, 20.0, 0.5, 200],

    ['chicken',   '鸡胸肉',       '蛋白质', 165, 31.0,  0.0, 3.6, 150],
    ['chicken-leg','鸡腿肉',      '蛋白质', 181, 24.0,  0.0, 9.0, 120],
    ['egg',       '鸡蛋',         '蛋白质', 143, 13.0,  1.1, 9.5,  55],
    ['egg-white', '蛋白',         '蛋白质',  52, 11.0,  0.7, 0.2,  35],
    ['beef',      '牛肉（瘦）',   '蛋白质', 143, 26.0,  0.0, 4.0, 120],
    ['pork-loin', '猪里脊',       '蛋白质', 143, 21.0,  0.0, 6.0, 120],
    ['salmon',    '三文鱼',       '蛋白质', 208, 20.0,  0.0,13.0, 120],
    ['basa',      '巴沙鱼',       '蛋白质',  90, 18.0,  0.0, 1.6, 150],
    ['shrimp',    '虾',           '蛋白质',  99, 24.0,  0.2, 0.3, 100],
    ['tuna',      '金枪鱼罐头',   '蛋白质', 116, 26.0,  0.0, 1.0, 100],
    ['tofu',      '豆腐',         '蛋白质',  76,  8.0,  1.9, 4.8, 150],
    ['tofu-dry',  '豆干',         '蛋白质', 140, 16.0,  4.0, 8.0, 100],
    ['whey',      '乳清蛋白粉',   '蛋白质', 400, 80.0,  8.0, 5.0,  30],
    ['milk',      '牛奶',         '蛋白质',  54,  3.0,  5.0, 3.2, 250],
    ['soymilk',   '无糖豆浆',     '蛋白质',  31,  3.0,  1.2, 1.6, 250],
    ['yogurt',    '无糖酸奶',     '蛋白质',  59,  3.5,  4.7, 3.3, 150],
    ['cheese',    '奶酪',         '蛋白质', 350, 25.0,  1.3,27.0,  20],

    ['broccoli',  '西兰花',       '蔬菜',   34,  2.8,  7.0, 0.4, 150],
    ['lettuce',   '生菜',         '蔬菜',   15,  1.4,  2.9, 0.2, 100],
    ['spinach',   '菠菜',         '蔬菜',   23,  2.9,  3.6, 0.4, 150],
    ['tomato',    '番茄',         '蔬菜',   18,  0.9,  3.9, 0.2, 150],
    ['cucumber',  '黄瓜',         '蔬菜',   15,  0.7,  3.6, 0.1, 150],
    ['carrot',    '胡萝卜',       '蔬菜',   41,  0.9,  9.6, 0.2, 100],
    ['asparagus', '芦笋',         '蔬菜',   20,  2.2,  3.9, 0.1, 100],
    ['mushroom',  '蘑菇',         '蔬菜',   22,  3.1,  3.3, 0.3, 100],
    ['pepper',    '青椒',         '蔬菜',   20,  0.9,  4.6, 0.2, 100],
    ['cabbage',   '白菜',         '蔬菜',   13,  1.5,  2.2, 0.2, 200],

    ['apple',     '苹果',         '水果',   52,  0.3, 14.0, 0.2, 180],
    ['banana',    '香蕉',         '水果',   89,  1.1, 23.0, 0.3, 120],
    ['blueberry', '蓝莓',         '水果',   57,  0.7, 14.0, 0.3, 100],
    ['orange',    '橙子',         '水果',   47,  0.9, 12.0, 0.1, 180],
    ['watermelon','西瓜',         '水果',   30,  0.6,  8.0, 0.2, 250],
    ['strawberry','草莓',         '水果',   32,  0.7,  7.7, 0.3, 150],
    ['avocado',   '牛油果',       '水果',  160,  2.0,  8.5,15.0, 100],

    ['nuts',      '混合坚果',     '零食',  607, 20.0, 21.0,54.0,  25],
    ['peanut',    '花生',         '零食',  567, 26.0, 16.0,49.0,  30],
    ['chips',     '薯片',         '零食',  536,  7.0, 53.0,34.0,  50],
    ['chocolate', '黑巧克力',     '零食',  546,  5.0, 61.0,31.0,  20],
    ['cola',      '可乐',         '零食',   42,  0.0, 10.6, 0.0, 330],
    ['bar',       '蛋白棒',       '零食',  350, 30.0, 30.0,10.0,  60],
    ['dressing',  '沙拉酱',       '零食',  680,  1.0,  3.0,75.0,  15],

    ['tomato-egg','番茄炒蛋',     '菜品',  130,  7.0,  5.0, 9.0, 200],
    ['pepper-pork','青椒肉丝',    '菜品',  150, 12.0,  6.0, 9.0, 180],
    ['braised-pork','红烧肉',     '菜品',  470, 10.0,  5.0,45.0, 120],
    ['boiled-fish','水煮鱼',      '菜品',  130, 12.0,  2.0, 8.0, 250],
    ['mapo-tofu', '麻婆豆腐',     '菜品',  150,  9.0,  6.0,11.0, 200],
    ['kungpao',   '宫保鸡丁',     '菜品',  200, 14.0, 10.0,12.0, 180],
    ['lamian',    '兰州拉面',     '菜品',  130,  5.0, 20.0, 3.0, 400],
    ['bigmac',    '汉堡（牛肉）', '菜品',  257, 13.0, 20.0,15.0, 200],
    ['noodle-oil','沙县拌面',     '菜品',  200,  6.0, 30.0, 7.0, 250]
  ];

  var FOOD = RAW.map(function (r) {
    return { id: r[0], nm: r[1], cat: r[2], kcal: r[3], p: r[4], c: r[5], f: r[6], g: r[7] };
  });

  /* 扩展食物库：food-extra.js 先加载，window.SL_FOOD_EXTRA 是紧凑数组
   * [foodCode, 名称, 分类, kcal, 蛋白, 碳水, 脂肪, 常用份量g, 拼音全拼, 拼音首字母, 别名] */
  var EXTRA_FOOD = (g.SL_FOOD_EXTRA || []).map(function (r) {
    return { id: 'cn-' + r[0], nm: r[1], cat: r[2], kcal: r[3], p: r[4], c: r[5], f: r[6], g: r[7],
      py: r[8] || '', pyi: r[9] || '', alias: r[10] || '' };
  });
  if (EXTRA_FOOD.length) FOOD = FOOD.concat(EXTRA_FOOD);

  /* 中餐菜品库：food-dish.js 先加载，window.SL_FOOD_DISH（列同 EXTRA_FOOD，id 已是 cdXXXX） */
  var DISH_FOOD = (g.SL_FOOD_DISH || []).map(function (r) {
    return { id: r[0], nm: r[1], cat: r[2], kcal: r[3], p: r[4], c: r[5], f: r[6], g: r[7],
      py: r[8] || '', pyi: r[9] || '', alias: r[10] || '' };
  });
  if (DISH_FOOD.length) FOOD = FOOD.concat(DISH_FOOD);

  /* 内置 62 条没有拼音字段 → food-extra.js 额外带一张名称→[全拼,首字母] 表 */
  var FOOD_PY = g.SL_FOOD_PY || {};
  FOOD.forEach(function (f) {
    if (!f.py && FOOD_PY[f.nm]) { f.py = FOOD_PY[f.nm][0] || ''; f.pyi = FOOD_PY[f.nm][1] || ''; }
  });

  var CATS = ['常吃', '主食', '蛋白质', '蔬菜', '水果', '菜品', '零食', '饮品', '调味品'];
  var GRPS = [
    { id: 'breakfast', nm: '早餐' },
    { id: 'lunch',     nm: '午餐' },
    { id: 'snack',     nm: '加餐' },
    { id: 'dinner',    nm: '晚餐' }
  ];

  var K_MEAL = 'sl.meal.v1';
  var K_WT   = 'sl.weight.v1';
  var K_GOAL = 'sl.goal.v1';
  var K_SEED = 'sl.seed.v1';
  var K_PROF = 'sl.profile.v1';   /* 首启引导填的档案，start 是「第 N 天」的锚点 */
  var K_REMOTE_FOOD = 'sl.food.remote.v1';
  var K_CUSTOM_FOOD = 'sl.food.custom.v1';   /* 用户自己录的食物 */

  /* ================= 小工具 ================= */
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function clone(o) { return JSON.parse(JSON.stringify(o)); }
  function r0(n) { return Math.round(n || 0); }
  function r1(n) { return Math.round((n || 0) * 10) / 10; }

  function dateKey(d) {
    d = d || new Date();
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  }
  function today() { return dateKey(new Date()); }
  function parseKey(k) {
    var a = String(k).split('-');
    return new Date(Number(a[0]), Number(a[1]) - 1, Number(a[2]));
  }
  function addDays(k, n) {
    var d = parseKey(k);
    d.setDate(d.getDate() + n);
    return dateKey(d);
  }
  function nowHM() {
    var d = new Date();
    return pad(d.getHours()) + ':' + pad(d.getMinutes());
  }
  /* 按当前钟点猜是哪一餐 */
  function guessGrp() {
    var h = new Date().getHours();
    if (h < 10) return 'breakfast';
    if (h < 15) return 'lunch';
    if (h < 17) return 'snack';
    return 'dinner';
  }
  function grpName(id) {
    for (var i = 0; i < GRPS.length; i++) if (GRPS[i].id === id) return GRPS[i].nm;
    return '加餐';
  }
  function uid() {
    return 'm' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
  }

  /* ================= 目标 ================= */
  var GOAL_DEF = {
    kcal: 1800, p: 120, c: 180, f: 55,
    weight: 72, weekly: 0.5, start: 79.0,
    act: 1,                                    /* 活动水平档位 0–3 */
    body: { sex: 'm', age: 20, h: 175 }        /* 算 BMR 用，界面上不暴露 */
  };

  /* 只保留数值字段；body 是对象，单独处理 */
  var GOAL_OBJ = { body: true };

  function goal() {
    var s = {};
    for (var k in GOAL_DEF) {
      s[k] = GOAL_OBJ[k] ? clone(GOAL_DEF[k]) : GOAL_DEF[k];
    }
    try {
      var raw = JSON.parse(localStorage.getItem(K_GOAL) || 'null');
      if (raw) {
        for (var f in s) {
          if (raw[f] == null) continue;
          if (GOAL_OBJ[f]) {
            if (typeof raw[f] === 'object') for (var j in s[f]) if (raw[f][j] != null) s[f][j] = raw[f][j];
          } else if (!isNaN(Number(raw[f]))) {
            s[f] = Number(raw[f]);
          }
        }
      }
    } catch (e) {}
    return s;
  }

  function setGoal(patch) {
    var s = goal();
    for (var k in patch) {
      if (patch[k] == null) continue;
      if (GOAL_OBJ[k]) {
        if (typeof patch[k] === 'object') {
          s[k] = s[k] || {};
          for (var j in patch[k]) if (patch[k][j] != null) s[k][j] = patch[k][j];
        }
      } else if (!isNaN(Number(patch[k]))) {
        s[k] = Number(patch[k]);
      }
    }
    try { localStorage.setItem(K_GOAL, JSON.stringify(s)); } catch (e) {}
    return s;
  }

  /* ================= 档案（首启引导填的） =================
   * start 存「第一次打开 App 那天」的日期键，是「减脂第 N 天」的唯一锚点。
   * 老实现拿最早一条体重记录当起点，被 seed() 塞的假体重带到 57 天，已废弃。 */
  var PROF_DEF = {
    name: '',                 /* 留空就显示「我」 */
    sex: 'm', age: 20, h: 175,
    kg0: 0, target: 0, weekly: 0.5, act: 1,
    tpl: 'ppl3',
    start: '',                /* yyyy-mm-dd，首启当天 */
    done: 0                   /* 引导是否走完 */
  };

  function profile() {
    var s = clone(PROF_DEF);
    try {
      var raw = JSON.parse(localStorage.getItem(K_PROF) || 'null');
      if (raw && typeof raw === 'object') {
        for (var k in s) if (raw[k] != null && raw[k] !== '') s[k] = raw[k];
        if (raw.done != null) s.done = Number(raw.done) ? 1 : 0;
      }
    } catch (e) {}
    return s;
  }

  function setProfile(patch) {
    var s = profile();
    for (var k in patch) {
      if (patch[k] == null) continue;
      if (k === 'done') { s.done = patch.done ? 1 : 0; continue; }
      s[k] = patch[k];
    }
    try { localStorage.setItem(K_PROF, JSON.stringify(s)); } catch (e) {}
    return s;
  }

  /* 引导是否已完成。没有档案 = 没走过，需要进 onboarding.html */
  function needOnboard() {
    return !profile().done;
  }

  /* 减脂第几天：从 start 算到今天，含首日 = 1。start 缺失返回 1。
   * 用日期键直接相减，避开时区与夏令时；跨月跨年都对。 */
  function dayIndex() {
    var p = profile();
    var s = p.start || '';
    if (!s) {
      /* 老版本升级上来的：没档案就用最早一条体重，再没有就今天 */
      var w = weights();
      s = w.length ? w[0].d : today();
      setProfile({ start: s });
    }
    var a = parseKey(s), b = parseKey(today());
    if (isNaN(a) || isNaN(b)) return 1;
    return Math.max(1, Math.round((b - a) / 86400000) + 1);
  }

  /* 训练第几周：同样从 start 推，第 1 周 = 前 7 天 */
  function weekIndex() {
    return Math.max(1, Math.floor((dayIndex() - 1) / 7) + 1);
  }

  /* ================= 饮食记录 ================= */
  function allMeals() {
    try {
      var o = JSON.parse(localStorage.getItem(K_MEAL) || '{}');
      return o && typeof o === 'object' ? o : {};
    } catch (e) { return {}; }
  }
  function saveMeals(o) {
    try { localStorage.setItem(K_MEAL, JSON.stringify(o)); } catch (e) {}
  }

  function meals(k) {
    k = k || today();
    var list = allMeals()[k] || [];
    return list.slice().sort(function (a, b) {
      return String(a.time).localeCompare(String(b.time));
    });
  }

  /* 一条记录 = 一组食物条目；item: {fid, nm, g, kcal, p, c, f} */
  function mkItem(food, grams) {
    var g0 = Number(grams) || food.g || 100;
    var r = g0 / 100;
    return {
      fid: food.id, nm: food.nm, g: r0(g0),
      kcal: r0(food.kcal * r), p: r1(food.p * r), c: r1(food.c * r), f: r1(food.f * r)
    };
  }

  function itemSum(items) {
    var s = { kcal: 0, p: 0, c: 0, f: 0, g: 0 };
    (items || []).forEach(function (i) {
      s.kcal += Number(i.kcal) || 0;
      s.p += Number(i.p) || 0;
      s.c += Number(i.c) || 0;
      s.f += Number(i.f) || 0;
      s.g += Number(i.g) || 0;
    });
    s.kcal = r0(s.kcal); s.p = r1(s.p); s.c = r1(s.c); s.f = r1(s.f); s.g = r0(s.g);
    return s;
  }

  function addMeal(entry, k) {
    k = k || entry.date || today();
    var o = allMeals();
    if (!o[k]) o[k] = [];
    var items = entry.items || [];
    var s = itemSum(items);
    var rec = {
      id: entry.id || uid(),
      grp: entry.grp || guessGrp(),
      time: entry.time || nowHM(),
      nm: entry.nm || (items.length === 1 ? items[0].nm : items.map(function (i) { return i.nm; }).join(' + ')),
      items: items,
      kcal: s.kcal, p: s.p, c: s.c, f: s.f, g: s.g,
      note: entry.note || '',
      photo: entry.photo || ''
    };
    /* 同 id 视为编辑 */
    var at = -1;
    for (var i = 0; i < o[k].length; i++) if (o[k][i].id === rec.id) { at = i; break; }
    if (at >= 0) o[k][at] = rec; else o[k].push(rec);
    saveMeals(o);
    return rec;
  }

  function removeMeal(id, k) {
    k = k || today();
    var o = allMeals();
    if (!o[k]) return false;
    var n = o[k].length;
    o[k] = o[k].filter(function (m) { return m.id !== id; });
    if (!o[k].length) delete o[k];
    saveMeals(o);
    return o[k] ? true : n !== (o[k] ? o[k].length : 0);
  }

  function mealById(id, k) {
    var list = meals(k);
    for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i];
    return null;
  }

  /* 当日汇总：总量 + 按餐分组 */
  function daySum(k) {
    k = k || today();
    var list = meals(k);
    var s = { kcal: 0, p: 0, c: 0, f: 0 };
    var byGrp = {};
    GRPS.forEach(function (g0) { byGrp[g0.id] = { kcal: 0, p: 0, c: 0, f: 0, n: 0 }; });
    list.forEach(function (m) {
      s.kcal += m.kcal; s.p += m.p; s.c += m.c; s.f += m.f;
      var b = byGrp[m.grp] || byGrp.snack;
      b.kcal += m.kcal; b.p += m.p; b.c += m.c; b.f += m.f; b.n++;
    });
    s.kcal = r0(s.kcal); s.p = r1(s.p); s.c = r1(s.c); s.f = r1(s.f);
    return { total: s, byGrp: byGrp, list: list };
  }

  /* 最近吃过的食物（去重，最多 n 个） */
  function recent(n) {
    n = n || 6;
    var o = allMeals();
    var keys = Object.keys(o).sort().reverse();
    var seen = {}, out = [];
    for (var i = 0; i < keys.length && out.length < n; i++) {
      var rec = o[keys[i]];
      if (!Array.isArray(rec)) continue;           /* 脏数据防御：非数组直接跳过 */
      var day = rec.slice().sort(function (a, b) { return String(b.time).localeCompare(String(a.time)); });
      for (var j = 0; j < day.length; j++) {
        var it = day[j].items && day[j].items[0];
        var fid = it ? it.fid : null;
        if (!fid || seen[fid]) continue;
        /* 注意：这里不能用 var food 作局部变量 —— 会遮蔽下面的 function food(id)，
         * 导致 food(fid) 调用到 undefined，抛出 TypeError（0.5.21 之前的
         * 「只第一次能录入、之后再进搜索页就渲染不出来」就是它引起的）。 */
        var f0 = food(fid);
        if (!f0) continue;
        seen[fid] = 1;
        out.push({ food: f0, g: it.g, last: keys[i], time: day[j].time, nm: day[j].nm, kcal: day[j].kcal });
      }
    }
    return out;
  }

  /* ================= 自定义食物 =================
   * 结构与 FOOD 一致，id 用 'cf-' 前缀，存独立键，随 store 自动进备份。 */
  var CUSTOM_FOOD = [];
  function loadCustomFood() {
    try {
      var a = JSON.parse(localStorage.getItem(K_CUSTOM_FOOD) || '[]');
      if (Array.isArray(a)) CUSTOM_FOOD = a.filter(function (f) {
        return f && f.id && f.nm && isFinite(Number(f.kcal));
      });
    } catch (e) { CUSTOM_FOOD = []; }
  }
  function saveCustomFood() {
    try { localStorage.setItem(K_CUSTOM_FOOD, JSON.stringify(CUSTOM_FOOD)); } catch (e) {}
  }
  loadCustomFood();

  /* 新增或编辑：id 相同视为覆盖；不传 id 就新建一个 */
  function saveFood(o) {
    if (!o || !String(o.nm || '').trim()) throw new Error('食物名称不能为空');
    var f = {
      id: o.id || ('cf-' + Date.now().toString(36) + Math.random().toString(36).slice(2, 5)),
      nm: String(o.nm).trim(),
      cat: o.cat && CATS.indexOf(o.cat) >= 0 && o.cat !== '常吃' ? o.cat : '菜品',
      kcal: Math.max(0, Number(o.kcal) || 0),
      p: Math.max(0, Number(o.p) || 0),
      c: Math.max(0, Number(o.c) || 0),
      f: Math.max(0, Number(o.f) || 0),
      g: Math.max(1, Number(o.g) || 100),
      source: '自定义'
    };
    var at = -1;
    for (var i = 0; i < CUSTOM_FOOD.length; i++) if (CUSTOM_FOOD[i].id === f.id) { at = i; break; }
    if (at >= 0) CUSTOM_FOOD[at] = f; else CUSTOM_FOOD.push(f);
    saveCustomFood();
    return f;
  }
  function removeFood(id) {
    var n = CUSTOM_FOOD.length;
    CUSTOM_FOOD = CUSTOM_FOOD.filter(function (f) { return f.id !== id; });
    if (n !== CUSTOM_FOOD.length) saveCustomFood();
    return n !== CUSTOM_FOOD.length;
  }
  function customFoods() { return CUSTOM_FOOD.slice(); }
  function customFood(id) {
    for (var i = 0; i < CUSTOM_FOOD.length; i++) if (CUSTOM_FOOD[i].id === id) return CUSTOM_FOOD[i];
    return null;
  }

  /* ================= 食物查询 ================= */
  var REMOTE_FOOD = {};
  function loadRemoteFood() {
    try {
      var saved = JSON.parse(localStorage.getItem(K_REMOTE_FOOD) || '[]');
      if (Array.isArray(saved)) saved.forEach(function (f) {
        if (f && f.id && isFinite(Number(f.kcal))) REMOTE_FOOD[f.id] = f;
      });
    } catch (e) {}
  }
  function rememberFoods(items) {
    (items || []).forEach(function (f) {
      if (f && f.id && isFinite(Number(f.kcal))) REMOTE_FOOD[f.id] = f;
    });
    var keys = Object.keys(REMOTE_FOOD);
    if (keys.length > 100) keys.slice(0, keys.length - 100).forEach(function (id) { delete REMOTE_FOOD[id]; });
    try { localStorage.setItem(K_REMOTE_FOOD, JSON.stringify(Object.keys(REMOTE_FOOD).map(function (id) { return REMOTE_FOOD[id]; }))); } catch (e) {}
  }
  loadRemoteFood();

  /* ---------- 在线搜索的查询缓存 ----------
   * 同词 7 天内直接回显，不再打网络；只存「查询 → 结果数组」和总数。
   * REMOTE_FOOD 还是要塞一份：选完一条之后 food(id) 得能查到它。 */
  var K_SEARCH_CACHE = 'sl.food.searchcache.v1';
  var SEARCH_CACHE = {};
  var SEARCH_CACHE_MS = 7 * 24 * 3600 * 1000;

  function loadSearchCache() {
    try {
      var o = JSON.parse(localStorage.getItem(K_SEARCH_CACHE) || '{}');
      if (o && typeof o === 'object' && !Array.isArray(o)) SEARCH_CACHE = o;
    } catch (e) { SEARCH_CACHE = {}; }
    Object.keys(SEARCH_CACHE).forEach(function (q) {
      var e = SEARCH_CACHE[q];
      if (e && Array.isArray(e.foods)) e.foods.forEach(function (f) { if (f && f.id) REMOTE_FOOD[f.id] = f; });
    });
  }

  function searchCacheGet(q) {
    q = String(q || '').trim().toLowerCase();
    var e = SEARCH_CACHE[q];
    if (!e || !Array.isArray(e.foods)) return null;
    if (Date.now() - Number(e.at || 0) > SEARCH_CACHE_MS) { delete SEARCH_CACHE[q]; return null; }
    return { foods: e.foods, total: Number(e.total) || e.foods.length };
  }

  function searchCachePut(q, foods, total) {
    q = String(q || '').trim().toLowerCase();
    if (!q || !Array.isArray(foods) || !foods.length) return;
    SEARCH_CACHE[q] = { at: Date.now(), total: Number(total) || foods.length, foods: foods.slice(0, 200) };
    var keys = Object.keys(SEARCH_CACHE);
    if (keys.length > 30) {
      keys.sort(function (a, b) { return (SEARCH_CACHE[a].at || 0) - (SEARCH_CACHE[b].at || 0); });
      keys.slice(0, keys.length - 30).forEach(function (k) { delete SEARCH_CACHE[k]; });
    }
    try { localStorage.setItem(K_SEARCH_CACHE, JSON.stringify(SEARCH_CACHE)); } catch (e) {}
  }
  loadSearchCache();

  function food(id) {
    for (var i = 0; i < FOOD.length; i++) if (FOOD[i].id === id) return FOOD[i];
    var cf = customFood(id);
    if (cf) return cf;
    if (REMOTE_FOOD[id]) return REMOTE_FOOD[id];
    return { id: id, nm: id, cat: '菜品', kcal: 150, p: 8, c: 15, f: 6, g: 100 };
  }

  function search(q, cat) {
    q = (q || '').trim();
    /* 内置 + 自定义 + 扩展库 一起搜；分类筛对三者都生效 */
    var pool = FOOD.concat(CUSTOM_FOOD);
    if (cat && cat !== '常吃') pool = pool.filter(function (f) { return f.cat === cat; });
    if (!q) return pool.slice(0, 30);

    var ql = q.toLowerCase().replace(/\s+/g, '');
    var scored = [];
    pool.forEach(function (f) {
      var nm = String(f.nm || '').toLowerCase().replace(/\s+/g, '');
      var py = String(f.py || '').toLowerCase();
      var pyi = String(f.pyi || '').toLowerCase();
      var alias = String(f.alias || '').toLowerCase();
      var score = -1;
      if (nm === ql) score = 0;
      else if (nm.indexOf(ql) === 0) score = 1;
      else if (nm.indexOf(ql) >= 0) score = 2;
      else if (alias && alias.indexOf(ql) >= 0) score = 2;
      else if (py.indexOf(ql) === 0) score = 3;
      else if (py.indexOf(ql) >= 0) score = 4;
      else if (pyi.indexOf(ql) >= 0) score = 5;
      else if (String(f.id).toLowerCase().indexOf(ql) >= 0) score = 6;
      if (score >= 0) scored.push([score, f]);
    });
    scored.sort(function (a, b) {
      if (a[0] !== b[0]) return a[0] - b[0];
      var ar = /代表值/.test(a[1].nm) ? 0 : 1;
      var br = /代表值/.test(b[1].nm) ? 0 : 1;
      if (ar !== br) return ar - br;
      return String(a[1].nm).length - String(b[1].nm).length;
    });
    return scored.map(function (x) { return x[1]; });
  }

  /* Open Food Facts Search-a-licious 在线搜索。page 从 1 起，page_size 30；
   * 返回 { foods, total, page }（total 是接口的 count，用来判断还有没有下一页）。 */
  function searchFoodOnline(q, page, signal) {
    q = String(q || '').trim();
    page = Math.max(1, Number(page) || 1);
    if (q.length < 2) return Promise.resolve({ foods: [], total: 0, page: page });
    /* 只搜中国的商品：Search-a-licious 的 q 支持 Lucene 字段语法，countries 的标签写法是 en:china */
    var qq = q + ' countries:"en:china"';
    var params = new URLSearchParams({ q: qq, langs: 'zh,en', page: String(page), page_size: '30',
      fields: 'code,product_name,product_name_zh,product_name_en,brands,nutriments' });
    return fetch('https://search.openfoodfacts.org/search?' + params.toString(), {
      method: 'GET', headers: { 'Accept': 'application/json' }, signal: signal
    }).then(function (res) {
      if (!res.ok) { var err = new Error('Open Food Facts HTTP ' + res.status); err.status = res.status; throw err; }
      return res.json();
    }).then(function (data) {
      var hits = data && Array.isArray(data.hits) ? data.hits : [];
      var foods = hits.map(function (hit) {
        var n = hit.nutriments || {};
        var kcal = Number(n['energy-kcal_100g']);
        if (!isFinite(kcal)) {
          var kj = Number(n['energy-kj_100g'] || n['energy_100g']);
          kcal = isFinite(kj) ? kj / 4.184 : NaN;
        }
        var p = Number(n['proteins_100g']), c = Number(n['carbohydrates_100g']), f = Number(n['fat_100g']);
        var name = hit.product_name_zh || hit.product_name || hit.product_name_en || '';
        if (!hit.code || !name || !isFinite(kcal) || !isFinite(p) || !isFinite(c) || !isFinite(f)) return null;
        var brands = (Array.isArray(hit.brands) ? hit.brands : String(hit.brands || '').split(','))
          .map(function (b) { return String(b || '').replace(/^\s*xx\s*:\s*/i, '').trim(); })
          .filter(Boolean).join(', ');
        return { id: 'off-' + hit.code, nm: name + (brands ? ' · ' + brands : ''), cat: '菜品', kcal: kcal, p: p, c: c, f: f, g: 100, source: 'Open Food Facts', code: String(hit.code) };
      }).filter(Boolean);
      rememberFoods(foods);
      return { foods: foods, total: Number(data && data.count) || foods.length, page: page };
    });
  }

  /* ================= 体重 ================= */
  function weights() {
    try {
      var a = JSON.parse(localStorage.getItem(K_WT) || '[]');
      if (!Array.isArray(a)) return [];
      return a.filter(function (x) { return x && x.d && !isNaN(Number(x.kg)); })
        .map(function (x) { return { d: x.d, kg: Number(x.kg) }; })
        .sort(function (a2, b) { return a2.d.localeCompare(b.d); });
    } catch (e) { return []; }
  }

  function addWeight(kg, d) {
    kg = Number(kg);
    if (!kg || kg < 20 || kg > 300) return null;
    d = d || today();
    var a = weights().filter(function (x) { return x.d !== d; });
    a.push({ d: d, kg: r1(kg) });
    a.sort(function (x, y) { return x.d.localeCompare(y.d); });
    try { localStorage.setItem(K_WT, JSON.stringify(a)); } catch (e) {}
    return { d: d, kg: r1(kg) };
  }

  function lastWeight() {
    var a = weights();
    return a.length ? a[a.length - 1] : null;
  }

  /* 近 n 天体重，用于画折线 */
  function weightSeries(n) {
    n = n || 30;
    var a = weights();
    if (!a.length) return [];
    var from = addDays(today(), -n);
    var s = a.filter(function (x) { return x.d >= from; });
    return s.length >= 2 ? s : a.slice(-Math.max(2, Math.min(a.length, 8)));
  }

  /* ================= 围度 =================
   * 存储结构：{ waist:[{d,cm}], chest:[...], hip:[...], arm:[...] }
   * 按部位分开存，每个部位一条时间序列 —— 四个部位不是每次都量，
   * 混在一个数组里画不出各自的趋势。单位固定 cm。 */
  var K_GIRTH = 'sl.girth.v1';

  var GIRTH_PARTS = [
    { id: 'waist', nm: '腰围', hint: '肚脐水平一圈' },
    { id: 'chest', nm: '胸围', hint: '乳头水平一圈' },
    { id: 'hip',   nm: '臀围', hint: '臀部最粗处' },
    { id: 'arm',   nm: '臂围', hint: '上臂放松最粗处' }
  ];

  function girthPart(id) {
    for (var i = 0; i < GIRTH_PARTS.length; i++) if (GIRTH_PARTS[i].id === id) return GIRTH_PARTS[i];
    return null;
  }

  function girthAll() {
    var out = {};
    GIRTH_PARTS.forEach(function (p) { out[p.id] = []; });
    try {
      var o = JSON.parse(localStorage.getItem(K_GIRTH) || '{}');
      if (o && typeof o === 'object') {
        GIRTH_PARTS.forEach(function (p) {
          if (Array.isArray(o[p.id])) out[p.id] = o[p.id];
        });
      }
    } catch (e) {}
    return out;
  }

  /* 某部位的时间序列，按日期升序 */
  function girths(part) {
    var a = girthAll()[part];
    if (!Array.isArray(a)) return [];
    return a.filter(function (x) { return x && x.d && !isNaN(Number(x.cm)); })
      .map(function (x) { return { d: x.d, cm: r1(x.cm) }; })
      .sort(function (x, y) { return x.d.localeCompare(y.d); });
  }

  /* 同一天同一部位再记会覆盖 */
  function addGirth(part, cm, d) {
    if (!girthPart(part)) return null;
    cm = Number(cm);
    if (!cm || cm < 10 || cm > 250) return null;
    d = d || today();
    var all = girthAll();
    var a = (Array.isArray(all[part]) ? all[part] : [])
      .filter(function (x) { return x && x.d !== d; });
    a.push({ d: d, cm: r1(cm) });
    a.sort(function (x, y) { return String(x.d).localeCompare(String(y.d)); });
    all[part] = a;
    try { localStorage.setItem(K_GIRTH, JSON.stringify(all)); } catch (e) {}
    return { d: d, cm: r1(cm) };
  }

  function lastGirth(part) {
    var a = girths(part);
    return a.length ? a[a.length - 1] : null;
  }

  /* 全部部位里最新一次量的日期，没有就 null */
  function lastGirthDay() {
    var best = null;
    GIRTH_PARTS.forEach(function (p) {
      var l = lastGirth(p.id);
      if (l && (!best || l.d > best)) best = l.d;
    });
    return best;
  }

  function hasGirth() {
    return !!lastGirthDay();
  }

  /* 所有部位的最新值，用于「围度」列表一次画完 */
  function girthLatest() {
    return GIRTH_PARTS.map(function (p) {
      var a = girths(p.id);
      var last = a.length ? a[a.length - 1] : null;
      var first = a.length ? a[0] : null;
      return {
        id: p.id, nm: p.nm, hint: p.hint,
        n: a.length,
        last: last,
        first: first,
        /* 与第一次量的差值；只量过一次时为 0 且 n < 2 交给界面判断 */
        diff: last && first && a.length > 1 ? r1(last.cm - first.cm) : 0
      };
    });
  }

  /* ================= 导出 ================= */
  function csvCell(v) {
    var s = String(v == null ? '' : v);
    return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
  }

  /* range: 30 | 90 | 'all' */
  function exportCSV(range) {
    var from = range === 'all' ? '0000-00-00' : addDays(today(), -(Number(range) || 90) + 1);
    var o = allMeals();
    var lines = [];
    lines.push(['日期', '时间', '餐次', '记录', '食物', '份量g', '热量kcal', '蛋白g', '碳水g', '脂肪g'].join(','));

    Object.keys(o).sort().forEach(function (k) {
      if (k < from) return;
      o[k].slice().sort(function (a, b) { return String(a.time).localeCompare(String(b.time)); })
        .forEach(function (m) {
          var its = m.items && m.items.length ? m.items : [null];
          its.forEach(function (it) {
            lines.push([
              k, m.time, grpName(m.grp), m.nm,
              it ? it.nm : '', it ? it.g : '',
              it ? it.kcal : m.kcal, it ? it.p : m.p, it ? it.c : m.c, it ? it.f : m.f
            ].map(csvCell).join(','));
          });
        });
    });

    /* 体重另起一段 */
    lines.push('');
    lines.push(['日期', '体重kg'].join(','));
    var fromW = range === 'all' ? '0000-00-00' : from;
    weights().forEach(function (w) { if (w.d >= fromW) lines.push([w.d, w.kg].join(',')); });

    /* 围度再起一段：每个部位一行一条，长表好筛选 */
    var girthRows = [];
    GIRTH_PARTS.forEach(function (p) {
      girths(p.id).forEach(function (x) {
        if (x.d >= fromW) girthRows.push([x.d, p.nm, x.cm].join(','));
      });
    });
    if (girthRows.length) {
      lines.push('');
      lines.push(['日期', '部位', '围度cm'].join(','));
      lines = lines.concat(girthRows);
    }

    return '\ufeff' + lines.join('\r\n');
  }

  function exportJSON() {
    return JSON.stringify({
      app: '食练', ver: 3, at: new Date().toISOString(),
      profile: profile(), goal: goal(), meals: allMeals(), weights: weights(),
      girth: girthAll(), customFoods: CUSTOM_FOOD
    }, null, 2);
  }

  function restoreJSON(text) {
    var o = JSON.parse(text);
    if (!o || typeof o !== 'object') throw new Error('备份内容为空');
    if (o.meals) localStorage.setItem(K_MEAL, JSON.stringify(o.meals));
    if (o.weights) localStorage.setItem(K_WT, JSON.stringify(o.weights));
    if (o.goal) localStorage.setItem(K_GOAL, JSON.stringify(o.goal));
    if (o.girth) localStorage.setItem(K_GIRTH, JSON.stringify(o.girth));
    if (o.customFoods) localStorage.setItem(K_CUSTOM_FOOD, JSON.stringify(o.customFoods));
    /* ver 1 的老备份没有 profile：补一个，start 用最早体重或今天，
       不然恢复完会被当成没走过引导、又被踢去 onboarding。 */
    if (o.profile) {
      localStorage.setItem(K_PROF, JSON.stringify(o.profile));
    } else {
      var ws = o.weights || [];
      var st = ws.length ? (ws.slice().sort(function (a, b) { return a.d < b.d ? -1 : 1; })[0].d) : today();
      setProfile({ start: st, done: 1 });
    }
    return {
      meals: o.meals ? Object.keys(o.meals).length : 0,
      weights: o.weights ? o.weights.length : 0
    };
  }

  function clearAll() {
    [K_MEAL, K_WT, K_GOAL, K_SEED, K_PROF, K_GIRTH, K_CUSTOM_FOOD, K_SEARCH_CACHE, 'sl.remind.v1', 'sl.basket.v1'].forEach(function (k) {
      try { localStorage.removeItem(k); } catch (e) {}
    });
    CUSTOM_FOOD = [];
    SEARCH_CACHE = {};
  }

  /* ================= 首次运行 / 旧数据清理 =================
   * 0.3.x 的 seed() 会往 sl.weight.v1 塞 9 条假体重
   * （56/49/42/35/28/21/14/7/1 天前，77.6 → 76.4），让设计稿的曲线有东西画。
   * 那批数据一旦落盘就一直在 store.json 里，新版 seed() 不再写也清不掉它 ——
   * 这就是「最近记录里还有假数据」的来源。
   *
   * 这里按指纹认一次：正好 9 条、kg 值集合完全等于那 9 个数、日期间隔依次为 7/7/7/7/7/7/7/6 天。
   * 三个条件同时成立才删，真人记的不可能长这样。删完打标记，只跑一次。 */
  var K_MIG = 'sl.migr.v1';
  var LEGACY_SEED_KG = [77.6, 77.2, 77.5, 77.0, 76.8, 76.9, 76.7, 76.6, 76.4];

  function looksLikeLegacySeed(a) {
    if (!Array.isArray(a) || a.length !== LEGACY_SEED_KG.length) return false;
    var kgs = a.map(function (x) { return r1(x.kg); }).sort(function (x, y) { return x - y; });
    var want = LEGACY_SEED_KG.slice().sort(function (x, y) { return x - y; });
    for (var i = 0; i < want.length; i++) if (kgs[i] !== want[i]) return false;
    /* 按旧 seed 的日期指纹校验：升序后间隔为七个 7 天、最后 6 天 */
    var ds = a.map(function (x) { return x.d; }).sort();
    for (var j = 1; j < ds.length; j++) {
      var gap = Math.round((parseKey(ds[j]) - parseKey(ds[j - 1])) / 86400000);
      if (gap !== (j === ds.length - 1 ? 6 : 7)) return false;
    }
    return true;
  }

  function migrate() {
    try { if (localStorage.getItem(K_MIG)) return false; } catch (e) { return false; }

    var wiped = 0;
    try {
      var raw = JSON.parse(localStorage.getItem(K_WT) || '[]');
      if (looksLikeLegacySeed(raw)) {
        localStorage.removeItem(K_WT);
        wiped = raw.length;
      }
    } catch (e) {}

    try { localStorage.setItem(K_MIG, JSON.stringify({ at: Date.now(), wiped: wiped })); } catch (e) {}
    return wiped > 0;
  }

  /* 上一版（0.3.x）写进来的假体重清掉了几条，给「我的」页提示用 */
  function legacyWiped() {
    try {
      var o = JSON.parse(localStorage.getItem(K_MIG) || 'null');
      return o && o.wiped ? Number(o.wiped) : 0;
    } catch (e) { return 0; }
  }

  function seed() {
    try { if (localStorage.getItem(K_SEED)) return false; } catch (e) { return false; }
    try { localStorage.setItem(K_SEED, '1'); } catch (e) {}
    return true;
  }

  /* ================= 对外 ================= */
  g.SLD = {
    FOOD: FOOD, CATS: CATS, GRPS: GRPS,
    food: food, search: search, searchFoodOnline: searchFoodOnline, recent: recent,
    searchCacheGet: searchCacheGet, searchCachePut: searchCachePut,
    saveFood: saveFood, removeFood: removeFood, customFoods: customFoods, customFood: customFood,

    today: today, dateKey: dateKey, parseKey: parseKey, addDays: addDays,
    nowHM: nowHM, guessGrp: guessGrp, grpName: grpName, uid: uid,

    goal: goal, setGoal: setGoal,

    meals: meals, addMeal: addMeal, removeMeal: removeMeal, mealById: mealById,
    daySum: daySum, mkItem: mkItem, itemSum: itemSum, allMeals: allMeals,

    weights: weights, addWeight: addWeight, lastWeight: lastWeight, weightSeries: weightSeries,

    GIRTH_PARTS: GIRTH_PARTS, girthPart: girthPart, girths: girths, addGirth: addGirth,
    girthAll: girthAll, lastGirth: lastGirth, lastGirthDay: lastGirthDay,
    hasGirth: hasGirth, girthLatest: girthLatest,

    exportCSV: exportCSV, exportJSON: exportJSON, restoreJSON: restoreJSON, clearAll: clearAll,
    seed: seed, migrate: migrate, legacyWiped: legacyWiped,

    profile: profile, setProfile: setProfile, needOnboard: needOnboard,
    dayIndex: dayIndex, weekIndex: weekIndex,

    r0: r0, r1: r1, pad: pad, clone: clone
  };

  migrate();
  seed();
})(window);

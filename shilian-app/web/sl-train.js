/* 食练 · 训练记录层
 *
 * 计划（plan-data.js 的 PLAN）只描述「该练什么」；
 * 这里存「实际练了什么」——按天一条，逐组记录，练完把消耗写进 sl.burn.<日期>，
 * 首页的热量抵扣直接读它。
 *
 * 存储键：sl.sess.v1 = { "2026-12-12": 会话 }
 *   会话 = { d, nm, start, end, ex:[ { id, target:{sets,reps,kg}, log:[{kg,reps,at}] } ] }
 */
(function (g) {
  'use strict';

  var D = g.SLD;
  var K = 'sl.sess.v1';

  function all() {
    try {
      var o = JSON.parse(localStorage.getItem(K) || '{}');
      return o && typeof o === 'object' ? o : {};
    } catch (e) { return {}; }
  }

  function saveAll(o) { try { localStorage.setItem(K, JSON.stringify(o)); } catch (e) {} }

  function get(k) { return all()[k || D.today()] || null; }

  function put(k, s) { var o = all(); o[k] = s; saveAll(o); }

  function drop(k) { var o = all(); delete o[k]; saveAll(o); }

  /* ---------- 开一次训练 ---------- */
  function start(dayId, k) {
    k = k || D.today();
    var cur = get(k);
    if (cur && cur.d === dayId) return cur;

    var plan = g.PLAN ? g.PLAN.load() : null;
    if (!plan) return null;
    var day = null;
    for (var i = 0; i < plan.days.length; i++) if (plan.days[i].id === dayId) { day = plan.days[i]; break; }
    if (!day) return null;

    var s = {
      d: day.id,
      nm: day.nm,
      start: Date.now(),
      end: null,
      ex: day.ex.map(function (e) {
        return {
          id: e.id,
          target: { sets: e.sets, reps: e.reps, kg: e.kg },
          log: []
        };
      })
    };
    put(k, s);
    return s;
  }

  /* ---------- 组 ---------- */
  function totalTarget(s) {
    return s.ex.reduce(function (a, e) { return a + e.target.sets; }, 0);
  }

  function totalDone(s) {
    return s.ex.reduce(function (a, e) { return a + e.log.length; }, 0);
  }

  /* 当前该练第几个动作：第一个没练满的；都练满了就停在最后一个 */
  function cursor(s) {
    for (var i = 0; i < s.ex.length; i++) if (s.ex[i].log.length < s.ex[i].target.sets) return i;
    return Math.max(0, s.ex.length - 1);
  }

  function addSet(s, i, kg, reps, k) {
    var e = s.ex[i];
    if (!e) return s;
    e.log.push({ kg: kg, reps: reps, at: Date.now() });
    put(k || D.today(), s);
    syncBurn(k || D.today(), s);
    return s;
  }

  function undoSet(s, i, k) {
    var e = s.ex[i];
    if (!e || !e.log.length) return s;
    e.log.pop();
    put(k || D.today(), s);
    syncBurn(k || D.today(), s);
    return s;
  }

  /* ---------- 消耗 ---------- */
  /* 和 PLAN.kcal 同一套系数：一组按 130 秒算，只有真练了的组才计入 */
  function burn(s) {
    if (!g.PLAN) return 0;
    var k = 0;
    s.ex.forEach(function (e) {
      var per = g.PLAN.ex(e.id).kcal;
      e.log.forEach(function () { k += (130 / 60) * per * 0.55; });
    });
    return Math.round(k);
  }

  function syncBurn(k, s) {
    s = s || get(k);
    try {
      if (s) localStorage.setItem('sl.burn.' + k, String(burn(s)));
      else localStorage.removeItem('sl.burn.' + k);
    } catch (e) {}
  }

  /* ---------- 结束 ---------- */
  function finish(s, k) {
    k = k || D.today();
    s.end = Date.now();
    put(k, s);
    syncBurn(k, s);
    return s;
  }

  /* ---------- 统计：这一周练了几次、几组 ---------- */
  function week(fromKey, toKey) {
    var o = all();
    var out = { n: 0, sets: 0, burn: 0, minutes: 0 };
    Object.keys(o).forEach(function (k) {
      if (k < fromKey || k > toKey) return;
      var s = o[k];
      if (!s || !s.ex) return;
      var done = totalDone(s);
      if (!done) return;
      out.n++;
      out.sets += done;
      out.burn += burn(s);
      if (s.start) out.minutes += Math.round(((s.end || Date.now()) - s.start) / 60000);
    });
    return out;
  }

  /* 上次练同一个训练日是什么时候、练到多重 —— 给「渐进」提示用 */
  function lastOf(dayId, exId) {
    var o = all();
    var keys = Object.keys(o).sort().reverse();
    for (var i = 0; i < keys.length; i++) {
      var s = o[keys[i]];
      if (!s || s.d !== dayId) continue;
      for (var j = 0; j < s.ex.length; j++) {
        if (s.ex[j].id !== exId || !s.ex[j].log.length) continue;
        var lg = s.ex[j].log[s.ex[j].log.length - 1];
        return { k: keys[i], kg: lg.kg, reps: lg.reps };
      }
    }
    return null;
  }

  g.SLT = {
    K: K, all: all, get: get, put: put, drop: drop,
    start: start, finish: finish,
    totalTarget: totalTarget, totalDone: totalDone, cursor: cursor,
    addSet: addSet, undoSet: undoSet,
    burn: burn, syncBurn: syncBurn, week: week, lastOf: lastOf
  };
})(window);

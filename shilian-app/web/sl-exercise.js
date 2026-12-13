/* 食练 · 在线动作库
 *
 * 数据源：free-exercise-db（免 key、CORS 开放、约 1MB）
 *   主用 jsDelivr CDN，GitHub 原始地址做兜底。
 *   实测 raw.githubusercontent.com 在国内网络经常直接超时（26s 无响应），
 *   而 cdn.jsdelivr.net 同一文件 1s 返回；手机上只写 raw 地址等于动作库永远空。
 *   https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@main/dist/exercises.json
 *   https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json
 *
 * 策略：
 *   1. 首次进动作库页 → ensure()：读 7 天内的缓存，没有才联网抓
 *   2. 抓到后转成 PLAN.LIB 同形（id/nm/mg/eq/kcal/main），缓存精简版到 localStorage
 *   3. 不直接 push 进 PLAN.LIB（那样设计稿动作库会被 1000+ 条淹没），
 *      而是包装 PLAN.ex()，让训练会话/统计能识别在线动作
 *   4. 断网 / 抓失败 → 退回缓存；缓存也没有 → 只剩本地 26 条，页面照常用
 *
 * 对外：window.SLE = { ensure, refresh, items, status, KEY, SRC, SOURCES }
 */
(function (g) {
  'use strict';

  var P = g.PLAN;
  var KEY = 'sl.exercise.remote.v1';
  var TTL = 7 * 24 * 3600 * 1000;
  var SOURCES = [
    'https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@main/dist/exercises.json',
    'https://fastly.jsdelivr.net/gh/yuhonas/free-exercise-db@main/dist/exercises.json',
    'https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json'
  ];
  var SRC = SOURCES[0];

  var items = [];
  var loading = null;
  var lastError = '';
  var loadedAt = 0;

  /* 英文肌群 → 设计稿的六类 + 其他 */
  var MG = [
    [/abdominals|abs|core/i, '核心'],
    [/chest|pectoral/i, '胸'],
    [/biceps|triceps|forearms|arm/i, '手臂'],
    [/shoulder|deltoid|traps/i, '肩'],
    [/quadriceps|hamstrings|glutes|calf|calves|thigh|leg/i, '腿'],
    [/lats|lower back|middle back|upper back|back|neck/i, '背']
  ];
  /* 器械 → 设计稿叫法 */
  var EQ = [
    [/body only|bodyweight|none/i, '自重'],
    [/dumbbell/i, '哑铃'],
    [/barbell/i, '杠铃'],
    [/cable/i, '绳索'],
    [/machine/i, '器械'],
    [/band/i, '弹力带'],
    [/kettlebell/i, '壶铃'],
    [/free weight/i, '自由重量'],
    [/foam roll|exercise ball|medicine ball/i, '其他']
  ];

  function mgOf(list) {
    var s = Array.isArray(list) ? list.join(' ') : String(list || '');
    for (var i = 0; i < MG.length; i++) if (MG[i][0].test(s)) return MG[i][1];
    return '其他';
  }
  function eqOf(s) {
    s = String(s || '');
    for (var i = 0; i < EQ.length; i++) if (EQ[i][0].test(s)) return EQ[i][1];
    return '其他';
  }
  /* 没有热量数据，按动作类型粗估 kcal/分钟，够训练会话算消耗用 */
  function kcalOf(e) {
    var v = 5.0;
    if (/compound/i.test(e.mechanic || '')) v += 1.5;
    if (/push|pull/i.test(e.force || '')) v += 0.5;
    if (/intermediate/i.test(e.level || '')) v += 0.5;
    if (/expert/i.test(e.level || '')) v += 1.0;
    if (/body only/i.test(e.equipment || '')) v += 0.3;
    return Math.round(v * 10) / 10;
  }
  function slug(s) {
    return String(s || '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 48) || 'x';
  }

  function convert(raw) {
    var out = [], seen = {};
    (Array.isArray(raw) ? raw : []).forEach(function (e) {
      if (!e || !e.name) return;
      var base = 'on-' + slug(e.name);
      var id = base, n = 2;
      while (seen[id]) id = base + '-' + (n++);
      seen[id] = 1;
      out.push({
        id: id,
        nm: String(e.name),
        mg: mgOf(e.primaryMuscles),
        eq: eqOf(e.equipment),
        kcal: kcalOf(e),
        main: false,
        tip: '',
        online: true
      });
    });
    return out;
  }

  function readCache() {
    try {
      var o = JSON.parse(localStorage.getItem(KEY) || 'null');
      if (o && Array.isArray(o.items)) return o;
    } catch (e) {}
    return null;
  }
  function writeCache(list) {
    try { localStorage.setItem(KEY, JSON.stringify({ at: Date.now(), items: list })); } catch (e) {}
  }

  /* 包装 PLAN.ex：本地命中就用本地；没命中才查在线库 */
  var wrapped = false;
  function wrapEx() {
    if (wrapped || !P || typeof P.ex !== 'function') return;
    var orig = P.ex;
    P.ex = function (id) {
      var found = orig(id);
      if (found && !(found.nm === id)) return found;   // 本地/别的来源命中
      for (var i = 0; i < items.length; i++) if (items[i].id === id) return items[i];
      return found;
    };
    wrapped = true;
  }
  wrapEx();

  function adopt(list) {
    items = Array.isArray(list) ? list : [];
    loadedAt = Date.now();
    wrapEx();
  }

  function ensure() {
    if (items.length) return Promise.resolve(items);
    if (loading) return loading;

    var cache = readCache();
    if (cache && (Date.now() - (Number(cache.at) || 0)) < TTL) {
      adopt(cache.items);
      lastError = '';
      return Promise.resolve(items);
    }
    /* 过期缓存先顶上，联网成功再替换；失败也不至于白屏 */
    if (cache) adopt(cache.items);

    loading = fetchFirst()
      .then(function (raw) {
        var list = convert(raw);
        if (list.length) {
          adopt(list);
          writeCache(list);
          lastError = '';
        }
        return items;
      })
      .catch(function (err) {
        lastError = String((err && err.message) || err);
        if (!items.length && cache) adopt(cache.items);
        return items;
      })
      .then(function (v) { loading = null; return v; });

    return loading;
  }

  /* 依次试 SOURCES，第一个成功的就用；全失败抛出最后一个错误。
     单源超时 15s——卡住时别让整页等半分钟。 */
  function fetchFirst() {
    var i = 0, errs = [];
    function next() {
      if (i >= SOURCES.length) {
        return Promise.reject(new Error(errs.join(' / ') || 'all sources failed'));
      }
      var url = SOURCES[i++];
      return withTimeout(fetch(url, { method: 'GET', headers: { 'Accept': 'application/json' } }), 15000)
        .then(function (res) {
          if (!res.ok) throw new Error(url.replace(/^https:\/\//, '').split('/')[0] + ' HTTP ' + res.status);
          return res.json();
        })
        .then(function (raw) {
          if (!Array.isArray(raw) || !raw.length) throw new Error('empty payload');
          SRC = url;
          return raw;
        })
        .catch(function (e) {
          errs.push(String((e && e.message) || e));
          return next();
        });
    }
    return next();
  }

  function withTimeout(p, ms) {
    return new Promise(function (resolve, reject) {
      var t = setTimeout(function () { reject(new Error('timeout ' + ms + 'ms')); }, ms);
      p.then(function (v) { clearTimeout(t); resolve(v); },
             function (e) { clearTimeout(t); reject(e); });
    });
  }

  function refresh() {
    loading = null;
    items = [];
    return ensure();
  }

  g.SLE = {
    ensure: ensure,
    refresh: refresh,
    items: function () { return items; },
    status: function () {
      return { n: items.length, at: loadedAt, error: lastError, cached: !!readCache() };
    },
    KEY: KEY,
    SRC: SRC,
    SOURCES: SOURCES
  };
})(window);

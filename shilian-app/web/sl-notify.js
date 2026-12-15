/* 食练 · 本地通知
 *
 * remind.html / remind-time.html 存的 sl.remind.v1 → 真正排进 Android 的
 * LocalNotifications。每条提醒按「星期 + 时:分」重复，静音时段内的时间自动顺延。
 *
 * 对外：
 *   SLN.sync()      按当前设置重排全部提醒（先全撤再排，幂等）
 *   SLN.permission() 申请通知权限
 *   SLN.pending()   看排了多少条
 */
(function (g) {
  'use strict';

  var KEY = 'sl.remind.v1';
  var CAP = g.Capacitor;
  var LN = CAP && CAP.Plugins && CAP.Plugins.LocalNotifications;
  var isNative = !!(CAP && CAP.isNativePlatform && CAP.isNativePlatform());

  var ORDER = ['lunch', 'dinner', 'train', 'weight', 'weekly'];

  var BODY = {
    lunch:  { t: '该记午餐了', b: '还没记午餐，点开就能填。' },
    dinner: { t: '该记晚餐了', b: '今天晚餐还没记，趁记得清楚补上。' },
    train:  { t: '该练了',     b: '今天的训练已经排好，组数和重量都在。' },
    weight: { t: '称个重',     b: '早上空腹称一次，看趋势不看单天。' },
    weekly: { t: '这周的一报', b: '上周的热量、训练、体重变化都在数据页。' }
  };

  function pad(n) { return (n < 10 ? '0' : '') + n; }

  /* ---------- 读设置（与 remind.html 同一套 DEF） ---------- */
  var DEF = {
    master: true, followed: false,
    quiet: { from: { h: 22, m: 0 }, to: { h: 7, m: 0 } },
    items: {
      lunch:  { on: true,  h: 12, m: 0,  win: 30, days: [1, 2, 3, 4, 5] },
      dinner: { on: true,  h: 18, m: 30, win: 30, days: [1, 2, 3, 4, 5, 6, 0] },
      train:  { on: true,  h: 19, m: 30, win: 0,  days: [1, 3, 5] },
      weight: { on: false, h: 7,  m: 30, win: 0,  days: [1, 4] },
      weekly: { on: true,  h: 20, m: 0,  win: 0,  days: [0] }
    }
  };

  function clone(o) { return JSON.parse(JSON.stringify(o)); }

  function read() {
    var s = clone(DEF);
    var raw = null;
    try { raw = JSON.parse(localStorage.getItem(KEY) || 'null'); } catch (e) {}
    if (!raw) return s;
    if (typeof raw.master === 'boolean') s.master = raw.master;
    if (raw.followed) s.followed = true;
    if (raw.quiet && raw.quiet.from && raw.quiet.to) s.quiet = raw.quiet;
    if (raw.items) {
      Object.keys(s.items).forEach(function (k) {
        var r = raw.items[k];
        if (!r) return;
        Object.keys(s.items[k]).forEach(function (f) {
          if (r[f] !== undefined) s.items[k][f] = r[f];
        });
      });
    }
    return s;
  }

  /* 静音时段内 → 顺延到结束时刻 */
  function shiftOut(h, m, q) {
    var t = h * 60 + m;
    var a = q.from.h * 60 + q.from.m;
    var b = q.to.h * 60 + q.to.m;
    var inside = a <= b ? (t >= a && t < b) : (t >= a || t < b);
    if (!inside) return { h: h, m: m, moved: false };
    return { h: q.to.h, m: q.to.m, moved: true };
  }

  /* ---------- 生成通知清单 ---------- */
  function build() {
    var s = read();
    if (!s.master) return [];
    var out = [];

    ORDER.forEach(function (k, idx) {
      var it = s.items[k];
      if (!it || !it.on) return;
      var days = (it.days || []).slice();
      if (!days.length) return;

      days.forEach(function (wd) {
        var t = shiftOut(it.h, it.m, s.quiet);
        var meta = BODY[k] || { t: '食练提醒', b: '' };
        out.push({
          id: (idx + 1) * 10 + (wd + 1),
          title: meta.t,
          body: meta.b,
          largeBody: meta.b,
          summaryText: '食练',
          channelId: 'shilian-remind',
          smallIcon: 'ic_stat_icon',
          iconColor: '#18181B',
          autoCancel: true,
          group: 'shilian',
          extra: { page: k === 'train' ? 'train-plan.html' : k === 'weekly' || k === 'weight' ? 'data-trend.html' : 'meal-add.html' },
          schedule: {
            on: { weekday: wd + 1, hour: t.h, minute: t.m, second: 0 },
            repeats: true,
            allowWhileIdle: true,
            // 第一次触发放在下一个匹配日，避免「排完立刻响」
            at: nextOccurrence(wd, t.h, t.m)
          }
        });
      });
    });

    return out;
  }

  /* Capacitor 的 on.weekday + repeats 在某些机型上会立刻触发一次，
     这里显式给一个 at（下一次的绝对时间）兜底。 */
  function nextOccurrence(wd, h, m) {
    var now = new Date();
    var d = new Date(now.getFullYear(), now.getMonth(), now.getDate(), h, m, 0, 0);
    var delta = (wd - d.getDay() + 7) % 7;
    d.setDate(d.getDate() + delta);
    if (d.getTime() <= now.getTime()) d.setDate(d.getDate() + 7);
    return d;
  }

  /* ---------- 权限 ---------- */
  function permission() {
    if (!LN) return Promise.resolve({ display: 'denied' });
    return LN.checkPermissions()
      .then(function (p) {
        if (p.display === 'granted') return p;
        return LN.requestPermissions();
      })
      .catch(function () { return { display: 'denied' }; });
  }

  /* ---------- 同步 ---------- */
  var busy = null;

  function sync() {
    if (!isNative || !LN) return Promise.resolve({ ok: false, reason: 'not-native' });
    if (busy) return busy;

    busy = permission()
      .then(function (p) {
        if (p.display !== 'granted') return { ok: false, reason: 'denied' };
        return LN.getPending()
          .catch(function () { return { notifications: [] }; })
          .then(function (cur) {
            var ids = (cur.notifications || []).map(function (n) { return { id: n.id }; });
            if (ids.length) return LN.cancel({ notifications: ids }).catch(function () {});
          })
          .then(function () {
            var list = build();
            if (!list.length) return { ok: true, n: 0 };
            return LN.schedule({ notifications: list }).then(function () {
              return { ok: true, n: list.length };
            });
          });
      })
      .catch(function (e) { return { ok: false, reason: String(e && e.message || e) }; })
      .then(function (r) { busy = null; return r; });

    return busy;
  }

  function pending() {
    if (!LN) return Promise.resolve(0);
    return LN.getPending()
      .then(function (r) { return (r.notifications || []).length; })
      .catch(function () { return 0; });
  }

  /* ---------- 立刻响一条 ----------
   * 组间休息倒计时结束用它：屏幕锁着、App 在后台也能响。
   * 走独立 id 段（900+），不跟 10~59 的周期提醒撞号。
   */
  var NOW_ID = 900;

  function notifyNow(title, body, opts) {
    opts = opts || {};
    var page = opts.page || null;

    /* 非原生环境（浏览器预览）：退回 Web Notification，不给就算 */
    if (!isNative || !LN) {
      try {
        if (g.Notification && Notification.permission === 'granted') {
          new Notification(title || '食练', { body: body || '' });
          return Promise.resolve({ ok: true, via: 'web' });
        }
      } catch (e) {}
      return Promise.resolve({ ok: false, reason: 'not-native' });
    }

    NOW_ID = NOW_ID >= 998 ? 900 : NOW_ID + 1;
    var n = {
      id: NOW_ID,
      title: title || '食练',
      body: body || '',
      largeBody: body || '',
      summaryText: '食练',
      channelId: 'shilian-remind',
      smallIcon: 'ic_stat_icon',
      iconColor: '#18181B',
      autoCancel: true,
      group: 'shilian-now',
      extra: page ? { page: page } : {},
      schedule: { at: new Date(Date.now() + 250), allowWhileIdle: true }
    };

    return permission().then(function (p) {
      if (p.display !== 'granted') return { ok: false, reason: 'denied' };
      return LN.schedule({ notifications: [n] }).then(function () {
        return { ok: true, via: 'native', id: n.id };
      });
    }).catch(function (e) {
      return { ok: false, reason: String(e && e.message || e) };
    });
  }

  /* 点通知进来 → 跳到对应页面 */
  function bindTap() {
    if (!LN || !LN.addListener) return;
    LN.addListener('localNotificationActionPerformed', function (ev) {
      var page = ev && ev.notification && ev.notification.extra && ev.notification.extra.page;
      if (page) {
        /* 通知跳转是新任务的入口，重置导航栈：从 tab 开始退回就退出 */
        if (window.SLNav) window.SLNav.go(page, { reset: true });
        else location.replace(page);
      }
    });
  }

  /* ---------- 创建通知渠道（Android 8+ 需要） ---------- */
  function channel() {
    if (!LN || !LN.createChannel) return Promise.resolve();
    return LN.createChannel({
      id: 'shilian-remind',
      name: '食练提醒',
      description: '饭点、训练、称重的本地提醒',
      importance: 3,
      visibility: 1,
      lights: false,
      vibration: true
    }).catch(function () {});
  }

  /* ---------- 写 sl.remind.v1 就自动重排 ----------
   * remind.html / remind-time.html 各自存设置，这里统一兜住：
   * 任何页面改完提醒，排程立刻跟着变，不用每个页面记得调 sync()。
   */
  function watchWrites() {
    var raw = localStorage.setItem;
    var t = null;
    localStorage.setItem = function (k, v) {
      raw.call(localStorage, k, v);
      if (k !== KEY) return;
      clearTimeout(t);
      t = setTimeout(function () {
        sync().then(function (r) {
          if (r && r.ok) {
            try { raw.call(localStorage, 'sl.notify.synced', String(Date.now())); } catch (e) {}
          }
        });
      }, 600);
    };
  }

  /* 状态：给 remind.html 显示「排了几条 / 权限有没有」 */
  function status() {
    return Promise.all([pending(), permission()]).then(function (a) {
      return {
        native: isNative && !!LN,
        pending: a[0],
        granted: a[1] && a[1].display === 'granted',
        master: read().master
      };
    });
  }

  g.SLN = {
    native: isNative && !!LN,
    read: read,
    build: build,
    sync: sync,
    pending: pending,
    notifyNow: notifyNow,
    permission: permission,
    channel: channel,
    status: status
  };

  watchWrites();

  if (isNative && LN) {
    bindTap();
    channel();
    /* 启动时对齐一次：设置改过、或系统清过，都能补回来 */
    var store = g.SL;
    var run = function () {
      try {
        var last = Number(localStorage.getItem('sl.notify.synced') || 0);
        if (Date.now() - last < 6 * 3600 * 1000) return;   // 6 小时内不重复排
      } catch (e) {}
      sync().then(function (r) {
        if (r && r.ok) {
          try { localStorage.setItem('sl.notify.synced', String(Date.now())); } catch (e) {}
        }
      });
    };
    if (store && store.ready) store.ready.then(run); else setTimeout(run, 800);
  }
})(window);

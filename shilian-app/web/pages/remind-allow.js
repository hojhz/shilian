/* 通知自检（remind-allow.html）
 *
 * 自用版把「微信里三条路怎么选」换成「到点不响怎么排」：
 * 读系统里真实的排程条数与权限，给出可点的修复动作。
 */
(function () {
  'use strict';

  var D = window.SLD;
  var N = window.SLN;
  if (!D || !N) return;

  var elSub = document.getElementById('raSub');
  var elDot = document.getElementById('raDot');
  var elPerm = document.getElementById('raPerm');
  var elMaster = document.getElementById('raMaster');
  var elPending = document.getElementById('raPending');
  var elNext = document.getElementById('raNext');
  var btnFix = document.getElementById('raFix');
  var btnPerm = document.getElementById('raPerm2');

  function setV(el, text, cls) {
    if (!el) return;
    el.textContent = text;
    el.className = 'v' + (cls ? ' ' + cls : '');
  }

  /* 下一条会响的时间：按已开的项算最近的星期 + 时刻 */
  var ORDER = ['lunch', 'dinner', 'train', 'weight', 'weekly'];
  var NAME = { lunch: '午餐', dinner: '晚餐', train: '训练', weight: '称重', weekly: '周报' };
  var WD = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];

  function nextOf(st) {
    var now = new Date();
    var best = null;
    ORDER.forEach(function (k) {
      var it = st.items[k];
      if (!it || !it.on || !it.days || !it.days.length) return;
      it.days.forEach(function (wd) {
        var d = new Date(now.getFullYear(), now.getMonth(), now.getDate(), it.h, it.m, 0, 0);
        var delta = (wd - d.getDay() + 7) % 7;
        d.setDate(d.getDate() + delta);
        if (d.getTime() <= now.getTime()) d.setDate(d.getDate() + 7);
        if (!best || d < best.at) best = { at: d, k: k };
      });
    });
    if (!best) return null;
    var sameDay = best.at.toDateString() === now.toDateString();
    var head = sameDay ? '今天' : WD[best.at.getDay()];
    return head + ' ' + D.pad(best.at.getHours()) + ':' + D.pad(best.at.getMinutes()) +
      ' · ' + NAME[best.k];
  }

  function paint() {
    var st = N.read();
    var active = ORDER.filter(function (k) {
      var it = st.items[k];
      return it && it.on && it.days && it.days.length;
    });

    /* 期望条数 = 所有开着项的星期数之和 */
    var want = 0;
    active.forEach(function (k) { want += st.items[k].days.length; });

    N.status().then(function (s) {
      if (!s.native) {
        if (elSub) elSub.textContent = '浏览器预览：装到手机上才会真的弹通知';
        setV(elPerm, '不适用', '');
        setV(elMaster, st.master ? '开着' : '关着', st.master ? 'ok' : 'bad');
        setV(elPending, '—', '');
        setV(elNext, '—', '');
        if (elDot) elDot.className = 'ra-dot';
        if (btnPerm) btnPerm.disabled = true;
        return;
      }

      var ok = s.granted && s.master && s.pending > 0;
      if (elDot) elDot.className = 'ra-dot ' + (ok ? 'ok' : 'bad');

      if (elSub) {
        elSub.textContent = !s.granted ? '系统没给通知权限，排了也不会显示'
          : !s.master ? '总开关关着，一条都不会响'
          : s.pending === 0 ? '权限有了，但一条都没排上'
          : '已排 ' + s.pending + ' 条，关掉应用也照响';
      }

      setV(elPerm, s.granted ? '已允许' : '没给', s.granted ? 'ok' : 'bad');
      setV(elMaster, s.master ? '开着' : '关着', s.master ? 'ok' : 'bad');
      setV(elPending, s.pending + ' 条' + (want !== s.pending ? '（应为 ' + want + '）' : ''),
        s.pending === want && want > 0 ? 'ok' : 'bad');
      setV(elNext, nextOf(st) || '都关着', '');

      if (btnPerm) {
        btnPerm.disabled = s.granted;
        btnPerm.textContent = s.granted ? '权限已给' : '申请权限';
      }
    });
  }

  if (btnFix) {
    btnFix.addEventListener('click', function () {
      btnFix.disabled = true;
      btnFix.textContent = '正在排…';
      N.sync().then(function (r) {
        btnFix.textContent = r && r.ok ? '已排 ' + r.n + ' 条' : '没排上，看上面的权限';
        if (window.SL && SL.haptic) SL.haptic('MEDIUM');
        setTimeout(function () {
          btnFix.disabled = false;
          btnFix.textContent = '重新排一次';
          paint();
        }, 1400);
      });
    });
  }

  if (btnPerm) {
    btnPerm.addEventListener('click', function () {
      btnPerm.disabled = true;
      N.permission().then(function (p) {
        if (p && p.display === 'granted') {
          if (window.SL && SL.haptic) SL.haptic('MEDIUM');
          return N.sync();
        }
        return null;
      }).then(function () {
        setTimeout(paint, 600);
      });
    });
  }

  paint();
  window.addEventListener('pageshow', function (e) { if (e.persisted) paint(); });
})();

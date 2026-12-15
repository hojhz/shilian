/* 提醒（remind.html）
 *
 * 设计稿写的是「微信订阅消息」，自用版改成真正的本地通知：
 * 保存后调 SLN.sync() 排进 Android，页面顶部显示真实排程状态。
 */
(function () {
  'use strict';

  var D = window.SLD;
  var N = window.SLN;
  if (!D || !N) return;

  var page = document.querySelector('.mp-page');
  var intro = document.querySelector('.rm-intro');

  /* ---------- 1. 改文案：不再是微信订阅消息 ---------- */
  if (intro) {
    intro.textContent = '提醒由手机自己发，不联网也不经过任何服务器。' +
      '到点了通知栏弹出来，点开就是对应页面——记一餐、开始训练、称个重。';
  }

  /* 服务号那张卡整块换成本地通知状态 */
  var mpCard = document.getElementById('mpCard');
  if (mpCard) {
    var st = N.read();
    var total = 0;
    var ORDER = ['lunch', 'dinner', 'train', 'weight', 'weekly'];
    ORDER.forEach(function (k) {
      var it = st.items[k];
      if (it && it.on && it.days && it.days.length) total += it.days.length;
    });

    mpCard.innerHTML =
      '<div class="rm-mp-head">' +
      '<svg class="rm-ic" aria-hidden="true"><use href="icons.svg#ic-tabler-bell-outline"/></svg>' +
      /* 设计稿里 nm 和 sub 是包在 .grow 里的上下两行；
       * 直接平铺成 flex 兄弟会把「本地通知」挤成两行 */
      '<div class="grow">' +
      '<span class="nm" id="mpTitle">本地通知</span>' +
      '<span class="sub" id="mpSub">按上面的时间排进系统，关掉应用也照响。</span>' +
      '</div>' +
      '</div>' +
      '<div class="rm-mp-on" id="mpOn">' +
      '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-check-outline"/></svg>' +
      '<span id="mpOnTxt">正在读取…</span>' +
      '</div>' +
      '<div class="rm-mp-foot">' +
      '<a class="rm-mp-open" href="javascript:void 0" id="mpBtn">重新排一次</a>' +
      '</div>';

    var txt = document.getElementById('mpOnTxt');
    var btn = document.getElementById('mpBtn');

    function paintStatus() {
      N.status().then(function (s) {
        if (!txt) return;
        if (!s.native) {
          txt.textContent = '浏览器预览：装到手机上才会真的弹通知';
        } else if (!s.master) {
          txt.textContent = '提醒总开关关着，一条都不会响';
        } else if (!s.granted) {
          txt.textContent = '系统通知权限没给，点右边按钮申请';
          if (btn) btn.textContent = '开通知权限';
        } else {
          txt.textContent = '已排 ' + s.pending + ' 条 · 按上面设的星期重复';
        }
      });
    }

    if (btn) {
      btn.addEventListener('click', function () {
        btn.textContent = '正在排…';
        N.sync().then(function (r) {
          if (r && r.ok) {
            btn.textContent = '已排 ' + r.n + ' 条';
            if (window.SL && SL.haptic) SL.haptic('MEDIUM');
          } else if (r && r.reason === 'denied') {
            btn.textContent = '权限被拒，去系统设置里开';
          } else {
            btn.textContent = '装到手机上才生效';
          }
          setTimeout(paintStatus, 1200);
        });
      });
    }

    paintStatus();
  }

  /* ---------- 2. 底部说明换成真实的机制说明 ---------- */
  var foot = document.querySelector('.rm-foot');
  if (foot) {
    foot.textContent = '通知在本地生成，时间和星期都由你定。' +
      '静音时段内的时间会自动顺延到静音结束，不会半夜响。';
  }

  /* ---------- 2.5 「在微信里收」这一节改成系统通知 ----------
   * 设计稿是给小程序的：那一节讲关注服务号。安卓自用版没有微信这一层，
   * 章节标题和右侧链接都得换掉，否则整节内容对不上。 */
  document.querySelectorAll('.sec h2').forEach(function (h) {
    if (h.textContent.trim() === '在微信里收') h.textContent = '系统通知';
  });
  var allowLink = document.querySelector('.sec a[href="remind-allow.html"]');
  if (allowLink) allowLink.textContent = '权限怎么给';

  /* ---------- 3. 保存按钮 ---------- */
  var save = document.getElementById('saveBtn');
  if (save) {
    save.addEventListener('click', function () {
      save.textContent = '正在保存…';
      N.sync().then(function (r) {
        save.textContent = (r && r.ok) ? '已保存 · ' + r.n + ' 条提醒'
          : (r && r.reason === 'denied') ? '已保存，通知权限没给' : '已保存';
        if (window.SL && SL.haptic) SL.haptic('MEDIUM');
        setTimeout(function () {
          if (window.SLNav) window.SLNav.backTo('me.html'); else location.replace('me.html');
        }, 700);
      });
    });
  }

  /* ---------- 4. remind-time 改完回来要刷新状态 ---------- */
  window.addEventListener('pageshow', function (e) {
    if (e.persisted) location.reload();
  });
})();

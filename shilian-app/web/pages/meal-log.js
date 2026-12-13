/* 饮食记录（meal-log.html）
 *
 * ?date=YYYY-MM-DD 指定看哪一天，默认今天。
 * 顶部三个日期 chip、当日合计、四大餐分组全部按真实记录重画。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var qs = new URLSearchParams(location.search);
  var k = qs.get('date') || D.today();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(k)) k = D.today();

  var goal = D.goal();
  var sum = D.daySum(k);
  var tot = sum.total;

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }

  /* 单位：显示走偏好，存储永远是 kcal */
  var P = window.SLP || {
    k: nf, ku: function () { return 'kcal'; },
    kf: function (v) { return nf(v) + ' kcal'; }
  };
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }

  /* ---------- 日期 chip ---------- */
  var WD = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
  function chipLabel(dk) {
    var d = D.parseKey(dk);
    var base = (d.getMonth() + 1) + '月' + d.getDate() + '日';
    if (dk === D.today()) return base + ' 今天';
    if (dk === D.addDays(D.today(), -1)) return base + ' 昨天';
    return base + ' ' + WD[d.getDay()];
  }

  var chips = document.querySelector('.ml-chips');
  if (chips) {
    var days = [D.today(), D.addDays(D.today(), -1), D.addDays(D.today(), -2)];
    /* 看历史日期时，把那天也排进去 */
    if (days.indexOf(k) < 0) days = [k, D.addDays(k, 1), D.addDays(k, 2)];

    chips.innerHTML = days.map(function (dk) {
      return '<a class="chip" role="tab" aria-selected="' + (dk === k ? 'true' : 'false') +
        '" href="meal-log.html?date=' + dk + '">' + chipLabel(dk) + '</a>';
    }).join('');

    /* 再往前一天，方便回看 */
    var prev = D.addDays(k, -1);
    chips.insertAdjacentHTML('beforeend',
      '<a class="chip" role="tab" aria-selected="false" href="meal-log.html?date=' + prev + '">更早</a>');
  }

  /* ---------- 当日合计 ---------- */
  var left = Math.max(0, goal.kcal - tot.kcal);

  var head = document.querySelector('.ml-sum-head');
  if (head) {
    head.innerHTML =
      '<span class="ml-k">已摄入 <b>' + P.k(tot.kcal) + '</b> ' + P.ku() + '</span>' +
      '<span class="ml-k">目标 ' + P.kf(goal.kcal) + '</span>';
  }

  var big = document.querySelector('.ml-sum-big');
  if (big) {
    big.innerHTML = '<strong class="num">' + P.k(tot.kcal) + '</strong><span>' + P.ku() + '</span>' +
      '<span class="ml-rest">还剩 <b>' + P.kf(left) + '</b></span>';
  }

  var macros = document.querySelectorAll('.ml-macro');
  var mset = [
    ['蛋白质', tot.p, goal.p],
    ['碳水', tot.c, goal.c],
    ['脂肪', tot.f, goal.f]
  ];
  macros.forEach(function (row, i) {
    var m = mset[i];
    if (!m) return;
    var pct = m[2] > 0 ? Math.min(100, Math.round((m[1] / m[2]) * 100)) : 0;
    row.innerHTML = '<span>' + m[0] + '</span>' +
      '<div class="meter"><i style="width:' + pct + '%"></i></div>' +
      '<b><i>' + D.r0(m[1]) + '</i> / ' + m[2] + ' g</b>';
  });

  /* 餐照：把记录里的文件名换成 WebView 能显示的地址 */
  var PH = window.SLPH;
  function fillThumbs(root) {
    if (!PH || !root) return;
    var imgs = root.querySelectorAll('img[data-photo]');
    if (!imgs.length) return;
    var names = Array.prototype.map.call(imgs, function (n) { return n.dataset.photo; });
    PH.urls(names).then(function (map) {
      Array.prototype.forEach.call(imgs, function (n) {
        var u = map[n.dataset.photo];
        if (u) n.src = u;
        else n.remove();
      });
    });
  }


  /* ---------- 四个餐次分组 ---------- */
  var groups = document.querySelectorAll('.ml-group');
  var grpOrder = ['breakfast', 'lunch', 'snack', 'dinner'];

  groups.forEach(function (sec, i) {
    var gid = grpOrder[i];
    if (!gid) return;
    var g = sum.byGrp[gid];
    var list = sum.list.filter(function (m) { return m.grp === gid; });

    var h2 = sec.querySelector('h2');
    if (h2) h2.textContent = D.grpName(gid);

    var gk = sec.querySelector('.ml-gk');
    if (gk) gk.textContent = list.length ? P.kf(g.kcal) : '还没记';

    var box = sec.querySelector('.rows');
    if (!box) return;

    if (!list.length) {
      box.innerHTML = '<a class="ml-empty" href="meal-add.html?grp=' + gid + '&date=' + k + '">' +
        '还没记录' + D.grpName(gid) + '，还剩 ' + P.kf(left) +
        '<span class="ml-plus"><svg class="icon" aria-hidden="true">' +
        '<use href="icons.svg#ic-tabler-plus-outline"/></svg></span></a>';
      return;
    }

    box.innerHTML = list.map(function (m) {
      var sub = (m.items || []).map(function (it) {
        return it.nm + ' ' + it.g + 'g';
      }).join(' · ');
      var thumb = m.photo
        ? '<img class="ml-thumb" data-photo="' + esc(m.photo) + '" alt="" loading="lazy">'
        : '';
      return '<a class="row ml-row" href="meal-add.html?edit=' + encodeURIComponent(m.id) +
        '&date=' + k + '">' +
        '<time>' + esc(m.time) + '</time>' +
        thumb +
        '<span class="grow"><span class="nm">' + esc(m.nm) + '</span>' +
        '<span class="sub">' + esc(sub || D.grpName(m.grp)) + '</span></span>' +
        '<span class="ml-kcal"><b>' + P.k(m.kcal) + '</b></span>' +
        '<svg class="chev" width="16" height="16" aria-hidden="true">' +
        '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></a>';
    }).join('');

    fillThumbs(box);
  });

  /* ---------- 底部按钮带日期 ---------- */
  var cta = document.querySelector('.mp-actionbar .cta');
  if (cta) cta.setAttribute('href', 'meal-add.html?date=' + k);
})();

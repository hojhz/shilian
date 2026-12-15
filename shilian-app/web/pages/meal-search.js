/* 搜索食物（meal-search.html）
 *
 * 输入即搜（本地食物库：内置 62 条 + 扩展 1714 条），点分类筛，点一条弹出份量窗口，
 * 选完点「加入」写进当天记录并回饮食记录页。
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var qs = new URLSearchParams(location.search);
  var k = qs.get('date') || D.today();
  var grp = qs.get('grp') || D.guessGrp();

  /* 「自己加一个」带回去回饮食记录页的上下文 */
  var customLink = document.getElementById('msCustom');
  if (customLink) {
    customLink.href = 'custom-food.html?back=' + encodeURIComponent('meal-search.html?date=' + k + '&grp=' + grp);
  }

  var input = document.querySelector('.ms-field input');
  var chips = document.querySelector('.ms-chips');
  var recentSec = document.querySelector('.ms-sec');
  var resultSec = document.querySelectorAll('.ms-sec')[1];
  var portion = document.querySelector('.ms-portion');

  var curCat = '常吃';
  var curFood = null;
  var curGrams = 100;
  var remoteFoods = [];
  var remoteQuery = '';
  var remoteError = '';
  var remoteTimer = null;
  var remotePage = 0;
  var remoteTotal = 0;
  var remoteLoading = false;
  var remoteAbort = null;
  var remoteBackoffUntil = 0;
  var searchSeq = 0;

  /* 与 meal-add.html 共用的暂存篮 */
  var K_BASKET = 'sl.basket.v1';

  function pushBasket(item) {
    var b = null;
    try { b = JSON.parse(localStorage.getItem(K_BASKET) || 'null'); } catch (e) {}
    if (!b || !Array.isArray(b.items) || b.date !== k) b = { grp: grp, date: k, items: [], id: '' };
    b.grp = grp;
    b.items.push(item);
    try { localStorage.setItem(K_BASKET, JSON.stringify(b)); } catch (e) {}
    if (window.SL && SL.haptic) SL.haptic('LIGHT');
    var to = 'meal-add.html?grp=' + grp + '&date=' + k;
    /* 选完食物去加餐页：meal-add 保存时会把 meal-log 之后的中间页清掉 */
    if (window.SLNav) window.SLNav.go(to); else location.replace(to);
  }

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }
  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }

  /* 单位：显示走偏好，存储永远是 kcal */
  var P = window.SLP || {
    k: nf, ku: function () { return 'kcal'; },
    kf: function (v) { return nf(v) + ' kcal'; }
  };

  /* ---------- 分类 chip ---------- */
  function paintChips() {
    if (!chips) return;
    chips.innerHTML = D.CATS.map(function (c) {
      return '<button class="chip" type="button" role="tab" aria-selected="' +
        (c === curCat ? 'true' : 'false') + '" data-cat="' + c + '">' + c + '</button>';
    }).join('');
  }

  /* ---------- 最近记录 ---------- */
  function paintRecent() {
    if (!recentSec) return;
    var rec = D.recent(4);
    var box = recentSec.querySelector('.rows');
    var head = recentSec.querySelector('.ms-sec-head span');
    if (head) head.textContent = rec.length ? '点一下直接添加' : '';

    if (!box) return;
    if (!rec.length) {
      box.innerHTML = '<div class="ml-empty" style="padding:0 16px">还没有记录，搜一个食物开始</div>';
      return;
    }
    box.innerHTML = rec.map(function (r) {
      var when = r.last === D.today() ? '今天' : (r.last === D.addDays(D.today(), -1) ? '昨天' : r.last.slice(5));
      return '<button class="row" type="button" data-quick="' + esc(r.food.id) + '" data-g="' + r.g + '"' +
        ' style="width:100%;border:0;background:none;font:inherit;text-align:left">' +
        '<span class="grow"><span class="nm">' + esc(r.nm) + '</span>' +
        '<span class="sub">' + when + ' ' + esc(r.time) + ' · ' + P.kf(r.kcal) + '</span></span>' +
        '<span class="ms-plus"><svg class="icon" aria-hidden="true">' +
        '<use href="icons.svg#ic-tabler-plus-outline"/></svg></span></button>';
    }).join('');
  }

  /* ---------- 搜索结果 ---------- */
  function paintResults() {
    if (!resultSec) return;
    var q = input ? input.value.trim() : '';
    var list = D.search(q, curCat);
    var online = q.length >= 2 && remoteQuery === q ? remoteFoods : [];
    var loading = q.length >= 2 && remoteQuery === q && remoteLoading;
    var head = resultSec.querySelector('.ms-sec-head h2');
    var cnt = resultSec.querySelector('.ms-sec-head span');
    if (head) head.textContent = curCat === '常吃' ? '常吃与推荐' : curCat;
    if (cnt) cnt.textContent = list.length + (online.length ? ' 条本地 · ' + online.length + ' 条在线' +
      (remoteTotal > online.length ? '（共 ' + remoteTotal + '）' : '') : ' 条');

    var box = resultSec.querySelector('.rows');
    if (!box) return;

    if (!list.length && !online.length) {
      var state = remoteError && remoteQuery === q ? '在线搜索暂时不可用，检查网络后继续搜；' : '';
      box.innerHTML = '<div class="ml-empty" style="padding:0 16px">' + state + '没找到「' + esc(q) + '」' +
        (loading ? ' · 正在查在线食物库' : '') + '</div>';
      return;
    }

    function row(f, isOnline) {
      return '<button class="row" type="button" data-pick="' + esc(f.id) + '"' +
        ' style="width:100%;border:0;background:none;font:inherit;text-align:left">' +
        '<span class="grow"><span class="nm">' + esc(f.nm) + '</span>' +
        '<span class="sub">每 100g · ' + P.kf(f.kcal) +
          (f.source === '自定义' ? ' · 自定义' : isOnline ? ' · Open Food Facts' : '') + '</span></span>' +
        '<span class="ms-plus"><svg class="icon" aria-hidden="true">' +
        '<use href="icons.svg#ic-tabler-plus-outline"/></svg></span></button>';
    }
    var html = list.slice(0, 20).map(function (f) { return row(f, false); }).join('') +
      online.map(function (f) { return row(f, true); }).join('');
    if (loading) html += '<div class="ml-empty" style="padding:8px 16px">正在查在线食物库…</div>';
    if (q.length >= 2 && remoteQuery === q && remoteTotal > online.length) {
      html += '<button class="row" type="button" data-more-online="1" style="width:100%;border:0;' +
        'background:none;font:inherit;text-align:center;justify-content:center;min-height:48px">' +
        '加载更多在线结果（' + online.length + '/' + remoteTotal + '）</button>';
    }
    box.innerHTML = html;
  }

  function abortRemote() {
    if (remoteAbort) { try { remoteAbort.abort(); } catch (e) {} remoteAbort = null; }
  }

  function startRemotePage(q, seq, page) {
    if (seq !== searchSeq) return;
    remoteLoading = true;
    paintResults();
    var ctrl = window.AbortController ? new AbortController() : null;
    remoteAbort = ctrl;
    D.searchFoodOnline(q, page, ctrl ? ctrl.signal : undefined).then(function (res) {
      if (seq !== searchSeq) return;
      remoteLoading = false;
      remoteAbort = null;
      var foods = res && res.foods ? res.foods : [];
      if (page <= 1) {
        remoteFoods = foods;
      } else {
        var seen = {};
        remoteFoods.forEach(function (f) { seen[f.id] = 1; });
        foods.forEach(function (f) { if (!seen[f.id]) { seen[f.id] = 1; remoteFoods.push(f); } });
      }
      remotePage = page;
      remoteTotal = Number(res && res.total) || remoteFoods.length;
      remoteError = '';
      if (D.searchCachePut) D.searchCachePut(q, remoteFoods, remoteTotal);
      paintResults();
    }).catch(function (err) {
      if (seq !== searchSeq) return;
      remoteLoading = false;
      remoteAbort = null;
      if (err && err.name === 'AbortError') return;
      if (err && err.status === 429) remoteBackoffUntil = Date.now() + 3000;
      remoteError = '在线搜索暂时不可用';
      paintResults();
      if (window.console && console.warn) console.warn('Open Food Facts search failed:', err);
    });
  }

  function scheduleOnlineSearch() {
    clearTimeout(remoteTimer);
    abortRemote();
    var q = input ? input.value.trim() : '';
    remoteFoods = [];
    remoteQuery = q;
    remoteError = '';
    remotePage = 0;
    remoteTotal = 0;
    remoteLoading = false;
    var seq = ++searchSeq;
    if (q.length < 2) { paintResults(); return; }

    var cached = D.searchCacheGet ? D.searchCacheGet(q) : null;
    if (cached && cached.foods && cached.foods.length) {
      remoteFoods = cached.foods;
      remoteTotal = cached.total || cached.foods.length;
      remotePage = 1;
      paintResults();
      return;
    }

    remoteLoading = true;
    paintResults();
    var wait = Math.max(250, remoteBackoffUntil - Date.now());
    remoteTimer = setTimeout(function () { startRemotePage(q, seq, 1); }, wait);
  }

  /* ---------- 份量卡片 ---------- */
  function paintPortion() {
    if (!portion) return;

    if (!curFood) {
      portion.hidden = true;
      portion.removeAttribute('data-open');
      return;
    }
    portion.hidden = false;
    portion.setAttribute('data-open', 'true');

    var f = curFood;
    var h3 = portion.querySelector('h3');
    var sub = portion.querySelector('.ms-portion-head span');
    if (h3) h3.textContent = f.nm;
    if (sub) sub.textContent = '每 100g · ' + P.kf(f.kcal);

    var ratios = [100, 150, 200, f.g || 100];
    var seen = {};
    var chipsHtml = ratios.filter(function (g0) {
      if (seen[g0]) return false;
      seen[g0] = 1;
      return true;
    }).map(function (g0) {
      return '<button class="chip" type="button" data-g="' + g0 + '" aria-selected="' +
        (g0 === curGrams ? 'true' : 'false') + '">' + g0 + ' g</button>';
    }).join('');
    chipsHtml += '<button class="chip" type="button" data-g="custom" aria-selected="false">自定义</button>';

    var chipBox = portion.querySelector('.chips');
    if (chipBox) chipBox.innerHTML = chipsHtml;

    var it = D.mkItem(f, curGrams);
    var dl = portion.querySelector('.macro-grid');
    if (dl) {
      dl.innerHTML =
        '<div><dt>蛋白质</dt><dd class="num">' + it.p + '<small> g</small></dd></div>' +
        '<div><dt>碳水</dt><dd class="num">' + it.c + '<small> g</small></dd></div>' +
        '<div><dt>脂肪</dt><dd class="num">' + it.f + '<small> g</small></dd></div>';
    }

    var cta = portion.querySelector('.cta');
    if (cta) {
      cta.textContent = '加入 · ' + P.kf(it.kcal);
      cta.setAttribute('data-add', '1');
      /* 中和设计稿静态 href，避免导航层把它当普通链接跳走（丢 date/grp） */
      cta.setAttribute('href', 'javascript:void 0');
    }
  }

  /* ---------- 事件 ---------- */
  if (chips) {
    chips.addEventListener('click', function (e) {
      var b = e.target.closest('[data-cat]');
      if (!b) return;
      curCat = b.dataset.cat;
      paintChips();
      scheduleOnlineSearch();
    });
  }

  if (input) {
    var t = null;
    input.addEventListener('input', function () {
      clearTimeout(t);
      paintResults();
      t = setTimeout(function () {
        scheduleOnlineSearch();
      }, 250);
    });
  }

  document.addEventListener('click', function (e) {
    /* 点罩层 / 取消 → 关闭份量窗口 */
    if (e.target.closest('[data-portion-close]')) {
      curFood = null;
      paintPortion();
      return;
    }

    /* 在线结果「加载更多」 */
    var more = e.target.closest('[data-more-online]');
    if (more) {
      if (remoteLoading) return;
      var qNow = input ? input.value.trim() : '';
      if (qNow.length >= 2 && remoteQuery === qNow) startRemotePage(qNow, searchSeq, remotePage + 1);
      return;
    }

    /* 点搜索结果 → 选中，滚到份量卡 */
    var pick = e.target.closest('[data-pick]');
    if (pick) {
      curFood = D.food(pick.dataset.pick);
      curGrams = curFood.g || 100;
      paintPortion();
      if (input) input.blur();
      return;
    }

    /* 点最近记录 → 直接用上次的份量加进篮子 */
    var quick = e.target.closest('[data-quick]');
    if (quick) {
      var f = D.food(quick.dataset.quick);
      var g0 = Number(quick.dataset.g) || f.g || 100;
      pushBasket(D.mkItem(f, g0));
      return;
    }

    /* 份量 chip */
    var chip = e.target.closest('.ms-portion .chip[data-g]');
    if (chip) {
      var g = chip.dataset.g;
      if (g === 'custom') {
        var v = prompt('输入克数', String(curGrams));
        var n = Number(v);
        if (!n || n <= 0 || n > 3000) return;
        curGrams = Math.round(n);
      } else {
        curGrams = Number(g);
      }
      paintPortion();
      return;
    }

    /* 加入 */
    var add = e.target.closest('.ms-portion .cta');
    if (add && curFood) {
      e.preventDefault();
      pushBasket(D.mkItem(curFood, curGrams));
    }
  });

  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape' && curFood) { curFood = null; paintPortion(); }
  });

  /* ---------- 首次渲染 ----------
   * 单个 paint 抛错不能拖垮整页（否则残留设计稿静态假链接，点了只会乱跳）。 */
  [paintChips, paintRecent, paintResults, paintPortion].forEach(function (fn) {
    try { fn(); } catch (e) {
      try { console.error('meal-search init paint failed:', e); } catch (e2) {}
    }
  });
})();

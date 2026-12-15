/* 记录一餐（meal-add.html）
 *
 * 这一页是「确认台」：
 *   - 从搜索页加入的食物先进暂存篮（sl.basket.v1）
 *   - 这里调份量、看合计、看还能吃多少，确认后才写进当天记录
 *   - ?edit=<id>&date= 进来则是编辑已有记录
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var K_BASKET = 'sl.basket.v1';

  var qs = new URLSearchParams(location.search);
  var k = qs.get('date') || D.today();
  var grp = qs.get('grp') || D.guessGrp();
  var editId = qs.get('edit') || '';

  var seg = document.querySelector('.ma-seg');
  var shot = document.querySelector('.ma-shot');
  var pic = document.querySelector('.ma-pic');
  var album = document.querySelector('.ma-album');
  var group = document.querySelector('.ma-group');
  var hint = document.querySelector('.ma-hint');
  var cta = document.querySelector('.mp-actionbar .cta');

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
  function toast(msg) {
    if (window.toast) return window.toast(msg);
    var el = document.createElement('div');
    el.textContent = msg;
    el.style.cssText = 'position:fixed;left:50%;bottom:120px;transform:translateX(-50%);z-index:999;' +
      'padding:10px 18px;border-radius:999px;background:#18181B;color:#fff;font-size:13px;' +
      'max-width:80%;text-align:center;line-height:1.5';
    document.body.appendChild(el);
    setTimeout(function () { el.remove(); }, 1800);
  }

  /* ---------- 暂存篮 ---------- */
  function readBasket() {
    var b = null;
    try { b = JSON.parse(localStorage.getItem(K_BASKET) || 'null'); } catch (e) {}
    if (!b || !Array.isArray(b.items)) b = { grp: grp, date: k, items: [], id: '', photo: '' };
    if (b.date !== k) b = { grp: grp, date: k, items: [], id: '', photo: '' };
    if (!b.photo) b.photo = '';
    return b;
  }
  function saveBasket(b) {
    try { localStorage.setItem(K_BASKET, JSON.stringify(b)); } catch (e) {}
  }
  function clearBasket() {
    try { localStorage.removeItem(K_BASKET); } catch (e) {}
  }

  var basket;

  /* 编辑已有记录：把它灌进篮子 */
  if (editId) {
    var rec = D.mealById(editId, k);
    if (rec) {
      basket = { grp: rec.grp, date: k, id: rec.id, time: rec.time, items: (rec.items || []).slice(), photo: rec.photo || '' };
      grp = rec.grp;
      saveBasket(basket);
    }
  }
  if (!basket) basket = readBasket();
  if (qs.get('grp')) basket.grp = grp;

  /* ---------- 渲染 ---------- */
  function paint() {
    var total = D.itemSum(basket.items);
    var goal = D.goal();
    var sum = D.daySum(k);
    /* 编辑时当天合计里已经包含了这条，先扣掉再算剩余 */
    var used = sum.total.kcal - (editId ? (D.mealById(editId, k) || {}).kcal || 0 : 0);
    var leftToday = Math.max(0, goal.kcal - used);
    var after = Math.max(0, leftToday - total.kcal);

    /* 餐次标题 */
    var h2 = group && group.querySelector('h2');
    if (h2) h2.textContent = D.grpName(basket.grp) + ' · ' + (basket.items.length || 0) + ' 项';

    var rows = group && group.querySelector('.rows');
    if (rows) {
      var head = '';
      if (!basket.items.length) {
        head = '<a class="ml-empty" href="meal-search.html?grp=' + basket.grp + '&date=' + k + '"' +
          ' style="display:flex;align-items:center;gap:10px;width:100%;min-height:56px;' +
          'padding:0 16px;text-decoration:none;color:var(--color-muted);font-size:var(--text-md)">' +
          '还没加食物，去搜索添加' +
          '<span style="margin-left:auto"><svg class="icon" style="width:18px;height:18px" aria-hidden="true">' +
          '<use href="icons.svg#ic-tabler-chevron-right-outline"/></svg></span></a>';
      } else {
        head = basket.items.map(function (it, i) {
          return '<div class="ma-food">' +
            '<span class="grow"><span class="nm">' + esc(it.nm) + '</span>' +
            '<span class="sub">' + it.g + ' g · ' + P.kf(it.kcal) + '</span></span>' +
            '<span class="ma-step">' +
            '<button type="button" data-step="-1" data-i="' + i + '" aria-label="减少' + esc(it.nm) + '份量">' +
            '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-minus-outline"/></svg></button>' +
            '<span class="ma-qty num">' + it.g + ' g</span>' +
            '<button type="button" data-step="1" data-i="' + i + '" aria-label="增加' + esc(it.nm) + '份量">' +
            '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-plus-outline"/></svg></button>' +
            '</span></div>';
        }).join('');
      }
      rows.innerHTML = head +
        '<div class="ma-total"><span>合计</span><b class="num">' + P.k(total.kcal) +
        '<small>' + P.ku() + '</small></b></div>';
    }

    if (hint) {
      hint.innerHTML = '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-activity-outline"/></svg>' +
        '今天还能吃 <b>' + P.kf(leftToday) + '</b>' +
        (total.kcal ? '，这餐记完还剩 ' + P.kf(after) : '');
    }

    if (cta) {
      if (basket.items.length) {
        cta.textContent = (editId ? '保存修改 ' : '确认记录 ') + P.kf(total.kcal);
        cta.setAttribute('href', 'javascript:void 0');
        cta.removeAttribute('aria-disabled');
      } else {
        cta.textContent = '还没加食物';
        cta.setAttribute('aria-disabled', 'true');
        cta.style.opacity = '.5';
      }
    }

    /* 餐次可改：点头部的 h2 循环切换 */
    if (h2) {
      h2.style.cursor = 'pointer';
      h2.title = '点一下换餐次';
    }

    paintPhoto();
  }

  /* ---------- 餐照 ---------- */
  var PH = window.SLPH;
  var photoName = basket.photo || '';
  var photoUrl = '';

  function paintPhoto() {
    if (!pic) return;
    if (!photoName) {
      pic.hidden = true;
      if (shot) shot.hidden = false;
      return;
    }
    if (shot) shot.hidden = true;
    pic.hidden = false;
    var img = pic.querySelector('img');
    if (!img) return;
    if (photoUrl) { img.src = photoUrl; return; }
    if (!PH) return;
    PH.url(photoName).then(function (u) {
      photoUrl = u || '';
      if (photoUrl) img.src = photoUrl;
      else { photoName = ''; basket.photo = ''; paintPhoto(); }
    });
  }

  /* 换照片：旧的那张顺手删掉，免得私有目录越存越多 */
  function setPhoto(name) {
    if (!name) return;
    var old = photoName;
    photoName = name;
    photoUrl = '';
    basket.photo = name;
    saveBasket(basket);
    if (old && old !== name && PH) PH.remove(old);
    paintPhoto();
    if (window.SL && SL.haptic) SL.haptic('LIGHT');
  }

  function clearPhoto() {
    var old = photoName;
    photoName = '';
    photoUrl = '';
    basket.photo = '';
    saveBasket(basket);
    if (old && PH) PH.remove(old);
    paintPhoto();
    toast('照片已删除');
  }

  /* ---------- 交互 ---------- */
  if (group) {
    group.addEventListener('click', function (e) {
      var step = e.target.closest('[data-step]');
      if (step) {
        var i = Number(step.dataset.i);
        var dir = Number(step.dataset.step);
        var it = basket.items[i];
        if (!it) return;
        var f = D.food(it.fid);
        var g = Math.max(5, Math.round(it.g) + dir * 25);
        if (g > 3000) g = 3000;
        var next = D.mkItem(f, g);
        /* 保留原 id 位置，只换份量 */
        basket.items[i] = next;
        saveBasket(basket);
        if (window.SL && SL.haptic) SL.haptic('LIGHT');
        paint();
        return;
      }

      var h2 = e.target.closest('.ma-group-head h2');
      if (h2) {
        var order = ['breakfast', 'lunch', 'snack', 'dinner'];
        var at = order.indexOf(basket.grp);
        basket.grp = order[(at + 1) % order.length];
        saveBasket(basket);
        paint();
      }
    });

    /* 长按食物行删除 */
    var pressTimer = null;
    group.addEventListener('pointerdown', function (e) {
      var row = e.target.closest('.ma-food');
      if (!row) return;
      pressTimer = setTimeout(function () {
        var i = Array.prototype.indexOf.call(group.querySelectorAll('.ma-food'), row);
        if (i < 0) return;
        var nm = basket.items[i] ? basket.items[i].nm : '';
        basket.items.splice(i, 1);
        saveBasket(basket);
        paint();
        toast('已移除 ' + nm);
      }, 620);
    });
    ['pointerup', 'pointercancel', 'pointermove'].forEach(function (ev) {
      group.addEventListener(ev, function () { clearTimeout(pressTimer); });
    });
  }

  /* 确认 */
  if (cta) {
    cta.addEventListener('click', function (e) {
      e.preventDefault();
      if (!basket.items.length) { toast('先加一个食物'); return; }

      var total = D.itemSum(basket.items);
      D.addMeal({
        id: basket.id || undefined,
        grp: basket.grp,
        time: basket.time || D.nowHM(),
        items: basket.items,
        photo: photoName || '',
        date: k
      }, k);

      clearBasket();
      if (window.SL && SL.haptic) SL.haptic('MEDIUM');
      if (window.SLN && SLN.native) SLN.sync();
      /* 记录一餐是本流程终点：把 meal-log 之后的所有中间页从栈里清掉，
       * 返回时一步回到饮食记录，不再退回到搜索/加餐那些页 */
      if (window.SLNav) window.SLNav.backTo('meal-log.html', 'meal-log.html?date=' + k);
      else location.replace('meal-log.html?date=' + k);
    });
  }

  /* 分段：拍照 / 搜索 / 常吃 */
  if (seg) {
    seg.addEventListener('click', function (e) {
      var b = e.target.closest('button');
      if (!b) return;
      var label = b.textContent.trim();
      if (label === '拍照') {
        if (!PH) { toast('拍照没准备好，先重开一下'); return; }
        PH.shot().then(function (name) {
          if (name) setPhoto(name);
          else toast(PH.native() ? '没拍成，再试一次' : '浏览器里拍照要装到手机上');
        });
        return;
      }
      var to = 'meal-search.html?grp=' + basket.grp + '&date=' + k +
        (label === '常吃' ? '&cat=常吃' : '');
      if (window.SLNav) window.SLNav.go(to); else location.replace(to);
    });
  }

  /* 拍一张 */
  if (shot) {
    var take = shot.querySelector('.ma-take');
    if (take) {
      take.addEventListener('click', function () {
        if (!PH) { toast('拍照没准备好，先重开一下'); return; }
        take.disabled = true;
        PH.shot().then(function (name) {
          take.disabled = false;
          if (name) setPhoto(name);
          else toast(PH.native() ? '没拍成，再试一次' : '浏览器里拍照要装到手机上');
        });
      });
    }
  }

  /* 从相册选 */
  if (album) {
    var a = album.querySelector('button, a');
    if (a) {
      a.addEventListener('click', function (e) {
        e.preventDefault();
        if (!PH) { toast('选图没准备好，先重开一下'); return; }
        PH.album().then(function (name) {
          if (name) setPhoto(name);
          else toast(PH.native() ? '没选图' : '浏览器里选图要装到手机上');
        });
      });
    }
  }

  /* 删照片 */
  if (pic) {
    var del = pic.querySelector('.ma-pic-del');
    if (del) del.addEventListener('click', clearPhoto);
  }

  paint();
})();

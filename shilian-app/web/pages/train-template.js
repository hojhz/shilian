/* 计划库（train-template.html）
 *
 * 设计稿里 5 张模板卡的「套用」全是死链（都指向 train-plan.html），点了不会换计划。
 * 这里把 PLAN.TPL 的真实数据接上去：
 *   - 「使用中」标记按当前计划实际内容判断，不是写死的
 *   - 点「套用」→ 写进 sl_plan_draft_v1 → 回训练计划页
 *   - 卡片上补每个模板的真实动作数/组数/时长
 */
(function () {
  'use strict';

  var P = window.PLAN;
  if (!P) return;

  var $ = function (id) { return document.getElementById(id); };

  /* 模板卡在页面上的顺序 = PLAN.TPL 的顺序（构建时也是这个顺序） */
  var items = document.querySelectorAll('.tpl-item');

  function exCount(t) {
    return t.days.reduce(function (s, d) { return s + d.ex.length; }, 0);
  }
  function setCount(t) {
    return t.days.reduce(function (s, d) {
      return s + d.ex.reduce(function (a, e) { return a + e.sets; }, 0);
    }, 0);
  }
  function minutes(t) {
    var m = 0;
    t.days.forEach(function (d) { m += P.minutes(d); });
    return Math.round(m / t.days.length);
  }

  function paint() {
    var cur = P.load();

    items.forEach(function (art, i) {
      var t = P.TPL[i];
      if (!t) return;

      var apply = art.querySelector('.tpl-apply');
      var meta = art.querySelector('.tpl-meta');

      /* 真实统计覆盖设计稿里的手写数字 */
      if (meta) {
        meta.innerHTML = '<span>每周 ' + t.days.length + ' 练</span>' +
          '<span>每次约 ' + minutes(t) + ' 分</span>' +
          '<span>每周 ' + setCount(t) + ' 组</span>';
      }

      if (!apply) return;

      var on = P.isUsing(t.id);
      apply.setAttribute('aria-disabled', on ? 'true' : 'false');
      apply.setAttribute('href', on ? 'javascript:void 0' : 'javascript:void 0');
      apply.innerHTML = on
        ? '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-check-outline"/></svg>使用中'
        : '套用';
      art.classList.toggle('is-on', on);

      if (on) return;

      apply.addEventListener('click', function (ev) {
        ev.preventDefault();
        if (apply.dataset.busy === '1') return;
        apply.dataset.busy = '1';
        apply.textContent = '套用中…';

        var d = P.apply(t.id);
        if (!d) {
          apply.textContent = '套用';
          apply.dataset.busy = '0';
          return;
        }
        if (window.SL && SL.haptic) SL.haptic('MEDIUM');
        if (window.toast) toast('已套用「' + d.nm + '」');
        setTimeout(function () {
          if (window.SLNav) window.SLNav.backTo('train-plan.html'); else location.replace('train-plan.html');
        }, 320);
      });
    });

    /* 自定义计划卡：显示当前真实计划 */
    var planned = cur.days.reduce(function (s, d) { return s + d.ex.length; }, 0);
    var nmEl = $('tplCustomNm');
    var subEl = $('tplCustomSub');
    if (planned && nmEl) nmEl.textContent = '自定义计划 · ' + cur.nm;
    if (planned && subEl) {
      subEl.textContent = '每周 ' + cur.days.length + ' 天 · ' + planned +
        ' 个动作 · ' + setCount(cur) + ' 组 · 点开继续改';
    }
  }

  paint();
})();

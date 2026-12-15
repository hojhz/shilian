/* 真机验证脚本（在 CDP 里执行，返回 JSON 字符串）
 * 走两轮「搜索→选食物→加入→确认」，检查第二轮是否仍然正常。 */
(function () {
  function $(sel) { return document.querySelector(sel); }
  function $all(sel) { return Array.from(document.querySelectorAll(sel)); }
  function nav(url, wait) {
    window.SLNav.go(url);
    return new Promise(function (r) { setTimeout(r, wait || 900); });
  }
  function click(sel) {
    var el = $(sel);
    if (el) { el.click(); return true; }
    return false;
  }
  function clickText(sel, text) {
    var el = $all(sel).find(function (b) { return (b.textContent || '').trim().indexOf(text) >= 0; });
    if (el) { el.click(); return true; }
    return false;
  }
  function snapshot(tag) {
    return {
      tag: tag,
      url: location.pathname.split('/').pop() + location.search,
      stackLen: window.SLNav.stack().length,
      stack: window.SLNav.stack(),
      basket: localStorage.getItem('sl.basket.v1'),
      pickCount: $all('[data-pick]').length,
      recentCount: $all('[data-quick]').length
    };
  }

  return (async function () {
    var out = [];
    /* 先清数据，从头开始 */
    localStorage.removeItem('sl.meal.v1');
    localStorage.removeItem('sl.basket.v1');
    window.SLNav.clear();
    await nav('meal-log.html');
    out.push(snapshot('meal-log 起始'));

    for (var round = 1; round <= 2; round++) {
      await nav('meal-add.html?grp=lunch&date=2026-12-15');
      clickText('button', '搜索食物');
      await new Promise(function (r) { setTimeout(r, 1000); });
      var s = snapshot('第' + round + '轮 搜索页');
      out.push(s);

      /* 选第一个食物并加入 */
      var pick = $('[data-pick]');
      if (pick) pick.click();
      await new Promise(function (r) { setTimeout(r, 200); });
      var cta = $('.ms-portion .cta');
      if (cta) cta.click();
      await new Promise(function (r) { setTimeout(r, 900); });
      var s2 = snapshot('第' + round + '轮 加入后');
      out.push(s2);

      /* 确认记录 */
      var confirm = $('.mp-actionbar .cta') || $all('.cta').find(function (c) { return (c.textContent || '').indexOf('确认记录') >= 0; });
      if (confirm) confirm.click();
      await new Promise(function (r) { setTimeout(r, 1000); });
      var s3 = snapshot('第' + round + '轮 确认后');
      s3.mealDays = Object.keys(JSON.parse(localStorage.getItem('sl.meal.v1') || '{}')).length;
      out.push(s3);
      await nav('meal-log.html');
    }
    return JSON.stringify(out, null, 1);
  })();
})()

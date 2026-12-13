/* 关于（about.html）
 *
 * 设计稿是给小程序写的：版本 0.1.0、公众号二维码、微信身份。
 * 自用安卓版把公众号那块换成「数据在哪 / 怎么备份」，版本推到 0.2.0。
 */
(function () {
  'use strict';

  var VER = window.SL_VER || '0.0.0';
  var D = window.SLD;

  /* ---------- 版本号 ---------- */
  var heroP = document.querySelector('.ab-hero p');
  if (heroP) heroP.innerHTML = '版本 <b>' + VER + '</b> · 本地版';

  var verRow = document.querySelector('.ab-ver');
  if (verRow) {
    var nm = verRow.querySelector('.nm');
    var sub = verRow.querySelector('.sub');
    var val = verRow.querySelector('.val');
    if (nm) nm.textContent = '当前版本';
    if (sub) sub.textContent = '本地版';
    if (val) val.innerHTML = VER + ' <span class="ab-tag">最新</span>';
  }

  var logRow = document.querySelector('.ab-ver + a.row .sub');
  if (logRow) logRow.textContent = VER;

  var tag = document.querySelector('.ab-ver-tag');
  if (tag) tag.textContent = VER;

  /* 检查更新：本地版没有服务器，改成实话 */
  var updSub = document.querySelector('.ab-static .sub');
  if (updSub) updSub.textContent = '本地版';

  /* ---------- 更新日志 ---------- */
  var log = document.querySelector('.ab-log');
  if (log) {
    var meals = D ? Object.keys(D.allMeals()).length : 0;
    var w = D ? D.weights().length : 0;
    log.innerHTML =
      '<div class="ab-log-h"><b>' + VER + '</b><span>本地版 · ' +
      new Date().getFullYear() + ' 年 ' + (new Date().getMonth() + 1) + ' 月</span></div>' +
      '<ul>' +
      '<li>新增：在线动作库（free-exercise-db，按「胸/背/腿/肩/手臂/核心」筛选，可刷新缓存）</li>' +
      '<li>新增：自定义食物，自己填热量与三大营养素，直接进搜索池</li>' +
      '<li>新增：记录一餐可拍照留档，照片存本机应用目录</li>' +
      '<li>新增：食物搜索接入 Open Food Facts 在线库，本地没有的也能查到</li>' +
      '<li>新增：CSV 导出（Excel 直接开）与 JSON 整库备份/恢复</li>' +
      '<li>新增：目标设置按基础代谢算每日建议摄入</li>' +
      '<li>新增：训练计划按真实日历排，训练页记组数/重量并自动算消耗</li>' +
      '<li>数据全部存在手机本地；提醒走系统本地通知</li>' +
      '<li>当前本机：' + meals + ' 天饮食记录 · ' + w + ' 条体重记录</li>' +
      '</ul>' +
      '<p class="ab-log-note">数据结构若有调整，恢复备份会自动兼容旧格式。</p>';
  }

  /* ---------- 公众号 → 数据在哪 ---------- */
  var mp = document.querySelector('.ab-mp');
  if (mp) {
    var card = mp.closest('section') || mp;
    card.innerHTML =
      '<div class="ab-mp-head">' +
      '<span class="ab-logo"><svg class="icon" aria-hidden="true">' +
      '<use href="icons.svg#ic-tabler-database-outline"/></svg></span>' +
      '<span class="grow"><span class="nm">数据存在哪</span>' +
      '<span class="sub">本机应用私有目录 · store.json</span></span>' +
      '<span class="ab-tag">本地</span>' +
      '</div>' +
      '<div class="ab-qr" style="display:block">' +
      '<p style="margin:0 0 8px">食物营养搜索使用 Open Food Facts 开放数据库；饮食、训练与个人记录仍保存在本机。</p>' +
      '<span>数据来源：<a href="https://world.openfoodfacts.org/" target="_blank" rel="noopener">Open Food Facts</a> · ' +
      '<a href="https://opendatacommons.org/licenses/odbl/1-0/" target="_blank" rel="noopener">ODbL 许可</a></span>' +
      '</div>';
  }

  /* 章节标题 */
  document.querySelectorAll('.sec h2').forEach(function (h) {
    if (h.textContent.trim() === '公众号') h.textContent = '数据';
  });

  /* ---------- 隐私/协议：本地版没有账号注销 ---------- */
  var delRow = document.querySelector('a.row[href="privacy.html#delete"] .nm');
  if (delRow) delRow.textContent = '删除全部数据';

  /* ---------- 页脚 ---------- */
  var foot = document.querySelector('.ab-foot');
  if (foot) {
    foot.innerHTML = '食练 ' + VER + ' · 本地版<br>' +
      '<a href="privacy.html">隐私条款</a> · <a href="privacy.html#terms">用户协议</a>';
  }
})();

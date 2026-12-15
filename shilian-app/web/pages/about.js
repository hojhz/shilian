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

  /* ---------- 检查更新（GitHub Releases） ---------- */
  var updRow = document.getElementById('abUpdate');
  if (updRow && window.SLU) {
    var updSub = document.getElementById('abUpdSub');
    var updTag = document.getElementById('abUpdTag');
    var updBusy = false;
    var updatePlugin = (function () {
      var C = window.Capacitor;
      if (!C || !C.isNativePlatform || !C.isNativePlatform()) return null;
      try {
        if (C.Plugins && C.Plugins.Update) return C.Plugins.Update;
        if (typeof C.registerPlugin === 'function') return C.registerPlugin('Update');
      } catch (e) {}
      return null;
    })();
    var updSheet = document.getElementById('abUpdSheet');
    var updVerEl = document.getElementById('abUpdVer');
    var updNoteEl = document.getElementById('abUpdNote');
    var updBarEl = document.getElementById('abUpdBar');
    var updStEl = document.getElementById('abUpdSt');
    var updGo = document.getElementById('abUpdGo');
    var updCancel = document.getElementById('abUpdCancel');
    var updTarget = null;
    var updDownloading = false;
    var updAction = null;   /* 主按钮当前动作：下载 / 去设置 / 打开浏览器 */

    if (updatePlugin && typeof updatePlugin.addListener === 'function') {
      try {
        var listenRet = updatePlugin.addListener('downloadProgress', function (p) {
          if (!updSheet || updSheet.hidden) return;
          var pct = Math.max(0, Math.min(100, Math.round((p && p.percent) || 0)));
          if (updBarEl) updBarEl.style.width = pct + '%';
          if (!updStEl || !p) return;
          if (p.phase === 'switching') {
            updStEl.textContent = '这个源太慢，正在换一个下载通道…';
          } else if (p.phase === 'downloading') {
            var src = typeof p.source === 'number' ? '（通道 ' + (p.source + 1) + '）' : '';
            if (p.total > 0) {
              updStEl.textContent = '正在下载 ' + src + ' ' + pct + '% · ' +
                (p.done / 1048576).toFixed(1) + ' / ' + (p.total / 1048576).toFixed(1) + ' MB';
            } else {
              updStEl.textContent = '正在连接下载通道 ' + src + '…';
            }
          }
        });
        if (listenRet && listenRet.catch) listenRet.catch(function () {});
      } catch (e) {}
    }

    function openUpdateSheet(s) {
      if (!updSheet) return false;
      updTarget = s;
      updSheet.hidden = false;
      if (updVerEl) updVerEl.textContent = 'v' + s.version;
      if (updNoteEl) updNoteEl.textContent = s.notes || '发现新版本，可下载覆盖安装。';
      if (updBarEl) updBarEl.style.width = '0%';
      if (updStEl) updStEl.textContent = '准备下载…';
      if (updGo) { updGo.disabled = false; updGo.textContent = '下载并安装'; }
      updAction = beginNativeUpdate;
      if (updCancel) updCancel.disabled = false;
      updDownloading = false;
      return true;
    }

    function closeUpdateSheet() {
      if (updSheet && !updDownloading) updSheet.hidden = true;
    }

    function beginNativeUpdate() {
      if (!updTarget || updDownloading || !updatePlugin) return;
      var s = updTarget;
      updDownloading = true;
      if (updGo) updGo.disabled = true;
      if (updCancel) updCancel.disabled = true;
      if (updStEl) updStEl.textContent = '检查安装权限…';

      function startDownload() {
        if (updStEl) updStEl.textContent = '正在下载…';
        if (updBarEl) updBarEl.style.width = '0%';
        Promise.resolve(updatePlugin.downloadAndInstall({
          url: s.url,
          sha256: s.digest || '',
          version: s.version,
          filename: 'shilian-' + s.version + '-release.apk'
        })).then(function () {
          updDownloading = false;
          if (updGo) { updGo.disabled = false; updGo.textContent = '重新打开安装器'; }
          if (updCancel) updCancel.disabled = false;
          if (updStEl) updStEl.textContent = '已打开系统安装器，请点「安装」';
        }).catch(function (err) {
          updDownloading = false;
          if (updCancel) updCancel.disabled = false;
          var msg = (err && (err.message || err.code)) || '未知错误';
          if (msg.indexOf('NEED_INSTALL_PERMISSION') >= 0 || (err && err.code === 'NEED_INSTALL_PERMISSION')) {
            if (updGo) { updGo.disabled = false; updGo.textContent = '去设置'; }
            updAction = function () { try { updatePlugin.openInstallSettings(); } catch (e2) {} };
            if (updStEl) updStEl.textContent = '需要允许「安装未知应用」，开一次以后就不用管了';
          } else {
            /* 全部下载通道失败：给浏览器下载兜底，别让用户卡死 */
            if (updGo) { updGo.disabled = false; updGo.textContent = '用浏览器打开下载页'; }
            updAction = function () { if (s.releaseUrl) location.href = s.releaseUrl; };
            if (updStEl) updStEl.textContent = '下载通道都不通，可在浏览器里打开下载页手动安装';
          }
        });
      }

      if (typeof updatePlugin.checkInstallPermission === 'function') {
        Promise.resolve(updatePlugin.checkInstallPermission()).then(function (r) {
          if (!r || !r.granted) {
            updDownloading = false;
            if (updGo) { updGo.disabled = false; updGo.textContent = '去设置'; }
            updAction = function () { try { updatePlugin.openInstallSettings(); } catch (e) {} };
            if (updCancel) updCancel.disabled = false;
            if (updStEl) updStEl.textContent = '先允许「安装未知应用」，开一次以后就不用管了';
            try { updatePlugin.openInstallSettings(); } catch (e) {}
            return;
          }
          startDownload();
        }).catch(startDownload);
      } else {
        startDownload();
      }
    }

    if (updGo) updGo.addEventListener('click', function () { if (updAction) updAction(); });
    if (updCancel) updCancel.addEventListener('click', closeUpdateSheet);
    if (updSheet) {
      updSheet.addEventListener('click', function (e) {
        if (e.target && e.target.getAttribute && e.target.getAttribute('data-upd-close') !== null) closeUpdateSheet();
      });
      document.addEventListener('keydown', function (e) {
        if (e.key === 'Escape') closeUpdateSheet();
      });
    }

    function paintUpdate(s) {
      updRow.__slu = s || null;
      updRow.removeAttribute('aria-busy');
      if (updTag) {
        updTag.className = 'ab-ok' +
          (s.status === 'update' ? ' is-update' : s.status === 'error' ? ' is-error' : '');
      }
      if (s.status === 'update') {
        updRow.href = s.url;
        updRow.title = s.notes || ('新版本 ' + s.version);
        if (updSub) updSub.textContent = s.version + ' · ' + (s.sizeText || '') + ' · 点此下载';
        if (updTag) updTag.textContent = '可更新';
      } else if (s.status === 'latest') {
        updRow.href = window.SLU.releases;
        updRow.removeAttribute('title');
        if (updSub) updSub.textContent = '已是最新版本';
        if (updTag) updTag.textContent = '最新';
      } else {
        updRow.href = window.SLU.releases;
        if (updSub) updSub.textContent = '检查失败 · 点此重试';
        if (updTag) updTag.textContent = '重试';
      }
    }

    function runUpdate(force) {
      if (updBusy) return;
      updBusy = true;
      updRow.setAttribute('aria-busy', 'true');
      if (updSub) updSub.textContent = '正在检查…';
      if (updTag) {
        updTag.className = 'ab-ok';
        updTag.textContent = '检查中';
      }
      window.SLU.check(!!force).then(function (s) {
        updBusy = false;
        paintUpdate(s);
      }).catch(function () {
        updBusy = false;
        paintUpdate({ status: 'error' });
      });
    }

    updRow.addEventListener('click', function (e) {
      var s = updRow.__slu;
      if (updRow.getAttribute('aria-busy') === 'true') {
        e.preventDefault();
        return;
      }
      if (s && s.status === 'error') {
        e.preventDefault();
        runUpdate(true);
        return;
      }
      if (s && s.status === 'update' && updatePlugin && updSheet) {
        e.preventDefault();
        openUpdateSheet(s);
      }
    });

    runUpdate(false);
  }

  /* ---------- 更新日志 ---------- */
  var log = document.querySelector('.ab-log');
  if (log) {
    var meals = D ? Object.keys(D.allMeals()).length : 0;
    var w = D ? D.weights().length : 0;

    function esc(s) {
      return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
        return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
      });
    }

    /* 更新内容来自 sl-changelog.js（大白话，最近 5 个版本），不再写死在页面里。
     * 每版一句「版本 · 日期」小标题 + 几条变化；没有数据源时用当前版本兜底，
     * 页面不会空着。 */
    var changes = (window.SL_CHANGELOG && Array.isArray(window.SL_CHANGELOG))
      ? window.SL_CHANGELOG.slice(0, 5) : [];
    if (!changes.length) {
      changes = [{ v: VER, d: '', items: ['这版主要是让用起来更顺手，数据都还存在你手机本地'] }];
    }

    var html = '';
    changes.forEach(function (c, i) {
      var label = c.v || VER;
      var date = c.d || (i === 0 ? (new Date().getFullYear() + ' 年 ' + (new Date().getMonth() + 1) + ' 月') : '');
      html += '<div class="ab-log-h"><b>' + esc(label) + '</b>' +
        (date ? '<span>' + esc(date) + '</span>' : '') + '</div><ul>';
      var items = Array.isArray(c.items) ? c.items : [];
      items.forEach(function (t) { html += '<li>' + esc(t) + '</li>'; });
      html += '</ul>';
    });
    html += '<p class="ab-log-note">当前本机：' + meals + ' 天饮食记录 · ' + w +
      ' 条体重记录。数据都存在手机本地，恢复备份会自动兼容旧格式。</p>';
    log.innerHTML = html;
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

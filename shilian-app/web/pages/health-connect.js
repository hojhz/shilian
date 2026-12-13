/* 健康数据（health-connect.html）
 * 把 Health Connect 的授权、同步、开关接到界面上。
 * 只有原生（Capacitor）环境才有真插件；浏览器里展示「不可用」并禁用按钮。
 */
(function () {
  'use strict';

  var H = window.SLH;
  var dot = document.getElementById('hcDot');
  var state = document.getElementById('hcState');
  var sub = document.getElementById('hcStateSub');
  var daysBox = document.getElementById('hcDays');
  var authBtn = document.getElementById('hcAuth');
  var setBtn = document.getElementById('hcSettings');
  var sw = document.getElementById('hcSwitch');
  var last = document.getElementById('hcLast');

  function setState(cls, title, msg) {
    if (dot) dot.className = 'hc-dot' + (cls ? ' ' + cls : '');
    if (state) state.textContent = title;
    if (sub) sub.textContent = msg;
  }

  function renderDays() {
    if (!daysBox) return;
    var H = window.SLH;
    var dates = H ? H.lastDays(7) : [];
    var today = dates.length ? dates[dates.length - 1] : '';
    daysBox.innerHTML = dates.map(function (d) {
      var v = H ? H.burnFor(d) : 0;
      var steps = H && H.stepsFor ? H.stepsFor(d) : 0;
      var label = d === today ? '今天' : d.slice(5).replace('-', '/');
      return '<div class="hc-day"><b>' + Math.round(v) + '</b><span>' + label +
        (steps > 0 ? ' · ' + steps + '步' : '') + '</span></div>';
    }).join('');
  }

  function renderLast() {
    if (!last) return;
    var t = localStorage.getItem('sl.hc.lastSync');
    last.textContent = t ? new Date(Number(t)).toLocaleString('zh-CN', {
      hour: '2-digit', minute: '2-digit', month: 'numeric', day: 'numeric'
    }) : '尚未同步';
  }

  function refresh() {
    renderDays();
    renderLast();
    if (!H || !H.isNative()) {
      setState('warn', '当前为浏览器模式', '打包成 APK 后可用；浏览器里只演示界面');
      if (authBtn) authBtn.disabled = true;
      if (setBtn) setBtn.disabled = true;
      return;
    }
    H.status().then(function (s) {
      if (!s.available) {
        /* 安卓 14（API 34）起 Health Connect 才内置系统；14 以下要看有没有单独装。
           区分开来说清楚，别一律叫人「去装」，装不了白折腾。 */
        var lowAndroid = s.androidSdk && s.androidSdk < 34;
        setState('warn',
          lowAndroid ? '系统版本太低' : '系统未安装 Health Connect',
          lowAndroid
            ? 'Health Connect 需安卓 14 及以上；本机安卓 ' + s.androidSdk +
              '，可到应用商店单独安装「健康服务 / Health Connect」后再试'
            : (s.reason === 'provider_update_required'
                ? '请到应用商店更新「健康服务 / Health Connect」'
                : '请先安装「健康服务 / Health Connect」'));
        return;
      }
      return H.granted().then(function (g) {
        var authed = g && (g.readSteps || g.readCalories);
        if (!authed) {
          setState('warn', '尚未授权', '点「授权并同步」允许食练读取步数');
          if (authBtn && !authBtn.disabled) authBtn.textContent = '授权并同步';
        } else {
          setState('ok', '已连接', g.readSteps ? '可读取系统步数并按体重折算消耗' : '可读取系统里的活跃热量');
          if (authBtn && !authBtn.disabled) authBtn.textContent = '再次同步';
        }
      });
    }).catch(function () {
      setState('warn', '检测失败', '请重启应用再试');
    });
  }

  if (sw) {
    sw.setAttribute('aria-checked', H && H.enabled ? 'true' : 'false');
    sw.addEventListener('click', function () {
      var next = sw.getAttribute('aria-checked') !== 'true';
      sw.setAttribute('aria-checked', next ? 'true' : 'false');
      if (H) H.setEnabled(next);
      renderDays();
    });
  }

  if (authBtn) {
    authBtn.addEventListener('click', function () {
      if (!H || !H.isNative()) return;
      authBtn.disabled = true;
      authBtn.textContent = '同步中…';
      // 已授权就直接同步，不再拉起 Health Connect 的授权页（避免点「再次同步」又弹授权）
      var grantedBefore = false;
      H.granted().then(function (g) {
        grantedBefore = !!(g && (g.readSteps || g.readCalories));
        if (grantedBefore) return true;
        return H.requestPermission().then(function (r) { return !!(r && r.granted); });
      }).then(function (ok) {
        if (!ok) {
          setState('warn', '未获得授权', '需要允许「步数 / 活动消耗」的读取权限');
          authBtn.disabled = false;
          authBtn.textContent = '授权并同步';
          return null;
        }
        return H.sync(30).then(function (n) {
          try {
            localStorage.setItem('sl.hc.lastSync', String(Date.now()));
            // 手动同步过就重置后台同步的冷却计时，免得刚回首页又跑一遍
            localStorage.setItem('sl.hc.syncAt', String(Date.now()));
          } catch (e) {}
          setState('ok', '已同步', '本次写入 ' + n + ' 天的活动数据');
          authBtn.disabled = false;
          authBtn.textContent = '再次同步';
          renderDays();
          renderLast();
        });
      }).catch(function () {
        setState('warn', '同步失败', '请稍后再试');
        authBtn.disabled = false;
        authBtn.textContent = grantedBefore ? '再次同步' : '重新授权';
      });
    });
  }

  if (setBtn) {
    setBtn.addEventListener('click', function () {
      if (H) H.openSettings();
    });
  }

  refresh();
})();

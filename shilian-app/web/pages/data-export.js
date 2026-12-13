/* 数据导出（data-export.html）
 *
 * 把设计稿里写死的假行数换成真实统计，并接上两种真导出：
 *   1. CSV —— 按勾选的类别拼一份（饮食 / 体重），走系统分享存到手机
 *   2. JSON 备份 —— 整库快照，可从文件恢复
 */
(function () {
  'use strict';

  var D = window.SLD;
  if (!D) return;

  var range = '90';

  function nf(n) { return Number(n || 0).toLocaleString('en-US'); }
  function cn(k) {
    var d = D.parseKey(k);
    return d.getFullYear() + ' 年 ' + (d.getMonth() + 1) + ' 月 ' + d.getDate() + ' 日';
  }

  /* ---------- 统计 ---------- */
  function fromKey() {
    return range === 'all' ? '0000-00-00' : D.addDays(D.today(), -(Number(range)) + 1);
  }

  /* 每个类别在当前范围下的真实行数 */
  function counts() {
    var from = fromKey();
    var all = D.allMeals();
    var mealRows = 0, dayRows = 0;

    Object.keys(all).forEach(function (k) {
      if (k < from) return;
      dayRows++;
      all[k].forEach(function (m) {
        mealRows += (m.items && m.items.length) ? m.items.length : 1;
      });
    });

    var wRows = D.weights().filter(function (w) { return w.d >= from; }).length;

    /* 围度：长表，一条记录一行 */
    var gAll = D.girthAll();
    Object.keys(gAll).forEach(function (k) {
      gAll[k].forEach(function (x) { if (x.d >= from) wRows++; });
    });

    /* 训练：一条记录 = 一组，练了几组就几行 */
    var trainRows = 0;
    if (window.SLT) {
      var sess = SLT.all();
      Object.keys(sess).forEach(function (k) {
        if (k < from) return;
        var s = sess[k];
        if (s && s.ex) trainRows += SLT.totalDone(s);
      });
    }

    return {
      meal: mealRows,
      weight: wRows,
      train: trainRows,
      daily: dayRows
    };
  }

  /* 类别 → 数据键（对应 HTML 里的 data-name） */
  var KEY = { '饮食': 'meal', '训练': 'train', '体重': 'weight', '汇总': 'daily' };

  function boxes() {
    return Array.prototype.slice.call(document.querySelectorAll('#exList input'));
  }

  function render() {
    var c = counts();

    boxes().forEach(function (cb) {
      var n = c[KEY[cb.dataset.name]] || 0;
      cb.dataset.rows = String(n);
      var li = cb.closest('.ex-li');
      var tag = li && li.querySelector('.ex-n');
      if (tag) tag.textContent = n ? nf(n) + ' 行' : '没记录';
      if (li) li.classList.toggle('is-empty', n === 0);
    });

    var total = 0, files = 0;
    boxes().forEach(function (cb) {
      if (!cb.checked) return;
      var n = Number(cb.dataset.rows) || 0;
      total += n;
      if (n > 0) files += 1;
    });

    var rowsEl = document.getElementById('exRows');
    if (rowsEl) {
      rowsEl.textContent = nf(total);
      var sib = rowsEl.nextElementSibling;
      if (sib) sib.textContent = '行 · ' + files + ' 个文件';
    }

    var sub = document.getElementById('exSub');
    if (sub) {
      var ws = D.weights();
      var earliest = ws.length ? ws[0].d : D.today();
      var mealKeys = Object.keys(D.allMeals()).sort();
      if (mealKeys.length && mealKeys[0] < earliest) earliest = mealKeys[0];
      if (range === 'all') {
        sub.textContent = cn(earliest) + ' – ' + cn(D.today()) + '（全部）';
      } else {
        sub.textContent = cn(fromKey()) + ' – ' + cn(D.today());
      }
    }

    var go = document.getElementById('exGo');
    if (go) {
      go.textContent = total ? '导出 ' + nf(total) + ' 行' : '还没有可导出的记录';
      go.disabled = total === 0;
      go.style.opacity = total === 0 ? '.4' : '1';
    }
  }

  /* ---------- 分段 ---------- */
  document.querySelectorAll('.ex-seg button').forEach(function (b) {
    b.addEventListener('click', function () {
      range = b.dataset.range;
      document.querySelectorAll('.ex-seg button').forEach(function (o) {
        o.setAttribute('aria-selected', o === b ? 'true' : 'false');
      });
      render();
    });
  });

  boxes().forEach(function (cb) { cb.addEventListener('change', render); });

  /* ---------- 真导出 ---------- */
  function picked() {
    var o = {};
    boxes().forEach(function (cb) { if (cb.checked) o[cb.dataset.name] = true; });
    return o;
  }

  function saveText(name, text, mime) {
    var CAP = window.Capacitor;
    var P = (CAP && CAP.Plugins) || {};
    var FS = P.Filesystem;

    if (!FS || !CAP.isNativePlatform || !CAP.isNativePlatform()) {
      /* 浏览器预览：直接下载 */
      var blob = new Blob([text], { type: mime || 'text/plain;charset=utf-8' });
      var a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = name;
      a.click();
      setTimeout(function () { URL.revokeObjectURL(a.href); }, 4000);
      return Promise.resolve({ name: name });
    }

    return FS.writeFile({
      path: name, data: text,
      directory: 'CACHE', encoding: 'utf8', recursive: true
    })
      .then(function () { return FS.getUri({ path: name, directory: 'CACHE' }); })
      .then(function (u) {
        if (P.Share) {
          return P.Share.share({ title: name, files: [u.uri], dialogTitle: '保存或发送' })
            .catch(function () {});
        }
      })
      .then(function () { return { name: name }; });
  }

  /* 只拼选中的段落 */
  function buildCSV(pick) {
    var from = fromKey();
    var out = [];
    var all = D.allMeals();
    var keys = Object.keys(all).sort().filter(function (k) { return k >= from; });

    if (pick['饮食']) {
      out.push(['日期', '时间', '餐次', '记录', '食物', '份量g', '热量kcal', '蛋白g', '碳水g', '脂肪g'].join(','));
      keys.forEach(function (k) {
        all[k].slice().sort(function (a, b) { return String(a.time).localeCompare(String(b.time)); })
          .forEach(function (m) {
            var its = (m.items && m.items.length) ? m.items : [null];
            its.forEach(function (it) {
              out.push([
                k, m.time, D.grpName(m.grp), m.nm,
                it ? it.nm : '', it ? it.g : '',
                it ? it.kcal : m.kcal, it ? it.p : m.p, it ? it.c : m.c, it ? it.f : m.f
              ].map(function (v) {
                var s = String(v == null ? '' : v);
                return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
              }).join(','));
            });
          });
      });
      out.push('');
    }

    if (pick['体重']) {
      out.push(['日期', '体重kg'].join(','));
      D.weights().forEach(function (w) { if (w.d >= from) out.push([w.d, w.kg].join(',')); });
      out.push('');

      /* 围度单起一段长表：四个部位不是每次一起量，横表会到处空着 */
      var gRows = [];
      D.GIRTH_PARTS.forEach(function (p) {
        D.girths(p.id).forEach(function (x) {
          if (x.d >= from) gRows.push([x.d, p.nm, x.cm].join(','));
        });
      });
      if (gRows.length) {
        out.push(['日期', '部位', '围度cm'].join(','));
        out = out.concat(gRows);
        out.push('');
      }
    }

    /* 训练：一天一段，每组一行，带目标对比 */
    if (pick['训练'] && window.SLT) {
      out.push(['日期', '训练日', '动作', '组号', '重量kg', '次数', '目标组数', '目标次数', '目标kg', '完成时间'].join(','));
      var sess = SLT.all();
      Object.keys(sess).sort().forEach(function (k) {
        if (k < from) return;
        var s = sess[k];
        if (!s || !s.ex) return;
        s.ex.forEach(function (ex) {
          var m = window.PLAN ? PLAN.ex(ex.id) : { nm: ex.id };
          ex.log.forEach(function (lg, i) {
            out.push([
              k, s.nm, m.nm, i + 1, lg.kg, lg.reps,
              ex.target.sets, ex.target.reps, ex.target.kg,
              lg.at ? new Date(lg.at).toTimeString().slice(0, 5) : ''
            ].map(function (v) {
              var t = String(v == null ? '' : v);
              return /[",\n]/.test(t) ? '"' + t.replace(/"/g, '""') + '"' : t;
            }).join(','));
          });
        });
      });
      out.push('');
    }

    if (pick['汇总']) {
      out.push(['日期', '摄入kcal', '蛋白g', '碳水g', '脂肪g', '目标kcal', '差额', '运动消耗kcal'].join(','));
      var g = D.goal();
      keys.forEach(function (k) {
        var s = D.daySum(k);
        if (!s.total.kcal) return;
        out.push([k, s.total.kcal, s.total.p, s.total.c, s.total.f, g.kcal,
          s.total.kcal - g.kcal,
          (window.SLH ? window.SLH.burnFor(k) : Number(localStorage.getItem('sl.burn.' + k) || 0))].join(','));
      });
      out.push('');
    }

    return '\ufeff' + out.join('\r\n');
  }

  var go = document.getElementById('exGo');
  if (go) {
    go.addEventListener('click', function () {
      var pick = picked();
      var stamp = D.today().replace(/-/g, '');

      go.disabled = true;
      go.textContent = '正在导出…';

      var jobs = [];

      if (pick['饮食'] || pick['体重'] || pick['汇总'] || pick['训练']) {
        jobs.push(function () {
          return saveText('食练导出-' + stamp + '.csv', buildCSV(pick), 'text/csv;charset=utf-8');
        });
      }

      /* 2) JSON 备份（勾了「训练」或全部时都给整库快照，恢复用得上） */
      jobs.push(function () {
        return window.SL.backup();
      });

      var p = Promise.resolve();
      jobs.forEach(function (j) { p = p.then(j); });
      p.then(function () {
        go.textContent = '已导出，去「文件」里看看';
        if (window.SL && SL.haptic) SL.haptic('MEDIUM');
        setTimeout(render, 2600);
      }).catch(function (e) {
        go.disabled = false;
        go.textContent = '导出失败，再试一次';
        console.warn('[export]', e);
        setTimeout(render, 2600);
      });
    });
  }

  /* ---------- 恢复入口（看得见的那一个） ----------
   * 设计稿里恢复是「长按标题 3 秒」的隐藏入口，自用版根本找不到。
   * 这里在导出列表下面补一行明摆着的「从备份恢复」，走同一个文件选择逻辑。 */
  function restoreFromFile() {
    var inp = document.createElement('input');
    inp.type = 'file';
    inp.accept = '.json,application/json';
    inp.addEventListener('change', function () {
      var f = inp.files && inp.files[0];
      if (!f) return;
      var fr = new FileReader();
      fr.onload = function () {
        if (!confirm('用这份备份覆盖当前所有记录？')) return;
        SL.restore(String(fr.result))
          .then(function (n) {
            alert('已恢复 ' + n + ' 个数据键，页面会重新加载。');
            location.reload();
          })
          .catch(function (e) { alert('恢复失败：' + (e && e.message || e)); });
      };
      fr.readAsText(f);
    });
    inp.click();
  }

  function mountRestoreRow() {
    var list = document.getElementById('exList');
    if (!list || document.getElementById('exRestore')) return;

    var row = document.createElement('button');
    row.type = 'button';
    row.id = 'exRestore';
    row.className = 'ex-li ex-restore';
    row.innerHTML =
      '<span class="grow"><span class="nm">从备份恢复</span>' +
      '<span class="sub">选一份之前导出的 JSON，覆盖当前所有记录</span></span>' +
      '<span class="ex-n">选择文件</span>';
    row.addEventListener('click', restoreFromFile);
    list.parentNode.insertBefore(row, list.nextSibling);
  }

  /* ---------- 页脚：微信小程序的说明换成本机的 ---------- */
  var note = document.querySelector('.ex-note');
  if (note) {
    note.innerHTML =
      '导出的是 <b>CSV 文本</b>，不带公式和图表。文件用 UTF-8 编码，Excel 打开不会乱码。<br>' +
      '导出时会弹出系统分享，存到「下载」或直接发到电脑都行。' +
      '含个人体重数据，转发前想一下发给谁。';
  }

  mountRestoreRow();

  /* ---------- 恢复入口：长按标题三秒 ---------- */
  var title = document.querySelector('.mp-title');
  if (title) {
    var hold = null;
    title.addEventListener('pointerdown', function () {
      hold = setTimeout(function () {
        var inp = document.createElement('input');
        inp.type = 'file';
        inp.accept = '.json,application/json';
        inp.addEventListener('change', function () {
          var f = inp.files && inp.files[0];
          if (!f) return;
          var fr = new FileReader();
          fr.onload = function () {
            if (!confirm('用这份备份覆盖当前所有记录？')) return;
            SL.restore(String(fr.result))
              .then(function (n) {
                alert('已恢复 ' + n + ' 个数据键，页面会重新加载。');
                location.reload();
              })
              .catch(function (e) { alert('恢复失败：' + (e && e.message || e)); });
          };
          fr.readAsText(f);
        });
        inp.click();
      }, 900);
    });
    ['pointerup', 'pointercancel', 'pointerleave'].forEach(function (ev) {
      title.addEventListener(ev, function () { clearTimeout(hold); });
    });
  }

  render();
})();

/* 食练 · 预览夹具（仅用于设计工作台截图，不进 APK）
 *
 * gate() 会在没有 profile 时把所有页重定向到 onboarding.html，
 * 截图时就看不了别的屏。这里在 www/ 副本上做两件事：
 *   1. 删掉 shell.js 里的 gate 调用（只改副本）
 *   2. 预写一份 sl.profile.v1，让「第 N 天」等地方有数据
 *
 *   node tools/preview.mjs          → 生成 .preview/ 并打印路径
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const APP = path.resolve(HERE, '..');
const SRC = path.join(APP, 'www');
const OUT = path.join(APP, '.preview');

fs.rmSync(OUT, { recursive: true, force: true });
fs.cpSync(SRC, OUT, { recursive: true });

/* 1. 摘掉 gate() —— 把 go() 里的 `if (gate()) return;` 换成注释 */
const shellPath = path.join(OUT, 'shell.js');
let shell = fs.readFileSync(shellPath, 'utf8');
shell = shell.replace('if (gate()) return;', '/* preview: gate off */');
fs.writeFileSync(shellPath, shell);

/* 2. 预置档案：安装 24 天前，让「第 25 天 / 第 4 周」有意义 */
const seed = `
(function () {
  var p = {
    name: '示例用户', sex: 'm', age: 20, h: 175, kg0: 76.4, target: 70,
    weekly: 0.5, act: 1, tpl: 'ppl3', start: '', done: 1
  };
  var d = new Date(); d.setDate(d.getDate() - 24);
  var pad = function (n) { return (n < 10 ? '0' : '') + n; };
  p.start = d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  localStorage.setItem('sl.profile.v1', JSON.stringify(p));
  /* goal.start 是「起始体重」数值，不是日期 —— 日期锚点在 profile.start */
  localStorage.setItem('sl.goal.v1', JSON.stringify({
    kcal: 1870, p: 115, c: 236, f: 52, weight: 70, weekly: 0.5, start: 76.4,
    act: 1, body: { sex: 'm', age: 20, h: 175 }
  }));
  /* 体重格式是 [{d:'YYYY-MM-DD', kg:Number}]，不是 [k, v] 对 */
  var w = [];
  for (var i = 24; i >= 0; i -= 3) {
    var dd = new Date(); dd.setDate(dd.getDate() - i);
    var k = dd.getFullYear() + '-' + pad(dd.getMonth() + 1) + '-' + pad(dd.getDate());
    w.push({ d: k, kg: +(76.4 - (24 - i) * 0.07).toFixed(1) });
  }
  localStorage.setItem('sl.weight.v1', JSON.stringify(w));

  /* 今天的饭：结构 { 'YYYY-MM-DD': [ {id,grp,time,nm,items,kcal,p,c,f,g,note,photo} ] } */
  var today = new Date();
  var tk = today.getFullYear() + '-' + pad(today.getMonth() + 1) + '-' + pad(today.getDate());
  var meals = {};
  meals[tk] = [
    { id: 'p1', grp: 'breakfast', time: '07:40', nm: '全麦吐司 + 鸡蛋 + 黑咖啡',
      items: [
        { nm: '全麦吐司', g: 70, kcal: 175, p: 6, c: 33, f: 2 },
        { nm: '水煮蛋', g: 100, kcal: 143, p: 13, c: 1, f: 10 },
        { nm: '黑咖啡', g: 300, kcal: 6, p: 0, c: 1, f: 0 }
      ],
      kcal: 324, p: 19, c: 35, f: 12, note: '', photo: '' },
    { id: 'p2', grp: 'lunch', time: '12:20', nm: '鸡胸肉糙米饭',
      items: [
        { nm: '鸡胸肉', g: 150, kcal: 165, p: 31, c: 0, f: 4 },
        { nm: '糙米饭', g: 200, kcal: 232, p: 5, c: 48, f: 2 },
        { nm: '西兰花', g: 120, kcal: 41, p: 3, c: 7, f: 0 }
      ],
      kcal: 438, p: 39, c: 55, f: 6, note: '', photo: '' }
  ];
  localStorage.setItem('sl.meal.v1', JSON.stringify(meals));

  /* 围度：结构 { waist:[{d,cm}], chest:[], hip:[], arm:[] }，每周量一次 */
  var girth = { waist: [], chest: [], hip: [], arm: [] };
  var gs = { waist: [86.0, 85.4, 84.8, 84.1, 83.6, 83.0], chest: [99.0, 98.6, 98.2], hip: [97.5, 97.0, 96.6], arm: [32.6, 32.2] };
  Object.keys(gs).forEach(function (k) {
    var arr = gs[k];
    for (var j = 0; j < arr.length; j++) {
      var back = (arr.length - 1 - j) * 7;
      var d2d = new Date(); d2d.setDate(d2d.getDate() - back);
      girth[k].push({
        d: d2d.getFullYear() + '-' + pad(d2d.getMonth() + 1) + '-' + pad(d2d.getDate()),
        cm: arr[j]
      });
    }
  });
  localStorage.setItem('sl.girth.v1', JSON.stringify(girth));
})();
`;

const indexPath = path.join(OUT, 'index.html');
let html = fs.readFileSync(indexPath, 'utf8');
html = html.replace('</head>', `<script>${seed}</script>\n</head>`);
fs.writeFileSync(indexPath, html);

/* 3. 其余页面也带上种子（每屏独立打开，localStorage 同源共享，其实一次就够，
 *    但工作台可能是 iframe 独立加载，稳一点） */
for (const f of fs.readdirSync(OUT).filter((n) => n.endsWith('.html') && n !== 'index.html')) {
  const p = path.join(OUT, f);
  let t = fs.readFileSync(p, 'utf8');
  if (t.includes('</head>')) {
    t = t.replace('</head>', `<script>${seed}</script>\n</head>`);
    fs.writeFileSync(p, t);
  }
}

/* 4. 引导页 5 步各出一份，供工作台逐屏截图
 *    （look_design 不认 onboarding.html#3 这种带 hash 的路径） */
const obSrc = fs.readFileSync(path.join(OUT, 'onboarding.html'), 'utf8');
for (let n = 2; n <= 5; n++) {
  const t = obSrc.replace(
    'var first = h >= 1 && h <= 5 ? h : 1;',
    `var first = ${n};`
  );
  fs.writeFileSync(path.join(OUT, `onboarding-${n}.html`), t);
}

console.log(`预览目录：${OUT}`);

/* 4.5 数据页的「围度」tab 单独出一屏，再出一屏围度录入弹层
 *     tab 由 pages/data-trend.js 启动时决定（qs > window.__SL_TAB > hash），
 *     改 HTML 里的字符串没用 —— 那个变量在 js 里。这里注入 __SL_TAB。 */
const dtSrc = fs.readFileSync(path.join(OUT, 'data-trend.html'), 'utf8');
const dtGirth = dtSrc.replace(
  '</head>',
  `<script>window.__SL_TAB = 'girth';</script>\n</head>`
);
fs.writeFileSync(path.join(OUT, 'data-trend-girth.html'), dtGirth);

const dtSheet = dtGirth.replace(
  '</body>',
  `<script>
  /* 不能一上来就点 CTA：那时 data-trend.js 还没改写 href（静态是 me.html），
     点下去直接跳走。等围度行渲染出来，说明页面脚本已接管，再点。 */
  (function () {
    var tries = 0;
    var t = setInterval(function () {
      if (document.getElementById('giIn')) { clearInterval(t); return; }
      if (document.querySelector('.dt-girth [data-girth]')) {
        var c = document.querySelector('.mp-page > .cta.block');
        if (c) c.click();
        clearInterval(t);
        return;
      }
      if (++tries > 150) clearInterval(t);
    }, 20);
  })();
  </script></body>`
);
fs.writeFileSync(path.join(OUT, 'data-trend-girth-sheet.html'), dtSheet);

/* 5. 「我的」页的体重录入弹层单独出一屏
 *    弹层是 JS 动态建的，直接改 hash 不生效（页面脚本读 hash 的时机在 DOMContentLoaded 之前），
 *    这里改成加载后点一下体重卡。 */
const meSrc = fs.readFileSync(path.join(OUT, 'me.html'), 'utf8');
const meWt = meSrc.replace(
  '</body>',
  `<script>
  /* 卡片是静态的，但监听器要等 me.js 水合完才绑上，
     所以不能只点一次 —— 反复点，直到弹层真的出现。 */
  (function () {
    var tries = 0;
    var t = setInterval(function () {
      if (document.getElementById('wtIn')) { clearInterval(t); return; }
      var c = document.getElementById('wtCard');
      if (c) c.click();
      if (++tries > 120) clearInterval(t);
    }, 20);
  })();
  </script>\n</body>`
);
fs.writeFileSync(path.join(OUT, 'me-wt.html'), meWt);

console.log(`体重弹层预览：${path.join(OUT, 'me-wt.html')}`);


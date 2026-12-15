/* 食练 · 打包脚本：design-diet-fitness/ → www/
 *
 * 做四件事：
 *   1. 复制 html / css / js / icons.svg / assets
 *   2. 把 <c-mp-top> <c-mp-tabbar> 展开成真实 HTML（设计工作台靠它注入，APK 里没有这个运行时）
 *   3. 注入 store.js（文件持久化）与 shell.css / shell.js（安卓 WebView 适配）
 *   4. 把内联 <script> 改成 type="text/sl-deferred"，等 store 从文件水合完再执行
 *
 * 用法：node tools/build-web.mjs
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const APP = path.resolve(HERE, '..');
const ROOT = APP;
const SRC = path.resolve(APP, '..', 'design-diet-fitness');
const OUT = path.resolve(APP, 'www');
const OVERLAY = path.resolve(APP, 'web');

const COPY_EXT = new Set(['.html', '.css', '.js', '.svg', '.png', '.jpg', '.jpeg', '.webp', '.ico', '.woff2', '.json']);
const SKIP_FILES = new Set(['page-settings.json', 'HANDOFF-ANDROID.md']);

/* 微信专属、自用版没有对应功能的屏：直接不进包
 *   login        —— 无账号体系，me.html 的入口已改成「记体重」
 *   remind-follow —— 关注服务号，本地通知不需要
 *   remind-ics   —— 导出 .ics 给系统日历，本地通知已经能自己响，多余
 *   remind-allow —— 保留，但内容重写成「通知怎么才响」的排查页
 */
const SKIP_PAGES = new Set(['login.html', 'remind-follow.html', 'remind-ics.html']);

/* ---------- 1. 清空并复制 ---------- */

function rmrf(p) {
  if (fs.existsSync(p)) fs.rmSync(p, { recursive: true, force: true });
}

function copyTree(from, to) {
  fs.mkdirSync(to, { recursive: true });
  for (const e of fs.readdirSync(from, { withFileTypes: true })) {
    if (e.name.startsWith('.')) continue;
    const s = path.join(from, e.name);
    const d = path.join(to, e.name);
    if (e.isDirectory()) {
      if (e.name === 'components') continue;   // 组件在构建期展开，不进包
      copyTree(s, d);
    } else {
      if (SKIP_FILES.has(e.name)) continue;
      if (!COPY_EXT.has(path.extname(e.name).toLowerCase())) continue;
      fs.copyFileSync(s, d);
    }
  }
}

/* ---------- 2. 组件展开 ---------- */

const COMPONENTS = {};
for (const name of ['mp-top', 'mp-tabbar']) {
  const f = path.join(SRC, 'components', `${name}.html`);
  COMPONENTS[name] = fs.readFileSync(f, 'utf8');
}

function parseAttrs(tag) {
  const out = {};
  const re = /([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*"([^"]*)"/g;
  let m;
  while ((m = re.exec(tag))) out[m[1]] = m[2];
  return out;
}

/* 处理 data-if="var"：值为空 / "false" / 未提供 → 整块删掉，否则只去掉这个属性 */
function applyIf(tpl, attrs) {
  let out = tpl;
  for (let guard = 0; guard < 60; guard++) {
    const m = /data-if="([^"]+)"/.exec(out);
    if (!m) break;
    const name = m[1];
    const v = attrs[name];
    const keep = v !== undefined && v !== '' && v !== 'false';

    const tagStart = out.lastIndexOf('<', m.index);
    const tagEnd = out.indexOf('>', m.index);
    const startTag = out.slice(tagStart, tagEnd + 1);
    const tagName = /^<\s*([a-zA-Z0-9-]+)/.exec(startTag)[1];

    if (keep) {
      out = out.slice(0, tagStart) + startTag.replace(/\s*data-if="[^"]*"/, '') + out.slice(tagEnd + 1);
      continue;
    }

    let end;
    if (startTag.endsWith('/>')) {
      end = tagEnd + 1;
    } else {
      const re = new RegExp(`<${tagName}\\b|</${tagName}>`, 'g');
      re.lastIndex = tagEnd + 1;
      let depth = 1, mm;
      while ((mm = re.exec(out))) {
        if (mm[0].startsWith('</')) {
          depth--;
          if (depth === 0) { end = mm.index + mm[0].length; break; }
        } else depth++;
      }
    }
    if (end === undefined) throw new Error(`data-if="${name}" 找不到闭合标签 <${tagName}>`);
    out = out.slice(0, tagStart) + out.slice(end);
  }
  return out;
}

function fillVars(tpl, attrs) {
  return tpl.replace(/\{\{\s*([\w-]+)\s*(?:\|\s*([^}]*))?\}\}/g, (_, k, def) => {
    const v = attrs[k];
    if (v !== undefined && v !== '') return v;
    return (def || '').trim();
  });
}

function renderComponent(tpl, attrs) {
  return fillVars(applyIf(tpl, attrs), attrs).trim();
}

function expandComponents(html) {
  html = html.replace(/<c-mp-top\b([^>]*?)\/>/g, (_, a) => renderComponent(COMPONENTS['mp-top'], parseAttrs(a)));
  html = html.replace(/<c-mp-tabbar\b([^>]*?)\/>/g, (_, a) => renderComponent(COMPONENTS['mp-tabbar'], parseAttrs(a)));
  html = html.replace(/<c-mp-top\b([^>]*?)>\s*<\/c-mp-top>/g, (_, a) => renderComponent(COMPONENTS['mp-top'], parseAttrs(a)));
  html = html.replace(/<c-mp-tabbar\b([^>]*?)>\s*<\/c-mp-tabbar>/g, (_, a) => renderComponent(COMPONENTS['mp-tabbar'], parseAttrs(a)));
  return html;
}

/* ---------- 3. 单页后处理 ---------- */

/* 版本号只有一个来源：android/app/build.gradle 的 versionName。
 * 以前 about.js 写 0.3.0、me.js 写 0.2.0、HTML 里写 0.1.0，三处对不上。
 * 这里读出来注入 window.SL_VER，页面统一用它。 */
const APP_VER = (() => {
  try {
    const g = fs.readFileSync(path.join(ROOT, 'android/app/build.gradle'), 'utf8');
    const m = g.match(/versionName\s+"([^"]+)"/);
    if (m) return m[1];
  } catch (e) {}
  return '0.0.0';
})();

const HEAD_INJECT = `<link rel="stylesheet" href="shell.css">
<script>window.SL_VER=${JSON.stringify(APP_VER)};</script>
<script src="store.js"></script>
<script src="food-extra.js"></script>
<script src="food-dish.js"></script>
<script src="sl-data.js"></script>
<script src="sl-photo.js"></script>
<script src="sl-health.js"></script>
<script src="plan-data.js"></script>
<script src="sl-exercise.js"></script>
<script src="sl-pref.js"></script>
<script src="sl-train.js"></script>
<script src="sl-notify.js"></script>
<script src="sl-update.js"></script>
<script src="sl-changelog.js"></script>
<script src="sl-nav.js"></script>
<script src="shell.js"></script>`;

/* 每页自己的接线脚本（www/pages/*.js），按文件名对应
 * 注意 home-b.html 会在主流程最后改名成 index.html，所以键写 home-b.html，
 * 不写 index.html —— 处理阶段它还没改名。 */
const PAGE_SCRIPTS = {
  'home-b.html':       ['pages/home.js'],
  'meal-log.html':     ['pages/meal-log.js'],
  'meal-search.html':  ['pages/meal-search.js'],
  'custom-food.html':  ['pages/custom-food.js'],
  'meal-add.html':     ['pages/meal-add.js'],
  'data-trend.html':   ['pages/data-trend.js'],
  'goal-edit.html':    ['pages/goal-edit.js'],
  'me.html':           ['pages/me.js'],
  'health-connect.html': ['pages/health-connect.js'],
  'data-export.html':  ['pages/data-export.js'],
  'remind.html':       ['pages/remind.js'],
  'remind-allow.html': ['pages/remind-allow.js'],
  'remind-preview.html': ['pages/remind-preview.js'],
  'settings-preference.html': ['pages/settings.js'],
  'about.html':        ['pages/about.js'],
  'train-plan.html':   ['pages/train-plan.js'],
  'train-template.html': ['pages/train-template.js'],
  'train-session.html': ['pages/train-session.js']
};

/* 每页额外的样式表：接真数据后 DOM 结构变了，设计稿里的内联样式不够用 */
const PAGE_CSS = {
  'train-session.html': ['train-session.css']
};

/* 这些页面的内联脚本写死了日期和 mock 状态（「12 月 8 日」「第 3 周」「40 kg × 8 已练 2 组」），
 * 整段删掉，由 web/pages/*.js 用真实数据重画。
 * settings-preference 的内联脚本是设计稿的内存版 S，和 pages/settings.js 抢同一批按钮、
 * 还用写死的 76.4 / 1800 / 1024 —— 一并删掉，只留落盘的那份。 */
const DROP_INLINE = new Set(['train-plan.html', 'train-session.html', 'settings-preference.html']);

/* 设计稿的 <html data-state="..."> 是「预览哪一屏」的开关，不是运行期状态。
   打包装到手机上时，静态带一个就会把弹层/未登录态焊死在首屏：
   train-edit 一进去就弹出操作面板盖住页面，me 一直显示未登录。
   这里统一压掉：me 直接定成 user（自用版没有账号体系，也避免脚本没跑起来时两套内容同时显示），
   其余压成 default，真正的状态由页面脚本在运行时设置。 */
const RESET_STATE = new Map([
  ['me.html', 'user'],
  ['train-edit.html', 'default'], ['remind.html', 'default'], ['remind-time.html', 'default'],
  ['about.html', 'default'], ['data-export.html', 'default'],
  ['settings-preference.html', 'default'], ['train-day.html', 'default']
]);

function processHtml(html, file) {
  // 组件展开
  html = expandComponents(html);

  // viewport：允许画到刘海下面，配合 shell.css 的 safe-area
  html = html.replace(
    /<meta name="viewport" content="[^"]*">/,
    '<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover, maximum-scale=1, user-scalable=no">'
  );

  // 主题色 + 禁止 WebView 深色自动反色
  html = html.replace('</head>', `<meta name="theme-color" content="#FAFAF9">\n${HEAD_INJECT}\n</head>`);

  // 内联脚本延后到水合之后执行
  html = html.replace(/<script>([\s\S]*?)<\/script>/g, '<script type="text/sl-deferred">$1</script>');

  // 写死日期的页面：内联脚本整段丢掉，交给 pages/*.js 重画
  if (DROP_INLINE.has(file)) {
    html = html.replace(/<script type="text\/sl-deferred">[\s\S]*?<\/script>/g, '');
  }

  // 页面间链接：home-b.html → index.html（APK 的启动页就是它）
  html = html.replace(/href="home-b\.html"/g, 'href="index.html"');

  // 被 SKIP_PAGES 排除的屏，链接改到自用版对应的去处，不留死链
  html = html.replace(/href="remind-follow\.html"/g, 'href="remind-allow.html"');
  html = html.replace(/href="remind-ics\.html"/g, 'href="remind.html"');
  html = html.replace(/href="login\.html"/g, 'href="javascript:void 0"');

  // 设计稿是给微信小程序写的，静态文案里到处是「微信 / 公众号 / 订阅消息」。
  // 运行时 pages/*.js 会替换掉大部分，但页面脚本要等水合完才跑，
  // 中间会闪一下旧文案；直接 grep 产物也会误判成没改。
  // 这里在构建期先换掉纯静态的那些（带 DOM 结构的由页面脚本处理）。
  html = html.replace(
    '手机上会先存到微信「文件」里，可以从那里转发到电脑。',
    '导出时会弹出系统分享，存到「下载」或直接发到电脑都行。'
  );
  html = html.replace(
    '微信不让小程序自己弹通知。到点了，消息落在「服务通知」里，点开就是对应的页面——记一餐、开始训练、称个重。',
    '提醒由手机自己发，不联网也不经过任何服务器。到点了通知栏弹出来，点开就是对应页面——记一餐、开始训练、称个重。'
  );
  html = html.replace(
    '小程序订阅消息一次授权只能推一条，记录完顺手点「允许」就会接上下一次。想彻底不用管，走服务号那条路。',
    '通知在本地生成，时间和星期都由你定。静音时段内的时间会自动顺延到静音结束，不会半夜响。'
  );
  html = html.replace(/<div class="sec"><h2>在微信里收<\/h2>/, '<div class="sec"><h2>系统通知</h2>');
  html = html.replace('关注后不用每次点「允许」。饭点和训练前的提醒由公众号推给你，一周最多一条汇总，不推广告。',
    '按上面的时间排进系统，关掉应用也照响。');
  html = html.replace('长按识别，关注后提醒会推到微信里。', '食物营养搜索使用 Open Food Facts 开放数据库；饮食、训练与个人记录仍保存在本机。');
  html = html.replace('版本 0.1.0 · 公众号 · 隐私条款', '本地存储 · 隐私条款');
  // 静态版本号也统一到 APP_VER：页面脚本虽然会改，但水合前会闪一下旧数字
  html = html.replace(/版本 <b>0\.1\.0<\/b> · 体验版/g, `版本 <b>${APP_VER}</b> · 本地版`);
  html = html.replace(/0\.1\.0 <span class="ab-tag">体验版<\/span>/g, `${APP_VER} <span class="ab-tag">最新</span>`);
  html = html.replace(/0\.1\.0 新增了什么/g, `${APP_VER} 新增了什么`);
  html = html.replace(/<span class="ab-ver-tag">0\.1\.0<\/span>/g, `<span class="ab-ver-tag">${APP_VER}</span>`);
  html = html.replace(/食练 0\.1\.0 · 体验版/g, `食练 ${APP_VER} · 本地版`);
  html = html.replace(/食练 0\.5\.3 · 本地版/g, `食练 ${APP_VER} · 本地版`);
  html = html.replace(/<b>0\.1\.0<\/b><span>体验版 · /g, `<b>${APP_VER}</b><span>本地版 · `);
  html = html.replace(/\u4f53\u9a8c\u7248\u671f\u95f4\u6570\u636e\u7ed3\u6784\u8fd8\u4f1a\u8c03\u6574[^<]*/, `\u6570\u636e\u7ed3\u6784\u82e5\u6709\u8c03\u6574\uff0c\u6062\u590d\u5907\u4efd\u4f1a\u81ea\u52a8\u517c\u5bb9\u65e7\u683c\u5f0f\u3002`);
  // about.html 的「公众号」章节：页面脚本会整块换成「数据」，静态先换掉标题
  html = html.replace(/<div class="sec"><h2>公众号<\/h2><\/div>/, '<div class="sec"><h2>数据</h2></div>');
  html = html.replace('aria-label="公众号二维码"', 'aria-label="数据存储说明"');
  // remind-time.html 内联数据里的 hint / 说明
  html = html.replace(/推一条到服务通知/g, '就弹一条通知');
  // remind.html 内联脚本里给服务号卡写的文案（remind.js 随后会整块重建，这里只求产物干净）
  html = html.replace('提醒由公众号推送。想调时间在上面改，改完明天生效。',
    '提醒由系统本地发出。想调时间在上面改，改完明天生效。');
  html = html.replace('关注后不用每次点「允许」。饭点和训练前的提醒由公众号推给你，一周最多一条汇总，不推广告。',
    '按上面的时间排进系统，关掉应用也照响。');

  // 本页接线脚本：必须等 store 从文件水合完再跑，否则读到的是空数据
  const extra = PAGE_SCRIPTS[file];
  if (extra && extra.length) {
    const tags = extra.map((s) => `<script type="text/sl-deferred" src="${s}"></script>`).join('\n');
    html = html.replace('</body>', `${tags}\n</body>`);
  }

  // 设计稿用 <html data-state> 切「预览哪一屏」：me=guest/user、train-edit=sheet、
  // remind=on、remind-time=lunch……真机上这些是运行期才该出现的状态，
  // 静态留一个就把弹层/未登录态焊死在首屏。这里统一清成 default，
  // 页面脚本自己决定要不要改（me.js 会设成 user，train-edit 只在点了才开面板）。
  if (RESET_STATE.has(file)) {
    html = html.replace(/(<html\b[^>]*?)\sdata-state="[^"]*"/, '$1 data-state="' + RESET_STATE.get(file) + '"');
  }

  // 本页额外样式表：放在 </head> 前，压过页面内联样式
  const css = PAGE_CSS[file];
  if (css && css.length) {
    const links = css.map((s) => `<link rel="stylesheet" href="${s}">`).join('\n');
    html = html.replace('</head>', `${links}\n</head>`);
  }

  return html;
}

/* ---------- 4. 主流程 ---------- */

rmrf(OUT);
copyTree(SRC, OUT);

// 微信专属屏不进包
for (const f of SKIP_PAGES) {
  const p = path.join(OUT, f);
  if (fs.existsSync(p)) fs.rmSync(p);
}

// overlay：store.js / sl-data.js / sl-notify.js / shell.css / shell.js / pages/
for (const e of fs.readdirSync(OVERLAY, { withFileTypes: true })) {
  if (e.name.startsWith('.')) continue;
  const s = path.join(OVERLAY, e.name);
  const d = path.join(OUT, e.name);
  if (e.isDirectory()) copyTree(s, d);
  else fs.copyFileSync(s, d);
}

const pages = fs.readdirSync(OUT).filter((f) => f.endsWith('.html'));
let expanded = 0;

for (const f of pages) {
  const p = path.join(OUT, f);
  const before = fs.readFileSync(p, 'utf8');
  const after = processHtml(before, f);
  fs.writeFileSync(p, after);
  if (before !== after) expanded++;
}

// index.html = 展开后的 home-b.html
if (fs.existsSync(path.join(OUT, 'home-b.html'))) {
  fs.copyFileSync(path.join(OUT, 'home-b.html'), path.join(OUT, 'index.html'));
  fs.rmSync(path.join(OUT, 'home-b.html'));
}

const total = fs.readdirSync(OUT).filter((f) => f.endsWith('.html')).length;
console.log(`www/ 已生成：${total} 屏，${expanded} 屏做过改写`);
console.log(`入口：www/index.html`);

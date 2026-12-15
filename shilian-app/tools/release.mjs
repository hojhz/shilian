/* 食练 · 发版：同步版本文件 + 发布 GitHub Release
 *
 *   node tools/release.mjs
 *   node tools/release.mjs "这版改了什么"
 *
 * build-apk.mjs 在 release 打包完成后会自动调用本脚本（--auto）。
 * 改本地版本/哈希/链接 → 创建/更新 GitHub Release → git add/commit/push 源码到 main。
 * 不处理无关仓库，也不改写 git 历史。
 */
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import os from 'node:os';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const APP = path.resolve(HERE, '..');
const ROOT = path.resolve(APP, '..');
const REPO = 'hojhz/shilian';

function fail(msg) {
  console.error('\n失败：' + msg);
  process.exit(1);
}

function read(file) {
  return fs.readFileSync(file, 'utf8');
}

function write(file, text) {
  fs.writeFileSync(file, text, 'utf8');
}

function readMeta() {
  const g = read(path.join(APP, 'android/app/build.gradle'));
  const v = g.match(/versionName\s+"([^"]+)"/);
  const c = g.match(/versionCode\s+(\d+)/);
  if (!v || !c) fail('build.gradle 里没找到 versionName / versionCode');
  return { version: v[1], code: c[1] };
}

function findGh() {
  const r = spawnSync('where', ['gh'], { encoding: 'utf8' });
  const first = (r.stdout || '').split(/\r?\n/).map((s) => s.trim()).filter(Boolean)[0];
  return first || 'gh';
}

function gh(argv, quiet = false) {
  const cmd = findGh();
  const isCmd = process.platform === 'win32' && /\.(cmd|bat)$/i.test(cmd);
  const realCmd = isCmd ? (process.env.ComSpec || 'cmd.exe') : cmd;
  const realArgs = isCmd ? ['/d', '/s', '/c', cmd, ...argv] : argv;
  if (!quiet) console.log('\n> gh ' + argv.join(' '));
  const r = spawnSync(realCmd, realArgs, {
    stdio: quiet ? 'ignore' : 'inherit',
    shell: false
  });
  if (r.error) fail(r.error.message);
  return r.status === 0;
}

function findGit() {
  const r = spawnSync('where', ['git'], { encoding: 'utf8' });
  const first = (r.stdout || '').split(/\r?\n/).map((s) => s.trim()).filter(Boolean)[0];
  return first || 'git';
}

function git(argv, quiet = false) {
  if (!quiet) console.log('\n> git ' + argv.join(' '));
  const cmd = findGit();
  const isCmd = process.platform === 'win32' && /\.(cmd|bat)$/i.test(cmd);
  const realCmd = isCmd ? (process.env.ComSpec || 'cmd.exe') : cmd;
  const realArgs = isCmd ? ['/d', '/s', '/c', cmd, ...argv] : argv;
  const r = spawnSync(realCmd, realArgs, { cwd: ROOT, stdio: quiet ? 'ignore' : 'inherit', shell: false });
  if (r.error) {
    console.warn('git 失败：' + r.error.message);
    return 1;
  }
  return r.status || 0;
}

function syncGit(version) {
  const stCmd = findGit();
  const stIsCmd = process.platform === 'win32' && /\.(cmd|bat)$/i.test(stCmd);
  const st = spawnSync(
    stIsCmd ? (process.env.ComSpec || 'cmd.exe') : stCmd,
    stIsCmd ? ['/d', '/s', '/c', stCmd, 'status', '--porcelain'] : ['status', '--porcelain'],
    { cwd: ROOT, encoding: 'utf8', shell: false }
  );
  if (st.error) { console.warn('git status 失败：' + st.error.message); return; }
  if (!String(st.stdout || '').trim()) {
    console.log('\ngit：工作区干净，无需提交');
    return;
  }
  if (git(['add', '-A']) !== 0) return;
  if (git(['commit', '-m', `release: 食练 ${version}`]) !== 0) return;
  if (git(['push', 'origin', 'main']) !== 0) {
    console.warn('\n⚠ 源码 commit 已创建，但 push 失败；检查网络/凭据后手动 git push origin main');
    process.exitCode = 1;
    return;
  }
  console.log(`\n✓ 已把 ${version} 源码与版本文件推送到 origin/main`);
}

function localDate() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

function latestNotes(version) {
  const file = path.join(ROOT, 'design-diet-fitness/HANDOFF-ANDROID.md');
  if (!fs.existsSync(file)) return '';
  const lines = read(file).split('\n');
  const esc = version.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const start = lines.findIndex((l) => new RegExp(`^\\*\\*4\\.\\d+ 【${esc} 改】`).test(l));
  if (start < 0) return '';
  const out = [];
  for (let i = start + 1; i < lines.length; i++) {
    const l = lines[i];
    if (/^\*\*|^### |^## /.test(l)) break;
    out.push(l);
  }
  return out.join('\n').trim().slice(0, 8000);
}

/* 关于页「更新内容」自动滚动：
 * 只从 HANDOFF 当前版本段落里的「- 给用户：xxx」行取大白话（有一条写一版），
 * 不照搬 release 的技术说明。没有标记行就不新增，只做裁剪。
 * 数组始终保留最近 5 个版本。 */
function syncChangelog(meta) {
  const file = path.join(APP, 'web/sl-changelog.js');
  if (!fs.existsSync(file)) return;
  const text = read(file);
  const anchor = 'window.SL_CHANGELOG = ';
  const at = text.indexOf(anchor);
  if (at < 0) { console.warn('\n⚠ sl-changelog.js 没找到赋值，跳过更新内容同步'); return; }
  const open = text.indexOf('[', at + anchor.length);
  let depth = 0, close = -1;
  for (let i = open; i < text.length; i++) {
    if (text[i] === '[') depth++;
    else if (text[i] === ']') { depth--; if (depth === 0) { close = i; break; } }
  }
  if (open < 0 || close < 0) return;

  let list = [];
  /* 数据源是 JS 字面量（可能用单引号），用 Function 求值比 JSON.parse 稳。
   * 内容来自本地受信任的 web/sl-changelog.js，不接受任何外部输入。 */
  try {
    const val = new Function('return ' + text.slice(open, close + 1))();
    list = Array.isArray(val) ? val : [];
  } catch (e) {
    console.warn('\n⚠ sl-changelog.js 解析失败，跳过更新内容同步：' + e.message);
    return;
  }

  /* 找 HANDOFF 当前版本段落里的「给用户」行 */
  const hf = path.join(ROOT, 'design-diet-fitness/HANDOFF-ANDROID.md');
  let items = [];
  if (fs.existsSync(hf)) {
    const lines = read(hf).split('\n');
    const esc = meta.version.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const start = lines.findIndex((l) => new RegExp(`^\\*\\*4\\.\\d+ 【${esc} 改】`).test(l));
    if (start >= 0) {
      for (let i = start + 1; i < lines.length; i++) {
        if (/^\*\*|^### |^## /.test(lines[i])) break;
        const m = /^-\s*给用户[：:]\s*(.+)$/.exec(lines[i].trim());
        if (m) items.push(m[1].trim());
      }
    }
  }

  /* 去掉同版本旧条目；有新说法就插到最前 */
  list = list.filter((x) => x && x.v !== meta.version);
  if (items.length) {
    list.unshift({ v: meta.version, d: localDate(), items: items });
  }
  list = list.slice(0, 5);
  const js = text.slice(0, open) + JSON.stringify(list, null, 2) + text.slice(close + 1);
  write(file, js);
  if (items.length) console.log(`\n更新内容：已写入 ${meta.version}（${items.length} 条），保留最近 ${list.length} 个版本`);
  else console.log(`\n更新内容：无「给用户」标记，仅保留最近 ${list.length} 个版本`);
}

/* 只改能唯一识别的版本/哈希/链接，不改人工写的功能说明。 */
function syncDocs(meta, bytes, hash) {
  const changed = [];
  const d = localDate();
  const mb = (bytes / 1048576).toFixed(2);
  const bytesText = bytes.toLocaleString('en-US');
  const hashLine = `- ${meta.version} APK SHA-256：\`${hash}\`（${bytesText} 字节，versionCode ${meta.code} / versionName ${meta.version} / 包名 com.hojhz.shilian）。`;

  const pkgFile = path.join(APP, 'package.json');
  if (fs.existsSync(pkgFile)) {
    const pkg = JSON.parse(read(pkgFile));
    if (pkg.version !== meta.version) {
      pkg.version = meta.version;
      write(pkgFile, JSON.stringify(pkg, null, 2) + '\n');
      changed.push('package.json');
    }
  }

  const readmeFile = path.join(ROOT, 'README.md');
  if (fs.existsSync(readmeFile)) {
    const before = read(readmeFile);
    const after = before.replace(
      /(- 当前版本：`)[^`]+`（versionCode \d+）/,
      `$1${meta.version}\`（versionCode ${meta.code}）`
    );
    if (after !== before) {
      write(readmeFile, after);
      changed.push('README.md');
    }
  }

  const uploadFile = path.join(ROOT, 'GITHUB-UPLOAD.md');
  if (fs.existsSync(uploadFile)) {
    const before = read(uploadFile);
    const after = before
      .replace(
        /(> 适用版本：\*\*)[\d.]+(\*\*（versionCode )\d+(） · 更新日期：)[\d-]+/,
        `$1${meta.version}$2${meta.code}$3${d}`
      )
      .replace(/食练-[\d.]+-release\.apk/g, `shilian-${meta.version}-release.apk`)
      .replace(/v\d+\.\d+\.\d+/g, meta.version)
      .replace(/(`README\.md` 版本 = `)[\d.]+`/g, '$1' + meta.version + '`')
      .replace(/(\| 🏷 建议 tag \| `)[\d.]+`/g, '$1' + meta.version + '`')
      .replace(/(新建 `)[\d.]+`/g, '$1' + meta.version + '`')
      .replace(/(Git tag 与 `versionName` 一致：`)[\d.]+` → `[\d.]+`/g,
        '$1' + meta.version + '` → `' + meta.version + '`');
    if (after !== before) {
      write(uploadFile, after);
      changed.push('GITHUB-UPLOAD.md');
    }
  }

  const handoffFile = path.join(ROOT, 'design-diet-fitness/HANDOFF-ANDROID.md');
  if (fs.existsSync(handoffFile)) {
    let text = read(handoffFile);
    text = text
      .replace(
        /shilian-app\/dist\/shilian-[\d.]+-release\.apk/g,
        `shilian-app/dist/shilian-${meta.version}-release.apk`
      )
      .replace(
        /（[\d,.]+ MB \/ [\d,]+ 字节，versionCode \d+，versionName \*\*[\d.]+\*\*，包名 com\.hojhz\.shilian）/g,
        `（${mb} MB / ${bytesText} 字节，versionCode ${meta.code}，versionName **${meta.version}**，包名 com.hojhz.shilian）`
      );

    const lines = text.split('\n');
    let idx = lines.findIndex((l) => l.startsWith(`- ${meta.version} APK SHA-256：`));
    if (idx >= 0) {
      lines[idx] = hashLine;
    } else {
      let last = -1;
      lines.forEach((l, i) => { if (l.includes('APK SHA-256：')) last = i; });
      if (last >= 0) lines.splice(last + 1, 0, hashLine);
      else lines.push(hashLine);
    }
    text = lines.join('\n');
    write(handoffFile, text);
    changed.push('HANDOFF-ANDROID.md');
  }

  if (changed.length) console.log('\n已同步：' + changed.join(' / '));
  return changed;
}

const meta = readMeta();
const SYNC_ONLY = process.argv.includes('--sync-only');
const apk = path.join(APP, 'dist', `shilian-${meta.version}-release.apk`);
if (!SYNC_ONLY && !fs.existsSync(apk)) fail(`找不到 ${apk}，先跑 node tools/build-apk.mjs`);

/* --sync-only：build-web 前只同步 changelog（让新版本文案进入 www/ 与 APK），
 * 不读 APK、不发布、不 push。 */
if (SYNC_ONLY) {
  syncChangelog(meta);
  process.exit(0);
}

const bytes = fs.statSync(apk).size;
const hash = crypto.createHash('sha256').update(fs.readFileSync(apk)).digest('hex').toUpperCase();

const DRY = process.argv.includes('--dry-run');
const NO_GIT = process.argv.includes('--no-git') || process.env.SHILIAN_NO_GIT === '1';
const cliNotes = process.argv.slice(2).filter((a) => !a.startsWith('--')).join(' ').trim();
const notes = cliNotes || latestNotes(meta.version) || `食练 ${meta.version}。`;
const notesFile = path.join(os.tmpdir(), `shilian-release-notes-${meta.version}.md`);

syncDocs(meta, bytes, hash);
syncChangelog(meta);
write(notesFile, notes + '\n');

try {
  if (DRY) {
    console.log(`\n[dry-run] 不发布；release ${meta.version} / ${path.basename(apk)} / ${bytes} 字节 / ${hash}`);
    process.exitCode = 0;
  } else {
  const exists = gh(['release', 'view', meta.version, '-R', REPO], true);
  if (exists) {
    if (!gh(['release', 'edit', meta.version, '-R', REPO,
      '--title', `食练 ${meta.version}`, '--notes-file', notesFile])) {
      fail('更新 release 说明失败');
    }
    if (!gh(['release', 'upload', meta.version, apk, '--clobber', '-R', REPO])) {
      fail('上传 release 资产失败');
    }
    console.log(`\n✓ 已更新 GitHub Release ${meta.version}：${path.basename(apk)}`);
  } else {
    if (!gh(['release', 'create', meta.version, apk, '-R', REPO,
      '--title', `食练 ${meta.version}`, '--notes-file', notesFile])) {
      fail('创建 release 失败');
    }
    console.log(`\n✓ 已创建 GitHub Release ${meta.version}：${path.basename(apk)}`);
  }
  console.log(`  SHA-256 ${hash}`);
  if (!NO_GIT) syncGit(meta.version);
  }
} finally {
  try { fs.unlinkSync(notesFile); } catch (e) {}
}

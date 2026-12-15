/* 食练 · 一键出 APK
 *
 *   node tools/build-apk.mjs              → release（正式签名，装机和发版用这个）
 *   node tools/build-apk.mjs debug        → debug（快，仅调试，不发布）
 *   node tools/build-apk.mjs --no-publish → 只出 release 包，不发 GitHub
 *
 * 做四件事：build-web → cap sync android → gradle assemble<Type> → 发布 GitHub Release
 * 发布前会同步 README / GITHUB-UPLOAD / HANDOFF / package.json 里的版本与哈希。
 * 工具链路径读环境变量（SHILIAN_JDK / SHILIAN_SDK / SHILIAN_GRADLE_BAT /
 * SHILIAN_GRADLE_HOME），未设置会直接报错；不依赖系统 JAVA_HOME / ANDROID_HOME。
 */
import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const APP = path.resolve(HERE, '..');
const ANDROID = path.resolve(APP, 'android');

const ARGS = process.argv.slice(2);
const TYPE = (ARGS[0] || 'release').toLowerCase() === 'debug' ? 'Debug' : 'Release';
const NO_PUBLISH = ARGS.includes('--no-publish') || process.env.SHILIAN_NO_PUBLISH === '1';

const NODE_DIR = path.dirname(process.execPath);
const JDK = process.env.SHILIAN_JDK || '';
const SDK = process.env.SHILIAN_SDK || '';
/* wrapper 的 .zip.lck 在 D 盘缓存目录会「拒绝访问」，直接调已解压的 gradle.bat，
   并把 GRADLE_USER_HOME 放到 workspace 内可写目录，绕开锁文件。 */
const GRADLE_BAT = process.env.SHILIAN_GRADLE_BAT || '';
const GRADLE_USER_HOME = process.env.SHILIAN_GRADLE_HOME || path.join(APP, '.gradle-home');

if (!JDK || !SDK || !GRADLE_BAT) {
  console.error('缺少工具链配置：请设置 SHILIAN_JDK / SHILIAN_SDK / SHILIAN_GRADLE_BAT 环境变量（见 README「换机器构建」）。');
  process.exit(1);
}

const env = {
  ...process.env,
  JAVA_HOME: JDK,
  ANDROID_HOME: SDK,
  ANDROID_SDK_ROOT: SDK,
  GRADLE_USER_HOME: GRADLE_USER_HOME,
  PATH: [path.join(JDK, 'bin'), path.join(SDK, 'platform-tools'), NODE_DIR, process.env.PATH].join(path.delimiter)
};

function run(cmd, args, cwd) {
  console.log(`\n> ${cmd} ${args.join(' ')}`);
  /* Windows 上 .bat 不能直接 spawn（shell:false 会报 EINVAL），统一走 cmd /c */
  const isBat = process.platform === 'win32' && /\.bat$/i.test(cmd);
  const realCmd = isBat ? process.env.ComSpec || 'cmd.exe' : cmd;
  const realArgs = isBat ? ['/d', '/s', '/c', cmd, ...args] : args;
  const r = spawnSync(realCmd, realArgs, { cwd, env, stdio: 'inherit', shell: false });
  if (r.error) {
    console.error(`\n失败：${cmd} 起不来 —— ${r.error.message}`);
    process.exit(1);
  }
  if (r.status !== 0) {
    console.error(`\n失败：${cmd} 退出码 ${r.status}`);
    process.exit(r.status || 1);
  }
}

/* 0. 先把当前版本的「给用户」更新内容同步进 web/sl-changelog.js，
 *    这样下面 build-web 才会把它复制进 www/ 并打进 APK。
 *    release.mjs 末尾也会再调一次（幂等），保证只本地出包时文案也对。 */
run(process.execPath, [path.join(HERE, 'release.mjs'), '--sync-only'], APP);

/* 1. web → www */
run(process.execPath, [path.join(HERE, 'build-web.mjs')], APP);

/* 2. www → android/app/src/main/assets/public */
run(process.execPath, [path.join(APP, 'node_modules', '@capacitor', 'cli', 'bin', 'capacitor'), 'sync', 'android'], APP);

/* 3. gradle —— 绕过 wrapper，直接调已解压的 gradle.bat */
run(GRADLE_BAT, [`assemble${TYPE}`, '--console=plain'], ANDROID);

/* 4. 报出产物，并归档一份到 dist/（只生成这一个：shilian-<version>-<type>.apk） */
const outDir = path.join(ANDROID, 'app', 'build', 'outputs', 'apk', TYPE.toLowerCase());
if (fs.existsSync(outDir)) {
  // 版本号以 android/app/build.gradle 的 versionName 为准（唯一来源，同 build-web 的 SL_VER）
  let version = '0.0.0';
  try {
    const g = fs.readFileSync(path.join(APP, 'android/app/build.gradle'), 'utf8');
    const m = g.match(/versionName\s+"([^"]+)"/);
    if (m) version = m[1];
  } catch { /* 读不到就用占位版本 */ }
  const distDir = path.join(APP, 'dist');
  fs.mkdirSync(distDir, { recursive: true });

  for (const f of fs.readdirSync(outDir).filter((n) => n.endsWith('.apk'))) {
    const p = path.join(outDir, f);
    const mb = (fs.statSync(p).size / 1048576).toFixed(2);
    console.log(`\n✓ ${p}  (${mb} MB)`);

    const dest = path.join(distDir, `shilian-${version}-${TYPE.toLowerCase()}.apk`);
    fs.copyFileSync(p, dest);
    console.log(`  已归档 → ${dest}`);
  }

  /* release 包只留当前版本，避免历史 APK 越积越多；debug 不动 release 包 */
  if (TYPE === 'Release') {
    const keep = `shilian-${version}-release.apk`;
    for (const n of fs.readdirSync(distDir).filter((n) => n.endsWith('.apk'))) {
      if (n !== keep) {
        fs.unlinkSync(path.join(distDir, n));
        console.log(`  已清理旧包 → ${n}`);
      }
    }
  }

  /* 5. release 包自动发布到 GitHub，并同步版本文件 */
  if (TYPE === 'Release' && !NO_PUBLISH) {
    console.log('\n> node tools/release.mjs --auto');
    const rel = spawnSync(process.execPath, [path.join(HERE, 'release.mjs'), '--auto'], {
      cwd: APP,
      env,
      stdio: 'inherit'
    });
    if (rel.error) {
      console.warn(`\n⚠ APK 已生成，但自动发布没跑起来：${rel.error.message}`);
    } else if (rel.status !== 0) {
      console.warn('\n⚠ APK 已生成，但自动发布失败；稍后运行 npm run release 重试。');
    }
  }
}

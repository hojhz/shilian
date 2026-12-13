# 食练 · GitHub 上传规范与可上传清单

> 适用版本：**0.5.11**（versionCode 16） · 更新日期：2026-12-13
> 仓库根目录：`default-workspace`（`design-diet-fitness/` 和 `shilian-app/` 必须保持相邻，构建脚本依赖 `../design-diet-fitness`）

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| ✅ 可上传 | **149 个文件，约 1.83 MB** |
| ❌ 绝不进仓库 | 签名私钥、口令、本机配置、构建产物、DSH 记忆（见第 4 节） |
| 📦 走 Releases | `shilian-app/dist/食练-0.5.11-release.apk`（5.6 MB），作为 Release 附件上传 |
| 🏷 建议 tag | `v0.5.11` |
| 🔒 建议可见性 | **Private（私有）**。公开会暴露包名 `com.hojhz.shilian`（姓名拼音）和 HANDOFF 里的本机路径 |

**上传判定三原则**：能一条命令重建的不传（依赖、构建产物）；含密钥/口令的不传；与食练无关的 DSH 工作区文件不传。

---

## 1. 上传后的仓库结构

```
shilian/                          # GitHub 仓库根（对应本地 default-workspace\shilian-github）
├── .gitignore                    # 仓库规则（已就绪）
├── README.md                     # 项目说明（已就绪）
├── GITHUB-UPLOAD.md              # 本文件：上传规范与清单
├── LICENSE                       # MIT License（已写入）
├── design-diet-fitness/          # 设计源：26 屏 HTML + CSS + JS + 图标 + 图片 + HANDOFF
└── shilian-app/
    ├── web/                      # 运行时逻辑层（页面接线 JS、健康/通知/存储模块）
    ├── tools/                    # 构建与校验脚本（build-web / build-apk / check-web 等）
    ├── android/                  # Capacitor 安卓工程（不含 build/、keystore/）
    ├── package.json
    ├── pnpm-lock.yaml
    └── capacitor.config.json
```

---

## 2. ✅ 可上传清单（白名单）

### 2.1 设计源 `design-diet-fitness/` — 39 个文件 / 997 KB

| 内容 | 文件 | 说明 |
|---|---|---|
| 26 屏设计稿 | `*.html`（home-b、meal-*、train-*、remind-*、me、about、privacy 等 26 个） | 全部页面，MVP 视觉基准 |
| 样式与令牌 | `tokens.css`、`app.css` | 颜色/间距/组件样式 |
| 数据与图标 | `plan-data.js`、`icons.svg` | 训练计划数据、图标集 |
| 组件片段 | `components/mp-tabbar.html`、`components/mp-top.html` | 通用头部/底栏 |
| 配置 | `page-settings.json` | 页面元信息 |
| 图片素材 | `assets/*.jpg`（5 张，约 685 KB） | AI 生成配图，无第三方版权 |
| 交接文档 | `HANDOFF-ANDROID.md` | 项目状态唯一可信源（副本已脱敏，见第 6 节） |

### 2.2 运行时逻辑 `shilian-app/web/` — 33 个文件 / 277 KB

`pages/*.js`（18 个页面接线脚本）、`shell.js`、`store.js`、`sl-*.js`（data/exercise/health/notify/photo/pref/train）、`shell.css`、`train-session.css`、`health-connect.html`、`privacy.html`、`remind-*.html`。全部为手写源码，必须上传。

### 2.3 构建脚本 `shilian-app/tools/` — 9 个文件 / 40 KB

`build-web.mjs`、`build-apk.mjs`、`check-web.mjs`、`check-icons.mjs`、`make-icons.py`、`patch-icons.mjs`、`preview.mjs`、`preview-seed.mjs`、`dl.mjs`。构建链路必需。

### 2.4 安卓工程 `shilian-app/android/` — 61 个文件 / 509 KB

| 路径 | 是否上传 | 说明 |
|---|---|---|
| `android/app/src/**`（50 个文件，另有 64 个 `assets/public` 生成文件被排除） | ✅ | `AndroidManifest.xml`、`MainActivity.java`、`res/` 图标与主题 |
| `android/app/build.gradle`、`capacitor.build.gradle`、`proguard-rules.pro` | ✅ | 应用构建配置 |
| `android/build.gradle`、`settings.gradle`、`variables.gradle`、`gradle.properties`、`capacitor.settings.gradle` | ✅ | 工程级构建配置 |
| `android/gradle/wrapper/**`（gradle-wrapper.jar + properties） | ✅ | Gradle Wrapper，标准二进制，约 43 KB |
| `android/gradlew`、`gradlew.bat` | ✅ | 启动脚本 |
| `android/.gitignore`、`android/app/.gitignore` | ✅ | 工程级忽略规则 |
| `android/keystore/`、`android/keystore.properties` | ❌ | 签名私钥与口令，见第 4 节 |
| `android/local.properties` | ❌ | 本机 SDK 绝对路径 |
| `android/build/`、`android/app/build/`、`android/.gradle/`、`android/capacitor-cordova-android-plugins/build/` | ❌ | 构建产物 |

### 2.5 项目配置（3 个文件）

- `shilian-app/package.json` — 依赖与脚本
- `shilian-app/pnpm-lock.yaml` — **必须提交**，锁定依赖版本（26 KB）
- `shilian-app/capacitor.config.json` — Capacitor 配置

### 2.6 仓库级文件

- `.gitignore` — 仓库规则
- `README.md` — 项目说明
- `GITHUB-UPLOAD.md` — 本文件
- `LICENSE` — 可选（见第 9 节）

### 2.7 汇总

| 目录/文件 | 文件数 | 大小 |
|---|---:|---:|
| `design-diet-fitness/` | 39 | 997 KB |
| `shilian-app/web/` | 33 | 277 KB |
| `shilian-app/tools/` | 9 | 40 KB |
| `shilian-app/android/`（不含 build/keystore/生成物） | 61 | 509 KB |
| `package.json` / `pnpm-lock.yaml` / `capacitor.config.json` | 3 | 27 KB |
| 根 `.gitignore` / `README.md` / `GITHUB-UPLOAD.md` / `LICENSE` | 4 | ~36 KB |
| **合计** | **149** | **≈1.83 MB** |

---

## 3. 📦 不进仓库、但可以上传到 Releases 的文件

| 文件 | 大小 | 处理方式 |
|---|---:|---|
| `shilian-app/dist/食练-0.5.11-release.apk` | 5.6 MB | GitHub → Releases → 新建 `v0.5.11` → 作为附件上传 |

仓库只存源码；APK 是二进制产物，放 Releases 便于下载，也不会让仓库历史膨胀。

---

## 4. ❌ 绝对不可上传（硬红线）

| 文件/目录 | 原因 | 泄露后果 |
|---|---|---|
| `shilian-app/android/keystore/shilian-release.jks` | Android 签名私钥 | 别人可签冒名安装包；丢失后无法覆盖安装旧版 |
| `shilian-app/android/keystore.properties` | 明文 `storePassword` / `keyPassword` | 私钥直接失守 |
| `shilian-app/android/local.properties` | 本机 SDK 绝对路径 | 暴露本机目录结构，换机无效 |
| `shilian-app/.npmrc` | 本机 registry 配置 | 目前无 token，但养成习惯别传 |
| 任何 `*.jks` / `*.keystore` / `*.p12` / `*.pem` | 密钥材料 | 同上 |
| `shilian-app/.dsh-project-memory/` | AI 助手内部记忆分片 | 含开发过程记录，非项目源码 |
| `shilian-app/node_modules/` | 依赖 | 体积大，`pnpm install` 重建 |
| `shilian-app/www/` | 构建产物 | `pnpm build:web` 重建 |
| `shilian-app/dist/` | APK 产物 | 走 Releases |
| `shilian-app/.gradle-home/`、`android/.gradle/`、`android/build/`、`android/app/build/` | Gradle 缓存/产物 | 可重建，动辄数百 MB |
| `shilian-app/android/capacitor-cordova-android-plugins/`、`app/src/main/assets/public/`、`assets/capacitor.*.json`、`res/xml/config.xml` | `cap sync` 自动生成 | 可重建 |
| 工作区其它内容：`_shared/`、`projects/`、`_shots/`、`_vendor/`、`.dsh-project-memory/`、`page-settings.json`、`_diag_slow.ps1` | 与食练无关 | 属于 DSH 运行文件/其他任务 |

> 根 `.gitignore` 已用「根层全部排除 + 白名单」的方式只放行食练两个目录，上述内容默认进不了仓库。

---

## 5. 格式约束（提交规范）

### 5.1 文件格式

| 项目 | 约定 |
|---|---|
| 编码 | UTF-8（无 BOM） |
| 换行 | `.md` / `.js` / `.mjs` / `.json` / `.html` / `.css` 用 **LF**；`.bat` / `.gradle` 可用 CRLF |
| 命名 | 目录与文件用 **kebab-case**（如 `train-session.css`）；Android 资源按系统规范（`ic_launcher` 等） |
| 单文件大小 | ≤ 5 MB；图片建议 ≤ 2 MB；APK 不进 git |
| 生成物 | 一律不提交（依赖、`www/`、`build/`、`dist/`、缓存） |

### 5.2 提交信息（Conventional Commits）

格式：`<type>: <中文简述>`

| type | 用途 |
|---|---|
| `feat` | 新功能（如 `feat: 首页支持长按隐藏`） |
| `fix` | 修缺陷（如 `fix: 休息日不再显示假组数`） |
| `docs` | 文档（如 `docs: 更新 HANDOFF 到 0.5.11`） |
| `build` | 构建/依赖（如 `build: 升级 Capacitor 7`） |
| `refactor` | 重构（不改行为） |
| `chore` | 杂项（如 `chore: 首次提交`） |

要求：一次提交只做一件事；正文写清「改了什么、为什么」；不要提交调试残留。

### 5.3 版本号三处同步（发版必查）

1. `shilian-app/package.json` → `"version"`
2. `shilian-app/android/app/build.gradle` → `versionName` / `versionCode`（每次发版 versionCode +1）
3. `README.md` → 「当前版本」

Git tag 与 `versionName` 一致：`0.5.11` → `v0.5.11`。

### 5.4 README 固定结构

一句话简介 → 功能列表 → 目录结构 → 本地构建（前置/命令/产物）→ 换机器构建（环境变量）→ 签名密钥说明 → 数据源与隐私 → License。

### 5.5 分支

- `main`：始终可构建的稳定版
- `feat/xxx`、`fix/xxx`：开发分支，合并前跑 `node tools/check-web.mjs`
- 自用单人开发可直接在 `main` 提交，但发版必须打 tag

---

## 6. 上传前需要处理的 4 处（本仓库实测）

| # | 位置 | 问题 | 建议 |
|---|---|---|---|
| 1 | `shilian-app/tools/build-apk.mjs:21-27` | 原为 3 处硬编码本机构建路径 | 已改为环境变量优先（`SHILIAN_JDK` / `SHILIAN_SDK` / `SHILIAN_GRADLE_BAT` / `SHILIAN_GRADLE_HOME`），公开副本未设置会明确报错 |
| 2 | `design-diet-fitness/HANDOFF-ANDROID.md` | 含本机绝对路径、keystore 明文口令、证书 DN 中的真实姓名 | **已脱敏**：路径 → `<项目根>` / `<JDK路径>` / `<Android SDK路径>`；口令 → “见本机 keystore.properties”；姓名 → `<姓名>` |
| 3 | `README.md` | 版本仍写 0.5.3、23 屏 | 已更新为 0.5.11、26 屏 |
| 4 | 根 `.gitignore` | 未排除 `shilian-app/.dsh-project-memory/`、`.gradle-home/`，且新文档不在白名单 | 已补 4 条规则 |

---

## 7. 上传步骤（Windows）

> 本机 PATH 里目前**没有 git**。先安装 [Git for Windows](https://git-scm.com/download/win)，或用 GitHub Desktop。

> **只上传 `shilian-github` 副本**：根目录的 `design-diet-fitness/HANDOFF-ANDROID.md` 仍是本地工作版（保留本机绝对路径），不要直接拿根目录 `git init`。

```powershell
# 1) 进入仓库根（一定要是 default-workspace，两个目录的父级）
cd C:\Users\<用户名>\Documents\deepseek-harness\default-workspace\shilian-github

# 2) 初始化
git init -b main
git config user.name  "你的名字"
git config user.email "你的邮箱"

# 3) 暂存并自检（关键：确认没有密钥/配置/产物）
git add -A
git status --short

# 4) 首次提交
git commit -m "chore: 首次提交食练 0.5.11 源码"

# 5) 关联远程并推送（先在 GitHub 建空仓库，不要勾选 README/.gitignore）
git remote add origin https://github.com/<你的用户名>/shilian.git
git push -u origin main
```

发版：

```powershell
git tag v0.5.11
git push origin v0.5.11
# 然后在 GitHub → Releases → Draft a new release → 选 v0.5.11 → 上传 dist\食练-0.5.11-release.apk
```

---

## 8. 上传前自检清单

- [ ] `git status --short` 中没有 `keystore`、`keystore.properties`、`local.properties`、`.npmrc`
- [ ] `git ls-files | Select-String "jks|keystore|local.properties|node_modules|\.dsh-project-memory"` 无输出
- [ ] `git ls-files | Measure-Object` 约 149 个文件、总体积约 1.83 MB
- [ ] `README.md` 版本 = `0.5.11`，设计稿 = 26 屏
- [ ] `build-apk.mjs` 工具链路径已支持环境变量（或明确标注仅作者本机可用）
- [ ] HANDOFF 中本机绝对路径已按需脱敏
- [ ] 仓库可见性设为 **Private**（推荐）
- [ ] Releases 已上传 `食练-0.5.11-release.apk`

---

## 9. License 与素材

- **已写入 MIT License**：仓库根有 `LICENSE` 文件，`README.md` 末尾也附了完整 MIT 文本。Copyright (c) 2026 食练 App 作者。
- 想把版权人改成自己的 GitHub 用户名，改 `LICENSE` 第 3 行即可。
- 图片素材：`design-diet-fitness/assets/*.jpg` 为 AI 生成图，无第三方版权；`icons.svg` 为自制图标。
- 包名 `com.hojhz.shilian` 含姓名拼音。若公开且介意，可改 appId 重新打包；但**改包名会导致无法覆盖安装旧版**（本地数据会清空），自用建议保持 Private。

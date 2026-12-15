# 交接：食练 → 安卓 App（自用）

> 新会话第一句直接说：**「读 design-diet-fitness/HANDOFF-ANDROID.md，我们继续做安卓自用版」**  
> 这份文件是唯一可信的状态源；对话里说的不算。

## 一、这件事现在到哪了

| 项                              | 状态                                                                                                                                                                                                                                                                                                                                                     |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 设计稿（H5，375×812 miniprogram 观感） | **26 屏，已完工并校验通过**                                                                                                                                                                                                                                                                                                                                      |
|                                |                                                                                                                                                                                                                                                                                                                                                        |
| Capacitor 安卓壳                  | **已跑通**，工程在 `shilian-app/`                                                                                                                                                                                                                                                                                                                             |
| 24 屏接真数据                       | **已完成**（训练五页 + 数据页 + 导出/备份 + 通知）                                                                                                                                                                                                                                                                                                                       |
| 渲染审计 + 缺陷修复                    | **已完成**，20 屏 × 375×812 全绿（见 6.0）                                                                                                                                                                                                                                                                                                                       |
| 文案去微信化                         | **已完成**：静态 HTML 与运行时替换双管齐下（见 6.2）                                                                                                                                                                                                                                                                                                                      |
| 应用图标 / 启动屏 / 主题色               | **已换成深色 #18181B**（原来是蓝底白字，与设计稿不符）                                                                                                                                                                                                                                                                                                                      |
| 正式签名 APK                       | **已出包**：`shilian-app/dist/shilian-0.5.23-release.apk`（5.82 MB / 6,098,507 字节，versionCode 28，versionName **0.5.23**，包名 com.hojhz.shilian）——0.5.18 V2 应用内更新（DownloadManager + FileProvider，见 4.10）；0.5.17 App 内检查更新（GitHub Releases，见 4.9）；0.5.16 在线搜索限中国商品 + 3274 条中餐菜品（见 4.8）；0.5.15 品牌前缀（见 4.7）；0.5.14 份量弹窗（见 4.6）；0.5.13 搜索提速 + 食物库 1776 条（见 4.5）；GitHub Release 一律按实际版本号（App 的 versionName，如 0.5.15）命名和发布，不要自拟 1.0.x 号段。 |
| 真机验证                           | **用户明确不需要**（2026-12-13：「不需要真机验收，不需要测试」）—— 出包即交付，不再跑 6.3 那套验收流程                                                                                                                                                                                                                                                                                         |

## 二、文件在哪

### 2.1 设计稿（源，别删）

`<项目根>\design-diet-fitness`

```
design-diet-fitness/
├── tokens.css          # 设计变量（颜色/字号/圆角/间距），浅深色两套
├── app.css             # 全部共享样式
├── plan-data.js        # window.PLAN：动作库、默认计划、草稿读写
├── icons.svg           # 25 个 tabler symbol
├── components/         # mp-top.html / mp-tabbar.html
├── page-settings.json  # 26 屏注册表
└── *.html              # 26 屏
```

### 2.2 安卓工程（干活的地方）

`<项目根>\shilian-app`

```
shilian-app/
├── web/                     # 覆盖层：构建期盖到 www/ 上，设计稿本身不动
│   ├── store.js             # localStorage ↔ 文件双向镜像（DATA/store.json）
│   ├── sl-data.js           # 饮食/体重/目标数据层 window.SLD
│   ├── sl-train.js          # 训练会话数据层 window.SLT
│   ├── sl-notify.js         # 本地通知排程 window.SLN
│   ├── shell.js / shell.css # WebView 适配（安全区、返回键、状态栏、启动遮罩）
│   ├── train-session.css    # 训练页专用样式
│   ├── privacy.html / remind-allow.html / remind-preview.html   # 重写过的整页
│   └── pages/*.js           # 16 个页面的接线脚本
├── tools/
│   ├── build-web.mjs        # design-diet-fitness → www/（展开组件、注入、去死链）
│   ├── build-apk.mjs        # 一键 build-web → cap sync → gradle assembleRelease
│   ├── make-icons.py        # 生成图标/启动图/通知小图标
│   ├── check-web.mjs / check-icons.mjs / patch-icons.mjs / probe.mjs / dl.mjs
├── www/                     # 构建产物（每次 build 全量重建，别手改）
├── android/                 # Capacitor 生成的原生工程
│   ├── keystore/shilian-release.jks     # 正式签名密钥（务必备份）
│   ├── keystore.properties              # 密钥口令
│   └── app/build/outputs/apk/release/app-release.apk
└── dist/食练-0.5.3-release.apk          # 拷贝出来的成品（0.3.0 / 0.4.0 / 0.5.0 / 0.5.1 / 0.5.2 也留着）
```

## 三、已定的事实（别推翻重来）

- 视觉方向已锁定：暖白底、单一黑色主色、无渐变无阴影堆叠、数字用 tabular-nums。
- 单位：375 宽设计稿，1rpx = 0.5px；现有 CSS 全部是 px，不用换算。
- **数据双写**：页面照旧用 `localStorage`，`store.js` 在后台把它整体镜像到 `Directory.Data/store.json`，页面代码零改动。启动时先水合再放行页面脚本（`type="text/sl-deferred"`）。
- **构建期改写**：`build-web.mjs` 会展开 `<c-mp-top>` / `<c-mp-tabbar>`、注入脚本、把 `home-b.html` 改名成 `index.html`、去掉微信专属屏（`login` / `remind-follow` / `remind-ics`）并把链接改到替代页。所以 **`www/` 是生成物，永远改 `web/` 和 `design-diet-fitness/`**。
- 训练数据模型：会话 `{ d, nm, start, end, ex:[{ id, target:{sets,reps,kg}, log:[{kg,reps,at}] }] }`，存 `localStorage['sl.sess.v1']`；运动消耗写 `sl.burn.<日期>`。
- 训练计划模型：`{ nm, days:[ { id, nm, wd, ex:[ {id, sets, reps, kg, prog} ] } ] }`，`wd` 是 0–6（周一=0）。
- 签名：`com.hojhz.shilian`（2026-12-13 起，原 `com.wangxin.shilian` 旧包留作对照）/ keystore 口令见本机 `keystore.properties`（自用，别再生成第二个，否则覆盖安装会失败）。
- **版本号只有一个来源**：`android/app/build.gradle` 的 `versionName`。`build-web.mjs` 读它生成 `window.SL_VER` 注入每个页面，`about.js` / `me.js` 都用 `window.SL_VER`，别再在 JS/HTML 里写死版本号。
- **页面初始状态由构建期决定**：设计稿里的 `<html data-state="...">` 是预览开关（比如 `train-edit.html` 的 `sheet` 会一进去就弹操作面板）。`build-web.mjs` 的 `RESET_STATE` 表统一压回：`me.html` → `user`，其余 → `default`。新加页面如果设计稿带状态，记得往表里补一条。

## 四、怎么出包 / 怎么装

```powershell
cd <项目根>\shilian-app
node tools\build-apk.mjs           # release，正式签名
node tools\build-apk.mjs debug     # 调试包
```

脚本内部把 JDK / SDK / GRADLE_USER_HOME 都写死了：

- JDK `<JDK路径>`
- SDK `<Android SDK路径>`（platforms/android-35、build-tools 35.0.0）
- Gradle 缓存 `<Gradle缓存路径>`

装到手机（USB 调试打开）：

```powershell
& "<Android SDK路径>\platform-tools\adb.exe" install -r "dist\食练-0.5.4-release.apk"
```

或者把 apk 传手机点击安装（需要在系统里允许「安装未知来源」）。

## 六、下一步（按顺序）

### 6.0 0.4.0 这轮修了什么（别改回去）

1. **`toast` 全局未定义** —— `meal-add` / `train-session` 里调 `toast(...)` 会抛错。已在 `web/shell.js` 的 `go()` 前挂 `window.toast`（懒建 `#slToast`，`bottom: calc(28px + env(safe-area-inset-bottom))`，2s 淡出）。页面内如果自己有局部 `toast`，会自然遮蔽全局，没影响。
2. **`me.html` 登录态被自己删掉** —— `me.js` 原来先设 `data-state='user'` 又 `removeAttribute('data-state')`，导致「未登录」和「示例用户」两套内容同时显示。现在只留 `setAttribute('data-state','user')`。
3. **`.me-login` 在 user 态被 CSS 隐藏** —— 这个按钮被复用成「记体重」入口，但 `html[data-state="user"] .me-login{display:none}` 把它藏了。已在 `web/shell.css` 末尾覆盖回 `display:block`。
4. **`train-edit.html` 一进去就弹面板** —— 见第三节「页面初始状态」。
5. **`train-plan.js` 周条不认周起始偏好** —— 原来固定周一起，用户选周日起还是按周一排。现在按 `SLP.weekStart()` 算 `order` 数组，但 `wd` 存储仍是「周一=0」，没动数据模型。
6. **版本号三处对不上**（0.3.0 / 0.2.0 / 0.1.0）—— 改成构建期注入 `window.SL_VER`，见第三节。

审计手段：`check_design` 20 屏 × 375×812 全通过；`look_design` 逐屏看图；`node --check` 全部脚本通过。**注意本机没有 npm**，装不了 jsdom，DOM 级自动化冒烟做不了，只能靠无头浏览器截图人工审。

### 6.2 0.5.0 这轮改了什么（别改回去）

1. **图标/启动屏/主题色换成设计稿的黑白调** —— 原来 `make-icons.py` 里 `ACCENT = (37,99,235)` 是蓝底白字，跟暖白+纯黑的设计稿不是一路。现在 `ACCENT = (24,24,27)`（#18181B），`values/ic_launcher_background.xml` 与 `values/colors.xml` 的 colorPrimary/colorPrimaryDark/colorAccent 同步改成 #18181B，`splashBackground` 保持 #FAFAF9。**重生成图标必须用 dsh 自带 python**（系统 python 没装 PIL）：  
   `<DSH运行时>\python\python.exe tools\make-icons.py`
2. **导出页加了显式的「从备份恢复」入口** —— 原来恢复藏在「长按标题 3 秒」，自用版根本找不到。`web/pages/data-export.js` 新增 `restoreFromFile()` / `mountRestoreRow()`，在 `#exList` 后面插一个 `<button class="ex-li ex-restore">`（样式在 `web/shell.css` 第 8 节，虚线边框）。
3. **文案全面去微信化，分两层做**：
   - **运行时**：`pages/remind.js` 把 `.rm-intro`、`#mpCard`、`.rm-foot`、「在微信里收」章节标题整块换成本地通知的说法；`pages/about.js` 把「公众号」章节换成「数据在哪」；`pages/data-export.js` 换掉 `.ex-note` 页脚。
   - **构建期**：`tools/build-web.mjs` 的 `processHtml` 里加了一批 `html.replace(...)`，把**纯静态**的那些先换掉。原因有两个：页面脚本要等 store 水合完才跑，中间会闪一下旧文案；而且验证时 grep 产物会误判成「没改」。
     |   |   |   |   |
     | - | - | - | - |
   - **验证口径**：解包 APK 后 grep `assets/public/*.html` 里不能有 `微信「文件」|在微信里收|订阅消息|长按标题选`。`about.html` 第 38 行那条 `/* 公众号卡 */` 是 CSS 注释，无影响。
4. **`tools/preview.mjs`（截图夹具，不进 APK）** —— `gate()` 在无 profile 时会把任何页重定向到 onboarding，导致 `look_design` 截出来全是同一屏。这个脚本把 `www/` 复制到 `.preview/`，关掉 `gate()` 并注入 seed 数据（profile/goal/weight/meal 四类键）。**seed 的键名有坑**：`sl.goal.v1` 的 `start` 是起始体重数值不是日期；体重键是 `sl.weight.v1` 不是 `sl.wt.v1`，格式 `[{d,kg}]`；日期锚点只在 `profile.start`。
5. **跨零点自动换日** —— `web/shell.js` 的 `checkDay()` 记加载时的日期键，`visibilitychange → visible` 时发现变了就 `location.reload()`，避免第二天打开还显示「今天」的旧数据。

审计手段：`check_design` 15 屏全通过；`look_design` 逐屏看过 remind / remind-allow / remind-time / remind-preview / data-export / about / me；`node tools/_smoke-pages.js` 全 PASS。

### 6.3 真机验收（用户明确说不需要，保留备查）

> **2026-12-13 用户明确说：「不需要真机验收，不需要测试」。** 以下流程不要再主动跑，除非用户改口。

1. **真机跑一遍 24 屏**，重点看：状态栏安全区、底部 tabbar 是否被手势条压住、滚动回弹、输入框弹起时底栏是否上移、字体（安卓没有 PingFang，已兜底到 Noto Sans CJK）。
2. 接通知后验一遍：改提醒时间 → 退到后台 → 到点是否真响；点通知是否跳到对应页。
3. 数据落盘验一遍：填几条记录 → 杀进程重开 → 数据还在；导出 JSON → 清数据 → 恢复。
4. 有问题记到第七节，别在对话里散着。


### 6.4 「我的」页体重卡重做（0.5.1 起带上）

**问题**：`me.html` 里 `.me-login` 那条「登录 / 注册」是整条 327×44 的描边胶囊，`pages/me.js` 直接复用它当记体重入口（`login.textContent = '最近 74.7 kg · 记一次'`），结果又长又空、没有主次。

**现在的做法**（`design-diet-fitness/me.html` + `shilian-app/web/pages/me.js`）：

- 删掉 `.me-login`，换成 `<section class="card me-wt" id="wtCard" role="button" tabindex="0">`：左上小标题「当前体重」、右侧实心黑胶囊「+ 记一次」（纯视觉提示，`.me-wt-add` 是 `<span>` 不是 `<button>`）、下面 28px 大号数字 + 右侧「比起始 −1.7 kg」。
- **整张卡是点击区**，不是那个 71×30 的小胶囊 —— 之前做成独立按钮，`check_design` 报「点击区 71×30 < 44×44」。现在卡高 ~62px，点哪都能开记录面板；`keydown` 补了 Enter / Space。  
  |  |  |  |  
  | --- | --- | --- |
- 差值用 `goal.start`（起始体重数值）算，`|diff| < 0.05` 显示「与起始持平」，否则绿 `is-down` / 橙 `is-up`；单位跟随 `P.wu()`（kg / 斤 / lb）。
- 无记录时数字显示 `—`、右侧「还没记过」。
- 入口 `weightSheet()` 逻辑没动，仍是底部弹层写 `sl.weight.v1`。

**弹层里的输入框也改了**（同一个 `weightSheet()`）：

- 原来是一个 12px 圆角、浅灰底的方框，里面塞 24px 数字 + 右侧单位。改成 **999px 全圆角胶囊**（335×63 → 高度由 `min-height:44px` 的 input 撑开），数字提到 26px 加 `letter-spacing:-.02em`，单位 `padding-top:6px` 做基线微调。
- **系统 focus ring 会落在 input 上把圆角切掉**（截图里那个蓝框就是这么来的）。现在 `#wtField` 是带 `1.5px solid transparent` 边框的胶囊，`focus` 时把边框染成 `--color-primary`、底色换成白，input 自己 `outline:0`。
- 「保存」按钮从 `--color-accent`（#2563EB 蓝）改成 `--color-primary`（#18181B 黑）+ `--color-primary-ink` 白字，跟体重卡右侧那颗胶囊同色。
- 因为弹层是 JS 动态建的、靠点击触发，`look_design` 截不到，所以在 `tools/preview.mjs` 里多生成一屏 **`me-wt.html`**（每 20ms 点一次 `#wtCard`，直到 `#wtIn` 出现为止，因为监听器要等 `me.js` 水合完才绑上）。截图验收走这一屏。

**验证**：`node tools/_smoke-pages.js` 全 PASS；`check_design` me.html 两态零问题；`look_design` 逐屏看过。  
**出包**：已随 `dist/食练-0.5.3-release.apk`（versionCode 8）出包，包内 `pages/me.js` 含 `wtCard` 5 次 / `wtField` 2 次，`me.html` 含 `me-wt-add`。


### 6.6 假数据清理 + 围度打通（0.5.3）

用户报：「数据里面的最近记录还有假数据，围度部分还是有问题」。

**假数据从哪来的**：不是设计稿，是 0.3.x 的 `seed()` 往库里写死的 9 条体重（`77.6/77.2/77.5/77.0/76.8/76.9/76.7/76.6/76.4`；日期偏移 `[56,49,42,35,28,21,14,7,1]` 天，末两条相隔 6 天）。这些一旦落进 `store.json` 就永久留着 —— 新版 `seed()` 只打 `sl.seed.v1` 标记、不写数据，也清不掉旧数据。

**清法（`web/sl-data.js` 的 `migrate()`）**：按指纹认，三个条件同时成立才删 —— 正好 9 条 + kg 值集合完全等于那 9 个数 + 日期升序后的间隔依次为七个 7 天、最后 6 天（旧 seed 偏移 `[56,49,42,35,28,21,14,7,1]` 天）。删完打 `sl.migr.v1` 标记（带 `wiped` 条数），只跑一次。`me.js` 读 `SLD.legacyWiped()`，>0 时在「我的」页插一条说明，免得用户以为丢数据。

**围度原来完全没有数据层**，只有 `pages/data-trend.js` 的显示逻辑和设计稿里写死的「84 → 82 cm」。补的：

- `sl-data.js`：`sl.girth.v1` 按部位分序列 `{waist:[{d,cm}],chest:[],hip:[],arm:[]}`（四个部位不是每次一起量，横表会到处空着）。`GIRTH_PARTS` 四个部位带 `hint`（肚脐水平一圈 / 乳头水平一圈 / 臀部最粗处 / 上臂放松最粗处）。`addGirth(part,cm,d)` 同部位同日覆盖、范围 10–250 cm。`girthLatest()` 返回 `{id,nm,hint,n,last,first,diff}`，`diff` 只在 `n>1` 时算。
- `sl-pref.js`：`g/gu/gf` —— 围度固定 cm，**不跟体重偏好走**（量腰围的人不会用 lb 报腰围），只有 `system==='imperial'` 才换 in。
- `pages/data-trend.js`：girth tab 头部取「腰围，没量过腰围就退到最近量过的部位」；`girthChart()` 画腰围折线带面积填充，不足两次给提示；`girthSheet(partId)` 底部弹层（部位胶囊切换 + 999px 输入胶囊 + 44px 按钮）；「最近记录」在 girth tab 下改成「最近围度」，聚合全部位按日期倒序取 12 条，逐条往后找同部位的上一条算差；底部 CTA 改「记录围度」并开弹层。
- `pages/data-export.js`：CSV 的「体重」段后追加围度长表 `日期,部位,围度cm`；行数统计把围度算进 `weight` 那一格。
- `exportJSON()` 升 `ver:3` 带 `girth`；`restoreJSON()` 恢复围度；`clearAll()` 清 `K_GIRTH`。

**同时清掉的设计稿静态假数**：`data-trend.html` 的 hero 大数字、整段折线 SVG、目标进度条、三条假围度行、两条假最近记录全部改成空壳（运行时由 JS 填）；`me.html` 的 `76.4` 保留（`me.js` 首帧就覆盖，且是引导页的占位参考值）。

**踩的坑**：

- `Set-Content` 改 `build.gradle` 会加 UTF-8 BOM，Gradle 直接 `Unexpected character: '﻿'` 编译失败。要改就用 `[System.IO.File]::WriteAllText` + `New-Object System.Text.UTF8Encoding($false)`，或用 edit 工具。
- `look_design` 不认 `#girth` / `?tab=girth`，也不认新生成的屏（要重新 `preview_page` 一次才认目录里的新文件）。`tab` 变量在 `pages/data-trend.js` 里，改 HTML 字符串没用 —— 要在预览夹具里注入 `window.__SL_TAB='girth'`。
- 弹层夹具不能一加载就点 CTA：那时 `data-trend.js` 还没改写 `href`（静态是 `me.html`），点下去直接跳走。要等 `.dt-girth [data-girth]` 出现（页面脚本已接管）再点。

**验证**：`check_design` data-trend / data-trend-girth / data-export / me 全通过；`_smoke-profile.js` 新增 [8] 指纹清理、[9] 真人数据不误删、[10] 同日覆盖三组用例全 PASS；`_smoke-pages.js` / `_smoke-calc.js` 全 PASS。另按旧 seed 实际偏移 `[56,49,42,35,28,21,14,7,1]` 修正日期指纹，解决末两条相隔 6 天导致漏清的问题；三套冒烟与 release 重建再次通过。



### 6.7 0.5.4 这轮加了什么（在线动作库 / 自定义食物 / 餐照 / 健康数据）

**1. 在线动作库**（`shilian-app/web/sl-exercise.js`，新文件）

- 数据源 `free-exercise-db`（yuhonas），三级兜底：`cdn.jsdelivr.net` → `fastly.jsdelivr.net` → `raw.githubusercontent.com`，单源 15s 超时，成功后整库落 `localStorage['sl.exercise.remote.v1']`，TTL 7 天。
- 实测：`https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@main/dist/exercises.json` → 200 / 1,008,897 B / 1.08s / `Access-Control-Allow-Origin: *`。**只写 raw.githubusercontent.com 在国内网络等于动作库永远空**，所以必须 CDN 优先。  
  |  |  |  |  |  |  |  |  
  | --- | --- | --- | --- | --- | --- | --- |
- 转换：`convert()` 产出与 `PLAN.LIB` 同形的 `{id:'on-'+slug, nm, mg, eq, kcal, main:false, tip:'', online:true}`；肌群映射 `chest→胸 / biceps|triceps|forearms→手臂 / quadriceps|hamstrings|glutes|calf→腿 / lats|back→背 / abdominals→核心 / shoulder→肩`，器械映射 `body only→自重 / dumbbell→哑铃 / barbell→杠铃 / cable→绳索 / machine→器械 / band→弹力带 / kettlebell→壶铃`。
- `wrapEx()` 包装 `PLAN.ex()`，训练会话里能查到在线动作（`train-session.js` 按 id 取动作，不包装会找不到）。
- 接口：`window.SLE = { ensure, refresh, items, status, KEY, SRC, SOURCES }`。
- UI：`design-diet-fitness/exercise-picker.html` 三个 chip 切源 —— `epLocal` / `epOnline` / `epRefresh`，`paintSrc()` 里 `$('epRefresh').hidden = src !== 'online'`。入口 `train-day.html:206` `#tdAdd` → `exercise-picker.html?d=<dayId>`，`train-day.html:274` 的 `swap` 也走同一屏。

**2. 自定义食物**（`shilian-app/web/pages/custom-food.js` + `design-diet-fitness/custom-food.html`，新文件）

- 数据层 `sl-data.js`：`K_CUSTOM_FOOD='sl.food.custom.v1'`、`CUSTOM_FOOD`、`customFoods()` / `customFood(id)`；搜索池 `var pool = FOOD.concat(CUSTOM_FOOD)`。
- 字段全按「每 100g」存：`{id, nm, cat, kcal, p, c, f, g}`，`g` 是常用份量（默认 100）。
- 分类下拉跳过「常吃」（那是自动聚合出来的，不能手写）。
- 入口 `meal-search.html:104` 的 `#msCustom`，保存后回搜索页立即可搜。
- 行内按钮点击区：`.cf-del` 外层 44×44 透明 + `::before` 画 32×32 圆底；`.cf-edit` `min-width/min-height` 都 44px。`check_design` 已全绿。

**3. 餐照留档**（`web/sl-photo.js` + `pages/meal-add.js` + `pages/meal-log.js`）

- **只做拍照存档，不做识别** —— 识别需要视觉模型 key，本机没有。`meal-add` 的「拍照识别」标签已改成「拍照留档」。
- `SLPH` 接口：`native()`、`shot()`（调系统相机）、`album()`（相册选图）、`url(name)` / `urls(names)`（把文件名换成 WebView 能显示的地址）。照片落在 `Directory.Data/photos/`，记录里只存文件名。
- 列表缩略图 36×36（`meal-log.html` `.ml-thumb`），`.ma-pic-del` 44×44 点击区。

**4. 健康数据（Health Connect）**（`web/sl-health.js` + `pages/health-connect.js` + `android/app/src/main/java/.../plugins/HealthConnectPlugin.java`）

- `minSdk` 从 23 提到 **26**（Health Connect 要求）。**读步数方案**：国行小米运动健康只向 HC 共享「步数」，**不写「活跃消耗/卡路里」**——所以先读 `ActiveCaloriesBurnedRecord`（HC 真有就用精确值），为空则退回 `readSteps` 用 `Math.round(0.00057 × 体重kg × 步数)` 折算（`sl-health.js` 的 `sync()` / `kcalFromSteps()`）。
- 首页运动抵扣取 `max(训练估算, HC 实测/步数折算)`（`pages/home.js:19`）；「我的」页有入口（`pages/me.js:133-139`）。
- **模拟器（MuMu）没有 Health Connect 服务**，授权链路只能在真机验。

**4.1 【0.5.8 修】步数一直读不到的真因：Manifest 漏声明 `READ_STEPS`**

- 症状：`requestPermission()` 秒回、不弹 HC 授权窗，`granted` 只含卡路里；`readSteps()` 永远 `{authorized:false}`；首页「运动抵扣」恒为 0。
- 真因：`android/app/src/main/AndroidManifest.xml` 原来只写了 `<uses-permission android:name="android.permission.health.READ_ACTIVE_CALORIES_BURNED"/>`，**漏了 `READ_STEPS`**。Health Connect 规定每个要读的类型都必须在 manifest 用 `uses-permission` 声明，系统才纳入可授权范围；漏声明 → `requestPermission` 静默丢掉该权限（不报错、不弹窗），`readSteps` 永远 false。Java 插件 `READ_PERMS` 里加了 READ_STEPS 也没用，manifest 是硬门槛。
- 修：manifest 补一行 `<uses-permission android:name="android.permission.health.READ_STEPS" />`（与 `READ_ACTIVE_CALORIES_BURNED` 并列）。版本 0.5.7(12)→**0.5.8(13)**。
- 验证（真机 CDP）：补声明重装后 `SLH.requestPermission()` → `granted.all` 含 READ_STEPS、`readSteps:true`；`readSteps({dates:[...]})` → `{authorized:true, steps:{"2026-12-13":1435,...}}`；首页「运动抵扣 62 kcal」、`热量预算 1,932 = 目标 1,870 + 抵扣 62`。近 7 天步数 1435~~3886 步、折算 62~~169 kcal。
- 排查要点沉淀为技能 `capacitor-health-connect-not-native-false-negative`（含此 manifest 坑）。

**4.2 【0.5.9 / 0.5.10 修】再次同步重复弹授权 + 休息日残留假统计**

|   |   |   |
| - | - | - |

|  |  |  |
| --- | --- | --- |
- **"再次同步"又弹授权**：`web/pages/health-connect.js` 原来点按钮无条件先 `H.requestPermission()`，已授权也再拉一次 HC 授权页。改成先 `H.granted()` 判断：已授权（`readSteps||readCalories`）就跳过授权直接 `H.sync(30)`；未授权才请求。按钮文案按授权态在 `refresh()` 里同步（已授权显示「再次同步」，未授权「授权并同步」）。
- **休息日仍显示「2/4 组已完成 / 48 分 / 320」**：`design-diet-fitness/home-b.html` 的 `.hb-sess-steps` 三格是写死默认值（`2/4`、`48 分`、`320`），而 `web/pages/home.js` 在休息日（`day===null`）分支只改了标题/提示，没碰这三格 → 永远显示假数据。修：① 训练日才显示三格、休息日 `stepsRow.style.display='none'` 整行隐藏；② 三格默认值改成 `—`，避免水合前闪假数字；③ 训练日组数仍按 `SLT.all()[今天]` 的真实 log 数算（`doneSets/planSets`）。
- **瞬时「写入 0 天」**：页面加载时的后台同步与用户手点「再次同步」并发，两次并发读插件返回空。修：`web/sl-health.js` 的 `sync()` 加 `sync._inflight`/`_inflightN` 并发保护，同窗口复用同一 Promise。
- 验证（真机 CDP + 截图）：休息日首页 `h3=今天休息`、`.hb-sess-steps` `display:none`、三格值 `—`；健康页已授权时按钮=`再次同步`，点击后 `已同步·写入 9 天`、`topResumedActivity` 仍是 `MainActivity`（未弹 PermissionsActivity）；并发点也稳定 9 天。版本 0.5.9(14)→**0.5.10(15)**。

**4.3 【0.5.11 修】长按任意按钮弹 `.html` 地址提示**

- **现象**：长按页面按钮，浮出 `https://localhost/xxx.html` 的小菜单/预览。**成因**：页面很多"按钮"其实是 `<a href="xxx.html">` 链接（全站 148 个 `<a>` vs 89 个 `<button>`），Capacitor 用 `https://localhost/`(androidScheme=https) 加载本地 `www` 里的独立 `.html` 文件；Android WebView 默认对链接允许长按弹出上下文菜单显示其 URL，而 `MainActivity` 是默认 `BridgeActivity` 未拦截，CSS 的 `user-select:none`/`touch-callout:none`（`shell.css:52-54`）只能禁文字选择、管不了链接原生菜单。非 bug。
- **改法**（`android/app/src/main/java/com/hojhz/shilian/MainActivity.java`）：`onCreate` 里取 `getBridge().getWebView()`，`setOnLongClickListener` 返回 true 吞掉长按（仅 `HitTestResult.EDIT_TEXT_TYPE` 输入框放行，保留选词/粘贴），再 `setOnCreateContextMenuListener((v,m,i)->{})` 双保险，任何情况下不弹原生上下文菜单。轻点/滚动不受影响。
- 版本 0.5.10(15)→**0.5.11(16)**。注意：小米机 adb `input`/`monkey` 注入被 `INJECT_EVENTS` 拦截，**长按无法用脚本模拟**，只能靠用户真机长按确认；已验证 App 启动正常、轻点跳页正常（CDP dispatchTouchEvent 点击 `train-plan.html` 成功导航）。

**4.4 【0.5.12 修】输入框中间插字，字跑到末尾**

- **症状**：在搜索食物输入框里，把光标点到已输入文字的中间再打字，新字不在光标处，而是被拼到整串最后（如「鸡胸肉」的「鸡」后插「大」→「鸡胸肉大」）。
- **真因**：`shilian-app/capacitor.config.json` 的 `android.captureInput: true`。Capacitor 的 `CapacitorWebView.onCreateInputConnection` 在 captureInput 打开时返回简化版 `BaseInputConnection`；它的 `dispatchKeyEvent` 对 `KeyEvent.ACTION_MULTIPLE` 直接执行 `document.activeElement.value = document.activeElement.value + '…'` —— 整串重新赋值，光标必落到末尾。这是输入法提交文本的路径，所以中间插字永远追加到末尾（全 App 输入框都中招，不只搜索框）。
- **修**：`capacitor.config.json` 的 `captureInput` 改回 `false`（Capacitor 默认值，走 WebView 原生 InputConnection，支持组合输入与光标位置）。`capacitor sync android` 会把它写进 `android/app/src/main/assets/capacitor.config.json`（0.5.12 包内已确认 `captureInput: false`）。另把 `tools/build-apk.mjs` 的归档版本号改回读 `build.gradle` 的 `versionName`（唯一来源）。
- 版本 0.5.11(16)→**0.5.12(17)**。

**4.5 【0.5.13 改】搜索提速 + 本地食物库扩容**

- **搜索链路（`web/pages/meal-search.js` + `web/sl-data.js`）**：在线搜索的 `wait = Math.max(1800, 7000 - (Date.now() - lastRemoteAt))` 已删，改成停手 250ms 就发（仅 429 时 3s 退避）；新输入用 `AbortController` 中止旧请求（原 seq 挡回包保留）；`searchFoodOnline(q, page, signal)` 改 `page_size: 30` 并返回 `{foods, total, page}`，结果底部有「加载更多在线结果（已显示/总数）」按钮；在线搜索对所有分类生效（原来只 `常吃`）；查询级缓存 `sl.food.searchcache.v1` 7 天（`SLD.searchCacheGet / searchCachePut`），命中秒回。
- **食物库扩容**：`web/food-extra.js`（174,053 B，1714 条，`window.SL_FOOD_EXTRA` + `window.SL_FOOD_PY`）。数据来自《中国食物成分表标准版（第6版）》结构化版（`data/china-food-composition-full.csv`，Sanotsu/china-food-composition-data fixed_en），`tools/build-food-extra.py` 生成 1593 条 + 手工补常见家常菜/快餐/饮品/调味品 121 条。`FOOD.length` 62 → **1776**；`CATS` 加 `饮品`、`调味品`；`search()` 支持拼音全拼/首字母/别名，按 精确>前缀>包含>拼音 排序。
- **构建**：`build-web.mjs` 的 `HEAD_INJECT` 在 `sl-data.js` 前加 `<script src="food-extra.js"></script>`。
- 验证（CDP）：`鸡胸` → 4 条本地 · 21 条在线（共 501），点加载更多 21→50；`jixiongrou` → 鸡胸肉/香煎鸡胸肉；`蔬菜` 分类下搜「鸡蛋」→ 0 条本地 · 23 条在线（共 1146）。
- 版本 0.5.12(17)→**0.5.13(18)**。

**4.6 【0.5.14 改】点食物加号 → 份量选择改弹出窗口**

- `design-diet-fitness/meal-search.html`：`.ms-portion` 从页面内卡片改成 fixed 底部 sheet：`.ms-portion-bd` 遮罩 + `.card` 贴底（`border-radius:18px 18px 0 0`、`env(safe-area-inset-bottom)`），加「取消」按钮（`data-portion-close`），`role="dialog" aria-modal="true"`。
- `web/pages/meal-search.js`：`paintPortion()` 用 `data-open="true"` 控制显示（不再 `scrollIntoView`）；点结果 `[data-pick]` → 弹窗并 `input.blur()`；点遮罩 / 取消 / Escape 关闭（`curFood=null`）。
- 验证（CDP）：点结果 → `data-open` 生效、display block、panel 贴底；取消 / 遮罩 / Escape 都回到 display none。
- 版本 0.5.13(18)→**0.5.14(19)**。

**4.7 【0.5.15 改】在线搜索结果去掉品牌 `xx:` 前缀**

- `web/sl-data.js` 的 `searchFoodOnline()` 构造 `brands` 时先 `String(b).replace(/^\s*xx\s*:\s*/i, '').trim()`；数组和字符串两种 brands 都走同一处理。原因：Open Food Facts 的 brands taxonomy 是 language-less，词条统一带 `xx:` 前缀（见 brands.txt）。
- 版本 0.5.14(19)→**0.5.15(20)**。

**4.8 【0.5.16 改】在线搜索只取中国商品 + 接入 3274 条中餐菜品**

- **在线搜索过滤**：`web/sl-data.js` 的 `searchFoodOnline()` 把请求 q 从 `q` 改为 `q + ' countries:"en:china"'`。Open Food Facts 的 Search-a-licious 支持 Lucene 字段语法，`countries` 标签写法是 `en:china`；同一关键词的结果由 1254 条降到 72 条，减少国外商品噪音。
- **中餐菜品库**：新增 `data/china-recipes-3302.csv`（283,621 B，原始 3302 条，按菜名+菜系去重后 **3274** 条），来源 Scientific Data《3302 recipes in China》（DOI `10.1038/s41597-026-07432-8`，Figshare `29977027`）。`tools/build-food-dish.py` 生成 `web/food-dish.js`（448,428 B，`window.SL_FOOD_DISH`，列同 `EXTRA_FOOD`，id 为 `cdXXXX`）。
- **合并**：`web/sl-data.js` 在 `food-extra.js` 之后读取 `SL_FOOD_DISH`，并入 `FOOD`；`tools/build-web.mjs` 的 `HEAD_INJECT` 在 `food-extra.js` 后加 `<script src="food-dish.js"></script>`。`FOOD.length` 1776 → **5050**（基础 62 + 扩展 1714 + 菜品 3274），「菜品」分类 86 → **3360**。
- 验证（打包前，Node/页面脚本）：`清蒸鲈鱼` → 2 条；`鲁菜` → 519 条；APK 内 `assets/public/food-dish.js` 存在、`sl-data.js` 含 `countries:"en:china"`、`about.html` 版本 7 处为 0.5.16、0 处 0.5.15。
- 版本 0.5.15(20)→**0.5.16(21)**。

**4.9 【0.5.17 改】App 内检查更新（GitHub Releases）**

- **更新源**：`web/sl-update.js` 请求 `https://api.github.com/repos/hojhz/shilian/releases/latest`，读取 `tag_name`、`assets[]`、`size`、`digest`、`html_url`；只挑 `shilian-*-release.apk`。版本号做数字段比较，`localStorage` 按「当前版本」缓存 24h（`sl.update.release.v2`），避免 GitHub API 未登录 60 次/小时/IP 的限制。
- **关于页**：`design-diet-fitness/about.html` 的「检查更新」从静态 `div` 改成 `<a id="abUpdate">`；`web/pages/about.js` 接上「正在检查 / 已是最新 / 可更新 / 检查失败」四种状态。发现新版本时行副标题显示「版本 · 大小 · 点此下载」，点击走系统浏览器打开 APK；无更新或失败时点击打开 Releases 页面。Android/Capacitor 的 `launchIntent()` 会把外链交给系统浏览器，不在 WebView 内打开。
- **构建**：`tools/build-web.mjs` 的 `HEAD_INJECT` 注入 `<script src="sl-update.js"></script>`。
- **发版工具**：新增 `tools/release.mjs`，`npm run release` / `node tools/release.mjs "更新说明"`；读 `build.gradle` 的 versionName，使用已登录的 `gh` 创建 release（已存在则 `gh release upload --clobber`）。只上传 `dist/shilian-<version>-release.apk`；随后 `git add -A` → commit → `git push origin main` 同步源码（`--no-git` 可跳过）。
- **一键发版**：`tools/build-apk.mjs` 在 release 包归档后默认自动调用 `release.mjs --auto`，并同步 `package.json` / `README.md` / `GITHUB-UPLOAD.md` / 本文件的版本号与 SHA-256；`dist/` 自动清掉旧 APK。只想本地出包时加 `--no-publish`。
- **验证**：Node 模拟 release 0.5.15 时，当前 0.5.14 → `update`、当前 0.5.15 → `latest`；构建后 APK 内 `assets/public/sl-update.js` 存在、`about.html` 含 `id="abUpdate"`、版本 0.5.17 出现 7 次且无 0.5.16；预览页「已是最新」状态正常。
- **注意**：Android 不允许静默安装，用户仍需在系统安装器点一次「安装」；0.5.17 是最后一个需要手动安装的版本，之后从 App 内下载覆盖即可。GitHub API/下载在国内偶有波动，失败时回退到 Releases 页面。
- 版本 0.5.16(21)→**0.5.17(22)**。

**4.10 【0.5.18 改】V2 应用内更新：原生下载 + 安装器**

- 新增 `android/app/src/main/java/com/hojhz/shilian/plugins/UpdatePlugin.java`（`@CapacitorPlugin(name="Update")`），`MainActivity.onCreate` 里 `registerPlugin(UpdatePlugin.class)`。方法：`checkInstallPermission()` 查 `canRequestPackageInstalls()`；`openInstallSettings()` 打开 `ACTION_MANAGE_UNKNOWN_APP_SOURCES`；`downloadAndInstall({url,sha256,version,filename})` 用系统 `DownloadManager` 下载到 `external-files/Download/updates/`，每 300ms 查询并将 `percent/done/total` 通过 `notifyListeners("downloadProgress")` 回传；完成后校验 SHA-256，再用 `FileProvider` + `ACTION_VIEW` 拉起系统安装器。
- `AndroidManifest.xml` 加 `REQUEST_INSTALL_PACKAGES`；`res/xml/file_paths.xml` 加 `<external-files-path name="updates" path="." />`。
- 关于页 `about.html` 新增底部进度面板 `#abUpdSheet`（版本/说明/进度条/下载并安装/以后再说），`about.js` 在 `Capacitor.Plugins.Update` 可用时点「可更新」打开；没权限时提示并跳到「安装未知应用」设置页；非原生环境仍回退外链。
- 版本 0.5.17(22)→**0.5.18(23)**。

**4.11 【0.5.19 改】根治安卓手势返回「一步步回退」**

- **根因**：24 屏是独立 HTML，页面间用 `location.href` / `a href` 跳转，WebView history 里压进「访问过的每一页」；系统手势返回走 `history.back()`，于是 今日→记录→搜索→加餐 点进去要原路退 4 次。审计确认 18 个 page 脚本是匿名 IIFE、共享脚本还 monkey-patch localStorage，**硬合并成单 document 切页会重复绑定/层层嵌套**，故不改多页结构。
- **做法**：新增 `web/sl-nav.js`（`window.SLNav`，构建注入 HEAD_INJECT，在 shell.js 之前）。所有跳转统一走 `location.replace`，WebView history 永远一条；自建「返回目标栈」存 `sessionStorage['sl.nav.stack.v1']`，语义是「当前页按返回去哪」。`go()` 把当前页压栈、`tab` 切换/`reset` 清栈、`backTo(page)` 把目标页及其后中间页一起清掉、`back()` 弹栈顶跳转（tab 根退出、非 tab 回首页）。全局捕获 `a[href$=".html"]`，`.mp-back` 当返回。
- **改造点**：`web/shell.js` 的 backButton 与 gate()、`web/sl-notify.js`、`pages/{goal-edit,me,meal-add,meal-search,remind,train-session,train-template}.js`、设计稿 `exercise-picker/train-day/onboarding.html` 的内联跳转，全部改成 SLNav 优先 + `location.replace` 兜底。
- **验证**：Node 模拟栈流程 8 项全 PASS——记录流程保存后中间页清空、meal-log 返回一步到首页、训练完成栈清空回 tab 根、tab 切换/reset 清栈；`www/` 产物中裸 `location.href=` 仅剩导航层兜底一处。
- 给用户：往回滑页面更顺手：从记录、搜索这些页面往回退，直接回到上一页，不用一页页翻回去
- 版本 0.5.18(23)→**0.5.19(24)**。

**4.12 【0.5.20 改】关于页「更新内容」改成大白话 + 自动滚动**

- 新增 `web/sl-changelog.js`（数据源，JSON 兼容写法双引号）：`window.SL_CHANGELOG` 数组，每版 `{v,d,items[]}`，只写给用户看的大白话，不照搬 Release 技术说明。首版内置最近 5 个版本（0.5.15~0.5.19）。
- `web/pages/about.js` 的更新日志改为读该数组渲染最近 5 版，每版「版本号+日期」小标题 + 几条变化 + 末尾本机记录数统计；无数据源时用当前版本兜底。`design-diet-fitness/about.html` 加多版本分组样式（分隔线 + 留白）。`build-web.mjs` 的 HEAD_INJECT 注入 `sl-changelog.js`（在 sl-update 之后、sl-nav 之前）。
- `tools/release.mjs` 新增 `syncChangelog()`：发版时从 HANDOFF 当前版本段落里的 `- 给用户：xxx` 行取大白话（可多条），写入数组顶部、裁剪到最近 5 条；没有该标记行就不新增、只裁剪。以后每次发版只需在 HANDOFF 的 4.x 段落写一行「给用户」，App 内更新内容随版本自动滚动替换。
- **写「给用户」行的规矩**：大白话、1~3 条、只说「这版对你有什么变化」，不出现技术名词（DownloadManager、history、IIFE 之类）、不照搬 Release 正文。
- 给用户：关于页的「更新内容」现在写的是大白话，一次能看到最近 5 个版本都更新了啥；以后每次更新也会自动换上
- 版本 0.5.19(24)→**0.5.20(25)**。

**4.13~4.14 【0.5.21~0.5.22 重建】导航根治 + 录入食物二次失效修复**

背景：用户真机反馈「滑动返回还是乱跳」+「录入食物只有第一次能用，几乎不能用」。派 3 个子智能体并行审计（导航/脚本/构建），并用 MuMu 模拟器（127.0.0.1:16384，ADB）真机复现验证。

- **导航重建（`web/sl-nav.js` 重写）**：
  - 同页操作（换日期 `meal-log.html?date=`、换分栏 `data-trend.html?tab=`、换周 `train-plan.html?week=`、同页锚点）不再压栈/清栈，只 `location.replace` 刷新数据——0.5.19 把同页换日期当新导航压栈，才是「一步步回退」的真正来源。
  - 跨 tab 才清栈，用一次性 sessionStorage 标记（`sl.nav.tabswitch.v1`）区分「切 tab」与「同页 reload」，reload 不再误清栈。
  - 全局链接捕获加 `stopImmediatePropagation()`，杜绝「一次点击两次导航」；跳过 `data-add/data-pick/data-quick` 元素（页面自己的交互）。
  - `.mp-back` 优先用箭头自己声明的 href（21 页的显式返回目标生效），缺省才弹栈；`backTo()` 找不到目标时不再清空整栈。
  - 栈项保存完整 URL（含 hash），`back()` 遇到「目标==当前页」只弹栈不导航。
- **录入食物 P0 根因（`web/sl-data.js:391`）**：`recent()` 里 `var food = food(fid)` 局部变量遮蔽了 `function food(id)`，抛 `TypeError: food is not a function`。首次录入时无餐记录、循环不执行所以正常；保存一次后 `sl.meal.v1` 有数据，之后每次进搜索页 `paintRecent()` 命中该行抛错 → `paintChips/paintRecent/paintResults/paintPortion` 串行初始化被拦腰截断 → 残留设计稿静态假链接、`[data-pick]` 为 0 → 点加入被导航层当普通链接跳走、篮子永远为空。改名 `var f0 = food(fid)` 并加脏数据防御。
- **配套修复**：`web/pages/meal-search.js` 的份量 CTA 加 `href=javascript:void 0`（防导航抢跳丢 date/grp）、4 个 paint 包 try/catch（单点异常不拖垮整页）；删掉 5 个训练页设计稿里重复的 `<script src="plan-data.js">`（build 已在 head 注入一次，重复加载会让 `plan-data.js` 的 toast 覆盖 shell 的统一 toast）；`meal-add.html` 确认 CTA、`train-session.html` 跳过/结束 CTA 的 href 改 `javascript:void 0`。
- **真机验证（MuMu Android 12 + CDP）**：连续两轮「搜索→选食物→加入→确认」全部成功，第 2 轮搜索页 `picks=20 / quick=1`（证明 recent() 已不抛错）、每次确认后栈回落 `["index.html"]`；导航场景全 PASS——同页换日期栈不变、tab 切换清栈、me→about 返回一步回 me、data-trend 切分栏不清栈。
- 新增调试工具 `tools/cdp-eval.mjs`（通用 CDP evaluate，保留）；`tools/verify-flow.mjs` / `verify-nav.mjs` / `_eval.js` / `_verify2round.js` 为一次性验证脚本（可删）。
- 给用户：修好了两个大问题——往回退不再乱跳，录食物从第二次开始也能正常用了（之前是记过一次之后搜索页会出错）
- 版本 0.5.20(25)→**0.5.21(26)→0.5.22(27)**。

**4.15 【0.5.23 改】重写 App 内更新（之前是摆设）**

- **诊断（MuMu 真机 + curl 实测）**：`SLU.check(true)` 能拿到 0.5.22，但原生 `downloadAndInstall` 卡死——DownloadManager 直连 GitHub `release-assets.githubusercontent.com` 在国内 70s 无任何字节、下载目录空；`UpdatePlugin` 的轮询只认 SUCCESSFUL/FAILED，卡在 PENDING/RUNNING 就无限等、无超时、无提示。且 release notes 只显示「食练 0.5.22。」（`release.mjs` 用 CLI 参数优先，没带上 changelog 大白话）。当前版本=线上版本时永远「已是最新」，V2 下载面板用户从没见过。
- **UpdatePlugin.java 重写**：多镜像回退——`{url}`（官方直链）→ `ghfast.top` → `gh-proxy.com` → `ghproxy.net`；每个源 60s 总超时 + 30s 无字节进展即判失败换下一个；`downloadProgress` 事件带 `source/phase( downloading|switching )/percent/done/total`；下载目录 `external-files/Download/updates/`，SHA-256 校验通过才用 FileProvider + ACTION_VIEW 拉起系统安装器；权限不足 reject `NEED_INSTALL_PERMISSION`。
- **`sl-update.js`**：`notesFor(ver, rel)` 优先从 `window.SL_CHANGELOG` 取对应版本的大白话 items，`rel.body` 仅兜底。
- **`about.js` 更新面板**：进度条按通道/百分比/大小实时显示，换通道时提示「正在换一个下载通道」；权限不足→按钮变「去设置」；所有通道失败→按钮变「用浏览器打开下载页」（external 浏览器能走系统代理，比 DownloadManager 稳），面板文案用大白话。主按钮动作改为可变 `updAction`，避免 addEventListener 与 onclick 双触发。
- **真机验证（MuMu Android 12 + CDP）**：`SLU.check(true)` 正常拿到 0.5.23；notes 显示为 changelog 大白话；`downloadAndInstall` 实测下载完成 6,098,507 字节，设备端 SHA-256 `0e9502e8…f0f65` 与本地官方包完全一致（校验通过），`PackageInstallerActivity` 被成功拉起（安装器弹出）；进度事件 source/phase/percent 正常。首次安装仍需用户在系统设置里授权一次「安装未知应用」（已验证 `openInstallSettings()` 能打开该设置页并成功授权）。
- 给用户：更新功能重写了——下载会自动换通道、卡住不再干等，失败会给你浏览器下载的备用办法
- 版本 0.5.22(27)→**0.5.23(28)**。

**5. 构建期修的两个坑**

- `[hidden]` 失效：`.chip{display:inline-flex}` 盖掉了浏览器默认 `[hidden]{display:none}`，导致「刷新」按钮在「本地常用」下照样显示。已在 `design-diet-fitness/app.css` 顶部加 `[hidden] { display: none !important; }`。
- 静态版本号残留：`about.html` 写死 `0.1.0 / 体验版`，页面脚本跑了才改，水合前会闪旧数字，grep 产物也误判。现由 `tools/build-web.mjs` 在构建期统一替换成 `APP_VER`（读 `build.gradle` 的 `versionName`）。

**验证**：`check_design` custom-food / meal-add / meal-log / exercise-picker 全通过；APK 内 `assets/public` 24 个 html / 516 条目；`about.html` 里 `0.1.0` 出现 0 次、`0.5.4` 出现 7 次；签名证书 SHA-256 仍是 `1f5d138ab7f177231f22529b33aeb88ac4ba1288df32f2412050b99a52b3b3aa`（同一 keystore，覆盖安装不冲突）；`aapt2 dump badging` 确认 `versionCode='9' versionName='0.5.4' minSdkVersion:'26'`。

### 6.5 about / privacy 页文案改写（0.5.1 起，privacy 在 0.5.2）

用户要求把 about 页里所有「自用版 / 改了什么 / 逐项列用途」这类冗余副标题清掉，统一说成「本地版」。

**改的源文件**（`shilian-app/web/pages/about.js` + `design-diet-fitness/about.html`；`.preview` / `www` 是产物，改源文件才不会被构建覆盖）：

- `about.js`：`heroP` → `'版本 <b>'+VER+'</b> · 本地版'`；`.ab-ver` 的 sub → `'本地版'`、val → `VER + ' <span class="ab-tag">最新</span>'`；`.ab-ver + a.row .sub` → `VER`（去掉「改了什么」）；`.ab-static .sub` → `'本地版'`；更新日志标题 `'本地版 · ' + 年 + ' 月'`；页脚 `'食练 '+VER+' · 本地版<br>'`。
- `about.html` 删掉四条 `span.sub` 副标题整段：「收什么、存哪、谁能看」「使用范围和免责」「逐项列出用途」「删了就不能恢复」。
- 删掉 `about.js` 里 `delSub` 那段（内容是「在「我的」页最下面」）。
- 删掉更新日志第一条 `<li>改成安卓独立应用，不再依赖小程序审核与备案</li>`。更新日志现剩 7 条：数据本地存储 / 系统本地通知 / CSV+JSON 备份 / 目标按基础代谢 / 训练按日历 / 数据页训练分栏 / 当前本机记录数。
- 页面高 1758 → 1726。

**privacy 页（0.5.2 补上）**：`shilian-app/web/privacy.html` 两处「自用构建」改成「本地版」——第 93 行 `p.pv-meta`（「适用于「食练」安卓应用（本地版）」）与第 176 行 `p.pv-foot`（「本地版，无运营方、无备案号、无客服。」）。0.5.2 包内 `assets/public/privacy.html` 已验「自用」0 次、「本地版」2 次。

## 七、踩过的坑（照抄，别再犯）

### 7.1 CSS / 布局

- `.ed-sheet-panel button` 这种宽泛选择器会把步进器按钮撑满 → 一律写 `.ed-sheet-panel > button`
- 底部浮层要给固定操作栏留位：`padding-bottom: calc(103px + 10px)`
- `--color-muted-2` (#8E8E96) 做小字对比度只有 3.1:1，次要文字改用 `--color-muted`
- 周条里塞训练日名会竖排折行 → 只放「日数字 + 周字 + 圆点」
- 统计「动作数」别拿 `totalSets` 当 action 数量用
- 设计稿里 `.rm-mp-head` 的 `nm`/`sub` 是包在 `.grow` 里的上下两行；平铺成 flex 兄弟会把标题挤断行
- `.ml-chips` 是 `flex-wrap: nowrap`，接真数据多出一个「更早」就顶出屏幕 → 已在 shell.css 改成横向可滑

### 7.2 构建 / 工具

- **打包只生成一个**：`build-apk.mjs` 只归档 `dist/shilian-<version>-release.apk`（2026-12-15 用户定）；不再复制中文名/日期名副本。
- PATH 里**没有 npx**；node 在 `<DSH运行时>\node\bin\node.exe`
- cap 命令：`node node_modules\@capacitor\cli\bin\capacitor sync android`
- **`gradle` 的 `signingConfigs` 必须写在 `buildTypes` 前面** —— Groovy DSL 顺序求值，反了报 `Could not get unknown property 'release' for SigningConfig container`
- Node 里 `spawnSync('gradlew.bat')` 在 Windows 上直接失败（EINVAL）→ 必须走 `cmd /c gradlew.bat ...`
- pwsh 里 `Get-Content` / `ReadAllBytes` **必须用绝对路径**，相对路径会解析到 workspace 根
- `look_design` / `preview_page` **不认带 `?tab=` 的路径**；要预览某个 tab 只能临时改默认值再 build，看完改回来
- 中文在 pwsh 控制台显示乱码是控制台编码问题，文件本身 UTF-8 正常

### 7.3 安卓壳

- 设计稿的 `.sb`（44px 假状态栏）在真机上必须 `display:none`，否则顶栏被顶到刘海下
- 底部 tabbar/actionbar 原来硬编码 34px Home 指示条留白 → 换成 `env(safe-area-inset-bottom)`
- WebView 里 `:active` 有时不触发，可点元素统一 `touch-action: manipulation`
- Android 8+ 通知必须先 `createChannel`，否则静默丢弃
- Capacitor 的 `schedule.on.weekday + repeats` 在部分机型会立刻触发一次 → 显式给 `at`（下一次绝对时间）兜底
- **`android.captureInput: true` 必须关**：Capacitor 会换成简化 InputConnection，`ACTION_MULTIPLE` 走 `document.activeElement.value = value + chars`，输入法在文字中间插字会被追加到末尾（0.5.12 踩过）

### 7.4 版本号 / 构建期注入

- **pwsh 写文件会带 BOM**：`Set-Content` / `Out-File` 默认写 UTF-8 BOM，Gradle 直接报 `Unexpected character: '﻿' @ line 1, column 1`。改 gradle / json 一律用  
  `[System.IO.File]::WriteAllText($p, $t, (New-Object System.Text.UTF8Encoding($false)))`
- 已经被 BOM 污染的：`[System.IO.File]::ReadAllText($p)` 后 `$t.Substring(1)` 去掉首字符再写回。
- pwsh 里 `[System.IO.*]` **必须传绝对路径**，相对路径会解析到 workspace 根，报 `DirectoryNotFoundException`。
- 读取 APK 内容校验：`Add-Type -AssemblyName System.IO.Compression.FileSystem` 之后才能用 `[System.IO.Compression.ZipFile]::OpenRead`，否则 `TypeNotFound`。0.5.0 包内 `assets/public/` 有 22 个 html + 25 个 js，APK 总条目 508。
- **`Expand-Archive` 不认 `.apk` 后缀**（报「不是支持的存档文件格式」）：先 `Copy-Item dist\xxx.apk $env:TEMP\x.zip` 再展开，0.5.1 解出 `assets/public` 57 个文件。
- 0.5.12 APK SHA-256：`6FAD10D2A59FEB8D24C0C1B147A8937D07E7A52A26938B0520B80D2C6FFB3096`（5,876,386 字节，versionCode 17 / versionName 0.5.12 / 包名 com.hojhz.shilian）。
- 0.5.13 APK SHA-256：`0BDB753C7E5D83024B52498C8D4655247E56D4994055803D2EA1358A8266EC11`（5,933,407 字节，versionCode 18 / versionName 0.5.13 / 包名 com.hojhz.shilian）。
- 0.5.14 APK SHA-256：`E3A74B80A0A8A2462E3592F85A4007A04DE731723FA1F4F2A94FC09DD4122E49`（5,933,703 字节，versionCode 19 / versionName 0.5.14 / 包名 com.hojhz.shilian）。
- 0.5.15 APK SHA-256：`0BF93EF31C28E16C6763143B7E36CC1D1405F11B66E2256CBEF35B8071E9C6EE`（5,933,739 字节，versionCode 20 / versionName 0.5.15 / 包名 com.hojhz.shilian）。
- 0.5.16 APK SHA-256：`E13750D56204FE7001F32B06D8B294872558DB6D6F20F0C54B2B4C18A839DB3F`（6,083,179 字节，versionCode 21 / versionName 0.5.16 / 包名 com.hojhz.shilian）。
- 0.5.17 APK SHA-256：`F6FE5819E35336894D001AD58E2BC36CD2FD585A80297B791F4B2A9E84B3D44F`（6,085,783 字节，versionCode 22 / versionName 0.5.17 / 包名 com.hojhz.shilian）。
- 0.5.18 APK SHA-256：`35214B7E28C6105818D6C061EDC35BEEAA368D08F756CCBA1891B900B37BA6B5`（6,091,515 字节，versionCode 23 / versionName 0.5.18 / 包名 com.hojhz.shilian）。
- 0.5.19 APK SHA-256：`E23F15E094D5C791F4A743C5F2465D085536D0A43C090CCECE0986A3FB307481`（6,094,880 字节，versionCode 24 / versionName 0.5.19 / 包名 com.hojhz.shilian）。
- 0.5.20 APK SHA-256：`3001D8BB2DB56B913E7294EC859E6DF5D3F9453CD0C81F67ED3B54E1894A1268`（6,096,367 字节，versionCode 25 / versionName 0.5.20 / 包名 com.hojhz.shilian）。
- 0.5.21 APK SHA-256：`DE633B78DF70BA17C3BC133A359254AB1E383C6AAAB8339471BDEDAFEA5A4F79`（6,096,655 字节，versionCode 26 / versionName 0.5.21 / 包名 com.hojhz.shilian）。
- 0.5.22 APK SHA-256：`22B151E518A2AE384E7C5BCC930602A6AC307F31031C457B7D85FBEBEF28CD62`（6,097,267 字节，versionCode 27 / versionName 0.5.22 / 包名 com.hojhz.shilian）。
- 0.5.23 APK SHA-256：`0E9502E80C9368FA429C548FCAA8B7A48BB586B76CCBD76D958AF9C814DF0F65`（6,098,507 字节，versionCode 28 / versionName 0.5.23 / 包名 com.hojhz.shilian）。
- 0.5.8 的 APK 文件 SHA-256：`54DA4E55687C73E8FA395FDE867D2554DA4253744268B13F376550C3C2D22BB7`（0.5.4 是 `FFAB8948B2ABCEE60FD7F46AD718149F00AEDC287856BFB5D650656649FB4E5A`，0.5.3 是 `81C63F338F629E0F39D737B7F580E664F156CB901AB750D995A03E338E0EBA05`，0.5.2 是 `BA50324CBF2CD778B0842D2086116F11FB542D27C2572F6742384FB62CCFFA33`）；签名证书 SHA-256：`1f5d138ab7f177231f22529b33aeb88ac4ba1288df32f2412050b99a52b3b3aa`（同一 keystore，覆盖安装不会冲突）。
- **验签**（apksigner 不在 PATH，JDK 也要显式给）：
  ```powershell
  $jdk='<JDK路径>'; $env:JAVA_HOME=$jdk; $env:PATH="$jdk\bin;$env:PATH"
  & '<Android SDK路径>\build-tools\35.0.0\apksigner.bat' verify --print-certs 'dist\食练-0.5.3-release.apk'
  ```
  注意 `verify` 会以 exit code 1 结束并打一堆 `META-INF/... not protected by signature` 的 WARNING —— 那是 Gradle 打包的正常产物，不是签名失败。看 `Signer #1 certificate DN` 有没有打出来就够了（应为 `CN=<姓名>, OU=Personal, O=Shilian, L=<城市>, ST=<省份>, C=CN`）。
- **查包名/版本/应用名**：`aapt2.exe dump badging dist\xxx.apk`，同样在 `build-tools\35.0.0\` 下。
- **本机 `adb devices` 一直是空的**（手机没插 / 没开 USB 调试），所以所有真机项都还没验过，别在文档里写成「已验证」。

# 食练 · 饮食与训练记录（安卓自用版）

一个给自己用的饮食 + 训练记录 App。H5 设计稿 + Capacitor 安卓壳，数据全部存本地，在线动作库和食物检索走公开 API。

- 包名：`com.hojhz.shilian`
- 当前版本：`0.5.11`（versionCode 16）
- 设计稿 26 屏，深色主题 `#18181B`

## 目录结构

```
./
├── design-diet-fitness/     # 设计源（tokens.css / app.css / 各屏 HTML / 组件）
│   └── HANDOFF-ANDROID.md   # 项目状态与踩坑记录，唯一可信状态源
└── shilian-app/
    ├── web/                 # 运行时覆盖层：JS 逻辑 + 页面接线脚本
    ├── tools/               # 构建 / 校验脚本
    ├── android/             # Capacitor 安卓工程
    ├── capacitor.config.json
    └── package.json
```

**两个目录必须保持相邻**：`tools/build-web.mjs` 用 `../design-diet-fitness` 读设计源。clone 后别拆开。

> 上传 GitHub 前先看 [GITHUB-UPLOAD.md](./GITHUB-UPLOAD.md)：可上传清单、硬红线与提交规范都在里面。

## 本地构建

前置：Node.js 20+、JDK 21、Android SDK（platform 35）、Gradle 8.11.1。

```bash
cd shilian-app
pnpm install            # 或 npm install
pnpm apk                # = node tools/build-apk.mjs，产出正式签名 APK
pnpm build:web          # 只生成 www/，不打包
node tools/check-web.mjs  # 校验页面接线
```

产物：`shilian-app/android/app/build/outputs/apk/release/app-release.apk`

### 换机器构建

`tools/build-apk.mjs` 里的工具链路径优先读环境变量（公开副本不内置本机默认值，四个都要设）。换机器时设这四个：

```bash
export SHILIAN_JDK=/path/to/jdk-21
export SHILIAN_SDK=/path/to/android-sdk
export SHILIAN_GRADLE_BAT=/path/to/gradle-8.11.1/bin/gradle
export SHILIAN_GRADLE_HOME=/path/to/gradle-cache   # 热缓存目录，别每次换
```

Windows PowerShell 用 `$env:SHILIAN_JDK = "..."`。Gradle 缓存目录（`GRADLE_USER_HOME`）要固定，冷启动会慢近两分钟。

> 绕过 gradle wrapper 是为了避开 `.zip.lck` 的「拒绝访问」问题，直接调已解压的 gradle。别改回 `./gradlew`。

## 签名密钥（重要，仓库里没有）

`.gitignore` 排除了这两个文件，它们只在你本机：

- `shilian-app/android/keystore/shilian-release.jks`
- `shilian-app/android/keystore.properties`（明文口令）

**换机器 / 重装 / 清缓存前务必单独备份这两个文件**。丢了就无法用同一个签名覆盖安装，只能卸载重装、本地数据清空。装到新机器时把它们放回原路径即可。

## 在线数据源

- 动作库：`free-exercise-db`（GitHub 公开 JSON）
- 食物检索：Open Food Facts
- 天气：公开 API

App 不上传任何个人数据；训练/饮食记录用 `localStorage` 存在设备本地。

## 仓库里不包含什么

`node_modules/`、`www/`、`dist/`、`.gradle/`、`app/build/`、`keystore/`、本机 `.npmrc` / `local.properties` 全部由 `.gitignore` 排除，都可重建或需本地单独备份。

## License

本项目采用 **MIT License**，完整文本见 [LICENSE](./LICENSE)。

```text
MIT License

Copyright (c) 2026 食练 App 作者

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

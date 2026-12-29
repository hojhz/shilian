# 食练 · 饮食与训练记录（安卓原生版）

一个给自己用的饮食 + 训练记录 App。Kotlin + Android View（XML）原生实现，不用 WebView，数据全部存本地。

- 包名：`com.hojhz.shilian`
- 当前版本：`0.6.7`（versionCode 36）
- 应用内更新：GitHub Releases（`hojhz/shilian`），自动下载安装
- 食物库：内置离线 5050 条（《中国食物成分表标准版（第 6 版）》+ 中餐菜品数据）
- 动作库：内置 26 个常用动作 + 5 套训练计划模板

## 功能

- **今日**：热量预算、三大营养素、今日训练、今日饮食记录入口
- **饮食记录**：按日期查看、四餐分组、搜索食物、份量选择、自定义食物
- **训练**：按星期排的训练计划、训练日动作编排、训练中记录组数/重量、休息倒计时、计划库
- **数据**：体重 / 围度 / 热量 / 训练 四个维度的图表与统计
- **我的**：目标设置、动态 TDEE（按最近 28 天饮食和体重记录估算真实消耗）、蓝牙体重秤（薄荷健康 B1 / AFU-BH-TZ-B1）、体重记录、单位偏好、提醒（本地通知）、健康数据（Health Connect，只读步数与活动消耗）、数据导出（CSV/JSON 备份恢复）、应用内更新

## 目录结构

```
shilian-native/
├── app/src/main/
│   ├── kotlin/com/hojhz/shilian/
│   │   ├── core/        # SlStore 存储、SlCalc 计算、Nav 导航、SlHealth、SlNotify、SlUpdate
│   │   ├── data/        # SlData、SlFood、SlMigrator（旧版数据迁移）、SlPlan、SlTrain
│   │   └── ui/          # 各页面 Fragment（home / meal / train / data / me / onboard）
│   ├── res/             # 布局、颜色主题、图标、字符串
│   ├── assets/food.json # 内置食物库（5050 条）
│   └── AndroidManifest.xml
├── tools/               # 食物库 / 图标生成脚本
├── build.gradle         # 版本号唯一来源：appVersionCode / appVersionName
└── gradlew / gradlew.bat
```

## 本地构建

前置：JDK 17+（本机用 21）、Android SDK（platform 35、build-tools 35.0.0）、Gradle 8.11.1。

```bash
cd shilian-native
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`

把 `app-release.apk` 改成 `shilian-<version>-release.apk` 传到 GitHub Releases 即可让应用内更新识别。

### 签名

`keystore.properties`（含口令）和 `keystore/shilian-release.jks` **不入库**，需自行备份。覆盖安装必须用同一张证书（SHA-256 `1f5d138ab7f177231f22529b33aeb88ac4ba1288df32f2412050b99a52b3b3aa`）。

### 版本号

改 `shilian-native/build.gradle` 的 `appVersionCode` / `appVersionName`（唯一来源）。

## 数据与隐私

- 记录存在本机 SharedPreferences（JSON 格式），首次启动时会把旧 Capacitor/H5 版 `store.json` 的数据迁移过来。
- 不注册账号，不收集个人信息。
- 只有「检查更新」会访问 GitHub API（`api.github.com`）与 Release 下载地址；其余功能全部离线。
- 食物营养数据来源：《中国食物成分表标准版（第 6 版）》与中餐菜品研究数据；详细许可见隐私页。

## License

本项目采用 **MIT License**，完整文本见 [LICENSE](./LICENSE)。

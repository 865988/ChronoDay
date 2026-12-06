# 拾光日历 (ChronoDay)

一款纯 Android 原生应用（Kotlin + Jetpack Compose + Material 3，`minSdk = 33` / Android 13，`targetSdk = 36` / Android 16），整合**天气**、**现代清爽万年历**、**纪念日倒计时/毕业正数日**以及 **Jetpack Glance 桌面小组件**。

## 核心功能

- **今日概览**：聚合展示当前城市实时天气、今日公历/农历/节气与置顶纪念日。
- **天气模块**：优先对接**和风天气（QWeather）**（含实时、24 小时、7 天、AQI、生活指数、天气预警），未配置 Key 时自动无缝回退至 **Open-Meteo** 免费开源接口；支持原生定位、多城市管理与 Room 离线缓存。
- **现代清爽万年历**：公历/农历对照、二十四节气、传统节日与法定节假日/调休角标（休/班）、纪念日日期圆点高亮。
- **纪念日与倒计时 / 正数日**：支持倒数日与正数日（如已毕业天数）、公历/农历日期、每年/每月重复、分类置顶、纯天数/年月日双格式切换以及 `WorkManager` 本地定时通知提醒。
- **本地离线备份**：全量数据离线保存于 Room + DataStore，支持通过系统文件选择器（SAF）导出/导入 JSON 备份。
- **桌面小组件**：内置「拾光·置顶纪念日」与「拾光·今日天气与日期」两个 Jetpack Glance 桌面小组件。

## 自动构建与签名（GitHub Actions）

每次推送代码改动都会自动触发 `.github/workflows/android-build.yml`：
1. 运行全部单元测试（`./gradlew testDebugUnitTest`）。
2. 使用仓库 Secrets 中的签名证书打包已签名的 Release APK（`./gradlew assembleRelease`）并校验签名。
3. 上传签名的 APK 至 Actions Artifacts；推送到 `main` 分支时同步发布到 GitHub Releases，方便直接下载安装或覆盖升级。

所需 GitHub Actions Secrets：
- `ANDROID_KEYSTORE_BASE64`：Release Keystore 的 Base64 编码
- `ANDROID_KEYSTORE_PASSWORD`：Keystore 密码
- `ANDROID_KEY_ALIAS`：Key Alias
- `ANDROID_KEY_PASSWORD`：Key 密码

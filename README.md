# Ledgerly 报销可视化

拍照 / 上传截图，自动识别金额与类别，月底一键导出报销单的原生 App。
Android（Kotlin + Jetpack Compose）与 iOS（SwiftUI）双端，数据通过自建服务器同步。

> 本仓库只开源客户端（Android + iOS），不含服务器端代码。

## 功能

- 邮箱验证码注册 / 登录（用户名或邮箱）
- 拍照或批量上传截图，端侧 OCR 识别金额、类别（Android: ML Kit；iOS: Vision）
- 同一批次截图自动合并为一条记录，保留全部凭证图
- 报销汇总、明细、类别统计图表
- 一键导出 PDF / Excel / Word / CSV / PNG
- 自定义头像（圆形裁剪）、用户名设置

## 重要：需要自己的服务器

两个客户端都通过 REST API 与服务器通信，服务器端不在本仓库内。
克隆后请把服务器地址改成你自己的：

- Android：`android/app/src/main/java/com/laotom/ledgerly/Api.kt` 中的 `BASE`（以及 Cookie 域名）
- iOS：`ios/Ledgerly/APIClient.swift` 中的 `base`

默认占位地址为 `https://your-server.example.com`，不改将无法登录。

## 构建

### Android

- 用 Android Studio 打开 `android/` 目录即可（Gradle 8.9 / JDK 17）
- 或命令行：`gradle assembleDebug`（需本机装有 Gradle 8.9 与 Android SDK）
- 发布签名请使用你自己的 keystore，仓库不含任何签名文件

### iOS

- 用 Xcode 打开 `ios/Ledgerly.xcodeproj`
- 在 Signing & Capabilities 里选择你自己的 Team
- 真机运行即可；免费 Apple ID 签名 7 天过期，付费开发者账号无此限制

## 协议

[MIT](LICENSE)

# Ledgerly 报销可视化

拍照 / 上传截图，自动识别金额与类别，月底一键导出报销单。
全套开源：服务器端（FastAPI + SQLite，含网页版）+ Android（Kotlin / Jetpack Compose）+ iOS（SwiftUI），可部署到自己的 VPS。

## 功能

- 邮箱验证码注册 / 登录（用户名或邮箱），管理员可建号
- 拍照或批量上传截图，端侧 OCR 识别金额、类别（Android: ML Kit；iOS: Vision；网页: Tesseract）
- 同一批次截图自动合并为一条记录，保留全部凭证图
- 报销汇总、明细、类别统计图表
- 一键导出 PDF / Excel / Word / CSV / PNG
- 自定义头像（圆形裁剪）、用户名设置
- 网页版 + 安卓 + iOS 三端同一账号、数据互通

## 快速开始（只想用，不想部署）

到 [Releases](https://github.com/laotomd/ledgerly/releases) 下载 APK 安装即可，
可直接用邮箱注册使用，数据与网页版、iOS 版互通。
自部署用户请按下面用 Docker 部署自己的服务器，并把客户端源码里的服务器地址
（`your-server.example.com`）改成自己的域名后重新打包。

## 自部署（Docker 一键）

在自己的 VPS 上：

```bash
git clone https://github.com/laotomd/ledgerly.git
cd ledgerly
cp .env.example .env
# 编辑 .env：至少改 ADMIN_PASSWORD；要邮箱注册再填 Resend 或 SMTP
docker compose up -d
```

然后打开 `http://你的服务器IP:8000`，用 `.env` 里的管理员账号登录。
数据库、凭证图、头像都存在 Docker 卷 `ledgerly-data` 里，升级重建不丢数据。

### 环境变量

| 变量 | 说明 |
|---|---|
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` / `ADMIN_NAME` | 首次启动自动创建的管理员（密码 ≥8 位；账号已存在则跳过，创建后可清空密码行） |
| `RESEND_API_KEY` / `RESEND_FROM` | 用 [Resend](https://resend.com) 发验证码（需验证自己的发件域名） |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `SMTP_PASSWORD` / `SMTP_FROM` | 用 SMTP 发验证码（填了 `SMTP_HOST` 优先走 SMTP；465 为 SSL，其余端口走 STARTTLS） |

邮件二选一即可；都不填则无法邮箱注册，管理员仍可在网页里手动建号。

### 域名 + HTTPS（可选）

把域名解析到 VPS，用 Caddy 反代可自动签证书：

```
ledgerly.example.com {
    reverse_proxy 127.0.0.1:8000
}
```

用 Nginx 亦可，`proxy_pass http://127.0.0.1:8000;` 并透传 `X-Forwarded-Proto`。
正式对外建议只暴露反代端口：把 `docker-compose.yml` 的端口改成 `127.0.0.1:8000:8000`。

### 客户端连自己的服务器

源码里服务器地址是占位符 `https://your-server.example.com`，改成你的域名后重新打包：

- Android：`android/app/src/main/java/com/laotom/ledgerly/Api.kt` 中的 `BASE`（以及 Cookie 域名）
- iOS：`ios/Ledgerly/APIClient.swift` 中的 `base`

## 构建客户端

### Android

- 用 Android Studio 打开 `android/` 目录即可（Gradle 8.9 / JDK 17）
- 或命令行：`gradle assembleDebug`（需本机装有 Gradle 8.9 与 Android SDK）
- 发布签名请使用你自己的 keystore，仓库不含任何签名文件

### iOS

- 用 Xcode 打开 `ios/Ledgerly.xcodeproj`
- 在 Signing & Capabilities 里选择你自己的 Team
- 真机运行即可；免费 Apple ID 签名 7 天过期，付费开发者账号无此限制

## 目录结构

```
server/    FastAPI 后端 + 网页版静态文件（Dockerfile 在此）
android/   安卓原生客户端
ios/       iOS 原生客户端
docker-compose.yml   一键部署
.env.example         环境变量模板
```

## 协议

[MIT](LICENSE)

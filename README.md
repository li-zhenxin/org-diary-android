# OrgDiary Mobile

OrgDiary 是一个基于 Kotlin Multiplatform + Compose Multiplatform 的 Org 日记移动端，支持 Android 和 iOS，共用同一套核心业务逻辑与大部分 UI。

## 功能概览

- 记录带时间戳的日记条目
- 添加带 `SCHEDULED` / `DEADLINE` 的 TODO 项
- 解析 `main.org`，展示最近日记与待办 Agenda
- 同步单个 Org 文件到 Gitee 仓库
- Android / iOS 共用共享层逻辑与 Compose UI

## 技术栈

- Kotlin Multiplatform
- Compose Multiplatform
- Ktor
- Kotlinx Serialization
- Kotlinx Datetime
- Okio

## 目录结构

```text
.
├── app/
│   ├── src/androidMain/        Android 入口
│   ├── src/commonMain/         共享业务逻辑、UI、Org 解析、同步逻辑
│   └── src/iosMain/            iOS 平台适配
├── iosApp/
│   ├── iosApp.xcodeproj        iOS 工程
│   └── Configuration/          iOS 签名与配置文件
├── scripts/                    iOS 归档、导出、真机安装脚本
└── gradle/wrapper/             Gradle Wrapper
```

## 开发环境要求

### 通用

- Java 17+
- Gradle Wrapper 已内置，无需手动安装 Gradle

### Android

- Android SDK
- 已正确设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT`，或提供 `local.properties`

### iOS

- macOS
- Xcode 16+
- 如需安装到真机或导出可安装包，需要 Apple Developer 签名环境

## 快速开始

### iOS 下载包

仓库内已提供一个 iOS 调试安装包，可直接从 GitHub 下载：

```text
release/OrgDiary-iOS-debugging.ipa
```

该包使用 Apple Development / debugging 签名，适合已注册到对应开发者团队的 iPhone。iOS 下载 `.ipa` 后不能像 Android APK 一样直接点开安装，推荐用 Xcode Devices and Simulators、Apple Configurator，或 `scripts/ios_install_device.sh` 安装。详细手机使用说明见 `手机使用指南.md`。

### Android 构建

```bash
./gradlew :app:assembleDebug
```

### iOS 本地运行

1. 使用 Xcode 打开 `iosApp/iosApp.xcodeproj`
2. 选择模拟器或真机
3. 首次运行时，Xcode 会通过 Gradle 调用 `:app:embedAndSignAppleFrameworkForXcode`
4. 启动后在应用设置页填写 Gitee 仓库地址、分支、Org 文件路径和私人令牌

也可以先做一次命令行构建验证：

```bash
xcodebuild \
  -project iosApp/iosApp.xcodeproj \
  -scheme iosApp \
  -configuration Debug \
  -destination 'generic/platform=iOS' \
  build
```

## iOS 归档、导出与真机安装

仓库已内置完整的 iOS 发布脚本。

### 1. 配置签名

先复制本地配置模板：

```bash
cp iosApp/Configuration/Config.local.example.xcconfig \
   iosApp/Configuration/Config.local.xcconfig
```

然后填写：

- `TEAM_ID`
- 可选的 `BUNDLE_ID`
- 可选的 `APP_NAME`

### 2. 一条命令生成归档并导出

```bash
./scripts/ios_release.sh \
  --method debugging \
  --team-id YOUR_TEAM_ID \
  --allow-provisioning-updates
```

### 3. 常用脚本

- `./scripts/ios_archive.sh`
  生成 `.xcarchive`
- `./scripts/ios_export_ipa.sh`
  从 `.xcarchive` 导出 `.ipa`
- `./scripts/ios_install_device.sh`
  通过 `xcrun devicectl` 把 `.app` 安装到真机
- `./scripts/ios_release.sh`
  一条命令执行归档 + 导出

### 4. 常用导出方式

- `debugging`
  开发签名、真机调试安装
- `release-testing`
  Ad Hoc / 内部测试分发
- `app-store-connect`
  TestFlight / App Store Connect

完整说明见：

- `iOS_发布与真机安装指南.md`

## 当前验证状态

- iOS 通用设备构建已验证通过
- iOS unsigned archive 流程已验证通过
- Kotlin/Native 的 iOS 编译已验证通过

说明：

- 可安装 IPA 仍依赖你的 Apple Developer 证书、描述文件和设备注册状态
- 真机安装脚本依赖 `xcrun devicectl`
- 当前仓库没有单独的 iOS XCTest 目标，现阶段验证以构建链路和归档流程为主

## 相关文档

- `手机使用指南.md`
- `release/README.md`
- `iOS_发布与真机安装指南.md`
- `使用指南.md`
- `ANDROID_STUDIO_安装指南.md`

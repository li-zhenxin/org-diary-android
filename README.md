# OrgDiary Mobile

一个支持 Android 和 iOS 的 Org 日记移动端。

## 当前状态

- Android 入口位于 `app/src/androidMain`
- iOS 入口位于 `iosApp/iosApp.xcodeproj`
- 共享 UI、Org 解析、Gitee 同步逻辑位于 `app/src/commonMain`
- 远程同步已从 JGit 改为 Gitee Contents API，避免 iOS 无法使用 JGit 的问题

## 主要功能

- 添加带时间戳的日记条目
- 添加带 `SCHEDULED` / `DEADLINE` 的 TODO 条目
- 从 `main.org` 解析最近日记和待办 Agenda
- 同步单个 Org 文件到 Gitee 仓库
- Android 与 iOS 共用同一套业务逻辑和 Compose UI

## Android 构建

本项目现在使用 Kotlin Multiplatform + Compose Multiplatform。

```bash
./gradlew :app:assembleDebug
```

说明：

- 需要 Java 17+
- 需要本机已安装 Android SDK，并正确设置 `ANDROID_HOME` 或 `local.properties`

## iOS 运行

在 macOS 上：

1. 用 Xcode 打开 `iosApp/iosApp.xcodeproj`
2. 选择模拟器或真机
3. 首次运行时，Xcode 会通过 Gradle 调用 `:app:embedAndSignAppleFrameworkForXcode`
4. 在应用设置页填写 Gitee 仓库地址、分支、Org 文件路径和私人令牌

## iOS 归档与安装

仓库已内置 iOS 发布脚本：

```bash
./scripts/ios_release.sh --method debugging --team-id YOUR_TEAM_ID --allow-provisioning-updates
```

常用脚本：

- `./scripts/ios_archive.sh`：生成 `.xcarchive`
- `./scripts/ios_export_ipa.sh`：从 `.xcarchive` 导出 `.ipa`
- `./scripts/ios_install_device.sh`：把 `.app` 安装到真机
- `./scripts/ios_release.sh`：一条命令执行归档 + 导出

完整说明见：

- `iOS_发布与真机安装指南.md`

## 说明

- iOS 通用设备构建与 archive 流程已验证通过
- 可安装 IPA 仍依赖你的 Apple Developer 签名、描述文件和设备注册状态
- 真机安装脚本基于 `xcrun devicectl`，需要 Xcode 16+ 与已连接的 iPhone

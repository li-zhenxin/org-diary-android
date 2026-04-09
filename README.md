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

## 当前环境限制

这次改造在 Linux 环境完成，已经补齐 iOS 工程和多平台源码结构，但当前机器没有 Android SDK，也不是 macOS，因此无法在本机完成：

- Android APK 的最终编译验证
- iOS 模拟器 / 真机启动验证

工程文件已经按可运行结构补齐，后续建议在具备 Android SDK 的机器上验证 Android，在 macOS + Xcode 上验证 iOS。

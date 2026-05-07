# iOS 下载包说明

当前目录提供一个可从 GitHub 下载的 iOS 调试安装包：

```text
OrgDiary-iOS-debugging.ipa
```

包信息：

- App 名称：OrgDiary
- Bundle ID：`com.lizx.orgdiary.ios`
- 签名类型：Apple Development / debugging
- 适用设备：已加入对应 Apple Developer Team 描述文件的 iPhone

安装说明：

- iOS 不能像 Android APK 一样在 Safari 下载后直接安装。
- 下载 `.ipa` 后，推荐使用 Xcode Devices and Simulators、Apple Configurator，或项目脚本 `scripts/ios_install_device.sh` 安装。
- 如果需要给未注册设备分发，应重新使用 `release-testing`、TestFlight 或 App Store Connect 打包。

使用说明见仓库根目录：

```text
手机使用指南.md
```

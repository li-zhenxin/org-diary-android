# iOS 发布与真机安装指南

本文档说明如何为 `OrgDiary` 生成可安装的 iOS 归档与 IPA，并安装到真机。

## 1. 前置条件

- macOS
- Xcode 16 或更高版本
- Apple Developer 账号已登录 Xcode
- Java 17+
- iPhone 已通过 USB 或无线调试连接到当前 Mac

如果需要自动创建或更新描述文件，请在命令中带上 `--allow-provisioning-updates`。

## 2. 配置签名

项目默认配置文件在：

- `iosApp/Configuration/Config.xcconfig`

本地覆盖文件模板在：

- `iosApp/Configuration/Config.local.example.xcconfig`

推荐做法：

1. 复制模板文件
2. 重命名为 `iosApp/Configuration/Config.local.xcconfig`
3. 填写你的 Team ID，必要时改 Bundle ID

示例：

```xcconfig
APP_NAME = OrgDiary
BUNDLE_ID = com.yourcompany.orgdiary
TEAM_ID = ABCD123456
```

说明：

- `Config.local.xcconfig` 已加入 `.gitignore`，不会被提交
- 命令行也可以直接覆盖 `TEAM_ID` / `BUNDLE_ID` / `APP_NAME`

## 3. 可用脚本

### 3.1 生成归档

```bash
./scripts/ios_archive.sh --team-id ABCD123456 --allow-provisioning-updates
```

默认输出：

- `build/ios/archive/OrgDiary.xcarchive`

只验证归档流程、不做签名：

```bash
./scripts/ios_archive.sh --unsigned
```

### 3.2 导出 IPA

从现有归档导出安装包：

```bash
./scripts/ios_export_ipa.sh \
  --archive-path build/ios/archive/OrgDiary.xcarchive \
  --method debugging
```

默认输出目录：

- `build/ios/export/<method>/`

当前 Xcode 16.3 可用的主要 `method` 值：

- `debugging`
  适合开发签名和真机调试安装
- `release-testing`
  适合 Ad Hoc / 内部测试分发
- `app-store-connect`
  适合 TestFlight / App Store Connect

说明：

- `development` 已被 Xcode 标记为废弃，建议改用 `debugging`
- `ad-hoc` 已被 Xcode 标记为废弃，建议改用 `release-testing`
- `app-store` 已被 Xcode 标记为废弃，建议改用 `app-store-connect`

### 3.3 一条命令执行归档 + 导出

开发签名并导出本地可安装包：

```bash
./scripts/ios_release.sh \
  --method debugging \
  --team-id ABCD123456 \
  --allow-provisioning-updates
```

生成 TestFlight / App Store Connect 用包：

```bash
./scripts/ios_release.sh \
  --method app-store-connect \
  --team-id ABCD123456 \
  --allow-provisioning-updates
```

### 3.4 安装到真机

先列出设备：

```bash
./scripts/ios_install_device.sh --list-devices
```

再把 archive 中的 `.app` 安装到真机：

```bash
./scripts/ios_install_device.sh \
  --device <设备UDID或名称> \
  --archive-path build/ios/archive/OrgDiary.xcarchive
```

说明：

- `devicectl` 直接安装的是 `.app`，不是 `.ipa`
- 对于开发签名，推荐用 `debugging` 方法配合 archive 内的 `.app` 安装到设备
- 对于 `release-testing` / `app-store-connect` 导出的 `.ipa`，推荐用 TestFlight、Apple Configurator 或 Xcode Organizer 分发

## 4. 推荐流程

### 4.1 本地真机调试安装

```bash
./scripts/ios_release.sh \
  --method debugging \
  --team-id ABCD123456 \
  --allow-provisioning-updates

./scripts/ios_install_device.sh \
  --device <设备UDID> \
  --archive-path build/ios/archive/OrgDiary.xcarchive
```

### 4.2 内部测试包

```bash
./scripts/ios_release.sh \
  --method release-testing \
  --team-id ABCD123456 \
  --allow-provisioning-updates
```

导出后的 `.ipa` 位于：

- `build/ios/export/release-testing/`

### 4.3 TestFlight / App Store Connect

```bash
./scripts/ios_release.sh \
  --method app-store-connect \
  --team-id ABCD123456 \
  --allow-provisioning-updates
```

如果你要直接上传而不是只导出到本地，也可以单独调用：

```bash
./scripts/ios_export_ipa.sh \
  --archive-path build/ios/archive/OrgDiary.xcarchive \
  --method app-store-connect \
  --destination upload \
  --team-id ABCD123456 \
  --allow-provisioning-updates
```

## 5. 常见问题

### 5.1 缺少 Team ID

表现：

- 归档时提示缺少 `TEAM_ID`

处理：

- 填写 `Config.local.xcconfig`
- 或在命令里追加 `--team-id`

### 5.2 无法自动生成描述文件

表现：

- `xcodebuild` 提示 provisioning profile 不存在

处理：

- 确认 Xcode 已登录 Apple Developer 账号
- 命令里追加 `--allow-provisioning-updates`
- 若是真机调试，还需保证设备已在开发者账号中注册

### 5.3 真机安装失败

处理：

- 确认使用的是开发签名或包含该设备的测试签名
- 确认设备已解锁并信任当前 Mac
- 重新执行 `./scripts/ios_install_device.sh --list-devices`，检查设备是否被识别

## 6. 当前仓库内相关文件

- `scripts/ios_archive.sh`
- `scripts/ios_export_ipa.sh`
- `scripts/ios_install_device.sh`
- `scripts/ios_release.sh`
- `scripts/ios_env.sh`
- `iosApp/Configuration/Config.xcconfig`
- `iosApp/Configuration/Config.local.example.xcconfig`

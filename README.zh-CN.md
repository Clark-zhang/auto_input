# Roundstage

[English](README.md)

Roundstage 是一个原生移动端原型项目，用自定义键盘生成和润色回复。

当前仓库包含：

- `apps/android`：原生 Android 实现，包含输入法和可选的 AccessibilityService 屏幕上下文读取能力。
- `apps/ios`：原生 iOS 实现，包含容器 App 和自定义键盘扩展。
- `apps/macos`：原生 macOS `InputMethodKit` 输入法原型。

## 平台说明

Android 可以通过用户主动开启的 AccessibilityService，在本地捕获最近可见的屏幕上下文。
iOS 不允许第三方键盘读取其他 App 的屏幕内容，因此 iOS 键盘只能使用当前输入框上下文，以及用户在容器 App 中手动保存的上下文。

## 当前测试状态

- Android 是当前已经测试过的主要原型路径。
- iOS 仍是实验性实现，尚未完成端到端完整测试。
- macOS 仍是实验性实现，尚未完成端到端完整测试。

## 安全和发布说明

这个项目会接触敏感场景：键盘输入、可选的 Android 无障碍文本、可选的屏幕 OCR、语音输入，以及模型 API 调用。公开构建和提交代码时请保持保守。

不要提交本地密钥或机器相关文件：

- `apps/android/LocalSecrets.properties`
- `apps/ios/LocalSecrets.xcconfig`
- `apps/macos/LocalSecrets.xcconfig`
- `apps/android/local.properties`
- `.env` 和 `.env.*`
- 签名密钥、描述文件、证书和 keystore 文件，例如 `*.jks`、`*.keystore`、`*.p12`、`*.mobileprovision` 和 `keystore.properties`

不要提交生成的构建产物或已打包 App：

- Android `.gradle/`、`build/`、`*.apk` 和 `*.aab`
- iOS `build/`、`DerivedData/`、`*.ipa`、`*.dSYM` 和 `*.xcarchive`
- macOS `.build/` 和本地构建出的 `.app` bundle

不要提交本地 agent/cache 输出或生成的媒体采集内容，除非已经明确审查过：

- `.agents/`、`agent/skills/` 和 `skills-lock.json`
- `videos/**/capture/`、`videos/**/renders/`、`videos/**/snapshots/`，以及生成的音频和视频文件

当存在 `LocalSecrets.*` 文件时，本地 API Key 可能会被打进 debug APK、iOS App 元数据或 macOS App bundle。发布或分享二进制文件前，请使用空的本地密钥重新构建，或要求用户在设置中填写自己的 Key。如果真实 Key 曾经被提交、打包分享或放进二进制文件，请在公开仓库前到服务商后台轮换这个 Key。

第一次推送到 GitHub 前，建议检查暂存文件：

```sh
git status --short --ignored
git diff --cached --name-only
```

请审查文档、截图、采集内容、日志和演示视频，确认其中没有私人聊天内容、API 响应、本机路径、账号名或模型 Key。

## 构建

### Android

用 Android Studio 打开 `apps/android`，安装 `compileSdk 35` 对应的 Android SDK，然后运行 `app` 配置。

命令行构建：

```sh
cd apps/android
./gradlew :app:assembleDebug
```

debug APK 会输出到 `apps/android/app/build/outputs/apk/debug/app-debug.apk`。

Android 本地构建可以通过被忽略的 `apps/android/LocalSecrets.properties` 注入默认模型 API Key：

```properties
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

可以从 `apps/android/LocalSecrets.properties.example` 开始复制；复制出的 `LocalSecrets.properties` 文件只保留在本地。

### iOS

用 Xcode 打开 `apps/ios/RoundstageIOS.xcodeproj`，运行 `Roundstage` scheme。

命令行模拟器构建：

```sh
xcodebuild -project apps/ios/RoundstageIOS.xcodeproj \
  -scheme Roundstage \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

如果要构建设备版本，请配置 Apple Team，并为 App 和键盘 target 配置 App Group entitlement：`group.com.roundstage.ios`。

iOS 本地构建可以通过被忽略的 `apps/ios/LocalSecrets.xcconfig` 注入默认模型 API Key：

```xcconfig
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

### macOS

构建并安装本地输入法原型：

```sh
cd apps/macos
cp LocalSecrets.xcconfig.example LocalSecrets.xcconfig
# 编辑 LocalSecrets.xcconfig 并设置 ROUNDSTAGE_MODEL_API_KEY。
make install
make open-settings
```

然后打开 System Settings > Keyboard > Text Input > Edit，添加 `Roundstage`。切换到该输入源后，按 `Command-Option-G` 对当前屏幕 OCR 并生成回复，或按 `Command-Option-P` 对当前屏幕 OCR 并润色光标前的草稿。

## 目录结构

```txt
apps/android        原生 Android 项目
apps/ios            原生 iOS App + 自定义键盘扩展
apps/macos          macOS InputMethodKit 输入法原型
```

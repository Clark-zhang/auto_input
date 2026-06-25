# Roundstage

[简体中文](README.zh-CN.md)

Roundstage is a native mobile prototype for reply generation and polishing from a custom keyboard.

The repository now includes:

- `apps/android`: native Android implementation with an input method and optional AccessibilityService screen context.
- `apps/ios`: native iOS implementation with a container app and custom keyboard extension.
- `apps/macos`: native macOS `InputMethodKit` prototype.

## Platform Notes

Android can use an opt-in AccessibilityService to capture the latest visible screen context locally.
iOS does not allow third-party keyboards to read other apps' screens, so the iOS keyboard uses the current input-field context plus manually saved context from the container app.

## Current Test Status

- Android is the currently tested prototype path.
- iOS is an experimental implementation and has not been fully tested end to end.
- macOS is an experimental implementation and has not been fully tested end to end.

## Security and Publishing Notes

This project handles sensitive surfaces: keyboard input, optional Android accessibility text, optional screen OCR, speech input, and model API calls. Keep public builds and commits conservative.

Do not commit local secrets or machine-specific files:

- `apps/android/LocalSecrets.properties`
- `apps/ios/LocalSecrets.xcconfig`
- `apps/macos/LocalSecrets.xcconfig`
- `apps/android/local.properties`
- `.env` and `.env.*`
- signing keys, provisioning profiles, certificates, and keystore files such as `*.jks`, `*.keystore`, `*.p12`, `*.mobileprovision`, and `keystore.properties`

Do not commit generated build or packaged app artifacts:

- Android `.gradle/`, `build/`, `*.apk`, and `*.aab`
- iOS `build/`, `DerivedData/`, `*.ipa`, `*.dSYM`, and `*.xcarchive`
- macOS `.build/` and locally built `.app` bundles

Do not commit local agent/cache output or generated media captures unless they have been reviewed intentionally:

- `.agents/`, `agent/skills/`, and `skills-lock.json`
- `videos/**/capture/`, `videos/**/renders/`, `videos/**/snapshots/`, and generated audio/video files

Local API keys can be baked into debug APKs, iOS app metadata, or the macOS app bundle when `LocalSecrets.*` files are present. Before publishing or sharing binaries, build with empty local secrets or require users to enter their own key in settings. If a real key has ever been committed, shared in a zip, or shipped in a binary, rotate it with the provider before making the repository public.

Before the first GitHub push, run a staged-file review:

```sh
git status --short --ignored
git diff --cached --name-only
```

Review any docs, screenshots, captures, logs, or demo videos for private chat content, API responses, local paths, account names, and model keys.

## Build

### Android

Open `apps/android` in Android Studio, install the Android SDK for `compileSdk 35`, then run the `app` configuration.

Command-line build:

```sh
cd apps/android
./gradlew :app:assembleDebug
```

The debug APK is written to `apps/android/app/build/outputs/apk/debug/app-debug.apk`.

Android local builds can inject a default model API key through the ignored file `apps/android/LocalSecrets.properties`:

```properties
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

You can start from `apps/android/LocalSecrets.properties.example`; keep the copied `LocalSecrets.properties` file local.

### iOS

Open `apps/ios/RoundstageIOS.xcodeproj` in Xcode and run the `Roundstage` scheme.

Command-line simulator build:

```sh
xcodebuild -project apps/ios/RoundstageIOS.xcodeproj \
  -scheme Roundstage \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

For a physical device, configure your Apple Team and App Group entitlement (`group.com.roundstage.ios`) for both the app and keyboard targets.

iOS local builds can inject a default model API key through the ignored file `apps/ios/LocalSecrets.xcconfig`:

```xcconfig
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

### macOS

Build and install the local input method prototype:

```sh
cd apps/macos
cp LocalSecrets.xcconfig.example LocalSecrets.xcconfig
# Edit LocalSecrets.xcconfig and set ROUNDSTAGE_MODEL_API_KEY.
make install
make open-settings
```

Then open System Settings > Keyboard > Text Input > Edit and add `Roundstage`. Switch to the input source and press `Command-Option-G` to OCR the current screen and generate, or `Command-Option-P` to OCR the current screen and polish the draft before the cursor.

## Structure

```txt
apps/android        Native Android project
apps/ios            Native iOS app + custom keyboard extension
apps/macos          Native macOS InputMethodKit prototype
```

# Roundstage iOS

Roundstage iOS is a native Swift implementation with three targets:

- `Roundstage`: SwiftUI container app for disclosure, model settings, manual context, and local testing.
- `Roundstage Keyboard`: custom keyboard extension for generating, polishing, inserting, and editing replies.
- `Roundstage Broadcast`: ReplayKit Broadcast Upload Extension that OCRs user-approved system screen broadcasts.

## iOS Capability Model

iOS third-party keyboards cannot read the screen contents of other apps. Unlike the Android prototype, there is no iOS equivalent to `AccessibilityService` that a keyboard can use for current-screen context.

The iOS version therefore uses:

- Text around the cursor from `UITextDocumentProxy`.
- Manually saved context from the container app through an App Group.
- Optional ReplayKit system broadcast OCR. The user must start a screen broadcast through iOS UI; for more history, the user manually scrolls while the broadcast is running.
- Optional online model calls only when the user enables the keyboard's "Allow Full Access" setting.
- Local deterministic fallback when the model is unavailable or full access is disabled.

## Build

Open `RoundstageIOS.xcodeproj` in Xcode and run the `Roundstage` scheme.

## Build-Time API Key

Local builds can inject a default model API key without committing it to git.
Edit the ignored file `LocalSecrets.xcconfig`:

```xcconfig
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

When this value is present, it is packaged into the app and shown in the model settings page by default. When it is empty or the file is absent, the settings page remains editable and users can fill the API key manually.

Command-line simulator build:

```sh
xcodebuild -project RoundstageIOS.xcodeproj \
  -scheme Roundstage \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

For device builds, configure signing for all targets and enable the App Group `group.com.roundstage.ios`.

## ReplayKit Broadcast OCR

1. Install and launch `Roundstage`.
2. In `屏幕广播 OCR`, tap the system broadcast button and choose `Roundstage Broadcast`.
3. Open the chat or page you want to use as context.
4. Scroll manually if you want older content captured.
5. Return to `Roundstage` and tap `刷新广播上下文`, or switch to `Roundstage Keyboard` and generate from the saved OCR context.

This mode uses ReplayKit's system broadcast flow. iOS shows system recording UI and does not allow Roundstage to silently screenshot or inject scroll gestures into another app.

## Enable Keyboard

1. Install and launch the `Roundstage` app.
2. Save model settings and optional manual context.
3. Open iOS Settings.
4. Go to General > Keyboard > Keyboards > Add New Keyboard.
5. Add `Roundstage Keyboard`.
6. To call an online model from the keyboard, open the keyboard entry and enable "Allow Full Access".

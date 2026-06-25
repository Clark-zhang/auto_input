# Roundstage Android

Native Android prototype for current-screen context capture.

## Capability

This app includes a custom Android input method and an `AccessibilityService`.

The input method polishes the current draft in the focused input field. The user chooses a scene, taps one polish action, and the keyboard calls a configured OpenAI-compatible model endpoint. The accessibility service reads visible text and content descriptions from the active window after the user explicitly enables the service in Android settings. It stores only the latest local snapshot and lets the input method use that snapshot as context.

It does not:

- Read password nodes.
- Auto-send messages.
- Upload captured context.
- Use AccessibilityService as a hidden background scraper.

## Use

1. Open the app and confirm the disclosure.
2. Configure the model in the settings panel. The panel includes SiliconFlow-hosted DeepSeek V4 Flash / DeepSeek V3.2 presets and still accepts any OpenAI-compatible chat completions endpoint.
3. Enable "Roundstage Context Reader" in Accessibility settings.
4. Enable "Roundstage Keyboard" in system input method settings.
5. Open the WeChat test scene, or type in any normal text field and switch to Roundstage Keyboard.
6. Choose a scene such as 职场 or 领导.
7. Tap "Generate" to call the model and fill the editable draft area. A draft is optional when screen context is available.
8. Tap "Polish" to refine and lightly supplement the current input-field text.
9. Use the built-in "Keyboard" panel to make quick edits inside Roundstage; edits are written back to the focused input field automatically. The floating Log button shows context/status plus model request and response snippets.
10. If a target app such as WeChat does not expose chat text through Android accessibility nodes, Roundstage falls back to an accessibility screenshot plus the configured multimodal screenshot-recognition model.

If the model is not configured or the network call fails, the keyboard uses a small local fallback so the action still produces a result.

## Build

Open `apps/android` in Android Studio, install the Android SDK for `compileSdk 35`, then run the `app` configuration.

Local builds can inject a default model API key through the ignored file `apps/android/LocalSecrets.properties`:

```properties
ROUNDSTAGE_MODEL_API_KEY=your_api_key_here
```

When the file contains a non-empty key, the packaged app pre-fills the large-model settings panel with that key. Without the file, or with an empty key, the settings panel stays editable and the user can enter the key manually.

Command-line build:

```sh
cd apps/android
./gradlew :app:assembleDebug
```

This workspace uses the Android Studio bundled JDK via `JAVA_HOME` and a project-local Gradle Wrapper. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

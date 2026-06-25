# Roundstage macOS

Roundstage macOS is a native `InputMethodKit` input method prototype.

## Build

Local builds can inject a default model API key without committing it to git. Copy the example file and edit the ignored local file:

```sh
cp LocalSecrets.xcconfig.example LocalSecrets.xcconfig
```

```xcconfig
ROUNDSTAGE_MODEL_API_KEY = your_api_key_here
```

```sh
cd apps/macos
make build
```

The app bundle is written to `apps/macos/.build/Roundstage.app`, signed ad hoc for local development, and receives `ROUNDSTAGE_MODEL_API_KEY` in its `Info.plist` at build time.

## Install Locally

```sh
cd apps/macos
make install
make open-settings
```

Then open System Settings > Keyboard > Text Input > Edit and add `Roundstage`.
If it does not appear immediately, quit and reopen System Settings; on stubborn systems, sign out and back in once.

## Use

1. Switch the current input source to `Roundstage`.
2. Type normally; text is inserted into the focused app.
3. Press `Command-Option-G` to OCR the current screen, combine it with saved manual context and text near the cursor, then generate a reply.
4. Press `Command-Option-P` to OCR the current screen and polish the draft immediately before the cursor.

The input method menu also exposes `生成回复` and `润色草稿` with the same shortcuts.

The settings window stores the model endpoint, optional API key override, model name, selected scene, scene prompt, and manual context in local user defaults. If the API key field is left empty, the app uses the key bundled from `LocalSecrets.xcconfig`. If no model is configured or a model request fails, the input method uses the same deterministic local fallback as the mobile prototypes.

The first OCR attempt may trigger macOS Screen Recording permission. If OCR still fails after granting permission, restart the input method process or sign out and back in once.

## Notes

- This local development build does not require a paid Apple Developer account.
- For distribution to other users, package with Developer ID signing and notarization.
- macOS input methods can inspect text provided by the focused text client, but access varies by host app. Roundstage also performs explicit on-demand screen OCR when the user presses the generation or polish shortcut.

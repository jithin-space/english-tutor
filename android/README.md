# Android client

Native Kotlin app (Jetpack Compose, Material 3) for speaking practice with the
English Tutor server: hold the button to talk, release to send, hear the tutor's
reply and see your corrections.

## Use it

1. Install the APK from the latest
   [GitHub Release](https://github.com/jithin-space/english-tutor/releases).
2. Open **Settings** and enter your server's HTTPS URL and the `API_TOKEN` from
   the server's `.env`. The token is encrypted with a key in the Android
   Keystore and is never shown again or logged.
3. Tap **Start session**, allow the microphone, then hold **Hold to talk** while
   you speak. Tap **End session** for the summary.

## Develop

Requires JDK 17 and the Android SDK (API 35). From `android/`:

```sh
./gradlew ktlintCheck detekt testDebugUnitTest assembleDebug
./gradlew ktlintFormat   # fix formatting
```

Structure (MVVM, unidirectional data flow):

- `ui/` Compose screens and their ViewModels (`StateFlow` of UI state).
- `data/` `TutorRepository` (Retrofit, maps HTTP errors to `TutorError`) and
  `SettingsRepository` (DataStore + Keystore-encrypted token).
- `audio/` `AudioRecord` recorder writing 16 kHz mono WAV, and the reply player.
- `di/` Hilt modules.

Unit tests use fakes for the recorder, player and repositories, and
`MockWebServer` as a fake server API.

## Release

Push a tag such as `v0.1.0`. The `Android release` workflow builds the APK and
attaches it to a GitHub Release. Signing uses the `ANDROID_KEYSTORE_BASE64`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`
secrets; without them the APK is debug-signed (see `docs/adr/0002`).

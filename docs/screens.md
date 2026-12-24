# Pictures of the screens

Every CI run saves pictures of screens as the `lilibo-screens` artifact (Actions run page, "Artifacts"), kept for 14 days. They let the designer and the reviewer look at alignment, spacing and states before a phone does.

- Made by `ScreenPicturesTest` (Robolectric native graphics plus Roborazzi, Apache 2.0, test scope only) into `android/app/build/screens/`.
- 360 dp wide, dark and light, 100% and 200% text. Invented names only: never use a real person's name, words or answers.
- Nothing is compared: a person looks at them. They are Robolectric renderings, close to a phone but not the same (fonts and rounding can differ).
- To add a screen: put a stateless composable with fixed fake data in `app/src/test/.../screens/` and add a `shoot(...)` line.
- Run it locally: `./gradlew testDebugUnitTest --tests '*ScreenPicturesTest'`; the files appear in `app/build/screens/`.

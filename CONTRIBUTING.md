# Contributing

Bug reports, fixes and ideas are welcome. For large changes, please open an issue first.

If playback stops or sounds on the wrong output, attach the playback log: Settings › Playback log › Share.

## Build and test

You need JDK 17 and the Android SDK. Gradle downloads the rest.

```sh
./gradlew installDebug          # build and install on the connected phone
./gradlew testDebugUnitTest     # unit tests
./gradlew koverVerifyDebug      # check the test coverage
./gradlew ktlint                # check the code style
./gradlew ktlintFormat          # fix the code style
```

GitHub runs the same checks on every pull request, and publishes the [website](https://albertocsouto.github.io/dad-player/), which is in `site`, with the [coverage report](https://albertocsouto.github.io/dad-player/coverage/) of the main branch.

## Code style

- Kotlin official style, checked with [ktlint](https://pinterest.github.io/ktlint/).
- Names and small functions should explain the code. Avoid comments inside functions.
- Use KDoc for what the code can't say: why something is done, or what Android does that isn't documented. Skip it if it would repeat the name.
- User-facing text goes in resources, in English and Spanish.
- Screens only use the components in `ui/design`. See [Interface](docs/ARCHITECTURE.md#interface).
- Add tests for everything but the views. [docs/TESTING.md](docs/TESTING.md#unit-tests) explains how to simulate the phone.

## Testing

The unit tests simulate the phone, but only Android decides where each sound plays. If you change something in `playback`, check it on a phone with Bluetooth headphones, or on the emulator with simulated ones. [docs/TESTING.md](docs/TESTING.md) explains how, and what to check.

If you change a screen, look at it in light and dark, in landscape and with large text (`adb shell settings put system font_scale 1.5`).

## Releases

1. Increase `versionCode` and `versionName` in `app/build.gradle.kts`, and push the change.
2. Create a [release on GitHub](https://github.com/albertocsouto/dad-player/releases/new) whose tag is that version with a "v", such as `v1.0.0`. Pushing the tag also works.

GitHub then builds the APK, signs it and adds it to the release in a few minutes. The key is in the secrets `SIGNING_KEY` (the keystore in base64) and `SIGNING_KEY_PASSWORD`. Android only accepts updates signed with the same key, so losing it would force everyone to reinstall the app.

Each release includes R8's `mapping.txt`, compressed, to read the crashes in the playback logs with Android's `retrace`.

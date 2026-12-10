<p align="center"><img src="art/logo.svg" width="128" alt="Hush logo"></p>

# Hush

*Stories on their way*

Hush is an Android app for mixing ambient sounds into calm sound environments
for sleep, focus and relaxation. Sounds play side by side at individual volumes,
mixes are saved as presets, and a sleep timer and alarms control playback.

Hush is a fork of [Noice for Android](https://github.com/trynoice/android-app)
and has no connection to the Noice backend services. It contains no accounts,
subscriptions, analytics, crash reporting or Google Play services.

<p align="center">
  <img src="art/screenshots/sounds.png" width="200" alt="Sounds">
  <img src="art/screenshots/player.png" width="200" alt="Player">
  <img src="art/screenshots/presets.png" width="200" alt="Presets">
  <img src="art/screenshots/packs.png" width="200" alt="Sound packs">
</p>

## Install

Every [release](https://github.com/moonwhaler/hush/releases) has the APK attached.

## Requirements

- Android 12 (API level 31) or later
- JDK 21 and the Android SDK (platform 37) to build

## Build

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

Release builds are signed when `keystore.jks` exists in the repository root and
the `KEY_ALIAS`, `STORE_PASSWORD` and `KEY_PASSWORD` environment variables
are set:

```sh
./gradlew assembleRelease
```

## Checks

```sh
./gradlew spotlessCheck lintDebug testDebugUnitTest
./gradlew connectedDebugAndroidTest   # needs a connected device or emulator
```

## License

[GNU GPL v3](LICENSE). Hush builds on Noice for Android, © 2019–2024 the Noice
Authors, licensed under the GNU GPL v3.
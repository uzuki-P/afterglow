# Afterglow

Afterglow is an always-on display for Android 8.0 and newer. Choose from 42 clock faces, save your favorites, and shuffle them each time the display wakes.

## Motion

Each face plays its own animation when the clock appears. Tap the preview to replay it. Enable **Loop animations** under **Motion** to keep supported faces moving. Loops start immediately and use more battery. **Animate each minute** controls short transitions on faces that are not looping.

## Getting started

1. Open **Faces** and choose **Browse faces**. Tap a heart to save a face.
2. Use **Preview** to see the full-screen clock. Double-tap to close it.
3. Open **Display** to choose how the clock wakes and grant the permissions needed for your settings.

## Build from source

Install JDK 17 and Android SDK Platform 37. Set `ANDROID_HOME` to your SDK directory, then run the Gradle wrapper from the project root.

```sh
./gradlew :app:assembleDebug :app:lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install it on a connected Android device, run `./gradlew :app:installDebug`.

For a release build, run `./gradlew :app:assembleRelease`. Without a local `keystore.properties`, the build uses your debug key. A build signed with a different key cannot update an existing installation.

## License

Afterglow's original code is licensed under the [GNU General Public License, version 3 only](LICENSE) (SPDX identifier `GPL-3.0-only`).

The bundled fonts retain their own SIL Open Font License 1.1 notices for [Big Shoulders](app/src/main/assets/fonts/OFL-BigShoulders.txt) and [Fraunces](app/src/main/assets/fonts/OFL-Fraunces.txt). The Gradle wrapper and third-party libraries retain their respective licenses.

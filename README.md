# Morse Skimmer for Android

Morse Skimmer for Android is a receive-only CW decoder for radio audio. It uses
[Vail](https://github.com/TheRealKamisama/vail-decoder) to track
multiple carriers at once and lets you switch between their decoded text by
tapping the spectrum or waterfall.

1. Play receiver audio near the phone microphone, or connect a compatible USB
   audio interface and let Android route it as the input.
2. Open the app and grant microphone permission. It listens automatically
   while visible and selects the first carrier that produces text.
3. Tap either plot to pick another carrier, or tap an empty frequency to wait
   for a signal there. Recognized callsigns appear in blue. The scale and
   frequency readout show audio tones in Hz.
4. Long press text to select and copy it. Tap **Clear** to empty the selected
   transcript while keeping its frequency.

The app follows the device orientation by default. Under **Settings → Screen orientation**,
choose **Landscape** or **Portrait** to lock it. Capture stops when the app
leaves the foreground and resumes when you return. Audio and decoded text are
processed on the device.

In **Settings**, use **Signal display** to choose **Spectrum**, **Waterfall**,
or **Spectrum & Waterfall**. Settings also shows the app version and the full
license text. **Source Code** opens the [GitHub repository](https://github.com/goodspeed34/MorseSkimmer4Android).

## Build

Install JDK 17 or later and Android SDK Platform 36, NDK 28.2.13676358, and
CMake 3.22.1 through Android Studio's SDK Manager. Open the project in Android
Studio, or set `ANDROID_HOME` and run:

```sh
./gradlew :app:assembleDebug :app:assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The APK supports Android 8 and later on arm64 and x86-64. The first Gradle build
may download the pinned Gradle distribution and Android build plugin. The native
dependencies build from the sources included in this repository.

The release APK is unsigned. To test simultaneous decoding across the displayed
band at 44.1 and 48 kHz on a development machine, run:

```sh
cmake -S app/src/main/cpp -B build/native
cmake --build build/native
ctest --test-dir build/native --output-on-failure
```

## License

The app is licensed under GPL-3.0-or-later. See [COPYING](COPYING) and the
[native dependency notices](third_party/README.md).

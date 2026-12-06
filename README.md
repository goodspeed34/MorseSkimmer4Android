# Morse Skimmer for Android

Morse Skimmer for Android is a receive-only CW decoder for radio audio. It tracks
multiple carriers at once and lets you switch between their decoded text by
tapping the spectrum or waterfall.

1. Play receiver audio near the phone microphone, or connect a compatible USB
   audio interface and let Android route it as the input.
2. Tap **Listen** and grant microphone permission. The first carrier that
   produces text is selected automatically.
3. Tap either plot to pick another carrier, or tap an empty frequency to wait
   for a signal there. Recognized callsigns appear in blue. The scale and
   frequency readout show audio tones in Hz.
4. Tap **Stop** to finish decoding and review the last text. Long press text
   to select and copy it. Tap **Clear** to empty the selected transcript
   while keeping its frequency. Starting a new capture clears the previous session.

The app follows the device orientation by default. Under **Settings → Screen orientation**,
choose **Landscape** or **Portrait** to lock it. Capture stops when the
app leaves the foreground. Audio and decoded text are processed on the device.

In **Settings**, use **Signal display** to choose **Spectrum**, **Waterfall**,
or **Spectrum & Waterfall**. Settings also shows the app version and the full
license text. **Source Code** opens the [GitHub repository](https://github.com/goodspeed34/MorseSkimmer4Android).

## Build

Install JDK 17 or later and Android SDK Platform 36, NDK 28.2.13676358, and
CMake 3.22.1 through Android Studio's SDK Manager. Open the project in Android
Studio, or set `ANDROID_HOME` and run:

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The APK supports Android 8 and later on arm64 and x86-64. The first Gradle build
may download the pinned Gradle distribution and Android build plugin. The native
dependencies build from the sources included in this repository.

## License

The app is licensed under GPL-3.0-or-later. See [COPYING](COPYING) and the
[native dependency notices](third_party/README.md).

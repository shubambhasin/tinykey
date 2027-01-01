# TinyKey

TinyKey is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (v4.2) with voice typing that runs entirely on
the phone. The app has no internet permission: speech is recognized on the device with
[TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), so dictation works offline.

Licensed under GPL-3.0, like HeliBoard. TinyASR and its models are Apache-2.0.

## What differs from HeliBoard

- **Voice typing.** The mic key dictates inside the keyboard instead of switching to another voice keyboard. The
  sentence being spoken appears underlined and updates live; a sound-level meter beside the mic shows it is listening.
- **Languages.** Dictation follows the keyboard's language. English, Russian and Ukrainian share one model; Hindi,
  Marathi and Urdu share another. Hindi is enabled by default and a globe key switches language.
- **Look.** Separate rounded keys by default, in two new colour themes: Frost (light) and Graphite (dark).
- **64-bit only.** The speech library is not built for 32-bit processors.

## Where the voice typing code is

| Path | What it holds |
| --- | --- |
| `app/src/main/java/helium314/keyboard/voice/` | Microphone capture, the recognition thread, text insertion, the level meter |
| `app/src/main/jni/voice/tinyasr_jni.c` | JNI bridge to the library |
| `app/src/main/jni/voice/prebuilt/<abi>/libtinyasr.a` | The TinyASR library, prebuilt per processor type |
| `app/src/main/assets/voice/` | The speech models and the voice-activity detector, unpacked |

The hooks into HeliBoard itself are small: `LatinIME.java` (mic key, cursor updates while dictating),
`SuggestionStripView.kt` (mic colour and meter), `InputAttributes.java` (the mic key is always available).

## Building

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. It needs the Android SDK and NDK 28.0.13004108 (Gradle installs the
NDK itself once the SDK licences are accepted).

## Rebuilding the speech library

`libtinyasr.a` comes from [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr), built with Rust:

```bash
cargo build --release --features c-api --target aarch64-linux-android
```

```bash
cargo build --release --features c-api --target x86_64-linux-android
```

Copy `target/<target>/release/libtinyasr.a` to `app/src/main/jni/voice/prebuilt/arm64-v8a/` and `.../x86_64/`, and
`include/tinyasr.h` to `app/src/main/jni/voice/`. A static library needs no NDK linker, only the Rust standard library
for those targets.

## Adding a dictation language

1. Download its model from the TinyASR repository (`models/<name>.tzf.gz`), unpack it into `app/src/main/assets/voice/`.
2. Add a line for it to `VoiceLanguage` in `voice/TinyAsr.kt`, with the language code the model uses.

Each model adds about 40 MB to the app.

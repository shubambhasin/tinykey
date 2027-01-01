# TinyKey

TinyKey is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (v4.2) with voice typing that runs entirely on
the phone. The app has no internet permission: speech is recognized on the device with
[TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), so dictation works offline.

Licensed under GPL-3.0, like HeliBoard. TinyASR and its models are Apache-2.0.

## What differs from HeliBoard

- **Voice typing.** The mic key dictates inside the keyboard instead of switching to another voice keyboard: tap to
  start and stop, or hold to talk. The sentence being spoken appears underlined and updates live. A listening panel
  covers the keys, and dictation ends by itself after 5 seconds of silence (8 if nothing was said).
- **Languages.** Dictation starts in the keyboard's language. English, Russian and Ukrainian share one model; Hindi,
  Marathi and Urdu share another. When several dictation languages are turned on as keyboards, tinylid listens to
  the first seconds and dictation restarts in the right one, replaying what was said. Hindi is enabled by default.
- **Voice commands.** "new line", "new paragraph", "delete that" and "stop listening", as whole utterances; the
  phrases (English and Hindi) are in `voice/VoiceCommand.kt`.
- **Look.** Separate rounded keys by default, in two new colour themes: Frost (light) and Graphite (dark).
- **64-bit only.** The speech library is not built for 32-bit processors.

## Where the voice typing code is

| Path | What it holds |
| --- | --- |
| `app/src/main/java/helium314/keyboard/voice/` | Microphone capture, the recognition thread, language check, commands, text insertion, the listening panel |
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

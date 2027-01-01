# TinyKey

TinyKey is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (v4.2) with voice typing that runs entirely on
the phone: speech is recognized on the device with [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), so
dictation works offline. The app's one use of the internet is downloading voice languages (see below).

Licensed under GPL-3.0, like HeliBoard. TinyASR and its models are Apache-2.0.

## What differs from HeliBoard

- **Voice typing.** The mic key dictates inside the keyboard instead of switching to another voice keyboard: tap to
  start and stop, or hold to talk. The sentence being spoken appears underlined and updates live. A listening panel
  covers the keys, and dictation ends by itself after 5 seconds of silence (8 if nothing was said).
- **Languages.** Dictation starts in the keyboard's language. English, Russian and Ukrainian share one model; Hindi,
  Marathi and Urdu share another. When several dictation languages are turned on as keyboards, tinylid listens to
  the first seconds and dictation restarts in the right one, replaying what was said. The Hindi keyboard is on by default only where the phone is set to Hindi or to India.
- **Languages on demand.** Only the English/Russian/Ukrainian model ships in the app. `assets/voice/catalog.json`
  (built by `tools/voice_catalog`) lists every other language with the size and SHA-256 of its model at one fixed
  revision of the TinyASR repository. `voice/VoiceModelDownloads.kt` is the only code that touches the network: it
  fetches a model the user asked for from Hugging Face and keeps it only if size and checksum match. The settings
  screen "Voice typing languages" downloads and removes them; pressing the mic for a language that is not on the
  phone opens it.
- **Cutting the internet.** Two levels. A switch on that screen ("Allow language downloads") stops the downloader
  from opening any connection. And the `offline` build (`./gradlew assembleOffline`) removes the internet
  permission from the manifest, so Android itself enforces it. Either way a language can be added from a file: a
  `.tzf.gz` from the TinyASR repository, accepted only if its SHA-256 is one the catalog lists.
- **When the text field changes.** Dictation is abandoned, not finished: words not yet written are dropped so they
  cannot land in the next field. "Delete that" and the language correction remove text only if it is still exactly
  what dictation wrote.
- **Voice commands.** "new line", "new paragraph", "delete that" and "stop listening", as whole utterances; the
  phrases (English and Hindi) are in `voice/VoiceCommand.kt`.
- **Interruptions.** A call, or another app taking the microphone, ends dictation with a message saying why. A
  recorder that dies (a headset unplugged) is reopened once. Other failures are saved as a report on the phone, which
  the settings offer to share; the app cannot send anything itself.
- **Hindi transliteration.** A Hindi keyboard with QWERTY keys (`CombiningRules=hi_translit`) that writes Devanagari,
  and is turned on by default on phones set to Hindi or to India. `event/HindiTransliterator.kt` looks each word up by a rough
  "skeleton" of its sounds in `assets/hi_translit.tsv`, so loose everyday spellings work, and converts unknown words
  by sound. `tools/hindi_translit/` builds that file and says where its data comes from.
- **Translations.** TinyKey's own texts are translated into 16 languages and kept apart from HeliBoard's string
  files: the setup screen in `tools/translations/setup_screen.py` (writes `res/values*/tinykey_setup.xml`), and the
  voice languages screen, listening panel, voice messages and problem report in
  `tools/translations/voice_screens.py` (writes `tinykey_voice.xml`). Edit the texts in those scripts and run them.
  The translations have not been reviewed by native speakers. Language names in the voice list come from the
  phone, and the listening panel suggests voice commands only for languages that have them (English, Hindi).
- **Look.** Separate rounded keys by default, in two new colour themes: Frost (light) and Graphite (dark).
- **64-bit only.** The speech library is not built for 32-bit processors.

## Where the voice typing code is

| Path | What it holds |
| --- | --- |
| `app/src/main/java/helium314/keyboard/voice/` | Microphone capture, the recognition thread, language check, commands, text insertion, the listening panel |
| `app/src/main/jni/voice/tinyasr_jni.c` | JNI bridge to the library |
| `app/src/main/jni/voice/prebuilt/<abi>/libtinyasr.a` | The TinyASR library, prebuilt per processor type |
| `app/src/main/assets/voice/` | The bundled speech model, the voice-activity detector, the language-ID model and the language catalog |

The hooks into HeliBoard itself are small: `LatinIME.java` (mic key, cursor updates while dictating),
`SuggestionStripView.kt` (mic colour and meter), `InputAttributes.java` (the mic key is always available).

## Tests

Unit tests, on the computer (voice commands, the library's JSON, Hindi transliteration):

```bash
./gradlew testDebugNoMinifyUnitTest --tests 'helium314.keyboard.voice.*' --tests 'helium314.keyboard.event.HindiTransliteratorTest'
```

Device tests (`app/src/androidTest`) run the real speech library on a phone or emulator with recorded speech in place
of the microphone: English dictation, Hindi detected and redone when the English keyboard is up, the automatic stop,
and losing the microphone. The two Hindi tests are skipped unless the Hindi model has been downloaded in the test
build (open its "Voice typing languages" screen once). `./gradlew connectedDebugNoMinifyAndroidTest` does not work for them: HeliBoard shuts its
process down when it starts while not enabled as a keyboard, which kills the test run. Install, enable, then run:

```bash
./gradlew assembleDebugNoMinify assembleDebugNoMinifyAndroidTest
```

```bash
adb install -r -t app/build/outputs/apk/debugNoMinify/TinyKey_*-debugNoMinify.apk
```

```bash
adb install -r -t app/build/outputs/apk/androidTest/debugNoMinify/app-debugNoMinify-androidTest.apk
```

```bash
adb shell ime enable org.tinykey.keyboard.debug/helium314.keyboard.latin.LatinIME
```

```bash
adb shell am instrument -w org.tinykey.keyboard.debug.test/androidx.test.runner.AndroidJUnitRunner
```

## Building

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. It needs the Android SDK and NDK 28.0.13004108 (Gradle installs the
NDK itself once the SDK licences are accepted).

## Rebuilding the speech library

`libtinyasr.a` is [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) at the commit named in
`tools/voice_library/TINYASR_COMMIT`, built with Rust. The copies in `app/src/main/jni/voice/prebuilt/` are what this
script makes, with Rust 1.101.0:

```bash
tools/voice_library/build_from_source.sh
```

It fetches that commit, checks that the library's headers are the ones the JNI bridge was written against, and builds
for `arm64-v8a` and `x86_64`. It needs cargo and the Rust standard library for the two targets
(`rustup target add aarch64-linux-android x86_64-linux-android`); tinyasr has no dependencies and a static library
needs no NDK linker. Local paths are kept out of the result, so two builds with the same Rust version are the same
file, byte for byte: that was checked by building from two different folders.

To move to a newer tinyasr: put its commit in `TINYASR_COMMIT`, copy its `include/tinyasr.h` and `include/tinylid.h`
to `app/src/main/jni/voice/`, adapt `tinyasr_jni.c` if the API changed, and run the script.

## Updating the dictation languages

`python3 tools/voice_catalog/make_catalog.py <languages.json> [revision]` rebuilds the catalog from a list of
languages and a revision of the TinyASR repository. To ship a model inside the app instead of offering it as a
download, unpack its `.tzf.gz` into `app/src/main/assets/voice/`; each adds about 40 MB.

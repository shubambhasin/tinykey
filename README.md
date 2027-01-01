# TinyKey

An Android keyboard with voice typing that runs entirely on the phone. What you say and type never leaves the
device, and dictation works offline. The app uses the internet for one thing only: downloading a voice language when
you ask for one.

<p>
  <img src="docs/keyboard-light.png" alt="TinyKey in its light theme" width="320">
  <img src="docs/keyboard-dark.png" alt="TinyKey in its dark theme" width="320">
</p>

TinyKey is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard). The keyboard itself is HeliBoard's work;
TinyKey adds on-device voice typing and a different default look. See [Credits](#credits) for who made what.

## Download

Get the latest APK from [Releases](https://github.com/shubambhasin/tinykey/releases). It needs a 64-bit Android phone.

There are two builds of each version. `TinyKey-<version>.apk` is the one most people want. `TinyKey-<version>-offline.apk`
has no internet permission at all, so Android guarantees it never connects; languages are added to it from files.
In the regular build, a switch under Settings › Voice typing languages turns downloads off.

1. Open the APK and allow installing from that source.
2. Open TinyKey and follow the two setup steps to enable it and select it as your keyboard.
3. Tap the mic at the top right of the keyboard and allow the microphone.

## What TinyKey adds

- **Offline voice typing.** Tap the mic, or hold it and talk. Words appear as you speak, with punctuation and capital
  letters. A panel with a sound-level meter covers the keys while it listens, and it stops by itself when you pause.
- **94 languages and script variants.** English, Russian and Ukrainian come inside the app; the others, Hindi among
  them, are a one-time download of about 35 MB each from the app's settings. Dictation starts in the keyboard's
  language and switches by itself if you are clearly speaking another one you have turned on and downloaded. Hindi
  keeps English words in English when you mix the two.
- **Voice commands.** Say "new line", "new paragraph", "delete that" or "stop listening" after a pause.
- **Hindi in English letters.** On the Hindi keyboard (on by default where the phone is set to Hindi or India, and
  under Languages & Layouts elsewhere), type "namaste" and get नमस्ते. Everyday spellings work the way
  people write them: "nahi", "accha" or "acha", "kya haal hai".
- **A separate-key look** by default, in light (Frost) and dark (Graphite).

## What comes from HeliBoard

Everything else: the layouts, autocorrect and suggestions, emoji and clipboard history, themes, one-handed and split
modes, and all the settings. For how to use those, including adding dictionaries and custom layouts, see
[HeliBoard's documentation](https://github.com/HeliBorg/HeliBoard/wiki).

TinyKey is based on HeliBoard 4.2 and is not affiliated with or endorsed by the HeliBoard project.

## Problems and feedback

Please report TinyKey problems [here](https://github.com/shubambhasin/tinykey/issues), not to HeliBoard: its
maintainers do not know this fork and cannot fix it.

## Building

See [TINYKEY.md](TINYKEY.md) for how to build the app, where the voice typing code is, how to rebuild the speech
library, and how to add a dictation language.

## Credits

TinyKey exists because of other people's work:

- **[HeliBoard](https://github.com/HeliBorg/HeliBoard)** and its
  [contributors](https://github.com/HeliBorg/HeliBoard/graphs/contributors): the keyboard this is a fork of.
  HeliBoard in turn builds on [OpenBoard](https://github.com/openboard-team/openboard) and the
  [AOSP Keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/), and credits
  [LineageOS](https://review.lineageos.org/admin/repos/LineageOS/android_packages_inputmethods_LatinIME),
  [Simple Keyboard](https://github.com/rkkr/simple-keyboard),
  [Indic Keyboard](https://gitlab.com/indicproject/indic-keyboard) and
  [FlorisBoard](https://github.com/florisboard/florisboard/).
- **[TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)** by Telegram
  ([source](https://github.com/dkaraush/tinyasr)): the speech recognition library and models.
- **[Silero VAD](https://github.com/snakers4/silero-vad)**: the voice activity detector used by TinyASR.
- **[FrequencyWords](https://github.com/hermitdave/FrequencyWords)** by Hermit Dave (CC BY-SA 4.0): the Hindi word
  counts behind transliteration typing.

## License

TinyKey is licensed under the [GNU General Public License v3.0](LICENSE), the same as HeliBoard. The complete source
code of every release is in this repository.

- The AOSP Keyboard parts are Apache 2.0; see [LICENSE-Apache-2.0](LICENSE-Apache-2.0).
- HeliBoard's icon, which TinyKey no longer uses, was [Creative Commons BY-SA 4.0](LICENSE-CC-BY-SA-4.0); the file
  is kept because HeliBoard's history in this repository still contains it.
- TinyASR and its models are Apache 2.0; Silero VAD is MIT.

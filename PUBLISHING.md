# Publishing TinyKey

What is ready, and what only the owner of the accounts can do.

## GitHub releases

Each release carries one APK: `TinyKey-<version>.apk`, built with `./gradlew assembleRelease`.

It needs `keystore.properties` (not in git) to be signed. Keep the keystore and its password backed up: an update
signed with a different key cannot be installed over an existing copy.

A second build type, `./gradlew assembleOffline`, makes the same app without the internet permission, with voice
languages added from files. It is kept in the source for people who want it and for F-Droid, but it is not attached
to releases (0.5.0 to 0.5.2 carried it).

## F-Droid

F-Droid builds apps from source on its own servers and signs them itself, so it needs a recipe, not an APK. An
F-Droid copy and a GitHub or Play copy are signed with different keys and cannot update each other.

### Changed after 0.5.11: the recipe needs an update before the next version

From the version after 0.5.11 the keyboard takes its speech engine from the TinyKey Speech library, which JitPack
builds from a tag of <https://github.com/shubambhasin/tinykey-speech>. The recipe described below was written for
0.5.10 and 0.5.11 and must not be submitted as it is, for two reasons. It no longer fits later versions:
`app/src/main/jni/voice/` is gone from this repository. And it never could have worked: the script it runs,
`tools/voice_library/build_from_source.sh`, was not committed (this repository ignores `*.sh` files), so it is
missing from those tags. The script now lives, committed, in the library's repository as
`tools/build_speech_library.sh`. The recipe in `fdroid/metadata/org.tinykey.keyboard.yml` is now the one for 0.5.12:
a plain Gradle build with no `srclibs`, `rm`, Rust or `build` line. Like the old one, it has never been run on
F-Droid's build server.

Open question for F-Droid's reviewers, not answered yet: the library arrives as a binary from JitPack with native
code inside. HeliBoard already takes one dependency from JitPack, so the repository is accepted, but a reviewer may
want the speech library built from source instead. That is possible: its repository has the same build script, and
the recipe could take it as a source library. Do this only if they ask.

### What was prepared for 0.5.11 (kept for reference)

- The recipe to submit: `fdroid/metadata/org.tinykey.keyboard.yml`, and the definition of the speech library's
  source it refers to, `fdroid/srclibs/tinyasr.yml`.
- `tools/voice_library/build_from_source.sh`: builds the speech library from its source. F-Droid does not accept
  prebuilt binaries, so the recipe deletes `app/src/main/jni/voice/prebuilt/` and runs this script on F-Droid's own
  checkout of tinyasr. The script was run on a Mac from a fresh download, twice from different folders with the same
  bytes as a result, and the app built with its output passes the device tests.
- `fastlane/metadata/android/en-US/`: title, descriptions, icon, banner, screenshots and changelog, in the layout
  F-Droid reads.

### Not tested

The recipe itself has never been run: that needs F-Droid's build server (`fdroid build`, Linux). Its syntax was
checked and it follows the recipes of HeliBoard and of other apps that build Rust. The parts most likely to need a
correction from a reviewer: the `rm` path, how Rust is installed (`apt-get install rustup`, then a pinned version),
and the Java version of the build server.

### What a reviewer may raise

- Voice languages are downloaded from Hugging Face, which is not free software as a service. TinyKey works without
  it (three languages are included, and others can be added from files), so it should need no anti-feature label,
  but the reviewers decide. The `offline` build type, which has no internet permission, is there if they ask for it.
- The bundled speech model is a binary with no source form in the usual sense. Its licence is Apache-2.0.
- tinyasr's repository also holds the model files, so its checkout is about 40 MB.

### To apply (needs a GitLab account)

1. Fork <https://gitlab.com/fdroid/fdroiddata>.
2. Copy `fdroid/metadata/org.tinykey.keyboard.yml` to its `metadata/`.
3. Open a merge request and answer the checklist in its template. The pipeline builds the app; fix what it reports
   (in this repository if the script is at fault, in the recipe otherwise).
4. A volunteer reviews it. This usually takes a few weeks.

For each later version: tag it `v<version>` here, and F-Droid's update check adds the build by itself
(`AutoUpdateMode: Version`), reusing the newest build entry.

## Google Play

Needs a Google Play developer account (a one-time US$25 fee and identity verification). A new personal account must
run a closed test with at least 12 testers opted in for 14 days before it may apply for production.

### Ready in this repository

- The upload file: `./gradlew bundleRelease` makes `app/build/outputs/bundle/release/app-release.aab`, signed with
  the TinyKey key. Play takes an app bundle, not an APK.
- Listing text in `fastlane/metadata/android/en-US/`: the short description (73 of 80 characters) and the full
  description, in plain text, since Play shows no HTML.
- Six phone screenshots in `images/phoneScreenshots/`, 1080×2160. Play refuses a screenshot whose long side is more
  than twice its short side, so a 1080×2400 capture does not pass: set the emulator with
  `adb shell wm size 1080x2160` before taking them, and `adb shell wm size reset` after.
- The icon (512×512) and the feature graphic (1024×500) in `images/`.
- The privacy policy: `website/privacy.html`, at <https://tinykey.vercel.app/privacy.html>.
- Checked on the 0.5.9 build: the three native libraries are aligned for 16 KB pages, which Play requires of apps
  that target Android 15 or later.

### What to enter in the Play Console

**Create app.** Name: `TinyKey: Voice Typing Keyboard` (30 characters, the limit). Default language: English (United
States). App, not game. Free. The package name `org.tinykey.keyboard` comes from the upload and can never be changed.

**App signing.** Choose to use your own key and upload the TinyKey key, so that a copy from GitHub and a copy from
Play can update each other. If Play makes its own key instead, the two can never be installed over one another.

**Store listing.** Category: Tools. Contact email: one you are happy to show publicly. Website:
<https://tinykey.vercel.app>.

**Privacy policy.** <https://tinykey.vercel.app/privacy.html>

**App access.** All functionality is available without special access (there is no login).

**Ads.** No, the app contains no ads.

**Content rating.** Category: Utility, productivity, communication or other. Answer No to every question: no
violence, no sexual content, no user-to-user communication, no sharing of location, no purchases.

**Target audience.** 18 and over is the simplest honest answer; nothing in the app is aimed at children.

**Data safety.**
- Does the app collect or share any of the required user data types? **No.**
  Play counts data as collected only when it leaves the device. Typed text, audio, contacts and the personal
  dictionary are all used on the device and never sent anywhere.
- Is all user data encrypted in transit? Not asked once the answer above is No. The one thing that is transferred, a
  voice language file from Hugging Face, travels over HTTPS and carries no user data.
- Do you provide a way to request data deletion? Not asked, for the same reason.

**Permissions you may be asked to explain.**
- Microphone: voice typing, started by the user with the mic key; audio is processed on the device and discarded.
- Contacts (optional, off until the user turns it on): names offered as typing suggestions, on the device only.
- Internet: downloading a voice typing language the user asks for.

**News, health, finance, government, COVID-19 declarations.** None apply.

### Order of work

1. Create the app and fill in everything above; the dashboard lists what is still missing.
2. Testing › Closed testing: make a track, upload the `.aab`, add the testers' Google account emails (or a Google
   Group), and send them the opt-in link. Twelve must stay opted in for 14 days in a row.
3. Fix what they report. Each new upload needs a higher `versionCode` in `app/build.gradle.kts`.
4. When the 14 days are up, apply for production access from the dashboard; it asks how the test went.
5. After approval, promote the tested build to production.

Things reviewers look at for keyboards: that the privacy policy covers typed text, that the microphone is used only
on a clear user action, and that the listing does not claim affiliation with other products.

## Website

`website/` is a static site: the home page and the privacy policy. It is published on Vercel; to publish again, run
`npx vercel deploy --prod` in that folder. Update the "Last updated" date in `privacy.html` when the policy changes.

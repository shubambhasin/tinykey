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

F-Droid builds apps from source on its own servers and signs them itself, so it needs a recipe, not an APK.

Ready in this repository:
- `fastlane/metadata/android/en-US/`: title, short and full description, icon, banner and screenshots, in the
  layout F-Droid reads.
- The offline build has no network use and needs no anti-feature label.

To consider before applying:
- F-Droid builds everything from source and does not accept prebuilt binaries. `app/src/main/jni/voice/prebuilt/`
  holds the TinyASR library prebuilt, so the recipe must build it from the TinyASR source with Rust instead
  (`TINYKEY.md`, "Rebuilding the speech library"), or the request will be refused.
- The regular build downloads models from Hugging Face. F-Droid may label that "Non-Free Network Services", or ask
  for the offline build to be the one it ships.
- The bundled speech model is a binary without a source form in the usual sense. Its licence is Apache-2.0, which
  F-Droid accepts, but reviewers may ask about it.

To apply (needs a GitLab account): fork <https://gitlab.com/fdroid/fdroiddata>, add
`metadata/org.tinykey.keyboard.yml` following <https://f-droid.org/docs/Build_Metadata_Reference/>, and open a merge
request. Review usually takes a few weeks.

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

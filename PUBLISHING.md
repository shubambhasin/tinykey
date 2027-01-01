# Publishing TinyKey

What is ready, and what only the owner of the accounts can do.

## GitHub releases

Each release carries two APKs built from the same commit and signed with the same key:

| File | Build | For |
| --- | --- | --- |
| `TinyKey-<version>.apk` | `./gradlew assembleRelease` | Most people. Can download voice languages. |
| `TinyKey-<version>-offline.apk` | `./gradlew assembleOffline` | People who want Android to guarantee the app never connects. No internet permission; languages are added from files. |

Both need `keystore.properties` (not in git) to be signed. Keep the keystore and its password backed up: an update
signed with a different key cannot be installed over an existing copy.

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

Needs a Google Play developer account (a one-time US$25 fee and identity verification).

Ready:
- Listing text and images in `fastlane/metadata/android/en-US/`: the icon is 512×512, the banner 1024×500.
- A privacy policy page: `website/privacy.html`, published with the website. Play requires its URL.
- A signed release build.

To do in the Play Console:
1. Create the app with package name `org.tinykey.keyboard`. The name cannot be changed later.
2. Upload an Android App Bundle rather than an APK: `./gradlew bundleRelease`. Play re-signs it; enrolling in Play
   App Signing with the existing key keeps GitHub and Play installs interchangeable.
3. Fill in the Data safety form. TinyKey collects and shares no data. Declare the microphone permission as used for
   voice typing, processed on the device.
4. Complete the content rating questionnaire and choose countries.
5. New personal accounts must run a closed test with at least 12 testers for 14 days before applying for production.

Things reviewers look at for keyboards: that the privacy policy covers typed text, that the microphone is used only
on a clear user action, and that the listing does not claim affiliation with other products.

## Website

`website/` is a static site: the home page and the privacy policy. It is published on Vercel; to publish again, run
`npx vercel deploy --prod` in that folder. Update the "Last updated" date in `privacy.html` when the policy changes.

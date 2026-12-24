# WikiHub

An Android reader and universal search for Wikipedia, Wiktionary, Wikisource and Wikimedia Commons.

- Unified search with site filter pills and infinite scroll
- Persistent tabs in a slide-out left pane
- Reader with images, tables, collapsible sections, working links and media fullscreen
- Optional text-selection popover entry (off by default in Settings)
- Language selectors, per-service default languages, bookmarks/recents and text size setting

Built with Kotlin and Jetpack Compose.

## Install

Download the APK from [Releases](https://github.com/tvekare/wikihub/releases). Android 8.0 or later.

## Build

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Same checks locally and in CI:

```bash
./gradlew spotlessCheck :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
./tools/check-apk.sh app/build/outputs/apk/debug/app-debug.apk
```

## Release

1. Run `./tools/make-keystore.sh` once to create `wikihub.jks`.
2. Add repository secrets:
   - `WIKIHUB_KEYSTORE_BASE64` — base64 of `wikihub.jks`
   - `WIKIHUB_KEYSTORE_PASSWORD`
   - `WIKIHUB_KEY_ALIAS` — `wikihub`
   - `WIKIHUB_KEY_PASSWORD`
3. Push a tag like `v0.2.0`; the release workflow builds, checks, signs, verifies and publishes `wikihub-v0.2.0.apk`.
The version name/code are derived from the tag.

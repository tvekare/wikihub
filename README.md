# WikiHub

<p align="center">
  <img src="docs/screenshot-tabs.png" width="240" alt="Tabs pane">
  <img src="docs/screenshot-search.png" width="240" alt="Search results">
  <img src="docs/screenshot-reader.png" width="240" alt="Article reader">
</p>

A Material You Android reader and universal search for Wikipedia, Wiktionary, Wikisource and Wikimedia Commons.

- Unified search with site filter pills and infinite scroll
- Persistent tabs in a slide-out left pane
- Reader with images, tables, collapsible sections, working links and media fullscreen
- Offline downloads for articles, Commons media and whole Wikisource books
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

## Licence

MIT — see [LICENSE](LICENSE).

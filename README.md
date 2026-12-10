# ABCD Browser

A minimal Android 15 browser built on the Android System WebView.

## Requirements

- Android 15 (API 35) and newer; minSdk 35
- arm64-v8a only
- Native Android UI; uses the system WebView engine
- A tiny JNI marker library locks the APK to arm64-v8a; no browser engine is bundled
- Native ad-filter runtime based on Edsuns/AdblockAndroid (LGPL-2.1); filter lists are downloaded separately

## Features

- Pure-black browser chrome with white text and thin white outlines
- Google is the default search engine
- Home shortcuts: Google, Gemini, ChatGPT, X, Instagram, Pixiv
- Long-press the address bar to bookmark the current page
- Long-press a home shortcut to remove it
- WebView tabs, tab switcher, swipe-to-close tab rows, and horizontal swipe switching
- Find in page, share, refresh, and new tab
- Long-press page context menu: open link in new tab/background tab, share, save image, Google Lens image search
- Saves downloaded images to the Android media gallery
- ABCD Shield: native ad filtering engine with EasyList, EasyPrivacy, AdGuard Base, Tracking Protection, Chinese and Annoyances subscriptions; in-app enable/disable and manual rule updates
- Anti-adblock repair mode: always enabled; detects and hides common full-screen 'disable your ad blocker' overlays and restores page scrolling

## Build

Open this repository in Android Studio (Iguana or newer), or build with Gradle 8.9 and JDK 17:

```sh
gradle assembleDebug
```

The release build enables R8 shrinking and resource shrinking. The APK is configured for arm64-v8a only.

## Notes

ABCD Shield uses the AdblockAndroid native filtering engine with EasyList/AdGuard-compatible network rules, cosmetic element hiding and scriptlet support. Filter subscriptions are downloaded to app-private storage and can be toggled or updated from the shield button. The always-on anti-adblock repair mode uses conservative page-text and overlay-size heuristics to remove common blocking dialogs and restore scrolling. It does not spoof ad impressions, clicks, or ad-network billing callbacks, and it cannot defeat server-side verification or every site-specific detector. WebView platform limitations still apply: this is not a full browser extension API and cannot guarantee identical coverage to uBlock Origin. The app uses the Android System WebView already provided by the device. It does not package Chromium or another browser engine. Browser chrome uses pure black backgrounds and white text. Web pages are not forcibly recolored: the app advertises a dark color preference so sites with their own dark theme can use it; sites without a native dark theme retain their original appearance. Algorithmic darkening is disabled. A minimal JNI marker library plus the arm64-v8a ABI filter makes the APK ARM64-only.

The GitHub Actions workflow installs the Android 15 SDK, NDK, and CMake, then builds debug and release APKs. The release APK is minified and signed with the CI-generated Android debug key for personal sideload testing; it is not a production signing key, and a later CI build may not be able to update an existing install. Replace the release signing configuration with your own private key before publishing. Download both APKs from the workflow run's **Artifacts** section.

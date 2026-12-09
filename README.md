# ABCD Browser

A minimal Android 15 browser built on the Android System WebView.

## Requirements

- Android 15 (API 35) and newer; minSdk 35
- arm64-v8a only
- Native Android UI; uses the system WebView engine
- No third-party runtime libraries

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

## Build

Open this repository in Android Studio (Iguana or newer), or build with Gradle 8.9 and JDK 17:

```sh
gradle assembleDebug
```

The release build enables R8 shrinking and resource shrinking. The APK is configured for arm64-v8a only.

## Notes

The app uses the Android System WebView already provided by the device. It does not package Chromium or another browser engine. Page darkening depends on the installed System WebView and site behavior; browser chrome itself is always pure black with white text.

<p align="center">
  <img src="docs/icon.png" width="112" alt="Simple TreeViewer for Android app icon">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>Shows any folder as a tree and exports it as TXT, DOCX or PDF – completely offline.</b><br>
  Folder tree · TXT / DOCX / PDF · 11 languages · No internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0.0" src="https://img.shields.io/badge/Version-2.0.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TreeViewer reads a folder with all its subfolders and files, shows it as an expandable tree and exports the whole structure or only the branches you tick. Handy for documenting project folders, archives, USB sticks or a download folder.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

## Screenshots

<p align="center">
  <img src="docs/screenshots/en/1-tree.png" width="200" alt="Folder tree with export progress">
  <img src="docs/screenshots/en/2-export.png" width="200" alt="Export dialog">
  <img src="docs/screenshots/en/3-settings.png" width="200" alt="Settings with the language list">
  <img src="docs/screenshots/en/4-language.png" width="200" alt="Language selection on first start">
</p>

## Features

- Scan any folder – via the system folder picker or the optional built-in browser (needs “All files access”).
- Expand, collapse and tick branches or single files; long-press for more actions.
- Export as **TXT** (classic tree lines), **DOCX** (Word) and **PDF** (graphical tree with icons), with sizes, file counts and dates if you like.
- Progress bar with percentage, elapsed time and estimated remaining time – also in the notification.
- Keeps working in the background; if Android 15+ reaches its 6-hour limit, the job ends cleanly.
- 11 languages: German, English, Mandarin Chinese, Hindi, Spanish, French, Arabic (right to left), Bengali, Portuguese, Russian, Urdu. Reports are written in the chosen language.
- Debug log as a .txt file – first 24 hours after installation, then the first minute after each start; can be switched on manually, set in minutes or made permanent.
- Reset and Quit buttons always at the bottom.

## Privacy

No internet permission, no tracking, no ads. App backups are disabled, so logs and folder paths never end up in a cloud backup. Permissions: foreground service and notifications (background work), optional “All files access” for the built-in browser.

## Build from source

Open the folder in Android Studio (JDK 17+, Android SDK 35) and build the variant `githubRelease`, or run `./gradlew assembleGithubRelease`. Without your own key the APK is signed with the debug key; see the comments in `app/build.gradle.kts` for using your own keystore. Tests: `./gradlew testGithubDebugUnitTest`.

## License

Apache License 2.0 – see [LICENSE](LICENSE).

<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von Simple TreeViewer for Android">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>Zeigt jeden Ordner als Baum und exportiert ihn als TXT, DOCX oder PDF – komplett offline.</b><br>
  Ordnerbaum · TXT / DOCX / PDF · 11 Sprachen · Ohne Internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0.0" src="https://img.shields.io/badge/Version-2.0.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TreeViewer liest einen Ordner mit allen Unterordnern und Dateien ein, zeigt ihn als aufklappbaren Baum und exportiert die ganze Struktur oder nur die angehakten Zweige. Praktisch, um Projektordner, Archive, USB-Sticks oder den Download-Ordner zu dokumentieren.

**Download:** Die APK liegt auf der [Release-Seite](../../releases/latest). Benötigt Android 8.0 oder neuer.

## Bildschirmfotos

<p align="center">
  <img src="docs/screenshots/de/1-tree.png" width="200" alt="Ordnerbaum mit Export-Fortschritt">
  <img src="docs/screenshots/de/2-export.png" width="200" alt="Export-Dialog">
  <img src="docs/screenshots/de/3-settings.png" width="200" alt="Einstellungen mit der Sprachliste">
  <img src="docs/screenshots/de/4-language.png" width="200" alt="Sprachwahl beim ersten Start">
</p>

## Funktionen

- Beliebigen Ordner einlesen – über die Ordnerauswahl des Systems oder den optionalen integrierten Browser (braucht „Zugriff auf alle Dateien“).
- Zweige auf- und zuklappen, Zweige oder einzelne Dateien anhaken; langes Tippen für weitere Aktionen.
- Export als **TXT** (klassische Baumlinien), **DOCX** (Word) und **PDF** (grafischer Baum mit Symbolen), wahlweise mit Größen, Dateianzahl und Datum.
- Fortschrittsleiste mit Prozent, vergangener Zeit und geschätzter Restzeit – auch in der Benachrichtigung.
- Arbeitet im Hintergrund weiter; erreicht Android 15+ die 6-Stunden-Grenze, endet der Auftrag sauber.
- 11 Sprachen: Deutsch, Englisch, Mandarin, Hindi, Spanisch, Französisch, Arabisch (von rechts nach links), Bengali, Portugiesisch, Russisch, Urdu. Berichte erscheinen in der gewählten Sprache.
- Debug-Protokoll als .txt – die ersten 24 Stunden nach der Installation, danach die erste Minute nach jedem Start; manuell einschaltbar, in Minuten einstellbar oder dauerhaft.
- Knöpfe „Zurücksetzen“ und „Beenden“ immer unten.

## Datenschutz

Keine Internet-Berechtigung, kein Tracking, keine Werbung. App-Sicherungen sind ausgeschaltet, Protokolle und Ordnerpfade landen also nie in einem Cloud-Backup. Berechtigungen: Vordergrunddienst und Benachrichtigungen (Hintergrundarbeit), optional „Zugriff auf alle Dateien“ für den integrierten Browser.

## Aus dem Quellcode bauen

Ordner in Android Studio öffnen (JDK 17+, Android SDK 35) und die Variante `githubRelease` bauen, oder `./gradlew assembleGithubRelease` ausführen. Ohne eigenen Schlüssel wird die APK mit dem Debug-Schlüssel signiert; zum eigenen Schlüssel siehe die Kommentare in `app/build.gradle.kts`. Tests: `./gradlew testGithubDebugUnitTest`.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).

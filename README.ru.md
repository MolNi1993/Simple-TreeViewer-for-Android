<p align="center">
  <img src="docs/icon.png" width="112" alt="Значок приложения Simple TreeViewer for Android">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>Показывает любую папку в виде дерева и экспортирует её в TXT, DOCX или PDF – полностью офлайн.</b><br>
  Дерево папок · TXT / DOCX / PDF · 11 языков · Без интернета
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
  <a href="README.de.md">Deutsch</a> ·
  <b>Русский</b> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TreeViewer считывает папку со всеми подпапками и файлами, показывает её в виде раскрывающегося дерева и экспортирует всю структуру или только отмеченные ветви. Удобно для описания папок проектов, архивов, флешек или папки загрузок.

**Скачать:** APK находится на [странице релизов](../../releases/latest). Требуется Android 8.0 или новее.

## Снимки экрана

<p align="center">
  <img src="docs/screenshots/ru/1-tree.png" width="200" alt="Дерево папок с ходом экспорта">
  <img src="docs/screenshots/ru/2-export.png" width="200" alt="Окно экспорта">
  <img src="docs/screenshots/ru/3-settings.png" width="200" alt="Настройки со списком языков">
  <img src="docs/screenshots/ru/4-language.png" width="200" alt="Выбор языка при первом запуске">
</p>

## Возможности

- Сканирование любой папки – через системный выбор папки или необязательный встроенный обозреватель (нужен «Доступ ко всем файлам»).
- Раскрытие, свёртывание и отметка ветвей или отдельных файлов; долгое нажатие – дополнительные действия.
- Экспорт в **TXT** (классические линии дерева), **DOCX** (Word) и **PDF** (графическое дерево со значками), по желанию с размерами, числом файлов и датами.
- Индикатор хода с процентами, прошедшим и оставшимся временем – также в уведомлении.
- Работает в фоне; если Android 15+ достигает лимита в 6 часов, задача корректно завершается.
- 11 языков: немецкий, английский, китайский (путунхуа), хинди, испанский, французский, арабский (справа налево), бенгальский, португальский, русский, урду. Отчёты создаются на выбранном языке.
- Журнал отладки в .txt – первые 24 часа после установки, затем первая минута после каждого запуска; можно включить вручную, задать в минутах или вести постоянно.
- Кнопки «Сбросить» и «Выйти» всегда внизу.

## Конфиденциальность

Нет доступа к интернету, нет отслеживания, нет рекламы. Резервное копирование приложения отключено, поэтому журналы и пути к папкам не попадают в облачные копии. Разрешения: фоновая служба и уведомления (фоновая работа), по желанию «Доступ ко всем файлам» для встроенного обозревателя.

## Сборка из исходного кода

Откройте папку в Android Studio (JDK 17+, Android SDK 35) и соберите вариант `githubRelease` или выполните `./gradlew assembleGithubRelease`. Без собственного ключа APK подписывается отладочным ключом; см. комментарии в `app/build.gradle.kts`. Тесты: `./gradlew testGithubDebugUnitTest`.

## Лицензия

Apache License 2.0 – см. [LICENSE](LICENSE).

<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l’app Simple TreeViewer for Android">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>Affiche n’importe quel dossier sous forme d’arbre et l’exporte en TXT, DOCX ou PDF – entièrement hors ligne.</b><br>
  Arborescence · TXT / DOCX / PDF · 11 langues · Sans Internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0.0" src="https://img.shields.io/badge/Version-2.0.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TreeViewer lit un dossier avec tous ses sous-dossiers et fichiers, l’affiche sous forme d’arbre dépliable et exporte toute la structure ou seulement les branches cochées. Pratique pour documenter des dossiers de projet, des archives, des clés USB ou un dossier de téléchargements.

**Téléchargement :** l’APK se trouve sur la [page des versions](../../releases/latest). Nécessite Android 8.0 ou plus récent.

## Captures d’écran

<p align="center">
  <img src="docs/screenshots/fr/1-tree.png" width="200" alt="Arborescence avec progression de l’export">
  <img src="docs/screenshots/fr/2-export.png" width="200" alt="Fenêtre d’export">
  <img src="docs/screenshots/fr/3-settings.png" width="200" alt="Paramètres avec la liste des langues">
  <img src="docs/screenshots/fr/4-language.png" width="200" alt="Choix de la langue au premier démarrage">
</p>

## Fonctions

- Analyse de n’importe quel dossier – via le sélecteur du système ou le navigateur intégré facultatif (nécessite « Accès à tous les fichiers »).
- Déplier, replier et cocher des branches ou des fichiers ; appui long pour d’autres actions.
- Export en **TXT** (lignes d’arbre classiques), **DOCX** (Word) et **PDF** (arbre graphique avec icônes), avec tailles, nombre de fichiers et dates au choix.
- Barre de progression avec pourcentage, temps écoulé et temps restant estimé – aussi dans la notification.
- Continue en arrière-plan ; si Android 15+ atteint sa limite de 6 heures, la tâche se termine proprement.
- 11 langues : allemand, anglais, chinois mandarin, hindi, espagnol, français, arabe (de droite à gauche), bengali, portugais, russe, ourdou. Les rapports sont rédigés dans la langue choisie.
- Journal de débogage en .txt – 24 premières heures après l’installation, puis la première minute après chaque démarrage ; activation manuelle, durée en minutes ou permanente.
- Boutons Réinitialiser et Quitter toujours en bas.

## Confidentialité

Aucune autorisation Internet, aucun suivi, aucune publicité. Les sauvegardes de l’app sont désactivées : journaux et chemins de dossiers ne finissent jamais dans une sauvegarde cloud. Autorisations : service de premier plan et notifications (travail en arrière-plan), « Accès à tous les fichiers » facultatif pour le navigateur intégré.

## Compiler depuis les sources

Ouvrez le dossier dans Android Studio (JDK 17+, Android SDK 35) et compilez la variante `githubRelease`, ou lancez `./gradlew assembleGithubRelease`. Sans clé personnelle, l’APK est signé avec la clé de débogage ; voir les commentaires dans `app/build.gradle.kts`. Tests : `./gradlew testGithubDebugUnitTest`.

## Licence

Apache License 2.0 – voir [LICENSE](LICENSE).

<p align="center">
  <img src="docs/icon.png" width="112" alt="Simple TreeViewer for Android 应用图标">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>以树状结构显示任意文件夹，并导出为 TXT、DOCX 或 PDF——完全离线。</b><br>
  文件夹树 · TXT / DOCX / PDF · 11 种语言 · 无需联网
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
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TreeViewer 会读取一个文件夹及其所有子文件夹和文件，以可展开的树显示，并导出整个结构或仅导出勾选的分支。适合用来记录项目文件夹、归档、U 盘或下载文件夹的内容。

**下载：** APK 位于[发布页面](../../releases/latest)。需要 Android 8.0 或更高版本。

## 截图

<p align="center">
  <img src="docs/screenshots/zh/1-tree.png" width="200" alt="带导出进度的文件夹树">
  <img src="docs/screenshots/zh/2-export.png" width="200" alt="导出对话框">
  <img src="docs/screenshots/zh/3-settings.png" width="200" alt="带语言列表的设置">
  <img src="docs/screenshots/zh/4-language.png" width="200" alt="首次启动时选择语言">
</p>

## 功能

- 扫描任意文件夹——使用系统文件夹选择器，或可选的内置浏览器（需要“所有文件访问权限”）。
- 展开、折叠并勾选分支或单个文件；长按可执行更多操作。
- 导出为 **TXT**（经典树线）、**DOCX**（Word）和 **PDF**（带图标的图形树），可选包含大小、文件数量和日期。
- 进度条显示百分比、已用时间和预计剩余时间——通知中也会显示。
- 可在后台继续运行；当 Android 15+ 达到 6 小时限制时，任务会正常结束。
- 11 种语言：德语、英语、中文（普通话）、印地语、西班牙语、法语、阿拉伯语（从右到左）、孟加拉语、葡萄牙语、俄语、乌尔都语。报告使用所选语言生成。
- 调试日志为 .txt 文件——安装后的前 24 小时记录，之后在每次启动后的第一分钟记录；可手动开启、按分钟设置或持续记录。
- “重置”和“退出”按钮始终位于底部。

## 隐私

没有联网权限，没有跟踪，没有广告。应用备份已关闭，因此日志和文件夹路径不会进入云备份。权限：前台服务和通知（后台工作），以及可选的“所有文件访问权限”（用于内置浏览器）。

## 从源代码构建

在 Android Studio 中打开该文件夹（JDK 17+，Android SDK 35），构建 `githubRelease` 变体，或运行 `./gradlew assembleGithubRelease`。没有自己的密钥时，APK 使用调试密钥签名；如需使用自己的密钥，请参阅 `app/build.gradle.kts` 中的注释。测试：`./gradlew testGithubDebugUnitTest`。

## 许可证

Apache License 2.0——见 [LICENSE](LICENSE)。

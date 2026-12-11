<p align="center">
  <img src="docs/icon.png" width="112" alt="Simple TreeViewer for Android ऐप आइकन">
</p>

<h1 align="center">Simple TreeViewer for Android</h1>

<p align="center">
  <b>किसी भी फ़ोल्डर को ट्री के रूप में दिखाता है और उसे TXT, DOCX या PDF में निर्यात करता है – पूरी तरह ऑफ़लाइन।</b><br>
  फ़ोल्डर ट्री · TXT / DOCX / PDF · 11 भाषाएँ · इंटरनेट नहीं चाहिए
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
  <a href="README.zh.md">中文</a> ·
  <b>हिन्दी</b>
</p>

---

TreeViewer किसी फ़ोल्डर को उसके सभी सबफ़ोल्डर और फ़ाइलों के साथ पढ़ता है, उसे खुलने-बंद होने वाले ट्री के रूप में दिखाता है और पूरी संरचना या केवल चुनी हुई शाखाएँ निर्यात करता है। प्रोजेक्ट फ़ोल्डर, आर्काइव, USB स्टिक या डाउनलोड फ़ोल्डर का ब्योरा बनाने के लिए उपयोगी।

**डाउनलोड:** APK [रिलीज़ पेज](../../releases/latest) पर है। Android 8.0 या नया ज़रूरी है।

## स्क्रीनशॉट

<p align="center">
  <img src="docs/screenshots/hi/1-tree.png" width="200" alt="निर्यात प्रगति के साथ फ़ोल्डर ट्री">
  <img src="docs/screenshots/hi/2-export.png" width="200" alt="निर्यात डायलॉग">
  <img src="docs/screenshots/hi/3-settings.png" width="200" alt="भाषा सूची के साथ सेटिंग्स">
  <img src="docs/screenshots/hi/4-language.png" width="200" alt="पहली शुरुआत पर भाषा चुनना">
</p>

## सुविधाएँ

- कोई भी फ़ोल्डर स्कैन करें – सिस्टम फ़ोल्डर चयनकर्ता से या वैकल्पिक बिल्ट-इन ब्राउज़र से (इसके लिए “सभी फ़ाइलों का ऐक्सेस” चाहिए)।
- शाखाएँ खोलें, समेटें और शाखाएँ या अलग-अलग फ़ाइलें चुनें; और विकल्पों के लिए देर तक दबाएँ।
- **TXT** (क्लासिक ट्री रेखाएँ), **DOCX** (Word) और **PDF** (आइकन वाला ग्राफ़िकल ट्री) में निर्यात, चाहें तो आकार, फ़ाइलों की संख्या और तारीख के साथ।
- प्रतिशत, बीते समय और अनुमानित बाकी समय वाली प्रगति पट्टी – सूचना में भी।
- बैकग्राउंड में काम जारी रहता है; Android 15+ की 6 घंटे की सीमा पूरी होने पर काम ठीक से समाप्त होता है।
- 11 भाषाएँ: जर्मन, अंग्रेज़ी, मंदारिन चीनी, हिन्दी, स्पेनिश, फ़्रेंच, अरबी (दाएँ से बाएँ), बांग्ला, पुर्तगाली, रूसी, उर्दू। रिपोर्ट चुनी हुई भाषा में बनती हैं।
- .txt डीबग लॉग – इंस्टॉलेशन के बाद पहले 24 घंटे, फिर हर शुरुआत के बाद पहला मिनट; मैनुअल रूप से चालू, मिनटों में तय या स्थायी किया जा सकता है।
- “रीसेट” और “बंद करें” बटन हमेशा नीचे।

## गोपनीयता

इंटरनेट की अनुमति नहीं, कोई ट्रैकिंग नहीं, कोई विज्ञापन नहीं। ऐप बैकअप बंद है, इसलिए लॉग और फ़ोल्डर पाथ कभी क्लाउड बैकअप में नहीं जाते। अनुमतियाँ: फ़ोरग्राउंड सेवा और सूचनाएँ (बैकग्राउंड काम), बिल्ट-इन ब्राउज़र के लिए वैकल्पिक “सभी फ़ाइलों का ऐक्सेस”।

## सोर्स कोड से बनाना

फ़ोल्डर को Android Studio में खोलें (JDK 17+, Android SDK 35) और `githubRelease` वैरिएंट बनाएँ, या `./gradlew assembleGithubRelease` चलाएँ। अपनी कुंजी के बिना APK डीबग कुंजी से साइन होता है; अपनी कुंजी के लिए `app/build.gradle.kts` की टिप्पणियाँ देखें। टेस्ट: `./gradlew testGithubDebugUnitTest`।

## लाइसेंस

Apache License 2.0 – देखें [LICENSE](LICENSE)।

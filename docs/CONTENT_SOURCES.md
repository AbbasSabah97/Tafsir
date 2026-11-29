# Sources and ingestion decision — Tafsir

## Product decision
- The only commentary source in the app is **Tafsir al-Tabari (Jami' al-Bayan)**.
- Quran text remains a separate component (Tanzil, Hafs) and must remain verbatim.
- No other tafsir may be imported from either supplied site.

## Source A — King Saud University e-Mushaf (Ayat)
User-supplied URLs:
- Sample page: https://quran.ksu.edu.sa/tafseer/tabary/sura1-aya1.html
- Tafsir index: https://quran.ksu.edu.sa/tafseer/tabary/

### Inspection results
- The sample page was opened and inspected directly.
- It contains the surah/ayah navigation, identifies the displayed commentary as **الطبري - Al-Tabari**, and shows the commentary text for Al-Fatiha 1.
- The page exposes navigation for all 114 surahs and links for the ayahs of the selected surah.
- The sample page also exposes selectors for other tafsirs. The app importer must select the Tabari section only and must never import the other selectors.
- The KSU Ayat project information page credits different external sources for Quran images, Quran text/translations, tafsir, and recitations. This matters: KSU is a presentation/aggregation point, not necessarily the copyright owner of every underlying content item.
- The Ayat app privacy/copyright page states that the app's intellectual property belongs to King Saud University and describes a limited license for distribution of the Ayat app. It does **not** establish permission to copy its tafsir corpus into a separate third-party APK.

### Technical assessment
This is the best of the two supplied URLs for direct per-ayah comparison and validating the rendered Tabari section. The inspected page confirms that the text is present and readable in HTML. However, no explicit blanket license for downloading and repackaging all tafsir text was found on the inspected pages.

## Source B — QuranIslam tafsir site and repository
User-supplied URL:
- https://quranislam.github.io/tafsir/
Repository:
- https://github.com/QuranIslam/tafsir

### Inspection results
- The site describes a Quran index with Tafsir al-Tabari, Tafsir Ibn Kathir, and al-Tafsir al-Muyassar; it is not a Tabari-only corpus.
- The repository contains per-surah/per-ayah HTML pages and a Quran data file.
- The inspected `sura1-aya1.html` contains more than one tafsir section. Extraction must isolate the Tabari section by its explicit heading and boundaries; importing the whole HTML would violate the product requirement.
- The root README only gives a short project description. No root `LICENSE` or `LICENSE.txt` was found in the repository paths checked. Thus the repository does not currently provide an explicit reuse license for the content.

### Technical assessment
Useful as a second cross-check and possible data-structure reference. It is not a confirmed redistribution source until the content provenance and permission are clarified.

## Implementation decision
1. Use KSU Ayat as the primary **reference for per-ayah verification**.
2. Use QuranIslam as a secondary comparison source, never as a reason to import its other tafsirs.
3. Keep the content importer separate from the Android app. It must:
   - accept only the Tabari content section;
   - preserve the source wording and punctuation;
   - store surah/ayah identifiers and source URL;
   - detect missing, duplicate, or empty ayah records;
   - produce a manifest containing source, retrieval date, record counts, and SHA-256 hashes.
4. Do not mark the offline corpus complete until all expected records are present and the full set has been checked against source navigation.
5. The supplied websites do not, based on the pages/repository metadata inspected, establish a clear blanket license for repackaging the complete text. The fact that the app is for personal use does not itself document permission. Before committing a copied corpus to the app repository or distributing an APK containing it, obtain the relevant rights/permission or identify a source whose license explicitly covers the intended local copy.

## Current status
- [x] Inspect KSU sample page and confirm Tabari text is displayed.
- [x] Confirm KSU page has surah/ayah navigation.
- [x] Inspect QuranIslam homepage and sample per-ayah HTML.
- [x] Check QuranIslam root README and root license paths; no explicit license found in those paths.
- [x] Confirm both supplied sources include or expose content beyond Tabari, requiring strict filtering.
- [ ] Establish provenance/permission for the complete Tabari corpus.
- [ ] Build and run the full-corpus extractor.
- [ ] Verify coverage for all 114 surahs and all ayahs, including exceptional basmala handling.
- [ ] Import approved corpus into Room.
- [ ] Connect reader, tafsir, browsing, favorites, history, and progress UI.
- [ ] Integrate prayer calculation and five reminders.
- [ ] Run CI and install/test on Android 11 device.
- [ ] Publish final APK artifact.

## Important release note
A successful Gradle build is not evidence that the corpus is complete or that the app's end-to-end behavior has been tested on a phone. Release status must separately report source verification, corpus validation, unit tests, APK build, and device testing.


## 5. نتيجة الفحص المباشر لحالة OpenArabic

في 2026-11-29 تمت مراجعة صفحة مستودع OpenArabic/0200AH مباشرة:
https://github.com/OpenArabic/0200AH

تعرض الصفحة العمل `0310Tabari.JamicBayan` ضمن ملفات `.inProgress` بعدد يقارب 2,850,544 كلمة و**0 وحدات منطقية**. وهذا يعني أن النسخة المعروضة لا توفر حالياً حدوداً بنيوية موثقة يمكن استخدامها لربط كل مقطع تفسير بآية محددة. لذلك:

- لا تُعتمد هذه النسخة مباشرة كبيانات قارئ آية-بآية.
- لا يجوز تقسيم النص إلى آيات بالتخمين أو بالاعتماد على علامات نصية غير مثبتة.
- يمكن الاحتفاظ بها كمرشح نصي للمعالجة فقط، إلى أن تُحدد نسخة/طبعة مناسبة ويُنجز الربط والتحقق.
- يجب أن يقارن الربط الناتج بمصحف الآيات وبمواضع النص في الطبعة المصدرية، مع تقرير تغطية لكل سورة.

المصدر يشرح أن وجود ملفات `.inProgress` و`.completed` و`.mARkdown` يمثل مراحل عمل مختلفة، وأنه قد توجد عدة نسخ وطبعات للعمل الواحد، وأنه ينبغي تقييم النسخ قبل اختيارها. راجع:
https://openiti.org/documentation/

**الحالة الحالية:** مصدر الطبري معروف ومفهرس، لكن لم يتم بعد إثبات نسخة كاملة مقسمة إلى 6,236 وحدة آية. لا نعلن اكتمال التفسير حتى يتحقق ذلك.

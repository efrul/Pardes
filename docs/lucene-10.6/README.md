<div dir="rtl">

# Lucene 10.6.0 במקום 10.5.2: ניסיון בענף (3.12.2026)

Lucene 10.6.0 יצאה ב־29.10.2026. פרדס משתמשת ב־10.5.2, כמו זית 0.6.12 ו־SeforimLibrary, שכותבת בה את האינדקסים של הספרייה. כאן פרדס עוברת ל־10.6.0 בענף `claude/happy-fermi-hg65qi`: בנייה, טסטים, ומדידה של החיפוש בשתי הגרסאות על הספרייה המלאה. הענף לא מוזג.

## מה הוחלף

- **דסקטופ:** `lucene = "10.6.0"` ב־`gradle/libs.versions.toml`. SeforimLibrary, תת־המודול של זית, לא השתנה: הקטלוג שלו נשאר על 10.5.2, ובבנייה המשותפת (composite build) Gradle בוחר את הגרסה הגבוהה, 10.6.0, לכל ה־classpath של האפליקציה.
- **אנדרואיד:** `androidApp/lucene-android` בונה את lucene-core 10.6.0 (ושלוש המחלקות של lucene-analysis-common). שבעת הקבצים שנערכו ב־"// Android:" הועתקו מחדש ממקורות 10.6.0, והעריכות הוחלו עליהם שוב בלי שינוי. Lucene עצמה שינתה ארבעה מהם:
  - `Version`: נוספה `LUCENE_10_6_0`.
  - `VectorizationProvider`: Java 27 היא הגבול העליון במקום 26. בנוסף, הבדיקה שלא מפעילה את ה־Vector API במכונה עם JVMCI (מהדר ה־JIT של GraalVM) חלה עכשיו רק מתחת ל־Java 25. הגרסה לאנדרואיד מוחקת את כל החלק הזה ממילא.
  - `FSDirectory`: הערה בלבד.
  - `AttributeFactory`: diamond (`<>`) במקום שם הטיפוס.
- **קבצים נלווים:** `LICENSE.txt` ו־`NOTICE.txt` של 10.6.0 זהים לאלה של 10.5.2, ולכן לא השתנו. גם שם הגרסה במסך הרישיונות של האנדרואיד עודכן, וכך גם ההערות של `build.gradle.kts` ושל בדיקות העשן.
- **כלי המדידה** של [`fusion-compare`](../fusion-compare/) ושל [`catalog-order`](../catalog-order/) מורידים את 10.6.0, כמו האפליקציה.
- **לא שונו:**
  - SeforimLibrary;
  - סקריפטי הבנייה של efrul/pardes-semantic: קובצי החיפוש לפי משמעות (`pardes.vec.lucene`) צריכים להיקרא גם בגרסאות שכבר מותקנות אצל המשתמשים, שהן על 10.5.2. `index_builder.sh` שם בונה את `VectorIndexBuilder` של פרדס עם lucene-core 10.5.2 שהוא מוריד בעצמו, ולא לוקח את הגרסה מהקטלוג של פרדס. לכן חבילה שנבנית שם נשארת על 10.5.2 גם אחרי מעבר כזה. רק המשימה `buildVectorIndex` של `SeforimApp` לוקחת את הגרסה מהקטלוג, ובענף הזה תכתוב ב־10.6.0.

## תאימות האינדקסים: בכיוון אחד בלבד

הקודק זהה בשתי הגרסאות (Lucene104), אבל 10.6.0 כותבת commit בגרסה 11 של קובץ ה־segments (ב־10.5.2: גרסה 10), ו־doc values בגרסה 3: נתוני ה־DISI עוברים לקובץ נפרד, `.dvp` (GITHUB#16298). [`tools/Compat.java`](tools/Compat.java) כותב אינדקס קטן עם כל סוגי השדות שיש באינדקסים של פרדס, ואז קורא אותו או מוסיף לו בגרסה האחרת:

| מי כתב | 10.5.2 קוראת | 10.6.0 קוראת |
|---|---|---|
| 10.5.2 | כן | כן |
| 10.6.0 | לא | כן |
| 10.5.2, ואחריה הוספה ב־10.6.0 | לא | כן |

10.5.2 נכשלת על ה־commit של 10.6.0, גם בקריאה וגם בהוספה: `IndexFormatTooNewException: Format version is not supported (… segments_N): 11 (needs to be between 9 and 10)`.

מה זה אומר בפועל:

1. **הספרייה כפי שהיא משוחררת נקראת ב־10.6.0 כמו שהיא.** זה כולל את האינדקס של SeforimLibrary, שנכתב ב־10.5.2, ואת קובצי החיפוש לפי משמעות. אין צורך לבנות אינדקס מחדש.
2. **מה שפרדס על 10.6.0 כותבת, 10.5.2 כבר לא קוראת.** פרדס כותבת לאינדקס רק בעדכון דלתא (`DbDeltaUpdateService`), דרך IndexWriter. אחרי עדכון כזה, האינדקס של הספרייה לא ייפתח בשום תוכנה על 10.5.2:
   - **חזרה לגרסה קודמת של פרדס:** החיפוש לא ייפתח עד שהספרייה תותקן מחדש.
   - **ספרייה של זית בשימוש במקומה** (`ForeignLibraries`): עדכון דלתא של פרדס כותב לתיקייה של זית, וזית, שעדיין על 10.5.2, לא תקרא אחריו את האינדקס.
   - **העברה מהמחשב לטלפון** (`push-desktop-library.sh`): ספרייה שעודכנה בפרדס למחשב על 10.6.0 לא תיקרא בפרדס לאנדרואיד על 10.5.2. בכיוון ההפוך אין בעיה.
3. **לכן מעבר כזה צריך לקרות בבת אחת בדסקטופ ובאנדרואיד** (בענף הזה שניהם על 10.6.0). זית ו־SeforimLibrary עדיין על 10.5.2. הספרייה וקובצי החיפוש לפי משמעות צריכים להמשיך להיכתב ב־10.5.2 כל עוד יש משתמשים בגרסאות קודמות.

## מה נבדק

- **דסקטופ, כל הטסטים:** `:SeforimApp:jvmTest` על 10.6.0 עבר: 310 מחלקות, 2,133 טסטים, 0 כישלונות. 71 טסטים דולגו, אלה שצריכים ספרייה אמיתית.
- **דסקטופ, עם הספרייה המלאה:** 16 מחלקות הטסטים שקוראות את הספרייה (`v3-20261012193827`, עם `seforim.db.lucene` ו־lookup אמיתיים). שתי ריצות על 10.6.0 וריצה על 10.5.2, באותו קוד מקומפל: בריצה על 10.5.2 הוחלפה רק Lucene של ה־runtime, דרך init script.

  | ריצה | Lucene ב־runtime | טסטים | עברו | נכשלו | דולגו |
  |---|---|---|---|---|---|
  | 1 | 10.6.0 | 70 | 69 | 1 | 0 |
  | 2 | 10.5.2 | 70 | 65 | 1 | 4 |
  | 3 | 10.6.0 | 70 | 65 | 1 | 4 |

  בשלוש הריצות נכשל אותו טסט, `AuthorScopeSearchTest`, ובאותה הודעה: `expected:<Author(authorId=150)> but was:<Book(bookId=1735)>`.

  - **למה הוא נכשל:** הטסט מצפה שאחרי סינון לספר אחד וניקוי הסינון החיפוש יחזור לספרים של המחבר. אבל `showOnlyCategory(null)` כבר לא מחזיר אותו לשם, כך שהכישלון לא קשור ל־Lucene.
  - **הדילוגים:** ארבעת הטסטים של `LibrarySiddurSourceTest` קוראים את הספרייה ממשתנה אחר, `SEFORIM_DB`. הוא הוגדר רק בריצה הראשונה, ושם הם עברו. הם לא משתמשים ב־Lucene.
- **אנדרואיד, ה־jar המתוקן:**
  - `check-min-api.sh`: אפס הפניות מעל API 26, ואף אחת לא חסרה ב־API 26 או ב־33. ה־jar המקורי של 10.6.0, לפני התיקון: 47 הפניות מעל API 26, ו־241 חסרות ב־API 26.
  - `smoke/CompatFallbacks.java`: עבר בשני המסלולים, API 33 ומעלה ו־API 26–32. כ־3.2 מיליון השוואות, ו־CheckIndex נקי.
  - `smoke/LuceneSmoke.java` על עותק של `seforim.db.lookup.lucene`, גם עם `-Dlucene.android.forceFallbacks=true`: הפלט זהה לחלוטין לזה של ה־jar של 10.5.2.
- **אנדרואיד, האפליקציה:**
  - `:app:assembleRelease` עבר (APK של 37.6MB), וגם `check-release-dex.sh`: אחרי R8 נשארו קריאות VarHandle רק ב־`AndroidCompatApi33`.
  - `:app:testDebugUnitTest`: 16 מחלקות, 115 טסטים, כישלון אחד. הטסט שנכשל, `MeaningFacetsTest` ("a hybrid session lists the lines only its meaning search found, in its order"), לא קשור ל־Lucene: הגרסה של `HybridSearchEngine` לאנדרואיד לא מממשת את `meaningHits`, ולכן מוחזרת ברירת המחדל של `MeaningFacets`, רשימה ריקה. הטסט של הדסקטופ, שהועתק לאנדרואיד, מצפה לשורה.
  - שלושה טסטים של הדסקטופ הוצאו מהריצה: `HybridSearchEngineFallbackTest`, `PendingSemanticPackTest` ו־`SemanticPackReleasesTest`. הם לא מתקמפלים באנדרואיד מאז 1.12.2026, גם על 10.5.2: הם מזכירים את `SessionViews`, את `renameWaiting` ואת `infoOf`, שחסרים בגרסאות של אנדרואיד (הסקיל `pardes-semantic-search`).
- **לא נבדק כאן:**
  - **ה־native image של GraalVM**, שבו יוצאת גרסת הדסקטופ ברוב הפלטפורמות (`desktop-release.yml`). מה שכן נבדק: כל 60 מחלקות Lucene שב־`SeforimApp/src/graalvm/reachability-metadata.json` קיימות ב־10.6.0 בדיוק כמו ב־10.5.2 (ארבע של backward-codecs חסרות בשתיהן), ורשימות ה־SPI של lucene-core זהות. ב־lucene-analysis-common נוספו רק factories של תאית ושל CaseFolding. הבנייה עצמה צריכה GraalVM של Oracle והרבה זיכרון; לפני מיזוג צריך לנסות אותה בהרצה של ה־workflow.
  - **אפליקציית האנדרואיד על מכשיר או אמולטור.**

## מדידת החיפוש

המדידה עדיין רצה, והתוצאות שלה יתווספו כאן.

## אם ממזגים

- **להחליט על התאימות:** מה שכתוב למעלה בסעיף התאימות, ובעיקר מה קורה לספרייה של זית שבשימוש במקומה.
- **לעדכן את הטקסטים שמזכירים את 10.5.2:**
  - `CLAUDE.md` (Key Technologies);
  - `docs/PARDES_PLAN.md` ("Lucene stays 10.5.2");
  - `androidApp/docs/DEVELOPMENT.md`;
  - בסקיל `zayit-android`: `SKILL.md`, `references/lucene-android.md`, `references/architecture.md` ו־`references/desktop-reference.md`.
- **ב־efrul/pardes-semantic:** `index_builder.sh` צריך להישאר על 10.5.2 כל עוד גרסאות על 10.5.2 צריכות לקרוא את החבילות, וחבילה לא תיבנה ב־`buildVectorIndex` של פרדס.
- **לבנות את ה־native image** ולבדוק אותו.

## איך מריצים

הכלים נמצאים ב־[`tools/`](tools/):

```bash
python3 docs/lucene-10.6/tools/make_searches.py ../pardes-semantic searches.tsv
JAVA=<JDK 21>/bin/java bash docs/lucene-10.6/tools/build.sh /tmp/ab-10.5.2 10.5.2
JAVA=<JDK 21>/bin/java bash docs/lucene-10.6/tools/build.sh /tmp/ab-10.6.0 10.6.0
cat <library>/seforim.db.lucene/* <library>/pardes.vec.lucene/* > /dev/null
<JDK 25>/bin/java -Xmx6g -Dab.rounds=2 -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$(cat /tmp/ab-10.5.2/classpath.txt)" LuceneABKt <library>/seforim.db searches.tsv a.jsonl
<JDK 25>/bin/java -Xmx6g -Dab.rounds=2 -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$(cat /tmp/ab-10.6.0/classpath.txt)" LuceneABKt <library>/seforim.db searches.tsv b.jsonl
python3 docs/lucene-10.6/tools/compare.py a.jsonl b.jsonl 10.5.2 10.6.0
```

- הפקודה `cat` מכניסה את האינדקסים ל־page cache לפני המדידה.
- קובצי החיפוש לפי משמעות (`pardes-model/` ו־`pardes.vec.lucene/`) צריכים להיות ליד הספרייה.
- הפלט כולל רק מזהי שורות וציונים, בלי טקסט מהספרייה.

</div>

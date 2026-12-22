package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.resolvePlace
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.LibraryPlace
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.hebrewNumeral
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.RepositoryReferenceSource
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLDecoder

// Pardes's own, beside desktop's links (DeepLinks.kt): a source by its name, for another app to open. The ids of
// zayit://book are those of one version of the library, so an app that does not read the library cannot write them.

private const val PREFIX = "$ZAYIT_SCHEME://ref/"

// A daf, with its amud when it is said: "31", "31a", "31b"
private val DAF = Regex("""(\d{1,3})([ab]?)""")

// The titles a name said is compared with: "רמב״ם הלכות תפילה" is in those of dozens of commentaries, before the book itself
private const val MAX_TITLES = 200

/** Whether [uri] names a source, one of this library's or not. */
fun isSourceLink(uri: String): Boolean = uri.startsWith(PREFIX)

/**
 * Where the source [uri] names is in the library, named as in Sefaria's own links:
 *  - zayit://ref/Genesis.23    -> a perek of the Tanakh
 *  - zayit://ref/Genesis.23.2  -> a pasuk
 *  - zayit://ref/Shabbat.31b   -> an amud of the Bavli; without its letter, amud א
 *  - zayit://ref/Ruth          -> the beginning of the book
 *
 * A range ("Genesis.23.2-5") is at its first place, and a part of an amud ("Shabbat.31b.4") at the amud.
 *
 * The places to look at, the first one found is the source's: a masechta's last daf may have no amud ב. None when the
 * link is no source's, its numbers are not numbers, or its book is neither of the Tanakh nor of the Bavli.
 */
internal fun sourcePlaces(uri: String): List<LibraryPlace> {
    if (!isSourceLink(uri)) return emptyList()
    val source = runCatching { URLDecoder.decode(uri.removePrefix(PREFIX), "UTF-8") }.getOrNull() ?: return emptyList()
    val parts = source.trim().trimEnd('/').substringBefore('-').split('.')
    val name = parts[0].replace('_', ' ')
    TANAKH[name]?.let { return listOfNotNull(tanakhPlace(it, parts.drop(1))) }
    return MASECHTOS[name]?.let { bavliPlaces(it, parts.drop(1)) }.orEmpty()
}

private fun tanakhPlace(
    title: String,
    numbers: List<String>,
): LibraryPlace? {
    val letters = numbers.map { hebrewNumeral(it.toIntOrNull()?.takeIf { n -> n in 1..999 } ?: return null) }
    val perek = letters.firstOrNull() ?: return LibraryPlace(title)
    return LibraryPlace(title, toc = listOf("פרק $perek"), ref = letters.getOrNull(1)?.let { "$title $perek, $it" })
}

private fun bavliPlaces(
    title: String,
    numbers: List<String>,
): List<LibraryPlace> {
    if (numbers.isEmpty()) return listOf(LibraryPlace(title))
    val (number, amud) = DAF.matchEntire(numbers[0])?.destructured ?: return emptyList()
    val daf = hebrewNumeral(number.toInt())
    val headings = if (amud == "b") listOf("דף $daf:", "דף $daf.") else listOf("דף $daf.")
    return headings.map { LibraryPlace(title, toc = listOf(it)) }
}

/** The words [uri] says a source in ("רמב״ם הלכות שבת פרק ב"); null when it names none, or in Sefaria's names. */
internal fun saidSource(uri: String): String? {
    if (!isSourceLink(uri)) return null
    val said = runCatching { URLDecoder.decode(uri.removePrefix(PREFIX), "UTF-8") }.getOrNull() ?: return null
    return said.trim().takeIf { text -> text.any { it in 'א'..'ת' } }
}

/**
 * What the source [uri] names opens: its book at its line, or at its beginning when the library has no such perek or
 * daf; null when it does not have the book, or [uri] names none. Words that are no book's name are searched for.
 */
internal suspend fun ZayitApplication.sourceLinked(uri: String): Destination? =
    withContext(Dispatchers.IO) {
        val repository = libraryStore.repository()
        val said = saidSource(uri) ?: return@withContext repository.sourceNamed(uri)
        // Without the title index the books are found as the library writes their names
        val lookup = runCatching { search.lookup() }.getOrNull()
        val titles = { name: String -> lookup?.booksByName(name, MAX_TITLES).orEmpty() }
        val source = SaidSource(RepositoryReferenceSource(repository), titles, repository::getBookCore)
        val place = runCatching { source.find(said) }.getOrNull() ?: return@withContext Destination.Search(said)
        Destination.Book(bookId = place.book.id, lineId = place.lineId, title = place.book.title)
    }

private suspend fun SeforimRepository.sourceNamed(uri: String): Destination.Book? {
    val opened = sourcePlaces(uri).mapNotNull { runCatching { resolvePlace(it) }.getOrNull() }
    val place = opened.firstOrNull { it.lineId != null } ?: opened.firstOrNull()
    return place?.let { Destination.Book(bookId = it.book.id, lineId = it.lineId, title = it.book.title) }
}

/** Sefaria's names of the Tanakh's books, and the library's titles. */
internal val TANAKH: Map<String, String> =
    mapOf(
        "Genesis" to "בראשית",
        "Exodus" to "שמות",
        "Leviticus" to "ויקרא",
        "Numbers" to "במדבר",
        "Deuteronomy" to "דברים",
        "Joshua" to "יהושע",
        "Judges" to "שופטים",
        "I Samuel" to "שמואל א",
        "II Samuel" to "שמואל ב",
        "I Kings" to "מלכים א",
        "II Kings" to "מלכים ב",
        "Isaiah" to "ישעיהו",
        "Jeremiah" to "ירמיהו",
        "Ezekiel" to "יחזקאל",
        "Hosea" to "הושע",
        "Joel" to "יואל",
        "Amos" to "עמוס",
        "Obadiah" to "עובדיה",
        "Jonah" to "יונה",
        "Micah" to "מיכה",
        "Nahum" to "נחום",
        "Habakkuk" to "חבקוק",
        "Zephaniah" to "צפניה",
        "Haggai" to "חגי",
        "Zechariah" to "זכריה",
        "Malachi" to "מלאכי",
        "Psalms" to "תהילים",
        "Proverbs" to "משלי",
        "Job" to "איוב",
        "Song of Songs" to "שיר השירים",
        "Ruth" to "רות",
        "Lamentations" to "איכה",
        "Ecclesiastes" to "קהלת",
        "Esther" to "אסתר",
        "Daniel" to "דניאל",
        "Ezra" to "עזרא",
        "Nehemiah" to "נחמיה",
        "I Chronicles" to "דברי הימים א",
        "II Chronicles" to "דברי הימים ב",
    )

/** Sefaria's names of the Bavli's masechtos, and the library's titles. */
internal val MASECHTOS: Map<String, String> =
    mapOf(
        "Berakhot" to "ברכות",
        "Shabbat" to "שבת",
        "Eruvin" to "עירובין",
        "Pesachim" to "פסחים",
        "Yoma" to "יומא",
        "Sukkah" to "סוכה",
        "Beitzah" to "ביצה",
        "Rosh Hashanah" to "ראש השנה",
        "Taanit" to "תענית",
        "Megillah" to "מגילה",
        "Moed Katan" to "מועד קטן",
        "Chagigah" to "חגיגה",
        "Yevamot" to "יבמות",
        "Ketubot" to "כתובות",
        "Nedarim" to "נדרים",
        "Nazir" to "נזיר",
        "Sotah" to "סוטה",
        "Gittin" to "גיטין",
        "Kiddushin" to "קידושין",
        "Bava Kamma" to "בבא קמא",
        "Bava Metzia" to "בבא מציעא",
        "Bava Batra" to "בבא בתרא",
        "Sanhedrin" to "סנהדרין",
        "Makkot" to "מכות",
        "Shevuot" to "שבועות",
        "Avodah Zarah" to "עבודה זרה",
        "Horayot" to "הוריות",
        "Zevachim" to "זבחים",
        "Menachot" to "מנחות",
        "Chullin" to "חולין",
        "Bekhorot" to "בכורות",
        "Arakhin" to "ערכין",
        "Temurah" to "תמורה",
        "Keritot" to "כריתות",
        "Meilah" to "מעילה",
        "Tamid" to "תמיד",
        "Niddah" to "נדה",
    )

package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.runtime.Immutable
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import dev.zacsweers.metro.Inject
import io.github.kdroidfilter.seforimapp.framework.database.LibraryReader
import io.github.kdroidfilter.seforimapp.logger.warnln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Pardes: where a biography's places open in the library (MentionRefs.kt), and which of its person's works the library
// has, read by LibraryReader as SefariaLines reads it: the repository has no query by heRef, nor by a book's title.

/** Where a mention opens: its book, and its line there (null for the book's start). */
@Immutable
data class MentionPlace(
    val bookId: Long,
    val lineId: Long?,
)

/**
 * The library's places of a biography: a mention's line, found by the heRef its place names (the first of its books the
 * library has, at the most precise of its places it has, at the book's start when it has none of them), and the books
 * of the person's works.
 */
@Inject
class BiographyPlaces(
    private val library: LibraryReader,
) {
    /** The places of [targets] the library has; empty when it can't be read. */
    suspend fun placesOf(targets: Collection<MentionTarget>): Map<MentionTarget, MentionPlace> =
        read(emptyMap()) { connection ->
            targets
                .distinct()
                .mapNotNull { target ->
                    placeOf(connection, target)?.let { target to it }
                }.toMap()
        }

    /** Of the titles of [works], those the library has as a book by an author named as the person ([names]), with its book. */
    suspend fun booksOf(
        works: List<String>,
        names: List<String>,
    ): Map<String, Long> = read(emptyMap()) { connection -> worksIn(connection, works, names) }

    private suspend fun <T> read(
        otherwise: T,
        query: (SqlDriver) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            runCatching { library.read(query) }
                .getOrElse {
                    warnln { "[BiographyPlaces] the library could not be read: $it" }
                    otherwise
                }
        }

    internal companion object {
        // A heRef as a place is compared with it: without its commas, its spaces single ("איכה רבה,  ד, א": "איכה רבה ד א")
        private const val SEARCHABLE = "replace(replace(replace(heRef, ',', ''), '  ', ' '), '  ', ' ')"
        private const val LINE =
            "SELECT id, lineIndex FROM line WHERE bookId = ? AND ($SEARCHABLE = ? OR $SEARCHABLE LIKE ? ESCAPE '\\') ORDER BY lineIndex LIMIT 1"
        private const val LINE_AT = "SELECT id, heRef FROM line WHERE bookId = ? AND lineIndex = ?"
        private const val BOOK = "SELECT id FROM book WHERE title = ? ORDER BY id LIMIT 1"
        private const val TITLED =
            "SELECT b.id, a.name FROM book b LEFT JOIN book_author ba ON ba.bookId = b.id LEFT JOIN author a ON a.id = ba.authorId " +
                "WHERE b.title IN (?, ?) ORDER BY b.id"

        /** [target]'s place on [connection]: its first book the library has, at the first of its places found there. */
        fun placeOf(
            connection: SqlDriver,
            target: MentionTarget,
        ): MentionPlace? {
            var start: MentionPlace? = null
            for (title in target.books) {
                val book = bookId(connection, title) ?: continue
                target.places.firstNotNullOfOrNull { place -> lineAt(connection, book, searchable("$title $place")) }?.let {
                    return MentionPlace(book, it)
                }
                if (start == null) start = MentionPlace(book, null)
            }
            return start
        }

        /** [BiographyPlaces.booksOf] on [connection]: a work's book, its title the work's and an author sharing a name's word. */
        fun worksIn(
            connection: SqlDriver,
            works: List<String>,
            names: List<String>,
        ): Map<String, Long> {
            val words = distinctiveWords(names)
            if (words.isEmpty()) return emptyMap()
            return works
                .distinct()
                .mapNotNull { work ->
                    val title =
                        work
                            .replace(NOTE, " ")
                            .replace('״', '"')
                            .replace('׳', '\'')
                            .replace(SPACES, " ")
                            .trim()
                    val books = titled(connection, title)
                    books.firstOrNull { (_, author) -> author != null && distinctiveWords(listOf(author)).any(words::contains) }?.let {
                        work to
                            it.first
                    }
                }.toMap()
        }

        /** [text] as a heRef is compared with it: without commas, its spaces single. */
        fun searchable(text: String): String = text.replace(",", "").replace(SPACES, " ").trim()

        // The first line of [bookId] whose heRef is [heRef] or starts with it and a space; the heading just before it when
        // that has no heRef of its own (a daf's "דף לד:", a chapter's title), so that the place opens on its heading
        private fun lineAt(
            connection: SqlDriver,
            bookId: Long,
            heRef: String,
        ): Long? {
            val pattern = heRef.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + " %"
            val (id, index) =
                connection
                    .executeQuery(
                        null,
                        LINE,
                        { rows -> QueryResult.Value(if (rows.next().value) (rows.getLong(0) ?: 0L) to (rows.getLong(1) ?: 0L) else null) },
                        3,
                    ) {
                        bindLong(0, bookId)
                        bindString(1, heRef)
                        bindString(2, pattern)
                    }.value ?: return null
            val heading =
                connection
                    .executeQuery(
                        null,
                        LINE_AT,
                        { rows ->
                            QueryResult.Value(
                                if (rows.next().value &&
                                    rows.getString(1).isNullOrBlank()
                                ) {
                                    rows.getLong(0)
                                } else {
                                    null
                                },
                            )
                        },
                        2,
                    ) {
                        bindLong(0, bookId)
                        bindLong(1, index - 1)
                    }.value
            return heading ?: id
        }

        private fun bookId(
            connection: SqlDriver,
            title: String,
        ): Long? =
            connection
                .executeQuery(null, BOOK, { rows -> QueryResult.Value(if (rows.next().value) rows.getLong(0) else null) }, 1) {
                    bindString(0, title)
                }.value

        // The books titled [title] (its gershayim either way), each with an author of it, or none
        private fun titled(
            connection: SqlDriver,
            title: String,
        ): List<Pair<Long, String?>> =
            connection
                .executeQuery(
                    null,
                    TITLED,
                    { rows ->
                        QueryResult.Value(buildList { while (rows.next().value) add((rows.getLong(0) ?: 0L) to rows.getString(1)) })
                    },
                    2,
                ) {
                    bindString(0, title)
                    bindString(1, title.replace('"', '״').replace('\'', '׳'))
                }.value

        // The words of [names] that tell a person apart: not a title, a "son of", a lineage, or one of the commonest first
        // names; an acronym without its article ("הרמב"ם" is "רמב"ם")
        private fun distinctiveWords(names: List<String>): Set<String> =
            names
                .flatMap { name ->
                    name
                        .replace(NOTE, " ")
                        .replace('״', '"')
                        .replace('׳', '\'')
                        .split(WORD_BREAK)
                }.map { word -> if ('"' in word && word.startsWith('ה') && word.length > MIN_ACRONYM) word.drop(1) else word }
                .filter { it.length > 1 && it !in COMMON_WORDS }
                .toSet()

        private val NOTE = Regex("""\([^)]*\)|\[[^]]*]""")
        private val SPACES = Regex("""\s+""")
        private val WORD_BREAK = Regex("""[\s,.;:\-–]+""")
        private const val MIN_ACRONYM = 3

        private val COMMON_WORDS =
            """
            רבי רב הרב רבנו רבינו ר' מרן הגאון הקדוש החסיד האדמו"ר אדמו"ר מוהר"ר בן בר ב"ר בת זצ"ל זצוק"ל ז"ל
            ע"ה הכהן הלוי כהן לוי כ"ץ סג"ל אבן די דה משה יוסף אברהם יצחק יעקב דוד שלמה שמואל חיים מאיר אליהו
            יהודה מרדכי אהרן אהרון ישראל צבי מנחם שמעון בנימין נתן זאב אריה דב ברוך אליעזר אלעזר יחזקאל פנחס
            ישעיה ישעיהו חנוך נחמן יהושע יחיאל מיכל נח רפאל עזרא זלמן לייב ליב הירש מענדל בער העשיל גדליה יונה
            עקיבא יוחנן ראובן מנשה אפרים שבתי שמחה שלום
            """.trimIndent().split(SPACES).toSet()
    }
}

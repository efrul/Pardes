package io.github.kdroidfilter.seforimapp.android.data

import android.util.Log
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.DictionarySource
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.KleiKodeshPack
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.indexedEntries
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.linesToRead
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.textEntries
import io.github.kdroidfilter.seforimapp.features.sefaria.KrupnikDictionary
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

// Port of the data part of desktop 0.6.10 features/home/widgets/library/DictionaryWidget.kt: the library's dictionaries,
// each parsed with its own rule, normalised and looked up as desktop does. Android adds a disk cache of the parsed
// entries (v3), so a phone reads each dictionary book once per library, not once per launch. With Pardes desktop's
// dictionaries from Klei Kodesh's data (desktop's KleiKodeshDictionary.kt, compiled as it is, syncDesktopHome), and
// Krupnik's from Sefaria's (features/sefaria).

/**
 * A dictionary: a book of the library, [bookTitle], each one marking its words in its own way (see [parse]); or, from
 * Klei Kodesh's data ([KleiKodeshPack]), books of the library by their index of headwords, or words with their text
 * ([attribution] names where it is from).
 */
internal enum class Dictionary(
    val bookTitle: String,
    val label: String,
    val source: DictionarySource = DictionarySource.BOOK,
    val attribution: String? = null,
) {
    ARUKH("ספר הערוך", "הערוך"),
    HAFLAAH("הפלאה שבערכין על ספר הערוך", "הפלאה שבערכין"),
    LAAZEI_RASHI("אוצר לעזי רש\"י", "לעזי רש״י"),
    SHORASHIM("ספר השרשים לרדק", "השרשים לרד״ק"),
    METZUDAT("מצודת ציון על הנביאים והכתובים", "מצודת ציון", DictionarySource.INDEX),
    MALBIM("מלבי״ם, ביאור המילות", "ביאור המילות", DictionarySource.INDEX),
    MIKROPEDIA("מיקרופדיה תלמודית", "מיקרופדיה תלמודית", DictionarySource.INDEX),
    MENACHEM("מחברת מנחם", "מחברת מנחם", DictionarySource.INDEX),
    ARAMAIC(
        "מילון ארמי־עברי",
        "ארמית",
        DictionarySource.TEXT,
        attribution = "המילון הארמי־עברי של תורת אמת, מתוך נתוני כתבי הקודש (כלי קודש), ברשותם",
    ),
    WIKIPEDIA(
        "ויקיפדיה העברית",
        "ראשי תיבות",
        DictionarySource.TEXT,
        attribution = "מתוך ויקיפדיה העברית, בידי כותביה · CC BY-SA",
    ),

    // Pardes: Krupnik's dictionary of the Talmud (1927, public domain), as Sefaria has it (features/sefaria)
    KRUPNIK(
        "מילון התלמוד לקרופניק",
        "קרופניק",
        DictionarySource.TEXT,
        attribution = "מילון התלמוד של קרופניק וזילברמן (1927, נחלת הכלל), כפי שהוא בספריא",
    ),
    ;

    companion object {
        /** The dictionary named [name], if it comes from [source]. */
        fun of(
            name: String?,
            source: DictionarySource,
        ) = entries.find { it.name == name && it.source == source }
    }
}

/**
 * A word of [dictionary], the start of its explanation, and its lines in the book, [first] to [last]; or, of no book
 * ([bookId] -1), its whole [text].
 */
internal data class DictionaryEntry(
    val word: String,
    val gloss: String,
    val dictionary: Dictionary,
    val bookId: Long,
    val lineId: Long,
    val first: Int,
    val last: Int = first,
    val text: String? = null,
) {
    val key = normalizeWord(word.replace(CORRECTED, ""))
}

private const val RESULT_LIMIT = 50
private const val GLOSS_LENGTH = 160
private const val PAGE_LINES = 300

// Each text dictionary's entries take ids below -1 - its ordinal * this, apart from the others'
private const val TEXT_ID_SPAN = 1_000_000L

/** A title as Klei Kodesh's index spells it, and as a library may: באור or ביאור, " or ״. */
internal fun titleVariants(title: String) =
    listOf(title, title.replace("באור", "ביאור"), title.replace("ביאור", "באור"))
        .flatMap { listOf(it, it.replace('"', '״'), it.replace('״', '"')) }
        .distinct()

private val TAG = Regex("<[^>]+>")

// הערוך: <b><big>אגמא</big></b> [German]. explanation
private val ARUKH_ENTRY = Regex("""^<b><big>(.+?)</big></b>\s*(.*)""")

// Its words come with a German translation in brackets, of no use to its readers today
private val GERMAN = Regex("""^\[[^]]*]\.?\s*""")

// הפלאה שבערכין: <b>אבלא</b> explanation
private val BOLD_ENTRY = Regex("""^<b>(.+?)</b>\s*(.*)""")

// לעזי רש"י: 17 / (ברכות כד:) / <b>סנטר</b> מינטו"ן / menton / <b>סנטר</b> notes
private val LAAZ_ENTRY = Regex("""^\d+ / \(([^)]*)\) / <b>(.+?)</b>([^/]*)/([^/]*)/\s*<b>(.+?)</b>""")

// A few have their fields otherwise divided: the rest of the line explains them
private val LAAZ_LOOSE = Regex("""^\d+ / \(([^)]*)\) / <b>(.+?)</b>(.*)""")

// A word the editor set right: (סנטרו) [סנטר] is looked up as סנטר
private val CORRECTED = Regex("""\([^)]*\)|[\[\]]""")

private val ROOT = Regex("""^<h3>(.+?)</h3>""")

private fun String.plain() = replace(TAG, "").replace("&nbsp;", " ").trim()

// The end of a letter (נשלם אות הבית), and the רד״ק's list of Aramaic words by book (בספר דניאל)
private val NOT_A_WORD = Regex("""^(נשלם|סליק|בספר )""")

/** From the first letter's heading (אות האל״ף) on: the preface's bold lines and headings aren't words. */
private fun List<Line>.fromFirstLetter() = dropWhile { !(it.content.startsWith("<h2") && it.content.plain().startsWith("אות")) }

/** [lines] of [bookId], the book of this dictionary, as its entries; its headings and other lines left out. */
internal fun Dictionary.parse(
    bookId: Long,
    lines: List<Line>,
): List<DictionaryEntry> {
    fun entry(
        line: Line,
        word: String,
        gloss: String,
    ) = DictionaryEntry(word.plain().trimEnd('.', ':', ','), gloss.plain().take(GLOSS_LENGTH), this, bookId, line.id, line.lineIndex)

    val entries =
        when (this) {
            Dictionary.ARUKH ->
                lines.mapNotNull { line ->
                    ARUKH_ENTRY.find(line.content)?.destructured?.let { (word, rest) ->
                        entry(line, word, rest.plain().replace(GERMAN, ""))
                    }
                }
            Dictionary.HAFLAAH ->
                lines.fromFirstLetter().mapNotNull { line ->
                    BOLD_ENTRY.find(line.content)?.destructured?.let { (word, rest) -> entry(line, word, rest) }
                }
            Dictionary.LAAZEI_RASHI ->
                lines.mapNotNull { line ->
                    LAAZ_ENTRY.find(line.content)?.destructured?.let { (ref, word, laaz, french, meaning) ->
                        entry(line, word, "${meaning.plain()} · ${laaz.plain()} (${french.plain()}) · $ref")
                    }
                        ?: LAAZ_LOOSE.find(line.content)?.destructured?.let { (ref, word, rest) ->
                            entry(line, word, "${rest.plain()} · $ref")
                        }
                }
            // A root's heading, then its explanation on the lines up to the next heading
            Dictionary.SHORASHIM -> {
                val book = lines.fromFirstLetter()
                book.mapIndexedNotNull { i, line ->
                    val root = ROOT.find(line.content)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
                    val body = book.subList(i + 1, book.size).takeWhile { !it.content.startsWith("<h") }
                    entry(line, root, body.firstOrNull()?.content.orEmpty()).copy(last = body.lastOrNull()?.lineIndex ?: line.lineIndex)
                }
            }
            // Klei Kodesh's: read by their index or from their text, not parsed
            else -> emptyList()
        }
    return entries.filterNot { it.word.isEmpty() || NOT_A_WORD.containsMatchIn(it.word) }
}

// Nikud, teamim, geresh and quotes: אַגְמָא and אגמא are one word
private val MARKS = Regex("""[֑-ׇ'"׳״\s]""")

// A final letter is the same letter, so a word half typed (אגמ) finds the whole one (אגם)
private val FINALS = mapOf('ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ')

internal fun normalizeWord(word: String) = word.replace(MARKS, "").map { FINALS[it] ?: it }.joinToString("")

/** The entries whose word starts with [query], the word itself first; the dictionaries' order otherwise. */
internal fun lookup(
    entries: List<DictionaryEntry>,
    query: String,
): List<DictionaryEntry> {
    val q = normalizeWord(query)
    if (q.isEmpty()) return emptyList()
    return entries.filter { it.key.startsWith(q) }.sortedBy { it.key != q }.take(RESULT_LIMIT)
}

/**
 * The dictionaries read so far (desktop's cache, ~16,000 short entries in all): each one read once for the app's life
 * (from its disk cache when the library is the same), an empty list when the library has no such book.
 */
internal object DictionaryIndex {
    private val cache = ConcurrentHashMap<Dictionary, List<DictionaryEntry>>()

    // Two screens showing the dictionary read each one once: the second one waits, then finds it in the cache
    private val reading = Mutex()

    // Pardes: Krupnik's entries are Sefaria's pack's, which is put in place or taken out while the app runs (SefariaPack):
    // they are kept for the data's revision they were read at, and read again once it moved on (SefariaData.revision)
    @Volatile
    private var krupnikRevision = 0

    private fun forgetStaleKrupnik() {
        if (krupnikRevision != SefariaData.revision.value) cache.remove(Dictionary.KRUPNIK)
    }

    /** Whether [dictionary] was read and the library has no such book. */
    fun isMissing(dictionary: Dictionary): Boolean = cache[dictionary]?.isEmpty() == true

    /** [dictionaries] as read so far, or null while one of them is still to be read. */
    fun cached(dictionaries: List<Dictionary>): Map<Dictionary, List<DictionaryEntry>>? = dictionaries.associateWith { cache[it] ?: return null }

    /** [dictionaries]' entries, each read once; one that fails to read is left out of the map, to be tried again. */
    suspend fun read(
        repository: SeforimRepository,
        cacheDir: File,
        dbFile: File,
        dictionaries: List<Dictionary>,
    ): Map<Dictionary, List<DictionaryEntry>> = reading.withLock {
        val stamp = "${dbFile.length()}-${dbFile.lastModified()}"
        // Pardes: Krupnik's read again once Sefaria's pack was put in place or taken out
        forgetStaleKrupnik()
        dictionaries.mapNotNull { dictionary ->
            cache[dictionary]?.let { return@mapNotNull dictionary to it }
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = File(cacheDir, "dict_${dictionary.name}_v3.tsv")
                    when (dictionary.source) {
                        DictionarySource.BOOK -> {
                            val book = repository.getBookByTitle(dictionary.bookTitle) ?: return@withContext emptyList()
                            readCache(file, stamp, dictionary) ?: run {
                                // Short pages: a book opened meanwhile waits for one page, not for the whole dictionary
                                val lines = (0 until book.totalLines step PAGE_LINES).flatMap { start -> repository.getLines(book.id, start, start + PAGE_LINES - 1) }
                                dictionary.parse(book.id, lines).also { writeCache(file, stamp, it) }
                            }
                        }
                        DictionarySource.INDEX ->
                            readCache(file, stamp, dictionary) ?: readIndexed(repository, KleiKodeshPack.shipped, dictionary).also { writeCache(file, stamp, it) }
                        DictionarySource.TEXT ->
                            dictionary.textEntries(
                                // Pardes: Krupnik's is Sefaria's text, the others Klei Kodesh's data
                                if (dictionary == Dictionary.KRUPNIK) {
                                    krupnikRevision = SefariaData.revision.value
                                    KrupnikDictionary.entries()
                                } else {
                                    KleiKodeshPack.shipped.texts[dictionary].orEmpty()
                                },
                                idBase = -1L - dictionary.ordinal * TEXT_ID_SPAN,
                            )
                    }
                }
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w("DictionaryIndex", dictionary.name, it)
            }.getOrNull()?.also { cache[dictionary] = it }?.let { dictionary to it }
        }.toMap()
    }

    /** [dictionary]'s books in the library, each entry of Klei Kodesh's index checked against its line. */
    private suspend fun readIndexed(repository: SeforimRepository, pack: KleiKodeshPack, dictionary: Dictionary): List<DictionaryEntry> {
        var dropped = 0
        val entries = pack.books[dictionary].orEmpty().flatMap { (title, headwords) ->
            val book = titleVariants(title).firstNotNullOfOrNull { repository.getBookByTitle(it) } ?: return@flatMap emptyList()
            val lines = linesToRead(headwords)
                .flatMap { range -> (range step PAGE_LINES).flatMap { repository.getLines(book.id, it, minOf(it + PAGE_LINES - 1, range.last)) } }
                .associateBy { it.lineIndex }
            val checked = dictionary.indexedEntries(book.id, title, headwords, lines)
            dropped += checked.dropped
            checked.entries
        }
        Log.i("DictionaryIndex", "${dictionary.name}: ${entries.size} entries matched the library, $dropped of Klei Kodesh's index did not")
        return entries
    }

    private fun readCache(file: File, stamp: String, dictionary: Dictionary): List<DictionaryEntry>? = runCatching {
        if (!file.isFile) return null
        val rows = file.readLines()
        if (rows.firstOrNull() != stamp) return null
        rows.drop(1).mapNotNull { row ->
            val p = row.split('\t')
            if (p.size < 6) return@mapNotNull null
            DictionaryEntry(p[0], p[1], dictionary, p[5].toLong(), p[2].toLong(), p[3].toInt(), p[4].toInt())
        }
    }.getOrNull()

    private fun writeCache(file: File, stamp: String, entries: List<DictionaryEntry>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.bufferedWriter().use { w ->
                w.write(stamp)
                w.newLine()
                fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
                for (e in entries) {
                    w.write("${clean(e.word)}\t${clean(e.gloss)}\t${e.lineId}\t${e.first}\t${e.last}\t${e.bookId}")
                    w.newLine()
                }
            }
        }
    }
}

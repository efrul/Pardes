package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.framework.search.titles.BookTitleIndex
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleAuthor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.GZIPInputStream

// Pardes (the user's request of 2026-12-09, "תתחיל מספרים קרובים וביוגרפיה"): the biographies of the sages, Toldot Gedolei
// Yisrael (תולדות גדולי ישראל) by abaye (github.com/abaye123/toldot-gedolei-yisrael: AGPL v3 with his term that every use
// credit him, the collection CC BY-NC-SA for the sources it is based on), as his releases' bundle for applications writes
// them (biographies-app.json.gz, format biographies-app version 1, his scripts/app_bundle.py). Downloaded beside the
// library (BiographiesPack), never in the installer; read once, and kept until it is put in place again or taken out.

/** abaye's bundle: who wrote it and its licence, its eras in their order, its sources' credits and its cards. */
@Immutable
@Serializable
data class BiographiesBundle(
    val format: String,
    val version: Int,
    val built: String = "",
    val release: String? = null,
    val author: String = "",
    val license: String = "",
    val eras: List<BiographyEra> = emptyList(),
    val credits: Map<String, BiographyCredit> = emptyMap(),
    val entries: List<Biography> = emptyList(),
)

@Immutable
@Serializable
data class BiographyEra(
    val key: String,
    val label: String,
)

/** A source's credit: its name, author and site, its licence, and the words that credit it ([attribution]). */
@Immutable
@Serializable
data class BiographyCredit(
    val name: String = "",
    val author: String? = null,
    val site: String? = null,
    val license: String? = null,
    @SerialName("license_url") val licenseUrl: String? = null,
    val attribution: String? = null,
    val required: Boolean = false,
)

/**
 * A sage's card. Its texts are as abaye's viewer shows them: a value its sources tell otherwise is followed by
 * "(או: ...)". Its [era] is a key of the bundle's eras.
 */
@Immutable
@Serializable
data class Biography(
    val id: String,
    val era: String,
    val name: String,
    @SerialName("known_as") val knownAs: List<String> = emptyList(),
    val honorific: String? = null,
    val generation: String? = null,
    val region: List<String> = emptyList(),
    val born: BiographyLife? = null,
    val died: BiographyLife? = null,
    val buried: String? = null,
    val roles: List<String> = emptyList(),
    val teachers: List<BiographyPerson> = emptyList(),
    val students: List<BiographyPerson> = emptyList(),
    val family: List<BiographyPerson> = emptyList(),
    val works: List<BiographyWork> = emptyList(),
    @SerialName("mentioned_in") val mentionedIn: String? = null,
    val summary: String? = null,
    val remember: String? = null,
    val sources: List<BiographySource> = emptyList(),
)

/** A birth or a death: its Hebrew and Gregorian dates, and its place. */
@Immutable
@Serializable
data class BiographyLife(
    val hebrew: String? = null,
    val gregorian: String? = null,
    val place: String? = null,
)

/** A teacher, a student or a relative (and how, [relation]): [ref] the id of their own card when they have one. */
@Immutable
@Serializable
data class BiographyPerson(
    val name: String = "",
    val relation: String? = null,
    val ref: String? = null,
)

@Immutable
@Serializable
data class BiographyWork(
    val title: String = "",
    val description: String? = null,
)

/** A page a card is based on, its [credit] a key of the bundle's credits. */
@Immutable
@Serializable
data class BiographySource(
    val credit: String,
    val title: String? = null,
    val url: String,
)

/** The cards of one bundle: by id, by era in the bundle's order (each era's by their years), and found by name. */
class Biographies internal constructor(
    val bundle: BiographiesBundle,
) {
    val byId: Map<String, Biography> = bundle.entries.associateBy { it.id }

    /** The eras that have cards, in the bundle's order, each with its cards. */
    val eras: List<Pair<BiographyEra, List<Biography>>> =
        bundle.entries.groupBy { it.era }.let { byEra -> bundle.eras.mapNotNull { era -> byEra[era.key]?.let { era to it } } }

    // How many cards name each card as a teacher, a student or a relative: the better known first among names alike
    private val named: Map<String, Int> =
        bundle.entries
            .flatMap { entry -> (entry.teachers + entry.students + entry.family).mapNotNull { it.ref } }
            .groupingBy { it }
            .eachCount()

    // The cards found by name as the bar finds authors (BookTitleIndex): its other names and those it is known by, in
    // another spelling, with a typo, the words in another order, a leading רבי not needed
    private val names: BookTitleIndex by lazy {
        BookTitleIndex(
            emptyList(),
            bundle.entries.mapIndexed { index, entry ->
                val (first, others) = values(entry.name)
                TitleAuthor(
                    index.toLong(),
                    first,
                    others + entry.knownAs.flatMap { values(it).let { (one, more) -> listOf(one) + more } },
                    named[entry.id] ?: 0,
                )
            },
        )
    }

    /** The label of the era [key] ("תנאים"), the key itself when the bundle names it not. */
    fun eraLabel(key: String): String = bundle.eras.firstOrNull { it.key == key }?.label ?: key

    /** The cards named by [query], its name typed whole first; none when it is blank. */
    fun search(
        query: String,
        limit: Int,
    ): List<Biography> = names.searchAuthors(query, limit).mapNotNull { bundle.entries.getOrNull(it.author.id.toInt()) }

    companion object {
        const val FORMAT = "biographies-app"
        const val VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }
        private val OTHER = Regex(""" \(או: (.*?)\)(?= \(או: |$)""")

        /** The bundle written in [bytes], gzipped or not; null when they are not abaye's bundle of the version read here. */
        fun parse(bytes: ByteArray): Biographies? =
            runCatching {
                val gzipped = bytes.size > 2 && bytes[0] == GZIP_FIRST && bytes[1] == GZIP_SECOND
                val text = (if (gzipped) GZIPInputStream(bytes.inputStream()).use { it.readBytes() } else bytes).decodeToString()
                json.decodeFromString(BiographiesBundle.serializer(), text)
            }.getOrNull()?.takeIf { it.format == FORMAT && it.version == VERSION }?.let(::Biographies)

        /** A text's first value and the others its sources give ("רבי X (או: Y)": X, then Y). */
        fun values(text: String): Pair<String, List<String>> =
            text.substringBefore(" (או: ") to OTHER.findAll(text).map { it.groupValues[1] }.toList()

        private const val GZIP_FIRST = 0x1f.toByte()
        private const val GZIP_SECOND = 0x8b.toByte()
    }
}

/**
 * Pardes: the biographies of the library's folder, their file read on first use and kept until it is put in place again
 * or taken out ([close], [changed]); none when the folder has no file of them (BiographiesPack offers it).
 */
object BiographiesData {
    private val _revision = MutableStateFlow(0)

    /** Bumped when the file is put in place, replaced or taken out: the screens that show the cards read them again. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    private var read: Pair<File, Biographies>? = null

    // Where the file is: beside the library, whose folder Sefaria's data is given (main.kt); a test puts its own
    @Volatile
    internal var locate: () -> File? = { SefariaData.libraryDir()?.let(::fileIn) }

    /** The bundle's file in the library's folder [dir]. */
    fun fileIn(dir: File): File = File(File(dir, BiographiesPack.DIR_NAME), BiographiesPack.FILE_NAME)

    /** The cards in use, their file read if it wasn't; null when the library's folder has none. Reads the disk: off the UI thread. */
    @Synchronized
    fun current(): Biographies? {
        val file = locate()?.takeIf { it.isFile } ?: return null
        read?.let { (readFile, cards) -> if (readFile == file) return cards }
        return Biographies.parse(file.readBytes())?.also { read = file to it }
    }

    /** Forgets the cards read, before their file is replaced or taken out: the next [current] reads it again. */
    @Synchronized
    fun close() {
        read = null
    }

    /** Tells the screens that show the cards to read them again: their file was put in place, replaced or taken out. */
    fun changed() {
        _revision.update { it + 1 }
    }
}

/** What a screen reads of the biographies: [value] null when the library's folder has no file of them. */
@Immutable
class BiographiesRead(
    val value: Biographies?,
)

/** The biographies, read off the UI thread, and again when their file is put in place or taken out; null while read. */
@Composable
fun rememberBiographies(): BiographiesRead? {
    val revision by BiographiesData.revision.collectAsState()
    val read by produceState<BiographiesRead?>(null, revision) {
        value = BiographiesRead(withContext(Dispatchers.IO) { BiographiesData.current() })
    }
    return read
}

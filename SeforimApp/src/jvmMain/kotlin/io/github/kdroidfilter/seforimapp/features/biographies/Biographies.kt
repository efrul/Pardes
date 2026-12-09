package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaDb
import io.github.kdroidfilter.seforimapp.framework.search.titles.BookTitleIndex
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleAuthor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream

// Pardes (the user's request of 2026-12-09, "תתחיל מספרים קרובים וביוגרפיה"): the biographies of the sages, Toldot Gedolei
// Yisrael (תולדות גדולי ישראל) by abaye (github.com/abaye123/toldot-gedolei-yisrael: AGPL v3 with his term that every use
// credit him, the collection CC BY-NC-SA for the sources it is based on), as his releases' bundle for applications writes
// them (biographies-app.json.gz, format biographies-app version 1, his scripts/app_bundle.py). Carried by Sefaria's
// pack since 3, the release's file as it is, in the one file of Sefaria's data and his cards (the user's word of
// 2026-12-09, "שספריא וביוגרפיות יהיו קובץ אחד"), never in the installer; read once with it, and kept with it.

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

        /** The bundle Sefaria's data file [db] carries (its packs since 3); null when it carries none or can't be read. */
        internal fun read(db: SefariaDb): Biographies? {
            if (db.rows(HAS_BUNDLE) { it.getInt(1) }.isEmpty()) return null
            val size = db.rows("SELECT length(bundle) FROM biographies") { it.getInt(1) }.firstOrNull() ?: return null
            // In parts: a row Android's cursor holds is 2 MB at most
            val bytes = ByteArrayOutputStream(size)
            for (start in 1..size step PART) {
                val part = db.rows("SELECT substr(bundle, ?, ?) FROM biographies", start, PART) { it.getBytes(1) }
                bytes.write(part.firstOrNull() ?: return null)
            }
            return parse(bytes.toByteArray())
        }

        /** A text's first value and the others its sources give ("רבי X (או: Y)": X, then Y). */
        fun values(text: String): Pair<String, List<String>> =
            text.substringBefore(" (או: ") to OTHER.findAll(text).map { it.groupValues[1] }.toList()

        // The bundle is in the packs since 3
        private const val HAS_BUNDLE = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'biographies'"
        private const val PART = 1 shl 20
        private const val GZIP_FIRST = 0x1f.toByte()
        private const val GZIP_SECOND = 0x8b.toByte()
    }
}

/**
 * Pardes: the biographies of the library's folder, those Sefaria's data carries (since its pack 3), read and kept with
 * its file (SefariaData); none when the folder has none of it, or one of a pack before 3 (SefariaPack offers the pack).
 */
object BiographiesData {
    /** The cards in use, read if they weren't; null when Sefaria's data carries none. Reads the disk: off the UI thread. */
    fun current(): Biographies? = SefariaData.current()?.biographies
}

/** What a screen reads of the biographies: [value] null when Sefaria's data of the library's folder carries none. */
@Immutable
class BiographiesRead(
    val value: Biographies?,
)

/** The biographies, read off the UI thread, and again when Sefaria's data is put in place or taken out; null while read. */
@Composable
fun rememberBiographies(): BiographiesRead? {
    val revision by SefariaData.revision.collectAsState()
    val read by produceState<BiographiesRead?>(null, revision) {
        value = BiographiesRead(withContext(Dispatchers.IO) { BiographiesData.current() })
    }
    return read
}

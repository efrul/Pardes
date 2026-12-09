package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * The Vilna page (צורת הדף) of a tractate: for every amud, its lines of Gemara, Rashi and Tosafot, each with its
 * words as printed and its box on the page, in PDF points (the page's top left at 0,0). Made by pardes-rashi-ocr's
 * export_layout.py from the Vilna Shas's scans (the lines' places) and the texts of the library (their words). In
 * format 2, every line also names the library's lines its words belong to ([DafLine.u]), and [library] the library
 * release those ids are of. [version] is the tractate's own among the released layouts (one more each time its layout
 * changed), null in a file of before the releases gave each tractate one.
 */
@Serializable
data class DafLayoutFile(
    val format: Int,
    val tractate: String,
    val tractateHe: String,
    val amudim: List<DafAmud>,
    val library: DafLibrary? = null,
    val version: Int? = null,
)

/** The library a format-2 file's line ids are of: its [release] (release_info.txt) and its books, by column. */
@Serializable
data class DafLibrary(
    val release: String? = null,
    val books: Map<String, List<Long>> = emptyMap(),
)

/** One amud: [page] its size, [block] the box of its Gemara, Rashi and Tosafot (the margins are not drawn). */
@Serializable
data class DafAmud(
    val amud: String,
    val page: List<Float>,
    val block: List<Float>,
    val lines: List<DafLine>,
)

/**
 * A printed line: [c] its column (G the Gemara, R Rashi, T Tosafot), [b] its box (x0, y0, x1, y1), [t] its words as
 * read, right to left, [s] 1 when the alignment is sure of its first and last words, [d] the indices of the words of
 * [t] that are a dibbur hamatchil, bold as printed, and [u] (format 2) the library's lines its words belong to:
 * `[line id, first word, last word]`, the words counted in [t] from 0. A line often holds the end of one comment and
 * the start of the next; a Gemara line, of one segment or two. [big] is 1 for a column's first word printed big, two
 * lines tall (each amud's Rashi and Tosafot start with one, as a chapter does): a line of its own, in its box.
 */
@Serializable
data class DafLine(
    val c: String,
    val b: List<Float>,
    val t: String,
    val s: Int = 1,
    val d: List<Int> = emptyList(),
    val u: List<List<Long>> = emptyList(),
    val big: Int = 0,
) {
    val isGemara: Boolean get() = c == "G"

    val isBig: Boolean get() = big == 1

    /** The library line the word [index] of [t] belongs to, or null (a format-1 file, or a word of none). */
    fun lineIdAt(index: Int): Long? = u.firstOrNull { it.size == SPAN_SIZE && index.toLong() in it[1]..it[2] }?.get(0)

    /** The library lines of this line's words, in the order they are printed. */
    val lineIds: List<Long> get() = u.mapNotNull { it.firstOrNull() }.distinct()

    private companion object {
        const val SPAN_SIZE = 3
    }
}

/**
 * The layout files of a folder, one per tractate whatever its file's name: each file's header names its tractate, in
 * English (Sefaria's) and in Hebrew. The folder is looked at again when a file is put in or taken out, and the last
 * few tractates read are kept.
 */
class DafLayouts(
    /** The folder: the library's pardes-daf. */
    internal val dir: File,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var scannedAt = Long.MIN_VALUE
    private var files: Map<String, List<File>> = emptyMap()

    // Each commentary printed on a tractate's daf, by its book's id, and the tractate's: read again with the folder
    private var commentaries: Map<Long, Long>? = null
    private val read =
        object : LinkedHashMap<File, Pair<Long, DafLayoutFile>>(KEPT + 1, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<File, Pair<Long, DafLayoutFile>>?) = size > KEPT
        }

    /** The readers' reviews of these layouts (DafReview.kt), in the folder's feedback/. */
    val reviews: DafReviews by lazy { DafReviews(dir) }

    /** Whether there is a layout for the tractate named [name], in English or in Hebrew. */
    @Synchronized
    fun has(name: String): Boolean = filesFor(name).isNotEmpty()

    /** Whether the folder has a layout file at all (its JSON files, not read). */
    fun hasAny(): Boolean = dir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty().isNotEmpty()

    /**
     * The book of the tractate (its Gemara's, `DafLibrary.books`) whose daf prints the book [bookId] in a column of its
     * comments: Rashi's or Tosafot's, and those printed in their place (the Rashbam in Bava Batra, the Ran in Nedarim);
     * read from the end of each file, where its library is. Null for a book no daf prints so (request 82 of stage 3).
     */
    @Synchronized
    fun tractateOf(bookId: Long): Long? {
        filesFor("")
        val known = commentaries ?: printedCommentaries().also { commentaries = it }
        return known[bookId]
    }

    /** The file [tractate] reads the tractate named [name] from first, or null when none is for it. */
    @Synchronized
    fun fileFor(name: String): File? = filesFor(name).firstOrNull()

    /** The version of the file of the tractate named [name], read from its head; null with no file, or a file of none. */
    @Synchronized
    fun versionOf(name: String): Int? =
        fileFor(name)?.let(::headOf)?.let { head ->
            VERSION
                .find(head)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        }

    /** The tractate named [name], in English or in Hebrew, or null when no file is for it or it cannot be read. */
    @Synchronized
    fun tractate(name: String): DafLayoutFile? {
        // The first of its files that can be read: a copy left half-written ("Berakhot (1).json") sorts before
        // "Berakhot.json", and its header names the tractate too
        for (file in filesFor(name)) {
            val modified = file.lastModified()
            read[file]?.takeIf { it.first == modified }?.let { return it.second }
            parse(file)?.let { layout ->
                read[file] = modified to layout
                return layout
            }
        }
        return null
    }

    /**
     * Copies [source] into the folder when it is a layout file, under its tractate's English name, in place of the
     * tractate's former file; the tractate, or null when [source] is not a layout file. A release's file, gzipped, is
     * unzipped first.
     */
    @Synchronized
    fun import(source: File): DafLayoutFile? {
        if (DafDownloads.gzipped(source)) {
            // Beside the folder, not as .json: the folder's reading takes only those
            val json = File(dir.apply { mkdirs() }, "${source.name}.download")
            return try {
                DafDownloads.gunzip(source, json, DafDownloads.MAX_LAYOUT_BYTES)
                import(json)
            } finally {
                json.delete()
            }
        }
        val layout = parse(source) ?: return null
        // The tractate's former files, under other names, would be found before the new one
        val former = filesFor(layout.tractate).ifEmpty { filesFor(layout.tractateHe) }
        dir.mkdirs()
        val target = File(dir, "${layout.tractate.replace(UNSAFE_NAME, "_")}.json").absoluteFile
        val part = File(dir, "${target.name}.part")
        source.copyTo(part, overwrite = true)
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        // Not the file just written, though its name differs: on a volume blind to case it may be the same file
        for (file in former) if (file.exists() && !Files.isSameFile(file.toPath(), target.toPath())) file.delete()
        scannedAt = Long.MIN_VALUE
        return layout
    }

    private fun filesFor(name: String): List<File> {
        val modified = dir.lastModified()
        if (modified != scannedAt) {
            scannedAt = modified
            files = scan()
            commentaries = null
        }
        return files[key(name)].orEmpty()
    }

    /** Every tractate's file, by its names: read from the head of each file, or the whole file when not there. */
    private fun scan(): Map<String, List<File>> {
        val found = HashMap<String, MutableList<File>>()
        val jsons = dir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty().sortedBy { it.name }
        for (file in jsons) {
            val names = headerNames(file) ?: parse(file)?.let { listOf(it.tractate, it.tractateHe) } ?: continue
            for (k in names.map { key(it) }.distinct()) found.getOrPut(k) { mutableListOf() }.add(file)
        }
        return found
    }

    // The commentaries of every tractate's file, each of them with its tractate's book
    private fun printedCommentaries(): Map<Long, Long> {
        val found = HashMap<Long, Long>()
        val printed =
            files.values
                .flatten()
                .distinct()
                .mapNotNull(::booksOf)
        for (books in printed) {
            val tractate = books[GEMARA_COLUMN]?.firstOrNull() ?: continue
            for ((column, ids) in books) if (column != GEMARA_COLUMN) ids.forEach { found.putIfAbsent(it, tractate) }
        }
        return found
    }

    // A file's books by column, from its end: a format-1 file has none
    private fun booksOf(file: File): Map<String, List<Long>>? {
        val tail =
            runCatching {
                RandomAccessFile(file, "r").use { input ->
                    val size = minOf(input.length(), TAIL_BYTES)
                    input.seek(input.length() - size)
                    ByteArray(size.toInt()).also(input::readFully).toString(Charsets.UTF_8)
                }
            }.getOrNull() ?: return null
        val books =
            BOOKS
                .findAll(tail)
                .lastOrNull()
                ?.groupValues
                ?.get(1) ?: return null
        return runCatching { json.decodeFromString<Map<String, List<Long>>>(books) }.getOrNull()
    }

    // Read as the tail is: not InputStream.readNBytes, which Android has from 13 only (Pardes for Android)
    private fun headOf(file: File): String? =
        runCatching {
            RandomAccessFile(file, "r").use { input ->
                ByteArray(minOf(input.length(), HEAD_BYTES).toInt()).also(input::readFully).toString(Charsets.UTF_8)
            }
        }.getOrNull()

    private fun headerNames(file: File): List<String>? {
        val head = headOf(file) ?: return null
        val english = TRACTATE.find(head)?.groupValues?.get(1) ?: return null
        val hebrew = TRACTATE_HE.find(head)?.groupValues?.get(1) ?: return null
        return runCatching { listOf(english, hebrew).map { json.decodeFromString<String>("\"$it\"") } }.getOrNull()
    }

    private fun parse(file: File): DafLayoutFile? =
        runCatching { json.decodeFromString(DafLayoutFile.serializer(), file.readText()) }
            .getOrNull()
            ?.takeIf { it.format in FORMATS }

    companion object {
        /** The folder of the layouts, next to the library. */
        const val DIR_NAME = "pardes-daf"

        /** The formats this app reads (export_layout.py's): 2 adds the library's lines to 1. */
        val FORMATS = 1..2

        private const val KEPT = 3
        private const val LOAD_FACTOR = 0.75f
        private const val HEAD_BYTES = 4096L
        private const val TAIL_BYTES = 4096L
        private val BOOKS = Regex("\"books\"\\s*:\\s*(\\{[^{}]*\\})")
        private val TRACTATE = Regex("\"tractate\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val TRACTATE_HE = Regex("\"tractateHe\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val VERSION = Regex("\"version\"\\s*:\\s*(\\d+)")
        private val UNSAFE_NAME = Regex("[^A-Za-z0-9 _-]")
        private val shared = ConcurrentHashMap<File, DafLayouts>()

        /** The layouts of the library in [libraryDir] (its [DIR_NAME] folder), one instance a folder. */
        fun of(libraryDir: File): DafLayouts = File(libraryDir, DIR_NAME).absoluteFile.let { shared.getOrPut(it) { DafLayouts(it) } }

        /** Names compare without quotes, nikud, punctuation, extra spaces or case (`עבודה זרה`, `Avodah Zarah`). */
        internal fun key(name: String): String = ReferenceParser.normalizeName(name).lowercase()
    }
}

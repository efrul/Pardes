// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../core/presentation/typography/UserFonts.kt (ea59ce34,
// f2bd5d1a, d94a5bd7), same package and names. Android: a font is loaded with Android's Typeface (desktop's Skia
// FontMgr), and its Hebrew letters and its family's name are read from its file's cmap and name tables ([glyphOf],
// [familyNameOf]), where desktop asks Skia: Android has no API for its name, and a Paint counts the system's fallback
// fonts' letters too. The app's data folder is told by the app ([shared] with a Context, where desktop asks FileKit).
// The folder, the codes, the names, the backup's entries and the rules are desktop's.
package io.github.kdroidfilter.seforimapp.core.presentation.typography

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A font the user added ([UserFonts]): its code in the settings, its family's name (with its file's when another font of
 * the user's has the same), whether its file is there, and the name the lists of fonts give it ([shortName]: its file's
 * alone then, as they are too narrow for both).
 */
data class UserFont(
    val code: String,
    val name: String,
    val present: Boolean = true,
    val shortName: String = name,
)

/**
 * The fonts the user added from a file (TTF or OTF), copied into the app's data folder (fonts/) and offered in every list
 * of fonts beside the catalog's (ZayitFont). Each is the code `user:<file name>` in the settings; a code whose file is
 * gone is shown in the default font ([familyFor] null) and listed as missing. The files go into the user's backup
 * ([writeTo]) and come back with it ([restoreFrom]).
 */
class UserFonts(
    private val dir: File,
) {
    private val _fonts = MutableStateFlow(read())

    /** The fonts in the folder, by name. */
    val fonts: StateFlow<List<UserFont>> = _fonts.asStateFlow()

    private val families = ConcurrentHashMap<String, FontFamily>()

    /** What [add] made of a file: the font added, and whether it has Hebrew letters. */
    data class Added(
        val font: UserFont,
        val hebrew: Boolean,
    )

    /**
     * [source] copied into the folder as a font, under a name of its own ([name], the file's name it was picked by);
     * throws when it is not a font that loads.
     */
    fun add(
        source: File,
        name: String = source.name,
    ): Added {
        require(File(name).extension.lowercase() in EXTENSIONS) { "Not a TTF or OTF file" }
        Typeface.Builder(source).build() ?: throw IllegalArgumentException("Not a font")
        val hebrew = runCatching { glyphOf(source, ALEF) != 0 }.getOrDefault(false)
        dir.mkdirs()
        // Another font of the same file name keeps its own: -2, -3…
        val target = generateSequence(1) { it + 1 }.map { n -> File(dir, nameFor(File(name), n)) }.first { !it.exists() }
        source.copyTo(target)
        _fonts.value = read()
        // Named as the lists name it
        return Added(_fonts.value.first { it.code == CODE_PREFIX + target.name }, hebrew)
    }

    /** The font of [code] taken out of the folder; a setting that still names it shows the default font. */
    fun remove(code: String) {
        fileOf(code)?.delete()
        families.remove(code)
        _fonts.value = read()
    }

    /** The family of a user font's [code]; null for a code that is not one, or whose file is gone. */
    fun familyFor(code: String): FontFamily? {
        val file = fileOf(code)?.takeIf { it.isFile } ?: return null
        return families.getOrPut(code) { FontFamily(Font(file, FontWeight.Normal)) }
    }

    /** [code]'s font as the lists show it: one of the folder's, or one a setting names whose file is gone. */
    fun fontOf(code: String): UserFont? =
        if (!isUserCode(code)) {
            null
        } else {
            _fonts.value.firstOrNull { it.code == code }
                ?: UserFont(code, code.removePrefix(CODE_PREFIX), present = false)
        }

    /** The folder's fonts written into the backup archive [zip] (fonts/<file name>). */
    fun writeTo(zip: ZipOutputStream) {
        files().forEach { file ->
            zip.putNextEntry(ZipEntry(ARCHIVE_DIR + file.name))
            file.inputStream().use { it.copyTo(zip) }
        }
    }

    /** The fonts of a backup [archive] put back in the folder, beside those it has. */
    fun restoreFrom(archive: ByteArray) {
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val name = entry.name.removePrefix(ARCHIVE_DIR)
                if (entry.name.startsWith(ARCHIVE_DIR) && '/' !in name && File(name).extension.lowercase() in EXTENSIONS) {
                    dir.mkdirs()
                    File(dir, name).outputStream().use { zip.copyTo(it) }
                }
            }
        }
        _fonts.value = read()
    }

    private fun nameFor(
        source: File,
        n: Int,
    ): String = if (n == 1) source.name else "${source.nameWithoutExtension}-$n.${source.extension}"

    private fun fileOf(code: String): File? = if (isUserCode(code)) File(dir, code.removePrefix(CODE_PREFIX)) else null

    private fun files(): List<File> =
        dir.listFiles { f -> f.isFile && f.extension.lowercase() in EXTENSIONS }.orEmpty().sortedBy { it.name }

    private fun read(): List<UserFont> {
        val named =
            files().map { file ->
                val name = runCatching { familyNameOf(file) }.getOrNull()
                file to (name?.ifBlank { null } ?: file.nameWithoutExtension)
            }
        // Fonts of one family's name are told apart by their files' names
        val shared =
            named
                .groupingBy { it.second }
                .eachCount()
                .filterValues { it > 1 }
                .keys
        return named
            .map { (file, name) ->
                val code = CODE_PREFIX + file.name
                if (name in shared) {
                    UserFont(code, "$name (${file.nameWithoutExtension})", shortName = file.nameWithoutExtension)
                } else {
                    UserFont(code, name)
                }
            }.sortedBy { it.name }
    }

    companion object {
        const val CODE_PREFIX = "user:"
        private const val ARCHIVE_DIR = "fonts/"
        private val EXTENSIONS = setOf("ttf", "otf")
        private const val ALEF = 0x05D0

        @Volatile
        private var instance: UserFonts? = null

        /** Whether a font [code] of the settings is a font the user added. */
        fun isUserCode(code: String): Boolean = code.startsWith(CODE_PREFIX)

        /** The app's own, in its data folder ([context]'s files, fonts/). */
        fun shared(context: Context): UserFonts =
            instance ?: synchronized(this) {
                instance ?: UserFonts(File(context.applicationContext.filesDir, "fonts")).also { instance = it }
            }

        /** [shared], or null before the app made it (ZayitApplication, at its start). */
        fun sharedOrNull(): UserFonts? = instance
    }
}

// The name table's records of a family's name: the typographic family (16), else the family (1)
private const val TYPOGRAPHIC_FAMILY = 16
private const val FAMILY = 1
private const val WINDOWS = 3
private const val MAC = 1
private const val UNICODE = 0
private const val ENGLISH_US = 0x0409

/**
 * The family's name [file] (a TTF or OTF font) gives itself in its `name` table, as desktop's Skia reads it: the
 * typographic family's name, else the family's, in English where it has one; null when there is none.
 */
internal fun familyNameOf(file: File): String? =
    RandomAccessFile(file, "r").use { font ->
        val table = tableOffset(font, "name") ?: return null
        font.seek(table + 2)
        val count = font.readUnsignedShort()
        val strings = table + font.readUnsignedShort()
        class Name(
            val platform: Int,
            val language: Int,
            val id: Int,
            val text: String,
        )
        val names =
            (0 until count).mapNotNull { i ->
                font.seek(table + 6 + i * 12L)
                val platform = font.readUnsignedShort()
                font.skipBytes(2)
                val language = font.readUnsignedShort()
                val id = font.readUnsignedShort()
                val length = font.readUnsignedShort()
                val at = font.readUnsignedShort()
                if (id != TYPOGRAPHIC_FAMILY && id != FAMILY) return@mapNotNull null
                val bytes = ByteArray(length)
                font.seek(strings + at)
                font.readFully(bytes)
                val text =
                    when (platform) {
                        WINDOWS, UNICODE -> String(bytes, Charsets.UTF_16BE)
                        MAC -> String(bytes, Charsets.ISO_8859_1)
                        else -> return@mapNotNull null
                    }
                Name(platform, language, id, text.trim())
            }
        listOf(TYPOGRAPHIC_FAMILY, FAMILY).firstNotNullOfOrNull { id ->
            val ofId = names.filter { it.id == id && it.text.isNotEmpty() }
            (ofId.firstOrNull { it.platform == WINDOWS && it.language == ENGLISH_US } ?: ofId.firstOrNull())?.text
        }
    }

// The cmap subtables of Unicode's letters: format 4 (those of the BMP) and 12 (all of them)
private const val SEGMENTS = 4
private const val GROUPS = 12

/** The glyph [file] (a TTF or OTF font) draws [codePoint] with, by its own cmap table: 0 for none. */
internal fun glyphOf(
    file: File,
    codePoint: Int,
): Int =
    RandomAccessFile(file, "r").use { font ->
        val table = tableOffset(font, "cmap") ?: return 0
        font.seek(table + 2)
        val subtables =
            (0 until font.readUnsignedShort()).map {
                font.skipBytes(4)
                table + (font.readInt().toLong() and 0xFFFFFFFFL)
            }
        val formats =
            subtables.associateBy { at ->
                font.seek(at)
                font.readUnsignedShort()
            }
        formats[GROUPS]?.let { at ->
            font.seek(at + 12)
            repeat(font.readInt()) {
                val start = font.readInt()
                val end = font.readInt()
                val glyph = font.readInt()
                if (codePoint in start..end) return glyph + (codePoint - start)
            }
            return 0
        }
        val at = formats[SEGMENTS] ?: return 0
        font.seek(at + 6)
        val segments = font.readUnsignedShort() / 2
        val ends = at + 14
        val starts = ends + segments * 2 + 2
        val deltas = starts + segments * 2
        val offsets = deltas + segments * 2
        for (i in 0 until segments) {
            font.seek(ends + i * 2)
            if (codePoint > font.readUnsignedShort()) continue
            font.seek(starts + i * 2)
            val start = font.readUnsignedShort()
            if (codePoint < start) return 0
            font.seek(deltas + i * 2)
            val delta = font.readShort().toInt()
            val rangeAt = offsets + i * 2
            font.seek(rangeAt)
            val range = font.readUnsignedShort()
            if (range == 0) return (codePoint + delta) and 0xFFFF
            font.seek(rangeAt + range + (codePoint - start) * 2)
            val glyph = font.readUnsignedShort()
            return if (glyph == 0) 0 else (glyph + delta) and 0xFFFF
        }
        0
    }

// Where the table [tag] starts in [font], from its table directory; null when it has none
private fun tableOffset(
    font: RandomAccessFile,
    tag: String,
): Long? {
    font.seek(4)
    val tables = font.readUnsignedShort()
    return (0 until tables).firstNotNullOfOrNull { i ->
        font.seek(12L + i * 16)
        val name = ByteArray(4).also(font::readFully).decodeToString()
        font.skipBytes(4)
        val offset = font.readInt().toLong() and 0xFFFFFFFFL
        offset.takeIf { name == tag }
    }
}

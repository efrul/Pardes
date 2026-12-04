// Android's side of Pardes desktop's core/presentation/typography/UserFontFiles.kt, which Android compiles UserFonts.kt
// beside: the same functions, in the same package. A font is loaded with Android's Typeface (desktop's Skia FontMgr), and
// its Hebrew letters and its family's name are read from its file's cmap and name tables ([glyphOf], [fontFamilyName]),
// where desktop asks Skia: Android has no API for its name, and a Paint counts the system's fallback fonts' letters too.
// The fonts' folder is in the app's files (desktop's data folder, from FileKit).
package io.github.kdroidfilter.seforimapp.core.presentation.typography

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import java.io.File
import java.io.RandomAccessFile

/** The folder of the fonts the user added: the app's files' fonts/. */
internal fun userFontsDir(): File = File(ZayitApplication.instance.filesDir, "fonts")

/** Whether the font [file] draws [codePoint], by its own cmap table; null when it is not a font that loads. */
internal fun fontDraws(
    file: File,
    codePoint: Int,
): Boolean? {
    Typeface.Builder(file).build() ?: return null
    return runCatching { glyphOf(file, codePoint) != 0 }.getOrDefault(false)
}

/** The font [file] as a family to draw text in. */
internal fun fontFamilyOf(file: File): FontFamily = FontFamily(Font(file, FontWeight.Normal))

// The name table's records of a family's name: the typographic family (16), else the family (1)
private const val TYPOGRAPHIC_FAMILY = 16
private const val FAMILY = 1
private const val WINDOWS = 3
private const val MAC = 1
private const val UNICODE = 0
private const val ENGLISH_US = 0x0409

/**
 * The family's name the font [file] (a TTF or OTF font) gives itself in its `name` table, as desktop's Skia reads it:
 * the typographic family's name, else the family's, in English where it has one; null when there is none.
 */
internal fun fontFamilyName(file: File): String? =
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

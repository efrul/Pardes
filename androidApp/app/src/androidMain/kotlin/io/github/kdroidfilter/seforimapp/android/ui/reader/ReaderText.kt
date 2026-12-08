package io.github.kdroidfilter.seforimapp.android.ui.reader

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.HtmlImageContentBuilder
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.text.isNikudOrTeamim

// Text helpers of the reader, ported from desktop 0.6.10: htmlparser's SkiaHtmlImageBuilder (here on BitmapFactory), with
// what the diacritics button shows (VerticalBars.kt). The diacritics modes, the Hebrew-aware matching, the finds' and
// the user's highlights and the notes' underlines are desktop's core/presentation/text DiacriticsMode.kt,
// HebrewSearch.kt, Highlighting.kt and Notes.kt, compiled as they are (syncDesktopReader).

/** Diacritic layers shown, for the button's dots: nikud and teamim, nikud only, none (desktop's VerticalBars). */
val DiacriticsMode.shownLevel: Int
    get() = when (this) {
        DiacriticsMode.All -> 2
        DiacriticsMode.NikudOnly -> 1
        DiacriticsMode.None -> 0
    }

/** What the diacritics button does next, as desktop's tooltip says it (DiacriticsButton). */
fun DiacriticsMode.nextActionLabel(hasTeamim: Boolean): String = when (next(hasTeamim)) {
    DiacriticsMode.All -> "הצג ניקוד וטעמים"
    DiacriticsMode.NikudOnly -> "הסתר טעמים"
    DiacriticsMode.None -> if (this == DiacriticsMode.NikudOnly) "הסתר ניקוד" else "הסתר ניקוד וטעמים"
}

/** True when [text] carries nikud or teamim (desktop HebrewTextUtils.containsNikud/containsTeamim). */
fun hasDiacritics(text: String): Boolean = text.any(::isNikudOrTeamim)

// ---- Inline images (htmlparser SkiaHtmlImageBuilder, Android decoder) ----

/** Inverts RGB, keeps alpha: black-on-white glyph images in dark mode. */
val InvertColorFilter: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)),
)

private class ImageKey(val bytes: ByteArray) {
    private val hash = bytes.contentHashCode()

    override fun equals(other: Any?): Boolean = other is ImageKey && other.hash == hash && other.bytes.contentEquals(bytes)

    override fun hashCode(): Int = hash
}

private val bitmapCache = object : LinkedHashMap<ImageKey, ImageBitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ImageKey, ImageBitmap>): Boolean = size > 64
}

private fun decodeImage(bytes: ByteArray): ImageBitmap? {
    val key = ImageKey(bytes)
    synchronized(bitmapCache) { bitmapCache[key] }?.let { return it }
    val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() ?: return null
    synchronized(bitmapCache) { bitmapCache[key] = bitmap }
    return bitmap
}

/** The images of the texts (data URIs), at their pixel size in sp as desktop, inverted in dark mode. */
fun readerImageBuilder(dark: Boolean): HtmlImageContentBuilder = builder@{ element, _ ->
    val bytes = element.imageBytes ?: return@builder null
    val bitmap = decodeImage(bytes) ?: return@builder null
    val w = (element.imageWidth ?: bitmap.width).coerceAtLeast(1)
    val h = (element.imageHeight ?: bitmap.height).coerceAtLeast(1)
    InlineTextContent(Placeholder(w.sp, h.sp, PlaceholderVerticalAlign.TextCenter)) {
        Image(BitmapPainter(bitmap), null, contentScale = ContentScale.Fit, colorFilter = if (dark) InvertColorFilter else null)
    }
}

package io.github.kdroidfilter.seforimapp.android.ui.reader

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.HtmlImageContentBuilder
import io.github.kdroidfilter.seforimapp.android.data.UserHighlight
import io.github.kdroidfilter.seforimapp.android.data.UserNote
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.text.createOriginalToStrippedMap
import io.github.kdroidfilter.seforimapp.core.presentation.text.findAllMatchesOriginal
import io.github.kdroidfilter.seforimapp.core.presentation.text.isNikudOrTeamim
import io.github.kdroidfilter.seforimapp.core.presentation.text.mapOriginalToStripped
import kotlin.math.max
import kotlin.math.min

// Text helpers of the reader, ported from desktop 0.6.10 core/presentation/text: Highlighting.kt, Notes.kt, and
// htmlparser's SkiaHtmlImageBuilder (here on BitmapFactory), with what the diacritics button shows (VerticalBars.kt).
// The diacritics modes and the Hebrew-aware matching are desktop's DiacriticsMode.kt and HebrewSearch.kt, compiled as
// they are (syncDesktopReader).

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

// ---- Highlighting (Highlighting.kt) ----

/** Background of the current find-in-page match, set apart from the others as in Chrome. */
val CurrentFindMatchColor = Color(0xCCFF9632)

/** The palette offered to the user (desktop HighlightColors), in its order; [Color.Transparent] clears. */
val HighlightPalette = listOf(Color(0xFFFFEB3B), Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFE91E63), Color(0xFFFF9800))

/** A copy of this text with a [color] background over each of [ranges]. */
fun AnnotatedString.withBackground(ranges: List<IntRange>, color: Color): AnnotatedString {
    if (ranges.isEmpty()) return this
    val b = AnnotatedString.Builder(this)
    for (r in ranges) {
        val start = r.first.coerceIn(0, length)
        val end = (r.last + 1).coerceAtMost(length)
        if (end > start) b.addStyle(SpanStyle(background = color), start, end)
    }
    return b.toAnnotatedString()
}

/** Every match of [query] highlighted, the [currentIndex]-th (from 0) in [currentColor] (desktop highlightAnnotatedWithCurrent). */
fun highlightAnnotatedWithCurrent(annotated: AnnotatedString, query: String?, baseColor: Color, currentColor: Color, currentIndex: Int? = null): AnnotatedString {
    val q = query?.trim().orEmpty()
    if (q.length < 2) return annotated
    val ranges = findAllMatchesOriginal(annotated.text, q)
    if (ranges.isEmpty()) return annotated
    val b = AnnotatedString.Builder(annotated)
    ranges.forEachIndexed { i, r ->
        val start = r.first.coerceIn(0, annotated.length)
        val end = (r.last + 1).coerceAtMost(annotated.length)
        if (end > start) b.addStyle(SpanStyle(background = if (i == currentIndex) currentColor else baseColor), start, end)
    }
    return b.toAnnotatedString()
}

/**
 * Applies the user's [highlights] of one line, stored against the text with diacritics: when some are hidden,
 * [originalText] remaps them onto the displayed text (desktop applyUserHighlights, alpha 0.4).
 */
fun applyUserHighlights(annotated: AnnotatedString, highlights: List<UserHighlight>, originalText: String?, diacritics: DiacriticsMode, alpha: Float = 0.4f): AnnotatedString {
    if (highlights.isEmpty()) return annotated
    val map = if (diacritics != DiacriticsMode.All && originalText != null) createOriginalToStrippedMap(originalText, diacritics) else null
    val b = AnnotatedString.Builder(annotated)
    for (h in highlights) {
        val start = map?.let { mapOriginalToStripped(h.start, it) } ?: h.start
        val end = map?.let { mapOriginalToStripped(h.end, it) } ?: h.end
        val s = start.coerceIn(0, annotated.length)
        val e = end.coerceAtMost(annotated.length)
        if (e > s) b.addStyle(SpanStyle(background = Color(h.colorArgb.toInt()).copy(alpha = alpha)), s, e)
    }
    return b.toAnnotatedString()
}

/** Ranges of the displayed text the [notes] cover (desktop noteDisplayRanges). */
fun noteDisplayRanges(notes: List<UserNote>, originalText: String?, diacritics: DiacriticsMode, displayLength: Int): List<IntRange> {
    if (notes.isEmpty()) return emptyList()
    val map = if (diacritics != DiacriticsMode.All && originalText != null) createOriginalToStrippedMap(originalText, diacritics) else null
    return notes.mapNotNull { n ->
        val start = (map?.let { mapOriginalToStripped(n.startOffset, it) } ?: n.startOffset).coerceIn(0, displayLength)
        val end = (map?.let { mapOriginalToStripped(n.endOffset, it) } ?: n.endOffset).coerceAtMost(displayLength)
        if (end > start) start until end else null
    }
}

/** A dotted grey underline under each of [ranges], through wrapped lines and RTL text (desktop drawNoteUnderlines). */
fun DrawScope.drawNoteUnderlines(layout: TextLayoutResult, ranges: List<IntRange>, color: Color) {
    if (ranges.isEmpty()) return
    val stroke = density
    val dash = PathEffect.dashPathEffect(floatArrayOf(2f * stroke, 3f * stroke), 0f)
    for (range in ranges) {
        layout.forEachRowSpan(range.first, range.last + 1) { line, _, _, x1, x2 ->
            val y = layout.getLineBottom(line) - stroke
            drawLine(color, Offset(min(x1, x2), y), Offset(max(x1, x2), y), strokeWidth = stroke, pathEffect = dash)
        }
    }
}

/**
 * Calls [action] for each visual row the range [start] until [end] covers, as laid out (wrapped, RTL): the row, the
 * part of the range on it ([from] until [to]) and its horizontal positions at [from] and [to], in either order
 * (desktop 0.6.12 forEachRowSpan, Notes.kt; the range is kept inside the text, as drawNoteUnderlines did).
 */
inline fun TextLayoutResult.forEachRowSpan(start: Int, end: Int, action: (row: Int, from: Int, to: Int, xFrom: Float, xTo: Float) -> Unit) {
    val length = layoutInput.text.length
    if (end <= start || start >= length) return
    val firstRow = getLineForOffset(start)
    val lastRow = getLineForOffset((end - 1).coerceIn(start, length - 1))
    for (row in firstRow..lastRow) {
        val from = if (row == firstRow) start else getLineStart(row)
        val to = if (row == lastRow) end.coerceAtMost(length) else getLineEnd(row, visibleEnd = true)
        action(row, from, to, getHorizontalPosition(from, usePrimaryDirection = true), getHorizontalPosition(to, usePrimaryDirection = true))
    }
}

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

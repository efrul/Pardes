package io.github.kdroidfilter.seforimapp.features.siddur

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.siddur.MARK_END
import io.github.kdroidfilter.seforimapp.siddur.MARK_START
import io.github.kdroidfilter.seforimapp.siddur.SKIP_END
import io.github.kdroidfilter.seforimapp.siddur.SKIP_START
import io.github.kdroidfilter.seforimapp.siddur.SiddurLine
import io.github.kdroidfilter.seforimlibrary.core.text.HebrewTextUtils
import java.util.concurrent.ConcurrentHashMap

/** How the book view shows its text, for the siddur's lines. */
internal data class LineStyle(
    val textSize: Float,
    val lineHeight: Float,
    val fontFamily: FontFamily,
    val boldScale: Float,
    val showDiacritics: Boolean,
    val accent: Color,
) {
    fun html(html: String) = if (showDiacritics) html else HebrewTextUtils.removeAllDiacritics(html)
}

/** The book's lines as text in [style], built once per line: ahead of display by [prepare], else on first use. */
internal class LineAnnotations(
    private val style: LineStyle,
    private val openLink: (String) -> Unit,
    private val skippedText: Color,
) {
    private val paragraphs = ConcurrentHashMap<String, AnnotatedString>()
    private val notes = ConcurrentHashMap<String, AnnotatedString>()

    fun paragraph(html: String): AnnotatedString =
        paragraphs.getOrPut(html) {
            htmlWithLinks(style.html(html), style.textSize, style.accent, openLink, style.boldScale)
                .marked(SpanStyle(color = style.accent, fontWeight = FontWeight.Bold))
                .marked(SpanStyle(color = skippedText), SKIP_START, SKIP_END)
        }

    fun note(html: String): AnnotatedString =
        notes.getOrPut(html) {
            htmlWithLinks(style.html(html), style.textSize * 0.8f, style.accent, openLink, style.boldScale)
                .marked(SpanStyle(color = skippedText), SKIP_START, SKIP_END)
        }

    fun prepare(line: SiddurLine) {
        when (line.kind) {
            SiddurLine.Kind.TEXT -> paragraph(line.html)
            SiddurLine.Kind.NOTE -> note(line.html)
            else -> Unit
        }
    }
}

/** Opens a zayit:// link of the siddur's text (a halacha's source): set by the screen, for its tab's window. */
internal val LocalSiddurLinks = staticCompositionLocalOf<(String) -> Unit> { {} }

private const val LINK_START = '\uE002'
private const val LINK_END = '\uE003'
private val ANCHOR = Regex("""<a\b[^>]*\bhref="([^"]+)"[^>]*>(.*?)</a>""")

/**
 * [html] as text, its `<a href="zayit://...">` sources underlined in [accent] and opening with [open] (the HTML parser
 * has no links: they are marked around their text, then made links once it is laid out).
 */
internal fun htmlWithLinks(
    html: String,
    textSize: Float,
    accent: Color,
    open: (String) -> Unit,
    boldScale: Float = 1f,
): AnnotatedString {
    val hrefs = mutableListOf<String>()
    val marked =
        ANCHOR.replace(html) { m ->
            hrefs += m.groupValues[1]
            "$LINK_START${m.groupValues[2]}$LINK_END"
        }
    val source = buildAnnotatedFromHtml(marked, textSize, boldScale)
    if (hrefs.isEmpty()) return source
    return buildAnnotatedString {
        var linkFrom = -1
        var link = 0
        for (i in source.indices) {
            when (source.text[i]) {
                LINK_START -> linkFrom = length
                LINK_END -> {
                    val href = hrefs.getOrNull(link++)
                    if (linkFrom >= 0 && href != null) {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = href,
                                styles = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)),
                            ) { open(href) },
                            linkFrom,
                            length,
                        )
                    }
                    linkFrom = -1
                }
                else -> append(source.subSequence(i, i + 1))
            }
        }
    }
}

/** Style the text between the markers and remove the markers from the result. */
internal fun AnnotatedString.marked(
    style: SpanStyle,
    start: Char = MARK_START,
    end: Char = MARK_END,
): AnnotatedString {
    val source = this
    if (source.text.none { it == start || it == end }) return source
    val markers = charArrayOf(start, end)
    return buildAnnotatedString {
        var markFrom = -1
        var i = 0
        while (i < source.length) {
            when (source.text[i]) {
                start -> {
                    markFrom = length
                    i++
                }
                end -> {
                    if (markFrom >= 0) addStyle(style, markFrom, length)
                    markFrom = -1
                    i++
                }
                else -> {
                    val next = source.text.indexOfAny(markers, i).let { if (it < 0) source.length else it }
                    append(source.subSequence(i, next))
                    i = next
                }
            }
        }
    }
}

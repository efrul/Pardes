package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// What the windows of Sefaria's topics and persons read: a line of the library as text (plainText, snippet, marked) and
// Sefaria's data (rememberSefaria). Kept apart from their parts (SefariaParts.kt), which Pardes for Android draws its own
// way, so that it compiles this file as it is.

private val TAG = Regex("<[^>]+>")
private val ENTITY = Regex("&#?[A-Za-z0-9]+;")
private val SPACES = Regex("\\s+")
private const val NIKUD = "[\\u0591-\\u05C7]*"
private const val SNIPPET_BEFORE = 60
private const val SNIPPET_CHARS = 220

/** A line's HTML as plain text: its tags and entities out, its spaces one. */
internal fun plainText(html: String): String =
    html
        .replace(TAG, " ")
        .replace(ENTITY, " ")
        .replace(SPACES, " ")
        .trim()

/** [word], letter by letter with any nikud between, to find in a text with its nikud. */
private fun pattern(word: String): Regex =
    Regex(
        word
            .filter { it in 'א'..'ת' || it == ' ' }
            .trim()
            .map {
                if (it ==
                    ' '
                ) {
                    "\\s+"
                } else {
                    Regex.escape(it.toString())
                }
            }.joinToString(NIKUD),
    )

/** [text] from a little before [around] (its first place in it), [SNIPPET_CHARS] long at most; its start otherwise. */
internal fun snippet(
    text: String,
    around: String?,
): String {
    val at = around?.takeIf { it.any { c -> c in 'א'..'ת' } }?.let { pattern(it).find(text)?.range?.first } ?: 0
    val start = (at - SNIPPET_BEFORE).coerceAtLeast(0).let { if (it == 0) 0 else text.indexOf(' ', it).coerceIn(0, at) }
    val piece = text.substring(start).take(SNIPPET_CHARS)
    return (if (start > 0) "…" else "") + piece + (if (start + piece.length < text.length) "…" else "")
}

/** [text] with each place of [word] bold. */
internal fun marked(
    text: String,
    word: String?,
): AnnotatedString {
    val places = word?.takeIf { it.any { c -> c in 'א'..'ת' } }?.let { pattern(it).findAll(text).map { m -> m.range }.toList() }.orEmpty()
    return buildAnnotatedString {
        append(text)
        places.forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.first, it.last + 1) }
    }
}

/** What a screen reads of Sefaria's data: [value] null when the library's folder has no file of it (SefariaPack). */
@Immutable
class SefariaRead<T : Any>(
    val value: T?,
)

/**
 * The part of Sefaria's data a screen shows ([part] of it, read off the UI thread), read again when the data is put in
 * place or taken out (SefariaData.revision); null while it is read.
 */
@Composable
fun <T : Any> rememberSefaria(part: (SefariaData.Opened) -> T): SefariaRead<T>? {
    val revision by SefariaData.revision.collectAsState()
    // The part asked for when the data is read, not the one of the first composition
    val currentPart by rememberUpdatedState(part)
    val read by produceState<SefariaRead<T>?>(null, revision) {
        value = SefariaRead(withContext(Dispatchers.IO) { SefariaData.current()?.let(currentPart) })
    }
    return read
}

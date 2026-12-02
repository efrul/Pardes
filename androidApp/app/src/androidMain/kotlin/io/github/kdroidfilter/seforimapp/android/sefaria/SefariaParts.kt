// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SefariaParts.kt (f80c87c3, fce2c7d4), same
// package and names: the parts the screens of Sefaria's topics and persons are made of. Its text helpers (plainText,
// snippet, marked) and its reading of the data (SefariaRead, rememberSefaria) are desktop's word for word; the pills,
// rows and titles are drawn with the app's colours for touch (desktop's are Jewel's, lit on hover), and the generations'
// words are desktop's strings.
package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A name as a pill, with its [count] after it; lit when [lit], as the dictionary's chips. */
@Composable
internal fun SefariaChip(
    text: String,
    count: Int?,
    lit: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (lit) accent.copy(alpha = 0.16f) else c.text.copy(alpha = 0.05f))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
            color = if (lit) accent else c.text,
            maxLines = 1,
        )
        if (count != null) Text(count.toString(), fontSize = 11.sp, color = c.textSecondary, maxLines = 1)
    }
}

/** Pills in rows that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** A titled group of pills, as a page's section; nothing when [count] is 0. */
@Composable
internal fun ChipSection(
    title: String,
    count: Int,
    content: @Composable () -> Unit,
) {
    if (count == 0) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.textSecondary)
        ChipFlow(content)
    }
}

/**
 * A line of the library: its book and place in [accent], then its text, from the words around [around] when given (a
 * name, a word searched) with them bold. A tap opens it.
 */
@Composable
internal fun SourceRow(
    line: SefariaLine,
    accent: Color,
    around: String? = null,
    showBook: Boolean = true,
    onOpen: () -> Unit,
) {
    val c = Zayit.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            if (showBook) line.heRef.ifEmpty { line.bookTitle } else line.heRef.removePrefix(line.bookTitle).trimStart(',', ' '),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            marked(snippet(plainText(line.content), around), around),
            fontSize = 15.sp,
            lineHeight = 23.sp,
            color = c.text,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A page's title, with the way back at the start of the reading direction. */
@Composable
internal fun BackTitle(
    title: String,
    accent: Color,
    onBack: () -> Unit,
    end: @Composable () -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = SEFARIA_BACK, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            // Mirrored on a right-to-left screen: back points right, as the page's own back
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, SEFARIA_BACK, tint = Zayit.colors.textSecondary)
        }
        Text(
            title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        end()
    }
}

@Composable
internal fun SefariaHint(text: String) {
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Zayit.colors.textSecondary)
    }
}

/** A person's [generation] as Sefaria codes it, in words (T3: התנאים, דור 3); null for a code it does not know. */
internal fun generationLabel(generation: String): String? {
    val code = generation.trim()
    val number = code.drop(1).replace('/', '–')
    return when {
        code == "TA" -> "בין התנאים לאמוראים"
        code.startsWith("T") && number.isNotEmpty() -> "התנאים, דור %1\$s".format(number)
        code.startsWith("A") && number.isNotEmpty() -> "האמוראים, דור %1\$s".format(number.replace("A", ""))
        code.startsWith("Z") && number.isNotEmpty() -> "הזוגות, זוג %1\$s".format(number)
        else -> null
    }
}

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
            .map { if (it == ' ') "\\s+" else Regex.escape(it.toString()) }
            .joinToString(NIKUD),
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

// Desktop's strings (sefaria_back, sefaria_loading, sefaria_topics_credit)
internal const val SEFARIA_BACK = "חזרה"
internal const val SEFARIA_LOADING = "טוען…"
internal const val SEFARIA_TOPICS_CREDIT = "מתוך הנושאים של ספריא"

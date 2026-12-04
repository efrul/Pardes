// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SugyaMenu.kt (f80c87c3), same package
// and names. Android: the items are rows of the selection's sheet (SelectionItem), after "הוסף הערה" as desktop's come
// after it in its line's context menu, for the selection's first line where desktop takes the line right-clicked; the
// passage marked is the reader's markedRange in the same book ([mark], desktop's OpenBookAtLine with its last line).
package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectionItem
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The reader's menu items of the passage of Sefaria's a line is in (SefariaSugyot): the sugya (or the Mishnah in the
 * Gemara, or the story of the Tanakh) marked in the text, as a reading's range is marked ([mark] with its last line), or
 * copied whole.
 */
class SugyaMenu internal constructor(
    private val lines: SefariaLines,
    private val scope: CoroutineScope,
    private val copy: (String) -> Unit,
    private val mark: (first: SefariaLine, last: SefariaLine) -> Unit,
) {
    /** The items for the line [line]; none when it is in no passage or the passages are not read yet. */
    fun items(line: Line?): List<SelectionItem> {
        val heRef = line?.heRef?.takeIf { it.isNotBlank() } ?: return emptyList()
        val passage = SefariaData.ifOpen()?.sugyot?.of(heRef) ?: return emptyList()
        val (markLabel, copyLabel) = LABELS[passage.kind] ?: return emptyList()
        return listOf(
            SelectionItem(markLabel, Icons.Outlined.SelectAll) {
                scope.launch {
                    val ends = lines.linesOf(listOf(passage.lines.first(), passage.lines.last()))
                    val first = ends[passage.lines.first()] ?: return@launch
                    val last = ends[passage.lines.last()] ?: return@launch
                    mark(first, last)
                }
            },
            SelectionItem(copyLabel, Icons.Outlined.ContentCopy) {
                scope.launch {
                    val ends = lines.linesOf(listOf(passage.lines.first(), passage.lines.last()))
                    val first = ends[passage.lines.first()] ?: return@launch
                    val last = ends[passage.lines.last()] ?: return@launch
                    val text = lines.range(first.bookId, first.lineIndex, last.lineIndex).joinToString("\n") { plainText(it.content) }
                    if (text.isNotBlank()) copy(text)
                }
            },
        )
    }

    private companion object {
        // Desktop's strings (sefaria_mark_*, sefaria_copy_*), by the passage's kind: a sugya, a Mishnah, a story
        val LABELS =
            mapOf(
                'S' to ("סמן את הסוגיה" to "העתק את הסוגיה"),
                'M' to ("סמן את המשנה" to "העתק את המשנה"),
                'B' to ("סמן את הסיפור" to "העתק את הסיפור"),
            )
    }
}

/** The reader's [SugyaMenu], the passages read as soon as the reader shows: the menu reads them without waiting. */
@Composable
fun rememberSugyaMenu(
    lines: SefariaLines,
    copy: (String) -> Unit,
    mark: (first: SefariaLine, last: SefariaLine) -> Unit,
): SugyaMenu {
    val scope = rememberCoroutineScope()
    val currentCopy by rememberUpdatedState(copy)
    val currentMark by rememberUpdatedState(mark)
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { SefariaData.current() } }
    return remember(lines, scope) { SugyaMenu(lines, scope, { currentCopy(it) }, { first, last -> currentMark(first, last) }) }
}

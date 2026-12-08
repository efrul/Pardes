package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// An amud tied to the library apart from its drawing (DafLinkedAmud.kt): how it is drawn and what the tab marks on it,
// its links read once, its marks' colors and what a click on a word selects. Kept apart for Pardes for Android, which
// compiles this file as it is and draws the amud its own way.

/** How an amud is drawn: [perPoint] pixels a point (laid out at [LAYOUT_SCALE]), in [gemara] and [rashi] letters. */
internal class DafLook(
    val perPoint: Float,
    val gemara: FontFamily,
    val rashi: FontFamily,
    val ink: Color,
    /** The marks' color: the tab's selection, the comments on it. */
    val color: Color,
)

/** What the tab marks on an amud: its selected segments ([marked]), its selected passage's comments, the find in page. */
internal class DafMarks(
    val marked: Set<Long>,
    val passage: Set<Long>,
    val find: DafFind,
)

/** The daf's layout scale, pixels a point: an amud is laid out once at it, and drawn at any width. */
internal const val LAYOUT_SCALE = 2f

/**
 * The page's ties to the library: its comments' Gemara lines and books, in one read each, and the [passages] Zayit's
 * anchors mark. The Gemara lines are the comments' sources (the library's COMMENTARY links, read backward), one for
 * each link: getSourcesForLines gives each Gemara line once, for the first comment on it.
 */
internal suspend fun loadLinks(
    repository: SeforimRepository,
    bookId: Long,
    amud: DafAmud,
    passages: Map<Long, List<Pair<IntRange, Set<Long>>>> = emptyMap(),
): DafAmudLinks {
    val comments = DafAmudLinks.commentIdsOf(amud)
    val bases =
        runSuspendCatching { repository.getCommentarySummariesForLines(comments.toList(), includeSources = true) }
            .getOrDefault(emptyList())
            .map { it.link }
            .filter { it.connectionType == ConnectionType.SOURCE && it.targetBookId == bookId }
            .groupBy({ it.sourceLineId }, { it.targetLineId })
            .mapValues { (_, ids) -> ids.toSet() }
    // The page's library lines, the Gemara's and the comments', for the comments' books and the words' places in them
    val lines =
        runSuspendCatching {
            repository.getLinesByIds(
                amud.lines.flatMapTo(LinkedHashSet()) { it.lineIds },
            )
        }.getOrDefault(emptyList())
    val books = lines.filter { it.id in comments }.associate { it.id to it.bookId }
    return withContext(Dispatchers.Default) {
        val texts =
            lines.associate { line ->
                line.id to
                    LibraryLine(line.bookId, line.lineIndex, buildAnnotatedFromHtml(line.content, baseTextSize = 16f, boldScale = 1f).text)
            }
        DafAmudLinks(amud, bases, books, anchorsOf(amud, texts), texts.mapValues { it.value.text }, passages)
    }
}

/** How strong each mark is: the passage selected, the segments selected, the comments on them. */
private const val PASSAGE_ALPHA = 0.32f
private const val SELECTED_ALPHA = 0.18f
private const val RELATED_ALPHA = 0.08f

/**
 * The page's marks: the selected passage (its comments and the Gemara words they quote) strongest, then the selected
 * segments, then the comments on the selected segments, lightest. Nothing follows the pointer: the page reads as
 * the text does, where only a selection is marked. Each as the reader has it marked ([how], request 102 of stage 3):
 * what has a bar at its side instead ([dafStripe]), or no mark, has no color here; the words a comment quotes always
 * have theirs, a bar being a whole line's.
 */
internal fun dafHighlight(
    links: DafAmudLinks?,
    selected: Set<Long>,
    passage: Set<Long>,
    color: Color,
    how: DafSelectionMarks = DafSelectionMarks(),
): DafHighlight {
    if (links == null || (selected.isEmpty() && passage.isEmpty())) return DafHighlight.NONE
    val related =
        if (how.comments ==
            SelectionMark.Highlight
        ) {
            selected.flatMapTo(HashSet()) { links.commentsOn[it].orEmpty() }
        } else {
            emptySet()
        }
    val quotedWords = passage.flatMapTo(HashSet()) { links.quoted[it].orEmpty() }
    val ofSelection = how.selection == SelectionMark.Highlight
    val strong = color.copy(alpha = PASSAGE_ALPHA)
    val selectedColor = color.copy(alpha = SELECTED_ALPHA)
    val relatedColor = color.copy(alpha = RELATED_ALPHA)
    return DafHighlight { word ->
        val id = links.lineIdOf(word) ?: return@DafHighlight null
        when {
            word in quotedWords -> strong
            id in passage -> strong.takeIf { ofSelection }
            id in selected -> selectedColor.takeIf { ofSelection }
            id in related -> relatedColor
            else -> null
        }
    }
}

/**
 * A click on [word]: a Gemara word inside words a dibbur quotes selects that passage, another one its segment (with a
 * modifier, added to the selection); a comment's word selects the comment, on its segment.
 */
internal fun clickOn(
    links: DafAmudLinks,
    word: DafWord,
    withModifier: Boolean,
    onSelectLine: (Long, Boolean) -> Unit,
    onSelectPassage: (Long, Set<Long>, Set<Long>) -> Unit,
) {
    val id = links.lineIdOf(word) ?: return
    if (links.isGemara(word)) {
        val passage = if (withModifier) emptySet() else links.passageAt(word)
        if (passage.isEmpty()) {
            onSelectLine(id, withModifier)
        } else {
            onSelectPassage(id, passage, passage.mapNotNullTo(HashSet()) { links.bookOf[it] })
        }
    } else {
        val base = links.segmentOf(word) ?: return
        onSelectPassage(base, setOf(id), setOfNotNull(links.bookOf[id]))
    }
}

/**
 * Whether a click on [word] would select what [marks] show already: its comment alone, the passage it is in with its
 * line, or its line alone outside any passage.
 */
internal fun DafAmudLinks.isMarked(
    word: DafWord,
    marks: DafMarks,
): Boolean {
    val id = lineIdOf(word) ?: return false
    if (!isGemara(word)) return marks.passage == setOf(id)
    val passage = passageAt(word)
    return if (passage.isEmpty()) marks.passage.isEmpty() && marks.marked == setOf(id) else marks.passage == passage && id in marks.marked
}

/** The Gemara segment of [word]: its own line, or for a comment's word the segment it is on (the one on this page). */
internal fun DafAmudLinks.segmentOf(word: DafWord): Long? {
    val id = lineIdOf(word) ?: return null
    if (isGemara(word)) return id
    val bases = baseOf[id].orEmpty()
    return bases.firstOrNull { it in wordsOf } ?: bases.firstOrNull()
}

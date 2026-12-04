// Android's side of desktop's features/bookcontent/state/BookContentState.kt, for desktop's TocSearch.kt and
// find/FindRows.kt, which Android compiles as they are: what a pane's search found and the TOC search's result, copies
// of desktop's word for word (the rest of the file is the reader's state, which Android has its own of).
package io.github.kdroidfilter.seforimapp.features.bookcontent.state

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry

/** What a pane search found: [matchIds] in display order, [bestMatchId] the one Enter opens. */
interface PaneSearchResult {
    val matchIds: List<Long>
    val bestMatchId: Long?
}

/**
 * The TOC narrowed to the entries whose title matches the query, plus their ancestors; and
 * likewise the shown alt TOC ([altRoots]), whose entries carry their negated id so the two
 * trees share [children], [matchIds] and [highlights].
 */
@Immutable
data class TocFilterResult(
    val roots: List<TocEntry> = emptyList(),
    val altRoots: List<TocEntry> = emptyList(),
    val children: Map<Long, List<TocEntry>> = emptyMap(),
    override val matchIds: List<Long> = emptyList(),
    /** Ranges of the title to highlight, per matching entry. */
    val highlights: Map<Long, List<IntRange>> = emptyMap(),
    override val bestMatchId: Long? = null,
) : PaneSearchResult

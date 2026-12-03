// Android's side of desktop's features/bookcontent/state/BookContentState.kt, for desktop's TocSearch.kt, which Android
// compiles as it is: the TOC search's result, a copy of desktop's but for the panes' search state it belongs to there
// (PaneSearchResult, @Immutable), which Android does not have.
package io.github.kdroidfilter.seforimapp.features.bookcontent.state

import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry

/**
 * The TOC narrowed to the entries whose title matches the query, plus their ancestors; and
 * likewise the shown alt TOC ([altRoots]), whose entries carry their negated id so the two
 * trees share [children], [matchIds] and [highlights].
 */
data class TocFilterResult(
    val roots: List<TocEntry> = emptyList(),
    val altRoots: List<TocEntry> = emptyList(),
    val children: Map<Long, List<TocEntry>> = emptyMap(),
    val matchIds: List<Long> = emptyList(),
    /** Ranges of the title to highlight, per matching entry. */
    val highlights: Map<Long, List<IntRange>> = emptyMap(),
    val bestMatchId: Long? = null,
)

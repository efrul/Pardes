package io.github.kdroidfilter.seforimapp.features.bookcontent.find

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches

// The lines a book's find matched, as its results pane lists them (FindResultsPane), kept apart from BookFindHub.kt,
// which Pardes for Android cannot compile, so that it compiles this file as it is.

/** A line the find matched: its place in the book, its id, and how many times it matched. */
@Immutable
data class FoundLine(
    val lineIndex: Int,
    val lineId: Long,
    val count: Int,
)

/** The lines of these matches, in reading order, each once with its count. */
fun BookFindMatches.foundLines(): List<FoundLine> {
    var match = nextAfterLine(-1, forward = true) ?: return emptyList()
    val lines = ArrayList<FoundLine>()
    repeat(occurrences) {
        val last = lines.lastOrNull()
        if (last != null && last.lineIndex == match.lineIndex) {
            lines[lines.lastIndex] = last.copy(count = last.count + 1)
        } else {
            lines += FoundLine(match.lineIndex, match.lineId, 1)
        }
        match = next(match, forward = true) ?: return lines
    }
    return lines
}

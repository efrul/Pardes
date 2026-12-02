// Android's side of desktop's features/bookcontent/find/BookFindHub.kt's found lines, for Pardes desktop's files that
// Android compiles as they are: desktop's names, given the reader's own (ui/reader/FindResultsPane.kt).
package io.github.kdroidfilter.seforimapp.features.bookcontent.find

import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import io.github.kdroidfilter.seforimapp.android.ui.reader.foundLines as readerFoundLines

/** A line of a find's matches, with its count: the reader's own. */
typealias FoundLine = io.github.kdroidfilter.seforimapp.android.ui.reader.FoundLine

/** The lines of these matches, each once with its count, in reading order. */
fun BookFindMatches.foundLines(): List<FoundLine> = readerFoundLines()

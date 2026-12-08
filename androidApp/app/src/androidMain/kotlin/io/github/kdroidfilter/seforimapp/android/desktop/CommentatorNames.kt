// Android's side of desktop's features/bookcontent/usecases/CommentariesUseCase.kt's commentators' names, for Pardes
// desktop's files that Android compiles as they are (CommentatorDefaults): desktop's name, given the reader's own
// (ui/reader/LineConnections.kt).
package io.github.kdroidfilter.seforimapp.features.bookcontent.usecases

import io.github.kdroidfilter.seforimapp.android.ui.reader.sanitizeCommentatorName as readerCommentatorName

/** A commentator's name beside the book [currentBookTitle], without " על <the book>": the reader's own. */
internal fun sanitizeCommentatorName(
    raw: String,
    currentBookTitle: String,
): String = readerCommentatorName(raw, currentBookTitle)

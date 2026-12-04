package io.github.kdroidfilter.seforimapp.features.bookcontent.state

// A tab's commentator selections, by book in its ContentState, and its lines'. Kept apart from CommentatorSelection,
// which Pardes for Android compiles as it is, with one selection kept for each book.

/** The commentator selection of [bookId] in this tab. */
fun ContentState.commentatorSelection(bookId: Long): CommentatorSelection =
    CommentatorSelection(
        remembered = selectedCommentatorsByBook[bookId].orEmpty(),
        all = bookId in allCommentatorsBooks,
        groups = commentatorGroupsByBook[bookId].orEmpty(),
        hiddenGroups = hiddenCommentatorGroupsByBook[bookId].orEmpty(),
        excluded = excludedCommentatorsByBook[bookId].orEmpty(),
    )

/** This tab's content with [selection] as the commentator selection of [bookId]. */
fun ContentState.withCommentatorSelection(
    bookId: Long,
    selection: CommentatorSelection,
): ContentState =
    copy(
        selectedCommentatorsByBook = selectedCommentatorsByBook.withEntry(bookId, selection.remembered),
        allCommentatorsBooks = if (selection.all) allCommentatorsBooks + bookId else allCommentatorsBooks - bookId,
        commentatorGroupsByBook = commentatorGroupsByBook.withEntry(bookId, selection.groups),
        hiddenCommentatorGroupsByBook = hiddenCommentatorGroupsByBook.withEntry(bookId, selection.hiddenGroups),
        excludedCommentatorsByBook = excludedCommentatorsByBook.withEntry(bookId, selection.excluded),
    )

/** [selectedCommentatorsByLine] with [lineId]'s selection [ids], none dropping it. */
fun Map<Long, Set<Long>>.withLine(
    lineId: Long,
    ids: Set<Long>,
): Map<Long, Set<Long>> = withEntry(lineId, ids)

private fun <T> Map<Long, Set<T>>.withEntry(
    key: Long,
    value: Set<T>,
): Map<Long, Set<T>> = if (value.isEmpty()) this - key else this + (key to value)

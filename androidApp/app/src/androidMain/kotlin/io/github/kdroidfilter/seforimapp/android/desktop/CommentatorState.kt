// Android's side of desktop's features/bookcontent/state (CommentatorGroup.kt, CommentatorSelection.kt,
// LineConnectionsSnapshot.kt), for Pardes desktop's files that Android compiles as they are: desktop's names, given
// Android's own (ui/reader/LineConnections.kt, data/CommentatorSelection.kt).
package io.github.kdroidfilter.seforimapp.features.bookcontent.state

import io.github.kdroidfilter.seforimapp.android.ui.reader.listedCommentators as readerListed

/** One commentator of a line: the reader's own. */
typealias CommentatorItem = io.github.kdroidfilter.seforimapp.android.ui.reader.CommentatorItem

/** A group of a line's commentators: the reader's own. */
typealias CommentatorGroup = io.github.kdroidfilter.seforimapp.android.ui.reader.CommentatorGroup

/** What a line links to, its commentators by group and its targumim: the reader's own. */
typealias LineConnectionsSnapshot = io.github.kdroidfilter.seforimapp.android.ui.reader.LineConnectionsSnapshot

/** The commentators chosen for a book: the app's own (data/CommentatorSelection.kt, a port of desktop's). */
typealias CommentatorSelection = io.github.kdroidfilter.seforimapp.android.data.CommentatorSelection

/** A line's commentators list as CommentatorSelection reads it: each commentator's group. */
fun List<CommentatorGroup>.listedCommentators(): Map<Long, String> = readerListed()

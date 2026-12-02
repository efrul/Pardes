// Android's side of desktop's features/bookcontent/segments (CommentSegments.kt, CommentAnchorTargets.kt), for Pardes
// desktop's files that Android compiles as they are: desktop's names, given Android's ports of them
// (ui/reader/CommentSegments.kt), whose anchors are read from the APK's assets.
package io.github.kdroidfilter.seforimapp.features.bookcontent.segments

import androidx.compose.ui.text.AnnotatedString
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.reader.commentAnchorIndex as readerAnchorIndex
import io.github.kdroidfilter.seforimapp.android.ui.reader.commentSegments as readerSegments

/** The resolved anchors of one base book, by line: the reader's own. */
typealias CommentAnchorIndex = io.github.kdroidfilter.seforimapp.android.ui.reader.CommentAnchorIndex

/** A passage of a line that commentaries explain: the reader's own. */
typealias CommentSegment = io.github.kdroidfilter.seforimapp.android.ui.reader.CommentSegment

/** A passage selected in the text: the reader's own. */
typealias SelectedPassage = io.github.kdroidfilter.seforimapp.android.ui.reader.SelectedPassage

/** The passages of this line, from its commentary anchors, in text order. */
fun AnnotatedString.commentSegments(): List<CommentSegment> = readerSegments()

/** The resolved anchors of [bookId], read once from the APK's assets (desktop's from its resources). */
fun commentAnchorIndex(bookId: Long): CommentAnchorIndex = readerAnchorIndex(ZayitApplication.instance.assets, bookId)

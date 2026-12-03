// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/BookDafChooser.kt (294d871d),
// same package and names for what it ports: a book's pages have commentators of their own (BookDafCommentators, saved
// for the book), checked in the commentaries pane's own list ([rememberBookDafCommentators] word for word). Android: the
// list is the reader's (CommentatorChecklist, with its pin), its "כל המפרשים" and a group's checkbox checking or
// unchecking theirs on the pages; it stands beside the pages on a tablet, and is a sheet over them on a phone
// (BookDafView), where desktop's stands beside them as the pane's beside its texts (CommentatorsListAndTexts); the
// book's commentators saved in desktop's BookDafSettings ([setBookDafCommentators] word for word).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorDefaultState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorSelection
import io.github.kdroidfilter.seforimapp.android.ui.reader.CommentatorChecklist
import io.github.kdroidfilter.seforimapp.android.ui.reader.DefaultPin
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.coroutines.launch

// Pardes (request 92 of docs/DESKTOP_STAGE3_PLAN.md: "המפרשים שיוצגו לא יקבעו לפי המפרשים שנבחרו במפרשים אלא יהיה
// בדומה למה שיש במפרשים שאפשר לפתוח חלונית צד לבחירה - יהיה גם בתצוגת ספר. בהתאם לסגנון ושפת העיצוב של זית"): a book's
// pages have commentators of their own, checked in the commentaries pane's own list.

/** [commentators] are the book [bookId]'s on its pages from now on. */
internal fun AppSettings.setBookDafCommentators(
    bookId: Long,
    commentators: BookDafCommentators,
) {
    this[BookDafSettings.commentators] = this[BookDafSettings.commentators] + (bookId to commentators)
}

/**
 * [book]'s commentators on its pages, as the reader chose them there. The first time the book's pages are shown they
 * take those the commentaries pane shows ([commentators]) on the lines the tab is at ([lineId], among [units]), and are
 * the pages' own from then on, whatever the pane shows. Null until they are known.
 */
@Composable
internal fun rememberBookDafCommentators(
    book: Book,
    commentators: DafCommentators,
    units: List<DafUnit>,
    lineId: Long?,
): BookDafCommentators? {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val all by app.appSettings.flow(BookDafSettings.commentators).collectAsState()
    val own = all[book.id]
    val isChosen = own?.shown != null
    LaunchedEffect(book.id, isChosen, units) {
        if (isChosen || units.isEmpty()) return@LaunchedEffect
        val repository = app.libraryStore.repository()
        val index =
            lineId
                ?.let { id ->
                    runSuspendCatching { repository.getLine(id) }.getOrNull()
                }?.takeIf { it.bookId == book.id }
                ?.lineIndex
        val unit = units.firstOrNull { index != null && index >= it.first && index < it.end } ?: units.first()
        val first =
            runSuspendCatching { paneCommentators(repository, book.id, unit, commentators.selection, commentators.connections) }
                .onFailure { Log.w(TAG, "the commentaries pane's commentators could not be read", it) }
                .getOrDefault(emptyList())
        app.appSettings.setBookDafCommentators(book.id, (own ?: BookDafCommentators()).copy(shown = first))
    }
    return own?.takeIf { isChosen }
}

/**
 * The list of [book]'s commentators beside its pages: the commentaries pane's own list, of the commentators the units
 * laid out have ([laid]), those on the pages ([own]) checked. A check sets the pages again with the commentator in a
 * band after the others, or without it.
 */
@Suppress("ComposeUnstableCollections") // the units laid out, as the pages take them
@Composable
internal fun BookDafChooser(
    book: Book,
    own: BookDafCommentators,
    laid: Map<Int, LaidUnit>,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val settings = app.appSettings
    val groups = groupsOf(laid.entries.sortedBy { it.key }.map { it.value.groups })
    val shown = own.shown.orEmpty()
    // The pane's own pin: what is checked here kept as the reader's default for the book and the books beside it
    val selection = remember(shown) { CommentatorSelection(remembered = shown.toSet()) }
    val defaults = app.userData.commentatorDefaults
    val revision by defaults.revision.collectAsState()
    val defaultState by produceState(CommentatorDefaultState(), book.id, selection, revision) {
        value = runSuspendCatching { defaults.stateOf(book.id, selection) }.getOrNull() ?: CommentatorDefaultState()
    }
    val scope = rememberCoroutineScope()
    val pin =
        DefaultPin(
            defaultState,
            onSet = { scope.launch { runSuspendCatching { defaults.set(book.id, selection) } } },
            onClear = { scope.launch { runSuspendCatching { defaults.clear(book.id) } } },
        )
    val check: (Collection<Long>, Boolean) -> Unit = { ids, checked -> settings.setBookDafCommentators(book.id, own.checked(ids, checked)) }
    Column(modifier.fillMaxSize()) {
        Text(
            BOOK_DAF_CHOOSER,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = Zayit.colors.text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            CommentatorChecklist(
                groups = groups,
                selected = shown.toSet(),
                onToggle = { id -> check(listOf(id), id !in shown) },
                onSetGroup = { label, checked ->
                    check(groups.filter { it.label == label }.flatMap { g -> g.commentators.map { it.bookId } }, checked)
                },
                onSetAll = { checked -> check(groups.flatMap { g -> g.commentators.map { it.bookId } }, checked) },
                pin = pin,
            )
        }
    }
}

private const val TAG = "BookDaf"

// Desktop's string (book_daf_chooser)
internal const val BOOK_DAF_CHOOSER = DesktopStrings.bookDafChooser

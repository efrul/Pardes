// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/BookDafView.kt (32144939,
// 2420fa04, adae9083, 0d6b5d0c, 294d871d, 8bd6bcdf, 17bbccad), same package and names for what it ports: a book as its
// own pages in the reader's place of its text, its units' pages one below the other (or two a row), laid out as they
// come into view; its text with the commentators chosen for its pages, at the daf's zoom; the tab's selection marked on
// them and its line brought into view a page at a time; where they rest told for the text to open there; the same place
// kept at a zoom; the find's matches marked, the commentators' too (FindInCommentators). [layUnits], [UnitRows], [topIn]
// and BookDafList's ways to a line are desktop's word for word. Android: a pinch zooms the pages as a picture while the
// fingers move, and sets the zoom when they are lifted (desktop's touchpad sets it at each step), as the daf's does; no
// keys (desktop's DafControl: page up and down, the book's ends, the arrows through a commentary's comments); a long
// press's words in the daf's bar over the page (SelectionBar), where desktop copies them with Ctrl+C and its text menu;
// the list of the pages' commentators beside them on a tablet, a sheet over them on a phone; [DafCommentators] here,
// where desktop has it in DafView.kt, without a commentator taken out to a pane of its own; RevealTabLine given the list
// itself, where desktop reads the list's state, which the same composition writes: the pages were composed again at
// every frame, and on the emulator's single core never laid out.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import android.util.Log
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorSelection
import io.github.kdroidfilter.seforimapp.android.ui.settings.HintBanner
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.LineConnectionsSnapshot
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectionAction
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedRange
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedSelection
import io.github.kdroidfilter.seforimapp.features.pdf.ZOOM_LEVEL_SLACK
import io.github.kdroidfilter.seforimapp.features.settings.hints.HintSettings
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/** The units kept laid out: one scrolled back to from farther is laid out again. */
private const val KEPT_UNITS = 16

/** A unit's place while it is laid out. */
private val LoadingHeight = 240.dp

/** How long a line brought into view waits for its unit to be laid out. */
private const val LAY_WAIT_MS = 10_000L

/** Android: the narrowest view the list of the pages' commentators stands beside them in; narrower, a sheet over them. */
private val ChooserBesideWidth = 600.dp
private val ChooserWidth = 260.dp

/**
 * The commentators a book's daf sets around its text: on each line, those of [selection] (the commentaries pane's
 * checkboxes) among the ones its [connections] list, as the pane shows them; these until the reader has chosen the
 * pages' own (BookDafChooser, request 92 of docs/DESKTOP_STAGE3_PLAN.md). What a commentator's name on a page asks of
 * the tab (request 91): its book opened in a tab at its comment on the lines [onOpen] is given, as the commentaries
 * pane's header does.
 */
class DafCommentators(
    val selection: CommentatorSelection,
    val connections: suspend (List<Long>) -> Map<Long, LineConnectionsSnapshot>,
    val onOpen: (bookId: Long, baseLineIds: List<Long>) -> Unit = { _, _ -> },
)

/**
 * [book] as its own daf, in the reader's place of its text, for the tab [tabId]: its units' pages one below the other,
 * its text with the [commentators] shown, its words in the text's [diacritics], at the daf's zoom (a size, as a
 * tractate's). The [tab]'s selection is marked on the pages and its line brought into view, as a tractate's; the words'
 * [clicks] select as the text's; the [find] in page's matches are marked, and what it searches told ([onPrinted]). Its
 * place, the text line read at its top, is told to [onScroll] once it rests there. A long press's words in a bar, its
 * actions asked of the reader ([onAction], [onHighlight]), as the daf's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookDafView(
    book: Book,
    commentators: DafCommentators,
    diacritics: DiacriticsMode,
    tabId: String,
    tab: DafTab,
    clicks: DafClicks,
    find: DafFind,
    onScroll: (lineId: Long) -> Unit,
    onPrinted: (DafPrinted?) -> Unit,
    onAction: (SelectionAction, String, LocatedSelection?) -> Unit,
    onHighlight: (Color, List<LocatedRange>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val units by produceState(emptyList<DafUnit>(), book.id) {
        value =
            runSuspendCatching { withContext(Dispatchers.IO) { unitsOf(app.libraryStore.repository(), book) } }
                .onFailure { Log.w(TAG, "the book's units could not be read", it) }
                .getOrDefault(emptyList())
    }
    val style = rememberBookDafStyle(book)
    val letters = rememberDafLetters(style)
    // The book's commentators on its pages: the reader's own, the commentaries pane's the first time (request 92)
    val own = rememberBookDafCommentators(book, commentators, units, tab.openAt ?: tab.lineId)
    val chooser by app.appSettings.flow(BookDafSettings.chooser).collectAsState()
    // The units laid out, by their place in the list: those in view, and one on each side of them
    val laid = remember(book.id) { mutableStateMapOf<Int, LaidUnit>() }
    val listState = rememberLazyListState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (own == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Zayit.colors.accent)
            return@BoxWithConstraints
        }
        // Android: the list of the pages' commentators beside them where the view has the room, else a sheet over them
        val beside = maxWidth >= ChooserBesideWidth
        Row(Modifier.fillMaxSize()) {
            if (chooser && beside) {
                BookDafChooser(book, own, laid, Modifier.width(ChooserWidth).fillMaxHeight().background(Zayit.colors.panel))
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // No commentator chosen for the pages: the text alone, and where to choose them, a hint closed by its ✕ or
                // hidden for good (request 109 of stage 3)
                if (own.shown.isNullOrEmpty()) {
                    HintBanner(
                        HintSettings.bookDafNoCommentators,
                        BOOK_DAF_NO_COMMENTATORS,
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val view = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                    // The daf's zoom, within the view's width unless it was set wider (desktop's shownPageZoom)
                    val zoom by app.prefs.dafZoom.collectAsState()
                    val zoomWide by app.prefs.dafZoomWide.collectAsState()
                    val widths by app.appSettings.pageWidthsFlow.collectAsState()
                    val shownZoom = AppSettings.shownDafZoom(zoom, zoomWide, widths[tabId])
                    // Where the pages follow the view's width, its size is theirs, and they are set again for it
                    val look = BookDafLook(style, rememberWidePage(view, shownZoom, style), own)
                    val setter = rememberUnitSetter(book, commentators, diacritics, letters, look)
                    LaunchedEffect(setter, units) {
                        if (units.isNotEmpty()) {
                            snapshotFlow {
                                listState.layoutInfo.visibleItemsInfo.map { it.index }
                            }.collectLatest { layUnits(it, units, setter, laid) }
                        }
                    }
                    val shown = BookDafShown(book, units, laid, rememberUpdatedState(setter), letters, view, own, commentators)
                    val actions = BookDafActions(onScroll, onPrinted, onAction, onHighlight)
                    BookDafPages(shown, listState, tabId, shownZoom, tab, clicks, find, actions)
                }
            }
        }
        // The pages' style and the list of their commentators, behind two buttons at their corner
        BookDafAdjust(book, Modifier.align(Alignment.TopEnd)) {
            ZIconButton(
                Icons.AutoMirrored.Outlined.ViewList,
                BOOK_DAF_CHOOSER,
                { app.appSettings[BookDafSettings.chooser] = !chooser },
                selected = chooser,
            )
        }
        if (chooser && !beside) {
            ModalBottomSheet(
                onDismissRequest = { app.appSettings[BookDafSettings.chooser] = false },
                sheetState = rememberModalBottomSheetState(),
                containerColor = Zayit.colors.panel,
            ) {
                BookDafChooser(book, own, laid, Modifier.fillMaxHeight(CHOOSER_SHEET_HEIGHT))
            }
        }
    }
}

// How much of the screen the sheet of the pages' commentators takes on a phone
private const val CHOOSER_SHEET_HEIGHT = 0.7f

/**
 * What a book's pages show: its [units], those [laid] out (by the daf's [setter]), in [letters], in a [view]; the
 * reader's commentators for them ([own]), and what a commentator's name asks of the tab ([commentators]).
 */
private class BookDafShown(
    val book: Book,
    val units: List<DafUnit>,
    val laid: Map<Int, LaidUnit>,
    val setter: State<UnitSetter>,
    val letters: DafLetters,
    val view: Size,
    val own: BookDafCommentators,
    val commentators: DafCommentators,
)

/** Android: what the pages tell the reader: where they rest, what the find searches, a selection's actions. */
private class BookDafActions(
    val onScroll: (Long) -> Unit,
    val onPrinted: (DafPrinted?) -> Unit,
    val onAction: (SelectionAction, String, LocatedSelection?) -> Unit,
    val onHighlight: (Color, List<LocatedRange>) -> Unit,
)

/**
 * Lays out those of [units] in view (the list's items [visible]), and one on each side of them, into [laid]. When the
 * pages are set otherwise (a new [setter]), those in view stay as they were until laid out again, so that the list does
 * not run on under units shrunk to their place meanwhile; the others are let go of.
 */
private suspend fun layUnits(
    visible: List<Int>,
    units: List<DafUnit>,
    setter: UnitSetter,
    laid: MutableMap<Int, LaidUnit>,
) {
    val first = visible.minOrNull() ?: 0
    val last = visible.maxOrNull() ?: 0
    val near = (first - 1)..(last + 1)
    laid.keys.filter { it !in near && laid[it]?.setter !== setter }.forEach { laid.remove(it) }
    for (i in ((first..last) + (last + 1) + (first - 1)).filter { it in units.indices && laid[it]?.setter !== setter }) {
        val unit =
            runSuspendCatching { setter.lay(units[i]) }
                .onFailure { Log.w(TAG, "the unit at the line ${units[i].first} could not be laid out", it) }
                .getOrNull() ?: continue
        laid[i] = unit
        // The farthest from it let go of, beyond the units kept
        if (laid.size > KEPT_UNITS) laid.keys.maxByOrNull { abs(it - i) }?.let { laid.remove(it) }
    }
}

/** The pages of a book's daf ([shown]): its units in a list, those laid out as pages, the others in their place meanwhile. */
@Composable
private fun BookDafPages(
    shown: BookDafShown,
    listState: LazyListState,
    tabId: String,
    zoom: Float,
    tab: DafTab,
    clicks: DafClicks,
    find: DafFind,
    actions: BookDafActions,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val book = shown.book
    val units = shown.units
    val laid = shown.laid
    val setter = shown.setter
    // The words a long press selected on a page, one page's at a time (its name and range), and where they are in the
    // library, as the page holding them finds it
    var selection by remember(setter.value) { mutableStateOf<Pair<String, DafRange>?>(null) }
    var located by remember(setter.value) { mutableStateOf<(() -> LocatedSelection?)?>(null) }
    // A line the page selected itself, by a tap: where the finger is, not to be scrolled to
    var clicked by remember { mutableStateOf<Long?>(null) }
    val pageClicks = clicks.noting(onClick = { clicked = it })
    val heads = rememberHeads(shown)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = shown.view.height
        val scale = pagesScale(tabId, zoom, shown.view, setter.value)
        val repository = remember { app.libraryStore.repository() }
        val places =
            BookDafList(listState, units, laid, setter, scale.perPoint, scale.frame, height) { id ->
                runSuspendCatching { textIndexOf(repository, book.id, id) }.getOrNull()
            }
        val current by rememberUpdatedState(places)
        places.latest = { current }
        val kept = remember { PagesPlace() }
        KeepPlaceAtZoom(kept, places)
        FindInCommentators(actions.onPrinted, book.id, shown.own)
        // Android: the list itself, not its state, which this composition writes (read here, it composed all again each frame)
        RevealTabLine(places, tab, units, setter.value, clicked, onRelease = { clicked = null }, onScroll = actions.onScroll)
        // Android: the find's current match in view, a commentator's as the text's (desktop's find bar asks the control)
        LaunchedEffect(find.current) {
            val id = find.current?.first ?: return@LaunchedEffect
            current.bring(id, always = false)
        }
        val look = DafLook(scale.perPoint, shown.letters.gemara, shown.letters.rashi, Zayit.colors.text, Zayit.colors.accent)
        val marks =
            DafMarks(
                marked = if (tab.isTocEntrySelection) emptySet() else tab.selectedLineIds,
                passage = tab.selectedPassage?.targetLineIds.orEmpty(),
                find = find,
            )
        UnitsList(places, scale, zoom, tabId) { page ->
            val name = page.amud.amud
            val pageSelection =
                AmudSelection(
                    range = selection?.takeIf { it.first == name }?.second,
                    onRange = { range -> selection = range?.let { name to it } },
                    onPress = {},
                    onLocated = { located = it },
                )
            BookDafPage(book, page, look, marks, pageSelection, pageClicks, heads)
        }
        // Android: the words a long press selected, in the daf's bar over the page (desktop's Ctrl+C and text menu)
        selection?.let { (name, range) ->
            val page = laid.values.flatMap { it.pages }.firstOrNull { it.amud.amud == name }
            val text = page?.amud?.textOf(range).orEmpty()
            val where = located?.invoke()
            SelectionBar(
                text = text,
                width = maxWidth,
                onCopy = {
                    copyText(app, text)
                    selection = null
                },
                onClose = { selection = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                onAction = { action ->
                    actions.onAction(action, text, where)
                    selection = null
                },
                onHighlight =
                    where?.ranges?.takeIf { it.isNotEmpty() }?.let { ranges ->
                        { color ->
                            actions.onHighlight(color, ranges)
                            selection = null
                        }
                    },
                notable = where?.note != null,
            )
        }
    }
}

/**
 * What the commentators' names on the pages of [shown] do (BookDafHeads): a change of the book's commentators is saved,
 * and sets the pages again; a tap opens the commentator's book at its comment on the page's lines.
 */
@Composable
private fun rememberHeads(shown: BookDafShown): BookDafHeadsState {
    val settings = (LocalContext.current.applicationContext as ZayitApplication).appSettings
    // The name whose letters are being set: kept over the pages, which every change sets again
    var setting by remember(shown.book.id) { mutableStateOf<Pair<Long, String>?>(null) }
    val bookId = shown.book.id
    return BookDafHeadsState(
        own = shown.own,
        hasSide = shown.setter.value.hasSide,
        settings = setting,
        onSettings = { setting = it },
        onOpen = { id, page -> shown.commentators.onOpen(id, page.lines) },
        onChange = { settings.setBookDafCommentators(bookId, it) },
    )
}

/** These clicks with the line each selects told first ([onClick]). */
private fun DafClicks.noting(onClick: (Long) -> Unit) =
    DafClicks(
        onSelectLine = { id, withModifier ->
            onClick(id)
            onSelectLine(id, withModifier)
        },
        onSelectPassage = { id, comments, books ->
            onClick(id)
            onSelectPassage(id, comments, books)
        },
        onFocusComment = onFocusComment,
        onClear = onClear,
    )

/**
 * The list of a book's daf's units ([places]), each laid out as its pages (drawn by [page]) in rows of the [scale]'s
 * columns, a row's first page on the right in a view laid out from the right, as a book lies open; a unit not laid out
 * yet in its place meanwhile. Wider than the view, it scrolls sideways. Android: two fingers zoom the pages from the
 * [zoom] they are shown at, the zoom set when they are lifted, wider than the view's fit kept so (the tab [tabId]'s).
 */
@Composable
private fun UnitsList(
    places: BookDafList,
    scale: PagesScale,
    zoom: Float,
    tabId: String,
    page: @Composable (LaidPage) -> Unit,
) {
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hScroll = remember(scale.columns) { ScrollState(0) }
    val scope = rememberCoroutineScope()
    // Android: a pinch's scale while the fingers move, and where they are
    var pinch by remember { mutableFloatStateOf(1f) }
    var pinchAt by remember { mutableStateOf(Offset.Zero) }
    val currentZoom by rememberUpdatedState(zoom)
    val fits by (LocalContext.current.applicationContext as ZayitApplication).pageFits.fits.collectAsState()
    val currentFitWidth by rememberUpdatedState(fits[tabId]?.width ?: zoom)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = constraints.maxWidth.toFloat()
        Box(
            Modifier
                .fillMaxSize()
                // Android: two fingers zoom the pages, ahead of the list's scroll and the pages' taps (as the daf's)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            if (pressed >= 2) {
                                pinching = true
                                pinch =
                                    (pinch * event.calculateZoom())
                                        .coerceIn(AppPrefs.MIN_DAF_ZOOM / currentZoom, AppPrefs.MAX_DAF_ZOOM / currentZoom)
                                pinchAt = event.calculateCentroid(useCurrent = true)
                            }
                            if (pinching) event.changes.forEach { it.consume() }
                        }
                        if (pinching) {
                            val to = currentZoom * pinch
                            // The point under the fingers kept sideways, as the pages grow or shrink about it
                            val x = if (rtl) viewport - pinchAt.x else pinchAt.x
                            val sideways = ((hScroll.value + x) * pinch - x).toInt()
                            pinch = 1f
                            prefs.setDafZoom(to, wide = to > currentFitWidth + ZOOM_LEVEL_SLACK)
                            scope.launch { hScroll.scrollTo(sideways.coerceAtLeast(0)) }
                        }
                    }
                }.graphicsLayer {
                    scaleX = pinch
                    scaleY = pinch
                    transformOrigin =
                        TransformOrigin(
                            (pinchAt.x / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
                            (pinchAt.y / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f),
                        )
                }.horizontalScroll(hScroll),
        ) {
            LazyColumn(
                state = places.listState,
                modifier = Modifier.width(with(density) { scale.contentWidth.toDp() }).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(places.units, key = { _, unit -> unit.first }) { index, _ ->
                    val unit = places.laid[index]
                    if (unit == null) {
                        Box(Modifier.fillMaxWidth().height(LoadingHeight), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Zayit.colors.accent)
                        }
                    } else {
                        UnitRows(index, unit, places, scale.columns, page)
                    }
                }
            }
        }
    }
}

/** How far beyond the view a unit's rows of pages are composed, on each side: a part of the view's height. */
private const val ROWS_AHEAD = 0.5f

/**
 * A unit laid out, in its item [index] of the list ([places]): an item as tall as all its rows of pages (of [columns]),
 * of which those in the view or near it alone are composed, each where the rows above it leave it. A chapter with many
 * commentators is hundreds of pages: composed and measured together they held the window, and the memory until the app
 * was let go of (the testers' build of 2026-11-23, Bereshit 1 with all its commentators checked).
 */
@Composable
private fun UnitRows(
    index: Int,
    unit: LaidUnit,
    places: BookDafList,
    columns: Int,
    page: @Composable (LaidPage) -> Unit,
) {
    val frame = places.frame
    val rows = remember(unit, columns) { unit.rows(columns) }
    val tops = remember(unit, places.perPoint, frame.head, frame.gap, columns) { unit.rowTops(places.perPoint, frame) }
    val listState = places.listState
    val view = places.viewportHeight
    val shown by remember(index, tops, listState, view) {
        derivedStateOf {
            val top = listState.topIn(index, tops.last() - view)
            rowsIn(tops, top - view * ROWS_AHEAD, top + view * (1 + ROWS_AHEAD))
        }
    }
    Layout(
        content = {
            for (row in shown) {
                key(row) { Row(Modifier.layoutId(row)) { for (laidPage in rows[row]) page(laidPage) } }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val placeables = measurables.map { (it.layoutId as Int) to it.measure(Constraints()) }
        layout(constraints.maxWidth, tops.last().roundToInt()) {
            for ((row, placeable) in placeables) {
                placeable.placeRelative((constraints.maxWidth - placeable.width) / 2, tops[row].roundToInt())
            }
        }
    }
}

// The pixels down the list's item [index] at the view's top: where the list has it, or is about to (a jump into it);
// an item not in view yet as it comes into it, from its top below the view, from its end ([last]) above it
private fun LazyListState.topIn(
    index: Int,
    last: Float,
): Float {
    if (index == firstVisibleItemIndex) return firstVisibleItemScrollOffset.toFloat()
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    return when {
        item != null -> -item.offset.toFloat()
        index < firstVisibleItemIndex -> last
        else -> 0f
    }
}

/**
 * A page of a book's daf: its running head, then its text and commentaries, tied to the library, with the rules between
 * its parts, and its commentators' names, each acting over where it is printed (BookDafHeads).
 */
@Composable
private fun BookDafPage(
    book: Book,
    page: LaidPage,
    look: DafLook,
    marks: DafMarks,
    selection: AmudSelection,
    clicks: DafClicks,
    heads: BookDafHeadsState,
    modifier: Modifier = Modifier,
) {
    val rule = Zayit.colors.divider
    // Laid out as it comes near the view, off the UI thread, as a tractate's amud is: its place meanwhile is its size
    val layout by produceState(page.layoutIfLaid, page) {
        value = page.layoutIfLaid ?: withContext(Dispatchers.Default) { page.layout() }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(BookDafHead), contentAlignment = Alignment.BottomCenter) {
            Text(
                if (page.isContinued) BOOK_DAF_CONTINUED.format(page.head) else page.head,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = Zayit.colors.textSecondary,
            )
        }
        Box(Modifier.padding(horizontal = BookDafPadding).padding(bottom = BookDafGap)) {
            LinkedAmud(
                book = book,
                amud = page.amud,
                // (the page's own: a unit set otherwise gives this place another page before its layout comes)
                layout = layout?.takeIf { it.amud === page.amud },
                look = look,
                marks = marks,
                selection = selection,
                clicks = clicks,
                modifier =
                    Modifier.drawBehind {
                        // The page's own coordinates, left to right, whatever the view's direction
                        for (r in page.rules) {
                            drawLine(rule, Offset(r.x0, r.y0) * look.perPoint, Offset(r.x1, r.y1) * look.perPoint, strokeWidth = density)
                        }
                    },
                passages = page.passages,
            )
            // Its commentators' names, each over where it is printed: a tap, a long press (requests 91 and 93)
            BookDafHeads(page, look.perPoint, heads, Modifier.matchParentSize())
        }
    }
}

/**
 * A book's daf's list as it is now: its [units], those [laid] out (by the daf's [setter], or by the one before it while
 * they are laid out again), its scale ([perPoint] pixels a point) and its pages' [frame]; the index of a line of the
 * book, or of the line a comment shown is on ([indexOf], null for another's).
 */
private class BookDafList(
    val listState: LazyListState,
    val units: List<DafUnit>,
    val laid: Map<Int, LaidUnit>,
    val setter: State<UnitSetter>,
    val perPoint: Float,
    val frame: PageFrame,
    val viewportHeight: Float,
    val indexOf: suspend (Long) -> Int?,
) {
    /** The list of the pages as they are shown now: this one until its composable makes another. */
    var latest: () -> BookDafList = { this }

    /** The unit a library line is on: a line of the book's by its index, a comment's among the units laid out. */
    suspend fun unitOf(id: Long): Int? {
        laid.entries.firstOrNull { (_, unit) -> unit.pages.any { id in it.tops } }?.let { return it.key }
        val index = indexOf(id) ?: return null
        return units.indexOfFirst { index >= it.first && index < it.end }.takeIf { it >= 0 }
    }

    // The unit [index] laid out as the pages are set now (the map of those laid out is the one the list keeps, filled as
    // the unit is laid out): not in view, brought there to be laid out; in view, as it was until laid out again
    private suspend fun laidAt(index: Int): LaidUnit? =
        laid[index]?.takeIf { it.setter === setter.value } ?: run {
            if (index !in laid) listState.scrollToItem(index)
            withTimeoutOrNull(LAY_WAIT_MS) {
                snapshotFlow { laid[index]?.takeIf { it.setter === setter.value } }.filterNotNull().first()
            }
        }

    /**
     * Brings the library line [id] into view, a page at a time (request 101 of stage 3: "בתצוגת ספר המעבר על ידי המקשים
     * יהיה עמוד - עמוד... כאשר הקטע הבא בעמוד הבא יהיה מעבר שלם"): on another row of pages than the one at the view's
     * top, or out of view, the view goes to where it rests down the line's row with the line in it (its top, with its
     * head; down a row taller than the view, a view at a time: [restsOf]). In view on the row at the view's top, the view
     * stays where it is, unless [always]. On the pages as they are once it is there: set again or at another scale
     * meanwhile, the line is brought there again on those ([latest]).
     */
    suspend fun bring(
        id: Long,
        always: Boolean,
    ) {
        var list = this
        var force = always
        while (!list.reveal(id, force)) {
            list = latest()
            force = true
        }
    }

    // The line [id] brought into view on this list's pages ([bring]); false when they are no longer the pages shown
    private suspend fun reveal(
        id: Long,
        always: Boolean,
    ): Boolean {
        val index = unitOf(id) ?: return true
        val unit = laidAt(index) ?: return true
        if (!isCurrent(unit)) return false
        val y = unit.offsetOf(id, perPoint, frame) ?: return true
        val row = unit.rowAt(y, perPoint, frame)
        if (!always && isShown(index, y) && rowAtTop() == index to row) return true
        return goTo(index, unit, restFor(unit.rests(row, viewportHeight, perPoint, frame), y, viewportHeight, frame.head))
    }

    // The unit at the view's top and its row of pages there; none while that unit is not laid out
    private fun rowAtTop(): Pair<Int, Int>? {
        val index = listState.firstVisibleItemIndex
        val unit = laid[index] ?: return null
        return index to unit.rowAt(listState.firstVisibleItemScrollOffset.toFloat(), perPoint, frame)
    }

    // Whether [unit]'s pages are the ones shown, as this list has them: not set again since, nor at another scale or in
    // another view. A list is made anew with each of these; what goes on over frames (a wait for a unit to be laid out)
    // may be at an old one, whose places are no places of the pages shown
    private fun isCurrent(unit: LaidUnit): Boolean {
        val now = latest()
        val asShown = now.perPoint == perPoint && now.frame.columns == frame.columns && now.viewportHeight == viewportHeight
        return asShown && setter.value === unit.setter
    }

    // The view [at] pixels down the item of the unit [index], once the list has measured it as [unit] laid out: in a
    // frame to come for a unit just laid out, and an offset into it before then would run on through the places of the
    // units after it. False, the view where it was, when the pages are no longer as this list has them
    private suspend fun goTo(
        index: Int,
        unit: LaidUnit,
        at: Float,
    ): Boolean {
        if (!isMeasured(index, unit)) {
            listState.scrollToItem(index)
            withTimeoutOrNull(LAY_WAIT_MS) { snapshotFlow { isMeasured(index, unit) || !isCurrent(unit) }.first { it } }
        }
        if (!isCurrent(unit)) return false
        listState.scrollToItem(index, at.toInt().coerceAtLeast(0))
        return true
    }

    /** Whether the list has measured the item of the unit [index] as [unit] laid out: its height, give or take a pixel a page. */
    fun isMeasured(
        index: Int,
        unit: LaidUnit,
    ): Boolean {
        val size =
            listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == index }
                ?.size ?: return false
        return abs(size - unit.height(perPoint, frame)) <= unit.pages.size + 2
    }

    /** Whether [y] pixels down the item of the unit [index] is in view. */
    fun isShown(
        index: Int,
        y: Float,
    ): Boolean {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
        return item.offset + y >= 0 && item.offset + y + frame.head <= listState.layoutInfo.viewportEndOffset
    }

    /** The text line read at the view's top. */
    fun topLine(): Long? {
        val index = listState.firstVisibleItemIndex
        val unit = laid[index] ?: return null
        val (page, points) = unit.placeAt(listState.firstVisibleItemScrollOffset.toFloat(), perPoint, frame)
        return unit.textAt(page, points)
    }
}

/**
 * The place the pages were last shown at, at their scale ([perPoint], pixels a point; 0 before they were): the list's
 * item, its page and the points down it, and the pixels the list was moved to for them (desktop's DafControl.scale).
 */
private class PagesPlace {
    var perPoint = 0f
    var index = -1
    var page = 0
    var points = 0f
    var offset = -1
}

/** The same place at the view's top when the pages' scale changes (the zoom, the view's width): the list keeps pixels. */
@Composable
private fun KeepPlaceAtZoom(
    shown: PagesPlace,
    places: BookDafList,
) {
    SideEffect {
        val from = shown.perPoint
        shown.perPoint = places.perPoint
        if (from == 0f || from == places.perPoint) return@SideEffect
        val listState = places.listState
        val index = listState.firstVisibleItemIndex
        val unit = places.laid[index] ?: return@SideEffect
        val offset = listState.firstVisibleItemScrollOffset
        // A zoom's frames do not add up each one's rounding: the place kept is the one the last frame was moved to
        val (page, points) =
            if (index == shown.index &&
                offset == shown.offset
            ) {
                shown.page to shown.points
            } else {
                unit.placeAt(offset.toFloat(), from, places.frame)
            }
        shown.index = index
        shown.page = page
        shown.points = points
        shown.offset = unit.offset(page, points, places.perPoint, places.frame).toInt()
        listState.requestScrollToItem(index, shown.offset)
    }
}

/**
 * The tab's line in view: once the units are known, then whenever it changes or the tab asks. At first the place the
 * tab was at (the text's top line, or the daf's own when it was last shown), the selection where it is; not a line the
 * page selected itself by a tap ([clicked], let go of with [onRelease]). When the pages are set again ([setter]: a
 * check in the list of their commentators, the book's default commentators as it opens), the line read at the top stays
 * in view. Each time on its page from the page's top, a page at a time (BookDafList's bring). Once there, the daf's place
 * is told to [onScroll] whenever it rests, for the tab to come back to it.
 */
@Suppress("ComposeUnstableCollections") // as BookDafPages
@Composable
private fun RevealTabLine(
    places: BookDafList,
    tab: DafTab,
    units: List<DafUnit>,
    setter: UnitSetter,
    clicked: Long?,
    onRelease: () -> Unit,
    onScroll: (Long) -> Unit,
) {
    val current by rememberUpdatedState(places)
    val currentClicked by rememberUpdatedState(clicked)
    val currentOnRelease by rememberUpdatedState(onRelease)
    var revealed by remember(units) { mutableStateOf(false) }
    // The line read at the top, once the daf is where the tab was: none before, which would be the book's start
    val top = remember(units) { arrayOf<Long?>(null) }
    LaunchedEffect(tab.lineId, tab.scrollToLineTimestamp, units) {
        if (units.isEmpty()) return@LaunchedEffect
        val opening = tab.openAt?.takeIf { !revealed && it > 0 }
        // Back from the text, which was not scrolled: the daf is where it was left (Android: the line it reads at its top)
        val id = (opening ?: tab.lineId)?.takeIf { it > 0 && !(opening != null && it == current.topLine()) }
        when {
            id == null -> Unit
            id == currentClicked && revealed -> currentOnRelease()
            else -> current.bring(id, always = !revealed)
        }
        revealed = true
        top[0] = current.topLine() ?: id
    }
    LaunchedEffect(setter) {
        val at = top[0]
        if (at != null && revealed) current.bring(at, always = true)
    }
    // Not before: a place told while the daf still goes to the tab's would become the tab's
    val currentOnScroll by rememberUpdatedState(onScroll)
    LaunchedEffect(units) {
        snapshotFlow { current.listState.isScrollInProgress to revealed }
            .filter { (scrolling, placed) -> placed && !scrolling }
            .collect {
                withFrameNanos { }
                current.topLine()?.let {
                    top[0] = it
                    currentOnScroll(it)
                }
            }
    }
}

private const val TAG = "BookDaf"

// Desktop's strings (book_daf_no_commentators, book_daf_continued)
private const val BOOK_DAF_NO_COMMENTATORS =
    "לא נבחרו מפרשים לעמודים של הספר הזה. פתחו את רשימת המפרשים, בכפתור שבפינת העמודים, וסמנו בה את המפרשים שיוצגו עם הטקסט."
private const val BOOK_DAF_CONTINUED = DesktopStrings.bookDafContinued

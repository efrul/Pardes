// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfBookReader.kt and PdfBookView.kt
// (requests 28, 45, 47 and 48 of its stages 2 and 3), same package, word for word in what it ports: the book read where
// it was left, its place kept as it is read ([TellPlace]), its pages one under the other or two side by side at the
// daf's zoom (PageFit), told to its contents and gone to from there, its find over them, the page in view said in its
// bar, the file missing, damaged or removed said so. Android: a screen of its own for a book tab (ZayitApp), where
// desktop's is the reading screen with its panes and end bar: its bar holds the zoom, the fit, the two pages, the
// original colours, the contents and the find; the contents a pane at its start on a tablet and over the pages on a
// phone; a pinch zooms the pages as a picture and sets the zoom when the fingers are lifted (desktop's at each step);
// the screen kept on as the reader keeps it; no keys. Its strings are desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.reader.FIND_RESULTS_PANE
import io.github.kdroidfilter.seforimapp.android.ui.reader.FindBar
import io.github.kdroidfilter.seforimapp.android.ui.reader.FindState
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneHeader
import io.github.kdroidfilter.seforimapp.android.ui.reader.TocSearchButton
import io.github.kdroidfilter.seforimapp.android.ui.shell.LocalTabSession
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.tools.KeepScreenOn
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.icons.ColorMode
import io.github.kdroidfilter.seforimapp.icons.PageSpread
import io.github.kdroidfilter.seforimapp.icons.TableOfContents
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import kotlin.time.Duration.Companion.milliseconds

/**
 * The PDF book of the book id [bookId] in the tab [tabId]: its pages ([PdfBookView]) where it was last read, its place
 * kept as it is read; a word when it was taken out of the user's books. On a phone under [topBar], its title the book's
 * ([onTitle] tells it to the tab).
 */
@Composable
fun PdfBookScreen(
    tabId: String,
    bookId: Long,
    wide: Boolean,
    onTitle: (String) -> Unit,
    topBar: @Composable (title: String, subtitle: String?, leading: (@Composable () -> Unit)?, extra: (@Composable () -> Unit)?) -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val store = app.pdfBookStore
    val pdfId = pdfIdOf(bookId) ?: return
    var book by remember(pdfId) { mutableStateOf<PdfBook?>(null) }
    var read by remember(pdfId) { mutableStateOf(false) }
    LaunchedEffect(pdfId) {
        book = store.book(pdfId)
        read = true
    }
    val current = book
    LaunchedEffect(current?.title) { current?.title?.let(onTitle) }
    // Android: on a phone the page in view is said under the title, the bar left to its buttons
    var shown by remember(pdfId) { mutableStateOf<Pair<Int, Int>?>(null) }
    Column(Modifier.fillMaxSize().background(Zayit.colors.ground)) {
        if (!wide) topBar(current?.title.orEmpty(), shown?.let { (page, pages) -> PDF_BOOK_PAGE_OF.format(page + 1, pages) }, null, null)
        when {
            !read -> Box(Modifier.fillMaxSize())
            current == null -> Said(PDF_BOOK_REMOVED)
            else ->
                PdfBookView(
                    tabId,
                    bookId,
                    current,
                    wide,
                    onPages = { page, pages -> shown = (page to pages).takeIf { pages > 0 } },
                ) { place ->
                    book = current.copy(place = place)
                    store.keepPlace(pdfId, place)
                }
        }
    }
}

// A word in the pages' place: the book removed, its file missing or not opened
@Composable
private fun Said(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, Modifier.padding(16.dp), color = Zayit.colors.textSecondary, fontSize = 15.sp)
    }
}

/**
 * The PDF [book], its pages one under the other, or two side by side as a book open, at the daf's zoom (the bar's
 * buttons and a pinch), in the dark theme in its colours unless their original colours are asked; its contents and its
 * find, each opened from the bar. It opens at the book's place, and tells its place to [onPlace] once it rests there,
 * and as it leaves.
 */
@Composable
private fun PdfBookView(
    tabId: String,
    bookId: Long,
    book: PdfBook,
    wide: Boolean,
    onPages: (page: Int, pages: Int) -> Unit,
    onPlace: (PdfPlace) -> Unit,
) {
    val context = LocalContext.current
    val prefs = (context.applicationContext as ZayitApplication).prefs
    var reader by remember(book.uri) { mutableStateOf<PdfiumReader?>(null) }
    var failure by remember(book.uri) { mutableStateOf<String?>(null) }
    var missing by remember(book.uri) { mutableStateOf(false) }
    // The file held while the book is shown, let go as it leaves (desktop: only the tab in view holds its file)
    DisposableEffect(book.uri) {
        val opening =
            Pdfium.scope.launch {
                runCatching { PdfiumReader.open(context, book.uri) }
                    .onSuccess { reader = it }
                    .onFailure { e ->
                        if (e is FileNotFoundException || e is SecurityException) {
                            missing = true
                        } else {
                            failure = e.message ?: e::class.simpleName
                        }
                    }
            }
        onDispose {
            opening.cancel()
            reader?.let { opened -> Pdfium.scope.launch { opened.close() } }
        }
    }
    KeepScreenOn()
    val dafZoom = rememberDafZoom(tabId, shown = true)
    val spreads by prefs.pageSpreads.collectAsState()
    val colors = rememberPageColors()
    val original by prefs.pageColorsOriginal.collectAsState()
    // At the page read at the top, kept as it scrolls: the rows changed (a page each, or two), a new list opens there
    val top = remember(book.uri) { Top(book.place.page, book.place.offset) }
    val listState = remember(book.uri, spreads) { LazyListState(rowOf(top.page, spreads), top.offset).also { top.offset = 0 } }
    val opened = reader
    val pages = opened?.pageCount ?: 0
    TellPlace(listState, spreads, { prefs.dafZoom.value }, onTop = { top.page = it }, onPlace = onPlace)
    var contentsShown by rememberSaveable { mutableStateOf(false) }
    var contentsSearch by rememberSaveable { mutableStateOf(false) }
    var findOpen by rememberSaveable { mutableStateOf(false) }
    var findQuery by rememberSaveable { mutableStateOf("") }
    var findFocus by remember { mutableIntStateOf(0) }
    var resultsShown by rememberSaveable { mutableStateOf(false) }
    // The find bar's height with its margins, under which a phone's pane starts
    var findBarHeight by remember { mutableIntStateOf(0) }
    val find = remember(opened) { PdfFind() }
    val outline by produceState(emptyList<PdfOutlineEntry>(), opened) { value = opened?.outline().orEmpty() }
    val scope = rememberCoroutineScope()
    val currentSpreads by rememberUpdatedState(spreads)
    LaunchedEffect(opened, findQuery, findOpen) {
        if (!findOpen || opened == null) return@LaunchedEffect
        delay(FIND_WAIT)
        find.run(opened.pageCount, findQuery) { opened.chars(it) }
    }
    // The title bar's magnifier and Ctrl+F open the book's find, as a book's (desktop's Ctrl+F over a PDF book)
    val session = LocalTabSession.current
    LaunchedEffect(session) {
        session?.findRequests?.collect {
            findOpen = true
            findFocus++
        }
    }

    // A match brought into view: its page's row, the match a third of the view down, as a book's find puts it in sight
    suspend fun reveal(match: PdfMatch) {
        val row = rowOf(match.page, currentSpreads)
        listState.scrollToItem(row)
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == row } ?: return
        val down = item.size * (match.boxes.firstOrNull()?.top ?: 0f)
        listState.scrollBy(down - listState.layoutInfo.viewportSize.height / REVEAL_THIRD)
    }

    val goTo = { page: Int ->
        scope.launch { listState.scrollToItem(rowOf(page.coerceIn(0, (pages - 1).coerceAtLeast(0)), currentSpreads)) }
        if (!wide) contentsShown = false
    }
    // Android: the system's back closes what is open over the pages first
    BackHandler(enabled = !wide && (contentsShown || resultsShown && findOpen)) {
        if (contentsShown) contentsShown = false else resultsShown = false
    }
    val page = firstPageOf(listState.firstVisibleItemIndex, spreads)
    LaunchedEffect(page, pages) { onPages(page, pages) }
    Column(Modifier.fillMaxSize()) {
        PdfBar(
            pages = pages,
            page = page,
            wide = wide,
            dafZoom = dafZoom,
            original = original.takeIf { Zayit.colors.isDark },
            onOriginal = { prefs.setPageColorsOriginal(!original) },
            contentsShown = contentsShown,
            onContents = { contentsShown = !contentsShown },
            findOpen = findOpen,
            onFind = {
                findOpen = true
                findFocus++
            },
        )
        HorizontalDivider(color = Zayit.colors.divider)
        when {
            missing -> Said(PDF_BOOK_MISSING.format(book.uri.lastPathSegment.orEmpty()))
            failure != null -> Said(PDF_BOOK_FAILED.format(failure))
            opened == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Zayit.colors.accent) }
            else ->
                Row(Modifier.fillMaxSize()) {
                    val side: (@Composable (Modifier) -> Unit)? =
                        when {
                            findOpen && resultsShown -> { mod ->
                                // A match tapped is gone to; on a phone the pane over the pages hides then, as the contents do
                                val pick: (Int) -> Unit = { i ->
                                    find.select(i)?.let { scope.launch { reveal(it) } }
                                    if (!wide) resultsShown = false
                                }
                                PdfFindResults(find.listing(findQuery), outline, pick, mod) { search ->
                                    PaneHeader(FIND_RESULTS_PANE, { resultsShown = false }) { search() }
                                }
                            }
                            contentsShown -> { mod ->
                                // Under the header of the reader's contents pane: its title, its search's button and its close
                                Column(mod) {
                                    PaneHeader(PDF_CONTENTS, { contentsShown = false }) {
                                        TocSearchButton(contentsSearch) { contentsSearch = !contentsSearch }
                                    }
                                    PdfContents(
                                        bookId = bookId,
                                        outline = outline,
                                        pages = pages,
                                        page = top.page,
                                        goTo = goTo,
                                        searching = contentsSearch,
                                        onCloseSearch = { contentsSearch = false },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            else -> null
                        }
                    if (wide && side != null) {
                        side(Modifier.width(SIDE_PANE_WIDTH).fillMaxHeight().background(Zayit.colors.panel))
                        VerticalDivider(color = Zayit.colors.divider)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        PdfPages(opened, listState, spreads, tabId, colors, if (findOpen) find.marks else emptyMap(), prefs)
                        // On a phone the pane starts under the find bar, which is drawn over the pages
                        val underBar = if (findOpen) with(LocalDensity.current) { findBarHeight.toDp() } else 0.dp
                        if (!wide && side != null) side(Modifier.fillMaxSize().background(Zayit.colors.panel).padding(top = underBar))
                        if (findOpen) {
                            val (lines, at) = find.asLines() ?: (null to null)
                            FindBar(
                                find =
                                    FindState(
                                        open = true,
                                        query = findQuery,
                                        results = lines,
                                        resultsQuery = if (find.query == findQuery && lines != null) findQuery else "",
                                        current = at,
                                        focusRequest = findFocus,
                                    ),
                                onQuery = { findQuery = it },
                                onPrevious = { find.step(forward = false)?.let { scope.launch { reveal(it) } } },
                                onNext = { find.step(forward = true)?.let { scope.launch { reveal(it) } } },
                                onClose = {
                                    findOpen = false
                                    resultsShown = false
                                },
                                compact = !wide,
                                modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { findBarHeight = it.height }.padding(8.dp),
                                resultsShown = resultsShown,
                                onToggleResults = { resultsShown = !resultsShown },
                            )
                        }
                    }
                }
        }
    }
}

/**
 * The bar over the pages: on a tablet ([wide]) the page in view of [pages], the zoom's buttons, the fit, the two pages,
 * the original colours in the dark theme ([original] not null), the contents and the find; on a phone (the page said
 * under the title) the contents and the find, the others in its menu.
 */
@Composable
private fun PdfBar(
    pages: Int,
    page: Int,
    wide: Boolean,
    dafZoom: DafZoom?,
    original: Boolean?,
    onOriginal: () -> Unit,
    contentsShown: Boolean,
    onContents: () -> Unit,
    findOpen: Boolean,
    onFind: () -> Unit,
) {
    val c = Zayit.colors
    Row(Modifier.fillMaxWidth().background(c.panel).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (pages > 0 && wide) PDF_BOOK_PAGE_OF.format(page + 1, pages) else "",
            color = c.textSecondary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        if (wide && dafZoom != null) {
            val tint = { can: Boolean -> if (can) c.text else c.textDisabled }
            ZIconButton(Icons.Outlined.ZoomOut, PDF_BOOK_ZOOM_OUT, dafZoom::zoomOut, tint = tint(dafZoom.canZoomOut))
            ZIconButton(Icons.Outlined.ZoomIn, PDF_BOOK_ZOOM_IN, dafZoom::zoomIn, tint = tint(dafZoom.canZoomIn))
            ZIconButton(dafZoom.fitIcon, dafZoom.fitTooltip, dafZoom::nextFit, selected = dafZoom.atFit)
            ZIconButton(PageSpread, PAGE_SPREADS, dafZoom::toggleSpreads, selected = dafZoom.spreads)
            if (original != null) ZIconButton(ColorMode, PAGE_COLORS_ORIGINAL, onOriginal, selected = original)
        }
        ZIconButton(TableOfContents, PDF_CONTENTS, onContents, selected = contentsShown)
        ZIconButton(Icons.Outlined.FindInPage, PDF_FIND, onFind, selected = findOpen)
        if (!wide && dafZoom != null) {
            var menu by remember { mutableStateOf(false) }
            Box {
                ZIconButton(Icons.Outlined.MoreVert, PDF_MORE, { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        { Text(PDF_BOOK_ZOOM_IN) },
                        { dafZoom.zoomIn() },
                        leadingIcon = { Icon(Icons.Outlined.ZoomIn, null) },
                        enabled = dafZoom.canZoomIn,
                    )
                    DropdownMenuItem(
                        { Text(PDF_BOOK_ZOOM_OUT) },
                        { dafZoom.zoomOut() },
                        leadingIcon = { Icon(Icons.Outlined.ZoomOut, null) },
                        enabled = dafZoom.canZoomOut,
                    )
                    DropdownMenuItem({ Text(dafZoom.fitTooltip) }, {
                        dafZoom.nextFit()
                        menu = false
                    }, leadingIcon = { Icon(dafZoom.nextFitIcon, null) })
                    DropdownMenuItem({ Text(PAGE_SPREADS) }, {
                        dafZoom.toggleSpreads()
                        menu = false
                    }, leadingIcon = { Icon(PageSpread, null, tint = if (dafZoom.spreads) c.accent else c.text) })
                    if (original != null) {
                        DropdownMenuItem({ Text(PAGE_COLORS_ORIGINAL) }, {
                            onOriginal()
                            menu = false
                        }, leadingIcon = { Icon(ColorMode, null, tint = if (original) c.accent else c.text) })
                    }
                }
            }
        }
    }
}

/**
 * The pages one under the other, or two side by side with [spreads], as wide as the daf's zoom says (two, half of it
 * each; a size, whatever the view's width), centered and scrolled sideways past it, their fit told for the tab
 * [tabId]. A pinch zooms them as a picture while the fingers move, about the point between them, and sets the zoom
 * when they are lifted. The pages [count] from the file's page [first], each under its [title] when one is given (a
 * tractate's scan, DafScanView).
 */
@Composable
internal fun PdfPages(
    reader: PdfiumReader,
    listState: LazyListState,
    spreads: Boolean,
    tabId: String,
    colors: androidx.compose.ui.graphics.ColorFilter?,
    marks: Map<Int, List<PageMark>>,
    prefs: AppPrefs,
    title: ((page: Int) -> String)? = null,
    first: Int = 0,
    count: Int = reader.pageCount,
) {
    val zoom by prefs.dafZoom.collectAsState()
    val wideZoom by prefs.dafZoomWide.collectAsState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    var pinch by remember { mutableFloatStateOf(1f) }
    var pinchAt by remember { mutableStateOf(Offset.Zero) }
    // A page's height over its width, for a whole page in the view (request 63 of stage 3)
    val aspect = reader.pageSize(first)?.let { (width, height) -> height / width }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val share = if (spreads) spreadPageWidth(maxWidth) else maxWidth
        val columns = if (spreads) 2 else 1
        val titled = if (title != null) PAGE_TITLE_HEIGHT else 0.dp
        val fit = pageFit(share.value, maxHeight.value, aspect, columns, around = (titled + PAGE_GAP * 2).value)
        TellPageFit(tabId, fit)
        val shownZoom = AppSettings.shownDafZoom(zoom, wideZoom, fit.width)
        val pageWidth = pageWidthAt(shownZoom, columns).dp
        val rowWidth = if (spreads) pageWidth * 2 + PAGE_GAP else pageWidth
        val listWidth = max(maxWidth, rowWidth)
        val viewport = constraints.maxWidth.toFloat()
        val currentShownZoom by rememberUpdatedState(shownZoom)
        val currentFitWidth by rememberUpdatedState(fit.width)
        // The same place of the page at the view's top when its scale changes: the list keeps its pixels, another place then
        val scale = remember { PageScale() }
        SideEffect {
            val from = scale.width
            scale.width = pageWidth.value
            if (from == 0f || from == pageWidth.value) return@SideEffect
            val offset = listState.firstVisibleItemScrollOffset * pageWidth.value / from
            listState.requestScrollToItem(listState.firstVisibleItemIndex, offset.toInt())
        }
        val hScroll = remember(columns) { ScrollState(0) }
        Box(
            Modifier
                .fillMaxSize()
                // Two fingers zoom the pages, ahead of the list's scroll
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
                                pinch = (pinch * event.calculateZoom()).coerceIn(
                                    AppPrefs.MIN_DAF_ZOOM / currentShownZoom,
                                    AppPrefs.MAX_DAF_ZOOM / currentShownZoom,
                                )
                                pinchAt = event.calculateCentroid(useCurrent = true)
                            }
                            if (pinching) event.changes.forEach { it.consume() }
                        }
                        if (pinching) {
                            val to = currentShownZoom * pinch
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
            PdfPageList(reader, listState, pageWidth, listWidth, spreads, colors, marks, title = title, first = first, count = count)
        }
    }
}

// The pages' width last shown, in dp (0 before), for the place kept as it changes
private class PageScale(
    var width: Float = 0f,
)

/**
 * The place told to [onPlace] once the pages rest there ([PLACE_DEBOUNCE]) after a move, with the [zoom] then, and as
 * the view leaves, when it moved since: the first page read in the row at the top ([spreads]), told to [onTop] at once.
 */
@OptIn(FlowPreview::class)
@Composable
private fun TellPlace(
    listState: LazyListState,
    spreads: Boolean,
    zoom: () -> Float,
    onTop: (page: Int) -> Unit,
    onPlace: (PdfPlace) -> Unit,
) {
    val currentOnPlace by rememberUpdatedState(onPlace)
    val currentOnTop by rememberUpdatedState(onTop)
    val currentZoom by rememberUpdatedState(zoom)
    val told = remember { Told() }

    fun placeNow() = PdfPlace(firstPageOf(listState.firstVisibleItemIndex, spreads), listState.firstVisibleItemScrollOffset, currentZoom())

    fun tell(place: PdfPlace) {
        told.place = place
        currentOnPlace(place)
    }
    LaunchedEffect(listState) {
        told.place = placeNow()
        snapshotFlow { placeNow() }
            .distinctUntilChanged()
            .onEach { currentOnTop(it.page) }
            .drop(1)
            .debounce(PLACE_DEBOUNCE)
            .collect { tell(it) }
    }
    DisposableEffect(listState) {
        onDispose { placeNow().takeIf { it != told.place }?.let(::tell) }
    }
}

// The place last told, so that leaving tells a newer one only
private class Told(
    var place: PdfPlace? = null,
)

// The page read at the top, and the pixels the first list opens above it (a new list for other rows opens at its top)
private class Top(
    var page: Int,
    var offset: Int,
)

private val PLACE_DEBOUNCE = 400.milliseconds

// Android: the find runs once the typing pauses
private val FIND_WAIT = 250.milliseconds

// A match revealed a third of the view down, as a book's find puts its match in sight
private const val REVEAL_THIRD = 3

// Android: the side pane of a tablet, the contents or the find's results
private val SIDE_PANE_WIDTH = 300.dp

// Desktop's strings (pdf_book_*); the reader's own for the contents, the find and the menu
internal const val PDF_BOOK_PAGE_OF = DesktopStrings.pdfBookPageOf
private const val PDF_BOOK_MISSING = DesktopStrings.pdfBookMissing
private const val PDF_BOOK_FAILED = DesktopStrings.pdfBookFailed
private const val PDF_BOOK_REMOVED = DesktopStrings.pdfBookRemoved
private const val PDF_BOOK_ZOOM_IN = DesktopStrings.pdfBookZoomIn
private const val PDF_BOOK_ZOOM_OUT = DesktopStrings.pdfBookZoomOut
private const val PDF_CONTENTS = DesktopStrings.tableOfContents
private const val PDF_FIND = DesktopStrings.searchInPageTooltip
private const val PDF_MORE = "אפשרויות נוספות"

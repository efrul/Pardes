// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafView.kt (ebec8cf1 and on),
// same package and names for what it ports: a Talmud tractate's Vilna page (צורת הדף) in the reader's place of the text,
// its amudim one below the other, or two side by side as a Gemara open (DafSpreads), at the daf's zoom (a size: PageFit),
// each set by desktop's layoutAmud and drawn tied to the library (LinkedAmud): the tab's selection marked with the
// comments on it, a tap on a Gemara word selecting its segment, or the passage a dibbur quotes, and a tap on a comment
// selecting it on its segment, as desktop's click does; a long press selecting words, copied from a bar over the page.
// It opens where the text was, tells where it is for the text to open there, and keeps its place when its zoom or its
// spreads change. A commentary's tab opens it at its comment, selected (DafFocusRequests), and the comment a tap selects
// is told to the tab, whose button opens its commentary there. The find marks its matches on it, Rashi's and Tosafot's
// as the Gemara's, and the current one is brought into view (DafFindComments). A tractate's layout is downloaded or
// imported in place while it is missing, and a newer one offered on the page (desktop's DafUpdate.kt). [isBavli],
// [amudOf], [amudIndex], [amudTitle], [firstLines], [DafFind], [revealSpan] and [baseOf] are desktop's word for word.
// Android: a pinch zooms the page as a picture while the fingers move, and sets the zoom when they are lifted (desktop
// sets it at each step of a touchpad's pinch); no keys (desktop's page up and down, its arrows stepping through a
// commentary's comments); desktop's text menu on a long press's selection is a bar over the page, as the text's on
// Android: its copy, its highlight and its note, the rest of the menu's items and the reviews' actions in its menu
// ([asShown] and [reviewColors] word for word), all on the lines the selection is located in (locate); no copy
// without nikud, which the print's words have not. A book's own pages are not ported yet (a tractate's scan is
// DafScanView).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.R
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.DictionaryLookup
import io.github.kdroidfilter.seforimapp.android.ui.reader.Eraser
import io.github.kdroidfilter.seforimapp.android.ui.reader.HighlightPalette
import io.github.kdroidfilter.seforimapp.android.ui.reader.Highlighter
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectionAction
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectedPassage
import io.github.kdroidfilter.seforimapp.android.ui.reader.dictionaryLit
import io.github.kdroidfilter.seforimapp.android.ui.theme.FontChoice
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.theme.ZayitFont
import io.github.kdroidfilter.seforimapp.catalog.CatalogPresets
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.hasPunctuation
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedRange
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedSelection
import io.github.kdroidfilter.seforimapp.features.pdf.PageFits
import io.github.kdroidfilter.seforimapp.features.pdf.ZOOM_LEVEL_SLACK
import io.github.kdroidfilter.seforimapp.features.pdf.ZOOM_ONE_WIDTH
import io.github.kdroidfilter.seforimapp.features.pdf.pageFit
import io.github.kdroidfilter.seforimapp.features.pdf.pageWidthAt
import io.github.kdroidfilter.seforimapp.features.pdf.shownDafZoom
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.Amud
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceParser
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.TocNumber
import io.github.kdroidfilter.seforimapp.icons.NotebookPen
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.Locale

/** Whether [this] is a tractate of the Babylonian Talmud, whose page the daf view draws. */
internal val Book.isBavli: Boolean
    get() = categoryId in CatalogPresets.Ids.Categories.BAVLI_ZERAIM..CatalogPresets.Ids.Categories.BAVLI_TAHAROT

/** The amud (`35b`) that a table of contents' entry or a line's reference names (`דף לה:`, `ברכות לה:, א`), else null. */
internal fun amudOf(text: String): String? =
    text.split(' ', ',').firstNotNullOfOrNull { token ->
        TocNumber.of(token)?.takeIf { it.amud != null }?.let { "${it.value}${if (it.amud == Amud.B) 'b' else 'a'}" }
    }

/** The order of amudim: 2a, 2b, 3a… */
internal fun amudIndex(amud: String): Int =
    amud.dropLast(1).toIntOrNull()?.let { it * 2 + if (amud.endsWith('b')) 1 else 0 } ?: Int.MAX_VALUE

/** [amud] as cited: `לה:` for 35b, `לה.` for 35a. */
internal fun amudTitle(amud: String): String =
    amud.dropLast(1).toIntOrNull()?.let { ReferenceParser.hebrewNumeral(it) + if (amud.endsWith('b')) ":" else "." } ?: amud

/** The first line of every amud, from a book's table of contents. */
internal fun firstLines(toc: List<TocEntry>): Map<String, Long> {
    val lines = HashMap<String, Long>()
    for (entry in toc) {
        val lineId = entry.lineId ?: continue
        amudOf(entry.text)?.let { lines.putIfAbsent(it, lineId) }
    }
    return lines
}

/**
 * The find in page's state on the daf: the literal [query] (null with none, or in the smart mode), its [current]
 * match (its library line and its rank in the line), and the smart mode's [lines], whole.
 */
@Immutable
data class DafFind(
    val query: String?,
    val current: Pair<Long, Int>?,
    val lines: Set<Long>,
) {
    companion object {
        val NONE = DafFind(null, null, emptySet())
    }
}

/** The layouts beside the library open now (its pardes-daf folder); null without a library. */
@Composable
internal fun rememberDafLayouts(): DafLayouts? {
    val app = LocalContext.current.applicationContext as ZayitApplication
    return remember(app) { app.libraryStore.libraryDir?.let { DafLayouts.of(it) } }
}

/** A font of the daf by its setting: Noto Rashi Hebrew a variable font, its bold its weight axis at 700. */
@Composable
internal fun dafFamily(font: FontChoice): FontFamily {
    if (font.code != ZayitFont.NotoRashiHebrew.code) return font.family
    return remember { FontFamily(Font(R.font.notorashihebrew, FontWeight.Normal), Font(R.font.notorashihebrew, FontWeight.Bold)) }
}

/**
 * A tractate's Vilna page ([book]) in the reader's place of its text, for the tab [tabId]: its amudim one below the
 * other, or two a row, at the daf's zoom; at [openAt] when it opens (the text's place), then at the tab's line
 * ([lineId]) whenever it changes; the tab's selection ([selectedLineIds], [selectedPassage]) marked with the comments on
 * it, not a table of contents' entry selected whole ([isTocEntrySelection]). A tap selects a segment ([onSelectLine]) or
 * a passage ([onSelectPassage]: the segment, the comments, their books); where it rests is told ([onPlace]: the
 * Gemara's segment at its top), for the text to open there. Its layout downloaded or imported in place while the
 * library's folder has none.
 */
@Composable
fun DafView(
    book: Book,
    tabId: String,
    lineId: Long?,
    selectedLineIds: Set<Long>,
    isTocEntrySelection: Boolean,
    selectedPassage: SelectedPassage?,
    onSelectLine: (lineId: Long) -> Unit,
    onSelectPassage: (lineId: Long, commentIds: Set<Long>, commentBookIds: Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    openAt: Long? = null,
    onPlace: (lineId: Long) -> Unit = {},
    onFocusComment: (commentId: Long?) -> Unit = {},
    onPrinted: (DafPrinted?) -> Unit = {},
    find: DafFind = DafFind.NONE,
    onAction: (SelectionAction, String, LocatedSelection?) -> Unit = { _, _, _ -> },
    onHighlight: (Color, List<LocatedRange>) -> Unit = { _, _ -> },
) {
    val layouts = rememberDafLayouts() ?: return
    val downloads = remember(layouts) { DafDownloads.of(layouts) }
    // Bumped by an import or a download, to read the folder again
    var imports by remember { mutableIntStateOf(0) }
    val load by produceState<DafLoad>(DafLoad.Loading, layouts, book.title, imports) {
        val file = withContext(Dispatchers.IO) { layouts.tractate(book.title) }
        value = file?.takeIf { it.amudim.isNotEmpty() }?.let { DafLoad.Ready(it) } ?: DafLoad.Missing
    }
    Box(modifier.fillMaxSize()) {
        when (val state = load) {
            DafLoad.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Zayit.colors.accent)
            DafLoad.Missing -> MissingLayout(book, layouts, downloads, onImport = { imports++ })
            is DafLoad.Ready ->
                DafPages(
                    book = book,
                    file = state.file,
                    tabId = tabId,
                    lineId = lineId,
                    selectedLineIds = selectedLineIds,
                    isTocEntrySelection = isTocEntrySelection,
                    selectedPassage = selectedPassage,
                    onSelectLine = onSelectLine,
                    onSelectPassage = onSelectPassage,
                    openAt = openAt,
                    onPlace = onPlace,
                    onFocusComment = onFocusComment,
                    onPrinted = onPrinted,
                    find = find,
                    reviews = layouts.reviews,
                    onAction = onAction,
                    onHighlight = onHighlight,
                )
        }
        // A newer version of the tractate's layout among the released ones, when its file is an older one
        if (load is DafLoad.Ready) {
            DafUpdateLine(book.title, downloads, onUpdate = { imports++ }, Modifier.align(Alignment.BottomStart).padding(12.dp))
        }
    }
}

private sealed interface DafLoad {
    data object Loading : DafLoad

    data object Missing : DafLoad

    data class Ready(
        val file: DafLayoutFile,
    ) : DafLoad
}

/** The amudim kept laid out, scrolled away from and back to. */
private const val KEPT_LAYOUTS = 12

private val TitleHeight = 36.dp
private val PagePadding = 12.dp

@Composable
private fun DafPages(
    book: Book,
    file: DafLayoutFile,
    tabId: String,
    lineId: Long?,
    selectedLineIds: Set<Long>,
    isTocEntrySelection: Boolean,
    selectedPassage: SelectedPassage?,
    onSelectLine: (Long) -> Unit,
    onSelectPassage: (Long, Set<Long>, Set<Long>) -> Unit,
    openAt: Long?,
    onPlace: (Long) -> Unit,
    onFocusComment: (Long?) -> Unit,
    onPrinted: (DafPrinted?) -> Unit,
    find: DafFind,
    reviews: DafReviews,
    onAction: (SelectionAction, String, LocatedSelection?) -> Unit,
    onHighlight: (Color, List<LocatedRange>) -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val prefs = app.prefs
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gemaraFont by prefs.dafGemaraFont.collectAsState()
    val commentaryFont by prefs.dafCommentaryFont.collectAsState()
    val gemara = dafFamily(gemaraFont)
    val rashi = dafFamily(commentaryFont)
    val ink = Zayit.colors.text
    val focus = Zayit.colors.accent

    // The amudim in order, those of the table of contents the layout has not too (drawn as missing)
    val amudLines by produceState(emptyMap<String, Long>(), book.id) {
        value = runSuspendCatching { firstLines(app.libraryStore.repository().getTocEntriesForBook(book.id)) }.getOrDefault(emptyMap())
    }
    val order = remember(file, amudLines) { (file.amudim.map { it.amud } + amudLines.keys).distinct().sortedBy(::amudIndex) }
    val byName = remember(file) { file.amudim.associateBy { it.amud } }
    // Every line of the tractate's printed places: read off the UI thread (some 20,000 lines)
    val index by produceState<DafIndex?>(null, file, order) { value = withContext(Dispatchers.Default) { DafIndex(file, order) } }
    val places = index?.places.orEmpty()
    // Pardes: the comments printed, for the find to search them too while the daf is shown (stage 3)
    val currentOnPrinted by rememberUpdatedState(onPrinted)
    DisposableEffect(index) {
        val books =
            file.library
                ?.books
                .orEmpty()
                .filterKeys { it != GEMARA_COLUMN }
                .values
                .flatten()
                .toSet()
        currentOnPrinted(index?.let { DafPrinted(it.comments, it.places, books) })
        onDispose { currentOnPrinted(null) }
    }
    // Pardes: the amudim two side by side, as a Gemara open (request 47): the list's items are rows of them then, their
    // lines' places still the order's
    val spreads by prefs.pageSpreads.collectAsState()
    val rows = remember(order, spreads) { if (spreads) DafSpreads(order) else null }
    // The tractate's usual block: one scale for all its amudim, each as tall as printed
    val blockWidth =
        remember(file) {
            file.amudim
                .map { it.block[2] - it.block[0] }
                .sorted()
                .let { it[it.size / 2] }
        }
    // Pardes: and its usual height, for an amud whole in the view (request 63 of stage 3)
    val blockAspect =
        remember(file, blockWidth) {
            file.amudim
                .map { it.block[3] - it.block[1] }
                .sorted()
                .let { it[it.size / 2] / blockWidth }
        }
    // And one size of letters: a scan's boxes are taller on one amud than on another, the print's letters are not
    val layouts = remember(file, gemara, rashi, density) { LayoutCache(KEPT_LAYOUTS, DafSizes.of(blockWidth)) }
    val measurer = remember(resolver, density) { TextMeasurer(resolver, density, LayoutDirection.Rtl, cacheSize = 0) }
    val marked = if (isTocEntrySelection) emptySet() else selectedLineIds
    val passage = selectedPassage?.targetLineIds.orEmpty()
    // The words selected on the page by a long press, one amud's at a time, copied from the bar over the page
    var selection by remember(file) { mutableStateOf<Pair<String, DafRange>?>(null) }
    // Where they are in the library, as the amud holding them finds it (desktop's LocalLocatedSelection)
    var located by remember(file) { mutableStateOf<(() -> LocatedSelection?)?>(null) }
    // Pardes desktop: the daf's marks (DafMarksButton), and the reader's review of the tractate's lines, read once, said
    // from the bar over the selection (desktop's text menu)
    val marksShown by prefs.dafMarksShown.collectAsState()
    var review by remember(file) { mutableStateOf<DafReviewFile?>(null) }
    LaunchedEffect(file, reviews) { review = runSuspendCatching { withContext(Dispatchers.IO) { reviews.of(file) } }.getOrNull() }
    // A line the page selected itself, by a tap: where the finger is, not to be scrolled to
    var clicked by remember { mutableStateOf<Long?>(null) }
    val selectLine: (Long, Boolean) -> Unit = { id, _ ->
        clicked = id
        onSelectLine(id)
    }
    val selectPassage: (Long, Set<Long>, Set<Long>) -> Unit = { id, comments, books ->
        clicked = id
        onSelectPassage(id, comments, books)
    }
    // The comment a tap on its own words selected (told to the tab: its button opens that comment's commentary); none
    // after a tap on the Gemara, though it selects a comment's passage too
    var focused by remember(file) { mutableStateOf<Long?>(null) }
    val currentOnFocusComment by rememberUpdatedState(onFocusComment)
    val focusComment: (Long?) -> Unit = { id ->
        focused = id
        currentOnFocusComment(id)
    }
    val currentIndex by rememberUpdatedState(index)
    val listState = rememberLazyListState()
    val zoom by prefs.dafZoom.collectAsState()
    val wide by prefs.dafZoomWide.collectAsState()
    // Android: a pinch's scale while the fingers move, and where they are
    var pinch by remember { mutableFloatStateOf(1f) }
    var pinchAt by remember { mutableStateOf(Offset.Zero) }
    val scale = remember { DafScale() }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = constraints.maxWidth.toFloat()
        val padding = with(density) { PagePadding.toPx() }
        // Pardes: two amudim side by side share the view (request 47)
        val columns = if (rows != null) 2 else 1
        val titleHeight = with(density) { TitleHeight.toPx() }
        val viewportHeight = constraints.maxHeight.toFloat()
        // Pardes: the zoom a size, which no pane opened beside the daf changes, and the zooms that fit the view (request 73)
        val one = with(density) { ZOOM_ONE_WIDTH.toPx() }
        val fit = pageFit(viewport / columns - 2 * padding, viewportHeight, blockAspect, columns, titleHeight + padding, one)
        SideEffect { PageFits.show(tabId, fit) }
        DisposableEffect(tabId) { onDispose { PageFits.show(tabId, null) } }
        LaunchedEffect(Unit) { if (!prefs.hasDafZoom()) prefs.setDafZoom(fit.width) }
        val shownZoom = shownDafZoom(zoom, wide, fit.width)
        val pageWidth = pageWidthAt(shownZoom, columns, one).coerceAtLeast(1f)
        val perPoint = pageWidth / blockWidth
        // As wide as the view, or as the page once the zoom makes it wider
        val contentWidth = maxOf(viewport, (pageWidth + 2 * padding) * columns)
        val currentPlaces by rememberUpdatedState(places)
        val currentPerPoint by rememberUpdatedState(perPoint)
        val currentShownZoom by rememberUpdatedState(shownZoom)
        val currentFitWidth by rememberUpdatedState(fit.width)
        // The same place of the page at the view's top when its scale changes (the zoom, also while the text was
        // shown): the list keeps its pixels, which are another place then
        SideEffect {
            val from = scale.perPoint
            scale.perPoint = perPoint
            if (from == 0f || from == perPoint) return@SideEffect
            val index = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            val points = if (index == scale.index && offset == scale.offset) scale.points else (offset - titleHeight) / from
            if (points <= 0f) return@SideEffect
            scale.index = index
            scale.points = points
            scale.offset = (titleHeight + points * perPoint).toInt()
            listState.requestScrollToItem(index, scale.offset)
        }

        // Pardes: the list's item of the amud at [amud] in the order, and the amud read first in its item [item] (its
        // row's right one when they are two a row, request 47)
        fun itemOfAmud(amud: Int): Int = rows?.rowOf(amud) ?: amud

        fun amudOfItem(item: Int): Int = rows?.rows?.getOrNull(item)?.first ?: item

        // Brings the line of the library [id] into view by the least scroll, a little inside the view (revealSpan): from
        // below, its end at the view's bottom; [always], its top a little below the view's top
        suspend fun reveal(
            id: Long,
            always: Boolean,
        ) {
            val (amud, top) = currentPlaces[id] ?: return
            val index = itemOfAmud(amud)
            val y = titleHeight + top * currentPerPoint
            if (always) {
                listState.scrollToItem(index, (y - titleHeight).toInt().coerceAtLeast(0))
                return
            }
            val (lastAmud, bottom) = currentIndex?.ends?.get(id) ?: (amud to top)
            // Two amudim a row, a segment going on from the right one to the left one's top: to the row's end
            val end =
                if (lastAmud != amud && itemOfAmud(lastAmud) == index) {
                    index to Float.MAX_VALUE
                } else {
                    itemOfAmud(lastAmud) to titleHeight + bottom * currentPerPoint
                }
            listState.revealSpan(index to y, end, margin = titleHeight)
        }

        // Opens at the Gemara's segment [id]: the line it begins on at the view's very top (an amud's first line: the
        // amud's own top), where the daf's place reads that segment again (DafIndex.gemaraAt)
        suspend fun openOn(id: Long) {
            val (amud, top) = currentPlaces[id] ?: return
            val opensAmud = currentIndex?.gemaraTop(amud) == top
            listState.scrollToItem(itemOfAmud(amud), if (opensAmud) 0 else (titleHeight + top * currentPerPoint).toInt())
        }

        // Where the daf is: the Gemara's segment read at the view's top
        fun where(): Long? {
            val comments = currentIndex ?: return null
            val first = amudOfItem(listState.firstVisibleItemIndex)
            val top = (listState.firstVisibleItemScrollOffset - titleHeight) / currentPerPoint
            return comments.gemaraAt(first, top)
        }

        // Pardes: the same segment at the top when the amudim go two a row, or one again (request 47): where the daf was
        // before, read as the list's items were then
        var rowsShown by remember { mutableStateOf(spreads) }
        val before = remember(spreads) { if (rowsShown != spreads) where() else null }
        LaunchedEffect(spreads) {
            if (rowsShown == spreads) return@LaunchedEffect
            rowsShown = spreads
            before?.let { openOn(it) }
        }

        // The tab's line in view: once the places are known, then whenever it changes. At first the place the tab was
        // at ([openAt], the text's top line), the selection where it is
        var revealed by remember(file) { mutableStateOf(false) }
        LaunchedEffect(lineId, places) {
            if (places.isEmpty()) return@LaunchedEffect
            val opening = openAt?.takeIf { !revealed && it > 0 }
            val id = (opening ?: lineId)?.takeIf { it > 0 }
            if (id == null) {
                revealed = true
                return@LaunchedEffect
            }
            if (id == clicked && revealed) {
                clicked = null
                return@LaunchedEffect
            }
            if (id !in places) {
                // A line not printed in the layout (an amud it is missing): its amud, by the table of contents
                val repository = app.libraryStore.repository()
                val amud =
                    runSuspendCatching {
                        repository.getTocEntryForLine(id)?.text?.let(::amudOf) ?: repository.getLine(id)?.heRef?.let(::amudOf)
                    }.getOrNull()
                val index = amud?.let(order::indexOf)?.takeIf { it >= 0 }?.let(::itemOfAmud) ?: -1
                if (index >= 0 && (!revealed || listState.layoutInfo.visibleItemsInfo.none { it.index == index })) {
                    listState.scrollToItem(index)
                }
            } else if (opening != null) {
                openOn(id)
            } else {
                reveal(id, always = !revealed)
            }
            revealed = true
        }

        // Pardes: the comment a commentary's tab opened the daf at, once the tab's line is in view, selected as a tap on it
        // selects it, on its segment (request 86)
        LaunchedEffect(places) {
            if (places.isEmpty()) return@LaunchedEffect
            val commentId = DafFocusRequests.take(tabId, book.id)?.takeIf { it in places } ?: return@LaunchedEffect
            snapshotFlow { revealed }.first { it }
            val repository = app.libraryStore.repository()
            val base =
                baseOf(repository, book.id, commentId) { places[it]?.first == places[commentId]?.first } ?: return@LaunchedEffect
            focusComment(commentId)
            selectPassage(base.first, setOf(commentId), setOf(base.second))
            reveal(commentId, always = false)
        }

        // The find's current match in view, Rashi's and Tosafot's as the Gemara's
        LaunchedEffect(find.current, places) {
            val id = find.current?.first ?: return@LaunchedEffect
            if (id in places) reveal(id, always = false)
        }

        // Its place told once it rests there, for the text to open there
        val currentOnPlace by rememberUpdatedState(onPlace)
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress to revealed }
                .filter { (scrolling, placed) -> placed && !scrolling }
                .collect {
                    withFrameNanos { }
                    where()?.let { currentOnPlace(it) }
                }
        }

        // An amud of the list, [name] (none: its side of a row left empty), as wide as [modifier] says in a row of two
        @Composable
        fun AmudColumn(
            name: String?,
            modifier: Modifier = Modifier,
        ) {
            if (name == null) {
                Box(modifier)
                return
            }
            val amud = byName[name]
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(TitleHeight), contentAlignment = Alignment.BottomCenter) {
                    Text(
                        "${file.tractateHe} ${amudTitle(name)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = Zayit.colors.textSecondary,
                    )
                }
                if (amud == null) {
                    Text(DAF_AMUD_MISSING, Modifier.padding(vertical = 48.dp), color = Zayit.colors.textSecondary)
                } else {
                    AmudItem(
                        book = book,
                        amud = amud,
                        review = review,
                        marksShown = marksShown,
                        range = selection?.takeIf { it.first == name }?.second,
                        onRange = { range -> selection = range?.let { name to it } },
                        onLocated = { located = it },
                        layouts = layouts,
                        measurer = measurer,
                        look = DafLook(perPoint, gemara, rashi, ink, focus),
                        marks = DafMarks(marked, passage, find),
                        clicks = DafClicks(selectLine, selectPassage, onFocusComment = focusComment),
                        modifier = Modifier.padding(horizontal = PagePadding).padding(bottom = 12.dp),
                    )
                }
            }
        }

        val hScroll = remember(columns) { ScrollState(0) }
        Box(
            Modifier
                .fillMaxSize()
                // Android: two fingers zoom the page, ahead of the list's scroll and the amud's taps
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
                            // The point under the fingers kept sideways, as the page grows or shrinks about it
                            val x = if (rtl) viewport - pinchAt.x else pinchAt.x
                            val sideways = ((hScroll.value + x) * pinch - x).toInt()
                            pinch = 1f
                            prefs.zoomDaf(to, wide = to > currentFitWidth + ZOOM_LEVEL_SLACK)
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
                state = listState,
                modifier = Modifier.width(with(density) { contentWidth.toDp() }).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (rows == null) {
                    itemsIndexed(order, key = { _, amud -> amud }) { _, name -> AmudColumn(name) }
                } else {
                    // Pardes: two amudim a row (request 47), the right one first in a view laid out from the right
                    val width = with(density) { (pageWidth + 2 * padding).toDp() }
                    items(rows.rows, key = { "${it.left}:${it.right}" }) { row ->
                        Row {
                            val (first, second) = if (rtl) row.right to row.left else row.left to row.right
                            AmudColumn(first?.let(order::getOrNull), Modifier.width(width))
                            AmudColumn(second?.let(order::getOrNull), Modifier.width(width))
                        }
                    }
                }
            }
        }
        // Android: the words a long press selected, copied from here, and the review said of their lines (desktop's text menu)
        selection?.let { (name, range) ->
            val amud = byName[name]
            val reviewed =
                amud?.let { a -> review?.let { r -> reviewActions(a, file, range, r, marksShown, reviews, scope) { review = it } } }
            val text = amud?.asShown(review, marksShown)?.textOf(range).orEmpty()
            // Read again as the amud's links come: the highlight and the note need the selection found in the library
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
                    onAction(action, text, where)
                    selection = null
                },
                onHighlight =
                    where?.ranges?.takeIf { it.isNotEmpty() }?.let { ranges ->
                        { color ->
                            onHighlight(color, ranges)
                            selection = null
                        }
                    },
                notable = where?.note != null,
                review = reviewed,
            )
        }
    }
}

/**
 * The scale the pages were last shown at ([perPoint], pixels a point; 0 before they were), and the place their list was
 * moved to for it: its item, its pixels down it ([offset]) and what they are in [points], kept so that a zoom's frames
 * do not add up each one's rounding.
 */
internal class DafScale {
    var perPoint = 0f
    var index = -1
    var offset = -1
    var points = 0f
}

/**
 * Scrolls the least needed to show a span of the list whole, [margin] inside the view: from [start] (an item and the
 * pixels down it) to [end] (a later item's, or lower down the same one, as far as the item goes); its start at the
 * view's top when it is above the view, or when it is taller than the view, its end at the view's bottom when it is
 * below; not at all when it is in view. As a list's row (revealItem): the next segment or comment the arrows step to
 * comes in at the view's bottom, not at its top (request 80 of docs/DESKTOP_STAGE3_PLAN.md: "הקטע הבא עדיין נכנס בראש
 * התצוגה. המפה של צורת הדף יודעת איפה קטע מתחיל, אבל לא איפה הוא נגמר").
 */
internal suspend fun LazyListState.revealSpan(
    start: Pair<Int, Float>,
    end: Pair<Int, Float>,
    margin: Float,
) {
    fun at(place: Pair<Int, Float>): Float? =
        layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == place.first }
            ?.let { it.offset + minOf(place.second, it.size.toFloat()) }

    val top = at(start)
    val bottom = at(end)
    val viewTop = layoutInfo.viewportStartOffset + margin
    val viewBottom = layoutInfo.viewportEndOffset - margin
    val above = if (top == null) start.first < firstVisibleItemIndex else top < viewTop
    when {
        above -> scrollToItem(start.first, (start.second - margin).toInt().coerceAtLeast(0))
        top != null && bottom != null -> if (bottom > viewBottom) scrollBy(minOf(bottom - viewBottom, top - viewTop))
        else -> {
            // Below the view, or its end is: its start at the view's top, then back as far as its end leaves room
            scrollToItem(start.first, (start.second - margin).toInt().coerceAtLeast(0))
            val room = layoutInfo.viewportEndOffset - margin - (at(end) ?: return)
            if (room > 0) scrollBy(-room)
        }
    }
}

/**
 * The Gemara line of [bookId] that the comment [commentId] is on, the one [preferred] when it is on several, with the
 * comment's book; null for a comment on no line of it.
 */
internal suspend fun baseOf(
    repository: SeforimRepository,
    bookId: Long,
    commentId: Long,
    preferred: (Long) -> Boolean,
): Pair<Long, Long>? {
    val bases =
        runSuspendCatching { repository.getCommentarySummariesForLines(listOf(commentId), includeSources = true) }
            .getOrDefault(emptyList())
            .map { it.link }
            .filter { it.connectionType == ConnectionType.SOURCE && it.targetBookId == bookId }
    return (bases.firstOrNull { preferred(it.targetLineId) } ?: bases.firstOrNull())?.let { it.targetLineId to it.sourceBookId }
}

/** One amud, laid out once at the tractate's sizes off the UI thread and kept while scrolled away, tied to the library. */
@Composable
private fun AmudItem(
    book: Book,
    amud: DafAmud,
    review: DafReviewFile?,
    marksShown: Boolean,
    range: DafRange?,
    onRange: (DafRange?) -> Unit,
    onLocated: (() -> LocatedSelection?) -> Unit,
    layouts: LayoutCache,
    measurer: TextMeasurer,
    look: DafLook,
    marks: DafMarks,
    clicks: DafClicks,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    // The amud as the review has it, while the daf's marks are shown: its moves made (as printed), the lines it marked
    // tinted, the lines the alignment is not sure of lighter (Pardes desktop)
    val shown = remember(amud, review, marksShown) { amud.asShown(review, marksShown) }
    val layout by produceState(layouts[shown], shown, layouts) {
        value = layouts[shown]
        if (value == null) {
            value =
                withContext(LAYOUTS) {
                    layoutAmud(shown, LAYOUT_SCALE, measurer, density, look.gemara, look.rashi, layouts.sizes) { ensureActive() }
                }.also { layouts[shown] = it }
        }
    }
    val tints = remember(amud, review, marksShown) { review?.takeIf { marksShown }?.let { reviewColors(amud, it) }.orEmpty() }
    LinkedAmud(
        book = book,
        amud = shown,
        layout = layout,
        look = look,
        marks = marks,
        selection = AmudSelection(range, onRange, onPress = {}, onLocated = onLocated),
        clicks = clicks,
        modifier = modifier,
        markUnsure = marksShown,
        tints = tints,
    )
}

/**
 * The amud as the daf shows it: with the [review]'s moves made while its marks are shown ([marksShown]), else as its
 * layout has it.
 */
internal fun DafAmud.asShown(
    review: DafReviewFile?,
    marksShown: Boolean,
): DafAmud = review?.takeIf { marksShown }?.let { withMarks(it.marks) } ?: this

/** The tint of each line of [amud] the [review] marked, by its index: right, wrong, or only a word moved. */
internal fun reviewColors(
    amud: DafAmud,
    review: DafReviewFile,
): Map<Int, Color> =
    review.marks
        .filter { it.amud == amud.amud && amud.lines.getOrNull(it.i)?.t == it.t }
        .associate { mark ->
            mark.i to
                when (mark.ok) {
                    true -> REVIEW_OK
                    false -> REVIEW_WRONG
                    null -> REVIEW_MOVED
                }
        }

private val REVIEW_OK = Color(0x3328A745)
private val REVIEW_WRONG = Color(0x40DC3545)
private val REVIEW_MOVED = Color(0x40E0A000)

/**
 * What the bar over a selection says of its lines' review ([SelectionBar]'s menu): desktop's three checkboxes, what is
 * wrong with them, how they are set on the page and their words, or that they are right, each checked when it is said of
 * them all; and, on the selection's first line marked before the two reasons (wrong for no reason given, a word moved),
 * that mark taken away.
 */
internal class ReviewActions(
    val said: Map<DafReason, Boolean>,
    val onSay: (DafReason, Boolean) -> Unit,
    val onClear: (() -> Unit)?,
)

/**
 * Desktop's reviewItems for the words [range] of [amud] selects (as the layout has it, before a former review's moves):
 * the lines it is of, what is said of them in [review], said or unsaid in [reviews] (written off the UI thread, the file
 * read back to [onReview]); null when it is of none.
 */
private fun reviewActions(
    amud: DafAmud,
    file: DafLayoutFile,
    range: DafRange,
    review: DafReviewFile,
    marksShown: Boolean,
    reviews: DafReviews,
    scope: CoroutineScope,
    onReview: (DafReviewFile) -> Unit,
): ReviewActions? {
    val counted = amud.reviewed(range.first, range)
    if (counted.isEmpty()) return null
    // Its words are counted on the page as the layout has it: not where a former review's move changed a line
    val lines = if (amud.asShown(review, marksShown) === amud) counted else counted.map { ReviewedLine(it.index) }

    fun markOf(i: Int): DafMark? {
        val line = amud.lines.getOrNull(i) ?: return null
        return review.marks.firstOrNull { it.amud == amud.amud && it.i == i && it.t == line.t }
    }
    val marks = lines.map { markOf(it.index) }
    val said = DafReason.entries.associateWith { reason -> marks.all { it?.says(reason) == true } }
    val former = markOf(range.first.line)?.takeIf { it.isFormer }
    return ReviewActions(
        said = said,
        onSay = { reason, saying ->
            scope.launch { onReview(withContext(Dispatchers.IO) { reviews.say(file, amud, lines, reason, saying) }) }
        },
        onClear =
            former?.let { mark ->
                {
                    val kept = if (mark.layout || mark.words) false else null
                    val cleared = mark.copy(ok = kept, cut = 0, at = Instant.now().toString())
                    scope.launch { onReview(withContext(Dispatchers.IO) { reviews.mark(file, cleared) }) }
                }
            },
    )
}

private class LayoutCache(
    private val kept: Int,
    val sizes: DafSizes,
) {
    private val map =
        object : LinkedHashMap<DafAmud, AmudLayout>(kept + 1, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<DafAmud, AmudLayout>?) = size > kept
        }

    @Synchronized
    operator fun get(amud: DafAmud): AmudLayout? = map[amud]

    @Synchronized
    operator fun set(
        amud: DafAmud,
        layout: AmudLayout,
    ) {
        map[amud] = layout
    }

    private companion object {
        const val LOAD_FACTOR = 0.75f
    }
}

/**
 * Android: the bar over the page while words are selected on it ([text]), as the text's bar: their copy, their highlight
 * in the palette ([onHighlight]; null while they are not found in the library) and a note on them ([notable]) when the
 * view is [width] wide enough for it, a menu as desktop's text menu on the daf (the reader's actions on the selection,
 * [onAction], and the review said of its lines, [review]), and the selection let go; icons, as narrow as a small phone.
 */
@Composable
internal fun SelectionBar(
    text: String,
    width: Dp,
    onCopy: () -> Unit,
    onClose: () -> Unit,
    onAction: (SelectionAction) -> Unit,
    modifier: Modifier = Modifier,
    onHighlight: ((Color) -> Unit)? = null,
    notable: Boolean = false,
    review: ReviewActions? = null,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(24.dp)
    // The highlight's colours in the bar's place, as the text's bar shows them
    var palette by remember { mutableStateOf(false) }
    Row(
        modifier
            .clip(shape)
            .background(c.panel)
            .border(1.dp, c.panelBorder, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (palette && onHighlight != null) {
            // Its six swatches narrow to fit a Jelly Star's view (about 240dp) rather than losing the last ones
            val swatch = ((width - BAR_ROOM) / (HighlightPalette.size + 1)).coerceIn(MIN_SWATCH, MAX_SWATCH)
            (HighlightPalette + Color.Transparent).forEach { color ->
                Box(
                    Modifier.size(swatch, MAX_SWATCH).clickable(role = Role.Button) { onHighlight(color) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (color == Color.Transparent) {
                        Icon(Eraser, DAF_HIGHLIGHT_CLEAR, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    } else {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(color))
                    }
                }
            }
            return@Row
        }
        ZIconButton(Icons.Outlined.ContentCopy, DAF_COPY, onCopy)
        if (onHighlight != null) ZIconButton(Highlighter, DAF_HIGHLIGHT, { palette = true })
        // In the menu alone in a view too narrow for the bar's five buttons
        if (notable && width >= NOTE_IN_BAR_WIDTH) {
            ZIconButton(NotebookPen, SelectionAction.AddNote.label, { onAction(SelectionAction.AddNote) })
        }
        SelectionMenu(text, onAction, notable, review)
        ZIconButton(Icons.Outlined.Close, DAF_SELECTION_CLOSE, onClose)
    }
}

// The menu over a selection, as desktop's text menu on the daf, in its order: the reader's actions on the selected words
// that desktop offers for them, then the review's three checkboxes (a box checked unchecks the ones it excludes, as the
// menu stays open) and a former mark taken away
@Composable
private fun SelectionMenu(
    text: String,
    onAction: (SelectionAction) -> Unit,
    notable: Boolean,
    review: ReviewActions?,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    var open by remember { mutableStateOf(false) }
    // What is said, kept while the menu stays open: a box checked unchecks at once the ones it excludes
    var said by remember(review?.said) { mutableStateOf(review?.said.orEmpty()) }
    Box {
        ZIconButton(Icons.Outlined.MoreVert, DAF_MORE, { open = true })
        DropdownMenu(open, { open = false }) {
            // The dictionaries read once the menu opens on a selection short enough, so that their item says what they have
            val lit = dictionaryLit(app, text)
            LaunchedEffect(lit != null) { if (lit != null) runCatching { DictionaryLookup.read(app) } }
            for (action in DAF_ACTIONS) {
                val shown =
                    when (action) {
                        // Only where there is punctuation, as on the text
                        SelectionAction.CopyLettersOnly -> hasPunctuation(text)
                        SelectionAction.OpenInDictionary -> lit != null
                        SelectionAction.AddNote -> notable
                        else -> true
                    }
                if (!shown) continue
                DropdownMenuItem(
                    text = { Text(action.label) },
                    leadingIcon = { Icon(action.icon, contentDescription = null) },
                    enabled = action != SelectionAction.OpenInDictionary || lit == true,
                    onClick = {
                        open = false
                        onAction(action)
                    },
                )
            }
            if (review == null) return@DropdownMenu
            HorizontalDivider(color = Zayit.colors.divider)
            for ((reason, label) in REVIEW_REASONS) {
                val checked = said[reason] == true
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
                    onClick = {
                        val now = !checked
                        said = said.mapValues { (answer, box) -> if (answer == reason) now else box && !(now && reason.excludes(answer)) }
                        review.onSay(reason, now)
                    },
                )
            }
            review.onClear?.let { clear ->
                DropdownMenuItem(
                    text = { Text(DAF_REVIEW_CLEAR) },
                    onClick = {
                        clear()
                        open = false
                    },
                )
            }
        }
    }
}

// [text] to the clipboard, cut of its spaces as every copy (Pardes desktop 221cc696)
internal fun copyText(
    context: Context,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(DAF_VIEW, text.trim()))
}

/**
 * A tractate whose layout the folder has not: its download, from the newest release, with its progress, and the import
 * of a layout file from the device.
 */
@Composable
private fun MissingLayout(
    book: Book,
    layouts: DafLayouts,
    downloads: DafDownloads,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by downloads.state.collectAsState()
    // What became of the last import, when it did not bring this tractate
    var problem by remember(book.id) { mutableStateOf<String?>(null) }
    // The released layouts, read once a run
    LaunchedEffect(downloads) { downloads.refresh() }
    // A tractate a download put in the folder (this one, or one of all the card downloads): the folder is read again
    val currentOnImport by rememberUpdatedState(onImport)
    LaunchedEffect(state.revision) { if (state.revision > 0) currentOnImport() }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                problem = withContext(Dispatchers.IO) { importLayout(context, layouts, uri, book) }
                onImport()
            }
        }
    val c = Zayit.colors
    val entry = state.manifest?.entryFor(book.title)
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                DAF_MISSING.format(book.title),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = c.text,
                textAlign = TextAlign.Center,
            )
            Text(DAF_MISSING_HINT.format(DafLayouts.DIR_NAME), fontSize = 13.sp, color = c.textSecondary, textAlign = TextAlign.Center)
            val work = state.work
            when {
                work != null -> {
                    LinearProgressIndicator(
                        progress = { (work.done.toFloat() / work.total.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.divider,
                    )
                    val percent = (work.done * PERCENT / work.total.coerceAtLeast(1L)).toInt()
                    Text(DAF_DOWNLOAD_PROGRESS.format(work.tractateHe, percent), fontSize = 13.sp, color = c.textSecondary)
                    OutlineButton(DAF_CANCEL, downloads::cancel)
                }
                state.checking || !state.checked -> Text(DAF_DOWNLOAD_CHECKING, fontSize = 13.sp, color = c.textSecondary)
                entry != null -> AccentButton(DAF_DOWNLOAD.format(book.title, megabytes(entry.size)), { downloads.download(listOf(entry)) })
                state.problem == null -> Text(DAF_DOWNLOAD_NONE.format(book.title), fontSize = 13.sp, color = c.textSecondary)
            }
            state.problem?.let { failed ->
                Text(DAF_DOWNLOAD_FAILED.format(failed), fontSize = 13.sp, color = c.error, textAlign = TextAlign.Center)
                OutlineButton(DAF_DOWNLOAD_RETRY, { downloads.refresh(force = true) })
            }
            OutlineButton(DAF_IMPORT, { pick.launch(arrayOf("application/json", "application/octet-stream", "*/*")) })
            problem?.let { Text(it, fontSize = 13.sp, color = c.error, textAlign = TextAlign.Center) }
        }
    }
}

// The layout file [uri] imported into the folder, through a copy in the cache (DafLayouts reads files): what went wrong
// when it did not bring [book]'s layout, else null
private fun importLayout(
    context: Context,
    layouts: DafLayouts,
    uri: Uri,
    book: Book,
): String? {
    val copy = File(context.cacheDir, "daf-import-${System.nanoTime()}.json")
    return try {
        context.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
            ?: return DAF_IMPORT_NOT_LAYOUT
        val imported = runCatching { layouts.import(copy) }
        val layout = imported.getOrNull()
        when {
            imported.isFailure -> DAF_IMPORT_FAILED.format(imported.exceptionOrNull()?.message.orEmpty())
            layout == null -> DAF_IMPORT_NOT_LAYOUT
            !layouts.has(book.title) -> DAF_IMPORT_OTHER_TRACTATE.format(layout.tractateHe)
            else -> null
        }
    } finally {
        copy.delete()
    }
}

/**
 * The tractate's newer version among the released layouts than the folder's file ([DafDownloads.State]), or null: with
 * the releases not read, the file the release's own, or a later one than it. Desktop's DafUpdate.kt.
 */
internal fun DafDownloads.State.newerFor(tractate: String): DafManifest.Entry? {
    val entry = manifest?.entryFor(tractate) ?: return null
    val released = entry.version ?: return null
    if (installedOf(entry) != DafDownloads.Installed.OTHER) return null
    val mine = versions[entry.tractate]
    return entry.takeIf { mine == null || mine < released }
}

/**
 * A quiet line on the daf of [tractate] when its layout was released again since the folder's file: the new version
 * and a link that downloads it, then [onUpdate] for the daf to read the folder again. The releases are read once a
 * run, when the app checks for updates by itself (its settings' switch). Desktop's DafUpdate.kt.
 */
@Composable
internal fun DafUpdateLine(
    tractate: String,
    downloads: DafDownloads,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val state by downloads.state.collectAsState()
    LaunchedEffect(downloads) { if (app.prefs.appUpdateCheck.value) downloads.refresh() }
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val shownAt = remember(downloads) { state.revision }
    LaunchedEffect(state.revision) { if (state.revision != shownAt) currentOnUpdate() }

    val entry = state.newerFor(tractate)
    val work = state.work
    if (entry == null && work == null) return
    val c = Zayit.colors
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier
            .clip(shape)
            .background(c.panel)
            .border(1.dp, c.panelBorder, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (work != null) {
            val percent = (work.done * PERCENT / work.total.coerceAtLeast(1L)).toInt()
            Text(DAF_DOWNLOAD_PROGRESS.format(work.tractateHe, percent), fontSize = 12.sp, color = c.text)
        } else if (entry != null) {
            Text(DAF_UPDATE_AVAILABLE.format(entry.version ?: 0), fontSize = 12.sp, color = c.text)
            Text(
                DAF_UPDATE_NOW,
                fontSize = 12.sp,
                color = c.accent,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { downloads.download(listOf(entry)) }.padding(4.dp),
            )
        }
    }
}

// Bytes as megabytes, one decimal, as desktop's sizes are written
private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

// The amudim laid out one at a time (some 160 lines measured each), so that they never take every core from the page
@OptIn(ExperimentalCoroutinesApi::class)
private val LAYOUTS = Dispatchers.Default.limitedParallelism(1)

private const val PERCENT = 100

// Desktop's strings (daf_view, daf_view_tooltip, daf_missing*, daf_download*, daf_import*, daf_update*, daf_amud_missing);
// the copy's and the bar's are Android's
internal const val DAF_VIEW = "צורת הדף"
internal const val DAF_VIEW_TOOLTIP = "צורת הדף: הגמרא, רש״י ותוספות כפי שנדפסו בש״ס וילנא, שורה בשורה"
private const val DAF_AMUD_MISSING = "עמוד זה עוד חסר בצורת הדף"
private const val DAF_MISSING = "צורת הדף של מסכת %1\$s עוד לא הוכנה"
private const val DAF_MISSING_HINT = "קובץ צורת הדף של מסכת נטען מהתיקייה %1\$s שליד הספרייה. אפשר לייבא אותו לשם מכאן."
private const val DAF_DOWNLOAD = "הורדת צורת הדף של מסכת %1\$s (%2\$s)"
private const val DAF_DOWNLOAD_CHECKING = "בודק אם יש קובץ להורדה…"
private const val DAF_DOWNLOAD_PROGRESS = "מוריד את צורת הדף של מסכת %1\$s… %2\$d%%"
private const val DAF_DOWNLOAD_NONE = "למסכת %1\$s עוד אין קובץ להורדה."
private const val DAF_DOWNLOAD_FAILED = "ההורדה נכשלה: %1\$s"
private const val DAF_DOWNLOAD_RETRY = "ניסיון נוסף"
private const val DAF_CANCEL = "ביטול"
private const val DAF_IMPORT = "ייבוא קובץ צורת הדף…"
private const val DAF_IMPORT_NOT_LAYOUT = "הקובץ שנבחר אינו קובץ צורת הדף"
private const val DAF_IMPORT_OTHER_TRACTATE = "הקובץ יובא, אבל הוא של מסכת %1\$s"
private const val DAF_IMPORT_FAILED = "ייבוא הקובץ נכשל: %1\$s"
private const val DAF_UPDATE_AVAILABLE = "לצורת הדף של המסכת יש גרסה %1\$d"
private const val DAF_UPDATE_NOW = "עדכון"
private const val DAF_COPY = "העתק"
private const val DAF_SELECTION_CLOSE = "סגור"
private const val DAF_HIGHLIGHT = "סמן"
private const val DAF_HIGHLIGHT_CLEAR = "הסר סימון"

// Desktop's strings (daf_review_*, daf_marks), but the menu's button: desktop's are items of its text menu
private const val DAF_MORE = "עוד"

// The reader's actions on a selection the daf's menu offers (desktop's text menu): those the selected words alone need
// Desktop's text menu on the daf, in its order (BookTextMenus): what of it the bar's copy, highlight and note leave
private val DAF_ACTIONS =
    listOf(
        SelectionAction.CopyLettersOnly,
        SelectionAction.CopyWithSource,
        SelectionAction.CopyLink,
        SelectionAction.SearchDatabase,
        SelectionAction.OpenInDictionary,
        SelectionAction.FindInPage,
        SelectionAction.AddNote,
        SelectionAction.ReportError,
    )

// The bar's room around its swatches (its padding and the page's margins), and their sizes
private val BAR_ROOM = 48.dp
private val MIN_SWATCH = 28.dp
private val MAX_SWATCH = 40.dp

// The narrowest view the bar shows its note's button in: its five buttons, about 250dp
private val NOTE_IN_BAR_WIDTH = 280.dp
private const val DAF_REVIEW_LAYOUT = "הקטע מעומד לא נכון"
private const val DAF_REVIEW_WORDS = "יש טעות במילים"
private const val DAF_REVIEW_RIGHT = "הקטע תקין"
private const val DAF_REVIEW_CLEAR = "ביטול הסימון של השורה"

// The review's three reasons, in desktop's menu's order, with their labels
private val REVIEW_REASONS =
    listOf(DafReason.LAYOUT to DAF_REVIEW_LAYOUT, DafReason.WORDS to DAF_REVIEW_WORDS, DafReason.RIGHT to DAF_REVIEW_RIGHT)
internal const val DAF_MARKS = "סימונים"
internal const val DAF_MARKS_TOOLTIP = "סימוני הדף: שורות שההתאמה שלהן לדפוס אינה ודאית מוצגות בהיר, והקטעים שדיווחת עליהם צבועים"

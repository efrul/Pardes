// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfPageList.kt (requests 28 and 41 to 48
// of its stages 2 and 3), same package and names: the rows of pages, one or two side by side ([rowCount], [rowOf],
// [firstPageOf], [pagesOf], [spreadPageWidth]) and the speed learnt from Otzaria and Zayita (a page drawn no wider than
// [MOST_DRAWN_PX] and scaled up past it, the rows ahead drawn once a scroll rests) word for word; a page drawn by PDFium
// into a bitmap (PdfiumReader.render) and shown as an image, its dark colours a filter of the image, where desktop's
// binding draws it into its own composable with its text selectable; no keys (desktop's Page Up and Down, its arrows).
// A page under its title, and the pages from a file's page on (a tractate's scan: request 52 of stage 3), as desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.time.Duration.Companion.milliseconds

/** The widest a page is drawn at, in pixels: wider, it is scaled up, as Otzaria's 2,000 pixels on the long side. */
private const val MOST_DRAWN_PX = 1600

/** The rows after the first in view whose pages are drawn ahead, at the width they are shown at. */
internal const val ROWS_AHEAD = 2

/** How long the pages rest before those ahead are drawn: a drawing cannot be called back once asked. */
private val PREFETCH_REST = 150.milliseconds

/** The space between two pages, one under the other or side by side. */
internal val PAGE_GAP = 8.dp

/** The height of a page's title above it, as the daf's amudim have theirs. */
internal val PAGE_TITLE_HEIGHT = 36.dp

/**
 * The rows of [pages] pages: a page each, or with [spreads] two side by side as a book read right to left opens, the
 * first page alone on the left, then each odd page on the right and the next on the left (in a tractate's scan, whose
 * first page is ב., amud b on the right and amud a on the left, as printed).
 */
internal fun rowCount(
    pages: Int,
    spreads: Boolean,
): Int = if (spreads && pages > 0) pages / 2 + 1 else pages

/** The row of [page] ([rowCount]). */
internal fun rowOf(
    page: Int,
    spreads: Boolean,
): Int = if (spreads) (page + 1) / 2 else page

/** The first page of [row] read ([rowCount]): its page on the right, or its only one. */
internal fun firstPageOf(
    row: Int,
    spreads: Boolean,
): Int = if (spreads) (row * 2 - 1).coerceAtLeast(0) else row

/** The width of each of two pages side by side in [room]. */
internal fun spreadPageWidth(room: Dp): Dp = (room - PAGE_GAP) / 2

/** The pages of [row] ([rowCount]). */
internal fun pagesOf(
    row: Int,
    pages: Int,
    spreads: Boolean,
): List<Int> = if (spreads) listOf(row * 2 - 1, row * 2).filter { it in 0 until pages } else listOf(row)

/**
 * [reader]'s pages in rows, each page [pageWidth] wide, each under its [title] when one is given, in a list [listWidth]
 * wide (wider than the view, it is scrolled sideways by its caller), centered: a page wider than [MOST_DRAWN_PX] pixels
 * is drawn at that width and scaled up, and the pages of the [ROWS_AHEAD] rows after the first in view are drawn ahead
 * of time, at their width, so that a page scrolled to is mostly drawn already. In the dark theme its [colors], and the
 * find's [marks] over each page (by the file's pages). The pages are [count] from the page [first] (a tractate's in a
 * file of several, request 52 of docs/DESKTOP_STAGE3_PLAN.md); the rows and titles count from it.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun PdfPageList(
    reader: PdfiumReader,
    listState: LazyListState,
    pageWidth: Dp,
    listWidth: Dp,
    spreads: Boolean,
    colors: ColorFilter?,
    marks: Map<Int, List<PageMark>>,
    modifier: Modifier = Modifier,
    title: ((page: Int) -> String)? = null,
    first: Int = 0,
    count: Int = reader.pageCount,
) {
    val pages = count
    val rows = rowCount(pages, spreads)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drawnPx = with(LocalDensity.current) { pageWidth.roundToPx() }.coerceIn(1, MOST_DRAWN_PX)
    // Once the pages rest, the rows ahead in the way they moved (one with two pages a row): a scroll that flies by
    // asked for every row it passed, and the pages in view waited for them all (request 48)
    LaunchedEffect(reader, drawnPx, spreads, first, count) {
        var last = listState.firstVisibleItemIndex
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .debounce(PREFETCH_REST)
            .collect { top ->
                val ahead = if (spreads) 1 else ROWS_AHEAD
                val rowsAhead = if (top >= last) top + 1..top + ahead else top - 1 downTo top - ahead
                last = top
                for (row in rowsAhead.filter { it in 0 until rows }) {
                    pagesOf(row, pages, spreads).forEach { page -> reader.render(first + page, drawnPx) }
                }
            }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.width(listWidth).fillMaxHeight(),
        contentPadding = PaddingValues(vertical = PAGE_GAP),
        verticalArrangement = Arrangement.spacedBy(PAGE_GAP),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(rows) { row ->
            if (!spreads) {
                TitledPage(row, pageWidth, title) { PdfPage(reader, first + row, pageWidth, drawnPx, colors, marks[first + row]) }
            } else {
                // The right page first in a view laid out from the right, the left one first otherwise
                Row(horizontalArrangement = Arrangement.spacedBy(PAGE_GAP)) {
                    val (right, left) = row * 2 - 1 to row * 2
                    for (page in if (rtl) listOf(right, left) else listOf(left, right)) {
                        if (page in 0 until pages) {
                            TitledPage(page, pageWidth, title) {
                                PdfPage(reader, first + page, pageWidth, drawnPx, colors, marks[first + page])
                            }
                        } else {
                            Spacer(Modifier.width(pageWidth))
                        }
                    }
                }
            }
        }
    }
}

// The page [index] (from 0, counted from the list's first), [width] wide, under its [title] when one is given, as desktop's
@Composable
private fun TitledPage(
    index: Int,
    width: Dp,
    title: ((page: Int) -> String)?,
    page: @Composable () -> Unit,
) {
    if (title == null) return page()
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(PAGE_TITLE_HEIGHT), contentAlignment = Alignment.BottomCenter) {
            val color = Zayit.colors.textSecondary
            Text(title(index), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = color)
        }
        page()
    }
}

// The page [index], [width] wide and as tall as its proportions, its drawing (at [drawnPx] pixels wide) scaled to it;
// the paper's colour until it is drawn
@Composable
private fun PdfPage(
    reader: PdfiumReader,
    index: Int,
    width: Dp,
    drawnPx: Int,
    colors: ColorFilter?,
    marks: List<PageMark>?,
) {
    val (pageWidth, pageHeight) = reader.pageSize(index) ?: (1f to 1f)
    val bitmap by produceState(null as android.graphics.Bitmap?, reader, index, drawnPx) { value = reader.render(index, drawnPx) }
    Box(
        Modifier
            .width(width)
            .aspectRatio(pageWidth / pageHeight)
            .background(if (colors == null) PAPER else Zayit.colors.ground)
            .findMarks(marks),
    ) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = colors,
            )
        }
    }
}

// A page's paper before it is drawn
private val PAPER = androidx.compose.ui.graphics.Color.White

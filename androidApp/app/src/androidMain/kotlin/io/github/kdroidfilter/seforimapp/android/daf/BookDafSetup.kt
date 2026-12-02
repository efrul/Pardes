// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/BookDafSetup.kt (32144939,
// 0d6b5d0c, 17bbccad), same package and names for what it ports, word for word: a book's pages' letters, what lays
// their units out, the page's own size where the pages follow the view's width, and the pages' scale. Android: the
// daf's fonts, the pages' two a row and their width's fit are AppPrefs' (dafGemaraFont, dafCommentaryFont,
// pageSpreads, bookDafWide); the book's anchors are read from the APK's assets (UnitSetter's [assets]); their fit is
// told for the tab ([tabId]) to Android's PageFits (desktop's TellPageFit). No pointer at the pages' head (desktop's
// pointerAtHead): their buttons always show on Android, as desktop's do in touch mode.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.reader.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.pdf.PageFits
import io.github.kdroidfilter.seforimapp.features.pdf.ZOOM_ONE_WIDTH
import io.github.kdroidfilter.seforimapp.features.pdf.pageFit
import io.github.kdroidfilter.seforimapp.features.pdf.pageWidthAt
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor

// Pardes (request 21 of docs/DESKTOP_STAGE2.md): what a book's pages are set by and shown at (BookDafView): their
// letters, what lays their units out, their scale on the screen, and, since request 89 of docs/DESKTOP_STAGE3_PLAN.md
// ("הגדרות תצוגת רוחב ספר יהיו אמיתיות כלומר ישנו את הפריסה שלו ולא רק את הגודל שלו"), the page's own size where the
// pages follow the view's width: a page of the view's size at the zoom's letters, set again for it.

/** A page's running head, the room on its sides and below it. */
internal val BookDafHead = 36.dp
internal val BookDafPadding = 24.dp
internal val BookDafGap = 12.dp

/** The least a page that follows the view is, in points: a narrower or a shorter view scrolls it. */
private const val LEAST_PAGE_WIDTH = 240f
private const val LEAST_PAGE_HEIGHT = 280f

/** How long the view's size rests before the pages are set again for it: a pane dragged, the zoom's steps. */
private const val PAGE_SIZE_REST_MS = 150L

/** The least a point of a page that follows the view is, in pixels, however narrow its view. */
private const val LEAST_PER_POINT = 0.1f

/** How pages that follow their view's width share it: [columns] a row, at [perPoint] pixels a point. */
internal class WideFit(
    val columns: Int,
    val perPoint: Float,
)

/**
 * How pages that follow their view's width share a view [width] pixels wide, each with [padding] on its sides, at the
 * zoom's letters ([perPoint] pixels a point): two a row ([spreads]) only where each is as wide as the least page, else
 * one; and smaller letters where the view is narrower than the least page, as little smaller as it must. So the pages
 * are never cut by their view (the user's word on the testers' build, of two pages a pane opened beside them had cut:
 * "למה ככה הוא לא מתאים את עצמו?"): they kept the least page's width, half the view being narrower.
 */
internal fun wideFit(
    width: Float,
    perPoint: Float,
    spreads: Boolean,
    padding: Float,
): WideFit {
    fun room(columns: Int) = width / columns - 2 * padding
    val columns = if (spreads && room(2) >= LEAST_PAGE_WIDTH * perPoint) 2 else 1
    return WideFit(columns, minOf(perPoint, room(columns) / LEAST_PAGE_WIDTH).coerceAtLeast(LEAST_PER_POINT))
}

/** The daf's letters: the text's square ones, and the commentaries' ([style]: as one script around the text). */
@Composable
internal fun rememberDafLetters(style: BookDafStyle): DafLetters {
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val gemaraFont by prefs.dafGemaraFont.collectAsState()
    val commentaryFont by prefs.dafCommentaryFont.collectAsState()
    val gemara = dafFamily(gemaraFont)
    // Around the text the commentaries' columns are Rashi's and Tosafot's, in one script; a band has its own (BandLetters)
    val rashi = if (style.squareCommentary && style.layout == DafStyle.Around) gemara else dafFamily(commentaryFont)
    return remember(resolver, density, gemara, rashi) {
        DafLetters(TextMeasurer(resolver, density, LayoutDirection.Rtl, cacheSize = 0), density, gemara, rashi)
    }
}

/**
 * What lays out [book]'s units: a new one when the pages are to be set otherwise (the text's [diacritics], the fonts,
 * the [look]: the style, the page's size, the reader's commentators for the pages, their order and letters).
 */
@Composable
internal fun rememberUnitSetter(
    book: Book,
    commentators: DafCommentators,
    diacritics: DiacriticsMode,
    letters: DafLetters,
    look: BookDafLook,
): UnitSetter {
    val app = LocalContext.current.applicationContext as ZayitApplication
    // Each commentator's place, kept while the book is shown: a check moves none of the others
    val ranks = remember(book.id) { ConcurrentHashMap<Long, Int>() }
    return remember(book.id, diacritics, letters, look) {
        UnitSetter(app.libraryStore.repository(), book, commentators, diacritics, ranks, letters, look, app.assets)
    }
}

/**
 * The page's size where the pages follow the view's width (the fit at the view's width, AppPrefs' bookDafWide): as
 * wide as the [view] (half of it with two pages side by side, where two have the room: [wideFit]) and as tall, in
 * points at the [zoom]'s letters, which are a page's of [BOOK_DAF_WIDTH] at that zoom. So the fit sets the pages again
 * for the view, more words in a line and the wide page's columns, where it only made a page of the rules' size larger.
 * Null where the pages are the rules' own size; around the text they always are. The size is taken once the view has
 * rested at it.
 */
@Composable
internal fun rememberWidePage(
    view: Size,
    zoom: Float,
    style: BookDafStyle,
): DafPageSize? {
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val wide by prefs.bookDafWide.collectAsState()
    val spreads by prefs.pageSpreads.collectAsState()
    val density = LocalDensity.current
    if (!wide || style.layout != DafStyle.Bands) return null
    val around = with(density) { Size(2 * BookDafPadding.toPx(), (BookDafHead + BookDafGap).toPx()) }
    val fit = wideFit(view.width, with(density) { ZOOM_ONE_WIDTH.toPx() } * zoom / BOOK_DAF_WIDTH, spreads, around.width / 2)
    val target =
        DafPageSize(
            width = floor((view.width / fit.columns - around.width) / fit.perPoint).coerceAtLeast(LEAST_PAGE_WIDTH),
            height = floor((view.height - around.height) / fit.perPoint).coerceAtLeast(LEAST_PAGE_HEIGHT),
        )
    var page by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        delay(PAGE_SIZE_REST_MS)
        page = target
    }
    return page
}

/** A page's size on the screen: [perPoint] pixels a point, [columns] pages a row, their list [contentWidth] pixels wide. */
internal class PagesScale(
    val perPoint: Float,
    val columns: Int,
    val contentWidth: Float,
    val frame: PageFrame,
)

/**
 * The scale of the pages of [setter] in the [view], at the daf's [zoom]: a size, which no pane opened beside the pages
 * changes (request 73 of stage 3), two pages side by side sharing the view as a book open (the reader's button, as a
 * tractate's amudim); where the pages follow the view's width, the zoom is their letters' size alone, and they share
 * the view as [wideFit] has it. The zooms that fit a page of the rules' size in the view are told for the tab [tabId].
 */
@Composable
internal fun pagesScale(
    tabId: String,
    zoom: Float,
    view: Size,
    setter: UnitSetter,
): PagesScale {
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val density = LocalDensity.current
    val spreads by prefs.pageSpreads.collectAsState()
    val padding = with(density) { BookDafPadding.toPx() }
    val one = with(density) { ZOOM_ONE_WIDTH.toPx() }
    // Pages that follow the view share it as they were set for it: two a row only where two have the room
    val wide = if (setter.followsView) wideFit(view.width, zoom * one / BOOK_DAF_WIDTH, spreads, padding) else null
    val columns = wide?.columns ?: if (spreads) 2 else 1
    val frame = PageFrame(with(density) { BookDafHead.toPx() }, with(density) { BookDafGap.toPx() }, columns)
    val fit = pageFit(view.width / columns - 2 * padding, view.height, setter.tallAspect, columns, frame.head + frame.gap, one)
    // Desktop's TellPageFit: the fits told for the tab, the zoom kept within the view but where it is the letters' size
    SideEffect { PageFits.show(tabId, fit, capped = !setter.followsView) }
    DisposableEffect(tabId) { onDispose { PageFits.show(tabId, null) } }
    LaunchedEffect(Unit) { if (!prefs.hasDafZoom()) prefs.setDafZoom(fit.width) }
    val perPoint = wide?.perPoint ?: (pageWidthAt(zoom, columns, one).coerceAtLeast(1f) / BOOK_DAF_WIDTH)
    return PagesScale(perPoint, columns, maxOf(view.width, (setter.width * perPoint + 2 * padding) * columns), frame)
}

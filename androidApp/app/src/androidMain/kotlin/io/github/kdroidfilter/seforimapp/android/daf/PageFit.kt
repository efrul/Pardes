// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PageFit.kt (5a4758bc, 02d1a205, cda52339,
// e5454632, 0d6b5d0c), same package and names for what it ports, word for word: the daf's zoom a size, the fits of its
// pages in their view and the order the fit button goes through them. Android: [PageFits] an object where desktop's is
// in its Metro graph; desktop's AppSettings.shownDafZoom, zoomIn and zoomOut here ([shownDafZoom], [DafZoom]), with its
// PageFitButton's and PageSpreadsButton's choices ([rememberDafZoom]), for the reader's rail and its phone's size menu
// to draw, a book's own pages' fits with them ([bookModes]: their width sets them again for the view, BookDafSettings'
// wide, AppPrefs' bookDafWide); the width the zoom is kept within, desktop's AppSettings.pageWidths, is [PageFits]'
// [PageFits.widths].
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.icons.PageFitTwoThirds
import io.github.kdroidfilter.seforimapp.icons.PageFitWidth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import io.github.kdroidfilter.seforimapp.icons.PageFit as PageFitIcon

// Pardes (request 63 of the list after the third testers' build, docs/DESKTOP_STAGE3_PLAN.md: "צריך שגודל החלון יתאים
// לגודל הדף המוצג"; request 73 of the list after the public release: "כאשר סרגל צד נפתח למשל או מוסיפים מפרשים היחס של
// הדף משתנה... גם הגדרת רוחב וגובה נקבעת כיום לפי יחס המצב הנוכחי ולא אבסלוטית"): the pages' zoom is a size, as the
// text's is; the view's width and a whole page are zooms it is set to, once, as a PDF reader fits a page. The pages
// shown first fit their view's width. A pane opened beside them narrows them only as much as it must, and closed gives
// them their size back, unless they were zoomed wider than their view (request 79: "בפתיחת דברים בצד הגודל כן יקטן אבל
// רק כמה שצריך וידע להתאים את עצמו").

/** The width of a row of pages (a page, or two side by side) at the zoom's 1: the zoom is a size, not a share of the view. */
internal val ZOOM_ONE_WIDTH = 1000.dp

/** The width of each of [columns] pages a row at the daf's [zoom], in [one]'s unit ([ZOOM_ONE_WIDTH], dp by default). */
internal fun pageWidthAt(
    zoom: Float,
    columns: Int,
    one: Float = ZOOM_ONE_WIDTH.value,
): Float = zoom * one / columns

/**
 * The zooms that fit pages in their view: as wide as it ([width]), a whole page in it ([whole]), and two thirds of a
 * page in its height ([twoThirds], request 81), none wider than the view.
 */
@Immutable
internal data class PageFit(
    val width: Float,
    val whole: Float,
    val twoThirds: Float = whole,
)

/**
 * The [PageFit] of [columns] pages a row, each [share] wide at the view's width (its share of it), in a view [height]
 * tall: a page of [aspect] (its height over its width) whole in it, and two thirds of it, the room [around] it (its
 * title, the gaps) left aside, and no wider than the view; as wide as the view while the page's [aspect] is not known.
 * In [one]'s unit.
 */
internal fun pageFit(
    share: Float,
    height: Float,
    aspect: Float?,
    columns: Int,
    around: Float = 0f,
    one: Float = ZOOM_ONE_WIDTH.value,
): PageFit {
    val width = share * columns / one
    if (aspect == null || aspect <= 0f) return PageFit(width, width, width)
    val tall = (height - around).coerceAtLeast(1f) / aspect * columns / one
    return PageFit(width, minOf(width, tall), minOf(width, tall * TWO_THIRDS_TALL))
}

/**
 * The fits the end bar's button goes through, one a press (request 81 of docs/DESKTOP_STAGE3_PLAN.md: "להוסיף לגודל צורת
 * הדף מצב של שתי שליש מהעמוד נראה בגובה"): a whole page, two thirds of it, the view's width.
 */
internal enum class PageFitMode { WHOLE, TWO_THIRDS, WIDTH }

/** The zoom of [mode]. */
internal fun PageFit.zoomOf(mode: PageFitMode): Float =
    when (mode) {
        PageFitMode.WHOLE -> whole
        PageFitMode.TWO_THIRDS -> twoThirds
        PageFitMode.WIDTH -> width
    }

/**
 * The fits the button goes through, in their order, each zoom once, as near as the zoom's ends let them be: two thirds
 * of a page only between a whole page and the view's width (no wider than the view, it is its width), the width only
 * when wider than a whole page.
 */
internal fun PageFit.modes(): List<PageFitMode> {
    val whole = shown(PageFitMode.WHOLE)
    val twoThirds = shown(PageFitMode.TWO_THIRDS)
    val width = shown(PageFitMode.WIDTH)
    return buildList {
        add(PageFitMode.WHOLE)
        if (twoThirds - whole >= FIT_SLACK && width - twoThirds >= FIT_SLACK) add(PageFitMode.TWO_THIRDS)
        if (width - whole >= FIT_SLACK) add(PageFitMode.WIDTH)
    }
}

/** The fit pages at [zoom] are at, as near as the zoom's ends let them be; null at another zoom. */
internal fun PageFit.modeAt(zoom: Float): PageFitMode? = modes().firstOrNull { abs(zoom - shown(it)) < FIT_SLACK }

// The zoom of [mode] the pages can be shown at, within the zoom's ends
private fun PageFit.shown(mode: PageFitMode): Float = zoomOf(mode).coerceIn(AppPrefs.MIN_DAF_ZOOM, AppPrefs.MAX_DAF_ZOOM)

/** The fit a press of the button goes to from [zoom]: the one after the fit it is at, a whole page from none. */
internal fun PageFit.nextMode(zoom: Float): PageFitMode {
    val modes = modes()
    val at = modeAt(zoom)?.let(modes::indexOf) ?: -1
    return modes[(at + 1) % modes.size]
}

/**
 * The fits of a book's own pages (BookDafView), which their view's width does not make larger but sets again for it
 * (request 89 of docs/DESKTOP_STAGE3_PLAN.md: "הגדרות תצוגת רוחב ספר יהיו אמיתיות כלומר ישנו את הפריסה שלו ולא רק את
 * הגודל שלו"): a whole page and two thirds of it are zooms, of a page of the rules' size; the width is the pages
 * following the view's ([wide], BookDafSettings.wide), at whatever zoom.
 */
internal fun PageFit.bookModes(): List<PageFitMode> = (modes() - PageFitMode.WIDTH) + PageFitMode.WIDTH

/** The fit a book's own pages are at: the view's width while they follow it ([wide]), else a zoom's; null at none. */
internal fun PageFit.bookModeAt(
    zoom: Float,
    wide: Boolean,
): PageFitMode? = if (wide) PageFitMode.WIDTH else modeAt(zoom)?.takeIf { it != PageFitMode.WIDTH }

/** The fit a press of the button goes to on a book's own pages, from the one they are [at]. */
internal fun PageFit.nextBookMode(at: PageFitMode?): PageFitMode = bookModes().let { it[(it.indexOf(at) + 1) % it.size] }

/**
 * The fit of each tab's pages in their view, by the tab's id, as their view lays them out: a daf, a book's own pages;
 * and the width their zoom is kept within ([widths], desktop's AppSettings.pageWidths), none where the zoom is their
 * letters' size alone (a book's pages that follow the view's width).
 */
object PageFits {
    private val shown = MutableStateFlow<Map<String, PageFit>>(emptyMap())
    private val shownWidths = MutableStateFlow<Map<String, Float>>(emptyMap())

    internal val fits: StateFlow<Map<String, PageFit>> = shown.asStateFlow()
    internal val widths: StateFlow<Map<String, Float>> = shownWidths.asStateFlow()

    /** The pages of [tabId] fit their view so, or are no longer shown ([fit] null); their zoom kept within it if [capped]. */
    internal fun show(
        tabId: String,
        fit: PageFit?,
        capped: Boolean = true,
    ) {
        shown.update { fits ->
            when {
                fit == null -> fits - tabId
                fits[tabId] == fit -> fits
                else -> fits + (tabId to fit)
            }
        }
        val width = fit?.width?.takeIf { capped }
        shownWidths.update { widths ->
            when {
                width == null -> widths - tabId
                widths[tabId] == width -> widths
                else -> widths + (tabId to width)
            }
        }
    }
}

/**
 * The zoom pages are shown at in a view as wide as the zoom [width] makes them (null: not known): the daf's [zoom], no
 * wider than the view unless it was set wider ([wide]), so that a pane opened beside them narrows them only as much as
 * it must, and closed gives them their size back (request 79 of docs/DESKTOP_STAGE3_PLAN.md: "בפתיחת דברים בצד הגודל
 * כן יקטן אבל רק כמה שצריך וידע להתאים את עצמו"). Desktop's AppSettings.shownDafZoom.
 */
internal fun shownDafZoom(
    zoom: Float,
    wide: Boolean,
    width: Float?,
): Float = if (wide || width == null) zoom else minOf(zoom, width.coerceAtLeast(AppPrefs.MIN_DAF_ZOOM))

/**
 * The daf's zoom, its fit and its two pages, as the reader's buttons offer them while the tab [tabId] shows the daf
 * ([shown]), or a book's own pages ([book]); null while it does not, the buttons zooming the text then.
 */
@Composable
internal fun rememberDafZoom(
    tabId: String,
    shown: Boolean,
    book: Boolean = false,
): DafZoom? {
    if (!shown) return null
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val zoom by prefs.dafZoom.collectAsState()
    val wide by prefs.dafZoomWide.collectAsState()
    val spreads by prefs.pageSpreads.collectAsState()
    val bookWide by prefs.bookDafWide.collectAsState()
    val fits by PageFits.fits.collectAsState()
    val widths by PageFits.widths.collectAsState()
    val width = widths[tabId]
    return DafZoom(prefs, fits[tabId], shownDafZoom(zoom, wide, width), spreads, width, bookWide.takeIf { book })
}

/**
 * What the reader's buttons do to the daf (or a PDF book's pages) shown at [zoom] in a view its [fit] fits: zoom it by
 * desktop's levels from the zoom it is shown at, and the text with it, whose size the panes beside the daf are drawn in
 * (AppSettings.zoomIn, zoomOut, 95075991); fit a page in the view, a whole page, then two thirds of it in the view's
 * height, then the view's width, and again (PageFitButton, request 81); two pages side by side or one ([spreads],
 * PageSpreadsButton, request 47). The zoom is kept within the view's [width] (none: not kept); on a book's own pages
 * ([bookWide] not null: whether they follow the view's width), the width's fit sets them again for the view.
 */
internal class DafZoom(
    private val prefs: AppPrefs,
    private val fit: PageFit?,
    private val zoom: Float,
    val spreads: Boolean,
    private val width: Float? = fit?.width,
    private val bookWide: Boolean? = null,
) {
    // Pardes desktop's zoomIn and zoomOut of a reading view that shows its daf (95075991): the text, and the daf with it
    // to its next level, as the panes beside the daf are drawn in the text's size; a button stays on while either can
    private val text: Float get() = prefs.textSize.value

    val canZoomIn: Boolean get() = zoom < AppPrefs.MAX_DAF_ZOOM - ZOOM_LEVEL_SLACK || text < AppPrefs.MAX_TEXT_SIZE

    val canZoomOut: Boolean get() = zoom > AppPrefs.MIN_DAF_ZOOM + ZOOM_LEVEL_SLACK || text > AppPrefs.MIN_TEXT_SIZE

    fun zoomIn() {
        prefs.setTextSize(text + TEXT_SIZE_STEP)
        setFrom(AppPrefs.DAF_ZOOM_LEVELS.firstOrNull { it > zoom + ZOOM_LEVEL_SLACK } ?: AppPrefs.MAX_DAF_ZOOM)
    }

    fun zoomOut() {
        prefs.setTextSize(text - TEXT_SIZE_STEP)
        setFrom(AppPrefs.DAF_ZOOM_LEVELS.lastOrNull { it < zoom - ZOOM_LEVEL_SLACK } ?: AppPrefs.MIN_DAF_ZOOM)
    }

    // Desktop's setDafZoomFrom: wider than the view, it is kept so in a narrower one
    private fun setFrom(to: Float) = prefs.setDafZoom(to, wide = width?.let { to > it + ZOOM_LEVEL_SLACK } ?: false)

    fun toggleSpreads() = prefs.setPageSpreads(!spreads)

    // The fit the pages are at, and the one a press goes to: a book's own pages' (desktop's PageFitButton)
    private val at = if (bookWide != null) fit?.bookModeAt(zoom, bookWide) else fit?.modeAt(zoom)
    private val next = (if (bookWide != null) fit?.nextBookMode(at) else fit?.nextMode(zoom)) ?: PageFitMode.WHOLE

    /** On, its icon and its name those of the fit they are at; off at another zoom, a whole page's, which a press gives. */
    val atFit: Boolean get() = at != null
    val fitIcon: ImageVector get() = (at ?: PageFitMode.WHOLE).icon
    val fitLabel: String get() = (at ?: PageFitMode.WHOLE).label

    /** Where a press goes: its tooltip and its icon. */
    val fitTooltip: String get() = next.tooltip
    val nextFitIcon: ImageVector get() = next.icon

    fun nextFit() {
        if (bookWide != null) prefs.setBookDafWide(next == PageFitMode.WIDTH)
        if (bookWide == null || next != PageFitMode.WIDTH) fit?.let { prefs.setDafZoom(it.zoomOf(next)) }
    }
}

// A fit's name on the button, what its tooltip says a press gives, and its icon
private val PageFitMode.label: String
    get() =
        when (this) {
            PageFitMode.WHOLE -> PAGE_FIT
            PageFitMode.TWO_THIRDS -> PAGE_FIT_TWO_THIRDS
            PageFitMode.WIDTH -> PAGE_FIT_WIDTH
        }

private val PageFitMode.tooltip: String
    get() =
        when (this) {
            PageFitMode.WHOLE -> PAGE_FIT_TOOLTIP
            PageFitMode.TWO_THIRDS -> PAGE_FIT_TWO_THIRDS_TOOLTIP
            PageFitMode.WIDTH -> PAGE_FIT_WIDTH_TOOLTIP
        }

private val PageFitMode.icon: ImageVector
    get() =
        when (this) {
            PageFitMode.WHOLE -> PageFitIcon
            PageFitMode.TWO_THIRDS -> PageFitTwoThirds
            PageFitMode.WIDTH -> PageFitWidth
        }

/** A zoom a pinch left this close to a level is at that level (desktop's AppSettings.ZOOM_LEVEL_SLACK). */
internal const val ZOOM_LEVEL_SLACK = 0.005f

// Desktop's step of the text's size (increaseTextSize)
private const val TEXT_SIZE_STEP = 2f

// A zoom this close to a fit is at it
private const val FIT_SLACK = 0.005f

// Two thirds of a page in the view: the page half again as tall as the view
private const val TWO_THIRDS_TALL = 1.5f

// Desktop's strings (page_spreads*, page_fit*)
internal const val PAGE_SPREADS = "שני עמודים"
internal const val PAGE_SPREADS_TOOLTIP = "שני עמודים זה לצד זה, כספר פתוח: עמוד ב מימין ועמוד א משמאל"
private const val PAGE_FIT = "עמוד שלם"
private const val PAGE_FIT_TOOLTIP = "עמוד שלם בגובה החלונית"
private const val PAGE_FIT_TWO_THIRDS = "שני שלישים"
private const val PAGE_FIT_TWO_THIRDS_TOOLTIP = "שני שלישים מהעמוד בגובה החלונית"
private const val PAGE_FIT_WIDTH = "רוחב החלונית"
private const val PAGE_FIT_WIDTH_TOOLTIP = "הדפים ברוחב החלונית"

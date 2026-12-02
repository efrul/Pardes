// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PageFit.kt (5a4758bc, 02d1a205, cda52339,
// e5454632, 0d6b5d0c), same package and names for what it ports, word for word: the daf's zoom a size, the fits of its
// pages in their view and the order the fit button goes through them. Android: [PageFits] an object where desktop's is
// in its Metro graph; desktop's AppSettings.shownDafZoom, zoomIn and zoomOut here ([shownDafZoom], [DafZoom]), with its
// PageFitButton's and PageSpreadsButton's choices ([rememberDafZoom]), for the reader's rail and its phone's size menu
// to draw; the fits a book's own pages have are not ported with them.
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

/** The fit of each tab's pages in their view, by the tab's id, as their view lays them out: a daf. */
object PageFits {
    private val shown = MutableStateFlow<Map<String, PageFit>>(emptyMap())

    internal val fits: StateFlow<Map<String, PageFit>> = shown.asStateFlow()

    /** The pages of [tabId] fit their view so, or are no longer shown ([fit] null). */
    internal fun show(
        tabId: String,
        fit: PageFit?,
    ) {
        shown.update { fits ->
            when {
                fit == null -> fits - tabId
                fits[tabId] == fit -> fits
                else -> fits + (tabId to fit)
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
 * ([shown]); null while it does not, the buttons zooming the text then.
 */
@Composable
internal fun rememberDafZoom(
    tabId: String,
    shown: Boolean,
): DafZoom? {
    if (!shown) return null
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val zoom by prefs.dafZoom.collectAsState()
    val wide by prefs.dafZoomWide.collectAsState()
    val spreads by prefs.pageSpreads.collectAsState()
    val fits by PageFits.fits.collectAsState()
    return DafZoom(prefs, fits[tabId], shownDafZoom(zoom, wide, fits[tabId]?.width), spreads)
}

/**
 * What the reader's buttons do to the daf (or a PDF book's pages) shown at [zoom] in a view its [fit] fits: zoom it by
 * desktop's levels from the zoom it is shown at, and the text with it, whose size the panes beside the daf are drawn in
 * (AppSettings.zoomIn, zoomOut, 95075991); fit a page in the view, a whole page, then two thirds of it in the view's
 * height, then the view's width, and again (PageFitButton, request 81); two pages side by side or one ([spreads],
 * PageSpreadsButton, request 47).
 */
internal class DafZoom(
    private val prefs: AppPrefs,
    private val fit: PageFit?,
    private val zoom: Float,
    val spreads: Boolean,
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
    private fun setFrom(to: Float) = prefs.setDafZoom(to, wide = fit?.let { to > it.width + ZOOM_LEVEL_SLACK } ?: false)

    fun toggleSpreads() = prefs.setPageSpreads(!spreads)

    // The fit the pages are at, and the one a press goes to
    private val at = fit?.modeAt(zoom)
    private val next = fit?.nextMode(zoom) ?: PageFitMode.WHOLE

    /** On, its icon and its name those of the fit they are at; off at another zoom, a whole page's, which a press gives. */
    val atFit: Boolean get() = at != null
    val fitIcon: ImageVector get() = (at ?: PageFitMode.WHOLE).icon
    val fitLabel: String get() = (at ?: PageFitMode.WHOLE).label

    /** Where a press goes: its tooltip and its icon. */
    val fitTooltip: String get() = next.tooltip
    val nextFitIcon: ImageVector get() = next.icon

    fun nextFit() {
        fit?.let { prefs.setDafZoom(it.zoomOf(next)) }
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

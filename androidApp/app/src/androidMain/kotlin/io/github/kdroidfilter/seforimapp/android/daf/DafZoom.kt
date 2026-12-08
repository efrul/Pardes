// Android's own drawing of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PageFitButton.kt (TellPageFit,
// shownPageZoom, PageFitButton) and of its end bar's zoom and two pages (AppSettings.zoomIn, zoomOut, 95075991;
// PageSpreadsButton), on desktop's PageFit.kt, which Android compiles as it is (syncDesktopDaf): [TellPageFit] as
// desktop's, in ZayitApplication's [PageFits] and AppSettings; [rememberDafZoom], for the reader's rail and its phone's
// size menu to draw, the zoom the pages are shown at and what its buttons do ([DafZoom]), a book's own pages' fits with
// them (their width sets them again for the view, BookDafSettings' wide).
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafSettings
import io.github.kdroidfilter.seforimapp.icons.PageFitTwoThirds
import io.github.kdroidfilter.seforimapp.icons.PageFitWidth
import io.github.kdroidfilter.seforimapp.icons.PageFit as PageFitIcon

/**
 * The pages of [tabId] fit their view so ([fit]) while they are shown, for the reader's buttons and for the zoom they
 * are shown at ([rememberDafZoom]); the zoom never set yet, it is set to their view's width. Not [capped]: the zoom is
 * shown as it is, whatever the view's width (a book's pages that follow the view's width). Desktop's TellPageFit.
 */
@Composable
internal fun TellPageFit(
    tabId: String,
    fit: PageFit,
    capped: Boolean = true,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    SideEffect {
        app.pageFits.show(tabId, fit)
        app.appSettings.showPageWidth(tabId, fit.width.takeIf { capped })
    }
    DisposableEffect(tabId) {
        onDispose {
            app.pageFits.show(tabId, null)
            app.appSettings.showPageWidth(tabId, null)
        }
    }
    LaunchedEffect(Unit) { if (!app.prefs.hasDafZoom()) app.prefs.setDafZoom(fit.width) }
}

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
    val app = LocalContext.current.applicationContext as ZayitApplication
    val prefs = app.prefs
    val zoom by prefs.dafZoom.collectAsState()
    val wide by prefs.dafZoomWide.collectAsState()
    val spreads by prefs.pageSpreads.collectAsState()
    val bookWide by app.appSettings.flow(BookDafSettings.wide).collectAsState()
    val fits by app.pageFits.fits.collectAsState()
    val widths by app.appSettings.pageWidthsFlow.collectAsState()
    val width = widths[tabId]
    val shownZoom = AppSettings.shownDafZoom(zoom, wide, width)
    return DafZoom(prefs, app.appSettings, fits[tabId], shownZoom, spreads, width, bookWide.takeIf { book })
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
    private val settings: AppSettings,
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
        if (bookWide != null) settings[BookDafSettings.wide] = next == PageFitMode.WIDTH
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

// Desktop's strings (page_spreads*, page_fit*)
internal const val PAGE_SPREADS = DesktopStrings.pageSpreads
internal const val PAGE_SPREADS_TOOLTIP = DesktopStrings.pageSpreadsTooltip
private const val PAGE_FIT = DesktopStrings.pageFit
private const val PAGE_FIT_TOOLTIP = DesktopStrings.pageFitTooltip
private const val PAGE_FIT_TWO_THIRDS = DesktopStrings.pageFitTwoThirds
private const val PAGE_FIT_TWO_THIRDS_TOOLTIP = DesktopStrings.pageFitTwoThirdsTooltip
private const val PAGE_FIT_WIDTH = DesktopStrings.pageFitWidth
private const val PAGE_FIT_WIDTH_TOOLTIP = DesktopStrings.pageFitWidthTooltip

package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kdroidfilter.seforimapp.core.presentation.components.SelectableIconButtonWithToolip
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.showsBookDaf
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.icons.PageFit
import io.github.kdroidfilter.seforimapp.icons.PageFitTwoThirds
import io.github.kdroidfilter.seforimapp.icons.PageFitWidth
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.page_fit
import seforimapp.seforimapp.generated.resources.page_fit_tooltip
import seforimapp.seforimapp.generated.resources.page_fit_two_thirds
import seforimapp.seforimapp.generated.resources.page_fit_two_thirds_tooltip
import seforimapp.seforimapp.generated.resources.page_fit_width
import seforimapp.seforimapp.generated.resources.page_fit_width_tooltip

// The pages' fit in their view (PageFit.kt) as the end bar tells and shows it, kept apart from PageFit.kt, which Pardes
// for Android compiles as it is, with a drawing of its own (its DafZoom.kt).

/**
 * The pages of [tabId] fit their view so ([fit]) while they are shown, for the end bar's button and for the zoom they
 * are shown at ([shownPageZoom]); the zoom never set yet, it is set to their view's width. Not [capped]: the zoom is
 * shown as it is, whatever the view's width (a book's pages that follow the view's width, whose zoom is their
 * letters' size: request 89).
 */
@Composable
internal fun TellPageFit(
    tabId: String,
    fit: PageFit,
    capped: Boolean = true,
) {
    val graph = LocalAppGraph.current
    SideEffect {
        graph.pageFits.show(tabId, fit)
        graph.appSettings.showPageWidth(tabId, fit.width.takeIf { capped })
    }
    DisposableEffect(tabId) {
        onDispose {
            graph.pageFits.show(tabId, null)
            graph.appSettings.showPageWidth(tabId, null)
        }
    }
    LaunchedEffect(Unit) { if (!graph.appSettings.hasDafZoom()) graph.appSettings.setDafZoom(fit.width) }
}

/**
 * The zoom the pages of [tabId] are shown at: the daf's, no wider than their view unless it was set wider
 * ([AppSettings.shownDafZoom]), from the width their view tells ([TellPageFit]); the daf's while it tells none.
 */
@Composable
internal fun shownPageZoom(tabId: String): Float {
    val settings = LocalAppGraph.current.appSettings
    val zoom by settings.dafZoomFlow.collectAsState()
    val wide by settings.dafZoomWideFlow.collectAsState()
    val widths by settings.pageWidthsFlow.collectAsState()
    return AppSettings.shownDafZoom(zoom, wide, widths[tabId])
}

/**
 * The end bar's button under two pages', while the tab of [uiState] shows pages ([showsPages]): a press fits them in
 * the view, a whole page, then two thirds of it in the view's height, then the view's width, and again, as a PDF
 * reader's fit (request 81). On, its icon and its name those of the fit they are at; off at another zoom, a whole
 * page's, which a press gives; its tooltip says where a press goes.
 */
@Composable
fun PageFitButton(
    uiState: BookContentState,
    modifier: Modifier = Modifier,
) {
    if (!showsPages(uiState)) return
    val graph = LocalAppGraph.current
    val fits by graph.pageFits.fits.collectAsState()
    val zoom = shownPageZoom(uiState.tabId)
    val fit = fits[uiState.tabId]
    // A book's own pages: their width fit sets them again for the view (request 89)
    val book = showsBookDaf(uiState)
    val wide by graph.appSettings.flow(BookDafSettings.wide).collectAsState()
    val at = if (book) fit?.bookModeAt(zoom, wide) else fit?.modeAt(zoom)
    val shown = at ?: PageFitMode.WHOLE
    val next = (if (book) fit?.nextBookMode(at) else fit?.nextMode(zoom)) ?: PageFitMode.WHOLE
    SelectableIconButtonWithToolip(
        toolTipText = stringResource(next.tooltip),
        onClick = {
            if (book) graph.appSettings[BookDafSettings.wide] = next == PageFitMode.WIDTH
            if (!book || next != PageFitMode.WIDTH) fit?.let { graph.appSettings.setDafZoom(it.zoomOf(next)) }
        },
        isSelected = at != null,
        icon = shown.icon,
        label = stringResource(shown.label),
        modifier = modifier,
        enabled = fit != null,
        iconDescription = stringResource(shown.label),
    )
}

// A fit's name on the button, what its tooltip says a press gives, and its icon
private val PageFitMode.label: StringResource
    get() =
        when (this) {
            PageFitMode.WHOLE -> Res.string.page_fit
            PageFitMode.TWO_THIRDS -> Res.string.page_fit_two_thirds
            PageFitMode.WIDTH -> Res.string.page_fit_width
        }

private val PageFitMode.tooltip: StringResource
    get() =
        when (this) {
            PageFitMode.WHOLE -> Res.string.page_fit_tooltip
            PageFitMode.TWO_THIRDS -> Res.string.page_fit_two_thirds_tooltip
            PageFitMode.WIDTH -> Res.string.page_fit_width_tooltip
        }

private val PageFitMode.icon: ImageVector
    get() =
        when (this) {
            PageFitMode.WHOLE -> PageFit
            PageFitMode.TWO_THIRDS -> PageFitTwoThirds
            PageFitMode.WIDTH -> PageFitWidth
        }

@file:OptIn(ExperimentalNucleusApi::class)

package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nucleusframework.application.Satellite
import dev.nucleusframework.window.ControlButtonsDirection
import dev.nucleusframework.window.ExperimentalNucleusApi
import dev.nucleusframework.window.tao.DockSide
import dev.nucleusframework.window.tao.DockSplitterScope
import dev.nucleusframework.window.tao.SatellitePlacement
import dev.nucleusframework.window.tao.SatelliteScope
import dev.nucleusframework.window.tao.SatelliteWorkspace
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.rememberSearchShellActions
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.tabBookViewModel
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.tabSearchViewModel
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.tabUi
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookTextMenus
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FindResultsPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FindResultsSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.links.TabLinkSourcePane
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBookPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBooksPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.DetachedCommentators
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.LayoutState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.SplitDefaults
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.LocalPaneFocusKey
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.LocalPaneSatellite
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.CommentsPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.DetachedCommentatorPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.ReferencesPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.SourcesPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.TargumPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.isBookTextShown
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookdetails.BookDetailsPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.booktoc.BookTocPanel
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.booktoc.SearchBookTocPanel
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.categorytree.CategoryTreePanel
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.categorytree.SearchCategoryTreePanel
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.notes.NotesPanel
import io.github.kdroidfilter.seforimapp.features.search.area.SearchAreaPane
import io.github.kdroidfilter.seforimapp.features.search.area.rememberSearchAreaShown
import io.github.kdroidfilter.seforimapp.features.search.rememberSearchTreeToggle
import io.github.kdroidfilter.seforimapp.features.sefaria.topics.LineTopicsPane
import io.github.kdroidfilter.seforimapp.framework.desktop.DesktopSession
import io.github.kdroidfilter.seforimapp.framework.desktop.DockSizes
import io.github.kdroidfilter.seforimapp.framework.desktop.OpenWindow
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.jewel.foundation.theme.JewelTheme
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.book_list
import seforimapp.seforimapp.generated.resources.commentaries
import seforimapp.seforimapp.generated.resources.commentator_pane
import seforimapp.seforimapp.generated.resources.find_results_pane
import seforimapp.seforimapp.generated.resources.link_source_pane
import seforimapp.seforimapp.generated.resources.links
import seforimapp.seforimapp.generated.resources.notes_pane
import seforimapp.seforimapp.generated.resources.references
import seforimapp.seforimapp.generated.resources.related_book_pane
import seforimapp.seforimapp.generated.resources.related_books
import seforimapp.seforimapp.generated.resources.search_area_pane
import seforimapp.seforimapp.generated.resources.search_book_details
import seforimapp.seforimapp.generated.resources.sefaria_topics_pane
import seforimapp.seforimapp.generated.resources.sources
import seforimapp.seforimapp.generated.resources.table_of_contents
import kotlin.math.roundToInt

/**
 * One pane of the reader: a dock satellite of its window, drawing the window's selected tab.
 *
 * The panes sit where the reader's split panes had them. [navigation] panes (book tree, contents,
 * notes) are columns of the window's outer dock, running its full height on the start side (the
 * right, in Hebrew); the line panes (links, commentaries, sources) belong to the inner dock around
 * the text, above its breadcrumb. [fixed] panes are the reader's furniture: they cannot float, move
 * side or be reordered, and no pane can be dropped in front of them — they can still be hidden and
 * resized. A side's panes come in the order of their buttons in the reader's bar: the first one at the side's edge
 * (beside the bar), or at the start of the row under the text.
 *
 * [standard] are the panes every window has; a [Commentator] pane exists for each commentator split off the
 * commentaries pane.
 */
sealed class ReaderPane(
    val id: String,
    val title: StringResource,
    val home: SatellitePlacement.Docked,
    val toggle: BookContentEvent,
    val navigation: Boolean,
    val fixed: Boolean = false,
) {
    data object Tree : ReaderPane(
        "tree",
        Res.string.book_list,
        SatellitePlacement.Docked(DockSide.Right, order = 0, extent = 150.dp),
        toggle = BookContentEvent.ToggleBookTree,
        navigation = true,
        fixed = true,
    )

    data object Toc : ReaderPane(
        "toc",
        Res.string.table_of_contents,
        SatellitePlacement.Docked(DockSide.Right, order = 1, extent = 120.dp),
        toggle = BookContentEvent.ToggleToc,
        navigation = true,
        fixed = true,
    )

    data object Notes : ReaderPane(
        "notes",
        Res.string.notes_pane,
        SatellitePlacement.Docked(DockSide.Right, order = 2, extent = 220.dp),
        toggle = BookContentEvent.ToggleNotes,
        navigation = true,
    )

    // Pardes: the related books of the tab's book (RelatedBooksPane), a column beside the start bar as the book tree and
    // the contents (the user's word of 2026-12-09: "העיצוב של תפריט ספרים קרובים יהיה כשל תפריט צד כמו עץ תוכן עניינים"):
    // while the tab lists them, beside the notes, sized by the dock
    data object RelatedBooks : ReaderPane(
        "related-books",
        Res.string.related_books,
        SatellitePlacement.Docked(DockSide.Right, order = 3, extent = 220.dp),
        toggle = BookContentEvent.ToggleRelatedBooks,
        navigation = true,
    )

    data object Targum : ReaderPane(
        "targum",
        Res.string.links,
        SatellitePlacement.Docked(DockSide.Left, order = 1, extent = 220.dp),
        toggle = BookContentEvent.ToggleTargum,
        navigation = false,
    )

    data object Comments : ReaderPane(
        "comments",
        Res.string.commentaries,
        SatellitePlacement.Docked(DockSide.Bottom, order = 1, extent = 220.dp, weight = 2f),
        toggle = BookContentEvent.ToggleCommentaries,
        navigation = false,
    )

    data object Sources : ReaderPane(
        "sources",
        Res.string.sources,
        SatellitePlacement.Docked(DockSide.Bottom, order = 0, extent = 120.dp),
        toggle = BookContentEvent.ToggleSources,
        navigation = false,
    )

    // The book's details (authors, parts): sized by the dock, no split percentage of its own
    data object BookDetails : ReaderPane(
        "book-details",
        Res.string.search_book_details,
        SatellitePlacement.Docked(DockSide.Left, order = 0, extent = 280.dp),
        toggle = BookContentEvent.ToggleBookDetails,
        navigation = false,
    )

    // The places that refer to the line: a column by default, a row of columns once docked under the text
    data object References : ReaderPane(
        "references",
        Res.string.references,
        SatellitePlacement.Docked(DockSide.Left, order = 2, extent = 400.dp),
        toggle = BookContentEvent.ToggleReferences,
        navigation = false,
    )

    // Every match of the book's find, under its contents' entries (request 55 of docs/DESKTOP_STAGE3_PLAN.md): while
    // the find bar searches, sized by the dock, on the text's right beside the contents
    data object FindResults : ReaderPane(
        "find-results",
        Res.string.find_results_pane,
        SatellitePlacement.Docked(DockSide.Right, order = 1, extent = 320.dp),
        toggle = BookContentEvent.ToggleFindResults,
        navigation = false,
    )

    // Pardes: the topics of the line, from Sefaria (LineTopicsPane): each tab its own, beside the references
    data object Topics : ReaderPane(
        "topics",
        Res.string.sefaria_topics_pane,
        SatellitePlacement.Docked(DockSide.Left, order = 3, extent = 320.dp),
        toggle = BookContentEvent.ToggleTopics,
        navigation = false,
    )

    // Pardes: the area beside a search's results (SearchAreaPane): what its query names and the sources its first
    // results link to, which the reader moves and sizes as any pane (the user's word, 2026-11-27: "שיוכלו לשלוט בגובה
    // ומיקום חלונית הנושאים"); a column beside the passage at first, sized by the dock
    data object SearchArea : ReaderPane(
        "search-area",
        Res.string.search_area_pane,
        SatellitePlacement.Docked(DockSide.Left, order = 4, extent = 340.dp),
        toggle = BookContentEvent.ToggleSearchArea,
        navigation = false,
    )

    // Pardes: the source a link of the texts was followed to, read beside the text or a search's results of the tab it
    // was clicked in rather than in a new tab (request 114 of stage 3, LinkSourcePane): while the tab reads one
    data object LinkSource : ReaderPane(
        "link-source",
        Res.string.link_source_pane,
        SatellitePlacement.Docked(DockSide.Left, order = 5, extent = 340.dp),
        toggle = BookContentEvent.ToggleLinkSource,
        navigation = false,
    )

    // Pardes: the related book a tab reads, at the place parallel to its line, following it (RelatedBookPane, the user's
    // word of 2026-12-09 on the related books: "את הלשונית של המפרש הקרוב יהיה ניתן להזיז למקום כמו המפרשים"): while the
    // tab reads one, beside the link pane
    data object Related : ReaderPane(
        "related-book",
        Res.string.related_book_pane,
        SatellitePlacement.Docked(DockSide.Left, order = 6, extent = 340.dp),
        toggle = BookContentEvent.ToggleRelatedBook,
        navigation = false,
    )

    /**
     * A commentator split off the commentaries pane ([name], DetachedCommentators), in a pane of its own: torn off
     * the commentaries pane by its column's header, it opens where it is dropped, and from there it moves as any line
     * pane. Its satellite is keyed by the name ([commentatorPaneId]), so the place it was given is the commentator's.
     * It is sized by the dock, never by the tab's split percentages. Closing it gives the commentator back to the
     * commentaries.
     */
    data class Commentator(
        val name: String,
    ) : ReaderPane(
            commentatorPaneId(name),
            Res.string.commentator_pane,
            commentatorHome(0),
            toggle = BookContentEvent.CloseCommentatorPane(name),
            navigation = false,
        )

    /** What the tab is told when the dock itself opens ([opened]) or closes this pane. */
    fun followEvent(opened: Boolean): BookContentEvent =
        if (this is Commentator && opened) BookContentEvent.DetachCommentator(name) else toggle

    /** This pane's satellite id in the dock of window [groupId]: every window has its own docks. */
    fun idIn(groupId: String): String = "$groupId-$id"

    fun workspaceIn(
        session: DesktopSession,
        groupId: String,
    ): SatelliteWorkspace = session.panesOf(groupId, navigation)

    companion object {
        /** The panes every reader window has, in their declaration order. */
        val standard: List<ReaderPane> by lazy {
            listOf(
                Tree,
                Toc,
                Notes,
                RelatedBooks,
                Targum,
                Comments,
                Sources,
                BookDetails,
                References,
                FindResults,
                Topics,
                SearchArea,
                LinkSource,
                Related,
            )
        }

        /** The commentator pane whose satellite in window [groupId] is [satelliteId], null for any other satellite. */
        fun commentatorOf(
            groupId: String,
            satelliteId: String,
        ): Commentator? =
            satelliteId
                .removePrefix("$groupId-")
                .takeIf { it.length < satelliteId.length }
                ?.let(::commentatorNameOf)
                ?.let(::Commentator)
    }
}

/**
 * Where the [index]th split-off commentator's pane opens when nothing placed it yet (a session reopened): spread
 * around the text, so that it keeps its width — the first on its left (after the links), the second on its right, the
 * next ones in the row under it, after the commentaries.
 */
fun commentatorHome(index: Int): SatellitePlacement.Docked =
    when (index) {
        0 -> SatellitePlacement.Docked(DockSide.Left, order = 3, extent = 320.dp)
        1 -> SatellitePlacement.Docked(DockSide.Right, order = 0, extent = 320.dp)
        else -> SatellitePlacement.Docked(DockSide.Bottom, order = index, extent = 220.dp)
    }

/** The navigation column is the start side of the window, as the split panes had it. */
private val NavigationDockSides = setOf(DockSide.Right)

/** Around the text: anywhere but its top, which is the tab strip's side. */
private val LineDockSides = setOf(DockSide.Left, DockSide.Right, DockSide.Bottom)

/** The navigation panes are columns, not a stack. */
val NavigationLayeredSides = setOf(DockSide.Right)

/** Beside the text, the line panes are columns next to each other, not a stack; under it they share the row. */
val LineLayeredSides = setOf(DockSide.Left, DockSide.Right)

/** The commentaries run under the text and the links, as the vertical split did. */
val LineSideOrder = listOf(DockSide.Bottom, DockSide.Left, DockSide.Right, DockSide.Top)

/**
 * Pardes: the sides a pane dropped at the window's very edge runs the full length of (Nucleus's outer band), taking the
 * corners from the panes beside it; dropped beside the text, it stays where [LineSideOrder] puts its side.
 */
val LineOuterBandSides = setOf(DockSide.Left, DockSide.Right, DockSide.Bottom)

/**
 * The panes of one reader window, declared at application scope so they belong to the window, not
 * to a tab: a tab change creates or destroys no panel, it changes what the panels draw and which
 * are open — each tab keeps its own open panes (its ViewModel's visibility flags).
 *
 * Besides the [ReaderPane.standard] panes, a commentator's pane is declared while the selected tab shows the
 * commentator in it, or while the commentator's header is on screen in the commentaries pane, from where it can be
 * torn off ([CommentatorTearOffs]). A pane declared once stays known to the dock with its place, whether declared or
 * not.
 */
@Composable
fun WindowPanes(window: OpenWindow) {
    val session = window.session
    val groupId = window.groupId
    val scope = rememberCoroutineScope()
    val tearOffs =
        remember(session, groupId) {
            CommentatorTearOffs(session.panesOf(groupId, navigation = false), groupId, scope)
        }
    PaneSync(window, session, groupId)
    val detached = selectedTabDetachedCommentators(session, groupId)
    val commentators = detached + tearOffs.names.filter { it !in detached }
    val panes = ReaderPane.standard + commentators.map(ReaderPane::Commentator)
    for (pane in panes) {
        key(pane) {
            val commentator = pane as? ReaderPane.Commentator
            val sides = if (pane.navigation) NavigationDockSides else LineDockSides
            // Pardes: the find results pane stays in its window, as the contents beside it (the user's word, 2026-11-20:
            // "אפשר לבטל פתח בחלון נפרד"); a window of its own had no OpenWindow for its type-to-search
            val floatable = !pane.fixed && pane != ReaderPane.FindResults
            Satellite(
                workspace = pane.workspaceIn(session, groupId),
                id = pane.idIn(groupId),
                // A split-off commentator's pane is called by its commentator's name
                title = commentator?.name ?: stringResource(pane.title),
                // Read once, when the dock first meets the commentator: from then on its place is its own. Pardes: the
                // place the pane had when the window was saved first
                initialPlacement =
                    session.savedPlacement(groupId, pane.id, sides, floatable = floatable)
                        ?: commentator?.let { commentatorHome(commentators.indexOf(it.name)) }
                        ?: pane.home,
                initiallyOpen = false,
                dockSides = sides,
                floatable = floatable,
                reorderable = !pane.fixed,
                // Zayit's windows are usually maximized: a pane pulled out stays on screen.
                hideWhileOwnerFullscreenOrMaximized = false,
                // The pane draws its own header (PaneHeader), which is also its grip.
                header = {},
                // On Wayland the floating bar moves the window; the pane docks from its header's Dock button.
                floatingBarMovesWindow = true,
                // The controls where the main window has them: the OS side, not the RTL content's.
                controlButtonsDirection = ControlButtonsDirection.SystemNative,
            ) {
                CompositionLocalProvider(LocalPaneSatellite provides this, LocalCommentatorTearOffs provides tearOffs) {
                    PaneBody(session, groupId, pane)
                }
            }
        }
    }
}

/** What the selected tab wants shown, and where its toggles go. */
private class PaneDemand(
    val tabId: String?,
    val panes: Set<ReaderPane>,
    val onEvent: (BookContentEvent) -> Unit,
    val layout: LayoutState? = null,
)

/** One reading of everything the sync depends on. */
private class PaneFrame(
    val demand: PaneDemand,
    val registered: Set<ReaderPane>,
    val open: Set<ReaderPane>,
    val sizes: DockSizes?,
    /** Docked thickness of every open pane, in px. */
    val extents: Map<ReaderPane, Int>,
    // Read in the snapshot so a percentage change re-emits.
    val positions: List<Float>,
)

/**
 * Keeps the window's docks equal to the selected tab, as its split panes were: which panes are
 * open (the tab's visibility flags) and how big (the tab's split percentages, with SplitPane's own
 * px mapping). A tab change or a toolbar toggle sizes then opens / closes satellites — a pane opens
 * at its size; a pane closed from the dock itself, or a splitter dragged, is written back to the tab.
 * [OpenWindow.panesReadyFor] names the tab once the docks have laid out as planned: its text lays
 * out only then, in its final frame.
 */
@OptIn(ExperimentalSplitPaneApi::class)
@Composable
private fun PaneSync(
    window: OpenWindow,
    session: DesktopSession,
    groupId: String,
) {
    val demand = rememberUpdatedState(selectedTabDemand(session, groupId))
    val splitterDp = 0f
    val focusRequests = LocalAppGraph.current.paneFocusRequests
    LaunchedEffect(window, session, groupId, splitterDp) {
        val effectScope = this
        var saveJob: Job? = null

        fun workspace(pane: ReaderPane) = pane.workspaceIn(session, groupId)

        fun entry(pane: ReaderPane) = workspace(pane).satellite(pane.idIn(groupId))

        // Every pane the docks know: the standard ones, and each commentator pane ever declared in this window.
        fun knownPanes(): List<ReaderPane> =
            ReaderPane.standard +
                session
                    .panesOf(groupId, navigation = false)
                    .satellites
                    .mapNotNull { ReaderPane.commentatorOf(groupId, it.id) }

        // The tab's split percentages size a line pane only on its home side: moved elsewhere, its size is the
        // dock's own, else two panes sharing one percentage would resize each other. A commentator's pane is always
        // the dock's.
        fun sizedByTab(pane: ReaderPane): Boolean =
            pane !is ReaderPane.Commentator &&
                (pane.navigation || (entry(pane)?.placement as? SatellitePlacement.Docked)?.side == pane.home.side)

        // The navigation column and the line panes beside the text are layered (each pane its own width); the
        // line panes under the text split their row.
        fun layered(pane: ReaderPane): Boolean {
            val side = (entry(pane)?.placement as? SatellitePlacement.Docked)?.side ?: pane.home.side
            return pane.navigation || side in LineLayeredSides
        }

        fun extentDpOf(pane: ReaderPane): Float? {
            val docked = entry(pane)?.takeIf { it.isOpen }?.placement as? SatellitePlacement.Docked ?: return null
            return if (layered(pane)) docked.extent?.value else workspace(pane).dockExtent(docked.side).value
        }

        fun setExtent(
            pane: ReaderPane,
            px: Int,
            density: Float,
        ) {
            val extent = (px / density).dp
            if (layered(pane)) {
                workspace(pane).setDockedExtent(pane.idIn(groupId), extent)
            } else {
                val side = (entry(pane)?.placement as? SatellitePlacement.Docked)?.side ?: pane.home.side
                workspace(pane).setDockExtent(side, extent)
            }
        }

        var applied: Pair<String?, Set<ReaderPane>>? = null
        var appliedRegistered = emptySet<ReaderPane>()
        var sized = HashMap<ReaderPane, Int>()
        // The tab's panes the last follow-up was sent for: the toggles apply at once, but `demand` only catches up at
        // the next recomposition, and every frame until then (the toggles move split states) would toggle back.
        var followed: Set<ReaderPane>? = null
        window.panesReadyFor = null
        snapshotFlow {
            val registered = knownPanes().filter { entry(it) != null }.toSet()
            val open = registered.filter { entry(it)?.isOpen == true }.toSet()
            val sizes = window.dockSizes
            val extents =
                if (sizes == null) {
                    emptyMap()
                } else {
                    open.mapNotNull { pane -> extentDpOf(pane)?.let { pane to (it * sizes.density).roundToInt() } }.toMap()
                }
            PaneFrame(
                demand.value,
                registered,
                open,
                sizes,
                extents,
                demand.value.layout
                    ?.let(::splitPositions)
                    .orEmpty(),
            )
        }.collect { frame ->
            val current = frame.demand
            val sizes = frame.sizes
            val layout = current.layout
            val wanted = current.tabId to current.panes
            val splitter = sizes?.let { (splitterDp * it.density).roundToInt() } ?: 0
            if (wanted != applied || frame.registered != appliedRegistered) {
                // Wait for the dock to be measured: a pane opens at its size or not at all.
                if (sizes == null && current.panes.isNotEmpty()) return@collect
                window.panesReadyFor = null
                val planned = current.panes intersect frame.registered
                if (sizes != null && layout != null) {
                    sized = HashMap(plannedExtents(layout, sizes, planned.filter(::sizedByTab).toSet(), splitter))
                    sized.forEach { (pane, px) -> setExtent(pane, px, sizes.density) }
                }
                for (pane in frame.registered) {
                    if (pane in current.panes) workspace(pane).open(pane.idIn(groupId)) else workspace(pane).close(pane.idIn(groupId))
                }
                // Pardes: the book tree or contents the tab just opened takes the keyboard's focus (request 47 of stage 3)
                applied?.takeIf { it.first == current.tabId }?.let { (_, before) ->
                    focusRequests.opened((current.panes - before).filter { it.navigation }.map { it.idIn(groupId) })
                }
                applied = wanted
                appliedRegistered = frame.registered
                // Nothing moved (a tab with the same panes at the same sizes): no new frame will come, so go on to
                // mark the tab ready now — waiting would leave its text on the loader for good.
                val unchanged =
                    frame.open == planned &&
                        (sizes == null || layout == null || sized.all { (pane, px) -> frame.extents[pane] == px })
                if (!unchanged) return@collect
            }
            val expected = current.panes intersect frame.registered
            if (frame.open != expected) {
                // The user closed (or opened) a pane from the dock — a commentator torn off the commentaries opens his:
                // follow on the tab, once per tab state.
                if (followed != current.panes) {
                    followed = current.panes
                    (frame.open - expected).forEach { current.onEvent(it.followEvent(opened = true)) }
                    (expected - frame.open).forEach { current.onEvent(it.followEvent(opened = false)) }
                }
                return@collect
            }
            followed = null
            if (sizes == null || layout == null) {
                window.panesReadyFor = current.tabId
                return@collect
            }
            val targets = plannedExtents(layout, sizes, frame.open.filter(::sizedByTab).toSet(), splitter)
            // Pardes: a pane beside the text that the dock sizes takes 40% of their width at most. Pulled out into a
            // window and docked back at a side, a pane kept the window's width, which may be all of the dock's: the
            // text, or the passage beside a search's results, went under it (the search's area, out from under them)
            val widest = (sizes.innerWidthPx * MAX_SIDE_SHARE).roundToInt()
            val tooWide = frame.open.filter { it !in targets && !it.navigation && layered(it) && (frame.extents[it] ?: 0) > widest }
            if (tooWide.isNotEmpty()) {
                tooWide.forEach { setExtent(it, widest, sizes.density) }
                return@collect
            }
            var dragged = false
            var settled = true
            for (pane in frame.open) {
                val extent = frame.extents[pane] ?: continue
                val target = targets[pane] ?: continue
                val last = sized[pane]
                if (last != null && extent != last) {
                    // A splitter drag: the tab takes the new proportion.
                    writeBack(pane, extent, layout, sizes, frame.extents, splitter)
                    sized[pane] = extent
                    dragged = true
                } else if (extent != target) {
                    setExtent(pane, target, sizes.density)
                    sized[pane] = target
                    settled = false
                }
            }
            // Saved once the drag settles, as the split panes did (300 ms debounce).
            if (dragged) {
                saveJob?.cancel()
                saveJob = saveLater(effectScope) { current.onEvent(BookContentEvent.SaveState) }
            }
            // Ready once the inner dock has been measured around the planned columns. Pardes: the related books' column,
            // which the tab does not size, at the dock's own width
            val innerPlanned = innerWidthPx(sizes, frame.extents + targets, frame.open, splitter)
            if (settled && sizes.innerWidthPx == innerPlanned) window.panesReadyFor = current.tabId
        }
    }
}

@Composable
private fun selectedTabDemand(
    session: DesktopSession,
    groupId: String,
): PaneDemand {
    val item = session.group(groupId)?.selectedId?.let(session::item) ?: return PaneDemand(null, emptySet(), onEvent = {})
    val tabId = item.destination.tabId
    return key(tabId) {
        when (val destination = item.destination) {
            is TabsDestination.Home, is TabsDestination.BookContent, is TabsDestination.Search -> {
                val viewModel = tabBookViewModel(session.ownerOf(tabId), destination)
                val uiState by viewModel.uiState.collectAsState()
                val bookDetails by LocalAppGraph.current.appSettings.bookDetailsPaneFlow
                    .collectAsState()
                val findResults = rememberFindResultsShown(tabId)
                // Pardes: a search's tree of books, shown in the tab it was asked for in (request 97 of stage 3)
                val searchTree = LocalAppGraph.current.searchTrees.isShown(tabId)
                // Pardes: the area beside a search's results, while its search names something or links to sources
                val area = (destination as? TabsDestination.Search)?.let { rememberSearchAreaShown(session.ownerOf(tabId), it) } == true
                // Pardes: the source a link of the tab's text or results was followed to (request 114 of stage 3)
                val linkSources = LocalAppGraph.current.linkSources
                // Pardes: the related book the tab reads, while it reads the book it was picked from
                val readings = LocalAppGraph.current.relatedBooks.readings
                val bookId = uiState.navigation.selectedBook?.id
                LaunchedEffect(tabId, bookId) { bookId?.let { readings.keepFor(tabId, it) } }
                PaneDemand(
                    tabId,
                    desiredPanes(uiState, isSearch = destination is TabsDestination.Search, bookDetails = bookDetails, searchTree) +
                        findResultsPane(uiState, findResults && destination !is TabsDestination.Search) +
                        topicsPane(uiState) +
                        searchAreaPane(uiState, area) +
                        setOfNotNull(ReaderPane.LinkSource.takeIf { linkSources.of(tabId) != null }) +
                        setOfNotNull(ReaderPane.Related.takeIf { bookId != null && readings.of(tabId)?.fromBookId == bookId }) +
                        setOfNotNull(
                            ReaderPane.RelatedBooks.takeIf {
                                destination !is TabsDestination.Search && bookId != null && readings.isListShown(tabId)
                            },
                        ),
                    // Pardes: the link pane closed from the dock lets its source go, which is the tab's in LinkSources; so
                    // does the related book's pane its book, the tab's in RelatedReadings, where the related books' pane is
                    // shown and hidden
                    { event ->
                        when (event) {
                            BookContentEvent.ToggleLinkSource -> linkSources.close(tabId)
                            BookContentEvent.ToggleRelatedBook -> readings.close(tabId)
                            BookContentEvent.ToggleRelatedBooks -> readings.toggleList(tabId)
                            else -> viewModel.onEvent(event)
                        }
                    },
                    uiState.layout,
                )
            }
            else -> PaneDemand(tabId, emptySet(), onEvent = {})
        }
    }
}

/** The commentators the selected tab shows in panes of their own; read apart so a scroll recomposes nothing. */
@Composable
private fun selectedTabDetachedCommentators(
    session: DesktopSession,
    groupId: String,
): List<String> {
    val item = session.group(groupId)?.selectedId?.let(session::item) ?: return emptyList()
    val tabId = item.destination.tabId
    return key(tabId) {
        when (val destination = item.destination) {
            is TabsDestination.Home, is TabsDestination.BookContent, is TabsDestination.Search -> {
                val uiState = tabBookViewModel(session.ownerOf(tabId), destination).uiState.collectAsState()
                val detached by remember(uiState) {
                    derivedStateOf { DetachedCommentators.names(uiState.value.content.detachedCommentators) }
                }
                detached
            }
            else -> emptyList()
        }
    }
}

private fun saveLater(
    @StructuredScope scope: CoroutineScope,
    save: () -> Unit,
): Job =
    scope.launch {
        delay(SAVE_DEBOUNCE_MS)
        save()
    }

private const val SAVE_DEBOUNCE_MS = 300L

// Pardes: the most of their width a pane beside the text takes when the dock sizes it: a search's results and their
// passage keep the rest
private const val MAX_SIDE_SHARE = 0.4f

@OptIn(ExperimentalSplitPaneApi::class)
private fun splitPositions(layout: LayoutState): List<Float> =
    listOf(
        layout.mainSplitState.positionPercentage,
        layout.tocSplitState.positionPercentage,
        layout.notesSplitState.positionPercentage,
        layout.targumSplitState.positionPercentage,
        layout.contentSplitState.positionPercentage,
    )

/** The inner dock's width once the navigation columns [open] have [extents]: the old content column. */
private fun innerWidthPx(
    sizes: DockSizes,
    extents: Map<ReaderPane, Int>,
    open: Set<ReaderPane>,
    splitter: Int,
): Int =
    sizes.outerWidthPx -
        ReaderPane.standard.filter { it.navigation && it in open }.sumOf { (extents[it] ?: 0) + splitter }

/**
 * The px thickness of every pane in [open] for [layout]'s split positions — Compose `SplitPane`'s
 * own mapping: the first pane is `round(min₁ × (1 − p) + max × p)` with
 * `max = container − min₂ − splitter` (never under `min₁`). Each navigation column splits what
 * the previous left; the line panes were the second half of their split, in the content column.
 */
@OptIn(ExperimentalSplitPaneApi::class)
private fun plannedExtents(
    layout: LayoutState,
    sizes: DockSizes,
    open: Set<ReaderPane>,
    splitter: Int,
): Map<ReaderPane, Int> {
    fun px(dp: Float): Int = (dp * sizes.density).roundToInt()

    fun first(
        pane: ReaderPane,
        container: Int,
    ): Int {
        val min = px(pane.firstMin)
        val max = (container - px(SPLIT_SECOND_MIN_DP) - splitter).coerceAtLeast(min)
        val p = pane.position(layout)
        return (min * (1 - p) + max * p).roundToInt()
    }
    val result = HashMap<ReaderPane, Int>()
    var column = sizes.outerWidthPx
    for (pane in listOf(ReaderPane.Tree, ReaderPane.Toc, ReaderPane.Notes)) {
        if (pane !in open) continue
        val extent = first(pane, column)
        result[pane] = extent
        column -= extent + splitter
    }
    for (pane in listOf(ReaderPane.Targum, ReaderPane.Comments, ReaderPane.Sources)) {
        if (pane !in open) continue
        val container = if (pane == ReaderPane.Targum) column else sizes.innerHeightPx
        result[pane] = container - splitter - first(pane, container)
    }
    return result
}

@OptIn(ExperimentalSplitPaneApi::class)
private fun writeBack(
    pane: ReaderPane,
    extent: Int,
    layout: LayoutState,
    sizes: DockSizes,
    extents: Map<ReaderPane, Int>,
    splitter: Int,
) {
    fun px(dp: Float): Int = (dp * sizes.density).roundToInt()
    var column = sizes.outerWidthPx
    for (nav in listOf(ReaderPane.Tree, ReaderPane.Toc, ReaderPane.Notes)) {
        if (nav == pane) break
        extents[nav]?.let { column -= it + splitter }
    }
    val container =
        when {
            pane.navigation -> column
            pane == ReaderPane.Targum -> sizes.innerWidthPx
            else -> sizes.innerHeightPx
        }
    val min = px(pane.firstMin)
    val max = (container - px(SPLIT_SECOND_MIN_DP) - splitter).coerceAtLeast(min)
    val first = if (pane.navigation) extent else container - splitter - extent
    val ratio = if (max == min) 0f else ((first - min).toFloat() / (max - min)).coerceIn(0f, 1f)
    when (pane) {
        ReaderPane.Tree -> layout.mainSplitState.positionPercentage = ratio
        ReaderPane.Toc -> layout.tocSplitState.positionPercentage = ratio
        ReaderPane.Notes -> layout.notesSplitState.positionPercentage = ratio
        ReaderPane.Targum -> layout.targumSplitState.positionPercentage = ratio
        ReaderPane.Comments, ReaderPane.Sources -> layout.contentSplitState.positionPercentage = ratio
        // Never planned (see plannedExtents): their size is the dock's own
        ReaderPane.BookDetails, ReaderPane.References, ReaderPane.FindResults, ReaderPane.Topics, ReaderPane.SearchArea,
        ReaderPane.LinkSource, ReaderPane.Related, ReaderPane.RelatedBooks, is ReaderPane.Commentator,
        -> Unit
    }
}

@OptIn(ExperimentalSplitPaneApi::class)
private fun ReaderPane.position(layout: LayoutState): Float =
    when (this) {
        ReaderPane.Tree -> layout.mainSplitState.positionPercentage
        ReaderPane.Toc -> layout.tocSplitState.positionPercentage
        ReaderPane.Notes -> layout.notesSplitState.positionPercentage
        ReaderPane.Targum -> layout.targumSplitState.positionPercentage
        ReaderPane.Comments, ReaderPane.Sources -> layout.contentSplitState.positionPercentage
        ReaderPane.BookDetails, ReaderPane.References, ReaderPane.FindResults, ReaderPane.Topics, ReaderPane.SearchArea,
        ReaderPane.LinkSource, ReaderPane.Related, ReaderPane.RelatedBooks, is ReaderPane.Commentator,
        -> 0f
    }

/** The first pane's minimum of this pane's split (the text, for the line panes), in dp. */
private val ReaderPane.firstMin: Float
    get() =
        when (this) {
            ReaderPane.Tree -> SplitDefaults.MIN_MAIN
            ReaderPane.Toc -> SplitDefaults.MIN_TOC
            ReaderPane.Notes -> SplitDefaults.MIN_NOTES
            else -> SPLIT_FIRST_MIN_DP
        }

// EnhancedHorizontalSplitPane / EnhancedVerticalSplitPane defaults.
private const val SPLIT_FIRST_MIN_DP = 200f
private const val SPLIT_SECOND_MIN_DP = 200f

private fun desiredPanes(
    uiState: BookContentState,
    isSearch: Boolean,
    bookDetails: Boolean,
    searchTree: Boolean,
): Set<ReaderPane> =
    buildSet {
        // A book's details, or a search's selected result's: one setting for every tab
        if (bookDetails && (isSearch || isBookTextShown(uiState))) add(ReaderPane.BookDetails)
        // A search filters by its category tabs; its tree of the books found is shown when asked for (request 97)
        if (if (isSearch) searchTree else uiState.navigation.isVisible) add(ReaderPane.Tree)
        if (uiState.toc.isVisible) add(ReaderPane.Toc)
        if (!isSearch && uiState.notes.isVisible) add(ReaderPane.Notes)
        // The line panes exist only while a book is on screen.
        if (isBookTextShown(uiState)) {
            if (uiState.content.showTargum) add(ReaderPane.Targum)
            if (uiState.content.showCommentaries) add(ReaderPane.Comments)
            if (uiState.content.showSources) add(ReaderPane.Sources)
            if (uiState.content.showReferences) add(ReaderPane.References)
            // Each split-off commentator in his pane, whether the commentaries pane is open or not
            DetachedCommentators.names(uiState.content.detachedCommentators).forEach { add(ReaderPane.Commentator(it)) }
        }
    }

/** One pane's content for the window's selected tab. */
@Composable
private fun SatelliteScope.PaneBody(
    session: DesktopSession,
    groupId: String,
    pane: ReaderPane,
) {
    val item = session.group(groupId)?.selectedId?.let(session::item) ?: return
    val tabId = item.destination.tabId
    key(tabId) {
        // Pardes: the pane a tree is drawn in, to take the focus as it opens (request 47 of stage 3)
        CompositionLocalProvider(LocalPaneFocusKey provides pane.idIn(groupId)) {
            when (val destination = item.destination) {
                is TabsDestination.Home, is TabsDestination.BookContent -> BookPaneBody(session, destination, pane, search = null)
                is TabsDestination.Search -> BookPaneBody(session, destination, pane, search = destination)
                else -> Unit
            }
        }
    }
}

@Composable
private fun BookPaneBody(
    session: DesktopSession,
    destination: TabsDestination,
    pane: ReaderPane,
    search: TabsDestination.Search?,
) {
    val owner = session.ownerOf(destination.tabId)
    val viewModel = tabBookViewModel(owner, destination)
    val uiState by viewModel.uiState.collectAsState()
    val diacritics by viewModel.diacritics.collectAsState()
    val onEvent = viewModel::onEvent
    val tabUi = tabUi(owner)
    val modifier = Modifier.fillMaxSize()

    BookTextMenus(uiState = uiState, onEvent = onEvent, diacritics = diacritics, tabUi = tabUi) {
        when (pane) {
            ReaderPane.Tree ->
                if (search != null) {
                    SearchTreePane(owner = owner, destination = search, uiState = uiState, onEvent = onEvent, modifier = modifier)
                } else {
                    CategoryTreePanel(uiState = uiState, onEvent = onEvent, modifier = modifier)
                }
            ReaderPane.Toc ->
                if (search != null) {
                    SearchTocPane(owner = owner, destination = search, uiState = uiState, onEvent = onEvent, modifier = modifier)
                } else {
                    BookTocPanel(uiState = uiState, onEvent = onEvent, modifier = modifier)
                }
            ReaderPane.Notes ->
                NotesPanel(
                    uiState = uiState,
                    onEvent = onEvent,
                    bookId = uiState.navigation.selectedBook?.id ?: 0L,
                    noteStore = LocalAppGraph.current.noteStore,
                    selectedLineIds = uiState.content.selectedLineIds,
                    primarySelectedLine = uiState.content.primaryLine,
                    draft = tabUi.noteDraft,
                    onConsumeDraft = { tabUi.noteDraft = null },
                    modifier = modifier,
                )
            ReaderPane.BookDetails -> {
                // In a search's results, the selected result's book; else the tab's book
                val details =
                    if (search != null && !isBookTextShown(uiState)) {
                        val preview by tabSearchViewModel(owner, search).previewFlow.collectAsState()
                        preview?.book
                    } else {
                        val book by viewModel.bookDetailsFlow.collectAsState()
                        book
                    }
                BookDetailsPane(
                    book = details,
                    onHide = { onEvent(BookContentEvent.ToggleBookDetails) },
                    onOpenBookAt = { bookId, lineId -> onEvent(BookContentEvent.OpenCommentaryTarget(bookId, lineId)) },
                    onOpenAuthor = { onEvent(BookContentEvent.OpenAuthor(it)) },
                    modifier = modifier,
                )
            }
            ReaderPane.References ->
                ReferencesPane(uiState = uiState, onEvent = onEvent, diacritics = diacritics, modifier = modifier)
            ReaderPane.FindResults ->
                FindResultsPane(
                    destination.tabId,
                    uiState.navigation.selectedBook?.id ?: 0L,
                    modifier,
                    onHide = { onEvent(BookContentEvent.ToggleFindResults) },
                ) { onEvent(BookContentEvent.FocusText) }
            ReaderPane.Topics ->
                LineTopicsPane(
                    line = uiState.content.primaryLine,
                    diacritics = diacritics,
                    onHide = { onEvent(BookContentEvent.ToggleTopics) },
                    onOpenLine = { onEvent(BookContentEvent.OpenCommentaryTarget(it.bookId, it.id)) },
                    modifier = modifier,
                )
            ReaderPane.SearchArea ->
                if (search != null) {
                    SearchAreaPane(owner, search, onHide = { onEvent(BookContentEvent.ToggleSearchArea) }, modifier = modifier)
                }
            ReaderPane.LinkSource -> TabLinkSourcePane(destination.tabId, diacritics, onEvent, modifier)
            ReaderPane.Related -> RelatedBookPane(destination.tabId, uiState, diacritics, onEvent, modifier)
            ReaderPane.RelatedBooks -> RelatedBooksPane(destination.tabId, uiState, onEvent, modifier)
            ReaderPane.Targum, ReaderPane.Comments, ReaderPane.Sources -> {
                val book = uiState.navigation.selectedBook ?: return@BookTextMenus
                val connections = tabUi.connections(book.id)
                when (pane) {
                    ReaderPane.Targum -> TargumPane(uiState, onEvent, connections, diacritics, modifier)
                    ReaderPane.Comments -> CommentsPane(uiState, onEvent, connections, diacritics, modifier)
                    else -> SourcesPane(uiState, onEvent, diacritics, modifier)
                }
            }
            is ReaderPane.Commentator -> {
                val book = uiState.navigation.selectedBook ?: return@BookTextMenus
                if (pane.name !in uiState.content.detachedCommentators) return@BookTextMenus
                DetachedCommentatorPane(uiState, onEvent, pane.name, tabUi.connections(book.id), diacritics, modifier)
            }
        }
    }
}

@Composable
private fun SearchTreePane(
    owner: io.github.kdroidfilter.seforimapp.core.presentation.tabs.SimpleTabViewModelOwner,
    destination: TabsDestination.Search,
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = tabSearchViewModel(owner, destination)
    val actions = rememberSearchShellActions(viewModel)
    // Pardes: the whole library's tree, with what the search found in it (request 97 of stage 3)
    val searchTree by viewModel.libraryTreeFlow.collectAsState()
    val isFiltering by viewModel.isFilteringFlow.collectAsState()
    val selectedCategoryIds by viewModel.selectedCategoryIdsFlow.collectAsState()
    val selectedBookIds by viewModel.selectedBookIdsFlow.collectAsState()
    SearchCategoryTreePanel(
        uiState = uiState,
        // Pardes: the pane's own close hides the search's tree, a tab's own (request 97 of stage 3)
        onEvent = rememberSearchTreeToggle(destination.tabId, onEvent).onEvent,
        searchTree = searchTree,
        isFiltering = isFiltering,
        selectedCategoryIds = selectedCategoryIds,
        selectedBookIds = selectedBookIds,
        onCategoryCheckedChange = actions.onCategoryCheckedChange,
        onBookCheckedChange = actions.onBookCheckedChange,
        onEnsureScopeBookForToc = actions.onEnsureScopeBookForToc,
        modifier = modifier,
        onPointerCheck = actions.onPointerCheck,
    )
}

@Composable
private fun SearchTocPane(
    owner: io.github.kdroidfilter.seforimapp.core.presentation.tabs.SimpleTabViewModelOwner,
    destination: TabsDestination.Search,
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = tabSearchViewModel(owner, destination)
    val actions = rememberSearchShellActions(viewModel)
    val searchUi by viewModel.uiState.collectAsState()
    val tocTree by viewModel.tocTreeFlow.collectAsState()
    val tocCounts by viewModel.tocCountsFlow.collectAsState()
    val selectedTocIds by viewModel.selectedTocIdsFlow.collectAsState()
    SearchBookTocPanel(
        uiState = uiState,
        onEvent = onEvent,
        searchUi = searchUi,
        tocTree = tocTree,
        tocCounts = tocCounts,
        selectedTocIds = selectedTocIds,
        onToggle = actions.onTocToggle,
        onTocFilter = actions.onTocFilter,
        modifier = modifier,
    )
}

/**
 * The reader's splitter: no visible line (the cards' gaps are the dividers), just a 5 dp grip.
 */
@Composable
fun DockSplitterScope.ReaderSplitter() {
    val horizontal = orientation == Orientation.Horizontal
    val line = if (horizontal) Modifier.fillMaxHeight().width(0.dp) else Modifier.fillMaxWidth().height(0.dp)
    Box(line, contentAlignment = Alignment.Center) {
        val grip =
            if (horizontal) {
                Modifier
                    .requiredWidth(
                        GRIP_DP.dp,
                    ).fillMaxHeight()
            } else {
                Modifier.requiredHeight(GRIP_DP.dp).fillMaxWidth()
            }
        Box(grip.dockSplitterHandle())
    }
}

/**
 * The frame of a docked pane (and of the text): a rounded card, 3 dp from a neighbour above or
 * below (the vertical split's gap) and 6 dp from the window edge.
 */
@Composable
fun PaneCard(
    top: Dp = 6.dp,
    bottom: Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    val modifier =
        Modifier
            .fillMaxSize()
            .padding(top = top, bottom = bottom, start = 4.dp, end = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(JewelTheme.globalColors.panelBackground)
    Box(modifier) { content() }
}

/**
 * A docked pane's frame by its side of the text: [bottomOpen] is whether a pane is docked under the text; Pardes: a side
 * pane stands on it only when that pane's band is laid outside its own.
 */
@Composable
fun SatelliteScope.DockedPaneCard(
    bottomOpen: Boolean,
    content: @Composable () -> Unit,
) {
    val docked = satellite.placement as? SatellitePlacement.Docked
    val side = docked?.side
    when {
        side == DockSide.Bottom -> PaneCard(top = 3.dp, content = content)
        side == DockSide.Left || side == DockSide.Right ->
            PaneCard(bottom = if (bottomOpen && workspace.bottomPaneOutside(docked)) 3.dp else 6.dp, content = content)
        else -> PaneCard(content = content)
    }
}

/**
 * Pardes: whether an open pane of the bottom side is laid outside [docked]'s band, so that it runs under it. Nucleus
 * lays the outer bands first, the one docked into last outermost ([SatelliteWorkspace.outerBandOrder]) and the others in
 * [LineSideOrder], then the inner bands in [LineSideOrder].
 */
private fun SatelliteWorkspace.bottomPaneOutside(docked: SatellitePlacement.Docked): Boolean {
    val outerOrder = (outerBandOrder + LineSideOrder).distinct()

    fun rank(placement: SatellitePlacement.Docked): Int =
        if (placement.outer) outerOrder.indexOf(placement.side) else outerOrder.size + LineSideOrder.indexOf(placement.side)
    val own = rank(docked)
    return satellites.any { entry ->
        val bottom = entry.placement as? SatellitePlacement.Docked
        entry.isOpen && bottom?.side == DockSide.Bottom && rank(bottom) < own
    }
}

private const val GRIP_DP = 5

/**
 * Pardes (request 55 of stage 3): the book's find results pane, while its find bar searches and the pane is asked for
 * ([shown]), as the line panes beside the text, only while a book is on screen.
 */
private fun findResultsPane(
    uiState: BookContentState,
    shown: Boolean,
): Set<ReaderPane> = if (shown && isBookTextShown(uiState)) setOf(ReaderPane.FindResults) else emptySet()

/** Pardes: the pane of the line's topics, from Sefaria, asked for in the tab and only while a book is on screen. */
private fun topicsPane(uiState: BookContentState): Set<ReaderPane> =
    if (uiState.content.showTopics && isBookTextShown(uiState)) setOf(ReaderPane.Topics) else emptySet()

/** Pardes: the pane of the area beside a search's results, while it is [shown] and the tab shows the results, no book. */
private fun searchAreaPane(
    uiState: BookContentState,
    shown: Boolean,
): Set<ReaderPane> = if (shown && !isBookTextShown(uiState)) setOf(ReaderPane.SearchArea) else emptySet()

/** Whether the tab [tabId] shows its find's results in their pane: asked for, and its find bar open on a query. */
@Composable
private fun rememberFindResultsShown(tabId: String): Boolean {
    val appSettings = LocalAppGraph.current.appSettings
    val asked by appSettings.flow(FindResultsSettings.shown).collectAsState()
    val open by appSettings.findBarOpenFlow(tabId).collectAsState()
    val query by appSettings.findQueryFlow(tabId).collectAsState("")
    return asked && open && query.length >= MIN_FIND_QUERY
}

// The find's shortest query, as the text finds it
private const val MIN_FIND_QUERY = 2

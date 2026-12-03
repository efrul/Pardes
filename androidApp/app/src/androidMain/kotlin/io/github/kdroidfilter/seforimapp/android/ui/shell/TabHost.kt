package io.github.kdroidfilter.seforimapp.android.ui.shell

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.findViewTreeNavigationEventDispatcherOwner
import io.github.kdroidfilter.seforim.tabs.SearchScope
import io.github.kdroidfilter.seforimapp.android.ui.AppUiState
import io.github.kdroidfilter.seforimapp.android.ui.AppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.Tab
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneDock
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.leftWidth
import io.github.kdroidfilter.seforimapp.framework.desktop.TabSplit
import io.github.kdroidfilter.seforimapp.framework.desktop.splitHalf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/**
 * What a screen inside a tab may ask of its tab (desktop: the tabId-keyed TabPersistedStateStore, AppSettings'
 * find-bar requests, BookContentViewModel's history rules). Read it with `LocalTabSession.current` (null outside a tab).
 */
@Stable
class TabSession internal constructor(
    val tabId: String,
    /** The tab is the one shown; hidden tabs stay composed (see [TabHost]) and must not record history. */
    val isFront: Boolean,
    /** The tab came back from the saved session or another workspace: it records no history visit (desktop drop(1)). */
    val restored: Boolean,
    private val appVm: AppViewModel,
    /** A Home kept composed while its tab shows what was opened in its place ([TabHost]). */
    val parked: Boolean = false,
) {
    /** Emits when the title bar's magnifier, Ctrl+F or the menu asks this tab for its find-in-page bar. */
    val findRequests: Flow<Unit> = appVm.findRequests.filter { it == tabId }.map { }

    /** The reader's first visible line and the chapter heading there: the session reopens the tab there. */
    fun reportReaderPosition(lineId: Long?, heading: String) = appVm.reportReaderPosition(tabId, lineId, heading)

    /** Whether the tab showed its tractate as its daf, which it opens so again (Pardes desktop's dafView). */
    val dafShown: Boolean get() = appVm.dafShownOf(tabId)

    /** The tab shows its tractate as its daf, or its text. */
    fun reportDafShown(shown: Boolean) = appVm.reportDafShown(tabId, shown)

    /** Whether the tab showed its tractate as its scan, which it opens so again (Pardes desktop's scanView). */
    val scanShown: Boolean get() = appVm.scanShownOf(tabId)

    /** The tab shows its tractate as its scan, or not. */
    fun reportScanShown(shown: Boolean) = appVm.reportScanShown(tabId, shown)

    /** The commentators the tab showed in panes of their own, by name, which a book opened in it shows so again. */
    val detachedCommentators: List<String> get() = appVm.detachedCommentatorsOf(tabId)

    /** The commentators the tab shows in panes of their own, by name (Pardes desktop's detachedCommentators). */
    fun reportDetachedCommentators(names: List<String>) = appVm.reportDetachedCommentators(tabId, names)

    /** The workspace's reader panes, where a tablet's reader docks them (Pardes desktop's, kept with each window). */
    val paneDock: StateFlow<PaneDock> get() = appVm.paneDock

    /** The reader's panes docked anew, for every tab of the workspace. */
    fun setPaneDock(dock: PaneDock) = appVm.setPaneDock(dock)

    /** A query run in this search tab, in [scope] and [globalExtended]: the tab title follows it and it goes into the history. */
    fun reportSearchQuery(query: String, scope: SearchScope = SearchScope.Global, globalExtended: Boolean = false) =
        appVm.reportSearchQuery(tabId, query, scope, globalExtended)

    /** The search results' category tab and place in the list: the session brings the tab back there. */
    fun reportSearchView(categoryIds: Set<Long>, index: Int, offset: Int, anchorId: Long) =
        appVm.reportSearchView(tabId, categoryIds, index, offset, anchorId)
}

val LocalTabSession = compositionLocalOf<TabSession?> { null }

/**
 * False in a tab kept composed in the background (see [TabHost]). A Dialog, bottom sheet or popup is a window of its
 * own, drawn over whatever tab is shown, so one a tab opened is only shown while that tab is in front (true outside a tab).
 */
@Composable
fun isTabInFront(): Boolean = LocalTabSession.current?.isFront != false

/**
 * The shell's [AppViewModel], for screens inside a tab: there `viewModel<AppViewModel>()` resolves to the tab's own
 * ViewModelStore, whose factory cannot build an (Application, SavedStateHandle) ViewModel, and throws. Use
 * `LocalAppViewModel.current ?: viewModel()`.
 */
val LocalAppViewModel = staticCompositionLocalOf<AppViewModel?> { null }

/**
 * For the content of a Dialog or bottom sheet opened from inside a tab that has its own BackHandler: a dialog's
 * composition inherits the tab's LocalNavigationEventDispatcherOwner (see [TabHost]), whose handlers never see the
 * Back presses the dialog window receives. This gives the content back its own window's dispatcher.
 */
@Composable
fun WindowBackScope(content: @Composable () -> Unit) {
    val owner = LocalView.current.findViewTreeNavigationEventDispatcherOwner()
    if (owner == null) content() else CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner, content = content)
}

/** Tabs kept composed besides the shown one (CLAUDE.md MAX_RETAINED_TAB_COMPOSITIONS); the others keep saved state. */
private const val MAX_RETAINED_TAB_COMPOSITIONS = 3

/** Back presses never reach a tab that is hidden or under an overlay. */
private class InertBackDispatcherOwner(override val lifecycle: Lifecycle) : OnBackPressedDispatcherOwner {
    override val onBackPressedDispatcher = OnBackPressedDispatcher()
}

/**
 * Identifies what a tab shows: a new destination in the same tab starts from a fresh composition and saved state. Its
 * Home is the exception ([homeKey]).
 */
private fun contentKey(tab: Tab): String = if (tab.destination == Destination.Home) homeKey(tab.id) else "${tab.id}:${tab.generation}:" + when (val d = tab.destination) {
    Destination.Home -> "home"
    is Destination.Book -> "book:${d.bookId}:${d.lineId}"
    is Destination.Search -> "search:${d.id}"
    Destination.History -> "history"
    Destination.Favorites -> "favorites"
    is Destination.Author -> "author:${d.authorId}"
}

/** A tab's Home: one composition and saved state for the tab's life, whatever the tab opened in its place since. */
private fun homeKey(tabId: String): String = "$tabId:home"

/** The layout id of a tab's Home, which stays composed beside the book a phone opened in its place ([TabHost]). */
private fun homeSlot(tabId: String): String = "$tabId#home"

/**
 * Hosts the tabs' screens like desktop core/presentation/tabs/TabsContent.kt:
 * - each tab gets its own ViewModelStoreOwner (desktop SimpleTabViewModelOwner) as LocalViewModelStoreOwner, so
 *   `viewModel()` in ReaderScreen or SearchScreen is per tab, and is cleared when the tab closes;
 * - the shown tab and the last [MAX_RETAINED_TAB_COMPOSITIONS] used stay composed (only the shown one is measured and
 *   placed), so switching back is instant and keeps scroll position, open panes and find bars; older tabs are
 *   disposed and come back from their saved state (rememberSaveable, through a SaveableStateHolder per tab);
 * - Back presses go to the shown tab only, and not while [backEnabled] is false (an overlay is shown): each tab's
 *   BackHandlers live in a child of the Activity's NavigationEventDispatcher that is disabled meanwhile (a Dialog
 *   opened from a tab with a BackHandler inside wraps its content in [WindowBackScope]);
 * - a tab's Home stays composed (parked: not placed, not in front) while the tab shows what was opened in its place
 *   (the catalog, the search bar and the library drawer open books in the Home's tab), as long as the tab stays among
 *   those kept composed, with ViewModels of its own ([AppViewModel.homeOwnerFor]). Back or "בית" then shows that same
 *   Home at once, scrolled where it was, instead of building a new one that fills in widget by widget. [content] is
 *   called for it with the tab's destination set to Home;
 * - Pardes desktop's split view (request 59, TabSplitView.kt): while a pair is shown ([split]), the tab selected and
 *   the other one stand side by side, a grip between them that moves the split, and a press in the half not selected
 *   selects it. The strip lays its first tab on the right, so the earlier of the two is drawn on the right.
 */
@Composable
fun TabHost(
    state: AppUiState,
    appVm: AppViewModel,
    backEnabled: Boolean,
    modifier: Modifier = Modifier,
    split: TabSplit? = null,
    content: @Composable (tab: Tab, front: Boolean) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    val lru = remember { ArrayList<String>() }
    val selectedId = state.selectedTab.id
    lru.remove(selectedId)
    lru.add(0, selectedId)
    // The tab beside the selected one in a split is on screen too
    val partnerId = split?.partnerOf(selectedId)?.takeIf { id -> state.tabs.any { it.id == id } }
    if (partnerId != null) {
        lru.remove(partnerId)
        lru.add(1, partnerId)
    }
    val liveIds = state.tabs.mapTo(HashSet()) { it.id }
    lru.retainAll(liveIds)
    while (lru.size > MAX_RETAINED_TAB_COMPOSITIONS + 1 + (if (partnerId != null) 1 else 0)) lru.removeAt(lru.lastIndex)
    val shown = lru.toHashSet()

    // Saved states of contents that are gone: a tab navigated elsewhere, or a tab the app forgot entirely.
    val provided = remember { HashMap<String, String>() }
    SideEffect {
        val known = appVm.knownTabIds()
        state.tabs.forEach { tab ->
            val ck = contentKey(tab)
            // A Home's state is kept while the tab shows something else (the parked Home below)
            provided.put(tab.id, ck)?.takeIf { it != ck && it != homeKey(tab.id) }?.let(holder::removeState)
        }
        provided.entries.removeAll { (tabId, ck) ->
            (tabId !in known).also {
                if (it) {
                    holder.removeState(ck)
                    holder.removeState(homeKey(tabId))
                }
            }
        }
    }

    val realBack = LocalOnBackPressedDispatcherOwner.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val inert = remember(lifecycle) { InertBackDispatcherOwner(lifecycle) }
    // Tabs whose Home is composed: it stays so while the tab is kept composed, even once a book replaced it. A parked
    // Home the tab no longer keeps is let go whole, its saved state and ViewModels too: built again later, it starts
    // clean (the widgets' and catalog's values are kept app-wide), not half restored
    val parkedHomes = remember { HashSet<String>() }
    // The host's width and the split's grip (its left and width), for a finger on the grip to move the split
    var hostWidth by remember { mutableIntStateOf(0) }
    val gripAt = remember { IntArray(2) }
    val letGo = parkedHomes.filter { it !in shown }
    parkedHomes.removeAll(letGo.toSet())
    if (letGo.isNotEmpty()) {
        SideEffect {
            letGo.forEach { id ->
                if (state.tabs.firstOrNull { it.id == id }?.destination != Destination.Home) {
                    holder.removeState(homeKey(id))
                    appVm.dropHome(id)
                }
            }
        }
    }

    Layout(
        content = {
            for (tab in state.tabs) {
                if (tab.id !in shown) continue
                key(tab.id) {
                    val front = tab.id == selectedId
                    val atHome = tab.destination == Destination.Home
                    if (atHome) parkedHomes.add(tab.id)
                    val slots = SlotScope(holder, appVm, backEnabled, realBack, inert)
                    // A press in the half of the split not selected selects it, and goes on to what it presses
                    val onPress = if (tab.id == partnerId) ({ appVm.selectTabById(tab.id) }) else null
                    if (tab.id in parkedHomes) {
                        // Generation 0 whatever the tab opened since: its navigations give the Home no new session
                        val home = tab.copy(destination = Destination.Home, generation = 0)
                        val homeOwner = appVm.homeOwnerFor(tab.id)
                        TabSlot(slots, home, homeSlot(tab.id), homeKey(tab.id), front && atHome, homeOwner, parked = !atHome, onPress) {
                            content(home, front && atHome)
                        }
                    }
                    if (!atHome) {
                        TabSlot(slots, tab, tab.id, contentKey(tab), front, appVm.ownerFor(tab.id), onPress = onPress) {
                            content(tab, front)
                        }
                    }
                }
            }
            if (split != null && partnerId != null) SplitGrip()
        },
        modifier = if (split != null && partnerId != null) modifier.splitDrag(gripAt, { hostWidth }, appVm::setSplitRatio) else modifier,
    ) { measurables, constraints ->
        hostWidth = constraints.maxWidth
        val shownSlot = slotOf(state.selectedTab)
        val partner = partnerId?.let { id -> state.tabs.firstOrNull { it.id == id } }
        val half = split?.let { splitHalf(it, state.tabs.map { t -> t.id }, selectedId, selectedId) }
        if (partner == null || half == null) {
            val placeable = measurables.firstOrNull { it.layoutId == shownSlot }?.measure(constraints)
            layout(constraints.maxWidth, constraints.maxHeight) { placeable?.place(0, 0) }
        } else {
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val grip = SplitGripWidth.roundToPx()
            val left = leftWidth(width, grip, half.ratio)
            // Desktop draws the earlier tab on the left, where its strip begins; Android's strip begins on the right
            val selectedLeft = !half.left
            val (leftSlot, rightSlot) = if (selectedLeft) shownSlot to slotOf(partner) else slotOf(partner) to shownSlot
            val leftPlaceable = measurables.firstOrNull { it.layoutId == leftSlot }?.measure(Constraints.fixed(left, height))
            val right = (width - grip - left).coerceAtLeast(0)
            val rightPlaceable = measurables.firstOrNull { it.layoutId == rightSlot }?.measure(Constraints.fixed(right, height))
            val gripPlaceable = measurables.firstOrNull { it.layoutId == SPLIT_GRIP_SLOT }?.measure(Constraints.fixed(grip, height))
            gripAt[0] = left
            gripAt[1] = grip
            layout(width, height) {
                leftPlaceable?.place(0, 0)
                gripPlaceable?.place(left, 0)
                rightPlaceable?.place(left + grip, 0)
            }
        }
    }
}

/** The slot a tab's screen is laid out as: its Home's while it is at Home, else its own. */
private fun slotOf(tab: Tab): String = if (tab.destination == Destination.Home) homeSlot(tab.id) else tab.id

/** The layout id of the split's grip. */
private const val SPLIT_GRIP_SLOT = "split-grip"

/** The grip's width between the two halves of a split: desktop's is 6dp, for a pointer; a finger needs more. */
internal val SplitGripWidth = 16.dp

/** The grip between the halves of a split, which [splitDrag] moves. */
@Composable
private fun SplitGrip() {
    Box(
        Modifier
            .layoutId(SPLIT_GRIP_SLOT)
            .fillMaxSize()
            .background(Zayit.colors.ground)
            .semantics { contentDescription = SPLIT_GRIP_LABEL },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 4.dp, height = 40.dp).clip(RoundedCornerShape(2.dp)).background(Zayit.colors.divider))
    }
}

/**
 * A finger pressed on the split's grip ([grip]: its left and width in pixels, as last laid out) moves it: the grip's
 * middle follows the finger, the left half's share between a quarter and three quarters ([onRatio], desktop's
 * TabSplitGrip, of [width] the host's in pixels). Read by the host, which does not move: the grip moves with the finger,
 * and a drag read on it sees each step less the grip's own (Android).
 */
private fun Modifier.splitDrag(
    grip: IntArray,
    width: () -> Int,
    onRatio: (Float) -> Unit,
): Modifier =
    pointerInput(Unit) {
        val slack = GripSlack.roundToPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x < grip[0] - slack || down.position.x > grip[0] + grip[1] + slack) return@awaitEachGesture
            down.consume()
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                // Where the finger is, and where it was let go of: a slow frame may bring the last steps with the release
                val share = (width() - grip[1]).takeIf { it > 0 }?.let { (change.position.x - grip[1] / 2f) / it }
                if (share != null) onRatio(share)
                change.consume()
                if (!change.pressed) break
            }
        }
    }

/** A finger this near the grip, on either side, takes it too. */
private val GripSlack = 6.dp

// Android's own label of the grip, for TalkBack
private const val SPLIT_GRIP_LABEL = "גרירה לשינוי החלוקה בין הלשוניות"

/** What every slot of a [TabHost] shares. */
private class SlotScope(
    val holder: SaveableStateHolder,
    val appVm: AppViewModel,
    val backEnabled: Boolean,
    val realBack: OnBackPressedDispatcherOwner?,
    val inert: OnBackPressedDispatcherOwner,
)

/**
 * One screen of [TabHost]: [content] laid out as [slotId], its saved state under [stateKey], [owner]'s ViewModels, and
 * Back, focus and the tab session ([active] when it is the screen shown).
 */
@Composable
private fun TabSlot(
    slots: SlotScope,
    tab: Tab,
    slotId: String,
    stateKey: String,
    active: Boolean,
    owner: ViewModelStoreOwner,
    parked: Boolean = false,
    onPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) = key(slotId) {
    val appVm = slots.appVm
    val session = remember(tab.id, active, tab.destination, tab.generation, parked) { TabSession(tab.id, active, appVm.isRestored(tab.id), appVm, parked) }
    // activity-compose 1.13's BackHandler registers with LocalNavigationEventDispatcherOwner (the Activity's by default)
    // and only falls back to LocalOnBackPressedDispatcherOwner when there is none, so the inert owner below alone does not
    // keep a hidden tab, or the tab under an overlay, from taking Back. A child dispatcher of the Activity's, disabled
    // meanwhile, does.
    val navEvents = rememberNavigationEventDispatcherOwner(enabled = active && slots.backEnabled)
    // A field focused in a tab that goes to the background must not keep the keyboard.
    var hasFocus by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(active) { if (!active && hasFocus) focusManager.clearFocus(force = true) }
    val press = onPress?.let { select ->
        Modifier.pointerInput(select) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) select()
                }
            }
        }
    } ?: Modifier
    Box(Modifier.layoutId(slotId).fillMaxSize().then(press).onFocusChanged { hasFocus = it.hasFocus }.focusGroup()) {
        key(stateKey) {
            slots.holder.SaveableStateProvider(stateKey) {
                CompositionLocalProvider(
                    LocalViewModelStoreOwner provides owner,
                    LocalOnBackPressedDispatcherOwner provides (if (active && slots.backEnabled && slots.realBack != null) slots.realBack else slots.inert),
                    LocalNavigationEventDispatcherOwner provides navEvents,
                    LocalTabSession provides session,
                ) { content() }
            }
        }
    }
}

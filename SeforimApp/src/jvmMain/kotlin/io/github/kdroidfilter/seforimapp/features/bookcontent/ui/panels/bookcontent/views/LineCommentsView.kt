package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.kdroidfilter.seforim.htmlparser.SkiaHtmlImageBuilder
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.core.annotations.UserHighlight
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.e2e.E2e
import io.github.kdroidfilter.seforimapp.core.e2e.E2eReader
import io.github.kdroidfilter.seforimapp.core.presentation.components.HorizontalDivider
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.LocalTabSelected
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.text.applyUserHighlights
import io.github.kdroidfilter.seforimapp.core.presentation.text.highlightAnnotated
import io.github.kdroidfilter.seforimapp.core.presentation.typography.FontCatalog
import io.github.kdroidfilter.seforimapp.core.selection.CommentaryLineRef
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.segments.SelectedPassage
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorGroup
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorItem
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorSelection
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.DetachedCommentators
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.LineConnectionsSnapshot
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.Providers
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.commentatorSelection
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.listedCommentators
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.EnhancedHorizontalSplitPane
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneHeader
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.asStable
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.CommentatorTearOffs
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.LocalCommentatorTearOffs
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.icons.LayoutSidebarRight
import io.github.kdroidfilter.seforimapp.icons.LayoutSidebarRightOff
import io.github.kdroidfilter.seforimlibrary.dao.repository.CommentaryWithText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.compose.splitpane.rememberSplitPaneState
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.*
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.*
import kotlin.time.Duration.Companion.milliseconds

private val SCROLL_DEBOUNCE = 100.milliseconds

// Per-side vertical padding applied by the `CommentaryItem`'s Column (see the
// `padding(horizontal = 16.dp, vertical = CommentaryItemVerticalPaddingPerSide)`
// usage below). Exposed so the scrollbar can derive the exact per-item padding
// contribution as `2 × CommentaryItemVerticalPaddingPerSide`. Single source of
// truth: changing this value updates both the layout and the scrollbar metrics.
private val CommentaryItemVerticalPaddingPerSide = 8.dp

private val CommentatorsListMinWidth = 150.dp
private const val COMMENTATORS_LIST_SPLIT = 0.10f

// Below this width the commentators list no longer fits beside one commentary column.
private val CompactCommentariesPaneWidth = CommentatorsListMinWidth + MIN_CELL_WIDTH_AT_REF

@OptIn(ExperimentalSplitPaneApi::class)
@Composable
fun LineCommentsView(
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    diacritics: DiacriticsMode,
    lineConnections: Map<Long, LineConnectionsSnapshot> = emptyMap(),
) {
    val appSettings = LocalAppGraph.current.appSettings
    val contentState = uiState.content
    val selectedLine = contentState.primaryLine
    val selectedLineIds = contentState.selectedLineIds.toImmutableList()
    // Multi-sélection manuelle (Ctrl+click) = afficher commentaires de toutes les lignes
    // TOC entry selection = afficher commentaires seulement de la ligne primaire
    val isManualMultiSelection = selectedLineIds.size > 1 && !contentState.isTocEntrySelection

    // Pass only stable slices below — never the whole `uiState`. `providers` is equals-stable
    // across emissions, and these `content` fields keep their reference across an unrelated
    // `content.copy(...)` (e.g. main-list scroll), so the commentaries subtree no longer
    // recomposes on every scroll/paging churn of the book pane.
    val providers = uiState.providers
    val primarySelectedLineId = contentState.primarySelectedLineId
    // The book's commentators: those checked one by one, and whole groups ("כל המפרשים", "ראשונים על התנ״ך")
    val bookCommentators =
        uiState.navigation.selectedBook
            ?.id
            ?.let { contentState.commentatorSelection(it) } ?: CommentatorSelection()
    // The reader's own default commentators for the book, set and let go from the list
    val commentatorsDefault = rememberCommentatorsDefault(uiState.navigation.selectedBook?.id, bookCommentators, onEvent)
    // Shown in panes of their own, not in this one's grid
    val detachedCommentators = contentState.detachedCommentators
    val commentatorsListScrollIndex = contentState.commentatorsListScrollIndex
    val commentatorsListScrollOffset = contentState.commentatorsListScrollOffset
    // The commentator the reader is on, whatever line comes next
    val kept = remember(uiState.navigation.selectedBook?.id) { KeptCommentator() }
    val columnScroll =
        CommentariesColumnScroll(
            pageIndex = contentState.commentariesPageIndex,
            fallbackScrollIndex = contentState.commentariesScrollIndex,
            fallbackScrollOffset = contentState.commentariesScrollOffset,
            indexByCommentator = contentState.commentariesColumnScrollIndexByCommentator,
            offsetByCommentator = contentState.commentariesColumnScrollOffsetByCommentator,
            kept = kept,
        )

    // Animation settings with stable memorization
    val textSizes = rememberAnimatedTextSettings()
    val findQuery by appSettings.findQueryFlow(uiState.tabId).collectAsState("")
    val showFind by appSettings.findBarOpenFlow(uiState.tabId).collectAsState()
    val activeQuery = if (showFind) findQuery else ""

    val paneInteractionSource = remember { MutableInteractionSource() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().hoverable(paneInteractionSource)) {
        // Too narrow for the commentators list beside a text column: the list takes the texts' place
        // while open, and starts closed (the persisted sidebar flag is for the wide layout).
        val compact = maxWidth < CompactCommentariesPaneWidth
        var compactListOpen by remember { mutableStateOf(false) }
        val isCommentatorsListVisible = if (compact) compactListOpen else contentState.isCommentatorsListVisible
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            PaneHeader(
                label = stringResource(Res.string.commentaries),
                interactionSource = paneInteractionSource,
                onHide = { onEvent(BookContentEvent.ToggleCommentaries) },
                actions = {
                    CommentatorsSidebarToggleButton(
                        isVisible = isCommentatorsListVisible,
                        onToggle = {
                            if (compact) {
                                compactListOpen = !compactListOpen
                            } else {
                                onEvent(BookContentEvent.ToggleCommentatorsList)
                            }
                        },
                    )
                },
            )
            Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                when {
                    selectedLine == null -> {
                        CenteredMessage(stringResource(Res.string.select_line_for_commentaries))
                    }

                    providers == null -> Unit

                    isManualMultiSelection -> {
                        MultiLineCommentariesContent(
                            selectedLineIds = selectedLineIds,
                            providers = providers,
                            primarySelectedLineId = primarySelectedLineId,
                            bookCommentators = bookCommentators,
                            commentatorsDefault = commentatorsDefault,
                            commentatorsListScrollIndex = commentatorsListScrollIndex,
                            commentatorsListScrollOffset = commentatorsListScrollOffset,
                            columnScroll = columnScroll,
                            onEvent = onEvent,
                            textSizes = textSizes,
                            findQueryText = activeQuery,
                            isCommentatorsListVisible = isCommentatorsListVisible,
                            compact = compact,
                            diacritics = diacritics,
                            detachedCommentators = detachedCommentators,
                        )
                    }

                    else -> {
                        val prefetched = lineConnections[selectedLine.id]?.commentatorGroups
                        CommentariesContent(
                            selectedLineId = selectedLine.id,
                            providers = providers,
                            bookCommentators = bookCommentators,
                            commentatorsDefault = commentatorsDefault,
                            commentatorsListScrollIndex = commentatorsListScrollIndex,
                            commentatorsListScrollOffset = commentatorsListScrollOffset,
                            columnScroll = columnScroll,
                            onEvent = onEvent,
                            textSizes = textSizes,
                            findQueryText = activeQuery,
                            isCommentatorsListVisible = isCommentatorsListVisible,
                            compact = compact,
                            prefetchedGroups = prefetched,
                            diacritics = diacritics,
                            selectedPassage = contentState.selectedPassage,
                            detachedCommentators = detachedCommentators,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One commentator split off the commentaries pane, in a pane of its own (DetachedCommentators): its column of
 * the commentaries pane, on the selected line(s), under a header named after it that is also the pane's grip.
 * Hiding the pane gives the commentator back to the commentaries pane.
 */
@Composable
fun DetachedCommentatorView(
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    commentator: String,
    diacritics: DiacriticsMode,
    lineConnections: Map<Long, LineConnectionsSnapshot> = emptyMap(),
) {
    val appSettings = LocalAppGraph.current.appSettings
    val contentState = uiState.content
    val selectedLine = contentState.primaryLine
    val selectedLineIds = contentState.selectedLineIds.toImmutableList()
    val isManualMultiSelection = selectedLineIds.size > 1 && !contentState.isTocEntrySelection
    val providers = uiState.providers
    val columnScroll =
        CommentariesColumnScroll(
            pageIndex = contentState.commentariesPageIndex,
            fallbackScrollIndex = contentState.commentariesScrollIndex,
            fallbackScrollOffset = contentState.commentariesScrollOffset,
            indexByCommentator = contentState.commentariesColumnScrollIndexByCommentator,
            offsetByCommentator = contentState.commentariesColumnScrollOffsetByCommentator,
        )
    val textSizes = rememberAnimatedTextSettings()
    val findQuery by appSettings.findQueryFlow(uiState.tabId).collectAsState("")
    val showFind by appSettings.findBarOpenFlow(uiState.tabId).collectAsState()
    val activeQuery = if (showFind) findQuery else ""
    val paneInteractionSource = remember { MutableInteractionSource() }
    val reattach = { onEvent(BookContentEvent.ReattachCommentator(commentator)) }
    // The selected line(s) and their commentators before the header, whose title opens the commentator's book (request 50)
    val selection =
        when {
            selectedLine == null -> null
            isManualMultiSelection -> LineSelection.Multi(selectedLineIds)
            else -> LineSelection.Single(selectedLine.id)
        }
    val groups = rememberSelectionGroups(selection, providers, lineConnections)
    val commentatorId = remember(groups, commentator) { bookIdOf(commentator, groups) }

    Column(modifier = Modifier.fillMaxSize().hoverable(paneInteractionSource)) {
        PaneHeader(
            label = commentator,
            interactionSource = paneInteractionSource,
            onHide = reattach,
            actions = {
                ReattachCommentatorButton(text = stringResource(Res.string.commentator_reattach), onClick = reattach)
            },
            onLabelClick =
                if (commentatorId != null && selection != null) {
                    { onEvent(BookContentEvent.OpenBookByIdInNewTab(commentatorId, selection.baseLineIds())) }
                } else {
                    null
                },
        )
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            when {
                selection == null -> CenteredMessage(stringResource(Res.string.select_line_for_commentaries))
                providers == null -> Unit
                else ->
                    DetachedCommentatorColumn(
                        commentator = commentator,
                        groups = groups,
                        selection = selection,
                        providers = providers,
                        columnScroll = columnScroll,
                        onEvent = onEvent,
                        textSizes = textSizes,
                        findQueryText = activeQuery,
                        diacritics = diacritics,
                        selectedPassage = if (selection is LineSelection.Single) contentState.selectedPassage else null,
                    )
            }
        }
    }
}

// Pardes (request 50 of stage 3): the commentators' groups of [selection], read before the detached pane's header:
// those of a manual selection's lines, read for them, or a line's as the commentaries pane has them; none without
// [providers] or a line selected
@Composable
private fun rememberSelectionGroups(
    selection: LineSelection?,
    providers: Providers?,
    lineConnections: Map<Long, LineConnectionsSnapshot>,
): List<CommentatorGroup> =
    when {
        providers == null -> emptyList()
        selection is LineSelection.Multi -> {
            val multiGroups by produceState<List<CommentatorGroup>>(emptyList(), selection.lineIds) {
                value = providers.getCommentatorGroupsForLines(selection.lineIds)
            }
            multiGroups
        }
        selection is LineSelection.Single ->
            rememberCommentarySelectionData(
                lineId = selection.lineId,
                getCommentatorGroupsForLine = providers.getCommentatorGroupsForLine,
                prefetchedGroups = lineConnections[selection.lineId]?.commentatorGroups,
            ).groups
        else -> emptyList()
    }

/** The book of [commentator] among [groups], the commentators of the selected line(s); null when it has none there. */
private fun bookIdOf(
    commentator: String,
    groups: List<CommentatorGroup>,
): Long? = groups.firstNotNullOfOrNull { group -> group.commentators.firstOrNull { it.name == commentator }?.bookId }

/** The base book's lines [this] selection holds, which a commentator's book opens at. */
private fun LineSelection.baseLineIds(): List<Long> =
    when (this) {
        is LineSelection.Single -> listOf(lineId)
        is LineSelection.Multi -> lineIds
    }

/** [commentator]'s column on [selection], as in the commentaries pane's grid; a message when it has nothing there. */
@Composable
private fun DetachedCommentatorColumn(
    commentator: String,
    groups: List<CommentatorGroup>,
    selection: LineSelection,
    providers: Providers,
    columnScroll: CommentariesColumnScroll,
    onEvent: (BookContentEvent) -> Unit,
    textSizes: AnimatedTextSizes,
    findQueryText: String,
    diacritics: DiacriticsMode,
    // The passage selected in the text: its commentaries stand out here too, as in the commentaries pane
    selectedPassage: SelectedPassage? = null,
) {
    val commentatorId = remember(groups, commentator) { bookIdOf(commentator, groups) }
    if (commentatorId == null) {
        CenteredMessage(stringResource(Res.string.commentator_not_on_line, commentator), fontSize = textSizes.commentTextSize)
        return
    }
    val names = remember(commentator) { listOf(commentator).toImmutableList() }
    val titleToIdMap = remember(commentator, commentatorId) { mapOf(commentator to commentatorId) }
    val config =
        rememberCommentariesLayoutConfig(
            selectedCommentators = names,
            titleToIdMap = titleToIdMap,
            selection = selection,
            textSizes = textSizes,
            findQueryText = findQueryText,
            diacritics = diacritics,
            selectedPassage = selectedPassage,
            onEvent = onEvent,
        )
    val pagerFlow = remember(selection, commentatorId) { providers.buildCommentariesPagerFor(selection, commentatorId) }
    val initialIndex = columnScroll.indexByCommentator[commentatorId] ?: columnScroll.fallbackScrollIndex
    val initialOffset = columnScroll.offsetByCommentator[commentatorId] ?: columnScroll.fallbackScrollOffset
    val listState =
        remember(selection, commentatorId) {
            LazyListState(
                firstVisibleItemIndex = initialIndex.coerceAtLeast(0),
                firstVisibleItemScrollOffset = initialOffset.coerceAtLeast(0),
            )
        }
    var restored by remember(selection, commentatorId) { mutableStateOf(false) }
    CommentariesPagedList(
        pagerFlow = pagerFlow,
        listState = listState,
        initialIndex = initialIndex,
        initialOffset = initialOffset,
        shouldRestore = !restored,
        onRestore = { restored = true },
        onScrollSettle = { i, o ->
            onEvent(BookContentEvent.CommentaryColumnScrolled(commentatorId, i, o, persist = true))
        },
        config = config,
        selection = selection,
        commentatorId = commentatorId,
        getCharCountsForLine = providers.getCommentaryCharCountsForLine,
        getCharCountsForLines = providers.getCommentaryCharCountsForLines,
    )
}

/** The button that gives a split-off commentator back to the commentaries pane. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReattachCommentatorButton(
    text: String,
    onClick: () -> Unit,
) {
    Tooltip({ Text(text) }) {
        IconActionButton(
            key = AllIconsKeys.Actions.SplitVertically,
            onClick = onClick,
            contentDescription = text,
        )
    }
}

@OptIn(ExperimentalSplitPaneApi::class)
@Composable
private fun CommentariesContent(
    selectedLineId: Long,
    providers: Providers,
    bookCommentators: CommentatorSelection,
    commentatorsDefault: CommentatorsDefault,
    commentatorsListScrollIndex: Int,
    commentatorsListScrollOffset: Int,
    columnScroll: CommentariesColumnScroll,
    onEvent: (BookContentEvent) -> Unit,
    textSizes: AnimatedTextSizes,
    findQueryText: String,
    isCommentatorsListVisible: Boolean,
    compact: Boolean,
    prefetchedGroups: List<CommentatorGroup>?,
    diacritics: DiacriticsMode,
    // The passage selected in the text on this line: its commentaries stay, the others fade
    selectedPassage: SelectedPassage?,
    detachedCommentators: List<String>,
) {
    val commentatorSelection =
        rememberCommentarySelectionData(
            lineId = selectedLineId,
            getCommentatorGroupsForLine = providers.getCommentatorGroupsForLine,
            prefetchedGroups = prefetchedGroups,
        )

    val titleToIdMap = commentatorSelection.titleToIdMap
    val commentatorGroups = commentatorSelection.groups

    if (titleToIdMap.isEmpty()) {
        CenteredMessage(stringResource(Res.string.no_commentaries_for_line))
        return
    }

    // Flatten the grouped commentators to preserve global ordering (category, then pubDate)
    val commentatorsInDisplayOrder =
        remember(commentatorGroups) {
            commentatorGroups.flatMap { group -> group.commentators.map(CommentatorItem::name) }
        }

    // Manage selected commentators: those of the line's own the book shows (CommentatorSelection), from its first frame
    val listed = remember(commentatorGroups) { commentatorGroups.listedCommentators() }
    val shownIds = remember(bookCommentators, listed) { bookCommentators.shownOf(listed) }
    val selectedCommentators =
        rememberSelectedCommentators(
            availableCommentators = commentatorsInDisplayOrder,
            initiallySelectedIds = shownIds,
            titleToIdMap = titleToIdMap,
            onSelectionChange = { ids ->
                onEvent(BookContentEvent.SelectedCommentatorsChanged(selectedLineId, ids, listed))
            },
        )

    CommentatorsListAndTexts(
        isListVisible = isCommentatorsListVisible,
        compact = compact,
        list = {
            CommentatorsList(
                groups = commentatorGroups,
                selectedCommentators = selectedCommentators.value,
                initialScrollIndex = commentatorsListScrollIndex,
                initialScrollOffset = commentatorsListScrollOffset,
                onScroll = { index, offset ->
                    onEvent(BookContentEvent.CommentatorsListScrolled(index, offset))
                },
                detachedCommentators = detachedCommentators,
                default = commentatorsDefault,
                onReattach = { name -> onEvent(BookContentEvent.ReattachCommentator(name)) },
                onSelectionChange = { names, checked ->
                    selectedCommentators.value =
                        if (checked) {
                            selectedCommentators.value + names
                        } else {
                            selectedCommentators.value - names.toSet()
                        }
                },
                onAllChange = { checked ->
                    onEvent(BookContentEvent.AllCommentatorsChanged(selectedLineId, checked, listed))
                },
                onGroupChange = { group, checked ->
                    onEvent(BookContentEvent.CommentatorGroupChanged(selectedLineId, group, checked, listed))
                },
            )
        },
        texts = {
            // Ensure selected commentators are always displayed in a stable order,
            // independent of the order in which they were selected.
            val selectedInDisplayOrder =
                remember(commentatorsInDisplayOrder, selectedCommentators.value, detachedCommentators) {
                    commentatorsInDisplayOrder
                        .filter { it in selectedCommentators.value && it !in detachedCommentators }
                        .toImmutableList()
                }
            CommentariesDisplay(
                selectedCommentators = selectedInDisplayOrder,
                titleToIdMap = titleToIdMap,
                selection = LineSelection.Single(selectedLineId),
                providers = providers,
                columnScroll = columnScroll,
                onEvent = onEvent,
                textSizes = textSizes,
                findQueryText = findQueryText,
                diacritics = diacritics,
                selectedPassage = selectedPassage,
                allInOwnPanes = selectedCommentators.value.any { it in detachedCommentators },
                canDetach = DetachedCommentators.canDetach(detachedCommentators),
            )
        },
    )
}

/**
 * Multi-line version of CommentariesContent for multi-selection.
 * Aggregates commentators and commentaries from all selected lines.
 */
@OptIn(ExperimentalSplitPaneApi::class)
@Composable
private fun MultiLineCommentariesContent(
    selectedLineIds: ImmutableList<Long>,
    providers: Providers,
    primarySelectedLineId: Long?,
    bookCommentators: CommentatorSelection,
    commentatorsDefault: CommentatorsDefault,
    commentatorsListScrollIndex: Int,
    commentatorsListScrollOffset: Int,
    columnScroll: CommentariesColumnScroll,
    onEvent: (BookContentEvent) -> Unit,
    textSizes: AnimatedTextSizes,
    findQueryText: String,
    isCommentatorsListVisible: Boolean,
    compact: Boolean,
    diacritics: DiacriticsMode,
    detachedCommentators: List<String>,
) {
    val primaryLineId = primarySelectedLineId ?: selectedLineIds.firstOrNull() ?: return

    // Use multi-line provider to get aggregated commentator groups
    val commentatorGroups by produceState<List<CommentatorGroup>>(emptyList(), selectedLineIds) {
        value = providers.getCommentatorGroupsForLines(selectedLineIds)
    }

    val titleToIdMap =
        remember(commentatorGroups) {
            commentatorGroups.flatMap { it.commentators }.associate { it.name to it.bookId }
        }

    if (titleToIdMap.isEmpty()) {
        CenteredMessage(stringResource(Res.string.no_commentaries_for_line))
        return
    }

    val commentatorsInDisplayOrder =
        remember(commentatorGroups) {
            commentatorGroups.flatMap { group -> group.commentators.map(CommentatorItem::name) }
        }

    val listed = remember(commentatorGroups) { commentatorGroups.listedCommentators() }
    val shownIds = remember(bookCommentators, listed) { bookCommentators.shownOf(listed) }
    val selectedCommentators =
        rememberSelectedCommentators(
            availableCommentators = commentatorsInDisplayOrder,
            initiallySelectedIds = shownIds,
            titleToIdMap = titleToIdMap,
            onSelectionChange = { ids ->
                onEvent(BookContentEvent.SelectedCommentatorsChanged(primaryLineId, ids, listed))
            },
        )

    CommentatorsListAndTexts(
        isListVisible = isCommentatorsListVisible,
        compact = compact,
        list = {
            CommentatorsList(
                groups = commentatorGroups,
                selectedCommentators = selectedCommentators.value,
                initialScrollIndex = commentatorsListScrollIndex,
                initialScrollOffset = commentatorsListScrollOffset,
                onScroll = { index, offset ->
                    onEvent(BookContentEvent.CommentatorsListScrolled(index, offset))
                },
                detachedCommentators = detachedCommentators,
                default = commentatorsDefault,
                onReattach = { name -> onEvent(BookContentEvent.ReattachCommentator(name)) },
                onSelectionChange = { names, checked ->
                    selectedCommentators.value =
                        if (checked) {
                            selectedCommentators.value + names
                        } else {
                            selectedCommentators.value - names.toSet()
                        }
                },
                onAllChange = { checked ->
                    onEvent(BookContentEvent.AllCommentatorsChanged(primaryLineId, checked, listed))
                },
                onGroupChange = { group, checked ->
                    onEvent(BookContentEvent.CommentatorGroupChanged(primaryLineId, group, checked, listed))
                },
            )
        },
        texts = {
            val selectedInDisplayOrder =
                remember(commentatorsInDisplayOrder, selectedCommentators.value, detachedCommentators) {
                    commentatorsInDisplayOrder
                        .filter { it in selectedCommentators.value && it !in detachedCommentators }
                        .toImmutableList()
                }
            CommentariesDisplay(
                selectedCommentators = selectedInDisplayOrder,
                titleToIdMap = titleToIdMap,
                selection = LineSelection.Multi(selectedLineIds),
                providers = providers,
                columnScroll = columnScroll,
                onEvent = onEvent,
                textSizes = textSizes,
                findQueryText = findQueryText,
                diacritics = diacritics,
                allInOwnPanes = selectedCommentators.value.any { it in detachedCommentators },
                canDetach = DetachedCommentators.canDetach(detachedCommentators),
            )
        },
    )
}

/**
 * The commentators list beside the texts, in a split pane; in a [compact] pane, the list in the texts' place
 * while it is open.
 */
@OptIn(ExperimentalSplitPaneApi::class)
@Composable
internal fun CommentatorsListAndTexts(
    isListVisible: Boolean,
    compact: Boolean,
    list: @Composable () -> Unit,
    texts: @Composable () -> Unit,
) {
    // Movable: the texts and the list keep their state when the pane crosses the compact width.
    val currentList by rememberUpdatedState(list)
    val currentTexts by rememberUpdatedState(texts)
    val movableList = remember { movableContentOf { currentList() } }
    val movableTexts = remember { movableContentOf { currentTexts() } }
    if (compact) {
        if (isListVisible) movableList() else movableTexts()
        return
    }
    val splitState = rememberSplitPaneState(COMMENTATORS_LIST_SPLIT)

    LaunchedEffect(isListVisible) {
        if (!isListVisible) {
            splitState.positionPercentage = 0f
        } else if (splitState.positionPercentage <= 0f) {
            splitState.positionPercentage = COMMENTATORS_LIST_SPLIT
        }
    }

    EnhancedHorizontalSplitPane(
        splitPaneState = splitState.asStable(),
        firstMinSize = if (isListVisible) CommentatorsListMinWidth.value else 0f,
        showSplitter = isListVisible,
        showDivider = true,
        firstContent = { if (isListVisible) movableList() },
        secondContent = { movableTexts() },
    )
}

@OptIn(FlowPreview::class)
@Composable
internal fun CommentatorsList(
    groups: List<CommentatorGroup>,
    selectedCommentators: Set<String>,
    initialScrollIndex: Int,
    initialScrollOffset: Int,
    onScroll: (Int, Int) -> Unit,
    // In panes of their own: their row gives them back to this pane
    detachedCommentators: List<String>,
    // The reader's own default for the book, set and let go by the pin beside "כל המפרשים"
    default: CommentatorsDefault,
    onReattach: (String) -> Unit,
    // Checks or unchecks these commentators: one, a group's or all of them
    onSelectionChange: (Collection<String>, Boolean) -> Unit,
    // "כל המפרשים" checked or unchecked, for the book's other lines too (CommentatorSelection)
    onAllChange: (Boolean) -> Unit,
    // A group's checkbox checked or unchecked, for the book's other lines too (CommentatorSelection)
    onGroupChange: (String, Boolean) -> Unit,
) {
    val currentOnScroll by rememberUpdatedState(onScroll)
    val allNames = remember(groups) { groups.flatMap { group -> group.commentators.map(CommentatorItem::name) } }
    Box(modifier = Modifier.fillMaxSize()) {
        val listState =
            rememberLazyListState(
                initialFirstVisibleItemIndex = initialScrollIndex,
                initialFirstVisibleItemScrollOffset = initialScrollOffset,
            )

        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .debounce(SCROLL_DEBOUNCE)
                .collect { (i, o) -> currentOnScroll(i, o) }
        }

        Row(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            VerticallyScrollableContainer(
                scrollState = listState as ScrollableState,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    val showGroupHeaders = groups.size > 1
                    // All of them at once, rather than one by one; the row ends with the pin of the reader's default
                    item(key = "select-all") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CommentatorsCheckAllRow(
                                text = stringResource(Res.string.commentators_select_all),
                                names = allNames,
                                selectedCommentators = selectedCommentators,
                                onSelectionChange = { names, checked ->
                                    onSelectionChange(names, checked)
                                    onAllChange(checked)
                                },
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            // Clear of the list's scrollbar, which lies over the row's end
                            CommentatorsDefaultPin(default, Modifier.padding(end = 10.dp))
                        }
                    }
                    item(key = "select-all-divider") {
                        HorizontalDivider()
                    }
                    groups.forEachIndexed { groupIndex, group ->
                        if (group.commentators.isEmpty()) return@forEachIndexed

                        if (groupIndex > 0) {
                            item(key = "divider-$groupIndex") {
                                HorizontalDivider()
                            }
                        }

                        if (showGroupHeaders && group.label.isNotBlank()) {
                            item(key = "header-$groupIndex-${group.label}") {
                                // The group's checkbox checks or unchecks all its commentators, on the other lines too
                                CommentatorsCheckAllRow(
                                    text = group.label,
                                    names = group.commentators.map(CommentatorItem::name),
                                    selectedCommentators = selectedCommentators,
                                    onSelectionChange = { names, checked ->
                                        onSelectionChange(names, checked)
                                        onGroupChange(group.label, checked)
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        items(
                            count = group.commentators.size,
                            key = { index -> group.commentators[index].bookId },
                        ) { idx ->
                            val commentatorItem = group.commentators[idx]
                            val commentator = commentatorItem.name
                            val isSelected =
                                remember(selectedCommentators, commentator) {
                                    commentator in selectedCommentators
                                }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CheckboxRow(
                                    text = commentator,
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        onSelectionChange(listOf(commentator), checked)
                                    },
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp),
                                )
                                if (commentator in detachedCommentators) {
                                    ReattachCommentatorButton(
                                        text = stringResource(Res.string.commentator_detached_hint),
                                        onClick = { onReattach(commentator) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentariesDisplay(
    selectedCommentators: ImmutableList<String>,
    titleToIdMap: Map<String, Long>,
    selection: LineSelection,
    providers: Providers,
    columnScroll: CommentariesColumnScroll,
    onEvent: (BookContentEvent) -> Unit,
    textSizes: AnimatedTextSizes,
    findQueryText: String,
    diacritics: DiacriticsMode,
    // Some selected commentators are in panes of their own: none left here means they all are
    allInOwnPanes: Boolean,
    canDetach: Boolean,
    selectedPassage: SelectedPassage? = null,
) {
    if (selectedCommentators.isEmpty()) {
        CenteredMessage(
            message =
                stringResource(
                    if (allInOwnPanes) Res.string.commentators_all_detached else Res.string.select_at_least_one_commentator,
                ),
            fontSize = textSizes.commentTextSize,
        )
        return
    }

    val layoutConfig =
        rememberCommentariesLayoutConfig(
            selectedCommentators = selectedCommentators,
            titleToIdMap = titleToIdMap,
            selection = selection,
            textSizes = textSizes,
            findQueryText = findQueryText,
            diacritics = diacritics,
            selectedPassage = selectedPassage,
            onEvent = onEvent,
            canDetach = canDetach,
        )

    CommentatorsGrid(
        config = layoutConfig,
        selection = selection,
        providers = providers,
        columnScroll = columnScroll,
        onEvent = onEvent,
    )
}

@Composable
private fun CommentatorsGrid(
    config: CommentariesLayoutConfig,
    selection: LineSelection,
    providers: Providers,
    columnScroll: CommentariesColumnScroll,
    onEvent: (BookContentEvent) -> Unit,
) {
    val pagerFlowCache = remember(selection) { mutableMapOf<Long, Flow<PagingData<CommentaryWithText>>>() }
    val listStateCache = remember(selection) { mutableMapOf<Long, LazyListState>() }
    val restoredCommentatorIds = remember(selection) { mutableStateMapOf<Long, Boolean>() }

    CommentatorsGridScaffold(
        config = config,
        initialPage = columnScroll.pageIndex,
        onPageChange = { page -> onEvent(BookContentEvent.CommentariesPageChanged(page)) },
        onFlushPersist = { onEvent(BookContentEvent.FlushCommentariesState) },
        onVisibleChange = { names ->
            onEvent(BookContentEvent.CommentariesVisibleChanged(names.mapNotNullTo(mutableSetOf()) { config.titleToIdMap[it] }))
        },
        focusCommentator =
            config.selectedPassage
                ?.takeIf { it.lineId == (selection as? LineSelection.Single)?.lineId }
                ?.let { passage -> config.selectedCommentators.filter { config.titleToIdMap[it] in passage.targetBookIds } }
                // The reader's commentator when he comments on the passage, else its first
                ?.let { onPassage -> columnScroll.kept?.among(onPassage) ?: onPassage.firstOrNull() },
        kept = columnScroll.kept,
        line = selection,
    ) { commentatorId ->
        val pagerFlow =
            remember(commentatorId, pagerFlowCache) {
                // The open commentator's TEXT is built lazily here, on first display — it is NOT
                // covered by the connections prefetch (which only loads the commentator list).
                pagerFlowCache.getOrPut(commentatorId) {
                    providers.buildCommentariesPagerFor(selection, commentatorId)
                }
            }
        val initialIndex =
            columnScroll.indexByCommentator[commentatorId]
                ?: columnScroll.fallbackScrollIndex
        val initialOffset =
            columnScroll.offsetByCommentator[commentatorId]
                ?: columnScroll.fallbackScrollOffset
        val listState =
            remember(commentatorId, listStateCache) {
                listStateCache.getOrPut(commentatorId) {
                    LazyListState(
                        firstVisibleItemIndex = initialIndex.coerceAtLeast(0),
                        firstVisibleItemScrollOffset = initialOffset.coerceAtLeast(0),
                    )
                }
            }

        CommentariesPagedList(
            pagerFlow = pagerFlow,
            listState = listState,
            initialIndex = initialIndex,
            initialOffset = initialOffset,
            shouldRestore = restoredCommentatorIds[commentatorId] != true,
            onRestore = { restoredCommentatorIds[commentatorId] = true },
            onScrollSettle = { i, o ->
                onEvent(BookContentEvent.CommentaryColumnScrolled(commentatorId, i, o, persist = true))
            },
            config = config,
            selection = selection,
            commentatorId = commentatorId,
            getCharCountsForLine = providers.getCommentaryCharCountsForLine,
            getCharCountsForLines = providers.getCommentaryCharCountsForLines,
        )
    }
}

/**
 * Paged list of [CommentaryItem]s for one commentator, wrapped in a [SelectionContainer].
 * Shared by single-line and multi-line views.
 *
 * IMPORTANT — [pagerFlow] identity drives the one-shot scroll restore. Callers MUST build it via
 * `remember(key1, key2, ...) { providers.buildPagerFor(...) }` so that the same logical source
 * yields the same [Flow] reference across recompositions. Passing a freshly-constructed Flow on
 * every recomposition (e.g. inline `providers.buildPagerFor(...).map { ... }`) will reset the
 * one-shot state on each frame and fight the user's scroll position.
 */
@OptIn(FlowPreview::class)
@Composable
private fun CommentariesPagedList(
    pagerFlow: Flow<PagingData<CommentaryWithText>>,
    listState: LazyListState,
    initialIndex: Int,
    initialOffset: Int,
    shouldRestore: Boolean,
    onRestore: () -> Unit,
    onScrollSettle: (Int, Int) -> Unit,
    config: CommentariesLayoutConfig,
    selection: LineSelection,
    commentatorId: Long,
    getCharCountsForLine: suspend (Long, Long) -> List<Int>,
    getCharCountsForLines: suspend (List<Long>, Long) -> List<Int>,
) {
    val currentOnRestore by rememberUpdatedState(onRestore)
    val currentOnScrollSettle by rememberUpdatedState(onScrollSettle)
    val lazyPagingItems = pagerFlow.collectAsLazyPagingItems()
    val annotationCache = remember(selection, commentatorId) { StableAnnotatedCache() }

    // User highlights for the commentary books currently shown. Commentary lines belong to
    // their own target book, so highlights are keyed by (targetBookId, targetLineId) — the same
    // key used when that commentary is opened as a main book, so they stay in sync.
    val highlightStore = LocalAppGraph.current.highlightStore
    val selectionContext = LocalAppGraph.current.selectionContext
    val highlightsByBook by highlightStore.highlightsByBook.collectAsState()
    LaunchedEffect(lazyPagingItems, highlightStore) {
        snapshotFlow {
            lazyPagingItems.itemSnapshotList.items
                .map { it.link.targetBookId }
                .toSet()
        }.distinctUntilChanged()
            .collect { bookIds -> bookIds.forEach { highlightStore.loadBook(it) } }
    }
    val highlightsByBookLine =
        remember(highlightsByBook) {
            highlightsByBook.mapValues { (_, lines) -> lines.groupBy { it.lineId } }
        }

    // The passage selected in the text: the commentary lines it leads to stand out on a light tint, and the column brings
    // the first in view once. Nothing fades: a commentary not linked may still be about it.
    val singleLineId = (selection as? LineSelection.Single)?.lineId
    val passage = config.selectedPassage?.takeIf { it.lineId == singleLineId }
    val passageColor = JewelTheme.globalColors.outlines.focused
    // The column's own scroll restore yields to the passage when the passage leads here
    val passageLeadsHere = passage != null && commentatorId in passage.targetBookIds
    val currentShouldRestore by rememberUpdatedState(shouldRestore)
    LaunchedEffect(passage, pagerFlow) {
        val targets = passage?.targetLineIds ?: return@LaunchedEffect
        // After the first load and the column's restore, which would otherwise move it back
        snapshotFlow { currentShouldRestore || lazyPagingItems.loadState.refresh is LoadState.Loading }.first { !it }
        val index = loadedIndexOf(lazyPagingItems, targets) ?: return@LaunchedEffect
        // Brought in view unless already wholly shown
        val layout = listState.layoutInfo
        val shown = layout.visibleItemsInfo.firstOrNull { it.index == index }
        val isWhollyShown =
            shown != null && shown.offset >= layout.viewportStartOffset && shown.offset + shown.size <= layout.viewportEndOffset
        if (!isWhollyShown) listState.animateScrollToItem(index)
    }

    // Ordered char-count vector for every commentary matching this selection ×
    // commentator (same filter + order as the pager). The scrollbar converts every
    // value to `ceil(charCount / capacity) * capacity` to derive visual-line count.
    // Sourced from the VM via `Providers` so failures fold to an empty list (no view
    // crash) and the data path mirrors `bookCharCounts` for the main book scrollbar.
    val getCharCountsForLineRef by rememberUpdatedState(getCharCountsForLine)
    val getCharCountsForLinesRef by rememberUpdatedState(getCharCountsForLines)
    val allCharCounts by produceState(initialValue = emptyList<Int>(), selection, commentatorId) {
        value =
            when (selection) {
                is LineSelection.Single -> getCharCountsForLineRef(selection.lineId, commentatorId)
                is LineSelection.Multi -> getCharCountsForLinesRef(selection.lineIds, commentatorId)
            }
    }

    // Scrollbar metrics, all exact and deterministic:
    //  - `textLayoutWidthPx` is the constraint Compose used to wrap each item's Text,
    //    captured once from the first rendered item's `onTextLayout`. Automatically
    //    reflects nested paddings without us having to know their values.
    //  - `capacity` is computed by `TextMeasurer` against that width and the exact font
    //    settings — deterministic, updates naturally on resize / font change, never
    //    fluctuates during scroll.
    //  - `lineHeightPx` comes from `fontSize × lineHeight multiplier`, converted via
    //    density. This is the actual per-visual-line pixel cost Compose applies.
    //  - `paddingPerItemPx` is the total vertical padding wrapping every `CommentaryItem`
    //    (see `padding(vertical = 8.dp)` below → 16 dp).
    var textLayoutWidthPx by remember(selection, commentatorId) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val lineHeightPx =
        with(density) {
            (config.textSizes.commentTextSize * config.textSizes.lineHeight).sp.toPx()
        }
    val paddingPerItemPx = with(density) { (CommentaryItemVerticalPaddingPerSide * 2).toPx() }
    val capacity by remember(textLayoutWidthPx, config.textSizes, config.fontFamily) {
        derivedStateOf {
            if (textLayoutWidthPx <= 0) {
                0
            } else {
                val reference = CAPACITY_REFERENCE
                val result =
                    textMeasurer.measure(
                        text = AnnotatedString(reference),
                        style =
                            TextStyle(
                                fontSize = config.textSizes.commentTextSize.sp,
                                fontFamily = config.fontFamily,
                                lineHeight = (config.textSizes.commentTextSize * config.textSizes.lineHeight).sp,
                            ),
                        constraints = Constraints(maxWidth = textLayoutWidthPx),
                    )
                (reference.length / result.lineCount.coerceAtLeast(1)).coerceAtLeast(1)
            }
        }
    }

    val restoreIndex = remember(pagerFlow) { initialIndex }
    val restoreOffset = remember(pagerFlow) { initialOffset }
    LaunchedEffect(pagerFlow, lazyPagingItems.loadState.refresh, shouldRestore) {
        if (shouldRestore && lazyPagingItems.loadState.refresh !is LoadState.Loading) {
            if (passageLeadsHere) {
                currentOnRestore()
            } else if (lazyPagingItems.itemCount > 0) {
                val safeIndex = restoreIndex.coerceIn(0, lazyPagingItems.itemCount - 1)
                val safeOffset = restoreOffset.coerceAtLeast(0)
                listState.scrollToItem(safeIndex, safeOffset)
                currentOnRestore()
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress,
            )
        }.distinctUntilChanged()
            .drop(1)
            .debounce(SCROLL_DEBOUNCE)
            .collect { (i, o, isScrollInProgress) ->
                if (!isScrollInProgress) {
                    currentOnScrollSettle(i, o)
                }
            }
    }

    SelectionContainer(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(end = 12.dp),
            ) {
                items(
                    count = lazyPagingItems.itemCount,
                    key = { index -> lazyPagingItems[index]?.link?.id ?: index },
                ) { index ->
                    lazyPagingItems[index]?.let { commentary ->
                        // Stable per-line list; non-highlighted lines get the emptyList() singleton.
                        val lineHighlights =
                            highlightsByBookLine[commentary.link.targetBookId]
                                ?.get(commentary.link.targetLineId) ?: emptyList()
                        CommentaryItem(
                            isInPassage = passage != null && commentary.link.targetLineId in passage.targetLineIds,
                            passageColor = passageColor,
                            linkId = commentary.link.id,
                            targetText = commentary.targetText,
                            textSizes = config.textSizes,
                            fontFamily = config.fontFamily,
                            boldScale = config.boldScale,
                            highlightQuery = config.highlightQuery,
                            diacritics = config.diacritics,
                            annotationCache = annotationCache,
                            userHighlights = lineHighlights,
                            onSecondaryClick = {
                                // Publish the whole column (ordered) so a multi-line selection
                                // can be resolved across consecutive commentary entries.
                                selectionContext.setActiveCommentaryColumn(
                                    lazyPagingItems.itemSnapshotList.items.map {
                                        CommentaryLineRef(
                                            bookId = it.link.targetBookId,
                                            lineId = it.link.targetLineId,
                                            content = it.targetText,
                                        )
                                    },
                                )
                            },
                            onClick = { config.onCommentClick(commentary) },
                            // Pardes: a click focuses the comment, the arrows step from it (request 110 of stage 3)
                            modifier = Modifier.focusOnClick(LocalCommentFocus.current, commentary),
                            onLayoutWidthMeasure = { width ->
                                if (textLayoutWidthPx == 0 && width > 0) {
                                    textLayoutWidthPx = width
                                }
                            },
                        )
                    }
                }

                when (val loadState = lazyPagingItems.loadState.refresh) {
                    is LoadState.Loading -> item { LoadingIndicator() }
                    is LoadState.Error -> item { ErrorMessage(loadState.error) }
                    else -> {}
                }
            }
            CommentariesScrollbar(
                listState = listState,
                lazyPagingItems = lazyPagingItems,
                allCharCounts = allCharCounts,
                capacity = capacity,
                lineHeightPx = lineHeightPx,
                paddingPerItemPx = paddingPerItemPx,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
            )
        }
    }
}

private const val PASSAGE_TINT_ALPHA = 0.1f
private const val PAGE_LOAD_TIMEOUT_MS = 3_000L

/**
 * The position in the column (placeholders counted) of the first commentary among [targets], asking for the next
 * pages while it is not loaded yet; null when the column ends, or a page does not come, without it.
 */
private suspend fun loadedIndexOf(
    items: LazyPagingItems<CommentaryWithText>,
    targets: Set<Long>,
): Int? {
    while (true) {
        val snapshot = items.itemSnapshotList
        val index = snapshot.indexOfFirst { it != null && it.link.targetLineId in targets }
        if (index >= 0) return index
        if (items.loadState.append.endOfPaginationReached || items.itemCount == 0) return null
        val count = items.itemCount
        // Reading the last item asks the pager for the next page
        items[count - 1]
        withTimeoutOrNull(PAGE_LOAD_TIMEOUT_MS) { snapshotFlow { items.itemCount }.first { it > count } } ?: return null
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CommentaryItem(
    linkId: Long,
    targetText: String,
    textSizes: AnimatedTextSizes,
    fontFamily: FontFamily,
    highlightQuery: String,
    diacritics: DiacriticsMode,
    annotationCache: StableAnnotatedCache,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boldScale: Float = 1.0f,
    userHighlights: List<UserHighlight> = emptyList(),
    onSecondaryClick: () -> Unit = {},
    onLayoutWidthMeasure: (Int) -> Unit = {},
    // Led to by the passage selected in the text: on a light tint of the accent, faded in, kept while selected
    isInPassage: Boolean = false,
    passageColor: Color = Color.Unspecified,
) {
    val passageTint by animateFloatAsState(if (isInPassage) 1f else 0f, tween(durationMillis = 250))
    Column(
        modifier =
            modifier
                .drawBehind {
                    if (passageTint > 0f) {
                        drawRoundRect(passageColor.copy(alpha = PASSAGE_TINT_ALPHA * passageTint), cornerRadius = CornerRadius(6.dp.toPx()))
                    }
                }.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = CommentaryItemVerticalPaddingPerSide)
                .onPointerEvent(PointerEventType.Press) { event ->
                    // Record this commentary line as the highlight target (analogous to the main
                    // pane's onContextClick) so the shared context menu can anchor here.
                    // Pardes: on a primary press too, so a selection dragged here is found in its column (the copy with
                    // source of a commentary, CommentarySource.kt)
                    if (event.buttons.isSecondaryPressed || event.buttons.isPrimaryPressed) onSecondaryClick()
                }.pointerInput(onClick) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modifiers = currentEvent.keyboardModifiers
                        val isCtrlMetaPrimary =
                            (modifiers.isCtrlPressed || modifiers.isMetaPressed) &&
                                currentEvent.buttons.isPrimaryPressed
                        if (isCtrlMetaPrimary) {
                            down.consume()
                        }
                        val up = waitForUpOrCancellation()
                        if (isCtrlMetaPrimary && up != null) {
                            up.consume()
                            onClick()
                        }
                    }
                },
    ) {
        val processedText =
            remember(linkId, targetText, diacritics) {
                diacritics.apply(targetText)
            }

        // Footnote marker color from theme
        val footnoteMarkerColor = JewelTheme.globalColors.outlines.focused

        val isDarkTheme = JewelTheme.isDark
        val imageColorFilter: @Composable () -> ColorFilter? =
            remember(isDarkTheme) {
                { if (isDarkTheme) SkiaHtmlImageBuilder.InvertColorFilter else null }
            }

        val annotationCacheKey =
            remember(linkId, processedText, textSizes.commentTextSize, boldScale, footnoteMarkerColor, isDarkTheme) {
                HtmlAnnotationCacheKey(
                    itemId = linkId,
                    contentHash = processedText.hashCode(),
                    contentLength = processedText.length,
                    baseTextSize = textSizes.commentTextSize,
                    boldScale = boldScale,
                    footnoteMarkerColor = footnoteMarkerColor,
                    invertImages = isDarkTheme,
                )
            }
        val annotation =
            rememberAsyncHtmlAnnotation(
                cacheKey = annotationCacheKey,
                html = processedText,
                baseTextSize = textSizes.commentTextSize,
                boldScale = boldScale,
                footnoteMarkerColor = footnoteMarkerColor,
                imageColorFilter = imageColorFilter,
                annotatedCache = annotationCache,
            )

        if (E2e.enabled) SideEffect { E2eReader.commentaryDrawn(linkId, ready = annotation != null) }
        if (annotation == null) {
            Text(
                text = htmlAnnotationPlaceholderText(processedText.length),
                textAlign = TextAlign.Justify,
                fontSize = textSizes.commentTextSize.sp,
                fontFamily = fontFamily,
                lineHeight = (textSizes.commentTextSize * textSizes.lineHeight).sp,
                onTextLayout = { result ->
                    val cw = result.layoutInput.constraints.maxWidth
                    if (cw > 0 && cw != Int.MAX_VALUE) onLayoutWidthMeasure(cw)
                },
            )
        } else {
            val annotated = annotation.annotated
            val inlineImageContent = annotation.inlineContent

            // Plain text WITH diacritics for offset remapping (see LineItem in BookContentView).
            val needsOriginalText = diacritics != DiacriticsMode.All && userHighlights.isNotEmpty()
            val originalPlainText =
                remember(targetText, needsOriginalText) {
                    if (needsOriginalText) buildAnnotatedFromHtml(targetText, textSizes.commentTextSize, boldScale = 1f).text else null
                }

            val display: AnnotatedString =
                remember(annotated, highlightQuery, userHighlights, diacritics, originalPlainText) {
                    // User highlights first, then search highlight on top.
                    val withUserHighlights =
                        applyUserHighlights(
                            annotated = annotated,
                            highlights = userHighlights,
                            originalText = originalPlainText,
                            diacritics = diacritics,
                        )
                    if (highlightQuery.isBlank()) {
                        withUserHighlights
                    } else {
                        highlightAnnotated(withUserHighlights, highlightQuery)
                    }
                }

            Text(
                text = display,
                textAlign = TextAlign.Justify,
                fontFamily = fontFamily,
                lineHeight = (textSizes.commentTextSize * textSizes.lineHeight).sp,
                inlineContent = inlineImageContent,
                onTextLayout = { result ->
                    val cw = result.layoutInput.constraints.maxWidth
                    if (cw > 0 && cw != Int.MAX_VALUE) onLayoutWidthMeasure(cw)
                },
            )
        }
    }
}

@Composable
private fun CenteredMessage(
    message: String,
    fontSize: Float = 14f,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            fontSize = fontSize.sp,
        )
    }
}

@Composable
private fun LoadingIndicator() {
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ErrorMessage(error: Throwable) {
    Text(
        text = error.message ?: "Error loading commentaries",
        modifier = Modifier.padding(16.dp),
    )
}

// Helper functions and data classes

@Composable
private fun rememberAnimatedTextSettings(): AnimatedTextSizes {
    val appSettings = LocalAppGraph.current.appSettings
    val rawTextSize by appSettings.textSizeFlow.collectAsState()
    val isTabSelected = LocalTabSelected.current
    val isBookContentZoomInProgress = LocalBookContentZoomInProgress.current
    val zoomAnimSpec = if (isTabSelected && !isBookContentZoomInProgress) tween<Float>(durationMillis = 200) else snap()
    val commentTextSize by animateFloatAsState(
        targetValue = rawTextSize * 0.875f,
        animationSpec = zoomAnimSpec,
        label = "commentTextSizeAnim",
    )
    val rawLineHeight by appSettings.lineHeightFlow.collectAsState()
    val lineHeight by animateFloatAsState(
        targetValue = rawLineHeight,
        animationSpec = zoomAnimSpec,
        label = "commentLineHeightAnim",
    )

    return remember(commentTextSize, lineHeight) {
        AnimatedTextSizes(commentTextSize, lineHeight)
    }
}

@Immutable
private data class CommentatorSelectionData(
    val titleToIdMap: Map<String, Long>,
    val groups: List<CommentatorGroup>,
)

@Composable
private fun rememberCommentarySelectionData(
    lineId: Long,
    getCommentatorGroupsForLine: suspend (Long) -> List<CommentatorGroup>,
    prefetchedGroups: List<CommentatorGroup>? = null,
): CommentatorSelectionData {
    var groups by remember(lineId, prefetchedGroups) {
        mutableStateOf(prefetchedGroups ?: emptyList())
    }
    val currentGetCommentatorGroupsForLine by rememberUpdatedState(getCommentatorGroupsForLine)

    LaunchedEffect(lineId, prefetchedGroups) {
        if (prefetchedGroups != null) {
            groups = prefetchedGroups
            return@LaunchedEffect
        }

        runSuspendCatching { currentGetCommentatorGroupsForLine(lineId) }
            .onSuccess { loaded -> groups = loaded }
            .onFailure { groups = emptyList() }
    }

    val titleToIdMap =
        remember(groups) {
            val map = LinkedHashMap<String, Long>()
            groups.forEach { group ->
                group.commentators.forEach { item ->
                    if (!map.containsKey(item.name)) {
                        map[item.name] = item.bookId
                    }
                }
            }
            map
        }

    return remember(groups, titleToIdMap) {
        CommentatorSelectionData(
            titleToIdMap = titleToIdMap,
            groups = groups,
        )
    }
}

/**
 * A checkbox over several commentators (a group's, or all): checked when all are, half when some are. A click
 * checks them all, or unchecks them all when all are checked.
 */
@Composable
private fun CommentatorsCheckAllRow(
    text: String,
    names: List<String>,
    selectedCommentators: Set<String>,
    onSelectionChange: (Collection<String>, Boolean) -> Unit,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val state = commentatorsCheckState(names, selectedCommentators)
    TriStateCheckboxRow(
        text = text,
        state = state,
        onClick = { onSelectionChange(names, state != ToggleableState.On) },
        textStyle = JewelTheme.defaultTextStyle.copy(fontWeight = fontWeight, fontSize = 13.sp),
        modifier = modifier.padding(vertical = 2.dp, horizontal = 8.dp),
    )
}

/** On when all of [names] are selected, Off when none is, Indeterminate otherwise. */
internal fun commentatorsCheckState(
    names: Collection<String>,
    selected: Set<String>,
): ToggleableState {
    val count = names.count { it in selected }
    return when {
        names.isEmpty() || count == 0 -> ToggleableState.Off
        count == names.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

@Composable
private fun rememberSelectedCommentators(
    availableCommentators: List<String>,
    initiallySelectedIds: Set<Long>,
    titleToIdMap: Map<String, Long>,
    onSelectionChange: (Set<Long>) -> Unit,
): MutableState<Set<String>> {
    // Starts from the selection to show rather than empty: an empty first frame showed nothing until an effect ran.
    val selectedCommentators =
        remember(availableCommentators) {
            mutableStateOf(commentatorNames(initiallySelectedIds, titleToIdMap))
        }
    // Only skip emissions when we programmatically change selection
    val skipEmit = remember { mutableStateOf(false) }
    val currentOnSelectionChange by rememberUpdatedState(onSelectionChange)

    // Initialize selection with optimization
    LaunchedEffect(initiallySelectedIds, titleToIdMap) {
        if (initiallySelectedIds.isNotEmpty() && titleToIdMap.isNotEmpty()) {
            val desiredNames = commentatorNames(initiallySelectedIds, titleToIdMap)
            if (desiredNames != selectedCommentators.value) {
                skipEmit.value = true
                selectedCommentators.value = desiredNames
            }
        }
    }

    // Emit selection changes with optimization
    LaunchedEffect(selectedCommentators.value, titleToIdMap) {
        val ids =
            buildSet {
                selectedCommentators.value.forEach { name ->
                    titleToIdMap[name]?.let { add(it) }
                }
            }
        if (skipEmit.value) {
            skipEmit.value = false
        } else {
            currentOnSelectionChange(ids)
        }
    }

    // Keep selection valid with optimization
    val availableSet =
        remember(availableCommentators) {
            availableCommentators.toSet()
        }

    LaunchedEffect(availableSet) {
        val filtered = selectedCommentators.value.intersect(availableSet)
        if (filtered != selectedCommentators.value) {
            skipEmit.value = true
            selectedCommentators.value = filtered
        }
    }

    return selectedCommentators
}

private fun commentatorNames(
    ids: Set<Long>,
    titleToIdMap: Map<String, Long>,
): Set<String> = buildSet { titleToIdMap.forEach { (name, id) -> if (id in ids) add(name) } }

@Immutable
internal data class AnimatedTextSizes(
    val commentTextSize: Float,
    val lineHeight: Float,
)

/**
 * Stable slice of the per-commentator scroll/page state passed into the commentaries grid.
 * Holds only references that survive an unrelated `content.copy(...)` (e.g. main-list scroll),
 * so the commentaries subtree is not recomposed by book-pane scroll/paging churn.
 */
@Immutable
private data class CommentariesColumnScroll(
    val pageIndex: Int,
    val fallbackScrollIndex: Int,
    val fallbackScrollOffset: Int,
    val indexByCommentator: Map<Long, Int>,
    val offsetByCommentator: Map<Long, Int>,
    // The commentator the pages stay on from line to line; none in a commentator's own pane
    val kept: KeptCommentator? = null,
)

/**
 * Source of lines feeding a commentary view: either a single selected line or a manual
 * multi-selection. Chooses which provider pager to build in [Providers.buildCommentariesPagerFor].
 */
private sealed interface LineSelection {
    data class Single(
        val lineId: Long,
    ) : LineSelection

    data class Multi(
        val lineIds: ImmutableList<Long>,
    ) : LineSelection
}

private fun Providers.buildCommentariesPagerFor(
    selection: LineSelection,
    commentatorId: Long,
): Flow<PagingData<CommentaryWithText>> =
    when (selection) {
        is LineSelection.Single -> buildCommentariesPagerFor(selection.lineId, commentatorId)
        is LineSelection.Multi -> buildCommentariesPagerForLines(selection.lineIds, commentatorId)
    }

/**
 * UI + callbacks shared between the single-line and multi-line commentary views.
 *
 * Deliberately does not carry the line id(s) being displayed — the pager is built by the
 * caller and injected via the [CommentatorsGridScaffold] column slot, so this config stays
 * agnostic of single vs multi-line mode.
 */
@Immutable
internal data class CommentariesLayoutConfig(
    // The passage selected in the text, on a single selected line
    val selectedPassage: SelectedPassage?,
    val selectedCommentators: ImmutableList<String>,
    val titleToIdMap: Map<String, Long>,
    val onCommentClick: (CommentaryWithText) -> Unit,
    val onOpenCommentatorBook: (Long) -> Unit,
    val textSizes: AnimatedTextSizes,
    val fontFamily: FontFamily,
    val boldScale: Float,
    val highlightQuery: String,
    val diacritics: DiacriticsMode,
    val maxCommentatorsPerPage: Int,
    // Lets a commentator be torn off into a pane of its own; null when no more can be, or in such a pane
    val tearOffs: CommentatorTearOffs? = null,
)

@Composable
private fun rememberCommentariesLayoutConfig(
    selectedCommentators: ImmutableList<String>,
    titleToIdMap: Map<String, Long>,
    selection: LineSelection,
    textSizes: AnimatedTextSizes,
    findQueryText: String,
    diacritics: DiacriticsMode,
    selectedPassage: SelectedPassage?,
    onEvent: (BookContentEvent) -> Unit,
    canDetach: Boolean = false,
): CommentariesLayoutConfig {
    val appSettings = LocalAppGraph.current.appSettings
    val windowInfo = LocalWindowInfo.current
    val commentaryFontCode by appSettings.commentaryFontCodeFlow.collectAsState()
    val commentaryFontFamily = FontCatalog.familyFor(commentaryFontCode)
    // Pardes: a pane at the window's side has its own number (request 99 of stage 3)
    val maxCommentatorsPerPage = rememberMaxCommentatorsPerPage()
    val boldScaleForPlatform = FontCatalog.boldScaleFor(commentaryFontCode)
    val tearOffs = LocalCommentatorTearOffs.current

    return remember(
        tearOffs,
        selectedCommentators,
        titleToIdMap,
        selection,
        textSizes,
        commentaryFontFamily,
        boldScaleForPlatform,
        findQueryText,
        diacritics,
        maxCommentatorsPerPage,
        selectedPassage,
        canDetach,
    ) {
        CommentariesLayoutConfig(
            selectedPassage = selectedPassage,
            selectedCommentators = selectedCommentators,
            titleToIdMap = titleToIdMap,
            onCommentClick = { commentary ->
                val mods = windowInfo.keyboardModifiers
                if (mods.isCtrlPressed || mods.isMetaPressed) {
                    onEvent(
                        BookContentEvent.OpenCommentaryTarget(
                            bookId = commentary.link.targetBookId,
                            lineId = commentary.link.targetLineId,
                        ),
                    )
                }
            },
            onOpenCommentatorBook = { bookId ->
                val baseLineIds =
                    when (selection) {
                        is LineSelection.Single -> listOf(selection.lineId)
                        is LineSelection.Multi -> selection.lineIds
                    }
                onEvent(BookContentEvent.OpenBookByIdInNewTab(bookId, baseLineIds))
            },
            textSizes = textSizes,
            fontFamily = commentaryFontFamily,
            boldScale = boldScaleForPlatform,
            highlightQuery = findQueryText,
            diacritics = diacritics,
            maxCommentatorsPerPage = maxCommentatorsPerPage,
            tearOffs = tearOffs.takeIf { canDetach },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommentatorsSidebarToggleButton(
    isVisible: Boolean,
    onToggle: () -> Unit,
) {
    val icon: ImageVector = if (isVisible) LayoutSidebarRight else LayoutSidebarRightOff
    val toggleText =
        if (isVisible) {
            stringResource(Res.string.hide_commentators_sidebar)
        } else {
            stringResource(Res.string.show_commentators_sidebar)
        }
    val painter = rememberVectorPainter(icon)
    Tooltip({ Text(toggleText) }) {
        IconButton(onClick = onToggle) { _ ->
            Icon(
                painter = painter,
                contentDescription = toggleText,
                modifier = Modifier.size(16.dp),
                tint = JewelTheme.globalColors.text.normal,
            )
        }
    }
}

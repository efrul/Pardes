package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.HorizontallyScrollableContainer

// Pardes (request 108 of docs/DESKTOP_STAGE3_PLAN.md: "בעץ הספרים תלמד מגט בראין שכאשר אין מקום ברוחב ניתן לזוז בתוך
// העץ עצמו לצד גם בלי להרחיב אותו, וגם כאשר הפוקוס על פריט הוא מוצג גם מחוץ לגבולות העץ"): a tree's rows as IntelliJ's
// trees have them. Each row is one line, as long as its title; the tree, as wide as its longest row, scrolls sideways
// inside its pane where that is wider; and the row the tree's end cuts, the one under the pointer or else the keys' row
// while the tree has the keyboard's focus, goes on past that end, over the pane beside it, with a border on its free
// sides, its clicks the row's (IntelliJ's expandable items: AbstractExpandableItemsHandler, read on 2026-12-04).

/**
 * The [rows] of a tree in [listState]'s list, each drawn by [row], [indent] in from the start: one line each, the list
 * as wide as its longest row and scrolled sideways inside this box where that is wider, and the row the box's end cuts
 * shown on past it: the row under the pointer, or else [keysRow] (the key of the tree's keys' row while the tree has
 * the keyboard's focus). A row and its cut are drawn at once by [row], each a row of its own: not one slot moved
 * between two places, as compose rules' content-slot-reused fears.
 */
@Suppress("ktlint:compose:content-slot-reused")
@Composable
internal fun <T> WideTreeRows(
    listState: LazyListState,
    rows: List<T>,
    key: (T) -> String,
    indent: (T) -> Dp,
    keysRow: Any?,
    modifier: Modifier = Modifier,
    row: @Composable (T) -> Unit,
) {
    val wide = remember { WideRows() }
    val widest = remember(wide, rows) { derivedStateOf { rows.maxOfOrNull { wide.widthOf(key(it)) } ?: 0 } }
    val wheelStep = with(LocalDensity.current) { WHEEL_STEP.toPx() }
    BoxWithConstraints(modifier.fillMaxSize().shiftWheel(wide.sideways, wheelStep)) {
        val viewport = constraints.maxWidth
        // The list owns its horizontalScroll: this container only draws the scrollbar, reversed in a right-to-left tree
        // (request 111), as Compose's own scrollbar is there and Jewel's is not, so that its thumb stands where the rows
        // in view are and moves their way; the container's own scroll would reverse the rows with it
        HorizontallyScrollableContainer(
            scrollState = wide.sideways as ScrollableState,
            modifier = Modifier.fillMaxSize(),
            reverseLayout = LocalLayoutDirection.current == LayoutDirection.Rtl,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxHeight().horizontalScroll(wide.sideways).listWidth { maxOf(viewport, widest.value) },
            ) {
                items(rows, key = key) { item ->
                    val id = key(item)
                    Box(Modifier.oneLine(viewport) { wide.measured(id, it) }.hoverOf(wide, id).padding(start = indent(item))) {
                        row(item)
                    }
                }
            }
        }
        // The row under the pointer where the end cuts it, or the one whose cut the pointer is over, else the keys' row
        // where the end cuts it
        val shown = listOfNotNull(wide.hovered, wide.overCut, keysRow as? String)
        val cut =
            remember(wide, listState, shown, viewport) {
                derivedStateOf { shown.firstNotNullOfOrNull { wide.cutOf(it, listState, viewport) } }
            }.value
        val cutRow = cut?.let { rows.firstOrNull { item -> key(item) == it.id } }
        if (cut != null && cutRow != null) {
            CutRow(wide, cut) {
                Box(Modifier.padding(start = indent(cutRow))) { row(cutRow) }
            }
        }
    }
}

/** Where the row [id]'s part past the list's end shows: its top in the list, its width and height, and how far past. */
@Immutable
private data class Cut(
    val id: String,
    val top: Int,
    val width: Int,
    val height: Int,
    val past: Int,
)

// The tree's state: its sideways scroll, its rows' widths, and the row under the pointer
@Stable
private class WideRows {
    val sideways = ScrollState(0)

    // The rows' widths as last measured, by key
    private val widths = mutableStateMapOf<String, Int>()

    /** The row under the pointer, in the list. */
    var hovered by mutableStateOf<String?>(null)

    /** The row whose part past the list's end is under the pointer. */
    var overCut by mutableStateOf<String?>(null)

    fun widthOf(id: String): Int = widths[id] ?: 0

    // A row measured: read unobserved, so that no row is laid out again for another's width
    fun measured(
        id: String,
        width: Int,
    ) {
        if (Snapshot.withoutReadObservation { widths[id] } != width) widths[id] = width
    }

    /** The row [id] where [listState]'s list shows it whole and its end goes past the list's [viewport], else null. */
    fun cutOf(
        id: String,
        listState: LazyListState,
        viewport: Int,
    ): Cut? {
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == id } ?: return null
        val whole = item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset
        val past = widthOf(id) - sideways.value - viewport
        return Cut(id, item.offset, widthOf(id), item.size, past).takeIf { whole && past > 0 }
    }
}

// The list [width] wide, read as it is laid out: a row's width changes it with no composition
private fun Modifier.listWidth(width: () -> Int): Modifier =
    layout { measurable, constraints ->
        val listWidth = width()
        val placeable = measurable.measure(constraints.copy(minWidth = listWidth, maxWidth = listWidth))
        layout(listWidth, placeable.height) { placeable.place(0, 0) }
    }

// A row in one line, as wide as it is, which [onWidth] gets, and at least [least] wide, so that the row selected is marked
// across the box and a count at its end is in view; within the list's width, past which a longer row goes on
private fun Modifier.oneLine(
    least: Int,
    onWidth: (Int) -> Unit,
): Modifier =
    layout { measurable, constraints ->
        val natural = measurable.maxIntrinsicWidth(Constraints.Infinity)
        onWidth(natural)
        val width = maxOf(natural, least)
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(minOf(width, constraints.maxWidth), placeable.height) { placeable.placeRelative(0, 0) }
    }

// Shift with the wheel scrolls [sideways], [step] pixels a notch, as in IntelliJ, where the window does not turn the wheel
// so itself (Pardes's window on Linux); a wheel that turns sideways already is the list's
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.shiftWheel(
    sideways: ScrollState,
    step: Float,
): Modifier =
    onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
        val change = event.changes.firstOrNull() ?: return@onPointerEvent
        val delta = change.scrollDelta
        if (event.keyboardModifiers.isShiftPressed && delta.x == 0f && delta.y != 0f) {
            sideways.dispatchRawDelta(delta.y * step)
            change.consume()
        }
    }

// The row [id] as the one under the pointer while it is
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.hoverOf(
    wide: WideRows,
    id: String,
): Modifier =
    onPointerEvent(PointerEventType.Enter) { wide.hovered = id }
        .onPointerEvent(PointerEventType.Exit) { if (wide.hovered == id) wide.hovered = null }

/**
 * A row, drawn by [row], where the list's end cuts it ([cut]): its part past the end, there, over the pane beside the
 * tree; the pointer over it keeps it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CutRow(
    wide: WideRows,
    cut: Cut,
    row: @Composable () -> Unit,
) {
    val id = cut.id
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val border = JewelTheme.globalColors.borders.normal
    Popup(popupPositionProvider = remember(cut.top) { PastEnd(cut.top) }) {
        Layout(
            content = row,
            modifier =
                Modifier
                    .background(JewelTheme.globalColors.panelBackground)
                    .drawWithContent {
                        drawContent()
                        drawCutBorder(border, rtl)
                    }.onPointerEvent(PointerEventType.Enter) { wide.overCut = id }
                    .onPointerEvent(PointerEventType.Exit) { if (wide.overCut == id) wide.overCut = null },
        ) { measurables, _ ->
            val placeable = measurables.first().measure(Constraints(cut.width, cut.width, 0, cut.height))
            // The row placed as in the list, from the list's end on
            layout(cut.past + CUT_END_GAP.roundToPx(), placeable.height) { placeable.placeRelative(cut.past - cut.width, 0) }
        }
    }
}

// The cut's border on its free sides, as IntelliJ's: none where it meets the list
private fun DrawScope.drawCutBorder(
    color: Color,
    rtl: Boolean,
) {
    val line = 1.dp.toPx()
    drawRect(color, size = Size(size.width, line))
    drawRect(color, Offset(0f, size.height - line), Size(size.width, line))
    drawRect(color, Offset(if (rtl) 0f else size.width - line, 0f), Size(line, size.height))
}

/** Places a row's cut past the list's end, [anchorBounds] the list's box, at the row's [top] in it. */
private class PastEnd(
    private val top: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Rtl) anchorBounds.left - popupContentSize.width else anchorBounds.right
        return IntOffset(x, anchorBounds.top + top)
    }
}

// Room after a row's end in its cut, before the border
private val CUT_END_GAP = 6.dp

// A notch of the wheel with Shift, as Compose scrolls a list on Linux
private val WHEEL_STEP = 64.dp

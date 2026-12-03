package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.components.IslandShape
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.trackedDrag
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.commentatorPaneId
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

// A tablet's reader panes in the places PaneDock.kt reckons, and their drag by a finger: desktop's dock drags a pane by
// its header and tears a commentator off the commentaries pane by its name (request ב); here a long press starts both.

/** What a tablet's panes are laid out from: the [dock], the panes [shown], their [sizes] and the [room] for columns. */
@Immutable
data class PaneLayoutSpec(
    val dock: PaneDock,
    val shown: List<String>,
    val sizes: PaneSizes,
    val room: PaneRoom,
) {
    /** The fit of every column, the navigation's and the panes' beside the text ([PaneRoom.fit]). */
    val fit: Float = room.fit(dock, shown, sizes)
}

/** One layout of the panes, in an area [width] by [height] dp: what a drop and its preview are reckoned from. */
internal class PaneLayout(
    val spec: PaneLayoutSpec,
    val arrangement: PaneArrangement,
    val width: Float,
    val height: Float,
)

/**
 * A pane dragged by a finger on a tablet: what is dragged and where the finger is (root px), which the overlay draws;
 * the panes' last layout and the places around it (root px), which a drop reads. A drop gives [onDrop] the panes'
 * dock with the pane in its new place, a commentator torn off the commentaries pane included.
 */
@Stable
class PaneDrag(
    private val onDrop: (Dragged, PaneDock) -> Unit,
) {
    /** The pane dragged: its [id], the [title] its card shows, and the commentator's name when it is torn off. */
    @Immutable
    data class Dragged(
        val id: String,
        val title: String,
        val tearOff: String? = null,
    )

    var dragged by mutableStateOf<Dragged?>(null)
        private set

    var finger by mutableStateOf(Offset.Zero)
        private set

    private var layout: PaneLayout? = null
    private var density = 1f

    // The panes' area, the rails at the reader's left and right edges, and its breadcrumb, which take a drop each
    internal var area = Rect.Zero
    internal var leftRail = Rect.Zero
    internal var rightRail = Rect.Zero
    internal var crumbs = Rect.Zero

    internal fun laidOut(
        layout: PaneLayout,
        density: Float,
    ) {
        this.layout = layout
        this.density = density
    }

    internal fun start(
        what: Dragged,
        at: Offset,
    ) {
        dragged = what
        finger = at
    }

    internal fun move(at: Offset) {
        finger = at
    }

    internal fun drop() {
        val what = dragged ?: return
        val to = targetAt(what, finger)
        dragged = null
        val laid = layout ?: return
        if (to != null) onDrop(what, laid.spec.dock.placed(laid.spec.shown).moved(what.id, to))
    }

    internal fun cancel() {
        dragged = null
    }

    /** Where [what] goes if dropped with the finger at [at] (root px); null where nothing takes it. */
    internal fun targetAt(
        what: Dragged,
        at: Offset,
    ): PaneDrop? {
        val laid = layout ?: return null
        val reach = EDGE_REACH * density
        val zone =
            when {
                leftRail.reaches(at, reach) -> DropZone.LeftEdge
                rightRail.reaches(at, reach) -> DropZone.RightEdge
                crumbs.reaches(at, reach) -> DropZone.Crumbs
                area.contains(at) -> DropZone.Dock
                else -> DropZone.None
            }
        val local = (at - area.topLeft) / density
        val refused = PaneIds.COMMENTS.takeIf { what.tearOff != null }
        return laid.spec.dock.dropTarget(laid.arrangement, what.id, zone, local, refused)
    }

    /**
     * Where [what] would be after a drop [to] its place (root px): the panes laid out again as the drop lays them, the
     * columns' fit with them, and the area as wide as the navigation columns' new fit leaves it.
     */
    internal fun preview(
        what: Dragged,
        to: PaneDrop,
    ): Rect? {
        val laid = layout ?: return null
        val spec = laid.spec
        val dock = spec.dock.placed(spec.shown).moved(what.id, to)
        val shown = if (what.id in spec.shown) spec.shown else spec.shown + what.id
        val fit = spec.room.fit(dock, shown, spec.sizes)
        val width = laid.width + spec.room.nav * (spec.fit - fit)
        val rect = dock.arrange(shown, spec.sizes, fit, width, laid.height).panes[what.id] ?: return null
        return Rect(rect.left * density, rect.top * density, rect.right * density, rect.bottom * density).translate(area.topLeft)
    }
}

/**
 * The drag a commentator's name starts in the commentaries pane, tearing it off to a pane of its own (desktop's
 * LocalCommentatorTearOffs): a tablet's, while another commentator may still be taken out; null elsewhere.
 */
val LocalPaneTearOff = compositionLocalOf<PaneDrag?> { null }

/** A pane's header, which a long press and a drag move to another place, [title] on the card under the finger. */
@Composable
fun Modifier.paneDragHandle(
    drag: PaneDrag,
    id: String,
    title: String,
    tearOff: String? = null,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(drag)
    val what by rememberUpdatedState(PaneDrag.Dragged(id, title, tearOff))
    return trackedDrag(
        afterLongPress = true,
        onStart = { at ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            current.start(what, at)
        },
        onMove = { current.move(it) },
        onEnd = { current.drop() },
        onCancel = { current.cancel() },
    )
}

/** A docked pane's header (PaneHeader), which moves pane [id] when dragged after a long press. */
@Composable
fun DockedPaneHeader(
    title: String,
    drag: PaneDrag,
    id: String,
    onClose: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
) = PaneHeader(title, onClose, Modifier.paneDragHandle(drag, id, title), actions)

/** A commentator's [name] in the commentaries pane, torn off by a long press and a drag to a pane of its own. */
@Composable
fun Modifier.paneTearOff(
    drag: PaneDrag,
    name: String,
): Modifier = paneDragHandle(drag, commentatorPaneId(name), name, tearOff = name)

/**
 * The text and the panes of [spec] around it in one layout, as desktop's dock lays them (PaneDock.arrange), with a
 * handle in every gap that resizes what is beside it ([onResize], a drag in dp). Each pane keeps its composition when
 * it moves, its scroll, its page of commentators and its selection with it; the one dragged is dimmed in its place.
 */
@Composable
fun DockedPanes(
    spec: PaneLayoutSpec,
    drag: PaneDrag,
    onResize: (PaneResize, Float) -> Unit,
    modifier: Modifier = Modifier,
    text: @Composable () -> Unit,
    pane: @Composable (id: String) -> Unit,
) {
    val density = LocalDensity.current.density
    val resize by rememberUpdatedState(onResize)
    BoxWithConstraints(modifier.onGloballyPositioned { drag.area = it.boundsInRoot() }) {
        val width = maxWidth.value
        val height = maxHeight.value
        val laid = remember(spec, width, height) { spec.dock.arrange(spec.shown, spec.sizes, spec.fit, width, height) }
        SideEffect { drag.laidOut(PaneLayout(spec, laid, width, height), density) }
        Layout(
            content = {
                Box(Modifier.layoutId(TextSlot)) { text() }
                for (id in spec.shown) {
                    key(id) {
                        Box(Modifier.layoutId(id).graphicsLayer { alpha = if (drag.dragged?.id == id) DRAGGED_ALPHA else 1f }) { pane(id) }
                    }
                }
                for (handle in laid.handles) {
                    key(handle.key) {
                        Box(Modifier.layoutId(handle)) {
                            SplitHandle(vertical = handle.resize is PaneResize.Height) { resize(handle.resize, it) }
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val placed =
                measurables.mapNotNull { measurable ->
                    val rect =
                        when (val id = measurable.layoutId) {
                            TextSlot -> laid.text
                            is DockHandle -> id.rect
                            else -> laid.panes[id]
                        } ?: return@mapNotNull null
                    val left = (rect.left * density).roundToInt()
                    val top = (rect.top * density).roundToInt()
                    val w = ((rect.right * density).roundToInt() - left).coerceAtLeast(0)
                    val size = Constraints.fixed(w, ((rect.bottom * density).roundToInt() - top).coerceAtLeast(0))
                    Triple(measurable.measure(size), left, top)
                }
            // The rects are the screen's own left and right: placed as they are, not mirrored in Hebrew
            layout(constraints.maxWidth, constraints.maxHeight) { placed.forEach { (placeable, x, y) -> placeable.place(x, y) } }
        }
    }
}

/**
 * What a drag shows over the reader: where the pane will be, in the accent's colour, and its card above the finger,
 * faint where nothing takes it. Composed always, so that it knows where it is before a drag starts.
 */
@Composable
fun PaneDragOverlay(
    drag: PaneDrag,
    modifier: Modifier = Modifier,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }, contentAlignment = AbsoluteAlignment.TopLeft) {
        val what = drag.dragged
        if (what != null) {
            val target = drag.targetAt(what, drag.finger)
            val preview = remember(what, target) { target?.let { drag.preview(what, it) } }
            preview?.let { DropPreview(it.translate(-origin)) }
            FingerCard(what.title, faint = target == null) { drag.finger - origin }
        }
    }
}

// Where the pane will be once dropped: the accent's colour over what it will cover, as desktop's dock shows it
@Composable
private fun DropPreview(rect: Rect) {
    val c = Zayit.colors
    val density = LocalDensity.current
    Box(
        Modifier
            .absoluteOffset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .background(c.accent.copy(alpha = PREVIEW_FILL), IslandShape)
            .border(2.dp, c.accent, IslandShape),
    )
}

// The dragged pane's card, its title, centred above the finger (below it at the top of the screen)
@Composable
private fun FingerCard(
    title: String,
    faint: Boolean,
    finger: () -> Offset,
) {
    val c = Zayit.colors
    Layout(
        content = {
            Text(
                title,
                Modifier
                    .graphicsLayer { alpha = if (faint) FAINT_ALPHA else 1f }
                    .widthIn(max = 260.dp)
                    .shadow(6.dp, IslandShape)
                    .background(c.panel, IslandShape)
                    .border(1.dp, c.accent, IslandShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val card = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val at = finger()
            val lift = CARD_LIFT.dp.roundToPx()
            val above = (at.y - lift - card.height).roundToInt()
            val x = (at.x - card.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - card.width).coerceAtLeast(0))
            card.place(x, if (above >= 0) above else at.y.roundToInt() + lift)
        }
    }
}

/** A tab's pane sizes in its saved state, as JSON, as its splits were kept. */
val PaneSizesSaver: Saver<PaneSizes, String> =
    Saver(
        save = { Json.encodeToString(PaneSizes.serializer(), it) },
        restore = { runCatching { Json.decodeFromString(PaneSizes.serializer(), it) }.getOrNull() },
    )

private fun Rect.reaches(
    at: Offset,
    by: Float,
): Boolean = !isEmpty && inflate(by).contains(at)

// The text's place among the panes' in their layout
private object TextSlot

// How far beyond a rail or the breadcrumb a finger still drops there (the reader's margins), in dp
private const val EDGE_REACH = 6f

// The dragged pane in its place, the preview's fill, the card where nothing takes the drop, its lift above the finger
private const val DRAGGED_ALPHA = 0.35f
private const val PREVIEW_FILL = 0.2f
private const val FAINT_ALPHA = 0.5f
private const val CARD_LIFT = 24

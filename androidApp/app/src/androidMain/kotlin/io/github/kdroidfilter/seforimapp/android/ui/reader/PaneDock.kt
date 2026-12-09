package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.commentatorNameOf
import kotlinx.serialization.Serializable

// Pardes desktop's docking of the reader's panes (request ב of docs/DESKTOP_STAGE2_PLAN.md: ReaderPanes.kt and
// framework/desktop/PaneLayouts.kt) for a tablet's one window. Desktop's panes are satellites of Nucleus's dock, which
// has no Android build: where each pane is, where a drop puts it and how the panes share the room around the text are
// reckoned here, by desktop's rules.

/** A side of the text a pane docks on, as desktop's DockSide: left, right (the start, in Hebrew) or under it. */
@Serializable
enum class PaneSide { Left, Right, Bottom }

/** The panes a tablet docks around the text, by desktop's ids (ReaderPane.id). */
internal object PaneIds {
    const val COMMENTS = "comments"
    const val SOURCES = "sources"
    const val TARGUM = "targum"
    const val REFERENCES = "references"
    const val TOPICS = "topics"
    const val BOOK_DETAILS = "book-details"
    const val FIND_RESULTS = "find-results"
    const val LINK_SOURCE = "link-source"
    const val RELATED = "related-book"
}

/**
 * The panes docked on [side], in order from its edge in: from the rail to the text, or from the start of the row under
 * the text (its right, in Hebrew). The [outer] band runs the full length of the reader (desktop's outer band), the
 * inner one beside the text.
 */
@Immutable
@Serializable
data class PaneBand(
    val side: PaneSide,
    val outer: Boolean = false,
    val panes: List<String> = emptyList(),
)

/** Where a dropped pane goes: into [side]'s [outer] band or its inner one, at [index] among its panes but itself. */
@Immutable
data class PaneDrop(
    val side: PaneSide,
    val outer: Boolean,
    val index: Int,
)

/**
 * A workspace's reader panes as the user docked them, as desktop keeps a window's (its SavedPanes): every pane's place
 * in [bands], the open ones shown there and the others keeping theirs; [outerOrder], the sides whose outer bands come
 * first, the one a pane was dropped into last owning the corners (desktop's outerBandOrder). At first, the panes are
 * where a tablet always had them, which are desktop's homes: the book's details, the targumim, the references and the
 * topics left of the text, the sources and the commentaries under it, and the find's results on its right; the link
 * pane under it too, beside the commentaries (desktop's is left of the text: on Android it rises from below, as the
 * commentaries, by the user's answer to request 114 of stage 3).
 */
@Immutable
@Serializable
data class PaneDock(
    val bands: List<PaneBand> = DEFAULT_BANDS,
    val outerOrder: List<PaneSide> = emptyList(),
) {
    /** The panes of [side]'s [outer] band, or of its inner one. */
    fun band(
        side: PaneSide,
        outer: Boolean,
    ): List<String> = bands.firstOrNull { it.side == side && it.outer == outer }?.panes.orEmpty()

    /** Where pane [id] is, as a drop would put it there again; null for a pane with no place yet. */
    fun placeOf(id: String): PaneDrop? =
        bands.firstNotNullOfOrNull { band -> band.panes.indexOf(id).takeIf { it >= 0 }?.let { PaneDrop(band.side, band.outer, it) } }

    /** The panes of [shown] beside the text, on its left or right, which take the room's width. */
    fun columnsOf(shown: Collection<String>): List<String> =
        placed(shown).bands.filter { it.side != PaneSide.Bottom }.flatMap { band -> band.panes.filter { it in shown } }

    /**
     * This dock with the panes of [shown] it has no place for yet (a commentator taken out for the first time) at the
     * end of the inner band left of the text, beside it, where a tablet has always opened them.
     */
    fun placed(shown: Collection<String>): PaneDock {
        val new = shown.filter { id -> bands.none { id in it.panes } }
        return if (new.isEmpty()) this else copy(bands = bands.updated(PaneSide.Left, outer = false) { it + new })
    }

    /** Pane [id] moved [to] its new place; the outer band it goes into then owns the corners (desktop's dock). */
    fun moved(
        id: String,
        to: PaneDrop,
    ): PaneDock {
        if (placeOf(id) == to) return this
        val without = bands.map { band -> band.copy(panes = band.panes - id) }.filter { it.panes.isNotEmpty() }
        val moved = without.updated(to.side, to.outer) { panes -> panes.toMutableList().apply { add(to.index.coerceIn(0, size), id) } }
        return PaneDock(moved, if (to.outer) listOf(to.side) + (outerOrder - to.side) else outerOrder)
    }

    /**
     * This dock as read from a saved session: one band a side and kind, every standard pane once (one it lacks at the
     * end of its home band), the places of up to [MAX_PLACED_COMMENTATORS] commentators kept, and any other id dropped.
     */
    fun normalized(): PaneDock {
        val kept = HashSet<String>()
        var commentators = 0

        fun keeps(id: String): Boolean {
            val standard = id in STANDARD_PANES
            val commentator = !standard && commentatorNameOf(id) != null && commentators < MAX_PLACED_COMMENTATORS
            if (!(standard || commentator) || !kept.add(id)) return false
            if (commentator) commentators++
            return true
        }
        val placed =
            PaneSide.entries.flatMap { side ->
                listOf(false, true).map { outer ->
                    PaneBand(side, outer, bands.filter { it.side == side && it.outer == outer }.flatMap { it.panes }.filter(::keeps))
                }
            }
        val missing = STANDARD_PANES.filter { it !in kept }
        val full =
            placed.map { band -> if (band.outer) band else band.copy(panes = band.panes + missing.filter { HOMES[it] == band.side }) }
        return PaneDock(full.filter { band -> band.panes.isNotEmpty() }, outerOrder.distinct())
    }
}

/**
 * What a handle between panes resizes. Its drag, in dp, changes a column's [Width] by the drag over its [Width.scale]
 * (its fit, negative on the right, where a drag to the left widens it), the share a band under the text takes of the
 * height left to it by [Height.perDp] a dp (a drag up raising it), or moves weight from one pane of a row to the next.
 */
sealed interface PaneResize {
    data class Width(
        val id: String,
        val scale: Float,
    ) : PaneResize

    data class Height(
        val outer: Boolean,
        val perDp: Float,
    ) : PaneResize

    /** The weights of two panes side by side under the text, [start] the one on the right, [perDp] the weight a dp. */
    data class Weights(
        val start: String,
        val end: String,
        val perDp: Float,
    ) : PaneResize
}

/** A handle in the gap between panes, at [rect] (dp), [key] the same as long as it resizes the same panes. */
@Immutable
data class DockHandle(
    val key: String,
    val resize: PaneResize,
    val rect: Rect,
)

/** Where the text, each pane shown and each handle are, in dp from the top left of the panes' area. */
@Immutable
data class PaneArrangement(
    val text: Rect,
    val panes: Map<String, Rect>,
    val handles: List<DockHandle>,
)

/**
 * The sizes a tab gives its panes, kept with it as its splits were: each column's width in dp ([widths], at a fit of
 * 1), the share each band under the text takes of the height left to it ([innerBottom], [outerBottom]) and each pane's
 * weight in such a band ([weights]: desktop's Docked weight, the commentaries 2 and the others 1).
 */
@Immutable
@Serializable
data class PaneSizes(
    val widths: Map<String, Float> = emptyMap(),
    val innerBottom: Float = 0.42f,
    val outerBottom: Float = 0.3f,
    val weights: Map<String, Float> = emptyMap(),
) {
    fun width(id: String): Float = widths[id] ?: DEFAULT_WIDTHS[id] ?: COMMENTATOR_WIDTH

    fun weight(id: String): Float = weights[id] ?: if (id == PaneIds.COMMENTS) 2f else 1f

    fun bottom(outer: Boolean): Float = if (outer) outerBottom else innerBottom

    /** These sizes after a handle's drag of [by] dp. */
    fun resized(
        resize: PaneResize,
        by: Float,
    ): PaneSizes =
        when (resize) {
            is PaneResize.Width -> {
                val width = (width(resize.id) + by / resize.scale).coerceIn(WIDTH_RANGES[resize.id] ?: DEFAULT_WIDTH_RANGE)
                copy(widths = widths + (resize.id to width))
            }
            is PaneResize.Height -> {
                val share = (bottom(resize.outer) - by * resize.perDp).coerceIn(MIN_BOTTOM, MAX_BOTTOM)
                if (resize.outer) copy(outerBottom = share) else copy(innerBottom = share)
            }
            is PaneResize.Weights -> {
                val start = weight(resize.start)
                val end = weight(resize.end)
                val least = MIN_ROW_PANE * resize.perDp
                val moved = (by * resize.perDp).coerceIn(-(end - least).coerceAtLeast(0f), (start - least).coerceAtLeast(0f))
                copy(weights = weights + (resize.start to start - moved) + (resize.end to end + moved))
            }
        }
}

/**
 * The room a tablet's reader gives its columns, in dp: [room] between its rails, of which the navigation columns open
 * (the books, the contents, the notes) take their part, [nav] their widths at a fit of 1, [navCount] of them.
 */
@Immutable
data class PaneRoom(
    val room: Float,
    val nav: Float = 0f,
    val navCount: Int = 0,
) {
    /**
     * The fit of every column, the navigation's and the panes' beside the text: they give way so that the text keeps at
     * least 42% of the room (an 840dp tablet with the TOC and book details open left it ~150dp), their stored widths
     * staying as dragged.
     */
    fun fit(
        dock: PaneDock,
        shown: Collection<String>,
        sizes: PaneSizes,
    ): Float {
        val columns = dock.columnsOf(shown).sumOf { (sizes.width(it) + COLUMN_GAP).toDouble() }.toFloat()
        val side = nav + navCount * COLUMN_GAP + columns
        return if (side > 0f && room - side < room * TEXT_SHARE) (room * (1f - TEXT_SHARE) / side).coerceIn(MIN_FIT, 1f) else 1f
    }
}

/**
 * Where the text, each pane of [shown] and each handle between them are in an area [width] by [height] dp, as desktop's
 * dock lays them: the outer bands first, by [PaneDock.outerOrder] and then desktop's LineSideOrder (under the text,
 * left, right), each the full length of what is left; then the inner band under the text, the full width left; then the
 * inner columns; the text in what remains. A column is its width times [fit] (the panes giving way so that the text
 * keeps its room, as the navigation columns do), less again when the columns would leave the text less than
 * [MIN_TEXT_WIDTH]; a band under the text takes its share of the height left to it, as a split inside a split does,
 * and its panes share its width by their weights.
 */
fun PaneDock.arrange(
    shown: Collection<String>,
    sizes: PaneSizes,
    fit: Float,
    width: Float,
    height: Float,
): PaneArrangement {
    val dock = placed(shown)
    val columns = dock.columnsOf(shown)
    val wanted = columns.sumOf { sizes.width(it).toDouble() }.toFloat() * fit
    val room = (width - MIN_TEXT_WIDTH - COLUMN_GAP * columns.size).coerceAtLeast(0f)
    val scale = fit * if (wanted > room) room / wanted else 1f
    val carver = Carver(Rect(0f, 0f, width, height))
    val sides = listOf(PaneSide.Bottom, PaneSide.Left, PaneSide.Right)
    val order = (dock.outerOrder + sides).distinct().map { it to true } + sides.map { it to false }
    for ((side, outer) in order) {
        val panes = dock.band(side, outer).filter { it in shown }
        when {
            panes.isEmpty() -> Unit
            side == PaneSide.Bottom -> carver.row(panes, outer, sizes)
            else -> carver.columns(panes, side, sizes, scale)
        }
    }
    return PaneArrangement(carver.free, carver.panes, carver.handles)
}

/** Where the finger is, for a drop: at the reader's left or right edge (its rails), on its breadcrumb, on its panes. */
enum class DropZone { LeftEdge, RightEdge, Crumbs, Dock, None }

/**
 * Where pane [dragged] goes if dropped with the finger at [at] (dp, in the panes' area) in [zone], as desktop's dock
 * takes a drop: at a rail, at the edge of that side's outer band, the full height; on the breadcrumb, in the outer band
 * under the panes, the full width, among its panes by the finger's place; on a pane, before or after it by the half the
 * finger is on; on the text, beside it on the side the finger is nearest; on the pane itself, where it is. Null where
 * nothing takes it: elsewhere, and on [refused] (the commentaries pane a commentator is torn off).
 */
fun PaneDock.dropTarget(
    arrangement: PaneArrangement,
    dragged: String,
    zone: DropZone,
    at: Offset,
    refused: String? = null,
): PaneDrop? {
    val dock = placed(arrangement.panes.keys)
    return when (zone) {
        DropZone.LeftEdge -> PaneDrop(PaneSide.Left, outer = true, index = 0)
        DropZone.RightEdge -> PaneDrop(PaneSide.Right, outer = true, index = 0)
        DropZone.Crumbs -> dock.rowDrop(arrangement, dragged, outer = true, x = at.x)
        DropZone.None -> null
        DropZone.Dock -> {
            val over = arrangement.panes.entries.firstOrNull { it.value.inflate(COLUMN_GAP / 2).contains(at) }
            when {
                over == null -> if (arrangement.text.inflate(COLUMN_GAP).contains(at)) dock.textDrop(arrangement, dragged, at) else null
                over.key == refused -> null
                over.key == dragged -> dock.placeOf(dragged)
                else -> dock.besideDrop(dragged, over.key, over.value, at)
            }
        }
    }
}

// Before pane [over] or after it, by the half of [rect] the finger is on: the half toward its band's edge, or its start
private fun PaneDock.besideDrop(
    dragged: String,
    over: String,
    rect: Rect,
    at: Offset,
): PaneDrop? {
    val place = placeOf(over) ?: return null
    val panes = band(place.side, place.outer) - dragged
    val towardStart = if (place.side == PaneSide.Left) at.x < rect.center.x else at.x > rect.center.x
    return PaneDrop(place.side, place.outer, panes.indexOf(over) + if (towardStart) 0 else 1)
}

// On the text: beside it, on the side the finger is nearest, under it among the row's panes by the finger's place
private fun PaneDock.textDrop(
    arrangement: PaneArrangement,
    dragged: String,
    at: Offset,
): PaneDrop {
    val text = arrangement.text
    val toLeft = at.x - text.left
    val toRight = text.right - at.x
    val toBottom = text.bottom - at.y
    return when {
        toBottom <= toLeft && toBottom <= toRight -> rowDrop(arrangement, dragged, outer = false, x = at.x)
        toLeft <= toRight -> PaneDrop(PaneSide.Left, outer = false, index = (band(PaneSide.Left, false) - dragged).size)
        else -> PaneDrop(PaneSide.Right, outer = false, index = (band(PaneSide.Right, false) - dragged).size)
    }
}

// Into the band under the text, [outer] or inner, before the first pane shown whose middle is left of [x] (the row
// starting on the right), or after the last one
private fun PaneDock.rowDrop(
    arrangement: PaneArrangement,
    dragged: String,
    outer: Boolean,
    x: Float,
): PaneDrop {
    val panes = band(PaneSide.Bottom, outer) - dragged
    val shown = panes.filter { it in arrangement.panes }
    val before = shown.firstOrNull { x > arrangement.panes.getValue(it).center.x }
    val index = before?.let(panes::indexOf) ?: shown.lastOrNull()?.let { panes.indexOf(it) + 1 } ?: panes.size
    return PaneDrop(PaneSide.Bottom, outer, index)
}

// The band of [side] and [outer] changed by [change], added when there is none
private fun List<PaneBand>.updated(
    side: PaneSide,
    outer: Boolean,
    change: (List<String>) -> List<String>,
): List<PaneBand> =
    if (any { it.side == side && it.outer == outer }) {
        map { if (it.side == side && it.outer == outer) it.copy(panes = change(it.panes)) else it }
    } else {
        this + PaneBand(side, outer, change(emptyList()))
    }

// Cuts the panes' places out of the room left ([free]), band by band, the text in what remains
private class Carver(
    var free: Rect,
) {
    val panes = LinkedHashMap<String, Rect>()
    val handles = mutableListOf<DockHandle>()

    // Columns side by side from [side]'s edge in, each with its handle on its side toward the text
    fun columns(
        ids: List<String>,
        side: PaneSide,
        sizes: PaneSizes,
        scale: Float,
    ) {
        for (id in ids) {
            val w = (sizes.width(id) * scale).coerceIn(0f, (free.width - COLUMN_GAP).coerceAtLeast(0f))
            val left = if (side == PaneSide.Left) free.left else free.right - w
            val gap = if (side == PaneSide.Left) left + w else left - COLUMN_GAP
            panes[id] = Rect(left, free.top, left + w, free.bottom)
            val resize = PaneResize.Width(id, if (side == PaneSide.Left) scale else -scale)
            handles += DockHandle("w:$id", resize, Rect(gap, free.top, gap + COLUMN_GAP, free.bottom))
            free = if (side == PaneSide.Left) free.copy(left = gap + COLUMN_GAP) else free.copy(right = gap)
        }
    }

    // A row at the bottom, its share of the height left, its handle above it (a dp of whose drag is a dp of the row's
    // height), its panes from its start (the right) by their weights
    fun row(
        ids: List<String>,
        outer: Boolean,
        sizes: PaneSizes,
    ) {
        val room = free.height.coerceAtLeast(1f)
        val top = free.bottom - (sizes.bottom(outer) * room).coerceIn(0f, (free.height - ROW_GAP).coerceAtLeast(0f))
        val key = if (outer) "h:outer" else "h:inner"
        handles += DockHandle(key, PaneResize.Height(outer, 1f / room), Rect(free.left, top - ROW_GAP, free.right, top))
        val inner = (free.width - COLUMN_GAP * (ids.size - 1)).coerceAtLeast(1f)
        val weights = ids.sumOf { sizes.weight(it).toDouble() }.toFloat()
        var right = free.right
        ids.forEachIndexed { i, id ->
            val w = inner * sizes.weight(id) / weights
            panes[id] = Rect(right - w, top, right, free.bottom)
            right -= w
            ids.getOrNull(i + 1)?.let { next ->
                val resize = PaneResize.Weights(id, next, weights / inner)
                handles += DockHandle("r:$id:$next", resize, Rect(right - COLUMN_GAP, top, right, free.bottom))
                right -= COLUMN_GAP
            }
        }
        free = free.copy(bottom = (top - ROW_GAP).coerceAtLeast(free.top))
    }
}

/** How many commentators' places a dock keeps, of those shown in panes of their own once. */
internal const val MAX_PLACED_COMMENTATORS = 24

// The gap between two panes side by side and the handle in it (SplitHandle's), and the one above a band under the text
private const val COLUMN_GAP = 8f
private const val ROW_GAP = 10f

// The text's least width beside the columns, whatever their sizes
private const val MIN_TEXT_WIDTH = 160f

// The share of the room between the rails the columns leave the text, and the least fit they give way to for it
private const val TEXT_SHARE = 0.42f
private const val MIN_FIT = 0.3f

// The bands under the text: each one's least and most share of the height left to it, as the commentaries' split had
// them
private const val MIN_BOTTOM = 0.18f
private const val MAX_BOTTOM = 0.8f

// A pane's least width in a band under the text
private const val MIN_ROW_PANE = 120f

// A commentator's pane, and any pane without a width of its own
private const val COMMENTATOR_WIDTH = 300f

private val DEFAULT_BANDS =
    listOf(
        PaneBand(PaneSide.Left, panes = listOf(PaneIds.BOOK_DETAILS, PaneIds.TARGUM, PaneIds.REFERENCES, PaneIds.TOPICS, PaneIds.RELATED)),
        PaneBand(PaneSide.Right, panes = listOf(PaneIds.FIND_RESULTS)),
        PaneBand(PaneSide.Bottom, panes = listOf(PaneIds.SOURCES, PaneIds.COMMENTS, PaneIds.LINK_SOURCE)),
    )

// Each standard pane's home side, desktop's (ReaderPane.home), in desktop's order of the standard panes; the link pane's
// under the text, as the commentaries' (the user's answer to request 114 of stage 3: desktop's is left of it); the
// related book's left of it, as desktop's (request 115)
private val HOMES =
    linkedMapOf(
        PaneIds.TARGUM to PaneSide.Left,
        PaneIds.COMMENTS to PaneSide.Bottom,
        PaneIds.SOURCES to PaneSide.Bottom,
        PaneIds.BOOK_DETAILS to PaneSide.Left,
        PaneIds.REFERENCES to PaneSide.Left,
        PaneIds.FIND_RESULTS to PaneSide.Right,
        PaneIds.TOPICS to PaneSide.Left,
        PaneIds.LINK_SOURCE to PaneSide.Bottom,
        PaneIds.RELATED to PaneSide.Left,
    )
private val STANDARD_PANES = HOMES.keys.toList()

// The columns' widths a tablet has always given them, the commentaries' and the sources' once docked beside the text
private val DEFAULT_WIDTHS =
    mapOf(
        PaneIds.TARGUM to 300f,
        PaneIds.BOOK_DETAILS to 280f,
        PaneIds.FIND_RESULTS to 300f,
        PaneIds.REFERENCES to 400f,
        PaneIds.TOPICS to 320f,
        PaneIds.COMMENTS to 360f,
        PaneIds.SOURCES to 300f,
        // Desktop's extent of the link pane, docked beside the text, and of the related book's
        PaneIds.LINK_SOURCE to 340f,
        PaneIds.RELATED to 340f,
    )
private val WIDTH_RANGES =
    mapOf(
        PaneIds.FIND_RESULTS to 220f..480f,
        PaneIds.REFERENCES to 240f..640f,
        PaneIds.TOPICS to 240f..520f,
        PaneIds.COMMENTS to 240f..640f,
    )
private val DEFAULT_WIDTH_RANGE = 200f..520f

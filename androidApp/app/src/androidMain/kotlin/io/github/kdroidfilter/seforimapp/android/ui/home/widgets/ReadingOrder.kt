package io.github.kdroidfilter.seforimapp.android.ui.home.widgets

import io.github.kdroidfilter.seforimapp.features.home.widgets.CellRect
import io.github.kdroidfilter.seforimapp.features.home.widgets.HOME_GRID_COLUMNS
import io.github.kdroidfilter.seforimapp.features.home.widgets.isVacant

// Android's own orders of the Home's widgets, beside desktop's grid (features/home/widgets/CellLayout.kt, which the
// build compiles as it is): the one the compact page reads them in, and the flow its edits keep.

/** Row after row, then from the start edge: the order the compact page shows the widgets in (desktop's). */
internal val ReadingOrder: Comparator<WidgetPlacement> = compareBy<WidgetPlacement>({ it.cell.y }, { it.cell.x })

/**
 * Android only, for the compact page's edits: the widgets in this list's order, each its size kept, each in the first
 * vacant area (row after row) from the one after the previous widget's (desktop's decodeOrderLayout starts each from
 * the grid's top instead). Starting there makes the [ReadingOrder] exactly this list's; the row below every widget
 * placed is always free, so each one finds an area.
 */
internal fun List<WidgetPlacement>.flowedInOrder(): List<WidgetPlacement> {
    val placed = mutableListOf<WidgetPlacement>()
    var y = 0
    var x = 0
    for (placement in this) {
        // Within the grid's columns, or no row would ever hold it
        val w = placement.cell.w.coerceIn(1, HOME_GRID_COLUMNS)
        val h = placement.cell.h.coerceAtLeast(1)
        while (true) {
            if (x > HOME_GRID_COLUMNS - w) {
                y++
                x = 0
                continue
            }
            if (placed.isVacant(CellRect(x, y, w, h))) break
            x++
        }
        placed += placement.copy(cell = CellRect(x, y, w, h))
        x++
    }
    return placed
}

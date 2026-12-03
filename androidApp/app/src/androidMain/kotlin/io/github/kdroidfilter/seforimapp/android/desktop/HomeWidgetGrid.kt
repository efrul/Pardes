// Android's side of desktop's features/home/widgets/CellLayout.kt and HomeWidget.kt, for Pardes desktop's files that
// Android compiles as they are (ArrangeLayout.kt, ArrangeInGroups.kt): desktop's names, given Android's own widgets and
// grid (ui/home/widgets/HomeWidget.kt and CellLayout.kt, ports of desktop's).
package io.github.kdroidfilter.seforimapp.features.home.widgets

import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.bottom as gridBottom
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.minRows as gridMinRows

/** A widget of the Home: Android's own. */
typealias HomeWidget = io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidget

/** A widget on the Home grid: Android's own. */
typealias WidgetPlacement = io.github.kdroidfilter.seforimapp.android.ui.home.widgets.WidgetPlacement

/** An area of the grid, in cells: Android's own. */
typealias CellRect = io.github.kdroidfilter.seforimapp.android.ui.home.widgets.CellRect

/** How far apart the grid's columns and rows are: Android's own. */
internal typealias CellPitch = io.github.kdroidfilter.seforimapp.android.ui.home.widgets.CellPitch

/** The grid's columns, as desktop's. */
const val HOME_GRID_COLUMNS = io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HOME_GRID_COLUMNS

/** The rows a widget [w] columns wide needs at least: the grid's own. */
internal fun HomeWidget.minRows(
    w: Int,
    pitch: CellPitch,
): Int = gridMinRows(w, pitch)

/** The first row below every widget: the grid's own. */
internal fun List<WidgetPlacement>.bottom() = gridBottom()

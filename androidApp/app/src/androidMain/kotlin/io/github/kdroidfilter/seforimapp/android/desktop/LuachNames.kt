// Android's side of desktop's features/home/widgets/luach/LuachData.kt (Zayit's), for the desktop files Android compiles
// as they are (Zayit's LimudCycles.kt and LimudSchedules.kt, and their tests): desktop's names, given Android's own
// places and limudim (data/LuachData.kt, the port of that file).
package io.github.kdroidfilter.seforimapp.features.home.widgets.luach

import java.time.LocalDate

/** Where a limud is in the library, and where it ends: Android's own. */
internal typealias LibraryPlace = io.github.kdroidfilter.seforimapp.android.data.LibraryPlace

/** A limud of the day as the Luach shows it, with its place: Android's own. */
internal typealias LimudItem = io.github.kdroidfilter.seforimapp.android.data.LimudItem

/** The day's limudim of [shown], in the menu's order: Android's own. */
internal fun limudOfDay(
    date: LocalDate,
    inIsrael: Boolean,
    shown: Set<Limud> = Limud.defaults.toSet(),
): List<LimudItem> = io.github.kdroidfilter.seforimapp.android.data.limudOfDay(date, inIsrael, shown)

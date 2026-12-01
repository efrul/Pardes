package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.HistoryFilter
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.StudyStats
import io.github.kdroidfilter.seforimapp.core.study.TrackingMode
import io.github.kdroidfilter.seforimapp.core.study.nextReport
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.hebrewFormatter
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toKotlinLocalDate
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import java.time.LocalDate

// Pardes (the daily portion's upgrade): a plan's history, day by day, with what was reported for each day, which can be
// corrected, and the statistics the days add up to. In the window the editor's is (EditorWindow). Few words, more drawn: the
// days in blocks by month, on a calendar, or in a block for each book (StudyHistoryViews.kt); each day's mark going round as
// the card's box does; days chosen as files are, with Shift, and reported or paused together; a note on a day.

/** [plan]'s history in a window of its own, [onClose] closing it. The plan is read again as it is now, as it changes. */
@Composable
internal fun StudyHistoryWindow(
    plan: StudyPlan,
    state: HomeWidgetsState,
    onClose: () -> Unit,
) {
    val graph = LocalAppGraph.current
    val store = graph.studyPlanStore
    val revision by store.revision.collectAsState()
    val inIsrael = state.inIsrael
    // Up each time the day changes for a plan that changes it at sunset or first light
    val tick = rememberStudyTick(state)
    // Pardes: read off the UI thread (the plan's units, its every day and its statistics), the window drawn meanwhile; the
    // plan last read stays shown while a mark changed is read again
    var loaded by remember(plan.id) { mutableStateOf(false) }
    val shown by produceState<ShownPlan?>(null, revision, plan.id, inIsrael, tick) {
        value =
            withContext(Dispatchers.Default) {
                runSuspendCatching {
                    store.plans().firstOrNull { it.id == plan.id }?.let {
                        val now = state.studyNow(it.dayChange)
                        val clock = state.studyClock(it.dayChange)
                        val stops = store.stopsOf(it.id)
                        val reports = store.reportsOf(it.id)
                        graph.repository.shownPlan(it, now.toLocalDate(), inIsrael, reports, now, clock, stops, store.notesOf(it.id))
                    }
                }.getOrNull()
            }
        loaded = true
    }
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf(HistoryView.LIST) }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    val selection = remember { HistorySelection() }
    val keys = LocalWindowInfo.current
    EditorWindow(onClose, title = "היסטוריה") {
        val current = shown
        if (current == null) {
            Text(if (loaded) "אין עוד מה להציג" else "טוען…", color = JewelTheme.globalColors.text.info)
            return@EditorWindow
        }
        val id = current.plan.id
        val everyDay = remember(current) { historyRows(current) }
        val rows = remember(current, filter) { historyRows(current, filter) }
        // A range runs over the days in view: the calendar's are all of them, the list's and the books' the ones the filter lets by
        val listed = (if (view == HistoryView.CALENDAR) everyDay else rows).map { it.day }
        val context =
            HistoryContext(
                plan = current,
                inIsrael = inIsrael,
                thisYear = JewishCalendar(LocalDate.now().toKotlinLocalDate(), inIsrael).jewishYear.toLong(),
                selection = selection,
                onPick = { day ->
                    val held = keys.keyboardModifiers
                    selection.click(day, listed, held.isShiftPressed, held.isCtrlPressed || held.isMetaPressed)
                },
                onMark = { row ->
                    val next = nextReport(row.report, current.plan.trackingOn(row.day))
                    scope.launch { store.setReport(id, markDay(current.plan, row.day), next) }
                },
            )
        Text(current.plan.name.ifEmpty { current.plan.bookTitle }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HistoryView.entries.forEach { ViewButton(it, it == view) { chosen -> view = chosen } }
            Spacer(Modifier.weight(1f))
            FilterButtons(filter, current.plan) {
                filter = it
                selection.clear()
            }
        }
        current.stats?.let { StatsLine(it) }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                HistoryView.LIST -> MonthBlocks(context, rows)
                HistoryView.CALENDAR -> CalendarView(context, everyDay, filter)
                HistoryView.BOOKS -> BooksView(context, rows)
            }
        }
        val chosen = everyDay.filter { it.day in selection.days }
        when {
            chosen.size == 1 -> DayDetail(context, chosen.single(), store, scope)
            chosen.size > 1 ->
                SelectionBar(
                    count = chosen.size,
                    onReport = { report -> scope.launch { store.setReports(id, reportableDays(everyDay, selection.days), report) } },
                    onPause = { paused ->
                        val days = if (paused) reportableDays(everyDay, selection.days) else pausedDays(everyDay, selection.days)
                        scope.launch { store.setDaysPaused(id, days, paused) }
                    },
                    onClear = selection::clear,
                )
        }
    }
}

/** What the views of a history share: the plan, how its dates read, the days chosen, and what a click or a mark does. */
internal class HistoryContext(
    val plan: ShownPlan,
    val inIsrael: Boolean,
    val thisYear: Long,
    val selection: HistorySelection,
    val onPick: (LocalDate) -> Unit,
    val onMark: (HistoryDay) -> Unit,
)

/** The button of a [view]: its icon, in the accent when it is the one shown. */
@Composable
private fun ViewButton(
    view: HistoryView,
    chosen: Boolean,
    onChoose: (HistoryView) -> Unit,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    Box(
        Modifier
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (chosen) accent.copy(alpha = 0.18f) else Color.Transparent)
            .handClickable { onChoose(view) }
            .padding(5.dp)
            .testTag("study-view-${view.name}"),
    ) {
        ViewIcon(view, if (chosen) accent else JewelTheme.globalColors.text.info)
    }
}

/** The filters, drawn as the marks they list; the first lists them all, the last what is missing. */
@Composable
private fun FilterButtons(
    chosen: HistoryFilter,
    plan: StudyPlan,
    onChoose: (HistoryFilter) -> Unit,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        historyFilters(plan).forEach { filter ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (filter == chosen) accent.copy(alpha = 0.18f) else Color.Transparent)
                    .handClickable { onChoose(filter) }
                    .padding(horizontal = 5.dp, vertical = 4.dp)
                    .testTag("study-filter-${filter.name}"),
                contentAlignment = Alignment.Center,
            ) {
                when (filter) {
                    HistoryFilter.ALL -> Text("הכול", fontSize = 12.sp)
                    HistoryFilter.DONE -> DayMark(DayReport.DONE, size = 16.dp)
                    HistoryFilter.PARTIAL -> DayMark(DayReport.PARTIAL, size = 16.dp)
                    HistoryFilter.NOT_DONE -> DayMark(DayReport.NOT_DONE, size = 16.dp)
                    HistoryFilter.MISSING -> CrossIcon(JewelTheme.globalColors.text.error)
                }
            }
        }
    }
}

/**
 * The filters [plan]'s history offers: what is missing only where a day can go unreported, a plan reported every day
 * (now or once); elsewhere a day with no report is done or not done by itself, and the missing are the days not done.
 */
internal fun historyFilters(plan: StudyPlan): List<HistoryFilter> {
    val everyDay = plan.startTracking == TrackingMode.FULL || plan.trackingChanges.any { it.mode == TrackingMode.FULL }
    return HistoryFilter.entries.filter { it != HistoryFilter.MISSING || everyDay }
}

/** The statistics on a line: the days by mark, the share of the goal kept, the run. */
@Composable
private fun StatsLine(stats: StudyStats) {
    val info = JewelTheme.globalColors.text.info
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Count(DayReport.DONE, stats.done)
        Count(DayReport.PARTIAL, stats.partial)
        Count(DayReport.NOT_DONE, stats.missed + stats.unreported)
        stats.ratePercent?.let { Text("$it%", fontSize = 12.sp, color = info) }
        Text("רצף ${stats.currentStreak}", fontSize = 12.sp, color = info)
    }
}

@Composable
private fun Count(
    mark: DayReport,
    count: Int,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        DayMark(mark, size = 14.dp)
        Text("$count", fontSize = 12.sp)
    }
}

/**
 * The days the history lists, the latest first: those the plan counted or paused, a part of several days once, on its
 * first day; with a [filter] only those it matches.
 */
internal fun historyRows(
    plan: ShownPlan,
    filter: HistoryFilter = HistoryFilter.ALL,
): List<HistoryDay> {
    val period = plan.plan.periodDays
    return plan.history
        .filter { it.outcome != DayOutcome.NOT_YET && filter.matches(it.outcome) }
        .filter { period <= 1 || it.day == maxOf(periodStart(plan.plan.firstDay, it.day, period), plan.plan.firstDay) }
        .asReversed()
}

/** How the days are reported, in a few words. */
internal fun trackingLabel(mode: TrackingMode): String =
    when (mode) {
        TrackingMode.POSITIVE -> "שיטת מעקב: מסמנים רק ימים שהושלמו"
        TrackingMode.NEGATIVE -> "שיטת מעקב: מסמנים רק ימים שלא הושלמו"
        TrackingMode.FULL -> "שיטת מעקב: מדווחים בכל יום"
    }

/** The units of the part [row] went through, the first of an evolving plan's day alone; none for a day with no part. */
internal fun rowUnits(
    plan: ShownPlan,
    row: HistoryDay,
): List<StudyUnit> {
    val day = row.calendar
    if (!day.studyDay) return emptyList()
    val part = dayPartFrom(plan.startIndex, plan.units.size, day.goal, plan.plan.restart, day.unitsBefore, day.partsBefore + 1, true)
    return (part as? DayPart.Part)?.indexes?.map { plan.units[it] }.orEmpty()
}

/** The part of a day by headings ("פרקים כג–כז"), for an evolving plan "מ־…" and, where the user marked it, "עד …"; null for a day with none. */
internal fun partOfRow(
    plan: ShownPlan,
    row: HistoryDay,
): String? {
    val units = rowUnits(plan, row)
    if (units.isEmpty()) return null
    val label = partLabel(units)
    if (!plan.plan.evolving) return label
    // An evolving plan's day goes on from a unit, as far as the user marked where they stopped
    val stop = plan.stops[row.day]?.let { stopIndex(it, plan.units.size, plan.startIndex, plan.plan.restart) }?.let { plan.units[it] }
    return "מ־$label" + (stop?.let { " עד ${partLabel(listOf(it))}" } ?: "")
}

/** [day] as the luach dates it, short: its weekday and its day of the month, "ג׳ כ״ה". */
internal fun dayLabel(
    day: LocalDate,
    inIsrael: Boolean,
): String {
    val date = JewishCalendar(day.toKotlinLocalDate(), inIsrael)
    return "${weekdayLetter(day.dayOfWeek)}׳ ${hebrewFormatter.formatHebrewNumber(date.jewishDayOfMonth)}"
}

/** What a day was, in a word. */
internal fun outcomeLabel(outcome: DayOutcome): String =
    when (outcome) {
        DayOutcome.DONE -> "הושלם"
        DayOutcome.PARTIAL -> "הושלם חלקית"
        DayOutcome.MISSED -> "לא הושלם"
        DayOutcome.UNREPORTED -> "לא דווח"
        DayOutcome.PENDING -> "עוד אפשר לדווח"
        DayOutcome.REST -> "אין לימוד"
        DayOutcome.PAUSED -> "התוכנית הייתה מושהית"
        DayOutcome.NOT_YET -> ""
    }

package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.HistoryFilter
import io.github.kdroidfilter.seforimapp.core.study.StudyPlanStore
import io.github.kdroidfilter.seforimapp.core.study.shownReport
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.hebrewFormatter
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.luach.LuachMonth
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.datetime.toKotlinLocalDate
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.IconButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import org.jetbrains.jewel.ui.icon.IconKey
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import java.time.DayOfWeek
import java.time.LocalDate

// Pardes (the history's upgrade): the views of a plan's history (HistoryView), and what is done with the days chosen. Each shows
// the days as marks; a click chooses a day (Shift a range, Ctrl one more), and the mark of a day goes round as the card's box does.

/** What a day's row reports when its mark is shown: a day of study that is not paused. */
private fun HistoryDay.reportable() = outcome != DayOutcome.REST && outcome != DayOutcome.PAUSED

/** The days in blocks by Hebrew month, the latest first, each day on a line: its mark, its date, its part, and a sign of a note. */
@Composable
internal fun MonthBlocks(
    context: HistoryContext,
    rows: List<HistoryDay>,
) {
    val info = JewelTheme.globalColors.text.info
    val blocks = remember(rows, context.inIsrael, context.thisYear) { monthBlocks(rows, context.inIsrael, context.thisYear) }
    if (blocks.isEmpty()) {
        Text("אין ימים כאלה", fontSize = 12.sp, color = info, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    LazyColumn(Modifier.fillMaxHeight().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(blocks, key = { it.label }) { block ->
            Column(Modifier.fillMaxWidth().block(info, PaddingValues(horizontal = 8.dp, vertical = 8.dp))) {
                MonthHead(block)
                block.rows.forEachIndexed { index, row ->
                    // A thin line between the weeks: the rows go back in time, so a week ends above its Shabbat
                    if (index > 0 && row.day.dayOfWeek == DayOfWeek.SATURDAY) WeekLine(info)
                    DayLine(context, row)
                }
            }
        }
    }
}

// A month's name, and how many of its days of study were done of those reported
@Composable
private fun MonthHead(block: MonthBlock) {
    val info = JewelTheme.globalColors.text.info
    val counted = block.rows.count { it.reportable() && it.outcome != DayOutcome.PENDING }
    val done = block.rows.count { it.outcome == DayOutcome.DONE }
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(block.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (counted > 0) Text("$done/$counted", fontSize = 12.sp, color = info)
    }
}

@Composable
private fun WeekLine(tint: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .height(1.dp)
            .background(tint.copy(alpha = 0.15f)),
    )
}

/** A month of the history: its name by the luach (the year when it is not this one) and the days in it. */
private class MonthBlock(
    val label: String,
    val rows: List<HistoryDay>,
)

// [rows] (the latest first) grouped by the Hebrew month they are in, in the order they come
private fun monthBlocks(
    rows: List<HistoryDay>,
    inIsrael: Boolean,
    thisYear: Long,
): List<MonthBlock> {
    // Pardes: one Hebrew date a month, not one a day (a plan of years has thousands of days): the rows go by in order,
    // and a month's civil days, from its first to its last, tell which of them are in it
    val blocks = ArrayList<MonthBlock>()
    var label = ""
    var first: LocalDate? = null
    var last: LocalDate? = null
    var days = ArrayList<HistoryDay>()
    for (row in rows) {
        val start = first
        val end = last
        if (start == null || end == null || row.day < start || row.day > end) {
            if (days.isNotEmpty()) blocks += MonthBlock(label, days)
            days = ArrayList()
            val date = JewishCalendar(row.day.toKotlinLocalDate(), inIsrael)
            val year = if (date.jewishYear.toLong() != thisYear) " ${hebrewFormatter.formatHebrewNumber(date.jewishYear.toInt())}" else ""
            label = hebrewFormatter.formatMonth(date) + year
            val begin = row.day.minusDays(date.jewishDayOfMonth - 1L)
            first = begin
            last = begin.plusDays(date.daysInJewishMonth - 1L)
        }
        days += row
    }
    if (days.isNotEmpty()) blocks += MonthBlock(label, days)
    return blocks
}

@Composable
private fun DayLine(
    context: HistoryContext,
    row: HistoryDay,
) {
    val info = JewelTheme.globalColors.text.info
    val accent = rememberAccentColor(JewelTheme.isDark)
    val chosen = row.day in context.selection.days
    val mode = context.plan.plan.trackingOn(row.day)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val normal = JewelTheme.globalColors.text.normal
    val hoverTint = normal.copy(alpha = 0.05f)
    val background =
        when {
            chosen -> accent.copy(alpha = 0.2f)
            row.outcome == DayOutcome.PENDING -> accent.copy(alpha = 0.08f)
            hovered -> hoverTint
            else -> Color.Transparent
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .hoverable(hover)
            .handClickable { context.onPick(row.day) }
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .testTag("study-day-${row.day}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            when {
                row.reportable() ->
                    DayMark(shownReport(row.report, mode), Modifier.testTag("study-mark-${row.day}"), onClick = { context.onMark(row) })
                row.outcome == DayOutcome.PAUSED -> Icon(AllIconsKeys.Actions.Pause, null, tint = info, modifier = Modifier.size(12.dp))
            }
        }
        DayDate(row.day, context.inIsrael, today = row.outcome == DayOutcome.PENDING, accent = accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (row.outcome == DayOutcome.PAUSED) {
                Text("התוכנית הייתה מושהית", fontSize = 12.sp, color = info)
            } else {
                PartText(partOfRow(context.plan, row), Modifier.fillMaxWidth())
            }
            context.plan.notes[row.day]?.let { note ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    NoteIcon(accent, Modifier.size(12.dp))
                    Text(note, fontSize = 11.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// A day's date as the luach's cells write it: its day of the month, large, and its weekday under it
@Composable
private fun DayDate(
    day: LocalDate,
    inIsrael: Boolean,
    today: Boolean,
    accent: Color,
) {
    val date = remember(day, inIsrael) { JewishCalendar(day.toKotlinLocalDate(), inIsrael) }
    Column(Modifier.padding(horizontal = 10.dp).width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            hebrewFormatter.formatHebrewNumber(date.jewishDayOfMonth),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (today) accent else JewelTheme.globalColors.text.normal,
            maxLines = 1,
        )
        Text("יום ${weekdayLetter(day.dayOfWeek)}׳", fontSize = 10.sp, color = JewelTheme.globalColors.text.info, maxLines = 1)
    }
}

/**
 * The history on the app's own luach (LuachMonth), a Hebrew month at a time with its holidays: each day of the plan
 * carries its mark in its cell, faint when the filter leaves it out; a click on a day chooses it, as in the other views.
 */
@Composable
internal fun CalendarView(
    context: HistoryContext,
    rows: List<HistoryDay>,
    filter: HistoryFilter,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    val byDay = remember(rows) { rows.associateBy { it.day } }
    // Each day's portion, read once for the rows ("פרק ג", "דף ה")
    val portions = remember(rows, context.plan) { rows.associate { it.day to partOfRow(context.plan, it) } }
    // The month on show opens at the history's latest day, which is not chosen for it
    val latest = remember(rows.isEmpty()) { rows.firstOrNull()?.day ?: LocalDate.now() }
    LuachMonth(
        selected = latest,
        today = LocalDate.now(),
        inIsrael = context.inIsrael,
        civil = false,
        onSwap = null,
        onSelect = { day -> if (byDay[day]?.let { it.outcome != DayOutcome.REST } == true) context.onPick(day) },
        accent = accent,
        modifier = Modifier.fillMaxSize(),
        dayMark = { day -> byDay[day]?.let { CalendarMark(context, it, portions[it.day], filter) } },
        isSelected = { it in context.selection.days },
    )
}

// A day's portion and its mark along the bottom of its cell of the luach, with a dot for its note
@Composable
private fun CalendarMark(
    context: HistoryContext,
    row: HistoryDay,
    portion: String?,
    filter: HistoryFilter,
) {
    if (row.outcome == DayOutcome.REST) return
    val accent = rememberAccentColor(JewelTheme.isDark)
    Row(
        Modifier.fillMaxWidth().alpha(if (filter.matches(row.outcome)) 1f else 0.3f).testTag("study-cell-${row.day}"),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            portion.orEmpty(),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            color = JewelTheme.globalColors.text.normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.day in context.plan.notes) Box(Modifier.size(4.dp).background(accent, RoundedCornerShape(2.dp)))
        DayDot(outcome = row.outcome, size = 12.dp)
    }
}

/**
 * A block for each book of the plan: its name, how far it has come, and a square for each day that went through it; a day
 * with a note has a dot in its square. A plan that went round its range more than once shows one round at a time, the
 * last at first: the earlier ones are chosen above the blocks, each marked when some of its days are not done, to be
 * completed.
 */
@Composable
internal fun BooksView(
    context: HistoryContext,
    rows: List<HistoryDay>,
) {
    val plan = context.plan
    val info = JewelTheme.globalColors.text.info
    // Every day of study, whatever the filter: which rounds have days not done
    val everyDay = remember(plan) { historyRows(plan).filter { it.reportable() } }
    val rounds = remember(everyDay) { everyDay.map { roundOf(plan, it) }.distinct().sorted() }
    val gaps =
        remember(everyDay) {
            everyDay.filter { it.outcome in GAPS }.map { roundOf(plan, it) }.toSet()
        }
    var round by remember(rounds.lastOrNull()) { mutableStateOf(rounds.lastOrNull() ?: 0) }
    val inRound = remember(rows, round) { rows.filter { it.reportable() && roundOf(plan, it) == round } }
    val progress = remember(plan, round) { roundProgress(plan, round, last = round == rounds.lastOrNull()) }
    val titles = remember(plan.plan) { plan.plan.books.associate { it.id to it.title } }
    val daysByBook = remember(inRound) { inRound.groupBy { rowUnits(plan, it).firstOrNull()?.bookId } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rounds.size > 1) RoundChips(rounds, round, gaps) { round = it }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(progress, key = { it.bookId }) { book ->
                BookBlock(context, titles[book.bookId] ?: plan.book?.title ?: plan.plan.bookTitle, book, daysByBook[book.bookId].orEmpty())
            }
        }
    }
}

// A book's block of one round: its name, its units done of all, a bar of them, and its days' squares
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookBlock(
    context: HistoryContext,
    title: String,
    book: BookProgress,
    days: List<HistoryDay>,
) {
    val info = JewelTheme.globalColors.text.info
    val accent = rememberAccentColor(JewelTheme.isDark)
    Column(Modifier.fillMaxWidth().block(info)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${book.done}/${book.total}", fontSize = 12.sp, color = info)
        }
        val share = if (book.total == 0) 0f else book.done / book.total.toFloat()
        val track =
            Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
        Box(track.background(info.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(accent))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            days.asReversed().forEach { row ->
                val chosen = row.day in context.selection.days
                DayDot(row.outcome, size = 18.dp, selected = chosen, onClick = { context.onPick(row.day) }) {
                    if (row.day in context.plan.notes) NoteDot(row.outcome, Modifier.align(Alignment.TopEnd))
                }
            }
        }
    }
}

// The rounds to choose among, the last at the end; a round with days not done has a small mark of it
@Composable
private fun RoundChips(
    rounds: List<Int>,
    chosen: Int,
    gaps: Set<Int>,
    onChoose: (Int) -> Unit,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    val error = JewelTheme.globalColors.text.error
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        rounds.forEach { round ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (round == chosen) accent.copy(alpha = 0.18f) else Color.Transparent)
                    .handClickable { onChoose(round) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("study-round-$round"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("סבב ${round + 1}", fontSize = 12.sp, fontWeight = if (round == chosen) FontWeight.SemiBold else FontWeight.Normal)
                if (round in gaps) Box(Modifier.size(5.dp).background(error, RoundedCornerShape(3.dp)))
            }
        }
    }
}

// The dot of a note on a day's square, in a colour that shows on the square's fill
@Composable
internal fun NoteDot(
    outcome: DayOutcome,
    modifier: Modifier = Modifier,
) {
    val tint = if (outcome == DayOutcome.DONE) Color.White else rememberAccentColor(JewelTheme.isDark)
    Box(modifier.padding(2.dp).size(5.dp).background(tint, RoundedCornerShape(3.dp)))
}

// What a round shows as not done, to be completed
private val GAPS = setOf(DayOutcome.MISSED, DayOutcome.PARTIAL, DayOutcome.UNREPORTED)

/** The round a day's part is in: how many times the plan had gone round its range when the day began (0 for a plan that does not start again). */
internal fun roundOf(
    plan: ShownPlan,
    row: HistoryDay,
): Int {
    val count = plan.units.size
    if (!plan.plan.restart || count == 0) return 0
    return ((plan.startIndex + row.calendar.unitsBefore) / count).toInt()
}

/**
 * The books' progress in [round]: an earlier round was gone through whole; the [last] one as far as the plan has come in
 * it, from the range's start (from where the plan starts, in its first round).
 */
internal fun roundProgress(
    plan: ShownPlan,
    round: Int,
    last: Boolean,
): List<BookProgress> {
    val count = plan.units.size
    if (count == 0) return emptyList()
    if (!plan.plan.restart || round == 0 && last) {
        return bookProgress(plan.units, plan.startIndex, plan.unitsBefore, restart = false)
    }
    if (!last) return bookProgress(plan.units, 0, count.toLong(), restart = false)
    val inRound = plan.startIndex + plan.unitsBefore - round.toLong() * count
    return bookProgress(plan.units, 0, inRound, restart = false)
}

/**
 * The one day chosen: its mark (going round), its date and part, a button to pause it or take it out of a pause, and a note, kept
 * with its button, and when the day is let go of.
 */
@Composable
internal fun DayDetail(
    context: HistoryContext,
    row: HistoryDay,
    store: StudyPlanStore,
    @StructuredScope scope: CoroutineScope,
) {
    val info = JewelTheme.globalColors.text.info
    val accent = rememberAccentColor(JewelTheme.isDark)
    val id = context.plan.plan.id
    val saved = context.plan.notes[row.day].orEmpty()
    val note = remember(row.day) { TextFieldState(saved) }
    // A note typed and not kept is kept when another day is chosen or the window closes: past the window's scope, which
    // closes with it
    DisposableEffect(row.day) {
        onDispose {
            if (note.text.toString().trim() != saved) scope.launch(NonCancellable) { store.setNote(id, row.day, note.text.toString()) }
        }
    }
    Column(Modifier.padding(top = 6.dp).fillMaxWidth().block(info), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.reportable()) DayMark(shownReport(row.report, context.plan.plan.trackingOn(row.day)), onClick = { context.onMark(row) })
            Text(dayLabel(row.day, context.inIsrael), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            PartText(partOfRow(context.plan, row), Modifier.weight(1f))
            if (row.outcome != DayOutcome.REST) {
                val paused = row.outcome == DayOutcome.PAUSED
                val icon = if (paused) AllIconsKeys.Actions.Execute else AllIconsKeys.Actions.Pause
                SmallIcon(icon, info, "study-pause-${row.day}") { scope.launch { store.setDaysPaused(id, listOf(row.day), !paused) } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteIcon(accent)
            TextField(note, Modifier.weight(1f).testTag("study-note"), placeholder = { Text("הערה") })
            SmallIcon(AllIconsKeys.Actions.Checked, accent, "study-note-save") {
                scope.launch { store.setNote(id, row.day, note.text.toString()) }
            }
        }
    }
}

/** What can be done with the days chosen: the marks they all take, one pause or the end of it, and to let them go. */
@Composable
internal fun SelectionBar(
    count: Int,
    onReport: (DayReport?) -> Unit,
    onPause: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    val info = JewelTheme.globalColors.text.info
    Row(
        Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .block(info, PaddingValues(horizontal = 10.dp, vertical = 8.dp)),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$count", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("study-selected"))
        DayMark(DayReport.DONE, onClick = { onReport(DayReport.DONE) }, modifier = Modifier.testTag("study-group-done"))
        DayMark(DayReport.PARTIAL, onClick = { onReport(DayReport.PARTIAL) }, modifier = Modifier.testTag("study-group-partial"))
        DayMark(DayReport.NOT_DONE, onClick = { onReport(DayReport.NOT_DONE) }, modifier = Modifier.testTag("study-group-missed"))
        SmallIcon(AllIconsKeys.Actions.Pause, info, "study-group-pause") { onPause(true) }
        SmallIcon(AllIconsKeys.Actions.Execute, info, "study-group-resume") { onPause(false) }
        Spacer(Modifier.weight(1f))
        val cross =
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .handClickable(onClear)
                .testTag("study-group-clear")
        Box(cross, contentAlignment = Alignment.Center) { CrossIcon(info) }
    }
}

/** A soft block: rounded, a little darker than the page, with [padding] inside. */
private fun Modifier.block(
    tint: Color,
    padding: PaddingValues = PaddingValues(10.dp),
): Modifier = clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.07f)).padding(padding)

/** A small icon button of the history's bar and detail. */
@Composable
private fun SmallIcon(
    icon: IconKey,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(22.dp).testTag(tag)) { Icon(icon, null, tint = tint) }
}

/** A day's part by headings, one line, faint. */
@Composable
private fun PartText(
    part: String?,
    modifier: Modifier = Modifier,
) {
    val info = JewelTheme.globalColors.text.info
    val normal = JewelTheme.globalColors.text.normal
    // The book in the text's colour, where in it after it: "מעשרות, פרקים ח–ט"
    val text =
        remember(part, info, normal) {
            buildAnnotatedString {
                val whole = part.orEmpty()
                val cut = whole.indexOf(", ")
                val book = if (cut < 0) whole else whole.substring(0, cut)
                withStyle(SpanStyle(color = normal, fontWeight = FontWeight.Medium)) { append(book) }
                if (cut >= 0) withStyle(SpanStyle(color = info)) { append(whole.substring(cut)) }
            }
        }
    Text(text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

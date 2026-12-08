package io.github.kdroidfilter.seforimapp.features.home.widgets.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.history.HistoryStore
import io.github.kdroidfilter.seforimapp.core.history.VisitKind
import io.github.kdroidfilter.seforimapp.core.reading.ReadingTimeStore
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.home.widgets.FitColumn
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.features.home.widgets.WidgetCardLoading
import io.github.kdroidfilter.seforimapp.features.home.widgets.WidgetMenuItem
import io.github.kdroidfilter.seforimapp.features.home.widgets.WidgetSettings
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.IconButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.home_widget_name_learning_split
import seforimapp.seforimapp.generated.resources.home_widgets_options
import java.time.LocalDate
import java.util.UUID

// Pardes's own widget, as androidApp's (ui/home/widgets/LearningSplitWidget.kt): "לעולם ישלש אדם שנותיו, שליש במקרא,
// שליש במשנה, שליש בתלמוד" (Kiddushin 30a). How the learning splits between the three, by the books opened (the
// history), by the time read (core/reading/ReadingTimeStore.kt), or by both side by side. A book falls in the part of
// its place in the library, its root category (a commentary sits under the text it explains); the options move a root
// category to another part, or leave it out.

internal object LearningSplitSettings : WidgetSettings(LearningSplitWidget.id) {
    // Null until chosen: the openings, over a month
    val measure by enumOrNull<LearningMeasure>()
    val period by enumOrNull<LearningPeriod>()

    /** "unit=PART" for each unit the user moved ([LearningPart.name], or [NOT_COUNTED]); the others keep their default. */
    val parts by stringSet(emptySet())
}

// The history rows read: far more than anyone's history holds
private const val HISTORY_LIMIT = 100_000

/** The split read now from the history, the time read over [period] and the library; each category's unit read once. */
private suspend fun learningSplit(
    repository: SeforimRepository,
    history: HistoryStore,
    readingTime: ReadingTimeStore,
    measure: LearningMeasure,
    period: LearningPeriod,
    overrides: Map<String, String>,
): LearningSplit {
    // Newest first: a book's first row is where it was last read
    val visits = history.query("", HISTORY_LIMIT).filter { it.kind == VisitKind.BOOK && it.bookId != null }.groupBy { it.bookId!! }
    val read = readingTime.totals(period.days?.let { LocalDate.now().toEpochDay() - it + 1 })
    val units = HashMap<Long, String?>()
    return splitOf(
        measure = measure,
        opened = visits.mapValues { (_, rows) -> rows.sumOf { it.visitCount } },
        read = read,
        lastLines = visits.mapValues { (_, rows) -> rows.first().lineId },
        overrides = overrides,
    ) { bookId ->
        val book = repository.getBookCore(bookId) ?: return@splitOf null
        BookPlace(book.title, units.getOrPut(book.categoryId) { unitOf(categoryPath(repository, book.categoryId)) })
    }
}

/** Each part's shade of the accent: the full colour, then lighter; every part is also named beside its share. */
private fun LearningPart.color(accent: Color): Color =
    accent.copy(
        alpha =
            when (this) {
                LearningPart.MIKRA -> 1f
                LearningPart.MISHNA -> 0.62f
                LearningPart.TALMUD -> 0.34f
            },
    )

// Narrower, the parts go one under the other
private val SIDE_BY_SIDE_WIDTH = 300.dp

// The room of a bar's name when there are two bars ("זמן", "פתיחות")
private val BAR_LABEL_WIDTH = 44.dp

/** How the learning splits between מקרא, משנה and תלמוד, against the third each should have; a book opens where it was last read. */
internal object LearningSplitWidget : HomeWidget {
    override val id = "learning_split"
    override val title = Res.string.home_widget_name_learning_split
    override val defaultSpan = CellSpan(9, 4)
    override val minSpan = CellSpan(5, 3)
    override val maxSpan = CellSpan(14, 8)
    override val settings get() = LearningSplitSettings

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) {
        val graph = LocalAppGraph.current
        val historyRevision by graph.historyStore.revision.collectAsState()
        val timeRevision by graph.readingTimeStore.revision.collectAsState()
        val measure = state[LearningSplitSettings.measure] ?: LearningMeasure.OPENS
        val period = state[LearningSplitSettings.period] ?: LearningPeriod.MONTH
        val overrides = state[LearningSplitSettings.parts].toOverrides()
        val split by produceState<LearningSplit?>(null, historyRevision, timeRevision, measure, period, overrides) {
            // No library yet (being installed or replaced): nothing to split
            value =
                runSuspendCatching {
                    learningSplit(
                        graph.repository,
                        graph.historyStore,
                        graph.readingTimeStore,
                        measure,
                        period,
                        overrides,
                    )
                }.getOrNull() ?: LearningSplit(emptyMap())
        }
        val shown = split ?: return WidgetCardLoading(modifier)
        LearningSplitCard(
            split = shown,
            measure = measure,
            period = period,
            onOptions = { state.optionsOpen = LearningSplitWidget },
            onOpen = { book ->
                state.openTab(TabsDestination.BookContent(bookId = book.bookId, tabId = UUID.randomUUID().toString(), lineId = book.lineId))
            },
            modifier = modifier,
        )
    }

    @Composable
    override fun menuItems(state: HomeWidgetsState) =
        listOf(
            WidgetMenuItem(stringResource(Res.string.home_widgets_options), icon = AllIconsKeys.General.Settings) {
                state.optionsOpen = this
            },
        )

    @Composable
    override fun Options(state: HomeWidgetsState) = LearningSplitOptions(state)
}

/** The card for [split]: its title, what it counts, the bars, and the parts with their books ([onOpen] opens one). */
@Composable
internal fun LearningSplitCard(
    split: LearningSplit,
    measure: LearningMeasure,
    period: LearningPeriod,
    onOptions: () -> Unit,
    onOpen: (SplitBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = JewelTheme.globalColors.text.info
    PanelCard(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.home_widget_name_learning_split),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(subtitle(split, measure, period), fontSize = 12.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onOptions, modifier = Modifier.size(28.dp).testTag("learning-split-settings")) {
                    Icon(AllIconsKeys.General.Settings, contentDescription = stringResource(Res.string.home_widgets_options), tint = info)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().weight(1f).padding(end = 6.dp)) {
                if (measure.amounts.all { split.total(it) == 0L }) {
                    EmptySplit(measure)
                } else {
                    SplitBody(split, measure.amounts, rememberAccentColor(JewelTheme.isDark), onOpen)
                }
            }
        }
    }
}

/** "84 פתיחות", "6 שעות בחודש האחרון", "6 שעות בחודש האחרון · 84 פתיחות". */
private fun subtitle(
    split: LearningSplit,
    measure: LearningMeasure,
    period: LearningPeriod,
): String =
    measure.amounts.joinToString(" · ") { of ->
        val total = split.total(of)
        when {
            of == Amount.OPENS -> totalLabel(of, total)
            total == 0L -> "אין זמן קריאה ${period.since}"
            else -> "${timeLabel(total)} ${period.since}"
        }
    }

@Composable
private fun EmptySplit(measure: LearningMeasure) {
    val text =
        when (measure) {
            LearningMeasure.TIME -> "זמן הקריאה נמדד בזמן שספר פתוח בלשונית שלפניכם. קראו, והחלוקה תופיע כאן"
            else -> "פתחו ספרים, והחלוקה תופיע כאן"
        }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = JewelTheme.globalColors.text.info, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** The bars, then the parts side by side with their books, or one under the other when narrow. */
@Composable
private fun SplitBody(
    split: LearningSplit,
    shown: List<Amount>,
    accent: Color,
    open: (SplitBook) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideBySide = maxWidth >= SIDE_BY_SIDE_WIDTH
        Column(Modifier.fillMaxSize()) {
            SplitBars(split, shown, accent)
            Spacer(Modifier.height(14.dp))
            if (sideBySide) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LearningPart.entries.forEach { part ->
                        PartColumn(part, split, shown, accent, open, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else {
                FitColumn(Modifier.fillMaxWidth().weight(1f), spacing = 6.dp) {
                    LearningPart.entries.forEach { part -> PartRow(part, split, shown, accent, open) }
                }
            }
        }
    }
}

/**
 * A bar for each amount shown, named when there are two; in each the parts side by side, the first at the start, each
 * as wide as its share, 2 dp apart. Ticks under them at the thirds, where an even split would part them.
 */
@Composable
private fun SplitBars(
    split: LearningSplit,
    shown: List<Amount>,
    accent: Color,
) {
    val text = JewelTheme.globalColors.text.normal
    val info = JewelTheme.globalColors.text.info
    val named = shown.size > 1
    val description =
        shown.joinToString("; ") { of ->
            val percent = split.percents(of)
            "${of.label}: " + LearningPart.entries.joinToString(", ") { "${it.label} ${percent?.get(it) ?: 0}%" }
        }
    Column(Modifier.fillMaxWidth().semantics { contentDescription = description }) {
        shown.forEachIndexed { i, of ->
            if (i > 0) Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (named) Text(of.label, fontSize = 11.sp, color = info, maxLines = 1, modifier = Modifier.width(BAR_LABEL_WIDTH))
                val total = split.total(of)
                Row(
                    Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        // Nothing counted yet: its track
                        .background(if (total == 0L) text.copy(alpha = 0.08f) else Color.Transparent),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    LearningPart.entries.forEach { part ->
                        val amount = split.amount(of, part)
                        // A sliver still shows: never under 2% of the bar
                        if (amount >
                            0
                        ) {
                            Box(Modifier.weight(maxOf(amount.toFloat(), total * 0.02f)).fillMaxHeight().background(part.color(accent)))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            if (named) Spacer(Modifier.width(BAR_LABEL_WIDTH))
            Canvas(Modifier.weight(1f).height(7.dp)) {
                for (third in 1..2) {
                    val x = size.width * third / 3
                    drawLine(info, Offset(x, 1.dp.toPx()), Offset(x, size.height), 1.5.dp.toPx())
                }
            }
        }
    }
}

/** "38%", or "—" when nothing was counted. */
private fun LearningSplit.percentLabel(
    of: Amount,
    part: LearningPart,
): String = percents(of)?.let { "${it.getValue(part)}%" } ?: "—"

/** A part's name, its share of each amount shown with the amount under it, then its books, the most first: as many as fit. */
@Composable
private fun PartColumn(
    part: LearningPart,
    split: LearningSplit,
    shown: List<Amount>,
    accent: Color,
    open: (SplitBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = JewelTheme.globalColors.text.info
    Column(modifier) {
        PartName(part, accent)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            shown.forEach { of ->
                val amount = split.amount(of, part)
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        split.percentLabel(of, part),
                        fontSize = if (shown.size > 1) 18.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        if (amount > 0) totalLabel(of, amount) else "—",
                        fontSize = 11.sp,
                        color = info,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Box(
            Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(JewelTheme.globalColors.borders.normal),
        )
        FitColumn(Modifier.fillMaxWidth().weight(1f)) {
            split.books[part].orEmpty().forEach { book -> BookRow(book, shown, open) }
        }
    }
}

/** A book and its amount beside it; with two amounts, both under its title ("4 שעות · 10 פתיחות"). */
@Composable
private fun BookRow(
    book: SplitBook,
    shown: List<Amount>,
    open: (SplitBook) -> Unit,
) {
    val info = JewelTheme.globalColors.text.info
    HoverBox(onClick = { open(book) }, modifier = Modifier.fillMaxWidth()) {
        if (shown.size == 1) {
            Row(Modifier.fillMaxWidth().heightIn(min = 26.dp).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(book.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(4.dp))
                Text(amountLabel(shown[0], book.amount(shown[0])), fontSize = 11.sp, color = info, maxLines = 1)
            }
        } else {
            Column(Modifier.fillMaxWidth().heightIn(min = 26.dp).padding(vertical = 2.dp)) {
                Text(book.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    shown.filter { book.amount(it) > 0 }.joinToString(" · ") { totalLabel(it, book.amount(it)) },
                    fontSize = 11.sp,
                    color = info,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A part on one line when narrow: its name and its book read most (clicked, it opens), its shares and amounts. */
@Composable
private fun PartRow(
    part: LearningPart,
    split: LearningSplit,
    shown: List<Amount>,
    accent: Color,
    open: (SplitBook) -> Unit,
) {
    val info = JewelTheme.globalColors.text.info
    val top = split.books[part].orEmpty().firstOrNull()
    HoverBox(onClick = top?.let { { open(it) } }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PartName(part, accent)
                Text(top?.title ?: "—", fontSize = 11.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    shown.joinToString("  ") { split.percentLabel(it, part) },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                val amounts = shown.filter { split.amount(it, part) > 0 }
                if (amounts.isNotEmpty()) {
                    Text(
                        amounts.joinToString(" · ") { totalLabel(it, split.amount(it, part)) },
                        fontSize = 11.sp,
                        color = info,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The part's dot, in its colour, and its name, in the text's. */
@Composable
private fun PartName(
    part: LearningPart,
    accent: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(part.color(accent)))
        Spacer(Modifier.width(6.dp))
        Text(part.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** What is counted and over what time, then each unit of the library with the part it is counted in; saved at once. */
@Composable
private fun LearningSplitOptions(state: HomeWidgetsState) {
    val graph = LocalAppGraph.current
    val info = JewelTheme.globalColors.text.info
    val accent = rememberAccentColor(JewelTheme.isDark)
    val units by produceState(DEFAULT_PARTS.keys.toList()) {
        value =
            runSuspendCatching { libraryUnits(graph.repository) }.getOrDefault(DEFAULT_PARTS.keys.toList())
    }
    val measure = state[LearningSplitSettings.measure] ?: LearningMeasure.OPENS
    val period = state[LearningSplitSettings.period] ?: LearningPeriod.MONTH
    val saved = state[LearningSplitSettings.parts]
    val overrides = saved.toOverrides()
    val choices: List<LearningPart?> = LearningPart.entries + null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "לעולם ישלש אדם שנותיו: שליש במקרא, שליש במשנה, שליש בתלמוד (קידושין ל.). הסימנים מתחת לפס הם השלישים.",
            fontSize = 12.sp,
            color = info,
        )
        OptionsHeading("מה נספר")
        Chips(LearningMeasure.entries.map { it.label }, LearningMeasure.entries.indexOf(measure), accent) {
            state[LearningSplitSettings.measure] = LearningMeasure.entries[it]
        }
        Text(
            when (measure) {
                LearningMeasure.OPENS -> "כל ספר שנפתח בלשונית נספר פעם אחת, לפי ההיסטוריה."
                LearningMeasure.TIME ->
                    "הזמן שספר פתוח בלשונית שלפניכם, כשהחלון פעיל. אחרי 5 דקות בלי עכבר ומקלדת המדידה נעצרת עד הפעולה הבאה."
                LearningMeasure.BOTH -> "שני פסים, הזמן והפתיחות. הזמן נספר בתקופה שנבחרה, והפתיחות מכל ההיסטוריה."
            },
            fontSize = 12.sp,
            color = info,
        )
        if (Amount.SECONDS in measure.amounts) {
            OptionsHeading("תקופה")
            Chips(LearningPeriod.entries.map { it.label }, LearningPeriod.entries.indexOf(period), accent) {
                state[LearningSplitSettings.period] = LearningPeriod.entries[it]
            }
        }
        OptionsHeading("שיוך לחלקים")
        Text("כל ספר נספר בחלק של מקומו בספרייה: מפרש יושב תחת הטקסט שהוא מפרש.", fontSize = 12.sp, color = info)
        for (unit in units) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    unit.replace("/", " · "),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Chips(choices.map { it?.label ?: "לא נספר" }, choices.indexOf(partOf(unit, overrides)), accent) { i ->
                    val chosen = choices[i]
                    val others = saved.filterNot { it.startsWith("$unit=") }.toSet()
                    state[LearningSplitSettings.parts] =
                        if (chosen == DEFAULT_PARTS[unit]) others else others + "$unit=${chosen?.name ?: NOT_COUNTED}"
                }
            }
        }
    }
}

/** [labels] side by side, the [picked] one lit in [accent]; a row that scrolls when narrow. */
@Composable
private fun Chips(
    labels: List<String>,
    picked: Int,
    accent: Color,
    onPick: (Int) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, label ->
            val lit = i == picked
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
                color = if (lit) accent else JewelTheme.globalColors.text.info,
                maxLines = 1,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (lit) {
                                accent.copy(alpha = 0.16f)
                            } else {
                                JewelTheme.globalColors.text.normal
                                    .copy(alpha = 0.05f)
                            },
                        ).clickable { onPick(i) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun OptionsHeading(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
}

package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.PlanState
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.nextReport
import io.github.kdroidfilter.seforimapp.core.study.shownReport
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.features.home.widgets.WidgetCardLoading
import io.github.kdroidfilter.seforimapp.features.home.widgets.WidgetMenuItem
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.features.home.widgets.shownDateHere
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.IconButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.home_widget_name_study_plans
import seforimapp.seforimapp.generated.resources.scope_base_books_label
import java.time.LocalDate
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

// Pardes's own widget (request 19 of docs/DESKTOP_STAGE2.md, after the mock-up the user approved on 2026-11-12): the
// user's daily study plans, each with the day's part, its pace and a box to tick once it is done; a click opens the
// book on the part, marked through its end. The plans are kept in the user DB (core/study/StudyPlanStore.kt) and edited
// in StudyPlanEditor.kt. Ideas only from Otzaria's "לשקוד" add-on, which has no licence.

// The plan being edited from each Home (a window's), a new one with id 0: Home's state is Zayit's, so it is kept here
private val editing = WeakHashMap<HomeWidgetsState, MutableState<StudyPlan?>>()

internal val HomeWidgetsState.editedPlan: MutableState<StudyPlan?> get() = editing.getOrPut(this) { mutableStateOf(null) }

// The plan whose history is open from each Home (a window's), as the edited one is
private val viewing = WeakHashMap<HomeWidgetsState, MutableState<StudyPlan?>>()

internal val HomeWidgetsState.viewedPlan: MutableState<StudyPlan?> get() = viewing.getOrPut(this) { mutableStateOf(null) }

/** The user's study plans: the day's part of each, a tick once it is learnt, a click to learn it. */
internal object StudyWidget : HomeWidget {
    override val id = "study_plans"
    override val title = Res.string.home_widget_name_study_plans
    override val defaultSpan = CellSpan(6, 4)
    override val minSpan = CellSpan(4, 3)
    override val maxSpan = CellSpan(12, 8)

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) {
        val graph = LocalAppGraph.current
        val store = graph.studyPlanStore
        val revision by store.revision.collectAsState()
        val day = state.shownDateHere()
        val inIsrael = state.inIsrael
        // Up each time the day changes for a plan that changes it at sunset or first light
        val tick = rememberStudyTick(state)
        // The units read while the card is shown, of this library: a library replaced or updated is read again
        val unitsRead = remember(graph.repository) { ConcurrentHashMap<PlanUnitsKey, PlanUnits>() }
        val plans by produceState<List<ShownPlan>?>(null, revision, day, inIsrael, tick) {
            // No library yet (being installed or replaced): the plans without their parts
            // Pardes: off the UI thread, every plan's units and days read again at each mark changed
            value =
                withContext(Dispatchers.Default) {
                    runSuspendCatching {
                        store.plans().map {
                            val now = state.studyNow(it.dayChange)
                            val clock = state.studyClock(it.dayChange)
                            graph.repository
                                .shownPlan(
                                    it,
                                    day,
                                    inIsrael,
                                    store.reportsOf(it.id),
                                    now,
                                    clock,
                                    store.notesOf(it.id),
                                    unitsRead,
                                )
                        }
                    }.getOrNull() ?: emptyList()
                }
        }
        val shown = plans ?: return WidgetCardLoading(modifier)
        val scope = rememberCoroutineScope()

        // The day a plan is shown on: its own, which is not always the Home's
        fun dayOf(plan: StudyPlan) = shown.firstOrNull { it.plan.id == plan.id }?.day ?: day
        StudyCard(
            plans = shown,
            today = day == LocalDate.now(),
            onReport = { plan, report -> scope.launch { store.setReport(plan.id, markDay(plan, dayOf(plan)), report) } },
            onHistory = { state.viewedPlan.value = it },
            onOpen = { plan ->
                val part = plan.held
                if (plan.found && part != null) {
                    scope.launch {
                        // A category's part opens in its first unit's book, marked through its last unit there
                        val first = plan.units[part.indexes.first()]
                        val book = plan.book ?: graph.repository.getBookCore(first.bookId) ?: return@launch
                        val inBook = part.indexes.takeWhile { plan.units[it].bookId == first.bookId }
                        val (lineId, endLineId) = graph.repository.linesOf(book, plan.units, inBook)
                        state.openTab(
                            TabsDestination.BookContent(
                                bookId = book.id,
                                tabId = UUID.randomUUID().toString(),
                                lineId = lineId,
                                endLineId = endLineId,
                            ),
                        )
                    }
                }
            },
            onEdit = { state.editedPlan.value = it },
            onNew = { state.editedPlan.value = newPlan(LocalDate.now()) },
            modifier = modifier,
        )
    }

    @Composable
    override fun menuItems(state: HomeWidgetsState) =
        listOf(WidgetMenuItem("תוכנית חדשה…", icon = AllIconsKeys.General.Add) { state.editedPlan.value = newPlan(LocalDate.now()) })

    @Composable
    override fun Detached(state: HomeWidgetsState) {
        val edited by state.editedPlan
        edited?.let { plan -> StudyPlanEditor(plan, state, onClose = { state.editedPlan.value = null }) }
        val viewed by state.viewedPlan
        viewed?.let { plan -> StudyHistoryWindow(plan, state, onClose = { state.viewedPlan.value = null }) }
    }
}

/** The card: its title, a row for each plan, and the link to a new one; a word on what it is for while it has none. */
@Composable
internal fun StudyCard(
    plans: List<ShownPlan>,
    today: Boolean,
    onOpen: (ShownPlan) -> Unit,
    onEdit: (StudyPlan) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    onReport: (StudyPlan, DayReport?) -> Unit = { _, _ -> },
    onHistory: (StudyPlan) -> Unit = {},
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    val info = JewelTheme.globalColors.text.info
    PanelCard(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.size(8.dp))
                Text("הלימוד שלי", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Spacer(Modifier.height(4.dp))
            if (plans.isEmpty()) {
                Text(
                    "עוד אין כאן תוכניות. בוחרים ספר, כמה לומדים ביום ובאילו ימים, והחלק של כל יום מופיע כאן.",
                    fontSize = 12.sp,
                    color = info,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                plans.forEach { plan ->
                    PlanRow(plan, today && plan.isToday, accent, onOpen, onEdit, onReport, onHistory)
                }
            }
            HoverBox(onClick = onNew, modifier = Modifier.testTag("study-new-plan")) {
                Text(
                    "+ תוכנית חדשה",
                    fontSize = 13.sp,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** One plan: the box ticked once the day's part is learnt, the book, the part, its pace and, while learning, how far. */
@Suppress("LongParameterList") // the row's data and its three actions
@Composable
private fun PlanRow(
    plan: ShownPlan,
    today: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onOpen: (ShownPlan) -> Unit,
    onEdit: (StudyPlan) -> Unit,
    onReport: (StudyPlan, DayReport?) -> Unit,
    onHistory: (StudyPlan) -> Unit,
) {
    val info = JewelTheme.globalColors.text.info
    val part = plan.part
    // The day's mark as it shows, and where it goes next: ticked, a dash, empty (see nextReport)
    val mode = plan.plan.trackingOn(plan.day ?: LocalDate.now())
    val mark = shownReport(plan.report, mode)
    val isDone = mark == DayReport.DONE
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .hoverable(hover)
            .padding(vertical = 4.dp)
            .testTag("study-plan-${plan.plan.id}"),
        verticalAlignment = Alignment.Top,
    ) {
        DayMark(
            state = mark,
            enabled = part is DayPart.Part,
            onClick = { onReport(plan.plan, nextReport(plan.report, mode)) },
            modifier = Modifier.padding(top = 2.dp).testTag("study-mark-${plan.plan.id}"),
        )
        HoverBox(
            onClick = if (plan.held != null) ({ onOpen(plan) }) else null,
            modifier = Modifier.weight(1f).alpha(if (isDone) 0.55f else 1f),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text(
                    // A category's plan: its title, marked in its base books alone as the bar marks it (request 64 of stage 3)
                    plan.plan.name.ifEmpty {
                        val baseOnly = plan.plan.baseBooksOnly && plan.plan.books.isEmpty()
                        plan.book?.title ?: plan.plan.bookTitle.let {
                            if (baseOnly) stringResource(Res.string.scope_base_books_label, it) else it
                        }
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(partText(plan), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(metaText(plan, isDone, today), fontSize = 12.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                statsText(plan)?.let { Text(it, fontSize = 12.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (part is DayPart.Part && !isDone) {
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth(0.6f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(info.copy(alpha = 0.25f)),
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(part.progress).background(accent))
                    }
                }
            }
        }
        // The history and the edit button, small and shown on hover, stacked so they take no width beside the card
        Column {
            if (plan.history.isNotEmpty()) {
                IconButton(
                    onClick = { onHistory(plan.plan) },
                    modifier = Modifier.size(24.dp).alpha(if (hovered) 1f else 0f).testTag("study-history-${plan.plan.id}"),
                ) {
                    Icon(AllIconsKeys.Vcs.History, contentDescription = "היסטוריית ביצוע", tint = info)
                }
            }
            IconButton(
                onClick = { onEdit(plan.plan) },
                modifier = Modifier.size(24.dp).alpha(if (hovered) 1f else 0f).testTag("study-edit-${plan.plan.id}"),
            ) {
                Icon(AllIconsKeys.Actions.Edit, contentDescription = "עריכת התוכנית", tint = info)
            }
        }
    }
}

/** What the day holds: its part by headings, or why there is none. */
private fun partText(plan: ShownPlan): String =
    when (val part = plan.part) {
        is DayPart.Part -> partLabel(part.indexes.map { plan.units[it] })
        DayPart.Rest -> if (plan.plan.state == PlanState.FINISHED) "התוכנית הסתיימה" else "אין לימוד היום"
        DayPart.Paused -> "התוכנית מושהית"
        DayPart.NotYet -> "מתחילים ב־${plan.plan.startDay.dayOfMonth}.${plan.plan.startDay.monthValue}"
        DayPart.Finished ->
            when {
                plan.plan.category != 0L && !plan.found -> "הקטגוריה לא נמצאה בספרייה"
                !plan.found -> "הספר לא נמצא בספרייה"
                plan.plan.category != 0L -> "סיימת את הקטגוריה"
                else -> "סיימת את הספר"
            }
    }

/** "6 סעיפים ביום · יום 41", "5 פרקים ביום, חוץ משבת ויום טוב", "פרק ביום · סיימת להיום", "10 פרקים בשבוע · שבוע 3". */
private fun metaText(
    plan: ShownPlan,
    isDone: Boolean,
    today: Boolean,
): String {
    val daily = plan.plan.periodDays <= 1
    val days = weekdaysLabel(plan.plan.weekdays).takeIf { daily }
    val pace = listOfNotNull(perPeriodLabel(plan.plan.perDay, plan.name, plan.plan.periodDays), days).joinToString(", ")
    val part = plan.part as? DayPart.Part ?: return pace
    val which =
        when (plan.plan.periodDays) {
            1 -> "יום"
            7 -> "שבוע"
            else -> "חלק"
        }
    return when {
        isDone -> "$pace · ${if (today && daily) "סיימת להיום" else "סומן"}"
        else -> "$pace · $which ${part.day}"
    }
}

/** "רצף 5 · עמידה ביעד 92%": the run of days the goal was reached and the share kept; null while no day has been counted. */
private fun statsText(plan: ShownPlan): String? {
    val stats = plan.stats ?: return null
    val rate = stats.ratePercent ?: return null
    return "רצף ${stats.currentStreak} · עמידה ביעד $rate%"
}

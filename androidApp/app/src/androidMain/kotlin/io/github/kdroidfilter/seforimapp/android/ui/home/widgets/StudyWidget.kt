package io.github.kdroidfilter.seforimapp.android.ui.home.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.DayPart
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.ShownPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.linesOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.markDay
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.newPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.partLabel
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.perPeriodLabel
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.shownPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.weekdaysLabel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.WeakHashMap

// Port of Pardes desktop's features/home/widgets/study/StudyWidget.kt (063e0e60, fa5b187d, f269a204): the user's daily
// study plans, each with the day's part, its pace and a box to tick once it is done; a tap opens the book on the part,
// marked through its end. The plans are kept in the user DB (desktop's core/study/StudyPlanStore.kt, built unchanged),
// their parts reckoned by desktop's StudyParts, StudyBooks and StudyPeriods (built unchanged) and StudyPlans.kt, and edited
// in StudyPlanEditor.kt. Touch: the row's edit button always shows (desktop's shows under the pointer), and the editor
// opens over the Home from the card itself (desktop's widgets have a window of their own, Detached).

// The plan being edited from each Home, a new one with id 0: Home's state is Zayit's, so it is kept here (as desktop)
private val editing = WeakHashMap<HomeWidgetsState, MutableState<StudyPlan?>>()

internal val HomeWidgetsState.editedPlan: MutableState<StudyPlan?> get() = editing.getOrPut(this) { mutableStateOf(null) }

/** The user's study plans: the day's part of each, a tick once it is learnt, a tap to learn it. */
internal object StudyWidget : HomeWidget {
    override val id = "study_plans"
    override val title = "הלימוד שלי"
    override val defaultSpan = CellSpan(6, 4)
    override val minSpan = CellSpan(4, 3)
    override val maxSpan = CellSpan(12, 8)

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) {
        val app = state.app
        val store = app.userData.studyPlans
        val revision by store.revision.collectAsState()
        val day = state.shownDate
        val inIsrael = state.inIsrael
        val plans by produceState<List<ShownPlan>?>(null, revision, day, inIsrael) {
            // No library yet (being installed or replaced): the plans without their parts
            value = runCatching { store.plans().map { app.libraryStore.repository().shownPlan(it, day, inIsrael) } }.getOrNull() ?: emptyList()
        }
        // Each plan's mark on the day, or on its period's first day for a part of several days
        val done by produceState(emptySet<Long>(), revision, day, plans) {
            value = plans.orEmpty().filter { runCatching { store.isDone(it.plan.id, markDay(it.plan, day)) }.getOrDefault(false) }.mapTo(HashSet()) { it.plan.id }
        }
        // The editor, over the Home, while a plan is edited (desktop's Detached window)
        state.editedPlan.value?.let { plan -> StudyPlanEditor(plan, state, onClose = { state.editedPlan.value = null }) }
        val shown = plans ?: return WidgetCardLoading(modifier)
        val scope = rememberCoroutineScope()
        StudyCard(
            plans = shown,
            done = done,
            today = day == LocalDate.now(),
            onDone = { plan, checked -> scope.launch { runCatching { store.setDone(plan.id, markDay(plan, day), checked) } } },
            onOpen = { plan ->
                val part = plan.held
                if (plan.found && part != null) {
                    scope.launch {
                        val repository = app.libraryStore.repository()
                        // A category's part opens in its first unit's book, marked through its last unit there
                        val first = plan.units[part.indexes.first()]
                        val book = plan.book ?: runCatching { repository.getBookCore(first.bookId) }.getOrNull() ?: return@launch
                        val inBook = part.indexes.takeWhile { plan.units[it].bookId == first.bookId }
                        val (lineId, endLineId) = runCatching { repository.linesOf(book, plan.units, inBook) }.getOrDefault(null to null)
                        state.openPassage(book, lineId, endLineId, false)
                    }
                }
            },
            onEdit = { state.editedPlan.value = it },
            onNew = { state.editedPlan.value = newPlan(LocalDate.now()) },
            modifier = modifier,
        )
    }

    @Composable
    override fun menuItems(state: HomeWidgetsState) = listOf(WidgetMenuItem("תוכנית חדשה…") { state.editedPlan.value = newPlan(LocalDate.now()) })
}

/** The card: its title, a row for each plan, and the link to a new one; a word on what it is for while it has none. */
@Composable
internal fun StudyCard(
    plans: List<ShownPlan>,
    done: Set<Long>,
    today: Boolean,
    onDone: (StudyPlan, Boolean) -> Unit,
    onOpen: (ShownPlan) -> Unit,
    onEdit: (StudyPlan) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    PanelCard(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
                Spacer(Modifier.size(8.dp))
                Text("הלימוד שלי", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
            }
            Spacer(Modifier.height(4.dp))
            if (plans.isEmpty()) {
                Text(
                    "עוד אין כאן תוכניות. בוחרים ספר, כמה לומדים ביום ובאילו ימים, והחלק של כל יום מופיע כאן.",
                    fontSize = 12.sp,
                    color = c.textSecondary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                plans.forEach { plan -> PlanRow(plan, plan.plan.id in done, today, onDone, onOpen, onEdit) }
            }
            HoverBox(onClick = onNew) {
                Text("+ תוכנית חדשה", fontSize = 13.sp, color = c.accent, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
            }
        }
    }
}

/** One plan: the box ticked once the day's part is learnt, the book, the part, its pace and, while learning, how far. */
@Composable
private fun PlanRow(
    plan: ShownPlan,
    isDone: Boolean,
    today: Boolean,
    onDone: (StudyPlan, Boolean) -> Unit,
    onOpen: (ShownPlan) -> Unit,
    onEdit: (StudyPlan) -> Unit,
) {
    val c = Zayit.colors
    val part = plan.part
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Checkbox(
            checked = isDone,
            onCheckedChange = { onDone(plan.plan, it) },
            enabled = part is DayPart.Part,
            colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.textSecondary, checkmarkColor = c.onAccent),
        )
        HoverBox(
            onClick = if (plan.held != null) ({ onOpen(plan) }) else null,
            modifier = Modifier.weight(1f).alpha(if (isDone) 0.55f else 1f),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text(
                    // A category's plan: its title, marked in its base books alone as the bar marks it
                    plan.book?.title ?: plan.plan.bookTitle.let { if (plan.plan.baseBooksOnly) "$it (ספרי יסוד)" else it },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(partText(plan), fontSize = 13.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(metaText(plan, isDone, today), fontSize = 12.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (part is DayPart.Part && !isDone) {
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth(0.6f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c.textSecondary.copy(alpha = 0.25f)),
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(part.progress).background(c.accent))
                    }
                }
            }
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "עריכת התוכנית") { onEdit(plan.plan) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Edit, "עריכת התוכנית", tint = c.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/** What the day holds: its part by headings, or why there is none (desktop's, as it is). */
private fun partText(plan: ShownPlan): String =
    when (val part = plan.part) {
        is DayPart.Part -> partLabel(part.indexes.map { plan.units[it] })
        DayPart.Rest -> "אין לימוד היום"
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

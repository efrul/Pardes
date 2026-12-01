package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.launch
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.ListComboBox
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import java.time.LocalDate

// Pardes (the evolving plan): where the user stopped on a day of a plan that has no goal. The units done by the end of the
// day are marked here, and the day is reported done with them; the next day's part goes on from the unit after.

/** The window in which the unit the day of [plan] stopped at is chosen, kept for that day; an evolving plan's. */
@Composable
internal fun StudyStopWindow(
    plan: ShownPlan,
    onClose: () -> Unit,
) {
    val store = LocalAppGraph.current.studyPlanStore
    val scope = rememberCoroutineScope()
    val day = plan.day ?: LocalDate.now()
    // The units from where the plan starts: the user stops at one of them, going on from the one the day began with by default
    val units = plan.units.drop(plan.startIndex)
    val marked = plan.stops[day]?.let { stopIndex(it, plan.units.size, plan.startIndex, plan.plan.restart) }
    val goingOn = continueIndex(plan.units.size, plan.startIndex, plan.unitsBefore, plan.plan.restart)
    val first = ((marked ?: goingOn ?: plan.startIndex) - plan.startIndex).coerceIn(0, (units.size - 1).coerceAtLeast(0))
    var selected by remember { mutableIntStateOf(first) }
    EditorWindow(onClose, title = "איפה עצרת") {
        Text(plan.plan.name.ifEmpty { plan.plan.bookTitle }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(
            plan.held?.let { "היום ממשיכים מ־${partLabel(it.indexes.map { index -> plan.units[index] })}" }.orEmpty(),
            fontSize = 12.sp,
            color = JewelTheme.globalColors.text.info,
        )
        Spacer(Modifier.height(12.dp))
        FormRow("עצרתי ב־") {
            ListComboBox(
                items = units.map { partLabel(listOf(it)) },
                selectedIndex = selected,
                onSelectedItemChange = { selected = it },
                modifier = Modifier.fillMaxWidth().testTag("study-stop-unit"),
            )
        }
        Hint("היום יסומן כהושלם, ומחר ממשיכים מהיחידה שאחרי")
        Spacer(Modifier.weight(1f))
        Divider(orientation = Orientation.Horizontal)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DefaultButton(
                onClick = {
                    val done = unitsDoneAt(selected, plan.units.size, plan.startIndex, plan.unitsBefore, plan.plan.restart)
                    scope.launch {
                        store.setStop(plan.plan.id, day, done.toInt())
                        onClose()
                    }
                },
                enabled = units.isNotEmpty(),
                modifier = Modifier.testTag("study-stop-save"),
            ) { Text("שמור") }
            OutlinedButton(onClick = onClose) { Text("ביטול") }
            Spacer(Modifier.weight(1f))
            if (marked != null) {
                HoverBox(
                    onClick = {
                        scope.launch {
                            store.setStop(plan.plan.id, day, null)
                            onClose()
                        }
                    },
                ) {
                    val accent = rememberAccentColor(JewelTheme.isDark)
                    Text("בטל סימון", color = accent, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                }
            }
        }
    }
}

package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.StudyStats
import io.github.kdroidfilter.seforimapp.core.study.TrackingMode
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.testAppGraph
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The study plans' card: each plan's part of the day, its pace and day, the tick once learnt, and a click to learn it,
 * on a day without study where the plan holds.
 */
@OptIn(ExperimentalTestApi::class)
class StudyCardUiTest {
    private val start = LocalDate.of(2026, 11, 12)

    private fun shown(
        id: Long,
        title: String,
        headings: List<List<String>>,
        name: UnitName,
        part: DayPart,
        perDay: Int = 1,
        weekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        held: DayPart.Part? = part as? DayPart.Part,
    ) = ShownPlan(
        plan =
            StudyPlan(
                id,
                bookId = id,
                bookTitle = title,
                level = 1,
                start = headings.first(),
                perDay = perDay,
                startDay = start,
                weekdays = weekdays,
            ),
        book = Book(id = id, categoryId = 1, sourceId = 1, title = title),
        name = name,
        units = headings.mapIndexed { i, h -> StudyUnit(i.toLong(), 1, h, i.toLong()) },
        part = part,
        held = held,
    )

    private val plans =
        listOf(
            shown(
                1,
                "תהילים",
                (23..27).map { listOf("פרק ${"כג כד כה כו כז".split(' ')[it - 23]}") },
                UnitName("פרק", "פרקים"),
                DayPart.Part((0..4).toList(), day = 1, progress = 27f / 150),
                perDay = 5,
                weekdays = DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY,
            ),
            shown(
                2,
                "משנה ברורה",
                listOf(listOf("סימן קסח")),
                UnitName("סימן", "סימנים"),
                DayPart.Part(listOf(0), day = 41, progress = 0.24f),
            ),
            // A day without study: a click opens where the plan holds
            shown(
                3,
                "ספר החינוך",
                listOf(listOf("מצוה א")),
                UnitName("מצוה", "מצוות"),
                DayPart.Rest,
                held = DayPart.Part(listOf(0), 5, 0.01f),
            ),
        )

    @Test
    fun `the card shows the day's part of each plan, and a click on its mark or on it acts`() =
        runDesktopComposeUiTest(width = 420, height = 360) {
            val opened = mutableListOf<Long>()
            val reported = mutableListOf<Pair<Long, DayReport?>>()
            setContent {
                IntUiTheme(isDark = false) {
                    CompositionLocalProvider(LocalAppGraph provides testAppGraph(), LocalLayoutDirection provides LayoutDirection.Rtl) {
                        StudyCard(
                            plans = listOf(plans[0], plans[1].copy(report = DayReport.DONE), plans[2]),
                            today = true,
                            onOpen = { opened += it.plan.id },
                            onEdit = {},
                            onNew = {},
                            modifier = Modifier.size(420.dp, 360.dp),
                            onReport = { plan, report -> reported += plan.id to report },
                        )
                    }
                }
            }
            onNodeWithText("הלימוד שלי").assertIsDisplayed()
            onNodeWithText("פרקים כג–כז").assertIsDisplayed()
            onNodeWithText("5 פרקים ביום, חוץ משבת ויום טוב · יום 1").assertIsDisplayed()
            onNodeWithText("סימן ביום · סיימת להיום").assertIsDisplayed()
            onNodeWithText("אין לימוד היום").assertIsDisplayed()
            onNodeWithText("פרקים כג–כז").performClick()
            waitForIdle()
            assertEquals(listOf(1L), opened)
            onNodeWithText("אין לימוד היום").performClick()
            waitForIdle()
            assertEquals(listOf(1L, 3L), opened)
            onNodeWithTag("study-new-plan").assertIsDisplayed()
            System.getenv("STUDY_CARD_SHOT")?.let { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(it)) }
            // A day not reported yet, where the days done are reported: its mark is empty, and goes to done
            onNodeWithTag("study-mark-1").performClick()
            waitForIdle()
            assertEquals(listOf<Pair<Long, DayReport?>>(1L to DayReport.DONE), reported)
        }

    @Test
    fun `a day's mark goes round done, partly, not done, and the run, the share and the history show`() =
        runDesktopComposeUiTest(width = 420, height = 360) {
            val reported = mutableListOf<Pair<Long, DayReport?>>()
            val viewed = mutableListOf<Long>()
            val history = listOf(HistoryDay(CalendarDay(start, true, false, 5, 0, 0), null, DayOutcome.DONE))
            var report by mutableStateOf<DayReport?>(null)
            setContent {
                val withStats =
                    plans[0].copy(
                        plan = plans[0].plan.copy(tracking = TrackingMode.FULL),
                        stats = StudyStats(done = 9, missed = 1, currentStreak = 4, bestStreak = 6),
                        history = history,
                        report = report,
                    )
                IntUiTheme(isDark = false) {
                    CompositionLocalProvider(LocalAppGraph provides testAppGraph(), LocalLayoutDirection provides LayoutDirection.Rtl) {
                        StudyCard(
                            plans = listOf(withStats),
                            today = true,
                            onOpen = {},
                            onEdit = {},
                            onNew = {},
                            modifier = Modifier.size(420.dp, 360.dp),
                            onReport = { plan, next ->
                                reported += plan.id to next
                                report = next
                            },
                            onHistory = { viewed += it.id },
                        )
                    }
                }
            }
            onNodeWithText("רצף 4 · עמידה ביעד 90%").assertIsDisplayed()
            repeat(4) {
                onNodeWithTag("study-mark-1").performClick()
                waitForIdle()
            }
            onNodeWithTag("study-history-1").performClick()
            waitForIdle()
            assertEquals(
                listOf<Pair<Long, DayReport?>>(
                    1L to DayReport.DONE,
                    1L to DayReport.PARTIAL,
                    1L to DayReport.NOT_DONE,
                    1L to DayReport.DONE,
                ),
                reported,
            )
            assertEquals(listOf(1L), viewed)
        }

    @Test
    fun `where only the days missed are reported a day starts ticked, and a click makes it partly done`() =
        runDesktopComposeUiTest(width = 420, height = 360) {
            val reported = mutableListOf<Pair<Long, DayReport?>>()
            val mode = TrackingMode.NEGATIVE
            val negative = plans[0].copy(plan = plans[0].plan.copy(tracking = mode, startTracking = mode))
            setContent {
                IntUiTheme(isDark = false) {
                    CompositionLocalProvider(LocalAppGraph provides testAppGraph(), LocalLayoutDirection provides LayoutDirection.Rtl) {
                        StudyCard(
                            plans = listOf(negative),
                            today = true,
                            onOpen = {},
                            onEdit = {},
                            onNew = {},
                            modifier = Modifier.size(420.dp, 360.dp),
                            onReport = { plan, report -> reported += plan.id to report },
                        )
                    }
                }
            }
            onNodeWithTag("study-mark-1").performClick()
            waitForIdle()
            assertEquals(listOf<Pair<Long, DayReport?>>(1L to DayReport.PARTIAL), reported)
        }
}

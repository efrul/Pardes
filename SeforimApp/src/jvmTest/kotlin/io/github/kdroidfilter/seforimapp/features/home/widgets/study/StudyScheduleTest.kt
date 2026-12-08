package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import io.github.kdroidfilter.seforimapp.core.study.DayChange
import io.github.kdroidfilter.seforimapp.core.study.GoalChange
import io.github.kdroidfilter.seforimapp.core.study.PausePeriod
import io.github.kdroidfilter.seforimapp.core.study.PlanBookRef
import io.github.kdroidfilter.seforimapp.core.study.PlanState
import io.github.kdroidfilter.seforimapp.core.study.StudyClock
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.SunTimes
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A plan's days by the goal each had, its pauses and its start put off, its end, and its history. */
class StudyScheduleTest {
    private val first = LocalDate.of(2026, 11, 1)

    private fun plan(
        perDay: Int = 2,
        weekdays: Set<java.time.DayOfWeek> =
            java.time.DayOfWeek.entries
                .toSet(),
        periodDays: Int = 1,
        restart: Boolean = false,
        change: StudyPlan.() -> StudyPlan = { this },
    ) = StudyPlan(
        bookId = 1,
        bookTitle = "משנה",
        level = 1,
        start = emptyList(),
        perDay = perDay,
        startDay = first,
        weekdays = weekdays,
        restart = restart,
        periodDays = periodDays,
    ).change()

    private fun calendar(plan: StudyPlan) = plan.calendar(inIsrael = true)

    private fun units(count: Int) = (1..count).map { StudyUnit(it.toLong(), 1, listOf("פרק $it"), it * 10L) }

    private fun part(
        plan: StudyPlan,
        day: LocalDate,
        count: Int = 100,
    ): DayPart {
        val calendar = calendar(plan)
        val before = day < calendar.firstDay
        val row = calendar.days(day).lastOrNull()
        return dayPartFrom(
            startIndex = 0,
            count = count,
            perDay = calendar.goalOn(day),
            restart = plan.restart,
            unitsBefore = if (before) 0 else row?.unitsBefore ?: 0L,
            day = (row?.partsBefore ?: 0) + 1,
            studyDay = calendar.isStudyDay(day),
            beforeStart = before,
            paused = calendar.pausedOn(day),
        )
    }

    private fun indexes(part: DayPart) = (part as DayPart.Part).indexes

    @Test
    fun `a goal changed from a day leaves the days before it as they were`() {
        val changed = plan(perDay = 5) { copy(startGoal = 2, goalChanges = listOf(GoalChange(first.plusDays(3), 5))) }
        // Days 0..2 at two a day: units 0-1, 2-3, 4-5; from the fourth day five a day, on from unit 6
        assertEquals(listOf(0, 1), indexes(part(changed, first)))
        assertEquals(listOf(4, 5), indexes(part(changed, first.plusDays(2))))
        assertEquals(listOf(6, 7, 8, 9, 10), indexes(part(changed, first.plusDays(3))))
        assertEquals(listOf(11, 12, 13, 14, 15), indexes(part(changed, first.plusDays(4))))
        // The same plan reckoned by its present goal alone would have put the third day at unit 10
        assertFalse(indexes(part(changed, first.plusDays(2))) == listOf(10, 11, 12, 13, 14))
    }

    @Test
    fun `a pause does not move the plan on and the days after it go on from where it stopped`() {
        val paused = plan(perDay = 1) { copy(pauses = listOf(PausePeriod(first.plusDays(2), first.plusDays(5)))) }
        assertEquals(listOf(1), indexes(part(paused, first.plusDays(1))))
        assertEquals(DayPart.Paused, part(paused, first.plusDays(2)))
        assertEquals(DayPart.Paused, part(paused, first.plusDays(4)))
        assertEquals(listOf(2), indexes(part(paused, first.plusDays(5))))
        assertEquals(listOf(3), indexes(part(paused, first.plusDays(6))))
        assertEquals(PlanState.ACTIVE, paused.state)
        assertEquals(PlanState.PAUSED, paused.copy(pauses = listOf(PausePeriod(first))).state)
    }

    @Test
    fun `a plan that was ended has no study days after the day it ended on`() {
        val ended = plan(perDay = 1) { copy(finished = first.plusDays(2)) }
        assertTrue(calendar(ended).isStudyDay(first.plusDays(2)))
        assertFalse(calendar(ended).isStudyDay(first.plusDays(3)))
        assertEquals(PlanState.FINISHED, ended.state)
    }

    @Test
    fun `a start put off by a day moves the first day and nothing else`() {
        val put = plan(perDay = 3) { copy(postponedDays = 1) }
        assertEquals(first.plusDays(1), put.firstDay)
        assertEquals(DayPart.NotYet, part(put, first))
        assertEquals(listOf(0, 1, 2), indexes(part(put, first.plusDays(1))))
        assertEquals(listOf(3, 4, 5), indexes(part(put, first.plusDays(2))))
        // Its weekdays are the plan's own, as they were
        assertEquals(plan().weekdays, put.weekdays)
    }

    @Test
    fun `the start can be put off once, before it has begun`() {
        val before = LocalDateTime.of(2026, 10, 31, 12, 0)
        val first = LocalDateTime.of(2026, 11, 1, 9, 0)
        assertTrue(canPostpone(plan(), before, inIsrael = true))
        assertFalse(canPostpone(plan { copy(postponedDays = 1) }, before, inIsrael = true))
        assertFalse(canPostpone(plan(), LocalDateTime.of(2026, 11, 2, 0, 0), inIsrael = true))
        // On the first day, before the minute it starts at, it has not begun
        assertTrue(canPostpone(plan { copy(startMinute = 18 * 60) }, first, inIsrael = true))
        assertFalse(canPostpone(plan { copy(startMinute = 8 * 60) }, first, inIsrael = true))
    }

    @Test
    fun `a plan stops at the end of the content chosen and does not go on to another`() {
        val all = units(10)
        val (cut, from) = planRange(all, start = listOf("פרק 3"), end = listOf("פרק 6"))
        assertEquals(listOf("פרק 3", "פרק 4", "פרק 5", "פרק 6"), cut.map { it.headings.single() })
        assertEquals(0, from)
        // Three a day: 3-5, 6 then nothing, then done: the plan does not slide on into פרק 7
        val plan = plan(perDay = 3, restart = false)
        val calendar = calendar(plan)

        fun partOn(offset: Long) =
            calendar.days(first.plusDays(offset)).last().let {
                dayPartFrom(from, cut.size, it.goal, plan.restart, it.unitsBefore, it.partsBefore + 1, studyDay = true)
            }
        assertEquals(listOf(0, 1, 2), indexes(partOn(0)))
        assertEquals(listOf(3), indexes(partOn(1)))
        assertEquals(DayPart.Finished, partOn(2))
        assertEquals(DayPart.Finished, partOn(30))
    }

    @Test
    fun `a plan without an end goes on to the content's end, as it did`() {
        val all = units(10)
        val (cut, from) = planRange(all, start = listOf("פרק 4"), end = emptyList())
        assertEquals(10, cut.size)
        assertEquals(3, from)
        // An end before the start, or one the content no longer has, is the content's end
        assertEquals(6, planRange(all, listOf("פרק 5"), listOf("פרק 2")).first.size)
        assertEquals(6, planRange(all, listOf("פרק 5"), listOf("פרק 99")).first.size)
    }

    @Test
    fun `a range that restarts goes round inside itself`() {
        val (cut, from) = planRange(units(10), start = listOf("פרק 3"), end = listOf("פרק 4"))
        val plan = plan(perDay = 1, restart = true)
        val calendar = calendar(plan)
        val indexes =
            (0L..3L)
                .map { offset ->
                    calendar.days(first.plusDays(offset)).last().let {
                        dayPartFrom(from, cut.size, it.goal, plan.restart, it.unitsBefore, it.partsBefore + 1, studyDay = true)
                    }
                }.map { (it as DayPart.Part).indexes.single() }
        assertEquals(listOf(0, 1, 0, 1), indexes)
    }

    @Test
    fun `a part of several days counts once for each period and a pause at its start skips it`() {
        // A week from Sunday: 2026-11-01 is a Sunday; three units a week
        val weekly = plan(perDay = 3, periodDays = 7)
        assertEquals(listOf(0, 1, 2), indexes(part(weekly, first.plusDays(3))))
        assertEquals(listOf(3, 4, 5), indexes(part(weekly, first.plusDays(7))))
        val skipped = weekly.copy(pauses = listOf(PausePeriod(first.plusDays(7), first.plusDays(14))))
        assertEquals(DayPart.Paused, part(skipped, first.plusDays(9)))
        assertEquals(listOf(3, 4, 5), indexes(part(skipped, first.plusDays(14))))
    }

    // A sun that sets at 16:40 and whose light comes at 05:10, every day
    private val sun =
        object : SunTimes {
            override fun sunset(date: LocalDate): LocalDateTime = date.atTime(16, 40)

            override fun dawn(date: LocalDate): LocalDateTime = date.atTime(5, 10)
        }

    @Test
    fun `a plan whose day changes at sunset has begun from the sunset before its first day`() {
        val plan = plan()
        val clock = StudyClock(DayChange.SUNSET, sun)
        val evening = first.minusDays(1).atTime(17, 0)
        assertTrue(plan.calendar(true, clock).startedBy(evening))
        assertFalse(plan.calendar(true).startedBy(evening))
        assertFalse(plan.calendar(true, clock).startedBy(first.minusDays(1).atTime(16, 39)))
    }

    @Test
    fun `a plan whose day changes at first light has not begun before it, the night before counting for the day before`() {
        val plan = plan()
        val clock = StudyClock(DayChange.DAWN, sun)
        assertFalse(plan.calendar(true, clock).startedBy(first.atTime(4, 0)))
        assertTrue(plan.calendar(true, clock).startedBy(first.atTime(5, 10)))
        assertEquals(first.minusDays(1), clock.dayAt(first.atTime(4, 0)))
    }

    @Test
    fun `a minute to start at holds on a day that begins earlier, and later it makes no difference`() {
        val plan = plan { copy(startMinute = 6 * 60 + 30) }
        val sunset = StudyClock(DayChange.SUNSET, sun)
        assertFalse(plan.calendar(true, sunset).startedBy(first.minusDays(1).atTime(18, 0)))
        assertFalse(plan.calendar(true, sunset).startedBy(first.atTime(6, 29)))
        assertTrue(plan.calendar(true, sunset).startedBy(first.atTime(6, 30)))
        // First light at 5:10 comes before 6:30: the minute decides
        assertFalse(plan.calendar(true, StudyClock(DayChange.DAWN, sun)).startedBy(first.atTime(6, 0)))
    }

    @Test
    fun `the old reckoning is what a plan with no changes gives`() {
        val plain = plan(perDay = 3)
        (0L..40L).forEach { offset ->
            val day = first.plusDays(offset)
            val old = dayPart(startIndex = 0, count = 100, perDay = 3, restart = false, daysBefore = offset.toInt(), studyDay = true)
            assertEquals(old, part(plain, day), "day $offset")
        }
    }

    @Test
    fun `a unit the user defines is so many lines with a name of the user's, the last one the rest`() {
        val chunk = ChunkUnit(20, "חצי עמוד")
        assertEquals(chunk, chunkOf(chunk.key))
        assertEquals(null, chunkOf("פרק"))
        assertEquals(null, chunkOf("#0#x"))
        assertEquals(ChunkUnit(5, "יחידה"), chunkOf("#5#"))
        val units = chunkUnits(totalLines = 45, chunk = chunk)
        assertEquals(listOf("חצי עמוד 1", "חצי עמוד 2", "חצי עמוד 3"), units.map { it.headings.single() })
        assertEquals(listOf(0 to 19, 20 to 39, 40 to 44), units.map { it.firstLine!! to it.lastLine!! })
        assertEquals(emptyList(), chunkUnits(0, chunk))
        // A plan by them studies them as any other: two a day from the second
        val (cut, from) = planRange(units, start = listOf("חצי עמוד 2"), end = emptyList())
        assertEquals(1, from)
        assertEquals(3, cut.size)
    }

    @Test
    fun `a category's books are its base books before the user changes any, and all of them when it has none`() {
        fun book(
            id: Long,
            title: String,
            base: Boolean,
        ) = Book(id = id, categoryId = 1, sourceId = 1, title = title, isBaseBook = base)
        val books = listOf(book(1, "שבת", true), book(2, "רש״י על שבת", false), book(3, "עירובין", true))
        // Not the commentaries: choosing a category does not bring them along
        assertEquals(setOf(1L, 3L), initialBooks(books, emptyList(), legacy = false, baseBooksOnly = false))
        val none = books.map { it.copy(isBaseBook = false) }
        assertEquals(setOf(1L, 2L, 3L), initialBooks(none, emptyList(), legacy = false, baseBooksOnly = false))
        // A plan of before keeps what it studied: the whole category, or its base books
        assertEquals(setOf(1L, 2L, 3L), initialBooks(books, emptyList(), legacy = true, baseBooksOnly = false))
        assertEquals(setOf(1L, 3L), initialBooks(books, emptyList(), legacy = true, baseBooksOnly = true))
        // A plan with books chosen keeps them, found by id while the title is the same, else by title
        assertEquals(setOf(2L), initialBooks(books, listOf(PlanBookRef(2, "רש״י על שבת")), legacy = false, baseBooksOnly = false))
        assertEquals(setOf(3L), initialBooks(books, listOf(PlanBookRef(99, "עירובין")), legacy = false, baseBooksOnly = false))
        // Of two books of the same title, the one chosen
        val twice = books + book(4, "שבת", false)
        assertEquals(setOf(4L), initialBooks(twice, listOf(PlanBookRef(4, "שבת")), legacy = false, baseBooksOnly = false))
    }
}

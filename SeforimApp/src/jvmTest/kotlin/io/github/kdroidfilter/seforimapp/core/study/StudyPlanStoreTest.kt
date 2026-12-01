package io.github.kdroidfilter.seforimapp.core.study

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.kdroidfilter.seforimapp.db.UserSettingsDb
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The study plans and their marks, kept in the user DB. */
class StudyPlanStoreTest {
    private val db = UserSettingsDb(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also(UserSettingsDb.Schema::create))

    // The day the store takes for today: a plan's goal changed from then on, after the plan began
    private var now = LocalDate.of(2026, 11, 20)
    private val store = StudyPlanStore(db) { now }

    private val tehillim =
        StudyPlan(
            bookId = 28,
            bookTitle = "תהילים",
            categoryPath = listOf("תנ״ך", "כתובים"),
            level = 1,
            start = listOf("פרק כג"),
            perDay = 5,
            startDay = LocalDate.of(2026, 11, 12),
            weekdays = DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY,
            restart = true,
        )

    @Test
    fun `a plan is kept with every field, a new one last, and changed in place`() =
        runBlocking {
            val first = store.save(tehillim)
            val second = store.save(tehillim.copy(bookId = 3243, bookTitle = "משנה ברורה", start = listOf("סימן קכח"), restart = false))
            assertEquals(
                listOf(
                    tehillim.copy(id = first),
                    tehillim.copy(id = second, bookId = 3243, bookTitle = "משנה ברורה", start = listOf("סימן קכח"), restart = false),
                ),
                store.plans(),
            )

            // The plan began on the 12th: its goal changed on the 20th holds from then, the first one stays what it was
            store.save(tehillim.copy(id = first, perDay = 3, weekdays = setOf(DayOfWeek.SUNDAY)))
            assertEquals(
                tehillim.copy(
                    id = first,
                    perDay = 3,
                    weekdays = setOf(DayOfWeek.SUNDAY),
                    startGoal = 5,
                    goalChanges = listOf(GoalChange(now, 3)),
                ),
                store.plans().first(),
            )
        }

    @Test
    fun `a day's part is marked done and unmarked, and a plan deleted takes its marks along`() =
        runBlocking {
            val id = store.save(tehillim)
            val other = store.save(tehillim.copy(bookTitle = "משלי"))
            val today = LocalDate.of(2026, 11, 12)
            store.setDone(id, today, true)
            store.setDone(other, today.plusDays(1), true)
            assertEquals(setOf(id), store.doneOn(today))
            store.setDone(id, today, false)
            assertEquals(emptySet(), store.doneOn(today))

            store.delete(other)
            assertEquals(listOf(id), store.plans().map { it.id })
            assertEquals(emptySet(), store.doneOn(today.plusDays(1)))
        }

    @Test
    fun `the weekdays go into one number and back`() {
        val days = setOf(DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
        assertEquals(0b1001001L, days.toMask())
        assertEquals(days, weekdaysOf(days.toMask()))
        assertEquals(DayOfWeek.entries.toSet(), weekdaysOf(DayOfWeek.entries.toSet().toMask()))
    }

    @Test
    fun `a category's plan keeps its category, its base books alone, unit and days, and a book's plain plan keeps none`() =
        runBlocking {
            val mishnah =
                tehillim.copy(
                    bookId = 0,
                    bookTitle = "סדר מועד",
                    categoryPath = listOf("משנה", "סדר מועד"),
                    start = listOf("שבת", "פרק א"),
                    category = 77,
                    baseBooksOnly = true,
                    unitName = "פרק",
                    periodDays = 7,
                )
            val id = store.save(mishnah)
            val plain = store.save(tehillim)
            assertEquals(listOf(mishnah.copy(id = id), tehillim.copy(id = plain)), store.plans())
            val plainAgain = mishnah.copy(id = id, category = 0, baseBooksOnly = false, unitName = "", periodDays = 1)
            store.save(plainAgain)
            assertEquals(plainAgain, store.plans().first())
        }

    @Test
    fun `a part for several days is marked on its first day`() =
        runBlocking {
            val id = store.save(tehillim.copy(periodDays = 7))
            val sunday = LocalDate.of(2026, 11, 22)
            store.setDone(id, sunday, true)
            assertEquals(true, store.isDone(id, sunday))
            assertEquals(false, store.isDone(id, sunday.plusDays(1)))
            store.delete(id)
            assertEquals(false, store.isDone(id, sunday))
        }

    @Test
    fun `a day has one report, which a new one replaces, and a report taken back leaves none`() =
        runBlocking {
            val id = store.save(tehillim)
            val day = LocalDate.of(2026, 11, 15)
            store.setReport(id, day, DayReport.PARTIAL)
            assertEquals(DayReport.PARTIAL, store.reportOn(id, day))
            store.setReport(id, day, DayReport.DONE)
            store.setReport(id, day, DayReport.DONE)
            assertEquals(mapOf(day to DayReport.DONE), store.reportsOf(id))
            assertEquals(mapOf(id to DayReport.DONE), store.reportsOn(day))
            store.setReport(id, day, DayReport.NOT_DONE)
            assertEquals(emptySet(), store.doneOn(day))
            assertEquals(DayReport.NOT_DONE, store.reportsOf(id)[day])
            store.setReport(id, day, null)
            assertEquals(emptyMap(), store.reportsOf(id))
        }

    @Test
    fun `the marks of before the reports are days done, and a report of the day replaces its mark`() =
        runBlocking {
            val id = store.save(tehillim)
            val marked = LocalDate.of(2026, 11, 13)
            val other = LocalDate.of(2026, 11, 14)
            db.studyPlansQueries.markDone(id, marked.toEpochDay())
            db.studyPlansQueries.markDone(id, other.toEpochDay())
            assertEquals(true, store.isDone(id, marked))
            assertEquals(setOf(id), store.doneOn(other))
            store.setReport(id, other, DayReport.PARTIAL)
            assertEquals(mapOf(marked to DayReport.DONE, other to DayReport.PARTIAL), store.reportsOf(id))
            // Taken back with the old call too
            store.setDone(id, marked, false)
            assertEquals(mapOf(other to DayReport.PARTIAL), store.reportsOf(id))
        }

    @Test
    fun `a plan's name, description, tracking, end, start minute and books are kept, and a plain plan keeps no more`() =
        runBlocking {
            val full =
                tehillim.copy(
                    name = "תהילים בבוקר",
                    description = "אחרי התפילה",
                    // A new plan's first mode is its mode
                    tracking = TrackingMode.FULL,
                    startTracking = TrackingMode.FULL,
                    end = listOf("פרק קיט"),
                    startMinute = 6 * 60 + 30,
                    books = listOf(PlanBookRef(5, "שבת"), PlanBookRef(6, "עירובין")),
                )
            val id = store.save(full)
            assertEquals(full.copy(id = id), store.plans().single())
            assertEquals(
                1,
                db.studyPlansQueries
                    .selectMeta()
                    .executeAsList()
                    .size,
            )
            store.save(
                full.copy(
                    id = id,
                    name = "",
                    description = "",
                    tracking = TrackingMode.POSITIVE,
                    end = emptyList(),
                    startMinute = 0,
                    books = emptyList(),
                ),
                // Before the plan's first day: its mode is replaced, not changed from a day on
                day = tehillim.startDay.minusDays(1),
            )
            assertEquals(tehillim.copy(id = id), store.plans().single())
            assertEquals(
                0,
                db.studyPlansQueries
                    .selectMeta()
                    .executeAsList()
                    .size,
            )
            assertEquals(
                0,
                db.studyPlansQueries
                    .selectBooks()
                    .executeAsList()
                    .size,
            )
        }

    @Test
    fun `a goal changed once the plan began is a change from today and the goal it began with stays`() =
        runBlocking {
            val id = store.save(tehillim)
            store.save(tehillim.copy(id = id, perDay = 8))
            now = now.plusDays(10)
            store.save(tehillim.copy(id = id, perDay = 2))
            val plan = store.plans().single()
            assertEquals(2, plan.perDay)
            assertEquals(5, plan.startGoal)
            assertEquals(listOf(GoalChange(now.minusDays(10), 8), GoalChange(now, 2)), plan.goalChanges)
            // Saved again with the same goal, nothing is added
            store.save(plan)
            assertEquals(
                2,
                store
                    .plans()
                    .single()
                    .goalChanges.size,
            )
        }

    @Test
    fun `a goal changed before the plan began is the goal it begins with`() =
        runBlocking {
            val id = store.save(tehillim.copy(startDay = now.plusDays(3)))
            store.save(tehillim.copy(id = id, startDay = now.plusDays(3), perDay = 9))
            val plan = store.plans().single()
            assertEquals(9, plan.perDay)
            assertEquals(9, plan.startGoal)
            assertEquals(emptyList(), plan.goalChanges)
        }

    @Test
    fun `a plan is paused from a day and taken up again, a pause of one day leaving no trace`() =
        runBlocking {
            val id = store.save(tehillim)
            val from = LocalDate.of(2026, 11, 16)
            store.pause(id, from)
            store.pause(id, from.plusDays(1))
            assertEquals(listOf(PausePeriod(from)), store.plans().single().pauses)
            assertEquals(PlanState.PAUSED, store.plans().single().state)
            store.resume(id, from.plusDays(3))
            assertEquals(listOf(PausePeriod(from, from.plusDays(3))), store.plans().single().pauses)
            assertEquals(PlanState.ACTIVE, store.plans().single().state)
            store.pause(id, from.plusDays(5))
            store.resume(id, from.plusDays(5))
            assertEquals(
                1,
                store
                    .plans()
                    .single()
                    .pauses.size,
            )
        }

    @Test
    fun `a plan ended is taken up again, and its start is put off once`() =
        runBlocking {
            val id = store.save(tehillim)
            store.finish(id, now)
            assertEquals(PlanState.FINISHED, store.plans().single().state)
            assertEquals(now, store.plans().single().finished)
            store.finish(id, null)
            assertEquals(PlanState.ACTIVE, store.plans().single().state)
            assertEquals(
                0,
                db.studyPlansQueries
                    .selectMeta()
                    .executeAsList()
                    .size,
            )
            assertEquals(true, store.postpone(id))
            assertEquals(false, store.postpone(id))
            assertEquals(tehillim.startDay.plusDays(1), store.plans().single().firstDay)
            // Saving the plan again does not take the postponement back
            store.save(store.plans().single())
            assertEquals(1, store.plans().single().postponedDays)
        }

    @Test
    fun `a plan deleted takes everything it holds along`() =
        runBlocking {
            val id = store.save(tehillim.copy(name = "א", books = listOf(PlanBookRef(1, "שבת"))))
            val kept = store.save(tehillim.copy(bookTitle = "משלי"))
            store.setReport(id, now, DayReport.PARTIAL)
            store.pause(id, now)
            store.save(tehillim.copy(id = id, name = "א", books = listOf(PlanBookRef(1, "שבת")), perDay = 1))
            store.delete(id)
            val queries = db.studyPlansQueries
            assertEquals(listOf(kept), store.plans().map { it.id })
            assertEquals(0, queries.selectMeta().executeAsList().size + queries.selectGoals().executeAsList().size)
            assertEquals(0, queries.selectPauses().executeAsList().size + queries.selectBooks().executeAsList().size)
            assertEquals(emptyMap(), store.reportsOf(id))
        }

    @Test
    fun `a tracking mode changed once the plan began is a change from today and the mode it began with stays`() =
        runBlocking {
            val id = store.save(tehillim)
            store.save(tehillim.copy(id = id, tracking = TrackingMode.NEGATIVE))
            val plan = store.plans().single()
            assertEquals(TrackingMode.NEGATIVE, plan.tracking)
            assertEquals(TrackingMode.POSITIVE, plan.startTracking)
            assertEquals(listOf(TrackingChange(now, TrackingMode.NEGATIVE)), plan.trackingChanges)
            assertEquals(TrackingMode.POSITIVE, plan.trackingOn(now.minusDays(1)))

            // Changed again the same day, it replaces that change; back to the mode before it, it leaves none
            store.save(plan.copy(tracking = TrackingMode.FULL))
            assertEquals(listOf(TrackingChange(now, TrackingMode.FULL)), store.plans().single().trackingChanges)
            store.save(store.plans().single().copy(tracking = TrackingMode.POSITIVE))
            val back = store.plans().single()
            assertEquals(emptyList(), back.trackingChanges)
            assertEquals(TrackingMode.POSITIVE, back.tracking)
        }

    @Test
    fun `a tracking mode changed before the plan began is the mode it begins with`() =
        runBlocking {
            val id = store.save(tehillim.copy(startDay = now.plusDays(3)))
            store.save(tehillim.copy(id = id, startDay = now.plusDays(3), tracking = TrackingMode.FULL))
            val plan = store.plans().single()
            assertEquals(TrackingMode.FULL, plan.startTracking)
            assertEquals(emptyList(), plan.trackingChanges)
        }

    @Test
    fun `many days are reported at once, and the reports taken back at once`() =
        runBlocking {
            val id = store.save(tehillim)
            val days = (1L..4L).map { now.minusDays(it) }
            store.setReports(id, days, DayReport.PARTIAL)
            assertEquals(days.associateWith { DayReport.PARTIAL }, store.reportsOf(id))
            store.setReports(id, days.take(2), DayReport.DONE)
            assertEquals(2, store.reportsOf(id).count { it.value == DayReport.DONE })
            store.setReports(id, days, null)
            assertEquals(emptyMap(), store.reportsOf(id))
        }

    @Test
    fun `a day is paused alone, in the middle of a longer pause too, and taken out again`() =
        runBlocking {
            val id = store.save(tehillim)
            val day = now.minusDays(5)
            store.setDaysPaused(id, listOf(day, day.plusDays(1)), true)
            assertEquals(listOf(PausePeriod(day, day.plusDays(2))), store.plans().single().pauses)
            store.setDaysPaused(id, listOf(day), false)
            assertEquals(listOf(PausePeriod(day.plusDays(1), day.plusDays(2))), store.plans().single().pauses)
            // A pause from today on, open, is left open; one day of the past in it is taken out
            store.pause(id, now)
            store.setDaysPaused(id, listOf(now.plusDays(2)), false)
            assertEquals(
                listOf(
                    PausePeriod(day.plusDays(1), day.plusDays(2)),
                    PausePeriod(now, now.plusDays(2)),
                    PausePeriod(now.plusDays(3), null),
                ),
                store.plans().single().pauses,
            )
        }

    @Test
    fun `a plan's day changes at midnight unless it asks for sunset or first light, and keeps what it asked for`() =
        runBlocking {
            val id = store.save(tehillim)
            assertEquals(DayChange.MIDNIGHT, store.plans().single().dayChange)
            store.save(tehillim.copy(id = id, dayChange = DayChange.SUNSET))
            assertEquals(DayChange.SUNSET, store.plans().single().dayChange)
            store.save(tehillim.copy(id = id, dayChange = DayChange.DAWN))
            assertEquals(DayChange.DAWN, store.plans().single().dayChange)
            store.save(tehillim.copy(id = id))
            assertEquals(DayChange.MIDNIGHT, store.plans().single().dayChange)
        }

    @Test
    fun `a goal changed holds from the plan's own day when it is given, else from the store's today`() =
        runBlocking {
            val id = store.save(tehillim)
            val evening = now.plusDays(1)
            store.save(tehillim.copy(id = id, perDay = 3), day = evening)
            assertEquals(listOf(GoalChange(evening, 3)), store.plans().single().goalChanges)
            store.save(tehillim.copy(id = id, perDay = 4), day = evening.plusDays(1))
            assertEquals(listOf(GoalChange(evening, 3), GoalChange(evening.plusDays(1), 4)), store.plans().single().goalChanges)
            // With no day given it is the store's today
            store.save(tehillim.copy(id = id, perDay = 6))
            assertEquals(
                GoalChange(now, 6),
                store
                    .plans()
                    .single()
                    .goalChanges
                    .first(),
            )
        }

    @Test
    fun `an evolving plan is kept as such, and a plan with a goal stays one`() =
        runBlocking {
            val id = store.save(tehillim)
            assertEquals(false, store.plans().single().evolving)
            store.save(tehillim.copy(id = id, evolving = true))
            assertEquals(true, store.plans().single().evolving)
            store.save(tehillim.copy(id = id))
            assertEquals(false, store.plans().single().evolving)
        }

    @Test
    fun `where a plan stopped is marked for the day, the day reported done, and taken back`() =
        runBlocking {
            val id = store.save(tehillim.copy(evolving = true))
            val day = now.minusDays(1)
            store.setStop(id, day, 6)
            assertEquals(mapOf(day to 6), store.stopsOf(id))
            assertEquals(DayReport.DONE, store.reportsOf(id)[day])
            // Marked again the same day, it replaces the mark; the day stays done
            store.setStop(id, day, 9)
            assertEquals(mapOf(day to 9), store.stopsOf(id))
            store.setStop(id, day, null)
            assertEquals(emptyMap(), store.stopsOf(id))
            assertEquals(DayReport.DONE, store.reportsOf(id)[day])
        }

    @Test
    fun `a day reported partly stays so when a stop is marked, one reported as not done becomes done`() =
        runBlocking {
            val id = store.save(tehillim.copy(evolving = true))
            val partly = now.minusDays(2)
            val missed = now.minusDays(3)
            store.setReport(id, partly, DayReport.PARTIAL)
            store.setReport(id, missed, DayReport.NOT_DONE)
            store.setStop(id, partly, 3)
            store.setStop(id, missed, 2)
            assertEquals(DayReport.PARTIAL, store.reportsOf(id)[partly])
            assertEquals(DayReport.DONE, store.reportsOf(id)[missed])
        }

    @Test
    fun `a plan deleted takes its stops and its evolving mark with it`() =
        runBlocking {
            val id = store.save(tehillim.copy(evolving = true))
            store.setStop(id, now, 4)
            store.delete(id)
            assertEquals(emptyMap(), store.stopsOf(id))
            val again = store.save(tehillim)
            assertEquals(false, store.plans().single { it.id == again }.evolving)
        }

    @Test
    fun `a note is written on a day, replaced, and taken away by a blank one, and goes with the plan`() =
        runBlocking {
            val id = store.save(tehillim)
            val day = now.minusDays(2)
            store.setNote(id, day, "  למדתי עם חברותא  ")
            assertEquals(mapOf(day to "למדתי עם חברותא"), store.notesOf(id))
            store.setNote(id, day, "דילגתי על פרק כה")
            assertEquals(mapOf(day to "דילגתי על פרק כה"), store.notesOf(id))
            store.setNote(id, now, "הערה")
            store.setNote(id, day, "   ")
            assertEquals(mapOf(now to "הערה"), store.notesOf(id))
            store.delete(id)
            assertEquals(emptyMap(), store.notesOf(id))
        }
}

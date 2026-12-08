package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.study.GoalChange
import io.github.kdroidfilter.seforimapp.core.study.PlanBookRef
import io.github.kdroidfilter.seforimapp.core.study.StudyClock
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import java.time.DayOfWeek
import java.time.LocalDateTime

// Pardes (request 19 of docs/DESKTOP_STAGE2.md): the study plan editor's fields and the day's part they give,
// kept apart from its window (StudyPlanEditor.kt), which Pardes for Android cannot compile, so that it compiles
// this file as it is.

/** The editor's fields as the user sets them, from [plan]'s; the book is read when the editor opens. */
@Stable
internal class PlanFields(
    plan: StudyPlan,
) {
    var book by mutableStateOf<Book?>(null)
    var bookLoaded by mutableStateOf(plan.id == 0L)

    // Pardes: a whole category studied, its unit by its name, and a part for several days (request 64 of stage 3)
    var byCategory by mutableStateOf(plan.category != 0L)
    var category by mutableStateOf<Category?>(null)
    var baseBooksOnly by mutableStateOf(plan.baseBooksOnly)
    var unitName by mutableStateOf(plan.unitName)
    var periodDays by mutableIntStateOf(plan.periodDays)
    var level by mutableIntStateOf(plan.level)
    var start by mutableStateOf(plan.start)
    val perDayField = TextFieldState(plan.perDay.toString())
    var perDay by mutableIntStateOf(plan.perDay)
    var startDay by mutableStateOf(plan.startDay)
    var weekdays by mutableStateOf(plan.weekdays)
    var restart by mutableStateOf(plan.restart)

    // Pardes (the daily portion's upgrade): the name, the books chosen, the end, how days are reported, a unit of the user's
    val extras = PlanExtras(plan)

    /** Another book, or another depth: the start goes back to its first unit. */
    fun pickBook(picked: Book) {
        book = picked
        byCategory = false
        unitName = ""
        start = emptyList()
        extras.end = emptyList()
    }

    fun pickLevel(picked: Int) {
        level = picked
        unitName = ""
        start = emptyList()
        extras.custom = false
        extras.end = emptyList()
    }

    /** A whole category, or its base books alone ([only]), found as a book is: the start goes back to its first unit. */
    fun pickCategory(
        picked: Category,
        only: Boolean,
    ) {
        category = picked
        baseBooksOnly = only
        byCategory = true
        unitName = ""
        start = emptyList()
        // Its books are read again and chosen as a category's are: its base books, not its commentaries
        extras.chosen = null
        extras.end = emptyList()
    }

    /** A unit by its name: a category's, or a book's daf. */
    fun pickUnit(picked: String) {
        unitName = picked
        start = emptyList()
    }

    /** [day] chosen or not, while some day stays chosen: a plan is learnt on some day. */
    fun toggle(day: DayOfWeek) {
        val next = if (day in weekdays) weekdays - day else weekdays + day
        if (next.isNotEmpty()) weekdays = next
    }

    /** Reads [plan]'s category or book from the library, the editor's fields set to them. */
    suspend fun load(
        plan: StudyPlan,
        repository: SeforimRepository,
    ) {
        if (plan.id != 0L && plan.category != 0L) {
            category = runSuspendCatching { repository.categoryOf(plan) }.getOrNull()
        } else if (plan.id != 0L) {
            book = runSuspendCatching { repository.bookOf(plan) }.getOrNull()
        }
        bookLoaded = true
    }

    /** The units' names a plan can be studied by: a category's [books]' ones, or a book's depths ([levels]) and a daf. */
    fun unitNames(
        books: List<PlanBook>,
        levels: List<StudyLevel>,
    ): List<UnitName> = if (byCategory) categoryUnitNames(books) else bookUnitNames(levels)

    /** A category's unit among [names]: the one chosen while its books have it, else their first; none for a book. */
    fun shownName(names: List<UnitName>): UnitName? =
        if (byCategory) names.firstOrNull { it.one == unitName } ?: names.firstOrNull() else null

    /** The units studied: a category's [books] by [shownName], or a book's [entries] by [shownLevel] or its unit's name. */
    fun units(
        books: List<PlanBook>,
        shownName: UnitName?,
        entries: List<TocEntry>,
        shownLevel: StudyLevel?,
    ): List<StudyUnit> =
        if (byCategory) {
            shownName?.let { categoryUnits(books, it.one) }.orEmpty()
        } else {
            // A unit of the user's: so many lines of the book, whatever its contents
            val chunk = chunkOf(unitName)
            if (chunk != null) {
                book?.let { chunkUnits(it.totalLines, chunk) }.orEmpty()
            } else {
                shownLevel?.let { bookUnits(entries, it.level, unitName) }.orEmpty()
            }
        }

    /** Whether the plan can be saved: its category or its book chosen, with [units] to study. */
    fun canSave(units: List<StudyUnit>): Boolean = (if (byCategory) category != null else book != null) && units.isNotEmpty()

    /** Follows the field of how many a day: a whole number from 1 to 999 is taken, anything else keeps the last. */
    suspend fun readPerDay() {
        snapshotFlow { perDayField.text.toString() }.collect { text ->
            text
                .trim()
                .toIntOrNull()
                ?.takeIf { it in 1..999 }
                ?.let { perDay = it }
        }
    }

    /** [plan] with these fields: the book [chosen], under [path], studied by [level] from [start]. */
    fun planFrom(
        plan: StudyPlan,
        chosen: Book,
        path: List<String>,
        level: Int,
        start: List<String>,
    ): StudyPlan =
        extras.applyTo(
            plan.copy(
                bookId = chosen.id,
                bookTitle = chosen.title,
                categoryPath = path,
                level = level,
                start = start,
                perDay = perDay,
                startDay = startDay,
                weekdays = weekdays,
                restart = restart,
                category = 0,
                baseBooksOnly = false,
                unitName = unitName,
                periodDays = periodDays,
            ),
            emptyList(),
        )

    /**
     * [plan] with these fields: the category [chosen], its [path] its own, studied by the unit [unit] from [start], in the
     * [books] the user chose (its base books alone no longer means anything once they are kept).
     */
    fun planOf(
        plan: StudyPlan,
        chosen: Category,
        path: List<String>,
        unit: String,
        start: List<String>,
        books: List<PlanBookRef>,
    ): StudyPlan =
        extras.applyTo(
            plan.copy(
                bookId = 0,
                bookTitle = chosen.title,
                categoryPath = path,
                level = 0,
                start = start,
                perDay = perDay,
                startDay = startDay,
                weekdays = weekdays,
                restart = restart,
                category = chosen.id,
                baseBooksOnly = books.isEmpty() && baseBooksOnly,
                unitName = unit,
                periodDays = periodDays,
            ),
            books,
        )
}

/**
 * The day's part the fields give today, as the card will show it, with the units it is of (cut to where the plan starts and
 * ends); null while the book has no units. A goal changed once the plan has begun holds from today, as the store keeps it.
 * Today is the plan's own day at [now] by its [clock] (the editor's Home gives both, StudyDay.kt).
 */
@Composable
internal fun rememberPreview(
    fields: PlanFields,
    plan: StudyPlan,
    units: List<StudyUnit>,
    inIsrael: Boolean,
    now: LocalDateTime,
    clock: StudyClock,
): Pair<DayPart, List<StudyUnit>>? =
    remember(
        units,
        plan,
        fields.start,
        fields.extras.end,
        fields.perDay,
        fields.startDay,
        fields.weekdays,
        fields.restart,
        fields.periodDays,
        inIsrael,
        clock.change,
    ) {
        if (units.isEmpty()) {
            null
        } else {
            val (range, from) = planRange(units, fields.start, fields.extras.end)
            val today = clock.dayAt(now)
            val began = plan.id != 0L && today >= plan.firstDay
            val draft =
                plan.copy(
                    startDay = fields.startDay,
                    weekdays = fields.weekdays,
                    restart = fields.restart,
                    periodDays = fields.periodDays,
                    perDay = fields.perDay,
                    startGoal = if (began) plan.startGoal else fields.perDay,
                    goalChanges =
                        plan.goalChanges + listOfNotNull(GoalChange(today, fields.perDay).takeIf { began && fields.perDay != plan.perDay }),
                )
            val calendar = draft.calendar(inIsrael, clock)
            val row = calendar.days(today).lastOrNull()
            val before = today < calendar.firstDay || today == calendar.firstDay && !calendar.startedBy(now)
            val part =
                dayPartFrom(
                    startIndex = from,
                    count = range.size,
                    perDay = calendar.goalOn(today),
                    restart = fields.restart,
                    unitsBefore = row?.unitsBefore ?: 0L,
                    day = (row?.partsBefore ?: 0) + 1,
                    studyDay = row?.studyDay == true,
                    beforeStart = before,
                    paused = row?.paused == true,
                )
            part to range
        }
    }

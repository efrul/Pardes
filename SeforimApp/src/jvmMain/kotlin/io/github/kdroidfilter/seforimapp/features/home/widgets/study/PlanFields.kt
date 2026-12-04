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
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import java.time.DayOfWeek
import java.time.LocalDate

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

    /** Another book, or another depth: the start goes back to its first unit. */
    fun pickBook(picked: Book) {
        book = picked
        byCategory = false
        unitName = ""
        start = emptyList()
    }

    fun pickLevel(picked: Int) {
        level = picked
        unitName = ""
        start = emptyList()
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
            shownLevel?.let { bookUnits(entries, it.level, unitName) }.orEmpty()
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
        )

    /** [plan] with these fields: the category [chosen], its [path] its own, studied by the unit [unit] from [start]. */
    fun planOf(
        plan: StudyPlan,
        chosen: Category,
        path: List<String>,
        unit: String,
        start: List<String>,
    ): StudyPlan =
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
            baseBooksOnly = baseBooksOnly,
            unitName = unit,
            periodDays = periodDays,
        )
}

/** The day's part the fields give today, as the card will show it; null while the book has no units. */
@Composable
internal fun rememberPreview(
    fields: PlanFields,
    units: List<StudyUnit>,
    startIndex: Int,
    inIsrael: Boolean,
): DayPart? {
    val today = LocalDate.now()
    return remember(units, startIndex, fields.perDay, fields.startDay, fields.weekdays, fields.restart, fields.periodDays, inIsrael) {
        if (units.isEmpty()) {
            null
        } else {
            val before = today < fields.startDay
            // Pardes: a part for several days, of its period (request 64 of stage 3)
            val daily = fields.periodDays <= 1
            dayPart(
                startIndex = startIndex,
                count = units.size,
                perDay = fields.perDay,
                restart = fields.restart,
                daysBefore =
                    when {
                        before -> 0
                        daily -> studyDaysBetween(fields.startDay, today) { isStudyDay(it, fields.weekdays, inIsrael) }
                        else -> periodIndex(fields.startDay, today, fields.periodDays)
                    },
                studyDay = !daily || isStudyDay(today, fields.weekdays, inIsrael),
                beforeStart = before,
            )
        }
    }
}

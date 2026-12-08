package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.PlanBookRef
import io.github.kdroidfilter.seforimapp.core.study.StudyClock
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.StudyStats
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import java.time.LocalDate
import java.time.LocalDateTime

// Pardes (request 19 of docs/DESKTOP_STAGE2.md): a study plan as its card shows it on a day, and what reckons it
// from the library, kept apart from the card and the editor (StudyWidget.kt, StudyPlanEditor.kt), which Pardes for
// Android cannot compile, so that it compiles this file as it is.

/**
 * A plan as the card shows it on a day: its book in this library (null: not there, or a category's plan), its units and
 * the day's part; the part a click opens ([held]): the day's, or on a day without study (before the plan starts too)
 * where it holds, the next day of study's; whether its book or category is in this library ([found]).
 *
 * The daily portion's upgrade: [startIndex], where the plan starts in [units] (cut to the plan's range), what the user
 * [report]ed for the day, the plan's [history] day by day and its [stats].
 */
@Immutable
internal data class ShownPlan(
    val plan: StudyPlan,
    val book: Book?,
    val name: UnitName,
    val units: List<StudyUnit>,
    val part: DayPart,
    val held: DayPart.Part? = part as? DayPart.Part,
    val found: Boolean = book != null,
    val startIndex: Int = 0,
    val report: DayReport? = null,
    val history: List<HistoryDay> = emptyList(),
    val stats: StudyStats? = null,
    val day: LocalDate? = null,
    val isToday: Boolean = true,
    val unitsBefore: Long = 0,
    val notes: Map<LocalDate, String> = emptyMap(),
)

/** [plan]'s book in this library: by its id while it has the same title, else by its title. */
internal suspend fun SeforimRepository.bookOf(plan: StudyPlan): Book? =
    getBookCore(plan.bookId)?.takeIf { it.title == plan.bookTitle } ?: getBookByTitle(plan.bookTitle)

/**
 * Pardes (request 64 of stage 3): [plan]'s category in this library: by its id while it has the same title, else by its
 * path's titles from the root.
 */
internal suspend fun SeforimRepository.categoryOf(plan: StudyPlan): Category? {
    getCategory(plan.category)?.takeIf { it.title == plan.categoryPath.lastOrNull() }?.let { return it }
    var level = getRootCategories()
    var found: Category? = null
    for (title in plan.categoryPath) {
        found = level.firstOrNull { it.title == title } ?: return null
        level = getCategoryChildren(found.id)
    }
    return found
}

/** The books under [category] as the book tree lists them: its own, then each of its categories' in turn. */
internal suspend fun SeforimRepository.booksInTreeOrder(category: Category): List<Book> =
    getBooksByCategory(category.id) + getCategoryChildren(category.id).flatMap { booksInTreeOrder(it) }

/** [category]'s books (its base books alone with [baseBooksOnly]) with their tables of contents, in the book tree's order. */
internal suspend fun SeforimRepository.planBooks(
    category: Category,
    baseBooksOnly: Boolean = false,
): List<PlanBook> =
    booksInTreeOrder(category)
        .filter { !baseBooksOnly || it.isBaseBook }
        .map { PlanBook(it.id, it.title, getTocEntriesForBook(it.id)) }

/**
 * The books a category's plan studies as the user chose them ([StudyPlan.books], in the order they were chosen), each found
 * by its id while it has the same title, else by its title; the ones this library does not have are left out.
 */
internal suspend fun SeforimRepository.chosenBooks(plan: StudyPlan): List<PlanBook> =
    plan.books.mapNotNull { ref ->
        (getBookCore(ref.id)?.takeIf { it.title == ref.title } ?: getBookByTitle(ref.title))
            ?.let { PlanBook(it.id, it.title, getTocEntriesForBook(it.id)) }
    }

/** Where [plan]'s part of [day] is marked done: the day itself, or the first day of a part for several days. */
internal fun markDay(
    plan: StudyPlan,
    day: LocalDate,
): LocalDate = periodStart(plan.firstDay, day, plan.periodDays)

/**
 * [plan] on [day], in Israel or abroad ([inIsrael]): its book read from the library (a category's books, request 64 of
 * stage 3: the ones the user chose, else its own by its base books), its units by its unit, cut to where the plan starts
 * and ends, the day's part reckoned from the goals the plan had, its pauses and its first day ([PlanCalendar]): of the days
 * of study for a part a day, of its period for one of several days, every day of which shows it. With the [reports] of the
 * plan's days, its history and its statistics as of [now]. A plan's units are taken from [unitsRead] when they were read already, and kept there.
 */
internal suspend fun SeforimRepository.shownPlan(
    plan: StudyPlan,
    day: LocalDate,
    inIsrael: Boolean,
    reports: Map<LocalDate, DayReport> = emptyMap(),
    now: LocalDateTime = LocalDateTime.now(),
    clock: StudyClock = StudyClock.Midnight,
    notes: Map<LocalDate, String> = emptyMap(),
    unitsRead: MutableMap<PlanUnitsKey, PlanUnits> = HashMap(),
): ShownPlan {
    val missing = ShownPlan(plan, null, UnitName("יחידה", "יחידות"), emptyList(), DayPart.Finished, found = false)
    // Pardes: a plan's units read once for what they are made of, not again at each mark changed
    val key =
        PlanUnitsKey(
            bookId = plan.bookId,
            bookTitle = plan.bookTitle,
            categoryPath = plan.categoryPath,
            category = plan.category,
            books = plan.books,
            baseBooksOnly = plan.baseBooksOnly,
            level = plan.level,
            unitName = plan.unitName,
        )
    val (book, units, name) = unitsRead[key] ?: (readPlanUnits(plan) ?: return missing).also { unitsRead[key] = it }
    val calendar = plan.calendar(inIsrael, clock)
    val (range, startIndex) = planRange(units, plan.start, plan.end)
    // The Home shows the civil date of today until another is picked; for the plan, today is its own day (sunset, first light)
    val today = clock.dayAt(now)
    val shownDay = if (day == now.toLocalDate()) today else day
    val before = shownDay < calendar.firstDay || shownDay == calendar.firstDay && shownDay == today && !calendar.startedBy(now)
    val row = calendar.days(shownDay).lastOrNull()
    val unitsBefore = row?.unitsBefore ?: 0L
    val partNumber = (row?.partsBefore ?: 0) + 1
    val goal = calendar.goalOn(shownDay)

    fun partOf(studyDay: Boolean) =
        dayPartFrom(startIndex, range.size, goal, plan.restart, unitsBefore, partNumber, studyDay, before, row?.paused == true)
    val part = partOf(row?.studyDay == true)
    // On a day without study, a click opens where the plan holds: the next day of study's part
    val held =
        part as? DayPart.Part
            ?: (dayPartFrom(startIndex, range.size, goal, plan.restart, unitsBefore, partNumber, studyDay = true) as? DayPart.Part)
                .takeIf { part == DayPart.Rest || part == DayPart.NotYet || part == DayPart.Paused }
    val history = historyOf(plan, calendar, reports, now, range.size, startIndex, today)
    return ShownPlan(
        plan = plan,
        book = book,
        name = name,
        units = range,
        part = part,
        held = held,
        found = true,
        startIndex = startIndex,
        report = reports[markDay(plan, shownDay)],
        day = shownDay,
        isToday = shownDay == today,
        unitsBefore = unitsBefore,
        notes = notes,
        history = history,
        stats = statsOf(history),
    )
}

// What a plan's units are read from: the plan's content and unit
internal data class PlanUnitsKey(
    val bookId: Long,
    val bookTitle: String,
    val categoryPath: List<String>,
    val category: Long,
    val books: List<PlanBookRef>,
    val baseBooksOnly: Boolean,
    val level: Int,
    val unitName: String,
)

// A plan's book (none for a category), its units and their name
internal data class PlanUnits(
    val book: Book?,
    val units: List<StudyUnit>,
    val name: UnitName,
)

// [plan]'s units as the library has them, null when its book or category is not there
private suspend fun SeforimRepository.readPlanUnits(plan: StudyPlan): PlanUnits? {
    if (plan.category != 0L) {
        val books =
            if (plan.books.isNotEmpty()) chosenBooks(plan) else planBooks(categoryOf(plan) ?: return null, plan.baseBooksOnly)
        val units = categoryUnits(books, plan.unitName)
        val name = categoryUnitNames(books).firstOrNull { it.one == plan.unitName } ?: UnitName(plan.unitName, "יחידות")
        return PlanUnits(null, units, name)
    }
    val book = bookOf(plan) ?: return null
    val entries = getTocEntriesForBook(book.id)
    val chunk = chunkOf(plan.unitName)
    val units = if (chunk != null) chunkUnits(book.totalLines, chunk) else bookUnits(entries, plan.level, plan.unitName)
    val name =
        chunk?.let { UnitName(it.name, it.name) }
            ?: bookUnitNames(studyLevels(entries)).firstOrNull { it.one == plan.unitName }
            ?: unitNameOf(entries.filter { it.level == plan.level }.map { it.text })
    return PlanUnits(book, units, name)
}

/** Where a part is in its book: the line its first unit starts on, and the last line of its last one. */
internal suspend fun SeforimRepository.linesOf(
    book: Book,
    units: List<StudyUnit>,
    indexes: List<Int>,
): Pair<Long?, Long?> {
    val first = units.getOrNull(indexes.first()) ?: return null to null
    // A whole book (a category's plan by books): opened at its start, nothing marked
    if (first.tocId == 0L) return null to null
    // A unit the user cut by lines: from its first line through the last of the last unit of the part
    first.firstLine?.let { firstLine ->
        val lastLine = units[indexes.last()].takeIf { indexes.last() >= indexes.first() }?.lastLine ?: (book.totalLines - 1)
        return getLineByIndex(book.id, firstLine)?.id to getLineByIndex(book.id, lastLine.coerceAtMost(book.totalLines - 1))?.id
    }
    // A part across the book's end is marked to the end
    val last = units[indexes.last()].takeIf { indexes.last() >= indexes.first() }
    val endIndex = (last?.nextLineId?.let { getLine(it)?.lineIndex }?.minus(1) ?: (book.totalLines - 1)).coerceAtLeast(0)
    return first.lineId to getLineByIndex(book.id, endIndex.coerceAtMost(book.totalLines - 1))?.id
}

/**
 * A new plan, from [day] on, every day but Shabbat and Yom Tov, its book still to choose. It ends where its content does:
 * it does not start again unless the user asks (a plan of before keeps what it had).
 */
internal fun newPlan(day: LocalDate): StudyPlan =
    StudyPlan(
        bookId = 0,
        bookTitle = "",
        level = 1,
        start = emptyList(),
        startDay = day,
        weekdays =
            java.time.DayOfWeek.entries
                .toSet() - java.time.DayOfWeek.SATURDAY,
        restart = false,
    )

/** The book [title] under [categoryPath] (its categories' titles, the root first). */
internal suspend fun SeforimRepository.categoryPathOf(book: Book): List<String> = pathOf(book.categoryId)

/** The titles of the category [categoryId] and those above it, the root first. */
internal suspend fun SeforimRepository.pathOf(categoryId: Long): List<String> {
    val path = ArrayDeque<String>()
    var category = getCategory(categoryId)
    while (category != null) {
        path.addFirst(category.title)
        category = category.parentId?.let { getCategory(it) }
    }
    return path
}

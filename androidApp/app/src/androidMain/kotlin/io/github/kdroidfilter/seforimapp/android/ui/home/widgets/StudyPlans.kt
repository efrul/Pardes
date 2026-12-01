// Android variant of the reckoning part of Pardes desktop's SeforimApp/src/jvmMain/.../features/home/widgets/study/
// StudyWidget.kt and StudyPlanEditor.kt, same package and names, word for word: a plan as the card shows it on a day
// (ShownPlan, shownPlan), its book or category in this library, the lines its part opens on, a new plan, and a book's
// or category's path. Their card and editor are Android's (android/ui/home/widgets/StudyWidget.kt, StudyPlanEditor.kt):
// desktop draws them with Jewel and Nucleus's windows.
package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import java.time.LocalDate

/**
 * A plan as the card shows it on a day: its book in this library (null: not there, or a category's plan), its units and
 * the day's part; the part a click opens ([held]): the day's, or on a day without study (before the plan starts too)
 * where it holds, the next day of study's; whether its book or category is in this library ([found]).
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

/** Where [plan]'s part of [day] is marked done: the day itself, or the first day of a part for several days. */
internal fun markDay(
    plan: StudyPlan,
    day: LocalDate,
): LocalDate = periodStart(plan.startDay, day, plan.periodDays)

/**
 * [plan] on [day], in Israel or abroad ([inIsrael]): its book read from the library (a category's books, request 64 of
 * stage 3), its units by its unit, the day's part reckoned: of the days of study for a part a day, of its period for one
 * of several days, every day of which shows it.
 */
internal suspend fun SeforimRepository.shownPlan(
    plan: StudyPlan,
    day: LocalDate,
    inIsrael: Boolean,
): ShownPlan {
    val missing = ShownPlan(plan, null, UnitName("יחידה", "יחידות"), emptyList(), DayPart.Finished, found = false)
    val book: Book?
    val units: List<StudyUnit>
    val name: UnitName
    if (plan.category != 0L) {
        val books = planBooks(categoryOf(plan) ?: return missing, plan.baseBooksOnly)
        book = null
        units = categoryUnits(books, plan.unitName)
        name = categoryUnitNames(books).firstOrNull { it.one == plan.unitName } ?: UnitName(plan.unitName, "יחידות")
    } else {
        book = bookOf(plan) ?: return missing
        val entries = getTocEntriesForBook(book.id)
        units = bookUnits(entries, plan.level, plan.unitName)
        name =
            bookUnitNames(studyLevels(entries)).firstOrNull { it.one == plan.unitName }
                ?: unitNameOf(entries.filter { it.level == plan.level }.map { it.text })
    }

    val daily = plan.periodDays <= 1

    fun studyDay(date: LocalDate) = !daily || isStudyDay(date, plan.weekdays, inIsrael)
    val before = day < plan.startDay
    val startIndex = startIndexOf(units, plan.start)
    val daysBefore =
        when {
            before -> 0
            daily -> studyDaysBetween(plan.startDay, day, ::studyDay)
            else -> periodIndex(plan.startDay, day, plan.periodDays)
        }
    val part = dayPart(startIndex, units.size, plan.perDay, plan.restart, daysBefore, studyDay(day), before)
    // On a day without study, a click opens where the plan holds: the next day of study's part
    val held =
        part as? DayPart.Part
            ?: (dayPart(startIndex, units.size, plan.perDay, plan.restart, daysBefore, studyDay = true) as? DayPart.Part)
                .takeIf { part == DayPart.Rest || part == DayPart.NotYet }
    return ShownPlan(plan, book, name, units, part, held, found = true)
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
    // A part across the book's end is marked to the end
    val last = units[indexes.last()].takeIf { indexes.last() >= indexes.first() }
    val endIndex = (last?.nextLineId?.let { getLine(it)?.lineIndex }?.minus(1) ?: (book.totalLines - 1)).coerceAtLeast(0)
    return first.lineId to getLineByIndex(book.id, endIndex.coerceAtMost(book.totalLines - 1))?.id
}

/** A new plan, from [day] on, every day but Shabbat and Yom Tov, its book still to choose. */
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

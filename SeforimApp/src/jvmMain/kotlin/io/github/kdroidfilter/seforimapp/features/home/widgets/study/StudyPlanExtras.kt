package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kdroidfilter.seforimapp.core.study.PlanBookRef
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimlibrary.core.models.Book

// Pardes (the daily portion's upgrade): what the editor of a plan sets besides what it did (StudyPlanEditor.kt): the plan's
// name and description, which books of a category it studies, where it ends, how its days are reported, the minute it
// starts at, and a unit of the user's own. The rows that show them are StudyPlanSettings.kt's.

/** The editor's new fields, from [plan]'s as the user sets them. */
@Stable
internal class PlanExtras(
    plan: StudyPlan,
) {
    val nameField = TextFieldState(plan.name)
    val descriptionField = TextFieldState(plan.description)
    val customNameField = TextFieldState(chunkOf(plan.unitName)?.name.orEmpty())
    val customLinesField = TextFieldState(chunkOf(plan.unitName)?.lines?.toString().orEmpty())
    var tracking by mutableStateOf(plan.tracking)
    var dayChange by mutableStateOf(plan.dayChange)
    var end by mutableStateOf(plan.end)

    /** The ids of the books of a category's plan, null until the category's books are read. */
    var chosen by mutableStateOf<Set<Long>?>(null)

    /** The unit the user defines is the one studied by. */
    var custom by mutableStateOf(chunkOf(plan.unitName) != null)

    /** The unit the user defined by its fields: so many lines, with a name; null while they are not a unit. */
    fun chunk(): ChunkUnit? {
        val lines =
            customLinesField.text
                .toString()
                .trim()
                .toIntOrNull()
                ?.takeIf { it in 1..MAX_CHUNK_LINES } ?: return null
        return ChunkUnit(
            lines,
            customNameField.text
                .toString()
                .trim()
                .ifEmpty { "יחידה" },
        )
    }

    /** [plan] with what these fields hold: its [books] (a category's plan; none for a book's) and what the user typed. */
    fun applyTo(
        plan: StudyPlan,
        books: List<PlanBookRef>,
    ): StudyPlan =
        plan.copy(
            name = nameField.text.toString().trim(),
            description = descriptionField.text.toString().trim(),
            tracking = tracking,
            dayChange = dayChange,
            end = end,
            books = books,
        )
}

/** The most lines a unit of the user's can be: a part of a book is not the whole of it. */
internal const val MAX_CHUNK_LINES = 10_000

/**
 * The books of a category's plan before the user changes any: its base books, or, when it has none, all of them. A
 * plan made when a category was studied whole or by its base books ([baseBooksOnly], and no [saved] books) keeps the books it
 * had; one with [saved] books keeps those as the plan reads them (`chosenBooks`): each by its id while the title is the same,
 * else the first of its title.
 */
internal fun initialBooks(
    books: List<Book>,
    saved: List<PlanBookRef>,
    legacy: Boolean,
    baseBooksOnly: Boolean,
): Set<Long> =
    when {
        saved.isNotEmpty() ->
            saved.mapNotNull { ref ->
                books.firstOrNull { it.id == ref.id && it.title == ref.title } ?: books.firstOrNull { it.title == ref.title }
            }
        legacy && !baseBooksOnly -> books
        else -> books.filter { it.isBaseBook }.ifEmpty { books }
    }.mapTo(LinkedHashSet()) { it.id }

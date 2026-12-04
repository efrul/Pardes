package io.github.kdroidfilter.seforimapp.features.home.widgets.library

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository

// The learning split's reckoning, which LearningSplitWidget.kt draws, in a file of its own so that Pardes for Android
// compiles it as it is: the three parts, what is counted and over which days, the books of each part and their sums,
// the library's units and the part each falls in, and how the amounts read.

/** The three parts of learning. */
internal enum class LearningPart(
    val label: String,
) {
    MIKRA("מקרא"),
    MISHNA("משנה"),
    TALMUD("תלמוד"),
}

/** What is counted: each opening of a book in a tab (the history), the time a book was read, or both. */
internal enum class LearningMeasure(
    val label: String,
    /** What it shows, the first leading (the order of its bars, of its books). */
    val amounts: List<Amount>,
) {
    OPENS("פתיחות", listOf(Amount.OPENS)),
    TIME("זמן קריאה", listOf(Amount.SECONDS)),
    BOTH("זמן ופתיחות", listOf(Amount.SECONDS, Amount.OPENS)),
}

/** What a split is counted in, with its name beside its bar. */
internal enum class Amount(
    val label: String,
) {
    OPENS("פתיחות"),
    SECONDS("זמן"),
}

/** The days the time read is counted over; the openings have no days (the history keeps a book's last visit only). */
internal enum class LearningPeriod(
    val label: String,
    val since: String,
    val days: Long?,
) {
    WEEK("שבוע", "בשבוע האחרון", 7),
    MONTH("חודש", "בחודש האחרון", 30),
    YEAR("שנה", "בשנה האחרונה", 365),
    ALL("הכל", "מתחילת המדידה", null),
}

/** A book of the split, opened [opens] times and read [seconds]; it reopens at [lineId], where it was last read. */
@Immutable
internal data class SplitBook(
    val bookId: Long,
    val title: String,
    val opens: Long,
    val seconds: Long,
    val lineId: Long?,
) {
    fun amount(of: Amount): Long = if (of == Amount.SECONDS) seconds else opens
}

/** The books counted, by part, the most first. */
@Immutable
internal data class LearningSplit(
    val books: Map<LearningPart, List<SplitBook>>,
) {
    private val sums: Map<Amount, Map<LearningPart, Long>> =
        Amount.entries.associateWith { of -> LearningPart.entries.associateWith { part -> books[part].orEmpty().sumOf { it.amount(of) } } }

    fun amount(
        of: Amount,
        part: LearningPart,
    ): Long = sums.getValue(of).getValue(part)

    fun total(of: Amount): Long = sums.getValue(of).values.sum()

    /** Each part's share of [of] in whole percents adding up to 100; null when nothing was counted. */
    fun percents(of: Amount): Map<LearningPart, Int>? =
        if (total(of) == 0L) null else LearningPart.entries.zip(wholePercents(LearningPart.entries.map { amount(of, it) })).toMap()
}

// A unit's saved choice for "not counted"
internal const val NOT_COUNTED = "NONE"

// Roots whose children fall in different parts: their units are "root/child"
private val SPLIT_ROOTS = setOf("מדרש")

/**
 * The library's units and the part each falls in by default; any other root (the siddur, dictionaries, reference
 * books, the unsorted ones) isn't counted. Halacha is משנה, the Oral Torah's rulings (the Rambam's משנה תורה); the
 * matters "called פרדס" (Kabbala, Chassidut, Jewish thought, Mussar) are תלמוד, as the Rambam counts them (Talmud
 * Torah 1:12), and so are the responsa, which derive one thing from another.
 */
internal val DEFAULT_PARTS: Map<String, LearningPart> =
    mapOf(
        "תנ״ך" to LearningPart.MIKRA,
        "מדרש/אגדה" to LearningPart.MIKRA,
        "משנה" to LearningPart.MISHNA,
        "תוספתא" to LearningPart.MISHNA,
        "מדרש/הלכה" to LearningPart.MISHNA,
        "הלכה" to LearningPart.MISHNA,
        "תלמוד" to LearningPart.TALMUD,
        "שו״ת" to LearningPart.TALMUD,
        "קבלה" to LearningPart.TALMUD,
        "חסידות" to LearningPart.TALMUD,
        "מחשבת ישראל" to LearningPart.TALMUD,
        "ספרי מוסר" to LearningPart.TALMUD,
    )

/** The saved "unit=PART" entries as a map. */
internal fun Set<String>.toOverrides(): Map<String, String> =
    mapNotNull { entry -> entry.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

/** The unit of a category path, root first: the root, or root/child under a [SPLIT_ROOTS] root. */
internal fun unitOf(path: List<String>): String? {
    val root = path.firstOrNull() ?: return null
    return if (root in SPLIT_ROOTS && path.size > 1) "$root/${path[1]}" else root
}

internal fun partOf(
    unit: String,
    overrides: Map<String, String>,
): LearningPart? =
    when (val chosen = overrides[unit]) {
        null -> DEFAULT_PARTS[unit]
        NOT_COUNTED -> null
        else -> LearningPart.entries.find { it.name == chosen } ?: DEFAULT_PARTS[unit]
    }

/** Every unit of the library, root by root ([unitOf]), as the options list them. */
internal suspend fun libraryUnits(repository: SeforimRepository): List<String> =
    repository.getRootCategories().flatMap { root ->
        if (root.title in SPLIT_ROOTS) {
            repository.getCategoryChildren(root.id).map { "${root.title}/${it.title}" }
        } else {
            listOf(root.title)
        }
    }

/** A book's title and its unit of the library ([unitOf]), null when it has none. */
internal data class BookPlace(
    val title: String,
    val unit: String?,
)

/**
 * The split of the books [opened] (their openings) and [read] (their seconds), as [measure] counts them, with the user's
 * [overrides]; [lastLines] is where each was last read, and [place] says where a book is (null: not in the library).
 */
internal suspend fun splitOf(
    measure: LearningMeasure,
    opened: Map<Long, Long>,
    read: Map<Long, Long>,
    lastLines: Map<Long, Long?>,
    overrides: Map<String, String>,
    place: suspend (Long) -> BookPlace?,
): LearningSplit {
    val opens = if (Amount.OPENS in measure.amounts) opened else emptyMap()
    val seconds = if (Amount.SECONDS in measure.amounts) read else emptyMap()
    val byPart = LearningPart.entries.associateWith { mutableListOf<SplitBook>() }
    for (bookId in opens.keys + seconds.keys) {
        val times = opens[bookId] ?: 0L
        val time = seconds[bookId] ?: 0L
        if (times <= 0 && time <= 0) continue
        val book = place(bookId) ?: continue
        val part = book.unit?.let { partOf(it, overrides) } ?: continue
        byPart.getValue(part) += SplitBook(bookId, book.title, times, time, lastLines[bookId])
    }
    val order = compareByDescending<SplitBook> { it.amount(measure.amounts.first()) }.thenByDescending { it.amount(measure.amounts.last()) }
    return LearningSplit(byPart.mapValues { (_, books) -> books.sortedWith(order) })
}

/** The category titles from the root down to [categoryId]. */
internal suspend fun categoryPath(
    repository: SeforimRepository,
    categoryId: Long,
): List<String> {
    val path = ArrayDeque<String>()
    var category = repository.getCategory(categoryId)
    while (category != null) {
        path.addFirst(category.title)
        category = category.parentId?.let { repository.getCategory(it) }
    }
    return path
}

/** Whole percents of [values] that add up to 100 (the largest remainders rounded up). */
internal fun wholePercents(values: List<Long>): List<Int> {
    val total = values.sum()
    if (total == 0L) return values.map { 0 }
    val exact = values.map { it * 100.0 / total }
    val floors = exact.map { it.toInt() }.toMutableList()
    val left = 100 - floors.sum()
    exact.indices
        .sortedByDescending { exact[it] - floors[it] }
        .take(left)
        .forEach { floors[it]++ }
    return floors
}

/** "דקה", "45 דקות", "שעה", "שעתיים", "8 שעות": a time read, in minutes under an hour, else in whole hours. */
internal fun timeLabel(seconds: Long): String {
    // A part of a minute counts as one
    val minutes = maxOf(1L, (seconds + 59) / 60)
    if (minutes < 60) return if (minutes == 1L) "דקה" else "$minutes דקות"
    return when (val hours = (minutes + 30) / 60) {
        1L -> "שעה"
        2L -> "שעתיים"
        else -> "$hours שעות"
    }
}

/** "פתיחה אחת", "32 פתיחות", "8 שעות": an amount that says what it counts. */
internal fun totalLabel(
    of: Amount,
    amount: Long,
): String =
    when {
        of == Amount.SECONDS -> timeLabel(amount)
        amount == 1L -> "פתיחה אחת"
        else -> "$amount פתיחות"
    }

/** A book's amount beside its title: the bare number of openings, or its time read. */
internal fun amountLabel(
    of: Amount,
    amount: Long,
): String = if (of == Amount.SECONDS) timeLabel(amount) else amount.toString()

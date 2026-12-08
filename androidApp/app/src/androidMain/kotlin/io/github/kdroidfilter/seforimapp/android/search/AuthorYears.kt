// Pardes for Android's authors' eras and years, from desktop 0.6.10's features/author/AuthorScreen.kt (AUTHOR_ERAS,
// authorYears), which Android cannot compile (Jewel), shared by the search's panel, the book's details and the author's
// page; and the biographies' links to persons as plain text. The panel's data is desktop's own SearchEntityFinder and
// BookDetailsLoader (features/search/domain), which the build compiles as they are (syncDesktopSearch).
package io.github.kdroidfilter.seforimapp.android.search

import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.HebrewDateFormatter
import io.github.kdroidfilter.seforimlibrary.dao.repository.AuthorDetails

/** Sefaria era codes, as named in Hebrew (desktop features/author AUTHOR_ERAS). */
val AUTHOR_ERAS: Map<String, String> =
    mapOf(
        "T" to "תנאים",
        "A" to "אמוראים",
        "GN" to "גאונים",
        "RI" to "ראשונים",
        "AH" to "אחרונים",
        "CO" to "בני זמננו",
    )

private val hebrewYears = HebrewDateFormatter().apply {
    isHebrewFormat = true
    isUseGershGershayim = true
}

private const val HEBREW_YEAR_OFFSET = 3760

/**
 * `ה׳תקכ״א–ה׳תקצ״ז (1761–1837)`, `~1089` for an approximate year; null when nothing is known. Sefaria gives civil years
 * only: the Hebrew one is the year that covers most of it (+3760), so it may be one off. Desktop authorYears.
 */
fun authorYears(details: AuthorDetails): String? {
    fun span(year: (Int) -> String): String? {
        fun one(value: Int?, approx: Boolean) = value?.let { (if (approx) "~" else "") + year(it) }
        val birth = one(details.birthYear, details.birthYearApprox)
        val death = one(details.deathYear, details.deathYearApprox)
        return when {
            birth != null && death != null -> "$birth–$death"
            death != null -> "–$death"
            birth != null -> "$birth–"
            else -> null
        }
    }
    val civil = span { it.toString() } ?: return null
    val hebrew = span { synchronized(hebrewYears) { hebrewYears.formatHebrewNumber(it + HEBREW_YEAR_OFFSET) } }
    return "$hebrew ($civil)"
}

/** The biographies link every person they name to a search: shown as plain text, only books stay links. */
fun plainPersonLinks(markdown: String): String = markdown.replace(Regex("""\[([^\]]+)]\(zayit://search/[^)]*\)"""), "$1")

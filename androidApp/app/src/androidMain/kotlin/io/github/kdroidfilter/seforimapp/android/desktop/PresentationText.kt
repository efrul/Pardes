// Android's side of desktop's core/presentation/text (DiacriticsMode.kt, HebrewSearch.kt), for Pardes desktop's files that
// Android compiles as they are: desktop's names, given Android's ports of them (ui/reader/ReaderText.kt).
package io.github.kdroidfilter.seforimapp.core.presentation.text

import io.github.kdroidfilter.seforimapp.android.ui.reader.findAllMatchesNormalized as readerNormalizedMatches
import io.github.kdroidfilter.seforimapp.android.ui.reader.findAllMatchesOriginal as readerMatches
import io.github.kdroidfilter.seforimapp.android.ui.reader.normalizeQueryForHebrew as readerQuery

/** Which Hebrew diacritics the reader displays: the reader's own (ReaderText.kt, a port of desktop's). */
typealias DiacriticsMode = io.github.kdroidfilter.seforimapp.android.ui.reader.DiacriticsMode

/** Diacritic- and final-letter-insensitive matches of [query] in [text], as ranges of [text]: the reader's own. */
internal fun findAllMatchesOriginal(
    text: String,
    query: String,
): List<IntRange> = readerMatches(text, query)

/** [findAllMatchesOriginal] for a query already through [normalizeQueryForHebrew]: the reader's own. */
internal fun findAllMatchesNormalized(
    text: String,
    q: String,
): List<IntRange> = readerNormalizedMatches(text, q)

/** [raw] as the find matches it: the reader's own. */
internal fun normalizeQueryForHebrew(raw: String): String = readerQuery(raw)

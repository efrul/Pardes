package io.github.kdroidfilter.seforimapp.android.ui.home.widgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.Dictionary
import io.github.kdroidfilter.seforimapp.android.data.DictionaryEntry
import io.github.kdroidfilter.seforimapp.android.data.DictionaryIndex
import io.github.kdroidfilter.seforimapp.android.data.lookup
import io.github.kdroidfilter.seforimapp.android.data.normalizeWord
import io.github.kdroidfilter.seforimapp.core.lettersOnly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/home/widgets/library/DictionaryWindow.kt (4540fe11, b7cb9529, 587913cb, a28cd709):
// the reader's "פתח במילון", lit only for what the dictionaries have, and a word looked up as it stands in a text, without
// the letters before it. The dictionary's window is the tool page here (ToolKind.Dictionary).

// A word, or an expression of a few (קל וחומר, מה נפשך): a longer selection is no entry of a dictionary
private const val MAX_WORDS = 4
private val SPACES = Regex("\\s+")

/** [selection] as the dictionary is asked for it, its words alone; null when it is empty or longer than an entry. */
internal fun lookupWord(selection: String): String? {
    val words = lettersOnly(selection).split(SPACES).filter { it.isNotEmpty() }
    return words.joinToString(" ").takeIf { words.size in 1..MAX_WORDS }
}

// The letters a word takes before it in a text (וה, בכל, מש) and the Aramaic ד; at most two are dropped, down to a word
// of three letters (shorter, what is left of והלל is לל, the Aramaic night)
private const val PREFIXES = "והבכלמשד"
private const val MOST_PREFIXES = 2
private const val LEAST_WORD = 3

/**
 * [query]'s entries, as [lookup]; a word no entry begins with is looked up as it stands in a text, without the letters
 * before it (`והלל`: הלל, `דאמר`: אמר): the fewest dropped that leave a word of the dictionaries.
 */
internal fun lookupAsRead(
    entries: List<DictionaryEntry>,
    query: String,
): List<DictionaryEntry> {
    val found = lookup(entries, query)
    if (found.isNotEmpty()) return found
    var word = normalizeWord(query)
    repeat(MOST_PREFIXES) {
        if (word.length <= LEAST_WORD || word[0] !in PREFIXES) return found
        word = word.drop(1)
        if (entries.any { it.key == word }) return lookup(entries, word)
    }
    return found
}

/**
 * What of [selection] (as [lookupWord] gives it) the dictionaries' [entries] have: the selection itself, a word or an
 * expression (קל וחומר), else the first of its words they have, each found as the card finds it ([lookupAsRead]).
 * Null when they have none of it.
 */
internal fun entryIn(
    entries: List<DictionaryEntry>,
    selection: String,
): String? = (listOf(selection) + selection.split(' ')).firstOrNull { lookupAsRead(entries, it).isNotEmpty() }

/**
 * The dictionary's tool page opened on a word from outside it (the reader's menu), which waits here for its field; and
 * what the dictionaries have of a selection, for the menu to offer the page only for that (desktop DictionaryLookup).
 */
internal object DictionaryLookup {
    /** The word the tool page takes into its field when it opens, once. */
    var word by mutableStateOf<String?>(null)

    // The dictionaries searched and their entries, once read for the menus (read); null until then. A state, so that a
    // menu open while they are read lights its item when they are
    private var known by mutableStateOf<Pair<List<Dictionary>, List<DictionaryEntry>>?>(null)

    /**
     * What of [selection] the dictionary would find ([entryIn]), or null when the dictionaries have none of it. Until
     * they are read ([read]) it is the selection itself, as the menu offered it before it asked.
     */
    fun entryOf(
        app: ZayitApplication,
        selection: String,
    ): String? {
        val (dictionaries, entries) = known ?: return selection
        return if (dictionaries == searched(app)) entryIn(entries, selection) else selection
    }

    /** Reads the dictionaries searched for [entryOf], once, and again when others are ticked; off the UI thread. */
    suspend fun read(app: ZayitApplication) {
        val dictionaries = searched(app)
        if (known?.first == dictionaries) return
        val read =
            withContext(Dispatchers.IO) {
                DictionaryIndex.read(app.libraryStore.repository(), app.assets, app.cacheDir, app.libraryStore.databaseFile, dictionaries)
            }
        // One that failed to read is left out of the map: asked again at the next selection
        if (read.keys.containsAll(dictionaries)) known = dictionaries to dictionaries.flatMap { read.getValue(it) }
    }

    // The dictionaries ticked in the card's options, as the card takes them: every one when none is
    private fun searched(app: ZayitApplication): List<Dictionary> {
        val ticked = HomeWidgetStore.get(app)[DictionarySettings.shown]
        return Dictionary.entries.filter { it in ticked }.ifEmpty { Dictionary.entries }
    }
}

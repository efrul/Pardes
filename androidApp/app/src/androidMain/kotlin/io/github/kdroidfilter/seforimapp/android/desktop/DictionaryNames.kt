// Android's side of desktop's features/home/widgets/library/DictionaryWidget.kt (Zayit's), for the desktop files Android
// compiles as they are (Pardes's KleiKodeshDictionary.kt and its test): desktop's names, given Android's own
// dictionaries (data/DictionaryIndex.kt, the port of that file's data part).
package io.github.kdroidfilter.seforimapp.features.home.widgets.library

/** A dictionary, a book of the library or Klei Kodesh's data: Android's own. */
internal typealias Dictionary = io.github.kdroidfilter.seforimapp.android.data.Dictionary

/** A word of a dictionary with its gloss and its place: Android's own. */
internal typealias DictionaryEntry = io.github.kdroidfilter.seforimapp.android.data.DictionaryEntry

/** [word] as the dictionaries are looked up by: Android's own. */
internal fun normalizeWord(word: String): String = io.github.kdroidfilter.seforimapp.android.data.normalizeWord(word)

/** [title] as Klei Kodesh's index spells it, and as a library may: Android's own. */
internal fun titleVariants(title: String): List<String> = io.github.kdroidfilter.seforimapp.android.data.titleVariants(title)

package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup

/**
 * The related books' settings: whether a book of their menu opens beside the tab it was picked in, the two split, or in
 * a new tab, the default, as the reader's other books open (RelatedBooksButton's first row).
 */
object RelatedBooksSettings : SettingsGroup("related_books") {
    val beside by boolean(false)
}

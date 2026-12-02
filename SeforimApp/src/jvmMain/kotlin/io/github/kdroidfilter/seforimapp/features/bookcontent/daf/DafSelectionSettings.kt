package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup

/**
 * The pages' selection marks' settings (Settings › צורת הדף). Apart from DafSelectionMarks.kt, so that Pardes for
 * Android, which keeps them in its own preferences under the same key, compiles it as it is.
 */
object DafSelectionSettings : SettingsGroup("daf_selection") {
    val marks by json(DafSelectionMarks())
}

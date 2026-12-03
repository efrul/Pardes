// Android's side of desktop's core/settings/AppSettings.kt (Zayit's: every setting of the app, in the computer's
// preferences), for the desktop files that Android compiles as they are (StartOffers, SemanticPackPrompt, SefariaPack,
// the Home widgets' WidgetSettings, the feedback's FeedbackSender and FeedbackAutoSender): the same class, in the same
// package, with the settings they read, Android's own (AppPrefs), and in the same preferences, under desktop's keys, the
// Home's layout and the typed settings (desktop's Setting.kt), as the strings desktop stores.
package io.github.kdroidfilter.seforimapp.core.settings

import android.content.Context
import android.content.SharedPreferences
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The settings desktop's shared files read, in Android's preferences ([AppPrefs]). The Home's layout and the typed
 * settings follow a change made behind their back (a backup restored) through a preference listener.
 */
class AppSettings(
    context: Context,
    private val prefs: AppPrefs,
) {
    private val sp: SharedPreferences = context.getSharedPreferences(AppPrefs.PREFS_NAME, Context.MODE_PRIVATE)

    private val typedSettings = HashMap<String, TypedSettingState<*>>()

    private val _homeWidgetsLayoutFlow = MutableStateFlow(read(KEY_HOME_WIDGETS_LAYOUT))

    /** The Home's widgets and their areas, "zmanim@0,0,13,4;earth@13,0,7,4"; null for the default layout. */
    val homeWidgetsLayoutFlow: StateFlow<String?> = _homeWidgetsLayoutFlow.asStateFlow()

    // Held here: SharedPreferences keeps its listeners weakly
    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY_HOME_WIDGETS_LAYOUT) _homeWidgetsLayoutFlow.value = read(KEY_HOME_WIDGETS_LAYOUT)
            synchronized(typedSettings) {
                typedSettings.values.filter { key == null || it.setting.key == key }.forEach { it.reload(read(it.setting.key)) }
            }
        }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    fun isSemanticPackPromptEnabled(): Boolean = prefs.semanticPackPrompt.value

    fun getOfferedSemanticPack(): Int = prefs.offeredSemanticPack

    fun setOfferedSemanticPack(pack: Int) = prefs.setOfferedSemanticPack(pack)

    fun getOfferedDafRelease(): Int = prefs.offeredDafRelease

    fun setOfferedDafRelease(release: Int) = prefs.setOfferedDafRelease(release)

    fun isAutoUpdateCheckEnabled(): Boolean = prefs.appUpdateCheck.value

    fun isSearchFeedbackEnabled(): Boolean = prefs.searchFeedback.value

    fun setSearchFeedbackEnabled(enabled: Boolean) = prefs.setSearchFeedback(enabled)

    fun getFeedbackSender(): String = prefs.getFeedbackSender()

    fun isFeedbackAsked(): Boolean = prefs.isFeedbackAsked()

    fun setFeedbackAsked(asked: Boolean) = prefs.setFeedbackAsked(asked)

    fun isFeedbackAutoSend(): Boolean = prefs.isFeedbackAutoSend()

    fun setFeedbackAutoSend(enabled: Boolean) = prefs.setFeedbackAutoSend(enabled)

    fun isFeedbackKindSent(
        kind: String,
        default: Boolean,
    ): Boolean = prefs.isFeedbackKindSent(kind, default)

    fun setFeedbackKindSent(
        kind: String,
        sent: Boolean,
    ) = prefs.setFeedbackKindSent(kind, sent)

    fun getFeedbackSentAt(kind: String): Long = prefs.getFeedbackSentAt(kind)

    fun setFeedbackSentAt(
        kind: String,
        at: Long,
    ) = prefs.setFeedbackSentAt(kind, at)

    /** Desktop writes its preferences to the disk now; Android's are written by themselves, each change as it is made. */
    fun flush() = Unit

    /** Null goes back to the default layout. */
    fun setHomeWidgetsLayout(layout: String?) {
        sp.edit().apply { if (layout == null) remove(KEY_HOME_WIDGETS_LAYOUT) else putString(KEY_HOME_WIDGETS_LAYOUT, layout) }.apply()
        _homeWidgetsLayoutFlow.value = layout
    }

    operator fun <T> get(setting: Setting<T>): T = stateOf(setting).flow.value

    fun <T> flow(setting: Setting<T>): StateFlow<T> = stateOf(setting).flow.asStateFlow()

    operator fun <T> set(
        setting: Setting<T>,
        value: T,
    ) {
        sp.edit().putString(setting.key, setting.codec.encode(value)).apply()
        stateOf(setting).flow.value = value
    }

    /** Back to the defaults of every setting of [group]. */
    fun reset(group: SettingsGroup) {
        val edit = sp.edit()
        group.all.forEach { edit.remove(it.key) }
        edit.apply()
        group.all.forEach { stateOf(it).reload(null) }
    }

    // A value as a string, whatever type stored it: Android stored some as numbers or booleans before
    private fun read(key: String): String? = sp.all[key]?.toString()

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateOf(setting: Setting<T>): TypedSettingState<T> =
        synchronized(typedSettings) {
            typedSettings.getOrPut(setting.key) {
                TypedSettingState(setting, MutableStateFlow(read(setting.key)?.let(setting.codec.decode) ?: setting.default))
            } as TypedSettingState<T>
        }

    private class TypedSettingState<T>(
        val setting: Setting<T>,
        val flow: MutableStateFlow<T>,
    ) {
        fun reload(raw: String?) {
            flow.value = raw?.let(setting.codec.decode) ?: setting.default
        }
    }

    companion object {
        private const val KEY_HOME_WIDGETS_LAYOUT = "home_widgets_layout"

        /** A Home widget's own settings are saved under `home_widget.<widgetId>.<name>` (WidgetSettings). */
        const val HOME_WIDGET_SETTINGS_PREFIX = "home_widget."
    }
}

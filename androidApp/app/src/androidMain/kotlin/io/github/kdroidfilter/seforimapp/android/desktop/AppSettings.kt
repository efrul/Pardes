// Android's side of desktop's core/settings/AppSettings.kt (Zayit's: every setting of the app, in the computer's
// preferences), for Pardes desktop's files that Android compiles as they are (StartOffers, SemanticPackPrompt,
// SefariaPack): the same class, in the same package, with the settings they read, Android's own (AppPrefs), and the
// typed settings (desktop's Setting.kt) in the same preferences, as the strings desktop stores, under desktop's keys.
package io.github.kdroidfilter.seforimapp.core.settings

import android.content.Context
import android.content.SharedPreferences
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The settings desktop's shared files read, in Android's preferences ([AppPrefs]). Its typed settings follow a change
 * made behind their back (a backup restored) through a preference listener.
 */
class AppSettings(
    context: Context,
    private val prefs: AppPrefs,
) {
    private val sp: SharedPreferences = context.getSharedPreferences(AppPrefs.PREFS_NAME, Context.MODE_PRIVATE)

    private val typedSettings = HashMap<String, TypedSettingState<*>>()

    // Held here: SharedPreferences keeps its listeners weakly
    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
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
}

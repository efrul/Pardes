package io.github.kdroidfilter.seforimapp.features.settings.daf

import com.russhwolf.settings.PropertiesSettings
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a book opened anew opens in its daf: as the view last chosen, always, or never. */
class DafOpenSettingsTest {
    private val store = PropertiesSettings(Properties())

    @Test
    fun `by default a book opens in the daf only when the daf was the view last chosen`() {
        val settings = AppSettings(store)
        assertNull(settings[DafOpenSettings.mode])
        assertFalse(opensInDaf(settings))
        settings.setLastViewDaf(true)
        assertTrue(opensInDaf(settings))
        settings.setLastViewDaf(false)
        assertFalse(opensInDaf(settings))
    }

    @Test
    fun `always, a book opens in the daf whatever the view last chosen, after a restart too`() {
        val settings = AppSettings(store)
        settings[DafOpenSettings.mode] = DafOpenMode.ALWAYS
        settings.setLastViewDaf(false)
        assertTrue(opensInDaf(settings))
        assertTrue(opensInDaf(AppSettings(store)))
    }

    @Test
    fun `never, a book opens as its text even when the daf was the view last chosen`() {
        val settings = AppSettings(store)
        settings[DafOpenSettings.mode] = DafOpenMode.NEVER
        settings.setLastViewDaf(true)
        assertFalse(opensInDaf(settings))
        assertFalse(opensInDaf(AppSettings(store)))
    }
}

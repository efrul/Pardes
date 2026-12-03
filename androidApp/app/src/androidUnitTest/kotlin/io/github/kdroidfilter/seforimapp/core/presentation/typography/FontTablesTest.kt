package io.github.kdroidfilter.seforimapp.core.presentation.typography

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** A font's family's name and its letters, read from its own name and cmap tables (UserFontFiles, on Android). */
class FontTablesTest {
    // A font the app ships, as a user font's file would be
    private val noto = File("src/androidMain/res/font/notoserifhebrew.ttf")

    @Test
    fun `a font's family is the name its name table gives it`() {
        assertEquals("Noto Serif Hebrew", fontFamilyName(noto))
    }

    @Test
    fun `a Hebrew font has the alef, and no letter it does not draw`() {
        assertNotEquals(0, glyphOf(noto, 0x05D0))
        assertEquals(0, glyphOf(noto, 0x4E00))
    }
}

package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.LibraryPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceLinkTest {
    private fun places(source: String) = sourcePlaces("zayit://ref/$source")

    @Test
    fun `a perek and a pasuk of the Tanakh are at the library's headings and references`() {
        assertEquals(listOf(LibraryPlace("בראשית", toc = listOf("פרק כג"))), places("Genesis.23"))
        assertEquals(listOf(LibraryPlace("תהילים", toc = listOf("פרק קיט"), ref = "תהילים קיט, קה")), places("Psalms.119.105"))
        assertEquals(listOf("פרק טו"), places("Exodus.15").single().toc)
    }

    @Test
    fun `an amud of the Bavli is at its heading, and an amud ב that is not there at amud א`() {
        assertEquals(listOf(LibraryPlace("שבת", toc = listOf("דף לא."))), places("Shabbat.31a"))
        assertEquals(places("Shabbat.31a"), places("Shabbat.31"))
        assertEquals(listOf(listOf("דף סד:"), listOf("דף סד.")), places("Berakhot.64b").map { it.toc })
    }

    @Test
    fun `a range is at its first place, and a part of an amud at the amud`() {
        assertEquals(places("Genesis.23.2"), places("Genesis.23.2-5"))
        assertEquals(places("Shabbat.31a"), places("Shabbat.31a-b"))
        assertEquals(places("Shabbat.31b"), places("Shabbat.31b.4"))
    }

    @Test
    fun `a book alone opens at its beginning, its name written with spaces, underscores or encoded`() {
        assertEquals(listOf(LibraryPlace("רות")), places("Ruth"))
        assertEquals(listOf(LibraryPlace("בבא מציעא")), places("Bava_Metzia"))
        assertEquals(places("Bava_Metzia.29b"), places("Bava%20Metzia.29b"))
        assertEquals("שמואל ב", places("II_Samuel.7").single().bookTitle)
    }

    @Test
    fun `what names no source has no place`() {
        for (source in listOf("", "Mishnah_Berakhot.1", "Genesis.x", "Genesis.0", "Shabbat.31c", "Shabbat.", "%zz")) {
            assertTrue(places(source).isEmpty(), source)
        }
        assertTrue(sourcePlaces("zayit://book/5").isEmpty())
        assertFalse(isSourceLink("zayit://book/5"))
        // Desktop's links leave it alone, so it is looked for only when it is none of them
        assertNull(parseZayitDeepLink("zayit://ref/Genesis.23"))
    }

    @Test
    fun `every book of the Tanakh and every masechta has a title of its own`() {
        assertEquals(39, TANAKH.values.toSet().size)
        assertEquals(37, MASECHTOS.values.toSet().size)
        assertTrue((TANAKH.values intersect MASECHTOS.values.toSet()).isEmpty())
    }
}

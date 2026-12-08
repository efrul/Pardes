package io.github.kdroidfilter.seforimapp.features.home.widgets

import io.github.kdroidfilter.seforimapp.testAppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Home's search bar and book shortcuts: above the widgets as they were, or on the grid like a widget. */
class HomePartsTest {
    @Test
    fun `a Home with no layout saved has the parts at the top and the widgets below them`() {
        val layout = decodeHomeLayout(null, logoShown = true)
        assertEquals(CellRect(0, 0, HOME_GRID_COLUMNS, 1), layout.first { it.widget.id == "home_shortcuts" }.cell)
        assertEquals(CellRect(4, 1, 12, 3), layout.first { it.widget.id == "home_logo" }.cell)
        assertEquals(CellRect(4, 4, 12, 1), layout.first { it.widget.id == "search_bar" }.cell)
        // The widgets as they were, five rows down
        assertEquals(
            homeWidgets.map {
                it.cell.y + 5
            },
            layout.filter { it.widget.id !in HOME_PART_IDS }.map { it.cell.y },
        )
        assertTrue(layout.all { p -> layout.none { it !== p && it.cell.overlaps(p.cell) } })
    }

    @Test
    fun `with the big name hidden the parts take two rows`() {
        val layout = decodeHomeLayout(null, logoShown = false)
        assertTrue(layout.none { it.widget.id == "home_logo" })
        assertEquals(CellRect(4, 1, 12, 1), layout.first { it.widget.id == "search_bar" }.cell)
        assertEquals(
            homeWidgets.map {
                it.cell.y + 2
            },
            layout.filter { it.widget.id !in HOME_PART_IDS }.map { it.cell.y },
        )
    }

    @Test
    fun `arranging keeps the parts where they were placed, and arranges the cards under them`() {
        val pitch = CellPitch(MAX_GRID_WIDTH)
        val (a, b) = homeWidgets.map { it.widget }
        val parts = decodeHomeLayout(null, logoShown = true).filter { it.widget.id in HOME_PART_IDS }
        val cells = { l: List<WidgetPlacement> -> l.filter { it.widget.id in HOME_PART_IDS }.map { it.widget.id to it.cell }.toSet() }
        // A card dragged in among the parts
        val layout =
            parts +
                WidgetPlacement(a, CellRect(0, 2, a.defaultSpan.w, a.defaultSpan.h)) +
                WidgetPlacement(b, CellRect(0, 9, b.defaultSpan.w, b.defaultSpan.h))
        val arranged = layout.arranged(pitch)
        assertEquals(cells(layout), cells(arranged))
        val partsBottom = arranged.filter { it.widget.id in HOME_PART_IDS }.maxOf { it.cell.bottom }
        assertTrue(arranged.filter { it.widget.id !in HOME_PART_IDS }.all { it.cell.y >= partsBottom })
        assertEquals(layout.map { it.widget.id }, arranged.map { it.widget.id })
    }

    @Test
    fun `a layout saved with a later mark of the parts is read as it is`() {
        val raw = "home_shortcuts@0,0,20,1;search_bar@4,1,12,1;separator_1@0,2,20,1;zmanim@0,3,13,4;home_parts@3"
        val layout = decodeHomeLayout(raw, true)
        assertEquals(setOf("home_shortcuts", "search_bar", "zmanim"), layout.map { it.widget.id }.toSet())
        assertEquals(3, layout.first { it.widget.id == "zmanim" }.cell.y)
    }

    @Test
    fun `a layout saved before the parts were widgets gets them at the top, and one saved since is as it is`() {
        val before = "zmanim@0,0,13,4;earth@13,0,7,4"
        assertTrue(decodeHomeLayout(before, true).any { it.widget.id == "search_bar" })
        // Saved by the Home since: the mark says what is there is all there is, a part removed stays removed
        val since = encodeLayout(homeWidgets)
        assertTrue(since.endsWith(HOME_PARTS_MARK))
        assertEquals(homeWidgets, decodeHomeLayout(since, true))
        assertEquals(homeWidgets, decodeLayout(since))
    }

    @Test
    fun `a part is saved and read back with its area`() {
        val layout =
            homeWidgets +
                WidgetPlacement(ShortcutsWidget, CellRect(0, 9, 20, 1)) +
                WidgetPlacement(LogoWidget, CellRect(2, 10, 8, 2)) +
                WidgetPlacement(SearchBarWidget, CellRect(4, 12, 12, 2))
        val read = decodeHomeLayout(encodeLayout(layout), true)
        assertEquals(CellRect(0, 9, 20, 1), read.first { it.widget.id == "home_shortcuts" }.cell)
        assertEquals(CellRect(2, 10, 8, 2), read.first { it.widget.id == "home_logo" }.cell)
        assertEquals(CellRect(4, 12, 12, 2), read.first { it.widget.id == "search_bar" }.cell)
    }

    @Test
    fun `the logo switch removes the big name from the layout and adds it again`() {
        val appSettings = testAppSettings()
        val layout = HomeWidgetsLayout(appSettings)
        appSettings.setHomeWidgetsLayout(encodeLayout(layout.current()))
        appSettings.showHomeLogo(false)
        assertTrue(layout.current().none { it.widget.id == "home_logo" })
        assertTrue(layout.current().any { it.widget.id == "search_bar" })
        appSettings.showHomeLogo(true)
        assertTrue(layout.current().any { it.widget.id == "home_logo" })
        // A layout saved before the parts were widgets takes the name from the setting
        appSettings.setHomeWidgetsLayout("zmanim@0,0,13,4")
        appSettings.showHomeLogo(false)
        assertTrue(layout.current().none { it.widget.id == "home_logo" })
    }

    @Test
    fun `a part is removed and added again as a widget is, and moved and resized`() {
        val appSettings = testAppSettings()
        val layout = HomeWidgetsLayout(appSettings)
        assertTrue(layout.current().any { it.widget.id == "search_bar" })
        val removed = layout.remove(SearchBarWidget)!!
        assertTrue(layout.current().none { it.widget.id in setOf("search_bar") })
        layout.restore(removed)
        assertTrue(layout.current().any { it.widget.id == "search_bar" })
        layout.remove(LogoWidget)
        assertTrue(layout.current().none { it.widget.id == "home_logo" })
        layout.add(LogoWidget)
        assertTrue(layout.current().any { it.widget.id == "home_logo" })
        layout.place(SearchBarWidget, CellRect(2, 30, 16, 2))
        assertEquals(CellRect(2, 30, 16, 2), layout.current().first { it.widget.id == "search_bar" }.cell)
    }

    @Test
    fun `the parts' areas are within their limits on the grid, whatever the width`() {
        val pitch = CellPitch(MAX_GRID_WIDTH)
        for (part in listOf(SearchBarWidget, ShortcutsWidget, LogoWidget)) {
            val area = part.clamp(CellRect(0, 0, part.defaultSpan.w, part.defaultSpan.h), pitch)
            assertTrue(area.w >= part.minSpan.w && area.right <= HOME_GRID_COLUMNS, part.id)
            assertTrue(area.h >= part.minRows(area.w, pitch), part.id)
        }
    }

    @Test
    fun `the shortcuts wrap to as many lines as the width asks, and are one row tall across the full grid`() {
        // Seven buttons of at most 130 dp, 8 dp apart, in a row padded 12 dp each side
        assertEquals(1, shortcutLines(1000f))
        assertEquals(2, shortcutLines(600f))
        assertEquals(7, shortcutLines(100f))
        assertEquals(58f, shortcutsHeight(1000f))
        assertTrue(shortcutsHeight(500f) > shortcutsHeight(1000f))
        // A full-width default is a single row, as the row above the widgets is
        assertEquals(1, ShortcutsWidget.minRows(HOME_GRID_COLUMNS, CellPitch(MAX_GRID_WIDTH)))
        assertFalse(ShortcutsWidget.minRows(8, CellPitch(MAX_GRID_WIDTH)) < 2)
    }

    @Test
    fun `fewer shortcuts wrap to fewer lines`() {
        assertEquals(1, shortcutLines(600f, 4))
        assertEquals(2, shortcutLines(600f, 7))
        assertEquals(shortcutsHeight(600f), shortcutsHeight(600f, 7))
        assertTrue(shortcutsHeight(600f, 4) < shortcutsHeight(600f, 7))
    }
}

package io.github.kdroidfilter.seforimapp.features.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** Where what the search from anywhere finds opens, by the keys held as it is chosen (request 96 of stage 3). */
class SearchAnywhereKeysTest {
    @Test
    fun `the keys held say where what was chosen opens, as a browser's address bar`() {
        assertEquals(OpensIn.Place, opensIn(ctrl = false, alt = false, shift = false, byEnter = true))
        assertEquals(OpensIn.NewTab, opensIn(ctrl = false, alt = true, shift = false, byEnter = true), "Alt+Enter")
        assertEquals(OpensIn.NewTab, opensIn(ctrl = true, alt = false, shift = false, byEnter = false), "Ctrl+click")
        assertEquals(OpensIn.Place, opensIn(ctrl = true, alt = false, shift = false, byEnter = true), "Ctrl+Enter is the bar's own")
        assertEquals(OpensIn.NewWindow, opensIn(ctrl = false, alt = false, shift = true, byEnter = false), "Shift+click")
        assertEquals(OpensIn.NewWindow, opensIn(ctrl = true, alt = false, shift = true, byEnter = true))
    }

    @Test
    fun `a key let go a moment before what was chosen opens still counts`() {
        val time = TestTimeSource()
        val held = HeldKeys(time::markNow)
        assertEquals(OpensIn.Place, held.opensIn())
        held.note(HeldKeys.Keys(alt = true))
        held.noteEnter()
        held.note(HeldKeys.Keys())
        time += 300.milliseconds
        assertEquals(OpensIn.NewTab, held.opensIn(), "Alt+Enter, Alt let go since")
        time += 2.seconds
        assertEquals(OpensIn.Place, held.opensIn(), "long ago")
        held.note(HeldKeys.Keys(ctrl = true))
        assertEquals(OpensIn.NewTab, held.opensIn(), "Ctrl held at a click")
        held.noteEnter()
        assertEquals(OpensIn.Place, held.opensIn(), "Ctrl+Enter")
    }
}

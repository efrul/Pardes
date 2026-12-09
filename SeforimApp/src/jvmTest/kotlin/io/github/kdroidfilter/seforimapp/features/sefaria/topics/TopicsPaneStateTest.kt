@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package io.github.kdroidfilter.seforimapp.features.sefaria.topics

import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentStateManager
import io.github.kdroidfilter.seforimapp.framework.session.TabPersistedState
import io.github.kdroidfilter.seforimapp.framework.session.TabPersistedStateStore
import kotlinx.serialization.protobuf.ProtoBuf
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The pane of the line's topics is each tab's own, as the references pane is: shown in one tab, closed in another,
 * kept with the tab when the session is restored, closed when the tab opens another book (request 113 of
 * docs/DESKTOP_STAGE3_PLAN.md: "כאשר עוברים בין כרטיסיות - הנושא לא ידאר פתוח בגלל הקודמת - כמו במראי מקומות").
 */
class TopicsPaneStateTest {
    @Test
    fun `the topics pane is the tab's own, kept with it and closed for another book`() {
        val store = TabPersistedStateStore()
        val first = BookContentStateManager("tab-a", store)
        val second = BookContentStateManager("tab-b", store)
        first.updateContent { copy(showTopics = true) }
        assertTrue(first.state.value.content.showTopics)
        assertFalse(second.state.value.content.showTopics, "another tab's pane stays closed")

        first.saveAllStates()
        val restored = BookContentStateManager("tab-a", store)
        assertTrue(restored.state.value.content.showTopics, "kept with the tab")
        // Through the session file's ProtoBuf, whose fields are numbered by their order
        val saved = assertNotNull(store.get("tab-a"))
        val bytes = ProtoBuf.encodeToByteArray(TabPersistedState.serializer(), saved)
        val read = ProtoBuf.decodeFromByteArray(TabPersistedState.serializer(), bytes)
        assertTrue(read.bookContent.showTopics)
        assertFalse(read.bookContent.scanView)

        first.resetForNewBook()
        assertFalse(first.state.value.content.showTopics, "closed when the tab opens another book, as the references")
    }
}

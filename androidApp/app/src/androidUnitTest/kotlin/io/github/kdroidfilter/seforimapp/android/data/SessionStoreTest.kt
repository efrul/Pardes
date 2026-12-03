package io.github.kdroidfilter.seforimapp.android.data

import io.github.kdroidfilter.seforim.tabs.SearchScope
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.Tab
import io.github.kdroidfilter.seforimapp.android.ui.TabState
import io.github.kdroidfilter.seforimapp.android.ui.WorkspaceSnapshot
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneDock
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneDrop
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneIds
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneSide
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.commentatorPaneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** The session file, read as it was written, and as an earlier build wrote it. */
class SessionStoreTest {
    private fun session(vararg scopes: SearchScope) =
        SavedSession(
            snapshots =
                mapOf(
                    "w" to
                        WorkspaceSnapshot(
                            scopes.mapIndexed { i, scope ->
                                Tab(id = "t$i", destination = Destination.Search("שבת", id = "s$i", scope = scope), title = "שבת")
                            },
                        ),
                ),
        )

    @Test
    fun `a search tab comes back where it searched`() {
        val saved = session(SearchScope.Global, SearchScope.Category(5, baseBooksOnly = true), SearchScope.Multi(listOf(1), listOf(2)))
        assertEquals(saved, SessionStore.decode(SessionStore.encode(saved)))
    }

    @Test
    fun `a session saved with Android's own scope, before desktop's, reads with desktop's`() {
        val saved = session(SearchScope.Global, SearchScope.Book(7), SearchScope.Toc(7, 9))
        val before =
            SessionStore.encode(saved).replace(
                "\"io.github.kdroidfilter.seforim.tabs.SearchScope.",
                "\"io.github.kdroidfilter.seforimapp.android.data.SearchScope.",
            )
        assertEquals(saved, SessionStore.decode(before))
    }

    @Test
    fun `a book tab comes back with its commentators in panes of their own, and a file from before them reads too`() {
        val tab = TabState(bookTitle = "בראשית", detachedCommentators = listOf("רש\"י", "רמב\"ן"))
        val saved = SavedSession(tabStates = mapOf("t0" to tab))
        assertEquals(saved, SessionStore.decode(SessionStore.encode(saved)))
        val before = SessionStore.decode("""{"tabStates":{"t0":{"bookTitle":"בראשית"}}}""")
        assertEquals(emptyList(), before.tabStates.getValue("t0").detachedCommentators)
    }

    @Test
    fun `each workspace's reader panes come back where its tablet docked them, and a file from before them reads too`() {
        val rashi = commentatorPaneId("רש\"י")
        val dock =
            PaneDock()
                .moved(PaneIds.REFERENCES, PaneDrop(PaneSide.Left, outer = true, index = 0))
                .moved(rashi, PaneDrop(PaneSide.Right, outer = false, index = 0))
        val saved = SavedSession(paneDocks = mapOf("w" to dock))
        assertEquals(saved, SessionStore.decode(SessionStore.encode(saved)))
        assertEquals(emptyMap(), SessionStore.decode("""{"workspaces":[]}""").paneDocks)
    }
}

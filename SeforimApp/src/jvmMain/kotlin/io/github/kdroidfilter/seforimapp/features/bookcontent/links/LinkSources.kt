package io.github.kdroidfilter.seforimapp.features.bookcontent.links

import androidx.compose.runtime.mutableStateMapOf
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforim.tabs.TabsState
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository

// Pardes (request 114 of docs/DESKTOP_STAGE3_PLAN.md: "לחיצה על קישורים מתוך הטקסט כמו פסוקים או גמרות ייפתחו בחלונית
// צד, גם בספר וגם מתוך תוצואת חיפוש, ורק עם קונטרול ולחציה יפתחו בכרטיסיה חדשה"): a link of the texts, a verse the
// Talmud quotes or a passage a note points to, read in a pane beside the text or the search's results of the tab it was
// clicked in, as the search reads its selected result in its preview; Ctrl (⌘) and a click open it in a new tab, as
// every click did before. The source each tab reads, apart from its drawing (LinkSourcePane.kt).

/**
 * The source a link of the texts was followed to in each tab, by the tab's id, read in the tab's link pane
 * (LinkSourcePane): a tab's own, none until a link is clicked there. Kept while the app runs.
 */
@Inject
@SingleIn(AppScope::class)
class LinkSources(
    private val repository: SeforimRepository,
) {
    private val shown = mutableStateMapOf<String, PeekSource>()

    /** The source the tab [tabId] reads in its link pane, null while it reads none. */
    fun of(tabId: String): PeekSource? = shown[tabId]

    /** The line [lineId] read in the link pane of the tab [tabId], named by its book and its place; false for no line. */
    suspend fun show(
        tabId: String,
        lineId: Long,
    ): Boolean {
        val line = repository.getLine(lineId) ?: return false
        val book = repository.getBookCore(line.bookId)?.title.orEmpty()
        val place =
            line.heRef
                ?.removePrefix(book)
                ?.trimStart(',', ' ')
                .orEmpty()
        shown[tabId] = PeekSource(line.bookId, line.id, line.lineIndex, book, place)
        return true
    }

    /** The link pane of the tab [tabId] closed. */
    fun close(tabId: String) {
        shown.remove(tabId)
    }
}

/**
 * The tab of [tabs] whose link pane a link clicked now is read in: the one selected, where the reader's panes are drawn
 * (a book's tab, a search's, the home's); none when [newTab] (Ctrl or ⌘ held), nor for any other tab, where the link
 * opens in a new tab, as before.
 */
fun linkPaneTab(
    tabs: TabsState,
    newTab: Boolean,
): String? {
    val destination = tabs.tabs.getOrNull(tabs.selectedTabIndex)?.destination ?: return null
    val reader = destination is TabsDestination.Home || destination is TabsDestination.BookContent || destination is TabsDestination.Search
    return destination.tabId.takeIf { reader && !newTab }
}

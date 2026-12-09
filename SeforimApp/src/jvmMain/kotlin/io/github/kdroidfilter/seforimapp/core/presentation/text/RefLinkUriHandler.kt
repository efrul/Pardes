package io.github.kdroidfilter.seforimapp.core.presentation.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforim.tabs.TabsViewModel
import io.github.kdroidfilter.seforimapp.features.bookcontent.links.linkPaneTab
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.launch
import java.util.UUID

private const val REF_LINK_PREFIX = "seforim://line/"

/** The line a citation link of the texts points to (`seforim://line/<id>`), or null for any other URI. */
internal fun refLinkLineId(uri: String): Long? =
    uri.takeIf { it.startsWith(REF_LINK_PREFIX) }?.removePrefix(REF_LINK_PREFIX)?.toLongOrNull()

/**
 * Opens the citation links of the texts in a new tab of [tabsViewModel]; any other URI goes to the platform handler.
 * Pardes (request 114 of stage 3): in the link pane of the tab selected, a book's or a search's (LinkSources), and in a
 * new tab with Ctrl (⌘) held, read when the click comes, as the search's tabs read it.
 */
@Composable
fun rememberRefLinkUriHandler(tabsViewModel: TabsViewModel): UriHandler {
    val platform = LocalUriHandler.current
    val repository = LocalAppGraph.current.repository
    val sefariaWindows = LocalAppGraph.current.sefariaWindows
    val linkSources = LocalAppGraph.current.linkSources
    val window = LocalWindowInfo.current
    val scope = rememberCoroutineScope()
    return remember(platform, repository, tabsViewModel, scope, sefariaWindows, linkSources, window) {
        object : UriHandler {
            override fun openUri(uri: String) {
                // Pardes: a sage's name in the Mishnah or the Talmud opens its page (SageLinks)
                SefariaWindows.sageOf(uri)?.let { return sefariaWindows.openSage(it) }
                val lineId = refLinkLineId(uri) ?: return platform.openUri(uri)
                val keys = window.keyboardModifiers
                val paneTab = linkPaneTab(tabsViewModel.state.value, newTab = keys.isCtrlPressed || keys.isMetaPressed)
                scope.launch {
                    if (paneTab != null && linkSources.show(paneTab, lineId)) return@launch
                    val line = repository.getLine(lineId) ?: return@launch
                    tabsViewModel.openTab(
                        TabsDestination.BookContent(bookId = line.bookId, tabId = UUID.randomUUID().toString(), lineId = line.id),
                    )
                }
            }
        }
    }
}

package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.android.ui.Destination
import java.net.URLDecoder
import java.net.URLEncoder

// Android variant of Pardes desktop's core/deeplink/DesktopLink.kt (1da53fc2): a whole workspace ("מרחב", desktop's
// virtual desktop) as one link, in desktop's form and with its limits, so a link copied on the computer opens on the
// phone, and the other way. Desktop's tabs and session types are its own: the link is read and written here over
// Android's tab links ([toShareLink], [parseZayitDeepLink]), which are desktop's.

private const val PREFIX = "$ZAYIT_SCHEME://"
private const val DESKTOP = "desktop/"
private const val TAB = "t="
private const val SELECTED = "s="

/** The most tabs a workspace's link carries: its first ones, in their order. */
const val MAX_LINKED_TABS = 40

// The longest name the workspaces' menu shows (desktop's DesktopSwitcher MAX_DESKTOP_NAME_LENGTH)
private const val MAX_NAME_LENGTH = 8

/**
 * A whole workspace as one link: its name and its tabs, each one's own link without the scheme, and the tab selected
 * when it is not the first:
 *
 *  - zayit://desktop/<url-encoded name>?t=book/<bookId>/line/<lineId>&t=search/<url-encoded query>&s=1
 *
 * Pasted into the search bar, it opens a new workspace of that name with those tabs ([parseWorkspaceLink]). The ids
 * are the library's, as in a tab's link: the same content on any device with the same library.
 */
data class WorkspaceLink(
    val name: String,
    val tabs: List<Destination>,
    val selected: Int = 0,
)

/**
 * The link of a workspace named [name] whose tabs have the links [tabLinks] (null for a tab without one: the Home, the
 * history), the tab at [selected] shown; null when none of them can be linked to. Tabs without a link are left out, and
 * those past [MAX_LINKED_TABS].
 */
fun workspaceShareLink(
    name: String,
    tabLinks: List<String?>,
    selected: Int = 0,
): String? {
    val linked = tabLinks.withIndex().mapNotNull { (index, link) -> link?.let { index to it } }.take(MAX_LINKED_TABS)
    if (linked.isEmpty()) return null
    val shown = linked.indexOfFirst { it.first == selected }
    return buildString {
        append(PREFIX).append(DESKTOP).append(URLEncoder.encode(name, "UTF-8"))
        linked.forEachIndexed { at, (_, link) -> append(if (at == 0) '?' else '&').append(TAB).append(link.removePrefix(PREFIX)) }
        if (shown > 0) append('&').append(SELECTED).append(shown)
    }
}

/**
 * The workspace [uri] links to; null when it is no workspace's link, or one without a tab this app knows how to open.
 * Whether the library has the books is the caller's to check.
 */
fun parseWorkspaceLink(uri: String): WorkspaceLink? {
    if (!uri.startsWith(PREFIX + DESKTOP)) return null
    val rest = uri.removePrefix(PREFIX + DESKTOP)
    val parts = rest.substringAfter('?', "").split('&')
    val tabs = parts.filter { it.startsWith(TAB) }.mapNotNull { parseZayitDeepLink(PREFIX + it.removePrefix(TAB)) }.take(MAX_LINKED_TABS)
    if (tabs.isEmpty()) return null
    val name = runCatching { URLDecoder.decode(rest.substringBefore('?'), "UTF-8") }.getOrDefault("")
    val selected = parts.firstOrNull { it.startsWith(SELECTED) }?.removePrefix(SELECTED)?.toIntOrNull() ?: 0
    return WorkspaceLink(name.trim().take(MAX_NAME_LENGTH), tabs, selected.coerceIn(0, tabs.lastIndex))
}

package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes

// Pardes: the id of a commentator's pane (ReaderPane.Commentator) and its name back, kept apart from ReaderPanes.kt:
// Pardes for Android compiles them as they are, for the panes a finger moves on a tablet.

private const val COMMENTATOR_ID_PREFIX = "commentator-"

/**
 * The stable id of [name]'s pane: its UTF-8 bytes in hex, so any name (Hebrew, quotes, spaces) gives a plain id and
 * the id gives the name back ([commentatorNameOf]).
 */
fun commentatorPaneId(name: String): String =
    COMMENTATOR_ID_PREFIX + name.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

/** The commentator whose pane id is [paneId], null for an id that is no commentator's. */
fun commentatorNameOf(paneId: String): String? {
    val hex = paneId.removePrefix(COMMENTATOR_ID_PREFIX)
    if (hex.length == paneId.length || hex.isEmpty() || hex.length % 2 != 0) return null
    val bytes = hex.chunked(2).map { it.toIntOrNull(16)?.toByte() ?: return null }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

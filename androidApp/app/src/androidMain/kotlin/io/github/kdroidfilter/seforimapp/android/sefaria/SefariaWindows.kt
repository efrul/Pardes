// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SefariaWindows.kt (f80c87c3, 14d7ed23,
// 1992779e), same package and name. Android: the topics' and the persons' tools are pages over the tabs (Overlay.Tool)
// where desktop opens tool windows, so SefariaWindows is an object that asks the app's AppViewModel for the page, and what
// was asked for waits in a flow until the page takes it (desktop's count of asks). Desktop's SefariaSettings, the setting
// of the line's topics' pane, is AppPrefs.topicsPaneShown here.
package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.android.ui.AppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.Overlay
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import kotlinx.coroutines.flow.MutableStateFlow

/** A topic asked for: [id], on its sources in [book] when one is given. */
internal data class TopicAsk(
    val id: Int,
    val book: String? = null,
)

/**
 * The pages of Sefaria's topics and persons, opened on a topic or a person from outside them (the reader's pane, a name
 * in the Talmud, the search): what was asked for waits here for the page to take it.
 */
object SefariaWindows {
    internal val topic = MutableStateFlow<TopicAsk?>(null)
    internal val sage = MutableStateFlow<Int?>(null)

    /** Opens the topics' page on topic [id], on its sources in [book] when one is given. */
    fun openTopic(
        appVm: AppViewModel,
        id: Int,
        book: String? = null,
    ) {
        topic.value = TopicAsk(id, book)
        appVm.push(Overlay.Tool(ToolKind.Topics))
    }

    /** Opens the persons' page on person [id] (or a name Sefaria could not tell between persons). */
    fun openSage(
        appVm: AppViewModel,
        id: Int,
    ) {
        sage.value = id
        appVm.push(Overlay.Tool(ToolKind.Sages))
    }

    /** A name's link in the Talmud (`seforim://sage/<id>`, SageLinks), as the reader's links are written. */
    const val SAGE_LINK = "seforim://sage/"

    /** The person a name's link points to, or null for any other URI. */
    fun sageOf(uri: String): Int? = uri.takeIf { it.startsWith(SAGE_LINK) }?.removePrefix(SAGE_LINK)?.toIntOrNull()
}

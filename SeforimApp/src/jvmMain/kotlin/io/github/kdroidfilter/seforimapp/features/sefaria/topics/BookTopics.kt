package io.github.kdroidfilter.seforimapp.features.sefaria.topics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// Pardes (request 105 of docs/DESKTOP_STAGE3_PLAN.md: "לספר שאין לו נושאים - לא יהיה ניתן ללחוץ על הכפתור שלו - כמו
// שיש לשאר המתגים"): whether a book has a line Sefaria's topics are about, for the topics pane's button.

/** The books read, by the data they were read in ([SefariaData.revision]) and their id: whether each has topics. */
private val known = ConcurrentHashMap<Pair<Int, Long>, Boolean>()

/**
 * Whether book [bookId] has a line that a topic of Sefaria's is about, read once a book; null while it is read, and
 * while the library's folder has no file of Sefaria's data (the pane offers its download then).
 */
@Composable
internal fun rememberBookHasTopics(bookId: Long?): Boolean? {
    val lines = LocalAppGraph.current.sefariaLines
    val revision by SefariaData.revision.collectAsState()
    // Each book its own state, the one before not shown for it while it is read
    val has = remember(bookId, revision) { mutableStateOf(bookId?.let { known[revision to it] }) }
    LaunchedEffect(has) {
        val id = bookId ?: return@LaunchedEffect
        if (has.value != null) return@LaunchedEffect
        val topics = withContext(Dispatchers.IO) { SefariaData.current()?.topics } ?: return@LaunchedEffect
        val heRefs = lines.heRefsOf(id)
        has.value = withContext(Dispatchers.IO) { topics.anyOf(heRefs) }.also { known[revision to id] = it }
    }
    return has.value
}

package io.github.kdroidfilter.seforimapp.features.sefaria.topics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// Pardes (request 105 of docs/DESKTOP_STAGE3_PLAN.md: "לספר שאין לו נושאים - לא יהיה ניתן ללחוץ על הכפתור שלו - כמו
// שיש לשאר המתגים"): whether a book has a line Sefaria's topics are about, for the topics pane's button; and whether the
// line selected has one (request 113: "כאשר אין נושא - לא יוצג אפשרות פתיחת נושא כמו שאר הכפתורים").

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

/**
 * Whether the [line] has a topic of Sefaria's, as the pane reads them (LineTopicsPane): read for each line selected, the
 * last line's answer kept while it is, as the other buttons' (EndVerticalBar); null for no line, and while the library's
 * folder has no file of Sefaria's data (the pane offers its download then).
 */
@Composable
internal fun rememberLineHasTopics(line: Line?): Boolean? {
    val revision by SefariaData.revision.collectAsState()
    val heRef = line?.heRef?.takeIf { it.isNotBlank() }
    val has by produceState<Boolean?>(null, line?.id, heRef, revision) {
        if (line == null) {
            value = null
            return@produceState
        }
        val topics = withContext(Dispatchers.IO) { SefariaData.current()?.topics }
        value =
            when {
                topics == null -> null
                heRef == null -> false
                else -> withContext(Dispatchers.IO) { topics.of(heRef).isNotEmpty() }
            }
    }
    return has
}

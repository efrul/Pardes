// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/area/SearchArea.kt (239180bc, f5f06ac0,
// b355c747, fce2c7d4), same package and names. Android: where desktop docks it in a pane of its own, the area stands where the
// book's or author's panel stood: at the top of the passage's pane beside the results on a tablet, at the head of the
// results on a phone; one column, so no [wide] row of desktop's dock under the results. Drawn with the app's colours
// for touch. What it shows, in what order and why, is desktop's: SearchFacets, and SefariaNamed and
// facetsOf (SefariaNamed.kt), which the build compiles as they are (syncDesktopSearch).
package io.github.kdroidfilter.seforimapp.features.search.area

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.search.readingSecondary
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.generationLabel
import io.github.kdroidfilter.seforimapp.framework.search.CommonSource
import io.github.kdroidfilter.seforimapp.icons.Book
import io.github.kdroidfilter.seforimapp.icons.BootstrapPersonLines
import io.github.kdroidfilter.seforimapp.icons.Contextual_token
import io.github.kdroidfilter.seforimapp.icons.WritingHand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pardes: the area beside a search's results (the design's ד with ב): what the query names, a book, an author, a person
 * or a topic of Sefaria's, one person's faces together (SearchFacets), the first in full and the others on its "also"
 * line, where a tap shows one in full; then the sources the first results link to (docs/COMMON_SOURCES_PLAN.md), each
 * with its text, shown in the preview by a tap ([onShowSource]), as a result is. A book or an author is shown in the
 * book's or author's panel ([panel]), with the rest of the area inside it. Nothing when the query names nothing and no
 * source is common to its results.
 */
@Composable
fun SearchArea(
    query: String,
    entity: SearchEntity?,
    sources: List<CommonSource>,
    onShowSource: (CommonSource) -> Unit,
    modifier: Modifier = Modifier,
    panel: @Composable (entity: SearchEntity, extra: @Composable ColumnScope.() -> Unit) -> Unit,
) {
    // Read again once Sefaria's data is put in place or taken out (SefariaPack)
    val revision by SefariaData.revision.collectAsState()
    val named by produceState<SefariaNamed?>(null, query, revision) {
        value = withContext(Dispatchers.IO) { SefariaNamed.of(query.trim()) }
    }
    val entities = remember(query, entity, named) { SearchFacets.entities(facetsOf(query, entity, named)) }
    // The entity shown in full, picked on the "also" line; the first until one is
    var picked by remember(entities) { mutableStateOf<Facet?>(null) }
    val shown = entities.firstOrNull { it.main == picked } ?: entities.firstOrNull()
    val also: @Composable ColumnScope.() -> Unit = {
        AlsoLine(entities.filter { it != shown }, entity, named) { picked = it.main }
    }
    val rest: @Composable ColumnScope.() -> Unit = {
        also()
        SourcesPart(sources, onShowSource, first = shown == null)
    }
    Column(modifier) {
        when {
            shown == null -> if (sources.isNotEmpty()) AreaCard(rest)
            entity != null && shown.main.kind in ZAYIT_KINDS ->
                panel(entity) {
                    PersonFacets(shown, named)
                    rest()
                }
            else ->
                AreaCard {
                    SefariaEntity(shown, named)
                    rest()
                }
        }
    }
}

/**
 * Whether the area of [query] shows anything: its [entity], its [sources], or a person or a topic of Sefaria's it names
 * (desktop's rememberSearchAreaShown, in its SearchAreaPane.kt, which also keeps a tab's pane open while it settles).
 */
@Composable
fun rememberSearchAreaShown(
    query: String,
    entity: SearchEntity?,
    sources: List<CommonSource>,
): Boolean {
    val revision by SefariaData.revision.collectAsState()
    val named by produceState(false, query, revision) {
        value = query.isNotBlank() && withContext(Dispatchers.IO) { SefariaNamed.of(query.trim())?.any == true }
    }
    return entity != null || named || sources.isNotEmpty()
}

// A card of the passage's pane, as the panel of a book or an author
@Composable
private fun AreaCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Zayit.colors.panel)
            .border(1.dp, Zayit.colors.panelBorder, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

// A person or a topic of Sefaria's shown in full
@Composable
private fun ColumnScope.SefariaEntity(
    shown: AreaEntity,
    named: SefariaNamed?,
) {
    if (named == null) return
    val sage = named.sage
    val topic = named.topic
    when {
        shown.main.kind == FacetKind.SAGE && sage != null ->
            SageDetails(sage, topic?.takeIf { shown.facet(FacetKind.TOPIC) != null }, named.sages, named.topics)
        topic != null -> TopicDetails(topic, named.topics)
    }
}

// The faces of Sefaria's of an author shown in the author's panel: a line each, with the way to its page
@Composable
private fun ColumnScope.PersonFacets(
    shown: AreaEntity,
    named: SefariaNamed?,
) {
    if (named == null) return
    val sage = named.sage?.takeIf { shown.facet(FacetKind.SAGE) != null }
    val topic = named.topic?.takeIf { shown.facet(FacetKind.TOPIC) != null }
    if (sage == null && topic == null) return
    sage?.let { SageLine(it) }
    topic?.let { TopicLine(it, named.topics) }
    Text(SEARCH_AREA_SEFARIA_CREDIT, fontSize = 11.sp, color = readingSecondary())
}

/** The other entities the query names, a tap on one showing it in full in place of the one shown. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlsoLine(
    others: List<AreaEntity>,
    entity: SearchEntity?,
    named: SefariaNamed?,
    onPick: (AreaEntity) -> Unit,
) {
    if (others.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(SEARCH_AREA_ALSO, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = readingSecondary())
        others.forEach { other -> AlsoPill(other.main, entity, named) { onPick(other) } }
    }
}

// One of them as a pill: its kind, its name and what it holds
@Composable
private fun AlsoPill(
    facet: Facet,
    entity: SearchEntity?,
    named: SefariaNamed?,
    onClick: () -> Unit,
) {
    val (icon, words) = pillOf(facet, entity, named) ?: return
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .border(1.dp, Zayit.colors.panelBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = readingSecondary(), modifier = Modifier.size(14.dp))
        Text(words.joinToString(" · "), fontSize = 13.sp, color = Zayit.colors.text, maxLines = 1)
    }
}

private fun pillOf(
    facet: Facet,
    entity: SearchEntity?,
    named: SefariaNamed?,
): Pair<ImageVector, List<String>>? =
    when (facet.kind) {
        FacetKind.BOOK -> (entity as? SearchEntity.BookEntity)?.let { Book to listOf(SEARCH_AREA_KIND_BOOK, it.book.title) }
        FacetKind.AUTHOR ->
            (entity as? SearchEntity.AuthorEntity)?.details?.let {
                WritingHand to listOf(SEARCH_AREA_KIND_AUTHOR, AuthorNames.display(it.name), AUTHOR_BOOKS_COUNT.format(it.books.size))
            }
        FacetKind.SAGE ->
            named?.sage?.let { BootstrapPersonLines to listOfNotNull(SEARCH_AREA_KIND_SAGE, it.name, generationLabel(it.generation)) }
        FacetKind.TOPIC ->
            named?.let { n ->
                n.topic?.let {
                    val count = SEARCH_AREA_TOPIC_SOURCES.format(n.topics.sourceCount(it.id))
                    Contextual_token to listOf(SEARCH_AREA_KIND_TOPIC, it.name, count)
                }
            }
    }

// Desktop's strings (search_area_also, search_area_kind_*, search_area_topic_sources, author_books_count)
private const val SEARCH_AREA_ALSO = DesktopStrings.searchAreaAlso
private const val SEARCH_AREA_KIND_BOOK = DesktopStrings.searchAreaKindBook
private const val SEARCH_AREA_KIND_AUTHOR = DesktopStrings.searchAreaKindAuthor
private const val SEARCH_AREA_TOPIC_SOURCES = DesktopStrings.searchAreaTopicSources
private const val AUTHOR_BOOKS_COUNT = DesktopStrings.authorBooksCount

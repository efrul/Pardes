// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/area/AreaSources.kt (f5f06ac0, 2ec10632),
// same package and names. Android: drawn with the app's colours and the book's font, for touch (desktop's place is
// underlined under the pointer); a tap shows the source in the preview beside the results, or opens it where there is
// none (a phone). [asResult] is desktop's word for word.
package io.github.kdroidfilter.seforimapp.features.search.area

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.search.readingSecondary
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.theme.ZayitFonts
import io.github.kdroidfilter.seforimapp.framework.search.CommonSource
import io.github.kdroidfilter.seforimapp.icons.Link
import io.github.kdroidfilter.seforimlibrary.core.models.SearchResult

/**
 * The sources the first results link to (docs/COMMON_SOURCES_PLAN.md), each its place and its text, a tap showing it
 * in the preview beside the results ([onShow]), as a tap on a result does; under a divider when the area shows
 * something above them.
 */
@Composable
internal fun ColumnScope.SourcesPart(
    sources: List<CommonSource>,
    onShow: (CommonSource) -> Unit,
    first: Boolean,
) {
    if (sources.isEmpty()) return
    val grey = readingSecondary()
    if (!first) Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(Zayit.colors.divider))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Link, contentDescription = null, tint = grey, modifier = Modifier.size(16.dp))
        Text(SEARCH_AREA_SOURCES, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = grey)
    }
    sources.forEach { source -> SourceRow(source, grey) { onShow(source) } }
}

// One source: its place over its text; a tap anywhere on it shows it
@Composable
private fun SourceRow(
    source: CommonSource,
    grey: Color,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            source.label,
            color = Zayit.colors.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            source.text,
            fontFamily = ZayitFonts.book,
            fontSize = 15.sp,
            color = grey,
            maxLines = SOURCE_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [this] source as a result of the list, to show it in the preview beside it. */
fun CommonSource.asResult(): SearchResult = SearchResult(bookId, bookTitle, lineId, lineIndex, text, 0.0)

// A source's text, at most
private const val SOURCE_LINES = 2

// Desktop's string (search_area_sources)
private const val SEARCH_AREA_SOURCES = "מקורות שהתוצאות מפנות אליהם"

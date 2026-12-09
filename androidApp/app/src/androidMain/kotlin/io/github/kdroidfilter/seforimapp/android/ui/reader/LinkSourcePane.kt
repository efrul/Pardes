// Pardes desktop's features/bookcontent/links/LinkSourcePane.kt (request 114 of docs/DESKTOP_STAGE3_PLAN.md), drawn for
// touch with the app's colours (desktop's is Jewel's): the tab's link pane, the source a link of its text or of its
// search's passage was followed to, which desktop's LinkSources keeps by tab (compiled as it is: syncDesktopReader). On a
// phone, one of the tabs of the pane under the text, which rises from below to half its height as the commentaries do;
// on a tablet, a pane under the text beside the commentaries, and under the search's passage. The user's answer of
// 2026-12-08: "באנדראיד - לחיצה אחת תעלה מלמטה בחצי גובה המסך בדומה למפרשים, שם לחיצה על כותרת תפתח לשונית חדשה".
// desktop-mirrors.tsv names it, so that the build stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekPassage
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine

/**
 * The tab's link pane: [header] (its title, or a phone's tabs), then the source a link of its text or of its search's
 * passage was followed to ([source], LinkSources), its book and its place over the passage around it, its line marked
 * between the lines around it, faded, as the search's preview marks its result. A tap on the title opens the source in a
 * new tab, a tap on a line of it the book there ([onOpenLine]), as the preview's. Before a link is followed, a word of
 * how the pane fills.
 */
@Composable
internal fun LinkSourcePane(
    source: PeekSource?,
    diacritics: DiacriticsMode,
    onOpenLine: (bookId: Long, lineId: Long) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    Column(modifier.fillMaxSize()) {
        header()
        if (source == null) {
            SefariaHint(LINK_SOURCE_NONE)
            return@Column
        }
        // The lines around the source, read off the UI thread; empty while they are
        val lines by produceState(emptyList<SefariaLine>(), source) {
            value = app.sefariaLines.range(source.bookId, source.lineIndex - LINES_BEFORE, source.lineIndex + LINES_AFTER)
        }
        LinkSourceHeader(source.book, source.place) { onOpenLine(source.bookId, source.lineId) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Zayit.colors.divider))
        PeekPassage(source, lines, diacritics) { line -> onOpenLine(line.bookId, line.id) }
    }
}

/**
 * The source's [book] and [place] over the pane's width, as the search's preview names its result, and, with
 * [openLabel], "פתח בלשונית ›": a tap anywhere on them opens it in a new tab (the user's answer: a tap on the title). The
 * related book's pane names its book and place so too (RelatedBookPane), without "פתח בלשונית ›", as desktop's title
 * of a related book (the user's word of 2026-12-09 on its header: "לא אהבתי את הנראות הכותרת").
 */
@Composable
internal fun LinkSourceHeader(
    book: String,
    place: String,
    openLabel: Boolean = true,
    onOpen: () -> Unit,
) {
    val c = Zayit.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = LINK_SOURCE_OPEN, role = Role.Button, onClick = onOpen)
            .padding(start = 12.dp, end = if (openLabel) 4.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                book,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (place.isNotEmpty()) {
                Text(place, fontSize = 13.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (openLabel) Text(LINK_SOURCE_OPEN, fontSize = 13.sp, color = c.accent, modifier = Modifier.padding(8.dp))
    }
}

// The passage around the source, as the topics pane's source read in place
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8

// Desktop's strings (link_source_pane, link_source_none, sefaria_peek_open)
internal const val LINK_SOURCE_PANE = DesktopStrings.linkSourcePane
private const val LINK_SOURCE_NONE = DesktopStrings.linkSourceNone
private const val LINK_SOURCE_OPEN = DesktopStrings.sefariaPeekOpen

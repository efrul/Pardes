package io.github.kdroidfilter.seforimapp.android.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.feedback.FeedbackGrade

// Port of Pardes desktop's features/search/SearchFeedbackButtons.kt (bb9faff1): feedback mode's buttons under a search
// result. Android: a phone's buttons are taller, to be tapped; its texts are desktop's.

/** A result's grade buttons, as the list gives them: its [grade], and [onGrade] for a tap. */
internal class FeedbackRow(
    val grade: FeedbackGrade?,
    val onGrade: (FeedbackGrade) -> Unit,
)

/**
 * Pardes: feedback mode's buttons under a search result (Settings › משוב): exactly this, relevant, not relevant. The
 * [grade] given is marked; tapping it again takes it back ([onGrade] decides).
 */
@Composable
internal fun SearchFeedbackButtons(
    grade: FeedbackGrade?,
    onGrade: (FeedbackGrade) -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (each in FeedbackGrade.entries) {
            FeedbackChip(labelOf(each), selected = grade == each, wide = wide, onClick = { onGrade(each) })
        }
    }
}

private fun labelOf(grade: FeedbackGrade): String =
    when (grade) {
        FeedbackGrade.EXACT -> SEARCH_FEEDBACK_EXACT
        FeedbackGrade.RELEVANT -> SEARCH_FEEDBACK_RELEVANT
        FeedbackGrade.NOT_RELEVANT -> SEARCH_FEEDBACK_NOT_RELEVANT
    }

@Composable
private fun FeedbackChip(
    label: String,
    selected: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(10.dp)
    Text(
        text = label,
        fontSize = resultSp(if (wide) 11f else 13f),
        color = if (selected) c.accent else c.textSecondary,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        modifier =
            Modifier
                .clip(shape)
                .border(1.dp, if (selected) c.accent else c.panelBorder, shape)
                .background(if (selected) c.accent.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(onClick = onClick)
                .heightIn(min = if (wide) 0.dp else 32.dp)
                .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

// Desktop's strings (search_feedback_*)
private const val SEARCH_FEEDBACK_EXACT = DesktopStrings.searchFeedbackExact
private const val SEARCH_FEEDBACK_RELEVANT = DesktopStrings.searchFeedbackRelevant
private const val SEARCH_FEEDBACK_NOT_RELEVANT = DesktopStrings.searchFeedbackNotRelevant

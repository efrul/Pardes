// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SefariaParts.kt, same package and
// names: the parts the screens of Sefaria's topics and persons are made of. What they read, a line's text and Sefaria's
// data, is desktop's SefariaReading.kt, which the build compiles as it is (syncDesktopSefaria); the pills, rows and
// titles are drawn with the app's colours for touch (desktop's are Jewel's, lit on hover), and the generations' words are
// desktop's strings. desktop-mirrors.tsv names it, so that the build stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit

/** A name as a pill, with its [count] after it; lit when [lit], as the dictionary's chips. */
@Composable
internal fun SefariaChip(
    text: String,
    count: Int?,
    lit: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (lit) accent.copy(alpha = 0.16f) else c.text.copy(alpha = 0.05f))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
            color = if (lit) accent else c.text,
            maxLines = 1,
        )
        if (count != null) Text(count.toString(), fontSize = 11.sp, color = c.textSecondary, maxLines = 1)
    }
}

/** Pills in rows that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** A titled group of pills, as a page's section; nothing when [count] is 0. */
@Composable
internal fun ChipSection(
    title: String,
    count: Int,
    content: @Composable () -> Unit,
) {
    if (count == 0) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.textSecondary)
        ChipFlow(content)
    }
}

/**
 * A line of the library: its book and place in [accent], then its text, from the words around [around] when given (a
 * name, a word searched) with them bold. A tap opens it; the one [selected], read below the list (SourcePeek.kt), is
 * marked as the search marks its selected result.
 */
@Composable
internal fun SourceRow(
    line: SefariaLine,
    accent: Color,
    around: String? = null,
    showBook: Boolean = true,
    selected: Boolean = false,
    onOpen: () -> Unit,
) {
    val c = Zayit.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (selected) Modifier.selectedRow(accent) else Modifier)
            .clickable(onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            if (showBook) line.heRef.ifEmpty { line.bookTitle } else line.heRef.removePrefix(line.bookTitle).trimStart(',', ' '),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            marked(snippet(plainText(line.content), around), around),
            fontSize = 15.sp,
            lineHeight = 23.sp,
            color = c.text,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The row read below the list, as the search's selected result: tinted, a bar at the start of the reading direction
private fun Modifier.selectedRow(accent: Color) =
    background(accent.copy(alpha = 0.10f))
        .drawBehind {
            val bar = 3.dp.toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar else 0f
            drawRect(accent, Offset(x, 0f), Size(bar, size.height))
        }

/** A page's title, with the way back at the start of the reading direction. */
@Composable
internal fun BackTitle(
    title: String,
    accent: Color,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = SEFARIA_BACK, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            // Mirrored on a right-to-left screen: back points right, as the page's own back
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, SEFARIA_BACK, tint = Zayit.colors.textSecondary)
        }
        Text(
            title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun SefariaHint(text: String) {
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = Zayit.colors.textSecondary)
    }
}

/** A person's [generation] as Sefaria codes it, in words (T3: התנאים, דור 3); null for a code it does not know. */
internal fun generationLabel(generation: String): String? {
    val code = generation.trim()
    val number = code.drop(1).replace('/', '–')
    return when {
        code == "TA" -> "בין התנאים לאמוראים"
        code.startsWith("T") && number.isNotEmpty() -> "התנאים, דור %1\$s".format(number)
        code.startsWith("A") && number.isNotEmpty() -> "האמוראים, דור %1\$s".format(number.replace("A", ""))
        code.startsWith("Z") && number.isNotEmpty() -> "הזוגות, זוג %1\$s".format(number)
        else -> null
    }
}

// Desktop's strings (sefaria_back, sefaria_loading, sefaria_topics_credit)
internal const val SEFARIA_BACK = DesktopStrings.sefariaBack
internal const val SEFARIA_LOADING = DesktopStrings.sefariaLoading
internal const val SEFARIA_TOPICS_CREDIT = DesktopStrings.sefariaTopicsCredit

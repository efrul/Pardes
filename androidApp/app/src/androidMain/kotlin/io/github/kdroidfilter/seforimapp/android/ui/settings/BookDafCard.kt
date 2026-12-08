// Port of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/daf/BookDafCard.kt (32144939, adae9083, 0d6b5d0c):
// Settings › צורת הדף's card of a book's own pages, an experiment the reader turns on here, with the pages' style, the
// numbers of the user's rules (docs/BOOK_DAF_RULES.md), each to be changed: its choices, values and words, desktop's.
// Android: the settings are desktop's BookDafSettings, in the app's AppSettings; a choice its label over its list where
// the card is narrower than the two side by side (a phone).
package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafStyle
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafStyle
import kotlin.math.abs

/** The letters' sizes offered, in the rules' unit; the rules' own among them. */
private val TEXT_SIZES = listOf(14f, 16f, 18f, 20f, 22f, 24f, 26f, 28f, 30f)
private val COMMENTARY_SIZES = listOf(9f, 10f, 11f, 12f, 12.5f, 13f, 14f, 15f, 16f, 18f)

/** The targum's share of the width (none, narrow, the rules', wide), and the page's height to its width. */
private val SIDE_SHARES = listOf(0f, 0.3f, BookDafStyle.DEFAULT_SIDE_SHARE, 0.46f)
private val ASPECTS = listOf(1.2f, BookDafStyle.DEFAULT_ASPECT, 1.6f)

/** Whether the text's lines run on: in the Tanakh alone, in every book, in none. */
private val RUN_ON = listOf(null, true, false)

/**
 * Settings › צורת הדף: a book's own pages offered for every book with commentaries, off until turned on here, and the
 * style every book's pages are set in.
 */
@Composable
internal fun BookDafCard() {
    val settings = (LocalContext.current.applicationContext as ZayitApplication).appSettings
    val enabled by settings.flow(BookDafSettings.enabled).collectAsState()
    val style by settings.flow(BookDafSettings.style).collectAsState()
    SettingsCard {
        CheckRow(BOOK_DAF_SETTING, enabled) { settings[BookDafSettings.enabled] = it }
        Text(BOOK_DAF_SETTING_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = Zayit.colors.textSecondary)
        if (enabled) BookDafStyleFields(style, onStyleChange = { settings[BookDafSettings.style] = it })
    }
}

/** The fields of a book's daf's [style], each change given whole to [onStyleChange]; the last of them resets it. */
@Composable
internal fun BookDafStyleFields(
    style: BookDafStyle,
    onStyleChange: (BookDafStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bands = style.layout == DafStyle.Bands
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StyleChoice(
            label = BOOK_DAF_STYLE_LAYOUT,
            options = listOf(BOOK_DAF_STYLE_LAYOUT_BANDS, BOOK_DAF_STYLE_LAYOUT_AROUND),
            selected = style.layout.ordinal,
            onSelect = { onStyleChange(style.copy(layout = DafStyle.entries[it])) },
        )
        // Around the text the page is the Talmud's, its letters and columns the Vilna Shas's own
        if (bands) BandsFields(style, onStyleChange)
        CheckRow(BOOK_DAF_STYLE_SQUARE, style.squareCommentary) { onStyleChange(style.copy(squareCommentary = it)) }
        if (style != BookDafStyle()) OutlineButton(BOOK_DAF_STYLE_RESET, { onStyleChange(BookDafStyle()) })
    }
}

/** The fields of a page of bands: its letters, its columns, the targum beside its text, its shape, its text's paragraphs. */
@Composable
private fun BandsFields(
    style: BookDafStyle,
    onStyleChange: (BookDafStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StyleChoice(
            label = BOOK_DAF_STYLE_TEXT_SIZE,
            options = TEXT_SIZES.map(::sizeLabel),
            selected = nearest(TEXT_SIZES, style.textSize),
            onSelect = { onStyleChange(style.copy(textSize = TEXT_SIZES[it])) },
        )
        StyleChoice(
            label = BOOK_DAF_STYLE_COMMENTARY_SIZE,
            options = COMMENTARY_SIZES.map(::sizeLabel),
            selected = nearest(COMMENTARY_SIZES, style.commentarySize),
            onSelect = { onStyleChange(style.copy(commentarySize = COMMENTARY_SIZES[it])) },
        )
        ColumnsFields(style, onStyleChange)
        StyleChoice(
            label = BOOK_DAF_STYLE_SIDE,
            options = listOf(BOOK_DAF_STYLE_SIDE_NONE, BOOK_DAF_STYLE_SIDE_NARROW, BOOK_DAF_STYLE_SIDE_REGULAR, BOOK_DAF_STYLE_SIDE_WIDE),
            selected = nearest(SIDE_SHARES, style.sideShare),
            onSelect = { onStyleChange(style.copy(sideShare = SIDE_SHARES[it])) },
        )
        StyleChoice(
            label = BOOK_DAF_STYLE_ASPECT,
            options = listOf(BOOK_DAF_STYLE_ASPECT_WIDE, BOOK_DAF_STYLE_ASPECT_BOOK, BOOK_DAF_STYLE_ASPECT_TALL),
            selected = nearest(ASPECTS, style.aspect),
            onSelect = { onStyleChange(style.copy(aspect = ASPECTS[it])) },
        )
        StyleChoice(
            label = BOOK_DAF_STYLE_RUN_ON,
            options = listOf(BOOK_DAF_STYLE_RUN_ON_TANAKH, BOOK_DAF_STYLE_RUN_ON_ALWAYS, BOOK_DAF_STYLE_RUN_ON_NEVER),
            selected = RUN_ON.indexOf(style.runOn),
            onSelect = { onStyleChange(style.copy(runOn = RUN_ON[it])) },
        )
        TogetherField(style, onStyleChange)
    }
}

/**
 * A commentator's columns: on a page taller than wide, and on one wider than tall, the view's own where the pages
 * follow its width (request 99 of docs/DESKTOP_STAGE3_PLAN.md).
 */
@Composable
private fun ColumnsFields(
    style: BookDafStyle,
    onStyleChange: (BookDafStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StyleChoice(
            label = BOOK_DAF_STYLE_COLUMNS,
            options = BookDafStyle.COLUMNS.map { it.toString() },
            selected = style.columns - BookDafStyle.COLUMNS.first,
            onSelect = { onStyleChange(style.copy(columns = BookDafStyle.COLUMNS.first + it)) },
        )
        StyleChoice(
            label = BOOK_DAF_STYLE_WIDE_COLUMNS,
            options = BookDafStyle.BAND_COLUMNS.map { it.toString() },
            selected = style.wideColumns - BookDafStyle.BAND_COLUMNS.first,
            onSelect = { onStyleChange(style.copy(wideColumns = BookDafStyle.BAND_COLUMNS.first + it)) },
        )
    }
}

/** Whether the text waits for its commentaries, or every page takes a new line of it (request 98), and what each does. */
@Composable
private fun TogetherField(
    style: BookDafStyle,
    onStyleChange: (BookDafStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CheckRow(BOOK_DAF_STYLE_TOGETHER, style.together) { onStyleChange(style.copy(together = it)) }
        Text(BOOK_DAF_STYLE_TOGETHER_HINT, fontSize = 12.sp, lineHeight = 17.sp, color = Zayit.colors.textSecondary)
    }
}

/**
 * A field of the style: its [label], and its [options] in a list that shows the one [selected]; Android: the label
 * over the list where the two have no room side by side.
 */
@Composable
internal fun StyleChoice(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < SIDE_BY_SIDE_WIDTH.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, fontSize = 14.sp, color = Zayit.colors.text)
                ZDropdown(options, selected.coerceIn(options.indices), onSelect, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, fontSize = 14.sp, color = Zayit.colors.text, modifier = Modifier.weight(1f))
                ZDropdown(options, selected.coerceIn(options.indices), onSelect, Modifier.width(CHOICE_WIDTH.dp))
            }
        }
    }
}

private const val CHOICE_WIDTH = 220

// The narrowest a choice has its label and its list side by side in
private const val SIDE_BY_SIDE_WIDTH = 440

/** The index of the value of [values] nearest to [value]. */
private fun nearest(
    values: List<Float>,
    value: Float,
): Int = values.indices.minBy { abs(values[it] - value) }

/** A letters' size as shown: whole when it is. */
internal fun sizeLabel(size: Float): String = if (size % 1f == 0f) size.toInt().toString() else size.toString()

// Desktop's strings (settings_book_daf*, book_daf_style_*)
private const val BOOK_DAF_SETTING = DesktopStrings.settingsBookDaf
private const val BOOK_DAF_SETTING_DESCRIPTION =
    "ספר שיש לו מפרשים מוצג בעמודים, כספר מודפס: הטקסט בראש העמוד, התרגום לצדו, וכל מפרש שנבחר ברשימת המפרשים של העמודים " +
        "ברצועה משלו תחתיו. הכפתור „צורת הדף” שלצד הטקסט מופיע אז בכל ספר כזה. התכונה בניסוי, ועוד תשתנה."
private const val BOOK_DAF_STYLE_LAYOUT = DesktopStrings.bookDafStyleLayout
private const val BOOK_DAF_STYLE_LAYOUT_BANDS = DesktopStrings.bookDafStyleLayoutBands
private const val BOOK_DAF_STYLE_LAYOUT_AROUND = DesktopStrings.bookDafStyleLayoutAround
private const val BOOK_DAF_STYLE_TEXT_SIZE = DesktopStrings.bookDafStyleTextSize
private const val BOOK_DAF_STYLE_COMMENTARY_SIZE = DesktopStrings.bookDafStyleCommentarySize
private const val BOOK_DAF_STYLE_COLUMNS = DesktopStrings.bookDafStyleColumns
private const val BOOK_DAF_STYLE_WIDE_COLUMNS = DesktopStrings.bookDafStyleWideColumns
private const val BOOK_DAF_STYLE_TOGETHER = DesktopStrings.bookDafStyleTogether
private const val BOOK_DAF_STYLE_TOGETHER_HINT =
    "שורה חדשה של הטקסט נכנסת לעמוד רק כשהפירושים על מה שלפניה נגמרים בו. פירוש ארוך ממשיך בעמודים משלו, ופסקה ארוכה נחתכת " +
        "בין עמודים במקום שבו הפירושים עליה נגמרים. בלי הסימון, כל עמוד מקבל שורה חדשה והפירוש הארוך מפגר אחריה."
private const val BOOK_DAF_STYLE_SIDE = DesktopStrings.bookDafStyleSide
private const val BOOK_DAF_STYLE_SIDE_NONE = DesktopStrings.bookDafStyleSideNone
private const val BOOK_DAF_STYLE_SIDE_NARROW = DesktopStrings.bookDafStyleSideNarrow
private const val BOOK_DAF_STYLE_SIDE_REGULAR = DesktopStrings.bookDafStyleSideRegular
private const val BOOK_DAF_STYLE_SIDE_WIDE = DesktopStrings.bookDafStyleSideWide
private const val BOOK_DAF_STYLE_ASPECT = DesktopStrings.bookDafStyleAspect
private const val BOOK_DAF_STYLE_ASPECT_WIDE = DesktopStrings.bookDafStyleAspectWide
private const val BOOK_DAF_STYLE_ASPECT_BOOK = DesktopStrings.bookDafStyleAspectBook
private const val BOOK_DAF_STYLE_ASPECT_TALL = DesktopStrings.bookDafStyleAspectTall
private const val BOOK_DAF_STYLE_RUN_ON = DesktopStrings.bookDafStyleRunOn
private const val BOOK_DAF_STYLE_RUN_ON_TANAKH = DesktopStrings.bookDafStyleRunOnTanakh
private const val BOOK_DAF_STYLE_RUN_ON_ALWAYS = DesktopStrings.bookDafStyleRunOnAlways
private const val BOOK_DAF_STYLE_RUN_ON_NEVER = DesktopStrings.bookDafStyleRunOnNever
private const val BOOK_DAF_STYLE_SQUARE = DesktopStrings.bookDafStyleSquare
private const val BOOK_DAF_STYLE_RESET = DesktopStrings.bookDafStyleReset

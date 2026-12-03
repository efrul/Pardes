// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/BookDafHeads.kt (294d871d,
// 17bbccad), same package and names for what it ports: what a commentator's name on a book's page does, laid over the
// page where the name is printed. A tap opens the commentator, as its header in the commentaries pane does; a long press
// shows its own letters on the pages, its place beside the text or among the bands, or off the pages ([BandFields] and
// [BandPlace], word for word). Android: no pointer over the name (desktop underlines it and shows two buttons), no drag
// of it among the bands (the long press's up and down move it), and no pane of its own to take it out to (desktop's
// detach: Android has no commentator's pane apart).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.CheckRow
import io.github.kdroidfilter.seforimapp.android.ui.settings.StyleChoice
import io.github.kdroidfilter.seforimapp.android.ui.settings.sizeLabel
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import kotlin.math.roundToInt

// Pardes (requests 91 and 93 of docs/DESKTOP_STAGE3_PLAN.md: "לחיצה על כותרת מפרש תפתח אותו - כמו שיש בתצוגת מפרשים";
// "...ויהיה בנוסף גם הגדרות - של גופן וגודל עמודות וכדומה... יהיה ניתן להזיז לליד הטקסט הראשי כמו תרגום"): what a
// commentator's name on a book's page does, laid over the page where the name is printed.

/** The width of the fields of a commentator's letters. */
private val FieldsWidth = 340.dp

/** The letters a commentator may be given on the pages, in the rules' unit. */
private val BAND_SIZES = listOf(9f, 10f, 11f, 12f, 12.5f, 13f, 14f, 15f, 16f, 18f, 20f, 22f)

/**
 * What the commentators' names do on a book's pages: the book's commentators as the reader chose them ([own]) and what
 * a change of them does ([onChange]: the pages are set again); whether a page has a column beside its text ([hasSide]);
 * a tap on a name ([onOpen], with its page); and the name whose letters are being set, by its book and its page
 * ([settings], [onSettings]): kept here, over the pages, since every change sets them again.
 */
internal class BookDafHeadsState(
    val own: BookDafCommentators,
    val hasSide: Boolean,
    val settings: Pair<Long, String>?,
    val onSettings: (Pair<Long, String>?) -> Unit,
    val onOpen: (bookId: Long, page: LaidPage) -> Unit,
    val onChange: (BookDafCommentators) -> Unit,
)

/** The names of [page]'s commentators, each over where it is printed ([perPoint] pixels a point), as [state] has them act. */
@Composable
internal fun BookDafHeads(
    page: LaidPage,
    perPoint: Float,
    state: BookDafHeadsState,
    modifier: Modifier = Modifier,
) {
    if (page.heads.isEmpty()) return
    val direction = LocalLayoutDirection.current
    // The page's own coordinates, left to right, whatever the view's direction
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier) {
            for (head in page.heads) {
                key(head.bookId) { HeadStrip(head, page, perPoint, direction, state) }
            }
        }
    }
}

/**
 * A commentator's name on a page: a tap opens the commentator, a long press shows its own letters on the pages, under
 * the name, laid out as the view reads ([direction]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeadStrip(
    head: BandHead,
    page: LaidPage,
    perPoint: Float,
    direction: LayoutDirection,
    state: BookDafHeadsState,
) {
    val density = LocalDensity.current
    val height = (head.y1 - head.y0) * perPoint
    val isSetting = state.settings == head.bookId to page.amud.amud
    Box(
        Modifier
            .offset { IntOffset((head.left * perPoint).roundToInt(), (head.y0 * perPoint).roundToInt()) }
            .size(with(density) { ((head.right - head.left) * perPoint).toDp() }, with(density) { height.toDp() })
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = { state.onSettings(head.bookId to page.amud.amud) },
                onClick = { state.onOpen(head.bookId, page) },
            ),
    ) {
        if (isSetting) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, height.roundToInt()),
                onDismissRequest = { state.onSettings(null) },
                properties = PopupProperties(focusable = true),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) { BandFields(head, state) }
            }
        }
    }
}

/**
 * A commentator's own letters on the pages: their size, its columns, its script (each as the others' until set apart),
 * whether it stands beside the text in the targum's place, and its place among the bands, or off the pages.
 */
@Composable
private fun BandFields(
    head: BandHead,
    state: BookDafHeadsState,
) {
    val own = state.own
    val id = head.bookId
    val style = own.bands[id] ?: BandStyle()
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .widthIn(max = FieldsWidth)
            .background(Zayit.colors.panel, shape)
            .border(1.dp, Zayit.colors.panelBorder, shape)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StyleChoice(
            label = BOOK_DAF_BAND_SIZE,
            options = listOf(BOOK_DAF_BAND_AS_OTHERS) + BAND_SIZES.map(::sizeLabel),
            selected = style.size?.let { BAND_SIZES.indexOf(it) + 1 } ?: 0,
            onSelect = { state.onChange(own.styled(id, style.copy(size = BAND_SIZES.getOrNull(it - 1)))) },
        )
        StyleChoice(
            label = BOOK_DAF_BAND_COLUMNS,
            options = listOf(BOOK_DAF_BAND_AS_OTHERS) + BookDafStyle.BAND_COLUMNS.map { it.toString() },
            selected = style.columns ?: 0,
            onSelect = { state.onChange(own.styled(id, style.copy(columns = it.takeIf { n -> n > 0 }))) },
        )
        StyleChoice(
            label = BOOK_DAF_BAND_SCRIPT,
            options = listOf(BOOK_DAF_BAND_AS_OTHERS, BOOK_DAF_BAND_RASHI, BOOK_DAF_BAND_SQUARE),
            selected = style.square?.let { if (it) 2 else 1 } ?: 0,
            onSelect = { state.onChange(own.styled(id, style.copy(square = listOf(null, false, true)[it]))) },
        )
        if (state.hasSide) CheckRow(BOOK_DAF_BAND_BESIDE, own.beside == id) { state.onChange(own.besideText(id, it)) }
        BandPlace(id, state)
    }
}

/** A commentator's place among the bands: up or down among them, or off the pages. */
@Composable
private fun BandPlace(
    id: Long,
    state: BookDafHeadsState,
) {
    val own = state.own
    // The bands in their order: the commentator beside the text is none of them
    val order = own.shown.orEmpty() - listOfNotNull(own.beside?.takeIf { it != id })
    val at = if (own.beside == id) -1 else order.indexOf(id)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlineButton(BOOK_DAF_BAND_UP, { state.onChange(own.moved(id, order[at - 1])) }, enabled = at > 0)
        OutlineButton(
            BOOK_DAF_BAND_DOWN,
            { state.onChange(own.moved(id, order.getOrNull(at + 2))) },
            enabled = at in 0 until order.lastIndex,
        )
        OutlineButton(BOOK_DAF_BAND_REMOVE, { state.onChange(own.checked(listOf(id), checked = false)) })
    }
}

// Desktop's strings (book_daf_band_*)
private const val BOOK_DAF_BAND_SIZE = DesktopStrings.bookDafBandSize
private const val BOOK_DAF_BAND_COLUMNS = DesktopStrings.bookDafBandColumns
private const val BOOK_DAF_BAND_SCRIPT = DesktopStrings.bookDafBandScript
private const val BOOK_DAF_BAND_AS_OTHERS = DesktopStrings.bookDafBandAsOthers
private const val BOOK_DAF_BAND_RASHI = DesktopStrings.bookDafBandRashi
private const val BOOK_DAF_BAND_SQUARE = DesktopStrings.bookDafBandSquare
private const val BOOK_DAF_BAND_BESIDE = DesktopStrings.bookDafBandBeside
private const val BOOK_DAF_BAND_UP = DesktopStrings.bookDafBandUp
private const val BOOK_DAF_BAND_DOWN = DesktopStrings.bookDafBandDown
private const val BOOK_DAF_BAND_REMOVE = DesktopStrings.bookDafBandRemove

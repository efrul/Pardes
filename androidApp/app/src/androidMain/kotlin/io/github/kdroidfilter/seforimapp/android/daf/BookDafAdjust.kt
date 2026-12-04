// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/BookDafAdjust.kt (32144939,
// 17bbccad), same package and names: a book's daf's style changed where it is read, for every book or for the one
// shown, its fields the settings' own (BookDafCard). Android: its button, and the list's beside it, always shown, as
// desktop's are in touch mode (desktop's only while the pointer is at the pages' head); the fields over the pages, as
// wide as the view lets them be, and scrolled within it; the style desktop's BookDafSettings (style, books).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.BookDafStyleFields
import io.github.kdroidfilter.seforimapp.android.ui.settings.CheckRow
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimlibrary.core.models.Book

// Pardes (request 21 of docs/DESKTOP_STAGE2.md): a book's daf's style changed where it is read, for every book or for
// the one shown: "בהתאמה אישית לכלל הספרים" (2026-11-23). The fields are the settings' own (BookDafCard). A button at
// the pages' corner, not one more in the reader's bars.

private val AdjustWidth = 400.dp

/**
 * A button at the corner of [book]'s pages that shows the fields of their style over them, or hides them: every book's
 * style, or the book's own once it is given one; [beside] it, the pages' other button. Each change sets the pages again.
 */
@Composable
internal fun BookDafAdjust(
    book: Book,
    modifier: Modifier = Modifier,
    beside: @Composable () -> Unit = {},
) {
    var open by remember(book.id) { mutableStateOf(false) }
    Column(modifier.padding(8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The pages' other button: the list of their commentators (request 92 of stage 3)
            beside()
            ZIconButton(Icons.Outlined.Settings, BOOK_DAF_ADJUST, { open = !open }, selected = open)
        }
        if (open) AdjustFields(book)
    }
}

/** The style [book]'s pages are set in, to be changed: a checkbox that gives the book its own, then the style's fields. */
@Composable
private fun AdjustFields(book: Book) {
    val settings = (LocalContext.current.applicationContext as ZayitApplication).appSettings
    val all by settings.flow(BookDafSettings.style).collectAsState()
    val books by settings.flow(BookDafSettings.books).collectAsState()
    val own = books[book.id]
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier =
            Modifier
                .widthIn(max = AdjustWidth)
                .clip(shape)
                .border(1.dp, Zayit.colors.panelBorder, shape)
                .background(Zayit.colors.panel)
                // Taller than a short view since the fields of requests 98 and 99: they scroll in it
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CheckRow(BOOK_DAF_OWN_STYLE.format(book.title), own != null) {
            settings[BookDafSettings.books] = if (it) books + (book.id to all) else books - book.id
        }
        BookDafStyleFields(
            style = own ?: all,
            onStyleChange = { style ->
                if (own != null) settings[BookDafSettings.books] = books + (book.id to style) else settings[BookDafSettings.style] = style
            },
        )
    }
}

// Desktop's strings (book_daf_adjust, book_daf_own_style)
private const val BOOK_DAF_ADJUST = DesktopStrings.bookDafAdjustTooltip
private const val BOOK_DAF_OWN_STYLE = DesktopStrings.bookDafOwnStyle

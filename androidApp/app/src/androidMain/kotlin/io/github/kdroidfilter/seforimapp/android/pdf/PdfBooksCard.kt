// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfBooksCard.kt (requests 28 and 44 of its
// stage 2), same package and names, word for word but for what Android has: a folder named by its name alone, as a
// document tree has no path to show; the settings' own card and buttons (SettingsCard, OutlineButton, LinkText) where
// desktop's are Jewel's; the folder picked with the system's picker. Its strings are desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.LinkText
import io.github.kdroidfilter.seforimapp.android.ui.settings.SettingsCard
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import kotlinx.coroutines.launch

/**
 * Settings › ניהול נתונים: the user's folders of PDF books ([PdfBookStore.library]), each with its books, or a word that
 * it was not found, and a link that takes it out; a button that adds a folder, and one that reads them again (books
 * added to them or taken out since).
 */
@Composable
internal fun PdfBooksCard() {
    val store = (LocalContext.current.applicationContext as ZayitApplication).pdfBookStore
    val scope = rememberCoroutineScope()
    val revision by store.revision.collectAsState()
    val library by produceState(PdfLibrary(), revision) { value = store.library() }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            tree?.let { scope.launch { store.addFolder(it) } }
        }
    val info = Zayit.colors.textSecondary
    SettingsCard(title = MY_PDF_BOOKS) {
        Text(PDF_FOLDERS_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = info)
        if (library.folders.isEmpty()) Text(PDF_FOLDERS_NONE, fontSize = 13.sp, color = info)
        for (shown in library.folders) {
            FolderRow(shown, onRemove = { scope.launch { store.removeFolder(shown.folder.id) } })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(MY_PDF_BOOKS_ADD, { pick.launch(null) })
            if (library.folders.isNotEmpty()) OutlineButton(PDF_FOLDERS_RESCAN, store::rescan)
        }
    }
}

/** A folder of the user's: its name and its books (or that it was not found), and [onRemove]'s link. */
@Composable
private fun FolderRow(
    shown: PdfFolderShown,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(shown.name, fontSize = 14.sp, color = Zayit.colors.text)
            Text(
                if (shown.found) PDF_FOLDERS_BOOKS.format(shown.books) else PDF_FOLDERS_MISSING,
                fontSize = 12.sp,
                color = Zayit.colors.textSecondary,
            )
        }
        LinkText(PDF_FOLDERS_REMOVE, onRemove)
    }
}

// Desktop's strings (pdf_folders_*)
private const val PDF_FOLDERS_DESCRIPTION =
    "תיקיות של קובצי PDF. פרדס קורא את הספרים מהתיקייה עצמה, בלי להעתיק אותם. כל תת־תיקייה היא קטגוריה בעץ הספרים, " +
        "תחת ״הספרים שלי״, ושם הספר הוא שם הקובץ."
private const val PDF_FOLDERS_NONE = DesktopStrings.pdfFoldersNone
private const val PDF_FOLDERS_BOOKS = DesktopStrings.pdfFoldersBooks
private const val PDF_FOLDERS_MISSING = DesktopStrings.pdfFoldersMissing
private const val PDF_FOLDERS_REMOVE = DesktopStrings.pdfFoldersRemove
private const val PDF_FOLDERS_RESCAN = DesktopStrings.pdfFoldersRescan

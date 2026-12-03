package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.firstPageKey
import io.github.kdroidfilter.seforimapp.features.pdf.PdfBookFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Port of Pardes desktop's Settings › צורת הדף card of the tractates' scans (features/settings/daf/DafScansCard.kt,
// requests 41, 48, 52 and 65 of its stages 2 and 3): the folder of scanned tractates the user picks (a document tree,
// named by its name), with a button that picks another and one that lets it go, and the pages of its files where the
// tractates begin, as desktop's. No Otzaria's folders (a phone has none Pardes can read), nor scans cut into images.

/**
 * Settings › צורת הדף: where the tractates' scans are looked for (DafScans), the folder of scanned tractates the user
 * chose, with a button that chooses another and one that lets it go; and the pages of its files where tractates begin,
 * as the user set them.
 */
@Composable
internal fun DafScansCard() {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val scans = app.dafScans
    val folder by scans.folder.collectAsState()
    // The folder by its name: a document tree has no path to show
    val name by produceState<String?>(null, folder) {
        value = folder?.let { withContext(Dispatchers.IO) { PdfBookFiles.dirOf(app, Uri.parse(it))?.name } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree -> tree?.let(scans::setFolder) }
    val info = Zayit.colors.textSecondary
    SettingsCard(title = DAF_SCANS_TITLE) {
        Text(DAF_SCANS_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = info)
        Text(DAF_SCANS_FOLDER, fontSize = 14.sp, color = Zayit.colors.text)
        Text(if (folder == null) DAF_SCANS_NO_FOLDER else name ?: "…", fontSize = 13.sp, color = info)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(DAF_SCANS_CHOOSE, { pick.launch(null) })
            if (folder != null) OutlineButton(DAF_SCANS_REMOVE, { scans.setFolder(null) })
        }
        FirstPages()
    }
}

// The page of each tractate's daf ב. in the files of the user's folder (request 52 of stage 3), set here and not over
// the scan, one tractate or several at once (request 65 of the list after the third testers' build)
@Composable
private fun FirstPages() {
    val scans = (LocalContext.current.applicationContext as ZayitApplication).dafScans
    val folder by scans.folder.collectAsState()
    val pages by scans.firstPages.collectAsState()
    // The file's bookmarks guess as the scan does
    val rows by produceState(emptyList<FirstPage>(), folder, pages) {
        value =
            runCatching {
                scans.inFolder(bookmarks = true).map { (tractate, source) ->
                    FirstPage(firstPageKey(source.file, tractate), tractate, source.file.name, source.first, source.firstSet)
                }
            }.getOrDefault(emptyList())
    }
    if (folder != null) FirstPagesContent(rows, onSet = scans::setFirstPage)
}

/**
 * A tractate of the user's folder in its file ([file], its name): the key of its first page ([key], `firstPageKey`),
 * the file's page of its daf ב. (from 0), and whether the user set it ([set]) or it is guessed.
 */
@Immutable
internal data class FirstPage(
    val key: String,
    val tractate: String,
    val file: String,
    val page: Int,
    val set: Boolean,
)

/**
 * The tractates of the user's folder ([rows]), each with its file's page of daf ב. as a PDF reader counts its pages
 * (from 1), saved as typed ([onSet]: its key and the page from 0, or null to guess it again) on Done or as its field is
 * left, not at each key; "לפי ניחוש" beside a page guessed, "חזרה לניחוש" beside one set; and the tractates checked set
 * to one page at once.
 */
@Composable
internal fun FirstPagesContent(
    rows: List<FirstPage>,
    onSet: (key: String, page: Int?) -> Unit,
) {
    val info = Zayit.colors.textSecondary
    var checked by remember { mutableStateOf(emptySet<String>()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(DAF_SCANS_FIRST_PAGES, fontSize = 14.sp, color = Zayit.colors.text)
        Text(DAF_SCANS_FIRST_PAGES_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = info)
        if (rows.isEmpty()) {
            Text(DAF_SCANS_FIRST_PAGES_NONE, fontSize = 13.sp, color = info)
            return@Column
        }
        for (row in rows) {
            FirstPageRow(
                row,
                checked = row.key in checked,
                onCheck = { on -> checked = if (on) checked + row.key else checked - row.key },
            ) { onSet(row.key, it) }
        }
        CheckedPages(enabled = checked.isNotEmpty()) { page ->
            checked.forEach { onSet(it, page) }
            checked = emptySet()
        }
    }
}

// A tractate's daf ב. in its file: checked or not, its page in the file (from 1, as typed), guessed or back to the guess
@Composable
private fun FirstPageRow(
    row: FirstPage,
    checked: Boolean,
    onCheck: (Boolean) -> Unit,
    onSet: (Int?) -> Unit,
) {
    var typed by remember { mutableStateOf((row.page + 1).toString()) }
    // Shown anew when it changes otherwise: another tractate set before it in its file, or several at once
    LaunchedEffect(row.page) { typed = (row.page + 1).toString() }
    val save = { pageTyped(typed)?.takeIf { it != row.page }?.let(onSet) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The file's name kept in its own direction (`ברכות.pdf`, not `pdf.ברכות`), as desktop isolates a path
        CheckRow(DAF_SCANS_FIRST_PAGE_ROW.format(row.tractate, "\u2068${row.file}\u2069"), checked, onCheck)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PageField(typed, { typed = it }, onDone = { save() })
            if (row.set) {
                LinkText(DAF_SCAN_FIRST_RESET, { onSet(null) })
            } else {
                Text(DAF_SCANS_FIRST_GUESSED, fontSize = 13.sp, color = Zayit.colors.textSecondary)
            }
        }
    }
}

// One page typed for every tractate checked, and its button
@Composable
private fun CheckedPages(
    enabled: Boolean,
    onSet: (Int) -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    val page = pageTyped(typed)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = Modifier.align(Alignment.CenterVertically)
        Text(DAF_SCANS_FIRST_PAGES_CHECKED, fontSize = 13.sp, color = Zayit.colors.text, modifier = label)
        PageField(typed, { typed = it }, onDone = {}, enabled = enabled)
        OutlineButton(
            DAF_SCANS_FIRST_PAGES_SET,
            {
                page?.let(onSet)
                typed = ""
            },
            enabled = enabled && page != null,
        )
    }
}

// A page's field, its digits on the keyboard, saved on Done and as it is left ([onDone])
@Composable
private fun PageField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    enabled: Boolean = true,
) {
    val c = Zayit.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter(Char::isDigit).take(PAGE_DIGITS)) },
        enabled = enabled,
        modifier =
            Modifier.width(PAGE_FIELD_WIDTH).onFocusChanged {
                if (focused && !it.isFocused) onDone()
                focused = it.isFocused
            },
        singleLine = true,
        textStyle = TextStyle(color = if (enabled) c.text else c.textDisabled, fontSize = 16.sp, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box(
                Modifier
                    .heightIn(min = 40.dp)
                    .clip(shape)
                    .background(c.panel)
                    .border(if (focused) 2.dp else 1.dp, if (focused) c.accent else c.textDisabled.copy(alpha = 0.55f), shape)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { inner() }
        },
    )
}

/** A page of a file as typed, from 1, as the page from 0; null for none. */
internal fun pageTyped(text: CharSequence): Int? =
    text
        .toString()
        .trim()
        .toIntOrNull()
        ?.takeIf { it >= 1 }
        ?.minus(1)

private val PAGE_FIELD_WIDTH = 72.dp

// The digits a file's page is typed with, at most
private const val PAGE_DIGITS = 5

// Desktop's strings (daf_scans_*), the description without Otzaria's scans: a phone has none Pardes can read
private const val DAF_SCANS_TITLE = DesktopStrings.dafScansTitle
private const val DAF_SCANS_DESCRIPTION =
    "הסריקות שהכפתור ״סריקה״ מציג במקום הטקסט או צורת הדף. בתיקייה שבוחרים יש קובץ PDF לכל מסכת, בשם המסכת (למשל " +
        "ברכות.pdf), בתיקייה עצמה או בתיקיות שבתוכה, שבו כל עמוד הוא עמוד של הגמרא, מ־ב. והלאה."
private const val DAF_SCANS_FOLDER = DesktopStrings.dafScansFolder
private const val DAF_SCANS_NO_FOLDER = DesktopStrings.dafScansNoFolder
private const val DAF_SCANS_CHOOSE = DesktopStrings.dafScansChoose
private const val DAF_SCANS_REMOVE = DesktopStrings.dafScansRemove
private const val DAF_SCAN_FIRST_RESET = DesktopStrings.dafScanFirstReset
private const val DAF_SCANS_FIRST_PAGES = DesktopStrings.dafScansFirstPages
private const val DAF_SCANS_FIRST_PAGES_DESCRIPTION =
    "לכל מסכת שבתיקייה שלך, העמוד בקובץ שבו נמצא דף ב. שלה, כמו שתוכנת PDF מונה את העמודים. פרדס מנחש אותו לפי הסימניות " +
        "של הקובץ, ובקובץ של כמה מסכתות לפי המסכתות שלפניה. אפשר לתקן: לכתוב את העמוד ליד המסכת, או לסמן כמה מסכתות " +
        "ולקבוע לכולן אותו עמוד. בקובץ של כמה מסכתות, המסכתות שאחרי מסכת שנקבעה זזות איתה."
private const val DAF_SCANS_FIRST_PAGES_NONE = DesktopStrings.dafScansFirstPagesNone
private const val DAF_SCANS_FIRST_PAGE_ROW = DesktopStrings.dafScansFirstPageRow
private const val DAF_SCANS_FIRST_GUESSED = DesktopStrings.dafScansFirstGuessed
private const val DAF_SCANS_FIRST_PAGES_CHECKED = DesktopStrings.dafScansFirstPagesChecked
private const val DAF_SCANS_FIRST_PAGES_SET = DesktopStrings.dafScansFirstPagesSet

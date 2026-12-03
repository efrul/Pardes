// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafScanView.kt (requests 41,
// 43, 46, 47 and 60 of its stages 2 and 3) with its DafScanMessages.kt, same package and names for what it ports: a
// Talmud tractate shown as its scan in the reader's place of its text or its daf, each page under its amud's name, as
// wide as the daf's zoom says, opened at the amud of the tab's place, following the tab's line when it is chosen (the
// table of contents, a search) and telling the first line of the amud read at the top once the pages rest
// ([scanPageOf], [amudOfScanPage] and [amudOfLine] word for word). Its pages are drawn by PDFium from the file
// (PdfPages, as a PDF book's), where desktop cuts them into images first (DafScanPages); no keys (desktop's DafControl).
// Without a scan, desktop's word on where it is looked for (the folder alone: no Otzaria's scans here), and a button
// that picks the folder of scans with the system's picker.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.pdf.PdfPages
import io.github.kdroidfilter.seforimapp.features.pdf.Pdfium
import io.github.kdroidfilter.seforimapp.features.pdf.PdfiumReader
import io.github.kdroidfilter.seforimapp.features.pdf.firstPageOf
import io.github.kdroidfilter.seforimapp.features.pdf.rememberPageColors
import io.github.kdroidfilter.seforimapp.features.pdf.rowOf
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

// Pardes (requests 41, 43, 46 and 47 of docs/DESKTOP_STAGE2.md): a Talmud tractate shown as its scan, the third of its
// views beside its text and its daf, "גם כי יש כאלה שמעדיפים מקור וגם להשוואה בקלות".

/** The page of [amud] (`35b`) in a tractate's scan, whose first page is 2a; null for none. */
internal fun scanPageOf(amud: String): Int? = amudIndex(amud).takeIf { it != Int.MAX_VALUE }?.minus(FIRST_AMUD)?.takeIf { it >= 0 }

/** The amud (`35b`) on page [page] of a tractate's scan. */
internal fun amudOfScanPage(page: Int): String = "${page / 2 + 2}${if (page % 2 == 0) 'a' else 'b'}"

/** The order of 2a, a scan's first page. */
private val FIRST_AMUD = amudIndex("2a")

/** How long the pages rest before their place is told, as a PDF book's. */
private const val PLACE_DEBOUNCE_MS = 400L

private sealed interface ScanLoad {
    data object Looking : ScanLoad

    data object None : ScanLoad

    data class Found(
        val source: ScanSource,
    ) : ScanLoad
}

/**
 * Where the scan is: the first line of the amud read at its top ([topLineId], the tab's place, where the text and the
 * daf open), the page read there, the first line of every amud ([amudLines]), and the tab's line it followed last
 * ([follow]), as desktop's ScanPlace keeps them while the scan is shown.
 */
internal class ScanPlace(
    var topLineId: Long?,
    private var followed: Long?,
) {
    var page = 0

    /** The first line of every amud, by the table of contents: where the text and the daf open for an amud of the scan. */
    var amudLines by mutableStateOf(emptyMap<String, Long>())

    /** The tab's line [lineId] to go to: null when it was gone to before (the scan opened at it), or the scan is at it. */
    fun follow(lineId: Long?): Long? {
        if (lineId == followed) return null
        followed = lineId
        return lineId?.takeIf { it > 0 && it != topLineId }
    }
}

/**
 * The tractate [book] as its scan, in the daf's place while the tab [tabId] shows it so: its pages one under the other,
 * or two side by side as printed, each under its amud's name, as wide as the daf's at the daf's zoom. The tab's place
 * is the text's and the daf's: the scan opens at the amud of the tab's top line ([openAt], else [lineId]), follows the
 * tab's line when it is chosen, and once a scroll rests tells the first line of the amud read at its top ([onScroll]),
 * where the text and the daf open. Without a scan, a word on where it is looked for and a button that chooses the folder
 * of scanned tractates, as Settings › צורת הדף does.
 */
@Composable
internal fun DafScanReader(
    book: Book,
    tabId: String,
    lineId: Long?,
    modifier: Modifier = Modifier,
    openAt: Long? = null,
    onScroll: (lineId: Long) -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val scans = app.dafScans
    val place = remember(book.id) { ScanPlace(openAt ?: lineId, followed = lineId) }
    LaunchedEffect(place) {
        place.amudLines = runCatching { firstLines(app.libraryStore.repository().getTocEntriesForBook(book.id)) }.getOrDefault(emptyMap())
    }
    // Looked for again when the folder of scans changes, or a tractate's first page in its file is set
    val folder by scans.folder.collectAsState()
    val firstPages by scans.firstPages.collectAsState()
    val load by produceState<ScanLoad>(ScanLoad.Looking, book.title, folder, firstPages) {
        val found = runCatching { scans.of(book.title)?.let { scans.byBookmarks(it, book.title) } }.getOrNull()
        value = found?.let(ScanLoad::Found) ?: ScanLoad.None
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree -> tree?.let(scans::setFolder) }
    Box(modifier.fillMaxSize()) {
        when (val state = load) {
            ScanLoad.Looking -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Zayit.colors.accent)
            ScanLoad.None -> NoScan(book.title, onChoose = { pick.launch(null) }, modifier = Modifier.align(Alignment.Center))
            is ScanLoad.Found -> ScanPages(state.source, book, tabId, place, lineId, onScroll)
        }
    }
}

/**
 * The scan [source] at the amud of the tab's place, drawn by PDFium from its file, which is held while the scan is
 * shown. Where the tractate's daf ב. is in a file of the user's is set in Settings › צורת הדף, not over its pages.
 */
@Composable
private fun ScanPages(
    source: ScanSource,
    book: Book,
    tabId: String,
    place: ScanPlace,
    lineId: Long?,
    onScroll: (lineId: Long) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as ZayitApplication
    val uri = source.file.uri
    var reader by remember(uri) { mutableStateOf<PdfiumReader?>(null) }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    DisposableEffect(uri) {
        val opening =
            Pdfium.scope.launch {
                runCatching { PdfiumReader.open(context, uri) }
                    .onSuccess { reader = it }
                    .onFailure { failure = it.message ?: it::class.simpleName }
            }
        onDispose {
            opening.cancel()
            reader?.let { opened -> Pdfium.scope.launch { opened.close() } }
        }
    }
    // The page the scan opens at: the amud of the tab's place
    var placed by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        place.page = place.topLineId?.let { amudOfLine(app.libraryStore.repository(), it) }?.let(::scanPageOf) ?: 0
        placed = true
    }
    val opened = reader
    val error = failure
    when {
        error != null ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(DAF_SCAN_FAILED.format(error), color = Zayit.colors.text, modifier = Modifier.padding(24.dp))
            }
        opened == null || !placed ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Zayit.colors.accent) }
        else -> {
            val prefs = app.prefs
            val spreads by prefs.pageSpreads.collectAsState()
            val colors = rememberPageColors()
            val pages = source.pagesIn(opened.pageCount)
            // Opened again at the place's page when the tractate's first page in the file changes
            key(source.first, pages) {
                val listState = remember(spreads) { LazyListState(rowOf(place.page.coerceIn(0, (pages - 1).coerceAtLeast(0)), spreads)) }
                LaunchedEffect(listState) {
                    snapshotFlow { listState.firstVisibleItemIndex }.collect { place.page = firstPageOf(it, spreads) }
                }
                FollowTheTab(listState, place, lineId, spreads, pages)
                TellThePlace(listState, spreads, place, onScroll)
                PdfPages(
                    opened,
                    listState,
                    spreads,
                    tabId,
                    colors,
                    emptyMap(),
                    prefs,
                    title = { page -> "${book.title} ${amudTitle(amudOfScanPage(page))}" },
                    first = source.first,
                    count = pages,
                )
            }
        }
    }
}

/**
 * The tab's line ([lineId]) brought to the top when it changes: the table of contents, a search, a step of the arrows.
 * Not at first (the scan opened at the tab's place), nor for the line the scan told itself ([ScanPlace.follow]). The
 * line gone to is the scan's place at once.
 */
@Composable
private fun FollowTheTab(
    listState: LazyListState,
    place: ScanPlace,
    lineId: Long?,
    spreads: Boolean,
    pages: Int,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val list by rememberUpdatedState(listState)
    LaunchedEffect(lineId) {
        val id = place.follow(lineId) ?: return@LaunchedEffect
        val page = amudOfLine(app.libraryStore.repository(), id)?.let(::scanPageOf) ?: return@LaunchedEffect
        val row = rowOf(page.coerceIn(0, (pages - 1).coerceAtLeast(0)), spreads)
        if (list.firstVisibleItemIndex != row || list.firstVisibleItemScrollOffset != 0) list.scrollToItem(row)
        place.topLineId = id
    }
}

/**
 * The first line of the amud read at the top told as the tab's place ([onScroll]), as the daf tells its own: once the
 * pages rest there after any move, and as the view leaves when they moved since.
 */
@OptIn(FlowPreview::class)
@Composable
private fun TellThePlace(
    listState: LazyListState,
    spreads: Boolean,
    place: ScanPlace,
    onScroll: (lineId: Long) -> Unit,
) {
    val currentOnScroll by rememberUpdatedState(onScroll)
    val told = remember(listState) { ToldLine() }

    fun lineNow(): Long? = place.amudLines[amudOfScanPage(firstPageOf(listState.firstVisibleItemIndex, spreads))]

    fun tell(lineId: Long) {
        told.line = lineId
        place.topLineId = lineId
        currentOnScroll(lineId)
    }
    LaunchedEffect(listState) {
        snapshotFlow { lineNow() }
            .filterNotNull()
            .distinctUntilChanged()
            // The amud the scan opened at is the tab's already
            .onEach { if (!told.opened) told.opened(it) }
            .drop(1)
            .debounce(PLACE_DEBOUNCE_MS)
            .collect { tell(it) }
    }
    DisposableEffect(listState) {
        onDispose { lineNow()?.takeIf { told.opened && it != told.line }?.let(::tell) }
    }
}

// The line last told, from the amud the scan opened at: leaving tells a newer one only
private class ToldLine {
    var line: Long? = null
    var opened = false
        private set

    fun opened(lineId: Long) {
        opened = true
        line = lineId
    }
}

/** The amud (`35b`) of the line [lineId], by its entry in the table of contents, else by its reference. */
internal suspend fun amudOfLine(
    repository: SeforimRepository,
    lineId: Long,
): String? =
    runCatching {
        repository.getTocEntryForLine(lineId)?.text?.let(::amudOf) ?: repository.getLine(lineId)?.heRef?.let(::amudOf)
    }.getOrNull()

/** Desktop's NoScan: no scan of [tractate], where it is looked for, and a button that chooses the folder of scans. */
@Composable
internal fun NoScan(
    tractate: String,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Scrolled on a small screen, where its button would get what room the words left it
    Column(
        modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(DAF_SCAN_MISSING.format(tractate), color = Zayit.colors.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(DAF_SCAN_MISSING_HINT, color = Zayit.colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
        AccentButton(DAF_SCAN_CHOOSE, onChoose)
    }
}

// Desktop's strings (daf_scan_*), but the hint, which names no Otzaria's scans: a phone has none Pardes can read
internal const val DAF_SCAN = DesktopStrings.dafScan
internal const val DAF_SCAN_TOOLTIP = DesktopStrings.dafScanTooltip
private const val DAF_SCAN_MISSING = DesktopStrings.dafScanMissing
private const val DAF_SCAN_MISSING_HINT =
    "פרדס מחפש את הסריקה בתיקייה של גמרות סרוקות שבוחרים בהגדרות › צורת הדף. בתיקייה יש קובץ PDF לכל מסכת, בשם המסכת, " +
        "שבו כל עמוד הוא עמוד של הגמרא, מ־ב. והלאה."
private const val DAF_SCAN_CHOOSE = DesktopStrings.dafScanChoose
private const val DAF_SCAN_FAILED = DesktopStrings.dafScanFailed

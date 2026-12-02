// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafView.kt (ebec8cf1 and on),
// same package and names for what it ports: a Talmud tractate's Vilna page (צורת הדף) in the reader's place of the text,
// its amudim one below the other as wide as the view, each set by desktop's layoutAmud and drawn by its DafAmudText
// (DafSetting, DafPage: built unchanged), a tap on a word selecting its line of the library, as desktop's click does, and
// the tractate's layout downloaded in place while it is missing (DafDownloads). [isBavli], [amudIndex] and [amudTitle]
// are desktop's word for word. Not ported yet: desktop's zoom and two pages side by side, its selection and copy on the
// page, the commentaries' marks, the find on the page, the reviews' marks and a book's own pages.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.R
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.theme.ZayitFont
import io.github.kdroidfilter.seforimapp.catalog.CatalogPresets
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceParser
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

/** Whether [this] is a tractate of the Babylonian Talmud, whose page the daf view draws. */
internal val Book.isBavli: Boolean
    get() = categoryId in CatalogPresets.Ids.Categories.BAVLI_ZERAIM..CatalogPresets.Ids.Categories.BAVLI_TAHAROT

/** The order of amudim: 2a, 2b, 3a… */
internal fun amudIndex(amud: String): Int =
    amud.dropLast(1).toIntOrNull()?.let { it * 2 + if (amud.endsWith('b')) 1 else 0 } ?: Int.MAX_VALUE

/** [amud] as cited: `לה:` for 35b, `לה.` for 35a. */
internal fun amudTitle(amud: String): String =
    amud.dropLast(1).toIntOrNull()?.let { ReferenceParser.hebrewNumeral(it) + if (amud.endsWith('b')) ":" else "." } ?: amud

/** The layouts beside the library open now (its pardes-daf folder); null without a library. */
@Composable
internal fun rememberDafLayouts(): DafLayouts? {
    val app = LocalContext.current.applicationContext as ZayitApplication
    return remember(app) { app.libraryStore.libraryDir?.let { DafLayouts.of(it) } }
}

/**
 * A tractate's Vilna page ([book]) in the reader's place of its text: its amudim one below the other, on the amud of
 * [lineId] when it opens; the lines of [selectedLineIds] marked; a tap on a word selects its line of the library
 * ([onSelectLine]). Its layout downloaded in place while the library's folder has none.
 */
@Composable
fun DafView(
    book: Book,
    lineId: Long?,
    selectedLineIds: Set<Long>,
    onSelectLine: (lineId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val layouts = rememberDafLayouts() ?: return
    val downloads = remember(layouts) { DafDownloads.of(layouts) }
    val state by downloads.state.collectAsState()
    // Read again once a tractate is put in the folder (the download's revision)
    val file by produceState<DafLayoutFile?>(null, book.title, state.revision) {
        value = withContext(Dispatchers.IO) { layouts.tractate(book.title) }
    }
    val shown = file
    if (shown == null) {
        MissingLayout(book, downloads, modifier)
    } else {
        DafPages(shown, lineId, selectedLineIds, onSelectLine, modifier)
    }
}

/** The amudim of a tractate's layout [file], each laid out once off the UI thread and kept while scrolled away. */
@Composable
private fun DafPages(
    file: DafLayoutFile,
    lineId: Long?,
    selectedLineIds: Set<Long>,
    onSelectLine: (Long) -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val order = remember(file) { file.amudim.sortedBy { amudIndex(it.amud) } }
    // Every line of the tractate's printed places: read off the UI thread (some 20,000 lines)
    val index by produceState<DafIndex?>(null, file, order) { value = withContext(Dispatchers.Default) { DafIndex(file, order.map { it.amud }) } }
    // The tractate's usual block: one scale for all its amudim, each as tall as printed
    val blockWidth =
        remember(file) {
            file.amudim
                .map { it.block[2] - it.block[0] }
                .sorted()
                .let { it[it.size / 2] }
        }
    // Desktop's daf's fonts by default: the Gemara in Frank Rühl (Culmus), Rashi and Tosafot in Noto Rashi Hebrew
    val gemara = ZayitFont.FrankRuehlClm.family
    val rashi = remember { FontFamily(Font(R.font.notorashihebrew, FontWeight.Normal), Font(R.font.notorashihebrew, FontWeight.Bold)) }
    val cache = remember(file, density) { LinkedHashMap<String, AmudLayout>() }
    val measurer = remember(resolver, density) { TextMeasurer(resolver, density, LayoutDirection.Rtl, cacheSize = 0) }
    val sizes = remember(blockWidth) { DafSizes.of(blockWidth) }
    val list = rememberLazyListState()
    // On the amud of the line the reader stands on, when the page opens
    LaunchedEffect(index) { lineId?.let { index?.places?.get(it)?.first }?.let { list.scrollToItem(it) } }
    val ink = Zayit.colors.text
    val marked = Zayit.colors.accent.copy(alpha = MARKED_ALPHA)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pageWidth = with(density) { (maxWidth - PAGE_PADDING * 2).toPx() }.coerceAtLeast(1f)
        val perPoint = pageWidth / blockWidth
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(PAGE_PADDING),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(order, key = { it.amud }) { amud ->
                AmudItem(amud, cache, sizes, measurer, density, gemara, rashi, ink, marked, perPoint, selectedLineIds, onSelectLine)
            }
        }
    }
}

/** One amud: its title, and its lines as printed, laid out at the tractate's [sizes] and drawn at [perPoint]. */
@Composable
private fun AmudItem(
    amud: DafAmud,
    cache: MutableMap<String, AmudLayout>,
    sizes: DafSizes,
    measurer: TextMeasurer,
    density: Density,
    gemara: FontFamily,
    rashi: FontFamily,
    ink: Color,
    marked: Color,
    perPoint: Float,
    selectedLineIds: Set<Long>,
    onSelectLine: (Long) -> Unit,
) {
    val layout by produceState(synchronized(cache) { cache[amud.amud] }, amud) {
        if (value == null) {
            value =
                withContext(LAYOUTS) {
                    layoutAmud(amud, LAYOUT_SCALE, measurer, density, gemara, rashi, sizes) { ensureActive() }
                }.also { synchronized(cache) { cache[amud.amud] = it } }
        }
    }
    val height = (amud.block[3] - amud.block[1]) * perPoint
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(amudTitle(amud.amud), fontSize = 16.sp, color = Zayit.colors.textSecondary, textAlign = TextAlign.Center)
        val shown = layout
        if (shown == null) {
            Box(Modifier.fillMaxWidth().height(with(density) { height.toDp() }))
        } else {
            val k = perPoint / LAYOUT_SCALE
            DafAmudText(
                layout = shown,
                k = k,
                gemara = gemara,
                rashi = rashi,
                ink = ink,
                modifier = Modifier.size(with(density) { (shown.width * k).toDp() }, with(density) { (shown.height * k).toDp() }),
                highlight = { word -> marked.takeIf { amud.lines.getOrNull(word.line)?.lineIdAt(word.word) in selectedLineIds } },
                onWordClick = { word, _ -> amud.lines.getOrNull(word.line)?.lineIdAt(word.word)?.let(onSelectLine) },
            )
        }
    }
}

/** A tractate whose layout the folder has not: its download, from the newest release, with its progress. */
@Composable
private fun MissingLayout(
    book: Book,
    downloads: DafDownloads,
    modifier: Modifier,
) {
    val state by downloads.state.collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    val c = Zayit.colors
    val entry = state.manifest?.entryFor(book.title)
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(DAF_MISSING.format(book.title), fontSize = 17.sp, color = c.text, textAlign = TextAlign.Center)
            val work = state.work
            when {
                work != null -> {
                    LinearProgressIndicator(
                        progress = { (work.done.toFloat() / work.total.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.divider,
                    )
                    val percent = (work.done * PERCENT / work.total.coerceAtLeast(1L)).toInt()
                    Text(DAF_DOWNLOAD_PROGRESS.format(work.tractateHe, percent), fontSize = 13.sp, color = c.textSecondary)
                    OutlineButton(DAF_CANCEL, downloads::cancel)
                }
                state.checking || !state.checked -> Text(DAF_DOWNLOAD_CHECKING, fontSize = 13.sp, color = c.textSecondary)
                entry != null -> AccentButton(DAF_DOWNLOAD.format(book.title, megabytes(entry.size)), { downloads.download(listOf(entry)) })
                state.problem == null -> Text(DAF_DOWNLOAD_NONE.format(book.title), fontSize = 13.sp, color = c.textSecondary)
            }
            state.problem?.let { problem ->
                Text(DAF_DOWNLOAD_FAILED.format(problem), fontSize = 13.sp, color = c.error, textAlign = TextAlign.Center)
                OutlineButton(DAF_DOWNLOAD_RETRY, { downloads.refresh(force = true) })
            }
        }
    }
}

// Bytes as megabytes, one decimal, as desktop's sizes are written
private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

// The amudim laid out one at a time (some 160 lines measured each), so that they never take every core from the page
@OptIn(ExperimentalCoroutinesApi::class)
private val LAYOUTS = Dispatchers.Default.limitedParallelism(1)

/** The scale an amud is laid out at, in pixels a point (desktop's DafLinkedAmud.kt). */
internal const val LAYOUT_SCALE = 2f

private val PAGE_PADDING = 12.dp
private const val MARKED_ALPHA = 0.28f
private const val PERCENT = 100

// Desktop's strings (daf_view, daf_view_tooltip, daf_missing, daf_download*)
internal const val DAF_VIEW = "צורת הדף"
internal const val DAF_VIEW_TOOLTIP = "צורת הדף: הגמרא, רש״י ותוספות כפי שנדפסו בש״ס וילנא, שורה בשורה"
private const val DAF_MISSING = "צורת הדף של מסכת %1\$s עוד לא הוכנה"
private const val DAF_DOWNLOAD = "הורדת צורת הדף של מסכת %1\$s (%2\$s)"
private const val DAF_DOWNLOAD_CHECKING = "בודק אם יש קובץ להורדה…"
private const val DAF_DOWNLOAD_PROGRESS = "מוריד את צורת הדף של מסכת %1\$s… %2\$d%%"
private const val DAF_DOWNLOAD_NONE = "למסכת %1\$s עוד אין קובץ להורדה."
private const val DAF_DOWNLOAD_FAILED = "ההורדה נכשלה: %1\$s"
private const val DAF_DOWNLOAD_RETRY = "ניסיון נוסף"
private const val DAF_CANCEL = "ביטול"

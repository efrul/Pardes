package io.github.kdroidfilter.seforimapp.android.ui.reader

import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.text.normalizeQueryForHebrew
import io.github.kdroidfilter.seforimapp.features.bookcontent.quotelinks.TextLinks
import io.github.kdroidfilter.seforimapp.features.bookcontent.segments.SelectedPassage
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorSelection
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.DetachedCommentators
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.LineConnectionsSnapshot
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.TocFilterResult
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.listedCommentators
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.kdroidfilter.seforim.htmlparser.CommentAnchor
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.SqlVariableLimit
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.altTocIdOfSearchMatch
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.buildTocFilter
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.findInBook
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.queryNarrows
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.toSearchTocEntry
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.withAlt
import io.github.kdroidfilter.seforimapp.features.search.domain.BookDetailsLoader
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.sefaria.TOPICS_PANE
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafFound
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafPrinted
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.bookDafFound
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.MEANING_LIMIT
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.withComments
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.withMeaningComments
import io.github.kdroidfilter.seforimlibrary.core.models.AltTocEntry
import io.github.kdroidfilter.seforimlibrary.core.models.AltTocStructure
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.CommentaryWithText
import io.github.kdroidfilter.seforimlibrary.dao.repository.LineReference
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Panes of the reader (desktop features/bookcontent/ui/panes/ReaderPanes.kt), with desktop's titles. */
enum class ReaderPane(val title: String) {
    Commentaries("מפרשים"),
    Targum("תרגומים"),
    // The places that refer to the line (desktop 0.6.11 ReaderPane.References)
    References(REFERENCES),
    Sources("מקורות"),
    Notes("הערות"),
    BookInfo("פרטי הספר"),

    // Every match of the find, while it is open (Pardes desktop's FindResultsPane)
    FindResults(FIND_RESULTS_PANE),

    // The line's topics, from Sefaria (Pardes desktop's LineTopicsPane): each tab its own, as desktop's (request 113 of
    // its stage 3)
    Topics(TOPICS_PANE),

    // The source a link of the text was followed to (Pardes desktop's LinkSourcePane): each tab its own, while it reads
    // one (request 114 of its stage 3)
    LinkSource(LINK_SOURCE_PANE),

    // The related book the tab reads, at the place parallel to its line (Pardes desktop's RelatedBookPane): each tab its
    // own, while it reads one (request 115 of its stage 3)
    Related(RELATED_BOOK_PANE),
}

/** A tablet's commentators in panes of their own at most (desktop's are eight, in a window wider than a tablet). */
const val MAX_OWN_COMMENTATORS = 3

/** A request to bring a line into view; [top] puts it at the top (a TOC jump), else only when hidden. */
data class ScrollRequest(val index: Int, val lineId: Long, val top: Boolean, val stamp: Long = System.nanoTime())

/** A pending note (desktop NoteDraftAnchor): anchored, not saved until typed. */
data class NoteDraftAnchor(val lineId: Long, val startOffset: Int, val endOffset: Int, val quote: String)

/** Desktop AltTocState: the alternative structure under the TOC (פרשות, דפים…) and its headings in the text. */
data class AltTocUi(
    val structures: List<AltTocStructure> = emptyList(),
    val selectedStructureId: Long? = null,
    val entries: List<AltTocEntry> = emptyList(),
    val expanded: Set<Long> = emptySet(),
    val children: Map<Long, List<AltTocEntry>> = emptyMap(),
    val selectedEntryId: Long? = null,
    val lineHeadings: Map<Long, List<AltTocEntry>> = emptyMap(),
    val entriesById: Map<Long, AltTocEntry> = emptyMap(),
)

/**
 * The find-in-page session (desktop AppSettings find bar of the tab + BookContentView findResults): [results] are
 * those of [resultsQuery] (null while computing), [current] the match the arrows reached.
 *
 * [smart]: desktop's smart mode (AppSettings.findSmartMode), on when a search result opened the book with its query in
 * the bar: it finds the lines the search finds, one match each, lit with the search's highlighting, not the literal
 * phrase ([findSmartMatchesInBook]); by meaning ([byMeaning]) where the semantic search's pack is installed, as Pardes
 * desktop's. Where the bar offers desktop's toggle for it ([ReaderViewModel.setFindToggle]) it stays on until turned off;
 * elsewhere typing another query is the literal find again. [resultsSmart] is the mode of [results].
 */
data class FindState(
    val open: Boolean = false,
    val query: String = "",
    val results: BookFindMatches? = null,
    val resultsQuery: String = "",
    val current: BookFindMatches.Match? = null,
    val focusRequest: Int = 0,
    val smart: Boolean = false,
    val resultsSmart: Boolean = false,
    val byMeaning: Boolean = false,
    /**
     * Pardes desktop's find on the daf: the Gemara's matches with those of the comments printed on it, in the daf's
     * order (DafFindComments: each line index a place in that order), for the query [dafResultsQuery]; and the comments
     * found by meaning, marked whole.
     */
    val dafResults: BookFindMatches? = null,
    val dafResultsQuery: String = "",
    val dafComments: Set<Long> = emptySet(),
) {
    /** The query highlighted in the text and the panes: the typed one, from 2 letters, while the bar is open. */
    val activeQuery: String get() = if (open && query.trim().length >= 2) query else ""

    /** The smart find's lines once known for the query shown: only they are lit (null while they are computed). */
    val smartLines: BookFindMatches? get() = results?.takeIf { smart && resultsSmart && resultsQuery == query }

    /** The daf's matches of the query shown, once known (null while they are worked out). */
    val dafMatches: BookFindMatches? get() = dafResults?.takeIf { dafResultsQuery == query && query.isNotEmpty() }

    /** The find as its bar counts it over the daf: the daf's matches in its results' place. */
    fun onDaf(): FindState = copy(results = dafMatches, resultsQuery = if (dafMatches != null) query else "")
}

/** Which lines a pane shows the links of: the primary line (its section when it heads one), or a manual multi-selection. */
sealed interface LinkSelection {
    data class Single(val lineId: Long) : LinkSelection

    data class Multi(val lineIds: List<Long>) : LinkSelection
}

data class ReaderUiState(
    val loading: Boolean = true,
    val book: Book? = null,
    /** Categories from the root down to the book's. */
    val categories: List<Category> = emptyList(),
    val totalLines: Int = 0,
    val selectedLineIds: Set<Long> = emptySet(),
    val primaryLineId: Long? = null,
    val primaryLineIndex: Int? = null,
    /** The selection is a TOC heading's section (thin bar for its lines, targum only by default). */
    val isTocEntrySelection: Boolean = false,
    /**
     * The passage of the primary line tapped in the text, part of the selection: any other change of the selection
     * lets it go ([withPassageOfItsSelection]). Not persisted (desktop 0.6.12 ContentState.selectedPassage).
     */
    val selectedPassage: SelectedPassage? = null,
    /**
     * The commentators (book ids) the commentaries pane shows on its current page: only their passages answer in the
     * text, none while the pane is closed. Reported by the pane, which alone knows its page. Not persisted.
     */
    val visibleCommentatorIds: Set<Long> = emptySet(),
    /** Touch stand-in for Ctrl+click: taps add or remove lines. */
    val multiSelect: Boolean = false,
    val scrollRequest: ScrollRequest? = null,
    val tocRoots: List<TocEntry> = emptyList(),
    val tocExpanded: Set<Long> = emptySet(),
    val tocChildren: Map<Long, List<TocEntry>> = emptyMap(),
    val selectedTocId: Long? = null,
    /** TOC path of the primary line, root first (desktop toc.breadcrumbPath). */
    val breadcrumb: List<TocEntry> = emptyList(),
    /**
     * Where the text stands: the line the breadcrumb, the phone's subtitle, the tab title and the links name, and its
     * TOC path (null until known). The primary line while it is on screen, else the line the reader scrolled or
     * jumped to (see [ReaderViewModel.followPlace]): desktop's breadcrumb follows the selection only, and a fast-scroller
     * drop, which selects nothing, left the phone's subtitle on the chapter the reader had left.
     */
    val placeLineId: Long? = null,
    val placePath: List<TocEntry>? = null,
    /** The TOC search bar's query, null while it is hidden. */
    val tocSearch: String? = null,
    val tocSearchResult: TocFilterResult? = null,
    val altToc: AltTocUi = AltTocUi(),
    /** Line panes open on a tablet (desktop's independent toggles). */
    val panes: Set<ReaderPane> = emptySet(),
    /**
     * The commentators taken out of the commentaries pane to panes of their own, a tablet's, by name, in the order they
     * were taken out (Pardes desktop's detachedCommentators, 1.0.4 to 1.0.6, kept by DetachedCommentators): the tab
     * keeps them from book to book, where the same name is another book.
     */
    val ownCommentators: List<String> = emptyList(),
    /** The pane a phone shows under the text (one at a time). */
    val phonePane: ReaderPane? = null,
    val showToc: Boolean = true,
    val showTree: Boolean = false,
    val shnayimMikra: Boolean = false,
    /** A tractate shown as its Vilna page in the text's place (Pardes desktop's daf view, DafView). */
    val dafShown: Boolean = false,
    /** Where the daf opens: the text's place when it was turned on (desktop's openAt). */
    val dafOpenAt: Long? = null,
    /** A tractate shown as its scan in place of its text or its daf (Pardes desktop's scan view, DafScanReader). */
    val scanShown: Boolean = false,
    /** Where the scan opens: the text's or the daf's place when it was turned on. */
    val scanOpenAt: Long? = null,
    /** The comment a tap on its own words selected on the daf, whose commentary the daf's button opens (desktop's DafPlace). */
    val dafComment: Long? = null,
    /** Lines (by index) of a passage to read, tinted, with an end mark (desktop MarkedRange). */
    val markedRange: IntRange? = null,
    val diacritics: DiacriticsMode = DiacriticsMode.All,
    /**
     * The commentators the book's lines show (desktop CommentatorSelection: selectedCommentatorsByBook, and "כל
     * המפרשים" kept with the ones unchecked since). A line's own are derived from it, as desktop reapplies them.
     */
    val commentators: CommentatorSelection = CommentatorSelection(),
    val noteDraft: NoteDraftAnchor? = null,
    val find: FindState = FindState(),
    /** The search a result was opened from: its words stay highlighted (the engine's rule) while the bar shows it. */
    val searchQuery: String? = null,
) {
    val rootCategory: Category? get() = categories.firstOrNull()

    /** The selection the panes follow (desktop: manual multi-selection = all lines, TOC selection = its primary line). */
    val linkSelection: LinkSelection?
        get() {
            val primary = primaryLineId ?: return null
            return if (selectedLineIds.size > 1 && !isTocEntrySelection) LinkSelection.Multi(selectedLineIds.toList()) else LinkSelection.Single(primary)
        }

    /**
     * A tap on [lineId] would leave the selection as it is: the line is the one selected, or the heading whose section
     * is (a tap on another line, on a multi-selection or in multi-select mode changes it).
     */
    fun tapKeepsSelection(lineId: Long): Boolean =
        !multiSelect && primaryLineId == lineId && (selectedLineIds.size == 1 || isTocEntrySelection)

    /**
     * Whether a tap on a passage of [lineId] must select its line first: not when the line is the primary of the
     * selection and that selection is the line alone or its TOC section (desktop needsLineSelectionFor).
     */
    fun needsLineSelectionFor(lineId: Long): Boolean = !(primaryLineId == lineId && (selectedLineIds.size == 1 || isTocEntrySelection))

    /** The desktop TOC skips a lone root wrapping the book (its title): its children are the first level. */
    val tocDisplayRoots: List<TocEntry>
        get() = tocRoots.singleOrNull()?.takeIf { it.hasChildren }?.let { tocChildren[it.id] } ?: tocRoots

    /** The primary line's chapter: its TOC entry, unless it repeats the book title (the history visit's heading). */
    val heading: String get() = headingOf(breadcrumb)

    /** The TOC path of the place on screen ([placePath]), the primary line's until that is known. */
    val placeBreadcrumb: List<TocEntry> get() = placePath ?: breadcrumb

    /** The chapter on screen: the subtitle's and the tab title's. */
    val placeHeading: String get() = headingOf(placeBreadcrumb)

    private fun headingOf(path: List<TocEntry>): String = path.lastOrNull()?.text?.takeIf { it.isNotBlank() && it != book?.title }.orEmpty()
}

/**
 * The reader of one tab: desktop 0.6.11 BookContentViewModel with its use cases (ContentUseCase selection,
 * TocUseCase, AltTocUseCase, CommentariesUseCase selections, NotesUseCase visibility, CategoryDisplaySettingsUseCase),
 * and the book view's find-in-page (BookContentView). Lines are paged by index in chunks of [CHUNK].
 */
class ReaderViewModel(private val app: ZayitApplication, private val destination: Destination.Book) : ViewModel() {
    private val repository: SeforimRepository = app.libraryStore.repository()
    val bookId: Long = destination.bookId

    /** The title its tab was opened with, shown until the book is read. */
    val openedTitle: String = destination.title

    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    /** Lines by index, filled chunk by chunk as the list scrolls. */
    val lines = mutableStateMapOf<Int, Line>()
    private val loadedChunks = HashSet<Int>()
    private val indexById = HashMap<Long, Int>()

    // Chunks asked for and not yet read, read one at a time by [chunkLoader], the nearest to the latest ask first (all
    // on the main thread, between the reads)
    private val pendingChunks = HashSet<Int>()
    private var loadTarget = 0
    private val loadSignal = Channel<Unit>(Channel.CONFLATED)
    private var chunkLoader: Job? = null

    /** What each line links to, prefetched for the visible lines (desktop BookTabUi connections cache). */
    val connections = mutableStateMapOf<Long, LineConnectionsSnapshot>()
    private val lineConnections = LineConnections(repository) { _state.value.book?.title.orEmpty() }
    private val inFlight = HashSet<Long>()

    // The places panes' links, by kind and lines (LRU): the rail's button asks for them first, then the pane
    private val placeLinksCache = object : LinkedHashMap<Pair<LinePlaces, List<Long>>, List<LineReference>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<LinePlaces, List<Long>>, List<LineReference>>?): Boolean =
            size > MAX_PLACE_LINKS_CACHED
    }

    private val _charCounts = MutableStateFlow<IntArray?>(null)

    /** Per-line character counts, for the fast scroller's proportions (desktop bookCharCounts). */
    val charCounts: StateFlow<IntArray?> = _charCounts.asStateFlow()

    private val _details = MutableStateFlow<SearchEntity.BookEntity?>(null)

    /** The book-details pane's data (desktop bookDetailsFlow), loaded when first asked. */
    val details: StateFlow<SearchEntity.BookEntity?> = _details.asStateFlow()
    private var detailsRequested = false

    private var findJob: Job? = null
    private var findToggleOffered = false
    private var tocSearchJob: Job? = null
    private var bookToc: Deferred<List<TocEntry>?>? = null
    private var noteDraftBaseline: Long? = null
    private val sectionCache = HashMap<Long, List<Long>>()

    // The place on screen ([followPlace]): a scroll settles on line after line of the same chapter, so the TOC entry of
    // each line and the path of each entry are read once (the selection fills them too)
    private var placeJob: Job? = null
    private val tocIdByLine = HashMap<Long, Long?>()
    private val tocPathById = HashMap<Long, List<TocEntry>>()

    /** The draft whose editor already took the cursor (see [claimNoteDraftFocus]); compared by identity. */
    private var focusedNoteDraft: NoteDraftAnchor? = null

    init {
        viewModelScope.launch {
            runCatching { load() }.onFailure { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "Book $bookId failed to load", e)
                _state.update { it.copy(loading = false) }
            }
        }
        viewModelScope.launch {
            app.userData.categoryDisplay.categoryChanges.collect { id -> if (id == _state.value.rootCategory?.id) refreshDiacritics() }
        }
    }

    private suspend fun load() {
        val book = repository.getBookCore(bookId)?.withLinkedPanes() ?: run {
            _state.update { it.copy(loading = false) }
            return
        }
        val chain = ArrayList<Category>()
        var catId: Long? = book.categoryId
        while (catId != null && chain.size < 64) {
            val c = repository.getCategory(catId) ?: break
            chain.add(0, c)
            catId = c.parentId
        }
        val diacritics = chain.firstOrNull()?.let { app.userData.categoryDisplay.getDiacritics(it.id) } ?: DiacriticsMode.All
        // The book's own, else the reader's default, set on it or on a book beside it (Pardes desktop 24f7c58e: also when it
        // shows none), else the library's
        val commentators = app.prefs.commentatorSelection(bookId)
            ?: runCatching { app.userData.commentatorDefaults.of(bookId) }.getOrNull()
            ?: CommentatorSelection(remembered = runCatching { repository.getDefaultCommentatorIdsForBook(bookId).toSet() }.getOrDefault(emptySet()))
        val requested = destination.lineId?.let { repository.getLine(it) }?.takeIf { it.bookId == bookId }
        // Opened plainly: the first TOC leaf's first line is selected (desktop loadBookData), its section when it heads one.
        val initial = requested ?: firstTocLine(book)
        val marked = destination.endLineId?.let { end ->
            val last = repository.getLine(end)?.lineIndex
            val first = requested?.lineIndex
            if (first != null && last != null && last >= first) first..last else null
        }
        val seeded = destination.findQuery?.takeIf { q -> q.trim().length >= 2 }
        // The lines it opens on, read before the text shows: its first frame is the text there, not empty rows that
        // fill in and change height a moment later
        loadChunksNow(initial?.lineIndex ?: 0, book.totalLines)
        _state.update {
            it.copy(
                loading = false,
                book = book,
                categories = chain,
                totalLines = book.totalLines,
                diacritics = diacritics,
                commentators = commentators,
                shnayimMikra = destination.shnayimMikra && book.isChumash,
                markedRange = marked,
                searchQuery = seeded,
                // A search result's find bar is there with the first frame, so the passage put at the top below lands
                // under the bar rather than behind it (openFind below then counts its matches)
                find = if (seeded != null) it.find.copy(open = true, query = seeded, smart = true) else it.find,
                panes = if (destination.openNotes) setOf(ReaderPane.Notes) else emptySet(),
                phonePane = if (destination.openNotes) ReaderPane.Notes else null,
                // With the text's first frame: the selection's queries below would otherwise leave the book's start
                // on screen meanwhile, and the tab's anchor and history there
                scrollRequest = requested?.let { line -> ScrollRequest(line.lineIndex, line.id, top = true) },
            )
        }
        initial?.let { line ->
            ensureLoaded(line.lineIndex)
            selectLineInternal(line, toggle = false)
        } ?: ensureLoaded(0)
        seeded?.let { openFind(it, focus = false) }
        launchSafely("TOC of ${book.id}") { loadRootToc(book, initial?.id) }
        launchSafely("alt TOC of ${book.id}") { loadAltStructures(book) }
        viewModelScope.launch { _charCounts.value = runCatching { repository.getBookCharCounts(bookId) }.getOrNull() }
    }

    private suspend fun firstTocLine(book: Book): Line? = runCatching {
        val first = repository.getBookRootToc(book.id).firstOrNull()
        val target = first?.let { repository.getFirstLeafTocId(it.id) ?: it.id }
        val id = target?.let { repository.getLineIdsForTocEntry(it).firstOrNull() } ?: repository.getLineByIndex(book.id, 0)?.id
        id?.let { repository.getLine(it) }
    }.getOrNull()

    /** A coroutine of the reader whose DB failure is logged rather than crashing the app (desktop runSuspendCatching). */
    private fun launchSafely(what: String, block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$what failed", e)
        }
    }

    // ---- Lines ----

    /**
     * The lines around [index] (its chunk and the two beside it), read soon. A fast-scroller drag asks for a new place
     * every frame: the asks are conflated, one chunk read at a time, the latest place first, and those a drag only
     * passed on its way (far from the latest ask) are dropped; still on screen, their lines ask again.
     */
    fun ensureLoaded(index: Int) {
        val chunk = index / CHUNK
        val total = max(1, _state.value.totalLines)
        loadTarget = chunk
        for (c in chunk - 1..chunk + 1) {
            if (c < 0 || c * CHUNK >= total || c in loadedChunks) continue
            pendingChunks.add(c)
        }
        pendingChunks.removeAll { abs(it - chunk) > LOAD_WINDOW_CHUNKS }
        if (pendingChunks.isEmpty()) return
        if (chunkLoader == null) {
            chunkLoader = viewModelScope.launch {
                while (true) {
                    loadSignal.receive()
                    loadPendingChunks()
                }
            }
        }
        loadSignal.trySend(Unit)
    }

    private suspend fun loadPendingChunks() {
        while (true) {
            val target = loadTarget
            val c = pendingChunks.minByOrNull { abs(it - target) } ?: return
            pendingChunks.remove(c)
            if (!loadedChunks.add(c)) continue
            val start = c * CHUNK
            val loaded = try {
                readChunk(start)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lines $start.. of $bookId failed to load", e)
                loadedChunks.remove(c)
                emptyList()
            }
            for (l in loaded) {
                lines[l.lineIndex] = l
                indexById[l.id] = l.lineIndex
            }
        }
    }

    /**
     * The lines of the chunk that starts at [start], with the links Pardes adds to the texts (the verses the Talmud quotes,
     * the marks of the notes, the sages' names: Pardes desktop's TextLinks, as its LinesPagingSource adds them to each
     * page it loads), off the main thread.
     */
    private suspend fun readChunk(start: Int): List<Line> {
        val read = repository.getLines(bookId, start, start + CHUNK - 1)
        return withContext(Dispatchers.IO) {
            if (TextLinks.covers(bookId)) TextLinks.decorate(bookId, read) { ids -> repository.getLinesByIds(ids.toList()) } else read
        }
    }

    /**
     * This book with the panes its links allow where its flags say none: the library's חברותא and its notes have links
     * both ways and no flag, so that the notes could not be opened as commentaries on חברותא, nor the Gemara as its
     * source (Pardes desktop e4a35b2d, LibraryLinks.connectionsOf, once a book).
     */
    private suspend fun Book.withLinkedPanes(): Book {
        if (hasCommentaryConnection && hasSourceConnection) return this
        val linked = app.libraryLinks.connectionsOf(id)
        return copy(
            hasCommentaryConnection = hasCommentaryConnection || linked.commentedOn,
            hasSourceConnection = hasSourceConnection || linked.comments,
        )
    }

    /** [index]'s chunk read now, and the next one when [index] is in its second half (the screen goes on into it). */
    private suspend fun loadChunksNow(index: Int, totalLines: Int) {
        val chunk = index / CHUNK
        val chunks = if (index % CHUNK >= CHUNK / 2) listOf(chunk, chunk + 1) else listOf(chunk)
        for (c in chunks) {
            if (c * CHUNK >= max(1, totalLines) || !loadedChunks.add(c)) continue
            val start = c * CHUNK
            val loaded = try {
                readChunk(start)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lines $start.. of $bookId failed to load", e)
                loadedChunks.remove(c)
                continue
            }
            for (l in loaded) {
                lines[l.lineIndex] = l
                indexById[l.id] = l.lineIndex
            }
        }
    }

    /**
     * Every line from [from] to [to] read now: a text selection may reach over lines a jump passed without loading
     * them (the fast scroller, Ctrl+End, the TOC), and its actions read them all.
     */
    suspend fun loadRange(from: Int, to: Int) {
        val last = min(to, _state.value.totalLines - 1)
        var c = max(0, from) / CHUNK
        while (c * CHUNK <= last) {
            val start = c * CHUNK
            if ((max(start, from)..min(start + CHUNK - 1, last)).any { lines[it] == null }) {
                val loaded = try {
                    readChunk(start)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Lines $start.. of $bookId failed to load", e)
                    null
                }
                // Marked loaded only once read: a chunk that failed (or whose read was cancelled) is asked for again
                if (loaded != null) {
                    for (l in loaded) {
                        lines[l.lineIndex] = l
                        indexById[l.id] = l.lineIndex
                    }
                    loadedChunks.add(c)
                }
            }
            c++
        }
    }

    suspend fun lineIndexOf(lineId: Long): Int? = indexById[lineId] ?: repository.getLine(lineId)?.takeIf { it.bookId == bookId }?.lineIndex

    fun lineById(lineId: Long): Line? = indexById[lineId]?.let { lines[it] }

    /** The plain text of a line WITH diacritics: what highlights and notes count their offsets on (desktop). */
    fun plainText(line: Line): String = buildAnnotatedFromHtml(line.content, 16f).text

    // ---- Selection (desktop ContentUseCase.selectLine / loadAndSelectLine) ----

    /** A tap on a line: selects it, its section when it is a heading; in multi-select mode, adds or removes it. */
    fun onLineTap(line: Line) {
        viewModelScope.launch {
            selectLineInternal(line, toggle = _state.value.multiSelect)
            // A tap on the line outside any passage lets the passage go
            if (!_state.value.multiSelect) clearPassage()
        }
    }

    /** A tap on a passage of [line] (desktop PassageSelected): selects the line, when it is not already, and the passage. */
    fun onPassageTap(line: Line, passage: SelectedPassage) {
        viewModelScope.launch {
            if (_state.value.needsLineSelectionFor(line.id)) selectLineInternal(line, toggle = false)
            _state.update { it.copy(selectedPassage = passage).withPassageOfItsSelection(previous = it) }
        }
    }

    /** A tap on the selected line outside any passage lets its passage go (desktop LineSelected). */
    fun clearPassage() = _state.update { if (it.selectedPassage == null) it else it.copy(selectedPassage = null) }

    /** The commentators the commentaries pane shows on its page (none once it goes; desktop CommentariesVisibleChanged). */
    fun setVisibleCommentators(ids: Set<Long>) = _state.update { if (it.visibleCommentatorIds == ids) it else it.copy(visibleCommentatorIds = ids) }

    /** Ctrl+click (a keyboard) or the multi-select mode: adds or removes [line]. */
    fun toggleLine(line: Line) {
        viewModelScope.launch { selectLineInternal(line, toggle = true) }
    }

    fun setMultiSelect(on: Boolean) = _state.update { it.copy(multiSelect = on) }

    /** TOC, breadcrumb, alt TOC and parts: select the line and put it at the top. */
    fun loadAndSelectLine(lineId: Long, syncAltToc: Boolean = true) {
        launchSafely("line $lineId") {
            val line = repository.getLine(lineId)?.takeIf { it.bookId == bookId } ?: return@launchSafely
            ensureLoaded(line.lineIndex)
            selectLineInternal(line, toggle = false, syncAltToc = syncAltToc)
            _state.update { it.copy(scrollRequest = ScrollRequest(line.lineIndex, line.id, top = true)) }
        }
    }

    /** ↑ / ↓ keys: the previous or next line. */
    fun selectAdjacent(forward: Boolean) {
        launchSafely("adjacent line") {
            val index = _state.value.primaryLineIndex ?: return@launchSafely
            val line = (if (forward) repository.getNextLine(bookId, index) else repository.getPreviousLine(bookId, index)) ?: return@launchSafely
            ensureLoaded(line.lineIndex)
            selectLineInternal(line, toggle = false)
            _state.update { it.copy(scrollRequest = ScrollRequest(line.lineIndex, line.id, top = false)) }
        }
    }

    private suspend fun selectLineInternal(line: Line, toggle: Boolean, syncAltToc: Boolean = true) {
        indexById[line.id] = line.lineIndex
        val s = _state.value
        if (toggle) {
            val already = line.id in s.selectedLineIds
            val next = if (already) s.selectedLineIds - line.id else s.selectedLineIds + line.id
            val primary = if (already) next.firstOrNull() else line.id
            _state.update {
                it.copy(
                    selectedLineIds = next,
                    primaryLineId = primary,
                    primaryLineIndex = primary?.let { id -> indexById[id] },
                    isTocEntrySelection = false,
                    multiSelect = it.multiSelect && next.isNotEmpty(),
                ).withPassageOfItsSelection(previous = it)
            }
        } else {
            val heading = runCatching { repository.getHeadingTocEntryByLineId(line.id) }.getOrNull()
            val ids = if (heading != null) sectionWindow(heading.id, line.id).toSet() + line.id else setOf(line.id)
            _state.update {
                it.copy(selectedLineIds = ids, primaryLineId = line.id, primaryLineIndex = line.lineIndex, isTocEntrySelection = heading != null)
                    .withPassageOfItsSelection(previous = it)
            }
        }
        val primary = _state.value.primaryLineId
        if (primary != null && primary != noteDraftBaseline && _state.value.noteDraft != null) _state.update { it.copy(noteDraft = null) }
        val tocLine = primary ?: line.id
        val tocId = runCatching { repository.getTocEntryIdForLine(tocLine) }.getOrNull()
        val path = tocId?.let { runCatching { repository.getAncestorPath(it) }.getOrNull() }.orEmpty()
        // The selection is usually the place next (tapped on screen, or brought there by the TOC, the keys, a link):
        // [followPlace] finds its chapter here without asking the DB again (only answers read: a failed read is null too)
        if (tocId != null && path.isNotEmpty()) {
            tocIdByLine[tocLine] = tocId
            tocPathById[tocId] = path
        }
        _state.update { it.copy(selectedTocId = tocId, breadcrumb = path) }
        if (tocId != null) expandTocPath(path)
        prefetchConnections(listOf(tocLine))
        if (syncAltToc) selectAltEntryForLine(tocLine)
    }

    /** Up to 128 lines of a section around [lineId] (desktop's sliding window). */
    private suspend fun sectionWindow(tocId: Long, lineId: Long): List<Long> {
        val all = sectionCache[tocId] ?: runCatching { repository.getLineIdsForTocEntry(tocId) }.getOrElse { emptyList() }.also { sectionCache[tocId] = it }
        if (all.size <= MAX_SECTION) return all
        val idx = all.indexOf(lineId).coerceAtLeast(0)
        val start = (idx - MAX_SECTION / 2).coerceAtLeast(0)
        return all.subList(start, min(all.size, start + MAX_SECTION))
    }

    fun consumeScrollRequest(request: ScrollRequest) = _state.update { if (it.scrollRequest == request) it.copy(scrollRequest = null) else it }

    /**
     * The fast scroller's bubble for the line at [index], loaded or not: its reference ("בראשית לז, ט"), else the last
     * two levels of its TOC path below the book's title (the bubble is one line), else the title.
     */
    suspend fun placeLabel(index: Int): String? {
        val title = _state.value.book?.title
        val line = lines[index] ?: runCatching { repository.getLineByIndex(bookId, index) }.getOrNull() ?: return title
        line.heRef?.takeIf { it.isNotBlank() }?.let { return it }
        val path = runCatching { repository.getTocEntryIdForLine(line.id)?.let { repository.getAncestorPath(it) } }.getOrNull().orEmpty()
        return path.map { it.text }.filter { it.isNotBlank() && it != title }.takeLast(2).joinToString(" › ").ifEmpty { title }
    }

    /**
     * The screen settled on [lineId] (the primary line while it shows, else the line the text scrolled or jumped to):
     * the breadcrumb, the phone's subtitle and the tab title follow it, whatever moved the text (a scroll, a fast-scroller
     * drop, a find match, a jump), with no selection change. The latest call wins.
     */
    fun followPlace(lineId: Long) {
        placeJob?.cancel()
        if (lineId == _state.value.placeLineId) return
        placeJob = launchSafely("place of $lineId") {
            val tocId = if (lineId in tocIdByLine) tocIdByLine[lineId] else repository.getTocEntryIdForLine(lineId).also { tocIdByLine[lineId] = it }
            val path = tocId?.let { id -> tocPathById[id] ?: repository.getAncestorPath(id).also { tocPathById[id] = it } }.orEmpty()
            _state.update { it.copy(placeLineId = lineId, placePath = path) }
        }
    }

    /** The fast scroller dropped on [index]: no selection, just the place. */
    fun scrollToIndex(index: Int) {
        val i = index.coerceIn(0, max(0, _state.value.totalLines - 1))
        ensureLoaded(i)
        _state.update { it.copy(scrollRequest = ScrollRequest(i, -1, top = true)) }
    }

    // ---- Connections and pane selections (desktop CommentariesUseCase) ----

    fun prefetchConnections(ids: List<Long>) {
        val missing = ids.filterNot { it in connections || it in inFlight }.distinct()
        if (missing.isEmpty()) return
        inFlight += missing
        viewModelScope.launch {
            runCatching { lineConnections.load(missing) }.onSuccess { connections.putAll(it) }.onFailure { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "connections of $missing", e)
            }
            inFlight -= missing.toSet()
        }
    }

    /** The connections the panes show for [selection]: the line's, or the union of a multi-selection's. */
    suspend fun connectionsOf(selection: LinkSelection): LineConnectionsSnapshot = try {
        when (selection) {
            is LinkSelection.Single -> connections[selection.lineId] ?: lineConnections.of(selection.lineId).also { connections[selection.lineId] = it }
            is LinkSelection.Multi -> lineConnections.union(selection.lineIds)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A library read that fails (a truncated or corrupt seforim.db): the pane shows none instead of closing the app
        Log.w(TAG, "Connections of $selection failed", e)
        LineConnectionsSnapshot()
    }

    /**
     * A line's list ([listed], its commentators with their groups) now has [selected] checked: the change is the
     * book's too (desktop). A line shows `commentators.shownOf(listed)`, derived again for every line as desktop
     * reapplies the book's on each selected line, so a line chosen for before neither keeps what was unchecked since
     * elsewhere nor misses what was checked. Only what the list showed checked can have been unchecked there: a line
     * with none of the book's commentators no longer makes the book forget them all when one of its own is checked.
     */
    fun updateSelectedCommentators(selected: Set<Long>, listed: Map<Long, String>) {
        updateCommentators { it.changed(previous = it.shownOf(listed), selected = selected, listed = listed) }
    }

    /** "כל המפרשים" checked or unchecked (desktop setAllCommentators): all of them on every line, or none. */
    fun setAllCommentators(checked: Boolean) {
        updateCommentators { if (checked) it.allChecked() else it.allUnchecked() }
    }

    /**
     * [group]'s checkbox ("ראשונים על התנ״ך") checked or unchecked on a line whose list is [listed] (desktop
     * setCommentatorGroup): all of the group's commentators on every line, or none of them. The group's commentators
     * the book remembers or hides that this line does not list count too.
     */
    fun setCommentatorGroup(group: String, checked: Boolean, listed: Map<Long, String>) = launchSafely("Commentator group $group") {
        val before = _state.value.commentators
        val elsewhere = (before.remembered + before.excluded) - listed.keys
        val members = listed.filterValues { it == group }.keys + elsewhere.filter { lineConnections.groupOf(it) == group }
        updateCommentators { if (checked) it.groupChecked(group, members) else it.groupUnchecked(group, members) }
    }

    /** Sets the commentators the book shows as the reader's default for it and for the books beside it (Pardes desktop). */
    fun setCommentatorsDefault() = launchSafely("Commentators default") {
        app.userData.commentatorDefaults.set(bookId, _state.value.commentators)
    }

    /**
     * Lets go of the reader's default the book takes: the books that took it open with the library's own again. What
     * the book shows now stays, so that setting it again brings the same default back.
     */
    fun clearCommentatorsDefault() = launchSafely("Commentators default cleared") {
        app.userData.commentatorDefaults.clear(bookId)
    }

    private fun updateCommentators(change: (CommentatorSelection) -> CommentatorSelection) {
        _state.update { s ->
            val commentators = change(s.commentators)
            if (commentators == s.commentators) return@update s
            app.prefs.setCommentatorSelection(bookId, commentators)
            s.copy(commentators = commentators)
        }
    }

    /**
     * One page of the links of [selection] to [targetBookId] of [type] (desktop CommentsForLineOrTocPagingSource,
     * LineTargumPagingSource and their multi-line variants): a heading stands for its section.
     */
    suspend fun linksPage(selection: LinkSelection, type: ConnectionType, targetBookId: Long, offset: Int, limit: Int): List<CommentaryWithText> {
        val ids = when (selection) {
            is LinkSelection.Single -> sectionOrLine(selection.lineId, windowed = type == ConnectionType.COMMENTARY)
            is LinkSelection.Multi -> selection.lineIds
        }
        val distinct = type != ConnectionType.COMMENTARY && ids.size > 1
        return runCatching {
            // A whole section (a heading's targum and sources) can pass the 999 bound parameters of SQLite below 3.32
            SqlVariableLimit.linksPage(ids, type, distinct, offset, limit) { lineIds, o, l ->
                repository.getCommentariesForLineRange(
                    lineIds = lineIds,
                    activeCommentatorIds = setOf(targetBookId),
                    connectionTypes = setOf(type),
                    offset = o,
                    limit = l,
                    distinctByTargetLine = distinct,
                )
            }
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            emptyList()
        }
    }

    private suspend fun sectionOrLine(lineId: Long, windowed: Boolean): List<Long> {
        val heading = runCatching { repository.getHeadingTocEntryByLineId(lineId) }.getOrNull() ?: return listOf(lineId)
        val lines = (sectionCache[heading.id] ?: repository.getLineIdsForTocEntry(heading.id).also { sectionCache[heading.id] = it }).filter { it != lineId }
        if (!windowed || lines.size <= MAX_COMMENT_WINDOW) return lines.ifEmpty { listOf(lineId) }
        return lines.take(MAX_COMMENT_WINDOW)
    }

    /** The line of [commentatorId]'s book its first commentary on [selection] is (desktop resolveCommentaryTargetLine). */
    suspend fun commentaryTargetLine(selection: LinkSelection, commentatorId: Long): Long? = try {
        linksPage(selection, ConnectionType.COMMENTARY, commentatorId, 0, 1).firstOrNull()?.link?.targetLineId
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "commentary target of $commentatorId", e)
        null
    }

    // ---- The places panes (desktop 0.6.11 LinePlacesView) ----

    /** The lines the places panes list the places of: every selected line (a heading's section, a multi-selection), else the primary line. */
    fun placesLineIds(s: ReaderUiState): List<Long> = placesLineIds(s.selectedLineIds, s.primaryLineId)

    /** The [kind] links of [lineIds]: the pane's own query, which also tells the rail's button whether it has any. */
    private suspend fun placeLinks(kind: LinePlaces, lineIds: List<Long>): List<LineReference> {
        val key = kind to lineIds
        synchronized(placeLinksCache) { placeLinksCache[key] }?.let { return it }
        val links = linePlaceLinks(kind, repository, lineIds, app.libraryLinks)
        synchronized(placeLinksCache) { placeLinksCache[key] = links }
        return links
    }

    /** The [kind] places of [lineIds], grouped for their pane; none when the library read fails. */
    suspend fun linePlaces(kind: LinePlaces, lineIds: List<Long>): LineReferences = try {
        val links = placeLinks(kind, lineIds)
        if (links.isEmpty()) LineReferences.Empty else loadLinePlaces(kind, repository, linesOf(repository, lineIds), links)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A library read that fails (a truncated or corrupt seforim.db): the pane shows none instead of closing the app
        Log.w(TAG, "$kind of $lineIds failed", e)
        LineReferences.Empty
    }

    /** Whether [lineIds] have [kind] places; null when unknown (a failed read), which counts as yes, as desktop's null. */
    suspend fun hasPlaces(kind: LinePlaces, lineIds: List<Long>): Boolean? = try {
        if (lineIds.isEmpty()) null else placeLinks(kind, lineIds).isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "$kind of $lineIds failed", e)
        null
    }

    // ---- Panes ----

    /** A rail or toolbar toggle (desktop ToggleCommentaries / ToggleTargum / ToggleSources / ToggleNotes). */
    fun togglePane(pane: ReaderPane) = _state.update { s ->
        if (pane in s.panes) {
            val rest = s.panes - pane
            s.copy(panes = rest, phonePane = if (s.phonePane == pane) null else s.phonePane)
        } else {
            s.copy(panes = s.panes + pane, phonePane = pane)
        }
    }

    /** Phone: shows [pane] under the text (its tab), or hides it when it is the one shown. */
    fun togglePhonePane(pane: ReaderPane) = _state.update { s ->
        if (s.phonePane == pane) s.copy(phonePane = null, panes = s.panes - pane) else s.copy(phonePane = pane, panes = if (pane == ReaderPane.BookInfo) s.panes else s.panes + pane)
    }

    fun showPane(pane: ReaderPane) = _state.update { s -> s.copy(panes = if (pane == ReaderPane.BookInfo) s.panes else s.panes + pane, phonePane = pane) }

    fun closePhonePane() = _state.update { s -> s.copy(phonePane = null, panes = s.phonePane?.let { s.panes - it } ?: s.panes) }

    fun closePane(pane: ReaderPane) = _state.update { s -> s.copy(panes = s.panes - pane, phonePane = if (s.phonePane == pane) null else s.phonePane) }

    /** The commentator [name] taken out of the commentaries pane to a pane of its own beside the text. */
    fun detachCommentator(name: String) = _state.update { s ->
        if (s.ownCommentators.size >= MAX_OWN_COMMENTATORS) {
            s
        } else {
            s.copy(ownCommentators = DetachedCommentators.detach(s.ownCommentators, name))
        }
    }

    /** The commentator [name] back in the commentaries pane (desktop's commentator_reattach). */
    fun reattachCommentator(name: String) =
        _state.update { s -> s.copy(ownCommentators = DetachedCommentators.reattach(s.ownCommentators, name)) }

    /** The commentators the tab showed in panes of their own, [names], given back to a reader opened in it. */
    fun restoreOwnCommentators(names: List<String>) =
        _state.update { it.copy(ownCommentators = DetachedCommentators.names(names).take(MAX_OWN_COMMENTATORS)) }

    fun toggleToc() = _state.update { it.copy(showToc = !it.showToc) }

    fun toggleTree() = _state.update { it.copy(showTree = !it.showTree) }

    fun setTree(visible: Boolean) = _state.update { it.copy(showTree = visible) }

    fun toggleShnayimMikra() = _state.update { it.copy(shnayimMikra = !it.shnayimMikra && it.book?.isChumash == true) }

    /**
     * Pardes desktop's daf view: the tractate shown as its Vilna page in the text's place, opened where the text is; or
     * its text again, where the daf was ([setDafPlace]: "מעבר בין צורת הדף לטקסט באותו מקום").
     */
    fun toggleDaf() {
        val s = _state.value
        if (!s.dafShown) {
            dafPlace = null
            // Pardes desktop: the daf in the scan's place, at the amud the scan rested on
            val at = (if (s.scanShown) scanPlace else null) ?: s.placeLineId ?: s.primaryLineId
            _state.update { it.copy(dafShown = true, scanShown = false, dafOpenAt = at, find = it.find.copy(current = null)) }
            return
        }
        _state.update { it.copy(dafShown = false, dafComment = null, find = it.find.copy(current = null)) }
        val place = dafPlace ?: return
        launchSafely("text at the daf's place") {
            val line = repository.getLine(place)?.takeIf { it.bookId == bookId } ?: return@launchSafely
            ensureLoaded(line.lineIndex)
            _state.update { it.copy(scrollRequest = ScrollRequest(line.lineIndex, line.id, top = true)) }
        }
    }

    // Where the daf rests: the Gemara's segment at its top, for the text to open there
    private var dafPlace: Long? = null

    /**
     * Pardes desktop's scan view: the tractate shown as its scan in place of its text or its daf (one of the three at a
     * time), opened where the tab is; or its text again, at the amud the scan rested on ([setScanPlace]).
     */
    fun toggleScan() {
        val s = _state.value
        if (!s.scanShown) {
            scanPlace = null
            val at = (if (s.dafShown) dafPlace else null) ?: s.placeLineId ?: s.primaryLineId
            _state.update {
                it.copy(scanShown = true, dafShown = false, dafComment = null, scanOpenAt = at, find = it.find.copy(current = null))
            }
            return
        }
        _state.update { it.copy(scanShown = false) }
        val place = scanPlace ?: return
        launchSafely("text at the scan's place") {
            val line = repository.getLine(place)?.takeIf { it.bookId == bookId } ?: return@launchSafely
            ensureLoaded(line.lineIndex)
            _state.update { it.copy(scrollRequest = ScrollRequest(line.lineIndex, line.id, top = true)) }
        }
    }

    /** The scan rests on the amud whose first line is [lineId]: the breadcrumb follows it, and the text or the daf opens there. */
    fun setScanPlace(lineId: Long) {
        scanPlace = lineId
        followPlace(lineId)
    }

    // Where the scan rests: the first line of the amud at its top, for the text or the daf to open there
    private var scanPlace: Long? = null

    // What the daf prints besides the Gemara, while it is shown (its comments, their places and books), and the
    // comments' text as the find read it
    private var dafPrinted: DafPrinted? = null
    private val dafTexts = ConcurrentHashMap<Long, String>()
    private var dafFindJob: Job? = null

    /** The books of the comments the daf prints (its find's results pane reads their contents), none without the daf. */
    fun dafBooks(): Set<Long> = dafPrinted?.books.orEmpty()

    /** The connections of the book's lines [lineIds] (their commentators by group), for a book's own pages (BookDafView). */
    suspend fun connectionsOf(lineIds: List<Long>): Map<Long, LineConnectionsSnapshot> = lineConnections.load(lineIds)

    /** The daf shows its comments so ([printed]), or no longer: its find goes over them too (Pardes desktop). */
    fun setDafPrinted(printed: DafPrinted?) {
        if (printed === dafPrinted) return
        if (printed?.comments != dafPrinted?.comments) dafTexts.clear()
        dafPrinted = printed
        recomputeDafFind()
    }

    /**
     * Pardes desktop's find on the daf (rememberDafFound): once the Gemara's matches of the query are known, those with
     * the comments the daf prints, in the daf's order; by meaning, each commentary's lines its search finds.
     */
    private fun recomputeDafFind() {
        dafFindJob?.cancel()
        val s = _state.value
        val f = s.find
        val printed = dafPrinted
        val gemara = f.results?.takeIf { f.open && f.resultsQuery == f.query && f.query.isNotEmpty() }
        if (!s.dafShown || printed == null || gemara == null) {
            if (f.dafResults != null) {
                _state.update { it.copy(find = it.find.copy(dafResults = null, dafResultsQuery = "", dafComments = emptySet())) }
            }
            return
        }
        val query = f.query
        val smart = f.resultsSmart
        dafFindJob = viewModelScope.launch {
            val found = runCatching {
                val engine = app.search.engine()
                when {
                    // Pardes desktop's book daf: the commentators shown on its pages searched in their books (BookDafFind)
                    printed.pagesOf != null ->
                        engine?.let { bookDafFound(gemara, query, smart, printed, repository, it) } ?: DafFound(gemara, gemara)
                    smart && engine != null ->
                        withMeaningComments(gemara, printed, query) { book ->
                            withContext(Dispatchers.Default) { engine.semanticFind(query, book, MEANING_LIMIT) }
                        }
                    else -> DafFound(gemara, withComments(gemara, printed, query, dafTexts, repository::getLinesByIds))
                }
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "find on the daf", e)
                null
            } ?: return@launch
            _state.update {
                if (it.find.query == query && it.find.resultsQuery == query) {
                    it.copy(find = it.find.copy(dafResults = found.matches, dafResultsQuery = query, dafComments = found.comments))
                } else {
                    it
                }
            }
        }
    }

    // The daf's match to step from without a current one: the first at the daf's top or below it, as the text's find
    // goes from the line at its top
    private fun dafStart(matches: BookFindMatches): Int {
        val printed = dafPrinted ?: return 0
        val (amud, top) = dafPlace?.let(printed.places::get) ?: return 0
        val at = matches.lineIds.indexOfFirst { id -> printed.places[id]?.let { (a, y) -> a > amud || (a == amud && y >= top) } ?: true }
        return if (at < 0) matches.lineIds.size else at
    }

    /** The comment a tap on its own words selected on the daf, or none (a tap on the Gemara). */
    fun setDafComment(commentId: Long?) = _state.update { if (it.dafComment == commentId) it else it.copy(dafComment = commentId) }

    /** The daf rests on the segment [lineId] at its top: the breadcrumb follows it, and the text opens there. */
    fun setDafPlace(lineId: Long) {
        dafPlace = lineId
        followPlace(lineId)
    }

    /** The line [lineId] of the book selected, as a tap on it selects it (a word tapped on the daf's page). */
    fun selectLineById(lineId: Long) {
        viewModelScope.launch {
            repository.getLine(lineId)?.takeIf { it.bookId == bookId }?.let {
                selectLineInternal(it, toggle = false)
                clearPassage()
            }
        }
    }

    /**
     * A passage the daf selected ([comments] on the Gemara line [lineId]), as Pardes desktop's selectDafPassage: their
     * commentators shown in the commentaries pane, as when checked in its list; then the passage, as a tap on one in the
     * text selects it (its line too), which the pane brings in view. The pane is not opened for it.
     */
    fun selectDafPassage(
        lineId: Long,
        comments: Set<Long>,
        commentBooks: Set<Long>,
    ) {
        launchSafely("daf passage on $lineId") {
            val line = repository.getLine(lineId)?.takeIf { it.bookId == bookId } ?: return@launchSafely
            val listed = lineConnections.of(lineId).commentatorGroups.listedCommentators()
            val shown = _state.value.commentators.shownOf(listed)
            val missing = commentBooks.filter { it in listed && it !in shown }
            if (missing.isNotEmpty()) updateSelectedCommentators(shown + missing, listed)
            // Anchors of its own: a daf passage is none of the text's (the Bavli's text has no anchors)
            val anchors = comments.mapTo(HashSet()) { CommentAnchor(DAF_PASSAGE, it.toInt()) }
            if (_state.value.needsLineSelectionFor(line.id)) selectLineInternal(line, toggle = false)
            val passage = SelectedPassage(lineId, anchors, comments, commentBooks)
            _state.update { it.copy(selectedPassage = passage).withPassageOfItsSelection(previous = it) }
        }
    }

    /** Loads the book-details pane's data once (desktop BookDetailsLoader). */
    fun requestDetails() {
        if (detailsRequested) return
        detailsRequested = true
        viewModelScope.launch { _details.value = withContext(Dispatchers.IO) { BookDetailsLoader(repository).load(bookId) } }
    }

    // ---- Notes ----

    /** "הוסף הערה" on a selection: a draft anchored to it, in the notes pane (desktop BookTextMenus add note). */
    fun startNoteDraft(draft: NoteDraftAnchor) {
        noteDraftBaseline = _state.value.primaryLineId
        _state.update { it.copy(noteDraft = draft) }
        showPane(ReaderPane.Notes)
    }

    fun consumeNoteDraft() = _state.update { it.copy(noteDraft = null) }

    /**
     * True the first time only for [draft] (this very "הוסף הערה"): its editor takes the cursor once. The pane's list
     * composes the editor again when it scrolls back into view (the phone's pane shrinks as the find bar takes the
     * keyboard), or the pane reopens; asking again then pulled the focus and the keyboard back from the find bar.
     */
    fun claimNoteDraftFocus(draft: NoteDraftAnchor): Boolean {
        if (focusedNoteDraft === draft) return false
        focusedNoteDraft = draft
        return true
    }

    // ---- Diacritics (desktop CategoryDisplaySettingsUseCase, per root category, in its CategoryDisplaySettingsStore) ----

    fun cycleDiacritics() {
        val s = _state.value
        val root = s.rootCategory ?: return
        launchSafely("Diacritics of ${root.id}") {
            val next = app.userData.categoryDisplay.cycleDiacritics(root.id, s.book?.hasTeamim == true)
            _state.update { it.copy(diacritics = next) }
        }
    }

    private suspend fun refreshDiacritics() {
        val root = _state.value.rootCategory ?: return
        val diacritics = app.userData.categoryDisplay.getDiacritics(root.id)
        _state.update { it.copy(diacritics = diacritics) }
    }

    // ---- TOC (desktop TocUseCase) ----

    private suspend fun loadRootToc(book: Book, initialLineId: Long?) {
        val roots = runCatching { repository.getBookRootToc(book.id) }.getOrElse { emptyList() }
        val first = roots.firstOrNull()?.takeIf { it.hasChildren }
        val children = first?.let { mapOf(it.id to repository.getTocChildren(it.id)) }.orEmpty()
        _state.update { it.copy(tocRoots = roots, tocChildren = it.tocChildren + children, tocExpanded = it.tocExpanded + setOfNotNull(first?.id)) }
        initialLineId?.let { id -> runCatching { repository.getTocEntryIdForLine(id) }.getOrNull() }?.let { tocId ->
            expandTocPath(runCatching { repository.getAncestorPath(tocId) }.getOrElse { emptyList() })
        }
    }

    fun toggleTocEntry(entry: TocEntry) {
        val s = _state.value
        if (entry.id in s.tocExpanded) {
            // Collapsing takes the open descendants along (desktop getAllDescendantIds)
            val descendants = HashSet<Long>()
            fun collect(id: Long) {
                s.tocChildren[id]?.forEach { c -> if (descendants.add(c.id)) collect(c.id) }
            }
            collect(entry.id)
            _state.update { it.copy(tocExpanded = it.tocExpanded - entry.id - descendants) }
            return
        }
        viewModelScope.launch {
            val children = s.tocChildren[entry.id] ?: runCatching { repository.getTocChildren(entry.id) }.getOrElse { emptyList() }
            _state.update { it.copy(tocExpanded = it.tocExpanded + entry.id, tocChildren = it.tocChildren + (entry.id to children)) }
        }
    }

    private suspend fun expandTocPath(path: List<TocEntry>) {
        for (e in path) {
            if (e.hasChildren && e.id !in _state.value.tocChildren) {
                val kids = runCatching { repository.getTocChildren(e.id) }.getOrElse { emptyList() }
                _state.update { it.copy(tocChildren = it.tocChildren + (e.id to kids)) }
            }
            if (e.hasChildren) _state.update { it.copy(tocExpanded = it.tocExpanded + e.id) }
        }
    }

    /** A TOC leaf: its line, selected at the top. */
    fun openTocEntry(entry: TocEntry) {
        viewModelScope.launch {
            val lineId = entry.lineId ?: runCatching { repository.getLineIdsForTocEntry(entry.id).firstOrNull() }.getOrNull() ?: return@launch
            loadAndSelectLine(lineId)
        }
    }

    /** Children of a TOC entry, for the breadcrumb menus (desktop TocUseCase.tocChildren). */
    suspend fun tocChildrenOf(entryId: Long): List<TocEntry> =
        _state.value.tocChildren[entryId] ?: runCatching { repository.getTocChildren(entryId) }.getOrElse { emptyList() }

    fun toggleTocSearch() {
        tocSearchJob?.cancel()
        _state.update { if (it.tocSearch == null) it.copy(tocSearch = "", tocSearchResult = null) else it.copy(tocSearch = null, tocSearchResult = null) }
    }

    fun closeTocSearch() {
        tocSearchJob?.cancel()
        _state.update { it.copy(tocSearch = null, tocSearchResult = null) }
    }

    /** Filters the TOC and the alt TOC by title (desktop TocUseCase.search). */
    fun searchToc(query: String) {
        if (_state.value.tocSearch == null) return
        _state.update { it.copy(tocSearch = query) }
        tocSearchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(tocSearchResult = null) }
            return
        }
        tocSearchJob = viewModelScope.launch {
            val toc = (bookToc ?: viewModelScope.async { runCatching { repository.getBookToc(bookId) }.getOrNull() }.also { bookToc = it }).await()
            if (toc == null) {
                bookToc = null
                return@launch
            }
            val alt = _state.value.altToc.entriesById.values.toList()
            val result = withContext(Dispatchers.Default) { buildTocFilter(toc, query).withAlt(buildTocFilter(alt.map { it.toSearchTocEntry(bookId) }, query)) }
            _state.update { if (it.tocSearch == query) it.copy(tocSearchResult = result) else it }
        }
    }

    /** A TOC search match: closes the search and jumps to its line, a TOC or an alt TOC entry. */
    fun openTocSearchMatch(matchId: Long) {
        if (_state.value.tocSearch == null) return
        closeTocSearch()
        viewModelScope.launch {
            val altId = altTocIdOfSearchMatch(matchId)
            if (altId == null) {
                val entry = runCatching { repository.getTocEntry(matchId) }.getOrNull() ?: return@launch
                expandTocPath(runCatching { repository.getAncestorPath(entry.id) }.getOrElse { emptyList() })
                val lineId = entry.lineId ?: runCatching { repository.getLineIdsForTocEntry(entry.id).firstOrNull() }.getOrNull() ?: return@launch
                loadAndSelectLine(lineId)
            } else {
                val entry = _state.value.altToc.entriesById[altId] ?: return@launch
                expandAltPath(altId)
                selectAltEntry(entry)
            }
        }
    }

    // ---- Alt TOC (desktop AltTocUseCase) ----

    private suspend fun loadAltStructures(book: Book) {
        if (!book.hasAltStructures) return
        val structures = runCatching { repository.getAltTocStructuresForBook(book.id) }.getOrElse { emptyList() }
        if (structures.isEmpty()) return
        val preferred = structures.minByOrNull { priority(it.key) } ?: structures.first()
        _state.update { it.copy(altToc = AltTocUi(structures = structures, selectedStructureId = preferred.id)) }
        loadAltRoot(preferred.id)
        _state.value.primaryLineId?.let { selectAltEntryForLine(it) }
        _state.value.tocSearch?.takeIf { it.isNotBlank() }?.let { searchToc(it) }
    }

    private fun priority(key: String): Int = when (key.lowercase()) {
        "daf" -> 0
        "parasha" -> 1
        "chapters" -> 2
        "topic" -> 3
        "section" -> 4
        else -> 100
    }

    private suspend fun loadAltRoot(structureId: Long) {
        val (root, all) = withContext(Dispatchers.IO) { repository.getAltRootToc(structureId) to repository.getAltTocEntriesForStructure(structureId) }
        val headings = all.filter { it.lineId != null }.groupBy { it.lineId!! }
        val firstExpanded = root.firstOrNull()?.takeIf { it.hasChildren }?.id
        _state.update {
            it.copy(
                altToc = it.altToc.copy(
                    selectedStructureId = structureId,
                    entries = root,
                    expanded = setOfNotNull(firstExpanded),
                    children = emptyMap(),
                    selectedEntryId = null,
                    lineHeadings = headings,
                    entriesById = all.associateBy { e -> e.id },
                ),
            )
        }
        firstExpanded?.let { loadAltChildren(it) }
    }

    fun selectAltStructure(structure: AltTocStructure) {
        launchSafely("alt structure ${structure.id}") { loadAltRoot(structure.id) }
    }

    private suspend fun loadAltChildren(parentId: Long) {
        if (parentId in _state.value.altToc.children) return
        val kids = withContext(Dispatchers.IO) { runCatching { repository.getAltTocChildren(parentId) }.getOrElse { emptyList() } }
        _state.update { it.copy(altToc = it.altToc.copy(children = it.altToc.children + (parentId to kids), entriesById = it.altToc.entriesById + kids.associateBy { e -> e.id })) }
    }

    fun toggleAltEntry(entry: AltTocEntry) {
        val alt = _state.value.altToc
        if (entry.id in alt.expanded) {
            _state.update { it.copy(altToc = it.altToc.copy(expanded = it.altToc.expanded - entry.id)) }
        } else {
            _state.update { it.copy(altToc = it.altToc.copy(expanded = it.altToc.expanded + entry.id)) }
            if (entry.hasChildren) viewModelScope.launch { loadAltChildren(entry.id) }
        }
    }

    /** An alt TOC entry or inline alt heading: its line, selected at the top. */
    fun selectAltEntry(entry: AltTocEntry) {
        _state.update { it.copy(altToc = it.altToc.copy(selectedEntryId = entry.id)) }
        viewModelScope.launch {
            val lineId = entry.lineId ?: withContext(Dispatchers.IO) { runCatching { repository.getLineIdsForAltTocEntry(entry.id).firstOrNull() }.getOrNull() } ?: return@launch
            loadAndSelectLine(lineId, syncAltToc = false)
        }
    }

    private suspend fun selectAltEntryForLine(lineId: Long) {
        val alt = _state.value.altToc
        val structureId = alt.selectedStructureId ?: return
        val id = alt.lineHeadings[lineId]?.firstOrNull()?.id
            ?: withContext(Dispatchers.IO) { runCatching { repository.getAltTocEntryIdForLine(lineId, structureId) }.getOrNull() }
            ?: return
        _state.update { it.copy(altToc = it.altToc.copy(selectedEntryId = id)) }
        expandAltPath(id)
    }

    private suspend fun expandAltPath(entryId: Long) {
        val path = ArrayList<AltTocEntry>()
        var current: Long? = entryId
        var guard = 0
        while (current != null && guard++ < 512) {
            val e = _state.value.altToc.entriesById[current] ?: withContext(Dispatchers.IO) { runCatching { repository.getAltTocEntry(current) }.getOrNull() } ?: break
            path += e
            current = e.parentId
        }
        for (e in path.asReversed()) {
            if (e.hasChildren) loadAltChildren(e.id)
            if (e.id != entryId || e.hasChildren) _state.update { it.copy(altToc = it.altToc.copy(expanded = it.altToc.expanded + e.id)) }
        }
    }

    // ---- Find in page (desktop BookContentView findResults / navigateToMatch) ----

    /**
     * Opens the find bar, with [query] when given ("חפש בעמוד" on a selection, a search result). [focus] puts the
     * cursor in it; a search result's seeded bar does not, or the phone's keyboard would cover the passage opened.
     */
    fun openFind(query: String? = null, focus: Boolean = true) {
        _state.update { it.copy(find = it.find.copy(open = true, query = query ?: it.find.query, focusRequest = it.find.focusRequest + if (focus) 1 else 0)) }
        // Pardes desktop: the results pane with the find, as the user left it
        if (app.prefs.findResultsShown.value && ReaderPane.FindResults !in _state.value.panes) showPane(ReaderPane.FindResults)
        recomputeFind()
    }

    fun closeFind() {
        findJob?.cancel()
        _state.update { it.copy(find = it.find.copy(open = false, current = null)) }
        closePane(ReaderPane.FindResults)
    }

    /** Pardes desktop's results pane of the find (FindResultsSettings): shown or hidden while a find is open, for every tab. */
    fun toggleFindResults() {
        val shown = ReaderPane.FindResults !in _state.value.panes
        app.prefs.setFindResultsShown(shown)
        if (shown) showPane(ReaderPane.FindResults) else closePane(ReaderPane.FindResults)
    }

    /** A line of the results pane ([lineIndex]): its first match, the text taken to it (Pardes desktop's BookFindHub.goTo). */
    /**
     * Pardes desktop's sugya marked (SugyaMenu, its OpenBookAtLine with a last line): the lines of book [book] from
     * [first] to [last] (line indexes) tinted as a reading's range, the first ([firstLineId]) selected at the top.
     */
    fun markPassage(
        book: Long,
        firstLineId: Long,
        first: Int,
        last: Int,
    ) {
        if (book != bookId || last < first) return
        ensureLoaded(first)
        _state.update { it.copy(markedRange = first..last, scrollRequest = ScrollRequest(first, firstLineId, top = true)) }
        viewModelScope.launch { repository.getLine(firstLineId)?.let { selectLineInternal(it, toggle = false) } }
    }

    fun goToFindLine(lineIndex: Int) {
        val f = _state.value.find
        // Pardes desktop: on the daf, its matches, in its order (DafFindComments); the daf goes to the match itself
        if (_state.value.dafShown) {
            val daf = f.dafMatches ?: return
            val match = daf.nextAfterLine(lineIndex - 1, forward = true)?.takeIf { it.lineIndex == lineIndex } ?: return
            _state.update { it.copy(find = it.find.copy(current = match)) }
            return
        }
        val matches = f.results?.takeIf { f.resultsQuery == f.query } ?: return
        val match = matches.nextAfterLine(lineIndex - 1, forward = true)?.takeIf { it.lineIndex == lineIndex } ?: return
        ensureLoaded(match.lineIndex)
        _state.update { it.copy(find = it.find.copy(current = match), scrollRequest = ScrollRequest(match.lineIndex, match.lineId, top = false)) }
    }

    fun setFindQuery(query: String) {
        if (query == _state.value.find.query) return
        _state.update { it.copy(find = it.find.copy(query = query, current = null)) }
        recomputeFind()
    }

    /**
     * Whether the bar shows desktop's smart-mode toggle (Pardes desktop's, with its semantic search): then the mode is
     * the user's, else the bar is smart while it holds the search's query. Set by the screen: the toggle needs a
     * 64-bit device and the room of a phone of 300dp.
     */
    fun setFindToggle(offered: Boolean) {
        if (offered == findToggleOffered) return
        findToggleOffered = offered
        if (_state.value.find.open) recomputeFind()
    }

    /** Desktop's toggleFindSmartMode: the smart mode on or off, from the viewport again. */
    fun toggleFindSmart() {
        _state.update { it.copy(find = it.find.copy(smart = !it.find.smart, current = null)) }
        recomputeFind()
    }

    private fun recomputeFind() {
        val searchQuery = _state.value.searchQuery
        // Without the toggle, smart while the bar holds the search's query as it came (desktop: smart mode set with
        // the seeded query), as nothing else could turn it off
        if (!findToggleOffered) _state.update { it.copy(find = it.find.copy(smart = searchQuery != null && it.find.query == searchQuery)) }
        val f = _state.value.find
        val query = f.query
        val smart = f.smart
        findJob?.cancel()
        if (!f.open || query.trim().length < 2) {
            _state.update { it.copy(find = it.find.copy(results = null, resultsQuery = "")) }
            return
        }
        // Results of the other mode don't answer this one, nor narrow it
        val previous = f.results?.takeIf { f.resultsQuery.isNotEmpty() && f.resultsSmart == smart }
        if (previous != null && (f.resultsQuery == query || !smart && normalizeQueryForHebrew(f.resultsQuery) == normalizeQueryForHebrew(query))) {
            _state.update { it.copy(find = it.find.copy(resultsQuery = query)) }
            return
        }
        val narrowing = previous?.takeIf { !smart && queryNarrows(query, f.resultsQuery) }
        _state.update { it.copy(find = it.find.copy(results = null)) }
        findJob = viewModelScope.launch {
            // Let the typing settle before querying the index; a query typed in the smart mode too (each would run the
            // model), not the search's own, there as the book opens
            if (!smart || query != searchQuery) delay(FIND_DEBOUNCE_MS)
            val engine = runCatching { app.search.engine() }.getOrNull()
            // By meaning, a line is lit only once known to be found (desktop's semanticFind ids); by its words, every
            // line is lit as the results would be until then
            val byMeaning = smart && engine?.highlightsByMeaning(query) == true
            _state.update { if (it.find.query == query && it.find.smart == smart) it.copy(find = it.find.copy(byMeaning = byMeaning)) else it }
            val matches = runCatching {
                if (smart) {
                    engine?.let { findSmartMatchesInBook(it, repository::getLinesByIds, bookId, query) } ?: BookFindMatches.Empty
                } else {
                    findInBook(engine ?: NoTextIndex, repository::getLinesByIds, { a, b -> repository.getLines(bookId, a, b) }, bookId, query, narrowing)
                }
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "find in book", e)
                BookFindMatches.Empty
            }
            _state.update {
                if (it.find.query == query && it.find.smart == smart) it.copy(find = it.find.copy(results = matches, resultsQuery = query, resultsSmart = smart)) else it
            }
            recomputeDafFind()
        }
    }

    /**
     * ▲ / ▼ / Enter: the next match from the current one, else from the line at the top of the screen
     * ([topLineIndex]); the screen scrolls it into view. Waits for the results of the query as typed.
     */
    fun navigateFind(forward: Boolean, topLineIndex: Int) {
        viewModelScope.launch {
            var f = _state.value.find
            var waited = 0
            while ((f.results == null || f.resultsQuery != f.query) && f.open && waited < FIND_WAIT_MS) {
                delay(50)
                waited += 50
                f = _state.value.find
            }
            // Pardes desktop: on the daf, its matches with the comments printed on it, from its top; the daf goes to them
            if (_state.value.dafShown) {
                while (f.dafMatches == null && f.open && waited < FIND_WAIT_MS) {
                    delay(50)
                    waited += 50
                    f = _state.value.find
                }
                val daf = f.dafMatches ?: return@launch
                val top = dafStart(daf)
                val match = f.current?.takeIf { it in daf }?.let { daf.next(it, forward) }
                    ?: daf.nextAfterLine(if (forward) top - 1 else top, forward)
                    ?: return@launch
                _state.update { it.copy(find = it.find.copy(current = match)) }
                return@launch
            }
            val matches = f.results?.takeIf { f.resultsQuery == f.query } ?: return@launch
            val match = f.current?.takeIf { it in matches }?.let { matches.next(it, forward) }
                ?: matches.nextAfterLine(if (forward) topLineIndex - 1 else topLineIndex, forward)
                ?: return@launch
            ensureLoaded(match.lineIndex)
            _state.update { it.copy(find = it.find.copy(current = match), scrollRequest = ScrollRequest(match.lineIndex, match.lineId, top = false)) }
        }
    }

    /**
     * What the search highlights of [query] in a found line's [text] (desktop LineItem's smartRanges: the engine's
     * rule, as the results highlight it): the passage closest in meaning where the semantic search answers, else the
     * query's words. Off the main thread.
     */
    suspend fun searchRanges(text: String, query: String): List<IntRange> = withContext(Dispatchers.IO) {
        runCatching { app.search.engine()?.highlights(listOf(text), query)?.single()?.ranges }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
            .orEmpty()
    }

    /** Lines read from the DB, for selections spanning lines the list did not compose (copy with source, report). */
    suspend fun linesByIds(ids: Collection<Long>): List<Line> =
        runCatching { SqlVariableLimit.readInChunks(ids) { repository.getLinesByIds(it) } }.getOrElse { emptyList() }

    companion object {
        const val CHUNK = 60

        /** Chunks asked for further than this from the latest ask are dropped before they are read. */
        private const val LOAD_WINDOW_CHUNKS = 2
        private const val TAG = "Zayit"
        private const val MAX_SECTION = 128
        private const val MAX_COMMENT_WINDOW = 256
        private const val MAX_PLACE_LINKS_CACHED = 16
        private const val FIND_DEBOUNCE_MS = 150L
        private const val FIND_WAIT_MS = 30_000

        fun factory(app: ZayitApplication, destination: Destination.Book) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ReaderViewModel(app, destination) as T
        }
    }
}

private val CHUMASH_TITLES = setOf("בראשית", "שמות", "ויקרא", "במדבר", "דברים")

/** The five books of the Chumash: the only ones shnayim mikra reads (desktop ShnayimMikraTargum.isChumash). */
val Book.isChumash: Boolean get() = title in CHUMASH_TITLES

/**
 * The selected passage belongs to the line selection: it stands only on the primary line, and a selection that changes
 * without setting it again lets it go (desktop 0.6.12 BookContentStateManager.withPassageOfItsSelection). Every write
 * of the selection goes through here.
 */
internal fun ReaderUiState.withPassageOfItsSelection(previous: ReaderUiState): ReaderUiState {
    val passage = selectedPassage ?: return this
    val selectionChanged = primaryLineId != previous.primaryLineId || selectedLineIds != previous.selectedLineIds
    val isStale = passage.lineId != primaryLineId || (selectionChanged && passage == previous.selectedPassage)
    return if (isStale) copy(selectedPassage = null) else this
}

// The anchors' commentator of a passage the daf selected (Pardes desktop's DAF_PASSAGE)
private const val DAF_PASSAGE = "daf"

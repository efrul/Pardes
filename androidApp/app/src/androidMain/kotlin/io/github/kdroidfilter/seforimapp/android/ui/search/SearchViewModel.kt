package io.github.kdroidfilter.seforimapp.android.ui.search

import io.github.kdroidfilter.seforim.tabs.SearchScope
import io.github.kdroidfilter.seforimapp.core.feedback.FeedbackGrade
import io.github.kdroidfilter.seforimapp.core.feedback.SearchFeedback
import io.github.kdroidfilter.seforimapp.core.feedback.SearchFeedbackStore
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.quotelinks.TextLinks
import io.github.kdroidfilter.seforimapp.features.search.LibraryShape
import io.github.kdroidfilter.seforimapp.features.search.SearchMarks
import io.github.kdroidfilter.seforimapp.features.search.area.asResult
import io.github.kdroidfilter.seforimapp.features.search.barFollowsMarks
import io.github.kdroidfilter.seforimapp.features.search.domain.CommonSources
import io.github.kdroidfilter.seforimapp.features.search.domain.takeSearchMode
import io.github.kdroidfilter.seforimapp.features.search.domain.fartherLinesOf
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchModeEngine
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchMode
import io.github.kdroidfilter.seforimapp.features.search.domain.CatalogOrderEngine
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.features.search.domain.CategoryHit
import io.github.kdroidfilter.seforimapp.features.search.libraryTree
import io.github.kdroidfilter.seforimapp.features.search.scopeOf
import io.github.kdroidfilter.seforimapp.features.search.semantic.SessionViews
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.features.search.domain.BookDetailsLoader
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntityFinder
import io.github.kdroidfilter.seforimapp.android.search.SearchService
import io.github.kdroidfilter.seforimapp.android.search.countFacets
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.semantic.MeaningFacets
import io.github.kdroidfilter.seforimapp.features.search.semantic.otherTabCategories
import io.github.kdroidfilter.seforimapp.features.search.semantic.plusBooks
import io.github.kdroidfilter.seforimapp.framework.search.CommonSource
import io.github.kdroidfilter.seforimapp.framework.search.CommonSourcesQueries
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.models.SearchResult
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimlibrary.search.LineHit
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SearchFacets
import io.github.kdroidfilter.seforimlibrary.search.SearchPage
import io.github.kdroidfilter.seforimlibrary.search.SearchSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Desktop SearchResultViewModel LAZY_PAGE_SIZE and ExecuteSearchUseCase.DEFAULT_NEAR. */
private const val PAGE_SIZE = 25
private const val DEFAULT_NEAR = 5

/** No book has it: a filter on it finds nothing (desktop NO_BOOK_ID). */
private const val NO_BOOK_ID = -1L

// A category searched in its base books alone, on its name (desktop scope_base_books_label)
private const val SCOPE_BASE_BOOKS_LABEL = "%s (ספרי יסוד)"

/** Pages a restored search tab loads at most to come back to its place in the list. */
private const val MAX_RESTORE_PAGES = 12

/** Desktop passageContext: about this many characters around the found line, at most this many lines on each side. */
private const val CONTEXT_MAX_LINES = 30
private const val CONTEXT_CHARS = 700

/** An HTML tag, to read a line or snippet as plain text (desktop HTML_TAG). */
internal val HTML_TAG = Regex("<[^>]+>")

/**
 * A category of the results with its hit count and its sub-categories (desktop SearchTreeCategory); its [books] only in
 * Pardes desktop's tree of books (SearchTree.kt).
 */
data class SearchTreeCategory(val category: Category, val count: Int, val children: List<SearchTreeCategory>, val books: List<SearchTreeBook> = emptyList())

/** A book of the tree of books and what the search found in it (Pardes desktop's SearchTreeBook). */
data class SearchTreeBook(val book: Book, val count: Int)

enum class SearchAvailability { Checking, Ready, IndexMissing }

/** Where the list should scroll to once its items are there: bumped by a new search, a filter, or the way back. */
@Immutable
data class ScrollTarget(val stamp: Long = 0L, val anchorId: Long = -1L, val index: Int = 0, val offset: Int = 0)

@Immutable
data class SearchUiState(
    /** The query to search next. */
    val query: String = "",
    /** The query the shown results were searched with (frozen at search time). */
    val executedQuery: String = "",
    val availability: SearchAvailability = SearchAvailability.Checking,
    /** Why the last search failed (I/O error, or Lucene unable to run on this device). */
    val failure: String? = null,
    /** Off searches the base books only. */
    val globalExtended: Boolean = false,
    val baseBooksHadNoResults: Boolean = false,
    val isLoading: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    /** The book (or the book of the TOC entry) the search was scoped to. */
    val scopeBook: Book? = null,
    val scopeTocId: Long? = null,
    /** The author whose books the search was scoped to, as their name shows (AuthorNames.display). */
    val scopeAuthorName: String? = null,
    /** The category, or the books and categories, the search was scoped to, as the bar's chips name them. */
    val scopeLabel: String? = null,
    /**
     * Searched in a category holding base books and others: whether in its base books alone (the texts without their
     * commentaries); null in any other scope.
     */
    val scopeBaseBooksOnly: Boolean? = null,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Long? = null,
    /** Exact per-book hit counts (facets): the "עוד N תוצאות מ…" links. */
    val bookCounts: Map<Long, Int> = emptyMap(),
    /** The results' categories with counts (facets), the roots of which are the category tabs. */
    val tree: List<SearchTreeCategory> = emptyList(),
    /** The library's other top categories, tabs after the tree's when the search runs by meaning (Pardes desktop). */
    val otherCategories: List<SearchTreeCategory> = emptyList(),
    val selectedCategoryIds: Set<Long> = emptySet(),
    /**
     * The category tabs picked above the results (Pardes desktop cebdf671): a tap picks one alone, a long press (desktop's
     * Ctrl+click) adds one to the others or takes it out; [selectedCategoryIds] holds them with their subcategories.
     */
    val pickedTabs: Set<Long> = emptySet(),
    /** The books the results were narrowed to ("more from this book"). */
    val bookFilterIds: Set<Long> = emptySet(),
    /** The books checked one by one in the tree of books, beside its categories (Pardes desktop's SearchMarks.books). */
    val treeBookIds: Set<Long> = emptySet(),
    /** A filter (category tab, one book) is being applied over the shown results. */
    val isFiltering: Boolean = false,
    /** The scope book's TOC (the scoped search's TOC pane, tablets), its entries' hit counts and the ones checked. */
    val tocTree: SearchTocTree? = null,
    val tocCounts: Map<Long, Int> = emptyMap(),
    val selectedTocIds: Set<Long> = emptySet(),
    val scrollTarget: ScrollTarget = ScrollTarget(),
    /** The results listed in the library's order, not by relevance (Pardes desktop ce4b774d). */
    val catalogOrder: Boolean = false,
    /** In the library's order, the lines found by meaning alone left out of the list (Pardes desktop a37f5fa0). */
    val fartherLines: Int = 0,
    /** By the words alone or by meaning too (Pardes desktop e3ecf7a5): the toggle at the bar's end. */
    val searchMode: SearchMode = SearchMode.GENERAL,
    /** Whether the search by meaning is installed: its toggle is offered lit or not, else off with where to get it. */
    val meaningInstalled: Boolean = false,
)

/** A book's TOC: its root entries and each entry's children (desktop TocTree). */
@Immutable
data class SearchTocTree(val roots: List<TocEntry>, val children: Map<Long, List<TocEntry>>)

/** A search run in a tab, for its title and the history (the shell records it). */
data class ExecutedSearch(val query: String, val scope: SearchScope, val globalExtended: Boolean)

/** What a restored search tab showed (desktop SearchPersistedState): its category tab and its place in the list. */
data class SearchViewRestore(val categoryIds: Set<Long>, val index: Int, val offset: Int, val anchorId: Long)

/** A line of the preview, with the ranges of its text (as [buildAnnotatedFromHtml] lays it) the search highlights. */
@Immutable
data class PreviewLine(val line: Line, val ranges: List<IntRange>)

/**
 * The selected result, read in place: its lines around it. Desktop also loads its book's details here for its
 * book-details pane; Android loads them apart ([SearchViewModel.selectedBook]), as they would hold the passage back.
 */
@Immutable
data class PassagePreview(val hit: SearchResult, val lines: List<PreviewLine>)

/**
 * Port of desktop 0.6.10 features/search/SearchResultViewModel.kt on the same Lucene engine:
 * - a search runs its first page and the facets together; nothing in the base books widens it to all of them, and
 *   says so; a book or TOC scope (the bar's) is searched whole, and so are an author's books (0.6.5 1723de06 and
 *   9e3d19a8: kept through the category tabs and "more from this book", and when they are left);
 * - pages of 25 loaded on demand;
 * - the category tabs ([showOnlyCategory]) re-query Lucene on a category, keeping the base-books choice;
 * - "more from this book" ([showMoreFromBook]) narrows to one book, searched whole, keeping the full results to come
 *   back to as they were ([backFromBook]);
 * - the preview of the selected result (tablets) and the knowledge panel of the book or author the query names.
 * Not ported: the cold-boot snapshot (SearchTabCache), the TOC facet pane and the meaning-based snippets (closed add-on).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val repo: SeforimRepository,
    private val service: SearchService,
    destination: Destination.Search,
    private val restore: SearchViewRestore? = null,
    private val prefs: AppPrefs? = null,
    // Pardes desktop: the sources the first results link to, for the area beside them; none without
    private val commonSourcesQueries: CommonSourcesQueries? = null,
    // Pardes desktop's feedback mode: where the grades are kept, the search keyed as the history keys it; none without
    private val feedback: SearchFeedbackSink? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SearchUiState(query = destination.query.trim(), globalExtended = destination.globalExtended, catalogOrder = destination.catalogOrder),
    )

    // The mode the tab chose, else the one its first search takes (the home page's toggle, else by meaning where installed)
    private var chosenMode: SearchMode? = destination.searchMode
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    /** Breadcrumb pieces per line id (categories, book, TOC path), requested by the visible rows as on desktop. */
    private val _breadcrumbs = MutableStateFlow<Map<Long, List<String>>>(emptyMap())
    val breadcrumbs: StateFlow<Map<Long, List<String>>> = _breadcrumbs.asStateFlow()

    private val _executed = MutableSharedFlow<ExecutedSearch>(extraBufferCapacity = 4)

    /** Searches run in this tab after the one it opened with (which the shell recorded when it opened the tab). */
    val executed: SharedFlow<ExecutedSearch> = _executed.asSharedFlow()

    /** Where this tab's search looks (desktop's persisted scope, the one truth of the search). */
    var searchScope: SearchScope = destination.scope
        private set

    private var job: Job? = null
    private var loadMoreJob: Job? = null
    private val sessionMutex = Mutex()
    private var session: SearchSession? = null

    // The session of the search shown, when its list can be shown in part (SessionViews, the hybrid search's): the
    // category tabs filter it, with no new search and in its order (Pardes desktop cebdf671)
    private var listed: SessionViews? = null

    // The search's engine as desktop's SearchResultViewModel wraps it (Pardes desktop 2a07d54e, ce4b774d): by the words
    // alone or by meaning too as the tab's mode says (SearchModeEngine), its list in the library's order while the tab
    // asks for it (CatalogOrderEngine); made again for another engine (a library replaced)
    private var wrapped: Triple<SearchEngine, SearchModeEngine, SearchEngine>? = null

    private fun wrap(base: SearchEngine): Triple<SearchEngine, SearchModeEngine, SearchEngine> =
        wrapped?.takeIf { it.first === base } ?: run {
            val modes = SearchModeEngine(base) { _state.value.searchMode }
            val ordered = CatalogOrderEngine(modes, { readOrNull { service.categories() }?.bookOrder().orEmpty() }) { _state.value.catalogOrder }
            Triple(base, modes, ordered).also { wrapped = it }
        }

    /** The engine a search runs on: the service's, wrapped for the tab's mode and order; null without the index. */
    private suspend fun engine(): SearchEngine? = service.engine()?.let { wrap(it).third }

    // The engine the facets are counted on: the mode's, whose words are the lexical engine, counted cooperatively
    // (SearchService.countFacets); a list in the library's order counts its own once
    private suspend fun facetsEngine(): SearchEngine? = service.engine()?.let { wrap(it).second }

    /**
     * The results listed in the library's order or by relevance (Pardes desktop SetCatalogOrder): searched again, kept
     * with the tab ([onOrderChanged]).
     */
    fun setCatalogOrder(catalogOrder: Boolean) {
        if (_state.value.catalogOrder == catalogOrder) return
        _state.update { it.copy(catalogOrder = catalogOrder) }
        onOrderChanged?.invoke(catalogOrder, chosenMode)
        executeSearch(report = false)
    }

    /** The search by meaning turned on or off in this tab (Pardes desktop SetSearchMode): searched again, kept with the tab. */
    fun setSearchMode(mode: SearchMode) {
        if (_state.value.searchMode == mode) return
        chosenMode = mode
        _state.update { it.copy(searchMode = mode) }
        onOrderChanged?.invoke(_state.value.catalogOrder, mode)
        executeSearch(report = false)
    }

    /** Told when the tab's order or mode changes, to keep them with the tab (AppViewModel.reportSearchOrder). */
    var onOrderChanged: ((catalogOrder: Boolean, mode: SearchMode?) -> Unit)? = null
    private var tocAllowedLineIds: Set<Long> = emptySet()
    private var generation = 0
    private var currentQuery = ""

    /** The list's position as the user leaves it (desktop onScroll), to start from when it is composed again. */
    var scrollIndex = 0
        private set
    var scrollOffset = 0
        private set
    private var anchorId = -1L

    private val bookCache = HashMap<Long, Book?>()
    private val categoryPathCache = HashMap<Long, List<Category>>()
    private val tocIndexes = HashMap<Long, TocLineIndex>()
    private val bookDetailsLoader = BookDetailsLoader(repo)

    /** The name of an author and the ids of their books (the bar lists the same, SearchBarViewModel.showAuthorBooks). */
    private class AuthorScope(val id: Long, val name: String, val bookIds: List<Long>)

    // The author last searched in, loaded once for the status line and their books (desktop authorScope)
    private var authorScopeCache: AuthorScope? = null

    private suspend fun authorScope(authorId: Long): AuthorScope? =
        authorScopeCache?.takeIf { it.id == authorId }
            ?: readOrNull { repo.getAuthorDetails(authorId) }
                ?.let { author -> AuthorScope(author.id, AuthorNames.display(author.name), author.books.map { it.id }) }
                ?.also { authorScopeCache = it }

    /**
     * The books searched when [scope] is an author's, a category's, or several books' and categories', null for any
     * other scope. A scope without books searches none: a book id no book has (an empty filter would search
     * everywhere). Pardes desktop scopeBookIds.
     */
    private suspend fun scopeBookIds(scope: SearchScope = searchScope): List<Long>? = when (scope) {
        is SearchScope.Author -> authorScope(scope.authorId)?.bookIds.orEmpty().ifEmpty { listOf(NO_BOOK_ID) }
        is SearchScope.Category -> booksUnder(scope.categoryId, scope.baseBooksOnly).ifEmpty { listOf(NO_BOOK_ID) }
        is SearchScope.Multi ->
            (scope.bookIds + scope.categoryIds.flatMap { booksUnder(it, it in scope.baseOnlyCategoryIds) }).distinct().ifEmpty { listOf(NO_BOOK_ID) }
        else -> null
    }

    // The category's, or the books' and categories', names as the bar's chips show them (`ברכות, שבת, רש״י › תורה`), a
    // category in its base books alone marked so (`תלמוד (ספרי יסוד)`)
    private suspend fun scopeLabel(scope: SearchScope): String? = when (scope) {
        is SearchScope.Category -> categoryLabel(scope.categoryId, scope.baseBooksOnly)
        is SearchScope.Multi -> multiScopeLabel(scope.bookIds, scope.categoryIds, scope.baseOnlyCategoryIds)
        else -> null
    }

    private suspend fun multiScopeLabel(bookIds: List<Long>, categoryIds: List<Long>, baseOnlyCategoryIds: List<Long>): String? =
        (bookIds.mapNotNull { book(it)?.title } + categoryIds.mapNotNull { categoryLabel(it, it in baseOnlyCategoryIds) })
            .joinToString(", ")
            .ifBlank { null }

    private suspend fun categoryLabel(categoryId: Long, baseBooksOnly: Boolean = false): String? =
        (readOrNull { service.categories().hit(categoryId)?.label }
            ?: readOrNull { categoryPath(categoryId) }?.takeIf { it.isNotEmpty() }?.let { path -> CategoryHit(categoryId, path.map { it.title }).label })
            ?.let { if (baseBooksOnly) SCOPE_BASE_BOOKS_LABEL.format(it) else it }

    /**
     * Where [scope] gives the choice between its categories' base books alone and all their books (a category of it
     * holds both): whether in their base books alone; null otherwise.
     */
    private suspend fun scopeBaseBooksChoice(scope: SearchScope): Boolean? {
        val (categoryIds, baseOnlyIds) = when (scope) {
            is SearchScope.Category -> listOf(scope.categoryId) to (if (scope.baseBooksOnly) listOf(scope.categoryId) else emptyList())
            is SearchScope.Multi -> scope.categoryIds to scope.baseOnlyCategoryIds
            else -> return null
        }
        val choosable = categoryIds.filter { hasBaseBooksAndOthers(it) }.ifEmpty { return null }
        return choosable.all { it in baseOnlyIds }
    }

    private suspend fun hasBaseBooksAndOthers(categoryId: Long): Boolean = readOrNull { service.categories().hasBaseBooksAndOthers(categoryId) } == true

    private val _scopeChanges = MutableSharedFlow<SearchScope>(extraBufferCapacity = 1)

    /** The scopes this search moves to by itself (the status line's choice of books), for its bar to show. */
    val scopeChanges: SharedFlow<SearchScope> = _scopeChanges.asSharedFlow()

    /**
     * The status line's link in a category holding base books and others: its base books alone (the texts without
     * their commentaries), or all its books, searched again (Pardes desktop SetScopeBaseBooksOnly). Its bar follows.
     */
    fun setScopeBaseBooksOnly(baseBooksOnly: Boolean) {
        viewModelScope.launch {
            val scope = when (val current = searchScope) {
                is SearchScope.Category -> current.copy(baseBooksOnly = baseBooksOnly && hasBaseBooksAndOthers(current.categoryId))
                is SearchScope.Multi ->
                    current.copy(baseOnlyCategoryIds = if (baseBooksOnly) current.categoryIds.filter { hasBaseBooksAndOthers(it) } else emptyList())
                else -> return@launch
            }
            val query = _state.value.executedQuery.ifBlank { _state.value.query }
            if (query.isBlank()) return@launch
            _scopeChanges.tryEmit(scope)
            searchFromBar(query, scope, widen = false)
        }
    }

    init {
        // Dispatched, not run at once: with the index known at once it searched before the fields below this block were
        // set (shownSource), and the tab closed the app
        viewModelScope.launch(Dispatchers.Main) {
            val ready = runCatching { service.isTextSearchAvailable() }.getOrDefault(false)
            _state.update { it.copy(availability = if (ready) SearchAvailability.Ready else SearchAvailability.IndexMissing) }
            if (ready && _state.value.query.isNotBlank()) {
                executeSearch(report = false)
                restore?.let { restoreView(it) }
            }
        }
    }

    /**
     * A restored tab comes back on its category tab and at its place in the list, once the search (and its facets,
     * which make the tabs) is done; whatever the user does meanwhile wins. Pages are loaded up to that place, a few at most.
     */
    private suspend fun restoreView(r: SearchViewRestore) {
        suspend fun awaitOwn(): Boolean {
            val own = job ?: return false
            own.join()
            return job === own && !own.isCancelled
        }
        if (!awaitOwn()) return
        if (r.categoryIds.isNotEmpty() && _state.value.tree.isNotEmpty()) {
            _state.update { it.copy(selectedCategoryIds = r.categoryIds) }
            executeFilteredSearch()
            if (!awaitOwn()) return
        }
        val own = job
        var pages = 0
        while (pages++ < MAX_RESTORE_PAGES && job === own && _state.value.hasMore &&
            _state.value.results.none { it.lineId == r.anchorId } && _state.value.results.size <= r.index
        ) {
            loadMore()
            loadMoreJob?.join()
        }
        if (job !== own) return
        scrollIndex = r.index
        scrollOffset = r.offset
        anchorId = r.anchorId
        _state.update { it.copy(scrollTarget = ScrollTarget(System.nanoTime(), r.anchorId, r.index, r.offset)) }
    }

    // ---- Selection, preview, entity ----

    // The result picked in the list; the first one until one is
    private val selectedLineId = MutableStateFlow<Long?>(null)

    /** Shows a result in the preview beside the list. */
    fun selectResult(lineId: Long) {
        shownSource.value = null
        selectedLineId.value = lineId
    }

    // Pardes desktop (f5f06ac0): a source of the area shown in the preview as a result is, until a result is picked or
    // another search runs
    private val shownSource = MutableStateFlow<SearchResult?>(null)

    /** Shows a source of the area beside the results in the preview, as a result. */
    fun showSource(source: CommonSource) {
        shownSource.value = source.asResult()
    }

    private val selectedHit =
        combine(_state.map { it.results }.distinctUntilChanged(), selectedLineId, shownSource) { results, id, source ->
            source ?: results.firstOrNull { it.lineId == id } ?: results.firstOrNull()
        }

    /** The selected result in its book (tablets' second pane); computed only while collected. */
    val preview: StateFlow<PassagePreview?> =
        selectedHit
            .distinctUntilChangedBy { it?.lineId }
            .mapLatest { hit ->
                hit?.let {
                    PassagePreview(
                        hit = it,
                        lines = runCatching { previewLines(it, _state.value.executedQuery) }.onFailure { e -> if (e is CancellationException) throw e }.getOrDefault(emptyList()),
                    )
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The selected result's book (the first result's until one is picked) for the tablets' book-details pane, desktop
     * PassagePreview.book. A flow of its own so the passage never waits for it; computed only while the pane is open.
     */
    val selectedBook: StateFlow<SearchEntity.BookEntity?> =
        selectedHit
            .map { it?.bookId }
            .distinctUntilChanged()
            .mapLatest { bookId -> bookId?.let { bookDetailsLoader.load(it) } }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Pardes desktop: the sources the first results link to, for the area beside them (docs/COMMON_SOURCES_PLAN.md), in
     * every search: read from the first page of the results shown, a tab picked too; in the library's order, those read
     * by relevance for the same search and filters, else the library's first page. Lines of any book.
     */
    val commonSources: StateFlow<List<CommonSource>> =
        _state
            .map { s ->
                val page = s.results.take(CommonSources.PAGE).map { it.lineId to it.bookId }
                val scope = listOf(s.scopeBook?.id, s.scopeTocId, s.scopeAuthorName, s.scopeLabel, s.scopeBaseBooksOnly)
                SourcesPage(page, s.catalogOrder, SourcesSearch(s.executedQuery, scope, s.globalExtended, s.searchMode, s.pickedTabs))
            }.distinctUntilChanged()
            .mapLatest(::readSources)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // The sources last read by relevance, and their search, which its library's order keeps
    private var relevanceSources: Pair<SourcesSearch, List<CommonSource>>? = null

    private suspend fun readSources(page: SourcesPage): List<CommonSource> {
        relevanceSources?.takeIf { page.catalogOrder && it.first == page.search }?.let { return it.second }
        val queries = commonSourcesQueries ?: return emptyList()
        if (page.lines.isEmpty()) return emptyList()
        val read =
            runCatching { queries.line(page.lines) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
        if (!page.catalogOrder) relevanceSources = page.search to read
        return read
    }

    /** The book or author the executed query names, for the knowledge panel; null mostly. */
    val entity: StateFlow<SearchEntity?> =
        _state.map { it.executedQuery.trim() }
            .distinctUntilChanged()
            .mapLatest { q ->
                if (q.isEmpty()) {
                    null
                } else {
                    runCatching {
                        val lookup = service.lookup() ?: return@runCatching null
                        SearchEntityFinder(lookup, repo, bookDetailsLoader).find(q)
                    }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The lines around a result, by length rather than count: short lines (a verse, a heading) come many, long
     * paragraphs few, about [CONTEXT_CHARS] characters on each side, one line at least. Desktop passageContext, with the
     * engine's highlight ranges of [query] (desktop's PassagePreview asks searchEngine.highlightRanges per line).
     */
    private suspend fun previewLines(hit: SearchResult, query: String): List<PreviewLine> {
        val window = repo.getLines(hit.bookId, (hit.lineIndex - CONTEXT_MAX_LINES).coerceAtLeast(0), hit.lineIndex + CONTEXT_MAX_LINES)
        val at = window.indexOfFirst { it.id == hit.lineId }
        val lines = if (at < 0) {
            window
        } else {
            fun side(lines: List<Line>): List<Line> {
                var chars = 0
                return lines.takeWhile { line ->
                    val keep = chars == 0 || chars < CONTEXT_CHARS
                    chars += line.content.replace(HTML_TAG, "").length
                    keep
                }
            }
            side(window.subList(0, at).asReversed()).asReversed() + window[at] + side(window.subList(at + 1, window.size))
        }
        return highlighted(linkedLines(hit.bookId, lines), hit.lineId, query)
    }

    /**
     * The book's lines [from]–[to] of [hit]'s passage, read as the preview goes past one of its ends (Pardes desktop's
     * PassageReading): the query's words highlighted and the reader's links added, as on the passage's other lines.
     */
    suspend fun passageLines(hit: SearchResult, from: Int, to: Int): List<PreviewLine> =
        withContext(Dispatchers.IO) {
            highlighted(linkedLines(hit.bookId, repo.getLines(hit.bookId, from, to)), foundId = null, query = _state.value.executedQuery)
        }

    /**
     * [lines] of the book [bookId] with the links the reader adds to its lines (Pardes desktop's linkedLines, TextLinks):
     * a verse the Talmud quotes, a note a mark leads to, a sage's name. In the passage too, where a tap on one reads it in
     * the link pane under it (request 114 of desktop's stage 3); the lines as read when it fails. The links are tags
     * only: the text the highlights are reckoned on stays the same.
     */
    private suspend fun linkedLines(bookId: Long, lines: List<Line>): List<Line> {
        if (!TextLinks.covers(bookId)) return lines
        // Off the UI thread: the book's links are parsed the first time
        return withContext(Dispatchers.IO) {
            runSuspendCatching { TextLinks.decorate(bookId, lines) { ids -> repo.getLinesByIds(ids.toList()) } }.getOrDefault(lines)
        }
    }

    // Desktop rememberPreviewHighlights: in the found line ([foundId]), the search's own highlights (the passage closest
    // in meaning, or the query's words); in the others, the words, or nothing when the search highlights by meaning
    private suspend fun highlighted(lines: List<Line>, foundId: Long?, query: String): List<PreviewLine> {
        val engine = runCatching { engine() }.getOrNull()
        val byMeaning = engine != null && query.isNotBlank() && engine.highlightsByMeaning(query)
        return lines.map { line ->
            val text = buildAnnotatedFromHtml(line.content, PREVIEW_LAYOUT_SIZE).text
            val ranges = when {
                engine == null || query.isBlank() -> emptyList()
                line.id == foundId -> runCatching { engine.highlights(listOf(text), query).single().ranges }
                    .onFailure { if (it is CancellationException) throw it }.getOrElse { engine.highlightRanges(text, query) }
                byMeaning -> emptyList()
                else -> engine.highlightRanges(text, query)
            }
            PreviewLine(line, ranges)
        }
    }

    // ---- Searching ----

    /** The query to search next; does not search by itself. */
    fun setQuery(query: String) = _state.update { it.copy(query = query.trim()) }

    /** The status line's link: the base books or all of them, searched again (desktop SetGlobalExtended + ExecuteSearch). */
    fun setGlobalExtended(extended: Boolean) {
        _state.update { it.copy(globalExtended = extended) }
        executeSearch()
    }

    /**
     * A search from the bar: [scope] is the bar's (its picked book, TOC entry or author, else everywhere) and replaces
     * this tab's, with its filters; [widen] (the bar's "בכל הספרים" / Ctrl+Enter) searches all books, Enter keeps the choice.
     */
    fun searchFromBar(query: String, scope: SearchScope, widen: Boolean) {
        dropBeforeBook()
        if (widen) _state.update { it.copy(globalExtended = true) }
        setQuery(query)
        searchScope = scope
        _state.update { it.copy(selectedCategoryIds = emptySet(), bookFilterIds = emptySet(), selectedTocIds = emptySet(), treeBookIds = emptySet()) }
        executeSearch()
    }

    /** Desktop executeSearch: a new search, with its facets; [report] it for the tab title and the history. */
    fun executeSearch(report: Boolean = true) {
        val q = _state.value.query.trim()
        if (q.isBlank()) return
        dropBeforeBook()
        val scope = searchScope
        if (report) _executed.tryEmit(ExecutedSearch(q, scope, _state.value.globalExtended))
        job?.cancel()
        loadMoreJob?.cancel()
        _breadcrumbs.value = emptyMap()
        shownSource.value = null
        scrollIndex = 0
        scrollOffset = 0
        anchorId = -1L
        job = viewModelScope.launch {
            val searchJob = this
            _state.update {
                it.copy(
                    isLoading = true, results = emptyList(), hasMore = false, isLoadingMore = false, progressCurrent = 0, progressTotal = null,
                    baseBooksHadNoResults = false, failure = null, bookCounts = emptyMap(), tree = emptyList(), otherCategories = emptyList(), isFiltering = false,
                    pickedTabs = emptySet(), selectedCategoryIds = emptySet(), treeBookIds = emptySet(),
                    scrollTarget = ScrollTarget(stamp = System.nanoTime()),
                )
            }
            guard {
                val engine = engine() ?: return@guard indexMissing()
                val facetsEngine = facetsEngine() ?: engine
                // The tab's mode, else the one a new search takes: the home page's toggle once, else by meaning where
                // it is installed (Pardes desktop takeSearchMode)
                val meaning = service.meaningInstalled()
                val mode = chosenMode ?: prefs?.takeSearchMode(meaning) ?: if (meaning) SearchMode.HYBRID else SearchMode.GENERAL
                chosenMode = mode
                _state.update { it.copy(searchMode = mode, meaningInstalled = meaning, fartherLines = 0) }
                // The files may have been added since the screen opened (pushed from a computer, reinstall)
                _state.update { it.copy(availability = SearchAvailability.Ready) }
                currentQuery = q
                val fetchBookId = when (scope) {
                    is SearchScope.Book -> scope.bookId
                    is SearchScope.Toc -> scope.bookId
                    else -> null
                }?.takeIf { it > 0 }
                val fetchTocId = (scope as? SearchScope.Toc)?.tocId?.takeIf { it > 0 }
                val scopeBook = fetchBookId?.let { book(it) }
                val authorBooks = scopeBookIds(scope)
                val scopeAuthorName = (scope as? SearchScope.Author)?.let { authorScope(it.authorId)?.name }
                val scopeLabel = scopeLabel(scope)
                val scopeBaseBooksOnly = scopeBaseBooksChoice(scope)
                tocCountsAcc.clear()
                _state.update {
                    it.copy(
                        scopeBook = scopeBook, scopeTocId = fetchTocId, scopeAuthorName = scopeAuthorName, scopeLabel = scopeLabel,
                        scopeBaseBooksOnly = scopeBaseBooksOnly,
                        tocTree = null, tocCounts = emptyMap(), selectedTocIds = emptySet(),
                    )
                }
                // A book, a TOC entry, an author or a category the user chose is searched whole, base books or not
                var baseOnly = !_state.value.globalExtended && fetchTocId == null && fetchBookId == null && authorBooks == null
                val facetsBookIds = fetchBookId?.let { listOf(it) } ?: authorBooks
                val lineIds = if (fetchTocId != null && fetchBookId != null) lineIdsUnderToc(fetchTocId, fetchBookId) else null
                val pageBookIds = facetsBookIds?.takeIf { lineIds == null }

                // The facets run beside the first page (desktop runs both at once); the results show as soon as their
                // page is there, the tabs and the "more" counts once the facets are counted, which takes longer on a
                // phone. Cancelling the search cancels them (countFacets stops between slices, never interrupting a read)
                fun facetsAsync(baseOnly: Boolean) = searchJob.async(Dispatchers.IO) {
                    try {
                        facetsEngine.countFacets(q, DEFAULT_NEAR, bookIds = facetsBookIds, baseBookOnly = baseOnly)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(TAG, "search: facets", t)
                        null
                    }
                }
                var facets = facetsAsync(baseOnly)
                var first = openFirstPage(engine, q, baseOnly, bookIds = pageBookIds, lineIds = lineIds)
                if (baseOnly && first.session != null && first.page?.hits.isNullOrEmpty()) {
                    // Nothing in the base books: all of them, and the status line says so (desktop fallback)
                    facets.cancel()
                    withContext(Dispatchers.IO + NonCancellable) { first.session.close() }
                    baseOnly = false
                    _state.update { it.copy(globalExtended = true, baseBooksHadNoResults = true) }
                    facets = facetsAsync(baseOnly)
                    first = openFirstPage(engine, q, baseOnly, bookIds = pageBookIds, lineIds = lineIds)
                }
                tocAllowedLineIds = lineIds.orEmpty()
                listed = null
                show(first, q)
                listed = first.session as? SessionViews
                // In the library's order, the lines found by meaning alone it leaves out (Pardes desktop a37f5fa0)
                val farther = first.session?.let { fartherLinesOf(it) } ?: 0
                _state.update { it.copy(fartherLines = farther) }
                // The scoped book's TOC for its pane (desktop buildTocTreeForBook), once the first page shows: it maps
                // every line of the book, which must not hold the results back (on a phone the pane is not even shown)
                val tree = scopeBook?.let { b -> runCatching { tocIndex(b.id).tree }.onFailure { if (it is CancellationException) throw it }.getOrNull() }
                if (tree != null) _state.update { it.copy(tocTree = tree) }
                countTocHits(_state.value.results)
                applyFacets(withMeaningHits(facets.await(), first.session))
                showOtherCategories(q, scope, engine)
            }
        }
    }

    /**
     * Where a search in the tabs picked runs (Pardes desktop scopeOfTabs): the top categories of [tabs] (in their order,
     * each once) that are among [picked], one category or several together; null when none is picked.
     */
    private fun scopeOfTabs(tabs: List<Long>, picked: Set<Long>): SearchScope? {
        val categories = (tabs + picked).distinct().filter { it in picked }
        return when (categories.size) {
            0 -> null
            1 -> SearchScope.Category(categories.single())
            else -> SearchScope.Multi(bookIds = emptyList(), categoryIds = categories)
        }
    }

    /**
     * Offers the library's other top categories as tabs, after those of the results, when [query] runs by meaning in the
     * whole library ([scope]): its list holds only the first lines found, while a tab searches its category again, where
     * the meaning search finds its own closest lines. In the base books, the categories that hold some. By the words
     * alone, a category without their hits has none (Pardes desktop showOtherCategories).
     */
    private suspend fun showOtherCategories(query: String, scope: SearchScope, engine: SearchEngine) {
        if (scope != SearchScope.Global || !engine.highlightsByMeaning(query)) return
        val roots = readOrNull { repo.getRootCategories() }.orEmpty()
        val others = otherTabCategories(roots, baseBooksOnly = !_state.value.globalExtended) { id -> booksUnder(id, baseBooksOnly = true).isNotEmpty() }
            .map { category -> SearchTreeCategory(category, count = 0, children = emptyList()) }
        _state.update { it.copy(otherCategories = others) }
    }

    private class First(val session: SearchSession?, val page: SearchPage?)

    /** Next page of the open session (desktop loadMore, triggered near the end of the list). */
    fun loadMore() {
        val s = _state.value
        if (s.isLoading || s.isLoadingMore || !s.hasMore) return
        val gen = generation
        _state.update { it.copy(isLoadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            val page = runCatching { sessionMutex.withLock { if (gen == generation) session?.let { withContext(Dispatchers.IO + NonCancellable) { it.nextPage(PAGE_SIZE) } } else null } }
                .onFailure { if (it is CancellationException) throw it else Log.w(TAG, "search: next page", it) }
                .getOrNull()
            if (gen != generation) return@launch
            val hits = page?.hits.orEmpty().let { hits -> if (tocAllowedLineIds.isEmpty()) hits else hits.filter { it.lineId in tocAllowedLineIds } }
            val added = hitsToResults(hits, currentQuery)
            _state.update {
                val results = it.results + added
                it.copy(results = results, hasMore = page != null && !page.isLastPage, isLoadingMore = false, progressCurrent = results.size)
            }
            refineSnippets(gen, hits)
            countTocHits(added)
        }
    }

    /** Shows one top category's results only (a tab above the results), or all of them for null. */
    /**
     * Shows a top category's results (a tab above the results), all of them for null. A tap picks its tab alone; [add]
     * (a long press, desktop's Ctrl+click) adds it to the tabs picked or takes it out (Pardes desktop cebdf671, 14973fee).
     */
    fun showOnlyCategory(categoryId: Long?, add: Boolean = false) {
        dropBeforeBook()
        val picked = _state.value.pickedTabs
        val tabs = when {
            categoryId == null -> emptySet()
            !add -> setOf(categoryId)
            categoryId in picked -> picked - categoryId
            else -> picked + categoryId
        }
        // Each category with its sub-categories in the tree, as desktop setCategoryChecked
        val ids = HashSet<Long>()
        fun collect(node: SearchTreeCategory) {
            ids += node.category.id
            node.children.forEach(::collect)
        }
        tabs.forEach { id -> findNode(_state.value.tree, id)?.let(::collect) ?: ids.add(id) }
        _state.update { it.copy(pickedTabs = tabs, selectedCategoryIds = ids, bookFilterIds = emptySet(), selectedTocIds = emptySet(), treeBookIds = emptySet()) }
        if (tabs.isEmpty()) clearScopeIfNoFilter()
        // The tabs picked are the bar's categories, so that the text searched again from it is searched in them alone
        // (Pardes desktop 4daf43fd); none clears it. Only after a search of the whole library: another scope is the
        // reader's choice already. The bar does not take the keyboard here, which would cover the results on a phone
        if (searchScope == SearchScope.Global) {
            val order = (_state.value.tree + _state.value.otherCategories).map { it.category.id }
            _scopeChanges.tryEmit(scopeOfTabs(order, tabs) ?: SearchScope.Global)
        }
        executeFilteredSearch()
    }

    /**
     * Pardes desktop's tree of books (SearchTree.kt): the whole library's, with what the search found in each category
     * and book, its checks the search's marks (the categories with all under them, the books one by one); null until the
     * catalog is read.
     */
    val libraryTree: StateFlow<List<SearchTreeCategory>?> =
        _state
            .map { it.tree to it.bookCounts }
            .distinctUntilChanged()
            .mapLatest { (found, counts) -> readOrNull { service.categories() }?.roots?.let { roots -> libraryTree(roots, found, counts) } }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pardes desktop: the category [id] checked in the tree of books or no longer, with all under it. */
    fun setTreeCategory(id: Long, checked: Boolean) = viewModelScope.launch { mark { marks, shape -> marks.category(id, checked, shape) } }

    /** Pardes desktop: the book [id] checked in the tree of books or no longer. */
    fun setTreeBook(id: Long, checked: Boolean) = viewModelScope.launch { mark { marks, shape -> marks.book(id, checked, shape) } }

    // The search's marks changed by [change], as the tabs' are: the list narrowed, the tabs lit, the bar following them
    private suspend fun mark(change: (SearchMarks, LibraryShape?) -> SearchMarks) {
        dropBeforeBook()
        val shape = readOrNull { service.categories() }?.roots?.let(::LibraryShape)
        val s = _state.value
        val marks = change(SearchMarks(s.selectedCategoryIds, s.treeBookIds), shape)
        // The tabs are the top categories of the results: lit when marked whole
        val tabs = (s.tree + s.otherCategories).map { it.category.id }.filter { it in marks.categories }.toSet()
        _state.update { it.copy(pickedTabs = tabs, selectedCategoryIds = marks.categories, treeBookIds = marks.books, bookFilterIds = emptySet(), selectedTocIds = emptySet()) }
        if (marks.categories.isEmpty() && marks.books.isEmpty()) clearScopeIfNoFilter()
        if (searchScope.barFollowsMarks()) _scopeChanges.tryEmit(shape?.scopeOf(marks) ?: scopeOf(marks.categories.toList(), marks.books.toList()) ?: SearchScope.Global)
        executeFilteredSearch()
    }

    // Pardes desktop: feedback mode (Settings › משוב), the grades given to the results shown, which the store keeps
    private val _grades = MutableStateFlow<Map<Long, FeedbackGrade>>(emptyMap())
    val grades: StateFlow<Map<Long, FeedbackGrade>> = _grades.asStateFlow()
    private val gradeWrites = Mutex()

    init {
        val sink = feedback
        if (sink != null && prefs != null) {
            viewModelScope.launch {
                val queries = _state.map { it.executedQuery }.distinctUntilChanged()
                combine(prefs.searchFeedback, queries) { on, _ -> if (on) feedbackKey() else null }
                    .distinctUntilChanged()
                    .collect { key ->
                        _grades.value = if (key == null) emptyMap() else runCatching { sink.store.grades(key) }.getOrDefault(emptyMap())
                    }
            }
        }
    }

    // The search the results shown are of, keyed as the history keys it; null before there are any
    private fun feedbackKey(): String? {
        val query = _state.value.executedQuery.takeIf { it.isNotBlank() } ?: return null
        return feedback?.searchKey(query, searchScope, _state.value.globalExtended)
    }

    /** Gives [result] the [grade], or takes it back when it has it already: shown at once, saved in order (Pardes desktop). */
    fun grade(
        result: SearchResult,
        grade: FeedbackGrade,
    ) {
        val sink = feedback ?: return
        val state = _state.value
        val key = feedbackKey() ?: return
        val again = _grades.value[result.lineId] == grade
        _grades.value = if (again) _grades.value - result.lineId else _grades.value + (result.lineId to grade)
        val rank = state.results.indexOfFirst { it.lineId == result.lineId }
        val scope = searchScope
        viewModelScope.launch {
            gradeWrites.withLock {
                runCatching {
                    if (again) {
                        sink.store.clear(key, result.lineId)
                    } else {
                        sink.store.save(
                            SearchFeedback(
                                searchKey = key,
                                query = state.executedQuery,
                                lineId = result.lineId,
                                bookId = result.bookId,
                                grade = grade,
                                rank = rank,
                                scope = scope,
                                extended = state.globalExtended,
                                model = withContext(Dispatchers.IO) { sink.model() },
                                gradedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }.onFailure { if (it is CancellationException) throw it }
            }
        }
    }

    // The full results, kept while one book's are shown ("more from it"), to come back to as they were
    private class BeforeBook(val ui: SearchUiState, val session: SearchSession?, val generation: Int, val allowed: Set<Long>, val scroll: ScrollTarget)

    private var beforeBook: BeforeBook? = null

    // Pardes desktop (a8d625e1): the tabs picked when one book's results were shown ("more from it"), and their
    // categories: the book is shown alone, and they come back with the way back; null without
    private var marksBeforeBook: Pair<Set<Long>, Set<Long>>? = null

    /** Narrows the results to one book ("more from it"), keeping the full ones to come back to. */
    fun showMoreFromBook(bookId: Long) {
        viewModelScope.launch {
            sessionMutex.withLock {
                val ui = _state.value
                // A search still running is cancelled by the book's: nothing whole to come back to then (the way back
                // searches again); the kept session stays open for the way back
                beforeBook = if (ui.isLoading) {
                    null
                } else {
                    BeforeBook(ui.copy(isLoadingMore = false), session, generation, tocAllowedLineIds, ScrollTarget(System.nanoTime(), anchorId, scrollIndex, scrollOffset))
                        .also { session = null }
                }
            }
            // Pardes desktop: the book alone, whatever tabs are picked: they come back with it
            marksBeforeBook = _state.value.let { it.pickedTabs to it.selectedCategoryIds }
            _state.update { it.copy(bookFilterIds = setOf(bookId), pickedTabs = emptySet(), selectedCategoryIds = emptySet()) }
            executeFilteredSearch()
        }
    }

    /** Back to the full results as they were (results, pages, tabs, place in the list): no new search. */
    fun backFromBook() {
        // Pardes desktop: the tabs as they were before the book's results
        val marks = marksBeforeBook
        marksBeforeBook = null
        val saved = beforeBook ?: run {
            // Pardes desktop (a8d625e1): a book checked alone in the tree of books, its screen one book's, comes back by
            // its check taken off, as desktop's clearBookFilter takes the marks' books, the bar told
            if (marks == null && _state.value.bookFilterIds.isEmpty()) {
                viewModelScope.launch { mark { m, _ -> m.copy(books = emptySet()) } }
                return
            }
            // Without kept results (a search cut short): drop the book filter, one search
            _state.update { it.copy(bookFilterIds = emptySet(), pickedTabs = marks?.first.orEmpty(), selectedCategoryIds = marks?.second.orEmpty()) }
            clearScopeIfNoFilter()
            executeFilteredSearch()
            return
        }
        beforeBook = null
        job?.cancel()
        loadMoreJob?.cancel()
        viewModelScope.launch {
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    val old = session
                    session = saved.session
                    generation++
                    tocAllowedLineIds = saved.allowed
                    withContext(Dispatchers.IO) { old?.close() }
                }
            }
            scrollIndex = saved.scroll.index
            scrollOffset = saved.scroll.offset
            anchorId = saved.scroll.anchorId
            _state.value = saved.ui.copy(isLoading = false, isFiltering = false, scrollTarget = saved.scroll.copy(stamp = System.nanoTime()))
        }
    }

    // A new search drops the kept results
    private fun dropBeforeBook() {
        beforeBook?.session?.let { s -> viewModelScope.launch(Dispatchers.IO + NonCancellable) { runCatching { s.close() } } }
        beforeBook = null
        marksBeforeBook = null
    }

    // With no filter left, the search runs everywhere again (desktop maybeClearFiltersIfNoneChecked)
    private fun clearScopeIfNoFilter() {
        val s = _state.value
        if (s.selectedCategoryIds.isNotEmpty() || s.bookFilterIds.isNotEmpty() || s.selectedTocIds.isNotEmpty() || s.treeBookIds.isNotEmpty()) return
        _state.update { it.copy(scopeBook = null, scopeTocId = null, tocTree = null) }
        // Back to all the results: an author's, a category's, or the picked books' and categories' stay the searched ones
        searchScope = searchScope.takeIf { it is SearchScope.Author || it is SearchScope.Category || it is SearchScope.Multi } ?: SearchScope.Global
    }

    /** The scoped search's TOC pane: an entry (and its sub-entries) checked or not, searched whole (desktop setTocChecked). */
    fun setTocChecked(tocId: Long, checked: Boolean) {
        _state.update { it.copy(selectedTocIds = if (checked) it.selectedTocIds + tocId else it.selectedTocIds - tocId) }
        if (!checked) clearScopeIfNoFilter()
        executeFilteredSearch()
    }

    // Hits per TOC entry of the scope book, its ancestors included, as pages come (desktop updateTocCountsForHits)
    private val tocCountsAcc = HashMap<Long, Int>()

    private suspend fun countTocHits(results: List<SearchResult>) {
        val bookId = _state.value.scopeBook?.id ?: return
        val subset = results.filter { it.bookId == bookId }
        if (subset.isEmpty()) return
        val index = runCatching { tocIndex(bookId) }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return
        for (hit in subset) {
            var current: Long? = index.lineToToc[hit.lineId] ?: continue
            var guard = 0
            while (current != null && guard++ < 500) {
                tocCountsAcc[current] = (tocCountsAcc[current] ?: 0) + 1
                current = index.parent[current]
            }
        }
        _state.update { it.copy(tocCounts = HashMap(tocCountsAcc)) }
    }

    /**
     * Desktop executeFilteredSearch: re-queries Lucene on the selected category's or book's books; the tabs keep the
     * search's counts. Chosen books are searched whole; a category keeps the base-books choice.
     */
    private fun executeFilteredSearch() {
        val q = _state.value.query.trim().ifBlank { return }
        job?.cancel()
        loadMoreJob?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, isFiltering = it.results.isNotEmpty(), isLoadingMore = false, failure = null) }
            guard {
                val engine = engine() ?: return@guard indexMissing()
                val s = _state.value
                // "More from this book" searches that book only, even under a category tab (desktop adds the tab's
                // books to it, so the "one book" view showed the whole category)
                val bookIds = HashSet<Long>()
                if (s.bookFilterIds.isNotEmpty()) {
                    bookIds += s.bookFilterIds
                } else {
                    for (catId in s.selectedCategoryIds) bookIds += booksUnder(catId)
                    // Pardes desktop: and the books checked one by one in the tree of books
                    bookIds += s.treeBookIds
                }
                // In an author's (a category's, the picked ones') books only: those among the category tab's, all without one
                val authorBooks = scopeBookIds()
                if (authorBooks != null && s.bookFilterIds.isEmpty()) {
                    if (s.selectedCategoryIds.isEmpty()) {
                        bookIds += authorBooks
                    } else {
                        bookIds.retainAll(authorBooks.toSet())
                        if (bookIds.isEmpty()) bookIds += NO_BOOK_ID
                    }
                }
                val baseOnly = !s.globalExtended
                val onlyBooks = s.bookFilterIds.isNotEmpty() || s.selectedCategoryIds.isEmpty() || authorBooks != null
                val tocLineIds = HashSet<Long>()
                for (tocId in s.selectedTocIds) {
                    val bookId = s.scopeBook?.id ?: repo.getTocEntry(tocId)?.bookId ?: continue
                    tocLineIds += lineIdsUnderToc(tocId, bookId)
                }
                currentQuery = q
                tocAllowedLineIds = emptySet()
                // The category tabs alone, on a list that can be shown in part: its lines in them, no new search (Pardes
                // desktop cebdf671). A category with no line in the list is searched, as before
                val viewed = listed
                    ?.takeIf { tocLineIds.isEmpty() && s.bookFilterIds.isEmpty() }
                    ?.view(bookIds.takeIf { s.selectedCategoryIds.isNotEmpty() || s.treeBookIds.isNotEmpty() })
                    ?.let { view -> First(view, withContext(Dispatchers.IO) { view.nextPage(PAGE_SIZE) }) }
                    ?.takeIf { it.page?.hits?.isNotEmpty() == true }
                // Chosen TOC entries and books are searched whole; a category keeps the base-books choice
                val first = if (viewed != null) {
                    viewed
                } else if (tocLineIds.isNotEmpty()) {
                    openFirstPage(engine, q, false, bookIds = null, lineIds = tocLineIds)
                } else if (bookIds.isNotEmpty()) {
                    openFirstPage(engine, q, baseOnly && !onlyBooks, bookIds = bookIds, lineIds = null)
                } else if (s.selectedCategoryIds.isNotEmpty() || s.bookFilterIds.isNotEmpty() || s.selectedTocIds.isNotEmpty() || s.treeBookIds.isNotEmpty()) {
                    First(null, null)
                } else {
                    openFirstPage(engine, q, baseOnly, bookIds = null, lineIds = null)
                }
                show(first, q)
                _state.update { it.copy(scrollTarget = ScrollTarget(stamp = System.nanoTime())) }
            }
            _state.update { it.copy(isFiltering = false) }
        }
    }

    /** Desktop cancelSearch: stops the running search; the results already shown stay. */
    fun cancel() {
        job?.cancel()
        loadMoreJob?.cancel()
        viewModelScope.launch(NonCancellable) {
            sessionMutex.withLock {
                generation++
                val s = session
                session = null
                withContext(Dispatchers.IO) { s?.close() }
            }
        }
        _state.update { it.copy(isLoading = false, isLoadingMore = false, hasMore = false, isFiltering = false) }
    }

    /** Desktop onScroll: where the list stands, to come back there. */
    fun onScroll(anchor: Long, index: Int, offset: Int) {
        anchorId = anchor
        scrollIndex = index
        scrollOffset = offset
    }

    /** Requests the breadcrumb of a visible result once (desktop GetBreadcrumbPiecesUseCase). */
    fun requestBreadcrumb(result: SearchResult) {
        if (_breadcrumbs.value.containsKey(result.lineId)) return
        _breadcrumbs.update { it + (result.lineId to emptyList()) }
        viewModelScope.launch {
            val pieces = runCatching { breadcrumbPieces(result) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
            if (pieces.isNotEmpty()) _breadcrumbs.update { it + (result.lineId to pieces) }
        }
    }

    suspend fun bookOf(bookId: Long): Book? = book(bookId)

    /** Opens a session and reads its first page; a session opened for a search cancelled meanwhile is closed, not leaked. */
    private suspend fun openFirstPage(engine: SearchEngine, q: String, baseOnly: Boolean, bookIds: Collection<Long>?, lineIds: Collection<Long>?): First {
        val first = withContext(Dispatchers.IO + NonCancellable) {
            val s = engine.openSession(q, DEFAULT_NEAR, bookIds = bookIds, lineIds = lineIds, baseBookOnly = baseOnly) ?: return@withContext First(null, null)
            First(s, runCatching { s.nextPage(PAGE_SIZE) }.onFailure { s.close() }.getOrThrow())
        }
        if (!currentCoroutineContext().isActive) {
            withContext(Dispatchers.IO + NonCancellable) { first.session?.close() }
            throw CancellationException("search replaced")
        }
        return first
    }

    private suspend fun show(first: First, q: String) {
        withContext(NonCancellable) {
            sessionMutex.withLock {
                generation++
                val old = session
                session = first.session
                withContext(Dispatchers.IO) { old?.close() }
            }
        }
        val page = first.page
        val hits = page?.hits.orEmpty().let { hits -> if (tocAllowedLineIds.isEmpty()) hits else hits.filter { it.lineId in tocAllowedLineIds } }
        val results = hitsToResults(hits, q)
        _state.update {
            it.copy(
                isLoading = false,
                results = results,
                executedQuery = q,
                hasMore = page != null && !page.isLastPage,
                progressCurrent = results.size,
                progressTotal = page?.totalHits ?: 0L,
            )
        }
        refineSnippets(generation, hits)
    }

    /**
     * Desktop refineSnippets: swaps in the snippets the session builds after the page is shown (the passage closest in
     * meaning, HybridSearchEngine's), while the session of [gen] is still the current one.
     */
    private fun refineSnippets(gen: Int, hits: List<LineHit>) {
        val current = session ?: return
        if (hits.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            val refined = runCatching { current.refinedSnippets(hits) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            if (refined.isNullOrEmpty()) return@launch
            sessionMutex.withLock {
                if (gen != generation || session !== current) return@launch
                _state.update { state -> state.copy(results = state.results.map { r -> refined[r.lineId]?.let { r.copy(snippet = it) } ?: r }) }
            }
        }
    }

    /**
     * [facets] (the words' hits) with the lines [session] found by meaning alone, which its list shows too (Pardes desktop
     * withMeaningHits): without them a category only the meaning search found lines in has no tab, nor a book of it its
     * "more" count. Read off the main thread, as the words may be asked which of those lines they find.
     */
    private suspend fun withMeaningHits(facets: SearchFacets?, session: SearchSession?): SearchFacets? {
        val meaning = session as? MeaningFacets ?: return facets
        val books = readOrNull { withContext(Dispatchers.IO + NonCancellable) { meaning.meaningBookCounts() } }.orEmpty()
        if (books.isEmpty()) return facets
        return (facets ?: SearchFacets(totalHits = 0L, categoryCounts = emptyMap(), bookCounts = emptyMap()))
            .plusBooks(books) { bookId -> book(bookId)?.let { b -> readOrNull { categoryPath(b.categoryId) }?.map { it.id } } }
    }

    /** Shows the facet counts and builds the result tree from them (desktop applyFacets). */
    private suspend fun applyFacets(facets: SearchFacets?) {
        if (facets == null) return
        // The "more" counts need no tree: shown at once
        _state.update { it.copy(bookCounts = facets.bookCounts) }
        val tree = buildTree(facets.categoryCounts)
        _state.update { it.copy(tree = tree) }
    }

    /** Runs a search step; Lucene failures (I/O, or a runtime class missing on this Android version) end it with a message. */
    private suspend fun guard(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "search failed", t)
            _state.update { it.copy(isLoading = false, isLoadingMore = false, isFiltering = false, failure = t.message ?: t.javaClass.name) }
        }
    }

    private fun indexMissing() = _state.update { it.copy(availability = SearchAvailability.IndexMissing, isLoading = false, isFiltering = false) }

    /** Desktop ExecuteSearchUseCase.hitsToResults. */
    private fun hitsToResults(hits: List<LineHit>, rawQuery: String): List<SearchResult> {
        val trimmed = rawQuery.trim()
        return hits.map { hit ->
            SearchResult(
                bookId = hit.bookId,
                bookTitle = hit.bookTitle,
                lineId = hit.lineId,
                lineIndex = hit.lineIndex,
                snippet = hit.snippet.ifBlank { hit.rawText },
                // Exact matches rank slightly higher, as on desktop
                rank = hit.score.toDouble() + if (trimmed.isNotEmpty() && hit.rawText.contains(trimmed)) 1e-3 else 0.0,
            )
        }
    }

    // A search cancelled meanwhile stops here (it must not go on writing the state of the one replacing it), and a
    // failed or cancelled read is not kept: a category read as empty would show no result for its tab again
    private suspend fun book(id: Long): Book? = bookCache[id] ?: readOrNull { repo.getBookCore(id) }?.also { bookCache[id] = it }

    // A category's books, its subcategories' too, or its base books alone: from the library's catalog, read once for the app
    private suspend fun booksUnder(categoryId: Long, baseBooksOnly: Boolean = false): List<Long> =
        readOrNull { service.categories().bookIds(categoryId, baseBooksOnly) }.orEmpty()

    private suspend fun <T> readOrNull(read: suspend () -> T): T? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Log.w(TAG, "search: read", t)
        null
    }

    /** The lines under a TOC entry and its descendants (desktop SearchTocUseCase.collectLineIdsForTocSubtree). */
    private suspend fun lineIdsUnderToc(tocId: Long, bookId: Long): Set<Long> {
        val index = tocIndex(bookId)
        val out = HashSet<Long>()
        val stack = ArrayDeque<Long>().apply { add(tocId) }
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            index.lines[id]?.let(out::addAll)
            index.children[id]?.let { children -> children.forEach { stack.add(it.id) } }
        }
        return out
    }

    /** A book's TOC with its lines (desktop SearchTocUseCase.ensureTocLineIndex), built once per book. */
    private suspend fun tocIndex(bookId: Long): TocLineIndex = tocIndexes[bookId] ?: withContext(Dispatchers.IO) {
        val mappings = repo.getLineTocMappingsForBook(bookId)
        val entries = repo.getBookToc(bookId)
        TocLineIndex(
            lines = mappings.groupBy({ it.tocEntryId }, { it.lineId }),
            lineToToc = mappings.associate { it.lineId to it.tocEntryId },
            children = entries.filter { it.parentId != null }.groupBy { it.parentId!! },
            parent = entries.associate { it.id to it.parentId },
            roots = entries.filter { it.parentId == null },
        )
    }.also { tocIndexes[bookId] = it }

    private class TocLineIndex(
        val lines: Map<Long, List<Long>>,
        val lineToToc: Map<Long, Long>,
        val children: Map<Long, List<TocEntry>>,
        val parent: Map<Long, Long?>,
        val roots: List<TocEntry>,
    ) {
        val tree: SearchTocTree get() = SearchTocTree(roots, children)
    }

    private suspend fun categoryPath(categoryId: Long): List<Category> = categoryPathCache[categoryId] ?: run {
        val path = ArrayList<Category>()
        var current: Long? = categoryId
        while (current != null && path.size < 64) {
            val cat = repo.getCategory(current) ?: break
            path += cat
            current = cat.parentId
        }
        path.asReversed().also { categoryPathCache[categoryId] = it }
    }

    /** Desktop GetBreadcrumbPiecesUseCase: category path, book title, then the TOC path down to the line. */
    private suspend fun breadcrumbPieces(result: SearchResult): List<String> {
        val book = book(result.bookId) ?: return emptyList()
        val pieces = categoryPath(book.categoryId).map { it.title }.toMutableList()
        pieces += book.title
        val toc = ArrayList<String>()
        var current = repo.getTocEntryIdForLine(result.lineId)
        while (current != null && toc.size < 200) {
            val entry = repo.getTocEntry(current) ?: break
            toc.add(0, entry.text)
            current = entry.parentId
        }
        pieces += if (toc.firstOrNull() == book.title) toc.drop(1) else toc
        return pieces
    }

    /**
     * Desktop BuildSearchTreeUseCase (from facet counts): the categories with hits, sorted by library order. Desktop also
     * reads every book with hits (thousands for a common word in all the books) for its facet pane's book rows, which
     * this app has not: only the categories are read here (each book's categories are already counted in the facets).
     */
    private suspend fun buildTree(categoryCounts: Map<Long, Int>): List<SearchTreeCategory> {
        val categories = HashMap<Long, Category>()
        for (id in categoryCounts.keys) repo.getCategory(id)?.let { categories[it.id] = it }
        if (categories.isEmpty()) return emptyList()
        val children = categories.values.groupBy { it.parentId }.mapValues { (_, v) -> v.sortedBy { it.order } }
        fun node(cat: Category): SearchTreeCategory = SearchTreeCategory(
            category = cat,
            count = categoryCounts[cat.id] ?: 0,
            children = children[cat.id].orEmpty().map(::node),
        )
        return categories.values.filter { it.parentId == null || it.parentId !in categories }.sortedBy { it.order }.map(::node)
    }

    private fun findNode(list: List<SearchTreeCategory>, id: Long): SearchTreeCategory? {
        for (n in list) {
            if (n.category.id == id) return n
            findNode(n.children, id)?.let { return it }
        }
        return null
    }

    override fun onCleared() {
        val s = session
        session = null
        val kept = beforeBook?.session
        beforeBook = null
        runCatching { s?.close() }
        runCatching { kept?.close() }
    }

    companion object {
        private const val TAG = "Zayit"

        /** The text size the preview's highlight ranges are computed at (ranges do not depend on it). */
        private const val PREVIEW_LAYOUT_SIZE = 16f

        fun factory(
            repo: SeforimRepository,
            service: SearchService,
            destination: Destination.Search,
            restore: SearchViewRestore? = null,
            prefs: AppPrefs? = null,
            commonSources: CommonSourcesQueries? = null,
            feedback: SearchFeedbackSink? = null,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SearchViewModel(repo, service, destination, restore, prefs, commonSources, feedback) as T
        }
    }
}

/** Pardes desktop: what the area's sources are read from (`commonSources`): the first page of the results shown, of [search]. */
private data class SourcesPage(
    val lines: List<Pair<Long, Long>>,
    val catalogOrder: Boolean,
    val search: SourcesSearch,
)

/** Pardes desktop: a search but its order: its query, where and how it runs, and the tabs picked on its results. */
private data class SourcesSearch(
    val query: String,
    val scope: List<Any?>,
    val globalExtended: Boolean,
    val mode: SearchMode,
    val tabs: Set<Long>,
)

/**
 * Where a search's grades go in feedback mode (Pardes desktop's SearchResultViewModel: its feedbackStore, the history's
 * searchKey and the semantic model in use, read once): the [store], the [searchKey] of a search, and the [model].
 */
class SearchFeedbackSink(
    val store: SearchFeedbackStore,
    val searchKey: (query: String, scope: SearchScope, globalExtended: Boolean) -> String,
    private val readModel: () -> String?,
) {
    private val model by lazy { runCatching(readModel).getOrNull() }

    fun model(): String? = model
}

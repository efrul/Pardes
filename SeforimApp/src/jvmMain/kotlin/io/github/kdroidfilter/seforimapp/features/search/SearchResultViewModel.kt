@file:OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)

package io.github.kdroidfilter.seforimapp.features.search

import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import io.github.kdroidfilter.seforim.tabs.*
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.feedback.FeedbackGrade
import io.github.kdroidfilter.seforimapp.core.feedback.SearchFeedback
import io.github.kdroidfilter.seforimapp.core.feedback.SearchFeedbackStore
import io.github.kdroidfilter.seforimapp.core.history.HistoryStore
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.StateKeys
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.domain.BookDetailsLoader
import io.github.kdroidfilter.seforimapp.features.search.domain.BuildSearchTreeUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.CatalogOrderEngine
import io.github.kdroidfilter.seforimapp.features.search.domain.CategoryHit
import io.github.kdroidfilter.seforimapp.features.search.domain.CategoryNavigationUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.CommonSources
import io.github.kdroidfilter.seforimapp.features.search.domain.ExecuteSearchUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.GetBreadcrumbPiecesUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.LibraryCategories
import io.github.kdroidfilter.seforimapp.features.search.domain.ResultsIndex
import io.github.kdroidfilter.seforimapp.features.search.domain.ResultsIndexingUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntityFinder
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchMode
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchModeEngine
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchStatePersistenceUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchTocUseCase
import io.github.kdroidfilter.seforimapp.features.search.domain.TocLineIndex
import io.github.kdroidfilter.seforimapp.features.search.domain.TocTree
import io.github.kdroidfilter.seforimapp.features.search.domain.defaultSearchMode
import io.github.kdroidfilter.seforimapp.features.search.domain.fartherLinesOf
import io.github.kdroidfilter.seforimapp.features.search.domain.takeSearchMode
import io.github.kdroidfilter.seforimapp.features.search.semantic.MeaningFacets
import io.github.kdroidfilter.seforimapp.features.search.semantic.SessionViews
import io.github.kdroidfilter.seforimapp.features.search.semantic.otherTabCategories
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.InstalledPack
import io.github.kdroidfilter.seforimapp.features.search.semantic.plusBooks
import io.github.kdroidfilter.seforimapp.framework.database.LibraryLocation
import io.github.kdroidfilter.seforimapp.framework.desktop.DesktopManager
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimapp.framework.search.CommonSource
import io.github.kdroidfilter.seforimapp.framework.search.CommonSourcesReader
import io.github.kdroidfilter.seforimapp.framework.search.LuceneLookupSearchService
import io.github.kdroidfilter.seforimapp.framework.session.SearchPersistedState
import io.github.kdroidfilter.seforimapp.framework.session.TabPersistedStateStore
import io.github.kdroidfilter.seforimapp.logger.warnln
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.models.SearchResult
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimlibrary.search.LineHit
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SearchFacets
import io.github.kdroidfilter.seforimlibrary.search.SearchPage
import io.github.kdroidfilter.seforimlibrary.search.SearchSession
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.scope_base_books_label
import java.util.UUID
import kotlin.collections.ArrayDeque

private const val LAZY_PAGE_SIZE = 25

// No book has it: a filter on it finds nothing
private const val NO_BOOK_ID = -1L

// Pardes: the time the visible results take to follow a filtered search done, before its overlay goes
private const val FILTER_SETTLE_MS = 150L

@Stable
data class SearchUiState(
    val query: String = "",
    // The query the current results were actually searched with (frozen at search time). Used for
    // the embedding highlight, so typing in the field WITHOUT pressing Enter never re-highlights.
    val executedQuery: String = "",
    // The bar's text as typed, kept apart from the searched query so a restore searches what was shown
    val draftQuery: String = "",
    val globalExtended: Boolean = false,
    // The results in the library's order, every one of a book's shown, not by relevance
    val catalogOrder: Boolean = false,
    // In that order: how many lines found by meaning alone, less close, the list leaves out
    val fartherLines: Int = 0,
    // Pardes: how the text is searched (request 54 of stage 3)
    val searchMode: SearchMode = SearchMode.HYBRID,
    val baseBooksHadNoResults: Boolean = false,
    val isLoading: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val scopeBook: Book? = null,
    val scopeTocId: Long? = null,
    // The category, or the books and categories, searched in whole (CategoryHit.label, titles), null in any other scope
    val scopeLabel: String? = null,
    // Searched in a category holding base books and others: whether in its base books alone (the texts without their
    // commentaries); null in any other scope
    val scopeBaseBooksOnly: Boolean? = null,
    // Scroll/anchor persistence
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val anchorId: Long = -1L,
    val anchorIndex: Int = 0,
    val scrollToAnchorTimestamp: Long = 0L,
    val textSize: Float = AppSettings.DEFAULT_TEXT_SIZE,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Long? = null,
    // Pardes: how many searches ran in the tab, not counting their filters: each one's results take the keys (request 103
    // of stage 3)
    val searchRuns: Int = 0,
)

@AssistedInject
class SearchResultViewModel(
    @Assisted savedStateHandle: SavedStateHandle,
    private val persistedStore: TabPersistedStateStore,
    private val repository: SeforimRepository,
    engine: SearchEngine,
    private val titleUpdateManager: TabTitleUpdateManager,
    private val desktopManager: DesktopManager,
    private val historyStore: HistoryStore,
    private val feedbackStore: SearchFeedbackStore,
    private val appSettings: AppSettings,
    lookup: LuceneLookupSearchService,
    private val libraryCategories: LibraryCategories,
    // Pardes: the line of common sources above the results (docs/COMMON_SOURCES_PLAN.md)
    private val commonSources: CommonSourcesReader,
) : ViewModel() {
    @AssistedFactory
    @ViewModelAssistedFactoryKey(SearchResultViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): SearchResultViewModel = create(extras.createSavedStateHandle())

        fun create(savedStateHandle: SavedStateHandle): SearchResultViewModel
    }

    internal val tabId: String = savedStateHandle.get<String>(StateKeys.TAB_ID) ?: ""

    private fun persistedSearchState(): SearchPersistedState = persistedStore.get(tabId)?.search ?: SearchPersistedState()

    // Pardes: the search by meaning installed, which hybrid needs (request 54 of stage 3)
    private val meaningInstalled by lazy { InstalledPack.read(LibraryLocation.currentDir(appSettings)) is InstalledPack.InUse }

    // Pardes: the tab's search mode, else the one a new search takes (request 54 of stage 3)
    private fun searchMode(): SearchMode = persistedSearchState().searchMode ?: appSettings.defaultSearchMode(meaningInstalled)

    // The engine, in the tab's search mode, its sessions in the library's order while the tab asks for it
    private val lucene: SearchEngine =
        CatalogOrderEngine(SearchModeEngine(engine, ::searchMode), libraryCategories::bookOrder) { persistedSearchState().catalogOrder }

    private fun updatePersistedSearch(transform: (SearchPersistedState) -> SearchPersistedState) {
        persistedStore.update(tabId) { current ->
            val next = transform(current.search ?: SearchPersistedState())
            current.copy(search = next)
        }
    }

    private fun seedNavigationScope(savedStateHandle: SavedStateHandle) {
        val scope =
            savedStateHandle
                .get<String>(StateKeys.SEARCH_SCOPE)
                ?.let { runCatching { Json.decodeFromString<SearchScope>(it) }.getOrNull() }
                ?: SearchScope.Global
        val globalExtended = savedStateHandle.get<Boolean>(StateKeys.SEARCH_GLOBAL_EXTENDED) ?: false
        if (scope == SearchScope.Global && !globalExtended) return
        updatePersistedSearch { it.withScope(scope).copy(globalExtended = globalExtended) }
    }

    /** The name of the TOC entry or book the search is scoped to, shown in its history entry. */
    private suspend fun scopeLabel(scope: SearchScope): String? =
        runSuspendCatching {
            when (scope) {
                SearchScope.Global -> null
                is SearchScope.Category ->
                    // A category of the library by its title; the commentaries on a book of one time have their label alone
                    repository.getCategory(scope.categoryId)?.title?.let { if (scope.baseBooksOnly) baseBooksLabel(it) else it }
                        ?: categoryLabel(scope.categoryId)
                is SearchScope.Multi -> multiScopeLabel(scope.bookIds, scope.categoryIds, scope.baseOnlyCategoryIds)
                is SearchScope.Book -> repository.getBookCore(scope.bookId)?.title
                is SearchScope.Author -> authorScope(scope.authorId)?.name?.let(AuthorNames::display)
                is SearchScope.Toc ->
                    listOfNotNull(repository.getBookCore(scope.bookId)?.title, repository.getTocEntry(scope.tocId)?.text)
                        .joinToString(", ")
                        .ifBlank { null }
            }
        }.getOrNull()

    private val getBreadcrumbPieces = GetBreadcrumbPiecesUseCase(repository)
    private val buildSearchTreeUseCase = BuildSearchTreeUseCase(repository, libraryCategories::books)
    private val resultsIndexingUseCase = ResultsIndexingUseCase()
    private val categoryNavigationUseCase = CategoryNavigationUseCase(repository)
    private val searchTocUseCase = SearchTocUseCase(repository)
    private val searchStatePersistenceUseCase = SearchStatePersistenceUseCase()
    private val executeSearchUseCase = ExecuteSearchUseCase()

    // MVI events for SearchResultViewModel
    sealed class SearchResultEvents {
        data class SetCategoryChecked(
            val categoryId: Long,
            val checked: Boolean,
        ) : SearchResultEvents()

        data class SetBookChecked(
            val bookId: Long,
            val checked: Boolean,
        ) : SearchResultEvents()

        data class SetTocChecked(
            val tocId: Long,
            val checked: Boolean,
        ) : SearchResultEvents()

        data class EnsureScopeBookForToc(
            val bookId: Long,
        ) : SearchResultEvents()

        data object ClearScopeBookIfNoneChecked : SearchResultEvents()

        data class FilterByTocId(
            val tocId: Long,
        ) : SearchResultEvents()

        data class FilterByBookId(
            val bookId: Long,
        ) : SearchResultEvents()

        data class SetQuery(
            val query: String,
        ) : SearchResultEvents()

        data object ExecuteSearch : SearchResultEvents()

        data object CancelSearch : SearchResultEvents()

        data class OnScroll(
            val anchorId: Long,
            val anchorIndex: Int,
            val index: Int,
            val offset: Int,
        ) : SearchResultEvents()

        data class OpenResult(
            val result: SearchResult,
            val openInNewTab: Boolean,
        ) : SearchResultEvents()

        data class RequestBreadcrumb(
            val result: SearchResult,
        ) : SearchResultEvents()

        // Hint from UI about visibility, to gate heavy computations (e.g., search tree)
        data class SetUiVisible(
            val visible: Boolean,
        ) : SearchResultEvents()

        // Toggle global search scope (base-only vs extended)
        data class SetGlobalExtended(
            val extended: Boolean,
        ) : SearchResultEvents()

        // In a category's search, its base books alone (the texts without their commentaries) or all its books
        data class SetScopeBaseBooksOnly(
            val baseBooksOnly: Boolean,
        ) : SearchResultEvents()

        // The results in the library's order, or by relevance
        data class SetCatalogOrder(
            val catalogOrder: Boolean,
        ) : SearchResultEvents()

        // Pardes: the text searched exact, general or hybrid (request 54 of stage 3)
        data class SetSearchMode(
            val mode: SearchMode,
        ) : SearchResultEvents()

        // Pardes: feedback mode, a grade given to a result (again: taken back)
        data class Grade(
            val result: SearchResult,
            val grade: FeedbackGrade,
        ) : SearchResultEvents()
    }

    fun onEvent(event: SearchResultEvents) {
        when (event) {
            // Pardes: a check in the tree of books marks as a tab picked does (request 97 of stage 3)
            is SearchResultEvents.SetCategoryChecked -> {
                mark { shape, marks -> marks.category(event.categoryId, event.checked, shape) }
            }

            is SearchResultEvents.SetBookChecked -> {
                mark { shape, marks -> marks.book(event.bookId, event.checked, shape) }
            }

            is SearchResultEvents.SetTocChecked -> {
                setTocChecked(event.tocId, event.checked)
            }

            is SearchResultEvents.EnsureScopeBookForToc -> {
                ensureScopeBookForToc(event.bookId)
            }

            is SearchResultEvents.ClearScopeBookIfNoneChecked -> {
                clearScopeBookIfNoBookCheckboxSelected()
            }

            is SearchResultEvents.FilterByTocId -> {
                filterByTocId(event.tocId)
            }

            is SearchResultEvents.FilterByBookId -> {
                filterByBookId(event.bookId)
            }

            is SearchResultEvents.SetQuery -> {
                setQuery(event.query)
            }

            is SearchResultEvents.ExecuteSearch -> {
                executeSearch()
            }

            is SearchResultEvents.CancelSearch -> {
                cancelSearch()
            }

            is SearchResultEvents.OnScroll -> {
                onScroll(event.anchorId, event.anchorIndex, event.index, event.offset)
            }

            is SearchResultEvents.OpenResult -> {
                openResult(event.result, event.openInNewTab)
            }

            is SearchResultEvents.RequestBreadcrumb -> {
                viewModelScope.launch {
                    val pieces = runSuspendCatching { getBreadcrumbPiecesFor(event.result) }.getOrDefault(emptyList())
                    if (pieces.isNotEmpty()) {
                        val next = (_breadcrumbs.value + (event.result.lineId to pieces)).toImmutableMap()
                        _breadcrumbs.value = next
                        updatePersistedSearch { it.copy(breadcrumbs = next) }
                    }
                }
            }

            is SearchResultEvents.SetUiVisible -> {
                _uiVisible.value = event.visible
            }

            is SearchResultEvents.SetGlobalExtended -> {
                _uiState.value = _uiState.value.copy(globalExtended = event.extended)
                updatePersistedSearch { it.copy(globalExtended = event.extended) }
            }

            is SearchResultEvents.SetScopeBaseBooksOnly -> setScopeBaseBooksOnly(event.baseBooksOnly)

            is SearchResultEvents.SetCatalogOrder -> {
                _uiState.value = _uiState.value.copy(catalogOrder = event.catalogOrder)
                updatePersistedSearch { it.copy(catalogOrder = event.catalogOrder) }
                executeSearch()
            }

            // Pardes: the tab's mode (request 54 of stage 3)
            is SearchResultEvents.SetSearchMode -> {
                _uiState.value = _uiState.value.copy(searchMode = event.mode)
                updatePersistedSearch { it.copy(searchMode = event.mode) }
                executeSearch()
            }

            is SearchResultEvents.Grade -> grade(event.result, event.grade)
        }
    }

    private companion object {
        private const val DEFAULT_NEAR = 5
    }

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()
    private var currentJob: Job? = null

    // Lazy loading: keep session open for on-demand pagination
    private var currentSession: SearchSession? = null

    // The session of the search shown, when its list can be shown in part (SessionViews): the category tabs filter it
    private var listed: SessionViews? = null
    private var currentTocAllowedLineIds: Set<Long> = emptySet()
    private var currentSearchQuery: String = ""
    private val lazyLoadMutex = Mutex()

    // Data structures for results tree
    data class SearchTreeBook(
        val book: Book,
        val count: Int,
    )

    data class SearchTreeCategory(
        val category: Category,
        val count: Int,
        val children: List<SearchTreeCategory>,
        val books: List<SearchTreeBook>,
    )

    data class CategoryAgg(
        val categoryCounts: Map<Long, Int>,
        val bookCounts: Map<Long, Int>,
        val booksForCategory: Map<Long, List<Book>>,
    )

    // Aggregates accumulators used to update flows incrementally per fetched page
    private val categoryCountsAcc: MutableMap<Long, Int> = mutableMapOf()
    private val bookCountsAcc: MutableMap<Long, Int> = mutableMapOf()
    private val booksForCategoryAcc: MutableMap<Long, MutableSet<Book>> = mutableMapOf()
    private val tocCountsAcc: MutableMap<Long, Int> = mutableMapOf()
    private val countsMutex = Mutex()

    private val _categoryAgg = MutableStateFlow(CategoryAgg(emptyMap(), emptyMap(), emptyMap()))
    private val _tocCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val _breadcrumbs = MutableStateFlow<ImmutableMap<Long, List<String>>>(persistentMapOf())

    // Flag to indicate facets have been computed, so tree doesn't need to be rebuilt from results
    private var facetsComputed = false
    val breadcrumbsFlow: StateFlow<ImmutableMap<Long, List<String>>> = _breadcrumbs.asStateFlow()

    // Whether the Search UI is currently visible/active. Used to gate heavy flows at startup.
    private val _uiVisible = MutableStateFlow(false)

    // Pardes: feedback mode (Settings), the grades given to the results shown, which feedbackStore keeps
    private val _feedback = MutableStateFlow<ImmutableMap<Long, FeedbackGrade>>(persistentMapOf())
    val feedbackFlow: StateFlow<ImmutableMap<Long, FeedbackGrade>> = _feedback.asStateFlow()
    private val feedbackWrites = Mutex()

    // The semantic model the search runs with, recorded with each grade: the pack beside the library, read once
    private val feedbackModel by lazy {
        (InstalledPack.read(LibraryLocation.currentDir(appSettings)) as? InstalledPack.InUse)?.model
    }

    init {
        // The grades of the search shown: read again when another search is shown, or when the mode is turned on
        viewModelScope.launch {
            combine(appSettings.searchFeedbackFlow, uiState) { on, state -> if (on) feedbackKey(state) else null }
                .distinctUntilChanged()
                .collectLatest { key ->
                    _feedback.value =
                        if (key == null) {
                            persistentMapOf()
                        } else {
                            runSuspendCatching { feedbackStore.grades(key) }.getOrDefault(emptyMap()).toImmutableMap()
                        }
                }
        }
    }

    /** The search the results shown are of, keyed as the history keys it; null before there are any. */
    private fun feedbackKey(state: SearchUiState): String? {
        val query = state.executedQuery.takeIf { it.isNotBlank() } ?: return null
        val persisted = persistedSearchState()
        return historyStore.searchKey(query, persisted.scope, persisted.globalExtended)
    }

    /** Gives [result] the [grade], or takes it back when it has it already: shown at once, saved in order. */
    private fun grade(
        result: SearchResult,
        grade: FeedbackGrade,
    ) {
        val state = _uiState.value
        val key = feedbackKey(state) ?: return
        val again = _feedback.value[result.lineId] == grade
        _feedback.value =
            (if (again) _feedback.value - result.lineId else _feedback.value + (result.lineId to grade)).toImmutableMap()
        val persisted = persistedSearchState()
        val rank = state.results.indexOfFirst { it.lineId == result.lineId }
        viewModelScope.launch {
            feedbackWrites.withLock {
                runSuspendCatching {
                    if (again) {
                        feedbackStore.clear(key, result.lineId)
                    } else {
                        feedbackStore.save(
                            SearchFeedback(
                                searchKey = key,
                                query = state.executedQuery,
                                lineId = result.lineId,
                                bookId = result.bookId,
                                grade = grade,
                                rank = rank,
                                scope = persisted.scope,
                                extended = persisted.globalExtended,
                                model = withContext(Dispatchers.IO) { feedbackModel },
                                gradedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }.onFailure { warnln { "[SearchResultViewModel] A grade was not saved: ${it.message}" } }
            }
        }
    }

    // Allowed sets computed only when scope changes (Debounce 300ms on scope)
    private val scopeBookIdFlow = uiState.map { it.scopeBook?.id }.distinctUntilChanged()
    private val scopeTocIdFlow = uiState.map { it.scopeTocId }.distinctUntilChanged()

    // Multi-select filters (checkboxes)
    private val _selectedCategoryIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _selectedBookIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _selectedTocIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedCategoryIdsFlow: StateFlow<Set<Long>> = _selectedCategoryIds.asStateFlow()
    val selectedBookIdsFlow: StateFlow<Set<Long>> = _selectedBookIds.asStateFlow()
    val selectedTocIdsFlow: StateFlow<Set<Long>> = _selectedTocIds.asStateFlow()

    // Derived unions for multi-select
    // Use conditional debounce: no delay when empty (to immediately clear filters)
    private val multiAllowedBooksFlow: StateFlow<Set<Long>> =
        _selectedCategoryIds
            .debounce { ids -> if (ids.isEmpty()) 0L else 100L }
            .mapLatest { ids ->
                if (ids.isEmpty()) {
                    emptySet()
                } else {
                    val acc = mutableSetOf<Long>()
                    for (id in ids) {
                        acc += collectBookIdsUnderCategory(id)
                    }
                    acc
                }
            }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // Visible results update immediately per page; filtering uses precomputed allowed sets when available
    private val baseScopeFlow: StateFlow<Triple<List<SearchResult>, Long?, Long?>> =
        combine(
            uiState.map { it.results },
            scopeBookIdFlow,
            scopeTocIdFlow,
        ) { results, bookId, tocId ->
            Triple(results, bookId, tocId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Triple(emptyList(), null, null))

    private val extraMultiFlow: StateFlow<Triple<Set<Long>, Set<Long>, Set<Long>>> =
        combine(selectedBookIdsFlow, multiAllowedBooksFlow, selectedTocIdsFlow) { selBooks, multiBooks, selectedTocs ->
            Triple(selBooks, multiBooks, selectedTocs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Triple(emptySet(), emptySet(), emptySet()))

    private val rawVisibleFlow: Flow<ImmutableList<SearchResult>> =
        combine(baseScopeFlow, extraMultiFlow) { base, extra -> Pair(base, extra) }
            .distinctUntilChanged()
            .mapLatest { (base, extra) ->
                withContext(Dispatchers.Default) {
                    val (results, bookId, tocId) = base
                    val selectedBooks = extra.first
                    val multiBooks = extra.second
                    val multiLines = extra.third
                    fastFilterVisibleResults(
                        results = results,
                        bookId = bookId,
                        tocActive = tocId != null,
                        selectedBooks = selectedBooks,
                        multiBooks = multiBooks,
                        selectedTocIds = multiLines,
                        scopeTocId = tocId,
                    ).toImmutableList()
                }
            }

    val visibleResultsFlow: StateFlow<ImmutableList<SearchResult>> =
        rawVisibleFlow
            .debounce { if (_uiState.value.isLoading) 0 else 50 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    // Emits true whenever a filter key changes (category/book/toc), and becomes false
    // after the next visibleResultsFlow emission reflecting that change.
    private val filterKeyBase: StateFlow<Pair<Long?, Long?>> =
        combine(scopeBookIdFlow, scopeTocIdFlow) { bookId, tocId -> bookId to tocId }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null to null)

    private val filterKeyExtra: StateFlow<Triple<Set<Long>, Set<Long>, Set<Long>>> =
        combine(selectedBookIdsFlow, selectedCategoryIdsFlow, selectedTocIdsFlow) { selBooks, selCats, selTocs ->
            Triple(selBooks, selCats, selTocs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Triple(emptySet(), emptySet(), emptySet()))

    private val filterKeyFlow =
        combine(filterKeyBase, filterKeyExtra) { base, extra ->
            Pair(base, extra)
        }.distinctUntilChanged()

    val isFilteringFlow: StateFlow<Boolean> =
        filterKeyFlow
            .drop(1) // ignore initial state on first subscription
            .flatMapLatest {
                // Show overlay until visible results emission changes either size or identity
                val initial = Pair(visibleResultsFlow.value.size, System.identityHashCode(visibleResultsFlow.value))
                flow {
                    emit(true)
                    val changed =
                        visibleResultsFlow
                            .map { Pair(it.size, System.identityHashCode(it)) }
                            .distinctUntilChanged()
                            .filter { it != initial }
                    // Pardes: or until the last filtered search started is done, its results as they were
                    val done = _filterDone.filter { it >= filterRuns }.onEach { delay(FILTER_SETTLE_MS) }
                    merge(changed, done).first()
                    emit(false)
                }
            }.distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Pardes: the filtered searches started ([executeFilteredSearch]) and the last one done, not cut short by the next.
    // A change of the marks that leaves the visible results as they were (a category checked that the search found
    // nothing in, the whole library being in the tree since request 97 of stage 3) kept the overlay on for good, waiting
    // for a change that never came (the reader's word: "למה זה מראה אין סופי?"). A change with no filtered search of its
    // own (the book of the contents pane, set as a book is checked) ends it once the visible results have followed
    private var filterRuns = 0L
    private val _filterDone = MutableStateFlow(0L)

    val tocCountsFlow: StateFlow<Map<Long, Int>> = _tocCounts.asStateFlow()

    private val _tocTree = MutableStateFlow<TocTree?>(null)
    val tocTreeFlow: StateFlow<TocTree?> = _tocTree.asStateFlow()
    private val bookDetailsLoader = BookDetailsLoader(repository)
    private val entityFinder = SearchEntityFinder(lookup, repository, bookDetailsLoader)

    /** The book or author the executed query names, for the panel beside the results; null mostly. */
    val entityFlow: StateFlow<SearchEntity?> =
        uiState
            .map { it.executedQuery.trim() }
            .distinctUntilChanged()
            .mapLatest { q -> if (q.isEmpty()) null else runSuspendCatching { entityFinder.find(q) }.getOrNull() }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Pardes: the sources the first results link to, for the area beside them (docs/COMMON_SOURCES_PLAN.md), in every
     * search, as the user asked on 2026-11-27: read from the first page of the results shown, a tab or the books picked
     * too, in the visible tab only; in the library's order, those read by relevance for the same search and filters, else
     * the library's first page. Lines of any book, in a search of the base books too (the user's word of the same day).
     */
    val commonSourcesFlow: StateFlow<ImmutableList<CommonSource>> =
        _uiVisible
            .flatMapLatest { visible ->
                if (!visible) {
                    emptyFlow()
                } else {
                    combine(uiState, visibleResultsFlow, filterKeyExtra) { s, shown, filters ->
                        val page = shown.take(CommonSources.PAGE).map { it.lineId to it.bookId }
                        val search = SourcesSearch(s.executedQuery, searchScope, s.globalExtended, s.searchMode, filters)
                        SourcesPage(page, s.catalogOrder, search)
                    }
                }
            }.distinctUntilChanged()
            .mapLatest(::readSources)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    // Pardes: the sources last read by relevance, and their search, which its library's order keeps
    private var relevanceSources: Pair<SourcesSearch, ImmutableList<CommonSource>>? = null

    private suspend fun readSources(page: SourcesPage): ImmutableList<CommonSource> {
        relevanceSources?.takeIf { page.catalogOrder && it.first == page.search }?.let { return it.second }
        if (page.lines.isEmpty()) return persistentListOf()
        val read = runSuspendCatching { commonSources.line(page.lines) }.getOrDefault(emptyList()).toImmutableList()
        if (!page.catalogOrder) relevanceSources = page.search to read
        return read
    }

    /**
     * The lines around a result, by length rather than count: short lines (a verse, a heading) come
     * many, long paragraphs few, about [CONTEXT_CHARS] characters on each side, one line at least.
     */
    private suspend fun passageContext(hit: SearchResult): List<Line> {
        val window =
            repository.getLines(
                hit.bookId,
                (hit.lineIndex - CONTEXT_MAX_LINES).coerceAtLeast(0),
                hit.lineIndex + CONTEXT_MAX_LINES,
            )
        val at = window.indexOfFirst { it.id == hit.lineId }
        if (at < 0) return window

        fun side(lines: List<Line>): List<Line> {
            var chars = 0
            return lines.takeWhile { line ->
                val keep = chars == 0 || chars < CONTEXT_CHARS
                chars += line.content.replace(HTML_TAG, "").length
                keep
            }
        }
        val before = side(window.subList(0, at).asReversed()).asReversed()
        val after = side(window.subList(at + 1, window.size))
        return before + window[at] + after
    }

    /** Opens a book at a line (one of its parts, from the panel), in a new tab. */
    fun openBookAt(
        bookId: Long,
        lineId: Long,
    ) {
        desktopManager.tabsViewModelFor(tabId)?.openTab(
            TabsDestination.BookContent(bookId = bookId, tabId = UUID.randomUUID().toString(), lineId = lineId),
        )
    }

    /** Opens an author's page from the panel, in a new tab. */
    fun openAuthor(authorId: Long) {
        desktopManager.tabsViewModelFor(tabId)?.openTab(TabsDestination.Author(tabId = UUID.randomUUID().toString(), authorId = authorId))
    }

    private val _searchTree = MutableStateFlow<ImmutableList<SearchTreeCategory>>(persistentListOf())
    val searchTreeFlow: StateFlow<ImmutableList<SearchTreeCategory>> = _searchTree.asStateFlow()

    /**
     * Pardes: the tree the results' pane shows, the whole library with what the search found in each category and book
     * ([libraryTree]); the results' own tree where the library has no catalog (request 97 of stage 3).
     */
    val libraryTreeFlow: StateFlow<ImmutableList<SearchTreeCategory>> =
        _searchTree
            .mapLatest { found ->
                val roots = runSuspendCatching { libraryCategories.shape() }.getOrNull()?.roots ?: return@mapLatest found
                withContext(Dispatchers.Default) { libraryTree(roots, found).toImmutableList() }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    // Bumped by each new search (not by its filters), with the tree cleared: the tabs restart from it
    private val searchGeneration = MutableStateFlow(0)

    private fun newSearchGeneration() {
        _searchTree.value = persistentListOf()
        _otherTabCategories.value = persistentListOf()
        // Pardes: the results take the keys, from the first one marked again (request 103 of stage 3)
        selectedLineId.value = null
        previewedLine.value = null
        _uiState.value = _uiState.value.copy(searchRuns = _uiState.value.searchRuns + 1)
        searchGeneration.value++
    }

    // The library's other top categories, tabs after those of the results when the search runs by meaning
    // ([showOtherCategories]); no results counted in them
    private val _otherTabCategories = MutableStateFlow<ImmutableList<SearchTreeCategory>>(persistentListOf())

    /**
     * The category tabs: the widest tree seen for the current search (a category or a book filter
     * narrows the tree to what it keeps, the tabs stay), then the library's other top categories when it
     * runs by meaning.
     */
    val tabCategoriesFlow: StateFlow<ImmutableList<SearchTreeCategory>> =
        combine(
            combine(searchGeneration, searchTreeFlow) { generation, tree -> generation to tree }
                .scan(null as Pair<Int, ImmutableList<SearchTreeCategory>>?) { widest, (generation, tree) ->
                    if (widest == null || widest.first != generation || tree.size >= widest.second.size) generation to tree else widest
                }.map { it?.second ?: persistentListOf() },
            _otherTabCategories,
        ) { tree, others ->
            val shown = tree.mapTo(HashSet()) { it.category.id }
            (tree + others.filter { it.category.id !in shown }).toImmutableList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    // The result picked in the list; the first one until one is
    private val selectedLineId = MutableStateFlow<Long?>(null)

    /** Shows a result in the preview beside the list. */
    fun selectResult(lineId: Long) {
        selectedLineId.value = lineId
        previewedLine.value = null
    }

    // Pardes: a line that is no result shown in the preview in place of one (a source of the area beside the results,
    // SearchArea.kt), with the query it was shown for, until a result is selected or another search runs
    private val previewedLine = MutableStateFlow<Pair<String, SearchResult>?>(null)

    /** Pardes: shows [hit], a line that is no result, in the preview beside the list, until a result is selected. */
    fun previewLine(hit: SearchResult) {
        previewedLine.value = uiState.value.executedQuery to hit
    }

    /** The selected result, read in place: its lines around it and its book's details, loaded together. */
    data class PassagePreview(
        val hit: SearchResult,
        val lines: List<Line>,
        val book: SearchEntity.BookEntity?,
    )

    private suspend fun bookDetails(bookId: Long): SearchEntity.BookEntity? = bookDetailsLoader.load(bookId)

    val previewFlow: StateFlow<PassagePreview?> =
        combine(visibleResultsFlow, selectedLineId, previewedLine, uiState) { results, id, line, state ->
            line?.takeIf { it.first == state.executedQuery }?.second ?: results.firstOrNull { it.lineId == id } ?: results.firstOrNull()
        }.distinctUntilChangedBy { it?.lineId }
            .mapLatest { hit ->
                hit?.let {
                    PassagePreview(
                        hit = it,
                        // Pardes: with the links the reader adds to the lines (request 114 of stage 3)
                        lines = runSuspendCatching { repository.linkedLines(it.bookId, passageContext(it)) }.getOrDefault(emptyList()),
                        book = bookDetails(it.bookId),
                    )
                }
            }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Exact per-book hit counts from Lucene facets, used by the grouped result cards
    // to show "(N results)" without loading every page.
    val bookFacetCountsFlow: StateFlow<Map<Long, Int>> =
        _categoryAgg
            .map { it.bookCounts }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        // Compute search tree when visible and results change; emits into _searchTree
        // Skip if facets have been computed (tree is built from facets directly)
        viewModelScope.launch {
            _uiVisible
                .flatMapLatest { visible ->
                    if (!visible) {
                        // Don't clear tree when tab becomes invisible - just stop emitting
                        emptyFlow()
                    } else {
                        uiState
                            .map { it.results }
                            .debounce(100)
                            .mapLatest {
                                // Skip rebuild if facets are computed (tree already built)
                                if (facetsComputed) {
                                    _searchTree.value
                                } else {
                                    buildSearchResultTree()
                                }
                            }.flowOn(Dispatchers.Default)
                    }
                }.collect { tree ->
                    // A tree built from the first results while the facets' tree came in must not replace it
                    if (!facetsComputed) _searchTree.value = tree.toImmutableList()
                }
        }
    }

    private var currentTocBookId: Long? = null

    // --- Fast filtering index helpers (delegated to ResultsIndexingUseCase) ---

    private suspend fun fastFilterVisibleResults(
        results: List<SearchResult>,
        bookId: Long?,
        tocActive: Boolean,
        selectedBooks: Set<Long>,
        multiBooks: Set<Long>,
        selectedTocIds: Set<Long>,
        scopeTocId: Long?,
    ): List<SearchResult> {
        if (results.isEmpty()) return emptyList()
        if (!tocActive &&
            bookId == null &&
            selectedBooks.isEmpty() &&
            multiBooks.isEmpty() &&
            selectedTocIds.isEmpty()
        ) {
            return results
        }
        val index = resultsIndexingUseCase.ensureIndex(results)

        // Union semantics across active filters (categories/books/TOC/selected lines)
        val toMerge = ArrayList<IntArray>(6)
        if (selectedTocIds.isNotEmpty()) {
            val tocArrays = mutableListOf<IntArray>()
            for (tocId in selectedTocIds) {
                val bid = tocBookCache.getOrPut(tocId) { runSuspendCatching { repository.getTocEntry(tocId)?.bookId }.getOrNull() ?: -1L }
                if (bid > 0) {
                    val arr = indicesForTocSubtree(tocId, bid, index)
                    if (arr.isNotEmpty()) tocArrays.add(arr)
                }
            }
            if (tocArrays.isNotEmpty()) {
                val merged = resultsIndexingUseCase.mergeSortedIndicesParallel(tocArrays)
                if (merged.isNotEmpty()) toMerge.add(merged)
            }
        }
        if (selectedBooks.isNotEmpty()) {
            val arr = resultsIndexingUseCase.mergeSortedIndicesParallel(selectedBooks.mapNotNull { index.bookToIndices[it] })
            if (arr.isNotEmpty()) toMerge.add(arr)
        }
        if (multiBooks.isNotEmpty()) {
            val arr = resultsIndexingUseCase.mergeSortedIndicesParallel(multiBooks.mapNotNull { index.bookToIndices[it] })
            if (arr.isNotEmpty()) toMerge.add(arr)
        }
        if (tocActive && scopeTocId != null) {
            val bid =
                bookId
                    ?: tocBookCache.getOrPut(scopeTocId) {
                        runSuspendCatching { repository.getTocEntry(scopeTocId)?.bookId }.getOrNull()
                            ?: -1L
                    }
            if (bid > 0) {
                val arr = indicesForTocSubtree(scopeTocId, bid, index)
                if (arr.isNotEmpty()) toMerge.add(arr)
            }
        }
        if (bookId != null) {
            index.bookToIndices[bookId]?.let { if (it.isNotEmpty()) toMerge.add(it) }
        }
        if (toMerge.isNotEmpty()) {
            val merged = resultsIndexingUseCase.mergeSortedIndicesParallel(toMerge)
            return resultsIndexingUseCase.extractResultsAtIndices(results, merged)
        }
        return results
    }

    private suspend fun indicesForTocSubtree(
        tocId: Long,
        bookId: Long,
        index: ResultsIndex,
    ): IntArray {
        val tocIndex = ensureTocLineIndex(bookId)
        val lineIds = tocIndex.subtreeLineIds(tocId)
        return resultsIndexingUseCase.indicesForTocSubtree(tocId, lineIds, index)
    }

    // Bulk caches for TOC counting within a scoped book
    private var cachedCountsBookId: Long? = null
    private var lineIdToTocId: Map<Long, Long> = emptyMap()
    private var tocParentById: Map<Long, Long?> = emptyMap()
    private val tocBookCache: MutableMap<Long, Long> = mutableMapOf()

    /** The name of an author and the ids of their books (the bar lists the same, SearchHomeViewModel.showAuthorBooks). */
    private class AuthorScope(
        val id: Long,
        val name: String,
        val bookIds: List<Long>,
    )

    // The author last searched in, loaded once for the search label and its books
    private var authorScopeCache: AuthorScope? = null
    private val authorScopeMutex = Mutex()

    private suspend fun authorScope(authorId: Long): AuthorScope? =
        authorScopeMutex.withLock {
            authorScopeCache?.takeIf { it.id == authorId }?.let { return@withLock it }
            runSuspendCatching { repository.getAuthorDetails(authorId) }
                .getOrNull()
                ?.let { author -> AuthorScope(author.id, author.name, author.books.map { it.id }) }
                ?.also { authorScopeCache = it }
        }

    /**
     * Shows where [state] searches, when it is a category or several books and categories, as the status line says,
     * with the choice between base books alone and all books where a category searched holds both.
     */
    private suspend fun showScopeLabel(state: SearchPersistedState) {
        val scope = state.wideScope
        val label =
            when (scope) {
                is SearchScope.Category -> categoryLabel(scope.categoryId, scope.baseBooksOnly)
                is SearchScope.Multi -> multiScopeLabel(scope.bookIds, scope.categoryIds, scope.baseOnlyCategoryIds)
                else -> null
            }
        val choosable = scopeCategoryIds(scope).filter { hasBaseBooksAndOthers(it) }
        val baseOnly = choosable.takeIf { it.isNotEmpty() }?.all { it in baseOnlyCategoryIds(scope) }
        _uiState.value = _uiState.value.copy(scopeLabel = label, scopeBaseBooksOnly = baseOnly)
    }

    // The categories [scope] searches, and those of them in their base books alone
    private fun scopeCategoryIds(scope: SearchScope): List<Long> =
        when (scope) {
            is SearchScope.Category -> listOf(scope.categoryId)
            is SearchScope.Multi -> scope.categoryIds
            else -> emptyList()
        }

    private fun baseOnlyCategoryIds(scope: SearchScope): List<Long> =
        when (scope) {
            is SearchScope.Category -> if (scope.baseBooksOnly) listOf(scope.categoryId) else emptyList()
            is SearchScope.Multi -> scope.baseOnlyCategoryIds
            else -> emptyList()
        }

    private suspend fun hasBaseBooksAndOthers(categoryId: Long): Boolean =
        runSuspendCatching { libraryCategories.hasBaseBooksAndOthers(categoryId) }.getOrDefault(false)

    // A category's name as the bar's chip has it (CategoryHit.label), marked when in its base books alone
    private suspend fun categoryLabel(
        categoryId: Long,
        baseBooksOnly: Boolean = false,
    ): String? {
        val label =
            runSuspendCatching { libraryCategories.hit(categoryId)?.label }.getOrNull()
                ?: runSuspendCatching { categoryNavigationUseCase.buildCategoryPath(categoryId) }
                    .getOrDefault(emptyList())
                    .takeIf { it.isNotEmpty() }
                    ?.let { path -> CategoryHit(categoryId, path.map { it.title }).label }
        return label?.let { if (baseBooksOnly) baseBooksLabel(it) else it }
    }

    // [label] marked as searched in its base books alone (`תלמוד (ספרי יסוד)`)
    private suspend fun baseBooksLabel(label: String): String = getString(Res.string.scope_base_books_label, label)

    // Books' titles and categories' names, as the bar's chips (`ברכות, שבת, רש״י › תורה`)
    private suspend fun multiScopeLabel(
        bookIds: List<Long>,
        categoryIds: List<Long>,
        baseOnlyCategoryIds: List<Long>,
    ): String? {
        val books = bookIds.mapNotNull { runSuspendCatching { repository.getBookCore(it)?.title }.getOrNull() }
        val categories = categoryIds.mapNotNull { categoryLabel(it, it in baseOnlyCategoryIds) }
        return (books + categories).joinToString(", ").ifBlank { null }
    }

    /**
     * Searches the category, or the categories, of this search again in their base books alone (each one that holds
     * others too), or in all their books: the status line's choice. The bar's chips follow ([scopeChanges]).
     */
    private fun setScopeBaseBooksOnly(baseBooksOnly: Boolean) {
        viewModelScope.launch {
            val state = persistedSearchState()
            val scope =
                when (val wide = state.wideScope) {
                    is SearchScope.Category -> wide.copy(baseBooksOnly = baseBooksOnly && hasBaseBooksAndOthers(wide.categoryId))
                    is SearchScope.Multi ->
                        wide.copy(
                            baseOnlyCategoryIds = if (baseBooksOnly) wide.categoryIds.filter { hasBaseBooksAndOthers(it) } else emptyList(),
                        )
                    else -> return@launch
                }
            val query = state.query.ifBlank { _uiState.value.query }
            if (query.isBlank()) return@launch
            _scopeChanges.tryEmit(scope)
            searchFromBar(query, scope)
        }
    }

    private val _scopeChanges = MutableSharedFlow<SearchScope>(extraBufferCapacity = 1)

    /**
     * The scopes this search moves to by itself (the status line's choice of books) and the tabs picked above its
     * results ([SearchScope.Global] when none is any longer), for its bar to show.
     */
    val scopeChanges: SharedFlow<SearchScope> = _scopeChanges.asSharedFlow()

    /**
     * The books searched when the search is scoped to an author, a category, or several books and categories, null
     * for any other scope. A scope without books searches none: a book id no book has (an empty filter would search
     * everywhere).
     */
    private suspend fun scopeBookIds(): List<Long>? {
        val state = persistedSearchState()
        state.fetchAuthorId.takeIf { it > 0 }?.let { authorId ->
            return authorScope(authorId)?.bookIds.orEmpty().ifEmpty { listOf(NO_BOOK_ID) }
        }

        // A category's books, or its base books alone (the texts without their commentaries)
        suspend fun underCategory(id: Long): List<Long> =
            runSuspendCatching { libraryCategories.bookIds(id, baseBooksOnly = id in state.fetchBaseOnlyCategoryIds) }
                .getOrDefault(emptyList())
        if (state.fetchBookIds.isNotEmpty() || state.fetchCategoryIds.isNotEmpty()) {
            val underCategories = state.fetchCategoryIds.flatMap { underCategory(it) }
            return (state.fetchBookIds + underCategories).distinct().ifEmpty { listOf(NO_BOOK_ID) }
        }
        val categoryId = state.fetchCategoryId.takeIf { it > 0 } ?: return null
        return underCategory(categoryId).ifEmpty { listOf(NO_BOOK_ID) }
    }

    init {
        val navQuery = savedStateHandle.get<String>("searchQuery") ?: ""
        // A fresh tab opened with a scope (a search reopened from history) runs in that scope. Pardes: its categories
        // marked, as a search from the bar's
        if (persistedSearchState().query.isBlank()) {
            seedNavigationScope(savedStateHandle)
            markScope(persistedSearchState().wideScope)
        }
        val persisted = persistedSearchState()
        val initialQuery = persisted.query.takeIf { it.isNotBlank() } ?: navQuery

        if (initialQuery.isNotBlank() && persisted.query != initialQuery) {
            updatePersistedSearch { it.copy(query = initialQuery) }
        }

        _selectedCategoryIds.value = persisted.selectedCategoryIds
        _selectedBookIds.value = persisted.selectedBookIds
        _selectedTocIds.value = persisted.selectedTocIds
        // A restored tab shows its results at once: where they were searched, for the status line, too
        if (persisted.wideScope != SearchScope.Global) viewModelScope.launch { showScopeLabel(persisted) }
        _breadcrumbs.value = persisted.breadcrumbs.toImmutableMap()

        _uiState.value =
            _uiState.value.copy(
                query = initialQuery,
                draftQuery = persisted.draftQuery.ifBlank { initialQuery },
                globalExtended = persisted.globalExtended,
                catalogOrder = persisted.catalogOrder,
                fartherLines = persisted.fartherLines,
                searchMode = searchMode(),
                scrollIndex = persisted.scrollIndex,
                scrollOffset = persisted.scrollOffset,
                anchorId = persisted.anchorId,
                anchorIndex = persisted.anchorIndex,
                textSize = appSettings.getTextSize(),
                scopeTocId = persisted.filterTocId.takeIf { it > 0 },
            )

        val filterBookId = persisted.filterBookId.takeIf { it > 0 }
        val filterTocId = persisted.filterTocId.takeIf { it > 0 }

        // Restore scope book from either book filter or TOC filter.
        when {
            filterBookId != null -> {
                viewModelScope.launch {
                    val book = repository.getBookCore(filterBookId)
                    _uiState.value = _uiState.value.copy(scopeBook = book)
                }
            }

            filterTocId != null -> {
                viewModelScope.launch {
                    val toc = repository.getTocEntry(filterTocId)
                    val book = toc?.let { repository.getBookCore(it.bookId) }
                    _uiState.value = _uiState.value.copy(scopeBook = book)
                }
            }
        }

        // Update tab title to the query (TabsViewModel also handles initial title)
        if (initialQuery.isNotBlank()) {
            titleUpdateManager.updateTabTitle(tabId, initialQuery, TabType.SEARCH)
        }

        // Try to restore a full snapshot for this tab without redoing the search.
        val cached = persisted.snapshot
        if (cached != null) {
            // Adopt cached results and aggregates; keep filters and scroll from persisted state.
            _uiState.value =
                _uiState.value.copy(
                    results = cached.results,
                    executedQuery = initialQuery,
                    draftQuery = persisted.draftQuery.ifBlank { initialQuery },
                    isLoading = false,
                    hasMore = cached.hasMore,
                    progressCurrent = cached.results.size,
                    progressTotal = cached.totalHits.takeIf { it > 0 } ?: cached.results.size.toLong(),
                    // trigger scroll restoration once items are present
                    scrollToAnchorTimestamp = System.currentTimeMillis(),
                )
            // Re-open a Lucene session if there are more results to load
            if (cached.hasMore && initialQuery.isNotBlank()) {
                viewModelScope.launch(Dispatchers.Default) {
                    val q = initialQuery
                    val baseBookOnly = !_uiState.value.globalExtended
                    // Re-open session with same filters for lazy loading continuation
                    val fetchBookId = persisted.fetchBookId.takeIf { it > 0 } ?: persisted.filterBookId.takeIf { it > 0 }
                    val fetchTocId = persisted.fetchTocId.takeIf { it > 0 } ?: persisted.filterTocId.takeIf { it > 0 }
                    // Collect line IDs for TOC filter if applicable
                    val lineIds: Set<Long>? =
                        if (fetchTocId != null && fetchBookId != null) {
                            ensureTocCountingCaches(fetchBookId)
                            collectLineIdsForTocSubtree(fetchTocId, fetchBookId)
                        } else {
                            null
                        }
                    // Collect book IDs for checkbox selections
                    val allowedBooks: List<Long>? =
                        _selectedCategoryIds.value.takeIf { it.isNotEmpty() }?.let { ids ->
                            ids.flatMap { catId ->
                                runSuspendCatching { collectBookIdsUnderCategory(catId) }.getOrDefault(emptyList())
                            }
                        }
                    val scopeBooks = scopeBookIds()
                    val finalBookIds: List<Long>? =
                        when {
                            fetchBookId != null && fetchBookId > 0 -> listOf(fetchBookId)
                            !allowedBooks.isNullOrEmpty() && scopeBooks != null ->
                                allowedBooks.filter { it in scopeBooks }.ifEmpty { listOf(NO_BOOK_ID) }
                            !allowedBooks.isNullOrEmpty() -> allowedBooks
                            else -> scopeBooks
                        }
                    val session =
                        lucene.openSession(
                            query = q,
                            near = DEFAULT_NEAR,
                            bookFilter = null,
                            bookIds = finalBookIds,
                            lineIds = lineIds,
                            baseBookOnly = baseBookOnly && scopeBooks == null,
                        )
                    // Skip pages we already have and set up lazy loading state
                    if (session != null) {
                        val pagesToSkip = (cached.results.size + LAZY_PAGE_SIZE - 1) / LAZY_PAGE_SIZE
                        repeat(pagesToSkip) { session.nextPage(LAZY_PAGE_SIZE, snippets = false) }
                        lazyLoadMutex.withLock {
                            currentSession = session
                            currentTocAllowedLineIds = lineIds ?: emptySet()
                            currentSearchQuery = q
                        }
                    }
                }
            }
            // Immediately restore aggregates and toc counts so the tree and TOC show counts without delay
            _categoryAgg.value =
                CategoryAgg(
                    categoryCounts = cached.categoryAgg.categoryCounts,
                    bookCounts = cached.categoryAgg.bookCounts,
                    booksForCategory = cached.categoryAgg.booksForCategory,
                )
            _tocCounts.value = cached.tocCounts
            // Restore TOC tree if present
            cached.tocTree?.let { snap ->
                _tocTree.value = TocTree(snap.rootEntries.toImmutableList(), snap.children)
            }
            // Restore precomputed search tree if present to avoid recomputation on cold restore
            cached.searchTree?.let { snapList ->
                fun mapNode(n: SearchTabCache.SearchTreeCategorySnapshot): SearchTreeCategory =
                    SearchTreeCategory(
                        category = n.category,
                        count = n.count,
                        children = n.children.map { mapNode(it) },
                        books = n.books.map { SearchTreeBook(it.book, it.count) },
                    )
                _searchTree.value = snapList.map { mapNode(it) }.toImmutableList()
                // Mark facets as computed so the tree won't be rebuilt from partial results
                facetsComputed = true
            }
            // The other categories' tabs too, which the snapshot doesn't keep
            if (initialQuery.isNotBlank()) viewModelScope.launch { showOtherCategories(initialQuery, persisted) }
        } else if (initialQuery.isNotBlank()) {
            // Fresh VM with no snapshot – run the search
            executeSearch()
        }

        // Observe user text size setting and reflect into UI state
        viewModelScope.launch {
            appSettings.textSizeFlow.collect { size ->
                _uiState.value = _uiState.value.copy(textSize = size)
            }
        }

        viewModelScope.launch {
            // Observe all windows' tabs and cancel search if this tab gets closed everywhere
            desktopManager.tabExistsFlow(tabId).collect { exists ->
                if (!exists) {
                    // Tab was closed; stop work.
                    cancelSearch()
                }
            }
        }

        // Continuously save snapshot when results change (debounced) for cold boot restore
        viewModelScope.launch {
            uiState
                .map { it.results }
                .distinctUntilChanged()
                .debounce(500) // Wait 500ms after last change before saving
                .collect { results ->
                    if (results.isNotEmpty()) {
                        val snap = buildSnapshot(results)
                        updatePersistedSearch { it.copy(snapshot = snap, breadcrumbs = _breadcrumbs.value) }
                    }
                }
        }
    }

    // Caching continuation removed: searches are executed fresh.

    /** The bar's text as the user types it: shown back on restore, never searched by itself. */
    fun setDraft(text: String) {
        _uiState.value = _uiState.value.copy(draftQuery = text)
        updatePersistedSearch { it.copy(draftQuery = text) }
    }

    /**
     * The query to search next, persisted for this tab. Does not trigger a search by itself (callers
     * invoke [executeSearch]), nor touch the status or the tab title, which follow the executed search.
     */
    fun setQuery(query: String) {
        val q = query.trim()
        _uiState.value = _uiState.value.copy(query = q)
        updatePersistedSearch { it.copy(query = q) }
    }

    fun executeSearch() {
        val q = _uiState.value.query.trim()
        if (q.isBlank()) return
        dropBeforeBook()
        listed = null
        newSearchGeneration()
        // The tab is named after the search it shows (the draft stays: a restore re-running it keeps it)
        titleUpdateManager.updateTabTitle(tabId, q, TabType.SEARCH)
        // Record the executed search into the visit history (deduplicated by query and scope)
        val persisted = persistedSearchState()
        val scope = persisted.scope
        viewModelScope.launch {
            historyStore.recordSearchVisit(q, scope, persisted.globalExtended, scopeLabel(scope), System.currentTimeMillis())
        }
        // New search: clear any previous streaming job and reset scroll/anchor state
        currentJob?.cancel()
        _breadcrumbs.value = persistentMapOf()
        // Reset persisted scroll/anchor so restoration targets the top for fresh results. Pardes: the mode searched in
        // kept with the tab, a new one's taken from the home page's choice or the default (request 54 of stage 3)
        val mode = persistedSearchState().searchMode ?: appSettings.takeSearchMode(meaningInstalled)
        _uiState.value = _uiState.value.copy(searchMode = mode)
        updatePersistedSearch {
            it.copy(
                searchMode = mode,
                query = q,
                scrollIndex = 0,
                scrollOffset = 0,
                anchorId = -1L,
                anchorIndex = 0,
                snapshot = null,
                breadcrumbs = emptyMap(),
            )
        }
        _uiState.value =
            _uiState.value.copy(
                scrollIndex = 0,
                scrollOffset = 0,
                anchorId = -1L,
                anchorIndex = 0,
                scrollToAnchorTimestamp = System.currentTimeMillis(),
            )
        currentJob =
            viewModelScope.launch(Dispatchers.Default) {
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = true,
                        results = emptyList(),
                        hasMore = false,
                        progressCurrent = 0,
                        progressTotal = null,
                        baseBooksHadNoResults = false,
                    )
                // Reset facetsComputed flag for new search
                facetsComputed = false
                // Reset aggregates and counts for a clean run
                countsMutex.withLock {
                    categoryCountsAcc.clear()
                    bookCountsAcc.clear()
                    booksForCategoryAcc.clear()
                    tocCountsAcc.clear()
                    _categoryAgg.value = CategoryAgg(emptyMap(), emptyMap(), emptyMap())
                    _tocCounts.value = emptyMap()
                }
                try {
                    val persisted = persistedSearchState()
                    showScopeLabel(persisted)
                    val fetchBookId = persisted.fetchBookId.takeIf { it > 0 } ?: persisted.filterBookId.takeIf { it > 0 }
                    val fetchTocId = persisted.fetchTocId.takeIf { it > 0 } ?: persisted.filterTocId.takeIf { it > 0 }
                    // Apply persisted/initial global-extended flag to UI state so toolbar reflects it
                    val extended = persisted.globalExtended
                    if (_uiState.value.globalExtended != extended) {
                        _uiState.value = _uiState.value.copy(globalExtended = extended)
                    }

                    val persistedScopeBook =
                        when {
                            persisted.filterBookId > 0 -> repository.getBookCore(persisted.filterBookId)
                            else -> null
                        }
                    val resolvedScopeBook =
                        persistedScopeBook ?: fetchBookId?.let { runSuspendCatching { repository.getBookCore(it) }.getOrNull() }
                    _uiState.value =
                        _uiState.value.copy(scopeBook = resolvedScopeBook)
                    // Prepare TOC tree for the scoped book so the panel is ready without recomputation
                    resolvedScopeBook?.let { book ->
                        if (currentTocBookId != book.id) {
                            val tree = buildTocTreeForBook(book.id)
                            _tocTree.value = tree
                            currentTocBookId = book.id
                        }
                        // Ensure bulk caches for counts are ready for this book
                        ensureTocCountingCaches(book.id)
                    }

                    // Phase 1: Compute facets instantly for immediate tree display
                    // A book, a TOC entry, an author or a category the user chose is searched whole, base books or not
                    val scopeBooks = scopeBookIds()
                    val baseBookOnly =
                        !_uiState.value.globalExtended && fetchTocId == null && fetchBookId == null && scopeBooks == null
                    val facetsBookIds: Collection<Long>? =
                        when {
                            fetchTocId != null -> {
                                val toc = repository.getTocEntry(fetchTocId)
                                toc?.bookId?.let { listOf(it) }
                            }

                            fetchBookId != null -> {
                                listOf(fetchBookId)
                            }

                            else -> {
                                scopeBooks
                            } // Else the baseBookOnly parameter
                        }

                    // Close any existing session before opening a new one
                    lazyLoadMutex.withLock {
                        currentSession?.close()
                        currentSession = null
                    }

                    // Facets and the first page run at once; the results show first, the tree right after
                    suspend fun facetsAndFirstPage(
                        baseOnly: Boolean,
                    ): Pair<SearchFacets?, Pair<Pair<SearchSession, Set<Long>>, SearchPage?>?> =
                        coroutineScope {
                            val facetsJob =
                                async {
                                    lucene.computeFacets(query = q, near = DEFAULT_NEAR, bookIds = facetsBookIds, baseBookOnly = baseOnly)
                                }
                            val pageJob =
                                async {
                                    prepareSearchSession(q, fetchBookId, fetchTocId, scopeBooks)?.let { info ->
                                        info to info.first.nextPage(LAZY_PAGE_SIZE)
                                    }
                                }
                            facetsJob.await() to pageJob.await()
                        }

                    var (facets, opened) = facetsAndFirstPage(baseBookOnly)

                    // Fallback: si aucun résultat en mode "livres de base", basculer en mode approfondi
                    if (facets != null && facets.totalHits == 0L && baseBookOnly) {
                        opened?.first?.first?.close()
                        _uiState.value = _uiState.value.copy(globalExtended = true, baseBooksHadNoResults = true)
                        updatePersistedSearch { it.copy(globalExtended = true) }
                        val retry = facetsAndFirstPage(baseOnly = false)
                        facets = retry.first
                        opened = retry.second
                    }

                    if (facets != null) {
                        _uiState.value = _uiState.value.copy(progressTotal = facets.totalHits)
                    }

                    if (opened == null) {
                        _uiState.value = _uiState.value.copy(results = emptyList(), progressCurrent = 0, progressTotal = 0)
                        applyFacets(facets)
                        return@launch
                    }
                    val (sessionInfo, firstPage) = opened
                    val (session, tocAllowedLineIds) = sessionInfo

                    // Store session for lazy loading
                    lazyLoadMutex.withLock {
                        currentSession = session
                        listed = session as? SessionViews
                        currentTocAllowedLineIds = tocAllowedLineIds
                        currentSearchQuery = q
                    }

                    if (firstPage == null) {
                        _uiState.value =
                            _uiState.value.copy(
                                results = emptyList(),
                                hasMore = false,
                                progressCurrent = 0,
                                progressTotal = 0,
                            )
                        applyFacets(facets)
                        return@launch
                    }

                    val filteredHits = executeSearchUseCase.filterHitsByLineIds(firstPage.hits, tocAllowedLineIds)

                    val results = hitsToResults(filteredHits, q)
                    _uiState.value =
                        _uiState.value.copy(
                            results = results,
                            executedQuery = q,
                            hasMore = !firstPage.isLastPage,
                            progressCurrent = results.size,
                            progressTotal = firstPage.totalHits,
                        )
                    showFartherLines(session)
                    applyFacets(withMeaningHits(facets, session))
                    showOtherCategories(q, persisted)
                    refineSnippets(session, filteredHits)

                    // Update TOC counts for first page
                    if (filteredHits.isNotEmpty()) {
                        _uiState.value.scopeBook
                            ?.id
                            ?.let { updateTocCountsForHits(filteredHits, it) }
                    }
                } finally {
                    // Clear loading promptly; if a new visibleResults emission is pending, wait briefly
                    // but never block indefinitely (important when final results are empty and identical
                    // to the pre-stream empty list reference).
                    runSuspendCatching {
                        val initial = Pair(visibleResultsFlow.value.size, System.identityHashCode(visibleResultsFlow.value))
                        withTimeoutOrNull(300) {
                            visibleResultsFlow
                                .map { Pair(it.size, System.identityHashCode(it)) }
                                .distinctUntilChanged()
                                .filter { it != initial }
                                .first()
                        }
                    }
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
    }

    /**
     * Load the next page of results (lazy loading).
     * Called when user scrolls near the bottom of the list.
     */
    fun loadMore() {
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMore) return

        viewModelScope.launch(Dispatchers.Default) {
            _uiState.value = _uiState.value.copy(isLoadingMore = true)
            try {
                val session = lazyLoadMutex.withLock { currentSession }
                if (session == null) {
                    // Session not ready yet (e.g., still being restored), reset loading state
                    _uiState.value = _uiState.value.copy(isLoadingMore = false)
                    return@launch
                }
                val tocAllowedLineIds = currentTocAllowedLineIds
                val query = currentSearchQuery

                val page = session.nextPage(LAZY_PAGE_SIZE)
                if (page == null) {
                    _uiState.value = _uiState.value.copy(hasMore = false, isLoadingMore = false)
                    return@launch
                }

                val filteredHits = executeSearchUseCase.filterHitsByLineIds(page.hits, tocAllowedLineIds)

                // Update TOC counts for this page
                if (filteredHits.isNotEmpty()) {
                    _uiState.value.scopeBook
                        ?.id
                        ?.let { updateTocCountsForHits(filteredHits, it) }
                }

                val newResults = hitsToResults(filteredHits, query)
                val currentResults = _uiState.value.results
                _uiState.value =
                    _uiState.value.copy(
                        results = currentResults + newResults,
                        hasMore = !page.isLastPage,
                        progressCurrent = currentResults.size + newResults.size,
                        isLoadingMore = false,
                    )
                refineSnippets(session, filteredHits)
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(isLoadingMore = false)
            }
        }
    }

    private suspend fun prepareSearchSession(
        query: String,
        fetchBookId: Long?,
        fetchTocId: Long?,
        // An author's or category's books (scopeBookIds)
        scopeBookIds: List<Long>?,
    ): Pair<SearchSession, Set<Long>>? {
        var tocAllowedLineIds: Set<Long> = emptySet()
        val baseBookOnly = !_uiState.value.globalExtended
        val session: SearchSession? =
            when {
                fetchTocId != null -> {
                    val toc = repository.getTocEntry(fetchTocId) ?: return null
                    ensureTocCountingCaches(toc.bookId)
                    val lineIds = collectLineIdsForTocSubtree(toc.id, toc.bookId)
                    tocAllowedLineIds = lineIds
                    lucene.openSession(query, DEFAULT_NEAR, lineIds = lineIds, baseBookOnly = false)
                }

                fetchBookId != null -> {
                    lucene.openSession(query, DEFAULT_NEAR, bookIds = listOf(fetchBookId), baseBookOnly = false)
                }

                scopeBookIds != null -> {
                    lucene.openSession(query, DEFAULT_NEAR, bookIds = scopeBookIds, baseBookOnly = false)
                }

                else -> {
                    // Use baseBookOnly parameter directly instead of fetching all base book IDs
                    lucene.openSession(query, DEFAULT_NEAR, baseBookOnly = baseBookOnly)
                }
            }
        val safeSession = session ?: return null
        return safeSession to tocAllowedLineIds
    }

    // How many lines found by meaning alone [session]'s list leaves out (the library's order), kept for the tab's restore
    private suspend fun showFartherLines(session: SearchSession) {
        val farther = fartherLinesOf(session)
        _uiState.value = _uiState.value.copy(fartherLines = farther)
        updatePersistedSearch { it.copy(fartherLines = farther) }
    }

    /**
     * [facets] (the words' hits) with the lines [session] found by meaning alone, which its list shows too: without them
     * a category only the meaning search found lines in has no tab, nor a book of it its "more" count.
     */
    private suspend fun withMeaningHits(
        facets: SearchFacets?,
        session: SearchSession,
    ): SearchFacets? {
        val books = (session as? MeaningFacets)?.let { runSuspendCatching { it.meaningBookCounts() }.getOrNull() }.orEmpty()
        if (books.isEmpty()) return facets
        return (facets ?: SearchFacets(totalHits = 0L, categoryCounts = emptyMap(), bookCounts = emptyMap()))
            .plusBooks(books) { bookId -> runSuspendCatching { buildSearchTreeUseCase.categoryIdsOf(bookId) }.getOrNull() }
    }

    /**
     * Offers the library's other top categories as tabs, after those of the results, when [query] runs by meaning in
     * the whole library ([state]'s scope): its list holds only the first lines found, while a tab searches its category
     * again, where the meaning search finds its own closest lines. In the base books, the categories that hold some. By
     * the words alone, a category without their hits has none: its tab would show nothing.
     */
    private suspend fun showOtherCategories(
        query: String,
        state: SearchPersistedState,
    ) {
        if (state.scope != SearchScope.Global || !lucene.highlightsByMeaning(query)) return
        val roots = runSuspendCatching { repository.getRootCategories() }.getOrDefault(emptyList())
        val others =
            otherTabCategories(roots, baseBooksOnly = !_uiState.value.globalExtended) { id ->
                runSuspendCatching { libraryCategories.bookIds(id, baseBooksOnly = true) }.getOrDefault(emptyList()).isNotEmpty()
            }
        _otherTabCategories.value =
            others.map { SearchTreeCategory(category = it, count = 0, children = emptyList(), books = emptyList()) }.toImmutableList()
    }

    /** Shows the facet counts and builds the result tree from them. */
    private suspend fun applyFacets(facets: SearchFacets?) {
        if (facets == null) return
        _categoryAgg.value =
            CategoryAgg(
                categoryCounts = facets.categoryCounts,
                bookCounts = facets.bookCounts,
                booksForCategory = emptyMap(), // Not needed for tree building
            )
        val tree =
            buildSearchTreeUseCase.invoke(
                facetCategoryCounts = facets.categoryCounts,
                facetBookCounts = facets.bookCounts,
            )
        _searchTree.value = tree.toImmutableList()
        facetsComputed = true
    }

    /**
     * Swaps in the snippets the session builds after the page is shown (e.g. the passage closest in meaning for
     * semantic-only hits), while the session is still the current one.
     */
    private fun refineSnippets(
        session: SearchSession,
        hits: List<LineHit>,
    ) {
        if (hits.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            val refined = runSuspendCatching { session.refinedSnippets(hits) }.getOrNull()
            if (refined.isNullOrEmpty()) return@launch
            lazyLoadMutex.withLock {
                if (currentSession !== session) return@launch
                _uiState.update { state ->
                    state.copy(results = state.results.map { r -> refined[r.lineId]?.let { r.copy(snippet = it) } ?: r })
                }
            }
        }
    }

    private fun hitsToResults(
        hits: List<LineHit>,
        rawQuery: String,
    ): List<SearchResult> = executeSearchUseCase.hitsToResults(hits, rawQuery)

    fun cancelSearch() {
        currentJob?.cancel()
        // Close session to release resources
        runCatching {
            currentSession?.close()
            currentSession = null
        }
        _uiState.value = _uiState.value.copy(isLoading = false, isLoadingMore = false, hasMore = false)
    }

    override fun onCleared() {
        super.onCleared()
        // If the tab still exists, persist a lightweight snapshot so it can be restored
        // without re-searching.
        val stillExists =
            runCatching {
                desktopManager.isTabOpen(tabId)
            }.getOrDefault(false)
        if (stillExists) {
            val snap = buildSnapshot(uiState.value.results)
            updatePersistedSearch { it.copy(snapshot = snap, breadcrumbs = _breadcrumbs.value) }
        }
        cancelSearch()
    }

    private fun buildSnapshot(results: List<SearchResult>): SearchTabCache.Snapshot =
        searchStatePersistenceUseCase.buildSnapshot(
            results = results,
            categoryAgg = _categoryAgg.value,
            tocTree = _tocTree.value,
            searchTree = searchTreeFlow.value,
            tocCounts = _tocCounts.value,
            progressTotal = _uiState.value.progressTotal,
            hasMore = _uiState.value.hasMore,
        )

    fun onScroll(
        anchorId: Long,
        anchorIndex: Int,
        index: Int,
        offset: Int,
    ) {
        updatePersistedSearch {
            it.copy(
                scrollIndex = index,
                scrollOffset = offset,
                anchorId = anchorId,
                anchorIndex = anchorIndex,
            )
        }

        _uiState.value =
            _uiState.value.copy(
                scrollIndex = index,
                scrollOffset = offset,
                anchorId = anchorId,
                anchorIndex = anchorIndex,
            )
    }

    /**
     * Compute a category/book tree with per-node counts based on the current results list.
     * Categories accumulate counts from their descendant books. Only categories and books that
     * appear in the current results are included.
     */
    suspend fun buildSearchResultTree(): List<SearchTreeCategory> = buildSearchTreeUseCase(uiState.value.results)

    /** Apply a book filter. Triggers a Lucene search with the filter for instant results. */
    fun filterByBookId(bookId: Long) {
        viewModelScope.launch {
            // Clear checkbox selections when using direct filter
            _selectedCategoryIds.value = emptySet()
            _selectedBookIds.value = emptySet()
            _selectedTocIds.value = emptySet()

            updatePersistedSearch {
                it.withScope(SearchScope.Book(bookId)).copy(
                    // An author's or category's search narrowed to one of its books goes back to all of them when cleared
                    fetchAuthorId = it.fetchAuthorId,
                    fetchCategoryId = it.fetchCategoryId,
                    fetchBookIds = it.fetchBookIds,
                    fetchCategoryIds = it.fetchCategoryIds,
                    fetchBaseOnlyCategoryIds = it.fetchBaseOnlyCategoryIds,
                    selectedCategoryIds = emptySet(),
                    selectedBookIds = emptySet(),
                    selectedTocIds = emptySet(),
                )
            }
            val book = runSuspendCatching { repository.getBookCore(bookId) }.getOrNull()
            _uiState.value =
                _uiState.value.copy(
                    scopeBook = book,
                    scopeTocId = null,
                    scrollIndex = 0,
                    scrollOffset = 0,
                    scrollToAnchorTimestamp = System.currentTimeMillis(),
                )
            if (book != null && currentTocBookId != book.id) {
                val tree = runSuspendCatching { buildTocTreeForBook(book.id) }.getOrNull()
                if (tree != null) {
                    _tocTree.value = tree
                    currentTocBookId = book.id
                }
            }
            if (book != null) ensureTocCountingCaches(book.id)
            // Trigger Lucene search with book filter
            executeDirectFilterSearch(bookId = bookId)
        }
    }

    /** Apply a TOC filter. Triggers a Lucene search with the filter for instant results. */
    fun filterByTocId(tocId: Long) {
        viewModelScope.launch {
            // Clear checkbox selections when using direct filter
            _selectedCategoryIds.value = emptySet()
            _selectedBookIds.value = emptySet()
            _selectedTocIds.value = emptySet()

            val toc = runSuspendCatching { repository.getTocEntry(tocId) }.getOrNull()
            val bookIdFromToc = toc?.bookId
            updatePersistedSearch {
                it.withScope(SearchScope.Toc(bookId = bookIdFromToc ?: 0L, tocId = tocId)).copy(
                    fetchAuthorId = it.fetchAuthorId,
                    fetchCategoryId = it.fetchCategoryId,
                    fetchBookIds = it.fetchBookIds,
                    fetchCategoryIds = it.fetchCategoryIds,
                    fetchBaseOnlyCategoryIds = it.fetchBaseOnlyCategoryIds,
                    selectedCategoryIds = emptySet(),
                    selectedBookIds = emptySet(),
                    selectedTocIds = emptySet(),
                )
            }

            val scopeBook = if (bookIdFromToc != null) runSuspendCatching { repository.getBookCore(bookIdFromToc) }.getOrNull() else null
            _uiState.value =
                _uiState.value.copy(
                    scopeBook = scopeBook,
                    scopeTocId = tocId,
                    scrollIndex = 0,
                    scrollOffset = 0,
                    scrollToAnchorTimestamp = System.currentTimeMillis(),
                )
            if (scopeBook != null && currentTocBookId != scopeBook.id) {
                val tree = runSuspendCatching { buildTocTreeForBook(scopeBook.id) }.getOrNull()
                if (tree != null) {
                    _tocTree.value = tree
                    currentTocBookId = scopeBook.id
                }
            }
            scopeBook?.let { ensureTocCountingCaches(it.id) }
            // Trigger Lucene search with TOC filter
            executeDirectFilterSearch(tocId = tocId, bookId = bookIdFromToc)
        }
    }

    /**
     * Execute a Lucene search with a direct filter (category, book, or TOC).
     * Used by filterByXxx functions for instant filtering.
     * NOTE: Does NOT rebuild the tree - keeps the original tree structure for navigation.
     */
    private fun executeDirectFilterSearch(
        bookId: Long? = null,
        tocId: Long? = null,
    ) {
        val q = _uiState.value.query.trim()
        if (q.isBlank()) return

        currentJob?.cancel()
        currentJob =
            viewModelScope.launch(Dispatchers.Default) {
                _uiState.value = _uiState.value.copy(isLoading = true)

                try {
                    val baseBookOnly = !_uiState.value.globalExtended

                    // Determine filter parameters
                    val bookIdsToFilter: Collection<Long>? =
                        when {
                            tocId != null -> null

                            // Will use lineIds
                            bookId != null -> listOf(bookId)

                            else -> null // Use baseBookOnly parameter instead
                        }

                    val lineIdsToFilter: Collection<Long>? =
                        if (tocId != null && bookId != null) {
                            collectLineIdsForTocSubtree(tocId, bookId)
                        } else {
                            null
                        }

                    // Close existing session
                    lazyLoadMutex.withLock {
                        currentSession?.close()
                        currentSession = null
                    }

                    // Open search session with filter (use baseBookOnly for base-book-only search)
                    val session =
                        when {
                            lineIdsToFilter != null -> {
                                lucene.openSession(
                                    q,
                                    DEFAULT_NEAR,
                                    lineIds = lineIdsToFilter,
                                    baseBookOnly = baseBookOnly,
                                )
                            }

                            bookIdsToFilter != null -> {
                                lucene.openSession(
                                    q,
                                    DEFAULT_NEAR,
                                    bookIds = bookIdsToFilter,
                                    baseBookOnly = baseBookOnly,
                                )
                            }

                            else -> {
                                lucene.openSession(q, DEFAULT_NEAR, baseBookOnly = baseBookOnly)
                            }
                        }

                    if (session == null) {
                        _uiState.value =
                            _uiState.value.copy(
                                results = emptyList(),
                                hasMore = false,
                                progressCurrent = 0,
                                progressTotal = 0,
                            )
                        return@launch
                    }

                    lazyLoadMutex.withLock {
                        currentSession = session
                        currentTocAllowedLineIds = emptySet()
                        currentSearchQuery = q
                    }

                    // Load first page
                    val firstPage = session.nextPage(LAZY_PAGE_SIZE)
                    if (firstPage == null) {
                        _uiState.value =
                            _uiState.value.copy(
                                results = emptyList(),
                                hasMore = false,
                                progressCurrent = 0,
                            )
                        return@launch
                    }

                    // Update progress but DON'T rebuild tree - keep original tree for navigation
                    _uiState.value = _uiState.value.copy(progressTotal = firstPage.totalHits)
                    showFartherLines(session)

                    val results = hitsToResults(firstPage.hits, q)
                    _uiState.value =
                        _uiState.value.copy(
                            results = results,
                            executedQuery = q,
                            hasMore = !firstPage.isLastPage,
                            progressCurrent = results.size,
                        )
                    refineSnippets(session, firstPage.hits)
                } finally {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
    }

    // Multi-select toggles for checkboxes
    fun setCategoryChecked(
        categoryId: Long,
        checked: Boolean,
    ) {
        viewModelScope.launch {
            val ids = mutableSetOf<Long>()
            ids += categoryId
            // Prefer current search tree to derive descendants (only categories present in results)
            val tree = runSuspendCatching { searchTreeFlow.value }.getOrElse { emptyList() }
            if (tree.isNotEmpty()) {
                fun findNode(list: List<SearchTreeCategory>): SearchTreeCategory? {
                    for (n in list) {
                        if (n.category.id == categoryId) return n
                        val f = findNode(n.children)
                        if (f != null) return f
                    }
                    return null
                }
                val start = findNode(tree)
                if (start != null) {
                    fun dfs(n: SearchTreeCategory) {
                        for (c in n.children) {
                            ids += c.category.id
                            dfs(c)
                        }
                    }
                    dfs(start)
                }
            } else {
                // Fallback to repository traversal
                val stack = ArrayDeque<Long>()
                stack.addLast(categoryId)
                var guard = 0
                while (stack.isNotEmpty() && guard++ < 10000) {
                    ensureActive()
                    val current = stack.removeFirst()
                    val children = runSuspendCatching { repository.getCategoryChildren(current) }.getOrElse { emptyList() }
                    for (ch in children) {
                        if (ids.add(ch.id)) stack.addLast(ch.id)
                    }
                }
            }
            val next = _selectedCategoryIds.value.let { set -> if (checked) set + ids else set - ids }
            _selectedCategoryIds.value = next
            updatePersistedSearch { it.copy(selectedCategoryIds = next) }
            maybeClearFiltersIfNoneChecked()
            // Trigger filtered Lucene search
            executeFilteredSearch()
        }
    }

    // The full results, kept while one book's are shown ("more from it"), to come back to as they were
    private data class BeforeBook(
        val ui: SearchUiState,
        val session: SearchSession?,
        val agg: CategoryAgg,
        val tree: ImmutableList<SearchTreeCategory>,
    )

    private var beforeBook: BeforeBook? = null

    // Pardes: what was marked when one book's results were shown ("more from it"): the book is shown alone, and the
    // marks come back with the way back (the reader's word on build 76); null without, or once the marks changed
    private var marksBeforeBook: SearchMarks? = null

    /** Narrows the results to one book ("more from it"), keeping the full ones to come back to. */
    fun showMoreFromBook(bookId: Long) {
        viewModelScope.launch {
            lazyLoadMutex.withLock {
                val ui = _uiState.value
                // A search still streaming is cancelled by the book's: nothing whole to come back to then
                // (the way back searches again); a page being loaded resumes from the kept session
                beforeBook =
                    if (ui.isLoading) {
                        null
                    } else {
                        BeforeBook(ui.copy(isLoadingMore = false), currentSession, _categoryAgg.value, _searchTree.value)
                            .also { currentSession = null } // kept open for the way back
                    }
            }
            // Pardes: the book alone, whatever else is marked (tabs picked, the tree's checks): those come back with it
            marksBeforeBook = SearchMarks(_selectedCategoryIds.value, _selectedBookIds.value)
            _selectedCategoryIds.value = emptySet()
            _selectedBookIds.value = emptySet()
            updatePersistedSearch { it.copy(selectedCategoryIds = emptySet(), selectedBookIds = emptySet()) }
            setBookChecked(bookId, true)
        }
    }

    /** Back to the full results as they were (results, pages, tree): no new search. */
    fun backFromBook() {
        val saved = beforeBook ?: return clearBookFilter()
        beforeBook = null
        viewModelScope.launch {
            currentJob?.cancel()
            lazyLoadMutex.withLock {
                currentSession?.close()
                currentSession = saved.session
            }
            // Pardes: the marks as they were before the book's results
            val marks = marksBeforeBook ?: SearchMarks()
            marksBeforeBook = null
            _selectedCategoryIds.value = marks.categories
            _selectedBookIds.value = marks.books
            updatePersistedSearch { it.copy(selectedCategoryIds = marks.categories, selectedBookIds = marks.books) }
            _categoryAgg.value = saved.agg
            _searchTree.value = saved.tree
            _uiState.value = saved.ui
        }
    }

    // Without kept results (a restored tab, a search cut short): drop the book filter, one search
    // Pardes: by the marks' one way, the bar told: a book checked in the tree of books is its chip too; after "more from
    // it", the marks as they were before it
    private fun clearBookFilter() {
        val before = marksBeforeBook
        mark { _, marks -> before ?: marks.copy(books = emptySet()) }
    }

    /** Where this tab's search looks (the one truth, persisted with the tab). */
    val searchScope: SearchScope get() = persistedSearchState().scope

    /**
     * A search from the bar: [scope] is the bar's (its picked book or category, else everywhere) and
     * replaces this tab's, with its filters; the persisted scope stays the one truth of the search.
     */
    fun searchFromBar(
        query: String,
        scope: SearchScope,
    ) {
        dropBeforeBook()
        setQuery(query)
        // What was typed is what is searched now
        setDraft(query)
        _selectedCategoryIds.value = emptySet()
        _selectedBookIds.value = emptySet()
        _selectedTocIds.value = emptySet()
        updatePersistedSearch {
            it.withScope(scope).copy(selectedCategoryIds = emptySet(), selectedBookIds = emptySet(), selectedTocIds = emptySet())
        }
        markScope(scope)
        executeSearch()
    }

    // A new search drops the kept results
    private fun dropBeforeBook() {
        beforeBook?.session?.let { runCatching { it.close() } }
        beforeBook = null
        marksBeforeBook = null
    }

    /**
     * Shows a top category's results (a tab above the results) alone, or, when [add] (Ctrl/Cmd+click), with those of the
     * tabs already picked, or no longer when it is one of them; all the results for null. The tabs picked are marks, as
     * the checks of the tree of books ([mark]), and the bar takes the keys, to search again in them at once.
     */
    fun showOnlyCategory(
        categoryId: Long?,
        add: Boolean = false,
    ) {
        dropBeforeBook()
        _selectedTocIds.value = emptySet()
        updatePersistedSearch { it.copy(selectedTocIds = emptySet()) }
        // Pardes: a plain click picks its tab alone, Ctrl/Cmd+click ([add]) adds it to the others or takes it out
        mark { shape, marks ->
            val kept = if (categoryId == null || !add) SearchMarks() else marks
            when {
                categoryId == null -> kept
                else -> kept.category(categoryId, !add || categoryId !in marks.categories, shape)
            }
        }
        if (categoryId != null) focusBar()
    }

    /**
     * Lets the mark of the category [categoryId] go: it was taken out of the bar, which is not told of what it did
     * itself (it may hold more than the marks). Only where the marks are what the bar shows ([mark]).
     */
    fun unpickCategoryTab(categoryId: Long) {
        if (!persistedSearchState().wideScope.barFollowsMarks()) return
        if (categoryId in _selectedCategoryIds.value) mark(tellBar = false) { shape, marks -> marks.category(categoryId, false, shape) }
    }

    /** Lets the mark of the book [bookId] go, as [unpickCategoryTab] a category's. */
    fun unpickBook(bookId: Long) {
        if (!persistedSearchState().wideScope.barFollowsMarks()) return
        if (bookId in _selectedBookIds.value) mark(tellBar = false) { shape, marks -> marks.book(bookId, false, shape) }
    }

    /**
     * Pardes: the one way a search's marks change, the tabs picked above the results and the checks of the tree of books
     * alike (the user's word on the testers' build: "סימון לבד יהיה כמו בסימון טאב של קטגוריה - רק יסנן ויאפשר מיד
     * חיפוש מחדש - קוד משותף"): the marks as [change] leaves them (given the library's shape, null without a catalog)
     * filter the list found, and are the bar's categories and books ([scopeChanges]; none of them clears it), so that
     * the text searched again from the bar is searched in them. The bar follows ([tellBar]) in a search of the whole
     * library, of categories, which are marked themselves ([markScope]), or of several books and categories; inside
     * one book, or an author's books, the bar is the reader's choice already, which it keeps.
     */
    private fun mark(
        tellBar: Boolean = true,
        change: (LibraryShape?, SearchMarks) -> SearchMarks,
    ) {
        marksBeforeBook = null
        viewModelScope.launch {
            val shape = runSuspendCatching { libraryCategories.shape() }.getOrNull()
            val before = SearchMarks(_selectedCategoryIds.value, _selectedBookIds.value)
            val marks = change(shape, before)
            _selectedCategoryIds.value = marks.categories
            _selectedBookIds.value = marks.books
            updatePersistedSearch { it.copy(selectedCategoryIds = marks.categories, selectedBookIds = marks.books) }
            maybeClearFiltersIfNoneChecked()
            // Trigger filtered Lucene search
            executeFilteredSearch()
            val wide = persistedSearchState().wideScope
            if (tellBar && marks != before && wide.barFollowsMarks()) {
                val marked = (shape?.scopeOf(marks) ?: marks.scope())?.baseOnlyAs(wide)
                // With nothing marked the bar searches everywhere; where the search's own books could not be marked
                // (a list with a book marked is that book's), it is back at them
                _scopeChanges.tryEmit(marked ?: wide.takeIf { it.categoriesAlone() == null } ?: SearchScope.Global)
            }
        }
    }

    // Pardes: the categories the bar searched in are the search's marks: checked in the tree of books and picked among
    // the tabs, to be changed there and searched again. The list is theirs already: nothing is filtered
    private fun markScope(scope: SearchScope) {
        val categories = scope.categoriesAlone()?.takeIf { it.isNotEmpty() } ?: return
        viewModelScope.launch {
            val shape = runSuspendCatching { libraryCategories.shape() }.getOrNull()
            val marks = categories.fold(SearchMarks()) { marks, id -> marks.category(id, true, shape) }
            _selectedCategoryIds.value = marks.categories
            updatePersistedSearch { it.copy(selectedCategoryIds = marks.categories) }
        }
    }

    private val _barFocus = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Pardes: the search bar is asked to take the keys: after a tab picked, or a check of the tree by the pointer. */
    val barFocusRequests: SharedFlow<Unit> = _barFocus.asSharedFlow()

    /** Asks the search bar to take the keys ([barFocusRequests]): Enter there searches again in what is marked. */
    fun focusBar() {
        _barFocus.tryEmit(Unit)
    }

    fun setBookChecked(
        bookId: Long,
        checked: Boolean,
    ) {
        val next = _selectedBookIds.value.let { set -> if (checked) set + bookId else set - bookId }
        _selectedBookIds.value = next
        updatePersistedSearch { it.copy(selectedBookIds = next) }
        if (!checked) {
            maybeClearFiltersIfNoneChecked()
        }
        // Trigger filtered Lucene search
        executeFilteredSearch()
    }

    fun setTocChecked(
        tocId: Long,
        checked: Boolean,
    ) {
        val next = _selectedTocIds.value.let { set -> if (checked) set + tocId else set - tocId }
        _selectedTocIds.value = next
        updatePersistedSearch { it.copy(selectedTocIds = next) }
        if (!checked) {
            maybeClearFiltersIfNoneChecked()
        }
        // Trigger filtered Lucene search
        executeFilteredSearch()
    }

    private fun maybeClearFiltersIfNoneChecked() {
        val noneChecked = _selectedBookIds.value.isEmpty() && _selectedCategoryIds.value.isEmpty() && _selectedTocIds.value.isEmpty()
        if (!noneChecked) return
        // Clear view filters
        _uiState.value =
            _uiState.value.copy(
                scopeBook = null,
                scopeTocId = null,
            )
        tocBookCache.clear()
        // Back to all the results: an author's or category's books stay the searched ones
        updatePersistedSearch { it.withScope(it.wideScope) }
    }

    /**
     * Execute a filtered Lucene search based on current checkbox selections.
     * This re-queries Lucene with the filter applied, which is instant due to indexing.
     * NOTE: Does NOT rebuild the tree - keeps the original tree structure for navigation.
     */
    private fun executeFilteredSearch() {
        val q = _uiState.value.query.trim()
        // Pardes: each run counted, its end told to the overlay (isFilteringFlow)
        val run = ++filterRuns
        if (q.isBlank()) {
            _filterDone.value = run
            return
        }

        currentJob?.cancel()
        currentJob =
            viewModelScope.launch(Dispatchers.Default) {
                _uiState.value = _uiState.value.copy(isLoading = true)

                try {
                    val selectedCats = _selectedCategoryIds.value
                    val selectedBooks = _selectedBookIds.value
                    val selectedTocs = _selectedTocIds.value
                    val baseBookOnly = !_uiState.value.globalExtended

                    // Build the set of book IDs to filter
                    val bookIdsToFilter = mutableSetOf<Long>()

                    // Add books from selected categories
                    for (catId in selectedCats) {
                        bookIdsToFilter += collectBookIdsUnderCategory(catId)
                    }

                    // Add directly selected books
                    bookIdsToFilter += selectedBooks

                    // In an author's or category's books only: those among the categories', all of them without any
                    val scopeBooks = scopeBookIds()
                    if (scopeBooks != null) {
                        if (bookIdsToFilter.isEmpty()) {
                            bookIdsToFilter += scopeBooks
                        } else if (selectedCats.isNotEmpty()) {
                            bookIdsToFilter.retainAll(scopeBooks.toSet() + selectedBooks)
                            if (bookIdsToFilter.isEmpty()) bookIdsToFilter += NO_BOOK_ID
                        }
                    }

                    // Determine line IDs from selected TOCs
                    val lineIdsToFilter = mutableSetOf<Long>()
                    for (tocId in selectedTocs) {
                        val bookId =
                            tocBookCache.getOrPut(tocId) {
                                runSuspendCatching { repository.getTocEntry(tocId)?.bookId }.getOrNull() ?: -1L
                            }
                        if (bookId > 0) {
                            lineIdsToFilter += collectLineIdsForTocSubtree(tocId, bookId)
                        }
                    }

                    // If nothing selected, use global search with baseBookOnly filter

                    // Close existing session
                    lazyLoadMutex.withLock {
                        currentSession?.close()
                        currentSession = null
                    }

                    // The category tabs alone, on a list that can be shown in part: its lines in them, no new search.
                    // A category with no line in the list is searched, as before
                    val viewed =
                        listed
                            ?.takeIf { lineIdsToFilter.isEmpty() && selectedBooks.isEmpty() }
                            ?.view(bookIdsToFilter.takeIf { selectedCats.isNotEmpty() })
                            ?.let { view -> view to view.nextPage(LAZY_PAGE_SIZE) }
                            ?.takeIf { (_, page) -> page != null && page.hits.isNotEmpty() }

                    // Open search session with filter (use baseBookOnly for base-book-only search)
                    val session =
                        viewed?.first ?: when {
                            // Chosen TOC entries and books are searched whole; a category keeps the base-books choice
                            lineIdsToFilter.isNotEmpty() -> {
                                lucene.openSession(q, DEFAULT_NEAR, lineIds = lineIdsToFilter, baseBookOnly = false)
                            }

                            bookIdsToFilter.isNotEmpty() -> {
                                val onlyBooks = selectedCats.isEmpty() || scopeBooks != null
                                lucene.openSession(q, DEFAULT_NEAR, bookIds = bookIdsToFilter, baseBookOnly = baseBookOnly && !onlyBooks)
                            }

                            else -> {
                                // No checkbox filter - use baseBookOnly for non-extended search
                                lucene.openSession(q, DEFAULT_NEAR, baseBookOnly = baseBookOnly)
                            }
                        }

                    if (session == null) {
                        _uiState.value =
                            _uiState.value.copy(
                                results = emptyList(),
                                hasMore = false,
                                progressCurrent = 0,
                                progressTotal = 0,
                            )
                        return@launch
                    }

                    lazyLoadMutex.withLock {
                        currentSession = session
                        currentTocAllowedLineIds = emptySet()
                        currentSearchQuery = q
                    }

                    // Load first page
                    val firstPage = if (viewed != null) viewed.second else session.nextPage(LAZY_PAGE_SIZE)
                    if (firstPage == null) {
                        _uiState.value =
                            _uiState.value.copy(
                                results = emptyList(),
                                hasMore = false,
                                progressCurrent = 0,
                            )
                        return@launch
                    }

                    // Update progress but DON'T rebuild tree - keep original tree for navigation
                    _uiState.value = _uiState.value.copy(progressTotal = firstPage.totalHits)
                    showFartherLines(session)

                    val results = hitsToResults(firstPage.hits, q)
                    _uiState.value =
                        _uiState.value.copy(
                            results = results,
                            executedQuery = q,
                            hasMore = !firstPage.isLastPage,
                            progressCurrent = results.size,
                            scrollIndex = 0,
                            scrollOffset = 0,
                            scrollToAnchorTimestamp = System.currentTimeMillis(),
                        )
                    refineSnippets(session, firstPage.hits)
                } finally {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                    // Pardes: done, or given up on an error; not when the next run cut it short
                    if (isActive) _filterDone.value = run
                }
            }
    }

    /**
     * Ensure a scope book is set so the TOC panel can appear, without changing
     * the dataset or clearing other filters. Also prepares TOC tree and counts.
     */
    fun ensureScopeBookForToc(bookId: Long) {
        viewModelScope.launch {
            val book = runSuspendCatching { repository.getBookCore(bookId) }.getOrNull() ?: return@launch
            if (uiState.value.scopeBook?.id == book.id) return@launch
            _uiState.value = _uiState.value.copy(scopeBook = book)
            if (currentTocBookId != book.id) {
                val tree = runSuspendCatching { buildTocTreeForBook(book.id) }.getOrNull()
                if (tree != null) {
                    _tocTree.value = tree
                    currentTocBookId = book.id
                }
            }
            ensureTocCountingCaches(book.id)
            recomputeTocCountsForBook(book.id, uiState.value.results)
        }
    }

    /**
     * If aucune case Livre n'est cochée (et pas de filtre TOC explicite),
     * retire le scopeBook pour masquer le panneau TOC côté recherche.
     * Ne touche pas aux filtres persistés (si l'utilisateur a sélectionné un livre via clic).
     */
    fun clearScopeBookIfNoBookCheckboxSelected() {
        viewModelScope.launch {
            val hasAnyChecked = _selectedBookIds.value.isNotEmpty()
            if (hasAnyChecked) return@launch
            val persistedFilterBook = persistedSearchState().filterBookId
            val hasExplicitToc = _uiState.value.scopeTocId != null
            if (persistedFilterBook <= 0L && !hasExplicitToc) {
                _uiState.value = _uiState.value.copy(scopeBook = null)
            }
        }
    }

    // A category's books, its subcategories' too: from the app's catalog, the database's only without one
    private suspend fun collectBookIdsUnderCategory(categoryId: Long): Set<Long> = libraryCategories.bookIds(categoryId).toSet()

    /**
     * Compute breadcrumb pieces for a given search result: category path, book, and TOC path to the line.
     * Returns a list of display strings in order. Uses lightweight caches to avoid repeated lookups.
     */
    suspend fun getBreadcrumbPiecesFor(result: SearchResult): List<String> = getBreadcrumbPieces(result)

    fun openResult(result: SearchResult) {
        viewModelScope.launch {
            val newTabId = UUID.randomUUID().toString()
            // Seed persisted state so the new tab can restore scroll/anchor deterministically.
            persistedStore.update(newTabId) { current ->
                current.copy(
                    bookContent =
                        current.bookContent.copy(
                            selectedBookId = result.bookId,
                            selectedLineIds = setOf(result.lineId),
                            primarySelectedLineId = result.lineId,
                            isTocEntrySelection = false,
                            contentAnchorLineId = result.lineId,
                            contentAnchorIndex = 0,
                            contentScrollIndex = 0,
                            contentScrollOffset = 0,
                            isTocVisible = true,
                        ),
                    search = null,
                )
            }

            // Pre-configure find-in-page with the search query and smart mode enabled
            val searchQuery = _uiState.value.query
            if (searchQuery.length >= 2) {
                appSettings.setFindQuery(newTabId, searchQuery)
                appSettings.setFindSmartMode(newTabId, true)
                appSettings.openFindBar(newTabId)
            }

            desktopManager.tabsViewModelFor(tabId)?.openTab(
                TabsDestination.BookContent(
                    bookId = result.bookId,
                    tabId = newTabId,
                    lineId = result.lineId,
                ),
            )
        }
    }

    /**
     * Opens a search result either in the current tab (default) or a new tab when requested.
     * - Current tab: pre-save selected book and anchor on this tabId, then replace destination.
     * - New tab: keep existing behavior (pre-init and navigate to new tab).
     */
    fun openResult(
        result: SearchResult,
        openInNewTab: Boolean,
    ) {
        if (openInNewTab) {
            openResult(result)
            return
        }
        viewModelScope.launch {
            persistedStore.update(tabId) { current ->
                current.copy(
                    bookContent =
                        current.bookContent.copy(
                            selectedBookId = result.bookId,
                            selectedLineIds = setOf(result.lineId),
                            primarySelectedLineId = result.lineId,
                            isTocEntrySelection = false,
                            contentAnchorLineId = result.lineId,
                            contentAnchorIndex = 0,
                            contentScrollIndex = 0,
                            contentScrollOffset = 0,
                            isTocVisible = true,
                        ),
                )
            }

            // Pre-configure find-in-page with the search query and smart mode enabled
            val searchQuery = _uiState.value.query
            if (searchQuery.length >= 2) {
                appSettings.setFindQuery(tabId, searchQuery)
                appSettings.setFindSmartMode(tabId, true)
                appSettings.openFindBar(tabId)
            }

            // Swap current tab destination to BookContent while preserving tabId
            desktopManager.tabsViewModelFor(tabId)?.replaceCurrentTabDestination(
                TabsDestination.BookContent(
                    bookId = result.bookId,
                    tabId = tabId,
                    lineId = result.lineId,
                ),
            )
        }
    }

    private suspend fun collectLineIdsForTocSubtree(
        tocId: Long,
        bookId: Long,
    ): Set<Long> = searchTocUseCase.collectLineIdsForTocSubtree(tocId, bookId)

    private suspend fun updateTocCountsForHits(
        hits: List<LineHit>,
        scopeBookId: Long,
    ) {
        val subset = hits.filter { it.bookId == scopeBookId }
        if (subset.isEmpty()) return
        ensureTocCountingCaches(scopeBookId)
        countsMutex.withLock {
            for (hit in subset) {
                val tocId = lineIdToTocId[hit.lineId] ?: continue
                var current: Long? = tocId
                var guard = 0
                while (current != null && guard++ < 500) {
                    tocCountsAcc[current] = (tocCountsAcc[current] ?: 0) + 1
                    current = tocParentById[current]
                }
            }
            _tocCounts.value = tocCountsAcc.toMap()
        }
    }

    private suspend fun updateTocCountsForPage(
        page: List<SearchResult>,
        scopeBookId: Long,
    ) {
        val subset = page.filter { it.bookId == scopeBookId }
        if (subset.isEmpty()) return
        // Ensure caches match the scoped book
        ensureTocCountingCaches(scopeBookId)
        countsMutex.withLock {
            for (res in subset) {
                val tocId = lineIdToTocId[res.lineId] ?: continue
                var current: Long? = tocId
                var guard = 0
                while (current != null && guard++ < 500) {
                    tocCountsAcc[current] = (tocCountsAcc[current] ?: 0) + 1
                    current = tocParentById[current]
                }
            }
            _tocCounts.value = tocCountsAcc.toMap()
        }
    }

    private suspend fun recomputeTocCountsForBook(
        bookId: Long,
        results: List<SearchResult>,
    ) {
        countsMutex.withLock {
            tocCountsAcc.clear()
        }
        updateTocCountsForPage(results, bookId)
    }

    private suspend fun ensureTocCountingCaches(bookId: Long) {
        if (cachedCountsBookId == bookId && lineIdToTocId.isNotEmpty() && tocParentById.isNotEmpty()) return
        val index = ensureTocLineIndex(bookId)
        lineIdToTocId = index.lineIdToTocId
        tocParentById = index.parent
        cachedCountsBookId = bookId
    }

    private suspend fun buildTocTreeForBook(bookId: Long): TocTree = searchTocUseCase.buildTocTreeForBook(bookId)

    private suspend fun ensureTocLineIndex(bookId: Long): TocLineIndex {
        val existingTree = if (currentTocBookId == bookId) _tocTree.value else null
        return searchTocUseCase.ensureTocLineIndex(bookId, existingTree)
    }
}

private const val CONTEXT_MAX_LINES = 30
private const val CONTEXT_CHARS = 700

// An HTML tag, to read a line or snippet as plain text
internal val HTML_TAG = Regex("<[^>]+>")

/** Pardes: what the area's sources are read from (`commonSourcesFlow`): the first page of the results shown, of [search]. */
private data class SourcesPage(
    val lines: List<Pair<Long, Long>>,
    val catalogOrder: Boolean,
    val search: SourcesSearch,
)

/** Pardes: a search but its order: its query, where and how it runs, and the filters picked on its results. */
private data class SourcesSearch(
    val query: String,
    val scope: SearchScope,
    val globalExtended: Boolean,
    val mode: SearchMode,
    val filters: Triple<Set<Long>, Set<Long>, Set<Long>>,
)

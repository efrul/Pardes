package io.github.kdroidfilter.seforimapp.framework.di

import com.russhwolf.settings.Settings
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import io.github.kdroidfilter.seforim.tabs.TabTitleUpdateManager
import io.github.kdroidfilter.seforimapp.backup.drive.GoogleDriveSync
import io.github.kdroidfilter.seforimapp.core.MainAppState
import io.github.kdroidfilter.seforimapp.core.annotations.HighlightStore
import io.github.kdroidfilter.seforimapp.core.annotations.NoteStore
import io.github.kdroidfilter.seforimapp.core.catalog.CatalogAccess
import io.github.kdroidfilter.seforimapp.core.favorites.FavoritesStore
import io.github.kdroidfilter.seforimapp.core.history.HistoryStore
import io.github.kdroidfilter.seforimapp.core.selection.SelectionContext
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.core.settings.CategoryDisplaySettingsStore
import io.github.kdroidfilter.seforimapp.core.shnayimmikra.ShnayimMikraStore
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.CommentatorDefaults
import io.github.kdroidfilter.seforimapp.features.database.update.DatabaseCleanupUseCase
import io.github.kdroidfilter.seforimapp.features.database.update.DatabasePreparationUseCase
import io.github.kdroidfilter.seforimapp.features.database.update.navigation.DatabaseUpdateProgressBarState
import io.github.kdroidfilter.seforimapp.features.home.widgets.ToolWindows
import io.github.kdroidfilter.seforimapp.features.home.widgets.library.DictionaryLookup
import io.github.kdroidfilter.seforimapp.features.onboarding.data.OnboardingProcessRepository
import io.github.kdroidfilter.seforimapp.features.onboarding.navigation.ProgressBarState
import io.github.kdroidfilter.seforimapp.features.search.domain.LibraryCategories
import io.github.kdroidfilter.seforimapp.framework.crashreporting.CrashReporting
import io.github.kdroidfilter.seforimapp.framework.database.CatalogCache
import io.github.kdroidfilter.seforimapp.framework.database.DatabasePathProvider
import io.github.kdroidfilter.seforimapp.framework.database.DatabaseVersionManager
import io.github.kdroidfilter.seforimapp.framework.desktop.DesktopManager
import io.github.kdroidfilter.seforimapp.framework.session.SessionManager
import io.github.kdroidfilter.seforimapp.framework.session.TabPersistedStateStore
import io.github.kdroidfilter.seforimapp.framework.session.TabThumbnailStore
import io.github.kdroidfilter.seforimapp.framework.update.AppUpdateService
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine

/**
 * Metro DI graph: provider functions annotated with @Provides.
 * Singletons are scoped to [AppScope].
 */
@DependencyGraph(AppScope::class)
abstract class AppGraph : ViewModelGraph {
    // Expose strongly-typed graph entries as abstract vals for generated implementation
    abstract val mainAppState: MainAppState
    abstract val catalogAccess: CatalogAccess
    abstract val catalogCache: CatalogCache
    abstract val databasePathProvider: DatabasePathProvider
    abstract val databaseVersionManager: DatabaseVersionManager
    abstract val selectionContext: SelectionContext
    abstract val tabPersistedStateStore: TabPersistedStateStore
    abstract val tabThumbnailStore: TabThumbnailStore
    abstract val tabTitleUpdateManager: TabTitleUpdateManager
    abstract val settings: Settings
    abstract val appSettings: AppSettings
    abstract val categoryDisplaySettingsStore: CategoryDisplaySettingsStore
    abstract val highlightStore: HighlightStore
    abstract val historyStore: HistoryStore
    abstract val readingTimeStore: io.github.kdroidfilter.seforimapp.core.reading.ReadingTimeStore
    abstract val studyPlanStore: io.github.kdroidfilter.seforimapp.core.study.StudyPlanStore
    abstract val favoritesStore: FavoritesStore
    abstract val shnayimMikraStore: ShnayimMikraStore
    abstract val noteStore: NoteStore
    abstract val repository: SeforimRepository
    abstract val searchEngine: SearchEngine
    abstract val libraryCategories: LibraryCategories
    abstract val commentatorDefaults: CommentatorDefaults

    // Pardes: the user's PDF books (request 28), the tractates' scans in the daf view (request 41) and their pages cut
    // into images (request 56)
    abstract val pdfBookStore: io.github.kdroidfilter.seforimapp.features.pdf.PdfBookStore
    abstract val dafScans: io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafScans
    abstract val dafScanPages: io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafScanPages

    // Pardes: a book's find, told by its text to the results pane (request 55 of stage 3)
    abstract val bookFindHub: io.github.kdroidfilter.seforimapp.features.bookcontent.find.BookFindHub

    // Pardes: the books the search suggests as they are typed, for a study plan's field too (request 64 of stage 3)
    abstract val lookupSearch: io.github.kdroidfilter.seforimapp.framework.search.LuceneLookupSearchService

    // Pardes: the book tree or contents just opened takes the keyboard's focus (request 47 of stage 3)
    abstract val paneFocusRequests: io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneFocusRequests

    // Pardes: the zooms that fit each tab's pages in their view, for the end bar's button (request 73 of stage 3)
    abstract val pageFits: io.github.kdroidfilter.seforimapp.features.pdf.PageFits

    // Pardes: the comment a commentary's tab opens its tractate's daf at (request 86 of stage 3)
    abstract val dafFocusRequests: io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafFocusRequests

    // Pardes: the daf button's click of each tab, for its key (request 94 of stage 3)
    abstract val dafKeys: io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafKeys

    // Pardes: which search tabs show their tree of books (request 97 of stage 3)
    abstract val searchTrees: io.github.kdroidfilter.seforimapp.features.search.SearchTrees

    // Pardes: the source a link of the texts was followed to in each tab, read in its link pane (request 114 of stage 3)
    abstract val linkSources: io.github.kdroidfilter.seforimapp.features.bookcontent.links.LinkSources
    abstract val desktopManager: DesktopManager
    abstract val sessionManager: SessionManager
    abstract val googleDriveSync: GoogleDriveSync

    abstract val onboardingProcessRepository: OnboardingProcessRepository
    abstract val databaseCleanupUseCase: DatabaseCleanupUseCase
    abstract val databasePreparationUseCase: DatabasePreparationUseCase
    abstract val onboardingProgressBarState: ProgressBarState
    abstract val databaseUpdateProgressBarState: DatabaseUpdateProgressBarState

    /** Seforim.db delta-update facade (recoverIfNeeded + checkAndApply). */
    abstract val dbDeltaUpdateService: io.github.kdroidfilter.seforimapp.framework.update.DbDeltaUpdateService

    /** App self-update facade (Nucleus updater + native SSL). */
    abstract val appUpdateService: AppUpdateService
    abstract val crashReporting: CrashReporting
    abstract val toolWindows: ToolWindows
    abstract val dictionaryLookup: DictionaryLookup

    /** The question at start whether to send feedback, and the sending by itself (FeedbackConsentDialog). */
    abstract val feedbackAutoSender: io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackAutoSender

    /** The links of the kinds the repository does not read, for the references pane. */
    abstract val libraryLinks: io.github.kdroidfilter.seforimapp.features.bookcontent.references.LibraryLinks

    /** Pardes: the windows of Sefaria's topics and persons, opened on one from the reader and the search (features/sefaria). */
    abstract val sefariaWindows: io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows

    /** Pardes: the library's lines by the heRefs Sefaria's data names. */
    abstract val sefariaLines: io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLines

    /** Pardes: whether each search tab has the pane of the area beside its results open (SearchAreaPane). */
    abstract val searchAreas: io.github.kdroidfilter.seforimapp.features.search.area.SearchAreas

    /** Pardes: the open book's related books, up to its bases and down to their commentaries (RelatedBooksButton). */
    abstract val relatedBooks: io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBooks

    /** Pardes: where the places a biography mentions and its works open in the library (features/biographies). */
    abstract val biographyPlaces: io.github.kdroidfilter.seforimapp.features.biographies.BiographyPlaces
}

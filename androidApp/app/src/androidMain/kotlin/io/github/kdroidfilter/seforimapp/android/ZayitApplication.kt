package io.github.kdroidfilter.seforimapp.android

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.content.ContextCompat
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.data.LibraryStore
import io.github.kdroidfilter.seforimapp.android.data.ReadingHistory
import io.github.kdroidfilter.seforimapp.android.data.RelatedBooks
import io.github.kdroidfilter.seforimapp.android.data.UserDataStore
import io.github.kdroidfilter.seforimapp.android.search.SearchService
import io.github.kdroidfilter.seforimapp.android.search.SemanticSearchSupport
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchFeedbackSink
import io.github.kdroidfilter.seforimapp.core.feedback.SearchFeedbackStore
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.biographies.BiographyPlaces
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafScans
import io.github.kdroidfilter.seforimapp.features.bookcontent.links.LinkSources
import io.github.kdroidfilter.seforimapp.features.bookcontent.quotelinks.TextLinks
import io.github.kdroidfilter.seforimapp.features.bookcontent.references.LibraryLinks
import io.github.kdroidfilter.seforimapp.features.pdf.PageFits
import io.github.kdroidfilter.seforimapp.features.search.SearchTrees
import io.github.kdroidfilter.seforimapp.features.pdf.PdfBookStore
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.InstalledPack
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLines
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackAutoSender
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackHttp
import io.github.kdroidfilter.seforimapp.framework.di.AppGraph
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackSender
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackService
import io.github.kdroidfilter.seforimapp.framework.database.LibraryReader
import io.github.kdroidfilter.seforimapp.framework.search.CommonSourcesQueries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** App-wide singletons: the Android counterpart of desktop's AppGraph (framework/di, Metro). */
class ZayitApplication : Application() {
    lateinit var libraryStore: LibraryStore
        private set
    lateinit var prefs: AppPrefs
        private set

    /** The settings Pardes desktop's shared files read (its AppSettings), in the same preferences. */
    val appSettings: AppSettings by lazy { AppSettings(this, prefs) }

    /** The fit of each tab's pages in their view (desktop's PageFits, in its graph there). */
    val pageFits = PageFits()

    /** What Pardes desktop's shared files read of desktop's graph (its AppGraph): the library, the daf's focus requests. */
    val graph = AppGraph(this)

    /** Which search tabs show their tree of books (desktop's SearchTrees, in its graph there). */
    val searchTrees = SearchTrees()

    /** The source a link of the texts was followed to in each tab, read in its link pane (desktop's LinkSources, in its graph). */
    val linkSources: LinkSources by lazy { LinkSources(libraryStore.repository()) }

    /** Work that must outlive a screen (saving the session, writing history), never the main thread. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** user_settings.db: notes, highlights, `userData.history` and `userData.favorites`. Opened off the main thread first. */
    val userData: UserDataStore by lazy { UserDataStore(this) }

    /** The reader's bridge to the history and favorites (desktop recording rules). */
    val history: ReadingHistory by lazy { ReadingHistory(this) }

    /** The desktop Lucene search on the library's prebuilt indexes; opened on first use, off the main thread. */
    val search: SearchService by lazy { SearchService(libraryStore) }

    /** The library read for what the repository has no query for (Pardes desktop's LibraryReader), on its own connection. */
    private val libraryReader: LibraryReader by lazy { LibraryReader { libraryStore.driver() } }

    /**
     * The library's links that no repository query reads (Pardes desktop's LibraryLinks): the verses the Talmud quotes,
     * the notes' marks, the references pane's other links, a book's links where its flags say none.
     */
    val libraryLinks: LibraryLinks by lazy { LibraryLinks(libraryReader) }

    /** The library's lines by their heRef, as Sefaria's data names them (Pardes desktop's SefariaLines). */
    val sefariaLines: SefariaLines by lazy { SefariaLines(libraryReader) }

    /** Where the places a biography mentions are in the library (Pardes desktop's BiographyPlaces). */
    val biographyPlaces: BiographyPlaces by lazy { BiographyPlaces(libraryReader) }

    /** The open book's related books and their places, and the one each tab reads (Pardes desktop's RelatedBooks). */
    val relatedBooks: RelatedBooks by lazy { RelatedBooks(libraryReader) { libraryStore.repository() } }

    /** The sources the first results of a search link to, for the area beside them (Pardes desktop's CommonSourcesReader). */
    val commonSources: CommonSourcesQueries by lazy { CommonSourcesQueries(libraryReader) { null } }

    /** Pardes desktop's feedback: the grades given to results, their sending to the build's service, and by itself. */
    val feedbackStore: SearchFeedbackStore by lazy { SearchFeedbackStore(userData.db) }
    val feedbackSender: FeedbackSender by lazy {
        FeedbackSender(appSettings, userData.db, FeedbackService(FeedbackHttp(), BuildConfig.FEEDBACK_URL))
    }
    val feedbackAutoSender: FeedbackAutoSender by lazy { FeedbackAutoSender(appSettings, feedbackSender) }

    /** Where a search's grades go: the store, the history's key of a search, the semantic model beside the library. */
    val searchFeedbackSink: SearchFeedbackSink by lazy {
        SearchFeedbackSink(feedbackStore, userData.history::searchKey) {
            libraryStore.libraryDir?.let { (InstalledPack.read(it) as? InstalledPack.InUse)?.model }
        }
    }

    /** Pardes desktop's PDF books: the user's folders of PDFs and their books, in the user database (PdfBookStore). */
    val pdfBookStore: PdfBookStore by lazy { PdfBookStore(this, userData.db) }

    /** Pardes desktop's scans of the Talmud's tractates: the folder of scans the user picked, and each tractate's file. */
    val dafScans: DafScans by lazy { DafScans(this) }

    private val _mediaChanges = MutableStateFlow(0)

    /** Counts memory cards put in or taken out, for the screens that list or wait for a card. */
    val mediaChanges: StateFlow<Int> = _mediaChanges.asStateFlow()

    /** Settings asked for the library update flow (an update from files, or a full download) over the running app. */
    val manualLibraryUpdate = MutableStateFlow(false)

    /**
     * A semantic pack staged in the settings goes in at the first start of a process that finds the library (MainActivity),
     * before the search opens: never under a search that holds the model and the index open.
     */
    val semanticPackSwapPending = AtomicBoolean(true)

    private var startedActivities = 0

    /** An activity of the app is on screen. */
    val isInForeground: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        SemanticSearchSupport.init(this)
        libraryStore = LibraryStore(this)
        prefs = AppPrefs(this)
        // The links Pardes adds to the texts, as desktop's main.kt gives them the library's links
        TextLinks.library = libraryLinks
        // Sefaria's data beside the library (Pardes desktop's pack): where its file is
        SefariaData.libraryDir = { libraryStore.libraryDir }
        registerActivityLifecycleCallbacks(ForegroundTracker())
        registerCardReceiver()
    }

    /**
     * Starts the app again from its launcher activity (a fresh process: every handle on the library is reopened), or,
     * with no activity on screen, only ends the process, as Android may not let a background app open an activity.
     */
    fun restart() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (isInForeground && launch != null) startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }

    /** Set once a card's removal has started the app again: the same removal's later broadcasts do nothing more. */
    private val restartingForCard = AtomicBoolean(false)

    /**
     * Android's media broadcasts for memory cards. Any of them re-reads the places the library can be in. When the card
     * this process opened the library from is being taken out, the library is closed first (Android ends a process that
     * keeps files open on a card it unmounts) and the app starts again, once, on the screen that asks for the card. A
     * process that never opened the library there (one showing that screen, or the onboarding) keeps running.
     */
    private fun registerCardReceiver() {
        val filter = IntentFilter().apply {
            CARD_GONE_ACTIONS.forEach(::addAction)
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addDataScheme("file")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val volume = intent.data?.path?.let(::File)
                val holdsLibrary = volume != null && intent.action in CARD_GONE_ACTIONS &&
                    libraryStore.openedFrom?.path?.startsWith(volume.path + "/") == true
                libraryStore.refreshLocations()
                _mediaChanges.update { it + 1 }
                if (!holdsLibrary || !restartingForCard.compareAndSet(false, true)) return
                val pending = goAsync()
                appScope.launch {
                    runCatching { search.close() }
                    runCatching { libraryStore.close() }
                    pending.finish()
                    restart()
                }
            }
        }
        // System broadcasts reach a receiver that is not exported. ContextCompat: RECEIVER_NOT_EXPORTED is API 33, and
        // only the compat call keeps it unexported before it.
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private inner class ForegroundTracker : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            startedActivities++
        }

        override fun onActivityStopped(activity: Activity) {
            startedActivities = (startedActivities - 1).coerceAtLeast(0)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    companion object {
        /**
         * The app, for desktop's code that Android compiles as it is and that reaches what desktop has without a context
         * (its databases folder, its resources): Android's side of it is in android/desktop/.
         */
        lateinit var instance: ZayitApplication
            private set

        private val CARD_GONE_ACTIONS = setOf(
            Intent.ACTION_MEDIA_EJECT,
            Intent.ACTION_MEDIA_UNMOUNTED,
            Intent.ACTION_MEDIA_BAD_REMOVAL,
            Intent.ACTION_MEDIA_REMOVED,
        )
    }
}

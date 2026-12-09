import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.sqlDelight)
    id("pardes.compose-vector-moves")
}

// SeforimLibrary as desktop Zayit 0.6.12 builds it: the repository's SeforimLibrary submodule (4f07145, 0.6.11's too), the same
// checkout the desktop app and the shared modules build with.
val seforimLibrary = rootDir.resolve("../SeforimLibrary")
// Other shared sources reused as-is from the desktop project.
val desktopRoot = rootDir.resolve("..")

// The one generator-common file the delta updater shares with the producer (patch table order and keys), copied on
// its own: its source folder is mostly JDBC tooling that is not compiled here.
val syncPatchTables by tasks.registering(Sync::class) {
    from(seforimLibrary.resolve("generator/common/src/jvmMain/kotlin")) {
        include("io/github/kdroidfilter/seforimlibrary/common/patch/PatchTables.kt")
    }
    into(layout.buildDirectory.dir("generated/deltaPatchTables"))
}

// Pardes desktop's semantic search files that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): the query
// cleaner, the passages, the precedence of the earlier level, the embedding interface, the query model of one index for
// two models (JointEmbeddingProvider), a model's passage table and its rule (PassageTable, PassagePicks), the lines
// found by meaning alone counted into the facets (MeaningFacets), a session's list shown in part (SessionViews) and its
// passages stopped when it closes (Refining), the open model's manifest, tokenizer and ONNX provider (OpenModelSpec,
// HfTokenizer, OnnxEmbeddingProvider, with the legacy model's WordPieceTokenizer and HebrewNormalizer), the pack's names
// and manifest fields, the pack in use, waiting and released (InstalledPack, PendingSemanticPack, SemanticPackReleases),
// the release lists as read lately (ReleaseLists), and the helpers they use (runSuspendCatching, the bundle's part
// names and manifest), and the search itself: the books' levels and the lines beside the index (BookLevels), the
// search by meaning (IndependentSemanticSearch) fused with the words' (HybridSearchEngine), and the vector index's
// commit (VectorIndexBuilder's readInfo; its build is desktop tooling, never run here). What desktop has without a
// context, Android gives in src/androidMain/.../android/desktop: the pending pack's folder, the connections, the user
// agent, the library read through the app's connection (LibraryLinesBeside) and the indexes opened without mapping
// (IndexDirectory: java.lang.foreign is not on Android). The pack's installer has an Android variant in
// src/androidMain/.../android/search/semantic/pack, with a header naming its changes.
val desktopApp = rootDir.resolve("../SeforimApp/src/jvmMain/kotlin")
val syncDesktopSemantic by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/search/semantic/OpenModelCleaner.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/Passages.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/LevelPrecedence.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/EmbeddingProvider.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/JointEmbeddingProvider.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/PassageTable.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/PassagePicks.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/MeaningFacets.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/SessionViews.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/Refining.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/OpenModelSpec.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HfTokenizer.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/OnnxEmbeddingProvider.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/WordPieceTokenizer.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HebrewNormalizer.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/BookLevels.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/IndependentSemanticSearch.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEngine.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/VectorIndexBuilder.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/SemanticPack.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/InstalledPack.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/PendingSemanticPack.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/SemanticPackReleases.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/downloads/ReleaseLists.kt",
            "io/github/kdroidfilter/seforimapp/core/coroutines/CoroutineUtils.kt",
            "io/github/kdroidfilter/seforimapp/features/onboarding/extract/BundleParts.kt",
            "io/github/kdroidfilter/seforimapp/features/onboarding/extract/BundleManifest.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopSemantic"))
}

// Desktop's search-bar logic that compiles on Android unchanged (SeforimApp/src/jvmMain, as-is): the categories the typed
// text names (CategorySuggestions, with the names' comparison key it uses), the commentaries on a book of one time
// searched as a category (CommentaryGroups: "ראשונים על בבא בתרא"), the results listed in the library's order
// (CatalogOrderSearch, with its facets counted once, RecentFacets), the books of an author named as typed (AuthorBooks),
// a category's base books (BaseBooks), how
// authors' names are shown and matched (AuthorNames), the book or author a query names, with the book's details
// (Zayit's SearchEntityFinder and BookDetailsLoader, the search's panel and the book's details pane), and the books
// and authors found by name
// (framework/search/titles: the title index, its reading of names and acronyms, after Klei Kodesh's Kitvei Hakodesh, and
// its loader, given the library's rows by android/search/TitleIndex.kt), the typed references (ReferenceParser,
// ReferenceResolver), the results' snippets (RepositorySnippetSourceProvider), and the area beside the results: the
// sources its first results link to (CommonSources) and the things its query names, one person's faces together
// (SearchFacets), with Sefaria's person and topic it names and a source as a result (SefariaNamed, apart from the
// area's drawing), a search's marks, the library's shape they follow and the tabs that show their tree of books
// (SearchMarks, apart from the tree's drawing), the grades given to results (SearchFeedbackStore), the modes a search
// reads its text in (SearchModes:
// the home page's choice for the next one is kept in Android's preferences, by android/desktop/SearchModeSettings.kt),
// and where a search runs: desktop's SearchScope, of its
// navigation module (Android's own until 2026-12-02: SessionStore reads a session saved with it), and the area's reading
// of the links (CommonSourcesQueries), through desktop's LibraryReader, which Android gives in
// src/androidMain/.../android/desktop (the app's connection), the bar's picked books and categories (ScopeItems), and
// Pardes's dictionary (PardesLexicon: lexical.db with no base without forms, each word's commonest forms first, and its
// defective spellings), built through desktop's LexiconConnection, which Android gives on its own SQLite.
val syncDesktopSearch by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/search/domain/CategorySuggestions.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/SearchKey.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/AuthorNames.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/SearchEntityFinder.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/BookDetailsLoader.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/titles/TitleText.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/titles/TitleAbbreviations.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/titles/BookTitleIndex.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/titles/BookTitleIndexLoader.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/BaseBooks.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/CommentaryGroups.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/AuthorBooks.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/CatalogOrderSearch.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/RecentFacets.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/CommonSources.kt",
            "io/github/kdroidfilter/seforimapp/features/search/area/SearchFacets.kt",
            "io/github/kdroidfilter/seforimapp/features/search/area/SefariaNamed.kt",
            "io/github/kdroidfilter/seforimapp/features/search/SearchMarks.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/reference/ReferenceParser.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/reference/ReferenceResolver.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/RepositorySnippetSourceProvider.kt",
            "io/github/kdroidfilter/seforimapp/core/feedback/SearchFeedbackStore.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/SearchModes.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/CommonSourcesQueries.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/ScopeItems.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/PardesLexicon.kt",
        )
    }
    from(rootDir.resolve("../navigation/src/commonMain/kotlin")) {
        include("io/github/kdroidfilter/seforim/tabs/SearchScope.kt")
    }
    into(layout.buildDirectory.dir("generated/desktopSearch"))
}

// Pardes desktop's reader files that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): a copy of the words
// alone (LettersOnly), the diacritics modes, the Hebrew-aware matching of the finds and the diacritics of each root
// category (Zayit's DiacriticsMode, HebrewSearch and CategoryDisplaySettingsStore), the user's highlights and notes in
// their stores, the ranges a selection covers, the backgrounds of the finds and highlights and the notes' underlines
// (Zayit's HighlightStore, NoteStore, HighlightSelectionResolver, Highlighting and Notes), the visit history and the
// favorites the reader records and stars (Zayit's HistoryStore, with Pardes desktop's search scopes, and
// FavoritesStore, which below Android 11 write through the bundled SQLite: UserDataStore), the contents' search
// (Zayit's TocSearch, its result in src/androidMain/.../android/desktop/TocFilterResult.kt), the find in a whole book
// and the lines it found (Zayit's BookFindMatches, and FoundLines, the lines of Pardes desktop's results pane; a
// library without its full-text index is scanned: NoTextIndex, in .../android/ui/reader/SmartFind.kt), the pane's rows
// (FindRows: the lines under the entries of the contents, each with its piece, the rows its search keeps, and a PDF
// book's matches under its bookmarks, PdfOutlineEntry), a PDF book's bookmarks as its contents (PdfOutlineToc), the
// find in a PDF book's pages, its matches' boxes and their marks (PdfFind, with PdfFindListing, what the pane reads of
// it), the commentator the commentaries' pages stay on from
// line to line (KeptCommentator), the selection's bars (SelectionBarLogic), the commentators a book's lines show and
// the reader's default ones (CommentatorSelection, CommentatorDefaults, with Zayit's CommentatorGroup and
// LineConnectionsSnapshot), the passages of a line that commentaries explain and where each base book's anchors lead
// (Zayit's CommentSegments and CommentAnchorTargets, their tables class-path resources as on desktop:
// DesktopJavaResources), and the links Pardes adds to the texts (quotelinks, TextLinks): from the library's own
// links, the verses the Talmud quotes (VerseQuotes, VerseLinks) and the marks of the notes (NoteLinks), and from
// Sefaria's data the sages' names (SageLinks), with the catalog's category ids they read (CatalogPresets, in
// SeforimApp/src/commonMain), and the library's links no repository query reads (LibraryLinks), through LibraryReader;
// the keys of the book tree and of the contents (TreeKeys, on the window's FocusStops, syncDesktopTabs); the
// commentators a tab shows in panes of their own, kept by name (DetachedCommentators), and their panes' ids
// (CommentatorPaneId), by which a tablet docks them; the source a link of the texts was followed to in each tab, read in
// the tab's link pane (LinkSources, request 114 of stage 3), with the tabs' state and destinations its linkPaneTab reads
// (TabsState, TabsDestination and TabType, of the navigation module; Android reads a link in the tab it was tapped in).
// Where Android differs, its files in src/androidMain/.../android/desktop declare desktop's names: the library's
// categories (LibraryCategories, the app's own), a commentator's name beside its book (CommentatorNames, the
// reader's), a tree in a pane (TreePaneFocus, Android's window has no focus keys between its panes) and a list's row
// brought into view (RevealItem, a copy of Zayit's PaneSearch.kt's). Sefaria's SefariaWindows has an Android variant
// in src/androidMain/.../android/sefaria.
val syncDesktopReader by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/core/LettersOnly.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/DiacriticsMode.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/HebrewSearch.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/Highlighting.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/Notes.kt",
            "io/github/kdroidfilter/seforimapp/core/settings/CategoryDisplaySettingsStore.kt",
            "io/github/kdroidfilter/seforimapp/core/annotations/HighlightStore.kt",
            "io/github/kdroidfilter/seforimapp/core/annotations/NoteStore.kt",
            "io/github/kdroidfilter/seforimapp/core/annotations/HighlightSelectionResolver.kt",
            "io/github/kdroidfilter/seforimapp/core/history/HistoryStore.kt",
            "io/github/kdroidfilter/seforimapp/core/favorites/FavoritesStore.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/usecases/TocSearch.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/usecases/BookFindMatches.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/find/FoundLines.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/find/FindRows.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PdfOutlineEntry.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PdfOutlineToc.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PdfFind.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/find/PdfFindListing.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/panels/bookcontent/views/KeptCommentator.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/panels/bookcontent/views/SelectionBarLogic.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/CommentatorGroup.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/LineConnectionsSnapshot.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/CommentatorSelection.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/CommentatorDefaults.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/segments/CommentSegments.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/segments/CommentAnchorTargets.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/QuoteLinksFeature.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/VerseQuotes.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/VerseLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/NoteLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/SageLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/TextLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/references/LibraryLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/components/TreeKeys.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/DetachedCommentators.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/panes/CommentatorPaneId.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/links/LinkSources.kt",
        )
    }
    from(rootDir.resolve("../SeforimApp/src/commonMain/kotlin")) {
        include("io/github/kdroidfilter/seforimapp/catalog/CatalogPresets.kt")
    }
    from(rootDir.resolve("../navigation/src/commonMain/kotlin")) {
        include(
            "io/github/kdroidfilter/seforim/tabs/TabsState.kt",
            "io/github/kdroidfilter/seforim/tabs/TabsDestination.kt",
            "io/github/kdroidfilter/seforim/tabs/TabTitleUpdateManager.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopReader"))
}

// Pardes desktop's Sefaria data that compiles on Android unchanged (SeforimApp/src/jvmMain, as-is): its file beside the
// library (SefariaDb), its topics, sages and sugyot, and a line's (SefariaData), the library's folder given by
// ZayitApplication, the library's lines it names (SefariaLines), its pack: the release chosen, downloaded beside the
// library and offered at start (SefariaPack), what its windows read of a line and of the data (SefariaReading), a
// topic's sources listed as a line's places (TopicPlaces), whether a book has topics (BookTopics), a source read in
// place below its list, what is shown and the keys (SourcePeek), and the persons of the persons' tool, Sefaria's and
// abaye's cards as one (People).
// Where Android differs, its files in src/androidMain/.../android/desktop declare desktop's names: the file's
// connection (SefariaConnection, Android's own SQLite), the library's (LibraryReader, the app's connection), the
// downloads (HttpFileDownloader), the places listed (ReferencesNames, the port's) and the graph (AppGraph). Its other
// files have Android variants in src/androidMain/.../android/sefaria.
val syncDesktopSefaria by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/sefaria/SefariaData.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/SefariaDb.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/SefariaLines.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/SefariaReading.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/pack/SefariaPack.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/topics/TopicPlaces.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/topics/BookTopics.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/SourcePeek.kt",
            "io/github/kdroidfilter/seforimapp/features/sefaria/sages/People.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopSefaria"))
}

// Pardes desktop's biographies that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): abaye's bundle and its
// cards, read beside the library (Biographies), their download from his releases, checked against their SHA256SUMS
// (BiographiesPack), the places a card mentions, read from its texts (MentionWords, MentionNames, MentionRefs) and found
// in the library (BiographyPlaces, through LibraryReader), and a card's texts with their links (BiographyTexts). The
// card's parts on its person's page are drawn by Android's own BiographyCard, in the persons' tool (SagesWidget), the
// download's card by its BiographiesPackCard.
val syncDesktopBiographies by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/biographies/Biographies.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/BiographiesPack.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/BiographyPlaces.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/BiographyTexts.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/MentionNames.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/MentionRefs.kt",
            "io/github/kdroidfilter/seforimapp/features/biographies/MentionWords.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopBiographies"))
}

// Pardes desktop's related books that compile on Android unchanged (SeforimApp/src/jvmMain, as-is, request 115 of its
// stage 3): the list's types (RelatedList), its rows as a tree (RelatedRow), its queries on the library's links, through
// LibraryReader (RelatedLinks), the rules a book is judged based on another by (RelatedRules), and what each tab lists
// and reads in its pane (RelatedReadings). The list is read by Android's own RelatedBooks (src/androidMain/.../android/data,
// desktop's CommentariesUseCase grouping it there, CommentatorGrouping here), and drawn by its RelatedBooksPane and
// RelatedBookPane.
val syncDesktopRelated by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedList.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedReadings.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedRow.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedRules.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopRelated"))
}

// Pardes desktop's settings files that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): the typed settings
// (core/settings/Setting.kt, Zayit's), what a start offers for download, the settings opened on it (StartOffers,
// SemanticPackPrompt), which MainActivity runs once the start is Ready, with one window and the session in, the fonts
// the user added (UserFonts, Settings › גופנים, and what adding one came to, FontAddResult) and the feedback (features/settings/feedback: the package, its sending,
// the service, the automatic sending, and the other apps' searches, which a phone never finds; Zayit's AppScope for
// their Metro annotations) and the hints closed or hidden for good (HintSettings, whose banner and card Android draws in
// src/androidMain/.../android/ui/settings/HintBanner.kt). Where Android differs, its files in src/androidMain/.../android/desktop declare desktop's
// names: the settings they read (AppSettings, on Android's preferences), the settings' pages (SettingsDestination,
// Android's SettingsPage), the library's folder (LibraryLocation, LibraryStore's), whether the device runs the semantic
// search (SemanticSearchDevice), the feedback service's calls (FeedbackHttp, on HttpURLConnection), the network coming
// back (NetworkWatch, told by the system), the app's version (Nucleus's UpdaterConfig, the package's), another app's
// files (BrandLibraries, none) and the fonts' files (UserFontFiles: Android's Typeface, and the files' own tables).
val syncDesktopSettings by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/core/presentation/typography/UserFonts.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/fonts/FontAddResult.kt",
            "io/github/kdroidfilter/seforimapp/core/settings/Setting.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/downloads/StartOffers.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/semantic/SemanticPackPrompt.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/FeedbackAutoSender.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/FeedbackPackage.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/FeedbackSender.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/FeedbackService.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/OtherAppLedger.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/feedback/OtherAppSearches.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/hints/HintSettings.kt",
            "io/github/kdroidfilter/seforimapp/framework/di/AppScope.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopSettings"))
}

// Pardes desktop's daf view (צורת הדף) that compiles on Android unchanged (SeforimApp/src/jvmMain, as-is): a tractate's
// layout file and its folder (DafLayout), the index of a tractate's amudim (DafIndex), the reviews' files the layouts'
// folder reads (DafReview), the layouts' download (DafDownloads), an amud's words tied to the library (DafAmudLinks) with
// the Gemara's words a dibbur quotes (DafLemmas) and a selection's place in the library (DafAnchors, LocatedSelection),
// the amudim two a row (DafSpreads), an amud's setting into its runs of lines (DafSetting) and its drawing (DafPage, a
// finger's gestures in TouchGesture), how it marks the tab's selection (DafSelectionMarks), its links, its marks' colors
// and what a click selects (DafAmudMarks, apart from its drawing), the scans' files (ScanNames, ScanSource), a book's
// own pages: their text (BookDafSource), their style and settings (BookDafStyle), their setting in bands (BookDafBands,
// BookDafBandsPage, BookDafMeasures) or around the text (DafAroundSetter), their pieces, columns and places
// (BookDafPieces, BookDafLayout, BookDafPlaces) and the find in their commentators (BookDafFind), the find in a
// tractate's comments on the daf (DafFindComments), a commentary's tab opening its tractate's daf at its comment
// (DafCommentary), and the pages' fits in their view, of the daf, a book's pages and a PDF book (PageFit, of desktop's
// features/pdf). Where Android differs, its files in src/androidMain/.../android/desktop declare desktop's names: the
// text's motion (DafTextMotion, animated for the zoom), a scan's file (ScanFile, a document's uri), the downloads
// (HttpFileDownloader), the zoom's ends, the pages' widths and the typed settings (AppSettings), what DafCommentary and
// BookDafStyle read of desktop's graph (AppGraph, LocalAppGraph: the app's own), and where a note being written is
// anchored (NoteDraftAnchor, the reader's). The views are Android's own drawing, in .../android/daf.
val syncDesktopDaf by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafLayout.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafIndex.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafReview.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafDownloads.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafAmudLinks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafLemmas.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafAnchors.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/panels/bookcontent/views/LocatedSelection.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafSpreads.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafSetting.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafPage.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/TouchGesture.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafSelectionMarks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafAmudMarks.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/ScanNames.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/ScanSource.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafSource.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafStyle.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafBands.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafBandsPage.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafLayout.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafMeasures.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafPieces.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafPlaces.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafFind.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafFindComments.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafAroundSetter.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafCommentary.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PageFit.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopDaf"))
}

// Pardes desktop's open smart siddur (addons/siddur/open, built on siddur-open, SeforimOpenSiddur's engine by Ariel Daniely):
// the engine as Pardes copies it (siddur-open/, its README), the library's own siddurim read as its sources
// (LibrarySiddurSource), the book's items, its contents and the place kept when the book changes (SiddurItems), and its
// lines' text, links and marks (SiddurLines), unchanged. Its screen is drawn again in src/androidMain/.../android/siddur,
// with the Android variants of the engine's two files that call Java newer than Android 8 (AmudAnnotations:
// java.util.HexFormat; CorpusSections: List.removeLast).
val syncDesktopSiddur by tasks.registering(Sync::class) {
    from(rootDir.resolve("../siddur-open/src/main/kotlin")) {
        exclude(
            "io/github/kdroidfilter/seforimapp/siddur/AmudAnnotations.kt",
            "io/github/kdroidfilter/seforimapp/siddur/CorpusSections.kt",
        )
    }
    from(rootDir.resolve("../SeforimApp/addons/siddur/open/kotlin")) {
        include(
            "io/github/kdroidfilter/seforimapp/features/siddur/LibrarySiddurSource.kt",
            "io/github/kdroidfilter/seforimapp/features/siddur/SiddurItems.kt",
            "io/github/kdroidfilter/seforimapp/features/siddur/SiddurLines.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopSiddur"))
}

// Pardes desktop's Home files that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): the catalog row's
// titles and books (Zayit's core/catalog/CatalogAccess, on the catalog that
// src/androidMain/.../android/data/LibraryCatalog.kt reads), the daily study plans' store (core/study/StudyPlanStore),
// the reckoning of their parts and of a plan as its card shows it, and its editor's fields
// (features/home/widgets/study: StudyParts, StudyBooks, StudyPeriods, ShownPlan, PlanFields), the learning split's
// reckoning (features/home/widgets/library/LearningSplit), Klei Kodesh's data for the dictionary card
// (KleiKodeshDictionary, on Android's dictionaries, which src/androidMain/.../android/desktop/DictionaryNames.kt gives
// at desktop's names, its pack a class-path resource as on desktop, DesktopJavaResources), the aliyos of Shnayim Mikra
// ticked in the user DB (Zayit's core/shnayimmikra/ShnayimMikraStore), the daily limudim (Zayit's
// features/home/widgets/luach/LimudCycles, their schedules in LimudSchedules, a class-path resource as on desktop,
// DesktopJavaResources) and what the luach widgets show (Zayit's LuachData: the limudim's places, the day's tefila, the
// coming events, the next zmanim and the molad, on Android's zmanim and week of Shnayim Mikra, which
// src/androidMain/.../android/desktop gives at desktop's names: EarthWidgetZmanimNames.kt, ZmanimWidgetNames.kt,
// LuachNames.kt), a widget's own settings (Zayit's WidgetSettings, on desktop's typed settings, syncDesktopSettings,
// in AppSettings, which Android gives in src/androidMain/.../android/desktop), the Home's grid
// (Zayit's CellLayout: its cells, a widget's limits and the areas a drag or a resize finds) and its arrange action
// (Zayit's ArrangeLayout, with Pardes's ArrangeInGroups past 20 widgets), on Android's widgets, which
// src/androidMain/.../android/desktop/HomeWidgetGrid.kt gives at desktop's names. The widgets, their cards and the
// study plans' editor are drawn again in src/androidMain/.../android/ui/home/widgets.
val syncDesktopHome by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/core/catalog/CatalogAccess.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/WidgetSettings.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/CellLayout.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/ArrangeLayout.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/ArrangeInGroups.kt",
            "io/github/kdroidfilter/seforimapp/core/study/StudyPlanStore.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/StudyParts.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/StudyBooks.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/StudyPeriods.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/ShownPlan.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/PlanFields.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/library/LearningSplit.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/library/KleiKodeshDictionary.kt",
            "io/github/kdroidfilter/seforimapp/core/shnayimmikra/ShnayimMikraStore.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LimudCycles.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LimudSchedules.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LuachData.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopHome"))
}

// Zayit's earth widget's plain math and data (earthwidget/src/commonMain, as-is): the Sun's place and its light on the
// globe (SolarPositionCalculator), the Moon's and the Sun's ephemeris (EarthEphemeris), the rendering's constants, math,
// types and geometry they use, and the Kiddush Levana opinions and the window's data (KiddushLevanaData). Desktop draws
// the Earth, sky and solar-system widgets with Filament (3D); Android draws them again in 2D in
// src/androidMain/.../android/ui/home/widgets, with the rest of their astronomy, which desktop keeps in its views and
// scenes (Ephemeris.kt).
val syncDesktopEarth by tasks.registering(Sync::class) {
    from(desktopRoot.resolve("earthwidget/src/commonMain/kotlin")) {
        include(
            "io/github/kdroidfilter/seforimapp/earthwidget/EarthRenderingConstants.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/EarthRenderingMath.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/EarthRenderingTypes.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/EarthRenderingGeometry.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/EarthEphemeris.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/SolarPositionCalculator.kt",
            "io/github/kdroidfilter/seforimapp/earthwidget/KiddushLevanaData.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopEarth"))
}

// Pardes desktop's window files that compile on Android unchanged (SeforimApp/src/jvmMain, as-is): what a tab shortcut
// does (TabKeyAction, which the shell's KeyShortcuts reads), the keys of Ctrl+Tab's list of the tabs (TabSwitcherKeys,
// which the shell's TabSwitcher reads) and those of Ctrl+L's search from anywhere (SearchAnywhereKeys, which the
// shell's SearchAnywhere reads), two tabs side by side (TabSplits, a workspace's pair as a window's, which the shell's
// TabHost lays out, and TabSplitShapes, its halves' widths and its two tabs joined in the strip), and the parts of a
// window the focus keys stop at (FocusStops, which the trees' keys read: TreeKeys).
val syncDesktopTabs by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/core/presentation/window/TabKeyAction.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/tabs/TabSwitcherKeys.kt",
            "io/github/kdroidfilter/seforimapp/framework/desktop/TabSplits.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/tabs/TabSplitShapes.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/window/FocusStops.kt",
            "io/github/kdroidfilter/seforimapp/features/search/SearchAnywhereKeys.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopTabs"))
}

// Desktop's tables of the user database (SeforimApp/src/commonMain/sqldelight, as-is), in the same user_settings.db, so
// that a backup moves them between the two: Zayit's notes, highlights, visit history, favorites, shnayim mikra and root
// categories' diacritics (the same since 0.6.1, so that a desktop file imported with --with-notes is read as it is;
// their two UPSERTs run below Android 11 through the bundled SQLite, UserDataStore), and Pardes desktop's:
// the reader's default commentators, the daily study plans, the search results' grades and the user's PDF books and
// their folders.
val syncDesktopUserSchema by tasks.registering(Sync::class) {
    from(rootDir.resolve("../SeforimApp/src/commonMain/sqldelight")) {
        include(
            "io/github/kdroidfilter/seforimapp/db/UserNotes.sq",
            "io/github/kdroidfilter/seforimapp/db/UserHighlights.sq",
            "io/github/kdroidfilter/seforimapp/db/VisitHistory.sq",
            "io/github/kdroidfilter/seforimapp/db/Favorites.sq",
            "io/github/kdroidfilter/seforimapp/db/ShnayimMikra.sq",
            "io/github/kdroidfilter/seforimapp/db/CategoryDisplaySettings.sq",
            "io/github/kdroidfilter/seforimapp/db/CommentatorDefaults.sq",
            "io/github/kdroidfilter/seforimapp/db/StudyPlans.sq",
            // The grades given to search results, and the other apps' rows (Pardes desktop's feedback)
            "io/github/kdroidfilter/seforimapp/db/SearchFeedback.sq",
            // The user's PDF books and their folders (Pardes desktop's PdfBookStore)
            "io/github/kdroidfilter/seforimapp/db/PdfBooks.sq",
            "io/github/kdroidfilter/seforimapp/db/PdfFolders.sq",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopUserSchema"))
}

// SQLDelight reads its folders without the task that fills one
tasks.matching { it.name.endsWith("UserSettingsDbInterface") || it.name.endsWith("UserSettingsDbMigration") }.configureEach {
    dependsOn(syncDesktopUserSchema)
}

// Desktop's region lists (features/zmanim/data, as-is): their names are the stored region values, shared with desktop.
val syncDesktopZmanim by tasks.registering(Sync::class) {
    from(desktopApp) {
        include(
            "io/github/kdroidfilter/seforimapp/features/zmanim/data/Cities.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/desktopZmanim"))
}

// Desktop's semantic tests that run on the port unchanged (SeforimApp/src/jvmTest): the fusion's leaders and quotes, its
// weights (word for word, short dense lines, the window), the dense walk started again out of a trap of repeated lines,
// the passages stopped with their session, the precedence by level, the passages, a model's passage table, its rule and
// the passage a page shows in bold with it, the fallback to words alone, the lines found by meaning alone in the facets,
// the swap of a staged pack at the next start, and the choice of the pack among the releases.
val desktopTests = rootDir.resolve("../SeforimApp/src/jvmTest/kotlin")
val syncDesktopSemanticTests by tasks.registering(Sync::class) {
    from(desktopTests) {
        include(
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEngineKeepLeadersTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEngineFallbackTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEngineDenseTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEngineFusionTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/DenseTrapTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/RefiningTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/MeaningFacetsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/LevelPrecedenceTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/PassagesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/PassageTableTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/PassagePicksTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/HybridSearchEnginePassagesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/JointEmbeddingProviderTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/PendingSemanticPackTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/SemanticPackReleasesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/semantic/pack/PackFixtures.kt",
            "io/github/kdroidfilter/seforimapp/features/settings/semantic/SemanticPackPromptTest.kt",
            // What a start offers, and the pages it opens the settings on (syncDesktopSettings)
            "io/github/kdroidfilter/seforimapp/features/settings/downloads/StartOffersTest.kt",
            // The search bar's category suggestions, and its books and authors by name (syncDesktopSearch)
            "io/github/kdroidfilter/seforimapp/features/search/domain/CategorySuggestionsTest.kt",
            "io/github/kdroidfilter/seforimapp/framework/search/titles/BookTitleIndexTest.kt",
            // A category's base books (BaseBooks), and a book's commentaries of one time (CommentaryGroups)
            "io/github/kdroidfilter/seforimapp/features/search/domain/BaseBooksTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/CommentaryGroupsTest.kt",
            // The results in the library's order (CatalogOrderSearch, RecentFacets)
            "io/github/kdroidfilter/seforimapp/features/search/domain/CatalogOrderSessionTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/domain/RecentFacetsTest.kt",
            // The books of an author named as typed (AuthorBooks)
            "io/github/kdroidfilter/seforimapp/features/search/domain/AuthorBooksTest.kt",
            // The area beside the results: its sources, a source as a result and its query's faces (syncDesktopSearch)
            "io/github/kdroidfilter/seforimapp/features/search/domain/CommonSourcesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/area/AreaSourcesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/area/SearchFacetsTest.kt",
            // Chrome's tab shortcuts, Ctrl+Tab's list of the tabs, the parts of a window the focus keys stop at, and
            // where Ctrl+L's search from anywhere opens what it finds (syncDesktopTabs)
            "io/github/kdroidfilter/seforimapp/core/presentation/window/TabKeysTest.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/tabs/TabSwitcherTest.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/window/FocusStopsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/search/SearchAnywhereKeysTest.kt",
            // The daily study plans' store and parts, the learning split, Klei Kodesh's dictionaries, Shnayim Mikra's
            // ticks, and Zayit's tests of the daily limudim, their schedules and the luach's data (syncDesktopHome)
            "io/github/kdroidfilter/seforimapp/core/study/StudyPlanStoreTest.kt",
            "io/github/kdroidfilter/seforimapp/core/shnayimmikra/ShnayimMikraStoreTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/study/StudyPartsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/library/LearningSplitTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/library/KleiKodeshDictionaryTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LimudCyclesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LimudSchedulesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/home/widgets/luach/LuachDataTest.kt",
            // The reader's copy of the words alone, the diacritics and the finds' matching, the ranges a selection's
            // highlight covers, the history's search scopes, the contents' search, the find in a whole book and its
            // results pane's rows and search, a PDF book's bookmarks as its contents and the find in its pages, the
            // reader's commentator kept from line to line, its selection's bars and the commentators a book's lines
            // show, with Zayit's tests of their groups, of a line's connections and of its commentary passages, the
            // keys of the book tree and of the contents, and the commentators in panes of their own (syncDesktopReader)
            "io/github/kdroidfilter/seforimapp/core/LettersOnlyTest.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/DiacriticsModeTest.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/HebrewSearchTest.kt",
            "io/github/kdroidfilter/seforimapp/core/presentation/text/FindWordBreaksTest.kt",
            "io/github/kdroidfilter/seforimapp/core/annotations/HighlightSelectionResolverTest.kt",
            "io/github/kdroidfilter/seforimapp/core/history/HistoryStoreTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/usecases/TocSearchTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/usecases/BookFindMatchesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/find/FindRowsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/find/FindResultsSearchTest.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PdfOutlineTocTest.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PdfFindTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/panels/bookcontent/views/KeptCommentatorTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/BookContentViewLogicTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/CommentatorSelectionTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/CommentatorGroupTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/LineConnectionsSnapshotTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/segments/CommentSegmentsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/ui/components/TreeKeysTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/state/DetachedCommentatorsTest.kt",
            // The verses the Talmud quotes, the notes' marks and the sages' names as links (syncDesktopReader)
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/VerseQuotesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/NoteLinksTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/quotelinks/SageLinksTest.kt",
            // A link of the texts read in the link pane of the tab it was followed in (syncDesktopReader)
            "io/github/kdroidfilter/seforimapp/features/bookcontent/links/LinkSourcesTest.kt",
            // The places a biography mentions, read from its texts (syncDesktopBiographies)
            "io/github/kdroidfilter/seforimapp/features/biographies/MentionRefsTest.kt",
            // The related books' rules, their tree's rows, and what each tab lists and reads in its pane (syncDesktopRelated)
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedReadingsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedRowsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/related/RelatedRulesTest.kt",
            // The daf view: its tractates' index, a dibbur's words in the Gemara, the page's links and marks, the amudim
            // two a row, the find in its comments, the reviews' files and the layouts' folder; a book's own pages' bands,
            // layout, fit to the view's width, places and find, the pages' fits in their view (syncDesktopDaf and its
            // Android variants)
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafIndexTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafLemmasTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafLinksTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafSelectionMarksTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafSpreadsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafFindCommentsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafFocusRequestsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafReviewTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/DafLayoutsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafBandsTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafLayoutTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafWideFitTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafPlacesTest.kt",
            "io/github/kdroidfilter/seforimapp/features/bookcontent/daf/BookDafFindTest.kt",
            "io/github/kdroidfilter/seforimapp/features/pdf/PageFitTest.kt",
        )
    }
    // The open siddur's engine's own tests (siddur-open/src/jvmTest), on its Android variants too, and the place its
    // book keeps when "show all" is turned (SiddurScrollTest, of SiddurItems) (syncDesktopSiddur)
    from(rootDir.resolve("../siddur-open/src/jvmTest/kotlin"))
    from(rootDir.resolve("../SeforimApp/addons/siddur/open-test/kotlin")) {
        include("io/github/kdroidfilter/seforimapp/features/siddur/SiddurScrollTest.kt")
    }
    // Zayit's test of the Sun's light on the globe, minute by minute (syncDesktopEarth)
    from(desktopRoot.resolve("earthwidget/src/jvmTest/kotlin")) {
        include("io/github/kdroidfilter/seforimapp/earthwidget/SolarPositionCalculatorTest.kt")
    }
    into(layout.buildDirectory.dir("generated/desktopSemanticTests"))
}

// Desktop's measured sources of a hundred searches (pardes-semantic's eval-real), read by its CommonSourcesTest, and an
// amud's layout (Berakhot 35b), read by its DafLayoutsTest.
val syncDesktopTestResources by tasks.registering(Sync::class) {
    from(rootDir.resolve("../SeforimApp/src/jvmTest/resources")) { include("search/common-sources-e100.json.gz", "daf/berakhot-35b.json") }
    into(layout.buildDirectory.dir("generated/desktopTestResources"))
}

// Desktop's parity fixtures, the tokenizer's (pardes-semantic/make_parity_fixtures.py) and the passage table's
// (highlight_table.py fixtures), read by the on-device parity tests.
val syncParityFixtures by tasks.registering(Sync::class) {
    from(rootDir.resolve("../SeforimApp/src/jvmTest/resources")) { include("semantic/*.gz", "semantic/berel/*.gz") }
    into(layout.buildDirectory.dir("generated/parityFixtures"))
}

// Pardes desktop's texts, desktop's strings.xml with the Pardes brand's own, as Kotlin constants (see DesktopStringConstants)
val generateDesktopStrings by tasks.registering(DesktopStringConstants::class) {
    strings.set(desktopRoot.resolve("SeforimApp/src/commonMain/composeResources/values/strings.xml"))
    brandStrings.set(desktopRoot.resolve("branding/pardes/composeResources/values/strings.xml"))
    outputDir.set(layout.buildDirectory.dir("generated/desktopStrings"))
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(seforimLibrary.resolve("core/src/commonMain/kotlin"))
            kotlin.srcDir(seforimLibrary.resolve("dao/src/commonMain/kotlin"))
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.serialization.protobuf)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kermit)
            }
        }
        androidMain {
            kotlin.srcDir(seforimLibrary.resolve("dao/src/androidMain/kotlin"))
            // Desktop's htmlparser (citation links, plainTextFromHtml, the commentary anchors), as-is.
            kotlin.srcDir(desktopRoot.resolve("htmlparser/src/commonMain/kotlin"))
            // Desktop full-text search (Lucene), as-is. The two files excluded below read SQLite through JDBC or
            // open the index with MMapDirectory and Path.of; their Android variants (same package and class names)
            // are in src/androidMain/.../android/search, next to the 0.6.10 app files the search needs (vendored).
            kotlin.srcDir(seforimLibrary.resolve("search/src/jvmMain/kotlin"))
            kotlin.exclude(
                "io/github/kdroidfilter/seforimlibrary/search/LuceneSearchEngine.kt",
                "io/github/kdroidfilter/seforimlibrary/search/MagicDictionaryIndex.kt",
            )
            // Desktop delta updater (incremental library updates), as-is: the manifest/release_meta models and the
            // update path chooser. The files excluded below use JDBC, java.net without Range-safe settings, or roll
            // back with an 8 GB backup copy; their Android variants (same package and class names) are in
            // src/androidMain/.../android/delta, with the generator's PatchApplier and LogicalContentHasher.
            kotlin.srcDir(seforimLibrary.resolve("delta-updater/src/jvmMain/kotlin"))
            kotlin.exclude(
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/CatalogUpdater.kt",
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/DeltaApplierClient.kt",
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/DeltaDownloader.kt",
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/DeltaUpdaterClient.kt",
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/LuceneUpdater.kt",
                "io/github/kdroidfilter/seforimlibrary/deltaupdater/UpdateOrchestrator.kt",
            )
            // generator-common's table list (PatchTables.kt), as-is: the rest of that module is the producer side.
            kotlin.srcDir(syncPatchTables)
            // Pardes desktop's semantic search files that need no Android variant (see syncDesktopSemantic).
            kotlin.srcDir(syncDesktopSemantic)
            // Desktop's category suggestions for the search bar (see syncDesktopSearch).
            kotlin.srcDir(syncDesktopSearch)
            // Desktop's region lists and candle lighting (see syncDesktopZmanim).
            kotlin.srcDir(syncDesktopZmanim)
            // Desktop's copy of the words alone and the commentator kept from line to line (see syncDesktopReader).
            kotlin.srcDir(syncDesktopReader)
            kotlin.srcDir(syncDesktopSefaria)
            // abaye's biographies: their cards, their download and the places they mention (see syncDesktopBiographies).
            kotlin.srcDir(syncDesktopBiographies)
            // The related books: their list's types and rows, its queries and rules, what each tab lists and reads (see
            // syncDesktopRelated).
            kotlin.srcDir(syncDesktopRelated)
            // Desktop's typed settings, start offers and feedback (see syncDesktopSettings).
            kotlin.srcDir(syncDesktopSettings)
            // Desktop's study plans' store and parts, the learning split and Klei Kodesh's data (see syncDesktopHome).
            kotlin.srcDir(syncDesktopHome)
            // Zayit's earth widget's math and data: the Sun, the Moon, Kiddush Levana (see syncDesktopEarth).
            kotlin.srcDir(syncDesktopEarth)
            // Desktop's tab shortcuts (see syncDesktopTabs).
            kotlin.srcDir(syncDesktopTabs)
            kotlin.srcDir(syncDesktopDaf)
            // The open smart siddur's engine and its source of the library (see syncDesktopSiddur)
            kotlin.srcDir(syncDesktopSiddur)
            // Desktop icons (the search telescope).
            kotlin.srcDir(desktopRoot.resolve("icons/src/commonMain/kotlin"))
            // Desktop's texts, read by their keys (see generateDesktopStrings)
            kotlin.srcDir(generateDesktopStrings)
            dependencies {
                implementation(project.dependencies.platform(libs.compose.bom))
                implementation(libs.compose.runtime)
                implementation(libs.compose.ui)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.material.icons)
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.activity.compose)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.lifecycle.runtime.compose)
                implementation(libs.core.ktx)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.sqlDelight.driver.android)
                implementation(libs.jsoup)
                implementation(libs.zmanim)
                // Desktop's zmanim library: the luach zmanim (data/ZmanimEngine.kt).
                // It brings kotlin-stdlib 2.4.20, kotlinx-datetime 0.8.0 and kotlinx-serialization-json 1.11.0.
                implementation(libs.kosherkotlin)
                implementation(libs.hebrew.numerals)
                // The annotation desktop's files put on their scopes (@StructuredScope), for those Android compiles as they are
                implementation(libs.structured.coroutines.annotations)
                // The annotations desktop's files put on their classes (Metro's @Inject, @SingleIn), for those Android compiles
                // as they are
                implementation(libs.metro.runtime)
                // The immutable lists desktop's files keep (ImmutableList, as a PDF book's bookmarks), for those
                // Android compiles as they are
                implementation(libs.kotlinx.collections.immutable)
                // Onboarding: unpacking the desktop library bundle (.tar.zst). The AAR carries the Android .so files;
                // the default jar of zstd-jni only has desktop natives.
                implementation("com.github.luben:zstd-jni:${libs.versions.zstd.jni.get()}@aar")
                implementation(libs.commons.compress)
                // Search: lucene-core 10.5.2 (the version that writes the desktop indexes), patched for API 26.
                implementation(project(":lucene-android"))
                // A library split in chunks on a FAT32 memory card (data/SplitDatabase.kt): a SQLite that can load the
                // multiplex VFS (src/androidMain/cpp), which Android's own SQLite cannot. Below Android 9 it reads every
                // library, with the wide cursor windows Android's SQLite cannot have there.
                implementation(libs.requery.sqlite)
                implementation(libs.androidx.sqlite.framework)
                // Pardes's semantic search: the model's runtime (its 32-bit libraries are left out below).
                implementation(libs.onnxruntime.android)
                // Pardes desktop's PDF books: PDFium (pdf/PdfDocuments.kt)
                implementation(libs.pdfiumandroid)
            }
        }
        // JVM unit tests: desktop's semantic tests on the port (syncDesktopSemanticTests). org.json and Lucene run for
        // real there; Android's own classes are stubs (android.util.Log answers nothing, see unitTests below).
        val androidUnitTest by getting {
            kotlin.srcDir(syncDesktopSemanticTests)
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.json)
                // runTest, for desktop's CatalogOrderSessionTest
                implementation(libs.kotlinx.coroutines.test)
                // The library's database in desktop's tests (JDBC), read by the port through a SqlDriver
                implementation(libs.sqlDelight.driver.sqlite)
                // The repository desktop's LinkSourcesTest mocks
                implementation(libs.mockk)
            }
        }
        // On a device: the tokenizer parity on Android's ICU regex and normalizer, and the pack's reference searches.
        val androidInstrumentedTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.ext.junit)
            }
        }
    }
}

android {
    namespace = "io.github.kdroidfilter.seforimapp.android"
    compileSdk = 36

    defaultConfig {
        // Pardes, not Zayit: renamed at the request of Zayit's author, who asked forks not to use his app's name or icon.
        // A new id, so it installs beside the earlier io.github.efrul.zayit builds instead of over them.
        applicationId = "io.github.efrul.pardes"
        // Android 8.0 (33 up to 0.3.1, then 30). Newer platform calls sit behind SDK_INT checks with a fallback, so
        // Android 11 and later behave as with 30 and Android 12 and later as with 33; the launcher widgets need 12,
        // incremental library updates 11 (docs/DEVELOPMENT.md › Android 8 to 12). API 26 is the floor: Lucene needs
        // java.nio.file, java.time and MethodHandle.invoke.
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "0.10.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Pardes desktop's feedback service (feedback-service/), from the PARDES_FEEDBACK_URL variable or the feedback.url
        // property as desktop's build reads it; without it, feedback is only saved to files
        val feedbackUrl =
            providers.environmentVariable("PARDES_FEEDBACK_URL").orElse(providers.gradleProperty("feedback.url")).orElse("").get()
        buildConfigField("String", "FEEDBACK_URL", "\"${feedbackUrl.replace("\"", "")}\"")
    }
    buildFeatures.buildConfig = true

    // The desktop tests run on the JVM with Android's classes as stubs: android.util.Log (the port's logging) answers
    // nothing instead of throwing.
    testOptions.unitTests.isReturnDefaultValues = true

    // libpardes_multiplex.so: SQLite's multiplex VFS as an extension of requery's SQLite (data/SplitDatabase.kt).
    ndkVersion = "27.3.13750724"
    externalNativeBuild {
        cmake {
            path = file("src/androidMain/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    // hallucination_blacklist.tsv, read by LuceneSearchEngine as a class-path resource.
    sourceSets["main"].resources.srcDirs(seforimLibrary.resolve("search/src/jvmMain/resources"))
    // open-siddur/: the open siddur's annotations and readings, read by its engine as class-path resources
    sourceSets["main"].resources.srcDirs(desktopRoot.resolve("siddur-open/src/jvmMain/resources"))
    // The JVM unit tests' resources: desktop's fixtures its synced tests read (syncDesktopTestResources)
    sourceSets["test"].resources.srcDirs(layout.buildDirectory.dir("generated/desktopTestResources"))
    // licenses/: the third-party licence texts of Settings › רישיונות (the copied ones are added by licenceAssets below).
    sourceSets["main"].assets.srcDirs("src/androidMain/assets")
    // semantic/: desktop's parity fixtures, for the on-device HfTokenizerParityTest and PassageTableParityTest
    // (syncParityFixtures).
    sourceSets["androidTest"].assets.srcDirs(layout.buildDirectory.dir("generated/parityFixtures"))

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        // The project's own debug key (androidApp/debug.keystore) instead of each machine's ~/.android one, so a
        // build from a cloud session and a build from a PC install over each other. It is public on purpose and
        // only fit for development builds.
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Public releases: Pardes's own key, which only the release workflow has (the repository's secrets; the
        // workflow writes it to the file PARDES_KEYSTORE names). A build without it, on any machine, stays signed with
        // the debug key above, so it still installs over the development builds.
        val releaseStore = System.getenv("PARDES_KEYSTORE")?.let { file(it) }?.takeIf { it.isFile }
        if (releaseStore != null) {
            create("release") {
                storeFile = releaseStore
                storePassword = System.getenv("PARDES_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PARDES_KEY_ALIAS")
                keyPassword = System.getenv("PARDES_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            // R8 cuts the dex roughly tenfold (icons-extended is huge)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    // The dependencies' META-INF licence files never reach an APK (AGP drops META-INF/LICENSE* and NOTICE*): their texts
    // are in assets/licenses instead, shown by Settings › רישיונות.
    packaging {
        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF")
        // Below minSdk 28 AGP compresses classes.dex by default: stored as it was with minSdk 28 and later, so the APK
        // each installed app downloads as its update does not change for that, and Android 9 and later keep reading
        // the dex in place from it.
        dex.useLegacyPackaging = false
        // ONNX Runtime (the semantic search's model) for the 64-bit ABIs only: its 32-bit libraries would add some 14 MB
        // to every download for phones old enough to be 32-bit, which seldom have the memory for the model or the room
        // for the pack's 2.8 GB beside the library (SemanticSearchSupport hides the search there).
        jniLibs.excludes += setOf("lib/armeabi-v7a/libonnxruntime*.so", "lib/x86/libonnxruntime*.so")
        // Native libraries stored compressed, and extracted by Android when it installs the app: every download and
        // update is some 30 MB smaller (ONNX Runtime's libraries are 40 MB), for about the same room on the phone.
        jniLibs.useLegacyPackaging = true
    }
}

// The parity fixtures are generated assets of the instrumented test: copied before they are merged.
tasks.matching { it.name.endsWith("AndroidTestAssets") }.configureEach { dependsOn(syncParityFixtures) }
tasks.matching { it.name.endsWith("UnitTestJavaRes") }.configureEach { dependsOn(syncDesktopTestResources) }

/**
 * The licence texts copied into the APK's assets/licenses rather than kept twice in the repository: the repository's
 * LICENSE (AGPL-3.0 with Zayit's §7b terms, word for word), Lucene's LICENSE.txt and NOTICE.txt (lucene-android), the
 * semantic search model's notice (semantic-model/NOTICE.md: Dicta's model under CC BY 4.0, which every copy of the
 * model carries too, as pardes-model/NOTICE.md), and the open siddur's data's two (siddur-open/COPYING.AMUD, GPL v3 of
 * Amud's annotations, and COPYING.HEBCAL, BSD 2-Clause of Hebcal's readings; its code's LICENSE is the repository's).
 */
abstract class LicenceAssets : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val appLicence: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val luceneLicence: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val luceneNotice: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val modelNotice: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val amudLicence: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val hebcalLicence: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outputDir.get().asFile.resolve("licenses")
        dir.deleteRecursively()
        dir.mkdirs()
        appLicence.get().asFile.copyTo(dir.resolve("Pardes-LICENSE.txt"))
        luceneLicence.get().asFile.copyTo(dir.resolve("Lucene-LICENSE.txt"))
        luceneNotice.get().asFile.copyTo(dir.resolve("Lucene-NOTICE.txt"))
        modelNotice.get().asFile.copyTo(dir.resolve("Pardes-model-NOTICE.md"))
        amudLicence.get().asFile.copyTo(dir.resolve("Amud-GPL-3.0.txt"))
        hebcalLicence.get().asFile.copyTo(dir.resolve("Hebcal-Leyning-LICENSE.txt"))
    }
}

/**
 * Desktop's own texts the app reads as they are, copied into the APK's assets rather than kept twice:
 * temple_count.txt, the Temple widget's counts explained (desktop composeResources/files, since 0.6.8).
 */
abstract class DesktopTextAssets : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val templeCount: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        templeCount.get().asFile.copyTo(dir.resolve("temple_count.txt"))
    }
}

/**
 * Pardes desktop's data the app reads as class-path resources, as desktop's code that reads them, compiled as it is,
 * does: kleikodesh/, Klei Kodesh's data for the dictionary card (desktop jvmMain/resources: dictionary.tsv.gz, 690 KB,
 * read by KleiKodeshPack, syncDesktopHome), limud/limud.pb, the daily limudim's schedules after hebcal-learning
 * (57 KB, read by Zayit's LimudSchedules, syncDesktopHome; its BSD-2 notice is res/raw/limud_notice.txt), and
 * comment-anchors/, where each base book's commentary anchors lead (since 0.6.12: one protobuf table per book, 4 MB
 * in all, read by Zayit's CommentAnchorTargets, syncDesktopReader).
 */
abstract class DesktopJavaResources : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val kleiKodesh: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val limud: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val commentAnchors: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        kleiKodesh.get().asFile.copyRecursively(dir.resolve("kleikodesh"))
        limud.get().asFile.copyTo(dir.resolve("limud/limud.pb"))
        commentAnchors.get().asFile.copyRecursively(dir.resolve("comment-anchors"))
    }
}

/**
 * Pardes desktop's texts, for Android's screens that show desktop's: desktop's strings.xml (SeforimApp's
 * composeResources, in Hebrew) with the Pardes brand's own (branding/pardes, each in place of desktop's of its name),
 * written as the constants of DesktopStrings, each named by its key in camelCase, rather than copied by hand: a text
 * changed on desktop reaches Android at its next build. The escapes are read as desktop's resources read them (`\n`,
 * `\t`, `\uXXXX`, `\\`), and the `%1$s` are left for String.format.
 */
abstract class DesktopStringConstants : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val strings: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val brandStrings: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val texts = linkedMapOf<String, String>()
        for (file in listOf(strings, brandStrings)) {
            val nodes =
                javax.xml.parsers.DocumentBuilderFactory
                    .newInstance()
                    .newDocumentBuilder()
                    .parse(file.get().asFile)
                    .getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val node = nodes.item(i) as org.w3c.dom.Element
                texts[node.getAttribute("name")] = resourceText(node.textContent)
            }
        }
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        val out = dir.resolve("io/github/kdroidfilter/seforimapp/android/ui/onboarding/DesktopStrings.kt")
        out.parentFile.mkdirs()
        out.writeText(
            buildString {
                appendLine("// Written by the build from Pardes desktop's strings.xml (app/build.gradle.kts, DesktopStringConstants).")
                appendLine("package io.github.kdroidfilter.seforimapp.android.ui.onboarding")
                appendLine()
                appendLine("/** Pardes desktop's texts, by their keys in camelCase; `%1\$s` placeholders are filled with String.format. */")
                appendLine("internal object DesktopStrings {")
                for ((key, text) in texts) appendLine("    const val ${constantName(key)} = \"${kotlinText(text)}\"")
                appendLine("}")
            },
        )
    }

    // A resource's escapes as Compose's resources read them
    private fun resourceText(raw: String): String =
        Regex("""\\\\|\\u[0-9a-fA-F]{4}|\\n|\\t""").replace(raw) {
            when (it.value) {
                "\\\\" -> "\\"
                "\\n" -> "\n"
                "\\t" -> "\t"
                else -> it.value.substring(2).toInt(16).toChar().toString()
            }
        }

    private fun constantName(key: String): String {
        val parts = key.split('_')
        return parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
    }

    // A Kotlin string's text: its quotes, backslashes and dollars escaped, invisible characters by their codes
    private fun kotlinText(text: String): String =
        buildString {
            for (c in text) {
                when {
                    c == '\\' -> append("\\\\")
                    c == '"' -> append("\\\"")
                    c == '$' -> append("\\$")
                    c == '\n' -> append("\\n")
                    c == '\t' -> append("\\t")
                    Character.getType(c).let { it == Character.CONTROL.toInt() || it == Character.FORMAT.toInt() } || c == '\u00A0' ->
                        append("\\u%04X".format(c.code))
                    else -> append(c)
                }
            }
        }
}

/**
 * The Android files that follow a desktop file this build cannot compile as it is: copies of Zayit's and SeforimLibrary's
 * files, which Pardes does not change for Android, and Android's own drawing of a desktop screen (CLAUDE.md › Pardes, the
 * Android app). [mirrors] (androidApp/desktop-mirrors.tsv) names each with the desktop file and that file's git blob as
 * it was when the Android file last followed it: the build stops when a desktop file has changed since, and says how to
 * see the change. With [record], the blobs the desktop files have now are written instead, for the Android files [only]
 * names, or for all.
 */
abstract class DesktopMirrors : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mirrors: RegularFileProperty

    @get:Internal
    abstract val repository: DirectoryProperty

    @get:Input
    abstract val record: Property<Boolean>

    @get:Input
    abstract val only: ListProperty<String>

    @TaskAction
    fun check() {
        val repo = repository.get().asFile
        val file = mirrors.get().asFile
        val stale = mutableListOf<String>()
        val lines =
            file.readLines().map { line ->
                if (line.isBlank() || line.startsWith("#")) return@map line
                val parts = line.split('\t')
                if (parts.size != 3) throw GradleException("desktop-mirrors.tsv: an Android file, a desktop file and a blob: $line")
                val (android, desktop, blob) = parts
                if (!repo.resolve(android).isFile) throw GradleException("desktop-mirrors.tsv: $android is not there")
                val source = repo.resolve(desktop)
                if (!source.isFile) throw GradleException("desktop-mirrors.tsv: $desktop, which $android follows, is not there")
                val now = blobOf(source)
                when {
                    now == blob -> line
                    record.get() && (only.get().isEmpty() || android in only.get()) -> "$android\t$desktop\t$now"
                    else -> {
                        // A submodule's blobs are in its own repository
                        val git = if (desktop.startsWith("SeforimLibrary/")) "git -C SeforimLibrary diff" else "git diff"
                        stale += "  $android\n    follows $desktop, changed since: $git $blob $now"
                        line
                    }
                }
            }
        if (record.get()) {
            file.writeText(lines.joinToString("\n", postfix = "\n"))
            if (stale.isNotEmpty()) logger.warn("Still behind their desktop files:\n" + stale.joinToString("\n"))
        } else if (stale.isNotEmpty()) {
            throw GradleException(
                "The desktop files these Android files follow have changed since they last followed them " +
                    "(androidApp/desktop-mirrors.tsv):\n" + stale.joinToString("\n") +
                    "\nBring each change over, then: ./gradlew :app:recordDesktopMirrors -Pmirrors=<Android file>,…",
            )
        }
    }

    // The file's git blob, as git hashes it: its lines ending in LF whatever the checkout's
    private fun blobOf(file: File): String {
        val raw = file.readBytes()
        val bytes = ByteArrayOutputStream(raw.size)
        raw.forEachIndexed { i, b -> if (b != '\r'.code.toByte() || raw.getOrNull(i + 1) != '\n'.code.toByte()) bytes.write(b.toInt()) }
        val sha = MessageDigest.getInstance("SHA-1")
        sha.update("blob ${bytes.size()}\u0000".toByteArray())
        sha.update(bytes.toByteArray())
        return sha.digest().joinToString("") { "%02x".format(it) }
    }
}

val checkDesktopMirrors by tasks.registering(DesktopMirrors::class) {
    description = "Stops the build when a desktop file an Android file follows has changed (androidApp/desktop-mirrors.tsv)."
    mirrors.set(rootDir.resolve("desktop-mirrors.tsv"))
    repository.set(desktopRoot)
    record.set(false)
    only.set(emptyList())
}
tasks.register<DesktopMirrors>("recordDesktopMirrors") {
    description = "Records the blobs the desktop files have now, for -Pmirrors=<Android file>,… or for all."
    mirrors.set(rootDir.resolve("desktop-mirrors.tsv"))
    repository.set(desktopRoot)
    record.set(true)
    only.set(providers.gradleProperty("mirrors").map { it.split(',').map(String::trim).filter(String::isNotEmpty) }.orElse(emptyList()))
}
tasks.named("preBuild") { dependsOn(checkDesktopMirrors) }

androidComponents {
    onVariants { variant ->
        val licenceAssets = tasks.register<LicenceAssets>("${variant.name}LicenceAssets") {
            appLicence.set(desktopRoot.resolve("LICENSE"))
            luceneLicence.set(rootDir.resolve("lucene-android/LICENSE.txt"))
            luceneNotice.set(rootDir.resolve("lucene-android/NOTICE.txt"))
            modelNotice.set(desktopRoot.resolve("semantic-model/NOTICE.md"))
            amudLicence.set(desktopRoot.resolve("siddur-open/COPYING.AMUD"))
            hebcalLicence.set(desktopRoot.resolve("siddur-open/COPYING.HEBCAL"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(licenceAssets, LicenceAssets::outputDir)
        val desktopTexts = tasks.register<DesktopTextAssets>("${variant.name}DesktopTextAssets") {
            templeCount.set(desktopRoot.resolve("SeforimApp/src/commonMain/composeResources/files/temple_count.txt"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(desktopTexts, DesktopTextAssets::outputDir)
        val desktopResources = tasks.register<DesktopJavaResources>("${variant.name}DesktopJavaResources") {
            kleiKodesh.set(desktopRoot.resolve("SeforimApp/src/jvmMain/resources/kleikodesh"))
            limud.set(desktopRoot.resolve("SeforimApp/src/jvmMain/resources/limud/limud.pb"))
            commentAnchors.set(desktopRoot.resolve("SeforimApp/src/jvmMain/resources/comment-anchors"))
        }
        variant.sources.resources?.addGeneratedSourceDirectory(desktopResources, DesktopJavaResources::outputDir)
    }
}

dependencies {
    debugImplementation(libs.compose.ui.tooling)
}

// Stock lucene-core does not link on Android: if a library ever brings it transitively, use the patched one.
configurations.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("org.apache.lucene:lucene-core")).using(project(":lucene-android"))
    }
}

sqldelight {
    databases {
        create("SeforimDb") {
            packageName.set("io.github.kdroidfilter.seforimlibrary.db")
            dialect("app.cash.sqldelight:sqlite-3-24-dialect:${libs.versions.sqlDelight.get()}")
            srcDirs.setFrom(seforimLibrary.resolve("dao/src/commonMain/sqldelight"))
        }
        create("UserSettingsDb") {
            packageName.set("io.github.kdroidfilter.seforimapp.db")
            dialect("app.cash.sqldelight:sqlite-3-24-dialect:${libs.versions.sqlDelight.get()}")
            // sqldelight-user-pardes: Pardes's own tables, beside desktop's (the reading time, in two statements as
            // Android 8-10's SQLite has no UPSERT).
            srcDirs.setFrom(
                file("src/androidMain/sqldelight-user-pardes"),
                // Desktop's tables, as they are (see syncDesktopUserSchema)
                syncDesktopUserSchema,
            )
        }
    }
}

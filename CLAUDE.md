# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Development Commands

### Building and Running
```bash
# Build entire project
./gradlew build

# Run desktop application
./gradlew :SeforimApp:run

# Hot reload development (run in separate terminals)
./gradlew :SeforimApp:hotRunJvm
./gradlew :SeforimApp:reload

# Create native packages (DMG/MSI/DEB)
./gradlew :SeforimApp:createDistributable

# Build specific modules
./gradlew :SeforimApp:build
./gradlew :core:build
./gradlew :dao:build
```

### Testing
```bash
# Run all tests
./gradlew test

# Run desktop JVM tests only
./gradlew :SeforimApp:jvmTest

# Run SeforimLibrary tests
./gradlew :SeforimLibrary:test
```

### Linting & Code Quality
```bash
# Run ktlint check (style/formatting)
./gradlew ktlintCheck

# Auto-fix ktlint issues
./gradlew ktlintFormat

# Run detekt (static analysis)
./gradlew detekt

# Run both linters
./gradlew ktlintCheck detekt
```

Configuration files:
- **ktlint**: Configured in `build.gradle.kts` (uses ktlint 1.5.0)
- **detekt**: Custom rules in `detekt.yml`

### SeforimLibrary Data Generation (JVM only)
```bash
# Generate database and search indexes (full pipeline)
./gradlew :SeforimLibrary:generator:generateLines
./gradlew :SeforimLibrary:generator:generateLinks
./gradlew :SeforimLibrary:generator:buildLuceneIndex
./gradlew :SeforimLibrary:generator:packageArtifacts
```

## Project Architecture

### High-Level Structure
This is a **Kotlin Multiplatform desktop application** built with:
- **UI**: Compose Multiplatform + Jewel themes for native desktop look
- **DI**: Metro dependency injection with `AppGraph` accessible via `LocalAppGraph`
- **Navigation**: Custom RAM-efficient tab system (`TabsContent`)
- **Data**: SeforimLibrary composite build (core domain + dao persistence + generator tools)
- **Platform**: JVM desktop with macOS/Windows/Linux native packaging

### SeforimLibrary Architecture (Composite Build)
The `SeforimLibrary` composite build provides the core functionality for Jewish religious text management:

#### Core Module (`SeforimLibrary/core`)
- **Purpose**: Domain models and business logic
- **Key Models**: `Book`, `Category`, `Line`, `Link`, `TocEntry`, `SearchResult`
- **Dependencies**: Only kotlinx-serialization-json
- **Platforms**: Android, JVM

#### DAO Module (`SeforimLibrary/dao`) 
- **Purpose**: Data persistence with SQLDelight
- **Key Component**: `SeforimRepository` with comprehensive CRUD operations
- **Database**: Complex relational schema with categories, books, lines, TOC, links
- **Dependencies**: Core + SQLDelight + coroutines + logging
- **Platforms**: Android, JVM

#### Generator Module (`SeforimLibrary/generator`)
- **Purpose**: Data pipeline to convert Otzaria sources to SQLite + Lucene indexes
- **Key Tasks**: Download external data, build database, create search indexes, package artifacts
- **Dependencies**: Core + DAO + Lucene + JSoup + compression libraries
- **Platform**: JVM only (heavy processing)

### Pardes, the Android app (`androidApp/`)
Pardes (פרדס, app id `io.github.efrul.pardes`) is based on Zayit by Elie (Elyahou) Gambache, who did not make it and is not responsible for it. Until 2026-10-15 it was "זית לאנדרואיד"; at his request it has its own name and icon, so never call it Zayit/זית. Every text that says who made the app (in the app, README, docs and release images) must say so; see the name and authorship rules in the `zayit-android` skill. A separate Gradle build (Android 8.0+, minSdk 26) that reuses SeforimLibrary core/dao unchanged and redraws the desktop UI in Jetpack Compose. Build with `cd androidApp && ./gradlew :app:assembleRelease`. See `androidApp/README.md`, `androidApp/docs/DEVELOPMENT.md`, and the `zayit-android` skill (`.claude/skills/zayit-android/`) for the emulator, screenshot and desktop-comparison workflow. Android shares desktop's code (the user's decision of 2026-12-02): it compiles Pardes's desktop files as they are wherever it can (the Sync tasks of `androidApp/app/build.gradle.kts`), so that a change made on desktop reaches it at its next build. Never copy a desktop file into `androidApp/`: in Pardes's own desktop files, what Android can run is kept in files of its own, apart from what it cannot (Jewel, the window, Java newer than Android 8), and only that is written under `androidApp/`: Android's own drawing of a screen, and for a type or value Android has its own of, a file declaring desktop's names as Android's (`typealias`, as `addons/siddur/enabled` and `disabled` declare the same names). Zayit's own files and SeforimLibrary are not changed for Android: their few Android copies stay. `androidApp/desktop-mirrors.tsv` names every Android file that follows a desktop file it cannot compile (those copies, and Android's own drawing of a desktop screen) with the desktop file's version, and the Android build stops when one of them has changed since (`checkDesktopMirrors`; `recordDesktopMirrors` once the change is brought over).

### Pardes stays Zayit: the change map
Pardes aims to be as identical to Zayit as possible, written as Elie Gambache writes it. Before adding, changing or deleting any file, read the `zayit-fidelity` skill (`.claude/skills/zayit-fidelity/`): the smallest change, in his style (his own guidelines are `AGENTS.md`, `CONTRIBUTING.md`, this file's conventions, `.editorconfig`, `detekt.yml` and `SeforimLibrary/AGENTS.md`), committed as he commits (`type(scope): summary`), and every file that differs from Zayit described with all its details in `docs/ZAYIT_CHANGE_MAP.md`, in the same commit. `python3 .claude/skills/zayit-fidelity/scripts/check_change_map.py` must pass; CI runs it on every push.

### Multi-Window & Virtual Desktops
The app is multi-window (Chrome-style tabs + drag & drop between windows). A virtual
desktop = a user-curated set of tabs in 1..n windows; several desktops can be open at
once, each in its own window(s). `DesktopManager` owns desktops/windows; each
`OpenWindow` carries a window-scoped `TabsViewModel` + `SearchHomeViewModel` and its
`WindowState` (geometry persisted & restored). Nucleus's `TabWorkspace` handles cross-window
tab drag & drop (`DesktopManager.linkWorkspaces`). See `TAB_SYSTEM_README.md`.

### Open Core: the Smart Siddur
The smart siddur (סידור חכם) is proprietary, in the official builds only. Its logic and texts are the private
`kdroidFilter/SeforimSiddur` repo, published to GitHub Packages as `io.github.kdroidfilter:seforim-siddur`
(`libs.seforim.siddur`). Its screen is in `SeforimApp/addons/siddur/enabled`, which the build compiles only when it can read
the package (`siddur.token` Gradle property, `SEFORIM_SIDDUR_TOKEN`, or a `gh` CLI with access and `read:packages`)
or with `-Psiddur.local=true` (includes `../SeforimSiddur` as a composite build). Otherwise it compiles
`addons/siddur/disabled`, where `installedSiddur` is null and the app hides the siddur. Core code reaches the siddur only
through `SiddurFeature`/`installedSiddur`, never by importing `addons/siddur` code.

The semantic search (own embedding model, dense KNN fused with lexical search by RRF) follows the same pattern: the
private `io.github.kdroidfilter:seforim-semantic` package (module `semantic/` of the private `SeforimEmbedding` repo,
read with the siddur's token by default, or `semantic.token`/`SEFORIM_SEMANTIC_TOKEN`/`gh`, or `-Psemantic.local=true`),
whose jar carries the int8 model as a resource (never in the DB bundle). `addons/semantic/enabled` holds the
`HybridSearchEngine`; `disabled` makes `installedSemanticSearch` null and the app uses `LuceneSearchEngine` alone. Core
code reaches it only through `SemanticSearchFeature`/`installedSemanticSearch`. With the same token, SeforimLibrary's
generator embeds the corpus into the index's vectors (`:searchindex:embedCorpus`, GPU via CUDA, no Python).

The verse quote links of the Talmud (temporary, until the DB carries them) follow the same pattern: the private
`io.github.kdroidfilter:seforim-quotelinks` package (repo `SeforimQuoteLinks`, read with the siddur's token by default,
or `quotelinks.token`/`SEFORIM_QUOTELINKS_TOKEN`/`gh`, or `-Pquotelinks.local=true` to include `../SeforimQuoteLinks/jvm`) and `addons/quotelinks/enabled`, which `LinesPagingSource` calls on each page it loads, in
the same trip off the UI thread; `disabled` makes `installedQuoteLinks` null. Core code reaches it only through
`QuoteLinksFeature`/`installedQuoteLinks`; only the tractates in the package pay anything (a set lookup otherwise).

Pardes builds only the community edition: the siddur, semantic search and quote links are Zayit's private packages, and their licence does not cover Pardes. Never set `siddur.token`, `SEFORIM_SIDDUR_TOKEN`, the semantic or quote-links tokens, or a `-P*.local` flag for a Pardes build, and never add those secrets to efrul/Pardes. Pardes's own smart siddur is not Zayit's package either: the open engine SeforimOpenSiddur by Ariel Daniely (AGPL v3, with Amud's GPL v3 annotations and Hebcal's BSD readings), a copy at a pinned commit in `siddur-open/` (its `README.md`), with its screen in `SeforimApp/addons/siddur/open`, which `branding/brand.gradle` compiles where upstream compiles `addons/siddur/disabled`. It reads the tefilot from the library's own siddurim and is experimental: `installedSiddur` is null there until the user turns it on in Settings › כללי (`OpenSiddurSwitch`, off by default). Pardes's own links in the texts are not Zayit's package either: the verses the Talmud quotes and the marks of the Chavruta's notes become links from the library's own links (`TextLinks`, `features/bookcontent/quotelinks/`), which `addons/quotelinks/disabled` hands to the reader in place of null. Pardes's own semantic search is not Zayit's package and needs no token: Dicta's open model, fine-tuned and distilled in its own repository, efrul/pardes-semantic (since 2026-11-05: the pipeline, the evaluations and the trained models as its releases; it holds this repository as its `pardes` submodule), and searched here (`features/search/semantic/`, `SEMANTIC_SEARCH.md`), which `addons/semantic/disabled` hands the search to. `semantic-model/` here keeps only the model's `NOTICE.md` (Android's licences read it) and the packs' `release_notes.py`. Its model and vector index come as a pack, released here with `semantic-*` tags (`docs/SEMANTIC_PLAN.md`), for no commercial use (CC BY-NC 4.0: the user's decision of 2026-12-07 from pack 8 on, and of 2026-12-08 for the earlier packs too, whose notes `semantic-notes.yml` writes again; a copy received under an earlier licence keeps it), never in the installer; the app downloads or imports one from Settings › ניהול נתונים (`features/search/semantic/pack/`).

### Memory-Efficient Tab System
See `TAB_SYSTEM_README.md` for complete details. Key points:
- Each tab owns its own `SimpleTabViewModelOwner` (ViewModel lifecycle), which stays alive while the tab exists
- `TabPersistedStateStore` holds each tab's saved state (`TabPersistedState`) for cold-boot restoration
- `TabsViewModel` manages tab lifecycle (create/select/close/replace)
- Screens restore from their tab's `TabPersistedState` (book, search, siddur), which their ViewModels keep up to date
- `TabsContent` renders without Compose Navigation; every tab of the window stays composed (its ViewModels hot), and only the selected one is measured and placed

### Dependency Injection (Metro)
- App-wide graph: `AppGraph` created with `createGraph<AppGraph>()`
- Access in Compose: `LocalAppGraph.current`
- ViewModels: Retrieved from graph, not created directly
- Example: `LocalAppGraph.current.bookContentViewModel(savedStateHandle)`

### Navigation & Features
- Features live under: `SeforimApp/src/jvmMain/kotlin/io/github/kdroidfilter/seforimapp/features`
- Main destinations: `Home`, `Search`, `BookContent` (all via `TabsDestination` sealed interface)
- Navigation: Use `TabsViewModel.openTab()` or `replaceCurrentTabDestination()`

### Local Libraries (UI/Utils)
- `htmlparser`: HTML parsing utilities
- `icons`: Application icons and resources
- `jewel`: Jetbrains Jewel desktop UI components
- `logger`: Logging utilities
- `luach`: The luach month (`LuachMonth`) and its date picker (`LuachPopup`, `LuachDateButton`), shared by the Calendar widget, the siddur, the Earth widget and the solar system's full window
- `navigation`: Navigation helpers and utilities
- `pagination`: Pagination support for large datasets
- `texteffects`: Text rendering effects and styling
- `network`: Network utilities and Ktor client setup
- `backup`: Backup core, Android-BackupAgent/Transport style: `BackupSource` (what: the app's `UserDataBackup`, user DB + portable prefs), `BackupDestination` (where: `LocalFileDestination`, …), `BackupManager` (the only code linking both)
- `backup-drive`: Google Drive `BackupDestination` + `GoogleDriveSync` (OAuth PKCE loopback, hidden `appDataFolder`, append-only with the 10 latest kept as IntelliJ settings sync, never restores without asking, on-quit + daily auto backup paused while a restore is pending)

## Key Technologies & Dependencies

### Frontend Stack
- **Compose Multiplatform**: UI framework (v1.12.1)
- **Jewel**: JetBrains desktop UI theme (v0.41.0-262.10968.63)
- **Lifecycle**: AndroidX Lifecycle ViewModel + Runtime (v2.10.0)
- **Navigation**: AndroidX Navigation Compose (v2.9.2)
- **Paging**: AndroidX Paging 3 for large datasets (v3.5.1)

### Backend & Data
- **SQLDelight**: Type-safe SQL code generation (v2.3.2)
- **Ktor**: HTTP client for network requests (v3.6.0)
- **Lucene**: Full-text search indexing (v10.5.2)
- **JSoup**: HTML parsing for content processing (v1.23.2)

### Development & Tooling
- **Kotlin**: v2.4.20 with multiplatform support
- **Metro**: Dependency injection framework (v1.4.5)
- **Hot Reload**: Fast development iteration (v1.2.0)
- **BuildConfig**: Build-time configuration (v6.1.2)
- **ktlint**: Code style checking and formatting
- **detekt**: Static code analysis

### Build & Runtime Requirements
- **Java**: JetBrains Runtime 21 (JBR 21) required
- **Gradle Toolchains**: Auto-downloads JBR 21
- **IDE Setup**: Set Gradle JDK to bundled JBR 21 in IntelliJ IDEA
- **Platform Packages**: DMG (macOS), MSI (Windows), DEB (Linux)

## Important Conventions

### Code Organization
- **Shared Logic**: Place in `commonMain` source sets
- **Platform Code**: Place in `jvmMain` (avoid leaking platform types across source sets)
- **Composables**: Follow `SomethingView` and `SomethingViewModel` pattern
- **DI**: Use Metro graph via `LocalAppGraph` instead of global singletons

### Testing
- **Test Location**: `src/<target>Test` (e.g., `commonTest`, `jvmTest`)
- **Example**: `SeforimApp/src/jvmTest/kotlin/io/github/kdroidfilter/seforimapp/SampleTest.kt`

### State Management
- **Tab State**: Keep it in the tab's `TabPersistedState` (`TabPersistedStateStore.update`), restored at cold boot
- **Global State**: Avoid; prefer dependency injection and proper component lifecycle
- **RAM**: Every tab of a window stays composed, its ViewModels hot; only the selected tab is measured and placed (`TabsContent`), so the cost grows with the number of open tabs

### Security & Configuration
- **Secrets**: Never commit to repository; use `local.properties` for machine-specific settings
- **Kaggle**: the account that holds the semantic packs is never named in this repository, its workflows or their logs (it was scrubbed from the history on 2026-10-28). Name Kaggle datasets and kernels without their owner; `semantic-release.yml` takes the owner from `KAGGLE_API_TOKEN` and masks it in the log
- **Logging**: Add `-Dorg.slf4j.simpleLogger.defaultLogLevel=debug` to JVM args for verbose logging

### Git & Pull Requests
- **DCO sign-off required**: every commit needs a `Signed-off-by:` trailer (`git commit -s`); the "Check DCO sign-off" CI job blocks PRs otherwise. Fix unsigned commits with `git rebase --signoff <base>` then `git push --force-with-lease`.
- **CLA**: contributors sign `CLA.md` once (CLA Assistant bot on their first PR); the maintainer is allowlisted.
- **Authorship in efrul/Pardes**: only a session of the repository's owner commits as `efrul <342689225+efrul@users.noreply.github.com>`, author and committer, with `-s`; never as Claude or a local identity. It is the owner's when `gh api user --jq .login` answers `efrul`; where that cannot be told, it is not. Any other session, in a fork too, commits and signs off under its user's own name and address, the account that opens the pull request, and puts efrul's name or address in no author, committer, `Signed-off-by` or `Co-authored-by`: a sign-off is its signer's own declaration (the DCO), and a pull request whose commits name efrul without being efrul's is not merged (efrul/Pardes#59 to #63, 2026-12-08). The repository's contributors are efrul and Zayit's own, from its history.
- **PRs target `master`** (`gh pr create --base master`); releases are tagged from `master`.

## Development Tips

### Tab System Usage
```kotlin
// Open new tab in the current window (TabsViewModel is window-scoped, via LocalOpenWindow)
val tabsVm = LocalOpenWindow.current.tabsViewModel
scope.launch {
    tabsVm.openTab(TabsDestination.BookContent(bookId = "123", tabId = UUID.randomUUID().toString()))
}

// Replace current tab destination
tabsVm.replaceCurrentTabDestination(TabsDestination.Home(currentTabId))

// From a per-tab ViewModel (no composition): resolve the hosting window at call time
desktopManager.tabsViewModelFor(tabId)?.openTab(destination)
```

### ViewModel Creation
```kotlin
// In Compose
val appGraph = LocalAppGraph.current
val viewModel = remember(appGraph, destination) {
    appGraph.bookContentViewModel(backStackEntry.savedStateHandle)
}
```

### State Persistence
```kotlin
class MyViewModel(
    savedStateHandle: SavedStateHandle,
    private val tabPersistedStateStore: TabPersistedStateStore,
) : ViewModel() {
    private val tabId = savedStateHandle.get<String>("tabId") ?: ""
    private val _myState = MutableStateFlow(tabPersistedStateStore.get(tabId)?.search?.query.orEmpty())

    fun updateState(newValue: String) {
        _myState.value = newValue
        tabPersistedStateStore.update(tabId) { it.copy(search = (it.search ?: SearchPersistedState()).copy(query = newValue)) }
    }
}
```

### Performance
- **Hot Reload**: Use `hotRunJvm` + `reload` for fast iteration
- **Memory**: Every open tab stays composed; only the selected one is laid out and drawn, so switching back is instant
- **Large Datasets**: Leverage Paging 3 for efficient data loading

## File Locations Reference

- **Main Entry**: `SeforimApp/src/jvmMain/kotlin/main.kt`
- **Features**: `SeforimApp/src/jvmMain/kotlin/io/github/kdroidfilter/seforimapp/features/`
- **Resources**: `SeforimApp/src/commonMain/composeResources/`
- **Desktop Assets**: `SeforimApp/src/jvmMain/assets/`
- **Tab System**: See `TAB_SYSTEM_README.md`
- **Version Catalog**: `gradle/libs.versions.toml`
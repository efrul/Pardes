# Architecture of androidApp

## Contents
- Build layout and shared code
- Runtime flow
- Source map
- State and navigation
- Data and storage
- Conventions

## Build layout and shared code

`androidApp/` is a separate Gradle build. It is **not** included from the root `settings.gradle.kts`, so the desktop build is unaffected.

- `settings.gradle.kts` sets up the repositories (Google, the GCS Maven mirror, Maven Central) and includes `:app` and `:lucene-android`.
- `gradle/libs.versions.toml` is the Android build's own version catalog.
- `app/build.gradle.kts` is a KMP `androidTarget` plus `com.android.application`:
  - `commonMain` compiles SeforimLibrary `core` and `dao` **unchanged** from the repository's `SeforimLibrary/` submodule (`../SeforimLibrary` from `androidApp/`), at `4f07145`, the commit desktop 0.6.11 and 0.6.12 build with (0.6.7 to 0.6.10 built with `7ddf045`). Desktop and Android build from this one checkout, so they cannot drift apart. (Until 2026-10-20 Android had its own submodule, `androidApp/upstream/SeforimLibrary` at `381fbea`, desktop 0.6.1's; it is gone.) After cloning, run `git submodule update --init SeforimLibrary`.
  - `androidMain` adds the dao `androidMain` sources, SeforimLibrary `search` and `delta-updater` (minus the files that have Android variants in `search/` and `delta/`), generator-common's `PatchTables.kt` (synced into the build folder), `../icons`, `../htmlparser`, and the desktop files that compile as they are, synced into the build folder too (`syncDesktopSemantic`, `syncDesktopSearch`, `syncDesktopZmanim`).
  - SQLDelight generates two databases:
    - `SeforimDb` from `../SeforimLibrary/dao/src/commonMain/sqldelight` (the library).
    - `UserSettingsDb` from desktop's `SeforimApp/src/commonMain/sqldelight`, compiled as it is (`syncDesktopUserSchema`, since 2026-12-03: Zayit's notes, highlights, history, favorites, shnayim mikra and categories' diacritics, the same since 0.6.1, and Pardes's default commentators, study plans, search grades and PDF books), plus `app/src/androidMain/sqldelight-user-pardes` (the reading time, without an UPSERT). Below Android 11 it is opened with the bundled requery SQLite (`UserDataStore.usesBundledSqlite`), for desktop's UPSERTs (Zayit's `HistoryStore` and `FavoritesStore`, compiled as they are) and the backup's `VACUUM INTO`.
  - The release build type uses R8 (`isMinifyEnabled`, `isShrinkResources`) with `proguard-rules.pro`, signed with the debug key.
- `lucene-android/` holds lucene-core 10.5.2 patched for API 26 (see lucene-android.md).
- `tools/` has developer and user scripts: `make_subset_db.sh` and `push-desktop-library.sh`/`.ps1`.

Identifiers:
- **namespace:** `io.github.kdroidfilter.seforimapp.android`
- **applicationId:** `io.github.efrul.pardes` since the rename to Pardes on 2026-10-15 (builds before it, `io.github.efrul.zayit` and earlier ones in the original author's namespace, are different apps to Android)
- **external files:** `/sdcard/Android/data/io.github.efrul.pardes/files/`

Rule: if desktop code needs a change to work on Android, make an Android copy under `androidApp/` and leave desktop alone. Reuse through `srcDir` only what compiles as-is.

## Runtime flow

1. `ZayitApplication` creates the singletons: `libraryStore`, `prefs`, `userData`, `history` and `search` (`SearchService`).
2. `MainActivity.onCreate` does three things:
   - Sets the edge-to-edge system bar colours from the theme.
   - If `!libraryStore.isInstalled()`, shows `OnboardingFlow` (desktop first-run). `LibraryInstaller` and `LibraryInstallService` (a foreground service) handle the download.
   - Otherwise opens the repository on `Dispatchers.IO` (`produceState`), shows a loading box, then runs `ZayitApp(link, onLinkHandled)`.
3. `ZayitApp` lays out one of two shells:
   - **Phone** (< 840dp): a top bar, the current tab's screen, a library drawer and full-screen overlays.
   - **Wide** (≥ `WideBreakpoint` 840dp): a tab strip and side islands like desktop.

## Source map

Paths below are relative to `app/src/androidMain/kotlin/io/github/kdroidfilter/seforimapp/android/`. Desktop paths are as desktop 0.6.12 has them, which is this repository's own `SeforimApp/` since the merge of 2026-10-29 (desktop-reference.md); ported files name their desktop file in a KDoc or header.

| Path | Role | Desktop counterpart |
|---|---|---|
| `MainActivity.kt` | startup routing (onboarding, library open, version gate → `ui/database/DatabaseUpdateScreen`), session restore, deep links (`singleTask`, `onNewIntent`), system bars, unfinished delta update recovery | `main.kt` |
| `ZayitApplication.kt` | app singletons: `libraryStore`, `prefs`, `userData`, `history`, `search` | `AppGraph` (Metro DI) |
| `ui/AppState.kt` | `AppViewModel`: workspaces and tabs (`Destination.Home/Book(findQuery)/Search(scope)/History/Favorites/Author`), pinned tabs, closed-tab stack, per-tab `TabState`, overlays | `TabsViewModel`, `TabsDestination` |
| `ui/shell/` | `ZayitApp` (layout per width, routing), `TabHost` (per-tab `ViewModelStore` + `LocalTabSession`, LRU of composed tabs, per-tab Back, each tab's Home kept composed ("parked", `TabSession.parked`) behind a book opened in its place, with its own `homeOwnerFor` ViewModels), `TopBar`, `TabMenu`, `WorkspaceSwitcher`, `ShellPopups` (history/favourites popups), `HistoryScreens`, `DeepLinks`, `KeyShortcuts`, `LauncherShortcuts` | `TabsContent`, `MainTitleBar`, features/history, favorites, framework/session |
| `ui/home/` | `HomeScreen` (wallpaper, `WideHome` with hideable tree), `HomeSearchBar`, `widgets/` (desktop's editable widget grid: its 17 widgets, gallery, persistence; plus Pardes's own חלוקת הלימוד, `LearningSplitWidget`, which reads the history or `data/ReadingTime.kt`) | features/home |
| `ui/search/` | `UnifiedSearchBar` + `SearchBarViewModel` (suggestions, references, in-book scope), `SearchScreen` + `SearchViewModel` (category tabs, base-books status line, grouping by book, knowledge panel), `PassagePreview` (tablet split from 1000dp), `SearchTocPane` | features/search |
| `ui/author/AuthorScreen.kt` | author page | features/author |
| `ui/reader/` | `ReaderScreen` + `ReaderViewModel`, `BookTextView`, `TextSelection` + `ListSelection` (text selection over the lazy lists, kept by line and offset, with edge scroll), `FindBar` + `SmartFind` (the find-in-page is Zayit's `BookFindMatches`, compiled as it is; the smart find by meaning or the search's words is the reader's), `FindResultsPane` (its rows, pieces and places desktop's `find/FindRows.kt`, compiled as it is), `ReaderPanes` (commentaries/targum/sources with `LineConnections`), `NotesPane`, `TocPane` + `TocSearch`, `Breadcrumb`, `BookDetailsPane`, `FastScroller`, `ReaderCopy`, `ReaderPrefs` (diacritics per root category) | features/bookcontent, notes |
| `ui/notes/NotesScreen.kt` | "ההערות שלי" | features/notes |
| `ui/library/LibraryTree.kt` | book tree with search (books before subcategories) | categorytree panel |
| `ui/settings/` | settings pages, `DbDeltaUpdateSection` | features/settings (+ dbupdate) |
| `ui/database/DatabaseUpdateScreen.kt` | outdated / missing / broken library flow (delta first, else full install) | features/database |
| `ui/onboarding/` | first-run flow | features/onboarding |
| `ui/tools/` | title-bar tools, ported from 0.6.1, with the 0.6.2 tefila fix 411280b9 (the rest of 0.6.7's to 0.6.10's changes there are desktop's 3D rendering) | features/zmanim, siddur, luach, earthwidget |
| `search/` | Android variants of the search module (SeforimLibrary `4f07145`, desktop 0.6.11: `LuceneSearchEngine`, `MagicDictionaryIndex`, `LuceneLookupSearchService`, `AcronymFrequencyCache`), `SearchService` (lazy open, cooperative `countFacets`), the authors' eras and years (`AuthorYears`; what a search names is desktop's `SearchEntityFinder` and `BookDetailsLoader`, through `syncDesktopSearch`), `reference/` (`RepositoryReferenceSource`; the typed references' parser and resolver and the snippets' provider are desktop's, through `syncDesktopSearch`) | SeforimLibrary search, framework/search, features/search/domain |
| `delta/` | Android variants of SeforimLibrary `delta-updater` (patch download, in-transaction apply, Lucene/catalog update) + `LibraryDeltaService` | delta-updater, features/settings/dbupdate |
| `update/` | `AppUpdater` (check at start and on request, APK download into the cache, sha256 + package/version/certificate checks, PackageInstaller session, waiting confirmation, "פרדס עודכן"), `AppReleases` (API list / releases.json / changelog.md), `AppPackages`, `AppUpdateService` (dataSync FGS, notifications 4121/4122, `AppUpdateInstallReceiver`, `AppUpdatedReceiver` for MY_PACKAGE_REPLACED); UI in `ui/settings/AppUpdateSection.kt` (banner, dialog) and the title bars' badge | framework/update (`AppUpdateService`), features/update |
| `data/` | `LibraryStore`, `LibraryInstaller` + `LibraryInstallService`, `AppPrefs` (desktop keys), `UserDataStore` (desktop user_settings.db schema and its stores: Zayit's `HighlightStore`, `NoteStore` and `CategoryDisplaySettingsStore`, as they are), `HistoryStore`, `FavoritesStore`, `SessionStore`, `ReadingHistory` (facade), `ZmanimEngine` + `Cities` (desktop's), tool data | various |

Shared sources compiled through `srcDir` (not copied): `../SeforimLibrary` core, dao, search and delta-updater (with excludes for the Android variants), generator-common's `PatchTables.kt`, `../icons`, `../htmlparser` (vendored until 2026-11-09, the same files), and the desktop files of the Sync tasks (`syncDesktopSemantic`, `syncDesktopSearch`, `syncDesktopReader` and the others), the user-settings schema among them (`syncDesktopUserSchema`; vendored in `app/src/androidMain/sqldelight-user` until 2026-12-03). The Temple widget's `temple_count.txt` is copied from desktop's `files/` into the assets at build time (`DesktopTextAssets`).

## State and navigation

- **No Navigation library.**
  - `AppViewModel` holds `tabs`, `selected` and an `overlays` stack.
  - Back pops an overlay first, then closes drawers or panes (`BackHandler`s in each screen).
- **Tabs.**
  - `openInNewTab(destination, title)`, `openInCurrentTab(...)`.
  - A tab's title is updated by the screen (`updateTabTitle`), e.g. the book title.
- **Persisted state:**
  - Preferences live in `AppPrefs` (`zayit_settings`).
  - History and bookmarks live in `ReadingHistory` (`zayit_history`, JSON).
  - Notes and highlights live in `UserDataStore`'s `notes` and `highlights`, Zayit's `NoteStore` and `HighlightStore` as they are (SQLite, desktop schema), so they can be exchanged with desktop.
- **Deep links:**
  - `zayit://book/{bookId}/line/{lineId}` is desktop's "copy link" format.
  - `zayit://search?q=`.
  - `zayit://ref/{source}` is Pardes's own: a source by the name Sefaria's links give it (`Genesis.23`, `Shabbat.31b`), for other apps, with `VIEW` or the action `io.github.efrul.pardes.action.OPEN_REF` (`ui/shell/SourceLink.kt`). In Hebrew it is any book by the words people say, "רמב״ם הלכות שבת פרק ב" (`ui/shell/SourceWords.kt`, `ui/shell/SourcePlaces.kt`).

## Data and storage

- **Library.** `seforim.db` is ~8 GB on a full install. Index files sit next to it: `seforim.db.lucene/`, `seforim.db.lookup.lucene/`, `lexical.db`, `catalog.pb`, plus `release_info.txt` (the version check).
- **Where it lives.** `LibraryStore.libraryDir` is `<external files>/library` or `<internal files>/library`, whichever already holds the DB. New installs go to external storage when it is mounted.
- **Repository.** `SeforimRepository` from the desktop dao, on an Android SQLDelight driver wrapped by `PragmaSafeDriver`. Open it off the main thread.
- **SQLite constraints.** SQLite 3.18 on API 26 (3.19 on 27, 3.22 on 28–29, 3.28 on 30, 3.32 on 31–33): no FTS5, no `RETURNING`, no newer JSON functions, no UPSERT below 3.24, no `VACUUM INTO` below 3.27, and at most 999 bound parameters per statement below 3.32. Below Android 9 the library goes through the bundled requery SQLite 3.49 (`SplitDatabase.usesBundledSqlite`), and below Android 11 the user database (`UserDataStore.usesBundledSqlite`).

## Conventions

- Compose code is compact: small private composables in the same file, with Hebrew UI strings inline, copied from desktop `strings.xml`. The exception is authorship. Where desktop says who made the app (the welcome step, the settings header, About, the terms), Pardes says instead that it is based on Zayit by Elie (Elyahou) Gambache, who did not make it and is not responsible for it; his copyright, AGPL and §7b notices are kept. See SKILL.md › Authorship and name.
- Comments explain *why* (a desktop behaviour, an Android quirk), not what.
- Colours and sizes come from `Zayit.colors` / `Zayit.fonts`, never hard-coded, so dark mode and accents work.
- Every screen must work at about 240dp (Jelly Star), 411dp (phone) and 1280dp (tablet). Check all three after layout changes.
- New desktop behaviour: find the desktop code, port it, and say in a KDoc which desktop class it mirrors (as the existing files do).
- Provenance: a header names the desktop version it matches ("Port of desktop 0.6.10 features/…"): 0.6.12 for the files 0.6.12 changed (`LineText.kt`'s passages, `SearchScreen.kt`'s two panes), 0.6.11 for the files 0.6.11 changed and the ones written for it (the reader, the search page, `LineReferences.kt`, `LinePlacesPane.kt`), 0.6.10 for the rest, whose desktop files 0.6.11 left as they were. A desktop file changed since 0.6.1, the version the port was first matched against, is named with the upstream commits that changed it ("0.6.1's with the 0.6.2 fix 2126c238"); one named "0.6.10" alone is unchanged since 0.6.1, or changed only as androidApp/docs/PARITY.md records. When desktop moves on, `git diff --stat v0.6.11 <new tag> -- <desktop paths>` shows which headers to recheck, and PARITY.md records each upstream change.

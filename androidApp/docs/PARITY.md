# Parity with desktop Zayit 0.6.12

The base is desktop Zayit 0.6.12 (upstream `kdroidFilter/Zayit` tag `v0.6.12`, SeforimLibrary `4f07145`) since 2026-10-29; it was 0.6.11 from 2026-10-28, 0.6.10 from 2026-10-26, 0.6.7 from 2026-10-20, and 0.6.1 before. The lists below started as a gap list from comparing the real 0.6.1 sources (tag `v0.6.1` and SeforimLibrary `381fbea`) with this Android app, area by area, on 2026-10-13: 119 gaps, plus 12 from a completeness review. What each later desktop release changed, and what became of it here, is under "Later desktop releases".

- **Severity:** **H** = a missing or broken feature the user will notice; **M** = a noticeable difference; **L** = polish.
- **Tick an item when it lands.** Before porting anything, read the desktop code it names, as 0.6.12 has it (`git diff v0.6.1 v0.6.12 -- <path>` shows what changed since the audit). The full findings, with desktop and Android file:line references and fix plans, were produced by the audit workflow; re-run a focused audit for an area rather than trusting stale line numbers.
- **Not portable from public sources:**
  - Zayit's semantic (meaning-based) search: a private, token-gated package. Pardes's own, on Dicta's open model, is ported from Pardes desktop (see "Pardes desktop's semantic search" below);
  - Google Drive backup: a desktop loopback OAuth client;
  - the full template siddur: a private package;
  - the Talmud's verse quote links (0.6.5): a private package too, in the official builds only.
- **Different on purpose: authorship.** Desktop's welcome ("שנבנה באהבה על ידי אברך ומפתח חרדי"), settings header ("נוצר על ידי אליהו גמבש"), About and terms describe desktop Zayit. Where desktop says who made the app (the welcome step, the settings header, About, the terms), Pardes says instead that it is based on Zayit by Elie (Elyahou) Gambache, who did not make it and is not responsible for it; his copyright, AGPL and §7b notices are kept. Not a gap.

## Later desktop releases (0.6.2 to 0.6.12)

The base was desktop 0.6.1 (SeforimLibrary `381fbea`, in an Android-only submodule) until 2026-10-20, then 0.6.7, 0.6.10 from 2026-10-26, 0.6.11 from 2026-10-28, and since 2026-10-29 it is 0.6.12: Android compiles the repository's own SeforimLibrary submodule at `4f07145`, the commit desktop 0.6.11 and 0.6.12 build with (0.6.6 to 0.6.10 built with `7ddf045`), and `androidApp/upstream/SeforimLibrary` is gone. Upstream's release commits, for `git log` between them (the `v0.6.1`, `v0.6.7` and `v0.6.10` tags are the ones to fetch): 0.6.2 `41988a7d`, 0.6.3 `56bb1c3a` (SeforimLibrary `2265fcb`), 0.6.4 `b6331c88`, 0.6.5 `c13ffdde`, 0.6.6 `fb78498d` (SeforimLibrary `7ddf045`), 0.6.7 `7549ca72`, 0.6.8 `971f7dd6`, 0.6.9 `de3696ca`, 0.6.10 `02ccd881`, 0.6.11 `44febc5b` (SeforimLibrary `4f07145`), 0.6.12 `d7777e2e` (the same). No release since 0.6.1 raised the minimum library version (`20261011170830`).

### 0.6.2 to 0.6.4

From `git diff v0.6.1 v0.6.4` upstream, only these four 0.6.2 fixes were ported, because the bugs they fix exist here too:

| Upstream commit | Fix | Android files |
|---|---|---|
| `2126c238` | Typing `בבא קמא` opens בבא קמא (not בבא בתרא דף קמא), `בבא קמא יז` finds the daf, no crash on a word made only of quotes, book suggestions ranked by title tier | desktop's `ReferenceParser.kt` and `ReferenceResolver.kt` (built unchanged since 2026-11-09, `syncDesktopSearch`), `search/reference/RepositoryReferenceSource.kt`, `search/LuceneLookupSearchService.kt` |
| `90552dbc` | No author or book suggested by reading one typed word twice (`בבא ב` no longer suggests רב בבאר שבע or תוספתא בבא קמא) | `search/LuceneLookupSearchService.kt`, `search/AuthorNames.kt`, `ui/search/SearchBarViewModel.kt` |
| `51463d23` | A title being typed past its first word (`בבא ק`) puts the book before the text search, so Enter opens it | `ui/search/UnifiedSearchBar.kt` (`catBookRows`) |
| `411280b9` | The תפילת היום widget turns to the next Hebrew day at צאת הכוכבים | `ui/home/widgets/LuachWidgets.kt` (`TefilaWidget`) |

Each of these files names the 0.6.2 commit in its header. Not ported then:
- the SeforimLibrary bump (meaning-based highlighting infrastructure; it needed `LuceneSearchEngine.kt` changes with no gain for the user here). It came with the move to 0.6.7 (see "0.6.6 and 0.6.7");
- semantic search (and `41988a7d`, which keeps semantic results out of a quoted search: a quoted search here was always the lexical one alone), Filament and the Windows solar-system work, and dependency updates (nucleus, seforim-siddur, seforim-semantic), none of which exist in this port;
- `25dde83d` (`IntrinsicSize.Min` in the result preview): a crash guard for a zero-width preview that this layout never produces. Ported with 0.6.7 all the same, so the preview's layout stays desktop's.

Kept as desktop has it: typing an author's acronym with its gershayim (`ש"ך`) does not suggest that author (הרב שבתי בן מאיר הכהן). The lookup query drops the quote while the index keeps it (`ש"ך`); desktop 0.6.1 misses him the same way. An Android-only reading that finds him was tried and left out, to keep search the same as desktop.

The Android-only subtitle of תפילת היום in the tools list (`ui/tools/ToolsScreen.kt`) follows the same rule through the shared `tefilaDayAt` helper, so it turns at צאת הכוכבים together with the page it opens.

### 0.6.5

From `git diff v0.6.4 v0.6.5` upstream, these were ported on 2026-10-16, because the features they change exist here too:

| Upstream commit | Change | Android files |
|---|---|---|
| `1723de06`, `9e3d19a8` | A picked author (desktop Tab, here the row's "חיפוש בתוך") is a search scope: the row "חיפוש בספרי X: …" searches the text in all their books, base books or not, with one action (no base/all choice; Ctrl+Enter is Enter). The scope stays through the category tabs and "more from this book" and when they are left. A restored tab gets it back, and its bar searches there before the author's chip has loaded. The history keeps it (the author's id in the key, `search:a<id>:…`, titled "query — author"). The bar lists the same books the search runs in (`getAuthorDetails`). | `data/SearchScope.kt` (`Author`), `data/HistoryStore.kt`, `ui/AppState.kt` (history title), `ui/search/SearchBarViewModel.kt`, `ui/search/UnifiedSearchBar.kt`, `ui/search/SearchViewModel.kt`, `ui/search/SearchScreen.kt` (status line) |
| `f443277d`, `5e016dfa` | Citation links in the accent color, without an underline: it crossed the nikud below the letters. Desktop underlines a link under the pointer only; a finger has no hover. | `htmlparser/.../HtmlCompose.kt` (vendored; desktop's own `../htmlparser` since 2026-11-09) |
| `46a1ecb8` | Links and footnote markers in the search's passage preview in the accent color, not the parser's blue | `ui/search/PassagePreview.kt` |
| `e3051846` | Two fingers on the passage preview zoom the text, as in the books (one helper for both) | `ui/components/PinchZoom.kt`, `ui/search/SearchScreen.kt`, `ui/reader/BookTextView.kt` |
| `1d50541d` (its pin mark) | A pinned tab of the tablet strip shows a pin beside its icon or acronym, 16 dp wider (the phone's tab list had one already) | `ui/shell/TopBar.kt` |

The ported code names its 0.6.5 commit in the file's header or beside the change. Different from desktop 0.6.5 on purpose:
- In an author's books the status line says "כ־N תוצאות בספרי X", without the base/all link, as for one book. Desktop still offers "בספרי יסוד · חיפוש בכל הספרים" there, though an author's books are all searched whichever is chosen.
- Once an author is picked, their books are filtered only by what is typed after the pick. Desktop 0.6.5 filters them by the text that named the author (its field is emptied without telling the view model), so few or none of their books are listed.

Found by a review of the port against the 0.6.5 code (2026-10-16), and fixed with it:
- A suggestion lookup still running when an author is picked no longer lists its rows (a place, other authors) under the author's chip, where Enter would have opened them. Desktop 0.6.5 has the same race; here a restored author tab made it show (`SearchBarViewModel.observeQueries`).
- The Home's history widget runs a search again where it ran (its book, TOC entry or author, base or all books), as the history page and desktop's widget do; it searched everywhere (`ui/home/widgets/LibraryWidgets.kt`, `HomeWidgetsState.kt`).
- Pinch zoom acts only while two fingers are down, as desktop's TextZoom: a one-finger drag at an angle could be taken from the scrolling, which stopped the preview (and the reader) for that drag (`ui/components/PinchZoom.kt`).
- Citation links in the passage preview open their line in a new tab, as in the reader; desktop's link handler is window-wide (`ui/search/SearchScreen.kt`).
- Links in the siddur, Shnayim Mikra and the dictionary widget take the accent, as in the books, not the parser's blue, which was hard to read in dark mode (`ui/tools/SiddurTool.kt`, `ShnayimMikraTool.kt`, `ui/home/widgets/DictionaryWidget.kt`).

Not ported from 0.6.5 at the time:
- the rest of `1d50541d` (pinned tabs moved to the strip's start): pinned tabs here already come first, at the right of the RTL strip. The slides that came with it (`a991be12`, `a009b0d4`) were ported with 0.6.7 (see "0.6.6 and 0.6.7");
- `ec91acdc` (an "עוד N" menu for the tabs that no longer fit): the tablet strip scrolls, and the phone lists its tabs. Still a deliberate difference with 0.6.7;
- `90217b2b`, `17080195`, `8c96d1f4`, `b563e911` (verse quote links in the Talmud): a private package, like the siddur. Once the database carries these links, they show here as citation links;
- `f96e98f3` (shortcuts with nothing focused): ported with 0.6.7 (see "0.6.6 and 0.6.7");
- the Nucleus bump `df4b7d12`, CI and docs: desktop only.

To watch: `cc3c6712` fixes text selection in a tab shown again under Compose 1.12 (an unplaced selectable Text never subscribes to its SelectionContainer again), with a patch to Compose's bytecode. Desktop 0.6.7 is on Compose 1.12.1; this app is on Compose foundation 1.10.5 (BOM 2026.03.00), and `TabHost` unplaces hidden tabs the same way. The reader's own text selection (`ui/reader/TextSelection.kt`) does not rely on a SelectionContainer; the plain SelectionContainers are in `ui/author/AuthorScreen.kt` (`PlainCopySelectionContainer`, about :215 and :260), `ui/search/SearchParts.kt` (about :163) and `ui/search/SearchScreen.kt` (about :513). When the BOM moves to Compose 1.12, check text selection there after switching tabs.

### 0.6.6 and 0.6.7

The move to 0.6.7 (2026-10-20), with what 0.6.3 to 0.6.5 had left for it. From `git diff v0.6.1 v0.6.7` upstream and `git diff 381fbea 7ddf045` in SeforimLibrary:

| Upstream commit | Release | Change | Here |
|---|---|---|---|
| SeforimLibrary `c3190c4` (in `2265fcb`) | 0.6.3 | The search API: `rangeSnippet` takes the found line's range in the text, and `LineHit` carries it (`lineStart`, `lineEnd`), so the preview and snippets mark only the found line | **Ported**: the two upstream hunks in `search/LuceneSearchEngine.kt` (Android variant) |
| SeforimLibrary `7ddf045` | 0.6.6 | `zayit cli` tooling | **Not applicable**: no CLI here |
| SeforimLibrary `9bcac65`, `772151b`, `7c8f42f`, `651113a` | 0.6.3 | Generator and blacklist fixes; for the generator, the dao gains two link queries (`LinkQueries.sq` `changes`, `selectLineKeyById`) and their repository calls | **Already present**: library data, which arrives with library release v3. The new dao queries compile and stay unused here. core, `Database.sq`, delta-updater and generator-common are unchanged since `381fbea`, so installed libraries, deltas and the Lucene index stay as they are |
| `4fe26694` | 0.6.3 | The found line highlighted by meaning, without the query's words | **Ported with Pardes's semantic search** (2026-10-28): the results' snippets, the preview and the reader's smart find highlight by `SearchEngine.highlights`; without the pack the engine says no and the query's words are highlighted, as before |
| `25dde83d` | 0.6.4 | The preview's found-line bar drawn, not measured (`IntrinsicSize.Min` overflowed at a collapsed pane's zero width) | **Ported**: `Modifier.drawBehind` on the RTL side, `padding(start = 17.dp)` (`ui/search/PassagePreview.kt`) |
| `a991be12`, `a009b0d4` | 0.6.5 | Tabs slide to their new place on pin, unpin, reorder and reopen | **Ported** with Compose's `Modifier.animateItem()`, on the tablet strip (`ui/shell/TopBar.kt`) and the phone's tab list (`ui/shell/ZayitApp.kt`) |
| `6ba92fb7`, `ce6e2b0c` | 0.6.5 | Desktop's own slide: drag releases spared, the hit area moving with the tab, the farther-travelling tab drawn on top | **Not applicable**: `animateItem` places the items itself, and the strip here has no tab drag |
| `f8057ed1` | 0.6.7 | A new tab grows at its place instead of sliding from the strip's end | **Already the case**: a new tab is inserted next to its opener in one step (`AppViewModel.openInNewTab`), and `animateItem` brings it in there |
| `ec91acdc`, `df4b7d12` | 0.6.5 | "עוד N" chip for the tabs that no longer fit (popup, "סגור את הלשוניות המוסתרות", `+` in its menu), with a compact workspace switcher | **Deliberate difference**: the tablet strip (≥840dp) scrolls and keeps the shown tab in view; the phone lists its tabs. The strings `more_tabs` and `close_hidden_tabs` are not used |
| `f96e98f3` | 0.6.5 | The pane and workspace shortcuts work when nothing has the focus | **Ported**: the keys no view used reach `KeyShortcuts.fallback` (`MainActivity.onKeyDown`), where the front tab puts its book shortcuts: a reader tab Ctrl+B, Ctrl+Shift+B, Ctrl+K and its variants, Ctrl+J (`ui/reader/ReaderScreen.kt` `bookShortcut`), a tablet Home tab Ctrl+B for the book tree (`ui/home/HomeScreen.kt` `WideHome`). The workspace keys (Ctrl+Alt+←/→, Ctrl+Alt+N) were already handled before the views see them (`MainActivity.dispatchKeyEvent`) |
| `90217b2b`, `17080195`, `8c96d1f4`, `b563e911` | 0.6.5 | Verse quote links in the Talmud | **Not included**: a private package of the official builds. `LinesPagingSource.decorate`, the hook they use, has no counterpart in `ReaderViewModel` yet |
| `7380286b` | 0.6.6 | Alt+Home goes Home (`Key.MoveHome`, not `SystemHome`) | **Already the case**: `KEYCODE_MOVE_HOME` (`ui/shell/KeyShortcuts.kt`) |
| `58e8beb5` | 0.6.6 | The search engine's setup shared with `zayit cli` (`AcronymFrequencyCache` takes the path as a function) | **Not applicable**: desktop's CLI. `search/SearchService.kt` wires the same lexical engine |
| `37748ba7` | 0.6.6 | Website page `open.html` that redirects to a `zayit://` link | **Already the case**: the app's `zayit://` filter is BROWSABLE, so a browser hands it such links |
| `0380bb5a`, `fb1fb6e8` | 0.6.6, 0.6.2 | Filament KMP 0.7.10 and Windows fixes for the 3D widgets | **Not applicable**: the Earth, sky and solar-system widgets are drawn in 2D here |
| `2a3a2f30` | 0.6.7 | The find bar keeps its width while typing (the counter keeps a slot while matches are computed) | **Not applicable**: the bar here has a set width (the band's on a phone, up to 420dp on a tablet), so the counter coming and going only resizes the field |
| `aa87fa66` | 0.6.7 | Closing the app's last tab opens a fresh Home tab instead of quitting | **Already the case** |
| `c222f4e4`, `368dd669`, `a08c20db`, `5a1b6068`, `2a604516` | 0.6.3 to 0.6.7 | Nucleus and seforim-siddur bumps, CI, docs | Desktop only |

The deliberate differences recorded under 0.6.5 (the author status line, the author's books filtered by what is typed after the pick) stay as they are. The modified-version notices (Settings › אודות and תנאים, onboarding, the README, the site and the release notes) named Zayit 0.6.7 from then, and their lists of what Pardes does not include add the Talmud's verse quote links. File headers that name a desktop file named it as 0.6.7 has it: the desktop files the port follows are unchanged since 0.6.1, or changed only as this section and the ones above record. The headers of vendored and variant files (`search/`, `search/reference/`, `htmlparser/`) also name the commits that changed their desktop file since 0.6.1.

### 0.6.8 to 0.6.10

The move to 0.6.10 (2026-10-26), from `git diff v0.6.7 v0.6.10` upstream. SeforimLibrary is unchanged (`7ddf045`), so the library, the deltas and the Lucene index stay as they are, and so do the user `.sq` files:

| Upstream commit | Release | Change | Here |
|---|---|---|---|
| `99ce1813`, `aed6e965`, `9a86eada` | 0.6.8 | The Temple count after Rashi (the default, the year minus 68), the Rambam (69) or Tosafot (70, the count until then), each explained from the מראי מקומות with links to the lines of its sources; a gear on the card opens the options; a widget sets its options window's size (`optionsSize`) | **Ported**: `TempleCount` and `templeCountdownAt` (`data/Zmanim.kt`), `TempleSettings` (desktop's key `home_widget.temple_countdown.count`), the gear and the options page (`ui/home/widgets/TempleCountdownWidget.kt`, the explanation being desktop's `files/temple_count.txt`, which `DesktopTextAssets` in `app/build.gradle.kts` copies into the APK's assets), `HomeWidget.optionsSize` (the size of the tablet's options dialog, as desktop's window has it; `WidgetGallery.kt` used to take a tenth off every widget's), `rememberOpenSource` shared with the measures (`MeasuresWidget.kt`). The launcher widget counts after the same setting (`appwidget/WidgetData.kt`), and redraws when it changes (`AppPrefs.WIDGET_KEYS`). A phone's options sheet is laid out at its full height before the text is read: measured without it, the sheet stayed low and the text went under the screen's edge (Android 9) |
| `de3696ca` | 0.6.9 | The options window was empty on Windows: a CRLF checkout of `temple_count.txt` | **Ported**: the same `\r?\n\r?\n` split |
| `c33a13ee` | 0.6.8 | Highlighter and eraser icons in the highlight menu, for the pen beside its label and the cross of its clearing swatch | **Ported**: `ui/reader/HighlightIcons.kt` (desktop's SVG paths); the selection bar's "סמן" button and the clearing swatch of the bar and of the sheet (`ui/reader/TextSelection.kt`). The sheet's "סמן" row keeps its layout, without an icon |
| `971f7dd6` | 0.6.8 | Up to date and checking are a quiet line under the version (icon, text, re-check link); banners only for the states that call for an action | **Ported**: `AppUpdateStatusLine` under the version (`ui/settings/AppUpdateSection.kt`, `SettingsPages.kt` `AppHeaderCard`). Not yet checked (Android's check at start can be turned off) is the line's "בדוק עדכונים" link alone; a development build keeps its note above the header. Beside the icon a phone's line is shorter than desktop's, so the line flows: the re-check link goes under the status whole instead of breaking in two |
| `219899c0`, `48a1ed1b` | 0.6.10 | A notes button in the title bar (Linux and Windows) and its popup, as the favorites one: a search field, the notes grouped by book, newest first, and "הצג את כל ההערות"; the notes page and the popup share their data (`UserNotes`, `rememberUserNotes`, `noteDestination`) | **Ported**: the tablet title bar's notes button and popup, on a phone an "ההערות שלי" item in the overflow and a sheet (`ui/shell/TopBar.kt`, `ShellPopups.kt` `NotesMenuContent`, `ZayitApp.kt`, which shows `NotesPage`); `UserNotes` and `rememberUserNotes` (`ui/notes/NotesScreen.kt`). A note opens its book on its line with the notes pane, in a new tab |
| `219899c0` | 0.6.10 | The notes and favorites pages scroll (a lazy column with the Jewel scrollbar), their cards keeping their folding as they scroll out | **Already the case**: `NotesPage`, `HistoryPage` and `FavoritesPage` are lazy columns, their folding in `rememberSaveable` |
| `ff23a749` | 0.6.10 | The book details pane hidden by default | **Ported**: `ReaderPrefs.bookDetails` (the search's pane shares the setting, as desktop's does) |
| `93cc89d7` | 0.6.10 | The solar system to scale in its full window (NASA's sizes and distances, a zoom up to 3000×) | **Not applicable**: the year cycle here is a flat diagram of the Earth's orbit, without the bodies' sizes, distances or a zoom. Its setting (`toScale`) is not declared here; a settings backup carries it as it is |
| `0d6d3310` | 0.6.10 | The screen kept awake only while the window has the focus, and the Temple animation decoding no frame while the window is hidden | **Already the case**: `FLAG_KEEP_SCREEN_ON` holds only while the window is shown, and the animation plays only while it can be seen (`AnimatedTempleBackground`) |
| `b30831ed`, `bdab85da`, `edf12d71`, `762b17f4`, `f5d800bb`, `ea3971e7`, `39320b54`, `663f7ebd`, `8633afa5`, `4c324013`, `ccefa453`, `659b3eec` | 0.6.8 to 0.6.10 | Nucleus, Zayit's site, README and screenshots, and the e2e scenario that shoots them | Desktop only |

The modified-version notices (Settings › אודות and תנאים, onboarding, the README, the site and the release notes) now name Zayit 0.6.10. File headers that name a desktop file name it as 0.6.10 has it: the desktop files the port follows are unchanged since 0.6.7, or changed only as this section records.

Tested on an Android 9 emulator at phone, Jelly Star (240dp) and tablet sizes. Besides the two phone fixes above, the 240dp phone needed two more: the widgets' options footer flows (`WidgetOptions`: "סיום" squeezed beside "שחזור ברירת המחדל" broke a letter a line, in every widget's options), and under 300dp the settings header puts the icon above the name and version (`AppHeaderCard`: beside it, the update line took a word a line).

### 0.6.11

The move to 0.6.11 (2026-10-28), from `git diff v0.6.10 v0.6.11` upstream and `git diff 7ddf045 4f07145` in SeforimLibrary. The library gains two link queries (`getReferencesForLines`, `getSourcesForLines` in `LinkQueries.sq`) and the long-query fix of the search; no schema change and the same minimum library version, so the library, the deltas, the Lucene index and the user `.sq` files stay as they are:

| Upstream commit | Release | Change | Here |
|---|---|---|---|
| `540b80d3` | 0.6.11 | A מראי מקומות pane: the places that refer to the line (REFERENCE and מסורת הש״ס both ways, עין משפט forward) as the search's results: a book at a time, its first passage cut around its quote of the line, "עוד N מקומות", tabs by kind and by category, a tap opens the book there. The מקור pane is drawn by the same view, and its paging and the line snapshot's sources (the inverse links) go. A heading stands for its section, a multi-selection for its lines, as for the commentaries; the rail's buttons are enabled by the panes' own queries. Beside the text the panes are columns side by side in the rail's order, and under the text the sources come first | **Ported**: `ui/reader/LineReferences.kt` (as desktop's, the lines read 400 at a time for SQLite below 3.32) and `LinePlacesPane.kt`, `ReaderPane.References`. Tablet: its rail button between תרגומים and מקור (desktop's `Library_books` icon), the pane beside the text, with תרגומים and פרטי הספר now columns beside it, and מקורות at the start of the row under the text. Phone: its pane tab and toolbar action, between תרגומים and מקור; the buttons the toolbar can't hold go under עוד from its end, so in a book of the Torah on a 411dp phone (seven buttons for five places) ניקוד and שנים מקרא do, and מקור stays (the owner's choice, 2026-10-28). `LineConnections` reads forward links only, `LinksPane` shows the targumim only. The rail and the pane share one query (`ReaderViewModel.placeLinks`, an LRU of 16) |
| `540b80d3` | 0.6.11 | The search page's result row, title, snippet and filter tabs shared with that pane; the results follow the text zoom (`LocalResultTextScale`); "עוד" beside the tabs a link, not a tab | **Ported**: `ResultRow`, `ResultTitle`, `SnippetText`, `LocalResultTextScale` and `resultSp` in `ui/search/SearchParts.kt`, `FilterTabs` in `SearchScreen.kt` |
| `715aef21` | 0.6.11 | Ctrl+Alt+Shift+K opens the references pane | **Ported**: `bookShortcut` |
| SeforimLibrary `0749fbd` | 0.6.11 | Long queries: the dictionary forms of a query's words share a budget (all of them up to five words, fewer beyond), and Lucene's clause limit is raised to 4,096 | **Ported**: the budget in `search/LuceneSearchEngine.kt`. The clause limit stays Android's own 16,384 |
| `72f2de21` | 0.6.11 | The Earth and solar system widgets turned off on a GPU unfit for 3D, where Filament crashed (Windows), and Nucleus `3.0.0-dev-202610272317` | **Not applicable**: those widgets are drawn with Compose here, without Filament |
| `8ed3c123`, `b19ba7c4`, `c31d5391` | 0.6.11 | The Windows jump list kept while the app is closed; the Linux launcher entry's English name; the commented-out links button removed | **Not applicable** |

Also from this move: the notes glyph is desktop's `NotebookPen` (Lucide's notebook-pen: 0.6.10's title-bar notes menu, the rails, the notes page and widget), and the book tree's button desktop's `Library`, in place of Material's EditNote and LibraryBooks, which looked like the references' `Library_books`.

Tested on the API 33 emulator on 2026-10-28, on a test library of Bereshit, Berakhot and Mishnah Berakhot with their links (the full-text index included), at phone (411dp) and tablet (1280dp) widths:
- מראי מקומות on ברכות מה. (13 books, 21 places, tabs הכל / עין משפט / מסורת הש״ס) and on בראשית א, א (38 books, 164 places, tabs by category: אחרונים, ראשונים, משנה, קבלה, מדרש, עוד); מקור on רש״י על ברכות; the quotes in bold; beside the text on the tablet.
- The quote is the slow part: for a long line (a mishnah, a long Rashi) its search plan took 30 to 45 seconds on this software-emulated CPU, and about two minutes on the first line after the app started, while the dictionary loads; the passages show from their start until then. A real phone is many times faster; short lines took a few seconds even here.
- A 20-word query ran and found its passage, with the quote highlighted.
- The search results grow with the text size (two steps up, from the reader's גודל), and on a Jelly Star (240dp) the pane opens from עוד, its tabs in one scrolling row.

### 0.6.12

The move to 0.6.12 (2026-10-29), from `git diff v0.6.11 v0.6.12` upstream. SeforimLibrary is unchanged (`4f07145`), so the library, the deltas, the Lucene index and the user `.sq` files stay as they are. htmlparser is vendored again, at 0.6.12 (`app/src/androidMain/htmlparser`; since 2026-11-09 the build compiles desktop's `../htmlparser` instead, the same files):

| Upstream commit | Release | Change | Here |
|---|---|---|---|
| `2370372c`, `b41e8cf4` | 0.6.12 | The commentary anchors (`<i data-commentator data-order>`) become passages of a line (htmlparser's `COMMENT_SEGMENT_TAG`, `CommentAnchor`, `anchorOrder`, kept only for the commentators asked for). Where each base book's anchors lead is resolved offline against the DB: 186 protobuf tables under `resources/comment-anchors` (4 MB, 305,182 anchors). Hovering a line underlines its passages that an open commentator explains, as trays; a click selects one with its line, part of the line selection (`ContentState.selectedPassage`, dropped by any other change of the selection) | **Ported**: `ui/reader/CommentSegments.kt` (desktop's `segments/CommentSegments.kt` and `CommentAnchorTargets.kt`, the tables read from the APK's assets: `DesktopTextAssets` copies desktop's folder in, nothing is kept twice), `LineItem` (the anchors' passages, `PassageHit`, the trays), `ReaderViewModel.onPassageTap`, `ReaderUiState.selectedPassage` with `withPassageOfItsSelection` on every write of the selection. **Adapted to touch**, which has no pointer to hover with: the primary line's passages are drawn faintly at rest (desktop's hovered look), the selected one at full; a second tap on the selected passage, or a tap beside it on its line, lets it go, on a phone before a tap hides the bars |
| `93d65d35` | 0.6.12 | Nothing fades in the commentaries any more: the commentaries the passage leads to stand out on a light tint of the accent. Only the commentators the pane shows on its current page offer their passages (`visibleCommentatorIds`, none while it is hidden); the passage's commentator anchors the pager; its column brings the first commentary into view, reading further pages when needed | **Ported**: `LinkItem(isInPassage)` (the tint, faded in), `CommentatorColumn` and `PagedLinks.indexOfFirst`, `ReportVisibleCommentators` (the tablet grid's page; on a phone the one commentator shown), and both pagers turned to the passage's commentator |
| `84f0a6ca` | 0.6.12 | The search's preview always beside the results, in a split pane like the others (the list at least 380dp, the passage 300dp) instead of only from 1000dp; the list's share kept for every search tab and across restarts (`search_list_split`, 0.34 by default); Ctrl+click no longer opens a result in place | **Ported on tablets**: two panes whenever the tablet layout has room for both, the handle between them (`SplitHandle`), the share in `AppPrefs.searchListSplit` (desktop's key, not in a backup, as on desktop). **Not on a phone**: there is no room for both, and a tap opens the result, as before |
| `e0fc7105`, `f26bcb8c` | 0.6.12 | Anonymous error reports (Sentry), on by default, with a switch in Data management; the startup update check can be turned off under the app header; CONDITIONS gains a privacy section, its update paragraphs shown only where they apply (`ConditionsText`, `InstallInfo`) | Error reports: **not applicable**, the app sends none. Update check: **already the case** (`AppPrefs.appUpdateCheck`, a card in כללי), its title now desktop's string "בדיקת עדכונים אוטומטית בהפעלה". The terms (`CONDITIONS_MARKDOWN`) gain a privacy section: no error reports, and the update check and how to turn it off |
| `727de5f9` | 0.6.12 | The error report's mailto link opens the mail client, not the browser (macOS, Windows) | **Not applicable** |
| `f752366b`, `1af72e1e`, `d4aff543` | 0.6.12 | The Microsoft Store package (AppX), its listing and pictures, Zayit's and Tavnit's privacy pages on Zayit's site; local builds versioned from the latest git tag | **Not applicable** |
| `d7777e2e` | 0.6.12 | Tests fixed (a pinned date in the widget screenshots, a search test's coroutines joined) | **Not applicable** |

Tested on the API 33 emulator on 2026-10-29, on a test library of the Tur with its commentaries (Beit Yosef, Bach, Prisha, Drisha, Darkhei Moshe; `make_subset_db.sh … 380` with `MAX_LINES=60000`, which keeps the full DB's line ids the tables point to) and a full-text index built for it:
- Phone (411dp), טור סימן א with the commentaries pane on Beit Yosef: the line's Beit Yosef passages drawn faintly; a tap on "והתחיל בעז כנמר" draws its tray at full and brings Beit Yosef's comment on it to the top of the pane, tinted; a second tap on it lets it go; with a passage selected, a tap beside it on the line lets it go and the bars stay; with none, the same tap hides the bars, as before.
- Tablet (1280dp): the grid's Beit Yosef and Drisha both offer their passages; a tap on "פרט" tints Drisha's comment in its column.
- Search for "עז כנמר": two panes at 1280dp and at 960dp (one before), the handle dragged toward the passage widening the list, the width kept at the next size.
- The terms (onboarding) show the privacy section.

Fixes land in waves:
1. 0.6.1 engine, zmanim, places and network trust.
2. Shell, settings and tools.
3. Search and reader.
4. Final sweep.

## Pardes desktop's semantic search

Pardes desktop's own semantic search (חיפוש לפי משמעות, `SEMANTIC_SEARCH.md` and `docs/SEMANTIC_PLAN.md` at the repository's root): Dicta's open model, fine-tuned and distilled in [efrul/pardes-semantic](https://github.com/efrul/pardes-semantic), int8 ONNX, and a Lucene HNSW index of the library's lines, fused with the search by words (RRF). Ported on 2026-10-28 with the same model and the same pack (release `semantic-2-v3-20261012193827`), not approximated: desktop's files that compile on Android are built unchanged (`syncDesktopSemantic`), the others are Android variants with desktop's package and class names in `search/semantic/`, each with a header listing its changes ("Android:"). Desktop's unit tests of the fusion, the precedence by level, the passages, the swap at start, the choice of the pack and the settings opened at start run on the port unchanged (`syncDesktopSemanticTests`, 49 tests), and the tokenizer's parity runs on a device (`HfTokenizerParityTest`).

| Desktop | Here |
|---|---|
| `HybridSearchEngine`: RRF with the model's dense weight, the lexical leaders that hold a quote, the precedence of the earlier level, refined snippets, highlights by meaning, smart find, the fallback to the words alone | **Ported** (`search/semantic/HybridSearchEngine.kt`): the book levels and the lines a dense hit needs are read through the app's own SqlDriver (`BookLevels.kt`, `LibraryLines`), as every other read of `seforim.db` here; the logger is `android.util.Log` |
| `IndependentSemanticSearch`, `OnnxEmbeddingProvider`, `OpenModelSpec`, `HfTokenizer`, `VectorIndexBuilder` (its reading side) | **Ported**: `NIOFSDirectory` (never MMap); ICU's regex has no `UNICODE_CHARACTER_CLASS`, so the tokenizer spells out Oniguruma's `\w`, `\s` and `\d`; org.json's `keys()` instead of `keySet()` and the API 26 forms of `Files`, `Optional` and the hex digits; the model is found beside the index only (no `PARDES_MODEL_DIR`, no legacy model) |
| ONNX Runtime 1.17.1 | **1.22.0**, the first whose two Android libraries (with its JNI library) are aligned to 16 KB pages, arm64-v8a and x86_64 only; R8 keeps `ai.onnxruntime.**` (JNI by name) |
| `withSemanticSearch` (AppCoreBindings): the engine wrapped where the addon is installed | **Ported** (`search/SearchService.kt`): on a 64-bit device that Android does not count as low on memory (`SemanticSearchSupport`: the model takes some 240 MB once loaded); a 32-bit or Android Go device keeps the lexical engine, and Settings shows no semantic section there |
| The pack: `SemanticPackReleases`, `SemanticPackInstaller`, `PendingSemanticPack`, `InstalledPack` | **Ported** (`search/semantic/pack/`). Deliberate differences: a download streams into the staging folder as it unpacks (as the library's download does here), so nothing of 2 GB is kept in between and a stopped download starts over; the swap's request is in the app's private files; the swap runs at the first start of the shell (`MainActivity`), before the search opens |
| Settings › ניהול נתונים › SemanticPackCard and its view model | **Ported** (`ui/settings/SemanticPackSection.kt`, `search/SemanticPackManager.kt`), with desktop's strings. Android: the download or import goes on in a foreground service with a notification (`SemanticPackService`), as the library's; "ייבוא מקבצים…" takes the files picked together (the system's picker shows no folder): the two zips, or the manifest with its parts. Unzipped folders are not offered there: the transfer scripts copy those |
| Desktop 1.0.3: `SemanticPackPrompt` (`main.kt` opens Settings › ניהול נתונים on the card at every start while no pack is in use), the card framed and brought into view, its lines on installing with internet and without, "לפתוח את המסך הזה בכל הפעלה", the room an install needs (`installBytes`), and the wording without "חבילה" | **Ported** in 0.6.1 (`ui/settings/semantic/SemanticPackPrompt.kt`, with desktop's package and names; desktop's `SemanticPackPromptTest` runs on it unchanged). Android: `MainActivity` runs it once the start is Ready, only for a plain start (not a link, a launcher shortcut, a widget or a rotation), after an update dialog; the settings are an overlay of the one window. An install needs the unpacked size and the margin, the download being unpacked as it comes. Desktop's `SemanticPackCardUiTest` (a Compose desktop test) is not run here |
| The find bar's smart mode (`find_smart_mode`, BookContentView `semanticFind`, LineItem `smartRanges`) | **Ported**: the toggle (desktop's magic-button icon) on a 64-bit device, the book's 60 lines closest to the query by meaning, each lit with `highlights`. Under 300dp (Jelly Star) the toggle is left out for the field's room, and the bar is smart while it holds the search's query, as before; without the pack the smart mode finds the lines the search finds by words (Android's, see "Search") |
| `LongQuerySearchEngine` (with the semantic search, in `framework/search/`): a query too large for Lucene's 4,096 clauses searched as an exact quote | **Not needed**: Android's lexical engine allows 16,384 clauses (SeforimLibrary `0749fbd` above), and the fusion goes on with the dense side alone when the lexical one fails, as desktop's does |
| `warmUp` at start (the model and the vector graph loaded in the background) | **Not done**: the model loads when the first search asks for it, so the 166 MB model costs no memory to whoever does not search |
| The transfer of a library from desktop | `tools/push-desktop-library.sh`/`.ps1` copy `pardes-model/` and `pardes.vec.lucene/` with it when desktop has both, and the library's moves to and from a memory card take them along (`LibraryMover`); a full library install deletes the vector index, as desktop's does, and keeps the model |

## Pardes desktop's search in categories, several books together, and the commentators' groups

Ported on 2026-10-30 from Pardes desktop (`d85afee`, `5418012`, `574f3d5`, `d27e086`):
- **A category in the search bar:** the categories the typed text names (`תלמוד`, `שולחן ערוך`, `רש"י על התורה` → תנ״ך › ראשונים › רש״י › תורה, `אחרונים על הש"ס` → תלמוד › בבלי › אחרונים), with a folder icon, searched whole. The matching is desktop's `CategorySuggestions.kt` and `SearchKey.kt`, built unchanged (`syncDesktopSearch`); its test runs on the port (`syncDesktopSemanticTests`).
- **Several books and categories together:** "חיפוש בתוך" (Tab) on a book or category adds it, each a chip ("הוספה לחיפוש" once one is picked), and the text is searched in all of them (`SearchScope.Multi`; `SearchScope.Category` is a scope again). One book alone stays the bar's book, with its TOC; in it, the other books and categories the text names come after its TOC entries, to add. Desktop's `ScopeItems.kt` has an Android variant (`search/ScopeItems.kt`): it names Android's own `SearchScope`. The history keeps a category in its column and several books and categories in the key, as desktop.
- **"כל המפרשים" and each group's checkbox** in the commentators list (the tablet's list and the phone's "סנן" sheet): checked when all are, half when some are.
- **Tablet commentaries:** the pages side by side (`HorizontalPager`), turned by a sideways swipe or their dots, in a row above them. The phone kept its pages of one commentator each, with the chips as their indicator.
- Not ported: a commentator split off into a pane of its own (desktop's dock of line panes has no counterpart here).

## Pardes desktop's whole groups of commentators kept from line to line

Ported on 2026-11-01 from Pardes desktop (`3c6bae9`, `49b456d`):
- **"כל המפרשים" and each group's checkbox kept:** a group checked ("ראשונים על התנ״ך") shows on every line all of its commentators, those a line is the first to have included, until it is unchecked (then none of them, on any line); "כל המפרשים" does it for all of them, and unchecked leaves none. A commentator unchecked meanwhile stays hidden on the other lines. Desktop's `CommentatorSelection` is `data/CommentatorSelection.kt`, saved by book in `AppPrefs` (`commentators_`, `commentators_all_`, `commentators_groups_`, `commentators_hidden_groups_`, `commentators_excluded_`); its test runs on the port (`androidUnitTest`). A line's list is read with each commentator's group (`listedCommentators`); a group checked or unchecked counts its commentators of other lines that the book remembers or hides, their group found by `LineConnections.groupOf` (desktop `commentatorGroupOf`).
- **A line's commentators derived from the book's on every line**, as desktop reapplies them: the reader kept a line's own selection once something was changed there, without what was checked since on other lines. And a line where none of the book's commentators is listed took the whole remembered set for what it showed, so checking one of its commentators, or "כל המפרשים", replaced the book's commentators with that line's.

## Pardes desktop's categories in their base books alone, and the category named first

Ported on 2026-11-01 from Pardes desktop (`37d4fe6`):
- **A category in its base books alone:** a category that holds base books and others (`תלמוד`, `תנ״ך`, `משנה`, `משנה תורה`, `שולחן ערוך`, `טור`) is suggested twice, whole and "ספרי יסוד בלבד": its texts without their commentaries (תלמוד's 76 tractates, not its 2,270 commentaries). Its chip says "(ספרי יסוד)", the status line switches between "חיפוש בלי המפרשים" and "חיפוש גם במפרשים" (desktop `941bdfa`), and `SearchScope.Category.baseBooksOnly` / `SearchScope.Multi.baseOnlyCategoryIds` keep the choice in the tab and the history (key suffix `y`, as desktop). The suggestions' doubling is in desktop's `CategorySuggestions.kt`, built unchanged.
- **A category's books from the catalog:** `search/LibraryCategories.kt` (desktop's `LibraryCategories`) reads every category's books, and its base books, once for the app from the catalog (`CatalogAccess.readCatalog`: catalog.pb, or the database's tree, which now reads `isBaseBook` too). A search in a category no longer loads its books whole from the database in each tab (four queries a book: 2,346 books for תלמוד).
- **The category named as typed comes first:** `משנה תורה` suggests the category before the books whose titles begin so (it suggested `משנה תורה, מסירת תורה שבעל פה` first), and before the books only an acronym names so, in a library that calls the Rambam's books `משנה תורה` too (desktop `941bdfa`); a book's own title before it. In a book the categories named as typed come before the other books to add.
- **The meaning search's count and its end:** with the semantic pack, the results are the fused list alone, the lexical side's first 150 and the dense side's 150 (some 300 lines), and the count is the list's length, as in Zayit and on desktop. A search the dense side doesn't answer (no model, no vector in its books) is the lexical side's whole list. (Desktop `6a1aa27` had the list go on past the candidates; taken back on 2026-11-04, as Zayit.)
- **The category tabs count the meaning search's lines:** with the semantic pack, the tabs and a book's "עוד N תוצאות" came from the facets, which count the lines the words find, while the list also holds up to 150 lines found by meaning alone: "הזמר שזימר שלמה" in all the books had one tab, חסידות, for 151 results from many categories. The hybrid session gives the books of the lines its meaning search found alone (`MeaningFacets`, desktop's, built unchanged; a dense hit carries its book from the vector index), and `SearchViewModel.withMeaningHits` adds them with their categories to the facets before the tabs are built, as desktop `d4711ac`. Its test, `MeaningFacetsTest`, runs on the port.
- **The library's other categories as tabs:** with the semantic pack, a search in the whole library offers the library's other top categories after its results' tabs, behind "עוד" (in the base books, those that hold some): the list holds only the first lines found, while a tab searches its category again, where the meaning search finds its own closest lines. `SearchUiState.otherCategories`, from desktop's `otherTabCategories` (`MeaningFacets.kt`), as desktop `ac5447e`.

## Pardes desktop's books and authors found by name

Ported on 2026-11-03 from Pardes desktop (`67fe471`):
- **The title index:** desktop's `framework/search/titles` (`TitleText`, `TitleAbbreviations`, `BookTitleIndex`, `BookTitleIndexLoader`) and `AuthorNames` are built unchanged (`syncDesktopSearch`; the vendored `search/AuthorNames.kt` is gone). `search/TitleIndex.kt` builds the index once a library, off the main thread, from `CatalogAccess.readCatalog` and three queries through `SplitDatabase`, and `search/SearchService.kt` hands it to the lookup. The rules are Klei Kodesh's Kitvei Hakodesh (credited in Settings › רישיונות): every word found as typed or as another spelling of it (the article, a vowel letter more or less), in the title, a category above the book or an author's name, the last one begun; acronyms with their list and the book's own; one typo a word when nothing else is found.
- **Where:** the bar's book and author suggestions and the library tree's search (`ui/library/LibraryTree.kt`) call `suggestBooks`/`suggestAuthors` as before (`search/LuceneLookupSearchService.kt`, which asks the title index first, then its own index); the panel of what a search names (`search/SearchEntityFinder.kt`) ranks with it too.
- **The author of the book typed:** `ui/search/SearchBarViewModel.kt` offers the authors of the first two books the query names (`מחבר משנה ברורה`, `ui/search/UnifiedSearchBar.kt`), after those found by name, each once.
- **Tested:** desktop's `BookTitleIndexTest` runs in the unit tests (`syncDesktopSemanticTests`); the cases measured on the October 2026 library are desktop's `TitleSearchE2ETest`.
- This ends "Kept as desktop has it" for `ש"ך` above: the author is found, on both.

## Pardes desktop's base books told apart by the commentary links

Ported on 2026-11-03 from Pardes desktop (`19c9f92`):
- **A category's base books where none is curated:** the library's isBaseBook marks 386 books of the great corpora alone, so `מהר״ל מפראג` (his 9 books and 9 books of notes on them, הרטמן's and "הערות ומקורות על תפארת ישראל") was never offered "ספרי יסוד בלבד". Desktop's `BaseBooks.kt`, built unchanged, tells them apart by the library's commentary links (one query, `BaseBooks.COMMENTARY_PAIRS_SQL`, through `LibraryStore.driver()`): a commentary is a book that comments on a book of the same category; the others are its base books, but for those titled הערות…, ביאור…, פירוש… or below a category named מפרשים. A category whose commentaries on its own books are under 5% of its books isn't offered so (שו״ת: one of 405). On the October 2026 library, 28 more categories are offered so: מהר״ל מפראג, קבלה › זהר (the זהר comments on the Torah, outside, so it is a base book there), ספר יצירה, הגדה, חובות הלבבות, משנה › אחרונים…
- **The curated ones lose their notes:** הערות בובר על מדרש משלי, הערות ותיקונים על מדרש אגדה and those below a מפרשים (מאיר עין על סדר עולם רבה, חפץ חיים על ספרא) are no longer base books of מדרש.
- **A category not offered so** searches all its books when a tab or the history still asks for its base books alone, not none.
- `search/LibraryCategories.kt` reads the links with the catalog, once (`LibraryCategories.of(catalog, commented)`); desktop's `BaseBooksTest` runs on the port.

## Pardes desktop's dictionaries from Klei Kodesh's data

Ported on 2026-11-04 from Pardes desktop (`66ae16e`):
- **Six more dictionaries in the card:** מצודת ציון (31 books), ביאור המילות of the Malbim (15 books), the מיקרופדיה תלמודית and מחברת מנחם, by Klei Kodesh's index of their headwords in the library's books; and, words with their text and no book to open, Klei Kodesh's Aramaic-Hebrew dictionary (7,605) and Hebrew Wikipedia's acronyms (673, CC BY-SA), credited in the entry and in Settings › רישיונות. Each indexed entry is checked against the line of the library it names (the index was built on another Otzaria library): one whose line doesn't hold its headword is left out, and counted in the log (`DictionaryIndex`).
- **A word's synonyms and other spellings** (Klei Kodesh's links of kind נרדף and כתיב, checked by a model) above the results for the word typed and in its entry, as tags; one tapped is looked up.
- **The data:** desktop's `resources/kleikodesh/dictionary.tsv.gz` (459 KB, without HaMichlol's definitions since 2026-11-05, packed by `scripts/kleikodesh_dictionary.py`), copied into the APK's assets by `DesktopTextAssets`, not kept twice. `data/KleiKodeshDictionary.kt` ports desktop's `KleiKodeshDictionary.kt` but for reading the pack from the assets; the parsed entries go to the disk cache with the others (v3, which keeps each entry's book).
- **Tested:** `data/KleiKodeshDictionaryTest.kt`, as desktop's.

## Pardes desktop's fixed copy of lexical.db

Ported on 2026-11-03 from Pardes desktop (`722af18`, docs/LEXICON.md):
- **The dictionary the search reads:** `search/PardesLexicon.kt`, desktop's `PardesLexicon` (same derivation, same fingerprint, `pardes-lexical.db` next to lexical.db): lexical.db without its 4,711 bases that no form points to, which hid the paradigm of ברכות, הלכות, לאכול, תפלין, and with each base's forms numbered by the lines of the text index that hold them, so the 32 a word keeps are the common ones (שלוש keeps שלש). The platform SQLite instead of JDBC, NIOFSDirectory for the index; no Lucene index is built on the device.
- **When:** desktop's warm-up waits for the build; here the engine opens on the first search, so `search/SearchService.kt` asks for the file before it reads the library key, which holds the file's inode: after a library install or update the first searches read lexical.db while the copy is built in the background, and the first search after it ends reopens the engine with it.
- **Not tested on a device:** compiled only (the container had no room for the emulator next to the library); the derivation is desktop's, tested there (`PardesLexiconTest`) and measured on the October 2026 library.
- **Version 2 since 2026-12-01:** the defective spellings (כתיב חסר: a form without an inner ו or י that some line holds and the dictionary lacks becomes a form of the same base; `defectiveForms`, docs/fusion-compare/SPELLING.md), as desktop's since 2026-11-09 (`da8dce1e`). A desktop file copied to the phone has the same fingerprint again.

## Pardes desktop 1.0.8 to 1.0.12

Everything Pardes desktop gained after Android 0.9.0 (2026-11-05, desktop 1.0.7), from its commits and the change map's
features, ported or not. Android 0.9.1 (2026-11-24) brought only the default zmanim and what the build takes from
desktop as it is (the bar's suggestions). Ported on 2026-12-01:

| Desktop | Here |
|---|---|
| The fusion `fusedScores` ("p12wl": a word-for-word lexical hit weighs three, the dense side's short lines out of a search of several books, the window's bonus; `d154ff66`), the dense walk started again out of a trap of repeated lines (`0b9eecd9`), the passages stopped with their session (`Refining`, `36e2f7fd`), a session's list shown in part (`SessionViews`, `cebdf671`), `WordsEngine` | **Ported**: `search/semantic/HybridSearchEngine.kt` and `IndependentSemanticSearch.kt` made again from desktop's files with their Android changes; `Refining`, `SessionViews` built unchanged; desktop's `HybridSearchEngineFusionTest`, `DenseTrapTest`, `RefiningTest` run on the port. The logger is desktop's names on `android.util.Log` (`logger/Logger.kt`), so desktop's log lines compile unchanged |
| `PardesLexicon` version 2 (`da8dce1e`) | **Ported** (see above) |
| The semantic pack's swap kept for three starts and a folder in use waited for (`61e6a8ee`), a pack installed without its number named by the newest (`7bc2fb39`), the staged pack's info (`fa1e9f0b`), the release lists read lately (`ReleaseLists`, `7b4a91e9`) and a manifest's info (`infoOf`) | **Ported**: the pack's Android variants made again from desktop's; `ReleaseLists` built unchanged; desktop's `PendingSemanticPackTest` and `SemanticPackReleasesTest` compile and pass again (they had not compiled on the port since 2026-11-13). The card's line on the staged pack (`fa1e9f0b`) and the start's offers (`eb0c7aba`, StartOffers) are ported too (see below) |
| "העתק טקסט בלבד" (`7c69559a`, `14973fee`: only where the selection has punctuation) | **Ported**: desktop's `LettersOnly.kt` built unchanged; `SelectionAction.CopyLettersOnly` |
| "פתח במילון" (`4540fe11`, `a28cd709`: lit only for what the dictionaries have), the dictionary's window focused (`491750e4`), a word found without its prefixes (`b7cb9529`, `587913cb`) | **Ported**: `ui/home/widgets/DictionaryLookup.kt` (desktop's lookups and `DictionaryLookup`); the reader's menu opens the dictionary's tool page on the entry; the card finds a word with `lookupAsRead`; the tool page's field takes the focus when it opens without a word |
| "העתק עם מקור" of a commentary or targum cites its own book and lines (`14973fee`) | **Ported**: for the panes (`commentaryCopyWithSource`, desktop's `CommentarySource.kt`) and the daf (its located lines, `locatedLinesOf` and `copyWithSourceOf`) |
| A copy cut of its spaces (`221cc696`) | **Ported**: `copyText` and the plain clipboard of `PlainCopySelectionContainer` trim; the copy with source too |
| The commentator kept from line to line (`78abc0b6`) | **Ported**: desktop's `KeptCommentator.kt` built unchanged, on the phone's pager and the tablet's grid (a swipe, a dot or a chip is the reader's turn); `KeptCommentatorTest` runs on the port |
| The reader's default commentators, the pin of "כל המפרשים" (`24f7c58e`) | **Ported**: `data/CommentatorDefaults.kt` (desktop's classes as they are), the `commentator_default` table (in the backups, as desktop's), the pin with its tooltip on a long press. *Different on purpose:* a book's commentators are kept for the book here, not for a tab, so the default is taken by a book that has none kept |
| The verses the Talmud quotes as links (`dcd2557c`, `2940dc2f`), the Chavruta's notes' marks (`912dc679`) | **Ported**: desktop's `VerseQuotes`, `VerseLinks`, `NoteLinks`, `QuoteLinksFeature` and `CatalogPresets` built unchanged, `TextLinks` too since Sefaria's port, `LibraryLinks` as an Android variant; the reader decorates each chunk as desktop's LinesPagingSource each page |
| The Chavruta's notes open as commentaries, the Gemara as its source (`e4a35b2d`) | **Ported**: `ReaderViewModel` asks a book's links where its flags say none (`LibraryLinks.connectionsOf`) |
| "קישורים נוספים" in the references pane (`e4172160`) | **Ported**: `ReferenceKind.More`, the links read by `LibraryLinks.of` |
| A book's commentaries of one time in the bar: "ראשונים על בבא בתרא" (`af94fd72`) | **Ported**: desktop's `CommentaryGroups.kt` built unchanged (and its test), `LibraryCategories.named`, the links counted |
| The result tabs filter the list found, several at once (`cebdf671`, `14973fee`), and are the bar's categories (`4daf43fd`) | **Ported**: a tap picks a tab alone, a long press (desktop's Ctrl+click) adds one or takes it out; with the semantic search the fused list is filtered with no new search (`SessionViews.view`), else the categories are searched as before; picked after a search of the whole library, they become the bar's chips (`scopeChanges`). The bar does not take the keyboard then (desktop's `focusBar`): it would cover the results on a phone |
| The results in the library's order (`ce4b774d`, `a37f5fa0`, `302207ce`, `0c856c75`) | **Ported**: desktop's `CatalogOrderSearch.kt` and `RecentFacets.kt` built unchanged (and their tests), `LibraryCategories.bookOrder`, the status line's "מיון לפי סדר הספרייה" / "מיון לפי רלוונטיות" and "ועוד N קרובות פחות:", kept with the tab (`Destination.Search.catalogOrder`) |
| The search by meaning a toggle at the bar's end (`2a07d54e`, `e3ecf7a5`, `cd1be955`, `ffa131b5`) | **Ported**: `search/SearchModes.kt` (desktop's, its settings on AppPrefs under `search_mode.last`), `ui/search/SearchModeSwitch.kt`; on the results it searches again in the tab and is kept with it, on the Home it is the next search's |
| An author's name brings all his books (`48702782`, `2ee87a6b`), an author named by a book of his so marked (`8157fe35`) | **Ported**: desktop's `AuthorBooks.kt` built unchanged; the bar's rows in desktop's order (`catBookRows`) |
| The Home's study plans (הלימוד שלי, `063e0e60`, `fa5b187d`, `f269a204`): a book or a whole category, by the depths of its contents, a daf or a unit's name, so many for so many days, the days of the week, the day's part ticked, a tap opening it | **Ported**: desktop's `StudyPlanStore`, `StudyParts`, `StudyBooks`, `StudyPeriods` and the `study_plan` tables built unchanged (in the backups, as desktop's), their tests run on the port; the card (`StudyWidget.kt`) and the editor over the screen (`StudyPlanEditor.kt`) are Android's, the reckoning between them desktop's (`StudyPlans.kt`) |
| The Home's big name hidden from Settings › תצוגה (`afbdea39` request 67, `ff3d2c09`), a card's book opened in place of the Home (request 72), the book tree opened on the open book (61), an author's page with every category open (66) | **Ported**: `AppPrefs.showHomeLogo` under desktop's `home_logo.shown` (portable, as desktop's), its card after the wallpaper's; `rememberHomeWidgetsState` opens in the Home's tab, the tools still in a new one; `LibraryViewModel.revealOpenBook`; `AuthorScreen` |
| The Home's "arrange" past 20 widgets, in groups (`14d7ed23`) | **Ported**: desktop's `ArrangeInGroups.kt` copied, and its two lines in `ArrangeLayout.kt` |
| The passage beside the results read as a book (`a5d9d1ec`): its text selected under the reader's menu of what a passage not opened can do, 30 more lines past an end up to 600, a tap on a line opening the book once no second tap follows | **Ported** for the tablets' preview: `ui/search/PassageReading.kt` (desktop's reading; the reader's selection, its bar and sheet with the passage's actions, `SelectionMenuSpec.only`); its lines in a list keyed by line, so lines added before keep what is read in place. A link in it opens only itself (`9bebe0e0`) already: a link's click is not the line's on Android |
| "More from it" shows the book alone, and the way back brings the tabs picked back; one book's screen for a book checked alone in the tree of books, and not for one checked with other places (`a8d625e1`) | **Ported**: `SearchViewModel.showMoreFromBook` and `backFromBook`, and `SearchScreen`'s `inBook` and `oneBook` (the bar's book counting only with nothing marked, the book checked alone named by its results). Android's tree keeps its books apart from "more from it"'s (`treeBookIds`), which searches its book alone |
| The find in a book: a maqaf, a paseq or a run of spaces between two words found by the query's space (`f236a01e`: כה אמר finds כֹּה־אָמַר and כֹּה ׀ אָמַר) | **Ported**: `ReaderText.kt`'s matching (desktop's HebrewSearch.kt port), with desktop's `FindWordBreaksTest` |
| The find in a book: every match in a pane, under the contents' entries by their places, each line's piece and count, by meaning the passage closest in bold, the current line kept in view, a line gone to, the entries searched (`ec08be05`, `0e92d00e`, `705bc172`, `9f3c09fc`) | **Ported**: `ui/reader/FindResultsPane.kt` (desktop's rows, pieces and places word for word), its toggle first of the find bar's actions, kept for every tab under desktop's `find_results.shown`; on a tablet on the text's start side, on a phone one of the panes under the text while the find is open; desktop's tests of them. Its keys (up and down, Enter, Escape) have no touch counterpart |
| A copy of a tab, "שכפל לשונית" (`170a4b5b`) | **Ported**: `AppViewModel.duplicateTab` (the tab's state under a new id, a book at the line read, beside it, selected and pinned as it is), in the tab's menu after its own items |
| A whole desktop as one link, "העתק קישור למרחב", opened from the search bar as a new desktop (`1da53fc2`) | **Ported** as the workspace's link: `ui/shell/WorkspaceLink.kt` (desktop's form, so links go between the computer and the phone), the last row of the workspaces' menu, and the bar opening one pasted (`workspaceTarget`, `openWorkspaceLink`); desktop's tests of its form |
| Sefaria's data as a pack beside the library (`fce2c7d4`, `6f428ae5`): "התוכן של ספריא" in Settings › ניהול נתונים, its download in place where a screen needs it | **Ported**: `sefaria/` (desktop's `SefariaData` word for word, `SefariaDb` on Android's SQLite, `SefariaLines` on the app's connection, `SefariaPack` on HttpURLConnection), `ui/settings/SefariaPackCard.kt`, its start offer with the start's others (see below) |
| The topics (`f80c87c3`, `14d7ed23`, `1992779e`): the line's topics in a pane beside the text, a topic's page with its sources by book and the topics around it, the tree and the index as a Home card and a tool | **Ported**: `ui/sefaria/LineTopicsPane.kt` (on a tablet beside the references, one setting for every tab under desktop's `sefaria.topicsPane`; on a phone a tab of the pane), `ui/sefaria/TopicsWidget.kt` (card and tool page, opened on a topic from the pane, `SefariaWindows`) |
| The persons of the Mishnah and the Talmud (`f80c87c3`): their names in the texts as links (`SageLinks`), a person's page with the lines that mention it by tractate, the index as a Home card and a tool | **Ported**: desktop's `SageLinks`, `TextLinks` and `SageLinksTest` built unchanged, the link opening the persons' page; `ui/sefaria/SagesWidget.kt` |
| The sugya, the Mishnah or the story a line is in, marked or copied from the line's menu (`f80c87c3`) | **Ported**: `sefaria/SugyaMenu.kt`, rows of the selection's sheet after "הוסף הערה" for the selection's line; marked as a reading's range (`markPassage`) |
| Krupnik's dictionary of the Talmud in the dictionary card (`f80c87c3`) | **Ported**: `Dictionary.KRUPNIK`, read from Sefaria's data and again when its pack comes or goes |
| The area beside a search's results (`239180bc`, `f5f06ac0`, `b355c747`, `2ec10632`): what the query names (a book, an author, a person or a topic of Sefaria's, one person's faces together, the others on a "גם:" line) and the sources its first results link to, a source shown in the preview | **Ported**: desktop's `CommonSources` and `SearchFacets` built unchanged (and their tests, `CommonSourcesTest` with its fixture), `search/CommonSourcesQueries.kt` on the app's connection, `search/area/` (`SearchArea`, `AreaPerson`, `AreaSources`). *Different on purpose:* the area stands where the book's or author's panel stood, above the preview on a tablet and at the results' head on a phone, not in a dock pane of its own. Shown or hidden by desktop's switch (`d94c632a`, `search_panels.area`: "על החיפוש", under "פרטי הספר" in the rail, at the status line's end on a phone) |
| Fonts of one's own, added from a TTF or OTF file (`ea59ce34`), two fonts of one family's name told apart by their files (`d94a5bd7`), and two of one name no longer closing the app (`f2bd5d1a`) | **Ported**: `ui/theme/UserFonts.kt` (desktop's folder, codes, names and backup entries; the family's name and the Hebrew letters read from the font's own tables), `ui/settings/UserFontsCard.kt` in Settings › גופנים, the user's fonts in the four lists after the catalog's (`FontChoice`), and in the backup archive as desktop's |
| A search's tree of books, the whole library with checks that are the tabs' marks (`9c56b4ac`, `7fd52aa2`, `3d9693cb`): opened by the book tree's button, a tab's own, what was not found in shown too, narrowed by the book tree's search | **Ported** for tablets: `search/SearchTree.kt` (desktop's marks, library shape and whole tree), `ui/search/SearchTreePane.kt` at the list's start, opened by the end rail's "ספרים"; a category or a book checked narrows the list, lights its tab and goes into the bar. Its focus keys (F6, Shift with the arrows) have no touch counterpart; on a phone the tabs and the bar's chips do it |
| The daf view (צורת הדף, desktop 1.0.7 to 1.0.11): a tractate as its Vilna page, its layouts downloaded from the `daf-<n>` releases; its comments tied to the Gemara and marked on the selection, a click on a comment selecting it on its segment and on the words a dibbur quotes their passage (`ee8631fc`, `7412c653`); the zoom a size, its fits and two pages side by side (`7c922ea1`; requests 47, 63, 73, 79, 81 of its stage 3); each tab's view kept and the text and the daf opened at each other's place; a tractate's version and its update on the page and in Settings › צורת הדף, with how the selection is marked (request 102, `17bbccad`); the daf's two fonts | **Ported**: desktop's `DafLayout`, `DafSetting`, `DafIndex`, `DafReview`, `DafAmudLinks`, `DafLemmas` and `DafSpreads` built unchanged (`syncDesktopDaf`), with their tests (`DafIndexTest`, `DafLemmasTest`, `DafLinksTest`, `DafSelectionMarksTest`, `DafSpreadsTest`, `DafReviewTest`, `DafLayoutsTest`); Android variants in `daf/`: `DafPage` (a finger's drag scrolls the page, a long press selects words: desktop's drag selects from the first move), `DafAnchors`, `DafLinkedAmud`, `DafSelectionMarks`, `PageFit`, `DafDownloads` and `DafView` (the amudim one below the other or two a row, a pinch or the rail's zoom, the fit button, the words selected copied from a bar, a layout imported from a file, a newer version offered on the page); `ReaderViewModel.selectDafPassage` (desktop's selectDafPassage); `ui/settings/DafSettings.kt` (the layouts' card and the selection's); the daf's fonts in Settings › גופנים; `TabState.dafShown`. The daf's zoom, a pinch or the buttons, zooms the text beside it too (`105b4c5b`, `95075991`: `AppPrefs.zoomDaf`, `DafZoom`). From Rashi's, Tosafot's, the Rashbam's or the Ran's book the daf's button opens the tractate's daf at the comment, selected, and back (desktop 1.0.11, requests 82, 83, 86 and 87: `daf/DafCommentary.kt`, `rememberDafButton`). The find on the daf goes over Rashi and Tosafot too (desktop 1.0.10: `daf/DafFindComments.kt`), its bar over the daf; its results pane does not list the daf's matches yet. Not yet: the reviews' marks and menu, the selection's menu beyond its copy (a highlight, a note, a link from the daf), the scans and a book's own pages |
| Feedback (desktop 1.0.7 to 1.0.11: `bb9faff1`, `78171311`, `193ede83`, `57bd7418`, `e59525f5`): the search results' grade buttons (feedback mode), Settings › משוב (what there is to send, the queries left out, sent to Pardes's service in parts or saved to a file, the kinds, the automatic sending, publishing, privacy, the sender's id and deleting what was sent), and the question asked once at start | **Ported**: desktop's `SearchFeedback.sq` built into the user database (`syncDesktopUserSchema`); Android variants in `feedback/` (`SearchFeedbackStore`, `FeedbackPackage`, `FeedbackService` on HttpURLConnection, `FeedbackSender`, `FeedbackAutoSender` on the system's network callbacks); `ui/search/SearchFeedbackButtons.kt`, `ui/settings/FeedbackSettings.kt` (the page and the question); the service's address from the release's `PARDES_FEEDBACK_URL` secret, as desktop's (`BuildConfig.FEEDBACK_URL`; without it, feedback is only saved to files). *Different on purpose:* no other app's searches (Zayit's and Otzaria's: a phone keeps another app's data from it) |
| The open smart siddur (`8665bc75`, `358098c4`, `c2b2064f`): the day's tefilot as one book, by the nusach, the luach and the place, from the library's own siddurim, on SeforimOpenSiddur's engine by Ariel Daniely; what changes today in sight, the readings, the molad and Kiddush Levana, its contents, opened on the tefila of the hour; the State's days in Iyar ordinary until a custom is picked; experimental, off until turned on in Settings › כללי | **Ported**: the engine (`siddur-open/`) and `LibrarySiddurSource` built unchanged (`syncDesktopSiddur`), but for the Android variants of its two files that call Java newer than Android 8 (`siddur/AmudAnnotations.kt`: `java.util.HexFormat`, API 34; `siddur/CorpusSections.kt`: `List.removeLast`, API 35); the engine's own tests run on them; `siddur/OpenSiddurScreen.kt` (desktop's `SiddurScreen` on a tool's page, its contents over the text); `AppPrefs.openSiddur` and `siddurIsraeliPrayerCustom` under desktop's keys (portable); the switch in Settings › כללי; the engine's, Amud's and Hebcal's credits in Settings › רישיונות. *Different on purpose:* with the switch off the tools keep Android's own siddur of the library (`SiddurTool`), where desktop hides the siddur; its arrow keys and PageUp/PageDown (`7ef2014a`) have no touch counterpart |
| The user's PDF books (`a57b46c3`, `189bdd23`, `0c46656f`, `43ed03b1`, `a952f1d1`, `b179914c`, `c0897063`, `bb7b68b0`, `b9ca7aa6`, `2b4371e7`, `651963cf`): "הספרים שלי" in the book tree, folders of PDFs read where they are (each subfolder a category), listed in Settings › ניהול נתונים; a book opened where it was left, its pages one under the other or two side by side at the daf's zoom and fits, its bookmarks above its pages as its contents and searched, a find in its text with its marks and results, the dark theme's colours or the original ones, the books found by name in the tree's search and the search bar | **Ported**: desktop's tables (`PdfBooks.sq`, `PdfFolders.sq`) built into the user database (`syncDesktopUserSchema`); Android variants in `pdf/` (`MyPdfBooks`, `PdfBookFiles` on document trees, `PdfBookStore`, `PdfBookToc`, `PdfFind`, `PageColors`, `PdfPageList`, `PdfBooksCard`, `MyPdfBooksSearch`), `PdfiumReader` (PDFium through PdfiumAndroidKt, where desktop has Nucleus's binding), `PdfBookScreen`; the tree's `LibraryState.pdf`, the bar's suggestions, Settings › ניהול נתונים's card, PDFium's credits in Settings › רישיונות. *Different on purpose:* a folder picked as the system's document tree, its permission kept; a book in a screen of its own (its bar holds the zoom, the fit, the two pages, the colours, the contents and the find; the contents a pane on a tablet, over the pages on a phone) where desktop's is the reading screen; no text selection on the pages (desktop's binding has one); no keys |
| A folder that already holds a library, picked at the install (`6ce50305`): desktop uses it in place, saying why a folder's library cannot be used | **Ported**: `data/LibraryFolder.kt` (desktop's checks in its order, in the folder or in desktop's `Pardes library` folder inside it) and `ui/onboarding/LibraryFolderChoice.kt` (its two lines under the offline files' button, desktop's strings). Android: the library is copied into the app's folder (`LibraryInstaller.importFolder`, in the copy's words, `.part` names as an install), since an app opens a library only in its own folders; a database in chunks is taken (Android reads it), the app's own folder is refused. Settings' update from a folder copies such a library too, where it refused it. `ba4c0e6e` (the disk space screen's folder row) has no counterpart: Android's disk step picks the phone or a card, not a folder |
| A selection dragged past a right-to-left row's end, with the find bar's texts laid over the book's lines, no longer closes the app (`b663cab3`: a bytecode patch of Compose's `SelectionController.draw`) | **Not needed**: the reader selects with its own `ui/reader/ListSelection.kt`, whose range in a text follows the order of its points (`TextPoint`) and is none when reversed (`rangeIn`), so no reversed path is asked for; its find bar is not laid over the lines in one SelectionContainer |
| A tractate's scan (desktop 1.0.9 to 1.0.11: its view, the folder of scans in Settings › צורת הדף, the files named otherwise or of several tractates, the daf ב. set or guessed by the bookmarks and the names, the original colours) | **Ported**: `daf/DafScanView.kt` (its place, its following of the tab and its telling, word for word), `daf/DafScans.kt`, `daf/ScanSource.kt` and desktop's `ScanNames` built as it is, `ui/settings/DafScansCard.kt`; the scan one of the tab's three views, kept with the tab. Android: the folder a document tree; the pages drawn by PDFium from the file (`PdfPages`, as a PDF book's), not cut into images first (no cut's question nor its card), and no Otzaria's scans (a phone has none Pardes can read); no keys |
| The daf's marks and the reader's review (desktop 1.0.9 to 1.0.11: `DafMarksButton`, the lines the alignment is not sure of lighter, the review's three reasons and the clearing of a former mark in the text menu, the reviews' files) | **Ported**: `daf/DafView.kt` (`asShown`, `reviewColors` and the review's actions word for word, desktop's `DafReviews` writing the layouts' feedback/), the marks' button in the reader's rail and toolbar in the diacritics' place. Android: the review's actions in the menu of the bar over a long press's selection, after the reader's actions on the words alone (the copy of the words alone, the search, the dictionary, the find in page), as desktop's text menu; the reviews are sent with the feedback, as before |
| The find's results pane on the daf (desktop 1.0.11: its matches with the comments printed on it, under their contents' entries, a comment's book named) | **Ported**: `ui/reader/FindResultsPane.kt` on the daf's matches (`FindState.onDaf`), the daf's books (`ReaderViewModel.dafBooks`), a row gone to on the daf (`goToFindLine`); the find bar's button for it over the daf too |
| The text menu on the daf's selection (desktop 1.0.9 to 1.0.11: `locate`, `LocalLocatedSelection`): its highlights, its note, its copy with source and its link on the lines the printed words are in, a comment's in its own book, and its report | **Ported**: desktop's `locate`, `LocatedSelection` and `LocatedRange` in `daf/DafAnchors.kt`, `rememberLocated` in `daf/DafLinkedAmud.kt` (told to the daf's bar, as Android has no right-click menu), the bar's highlight and note and its menu in desktop's order in `daf/DafView.kt`, desktop's `locatedLinesOf` and `copyWithSourceOf` in `ui/reader/ReaderCopy.kt`, the actions in `ReaderScreen`'s `dafAction`. *Different on purpose:* the report is of the segment of the selection's first word (desktop's searches the text's lines for the printed words, then takes the line right-clicked); no copy without nikud, which the print's words have not; no sugya rows (desktop's look for the line among the text's lines, which the daf hides) |
| A start opens the settings on what it has to download (`eb0c7aba`, `fce2c7d4`: StartOffers): the semantic search's files while none are in use, a newer pack, a newer release of layouts for an installed tractate, Sefaria's data while missing or a newer pack of it, each newer version once, the card framed and the other pages marked; the semantic card naming the pack that waits for the restart (`fa1e9f0b`) | **Ported**: `ui/settings/downloads/StartOffers.kt` (desktop's, run by MainActivity in place of `SemanticPackPrompt.openAtStart`, which it took over as desktop's did), `SefariaPackPrompt` in `sefaria/SefariaPack.kt`, the Sefaria card's "להציע בכל הפעלה, עד שיותקן" and frame, the layouts card's frame, the dots of `SettingsScreen`, the versions offered on AppPrefs under desktop's keys; desktop's `StartOffersTest` copied with Android's `SettingsPage`. `SemanticPackManager.Work.Ready` carries the staged pack's number, said by the card and the notification. *Different on purpose:* a newer pack's card is framed too, as desktop's comment says (desktop keeps the pack offered before it checks it, and frames a missing pack's alone) |

Not ported yet, in the order planned:

| Desktop | Why not yet |
|---|---|
| A book's own pages (desktop 1.0.11's צורת דף לכל הספרים, experimental) | Large: after its second version |
| The keys, the focus stops, the popups' marking, the tabs' strip (scroll, short titles, Ctrl+Tab, the hidden list's search), two tabs side by side, the settings' window, panes at the window's edge and their layout kept, a split-off commentator's pane (`4b19b1add`), the find bar's second row in a narrow window (`8a0a37c97`), the results page in a narrow pane (`42f16a3fb`), Zayit's and Otzaria's searches in the feedback | Desktop's windows, mouse and keyboard: no counterpart on a phone, or only with a hardware keyboard |

## Engine and data

- [x] **H** Snippets and search-term highlighting still come from the pre-0.6.1 engine (wrong window, bolds unrelated dictionary variants and 4-gram fragments)
- [x] **H** Pointing the build at seforimlibrary 381fbea: what breaks at compile time, plus a runtime hazard with the shared reader
- [x] **H** Minimum library version is behind desktop's; the 0.6.1 dao would crash getBook() on older libraries
- [x] **H** Author data, author page, author suggestions, knowledge panel and book editions/licenses are missing
- [x] **H** Typed references (חולין יב:, בראשית א ג, שו"ע או"ח שכח ג) do not jump to the place
- [x] **M** Facets and searching are slow on phones: a new reader per search, a full document read per hit, and wide snippet loads
- [x] **M** Magic dictionary ignores ambiguous surfaces and picks the wrong word family (fewer results, different ranking)
- [x] **M** Results are not grouped per book (no 'עוד N תוצאות מ…', no de-duplication)
- [x] **M** Reader find-in-page and search-term highlighting do not use the engine (only visible lines, raw substrings, no count or next/previous)
- [x] **M** No incremental library (delta) updates: every schema bump means a full ~8 GB download (wave 4: `android/delta/`, Settings › ניהול נתונים and the database update flow; in-place transactional apply without desktop's 8 GB backup copy, Lucene lines written like the generator's index writer)
- [x] **M** User settings DB comes from the old schema; history and favorites do not match desktop's user_settings.db
- [x] **L** ~~Semantic (meaning-based) search~~: Zayit's cannot be built from public sources. Since 2026-10-28 Android has Pardes desktop's own (see "Pardes desktop's semantic search"), and without its pack behaves like the desktop community build.

## Search

- [x] **H** Suggestion dropdown is books-only: no author rows, wrong row order, Enter/IME Search does not run the highlighted row, no row-action buttons
- [x] **H** No reference parsing: 'בראשית א ב', 'חולין יב:', 'שו"ע או"ח שכח ג' cannot jump straight to a passage
- [x] **H** Base-books vs all-books choice: telescope chip instead of the 0.6.1 status line; no way to start an all-books search from home
- [x] **H** Category filtering: checkbox tree and 'סינון' sheet instead of the 0.6.1 category tabs
- [x] **H** No grouping by book, no 'עוד N תוצאות מ…' expander and no 'חזרה לכל התוצאות', no duplicate-text removal
- [x] **H** Opening a result does not seed find-in-page, so the searched words are not highlighted in the reader
- [x] **H** Phones: Back from an opened result does not return to the results, and the results scroll position is lost
- [x] **H** Tablet two-pane: wrong threshold and widths, an embedded reader instead of the 0.6.1 PassagePreview, and the selected result cannot be opened
- [x] **H** No in-book search: book chip, TOC suggestions, 'חיפוש בתוך {book}: {q}', scoped results
- [x] **M** Result row format differs from 0.6.1 (title link, book-font full-size snippet, extra full-path line)
- [x] **M** Results page bar is a plain text field, not the shared smart bar with the olive branch
- [x] **M** No entity knowledge panel for queries naming a book or an author
- [x] **M** Executed searches are not recorded in history
- [x] **L** Search placeholder hints differ from desktop
- [x] **L** Progress/cancel header visuals: an idle grey bar is always drawn
- [x] **L** No find within the results; the top-bar 'חיפוש' opens an empty search tab
- [x] **L** Scoped-search TOC pane with hit counts (tablet)
- [x] **L** A zayit:// link pasted into the bar is searched as text

## Reader

- [x] **H** Tab content not keyed per tab: reader scroll/UI state leaks between tabs; new book in same tab opens at old scroll index; position never persisted
- [x] **H** No text selection inside lines or commentaries: copy, highlight and note only work on whole lines
- [x] **H** Find in page: loaded lines only, per-word matching, no match counter, no previous/next, nothing highlighted in panes
- [x] **H** "דווח על טעות" is fake (toast only)
- [x] **H** Diacritics: one global on/off instead of desktop's 3-state mode saved per root category; button shown for books without diacritics
- [x] **H** Commentaries pane: book-level commentator list, no section gathering for headings, wrong names, no open-at-place, loads every commentary text, single-row layout
- [x] **H** Tablet panes are mutually exclusive; rails and phone toolbar ignore what the book or line actually has
- [x] **M** Line selection model: nothing selected on open, TOC click only scrolls, headings don't select their section, no multi-select
- [x] **M** TOC pane: no alt TOC and no inline alt headings, no TOC search, current entry matched by text, no scroll to current, sole root not collapsed, parents navigate
- [x] **M** Breadcrumb is static text; no copy link, share or favorites with folders; tab title lacks the chapter
- [x] **M** Citation links in texts and commentaries are not clickable
- [x] **M** Book details pane incomplete; parts do nothing on phone; visibility not persisted
- [x] **M** Notes pane: no editing or autosave, no timestamps, no section scope, explicit Save button, misleading hint, no note markers in text
- [x] **M** "ההערות שלי" (all notes) screen missing
- [x] **M** Highlights: whole-line only, different palette, ranges imported from desktop shown as whole lines, none in panes
- [x] **M** "העתק עם מקור" uses a different format; copy-without-nikud shown when meaningless
- [x] **M** Shnayim Mikra reading mode missing from the reader
- [x] **M** Marked passage (daily learning / aliya) not supported
- [x] **M** Author page missing
- [x] **M** No fast-scroll / content-aware scrollbar for long books
- [x] **L** Sources pane mixes in REFERENCE links; targum/source section titles not clickable
- [x] **L** Book tree has no in-pane search
- [x] **L** Tablet commentators list not collapsible; no compact mode
- [x] **L** Hardware-keyboard shortcuts absent (tablets with keyboards)
- [x] **L** Inline images in texts not rendered
- [x] **L** Wording differences in reader strings
- [x] **M** A long-pressed word on a justified line was selected whole but highlighted (handles, note underline) toward the line's start, half on its neighbour: Android positions ignore justification, so the app justifies the text itself (`ui/reader/Justify.kt`; found by the user, 2026-10-15)

## Home and tools

- [x] **H** Zmanim calculation engine and opinions do not match desktop (wrong alos, MGA, tzais, candle lighting, havdala; community ignored)
- [x] **H** City/location table is a 15-city subset with different coordinates; location is not reactive
- [x] **H** Home is a fixed column, not the desktop editable widget grid (17 widgets, gallery, persistence)
- [x] **H** Earth globe, Sky and 3D solar system (מעגל השנה) widgets are missing; Android YearCycle is a 2D approximation with a different orbit model
- [x] **M** Zmanim cards: layout, titles/abbreviations and click behaviour differ from desktop
- [x] **M** Shared day/moment state missing: calendar day and zman taps don't drive other tools; no luach popup on dates
- [x] **M** Daily study (לימוד יומי): 6 cycles missing, option groups, ordering/wording, Vezot Haberacha, no marked range
- [x] **M** תפילת היום: rows, wording and order differ from desktop tefilaOfDay
- [x] **M** Molad & Kiddush Levana: window opinion ignores community; molad month logic differs
- [x] **M** Shnayim Mikra: double parshiyot, Vezot Haberacha, progress storage and opening differ
- [x] **M** Dictionary: per-dictionary parsing, normalisation, lookup and result rows differ
- [x] **M** Smart siddur: desktop is a private-package template siddur; Android fallback misses the portable behaviours
- [x] **M** Upcoming events and Next zman (luach widgets) missing; Android substitutes differ in content and wording
- [x] **L** Hebrew calendar (לוח עברי): no holiday names in cells, civil toggle not persisted, extra day card uses wrong zmanim
- [x] **L** Measures (ממיר מידות): Chazon Ish value, number formatting, per-opinion options and sources differ
- [x] **L** Temple countdown: no Jerusalem-sunset rollover, anniversary semantics, subtitle wording, static image
- [x] **L** Home chrome: wallpaper blending and search placeholder hints differ
- [x] **L** Tools menu presentation: subtitles built on divergent data; tablet opens every tool full-screen

## Settings, onboarding, database updates

- [x] **H** No startup database-compatibility gate and no 'עדכון מסד הנתונים' (DatabaseUpdateWindow) flow
- [x] **H** Database version rules differ from 0.6.1: old minimum, and databases without a version are accepted
- [x] **H** User-data backup is not compatible with 0.6.1 (bare .db instead of the zip archive; no preferences; restore not staged)
- [x] **H** 'שמור מצב בין הפעלות' is shown (default on) but nothing saves or restores the session
- [x] **H** Region (country/city) list: 15 Android cities vs desktop's worldPlaces; onboarding region not prefilled; no type-to-search
- [x] **M** Online install wipes the current library before checking that the release is new enough; the fallback manifest can point to an old release
- [x] **M** Fonts page offers 5 fonts instead of desktop's 28
- [x] **M** Setting keys, enum values and defaults differ from desktop AppSettings
- [x] **M** 'איפוס האפליקציה' leaves history, bookmarks, tool settings and leftover files behind
- [x] **M** 'מצב קומפקטי לסרגל הצדדי' (compact mode) toggle has no effect
- [x] **M** ~~Google Drive backup card~~: desktop uses a loopback OAuth client that Android cannot reuse. Left out, like the desktop community build. Backup to a file (and from there to Drive) works.
- [x] **M** Settings › תנאים shows the old licence paragraph
- [x] **L** Onboarding: an existing library is handled differently from desktop's licence step
- [x] **L** Settings page icons are Material icons instead of desktop's

## Shell: tabs, history, favourites, links

- [x] **H** Session restore not implemented (persist-session setting is a no-op)
- [x] **H** Per-tab UI state leaks between tabs; reading position lost on tab switch; tab ViewModels never cleared
- [x] **M** Back or "בית" from a book opened in the Home's own tab (search bar, catalog, drawer) built a new Home: blank, then its widgets one by one with spinners, its catalog row arriving ~2.4 s later and pushing the page down. The tab now keeps its Home composed behind the book (parked: back at its top, its bar empty), and the widgets' and catalog's values are kept app-wide for a Home built anew (found by the user, 2026-10-15)
- [x] **H** Workspaces (מרחבי עבודה) missing entirely
- [x] **H** History storage and recording diverge from desktop (wrong data, no searches, previews pollute it, desktop rows ignored)
- [x] **H** Favorites: no folders, no search, wrong key, separate store; star behaviour differs
- [x] **H** Deep links: desktop search links do not open on Android; no tab-level link/share
- [x] **M** History UI: desktop popup + full day-grouped page vs one flat overlay
- [x] **M** No tab context menu (close others/left/right/all, copy link, pin, move to workspace)
- [x] **M** Pinned tabs missing
- [x] **M** Reopen closed tab (Ctrl+Shift+T) missing; no undo for closing a tab
- [x] **M** Hardware-keyboard shortcuts absent (tablets/DeX/Chromebooks)
- [x] **M** Title-bar magnifier opens an empty search tab instead of toggling find-in-page
- [x] **M** Tab titles: no '<book> - <chapter>' suffix; Home tab label differs
- [x] **M** Startup routing lacks the database-version check (DatabaseUpdateWindow)
- [x] **L** Deep link opens underneath an open overlay
- [x] **L** Tab order: new tabs not placed next to their opener; no drag reorder; strip layout
- [x] **L** System Back turns any tab into Home instead of returning to the opener tab
- [x] **L** Theme toggle and title-bar labels use non-desktop wording
- [x] **L** No launcher shortcuts / Recents title (jump-list & dock-menu equivalents)

## Cross-cutting (completeness review)

- [x] **H** Certificates installed by content filters (NetFree / Rimon / Etrog) are not trusted, so library download and release lookup fail behind Israeli filtered internet
- [x] **M** Tablet search preview writes reading history and leaks one ReaderViewModel per selected result
- [x] **M** Home catalog dropdowns list the wrong books and titles (e.g. שולחן ערוך shows 171 entries including commentaries)
- [x] **M** Tab management missing: pin, close others/all/left/right, reopen closed tab, copy link, reorder, open next to current, keyboard shortcuts
- [x] **M** Search deep links shared from desktop (zayit://search/<encoded>) do not open on Android
- [x] **M** History page lacks desktop's day groups, per-entry delete, clear confirmation, per-chapter rows and open-in-place
- [x] **M** Favorites page has no folders, search, move or folder management, and opens in a new tab
- [x] **M** Tablet reader panes have fixed sizes (no draggable dividers, no per-tab split); home book tree cannot be hidden
- [x] **L** Book tree lists subcategories before a category's own books (desktop: books first)
- [ ] **L** Virtual desktops ('מרחבים') and 'open in new window' are missing
- [x] **L** No app-update check (desktop: title-bar badge, settings banner, dialog) (`update/`, Settings › כללי: a check at start, the badge in the title bar (a tablet button; the phone's overflow dot and first item), the dialog with what is new, the banner; the APK is checked (sha256, package, version, signing certificate) and installed by Android's PackageInstaller. Different on purpose: no silent install on close; a setting turns the check at start off; development builds do not update)
- [x] **L** No launcher shortcuts (Android equivalent of desktop's jump list / dock menu)

## Integration review (wave 4)

- [x] **H** Session restore, "בטל" and Ctrl+Shift+T reopened a book at its selected line, not where it was read (the reader's history call overwrote the tab's anchor)
- [x] **M** A dialog or sheet opened in a tab (ההערות שלי, the breadcrumb, selection, commentator filter, luach, widget, history dialogs) stayed over the tab a deep link or "לשונית חדשה" opened
- [x] **M** Phones had no find-in-page on the search results (magnifier, or the overflow under 300dp)
- [x] **M** Back from an opened search result first closed the seeded find bar instead of returning to the results
- [x] **M** Shnayim Mikra ticks of older Android builds reached the user DB only once the tool was opened (Home widget, backups)
- [x] **L** Catalog and dictionary stamps (and the library folder) were read on the main thread
- [x] **L** Restored book tabs reopened the search result's find bar
- [x] **L** "איפוס האפליקציה" left the last books read in the launcher's shortcuts
- [x] **L** Each search-engine reopen (library update, reinstall) leaked lexical.db handles
- [x] **L** Phone drawers covered the whole screen at 240dp, their tabs overflowing
- [x] **L** Attaching a hardware keyboard (or changing the font scale) restarted the Activity
- [x] **L** Search tabs came back at the top without their category tab (desktop SearchPersistedState)
- [x] **L** Import and reset were allowed during a library update
- [ ] **L** A staged restore (PendingUserDataRestore) still runs on the main thread, once, at the first launch after an import

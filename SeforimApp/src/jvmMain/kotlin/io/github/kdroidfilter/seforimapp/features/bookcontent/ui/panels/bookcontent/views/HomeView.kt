@file:OptIn(ExperimentalJewelApi::class)

package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.github.kdroidfilter.seforimapp.core.e2e.E2e
import io.github.kdroidfilter.seforimapp.core.presentation.components.MarkOnHover
import io.github.kdroidfilter.seforimapp.core.presentation.components.PopupMarking
import io.github.kdroidfilter.seforimapp.core.presentation.components.StartBelowAnchorPositionProvider
import io.github.kdroidfilter.seforimapp.core.presentation.components.markOnPointer
import io.github.kdroidfilter.seforimapp.core.presentation.components.markedRowBackground
import io.github.kdroidfilter.seforimapp.core.presentation.components.rememberPillTextFieldStyle
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.LocalTabSelected
import io.github.kdroidfilter.seforimapp.core.presentation.theme.AccentColor
import io.github.kdroidfilter.seforimapp.core.presentation.utils.LocalWindowViewModelStoreOwner
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.revealItem
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.components.CatalogRow
import io.github.kdroidfilter.seforimapp.features.home.widgets.FullWidthSection
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeUserLocation
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeUserLocationViewModel
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsGrid
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsLayout
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsOverlay
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.decodeLayout
import io.github.kdroidfilter.seforimapp.features.onboarding.userprofile.Community
import io.github.kdroidfilter.seforimapp.features.pdf.myPdfBookSuggestions
import io.github.kdroidfilter.seforimapp.features.pdf.pdfIdOf
import io.github.kdroidfilter.seforimapp.features.search.NextSearchModeSwitch
import io.github.kdroidfilter.seforimapp.features.search.SearchHomeUiState
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.domain.CategoryHit
import io.github.kdroidfilter.seforimapp.features.search.domain.ScopeItem
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ResolvedReference
import io.github.kdroidfilter.seforimapp.features.search.domain.searchKey
import io.github.kdroidfilter.seforimapp.features.settings.display.HomeBackgroundSettings
import io.github.kdroidfilter.seforimapp.features.settings.display.HomeLogoSettings
import io.github.kdroidfilter.seforimapp.features.settings.display.readableOpacity
import io.github.kdroidfilter.seforimapp.framework.desktop.LocalOpenWindow
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.framework.search.LuceneLookupSearchService.AuthorHit
import io.github.kdroidfilter.seforimapp.icons.JournalBookmark
import io.github.kdroidfilter.seforimapp.icons.WritingHand
import io.github.kdroidfilter.seforimapp.icons.bookOpenTabs
import io.github.kdroidfilter.seforimapp.texteffects.TypewriterPlaceholder
import io.github.kdroidfilter.seforimapp.theme.PreviewContainer
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.ExperimentalJewelApi
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.foundation.theme.LocalTextStyle
import org.jetbrains.jewel.ui.component.*
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import org.jetbrains.jewel.ui.theme.menuStyle
import seforimapp.seforimapp.generated.resources.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import io.github.kdroidfilter.seforimlibrary.core.models.Book as BookModel

// Suggestion models for the scope picker
@Immutable
internal data class BookSuggestion(
    val book: BookModel,
    val path: List<String>,
    val exactAcronym: Boolean = false,
    // Pardes: a book of the author the text names (request 41 of stage 3)
    val ofAuthor: Boolean = false,
)

/** A row of the book-stage list; see [catBookRows] for their order. */
internal sealed interface CatBookRow {
    data class Jump(
        val reference: ResolvedReference,
    ) : CatBookRow

    data object TextSearch : CatBookRow

    data class Author(
        val hit: AuthorHit,
    ) : CatBookRow

    data class Book(
        val suggestion: BookSuggestion,
    ) : CatBookRow

    // A category to search in, whole
    data class Category(
        val hit: CategoryHit,
    ) : CatBookRow
}

/**
 * The book-stage rows in order: the references, then the books, categories and authors named exactly as typed
 * (`חולין` opens Chullin on Enter; `שוע` puts the שולחן ערוך parts first; `תלמוד` searches the Talmud), the
 * text search, then the other authors, categories and books.
 * A title being typed past its first word (`בבא ק`) is no text search: with no book or category named exactly,
 * the first book whose title it begins comes before the text search too. A category's name is no title being typed:
 * `משנה תורה` is the category, not the first of its books (משנה תורה, מסירת תורה שבעל פה), and it comes before the
 * books only an acronym names so (a library may call משנה תורה, הלכות שבת `משנה תורה`); a book's own title before it.
 * A book whose title is typed has its authors right after it, and the authors named as it (`כף החיים`: the book, the two
 * authors, then the category): no category, acronym or text search pushes them down. An author named as typed comes
 * before the categories and the acronyms named so too (`רשי`, `מהרשא`): Tab on the name typed lists the author's books.
 * The base books whose titles the text begins come right after the text search (`שמואל`: שמואל א, שמואל ב), before
 * the other authors and categories, when they are few ([MAX_BEGUN_BOOKS]): a text that begins many names none of them.
 * Pardes: the books of the author named as typed ([BookSuggestion.ofAuthor]), all of them, come right after the
 * categories named so (`רמבן`: his folders, then his books; request 41 of docs/DESKTOP_STAGE3_PLAN.md).
 */
internal fun catBookRows(
    query: String,
    jumps: List<ResolvedReference>,
    textSearch: Boolean,
    authors: List<AuthorHit>,
    books: List<BookSuggestion>,
    categories: List<CategoryHit> = emptyList(),
    // Books or categories picked: Enter searches in them, the books and categories listed are to add (Tab)
    textSearchFirst: Boolean = false,
): ImmutableList<CatBookRow> {
    val key = query.searchKey()
    val (authorBooks, listedBooks) = books.partition { it.ofAuthor }
    val (exactCategories, otherCategories) = categories.partition { it.title.searchKey() == key }
    val (exactAuthors, otherAuthors) =
        authors.partition { author ->
            listOfNotNull(author.name, AuthorNames.display(author.name), author.alias).any { it.searchKey() == key }
        }
    val (namedBooks, otherBooks) = listedBooks.partition { it.exactAcronym || it.book.title.searchKey() == key }
    val (titledBooks, acronymBooks) = namedBooks.partition { it.book.title.searchKey() == key }
    val typedTitle =
        otherBooks.firstOrNull()?.takeIf { book ->
            namedBooks.isEmpty() && exactCategories.isEmpty() && ' ' in key && book.titleKey().startsWith(key)
        }
    val typedBooks = (titledBooks + listOfNotNull(typedTitle)).map { it.book.title }
    val (bookAuthors, laterAuthors) = otherAuthors.partition { it.ofBook in typedBooks }
    val begunBooks =
        otherBooks
            .filter { it !== typedTitle && it.book.isBaseBook && it.titleKey().startsWith(key) }
            .takeIf { it.size <= MAX_BEGUN_BOOKS }
            .orEmpty()
    return buildList {
        if (textSearch && textSearchFirst) add(CatBookRow.TextSearch)
        jumps.mapTo(this) { CatBookRow.Jump(it) }
        titledBooks.mapTo(this) { CatBookRow.Book(it) }
        typedTitle?.let { add(CatBookRow.Book(it)) }
        (exactAuthors + bookAuthors).mapTo(this) { CatBookRow.Author(it) }
        exactCategories.mapTo(this) { CatBookRow.Category(it) }
        authorBooks.mapTo(this) { CatBookRow.Book(it) }
        acronymBooks.mapTo(this) { CatBookRow.Book(it) }
        if (textSearch && !textSearchFirst) add(CatBookRow.TextSearch)
        begunBooks.mapTo(this) { CatBookRow.Book(it) }
        laterAuthors.mapTo(this) { CatBookRow.Author(it) }
        otherCategories.mapTo(this) { CatBookRow.Category(it) }
        otherBooks.filter { it !== typedTitle && it !in begunBooks }.mapTo(this) { CatBookRow.Book(it) }
    }.toImmutableList()
}

// A book's title as it is compared with the text typed
private fun BookSuggestion.titleKey(): String = book.title.searchKey().replace(",", "")

// The most base books a text may begin for them to come before the authors and categories it names (שולחן ערוך's five)
private const val MAX_BEGUN_BOOKS = 5

/**
 * In a book, the other books and categories [query] names, to add to its search: the categories named exactly as typed
 * first (`משנה תורה`: the category, before the books whose titles begin so), then the books (the author's named so
 * first, request 41 of stage 3), then the other categories.
 */
internal fun tocAddRows(
    query: String,
    books: List<BookSuggestion>,
    categories: List<CategoryHit>,
): ImmutableList<CatBookRow> {
    val key = query.searchKey()
    val (exactCategories, otherCategories) = categories.partition { it.title.searchKey() == key }
    return (
        exactCategories.map { CatBookRow.Category(it) } +
            books.map { CatBookRow.Book(it) } +
            otherCategories.map { CatBookRow.Category(it) }
    ).toImmutableList()
}

@Immutable
private data class TocSuggestion(
    val toc: TocEntry,
    val path: List<String>,
)

private data class AnchorBounds(
    val windowOffset: IntOffset,
    val size: IntSize,
)

/**
 * Callbacks used by [HomeView] to delegate all search-related
 * interactions to the SearchHomeViewModel without referencing it
 * directly inside UI code.
 */
@Stable
data class HomeSearchCallbacks(
    val onReferenceQueryChanged: (String) -> Unit,
    val onTocQueryChanged: (String) -> Unit,
    val onGlobalExtendedChange: (Boolean) -> Unit,
    val onSubmitTextSearch: (String) -> Unit,
    val onOpenReference: () -> Unit,
    val onPickBook: (BookModel) -> Unit,
    val onPickToc: (TocEntry) -> Unit,
    val onOpenJump: (ResolvedReference) -> Unit = {},
    val onPickAuthor: (AuthorHit) -> Unit = {},
    val onClearAuthor: () -> Unit = {},
    val onPickCategory: (CategoryHit) -> Unit = {},
    val onClearCategory: () -> Unit = {},
    // Tab on a book or category adds it to those the text is searched in; a chip's ✕ takes it out
    val onAddScope: (ScopeItem) -> Unit = {},
    val onRemoveScope: (ScopeItem) -> Unit = {},
    val onOpenBook: (BookModel) -> Unit = {},
    val onOpenAuthor: (AuthorHit) -> Unit = {},
    // The bar's field opened (a new tab's): empty, as Zayit's; null where it opens where its search looked (results)
    val onNewBarOpened: (() -> Unit)? = null,
    // Pardes: the bar's list closed, for the keys back in the bar from the results to go down again (request 103)
    val onDismissSuggestions: () -> Unit = {},
)

/**
 * High-level Home surface that wires CatalogRow with the core Home body content.
 */
@OptIn(ExperimentalJewelApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeView(
    onEvent: (BookContentEvent) -> Unit,
    searchUi: SearchHomeUiState,
    searchCallbacks: HomeSearchCallbacks,
    modifier: Modifier = Modifier,
    homeUserLocation: HomeUserLocation? = null,
) {
    val appSettings = LocalAppGraph.current.appSettings

    val panelBackground = JewelTheme.globalColors.panelBackground
    val showWallpaper by appSettings.showHomeWallpaperFlow.collectAsState()
    // Pardes (the daily portion's upgrade, part B): an acrylic instead, with no image: not drawn, not even decoded
    val acrylic by appSettings.flow(HomeBackgroundSettings.acrylic).collectAsState()
    val acrylicOpacity by appSettings.flow(HomeBackgroundSettings.acrylicOpacity).collectAsState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (acrylic) {
            AcrylicBackground(opacity = readableOpacity(acrylicOpacity))
        } else if (showWallpaper) {
            val isDark = JewelTheme.isDark
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.roundToInt()
            val wallpaper =
                if (isDark) {
                    when {
                        widthPx <= 960 -> Res.drawable.homepage_wallpaper_dark_small
                        widthPx <= 1440 -> Res.drawable.homepage_wallpaper_dark_medium
                        else -> Res.drawable.homepage_wallpaper_dark_large
                    }
                } else {
                    when {
                        widthPx <= 960 -> Res.drawable.homepage_wallpaper_small
                        widthPx <= 1440 -> Res.drawable.homepage_wallpaper_medium
                        else -> Res.drawable.homepage_wallpaper_large
                    }
                }
            // Layer 1: Wallpaper background, decoded off the UI thread (a new tab's first frame is its opening animation's)
            rememberDecodedImage(wallpaper)?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            // Layer 2: Smooth horizontal vignette — image blends into background atmosphere
            Box(
                modifier =
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            colorStops =
                                arrayOf(
                                    0.00f to panelBackground.copy(alpha = 0.10f),
                                    0.04f to panelBackground.copy(alpha = 0.20f),
                                    0.08f to panelBackground.copy(alpha = 0.35f),
                                    0.13f to panelBackground.copy(alpha = 0.50f),
                                    0.20f to panelBackground.copy(alpha = 0.65f),
                                    0.28f to panelBackground.copy(alpha = 0.78f),
                                    0.38f to panelBackground.copy(alpha = 0.85f),
                                    0.50f to panelBackground.copy(alpha = 0.78f),
                                    0.62f to panelBackground.copy(alpha = 0.85f),
                                    0.72f to panelBackground.copy(alpha = 0.78f),
                                    0.80f to panelBackground.copy(alpha = 0.65f),
                                    0.87f to panelBackground.copy(alpha = 0.50f),
                                    0.92f to panelBackground.copy(alpha = 0.35f),
                                    0.96f to panelBackground.copy(alpha = 0.20f),
                                    1.00f to panelBackground.copy(alpha = 0.10f),
                                ),
                        ),
                    ),
            )

            // Layer 3: Radial gradient — bottom-center opaque, edges visible all around
            Box(
                modifier =
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            colorStops =
                                arrayOf(
                                    0.00f to panelBackground,
                                    0.35f to panelBackground,
                                    0.55f to panelBackground.copy(alpha = 0.75f),
                                    0.75f to panelBackground.copy(alpha = 0.40f),
                                    1.00f to Color.Transparent,
                                ),
                            center =
                                androidx.compose.ui.geometry.Offset(
                                    x = constraints.maxWidth / 2f,
                                    y = constraints.maxHeight * 0.65f,
                                ),
                            radius = constraints.maxWidth * 0.55f,
                        ),
                    ),
            )
        }

        // Layer 4: Content
        HomeBody(
            onEvent = onEvent,
            searchUi = searchUi,
            searchCallbacks = searchCallbacks,
            homeUserLocation = homeUserLocation,
        )
    }
}

/**
 * Home screen for the Book Content feature.
 *
 * Renders the welcome header, the main search bar with a mode toggle (Text vs Reference),
 * and the Book/TOC scope picker. State is sourced from the SearchHomeViewModel
 * through the Metro DI graph and kept outside of the page's sections to avoid losing focus or
 * field contents during recomposition.
 */
@OptIn(ExperimentalJewelApi::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeBody(
    onEvent: (BookContentEvent) -> Unit,
    searchUi: SearchHomeUiState,
    searchCallbacks: HomeSearchCallbacks,
    homeUserLocation: HomeUserLocation?,
) {
    val appSettings = LocalAppGraph.current.appSettings

    val userLocation =
        homeUserLocation ?: run {
            val viewModel: HomeUserLocationViewModel =
                metroViewModel(viewModelStoreOwner = LocalWindowViewModelStoreOwner.current)
            val state by viewModel.state.collectAsState()
            state
        }
    val community =
        remember(searchUi.userCommunityCode) {
            searchUi.userCommunityCode?.let { code -> runCatching { Community.valueOf(code) }.getOrNull() }
        }
    val widgetsState =
        remember(userLocation, community, appSettings) {
            HomeWidgetsState(userLocation, community, HomeWidgetsLayout(appSettings))
        }
    // Pardes: the big name above the search bar, shown or hidden (request 67 of stage 3)
    val logoShown by appSettings.flow(HomeLogoSettings.shown).collectAsState()
    val tabs = LocalOpenWindow.current.tabsViewModel
    // Pardes: a card's book opens in place of the Home while it is the tab selected, as the page's tree, search and
    // catalog open theirs (request 72 of stage 3: "פתיחת ספר ממסך הבית משאירה את כרטיסיית הבית פתוחה"); from a card's own
    // window over another tab, in a new tab
    val homeSelected by rememberUpdatedState(LocalTabSelected.current)
    SideEffect { widgetsState.openTab = { if (homeSelected) tabs.replaceCurrentTabWithNewTabId(it) else tabs.openTab(it) } }
    if (E2e.enabled && LocalTabSelected.current) SideEffect { E2e.homeWidgets = widgetsState }
    // Composed here, outside the page, so a card's window doesn't depend on the page's composition
    val widgetsLayoutRaw by appSettings.homeWidgetsLayoutFlow.collectAsState()
    val widgetsLayout = remember(widgetsLayoutRaw) { decodeLayout(widgetsLayoutRaw) }
    widgetsLayout.forEach { it.widget.Detached(widgetsState) }

    val scrollState = rememberScrollState()

    Box(Modifier.fillMaxSize()) {
        // The page owns its verticalScroll (HomeWidgetsGrid): this container only draws the scrollbar
        VerticallyScrollableContainer(
            scrollState = scrollState as ScrollableState,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Main search field focus handled inside SearchBar via autoFocus

                val homeContentModifier =
                    Modifier.widthIn(max = 600.dp).fillMaxWidth()

                // The page is centred; while the gallery shows or a widget is dragged it holds still, gliding back after
                FreezableCenter(frozen = widgetsState.pageHeld) {
                    HomeWidgetsGrid(
                        state = widgetsState,
                        widgets = widgetsLayout,
                        scrollState = scrollState,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // Scrolls with the page instead of floating over the widgets
                        FullWidthSection(gapAfter = 4.dp) { CatalogRow(onEvent = onEvent) }
                        // Pardes: the big name hidden by the setting of Settings › תצוגה (request 67 of stage 3)
                        if (logoShown) {
                            FullWidthSection(gapAfter = 4.dp) {
                                BoxWithConstraints(
                                    Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Scale logo width proportionally; height follows the image aspect ratio
                                    val logoWidth = (maxWidth * 0.50f).coerceIn(320.dp, 450.dp)
                                    LogoImage(modifier = Modifier.width(logoWidth))
                                }
                            }
                        }
                        FullWidthSection(gapAfter = 4.dp) {
                            Box(
                                Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(homeContentModifier) {
                                    UnifiedSearchBar(
                                        searchUi = searchUi,
                                        searchCallbacks = searchCallbacks,
                                        // Pardes: the next searches by meaning or not, at the bar's end (request 54 of stage 3)
                                        trailing = { NextSearchModeSwitch() },
                                    )
                                }
                            }
                        }
                        FullWidthSection(gapAfter = 4.dp) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Box(homeContentModifier) {
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        HomeWidgetsOverlay(widgetsState, widgetsLayout)
    }
}

/**
 * The one smart search bar (references, books, authors, texts) with its suggestions: the home
 * page's, reused by the search results page. [initialText] fills the field without suggesting
 * (the results page's query); a text search goes to [HomeSearchCallbacks.onSubmitTextSearch].
 */
@Composable
internal fun UnifiedSearchBar(
    searchUi: SearchHomeUiState,
    searchCallbacks: HomeSearchCallbacks,
    modifier: Modifier = Modifier,
    initialText: String = "",
    autoFocus: Boolean = true,
    // The typed text, as it changes (the results page keeps it for the tab's restore)
    onTextChange: (String) -> Unit = {},
    // Pardes: the main field's focus, for the results page to come back to it once a tab is picked
    focusRequester: FocusRequester? = null,
    // Pardes: at the field's end, after its clear button: the search by meaning's toggle (request 54 of stage 3)
    trailing: (@Composable () -> Unit)? = null,
    // Pardes: Down with no list open, the keys going under the bar (the results page's, request 103 of stage 3)
    onDownOut: (() -> Unit)? = null,
) {
    // Keep state outside the sections so it persists across their recompositions
    val scope = rememberCoroutineScope()

    fun focusAfterDelay(
        @StructuredScope scope: CoroutineScope,
        ms: Long,
        focusRequester: FocusRequester,
    ) {
        scope.launch {
            delay(ms.milliseconds)
            focusRequester.requestFocus()
        }
    }

    val referenceSearchState = remember { TextFieldState() }
    val currentOnTextChange by rememberUpdatedState(onTextChange)
    val currentBookPicked by rememberUpdatedState(searchUi.selectedScopeBook != null)
    val tocSearchState = remember { TextFieldState() }
    var skipNextReferenceQuery by remember { mutableStateOf(false) }
    var skipNextTocQuery by remember { mutableStateOf(false) }
    var tocEditedSinceBook by remember { mutableStateOf(false) }
    // Shared focus requester for the MAIN search bar so other UI (e.g., level changes)
    // can reliably return focus to it, allowing immediate Enter to submit.
    val ownFocusRequester = remember { FocusRequester() }
    val mainSearchFocusRequester = focusRequester ?: ownFocusRequester
    // Forward reference input changes to the ViewModel (VM handles debouncing and suggestions)
    LaunchedEffect(Unit) {
        var opened = false
        snapshotFlow { referenceSearchState.text.toString() }.collect { qRaw ->
            currentOnTextChange(qRaw)
            val newBar = searchCallbacks.onNewBarOpened.takeUnless { opened }
            opened = true
            when {
                skipNextReferenceQuery -> skipNextReferenceQuery = false
                // A new tab's bar, the window's, which its other tabs share: no book or category of theirs
                newBar != null -> newBar()
                else -> searchCallbacks.onReferenceQueryChanged(qRaw)
            }
        }
    }
    // Forward toc input changes to the ViewModel (ignored until a book is selected)
    LaunchedEffect(Unit) {
        snapshotFlow { tocSearchState.text.toString() }.collect { qRaw ->
            // In a book, the typed text is also the search's query
            if (currentBookPicked) currentOnTextChange(qRaw)
            if (skipNextTocQuery) {
                skipNextTocQuery = false
                tocEditedSinceBook = qRaw.isNotBlank()
            } else {
                tocEditedSinceBook = qRaw.isNotBlank()
                searchCallbacks.onTocQueryChanged(qRaw)
            }
        }
    }

    fun searchText(query: String) {
        if (query.isNotBlank()) searchCallbacks.onSubmitTextSearch(query)
    }

    fun openReference() {
        searchCallbacks.onOpenReference()
    }

    // The results page shows its query in the field: the book's field once the bar is in a book (its
    // search's scope), else the main one. The suggestions follow it as typed text (they show on focus)
    // Seeded once per query, and again only when a restore puts the bar in its book; never over what the
    // user does with the bar (picking or clearing a book)
    val inBook = searchUi.selectedScopeBook != null && searchUi.selectedScopeToc == null
    var seededQuery by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(initialText, inBook) {
        if (initialText.isEmpty()) return@LaunchedEffect
        val restoredBook = inBook && !searchUi.bookPickedByUser
        if (seededQuery == initialText && !restoredBook) return@LaunchedEffect
        seededQuery = initialText
        val field = if (inBook) tocSearchState else referenceSearchState
        if (field.text.toString() != initialText) {
            // Pardes: the search's text put in a book's field names none of its pages: its TOC shows once typed in, not
            // at the focus, where Enter opened a page (a book checked in a search's tree is the bar's book; the reader's
            // question on build 76: "למה סימון של ספר אחרי חיפוש מציע לי את דפי הספר לפתיחה")
            if (inBook) skipNextTocQuery = true
            field.edit { replace(0, length, initialText) }
        }
    }

    // Back to the bar once a book is picked, to type in its TOC. The selected tab's bar only: the window's other
    // tabs stay composed and share its SearchHomeViewModel, and one of theirs took the focus, the letters typed next
    // going to a bar out of sight
    val isTabSelected = LocalTabSelected.current
    LaunchedEffect(searchUi.selectedScopeBook?.id) {
        if (searchUi.selectedScopeBook != null && searchUi.bookPickedByUser && isTabSelected) {
            delay(80.milliseconds)
            mainSearchFocusRequester.requestFocus()
        }
    }
    val mappedBookSuggestionsForBar =
        searchUi.bookSuggestions
            .map { bs ->
                BookSuggestion(bs.book, bs.path, bs.exactAcronym, bs.ofAuthor)
            }.toImmutableList()
    // Pardes: the user's PDF books the text names, before the library's other books (request 54)
    val barBookSuggestions = (myPdfBookSuggestions(referenceSearchState.text) + mappedBookSuggestionsForBar).toImmutableList()
    val mappedTocSuggestionsForBar =
        searchUi.tocSuggestions.map { ts ->
            TocSuggestion(ts.toc, ts.path)
        }
    val breadcrumbSeparatorTop = stringResource(Res.string.breadcrumb_separator)
    val isTocInTopBar = searchUi.selectedScopeBook != null
    // The books and categories picked, as chips; one book alone is the bar's book (its own chip, its TOC)
    val scopeChips = if (!isTocInTopBar) searchUi.scopeItems else emptyList()
    // In a book, the other books and categories the text names, to add to its search (Tab)
    val tocAddRows =
        if (isTocInTopBar) {
            tocAddRows(tocSearchState.text.toString(), mappedBookSuggestionsForBar, searchUi.categorySuggestions)
        } else {
            persistentListOf()
        }

    // Clears what was typed to find a book or category added, in both fields, and comes back to the bar
    fun clearAfterAdding() {
        // Skips the change of a field cleared, only when it has one: an empty field has none, and the skip waiting
        // for it dropped the next text typed (a second book added from a book's TOC, whose field the bar's is not)
        if (referenceSearchState.text.isNotEmpty()) {
            skipNextReferenceQuery = true
            referenceSearchState.edit { replace(0, length, "") }
        }
        skipNextTocQuery = true
        tocSearchState.edit { replace(0, length, "") }
        skipNextTocQuery = false
        tocEditedSinceBook = false
        focusAfterDelay(scope, 80, mainSearchFocusRequester)
    }
    SearchBar(
        state = if (isTocInTopBar) tocSearchState else referenceSearchState,
        onSubmit = { openReference() },
        modifier = modifier,
        focusRequester = mainSearchFocusRequester,
        autoFocus = autoFocus,
        // A picked TOC entry fills the field with its path: nothing to search then
        textSearchEnabled = searchUi.selectedScopeToc == null,
        textSearchInBook = searchUi.selectedScopeBook?.title,
        textSearchInAuthor = searchUi.selectedScopeAuthor?.name?.let(AuthorNames::display),
        textSearchInScope = scopeChips.takeIf { it.isNotEmpty() }?.map { it.chipLabel() }?.joinToString(", "),
        textSearchInScopeBaseBooks = scopeChips.any { it is ScopeItem.CategoryItem && it.category.baseBooksOnly },
        onTextSearch = ::searchText,
        // Before a book is picked: go-to rows, the text search and books; after: its TOC
        suggestionsVisible = if (!isTocInTopBar) searchUi.suggestionsVisible else false,
        bookSuggestions = if (!isTocInTopBar) barBookSuggestions else persistentListOf(),
        jumpSuggestions =
            if (!isTocInTopBar) searchUi.jumpSuggestions.toImmutableList() else persistentListOf(),
        onPickJump = { jump -> searchCallbacks.onOpenJump(jump) },
        authorSuggestions =
            if (!isTocInTopBar) searchUi.authorSuggestions.toImmutableList() else persistentListOf(),
        selectedAuthor = searchUi.selectedScopeAuthor?.name,
        onPickAuthor = { author ->
            searchCallbacks.onPickAuthor(author)
            skipNextReferenceQuery = true
            referenceSearchState.edit { replace(0, length, "") }
        },
        onClearAuthor = { searchCallbacks.onClearAuthor() },
        categorySuggestions =
            if (!isTocInTopBar) searchUi.categorySuggestions.toImmutableList() else persistentListOf(),
        scopeChips = scopeChips,
        onRemoveScope = { item -> searchCallbacks.onRemoveScope(item) },
        onPickCategory = { category ->
            searchCallbacks.onAddScope(ScopeItem.CategoryItem(category))
            clearAfterAdding()
        },
        tocAddRows = tocAddRows,
        onOpenBook = { opened -> searchCallbacks.onOpenBook(opened.book) },
        onOpenAuthor = { author -> searchCallbacks.onOpenAuthor(author) },
        tocSuggestionsVisible = isTocInTopBar && searchUi.tocSuggestionsVisible,
        tocSuggestions = if (isTocInTopBar) mappedTocSuggestionsForBar else emptyList(),
        selectedBook = searchUi.selectedScopeBook,
        placeholderText =
            if (isTocInTopBar) {
                stringResource(
                    Res.string.search_in_book_placeholder,
                )
            } else {
                null
            },
        submitOnEnterInReference = isTocInTopBar,
        onGlobalExtendedChange = { searchCallbacks.onGlobalExtendedChange(it) },
        isBookLoading = searchUi.isReferenceLoading && !isTocInTopBar,
        isTocLoading = searchUi.isTocLoading && isTocInTopBar,
        trailing = trailing,
        onDownOut = onDownOut,
        // Tab on a book: the bar's book if it is the first, else one more searched with the others
        onPickBook = { picked ->
            // Pardes: a PDF book of the user's has no text to search in, and Tab opens it (request 54)
            if (pdfIdOf(picked.book.id) != null) {
                searchCallbacks.onOpenBook(picked.book)
            } else {
                searchCallbacks.onAddScope(ScopeItem.BookItem(picked.book))
                clearAfterAdding()
            }
        },
        onPickToc = { picked ->
            searchCallbacks.onPickToc(picked.toc)
            val dedup = dedupAdjacent(picked.path)
            val stripped = stripBookPrefixFromTocPath(searchUi.selectedScopeBook, dedup)
            val display = stripped.joinToString(breadcrumbSeparatorTop)
            skipNextTocQuery = true
            tocSearchState.edit { replace(0, length, display) }
            tocEditedSinceBook = true
        },
        onClearBook = {
            searchCallbacks.onReferenceQueryChanged("")
            searchCallbacks.onTocQueryChanged("")
            skipNextReferenceQuery = true
            skipNextTocQuery = true
            referenceSearchState.edit { replace(0, length, "") }
            tocSearchState.edit { replace(0, length, "") }
            skipNextTocQuery = false
            tocEditedSinceBook = false
        },
        canClearBookOnBackspace = { !tocEditedSinceBook },
    )
}

/**
 * Centres [content] vertically, or while [frozen] keeps it where it was: content added below then only lengthens its
 * scroll instead of lifting the whole page by half of it. The content scrolls within what's left under its top.
 */
@Composable
internal fun FreezableCenter(
    frozen: Boolean,
    content: @Composable () -> Unit,
) {
    // Not state: written while measuring, read back only by the next measure
    val lastTop = remember { IntArray(1) }
    val lastSize = remember { IntArray(2) }
    // Where the page is centred, gliding there when its height changes (a widget moved or resized), not jumping
    val shownTop = remember { Animatable(0f) }
    var wanted by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    LaunchedEffect(wanted) {
        val (top, snap) = wanted ?: return@LaunchedEffect
        if (snap) shownTop.snapTo(top.toFloat()) else shownTop.animateTo(top.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
    }
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val placeable =
            if (frozen) {
                measurables.first().measure(free.copy(maxHeight = (constraints.maxHeight - lastTop[0]).coerceAtLeast(0)))
            } else {
                measurables.first().measure(free)
            }
        val top = if (frozen) lastTop[0] else ((constraints.maxHeight - placeable.height) / 2).coerceAtLeast(0)
        lastTop[0] = top
        // A new window size (or the first layout) puts it there at once
        val resized = lastSize[0] != constraints.maxWidth || lastSize[1] != constraints.maxHeight
        lastSize[0] = constraints.maxWidth
        lastSize[1] = constraints.maxHeight
        if (wanted?.first != top) wanted = top to (resized || wanted == null)
        val shown = if (resized || wanted?.second == true && shownTop.value != top.toFloat()) top else shownTop.value.roundToInt()
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeRelative((constraints.maxWidth - placeable.width) / 2, shown)
        }
    }
}

/**
 * App logo shown on the Home screen.
 * In light mode: always golden tint (text mask + subtle SoftLight on logo).
 * In dark mode: accent color tint from the current theme.
 */
@Composable
internal fun LogoImage(modifier: Modifier = Modifier) {
    val isDark = JewelTheme.isDark
    val logoTint = logoTint()
    val tintAlpha = 0.25f
    // Mipmapped downscaling (Medium, on Skia): the PNGs are far larger than the logo is ever shown
    val logo = BitmapPainter(imageResource(Res.drawable.zayit_new_logo), filterQuality = FilterQuality.Medium)
    val logoText = BitmapPainter(imageResource(Res.drawable.zayit_new_logo_text), filterQuality = FilterQuality.Medium)

    Box(modifier) {
        // Base layer: full logo with original colors
        Image(
            logo,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        // Subtle tint overlay: SoftLight preserves transparency, tints only colored areas
        Image(
            logo,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            alpha = tintAlpha,
            colorFilter = ColorFilter.tint(logoTint, BlendMode.SrcIn),
        )
        // Text overlay: tint color painted through the text alpha mask
        Image(
            logoText,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            colorFilter = ColorFilter.tint(logoTint, BlendMode.SrcIn),
        )
    }
}

/** The logo's tint: the accent in dark, gold in light. */
@Composable
private fun logoTint(): Color =
    if (JewelTheme.isDark) JewelTheme.globalColors.outlines.focused else AccentColor.Gold.forMode(isDark = false)

/**
 * The logo's olive branch alone, in its own colors. Its PNG is pre-scaled (Lanczos) to twice the size
 * it is shown at: Skia's sampling aliases on big downscales, the full logo's detail turned to pixels.
 */
@Composable
internal fun LogoBranch(modifier: Modifier = Modifier) {
    Image(
        BitmapPainter(imageResource(Res.drawable.zayit_logo_branch), filterQuality = FilterQuality.High),
        contentDescription = null,
        modifier = modifier,
    )
}

@Composable
/**
 * Renders the suggestion list for places, authors and books, keeping the currently
 * focused row in view as the user navigates with the keyboard.
 * Uses native Jewel menu styling for consistent look and feel.
 */
private fun SuggestionsPanel(
    rows: ImmutableList<CatBookRow>,
    // Runs a row: its main action (open, search) or its Tab one (search inside). By row, not index:
    // a click must run the row it lands on even if the list changed since this lambda was made
    onRow: (row: CatBookRow, open: Boolean) -> Unit,
    // Null when the text is searched in all the books anyway
    onTextSearchAll: (() -> Unit)?,
    textSearchLabel: String?,
    textSearchQuery: String?,
    focusedIndex: Int = -1,
    emptyMessage: String? = null,
    isLoading: Boolean = false,
    loadingMessage: String? = null,
    // Books or categories picked already: Tab on another adds it to them
    adding: Boolean = false,
    // Pardes: one row marked, the keys' or the pointer's ([onMark], its index), as every popup (request 74 of stage 3)
    marking: PopupMarking? = null,
    onMark: (Int) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val menuStyle = JewelTheme.menuStyle

    // Pardes: the row the keys move to in view by the least scroll, as the app's other lists keep theirs: whole at the
    // list's bottom too, and a step down as a step up, not a page's jump (requests 75 and 76 of stage 3)
    LaunchedEffect(focusedIndex, rows.size) {
        if (focusedIndex in rows.indices && marking?.pointerMoved != true) listState.revealItem(focusedIndex)
    }
    val isEmpty = rows.isEmpty()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .shadow(menuStyle.metrics.shadowSize, RoundedCornerShape(menuStyle.metrics.cornerSize))
                .clip(RoundedCornerShape(menuStyle.metrics.cornerSize))
                .border(menuStyle.metrics.borderWidth, menuStyle.colors.border, RoundedCornerShape(menuStyle.metrics.cornerSize))
                .background(menuStyle.colors.background)
                .heightIn(max = 220.dp)
                .padding(menuStyle.metrics.contentPadding),
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().then(marking?.let { Modifier.markOnPointer(it, listState, onMark) } ?: Modifier),
        ) {
            if (isLoading && !loadingMessage.isNullOrEmpty() && isEmpty) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = loadingMessage,
                            color = JewelTheme.globalColors.text.disabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else if (isEmpty && !emptyMessage.isNullOrEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emptyMessage,
                            color = JewelTheme.globalColors.text.disabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                items(rows.size) { rowIndex ->
                    val focused = rowIndex == focusedIndex
                    val row = rows[rowIndex]
                    val open = RowAction(KEY_ENTER, stringResource(Res.string.row_action_open)) { onRow(row, true) }
                    val searchInside =
                        RowAction(
                            KEY_TAB,
                            stringResource(if (adding) Res.string.row_action_add_to_search else Res.string.row_action_search_inside),
                        ) { onRow(row, false) }
                    when (row) {
                        is CatBookRow.Jump ->
                            SuggestionRow(
                                parts = listOf(row.reference.book.title, row.reference.label),
                                onClick = open.onClick,
                                kind = SuggestionKind.PLACE,
                                highlighted = focused,
                                actions = listOf(open),
                            )

                        CatBookRow.TextSearch ->
                            SuggestionRow(
                                parts = listOfNotNull(textSearchLabel),
                                onClick = { onRow(row, true) },
                                kind = SuggestionKind.TEXT_SEARCH,
                                emphasis = textSearchQuery,
                                highlighted = focused,
                                actions =
                                    if (onTextSearchAll == null) {
                                        listOf(RowAction(KEY_ENTER, stringResource(Res.string.row_action_search)) { onRow(row, true) })
                                    } else {
                                        listOf(
                                            RowAction(KEY_ENTER, stringResource(Res.string.row_action_search_base)) { onRow(row, true) },
                                            RowAction(KEY_CTRL_ENTER, stringResource(Res.string.row_action_search_all), onTextSearchAll),
                                        )
                                    },
                            )

                        is CatBookRow.Author ->
                            SuggestionRow(
                                parts =
                                    listOf(
                                        AuthorNames.display(row.hit.name) +
                                            (row.hit.alias ?: row.hit.ofBook?.let { stringResource(Res.string.author_of_book, it) })
                                                ?.let { " ($it)" }
                                                .orEmpty(),
                                    ),
                                onClick = open.onClick,
                                kind = SuggestionKind.AUTHOR,
                                highlighted = focused,
                                detail = stringResource(Res.string.author_books_count, row.hit.bookCount),
                                actions = listOf(open, searchInside),
                            )

                        is CatBookRow.Book ->
                            SuggestionRow(
                                parts = dedupAdjacent(row.suggestion.path),
                                onClick = open.onClick,
                                kind = SuggestionKind.BOOK,
                                highlighted = focused,
                                // Pardes: a PDF book of the user's is opened, with no text to search in (request 54)
                                actions = if (pdfIdOf(row.suggestion.book.id) != null) listOf(open) else listOf(open, searchInside),
                            )

                        is CatBookRow.Category -> {
                            val label =
                                if (adding) Res.string.row_action_add_to_search else Res.string.row_action_search_category
                            val searchCategory = RowAction(KEY_ENTER, stringResource(label)) { onRow(row, true) }
                            SuggestionRow(
                                parts = row.hit.path,
                                onClick = searchCategory.onClick,
                                kind = SuggestionKind.CATEGORY,
                                highlighted = focused,
                                detail = baseBooksDetail(row.hit),
                                actions = listOf(searchCategory),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
/**
 * Renders the TOC suggestion list for the currently selected book, stripping the
 * duplicated book prefix from breadcrumb paths for compact display.
 * Uses native Jewel menu styling for consistent look and feel.
 */
private fun TocSuggestionsPanel(
    suggestions: List<Pair<TocSuggestion, List<String>>>,
    onPickToc: (TocSuggestion) -> Unit,
    // Other books and categories to add to the book's search, after the text search: Tab adds, Enter opens a book
    addRows: List<CatBookRow> = emptyList(),
    onAddRow: (row: CatBookRow, open: Boolean) -> Unit = { _, _ -> },
    textSearchLabel: String? = null,
    textSearchQuery: String? = null,
    onTextSearch: () -> Unit = {},
    focusedIndex: Int = -1,
    emptyMessage: String? = null,
    isLoading: Boolean = false,
    loadingMessage: String? = null,
    // Pardes: one row marked, the keys' or the pointer's, as the bar's book stage (request 74 of stage 3)
    marking: PopupMarking? = null,
    onMark: (Int) -> Unit = {},
) {
    val isEmpty = suggestions.isEmpty() && textSearchLabel == null && addRows.isEmpty()
    val addStart = suggestions.size + if (textSearchLabel != null) 1 else 0
    val listState = rememberLazyListState()
    val menuStyle = JewelTheme.menuStyle

    // Pardes: the row the keys move to in view by the least scroll, as the bar's book stage (requests 75 and 76 of stage 3)
    LaunchedEffect(focusedIndex, suggestions.size) {
        if (!isEmpty && focusedIndex >= 0 && marking?.pointerMoved != true) listState.revealItem(focusedIndex)
    }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .shadow(menuStyle.metrics.shadowSize, RoundedCornerShape(menuStyle.metrics.cornerSize))
                .clip(RoundedCornerShape(menuStyle.metrics.cornerSize))
                .border(menuStyle.metrics.borderWidth, menuStyle.colors.border, RoundedCornerShape(menuStyle.metrics.cornerSize))
                .background(menuStyle.colors.background)
                .heightIn(max = 220.dp)
                .padding(menuStyle.metrics.contentPadding),
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().then(marking?.let { Modifier.markOnPointer(it, listState, onMark) } ?: Modifier),
        ) {
            if (isLoading && !loadingMessage.isNullOrEmpty() && isEmpty) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = loadingMessage,
                            color = JewelTheme.globalColors.text.disabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else if (isEmpty && !emptyMessage.isNullOrEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emptyMessage,
                            color = JewelTheme.globalColors.text.disabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                items(suggestions.size) { index ->
                    val (ts, parts) = suggestions[index]
                    val open = RowAction(KEY_ENTER, stringResource(Res.string.row_action_open)) { onPickToc(ts) }
                    SuggestionRow(
                        parts = parts,
                        onClick = open.onClick,
                        kind = SuggestionKind.PLACE,
                        highlighted = index == focusedIndex,
                        actions = listOf(open),
                    )
                }
                if (textSearchLabel != null) {
                    item {
                        SuggestionRow(
                            parts = listOf(textSearchLabel),
                            onClick = onTextSearch,
                            kind = SuggestionKind.TEXT_SEARCH,
                            emphasis = textSearchQuery,
                            highlighted = suggestions.size == focusedIndex,
                            actions = listOf(RowAction(KEY_ENTER, stringResource(Res.string.row_action_search), onTextSearch)),
                        )
                    }
                }
                items(addRows.size) { index ->
                    val row = addRows[index]
                    val add = RowAction(KEY_TAB, stringResource(Res.string.row_action_add_to_search)) { onAddRow(row, false) }
                    when (row) {
                        is CatBookRow.Book -> {
                            val open = RowAction(KEY_ENTER, stringResource(Res.string.row_action_open)) { onAddRow(row, true) }
                            SuggestionRow(
                                parts = dedupAdjacent(row.suggestion.path),
                                onClick = open.onClick,
                                kind = SuggestionKind.BOOK,
                                highlighted = addStart + index == focusedIndex,
                                actions = listOf(open, add),
                            )
                        }
                        is CatBookRow.Category ->
                            SuggestionRow(
                                parts = row.hit.path,
                                onClick = add.onClick,
                                kind = SuggestionKind.CATEGORY,
                                highlighted = addStart + index == focusedIndex,
                                detail = baseBooksDetail(row.hit),
                                actions = listOf(RowAction(KEY_ENTER, add.label, add.onClick)),
                            )
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun textSearchLabel(
    query: String,
    inBook: String?,
    inAuthor: String? = null,
    inCategory: String? = null,
    // One at least of the books and categories picked is a category in its base books alone: not all its books
    inBaseBooks: Boolean = false,
): String =
    when {
        inBook != null -> stringResource(Res.string.search_text_row_in_book, query, inBook)
        inAuthor != null -> stringResource(Res.string.search_text_row_in_author, query, inAuthor)
        inCategory != null && inBaseBooks -> stringResource(Res.string.search_text_row_in_scope, query, inCategory)
        inCategory != null -> stringResource(Res.string.search_text_row_in_category, query, inCategory)
        else -> stringResource(Res.string.search_text_row, query)
    }

// A category's suggestion in its base books alone says so, beside the same category whole. Pardes: internal, as
// [SuggestionRow], for a study plan's field (request 64 of stage 3).
@Composable
internal fun baseBooksDetail(hit: CategoryHit): String? =
    if (hit.baseBooksOnly) stringResource(Res.string.category_base_books_only) else null

/** A book's or category's name on its chip; a category in its base books alone is marked (`תלמוד (ספרי יסוד)`). */
@Composable
private fun ScopeItem.chipLabel(): String =
    if (this is ScopeItem.CategoryItem && category.baseBooksOnly) stringResource(Res.string.scope_base_books_label, label) else label

/**
 * Collapses adjacent breadcrumb segments when the next segment strictly extends
 * the previous by a common separator (comma/space/colon/dash). This keeps
 * suggestions concise while preserving the most specific path.
 * Pardes: internal, as [SuggestionRow], for a study plan's field (request 64 of stage 3).
 */
internal fun dedupAdjacent(parts: List<String>): List<String> {
    if (parts.isEmpty()) return parts

    fun extends(
        prev: String,
        next: String,
    ): Boolean {
        val a = prev.trim()
        val b = next.trim()
        if (b.length <= a.length) return false
        if (!b.startsWith(a)) return false
        val ch = b[a.length]
        return ch == ',' || ch == ' ' || ch == ':' || ch == '-' || ch == '—'
    }

    val out = ArrayList<String>(parts.size)
    for (p in parts) {
        if (out.isEmpty()) {
            out += p
        } else {
            val last = out.last()
            when {
                p == last -> {
                    // exact duplicate, skip
                }

                extends(last, p) -> {
                    // Next is a refinement of previous; replace previous with next
                    out[out.lastIndex] = p
                }

                else -> out += p
            }
        }
    }
    return out
}

/**
 * Computes the TOC suggestions to actually show (and let the keyboard select), each
 * paired with its display breadcrumb. Entries whose breadcrumb collapses to nothing
 * once the book prefix is stripped are dropped — e.g. the book's own root entry, which
 * can still match a substring query (typing "יט" matches it inside "גיטין"). Sharing
 * this between the keyboard handlers and [TocSuggestionsPanel] keeps the rendered list,
 * the highlighted row and the picked entry in sync, so navigation opens the right place.
 */
private fun tocSuggestionsForDisplay(
    selectedBook: BookModel?,
    tocSuggestions: List<TocSuggestion>,
): List<Pair<TocSuggestion, List<String>>> =
    tocSuggestions.mapNotNull { ts ->
        val parts = stripBookPrefixFromTocPath(selectedBook, dedupAdjacent(ts.path))
        if (parts.isNotEmpty()) ts to parts else null
    }

/**
 * Strips the selected book's title if it redundantly appears as the first
 * breadcrumb in a TOC path, handling common punctuation right after the title.
 */
private fun stripBookPrefixFromTocPath(
    selectedBook: BookModel?,
    parts: List<String>,
): List<String> {
    if (selectedBook == null || parts.isEmpty()) return parts
    val bookTitle = selectedBook.title.trim()
    val first = parts.first().trim()
    if (first == bookTitle) return parts.drop(1)
    if (first.length > bookTitle.length && first.startsWith(bookTitle)) {
        val ch = first[bookTitle.length]
        if (ch == ',' || ch == ' ' || ch == ':' || ch == '-' || ch == '—') {
            var remainder = first.substring(bookTitle.length + 1)
            remainder = remainder.trim().trimStart(',', ' ', ':', '-', '—').trim()
            if (remainder.isNotEmpty()) {
                return listOf(remainder) + parts.drop(1)
            }
        }
    }
    return parts
}

private fun String.withBold(part: String?): AnnotatedString {
    val start = part?.takeIf { it.isNotEmpty() }?.let { indexOf(it) } ?: -1
    if (start < 0) return AnnotatedString(this)
    return buildAnnotatedString {
        append(this@withBold)
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + part!!.length)
    }
}

/** What a suggestion row leads to, shown by its icon. */
internal enum class SuggestionKind { PLACE, TEXT_SEARCH, AUTHOR, BOOK, CATEGORY }

// A chip of a book or category picked in the bar: several fit beside the text
private val SCOPE_CHIP_MAX_WIDTH = 160.dp

// Pardes: the share of the bar's width its chips take at most, the most of them shown (the others are counted), and
// the least a chip is for two to be shown: narrower, their names are cut to a few letters, and one is shown alone
private const val SCOPE_CHIPS_SHARE = 0.5f
private const val MAX_SCOPE_CHIPS = 2
private val SCOPE_CHIP_MIN_WIDTH = 130.dp

// Pardes: the width of the list of the chips the bar has no room for, and how soon after it closed on a press outside a
// click on its count is that same click (the press closed it: the release must not open it again)
private val SCOPE_LIST_WIDTH = 280.dp
private val SCOPE_LIST_MAX_HEIGHT = 320.dp
private const val SCOPE_LIST_RECLICK_MS = 300L
private const val KEY_DELETE = "Delete"

/**
 * Pardes: the bar's chips of what it searches in ([items]), in [room] at most (no less than one chip's): the first
 * [MAX_SCOPE_CHIPS] of them, sharing the room, a long name cut (one alone where two would be narrower than
 * [SCOPE_CHIP_MIN_WIDTH]); and how many more there are ([MoreScopeChips]). A chip taken out ([onRemove]) gives the
 * bar the keys ([onFocusBar]). Three chips filled the bar and hid what was typed (the user's word on the testers'
 * build, of a results page with a tab picked and two checks of its tree: "עומס בשורת החיפוש לא נראה טוב").
 */
@Composable
private fun ScopeChips(
    items: List<ScopeItem>,
    room: Dp,
    onRemove: (ScopeItem) -> Unit,
    onFocusBar: () -> Unit,
) {
    if (items.isEmpty()) return
    val width = room.coerceAtLeast(SCOPE_CHIP_MAX_WIDTH)
    val shown = if (width >= SCOPE_CHIP_MIN_WIDTH * MAX_SCOPE_CHIPS) MAX_SCOPE_CHIPS else 1
    val more = items.drop(shown)
    Row(
        modifier = Modifier.widthIn(max = width),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(shown).forEach { item ->
            SelectedBookChip(
                title = item.chipLabel(),
                onClear = {
                    onRemove(item)
                    onFocusBar()
                },
                modifier = Modifier.weight(1f, fill = false).widthIn(max = SCOPE_CHIP_MAX_WIDTH),
            )
        }
        if (more.isNotEmpty()) MoreScopeChips(more, onRemove, onFocusBar)
    }
}

/**
 * Pardes: how many chips the bar has no room for ([more]), their names under the pointer; a click lists them below it
 * ([ScopeList]), until a click elsewhere, or a second one on it. Its first list, of chips one over the other, did not
 * look as the app's lists (the user's question on it: "זה תואם לעיצוב הכללי?").
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MoreScopeChips(
    more: List<ScopeItem>,
    onRemove: (ScopeItem) -> Unit,
    onFocusBar: () -> Unit,
) {
    var listed by remember { mutableStateOf(false) }
    // When a press outside closed the list: the click it begins, on the count, closes it, as a menu's button
    var closedAt by remember { mutableLongStateOf(0L) }
    val names = more.map { it.chipLabel() }
    Box {
        Tooltip(tooltip = { Text(names.joinToString("\n")) }, enabled = !listed) {
            Text(
                text = "+${more.size}",
                fontSize = 12.sp,
                maxLines = 1,
                color = JewelTheme.globalColors.text.normal,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(JewelTheme.globalColors.panelBackground)
                        .border(1.dp, JewelTheme.globalColors.borders.disabled, RoundedCornerShape(14.dp))
                        .clickable { if (System.currentTimeMillis() - closedAt > SCOPE_LIST_RECLICK_MS) listed = true }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        if (listed) {
            Popup(
                popupPositionProvider = StartBelowAnchorPositionProvider,
                properties = PopupProperties(focusable = true),
                onDismissRequest = {
                    listed = false
                    closedAt = System.currentTimeMillis()
                },
            ) {
                ScopeList(more, onRemove) {
                    listed = false
                    onFocusBar()
                }
            }
        }
    }
}

/**
 * Pardes: the chips the bar has no room for ([items]) in the bar's own rows, as its suggestions ([SuggestionRow]: a
 * category's or a book's icon, its whole path), in a menu's panel as theirs, as tall as theirs at most and scrolled (the
 * reader's word on build 76 of a list taller than the window: "הגלילה לא טובה כאשר מסומנים הרבה"): one marked, by
 * the pointer or the arrows, and kept in view, with its action, "הסרה", which Delete or Backspace does too
 * ([onRemove]); Escape and Enter close it ([onClose], the bar's keys again), as the last taken out does.
 */
@Composable
private fun ScopeList(
    items: List<ScopeItem>,
    onRemove: (ScopeItem) -> Unit,
    onClose: () -> Unit,
) {
    var marked by remember { mutableIntStateOf(0) }
    val row = marked.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    // One row marked, the keys' or the pointer's, as every popup of the app (request 74 of stage 3)
    val marking = remember { PopupMarking() }
    val focus = remember { FocusRequester() }
    val menuStyle = JewelTheme.menuStyle
    val shape = RoundedCornerShape(menuStyle.metrics.cornerSize)
    val removeLabel = stringResource(Res.string.scope_list_remove)

    fun remove(index: Int) {
        val last = items.size == 1
        onRemove(items[index])
        if (last) onClose()
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || items.isEmpty()) return false
        when (event.key) {
            Key.DirectionDown, Key.DirectionUp -> {
                marking.keysMoved()
                marked = (row + if (event.key == Key.DirectionDown) 1 else -1).mod(items.size)
            }
            Key.Delete, Key.Backspace -> remove(row)
            Key.Escape, Key.Enter, Key.NumPadEnter -> onClose()
            else -> return false
        }
        return true
    }
    val listState = rememberLazyListState()
    LaunchedEffect(focus) { focus.requestFocus() }
    // The keys' row in view by the least scroll, as the bar's lists keep theirs (the list is gone with its last row)
    LaunchedEffect(row, items.size) { if (!marking.pointerMoved) listState.revealItem(row) }
    Column(
        modifier =
            Modifier
                .padding(top = 4.dp)
                .width(SCOPE_LIST_WIDTH)
                .shadow(menuStyle.metrics.shadowSize, shape)
                .clip(shape)
                .border(menuStyle.metrics.borderWidth, menuStyle.colors.border, shape)
                .background(menuStyle.colors.background)
                .heightIn(max = SCOPE_LIST_MAX_HEIGHT)
                .padding(menuStyle.metrics.contentPadding)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent(::onKey),
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().markOnPointer(marking, listState) { marked = it },
        ) {
            itemsIndexed(items) { index, item ->
                SuggestionRow(
                    parts = (item as? ScopeItem.CategoryItem)?.category?.path ?: listOf(item.label),
                    onClick = { marked = index },
                    kind = if (item is ScopeItem.CategoryItem) SuggestionKind.CATEGORY else SuggestionKind.BOOK,
                    highlighted = index == row,
                    detail = (item as? ScopeItem.CategoryItem)?.let { baseBooksDetail(it.category) },
                    actions = listOf(RowAction(KEY_DELETE, removeLabel) { remove(index) }),
                )
            }
        }
    }
}

@Composable
private fun SuggestionIcon(kind: SuggestionKind) {
    val tint = JewelTheme.globalColors.text.info
    val iconModifier = Modifier.size(14.dp)
    when (kind) {
        SuggestionKind.PLACE ->
            Image(rememberVectorPainter(JournalBookmark), null, iconModifier, colorFilter = ColorFilter.tint(tint))
        SuggestionKind.BOOK ->
            Image(rememberVectorPainter(bookOpenTabs(tint)), null, iconModifier, colorFilter = ColorFilter.tint(tint))
        SuggestionKind.TEXT_SEARCH -> Icon(AllIconsKeys.Actions.Find, null, iconModifier, tint = tint)
        SuggestionKind.AUTHOR ->
            Image(rememberVectorPainter(WritingHand), null, iconModifier, colorFilter = ColorFilter.tint(tint))
        SuggestionKind.CATEGORY -> Icon(AllIconsKeys.Nodes.Folder, null, iconModifier, tint = tint)
    }
}

// Pardes: internal, shared with a study plan's field of books and categories (request 64 of stage 3)
@Composable
internal fun SuggestionRow(
    parts: List<String>,
    onClick: () -> Unit,
    kind: SuggestionKind,
    highlighted: Boolean = false,
    // Shown bold where it appears in the row (the typed text of a text-search row)
    emphasis: String? = null,
    // Secondary text after the row's parts (an author's number of books)
    detail: String? = null,
    // What the row does, with its keys; shown on the highlighted or hovered row, and clickable
    actions: List<RowAction> = emptyList(),
    // Pardes: in a list whose rows mark themselves (a study plan's field), the pointer moved over the row marks it
    onMark: (() -> Unit)? = null,
) {
    val hScroll = rememberScrollState(0)
    val hoverSource = remember { MutableInteractionSource() }
    // Pardes: the row marked alone, by the keys or the pointer, tinted at once, as every popup's rows (request 74 of
    // stage 3: the pointer marks a row of the bar's lists through their list, markOnPointer)
    onMark?.let { MarkOnHover(hoverSource, onMark = it) }
    val active = highlighted
    val hasContent = parts.isNotEmpty()
    val backgroundColor = markedRowBackground(active)

    LaunchedEffect(active, parts) {
        if (active) {
            // Wait until we know the scrollable width to avoid any initial latency
            val max = snapshotFlow { hScroll.maxValue }.filter { it > 0 }.first()
            // Start from end (non-selected state shows end), then loop end -> start and jump to end again
            hScroll.scrollTo(max)
            // 2x slower (~20 px/s)
            val speedPxPerSec = 20f
            while (true) {
                val dist = hScroll.value // currently at max, distance to start
                val toStartMs = ((dist / speedPxPerSec) * 1000f).toInt().coerceIn(3000, 24000)
                hScroll.animateScrollTo(0, animationSpec = tween(durationMillis = toStartMs, easing = LinearEasing))
                delay(600.milliseconds)
                hScroll.scrollTo(max)
                delay(600.milliseconds)
            }
        } else {
            // Show the end for non-active rows
            val max = hScroll.maxValue
            if (max > 0) hScroll.scrollTo(max) else hScroll.scrollTo(0)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(backgroundColor)
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(hoverSource)
                .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        SuggestionIcon(kind)
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f).horizontalScroll(hScroll),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                parts.forEachIndexed { index, text ->
                    if (index > 0) {
                        Text(
                            stringResource(Res.string.breadcrumb_separator),
                            color = JewelTheme.globalColors.text.disabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                    }
                    Text(
                        text.withBold(emphasis),
                        color = JewelTheme.globalColors.text.normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (detail != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        detail,
                        color = JewelTheme.globalColors.text.disabled,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (active && hasContent && actions.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                actions.forEach { RowActionChip(it) }
            }
        }
    }
}

@Composable
private fun SearchBar(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    onSubmit: () -> Unit = {},
    enabled: Boolean = true,
    suggestionsVisible: Boolean = false,
    bookSuggestions: ImmutableList<BookSuggestion> = persistentListOf(),
    onPickBook: (BookSuggestion) -> Unit = {},
    // Places the typed reference points to, listed first and opened directly
    jumpSuggestions: ImmutableList<ResolvedReference> = persistentListOf(),
    onPickJump: (ResolvedReference) -> Unit = {},
    // Authors the text may name; once one is picked, a chip shows it and the books are theirs
    authorSuggestions: ImmutableList<AuthorHit> = persistentListOf(),
    onPickAuthor: (AuthorHit) -> Unit = {},
    // Enter or a click opens a book / an author's page; Tab picks it to search inside (onPickBook / onPickAuthor)
    onOpenBook: (BookSuggestion) -> Unit = {},
    onOpenAuthor: (AuthorHit) -> Unit = {},
    selectedAuthor: String? = null,
    onClearAuthor: () -> Unit = {},
    // Categories the text may name; once one is picked, a chip shows it and the text is searched in all its books
    categorySuggestions: ImmutableList<CategoryHit> = persistentListOf(),
    onPickCategory: (CategoryHit) -> Unit = {},
    // The books and categories picked (several, or one category), as chips; Backspace in the empty field drops the last
    scopeChips: List<ScopeItem> = emptyList(),
    onRemoveScope: (ScopeItem) -> Unit = {},
    // Once books or categories are picked, the text is searched in all of them (their names), [textSearchInScopeBaseBooks]
    // when a category of them is searched in its base books alone
    textSearchInScope: String? = null,
    textSearchInScopeBaseBooks: Boolean = false,
    // In a book: other books and categories to add to its search, after its TOC entries and the text search
    tocAddRows: ImmutableList<CatBookRow> = persistentListOf(),
    // The "search this text" row: offered while text is typed, Ctrl+Enter runs it from anywhere
    textSearchEnabled: Boolean = false,
    textSearchInBook: String? = null,
    // Once an author is picked, the text is searched in all their books
    textSearchInAuthor: String? = null,
    onTextSearch: (String) -> Unit = {},
    // TOC suggestions (for the second field)
    tocSuggestionsVisible: Boolean = false,
    tocSuggestions: List<TocSuggestion> = emptyList(),
    selectedBook: BookModel? = null,
    onPickToc: (TocSuggestion) -> Unit = {},
    onClearBook: (() -> Unit)? = null,
    canClearBookOnBackspace: () -> Boolean = { true },
    // Focus & popup control
    autoFocus: Boolean = true,
    focusRequester: FocusRequester? = null,
    onDismissSuggestions: () -> Unit = {},
    // Placeholder hints override (animated)
    // Synchronized placeholder override (renders plain text if provided)
    placeholderText: String? = null,
    // Once a book is picked, pressing Enter on a TOC entry also opens it
    submitOnEnterInReference: Boolean = false,
    // Advanced search toggle
    onGlobalExtendedChange: (Boolean) -> Unit = {},
    // Loading flags for predictive lists
    isBookLoading: Boolean = false,
    isTocLoading: Boolean = false,
    // Pardes: at the field's end, after its clear button (request 54 of stage 3)
    trailing: (@Composable () -> Unit)? = null,
    // Pardes: Down with no list open (request 103 of stage 3)
    onDownOut: (() -> Unit)? = null,
) {
    // Suggestion state is shared across all tabs via the single SearchHomeViewModel, but every
    // open tab stays composed. A Popup renders in its own window and escapes the layout(0,0) trick
    // used to hide non-selected tabs, so without this guard each composed tab would draw a
    // duplicate suggestions popup. Only the selected tab is allowed to show the overlay.
    val isTabSelected = LocalTabSelected.current
    val scope = rememberCoroutineScope()
    // Hints from string resources
    val referenceHints =
        listOf(
            stringResource(Res.string.reference_hint_1),
            stringResource(Res.string.reference_hint_2),
            stringResource(Res.string.reference_hint_3),
            stringResource(Res.string.reference_hint_4),
            stringResource(Res.string.reference_hint_5),
        )

    val textHints =
        listOf(
            stringResource(Res.string.text_hint_1),
            stringResource(Res.string.text_hint_2),
            stringResource(Res.string.text_hint_3),
            stringResource(Res.string.text_hint_4),
            stringResource(Res.string.text_hint_5),
        )

    // The one bar takes references and texts alike: show both, in turn
    val hints = referenceHints.zip(textHints).flatMap { (reference, text) -> listOf(reference, text) }

    // Disable placeholder animation while user is typing
    val isUserTyping by remember { derivedStateOf { state.text.isNotEmpty() } }

    // Auto-focus the main search field on first composition
    val internalFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: internalFocusRequester
    LaunchedEffect(Unit) {
        delay(200.milliseconds)
        if (enabled && autoFocus) effectiveFocusRequester.requestFocus()
    }

    // Predictive suggestions management for REFERENCE mode while keeping TextField style
    val hasUserText = state.text.isNotBlank()
    val queryLength = state.text.length
    val minBookPrefixLen = 2
    val minTocPrefixLen = 1
    var focusedIndex by remember { mutableIntStateOf(-1) }
    // Pardes: whether the keys or the pointer marked the row last, one row marked as every popup's (request 74 of stage 3)
    val marking = remember { PopupMarking() }
    var popupVisible by remember { mutableStateOf(false) }
    // Bumped when the field gets the focus or a click: the suggestions open (again, after a click outside
    // closed them). None before the first one (a restored results tab); losing the focus to a click in
    // them doesn't hide them under the pointer
    var openRequests by remember { mutableIntStateOf(0) }
    var handledOpenRequests by remember { mutableIntStateOf(0) }
    // Rows of the book-stage list, in display order
    val query = state.text.toString().trim()
    val catBookRows =
        remember(query, jumpSuggestions, textSearchEnabled, authorSuggestions, bookSuggestions, categorySuggestions, scopeChips) {
            catBookRows(
                query,
                jumpSuggestions,
                textSearchEnabled && query.isNotEmpty(),
                authorSuggestions,
                bookSuggestions,
                categorySuggestions,
                textSearchFirst = scopeChips.isNotEmpty(),
            )
        }
    val totalCatBook = catBookRows.size
    // Keyboard navigation must operate on the exact list that TocSuggestionsPanel
    // renders, otherwise the highlighted row and the picked entry desync and the
    // wrong reference opens (see [tocSuggestionsForDisplay]).
    val visibleTocSuggestions =
        remember(tocSuggestions, selectedBook) {
            tocSuggestionsForDisplay(selectedBook, tocSuggestions)
        }
    val totalToc = visibleTocSuggestions.size
    // The text-search row: after the jumps at the book stage, after the TOC entries once a book is picked
    val textRow = textSearchEnabled && hasUserText
    val textRowCount = if (textRow) 1 else 0
    // The rows to add a book or category start after the TOC entries and the text search
    val tocAddStart = totalToc + textRowCount
    val totalTocRows = tocAddStart + tocAddRows.size
    val isTocMode = selectedBook != null
    val showBookStageSuggestions = suggestionsVisible && totalCatBook > 0 && !isTocMode
    val showTocSuggestions = (tocSuggestionsVisible || textRow || tocAddRows.isNotEmpty()) && totalTocRows > 0 && isTocMode
    val showBookLoading = !isTocMode && isBookLoading && hasUserText && queryLength >= minBookPrefixLen
    val showTocLoading = isTocMode && isTocLoading && hasUserText && queryLength >= minTocPrefixLen
    val showBookEmptyState =
        !isTocMode &&
            suggestionsVisible &&
            totalCatBook == 0 &&
            hasUserText &&
            queryLength >= minBookPrefixLen &&
            !showBookLoading
    val showTocEmptyState =
        isTocMode &&
            tocSuggestionsVisible &&
            totalToc == 0 &&
            tocAddRows.isEmpty() &&
            hasUserText &&
            queryLength >= minTocPrefixLen &&
            !showTocLoading
    LaunchedEffect(
        suggestionsVisible,
        tocSuggestionsVisible,
        bookSuggestions,
        jumpSuggestions,
        authorSuggestions,
        categorySuggestions,
        tocAddRows,
        textRow,
        tocSuggestions,
        isTocMode,
        showBookEmptyState,
        showTocEmptyState,
        showBookLoading,
        showTocLoading,
        openRequests,
    ) {
        val shouldOpen =
            when {
                showTocSuggestions -> true
                showBookStageSuggestions -> true
                showBookEmptyState -> true
                showTocEmptyState -> true
                showBookLoading -> true
                showTocLoading -> true
                else -> false
            }
        // A reopen request alone (a click in the field, which also closed the list as a click outside it)
        // keeps the highlighted row; new suggestions start from the first
        val keepRow = openRequests != handledOpenRequests && shouldOpen && focusedIndex >= 0
        handledOpenRequests = openRequests
        popupVisible = shouldOpen
        if (!keepRow) focusedIndex = if (shouldOpen && (showTocSuggestions || showBookStageSuggestions)) 0 else -1
    }

    var anchor by remember { mutableStateOf<AnchorBounds?>(null) }
    var backspaceStartedEmpty by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        // Local helpers to ensure popup is dismissed when committing a choice
        fun dismissPopup() {
            popupVisible = false
            onDismissSuggestions()
        }

        fun handlePickBook(book: BookSuggestion) {
            onPickBook(book)
            dismissPopup()
        }

        fun handlePickToc(toc: TocSuggestion) {
            onPickToc(toc)
            dismissPopup()
        }

        fun handlePickJump(jump: ResolvedReference) {
            onPickJump(jump)
            dismissPopup()
        }

        fun handlePickAuthor(author: AuthorHit) {
            onPickAuthor(author)
        }

        fun handlePickCategory(category: CategoryHit) {
            onPickCategory(category)
            dismissPopup()
        }

        fun handleOpenAuthor(author: AuthorHit) {
            onOpenAuthor(author)
            dismissPopup()
        }

        fun handleOpenBook(book: BookSuggestion) {
            onOpenBook(book)
            dismissPopup()
        }

        // A search over the whole library covers the base books, or [extended] all of them
        fun handleTextSearch(extended: Boolean = false) {
            val query = state.text.toString().trim()
            if (query.isEmpty()) return
            onGlobalExtendedChange(extended)
            onTextSearch(query)
            dismissPopup()
        }

        // Commits the book-stage row at [index] (jumps, text search, authors, books); returns the book picked
        // Runs a book-stage row: its main action ([open]: open, search) or its Tab one (search inside)
        fun runCatBookRow(
            row: CatBookRow,
            open: Boolean,
        ) {
            when (row) {
                is CatBookRow.Jump -> handlePickJump(row.reference)
                CatBookRow.TextSearch -> handleTextSearch()
                is CatBookRow.Author -> if (open) handleOpenAuthor(row.hit) else handlePickAuthor(row.hit)
                is CatBookRow.Book -> if (open) handleOpenBook(row.suggestion) else handlePickBook(row.suggestion)
                // A category has nothing to open: both keys search in it
                is CatBookRow.Category -> handlePickCategory(row.hit)
            }
        }

        fun pickCatBookRow(
            index: Int,
            open: Boolean,
        ) {
            catBookRows.getOrNull(index)?.let { runCatBookRow(it, open) }
        }

        fun handleSubmit() {
            onSubmit()
            dismissPopup()
        }

        fun submitAfterFrame(
            @StructuredScope scope: CoroutineScope,
        ) {
            scope.launch {
                withFrameNanos { }
                handleSubmit()
            }
        }

        // Opens a TOC entry as Enter does
        fun openToc(toc: TocSuggestion) {
            handlePickToc(toc)
            if (submitOnEnterInReference) submitAfterFrame(scope)
        }

        TextField(
            state = state,
            style = rememberPillTextFieldStyle(),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        anchor =
                            AnchorBounds(
                                windowOffset = IntOffset(pos.x.roundToInt(), pos.y.roundToInt()),
                                size = IntSize(coords.size.width, coords.size.height),
                            )
                    }.onPreviewKeyEvent { ev ->
                        when {
                            ev.key == Key.Backspace && !isTocMode && selectedAuthor != null -> {
                                when (ev.type) {
                                    KeyEventType.KeyDown -> {
                                        backspaceStartedEmpty = state.text.isEmpty()
                                        false
                                    }

                                    KeyEventType.KeyUp -> {
                                        val shouldClear = backspaceStartedEmpty && state.text.isEmpty()
                                        backspaceStartedEmpty = false
                                        if (shouldClear) onClearAuthor()
                                        shouldClear
                                    }

                                    else -> false
                                }
                            }

                            ev.key == Key.Backspace && !isTocMode && scopeChips.isNotEmpty() -> {
                                when (ev.type) {
                                    KeyEventType.KeyDown -> {
                                        backspaceStartedEmpty = state.text.isEmpty()
                                        false
                                    }

                                    KeyEventType.KeyUp -> {
                                        val shouldClear = backspaceStartedEmpty && state.text.isEmpty()
                                        backspaceStartedEmpty = false
                                        if (shouldClear) onRemoveScope(scopeChips.last())
                                        shouldClear
                                    }

                                    else -> false
                                }
                            }

                            ev.key == Key.Backspace && isTocMode -> {
                                when (ev.type) {
                                    KeyEventType.KeyDown -> {
                                        backspaceStartedEmpty = state.text.isEmpty()
                                        false
                                    }

                                    KeyEventType.KeyUp -> {
                                        val shouldClear =
                                            backspaceStartedEmpty &&
                                                state.text.isEmpty() &&
                                                onClearBook != null &&
                                                canClearBookOnBackspace()
                                        backspaceStartedEmpty = false
                                        if (shouldClear) {
                                            onClearBook()
                                            true
                                        } else {
                                            false
                                        }
                                    }

                                    else -> false
                                }
                            }
                            textSearchEnabled &&
                                ev.isCtrlPressed &&
                                (ev.key == Key.Enter || ev.key == Key.NumPadEnter) &&
                                ev.type == KeyEventType.KeyUp -> {
                                // An author's or category's books are all searched already: Ctrl+Enter is Enter there
                                handleTextSearch(extended = textSearchInAuthor == null && textSearchInScope == null)
                                true
                            }

                            (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && ev.type == KeyEventType.KeyUp -> {
                                // Run the focused row
                                when {
                                    isTocMode && focusedIndex in 0 until totalToc -> {
                                        handlePickToc(visibleTocSuggestions[focusedIndex].first)
                                        if (submitOnEnterInReference) {
                                            submitAfterFrame(scope)
                                        }
                                        true
                                    }

                                    isTocMode && textRow && focusedIndex == totalToc -> {
                                        handleTextSearch()
                                        true
                                    }

                                    isTocMode && focusedIndex in tocAddStart until totalTocRows -> {
                                        runCatBookRow(tocAddRows[focusedIndex - tocAddStart], open = true)
                                        true
                                    }

                                    !isTocMode && focusedIndex in 0 until totalCatBook -> {
                                        pickCatBookRow(focusedIndex, open = true)
                                        true
                                    }

                                    submitOnEnterInReference && selectedBook != null -> {
                                        submitAfterFrame(scope)
                                        true
                                    }

                                    textSearchEnabled -> {
                                        handleTextSearch()
                                        true
                                    }

                                    else -> true
                                }
                            }

                            // Arrows move through the open list as soon as they are pressed, repeating while
                            // held (like Chrome's omnibox); neither event reaches the field, whose caret stays put
                            (ev.key == Key.DirectionDown || ev.key == Key.DirectionUp) && popupVisible -> {
                                if (ev.type == KeyEventType.KeyDown) {
                                    marking.keysMoved()
                                    val total = if (isTocMode) totalTocRows else totalCatBook
                                    val step = if (ev.key == Key.DirectionDown) 1 else -1
                                    // Pardes: round from the last row to the first and back, as every popup of the app,
                                    // up from none the last (2026-11-20)
                                    if (total > 0) focusedIndex = (focusedIndex.coerceAtLeast(if (step > 0) -1 else 0) + step).mod(total)
                                }
                                true
                            }

                            // Pardes: with no list open, Down leaves the bar (request 103 of stage 3)
                            ev.key == Key.DirectionDown && onDownOut != null -> {
                                if (ev.type == KeyEventType.KeyDown) onDownOut()
                                true
                            }

                            ev.key == Key.Escape && ev.type == KeyEventType.KeyUp -> {
                                popupVisible = false
                                onDismissSuggestions()
                                true
                            }

                            // Consume Tab KeyDown when suggestions are visible
                            // to prevent default focus movement before our KeyUp handler runs
                            ev.key == Key.Tab && ev.type == KeyEventType.KeyDown && popupVisible -> {
                                true
                            }

                            // Pardes: Tab picks a row of the list shown, with no Ctrl, Alt or Cmd, and never the text
                            // search's, which Enter runs (its row's keys say so). Ctrl+Tab is the window's tabs, which
                            // take its key-down, and its key-up searched again here, as Tab did on that row, the list's
                            // first (the reader's remark 97 of stage 3; a fix for both brands)
                            ev.key == Key.Tab &&
                                ev.type == KeyEventType.KeyUp &&
                                (
                                    !popupVisible ||
                                        ev.isCtrlPressed ||
                                        ev.isMetaPressed ||
                                        ev.isAltPressed ||
                                        (!isTocMode && catBookRows.getOrNull(focusedIndex) == CatBookRow.TextSearch)
                                ) -> {
                                false
                            }

                            // In a book, Tab on another book or a category adds it (no TOC entry to open)
                            ev.key == Key.Tab &&
                                ev.type == KeyEventType.KeyUp &&
                                isTocMode &&
                                focusedIndex in tocAddStart until totalTocRows -> {
                                runCatBookRow(tocAddRows[focusedIndex - tocAddStart], open = false)
                                true
                            }

                            ev.key == Key.Tab && ev.type == KeyEventType.KeyUp -> {
                                val handled =
                                    when {
                                        isTocMode && focusedIndex in 0 until totalToc -> {
                                            handlePickToc(visibleTocSuggestions[focusedIndex].first)
                                            true
                                        }

                                        !isTocMode && focusedIndex in 0 until totalCatBook -> {
                                            pickCatBookRow(focusedIndex, open = false)
                                            true
                                        }

                                        else -> false
                                    }
                                if (handled && submitOnEnterInReference && isTocMode) {
                                    submitAfterFrame(scope)
                                }
                                true
                            }

                            else -> false
                        }
                    }.focusRequester(effectiveFocusRequester)
                    .onFocusChanged { if (it.isFocused) openRequests++ }
                    // A click in the field (to move the caret) counts as outside the popup: it reopens it
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            openRequests++
                        }
                    },
            enabled = enabled,
            placeholder = {
                if (placeholderText != null) {
                    Text(
                        placeholderText,
                        style = TextStyle(fontSize = 13.sp, color = Color(0xFF9AA0A6)),
                        maxLines = 1,
                    )
                } else {
                    val windowInfo = LocalWindowInfo.current
                    val typewriterStyle = remember { TextStyle(fontSize = 13.sp, color = Color(0xFF9AA0A6)) }
                    key(selectedBook?.id) {
                        TypewriterPlaceholder(
                            hints = hints,
                            textStyle = typewriterStyle,
                            typingDelayMs = 120L,
                            deletingDelayMs = 55L,
                            holdDelayMs = 1600L,
                            preTypePauseMs = 500L,
                            postDeletePauseMs = 450L,
                            punctuationExtraDelayMs = 180L,
                            enabled = !isUserTyping && windowInfo.isWindowFocused,
                        )
                    }
                }
            },
            // Clears the typed text, keeping the picked book
            trailingIcon = {
                // Pardes: the caller's own after the clear button, in a row with it (request 54 of stage 3)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (state.text.isNotEmpty()) {
                        Icon(
                            AllIconsKeys.Actions.Close,
                            stringResource(Res.string.search_clear),
                            Modifier
                                .clickable {
                                    state.clearText()
                                    effectiveFocusRequester.requestFocus()
                                }.pointerHoverIcon(PointerIcon.Hand),
                        )
                    }
                    trailing?.invoke()
                }
            },
            leadingIcon = {
                Row(
                    // The gap between the icon (or chip) and the text
                    modifier = Modifier.padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A sign that it's a search field, not a button: Enter and the rows search
                    Icon(
                        key = AllIconsKeys.Actions.Find,
                        contentDescription = stringResource(Res.string.search_icon_description),
                        modifier = Modifier.size(16.dp),
                    )
                    if (selectedBook != null && onClearBook != null) {
                        SelectedBookChip(
                            title = selectedBook.title,
                            onClear = {
                                onClearBook()
                                effectiveFocusRequester.requestFocus()
                            },
                        )
                    } else if (selectedAuthor != null) {
                        SelectedBookChip(
                            title = AuthorNames.display(selectedAuthor),
                            onClear = {
                                onClearAuthor()
                                effectiveFocusRequester.requestFocus()
                            },
                        )
                    } else {
                        // Pardes: the chips share a part of the bar, the first of them shown and the others counted
                        ScopeChips(
                            scopeChips,
                            with(LocalDensity.current) { ((anchor?.size?.width ?: 0) * SCOPE_CHIPS_SHARE).toDp() },
                            onRemove = onRemoveScope,
                            onFocusBar = { effectiveFocusRequester.requestFocus() },
                        )
                    }
                }
            },
            textStyle = TextStyle(fontSize = 13.sp),
        )

        // Overlay suggestions anchored under the TextField
        val a = anchor
        val showOverlay =
            isTabSelected &&
                openRequests > 0 &&
                popupVisible &&
                a != null &&
                (
                    showTocSuggestions ||
                        showBookStageSuggestions ||
                        showBookEmptyState ||
                        showTocEmptyState ||
                        showBookLoading ||
                        showTocLoading
                )
        if (showOverlay) {
            val provider =
                remember(a) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize,
                        ): IntOffset {
                            // Base position under the TextField using measured bounds (already in window coords)
                            val padding = 8
                            var x = anchorBounds.left
                            var y = anchorBounds.bottom + padding
                            // Clamp horizontally inside window
                            if (x + popupContentSize.width > windowSize.width) {
                                x = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                            }
                            // Clamp vertically inside window (prefer below, otherwise above)
                            if (y + popupContentSize.height > windowSize.height) {
                                val aboveY = a.windowOffset.y - popupContentSize.height - 4
                                y = aboveY.coerceAtLeast(0)
                            }
                            return IntOffset(x, y)
                        }
                    }
                }
            Popup(
                popupPositionProvider = provider,
                // A click outside closes it, as any menu; the field's focus brings it back
                properties = PopupProperties(focusable = false, dismissOnClickOutside = true),
                onDismissRequest = { popupVisible = false },
            ) {
                val widthDp = with(LocalDensity.current) { a.size.width.toDp() }
                Box(Modifier.width(widthDp)) {
                    if (isTocMode && (showTocSuggestions || showTocEmptyState || showTocLoading)) {
                        TocSuggestionsPanel(
                            suggestions = visibleTocSuggestions,
                            onPickToc = ::openToc,
                            addRows = tocAddRows,
                            onAddRow = { row, open -> runCatBookRow(row, open) },
                            textSearchLabel = if (textRow) textSearchLabel(state.text.toString().trim(), textSearchInBook) else null,
                            textSearchQuery = state.text.toString().trim(),
                            onTextSearch = { handleTextSearch() },
                            focusedIndex = focusedIndex,
                            emptyMessage = if (showTocEmptyState) stringResource(Res.string.autocomplete_no_results) else null,
                            isLoading = showTocLoading,
                            loadingMessage = stringResource(Res.string.autocomplete_loading),
                            marking = marking,
                            onMark = { focusedIndex = it },
                        )
                    } else if (!isTocMode && (showBookStageSuggestions || showBookEmptyState || showBookLoading)) {
                        SuggestionsPanel(
                            rows = catBookRows,
                            onRow = { row, open -> runCatBookRow(row, open) },
                            adding = scopeChips.isNotEmpty(),
                            // An author's or category's books are all searched: no base books to choose
                            onTextSearchAll =
                                if (textSearchInAuthor == null && textSearchInScope == null) {
                                    { handleTextSearch(extended = true) }
                                } else {
                                    null
                                },
                            textSearchLabel =
                                if (textSearchEnabled &&
                                    state.text.isNotBlank()
                                ) {
                                    textSearchLabel(
                                        state.text.toString().trim(),
                                        null,
                                        textSearchInAuthor,
                                        textSearchInScope,
                                        textSearchInScopeBaseBooks,
                                    )
                                } else {
                                    null
                                },
                            textSearchQuery = state.text.toString().trim(),
                            focusedIndex = focusedIndex,
                            emptyMessage = if (showBookEmptyState) stringResource(Res.string.autocomplete_no_results) else null,
                            isLoading = showBookLoading,
                            loadingMessage = stringResource(Res.string.autocomplete_loading),
                            marking = marking,
                            onMark = { focusedIndex = it },
                        )
                    }
                }
            }
        }
    }
}

/** One thing a suggestion row does: its keys (`↵`, `Tab`) and what they do. Pardes: internal, as [SuggestionRow]. */
@Immutable
internal class RowAction(
    val keys: String,
    val label: String,
    val onClick: () -> Unit,
)

private const val KEY_ENTER = "↵"
private const val KEY_TAB = "Tab"
private const val KEY_CTRL_ENTER = "Ctrl+↵"

/** A row action as a quiet button: its label, then its key in grey; a neutral tint, darker on hover. */
@Composable
private fun RowActionChip(action: RowAction) {
    val shape = RoundedCornerShape(6.dp)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val ink = JewelTheme.globalColors.text.normal
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .clip(shape)
                .background(ink.copy(alpha = if (hovered) 0.14f else 0.07f))
                .hoverable(hover)
                .clickable(onClick = action.onClick)
                .pointerHoverIcon(PointerIcon.Hand)
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(action.label, fontSize = 11.sp, color = ink, maxLines = 1, softWrap = false)
        Text(
            action.keys,
            fontSize = 10.sp,
            color = JewelTheme.globalColors.text.info,
            maxLines = 1,
            softWrap = false,
            // Keys read left to right (Ctrl+↵), whatever the layout
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
        )
    }
}

@Composable
private fun SelectedBookChip(
    title: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(JewelTheme.globalColors.panelBackground)
                .border(1.dp, JewelTheme.globalColors.borders.disabled, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .pointerHoverIcon(PointerIcon.Hand),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            color = JewelTheme.globalColors.text.normal,
            // Pardes: a chip squeezed beside others cuts its name, not its close icon
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            key = AllIconsKeys.Windows.Close,
            contentDescription = stringResource(Res.string.remove_selected_book),
            modifier = Modifier.size(12.dp).clickable(onClick = onClear).pointerHoverIcon(PointerIcon.Hand),
            tint = JewelTheme.globalColors.text.disabled,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Preview
@Composable
private fun HomeViewPreview() {
    PreviewContainer {
        // Minimal stub state for preview; SearchHomeViewModel is not used here.
        val stubSearchUi = SearchHomeUiState()
        val stubCallbacks =
            HomeSearchCallbacks(
                onReferenceQueryChanged = {},
                onTocQueryChanged = {},
                onGlobalExtendedChange = {},
                onSubmitTextSearch = {},
                onOpenReference = {},
                onPickBook = {},
                onPickToc = {},
            )
        HomeView(
            onEvent = {},
            searchUi = stubSearchUi,
            searchCallbacks = stubCallbacks,
            homeUserLocation = HomeUserLocation.preview,
            modifier = Modifier,
        )
    }
}

/** [resource] decoded on the IO dispatcher, once for the app: null until then. */
@Composable
private fun rememberDecodedImage(resource: DrawableResource): ImageBitmap? {
    val environment = rememberResourceEnvironment()
    return produceState(decodedImages[resource], resource, environment) {
        value = decodedImages[resource]
            ?: withContext(Dispatchers.IO) { getDrawableResourceBytes(environment, resource).decodeToImageBitmap() }
                .also { decodedImages[resource] = it }
    }.value
}

private val decodedImages = ConcurrentHashMap<DrawableResource, ImageBitmap>()

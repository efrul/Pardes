package io.github.kdroidfilter.seforimapp.android.data

import io.github.kdroidfilter.seforimapp.features.search.domain.SearchMode
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafCommentators
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.BookDafStyle
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafSelectionMarks
import android.content.Context
import android.content.SharedPreferences
import io.github.kdroidfilter.seforimapp.android.appwidget.ZayitWidgets
import io.github.kdroidfilter.seforimapp.android.ui.theme.AccentColor
import io.github.kdroidfilter.seforimapp.android.ui.theme.ThemeMode
import io.github.kdroidfilter.seforimapp.android.ui.theme.FontChoice
import io.github.kdroidfilter.seforimapp.android.ui.theme.ZayitFont
import io.github.kdroidfilter.seforimapp.android.ui.theme.fontChoiceOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Communities of the desktop profile ("עדה"), stored by code like AppSettings.setUserCommunityCode. */
enum class Community(val label: String) {
    SEPHARADE("עדות המזרח"),
    ASHKENAZE("אשכנזי"),
    SEFARD("ספרד"),
    ;

    companion object {
        /** Accepts the stored code or, for values written by older builds, the Hebrew label. */
        fun fromStored(value: String?): Community? = entries.firstOrNull { it.name == value || it.label == value }
    }
}

/**
 * User preferences, mirroring desktop 0.6.10's `core/settings/AppSettings.kt`: the same keys, stored values
 * (enum names, font codes, worldPlaces names) and defaults, so a desktop backup restores here and the other way
 * round ([exportPortablePreferences] / [importPortablePreferences]). Values written by older Android builds under
 * other keys are moved once ([migrate]).
 *
 * A restore staged from Settings → ניהול נתונים is applied first, before anything is read: desktop's
 * PendingUserDataRestore runs at launch before the preferences and the user database are opened, and this object is
 * the first thing [io.github.kdroidfilter.seforimapp.android.ZayitApplication] creates.
 */
class AppPrefs(context: Context) {
    init {
        PendingUserDataRestore.runOnce(context)
    }

    private val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also { migrate(context, it) }

    // The launcher widgets show the place, its luach, the colours and the limudim picked on the Home: redrawn when one
    // changes, whoever wrote it (Settings, the Home's options, a restored backup, a reset). Held here: SharedPreferences
    // keeps its listeners weakly.
    private val appContext = context.applicationContext
    private val widgetsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == null || key in WIDGET_KEYS) ZayitWidgets.refreshSoon(appContext) }

    init {
        sp.registerOnSharedPreferenceChangeListener(widgetsListener)
    }

    private val _themeMode = MutableStateFlow(enumOr(sp.getString(KEY_THEME, null), ThemeMode.System))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(accentOf(sp.getString(KEY_ACCENT, null)))
    val accent: StateFlow<AccentColor> = _accent.asStateFlow()

    private val _textSize = MutableStateFlow(sp.getFloat(KEY_TEXT_SIZE, DEFAULT_TEXT_SIZE))
    val textSize: StateFlow<Float> = _textSize.asStateFlow()

    /** Android only: desktop keeps the nikud per category in the user database (CategoryDisplaySettingsStore). */
    private val _showNikud = MutableStateFlow(sp.getBoolean(KEY_NIKUD, true))
    val showNikud: StateFlow<Boolean> = _showNikud.asStateFlow()

    private val _showWallpaper = MutableStateFlow(sp.getBoolean(KEY_WALLPAPER, true))
    val showWallpaper: StateFlow<Boolean> = _showWallpaper.asStateFlow()

    /** Pardes desktop's FindResultsSettings: the find's results in a pane beside the text, for every tab (request 55). */
    private val _findResultsShown = MutableStateFlow(sp.getBoolean(KEY_FIND_RESULTS, false))
    val findResultsShown: StateFlow<Boolean> = _findResultsShown.asStateFlow()

    /**
     * Pardes desktop's SearchPanelsSettings.area: the area beside a search's results (what the query names and the
     * sources its results link to) shown when there is something in it, for every search tab (d94c632a).
     */
    private val _searchAreaShown = MutableStateFlow(sp.getBoolean(KEY_SEARCH_AREA, true))
    val searchAreaShown: StateFlow<Boolean> = _searchAreaShown.asStateFlow()

    /**
     * Pardes desktop's PageColorSettings.original: pages drawn as images (a PDF book's) keep their own colours in the dark
     * theme, rather than its text on its panel; in every tab.
     */
    private val _pageColorsOriginal = MutableStateFlow(sp.getBoolean(KEY_PAGE_COLORS_ORIGINAL, false))
    val pageColorsOriginal: StateFlow<Boolean> = _pageColorsOriginal.asStateFlow()

    /**
     * Pardes desktop's AppSettings.dafMarksFlow: the daf's marks shown (DafMarksButton), the lines its alignment is not
     * sure of lighter and the lines the reader's review named tinted; in every tab. How this device shows its pages: not
     * in a backup, as on desktop.
     */
    private val _dafMarksShown = MutableStateFlow(sp.getBoolean(KEY_DAF_MARKS, false))
    val dafMarksShown: StateFlow<Boolean> = _dafMarksShown.asStateFlow()

    /**
     * Pardes desktop's DafScanSettings: the folder of scanned tractates the user picked (Settings › צורת הדף; a document
     * tree here), and the page (from 0) of a file of it where a tractate's daf ב. is, by `file|tractate`. This device's
     * files: not in a backup, as on desktop.
     */
    private val _dafScansFolder = MutableStateFlow(sp.getString(KEY_DAF_SCANS_FOLDER, null))
    val dafScansFolder: StateFlow<String?> = _dafScansFolder.asStateFlow()
    private val _dafScanFirstPages = MutableStateFlow(firstPagesOf(sp.getString(KEY_DAF_SCANS_FIRST_PAGES, null)))
    val dafScanFirstPages: StateFlow<Map<String, Int>> = _dafScanFirstPages.asStateFlow()

    /** Pardes desktop's SefariaSettings.topicsPane: the line's topics, from Sefaria, in a pane beside the text, for every tab. */
    private val _topicsPaneShown = MutableStateFlow(sp.getBoolean(KEY_TOPICS_PANE, false))
    val topicsPaneShown: StateFlow<Boolean> = _topicsPaneShown.asStateFlow()

    /** Pardes desktop's HomeLogoSettings: the Home's big name above its search bar (request 67 of its stage 3). */
    private val _showHomeLogo = MutableStateFlow(sp.getBoolean(KEY_HOME_LOGO, true))
    val showHomeLogo: StateFlow<Boolean> = _showHomeLogo.asStateFlow()

    private val _closeTreeOnOpen = MutableStateFlow(sp.getBoolean(KEY_CLOSE_TREE, false))
    val closeTreeOnOpen: StateFlow<Boolean> = _closeTreeOnOpen.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(sp.getBoolean(KEY_SCREEN_ON, true))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    /** "שמור מצב בין הפעלות": restore open tabs and reading positions on the next launch. */
    private val _persistSession = MutableStateFlow(sp.getBoolean(KEY_PERSIST_SESSION, true))
    val persistSession: StateFlow<Boolean> = _persistSession.asStateFlow()

    /** "מצב קומפקטי לסרגל הצדדי": smaller rail icons without captions (tablet rails). */
    private val _compactRails = MutableStateFlow(sp.getBoolean(KEY_COMPACT_RAILS, false))
    val compactRails: StateFlow<Boolean> = _compactRails.asStateFlow()

    /** Android only: look for a newer Pardes at every start (update/AppUpdater). Desktop always checks. */
    private val _appUpdateCheck = MutableStateFlow(sp.getBoolean(KEY_APP_UPDATE_CHECK, true))
    val appUpdateCheck: StateFlow<Boolean> = _appUpdateCheck.asStateFlow()

    private val _searchListSplit = MutableStateFlow(sp.getFloat(KEY_SEARCH_LIST_SPLIT, DEFAULT_SEARCH_LIST_SPLIT))

    /** The share of a search tab's width its results list takes beside the selected passage (desktop 0.6.12). */
    val searchListSplit: StateFlow<Float> = _searchListSplit.asStateFlow()

    /**
     * The mode the home page's toggle chose for the next search (Pardes desktop's SearchModeSettings.last, under its key),
     * which that search takes once; null until one is chosen.
     */
    private val _searchModeLast = MutableStateFlow(sp.getString(KEY_SEARCH_MODE_LAST, null)?.let { name -> SearchMode.entries.firstOrNull { it.name == name } })
    val searchModeLast: StateFlow<SearchMode?> = _searchModeLast.asStateFlow()

    /** Desktop isSemanticPackPromptEnabled: whether a start without the semantic search in use opens the settings on it. */
    private val _semanticPackPrompt = MutableStateFlow(sp.getBoolean(KEY_SEMANTIC_PACK_PROMPT, true))
    val semanticPackPrompt: StateFlow<Boolean> = _semanticPackPrompt.asStateFlow()

    /**
     * Pardes desktop's start offers (StartOffers), under its keys: the newest semantic pack and release of layouts a start
     * offered, each offered once; whether a start offers Sefaria's data while it is missing, and its newest pack offered.
     */
    val offeredSemanticPack: Int get() = sp.getInt(KEY_OFFERED_SEMANTIC_PACK, 0)
    val offeredDafRelease: Int get() = sp.getInt(KEY_OFFERED_DAF_RELEASE, 0)
    val offeredSefariaPack: Int get() = sp.getInt(KEY_SEFARIA_PACK_OFFERED, 0)
    private val _sefariaPackPrompt = MutableStateFlow(sp.getBoolean(KEY_SEFARIA_PACK_PROMPT, true))
    val sefariaPackPrompt: StateFlow<Boolean> = _sefariaPackPrompt.asStateFlow()

    /** "מספר מרבי של מפרשים בעמוד": 0 = automatic, otherwise 1..[MAX_COMMENTATORS_PER_PAGE]. */
    private val _maxCommentatorsPerPage = MutableStateFlow(sp.getInt(KEY_MAX_COMMENTATORS, 0).coerceIn(0, MAX_COMMENTATORS_PER_PAGE))
    val maxCommentatorsPerPage: StateFlow<Int> = _maxCommentatorsPerPage.asStateFlow()

    private val _bookFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_BOOK, null), ZayitFont.DefaultBook))
    val bookFont: StateFlow<FontChoice> = _bookFont.asStateFlow()

    private val _commentaryFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_COMMENTARY, null), ZayitFont.DefaultCommentary))
    val commentaryFont: StateFlow<FontChoice> = _commentaryFont.asStateFlow()

    private val _targumFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_TARGUM, null), ZayitFont.DefaultTargum))
    val targumFont: StateFlow<FontChoice> = _targumFont.asStateFlow()

    private val _sourceFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_SOURCE, null), ZayitFont.DefaultSource))
    val sourceFont: StateFlow<FontChoice> = _sourceFont.asStateFlow()

    /** Pardes desktop's daf fonts (Settings › גופנים): the Gemara's and Rashi's and Tosafot's on the daf's page. */
    private val _dafGemaraFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_DAF_GEMARA, null), ZayitFont.FrankRuehlClm))
    val dafGemaraFont: StateFlow<FontChoice> = _dafGemaraFont.asStateFlow()

    private val _dafCommentaryFont = MutableStateFlow(fontChoiceOf(sp.getString(KEY_FONT_DAF_COMMENTARY, null), ZayitFont.NotoRashiHebrew))
    val dafCommentaryFont: StateFlow<FontChoice> = _dafCommentaryFont.asStateFlow()

    /**
     * Pardes desktop's daf zoom (AppSettings.dafZoom): a size, 1 a row of pages 1000 dp wide (PageFit.kt), and whether it
     * was set wider than the view ([dafZoomWide]); never set, the pages shown first fit their view's width.
     */
    private val _dafZoom = MutableStateFlow(sp.getFloat(KEY_DAF_ZOOM, DEFAULT_DAF_ZOOM).coerceIn(MIN_DAF_ZOOM, MAX_DAF_ZOOM))
    val dafZoom: StateFlow<Float> = _dafZoom.asStateFlow()

    private val _dafZoomWide = MutableStateFlow(sp.getBoolean(KEY_DAF_ZOOM_WIDE, false))
    val dafZoomWide: StateFlow<Boolean> = _dafZoomWide.asStateFlow()

    /** Pardes desktop's pageSpreads: the daf's amudim two side by side, as a Gemara open. */
    private val _pageSpreads = MutableStateFlow(sp.getBoolean(KEY_PAGE_SPREADS, false))
    val pageSpreads: StateFlow<Boolean> = _pageSpreads.asStateFlow()

    /** Pardes desktop's feedback mode (Settings › משוב): the grade buttons under the search results. */
    private val _searchFeedback = MutableStateFlow(sp.getBoolean(KEY_SEARCH_FEEDBACK, false))
    val searchFeedback: StateFlow<Boolean> = _searchFeedback.asStateFlow()

    /** Pardes desktop's feedback sent by itself, once the user agreed. */
    private val _feedbackAutoSend = MutableStateFlow(sp.getBoolean(KEY_FEEDBACK_AUTO_SEND, false))
    val feedbackAutoSend: StateFlow<Boolean> = _feedbackAutoSend.asStateFlow()

    /** Pardes desktop's DafSelectionSettings.marks: how the daf marks the selection and the comments on it. */
    private val _dafSelectionMarks = MutableStateFlow(dafSelectionMarksOf(sp.getString(KEY_DAF_SELECTION_MARKS, null)))
    val dafSelectionMarks: StateFlow<DafSelectionMarks> = _dafSelectionMarks.asStateFlow()

    /**
     * Pardes desktop's book daf (BookDafSettings, under its keys book_daf.*; not in a backup, as on desktop): whether a book
     * that is no tractate is offered pages of its own, an experiment off until turned on; every book's style and a book's
     * own; a book's commentators on its pages; whether the pages follow the view's width; and whether the list of a
     * book's commentators is open beside its pages.
     */
    private val _bookDafEnabled = MutableStateFlow(sp.getBoolean(KEY_BOOK_DAF_ENABLED, false))
    val bookDafEnabled: StateFlow<Boolean> = _bookDafEnabled.asStateFlow()
    private val _bookDafStyle =
        MutableStateFlow(jsonOf(sp.getString(KEY_BOOK_DAF_STYLE, null), BookDafStyle.serializer()) ?: BookDafStyle())
    val bookDafStyle: StateFlow<BookDafStyle> = _bookDafStyle.asStateFlow()
    private val _bookDafBooks = MutableStateFlow(jsonOf(sp.getString(KEY_BOOK_DAF_BOOKS, null), BOOK_DAF_BOOKS).orEmpty())
    val bookDafBooks: StateFlow<Map<Long, BookDafStyle>> = _bookDafBooks.asStateFlow()
    private val _bookDafCommentators =
        MutableStateFlow(jsonOf(sp.getString(KEY_BOOK_DAF_COMMENTATORS, null), BOOK_DAF_COMMENTATORS).orEmpty())
    val bookDafCommentators: StateFlow<Map<Long, BookDafCommentators>> = _bookDafCommentators.asStateFlow()
    private val _bookDafWide = MutableStateFlow(sp.getBoolean(KEY_BOOK_DAF_WIDE, false))
    val bookDafWide: StateFlow<Boolean> = _bookDafWide.asStateFlow()
    private val _bookDafChooser = MutableStateFlow(sp.getBoolean(KEY_BOOK_DAF_CHOOSER, false))
    val bookDafChooser: StateFlow<Boolean> = _bookDafChooser.asStateFlow()

    private val _onboardingFinished = MutableStateFlow(sp.getBoolean(KEY_ONBOARDING, false))
    val onboardingFinished: StateFlow<Boolean> = _onboardingFinished.asStateFlow()

    /** The region as stored (desktop getRegionCountry / getRegionCity: null when unset). */
    val savedCountry: String? get() = sp.getString(KEY_COUNTRY, null)?.takeIf { it.isNotBlank() }
    val savedCity: String? get() = sp.getString(KEY_CITY, null)?.takeIf { it.isNotBlank() }

    // Unset (empty) as on desktop: the zmanim then use desktop's DEFAULT_PLACE, Jerusalem, with no city name.
    private val _country = MutableStateFlow(savedCountry.orEmpty())
    val countryFlow: StateFlow<String> = _country.asStateFlow()

    private val _city = MutableStateFlow(savedCity.orEmpty())

    /** Observable city (the zmanim cards should collect this to follow changes made in Settings). */
    val cityFlow: StateFlow<String> = _city.asStateFlow()

    private val _userCity = MutableStateFlow(userCity(_country.value, _city.value))

    /** Where the zmanim are computed for (desktop HomeUserLocation), following region changes. */
    val userCityFlow: StateFlow<City> = _userCity.asStateFlow()

    private val _community = MutableStateFlow(sp.getString(KEY_COMMUNITY, null).orEmpty())

    /** The stored community code ("SEPHARADE"…, blank when unset), observable. */
    val communityFlow: StateFlow<String> = _community.asStateFlow()

    private val _zmanimOpinion = MutableStateFlow(zmanimOpinionFor(_community.value))

    /** The luach the zmanim follow, from the community (desktop HomeWidgetsState.zmanimOpinion). */
    val zmanimOpinion: StateFlow<ZmanimOpinion> = _zmanimOpinion.asStateFlow()

    private val _siddurNusach = MutableStateFlow(sp.getString(KEY_SIDDUR_NUSACH, null)?.takeIf { it.isNotBlank() })

    /**
     * Desktop siddur_nusach: the nusach code picked in the siddur ("ASHKENAZ", "SEFARD", "EDOT_HAMIZRACH"), or null
     * to follow the community ([siddurNusachFor]).
     */
    val siddurNusach: StateFlow<String?> = _siddurNusach.asStateFlow()

    private val _siddurMinyan = MutableStateFlow(sp.getBoolean(KEY_SIDDUR_MINYAN, true))
    val siddurMinyan: StateFlow<Boolean> = _siddurMinyan.asStateFlow()

    private val _siddurBeitAvel = MutableStateFlow(sp.getBoolean(KEY_SIDDUR_BEIT_AVEL, false))
    val siddurBeitAvel: StateFlow<Boolean> = _siddurBeitAvel.asStateFlow()

    // Desktop siddur_israeli_prayer_custom: the custom of the State of Israel's days in Iyar (an IsraeliPrayerCustom's
    // name), which the open siddur asks on those days
    private val _siddurIsraeliPrayerCustom = MutableStateFlow(sp.getString(KEY_SIDDUR_ISRAELI_PRAYER_CUSTOM, "").orEmpty())
    val siddurIsraeliPrayerCustom: StateFlow<String> = _siddurIsraeliPrayerCustom.asStateFlow()

    // Desktop open_siddur: the open smart siddur is experimental, shown once turned on (Settings › כללי); until then the
    // tools' siddur is the library's (SiddurTool)
    private val _openSiddur = MutableStateFlow(sp.getBoolean(KEY_OPEN_SIDDUR, false))
    val openSiddur: StateFlow<Boolean> = _openSiddur.asStateFlow()

    var firstName: String
        get() = sp.getString(KEY_FIRST_NAME, "").orEmpty()
        set(v) = sp.edit().putString(KEY_FIRST_NAME, v.takeIf { it.isNotBlank() }.orEmpty()).apply()
    var lastName: String
        get() = sp.getString(KEY_LAST_NAME, "").orEmpty()
        set(v) = sp.edit().putString(KEY_LAST_NAME, v.takeIf { it.isNotBlank() }.orEmpty()).apply()
    var community: String
        get() = _community.value
        set(v) {
            sp.edit().putString(KEY_COMMUNITY, v).apply()
            _community.value = v
            _zmanimOpinion.value = zmanimOpinionFor(v)
        }
    var country: String
        get() = _country.value
        set(v) {
            _country.value = v
            sp.edit().putString(KEY_COUNTRY, v).apply()
            _userCity.value = userCity(_country.value, _city.value)
        }
    var city: String
        get() = _city.value
        set(v) {
            _city.value = v
            sp.edit().putString(KEY_CITY, v).apply()
            _userCity.value = userCity(_country.value, _city.value)
        }

    fun setRegion(country: String, city: String) {
        this.country = country
        this.city = city
    }

    /** The book's commentators (desktop CommentatorSelection), null when none were ever chosen: its defaults then. */
    fun commentatorSelection(bookId: Long): CommentatorSelection? {
        val remembered = idsOf(sp.getString("$KEY_COMMENTATORS$bookId", null)) ?: return null
        return CommentatorSelection(
            remembered = remembered,
            all = sp.getBoolean("$KEY_ALL_COMMENTATORS$bookId", false),
            // A copy: the preferences' own set must not be kept
            groups = sp.getStringSet("$KEY_COMMENTATOR_GROUPS$bookId", null)?.toSet().orEmpty(),
            hiddenGroups = sp.getStringSet("$KEY_HIDDEN_COMMENTATOR_GROUPS$bookId", null)?.toSet().orEmpty(),
            excluded = idsOf(sp.getString("$KEY_EXCLUDED_COMMENTATORS$bookId", null)).orEmpty(),
        )
    }

    fun setCommentatorSelection(bookId: Long, selection: CommentatorSelection) {
        val editor = sp.edit().putString("$KEY_COMMENTATORS$bookId", selection.remembered.joinToString(","))
        if (selection.all) editor.putBoolean("$KEY_ALL_COMMENTATORS$bookId", true) else editor.remove("$KEY_ALL_COMMENTATORS$bookId")
        fun putOrRemove(key: String, value: Set<String>) {
            if (value.isEmpty()) editor.remove(key) else editor.putStringSet(key, value)
        }
        putOrRemove("$KEY_COMMENTATOR_GROUPS$bookId", selection.groups)
        putOrRemove("$KEY_HIDDEN_COMMENTATOR_GROUPS$bookId", selection.hiddenGroups)
        if (selection.excluded.isEmpty()) {
            editor.remove("$KEY_EXCLUDED_COMMENTATORS$bookId")
        } else {
            editor.putString("$KEY_EXCLUDED_COMMENTATORS$bookId", selection.excluded.joinToString(","))
        }
        editor.apply()
    }

    private fun idsOf(stored: String?): Set<Long>? = stored?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        sp.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun setAccent(color: AccentColor) {
        _accent.value = color
        sp.edit().putString(KEY_ACCENT, accentCode(color)).apply()
    }

    fun setTextSize(size: Float) {
        val clamped = size.coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE)
        _textSize.value = clamped
        sp.edit().putFloat(KEY_TEXT_SIZE, clamped).apply()
    }

    fun setShowNikud(show: Boolean) {
        _showNikud.value = show
        sp.edit().putBoolean(KEY_NIKUD, show).apply()
    }

    fun setShowWallpaper(show: Boolean) {
        _showWallpaper.value = show
        sp.edit().putBoolean(KEY_WALLPAPER, show).apply()
    }

    fun setFindResultsShown(shown: Boolean) {
        _findResultsShown.value = shown
        sp.edit().putBoolean(KEY_FIND_RESULTS, shown).apply()
    }

    fun setSearchAreaShown(shown: Boolean) {
        _searchAreaShown.value = shown
        sp.edit().putBoolean(KEY_SEARCH_AREA, shown).apply()
    }

    fun setPageColorsOriginal(original: Boolean) {
        _pageColorsOriginal.value = original
        sp.edit().putBoolean(KEY_PAGE_COLORS_ORIGINAL, original).apply()
    }

    fun setDafMarksShown(shown: Boolean) {
        _dafMarksShown.value = shown
        sp.edit().putBoolean(KEY_DAF_MARKS, shown).apply()
    }

    fun setDafScansFolder(folder: String?) {
        _dafScansFolder.value = folder
        sp.edit().putString(KEY_DAF_SCANS_FOLDER, folder).apply()
    }

    fun setDafScanFirstPages(pages: Map<String, Int>) {
        _dafScanFirstPages.value = pages
        sp.edit().putString(KEY_DAF_SCANS_FIRST_PAGES, json.encodeToString(FIRST_PAGES, pages)).apply()
    }

    fun setTopicsPaneShown(shown: Boolean) {
        _topicsPaneShown.value = shown
        sp.edit().putBoolean(KEY_TOPICS_PANE, shown).apply()
    }

    fun setShowHomeLogo(show: Boolean) {
        _showHomeLogo.value = show
        sp.edit().putBoolean(KEY_HOME_LOGO, show).apply()
    }

    fun setCloseTreeOnOpen(close: Boolean) {
        _closeTreeOnOpen.value = close
        sp.edit().putBoolean(KEY_CLOSE_TREE, close).apply()
    }

    fun setKeepScreenOn(on: Boolean) {
        _keepScreenOn.value = on
        sp.edit().putBoolean(KEY_SCREEN_ON, on).apply()
    }

    /** Desktop setPersistSessionEnabled: turning it off also drops the saved session (desktop's chunked keys). */
    fun setPersistSession(persist: Boolean) {
        _persistSession.value = persist
        val e = sp.edit().putBoolean(KEY_PERSIST_SESSION, persist)
        if (!persist) sp.all.keys.filter { it == KEY_SAVED_SESSION || it.startsWith(KEY_SAVED_SESSION_PREFIX) }.forEach(e::remove)
        e.apply()
    }

    fun setCompactRails(compact: Boolean) {
        _compactRails.value = compact
        sp.edit().putBoolean(KEY_COMPACT_RAILS, compact).apply()
    }

    fun setSearchModeLast(mode: SearchMode?) {
        _searchModeLast.value = mode
        sp.edit().apply { if (mode == null) remove(KEY_SEARCH_MODE_LAST) else putString(KEY_SEARCH_MODE_LAST, mode.name) }.apply()
    }

    fun setSearchListSplit(ratio: Float) {
        _searchListSplit.value = ratio
        sp.edit().putFloat(KEY_SEARCH_LIST_SPLIT, ratio).apply()
    }

    fun setAppUpdateCheck(on: Boolean) {
        _appUpdateCheck.value = on
        sp.edit().putBoolean(KEY_APP_UPDATE_CHECK, on).apply()
    }

    fun setSemanticPackPrompt(enabled: Boolean) {
        _semanticPackPrompt.value = enabled
        sp.edit().putBoolean(KEY_SEMANTIC_PACK_PROMPT, enabled).apply()
    }

    fun setOfferedSemanticPack(pack: Int) = sp.edit().putInt(KEY_OFFERED_SEMANTIC_PACK, pack).apply()

    fun setOfferedDafRelease(release: Int) = sp.edit().putInt(KEY_OFFERED_DAF_RELEASE, release).apply()

    fun setOfferedSefariaPack(pack: Int) = sp.edit().putInt(KEY_SEFARIA_PACK_OFFERED, pack).apply()

    fun setSefariaPackPrompt(enabled: Boolean) {
        _sefariaPackPrompt.value = enabled
        sp.edit().putBoolean(KEY_SEFARIA_PACK_PROMPT, enabled).apply()
    }

    fun setMaxCommentatorsPerPage(max: Int) {
        val v = max.coerceIn(0, MAX_COMMENTATORS_PER_PAGE)
        _maxCommentatorsPerPage.value = v
        sp.edit().putInt(KEY_MAX_COMMENTATORS, v).apply()
    }

    fun setBookFont(font: FontChoice) {
        _bookFont.value = font
        sp.edit().putString(KEY_FONT_BOOK, font.code).apply()
    }

    fun setCommentaryFont(font: FontChoice) {
        _commentaryFont.value = font
        sp.edit().putString(KEY_FONT_COMMENTARY, font.code).apply()
    }

    fun setTargumFont(font: FontChoice) {
        _targumFont.value = font
        sp.edit().putString(KEY_FONT_TARGUM, font.code).apply()
    }

    fun setSourceFont(font: FontChoice) {
        _sourceFont.value = font
        sp.edit().putString(KEY_FONT_SOURCE, font.code).apply()
    }

    fun setDafGemaraFont(font: FontChoice) {
        _dafGemaraFont.value = font
        sp.edit().putString(KEY_FONT_DAF_GEMARA, font.code).apply()
    }

    fun setDafCommentaryFont(font: FontChoice) {
        _dafCommentaryFont.value = font
        sp.edit().putString(KEY_FONT_DAF_COMMENTARY, font.code).apply()
    }

    // Never set: the pages shown first fit their view's width (desktop's hasDafZoom)
    fun hasDafZoom(): Boolean = sp.contains(KEY_DAF_ZOOM)

    /** The daf's zoom set to [zoom], within its ends, [wide] when it is wider than the pages' view (desktop setDafZoom). */
    fun setDafZoom(
        zoom: Float,
        wide: Boolean = false,
    ) {
        val value = zoom.coerceIn(MIN_DAF_ZOOM, MAX_DAF_ZOOM)
        _dafZoom.value = value
        _dafZoomWide.value = wide
        sp.edit().putFloat(KEY_DAF_ZOOM, value).putBoolean(KEY_DAF_ZOOM_WIDE, wide).apply()
    }

    // The text's size as the daf's own zoom last left it, before the size's limits: zoomed out and back, the text is as it was
    private var dafText: Pair<Float, Float>? = null

    /**
     * Pardes desktop's zoomDaf (105b4c5b): zooms the daf to [zoom] ([wide] as [setDafZoom]), as a pinch over it does, and
     * the text with it by the same ratio: the panes beside a daf (the commentaries, the references) are drawn in the
     * text's size, and the same gesture over the text zooms them too.
     */
    fun zoomDaf(
        zoom: Float,
        wide: Boolean = false,
    ) {
        val before = _dafZoom.value
        setDafZoom(zoom, wide)
        val after = _dafZoom.value
        if (after == before) return
        val kept = dafText?.takeIf { (at, size) -> at == before && size.coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE) == _textSize.value }
        val text = (kept?.second ?: _textSize.value) * after / before
        dafText = after to text
        setTextSize(text)
    }

    fun setPageSpreads(spreads: Boolean) {
        _pageSpreads.value = spreads
        sp.edit().putBoolean(KEY_PAGE_SPREADS, spreads).apply()
    }

    fun setSearchFeedback(enabled: Boolean) {
        _searchFeedback.value = enabled
        sp.edit().putBoolean(KEY_SEARCH_FEEDBACK, enabled).apply()
    }

    /** The feedback's sender: a random id the user can renew, made the first time it is asked for (desktop's). */
    fun getFeedbackSender(): String = sp.getString(KEY_FEEDBACK_SENDER, null)?.takeIf { it.isNotBlank() } ?: renewFeedbackSender()

    fun renewFeedbackSender(): String {
        val sender = java.util.UUID.randomUUID().toString()
        sp.edit().putString(KEY_FEEDBACK_SENDER, sender).apply()
        return sender
    }

    // Whether the user answered the question to send feedback by itself (FeedbackAutoSender), and agreed to
    fun isFeedbackAsked(): Boolean = sp.getBoolean(KEY_FEEDBACK_ASKED, false)

    fun setFeedbackAsked(asked: Boolean) = sp.edit().putBoolean(KEY_FEEDBACK_ASKED, asked).apply()

    fun isFeedbackAutoSend(): Boolean = _feedbackAutoSend.value

    fun setFeedbackAutoSend(enabled: Boolean) {
        _feedbackAutoSend.value = enabled
        sp.edit().putBoolean(KEY_FEEDBACK_AUTO_SEND, enabled).apply()
    }

    /** Whether the feedback's kind [kind] is sent (FeedbackSender's kinds), [default] until the user said. */
    fun isFeedbackKindSent(
        kind: String,
        default: Boolean,
    ): Boolean = sp.getBoolean(KEY_FEEDBACK_KIND_PREFIX + kind, default)

    fun setFeedbackKindSent(
        kind: String,
        sent: Boolean,
    ) = sp.edit().putBoolean(KEY_FEEDBACK_KIND_PREFIX + kind, sent).apply()

    /** Up to when the feedback's kind [kind] was sent, epoch millis, 0 for never. */
    fun getFeedbackSentAt(kind: String): Long = sp.getLong(KEY_FEEDBACK_SENT_PREFIX + kind, 0L)

    fun setFeedbackSentAt(
        kind: String,
        at: Long,
    ) = sp.edit().putLong(KEY_FEEDBACK_SENT_PREFIX + kind, at).apply()

    fun setDafSelectionMarks(marks: DafSelectionMarks) {
        _dafSelectionMarks.value = marks
        sp.edit().putString(KEY_DAF_SELECTION_MARKS, json.encodeToString(DafSelectionMarks.serializer(), marks)).apply()
    }

    fun setBookDafEnabled(on: Boolean) {
        _bookDafEnabled.value = on
        sp.edit().putBoolean(KEY_BOOK_DAF_ENABLED, on).apply()
    }

    fun setBookDafStyle(style: BookDafStyle) {
        _bookDafStyle.value = style
        sp.edit().putString(KEY_BOOK_DAF_STYLE, json.encodeToString(BookDafStyle.serializer(), style)).apply()
    }

    fun setBookDafBooks(books: Map<Long, BookDafStyle>) {
        _bookDafBooks.value = books
        sp.edit().putString(KEY_BOOK_DAF_BOOKS, json.encodeToString(BOOK_DAF_BOOKS, books)).apply()
    }

    /** [commentators] are the book [bookId]'s on its pages from now on (desktop's AppSettings.setBookDafCommentators). */
    fun setBookDafCommentators(
        bookId: Long,
        commentators: BookDafCommentators,
    ) {
        val all = _bookDafCommentators.value + (bookId to commentators)
        _bookDafCommentators.value = all
        sp.edit().putString(KEY_BOOK_DAF_COMMENTATORS, json.encodeToString(BOOK_DAF_COMMENTATORS, all)).apply()
    }

    fun setBookDafWide(on: Boolean) {
        _bookDafWide.value = on
        sp.edit().putBoolean(KEY_BOOK_DAF_WIDE, on).apply()
    }

    fun setBookDafChooser(on: Boolean) {
        _bookDafChooser.value = on
        sp.edit().putBoolean(KEY_BOOK_DAF_CHOOSER, on).apply()
    }

    /** "איפוס לברירת מחדל" on the fonts page (desktop FontsSettingsEvents.ResetToDefaults writes the default codes). */
    fun resetFonts() {
        setBookFont(ZayitFont.DefaultBook)
        setCommentaryFont(ZayitFont.DefaultCommentary)
        setTargumFont(ZayitFont.DefaultTargum)
        setSourceFont(ZayitFont.DefaultSource)
        setDafGemaraFont(ZayitFont.FrankRuehlClm)
        setDafCommentaryFont(ZayitFont.NotoRashiHebrew)
    }

    fun setSiddurNusach(code: String?) {
        _siddurNusach.value = code?.takeIf { it.isNotBlank() }
        sp.edit().putString(KEY_SIDDUR_NUSACH, code.orEmpty()).apply()
    }

    fun setSiddurMinyan(value: Boolean) {
        _siddurMinyan.value = value
        sp.edit().putBoolean(KEY_SIDDUR_MINYAN, value).apply()
    }

    fun setSiddurBeitAvel(value: Boolean) {
        _siddurBeitAvel.value = value
        sp.edit().putBoolean(KEY_SIDDUR_BEIT_AVEL, value).apply()
    }

    fun setSiddurIsraeliPrayerCustom(value: String) {
        _siddurIsraeliPrayerCustom.value = value
        sp.edit().putString(KEY_SIDDUR_ISRAELI_PRAYER_CUSTOM, value).apply()
    }

    fun setOpenSiddur(enabled: Boolean) {
        _openSiddur.value = enabled
        sp.edit().putBoolean(KEY_OPEN_SIDDUR, enabled).apply()
    }

    fun setOnboardingFinished(done: Boolean) {
        _onboardingFinished.value = done
        sp.edit().putBoolean(KEY_ONBOARDING, done).apply()
    }

    /** Desktop AppSettings.clearAll: every setting, the setup state included (written synchronously: the app restarts right after). */
    fun resetAll() {
        sp.edit().clear().commit()
        _themeMode.value = ThemeMode.System
        _accent.value = AccentColor.Gold
        _textSize.value = DEFAULT_TEXT_SIZE
        _showNikud.value = true
        _showWallpaper.value = true
        _showHomeLogo.value = true
        _findResultsShown.value = false
        _pageColorsOriginal.value = false
        _searchAreaShown.value = true
        _dafMarksShown.value = false
        _dafScansFolder.value = null
        _dafScanFirstPages.value = emptyMap()
        _topicsPaneShown.value = false
        _closeTreeOnOpen.value = false
        _keepScreenOn.value = true
        _persistSession.value = true
        _compactRails.value = false
        _appUpdateCheck.value = true
        _searchListSplit.value = DEFAULT_SEARCH_LIST_SPLIT
        _searchModeLast.value = null
        _semanticPackPrompt.value = true
        _sefariaPackPrompt.value = true
        _maxCommentatorsPerPage.value = 0
        _bookFont.value = ZayitFont.DefaultBook
        _commentaryFont.value = ZayitFont.DefaultCommentary
        _targumFont.value = ZayitFont.DefaultTargum
        _sourceFont.value = ZayitFont.DefaultSource
        _dafGemaraFont.value = ZayitFont.FrankRuehlClm
        _dafCommentaryFont.value = ZayitFont.NotoRashiHebrew
        _dafZoom.value = DEFAULT_DAF_ZOOM
        _dafZoomWide.value = false
        _pageSpreads.value = false
        _dafSelectionMarks.value = DafSelectionMarks()
        _bookDafEnabled.value = false
        _bookDafStyle.value = BookDafStyle()
        _bookDafBooks.value = emptyMap()
        _bookDafCommentators.value = emptyMap()
        _bookDafWide.value = false
        _bookDafChooser.value = false
        _searchFeedback.value = false
        _feedbackAutoSend.value = false
        _country.value = ""
        _city.value = ""
        _userCity.value = userCity(null, null)
        _community.value = ""
        _zmanimOpinion.value = zmanimOpinionFor(null)
        _siddurNusach.value = null
        _siddurMinyan.value = true
        _siddurBeitAvel.value = false
        _siddurIsraeliPrayerCustom.value = ""
        _openSiddur.value = false
        _onboardingFinished.value = false
    }

    /** Desktop AppSettings.exportPortablePreferences: the portable settings that are stored, as their string values. */
    fun exportPortablePreferences(): Map<String, String> = exportPortablePreferences(sp)

    /**
     * The Home's catalog row as last laid out, its width to its height in px, or null (Android only, not carried by a
     * backup): the first Home of a cold start at that width keeps that room until its dropdowns load, so the logo, the
     * search bar and the widgets don't jump down.
     */
    var catalogRow: Pair<Int, Int>?
        get() = sp.getInt(KEY_CATALOG_ROW_WIDTH, 0).takeIf { it > 0 }?.let { it to sp.getInt(KEY_CATALOG_ROW_HEIGHT, 0) }
        set(value) {
            if (value != catalogRow) sp.edit().putInt(KEY_CATALOG_ROW_WIDTH, value?.first ?: 0).putInt(KEY_CATALOG_ROW_HEIGHT, value?.second ?: 0).apply()
        }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    companion object {
        /** Desktop AppSettings.DEFAULT_TEXT_SIZE / MIN_TEXT_SIZE / MAX_TEXT_SIZE (the zoom step is 2). */
        const val DEFAULT_TEXT_SIZE = 16f
        const val MIN_TEXT_SIZE = 14f
        const val MAX_TEXT_SIZE = 50f

        /** Desktop MAX_COMMENTATORS_PER_PAGE_LIMIT. */
        const val MAX_COMMENTATORS_PER_PAGE = 6

        internal const val PREFS_NAME = "zayit_settings"

        // Desktop AppSettings keys (KEY_*).
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ACCENT = "accent_color"
        private const val KEY_TEXT_SIZE = "text_size"
        private const val KEY_LINE_HEIGHT = "line_height"
        private const val KEY_WALLPAPER = "show_home_wallpaper"
        private const val KEY_HOME_LOGO = "home_logo.shown"
        // Desktop's key; not in a backup, as on desktop (how this device lays its panes)
        private const val KEY_FIND_RESULTS = "find_results.shown"
        private const val KEY_PAGE_COLORS_ORIGINAL = "page_colors.original"
        private const val KEY_SEARCH_AREA = "search_panels.area"
        private const val KEY_TOPICS_PANE = "sefaria.topicsPane"
        // Desktop's keys (AppSettings' daf_marks, DafScanSettings); not in a backup, as on desktop
        private const val KEY_DAF_MARKS = "daf_marks"
        private const val KEY_DAF_SCANS_FOLDER = "daf_scans.folder"
        private const val KEY_DAF_SCANS_FIRST_PAGES = "daf_scans.firstPages"
        private const val KEY_CLOSE_TREE = "close_tree_on_new_book"
        private const val KEY_SCREEN_ON = "keep_screen_awake_on_book"
        private const val KEY_PERSIST_SESSION = "persist_session"
        private const val KEY_SAVED_SESSION = "saved_session_json"
        private const val KEY_SAVED_SESSION_PREFIX = "saved_session_part"
        private const val KEY_COMPACT_RAILS = "compact_mode"
        private const val KEY_MAX_COMMENTATORS = "max_commentators_per_page"
        private const val KEY_FONT_BOOK = "font_book"
        private const val KEY_FONT_COMMENTARY = "font_commentary"
        private const val KEY_FONT_TARGUM = "font_targum"
        private const val KEY_FONT_SOURCE = "font_source"
        private const val KEY_FONT_DAF_GEMARA = "font_daf_gemara"
        private const val KEY_FONT_DAF_COMMENTARY = "font_daf_commentary"
        private const val KEY_DAF_ZOOM = "daf_page_zoom"
        private const val KEY_DAF_ZOOM_WIDE = "daf_page_zoom_wide"
        private const val KEY_PAGE_SPREADS = "page_spreads"
        // Desktop's DafSelectionSettings.marks; not in a backup, as on desktop
        private const val KEY_DAF_SELECTION_MARKS = "daf_selection.marks"

        // Pardes desktop's book daf's keys (BookDafSettings); not in a backup, as on desktop
        private const val KEY_BOOK_DAF_ENABLED = "book_daf.enabled"
        private const val KEY_BOOK_DAF_STYLE = "book_daf.style"
        private const val KEY_BOOK_DAF_BOOKS = "book_daf.books"
        private const val KEY_BOOK_DAF_COMMENTATORS = "book_daf.commentators"
        private const val KEY_BOOK_DAF_WIDE = "book_daf.wide"
        private const val KEY_BOOK_DAF_CHOOSER = "book_daf.chooser"

        // Desktop's feedback keys (Settings › משוב); not in a backup, as on desktop
        private const val KEY_SEARCH_FEEDBACK = "search_feedback"
        private const val KEY_FEEDBACK_SENDER = "feedback_sender"
        private const val KEY_FEEDBACK_SENT_PREFIX = "feedback_sent_"
        private const val KEY_FEEDBACK_ASKED = "feedback_asked"
        private const val KEY_FEEDBACK_AUTO_SEND = "feedback_auto_send"
        private const val KEY_FEEDBACK_KIND_PREFIX = "feedback_kind_"

        // Desktop's daf zoom: a size, 1 a row of pages 1000 dp wide, the levels a browser's
        const val DEFAULT_DAF_ZOOM = 1f
        const val MIN_DAF_ZOOM = 0.3f
        const val MAX_DAF_ZOOM = 4f
        val DAF_ZOOM_LEVELS =
            listOf(0.3f, 0.4f, 0.5f, 0.6f, 0.67f, 0.75f, 0.8f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 3.5f, 4f)

        private val json = Json { ignoreUnknownKeys = true }

        private val FIRST_PAGES = MapSerializer(String.serializer(), Int.serializer())

        private fun firstPagesOf(text: String?): Map<String, Int> =
            text?.let { runCatching { json.decodeFromString(FIRST_PAGES, it) }.getOrNull() }.orEmpty()

        private fun dafSelectionMarksOf(text: String?): DafSelectionMarks =
            text?.let { runCatching { json.decodeFromString(DafSelectionMarks.serializer(), it) }.getOrNull() } ?: DafSelectionMarks()

        private val BOOK_DAF_BOOKS = MapSerializer(Long.serializer(), BookDafStyle.serializer())
        private val BOOK_DAF_COMMENTATORS = MapSerializer(Long.serializer(), BookDafCommentators.serializer())

        // A value kept as JSON, or null when there is none or it cannot be read
        private fun <T> jsonOf(
            text: String?,
            serializer: KSerializer<T>,
        ): T? = text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
        private const val KEY_ONBOARDING = "onboarding_finished"
        private const val KEY_FIRST_NAME = "user_first_name"
        private const val KEY_LAST_NAME = "user_last_name"
        private const val KEY_COMMUNITY = "user_community" // the enum name, e.g. "SEPHARADE"
        private const val KEY_COUNTRY = "region_country" // worldPlaces names
        private const val KEY_CITY = "region_city"
        private const val KEY_SIDDUR_NUSACH = "siddur_nusach"
        private const val KEY_SIDDUR_MINYAN = "siddur_minyan"
        private const val KEY_SIDDUR_BEIT_AVEL = "siddur_beit_avel"
        private const val KEY_SIDDUR_ISRAELI_PRAYER_CUSTOM = "siddur_israeli_prayer_custom"
        private const val KEY_OPEN_SIDDUR = "open_siddur"
        private const val KEY_HOME_WIDGETS_LAYOUT = "home_widgets_layout"
        private const val HOME_WIDGET_SETTINGS_PREFIX = "home_widget."

        // Android only.
        private const val KEY_NIKUD = "show_nikud"
        private const val KEY_COMMENTATORS = "commentators_"
        // Whole groups checked for a book (CommentatorSelection): all of them ("כל המפרשים"), the groups checked, those
        // unchecked while all of them were, and the commentators unchecked while their group was checked
        private const val KEY_ALL_COMMENTATORS = "commentators_all_"
        private const val KEY_COMMENTATOR_GROUPS = "commentators_groups_"
        private const val KEY_HIDDEN_COMMENTATOR_GROUPS = "commentators_hidden_groups_"
        private const val KEY_EXCLUDED_COMMENTATORS = "commentators_excluded_"
        private const val KEY_SCHEMA = "android_prefs_schema"
        private const val KEY_CATALOG_ROW_WIDTH = "home_catalog_row_width"
        private const val KEY_CATALOG_ROW_HEIGHT = "home_catalog_row_height"
        private const val KEY_APP_UPDATE_CHECK = "app_update_check_on_start"

        // Desktop's key and default; not in a backup, as on desktop (a pane size)
        private const val KEY_SEARCH_LIST_SPLIT = "search_list_split"
        private const val KEY_SEARCH_MODE_LAST = "search_mode.last"
        const val DEFAULT_SEARCH_LIST_SPLIT = 0.34f

        // Desktop's key; not in a backup, as on desktop (it is about this device's library)
        private const val KEY_SEMANTIC_PACK_PROMPT = "semantic_pack_prompt"

        // Pardes desktop's start offers' keys; not in a backup, as on desktop (they are about this device's library)
        private const val KEY_OFFERED_SEMANTIC_PACK = "offered_semantic_pack"
        private const val KEY_OFFERED_DAF_RELEASE = "offered_daf_release"
        private const val KEY_SEFARIA_PACK_PROMPT = "sefaria_pack.prompt"
        private const val KEY_SEFARIA_PACK_OFFERED = "sefaria_pack.offered"
        private const val SCHEMA = 1

        /** Desktop AppSettings.PORTABLE_KEYS: what a backup carries to another machine. */
        private val PORTABLE_KEYS = setOf(
            KEY_TEXT_SIZE, KEY_LINE_HEIGHT, KEY_MAX_COMMENTATORS, KEY_CLOSE_TREE, KEY_PERSIST_SESSION, KEY_SCREEN_ON,
            KEY_FONT_BOOK, KEY_FONT_COMMENTARY, KEY_FONT_TARGUM, KEY_FONT_SOURCE, KEY_FONT_DAF_GEMARA, KEY_FONT_DAF_COMMENTARY,
            KEY_DAF_ZOOM, KEY_DAF_ZOOM_WIDE, KEY_PAGE_SPREADS, KEY_COUNTRY, KEY_CITY, KEY_FIRST_NAME,
            KEY_LAST_NAME, KEY_SIDDUR_NUSACH, KEY_SIDDUR_MINYAN, KEY_SIDDUR_BEIT_AVEL, KEY_SIDDUR_ISRAELI_PRAYER_CUSTOM,
            KEY_OPEN_SIDDUR, KEY_COMMUNITY, KEY_THEME, KEY_ACCENT, KEY_HOME_WIDGETS_LAYOUT, KEY_WALLPAPER, KEY_HOME_LOGO,
            KEY_COMPACT_RAILS,
        )

        /**
         * What the launcher widgets show (appwidget/WidgetData): the Limud widget's choice and the Temple's count are
         * their Home settings.
         */
        private val WIDGET_KEYS = setOf(
            KEY_COUNTRY, KEY_CITY, KEY_COMMUNITY, KEY_THEME, KEY_ACCENT,
            HOME_WIDGET_SETTINGS_PREFIX + "limud.shown", HOME_WIDGET_SETTINGS_PREFIX + "temple_countdown.count",
        )

        private val FLOAT_KEYS = setOf(KEY_TEXT_SIZE, KEY_DAF_ZOOM)
        private val INT_KEYS = setOf(KEY_MAX_COMMENTATORS)
        private val BOOLEAN_KEYS = setOf(
            KEY_CLOSE_TREE, KEY_PERSIST_SESSION, KEY_SCREEN_ON, KEY_SIDDUR_MINYAN, KEY_SIDDUR_BEIT_AVEL, KEY_WALLPAPER, KEY_HOME_LOGO,
            KEY_COMPACT_RAILS, KEY_DAF_ZOOM_WIDE, KEY_PAGE_SPREADS, KEY_OPEN_SIDDUR,
        )

        private fun isPortableKey(key: String): Boolean = key in PORTABLE_KEYS || key.startsWith(HOME_WIDGET_SETTINGS_PREFIX)

        /** Keys older Android builds used, and the desktop key each value moves to. */
        private val LEGACY_KEYS = mapOf(
            "show_wallpaper" to KEY_WALLPAPER,
            "close_tree_on_open" to KEY_CLOSE_TREE,
            "keep_screen_on" to KEY_SCREEN_ON,
            "first_name" to KEY_FIRST_NAME,
            "last_name" to KEY_LAST_NAME,
            "community" to KEY_COMMUNITY,
            "country" to KEY_COUNTRY,
            "city" to KEY_CITY,
        )

        /** Android's SiddurNusach names (the siddur tool's own preferences) → desktop Nusach codes. */
        private val SIDDUR_NUSACH_CODES = mapOf("Ashkenaz" to "ASHKENAZ", "Sefard" to "SEFARD", "Edot" to "EDOT_HAMIZRACH")

        /** Desktop AccentColor names: blue is "Default". */
        private fun accentCode(color: AccentColor): String = if (color == AccentColor.Blue) "Default" else color.name

        private fun accentOf(stored: String?): AccentColor = when (stored) {
            null -> AccentColor.Gold
            "Default", "Blue" -> AccentColor.Blue
            else -> AccentColor.entries.firstOrNull { it.name == stored } ?: AccentColor.Gold
        }

        /** Desktop nusachOf: the picked nusach, else the community's (ספרד → SEFARD, עדות המזרח → EDOT_HAMIZRACH, else ASHKENAZ). */
        fun siddurNusachFor(code: String?, community: String?): String =
            code?.takeIf { it in SIDDUR_NUSACH_CODES.values } ?: when (Community.fromStored(community)) {
                Community.SEFARD -> "SEFARD"
                Community.SEPHARADE -> "EDOT_HAMIZRACH"
                else -> "ASHKENAZ"
            }

        /** Once: moves the values of older Android builds to the desktop keys and values. */
        private fun migrate(context: Context, sp: SharedPreferences) {
            if (sp.getInt(KEY_SCHEMA, 0) >= SCHEMA) return
            val all = sp.all
            val e = sp.edit()
            LEGACY_KEYS.forEach { (old, new) ->
                val value = all[old] ?: return@forEach
                if (new !in all) putTyped(e, new, value)
                e.remove(old)
            }
            if (all[KEY_ACCENT] == "Blue") e.putString(KEY_ACCENT, "Default")
            if (KEY_SIDDUR_NUSACH !in all) {
                val tools = context.getSharedPreferences("zayit_tools", Context.MODE_PRIVATE)
                SIDDUR_NUSACH_CODES[tools.getString(KEY_SIDDUR_NUSACH, null)]?.let { e.putString(KEY_SIDDUR_NUSACH, it) }
            }
            e.putInt(KEY_SCHEMA, SCHEMA).commit()
        }

        private fun putTyped(e: SharedPreferences.Editor, key: String, value: Any?) {
            when (value) {
                is Boolean -> e.putBoolean(key, value)
                is Float -> e.putFloat(key, value)
                is Int -> e.putInt(key, value)
                is Long -> e.putLong(key, value)
                is String -> e.putString(key, value)
                else -> Unit
            }
        }

        /** As desktop's Java Preferences return them: every value as a string ("16.0", "true", "3"). */
        internal fun exportPortablePreferences(sp: SharedPreferences): Map<String, String> =
            sp.all.filterKeys(::isPortableKey).mapNotNull { (key, value) -> value?.let { key to it.toString() } }.toMap()

        /**
         * Desktop AppSettings.importPortablePreferences: replaces the portable preferences with [preferences] and leaves
         * the others alone. Strings from desktop are stored with the type this app reads them as; the portable keys it
         * does not use (line height, Home widgets) are kept as strings so they go back to desktop in the next backup.
         */
        internal fun importPortablePreferences(sp: SharedPreferences, preferences: Map<String, String>) {
            val e = sp.edit()
            sp.all.keys.filter(::isPortableKey).forEach(e::remove)
            preferences.filterKeys(::isPortableKey).forEach { (key, value) ->
                when (key) {
                    in FLOAT_KEYS -> value.toFloatOrNull()?.let { e.putFloat(key, it) }
                    in INT_KEYS -> value.toIntOrNull()?.let { e.putInt(key, it) }
                    in BOOLEAN_KEYS -> value.toBooleanStrictOrNull()?.let { e.putBoolean(key, it) }
                    else -> e.putString(key, value)
                }
            }
            e.commit()
        }
    }
}

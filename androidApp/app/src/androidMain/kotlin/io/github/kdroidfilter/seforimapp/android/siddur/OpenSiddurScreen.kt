// Android variant of Pardes desktop's SeforimApp/addons/siddur/open/.../features/siddur/SiddurScreen.kt and
// IsraeliOccasionNames.kt (8665bc75, 358098c4, c2b2064f), same package and names for what it ports: the open smart
// siddur, on SeforimOpenSiddur's engine by Ariel Daniely (siddur-open/, built unchanged but for the two files beside this
// one) and the library's own siddurim (LibrarySiddurSource, built unchanged). The day's book, its items, its contents,
// what changes today, the slots, the readings, the titles and the lines' text are desktop's word for word. Android: a
// tool's page (ToolPage), its bar holding the contents' and the diacritics' buttons where desktop's tab has its side
// bars; the contents over the text where desktop's is a pane beside it; the day's label goes back to today where
// desktop's opens the luach; the text's size, line height and font the reader's; a source's link opened as a link from
// outside the app; the state kept while the page is (desktop keeps it with the tab); the screen kept on as the library's
// siddur keeps it (SiddurTool's KeepScreenOn). Its strings are desktop's, but the diacritics button's label.
package io.github.kdroidfilter.seforimapp.features.siddur

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.reader.READER_LINE_HEIGHT
import io.github.kdroidfilter.seforimapp.android.data.ALIYOS
import io.github.kdroidfilter.seforimapp.android.data.Community
import io.github.kdroidfilter.seforimapp.android.data.EarthWidgetLocation
import io.github.kdroidfilter.seforimapp.android.data.KiddushLevanaEarliestOpinion
import io.github.kdroidfilter.seforimapp.android.data.KiddushLevanaLatestOpinion
import io.github.kdroidfilter.seforimapp.android.data.ZmanimOpinion
import io.github.kdroidfilter.seforimapp.android.data.computeZmanimTimes
import io.github.kdroidfilter.seforimapp.android.data.hebrewFormatter
import io.github.kdroidfilter.seforimapp.android.data.hebrewWeekday
import io.github.kdroidfilter.seforimapp.android.data.moladInfo
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.android.ui.settings.ZDropdown
import io.github.kdroidfilter.seforimapp.android.ui.tools.KeepScreenOn
import io.github.kdroidfilter.seforimapp.android.ui.tools.ToolPage
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.icons.TableOfContents
import io.github.kdroidfilter.seforimapp.siddur.*
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.core.text.HebrewTextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Instant

internal val PART_TITLES =
    mapOf(
        SiddurPart.SHACHARIT to S_SIDDUR_PART_SHACHARIT,
        SiddurPart.SELICHOT to S_SIDDUR_PART_SELICHOT,
        SiddurPart.MINCHA to S_SIDDUR_PART_MINCHA,
        SiddurPart.MAARIV to S_SIDDUR_PART_MAARIV,
        SiddurPart.SFIRAT_HAOMER to S_SIDDUR_PART_SFIRAT_HAOMER,
        SiddurPart.BIRKAT_HAMAZON to S_SIDDUR_PART_BIRKAT_HAMAZON,
        SiddurPart.MEEIN_SHALOSH to S_SIDDUR_PART_MEEIN_SHALOSH,
        SiddurPart.TEFILAT_HADERECH to S_SIDDUR_PART_TEFILAT_HADERECH,
        SiddurPart.KRIAT_SHEMA_AL_HAMITA to S_SIDDUR_PART_KRIAT_SHEMA_AL_HAMITA,
        SiddurPart.KIDDUSH_LEVANA to S_SIDDUR_PART_KIDDUSH_LEVANA,
        SiddurPart.NEROT_CHANUKA to S_SIDDUR_PART_NEROT_CHANUKA,
        SiddurPart.KABBALAT_SHABBAT to S_SIDDUR_PART_KABBALAT_SHABBAT,
        SiddurPart.MAARIV_SHABBAT to S_SIDDUR_PART_MAARIV_SHABBAT,
        SiddurPart.LEIL_SHABBAT to S_SIDDUR_PART_LEIL_SHABBAT,
        SiddurPart.SHACHARIT_SHABBAT to S_SIDDUR_PART_SHACHARIT_SHABBAT,
        SiddurPart.SEUDAT_SHABBAT to S_SIDDUR_PART_SEUDAT_SHABBAT,
        SiddurPart.MINCHA_SHABBAT to S_SIDDUR_PART_MINCHA_SHABBAT,
        SiddurPart.HAVDALA to S_SIDDUR_PART_HAVDALA,
        SiddurPart.MAARIV_YOM_TOV to S_SIDDUR_PART_MAARIV_YOM_TOV,
        SiddurPart.LEIL_YOM_TOV to S_SIDDUR_PART_LEIL_YOM_TOV,
        SiddurPart.SHACHARIT_YOM_TOV to S_SIDDUR_PART_SHACHARIT_YOM_TOV,
        SiddurPart.SEUDAT_YOM_TOV to S_SIDDUR_PART_SEUDAT_YOM_TOV,
        SiddurPart.MINCHA_YOM_TOV to S_SIDDUR_PART_MINCHA_YOM_TOV,
        SiddurPart.NEILA to S_SIDDUR_PART_NEILA,
    )

private val OPTION_TITLES =
    mapOf(
        "zimun" to S_SIDDUR_OPTION_ZIMUN,
        "zimun_10" to S_SIDDUR_OPTION_ZIMUN_10,
        "mezonot" to S_SIDDUR_OPTION_MEZONOT,
        "wine" to S_SIDDUR_OPTION_WINE,
        "fruit" to S_SIDDUR_OPTION_FRUIT,
        "first_lulav" to S_SIDDUR_OPTION_FIRST_LULAV,
        "seudat_mila" to S_SIDDUR_OPTION_SEUDAT_MILA,
    )

private val NUSACH_TITLES =
    listOf(
        Nusach.ASHKENAZ to S_SIDDUR_NUSACH_ASHKENAZ,
        Nusach.SEFARD to S_SIDDUR_NUSACH_SEFARD,
        Nusach.EDOT_HAMIZRACH to S_SIDDUR_NUSACH_EDOT,
    )

private val ISRAELI_CUSTOM_TITLES =
    mapOf(
        IsraeliPrayerCustom.ORDINARY_WEEKDAY to S_SIDDUR_ISRAELI_ORDINARY,
        IsraeliPrayerCustom.NO_TACHANUN to S_SIDDUR_ISRAELI_NO_TACHANUN,
        IsraeliPrayerCustom.HALLEL_WITHOUT_BLESSINGS to S_SIDDUR_ISRAELI_UNBLESSED,
        IsraeliPrayerCustom.DAYTIME_HALLEL to S_SIDDUR_ISRAELI_DAYTIME,
        IsraeliPrayerCustom.DAY_AND_NIGHT_HALLEL to S_SIDDUR_ISRAELI_DAY_AND_NIGHT,
    )

/** The custom picked for the State of Israel's days in Iyar; ordinary weekdays until one is picked. */
internal fun israeliPrayerCustomOf(code: String): IsraeliPrayerCustom =
    IsraeliPrayerCustom.entries.firstOrNull { it.name == code } ?: IsraeliPrayerCustom.ORDINARY_WEEKDAY

// The engine's flags of those days; a section has none of them when the custom keeps the days ordinary
private val ISRAELI_DAY_FLAGS = setOf("yom_hazikaron", "yom_haatzmaut", "yom_yerushalayim")

/** The nusach picked in the siddur, or the one of the user's community. */
internal fun nusachOf(
    code: String?,
    community: String?,
): Nusach =
    code?.let { c -> Nusach.entries.firstOrNull { it.name == c } }
        ?: when (Community.fromStored(community)) {
            Community.SEFARD -> Nusach.SEFARD
            Community.SEPHARADE -> Nusach.EDOT_HAMIZRACH
            else -> Nusach.ASHKENAZ
        }

/**
 * The smart siddur: the day's tefilot as one book, for the user's nusach and place, with only what is said that day
 * (the day's additions marked), its table of contents going to each tefila and its headings, opened on the tefila of
 * the hour. Android: a tool's page ([onBack] its way back, its bar the contents' and the diacritics' buttons), its
 * contents a list over the text where desktop's is a pane beside it, its state kept while the page is (desktop keeps it
 * with the tab), the screen kept on as the library's siddur keeps it.
 */
@Composable
fun OpenSiddurScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val prefs = app.prefs
    val city by prefs.userCityFlow.collectAsState()
    val location = remember(city) { city.location }
    val inIsrael = city.inIsrael
    val communityCode by prefs.communityFlow.collectAsState()
    val sephardi = Community.fromStored(communityCode) == Community.SEPHARADE
    val nusachCode by prefs.siddurNusach.collectAsState()
    val israeliCustomCode by prefs.siddurIsraeliPrayerCustom.collectAsState()
    val minyan by prefs.siddurMinyan.collectAsState()
    val beitAvel by prefs.siddurBeitAvel.collectAsState()
    val nusach = nusachOf(nusachCode, communityCode)
    val source = remember(app) { LibrarySiddurSource(app.libraryStore.repository()) }
    val siddurPrefs =
        SiddurPrefs(
            nusach = nusach,
            inIsrael = inIsrael,
            minyan = minyan,
            beitAvel = beitAvel,
            // ponytail: Jerusalem is the walled city the cities list has; add one when it lists another
            mukafChoma = inIsrael && city.name == "ירושלים",
            israeliPrayerCustom = israeliPrayerCustomOf(israeliCustomCode),
        )

    // The tefila of the hour, and the civil day whose book holds it (tonight's Maariv is in today's)
    // The minute, so that today and the tefila of the hour follow the clock on a page left open
    val minute by produceState(System.currentTimeMillis() / 60_000) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = System.currentTimeMillis() / 60_000
        }
    }
    val opinion = if (sephardi) ZmanimOpinion.OHR_HACHAIM else ZmanimOpinion.DEFAULT
    val ofTheHour =
        remember(location, inIsrael, sephardi, siddurPrefs, minute) {
            val today = java.time.LocalDate.now(location.timeZone.toZoneId())
            val zmanim = computeZmanimTimes(today, location, opinion, inIsrael)
            val (day, part) =
                siddurOfTheHour(
                    Clock.System.now(),
                    today.toKotlinLocalDate(),
                    zmanim.alosHashachar.instant(),
                    zmanim.chatzosHayom.instant(),
                    zmanim.sunset.instant(),
                )
            val dayPart =
                if (part == SiddurPart.MAARIV && day == today.toKotlinLocalDate() && hasSeasonalSelichot(day, siddurPrefs)) {
                    SiddurPart.SELICHOT
                } else {
                    dayPartFor(day, part, siddurPrefs)
                }
            civilDayOf(day, dayPart) to dayPart
        }

    var epochDay by rememberSaveable { mutableStateOf(ofTheHour.first.toEpochDays()) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var optionsSaved by rememberSaveable { mutableStateOf("") }
    var tocVisible by rememberSaveable { mutableStateOf(false) }
    var showDiacritics by rememberSaveable { mutableStateOf(true) }
    // Android: on a phone the header's choices are folded behind the bar's button, the text left the room
    val phone = LocalConfiguration.current.screenWidthDp < PHONE_WIDTH_DP
    var choicesShown by rememberSaveable { mutableStateOf(false) }
    val civil = LocalDate.fromEpochDays(epochDay)
    val afterHalachicMidnight =
        remember(civil, location, opinion, inIsrael, minute) {
            val evening = civil.toJavaLocalDate()
            val morning = evening.plusDays(1)
            val today = java.time.LocalDate.now(location.timeZone.toZoneId())
            if (today != evening && today != morning) {
                false
            } else {
                val midnight = computeZmanimTimes(evening, location, opinion, inIsrael).chatzosLayla.instant()
                val dawn = computeZmanimTimes(morning, location, opinion, inIsrael).alosHashachar.instant()
                val now = Clock.System.now()
                midnight != null && dawn != null && now >= midnight && now < dawn
            }
        }
    val options = optionsSaved.split(',').filter { it.isNotEmpty() }.toSet()
    val listState = rememberLazyListState()

    // The book with the day it is of: a scroll waits for the day asked for, not the one still shown
    val loaded by produceState<LoadedSiddurBook?>(null, civil, siddurPrefs, optionsSaved, showAll, afterHalachicMidnight) {
        val next =
            withContext(Dispatchers.Default) {
                val book = buildDayBook(civil, siddurPrefs, options, showAll, source, afterHalachicMidnight)
                LoadedSiddurBook(civil, showAll, book, bookItems(book))
            }
        val previous = value
        val anchor =
            previous?.takeIf { it.date == civil && it.showAll != showAll }?.let {
                retainedSiddurPosition(it.items, next.items, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            }
        value = next
        anchor?.let { (index, offset) -> listState.requestScrollToItem(index, offset) }
    }
    val book = loaded?.sections
    val items = loaded?.items.orEmpty()

    val accent = Zayit.colors.accent
    val scope = rememberCoroutineScope()
    // Where to open: the tefila of the hour, on today's book
    var target by remember { mutableStateOf<SiddurPart?>(ofTheHour.second.takeIf { epochDay == ofTheHour.first.toEpochDays() }) }
    LaunchedEffect(items, target) {
        val part = target ?: return@LaunchedEffect
        if (items.isEmpty() || loaded?.date != civil) return@LaunchedEffect
        val index =
            items.indexOfFirst { it is BookItem.Title && it.section.part.familyOf() == part.familyOf() }.takeIf { it >= 0 } ?: 0
        listState.scrollToItem(index)
        target = null
    }
    // A source's zayit:// link opens in the app, in a tab, as a link from outside it does
    val context = LocalContext.current
    val openLink: (String) -> Unit =
        remember(context) {
            { href ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(href)).setPackage(context.packageName))
                }
            }
        }
    // Each tefila's title, a festival's with its day: "שחרית ומוסף · שבת וראש השנה"
    val titles = book.orEmpty().associateWith { sectionTitle(it) }
    val toc = remember(items, titles) { bookToc(items) { titles[it].orEmpty() } }
    val c = Zayit.colors
    KeepScreenOn()
    // Android: the system's back closes the contents first
    BackHandler(enabled = tocVisible) { tocVisible = false }
    // The page's bar: its contents and the text's diacritics, as desktop's side bar has them
    val actions: @Composable () -> Unit = {
        if (phone) ZIconButton(Icons.Outlined.Tune, S_SIDDUR_CHOICES, { choicesShown = !choicesShown }, selected = choicesShown)
        ZIconButton(TableOfContents, S_TABLE_OF_CONTENTS, { tocVisible = !tocVisible }, selected = tocVisible)
        ZIconButton(Icons.Outlined.TextFormat, S_SIDDUR_DIACRITICS, { showDiacritics = !showDiacritics }, selected = showDiacritics)
    }
    CompositionLocalProvider(LocalSiddurLinks provides openLink) {
        ToolPage(ToolKind.Siddur.title, onBack, actions) { wide ->
            Column(Modifier.fillMaxSize()) {
                BookHeader(
                    date = civil,
                    inIsrael = inIsrael,
                    onDay = { epochDay = it.toEpochDays() },
                    onToday = {
                        epochDay = ofTheHour.first.toEpochDays()
                        target = ofTheHour.second
                    },
                    nusach = nusach,
                    onNusach = { prefs.setSiddurNusach(it.name) },
                    israeliCustom = siddurPrefs.israeliPrayerCustom,
                    onIsraeliCustom = { prefs.setSiddurIsraeliPrayerCustom(it.name) },
                    minyan = minyan,
                    onMinyan = prefs::setSiddurMinyan,
                    beitAvel = beitAvel,
                    onBeitAvel = prefs::setSiddurBeitAvel,
                    showAll = showAll,
                    onShowAll = { showAll = it },
                    choices = !phone || choicesShown,
                )
                if (loaded?.date == civil && book.isNullOrEmpty()) {
                    Text(S_SIDDUR_NUSACH_MISSING, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = c.textSecondary)
                }
                HorizontalDivider(color = c.divider)
                // What changes today in the tefila being read (משיב הרוח, ותן ברכה...), always in sight
                val reading by remember(items) { derivedStateOf { items.getOrNull(listState.firstVisibleItemIndex)?.section } }
                reading?.takeIf { highlights(it.flags, it.part).isNotEmpty() }?.let { section ->
                    Highlights(section.flags, section.part, accent, titles[section].orEmpty())
                    HorizontalDivider(color = c.divider)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SelectionContainer(Modifier.fillMaxSize()) {
                        SiddurText(
                            items = items,
                            listState = listState,
                            accent = accent,
                            showDiacritics = showDiacritics,
                            titles = titles,
                            inIsrael = inIsrael,
                            options = options,
                            onOption = { part, option, on ->
                                val key = "${part.name}:$option"
                                optionsSaved = (if (on) options + key else options - key).joinToString(",")
                            },
                            source = source,
                            slot = { section, name -> SiddurSlot(name, section.flags, section.date, inIsrael, location, nusach) },
                        )
                    }
                    // Android: the contents over the text, each tefila and its headings, a tap going to it
                    if (tocVisible) {
                        SiddurContents(
                            toc = toc,
                            current = toc.anchors.keys.lastOrNull { it <= listState.firstVisibleItemIndex }?.let { toc.anchors[it] },
                            onEntry = { entry ->
                                tocVisible = false
                                toc.itemOf[entry.id]?.let { scope.launch { listState.scrollToItem(it) } }
                            },
                            modifier = Modifier.align(Alignment.TopStart).fillMaxHeight().widthIn(max = if (wide) 360.dp else 480.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Android: the book's contents over its text, each tefila and its headings indented by their level. */
@Composable
private fun SiddurContents(
    toc: BookToc,
    current: Long?,
    onEntry: (TocEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    val rows =
        remember(toc) {
            buildList {
                fun walk(entry: TocEntry) {
                    add(entry)
                    toc.children[entry.id].orEmpty().forEach(::walk)
                }
                toc.roots.forEach(::walk)
            }
        }
    LazyColumn(modifier.background(c.panel).border(1.dp, c.panelBorder).padding(vertical = 4.dp)) {
        items(rows, key = { it.id }) { entry ->
            Text(
                entry.text,
                fontSize = if (entry.level == 0) 16.sp else 14.sp,
                fontWeight = if (entry.level == 0 || entry.id == current) FontWeight.Bold else FontWeight.Normal,
                color = if (entry.id == current) c.accent else c.text,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onEntry(entry) }
                        .padding(start = (12 + entry.level.coerceAtMost(5) * 12).dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            )
        }
    }
}
private data class LoadedSiddurBook(
    val date: LocalDate,
    val showAll: Boolean,
    val sections: List<BookSection>,
    val items: List<BookItem>,
)

/** What the book's column shows: a tefila's title, what changes in it today, its choices, and its lines. */
@Immutable
internal sealed interface BookItem {
    val section: BookSection

    data class Title(
        override val section: BookSection,
    ) : BookItem

    data class Options(
        override val section: BookSection,
    ) : BookItem

    data class MealOriginNote(
        override val section: BookSection,
    ) : BookItem

    data class Text(
        override val section: BookSection,
        val line: SiddurLine,
    ) : BookItem
}

internal fun bookItems(book: List<BookSection>): List<BookItem> =
    book.flatMap { section ->
        buildList {
            add(BookItem.Title(section))
            if (section.part.options.isNotEmpty()) add(BookItem.Options(section))
            // The book titles each tefila itself: the template's own opening title ("מנחה לימות החול") would repeat it
            val opening = section.lines.firstOrNull()?.takeIf { it.kind == SiddurLine.Kind.HEADING }
            section.lines.forEach { if (it !== opening) add(BookItem.Text(section, it)) }
            if (section.part == SiddurPart.MEEIN_SHALOSH && section.lines.isNotEmpty()) add(BookItem.MealOriginNote(section))
        }
    }

/** A section's name in the saved table of contents: its part, and tonight's meal apart from the day's. */
private val BookSection.key get() = if (night && !part.night) "${part.name}/night" else part.name

private data class SiddurItemAnchor(
    val section: String,
    val type: Int,
    val text: String?,
)

private fun List<BookItem>.scrollAnchors(): List<Pair<SiddurItemAnchor, Int>> {
    val occurrences = mutableMapOf<SiddurItemAnchor, Int>()
    return map { item ->
        val text = (item as? BookItem.Text)?.line?.html?.filterNot { it in MARK_START..SKIP_END }
        val anchor = SiddurItemAnchor(item.section.key, item.contentType, text)
        val count = occurrences.getOrDefault(anchor, 0)
        occurrences[anchor] = count + 1
        anchor to count
    }
}

internal fun retainedSiddurPosition(
    before: List<BookItem>,
    after: List<BookItem>,
    index: Int,
    offset: Int,
): Pair<Int, Int>? {
    if (index !in before.indices || after.isEmpty()) return null
    val oldKeys = before.scrollAnchors()
    val newIndices = after.scrollAnchors().withIndex().associate { (index, key) -> key to index }
    newIndices[oldKeys[index]]?.let { return it to offset }
    // The current line can itself be filtered out. Prefer the next surviving line at equal distance.
    for (distance in 1..maxOf(index, oldKeys.lastIndex - index)) {
        oldKeys.getOrNull(index + distance)?.let(newIndices::get)?.let { return it to 0 }
        oldKeys.getOrNull(index - distance)?.let(newIndices::get)?.let { return it to 0 }
    }
    return null
}

/** The book's table of contents, as the book view's: a tefila per root, its headings nested by level. */
@Immutable
internal class BookToc(
    val roots: List<TocEntry>,
    val children: Map<Long, List<TocEntry>>,
    /** The item each entry scrolls to. */
    val itemOf: Map<Long, Int>,
    /** The entry each item index starts (the last one at or above the top is the one being read). */
    val anchors: java.util.SortedMap<Int, Long>,
    /** A stable key of each expandable entry (the tefila and its heading), for the session. */
    val keyOf: Map<Long, String>,
) {
    fun entryIds(keys: Set<String>): Set<Long> = keyOf.filterValues { it in keys }.keys
}

internal fun bookToc(
    items: List<BookItem>,
    title: (BookSection) -> String,
): BookToc {
    val roots = mutableListOf<TocEntry>()
    val children = mutableMapOf<Long, MutableList<TocEntry>>()
    val itemOf = mutableMapOf<Long, Int>()
    val anchors = java.util.TreeMap<Int, Long>()
    val keyOf = mutableMapOf<Long, String>()
    // The open entries above the next heading, by level (the tefila at level 0)
    val stack = ArrayDeque<Pair<Int, Long>>()
    var nextId = 1L
    items.forEachIndexed { index, item ->
        when {
            item is BookItem.Title -> {
                val id = nextId++
                roots += TocEntry(id = id, bookId = 0, text = title(item.section), level = 0)
                itemOf[id] = index
                anchors[index] = id
                keyOf[id] = item.section.key
                stack.clear()
                stack.addLast(0 to id)
            }
            item is BookItem.Text && item.line.kind == SiddurLine.Kind.HEADING && item.line.headingLevel <= 5 -> {
                val level = item.line.headingLevel
                while (stack.size > 1 && stack.last().first >= level) stack.removeLast()
                val parent = stack.lastOrNull()?.second ?: return@forEachIndexed
                val id = nextId++
                val text =
                    item.line.html
                        .replace(TAGS, "")
                        .trim()
                children.getOrPut(parent) { mutableListOf() } +=
                    TocEntry(id = id, bookId = 0, parentId = parent, text = text, level = level)
                itemOf[id] = index
                anchors[index] = id
                keyOf[id] = "${item.section.key}/$text/$index"
                stack.addLast(level to id)
            }
        }
    }

    // The book view's tree marks parents and last children itself from these flags
    fun fix(list: List<TocEntry>) =
        list.mapIndexed { i, e -> e.copy(hasChildren = children[e.id]?.isNotEmpty() == true, isLastChild = i == list.lastIndex) }
    val fixedChildren = children.mapValues { (_, list) -> fix(list) }
    return BookToc(fix(roots), fixedChildren, itemOf, anchors, keyOf)
}

private val TAGS = Regex("<[^>]+>")

/**
 * The book's day, a line above its text: the day and its occasion, today, and the user's [choices] (Android: folded
 * away on a phone).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookHeader(
    date: LocalDate,
    inIsrael: Boolean,
    onDay: (LocalDate) -> Unit,
    onToday: () -> Unit,
    nusach: Nusach,
    onNusach: (Nusach) -> Unit,
    israeliCustom: IsraeliPrayerCustom,
    onIsraeliCustom: (IsraeliPrayerCustom) -> Unit,
    minyan: Boolean,
    onMinyan: (Boolean) -> Unit,
    beitAvel: Boolean,
    onBeitAvel: (Boolean) -> Unit,
    showAll: Boolean,
    onShowAll: (Boolean) -> Unit,
    choices: Boolean,
) {
    val day = remember(date, inIsrael) { JewishCalendar(date, inIsrael) }
    val weekday = if (date.dayOfWeek == DayOfWeek.SATURDAY) "שבת" else "יום ${date.toJavaLocalDate().hebrewWeekday()}"
    val dayLabel = "$weekday, ${hebrewFormatter.format(day)}"
    val israeliDay = remember(day) { israeliOccasion(day) }
    val showIsraeliCustom =
        remember(date, israeliDay) {
            israeliDay?.hasThanksgivingPrayer == true ||
                israeliOccasion(LocalDate.fromEpochDays(date.toEpochDays() + 1))?.hasThanksgivingPrayer == true
        }
    val occasion =
        israeliDay?.takeIf { israeliCustom.keepsTheDays }?.localizedName()
            ?: remember(day) {
                listOf(hebrewFormatter.formatYomTov(day), hebrewFormatter.formatRoshChodesh(day))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" · ")
            }
    // On a narrow screen the choices wrap under the day instead of squeezing their labels
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DayNavigator(date, onDay, onToday, dayLabel, occasion)
        if (!choices) return@FlowRow
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val nusachLabels = NUSACH_TITLES.map { it.second }
            ZDropdown(
                nusachLabels,
                NUSACH_TITLES.indexOfFirst { it.first == nusach },
                { onNusach(NUSACH_TITLES[it].first) },
                Modifier.width(150.dp),
            )
            if (showIsraeliCustom) {
                val customs = IsraeliPrayerCustom.entries
                val labels = customs.map { ISRAELI_CUSTOM_TITLES.getValue(it) }
                Column {
                    Text(S_SIDDUR_ISRAELI_CUSTOM, fontSize = 11.sp, color = Zayit.colors.textSecondary)
                    ZDropdown(labels, customs.indexOf(israeliCustom), { onIsraeliCustom(customs[it]) }, Modifier.width(240.dp))
                }
            }
            CheckboxRow(S_SIDDUR_MINYAN, minyan, onMinyan)
            CheckboxRow(S_SIDDUR_OPTION_BEIT_AVEL, beitAvel, onBeitAvel)
            CheckboxRow(S_SIDDUR_SHOW_ALL, showAll, onShowAll)
        }
    }
}

/** The previous day, the day itself (a tap goes back to today), and the next day. */
@Composable
private fun DayNavigator(
    date: LocalDate,
    onDay: (LocalDate) -> Unit,
    onToday: () -> Unit,
    dayLabel: String,
    occasion: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        // In a right-to-left page the previous day is on the right
        IconButton({ onDay(date.minus(1, DateTimeUnit.DAY)) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, S_SIDDUR_PREVIOUS_DAY, tint = Zayit.colors.text)
        }
        Text(
            if (occasion.isEmpty()) dayLabel else "$dayLabel · $occasion",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Zayit.colors.text,
            maxLines = 2,
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToday)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        IconButton({ onDay(date.plus(1, DateTimeUnit.DAY)) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, S_SIDDUR_NEXT_DAY, tint = Zayit.colors.text)
        }
    }
}

// Android: a checkbox with its label, as desktop's CheckboxRow
@Composable
private fun CheckboxRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).clickable { onCheckedChange(!checked) }.padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = Zayit.colors.accent, checkmarkColor = Zayit.colors.onAccent),
        )
        Text(text, fontSize = 14.sp, color = Zayit.colors.text)
    }
}

/** The moon's window, as the nusach blesses it ([levanaAfterSevenDays]), in the earth widget's terms. */
internal fun levanaOpinions(nusach: Nusach) =
    if (nusach != Nusach.EDOT_HAMIZRACH) {
        KiddushLevanaEarliestOpinion.DAYS_3 to KiddushLevanaLatestOpinion.BETWEEN_MOLDOS
    } else {
        KiddushLevanaEarliestOpinion.DAYS_7 to KiddushLevanaLatestOpinion.DAYS_15
    }

/** What changes today in this part, at a glance. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Highlights(
    flags: Set<String>,
    part: SiddurPart,
    accent: Color,
    title: String,
) {
    val items = remember(flags, part) { highlights(flags, part) }
    if (items.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.Bold)
        items.forEach { (label, on) ->
            Text(
                text = label,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (on) {
                                accent.copy(alpha = 0.15f)
                            } else {
                                Zayit.colors.panelBorder.copy(alpha = 0.3f)
                            },
                        ).padding(horizontal = 9.dp, vertical = 3.dp),
                color = if (on) accent else Zayit.colors.textSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

/** The day's changes: each label, and whether it adds (true) or leaves out (false). */
private fun highlights(
    flags: Set<String>,
    part: SiddurPart,
): List<Pair<String, Boolean>> =
    buildList {
        val prayer = part.familyOf()

        fun on(
            flag: String,
            label: String,
        ) {
            if (flag in flags) add(label to true)
        }
        val tefila = part.familyOf() in listOf(SiddurPart.SHACHARIT, SiddurPart.MINCHA, SiddurPart.MAARIV)
        if (tefila) {
            on("aseret_yemei_teshuva", S_SIDDUR_HL_AYT)
            if ("mashiv_haruach" in flags) {
                add(S_SIDDUR_HL_MASHIV to true)
            } else if ("israel" in flags || "ashkenaz" !in flags) {
                add(S_SIDDUR_HL_MORID to true)
            }
            add(if ("tal_umatar" in flags) S_SIDDUR_HL_TAL_UMATAR to true else S_SIDDUR_HL_VTEN_BRACHA to true)
            on("yaale_veyavo", S_SIDDUR_HL_YAALE)
            on("al_hanisim", S_SIDDUR_HL_AL_HANISIM)
            if ("taanit" in flags && prayer != SiddurPart.MAARIV) add(S_SIDDUR_HL_ANEINU to true)
            if (prayer == SiddurPart.MAARIV) {
                on("havdala", S_SIDDUR_HL_HAVDALA)
                if ("motzaei_shabbat" in flags) on("vihi_noam", S_SIDDUR_HL_VIHI_NOAM)
                on("omer", S_SIDDUR_HL_OMER)
            } else {
                add(if ("tachanun" in flags) S_SIDDUR_HL_TACHANUN to true else S_SIDDUR_HL_NO_TACHANUN to false)
                on("erev_yom_kippur", S_SIDDUR_HL_VIDUY_EREV_YOM_KIPPUR)
                on("avinu_malkenu", S_SIDDUR_HL_AVINU)
                on("torah_reading", S_SIDDUR_HL_TORAH)
            }
            if ("israeli_hallel" in flags) {
                val hallel =
                    if ("hallel_without_blessings" in flags) {
                        S_SIDDUR_ISRAELI_HALLEL_UNBLESSED
                    } else {
                        S_SIDDUR_ISRAELI_HALLEL_BLESSED
                    }
                add(hallel to true)
            }
            if (prayer == SiddurPart.SHACHARIT) {
                if ("israeli_hallel" !in flags) on("hallel_shalem", S_SIDDUR_HL_HALLEL_SHALEM)
                on("chatzi_hallel", S_SIDDUR_HL_CHATZI_HALLEL)
                on("musaf", S_SIDDUR_HL_MUSAF)
                if ("mizmor_letoda" !in flags) add(S_SIDDUR_HL_NO_MIZMOR_LETODA to false)
                if ("lamenatzeach" !in flags) add(S_SIDDUR_HL_NO_LAMENATZEACH to false)
            }
            if (prayer != SiddurPart.MINCHA || "ashkenaz" !in flags) on("ledavid_ori", S_SIDDUR_HL_LEDAVID)
        } else if (part == SiddurPart.BIRKAT_HAMAZON || part == SiddurPart.MEEIN_SHALOSH) {
            on("sat", S_SIDDUR_HL_RETZEH)
            on("yaale_veyavo", S_SIDDUR_HL_YAALE)
            if (part == SiddurPart.BIRKAT_HAMAZON) on("al_hanisim", S_SIDDUR_HL_AL_HANISIM)
        }
    }

@Composable
private fun SiddurText(
    items: List<BookItem>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    accent: Color,
    showDiacritics: Boolean,
    titles: Map<BookSection, String>,
    inIsrael: Boolean,
    options: Set<String>,
    onOption: (SiddurPart, String, Boolean) -> Unit,
    source: LibrarySiddurSource,
    slot: @Composable (BookSection, String) -> Unit,
) {
    // Android: the reader's text size, line height and book font
    val textSize by (LocalContext.current.applicationContext as ZayitApplication).prefs.textSize.collectAsState()
    val style = LineStyle(textSize, READER_LINE_HEIGHT, Zayit.fonts.book, 1f, showDiacritics, accent)
    // Every line's text is built ahead, off the main thread: a line coming into view parsed its HTML in composition
    val openLink = LocalSiddurLinks.current
    val skippedText =
        Zayit.colors.text.copy(alpha = SKIPPED_ALPHA)
    val annotations = remember(style, openLink, skippedText) { LineAnnotations(style, openLink, skippedText) }
    LaunchedEffect(annotations, items) {
        withContext(Dispatchers.Default) { items.forEach { item -> (item as? BookItem.Text)?.line?.let(annotations::prepare) } }
    }
    // The book view's column: the text across the pane, each line between its marking bar and the scrollbar
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(end = 16.dp, bottom = 8.dp)) {
        itemsIndexed(items, contentType = { _, item -> item.contentType }) { _, item ->
            val line = (item as? BookItem.Text)?.line
            val skipped =
                line?.skipped == true ||
                    item is BookItem.Title &&
                    item.section.lines.isNotEmpty() &&
                    item.section.lines.all(SiddurLine::skipped)
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (skipped) SKIPPED_ALPHA else 1f)
                    .padding(horizontal = 8.dp)
                    .then(if (line?.special == true) Modifier.specialMark(accent) else Modifier),
            ) {
                Spacer(Modifier.width(SPECIAL_MARK_WIDTH + 8.dp))
                Box(Modifier.weight(1f).padding(vertical = LINE_PADDING)) {
                    when (item) {
                        is BookItem.Title -> PartTitle(item.section, titles[item.section].orEmpty(), inIsrael, style)
                        is BookItem.Options -> PartOptions(item.section, options, onOption, style, annotations)
                        is BookItem.MealOriginNote -> Note(S_SIDDUR_MEEIN_LAND_OF_ISRAEL_NOTE, style, annotations)
                        is BookItem.Text ->
                            when (item.line.kind) {
                                SiddurLine.Kind.HEADING -> Heading(item.line, style)
                                SiddurLine.Kind.NOTE -> {
                                    val molad = item.line.moladAnnouncement
                                    val text =
                                        when (val instruction = item.line.lulavInstruction) {
                                            null ->
                                                if (molad == null) {
                                                    item.line.html
                                                } else {
                                                    S_SIDDUR_MOLAD_ANNOUNCEMENT.format(
                                                        molad.day,
                                                        java.time.LocalTime
                                                            .of(molad.hour, molad.minute)
                                                            .toString(),
                                                        molad.parts,
                                                    )
                                                }
                                            else -> lulavInstructionLabel(instruction)
                                        }
                                    Note(text, style, annotations)
                                }
                                SiddurLine.Kind.SLOT -> {
                                    val reading = item.line.reading
                                    if (reading != null) {
                                        ReadingBlock(reading, source, style)
                                    } else {
                                        slot(item.section, item.line.html)
                                    }
                                }
                                SiddurLine.Kind.TEXT -> Paragraph(item.line, style, annotations)
                            }
                    }
                }
            }
        }
    }
}

private fun lulavInstructionLabel(instruction: LulavInstruction) =
    when (instruction) {
        LulavInstruction.ASHKENAZ_DIRECTIONS -> S_SIDDUR_LULAV_ASHKENAZ_DIRECTIONS
        LulavInstruction.ARI_DIRECTIONS -> S_SIDDUR_LULAV_ARI_DIRECTIONS
        LulavInstruction.SHAKE -> S_SIDDUR_LULAV_SHAKE
        LulavInstruction.SHAKE_TWICE -> S_SIDDUR_LULAV_SHAKE_TWICE
        LulavInstruction.CONGREGATION -> S_SIDDUR_LULAV_CONGREGATION
        LulavInstruction.LEADER -> S_SIDDUR_LULAV_LEADER
    }

/** A tefila's name; a festival's with the day: its holiday, and Shabbat when it is one too. */
@Composable
private fun sectionTitle(section: BookSection): String {
    if (section.part == SiddurPart.MINCHA) {
        if ("erev_yom_kippur" in section.flags) return S_SIDDUR_MINCHA_EREV_YOM_KIPPUR
        if ("erev_rosh_hashana" in section.flags) return S_SIDDUR_MINCHA_EREV_ROSH_HASHANA
    }
    val base = PART_TITLES.getValue(section.part)
    if (section.part.familyOf() in setOf(SiddurPart.SHACHARIT, SiddurPart.MINCHA, SiddurPart.MAARIV)) {
        val occasion = remember(section.date) { israeliOccasion(section.date) }
        if (occasion != null && ISRAELI_DAY_FLAGS.any(section.flags::contains)) {
            return S_SIDDUR_PART_OF.format(base, occasion.localizedName())
        }
    }
    // A blessing of any hour, at tonight's meal
    if (section.night &&
        !section.part.night
    ) {
        return S_SIDDUR_PART_OF.format(base, S_SIDDUR_AT_NIGHT)
    }
    if (!section.part.festival || section.part == SiddurPart.NEILA) return base
    val flags = section.flags
    val occasion =
        when {
            "yom_kippur" in flags -> S_SIDDUR_OCCASION_YOM_KIPPUR
            "rosh_hashana" in flags -> S_SIDDUR_OCCASION_ROSH_HASHANA
            "shvii_shel_pesach" in flags -> S_SIDDUR_OCCASION_SHVII_SHEL_PESACH
            "pesach" in flags -> S_SIDDUR_OCCASION_PESACH
            "shavuot" in flags -> S_SIDDUR_OCCASION_SHAVUOT
            "sukkot" in flags -> S_SIDDUR_OCCASION_SUKKOT
            // In Israel one day is both; abroad the second is Simchat Torah
            "simchat_torah" in flags && "israel" in flags -> S_SIDDUR_OCCASION_SHMINI_ATZERET_SIMCHAT_TORAH
            "simchat_torah" in flags -> S_SIDDUR_OCCASION_SIMCHAT_TORAH
            "shmini_atzeret" in flags -> S_SIDDUR_OCCASION_SHMINI_ATZERET
            else -> return base
        }
    val day = occasion
    val full = if ("sat" in flags) S_SIDDUR_OCCASION_SHABBAT_AND.format(day) else day
    return S_SIDDUR_PART_OF.format(base, full)
}

/** A tefila's title in the book: its name, and for the night's, the night it is said. */
@Composable
private fun PartTitle(
    section: BookSection,
    name: String,
    inIsrael: Boolean,
    style: LineStyle,
) {
    val night =
        if (section.night) {
            val day = remember(section.date, inIsrael) { JewishCalendar(section.date, inIsrael) }
            S_SIDDUR_NIGHT_OF.format(hebrewFormatter.format(day))
        } else {
            null
        }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(
            name,
            fontFamily = style.fontFamily,
            fontSize = (style.textSize * 1.5f).sp,
            fontWeight = FontWeight.Bold,
        )
        night?.let { Text(it, color = Zayit.colors.textSecondary, fontSize = (style.textSize * 0.7f).sp) }
    }
}

/** A tefila's choices (a zimun, what was eaten...), in the book above its text. */
@Composable
private fun PartOptions(
    section: BookSection,
    options: Set<String>,
    onOption: (SiddurPart, String, Boolean) -> Unit,
    style: LineStyle,
    annotations: LineAnnotations,
) {
    // The lulav's option only in Sukkot
    val shown = section.part.options.filter { it != "first_lulav" || "sukkot" in section.flags && "sat" !in section.flags }
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            shown.forEach { option ->
                CheckboxRow(
                    text = OPTION_TITLES.getValue(option),
                    checked = "${section.part.name}:$option" in options,
                    onCheckedChange = { on -> onOption(section.part, option, on) },
                )
            }
        }
        if (section.part == SiddurPart.MEEIN_SHALOSH && shown.none { "${section.part.name}:$it" in options }) {
            Note(S_SIDDUR_CHOOSE_MEAL_FOOD, style, annotations)
        }
    }
}

/** How the book view shows its text, for the siddur's lines. */
private data class LineStyle(
    val textSize: Float,
    val lineHeight: Float,
    val fontFamily: FontFamily,
    val boldScale: Float,
    val showDiacritics: Boolean,
    val accent: Color,
) {
    fun html(html: String) = if (showDiacritics) html else HebrewTextUtils.removeAllDiacritics(html)
}

/** A heading, as the book view shows its headings: bold, a little larger the higher it is. */
@Composable
private fun Heading(
    line: SiddurLine,
    style: LineStyle,
) {
    val scale =
        when (line.headingLevel) {
            1, 2, 3 -> 1.25f
            4 -> 1.125f
            else -> 1f
        }
    Text(
        style.html(line.html.replace(TAGS, "")),
        modifier = Modifier.fillMaxWidth().padding(top = if (line.headingLevel <= 4) 4.dp else 0.dp),
        fontFamily = style.fontFamily,
        fontSize = (style.textSize * scale).sp,
        lineHeight = (style.textSize * scale * style.lineHeight).sp,
        fontWeight = FontWeight.Bold,
    )
}

/** An instruction of the smart siddur: smaller, on the accent's tint. */
@Composable
private fun Note(
    html: String,
    style: LineStyle,
    annotations: LineAnnotations,
) {
    val annotated = annotations.note(html)
    Text(
        annotated,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(style.accent.copy(alpha = 0.1f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        fontSize = (style.textSize * 0.8f).sp,
        lineHeight = (style.textSize * 0.8f * style.lineHeight).sp,
        color = Zayit.colors.text,
    )
}

/** A line of the tefila, as the book view's LineItem: justified, in the book font and spacing. */
@Composable
private fun Paragraph(
    line: SiddurLine,
    style: LineStyle,
    annotations: LineAnnotations,
) {
    val annotated = annotations.paragraph(line.html)
    Text(
        annotated,
        modifier = Modifier.fillMaxWidth(),
        fontFamily = style.fontFamily,
        fontSize = style.textSize.sp,
        lineHeight = (style.textSize * style.lineHeight).sp,
        textAlign = TextAlign.Justify,
    )
}

/** The book's lines as text in [style], built once per line: ahead of display by [prepare], else on first use. */
private class LineAnnotations(
    private val style: LineStyle,
    private val openLink: (String) -> Unit,
    private val skippedText: Color,
) {
    private val paragraphs = ConcurrentHashMap<String, AnnotatedString>()
    private val notes = ConcurrentHashMap<String, AnnotatedString>()

    fun paragraph(html: String): AnnotatedString =
        paragraphs.getOrPut(html) {
            htmlWithLinks(style.html(html), style.textSize, style.accent, openLink, style.boldScale)
                .marked(SpanStyle(color = style.accent, fontWeight = FontWeight.Bold))
                .marked(SpanStyle(color = skippedText), SKIP_START, SKIP_END)
        }

    fun note(html: String): AnnotatedString =
        notes.getOrPut(html) {
            htmlWithLinks(style.html(html), style.textSize * 0.8f, style.accent, openLink, style.boldScale)
                .marked(SpanStyle(color = skippedText), SKIP_START, SKIP_END)
        }

    fun prepare(line: SiddurLine) {
        when (line.kind) {
            SiddurLine.Kind.TEXT -> paragraph(line.html)
            SiddurLine.Kind.NOTE -> note(line.html)
            else -> Unit
        }
    }
}

/** Which items can share a composition as the list scrolls: titles with titles, paragraphs with paragraphs... */
private val BookItem.contentType: Int
    get() =
        when (this) {
            is BookItem.Title -> 0
            is BookItem.Options -> 1
            is BookItem.MealOriginNote -> 2 + SiddurLine.Kind.entries.size
            is BookItem.Text -> 2 + line.kind.ordinal
        }

// The mark beside the day's additions, as a book marks its selected line
private val SPECIAL_MARK_WIDTH = 4.dp

// Desktop's LineItemVerticalPaddingPerSide
private val LINE_PADDING = 4.dp
private const val SKIPPED_ALPHA = 0.35f

/** Draws the mark in the slot at the line's start, its full height: drawn, as a child sized to the line laid its text out twice. */
private fun Modifier.specialMark(color: Color): Modifier =
    drawBehind {
        val width = SPECIAL_MARK_WIDTH.toPx()
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        drawRect(color = color, topLeft = Offset(x, 0f), size = Size(width, size.height))
    }

/** Opens a zayit:// link of the siddur's text (a halacha's source): set by the screen, for its tab's window. */
internal val LocalSiddurLinks = staticCompositionLocalOf<(String) -> Unit> { {} }

private const val LINK_START = '\uE002'
private const val LINK_END = '\uE003'
private val ANCHOR = Regex("""<a\b[^>]*\bhref="([^"]+)"[^>]*>(.*?)</a>""")

/**
 * [html] as text, its `<a href="zayit://...">` sources underlined in [accent] and opening with [open] (the HTML parser
 * has no links: they are marked around their text, then made links once it is laid out).
 */
internal fun htmlWithLinks(
    html: String,
    textSize: Float,
    accent: Color,
    open: (String) -> Unit,
    boldScale: Float = 1f,
): AnnotatedString {
    val hrefs = mutableListOf<String>()
    val marked =
        ANCHOR.replace(html) { m ->
            hrefs += m.groupValues[1]
            "$LINK_START${m.groupValues[2]}$LINK_END"
        }
    val source = buildAnnotatedFromHtml(marked, textSize, boldScale)
    if (hrefs.isEmpty()) return source
    return buildAnnotatedString {
        var linkFrom = -1
        var link = 0
        for (i in source.indices) {
            when (source.text[i]) {
                LINK_START -> linkFrom = length
                LINK_END -> {
                    val href = hrefs.getOrNull(link++)
                    if (linkFrom >= 0 && href != null) {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = href,
                                styles = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)),
                            ) { open(href) },
                            linkFrom,
                            length,
                        )
                    }
                    linkFrom = -1
                }
                else -> append(source.subSequence(i, i + 1))
            }
        }
    }
}

/** Style the text between the markers and remove the markers from the result. */
internal fun AnnotatedString.marked(
    style: SpanStyle,
    start: Char = MARK_START,
    end: Char = MARK_END,
): AnnotatedString {
    val source = this
    if (source.text.none { it == start || it == end }) return source
    val markers = charArrayOf(start, end)
    return buildAnnotatedString {
        var markFrom = -1
        var i = 0
        while (i < source.length) {
            when (source.text[i]) {
                start -> {
                    markFrom = length
                    i++
                }
                end -> {
                    if (markFrom >= 0) addStyle(style, markFrom, length)
                    markFrom = -1
                    i++
                }
                else -> {
                    val next = source.text.indexOfAny(markers, i).let { if (it < 0) source.length else it }
                    append(source.subSequence(i, next))
                    i = next
                }
            }
        }
    }
}

/** What a template's @slot shows for the day. */
@Composable
private fun SiddurSlot(
    name: String,
    flags: Set<String>,
    date: LocalDate,
    inIsrael: Boolean,
    location: EarthWidgetLocation,
    nusach: Nusach,
) {
    val accent = Zayit.colors.accent
    val textSize by (LocalContext.current.applicationContext as ZayitApplication).prefs.textSize.collectAsState()
    when (name) {
        "chanuka_candles" -> {
            val candles = flags.numbered("chanuka_") ?: return
            SlotRow(accent) {
                Text(
                    if (candles == 1) {
                        S_SIDDUR_CHANUKA_CANDLE
                    } else {
                        S_SIDDUR_CHANUKA_CANDLES.format(candles)
                    },
                    fontSize = (textSize * 0.85f).sp,
                )
            }
        }
        "kiddush_levana" -> {
            val now = remember { Date() }
            val molad =
                remember(date, inIsrael, nusach) {
                    val (earliest, latest) = levanaOpinions(nusach)
                    moladInfo(now = now, date = date.toJavaLocalDate(), inIsrael = inIsrael, earliest = earliest, latest = latest)
                }
            val format =
                remember(location) {
                    SimpleDateFormat("EEEE d/M HH:mm", Locale.forLanguageTag("he")).apply { timeZone = location.timeZone }
                }
            SlotRow(accent) {
                Column {
                    Text(
                        S_SIDDUR_LEVANA_WINDOW.format(
                            format.format(molad.kiddushLevanaStart),
                            format.format(molad.kiddushLevanaEnd),
                        ),
                        fontSize = (textSize * 0.85f).sp,
                    )
                    if (now.after(molad.kiddushLevanaStart) && now.before(molad.kiddushLevanaEnd)) {
                        Text(S_SIDDUR_LEVANA_OPEN, color = accent, fontSize = (textSize * 0.85f).sp)
                    }
                }
            }
        }
    }
}

/** A reading in full, verse by verse under its aliyot's names; its title folds it away. */
@Composable
private fun ReadingBlock(
    reading: SiddurReading,
    source: LibrarySiddurSource,
    style: LineStyle,
) {
    val heading =
        when (reading.kind) {
            ReadingKind.TORAH -> S_SIDDUR_READING_TORAH
            ReadingKind.HAFTARAH ->
                if (reading.withBlessings) {
                    S_SIDDUR_READING_HAFTARAH
                } else {
                    S_SIDDUR_READING_UNBLESSED_HAFTARAH
                }
            ReadingKind.MEGILLAH -> S_SIDDUR_READING_MEGILLAH
        }
    val title = if (reading.occasion.isBlank()) heading else "$heading · ${reading.occasion}"
    var open by remember(reading) { mutableStateOf(true) }
    val verses by produceState<List<List<String>?>?>(null, reading, source) {
        value = withContext(Dispatchers.IO) { reading.passages.map { source.passage(it) } }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            (if (open) "▾ " else "◂ ") + title,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(style.accent.copy(alpha = 0.15f))
                    .clickable { open = !open }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            fontWeight = FontWeight.Bold,
            color = style.accent,
        )
        if (open) {
            verses?.forEachIndexed { index, lines ->
                val passage = reading.passages[index]
                val label =
                    if (passage.aliyah == "M") {
                        S_SIDDUR_READING_MAFTIR
                    } else {
                        passage.aliyah?.toIntOrNull()?.let { ALIYOS.getOrNull(it - 1) }
                    }
                label?.let {
                    Text(
                        it,
                        modifier = Modifier.padding(top = 8.dp),
                        fontWeight = FontWeight.Bold,
                        color = Zayit.colors.textSecondary,
                    )
                }
                if (lines == null) {
                    Text(
                        S_SIDDUR_READING_UNAVAILABLE,
                        color = Zayit.colors.textSecondary,
                    )
                } else {
                    lines.forEach { html ->
                        val text = style.html(html)
                        val annotated = remember(text, style.textSize) { buildAnnotatedFromHtml(text, style.textSize) }
                        Text(
                            annotated,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            fontFamily = style.fontFamily,
                            fontSize = style.textSize.sp,
                            lineHeight = (style.textSize * style.lineHeight).sp,
                            textAlign = TextAlign.Justify,
                        )
                    }
                }
            }
        }
    }
}

/** N of the flag [prefix]N: the day of the Omer, the night of Chanuka. */
private fun Set<String>.numbered(prefix: String): Int? =
    firstNotNullOfOrNull { flag -> if (flag.startsWith(prefix)) flag.removePrefix(prefix).toIntOrNull() else null }

@Composable
private fun SlotRow(
    accent: Color,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.15f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(accent))
        Spacer(Modifier.width(10.dp))
        content()
    }
}

/** A zman of the app's (a Date) as the siddur takes it. */
private fun Date?.instant(): Instant? = this?.let { Instant.fromEpochMilliseconds(it.time) }


/** The day's name, as the siddur's bar and its tefilot's titles show it (desktop's IsraeliOccasionNames.kt). */
internal fun IsraeliOccasion.localizedName(): String =
    when (this) {
        IsraeliOccasion.YOM_HAZIKARON -> S_SIDDUR_YOM_HAZIKARON
        IsraeliOccasion.YOM_HAATZMAUT -> S_SIDDUR_YOM_HAATZMAUT
        IsraeliOccasion.YOM_YERUSHALAYIM -> S_SIDDUR_YOM_YERUSHALAYIM
    }

// Desktop's strings (siddur_*, table_of_contents and the others its screen names)
private const val S_SIDDUR_AT_NIGHT = DesktopStrings.siddurAtNight
private const val S_SIDDUR_CHANUKA_CANDLE = DesktopStrings.siddurChanukaCandle
private const val S_SIDDUR_CHANUKA_CANDLES = DesktopStrings.siddurChanukaCandles
private const val S_SIDDUR_CHOOSE_MEAL_FOOD = DesktopStrings.siddurChooseMealFood
private const val S_SIDDUR_HL_AL_HANISIM = DesktopStrings.siddurHlAlHanisim
private const val S_SIDDUR_HL_ANEINU = DesktopStrings.siddurHlAneinu
private const val S_SIDDUR_HL_AVINU = DesktopStrings.siddurHlAvinu
private const val S_SIDDUR_HL_AYT = DesktopStrings.siddurHlAyt
private const val S_SIDDUR_HL_CHATZI_HALLEL = DesktopStrings.siddurHlChatziHallel
private const val S_SIDDUR_HL_HALLEL_SHALEM = DesktopStrings.siddurHlHallelShalem
private const val S_SIDDUR_HL_HAVDALA = DesktopStrings.siddurHlHavdala
private const val S_SIDDUR_HL_LEDAVID = DesktopStrings.siddurHlLedavid
private const val S_SIDDUR_HL_MASHIV = DesktopStrings.siddurHlMashiv
private const val S_SIDDUR_HL_MORID = DesktopStrings.siddurHlMorid
private const val S_SIDDUR_HL_MUSAF = DesktopStrings.siddurHlMusaf
private const val S_SIDDUR_HL_NO_LAMENATZEACH = DesktopStrings.siddurHlNoLamenatzeach
private const val S_SIDDUR_HL_NO_MIZMOR_LETODA = DesktopStrings.siddurHlNoMizmorLetoda
private const val S_SIDDUR_HL_NO_TACHANUN = DesktopStrings.siddurHlNoTachanun
private const val S_SIDDUR_HL_OMER = DesktopStrings.siddurHlOmer
private const val S_SIDDUR_HL_RETZEH = DesktopStrings.siddurHlRetzeh
private const val S_SIDDUR_HL_TACHANUN = DesktopStrings.siddurHlTachanun
private const val S_SIDDUR_HL_TAL_UMATAR = DesktopStrings.siddurHlTalUmatar
private const val S_SIDDUR_HL_TORAH = DesktopStrings.siddurHlTorah
private const val S_SIDDUR_HL_VIDUY_EREV_YOM_KIPPUR = DesktopStrings.siddurHlViduyErevYomKippur
private const val S_SIDDUR_HL_VIHI_NOAM = DesktopStrings.siddurHlVihiNoam
private const val S_SIDDUR_HL_VTEN_BRACHA = DesktopStrings.siddurHlVtenBracha
private const val S_SIDDUR_HL_YAALE = DesktopStrings.siddurHlYaale
private const val S_SIDDUR_ISRAELI_CUSTOM = DesktopStrings.siddurIsraeliCustom
private const val S_SIDDUR_ISRAELI_DAY_AND_NIGHT = DesktopStrings.siddurIsraeliDayAndNight
private const val S_SIDDUR_ISRAELI_DAYTIME = DesktopStrings.siddurIsraeliDaytime
private const val S_SIDDUR_ISRAELI_HALLEL_BLESSED = DesktopStrings.siddurIsraeliHallelBlessed
private const val S_SIDDUR_ISRAELI_HALLEL_UNBLESSED = DesktopStrings.siddurIsraeliHallelUnblessed
private const val S_SIDDUR_ISRAELI_NO_TACHANUN = DesktopStrings.siddurIsraeliNoTachanun
private const val S_SIDDUR_ISRAELI_ORDINARY = DesktopStrings.siddurIsraeliOrdinary
private const val S_SIDDUR_ISRAELI_UNBLESSED = DesktopStrings.siddurIsraeliUnblessed
private const val S_SIDDUR_LEVANA_OPEN = DesktopStrings.siddurLevanaOpen
private const val S_SIDDUR_LEVANA_WINDOW = DesktopStrings.siddurLevanaWindow
private const val S_SIDDUR_LULAV_ARI_DIRECTIONS =
    "מנענעים שלוש פעמים לכל כיוון. " +
        "סדר הנענועים לפי מנהג האר״י: דרום, צפון, מזרח, מעלה, מטה ומערב."
private const val S_SIDDUR_LULAV_ASHKENAZ_DIRECTIONS =
    "מנענעים שלוש פעמים לכל כיוון. " +
        "סדר הנענועים למנהג אשכנז: מזרח, דרום, מערב, צפון, מעלה ומטה."
private const val S_SIDDUR_LULAV_CONGREGATION = DesktopStrings.siddurLulavCongregation
private const val S_SIDDUR_LULAV_LEADER = DesktopStrings.siddurLulavLeader
private const val S_SIDDUR_LULAV_SHAKE = DesktopStrings.siddurLulavShake
private const val S_SIDDUR_LULAV_SHAKE_TWICE = DesktopStrings.siddurLulavShakeTwice
private const val S_SIDDUR_MEEIN_LAND_OF_ISRAEL_NOTE =
    "על פירות או יין שאינם מארץ ישראל אומרים ״הפירות״ ו״פרי הגפן״, " +
        "ועל מזונות ״המחיה ועל הכלכלה״."
private const val S_SIDDUR_MINCHA_EREV_ROSH_HASHANA = DesktopStrings.siddurMinchaErevRoshHashana
private const val S_SIDDUR_MINCHA_EREV_YOM_KIPPUR = DesktopStrings.siddurMinchaErevYomKippur
private const val S_SIDDUR_MINYAN = DesktopStrings.siddurMinyan
private const val S_SIDDUR_MOLAD_ANNOUNCEMENT = DesktopStrings.siddurMoladAnnouncement
private const val S_SIDDUR_NEXT_DAY = DesktopStrings.siddurNextDay
private const val S_SIDDUR_NIGHT_OF = DesktopStrings.siddurNightOf
private const val S_SIDDUR_NUSACH_ASHKENAZ = DesktopStrings.siddurNusachAshkenaz
private const val S_SIDDUR_NUSACH_EDOT = DesktopStrings.siddurNusachEdot
private const val S_SIDDUR_NUSACH_MISSING = DesktopStrings.siddurNusachMissing
private const val S_SIDDUR_NUSACH_SEFARD = DesktopStrings.siddurNusachSefard
private const val S_SIDDUR_OCCASION_PESACH = DesktopStrings.siddurOccasionPesach
private const val S_SIDDUR_OCCASION_ROSH_HASHANA = DesktopStrings.siddurOccasionRoshHashana
private const val S_SIDDUR_OCCASION_SHABBAT_AND = DesktopStrings.siddurOccasionShabbatAnd
private const val S_SIDDUR_OCCASION_SHAVUOT = DesktopStrings.siddurOccasionShavuot
private const val S_SIDDUR_OCCASION_SHMINI_ATZERET = DesktopStrings.siddurOccasionShminiAtzeret
private const val S_SIDDUR_OCCASION_SHMINI_ATZERET_SIMCHAT_TORAH = DesktopStrings.siddurOccasionShminiAtzeretSimchatTorah
private const val S_SIDDUR_OCCASION_SHVII_SHEL_PESACH = DesktopStrings.siddurOccasionShviiShelPesach
private const val S_SIDDUR_OCCASION_SIMCHAT_TORAH = DesktopStrings.siddurOccasionSimchatTorah
private const val S_SIDDUR_OCCASION_SUKKOT = DesktopStrings.siddurOccasionSukkot
private const val S_SIDDUR_OCCASION_YOM_KIPPUR = DesktopStrings.siddurOccasionYomKippur
private const val S_SIDDUR_OPTION_BEIT_AVEL = DesktopStrings.siddurOptionBeitAvel
private const val S_SIDDUR_OPTION_FIRST_LULAV = DesktopStrings.siddurOptionFirstLulav
private const val S_SIDDUR_OPTION_FRUIT = DesktopStrings.siddurOptionFruit
private const val S_SIDDUR_OPTION_MEZONOT = DesktopStrings.siddurOptionMezonot
private const val S_SIDDUR_OPTION_SEUDAT_MILA = DesktopStrings.siddurOptionSeudatMila
private const val S_SIDDUR_OPTION_WINE = DesktopStrings.siddurOptionWine
private const val S_SIDDUR_OPTION_ZIMUN = DesktopStrings.siddurOptionZimun
private const val S_SIDDUR_OPTION_ZIMUN_10 = DesktopStrings.siddurOptionZimun10
private const val S_SIDDUR_PART_BIRKAT_HAMAZON = DesktopStrings.siddurPartBirkatHamazon
private const val S_SIDDUR_PART_HAVDALA = DesktopStrings.siddurPartHavdala
private const val S_SIDDUR_PART_KABBALAT_SHABBAT = DesktopStrings.siddurPartKabbalatShabbat
private const val S_SIDDUR_PART_KIDDUSH_LEVANA = DesktopStrings.siddurPartKiddushLevana
private const val S_SIDDUR_PART_KRIAT_SHEMA_AL_HAMITA = DesktopStrings.siddurPartKriatShemaAlHamita
private const val S_SIDDUR_PART_LEIL_SHABBAT = DesktopStrings.siddurPartLeilShabbat
private const val S_SIDDUR_PART_LEIL_YOM_TOV = DesktopStrings.siddurPartLeilYomTov
private const val S_SIDDUR_PART_MAARIV = DesktopStrings.siddurPartMaariv
private const val S_SIDDUR_PART_MAARIV_SHABBAT = DesktopStrings.siddurPartMaarivShabbat
private const val S_SIDDUR_PART_MAARIV_YOM_TOV = DesktopStrings.siddurPartMaarivYomTov
private const val S_SIDDUR_PART_MEEIN_SHALOSH = DesktopStrings.siddurPartMeeinShalosh
private const val S_SIDDUR_PART_MINCHA = DesktopStrings.siddurPartMincha
private const val S_SIDDUR_PART_MINCHA_SHABBAT = DesktopStrings.siddurPartMinchaShabbat
private const val S_SIDDUR_PART_MINCHA_YOM_TOV = DesktopStrings.siddurPartMinchaYomTov
private const val S_SIDDUR_PART_NEILA = DesktopStrings.siddurPartNeila
private const val S_SIDDUR_PART_NEROT_CHANUKA = DesktopStrings.siddurPartNerotChanuka
private const val S_SIDDUR_PART_OF = "%1\$s · %2\$s"
private const val S_SIDDUR_PART_SELICHOT = DesktopStrings.siddurPartSelichot
private const val S_SIDDUR_PART_SEUDAT_SHABBAT = DesktopStrings.siddurPartSeudatShabbat
private const val S_SIDDUR_PART_SEUDAT_YOM_TOV = DesktopStrings.siddurPartSeudatYomTov
private const val S_SIDDUR_PART_SFIRAT_HAOMER = DesktopStrings.siddurPartSfiratHaomer
private const val S_SIDDUR_PART_SHACHARIT = DesktopStrings.siddurPartShacharit
private const val S_SIDDUR_PART_SHACHARIT_SHABBAT = DesktopStrings.siddurPartShacharitShabbat
private const val S_SIDDUR_PART_SHACHARIT_YOM_TOV = DesktopStrings.siddurPartShacharitYomTov
private const val S_SIDDUR_PART_TEFILAT_HADERECH = DesktopStrings.siddurPartTefilatHaderech
private const val S_SIDDUR_PREVIOUS_DAY = DesktopStrings.siddurPreviousDay
private const val S_SIDDUR_READING_HAFTARAH = DesktopStrings.siddurReadingHaftarah
private const val S_SIDDUR_READING_MAFTIR = DesktopStrings.siddurReadingMaftir
private const val S_SIDDUR_READING_MEGILLAH = DesktopStrings.siddurReadingMegillah
private const val S_SIDDUR_READING_TORAH = DesktopStrings.siddurReadingTorah
private const val S_SIDDUR_READING_UNAVAILABLE = DesktopStrings.siddurReadingUnavailable
private const val S_SIDDUR_READING_UNBLESSED_HAFTARAH = DesktopStrings.siddurReadingUnblessedHaftarah
private const val S_SIDDUR_SHOW_ALL = DesktopStrings.siddurShowAll
private const val S_SIDDUR_YOM_HAATZMAUT = DesktopStrings.siddurYomHaatzmaut
private const val S_SIDDUR_YOM_HAZIKARON = DesktopStrings.siddurYomHazikaron
private const val S_SIDDUR_YOM_YERUSHALAYIM = DesktopStrings.siddurYomYerushalayim
private const val S_TABLE_OF_CONTENTS = DesktopStrings.tableOfContents
// Android: the diacritics' button of the page's bar (desktop's DiacriticsButton), and the choices' on a phone
private const val S_SIDDUR_DIACRITICS = "ניקוד"
private const val S_SIDDUR_CHOICES = "אפשרויות הסידור"

// Android: narrower than this, the header's choices are folded
private const val PHONE_WIDTH_DP = 600

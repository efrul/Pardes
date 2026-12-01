package io.github.kdroidfilter.seforimapp.android.ui.home.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.hebrewFormatter
import io.github.kdroidfilter.seforimapp.android.ui.search.BookSuggestionDto
import io.github.kdroidfilter.seforimapp.android.ui.search.CATEGORY_BASE_BOOKS_ONLY
import io.github.kdroidfilter.seforimapp.android.ui.search.CatBookRow
import io.github.kdroidfilter.seforimapp.android.ui.search.SuggestionKind
import io.github.kdroidfilter.seforimapp.android.ui.search.SuggestionRow
import io.github.kdroidfilter.seforimapp.android.ui.search.catBookRows
import io.github.kdroidfilter.seforimapp.android.ui.search.dedupAdjacent
import io.github.kdroidfilter.seforimapp.android.ui.shell.WindowBackScope
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.DayPart
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.PERIOD_DAYS
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.PlanBook
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.StudyLevel
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.StudyUnit
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.UnitName
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.bookOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.bookUnitNames
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.bookUnits
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.categoryOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.categoryPathOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.categoryUnitNames
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.categoryUnits
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.dayPart
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.isStudyDay
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.partLabel
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.pathOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.periodIndex
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.periodLabel
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.planBooks
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.startIndexOf
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.studyDaysBetween
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.studyLevels
import io.github.kdroidfilter.seforimapp.features.home.widgets.study.weekdayLetter
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toKotlinLocalDate
import java.time.DayOfWeek
import java.time.LocalDate

// Port of Pardes desktop's features/home/widgets/study/StudyPlanEditor.kt and StudySourceField.kt (063e0e60, f269a204):
// the editor of a study plan, as the approved mock-up has it — the book or a whole category, the depth of its table of
// contents or the unit studied by, where to start, how much for how many days, from which date, on which days, and
// whether to start again at its end, with the day's part beneath, as the card will show it. PlanFields and the preview
// are desktop's; on touch the editor fills the screen (desktop's is a window of its own), and the source field lists the
// bar's books and categories as they are typed (desktop's reuses the bar's rows).

/** The editor of [plan] (a new one with id 0) over the screen: saved, cancelled or deleted, then [onClose]. */
@Composable
internal fun StudyPlanEditor(
    plan: StudyPlan,
    state: HomeWidgetsState,
    onClose: () -> Unit,
) {
    val app = state.app
    val store = app.userData.studyPlans
    val scope = rememberCoroutineScope()
    val inIsrael = state.inIsrael
    val fields = remember(plan) { PlanFields(plan) }
    LaunchedEffect(plan.id) { fields.load(plan, app.libraryStore.repository()) }
    val entries by produceState<List<TocEntry>>(emptyList(), fields.book) {
        value = fields.book?.let { runCatching { app.libraryStore.repository().getTocEntriesForBook(it.id) }.getOrNull() }.orEmpty()
    }
    // A category's books with their contents
    val books by produceState<List<PlanBook>>(emptyList(), fields.category, fields.baseBooksOnly) {
        value = fields.category?.let { runCatching { app.libraryStore.repository().planBooks(it, fields.baseBooksOnly) }.getOrNull() }.orEmpty()
    }
    val levels = remember(entries) { studyLevels(entries) }
    // A book whose depths do not have the one chosen: its first
    val shownLevel = levels.firstOrNull { it.level == fields.level } ?: levels.firstOrNull()
    val names = remember(books, levels, fields.byCategory) { fields.unitNames(books, levels) }
    val shownName = fields.shownName(names)
    val units = remember(entries, books, shownLevel, shownName, fields.unitName, fields.byCategory) { fields.units(books, shownName, entries, shownLevel) }
    val startIndex = remember(units, fields.start) { startIndexOf(units, fields.start) }
    val preview = rememberPreview(fields, units, startIndex, inIsrael)

    fun save() {
        val unit = units.getOrNull(startIndex) ?: return
        val category = fields.category
        val chosen = fields.book
        scope.launch {
            val repository = app.libraryStore.repository()
            runCatching {
                if (fields.byCategory && category != null && shownName != null) {
                    store.save(fields.planOf(plan, category, repository.pathOf(category.id), shownName.one, unit.headings))
                } else if (chosen != null && shownLevel != null) {
                    store.save(fields.planFrom(plan, chosen, repository.categoryPathOf(chosen), shownLevel.level, unit.headings))
                } else {
                    return@launch
                }
            }
            onClose()
        }
    }

    EditorWindow(onClose) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BookRows(fields, levels, shownLevel, units, startIndex, names, shownName)
            ScheduleRows(fields, inIsrael)
            preview?.let { part -> PreviewBox(part, units, fields.periodDays) }
        }
        HorizontalDivider(color = Zayit.colors.divider, modifier = Modifier.padding(vertical = 8.dp))
        val delete: () -> Unit = {
            scope.launch {
                runCatching { store.delete(plan.id) }
                onClose()
            }
        }
        EditorButtons(canSave = fields.canSave(units), onSave = ::save, onClose = onClose, onDelete = delete.takeIf { plan.id != 0L })
    }
}

/** The editor's fields as the user sets them, from [plan]'s; the book is read when the editor opens (desktop's). */
@Stable
private class PlanFields(
    plan: StudyPlan,
) {
    var book by mutableStateOf<Book?>(null)
    var bookLoaded by mutableStateOf(plan.id == 0L)

    // A whole category studied, its unit by its name, and a part for several days
    var byCategory by mutableStateOf(plan.category != 0L)
    var category by mutableStateOf<Category?>(null)
    var baseBooksOnly by mutableStateOf(plan.baseBooksOnly)
    var unitName by mutableStateOf(plan.unitName)
    var periodDays by mutableIntStateOf(plan.periodDays)
    var level by mutableIntStateOf(plan.level)
    var start by mutableStateOf(plan.start)

    // Android: the field's text as typed, desktop's TextFieldState
    var perDayText by mutableStateOf(plan.perDay.toString())
    var perDay by mutableIntStateOf(plan.perDay)
    var startDay by mutableStateOf(plan.startDay)
    var weekdays by mutableStateOf(plan.weekdays)
    var restart by mutableStateOf(plan.restart)

    /** Another book, or another depth: the start goes back to its first unit. */
    fun pickBook(picked: Book) {
        book = picked
        byCategory = false
        unitName = ""
        start = emptyList()
    }

    fun pickLevel(picked: Int) {
        level = picked
        unitName = ""
        start = emptyList()
    }

    /** A whole category, or its base books alone ([only]), found as a book is: the start goes back to its first unit. */
    fun pickCategory(
        picked: Category,
        only: Boolean,
    ) {
        category = picked
        baseBooksOnly = only
        byCategory = true
        unitName = ""
        start = emptyList()
    }

    /** A unit by its name: a category's, or a book's daf. */
    fun pickUnit(picked: String) {
        unitName = picked
        start = emptyList()
    }

    /** [day] chosen or not, while some day stays chosen: a plan is learnt on some day. */
    fun toggle(day: DayOfWeek) {
        val next = if (day in weekdays) weekdays - day else weekdays + day
        if (next.isNotEmpty()) weekdays = next
    }

    /** The field of how many a day: a whole number from 1 to 999 is taken, anything else keeps the last. */
    fun typePerDay(text: String) {
        perDayText = text.filter { it.isDigit() }.take(3)
        perDayText.toIntOrNull()?.takeIf { it in 1..999 }?.let { perDay = it }
    }

    /** Reads [plan]'s category or book from the library, the editor's fields set to them. */
    suspend fun load(
        plan: StudyPlan,
        repository: SeforimRepository,
    ) {
        if (plan.id != 0L && plan.category != 0L) {
            category = runCatching { repository.categoryOf(plan) }.getOrNull()
        } else if (plan.id != 0L) {
            book = runCatching { repository.bookOf(plan) }.getOrNull()
        }
        bookLoaded = true
    }

    /** The units' names a plan can be studied by: a category's [books]' ones, or a book's depths ([levels]) and a daf. */
    fun unitNames(
        books: List<PlanBook>,
        levels: List<StudyLevel>,
    ): List<UnitName> = if (byCategory) categoryUnitNames(books) else bookUnitNames(levels)

    /** A category's unit among [names]: the one chosen while its books have it, else their first; none for a book. */
    fun shownName(names: List<UnitName>): UnitName? = if (byCategory) names.firstOrNull { it.one == unitName } ?: names.firstOrNull() else null

    /** The units studied: a category's [books] by [shownName], or a book's [entries] by [shownLevel] or its unit's name. */
    fun units(
        books: List<PlanBook>,
        shownName: UnitName?,
        entries: List<TocEntry>,
        shownLevel: StudyLevel?,
    ): List<StudyUnit> =
        if (byCategory) {
            shownName?.let { categoryUnits(books, it.one) }.orEmpty()
        } else {
            shownLevel?.let { bookUnits(entries, it.level, unitName) }.orEmpty()
        }

    /** Whether the plan can be saved: its category or its book chosen, with [units] to study. */
    fun canSave(units: List<StudyUnit>): Boolean = (if (byCategory) category != null else book != null) && units.isNotEmpty()

    /** [plan] with these fields: the book [chosen], under [path], studied by [level] from [start]. */
    fun planFrom(
        plan: StudyPlan,
        chosen: Book,
        path: List<String>,
        level: Int,
        start: List<String>,
    ): StudyPlan =
        plan.copy(
            bookId = chosen.id,
            bookTitle = chosen.title,
            categoryPath = path,
            level = level,
            start = start,
            perDay = perDay,
            startDay = startDay,
            weekdays = weekdays,
            restart = restart,
            category = 0,
            baseBooksOnly = false,
            unitName = unitName,
            periodDays = periodDays,
        )

    /** [plan] with these fields: the category [chosen], its [path] its own, studied by the unit [unit] from [start]. */
    fun planOf(
        plan: StudyPlan,
        chosen: Category,
        path: List<String>,
        unit: String,
        start: List<String>,
    ): StudyPlan =
        plan.copy(
            bookId = 0,
            bookTitle = chosen.title,
            categoryPath = path,
            level = 0,
            start = start,
            perDay = perDay,
            startDay = startDay,
            weekdays = weekdays,
            restart = restart,
            category = chosen.id,
            baseBooksOnly = baseBooksOnly,
            unitName = unit,
            periodDays = periodDays,
        )
}

/** The day's part the fields give today, as the card will show it; null while the book has no units (desktop's). */
@Composable
private fun rememberPreview(
    fields: PlanFields,
    units: List<StudyUnit>,
    startIndex: Int,
    inIsrael: Boolean,
): DayPart? {
    val today = LocalDate.now()
    return remember(units, startIndex, fields.perDay, fields.startDay, fields.weekdays, fields.restart, fields.periodDays, inIsrael) {
        if (units.isEmpty()) {
            null
        } else {
            val before = today < fields.startDay
            // A part for several days, of its period
            val daily = fields.periodDays <= 1
            dayPart(
                startIndex = startIndex,
                count = units.size,
                perDay = fields.perDay,
                restart = fields.restart,
                daysBefore =
                    when {
                        before -> 0
                        daily -> studyDaysBetween(fields.startDay, today) { isStudyDay(it, fields.weekdays, inIsrael) }
                        else -> periodIndex(fields.startDay, today, fields.periodDays)
                    },
                studyDay = !daily || isStudyDay(today, fields.weekdays, inIsrael),
                beforeStart = before,
            )
        }
    }
}

/** The editor over the whole screen: its title bar with a close button, and [content] in a column over the panel. */
@Composable
private fun EditorWindow(
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Zayit.colors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WindowBackScope {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(c.ground)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding(),
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("תוכנית לימוד", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "סגור", onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, "סגור", tint = c.textSecondary)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 8.dp), content = content)
            }
        }
    }
}

/**
 * A book or a whole category, the depth of its contents or the unit studied by ([names], [shownName]), where to start
 * and how much for how many days.
 */
@Composable
private fun BookRows(
    fields: PlanFields,
    levels: List<StudyLevel>,
    shownLevel: StudyLevel?,
    units: List<StudyUnit>,
    startIndex: Int,
    names: List<UnitName>,
    shownName: UnitName?,
) {
    FormRow("לומדים") {
        val title = fields.category?.title
        // A category in its base books alone, as the bar's chip names it
        val category = if (title != null && fields.baseBooksOnly) BASE_BOOKS_LABEL.format(title) else title
        val chosen = if (fields.byCategory) category else fields.book?.title
        if (fields.bookLoaded) SourceField(chosen, onPickBook = fields::pickBook, onPickCategory = fields::pickCategory)
    }
    UnitRows(fields, levels, shownLevel, names, shownName)
    if (units.isNotEmpty()) {
        FormRow("מתחילים מ־") {
            UnitPicker(units, startIndex) { index -> units.getOrNull(index)?.let { fields.start = it.headings } }
        }
        // How much for how many days: a part a day, or for a few days or a week
        val name = shownName ?: names.firstOrNull { it.one == fields.unitName } ?: shownLevel?.name
        FormRow("הספק") {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                NumberField(fields.perDayText, fields::typePerDay)
                Text(if (fields.perDay == 1) name?.one.orEmpty() else name?.many.orEmpty(), color = Zayit.colors.text)
                ChoiceMenu(PERIOD_DAYS.map(::periodLabel), PERIOD_DAYS.indexOf(fields.periodDays).coerceAtLeast(0)) { index -> fields.periodDays = PERIOD_DAYS[index] }
            }
        }
    }
}

// The unit studied by: a category's units by their names, or a book's depths, and a daf where it goes by amud
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitRows(
    fields: PlanFields,
    levels: List<StudyLevel>,
    shownLevel: StudyLevel?,
    names: List<UnitName>,
    shownName: UnitName?,
) {
    if (fields.byCategory && names.size > 1) {
        FormRow("לומדים לפי") {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEach { option -> Choice(option.one, chosen = option == shownName) { fields.pickUnit(option.one) } }
                }
                Hint("ספר אחרי ספר, כסדר רשימת הספרים")
            }
        }
    }
    if (!fields.byCategory && fields.book != null && levels.isEmpty()) Hint("לספר הזה אין תוכן עניינים לחלק לפיו.")
    if (!fields.byCategory && levels.isNotEmpty()) {
        FormRow("לומדים לפי") {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { option ->
                        Choice(option.name.one, chosen = fields.unitName.isEmpty() && option.level == shownLevel?.level) { fields.pickLevel(option.level) }
                    }
                    // A daf, two amudim, where the book goes by amud
                    names.drop(levels.size).forEach { option -> Choice(option.one, chosen = fields.unitName == option.one) { fields.pickUnit(option.one) } }
                }
                Hint("הרמות שבתוכן העניינים של הספר")
            }
        }
    }
}

/** From which date, on which days, and whether to start again at the book's end. */
@Composable
private fun ScheduleRows(
    fields: PlanFields,
    inIsrael: Boolean,
) {
    val c = Zayit.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FormRow("מתאריך") {
            LuachDateButton(
                label = hebrewFormatter.format(JewishCalendar(fields.startDay.toKotlinLocalDate(), inIsrael)),
                selected = fields.startDay,
                inIsrael = inIsrael,
                onSelect = { fields.startDay = it },
                sheet = true,
            )
        }
        // The days of a part a day; a part for several days is learnt on any of them
        if (fields.periodDays <= 1) {
            FormRow("בימים") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WEEK.forEach { day -> DayToggle(weekdayLetter(day), day in fields.weekdays) { fields.toggle(day) } }
                    }
                    Hint("כששבת לא מסומנת, מדלגים גם על יום טוב")
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { fields.restart = !fields.restart }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = fields.restart,
                onCheckedChange = { fields.restart = it },
                colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.textSecondary, checkmarkColor = c.onAccent),
            )
            Text(if (fields.byCategory) "בסוף הקטגוריה, להתחיל מחדש" else "בסוף הספר, להתחיל מחדש", color = c.text)
        }
    }
}

/** Save and cancel, and with [onDelete] (a plan already saved) a delete asked for twice (desktop's). */
@Composable
private fun EditorButtons(
    canSave: Boolean,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val c = Zayit.colors
    var deleting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorButton("שמור", filled = true, enabled = canSave, onClick = onSave)
        EditorButton("ביטול", filled = false, onClick = onClose)
        Spacer(Modifier.weight(1f))
        if (onDelete != null) {
            HoverBox(onClick = { if (deleting) onDelete() else deleting = true }) {
                Text(if (deleting) "לחיצה נוספת מוחקת" else "מחק תוכנית", color = c.error, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp))
            }
        }
    }
    LaunchedEffect(deleting) {
        if (deleting) {
            delay(DELETE_CONFIRM_MS)
            deleting = false
        }
    }
}

@Composable
private fun EditorButton(
    text: String,
    filled: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (filled && enabled) c.accent else Color.Transparent)
            .border(1.dp, if (filled && enabled) c.accent else c.panelBorder, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (filled && enabled) c.onAccent else if (enabled) c.text else c.textDisabled, fontWeight = FontWeight.Medium)
    }
}

private const val DELETE_CONFIRM_MS = 4_000L

// Sunday first, as the week is counted
private val WEEK = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

/** A field of the form: its [label] above it (desktop's beside it: a phone's width is the field's). */
@Composable
private fun FormRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) Text(label, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Zayit.colors.text)
        content()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = Zayit.colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
}

/** One of a row's choices: full while chosen, outlined otherwise, as the depths' buttons are. */
@Composable
private fun Choice(
    text: String,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(if (chosen) c.accent else Color.Transparent)
            .border(1.dp, if (chosen) c.accent else c.panelBorder, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (chosen) c.onAccent else c.text, fontSize = 14.sp)
    }
}

/** A day of the week, a round toggle: full in the accent while chosen. */
@Composable
private fun DayToggle(
    letter: String,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (chosen) c.accent else Color.Transparent)
            .border(1.dp, if (chosen) c.accent else c.panelBorder, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = if (chosen) c.onAccent else c.text, fontWeight = FontWeight.SemiBold)
    }
}

/** How many a day: a short field of digits. */
@Composable
private fun NumberField(
    text: String,
    onChange: (String) -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.width(72.dp).heightIn(min = 40.dp).clip(shape).background(c.panel).border(1.dp, c.panelBorder, shape).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        BasicTextField(
            text,
            onChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 15.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A choice among [items] behind a button that shows the one chosen (desktop's ListComboBox), in a list over the screen. */
@Composable
private fun ChoiceMenu(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    PickerButton(items.getOrNull(selected).orEmpty()) { open = true }
    if (open) PickerList(items, selected, onSelect = { onSelect(it); open = false }, onDismiss = { open = false })
}

/** Where to start: the units' headings, in a list over the screen to pick from (a book may have hundreds). */
@Composable
private fun UnitPicker(
    units: List<StudyUnit>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val labels = remember(units) { units.map { it.headings.joinToString(", ") } }
    PickerButton(labels.getOrNull(selected).orEmpty()) { open = true }
    if (open) PickerList(labels, selected, onSelect = { onSelect(it); open = false }, onDismiss = { open = false })
}

@Composable
private fun PickerButton(
    label: String,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.heightIn(min = 40.dp).clip(shape).background(c.panel).border(1.dp, c.panelBorder, shape).clickable(role = Role.DropdownList, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 420.dp))
        Icon(Icons.Outlined.KeyboardArrowDown, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PickerList(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Zayit.colors
    Dialog(onDismissRequest = onDismiss) {
        val list = rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceAtLeast(0))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(RoundedCornerShape(12.dp)).background(c.panel), state = list) {
            itemsIndexed(items) { index, item ->
                Text(
                    item,
                    color = if (index == selected) c.accent else c.text,
                    fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(index) }.padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/**
 * The books and categories [text] names, as the search's bar lists them (desktop's sourcesNamed): the books its lookup
 * suggests (acronyms too: שוע), each with its categories' titles, and the categories it names, in the bar's order
 * ([catBookRows]), a few of each; without the lookup index, the books whose titles hold it.
 */
private suspend fun sourcesNamed(
    app: ZayitApplication,
    text: String,
): List<CatBookRow> =
    withContext(Dispatchers.IO) {
        val repository = app.libraryStore.repository()
        val lookup = runCatching { app.search.lookup() }.getOrNull()
        val books =
            lookup?.let { index ->
                runCatching {
                    index.suggestBooks(text, limit = BOOK_SUGGESTIONS).map { hit ->
                        BookSuggestionDto(hit.toBook(), repository.pathOf(hit.categoryId) + hit.title, hit.exactAcronym)
                    }
                }.getOrNull()
            } ?: runCatching {
                repository.findBooksByTitleLike("%$text%", BOOK_SUGGESTIONS).map { BookSuggestionDto(it, repository.pathOf(it.categoryId) + it.title) }
            }.getOrDefault(emptyList())
        val categories =
            runCatching { app.search.categories().named(text, CATEGORY_SUGGESTIONS).filter { repository.getCategory(it.id) != null } }
                .getOrDefault(emptyList())
        catBookRows(text, jumps = emptyList(), textSearch = false, authors = emptyList(), books = books, categories = categories)
            .filter { it is CatBookRow.BookRow || it is CatBookRow.Category }
    }

private const val BOOK_SUGGESTIONS = 6
private const val CATEGORY_SUGGESTIONS = 4
private const val SEARCH_DELAY_MS = 150L

/**
 * The book or category [chosen] (its title), or a field that finds either as the search's bar does ([sourcesNamed]),
 * each in a row of the bar's ([SuggestionRow]: its icon, its path, and a category in its base books alone so marked); a
 * tap picks it (desktop's StudySourceField, whose keys a touch screen has not).
 */
@Composable
private fun SourceField(
    chosen: String?,
    onPickBook: (Book) -> Unit,
    onPickCategory: (Category, Boolean) -> Unit,
) {
    val c = Zayit.colors
    val app = LocalContext.current.applicationContext as ZayitApplication
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(chosen.orEmpty()) }
    // The title picked last, in the field: nothing to look for while it is there
    var picked by remember { mutableStateOf(chosen.orEmpty()) }
    var rows by remember { mutableStateOf<List<CatBookRow>>(emptyList()) }
    LaunchedEffect(Unit) {
        snapshotFlow { text.trim() }.collectLatest { typed ->
            if (typed.length < 2 || typed == picked) {
                rows = emptyList()
                return@collectLatest
            }
            delay(SEARCH_DELAY_MS)
            rows = runCatching { sourcesNamed(app, typed) }.getOrNull().orEmpty()
        }
    }

    fun pick(row: CatBookRow) {
        val title = row.pickedTitle() ?: return
        rows = emptyList()
        picked = title
        text = title
        scope.launch { pickSource(row, app.libraryStore.repository(), onPickBook, onPickCategory) }
    }

    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(c.panel).border(1.dp, c.panelBorder, shape).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (text.isEmpty()) Text("שם של ספר או של קטגוריה", color = c.textSecondary, fontSize = 15.sp)
            BasicTextField(
                text,
                { text = it },
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        rows.forEach { row ->
            when (row) {
                is CatBookRow.BookRow ->
                    SuggestionRow(
                        parts = dedupAdjacent(row.suggestion.path),
                        kind = SuggestionKind.BOOK,
                        highlighted = false,
                        wide = false,
                        keys = false,
                        actions = emptyList(),
                        alwaysShown = emptyList(),
                        onClick = { pick(row) },
                    )
                is CatBookRow.Category ->
                    SuggestionRow(
                        parts = row.hit.path,
                        kind = SuggestionKind.CATEGORY,
                        detail = CATEGORY_BASE_BOOKS_ONLY.takeIf { row.hit.baseBooksOnly },
                        highlighted = false,
                        wide = false,
                        keys = false,
                        actions = emptyList(),
                        alwaysShown = emptyList(),
                        onClick = { pick(row) },
                    )
                else -> Unit
            }
        }
    }
}

// The title a row picked puts in the field: a book's, or a category's, in its base books alone as the bar's chip names
// it; null for a row that is neither
private fun CatBookRow.pickedTitle(): String? =
    when (this) {
        is CatBookRow.BookRow -> suggestion.book.title
        is CatBookRow.Category -> if (hit.baseBooksOnly) BASE_BOOKS_LABEL.format(hit.title) else hit.title
        else -> null
    }

// The row picked, read from the library: a book in full, or a category with whether its base books alone are studied
private suspend fun pickSource(
    row: CatBookRow,
    repository: SeforimRepository,
    onPickBook: (Book) -> Unit,
    onPickCategory: (Category, Boolean) -> Unit,
) {
    when (row) {
        is CatBookRow.BookRow -> onPickBook(runCatching { repository.getBookCore(row.suggestion.book.id) }.getOrNull() ?: row.suggestion.book)
        is CatBookRow.Category -> runCatching { repository.getCategory(row.hit.id) }.getOrNull()?.let { onPickCategory(it, row.hit.baseBooksOnly) }
        else -> Unit
    }
}

// Desktop's string (scope_base_books_label)
private const val BASE_BOOKS_LABEL = "%1\$s (ספרי יסוד)"

/** The day's part as the card will show it (its period's, for a part of [periodDays] days), and how it is reckoned. */
@Composable
private fun PreviewBox(
    part: DayPart,
    units: List<StudyUnit>,
    periodDays: Int = 1,
) {
    val c = Zayit.colors
    val text =
        when (part) {
            is DayPart.Part -> partLabel(part.indexes.map { units[it] })
            DayPart.Rest -> "אין לימוד היום"
            DayPart.NotYet -> "התוכנית עוד לא התחילה"
            DayPart.Finished -> "התוכנית הגיעה לסופה"
        }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.panelBorder, RoundedCornerShape(10.dp)).padding(12.dp)) {
        val now =
            when (periodDays) {
                1 -> "היום"
                7 -> "השבוע"
                else -> "בחלק הזה"
            }
        Text(now, fontSize = 12.sp, color = c.textSecondary)
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
        Hint(if (periodDays <= 1) "החלק של כל יום נקבע לפי התאריך, מיום ההתחלה ובימים שסומנו" else "החלק נקבע לפי התאריך, מיום ההתחלה")
    }
}

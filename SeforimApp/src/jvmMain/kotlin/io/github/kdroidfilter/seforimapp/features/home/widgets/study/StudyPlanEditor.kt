package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import dev.nucleusframework.application.LocalNucleusApplicationScope
import dev.nucleusframework.window.ControlButtonsDirection
import dev.nucleusframework.window.jewel.JewelDecoratedDialog
import dev.nucleusframework.window.jewel.JewelDialogTitleBar
import dev.nucleusframework.window.newFullscreenControls
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.presentation.theme.ThemeUtils
import io.github.kdroidfilter.seforimapp.core.study.GoalChange
import io.github.kdroidfilter.seforimapp.core.study.PlanBookRef
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.hebrewFormatter
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.luach.LuachDateButton
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.toKotlinLocalDate
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.modifier.trackActivation
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.ListComboBox
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.scope_base_books_label
import java.time.DayOfWeek
import java.time.LocalDate

// Pardes's own: the editor of a study plan (request 19 of docs/DESKTOP_STAGE2.md), as the approved mock-up has it —
// the book, the depth of its table of contents studied by, where to start, how many a day, from which date, on which
// days, and whether to start again at its end, with the day's part beneath, as the card will show it.

/** The book [title] under [categoryPath] (its categories' titles, the root first). */
private suspend fun SeforimRepository.categoryPathOf(book: Book): List<String> = pathOf(book.categoryId)

/** The titles of the category [categoryId] and those above it, the root first. */
internal suspend fun SeforimRepository.pathOf(categoryId: Long): List<String> {
    val path = ArrayDeque<String>()
    var category = getCategory(categoryId)
    while (category != null) {
        path.addFirst(category.title)
        category = category.parentId?.let { getCategory(it) }
    }
    return path
}

/** The editor of [plan] (a new one with id 0) in a window of its own: saved, cancelled or deleted, then [onClose]. */
@Composable
internal fun StudyPlanEditor(
    plan: StudyPlan,
    state: HomeWidgetsState,
    onClose: () -> Unit,
) {
    val graph = LocalAppGraph.current
    val repository = graph.repository
    val store = graph.studyPlanStore
    val scope = rememberCoroutineScope()
    val inIsrael = state.inIsrael
    val fields = remember { PlanFields(plan) }
    LaunchedEffect(plan.id) { fields.load(plan, repository) }
    LaunchedEffect(fields) { fields.readPerDay() }
    val entries by produceState<List<TocEntry>>(emptyList(), fields.book) {
        value = fields.book?.let { runSuspendCatching { repository.getTocEntriesForBook(it.id) }.getOrNull() }.orEmpty()
    }
    // Pardes: all the books of a category (request 64 of stage 3; the daily portion's upgrade: the user chooses among them)
    val allBooks by produceState<List<Book>>(emptyList(), fields.category) {
        value = fields.category?.let { runSuspendCatching { repository.booksInTreeOrder(it) }.getOrNull() }.orEmpty()
    }
    // Before the user changes any: a plan's own books, or the category's base books; the commentaries only when ticked
    LaunchedEffect(allBooks, fields.extras.chosen == null) {
        if (fields.extras.chosen == null && allBooks.isNotEmpty()) {
            fields.extras.chosen = initialBooks(allBooks, plan.books, legacy = plan.id != 0L, baseBooksOnly = plan.baseBooksOnly)
        }
    }
    // The contents of the books chosen, each read once
    val contents = remember { HashMap<Long, List<TocEntry>>() }
    val books by produceState<List<PlanBook>>(emptyList(), allBooks, fields.extras.chosen) {
        val chosen = fields.extras.chosen ?: return@produceState
        value =
            runSuspendCatching {
                allBooks.filter { it.id in chosen }.map { book ->
                    PlanBook(book.id, book.title, contents.getOrPut(book.id) { repository.getTocEntriesForBook(book.id) })
                }
            }.getOrNull().orEmpty()
    }
    val levels = remember(entries) { studyLevels(entries) }
    // A book whose depths do not have the one chosen: its first
    val shownLevel = levels.firstOrNull { it.level == fields.level } ?: levels.firstOrNull()
    val names = remember(books, levels, fields.byCategory) { fields.unitNames(books, levels) }
    val shownName = fields.shownName(names)
    val units =
        remember(entries, books, shownLevel, shownName, fields.unitName, fields.byCategory) {
            fields.units(books, shownName, entries, shownLevel)
        }
    val startIndex = remember(units, fields.start) { startIndexOf(units, fields.start) }
    val stops by produceState(emptyMap<LocalDate, Int>(), plan.id) {
        value = if (plan.id != 0L) runSuspendCatching { store.stopsOf(plan.id) }.getOrNull().orEmpty() else emptyMap()
    }
    val preview = rememberPreview(fields, plan, units, state, stops)

    fun save() {
        val unit = units.getOrNull(startIndex) ?: return
        val category = fields.category
        val chosen = fields.book
        scope.launch {
            if (fields.byCategory && category != null && shownName != null) {
                val path = runSuspendCatching { repository.pathOf(category.id) }.getOrNull().orEmpty()
                val picked = fields.extras.chosen.orEmpty()
                val refs = allBooks.filter { it.id in picked }.map { PlanBookRef(it.id, it.title) }
                store.save(
                    fields.planOf(plan, category, path, shownName.one, unit.headings, refs),
                    state.studyToday(fields.extras.dayChange),
                )
            } else if (chosen != null && (shownLevel != null || fields.extras.custom)) {
                val path = runSuspendCatching { repository.categoryPathOf(chosen) }.getOrNull().orEmpty()
                store.save(
                    fields.planFrom(plan, chosen, path, shownLevel?.level ?: 0, unit.headings),
                    state.studyToday(fields.extras.dayChange),
                )
            } else {
                return@launch
            }
            onClose()
        }
    }

    EditorWindow(onClose) {
        // The rows scroll under a scrollbar at the end, as the dropdowns' lists do (the bar was missing here)
        val scroll = rememberScrollState()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NameRows(fields.extras)
                BookRows(fields, levels, shownLevel, units, startIndex, names = names, shownName = shownName)
                if (fields.byCategory) BooksRows(fields.extras, allBooks)
                EndRow(fields.extras, units, startIndex)
                ScheduleRows(fields, inIsrael)
                TrackingRows(fields.extras)
                preview?.let { (part, range) -> PreviewBox(part, range, fields.periodDays) }
                if (plan.id != 0L) StatusRow(plan, inIsrael, state.studyClock(plan.dayChange), state.studyNow(plan.dayChange), onClose)
            }
            VerticalScrollbar(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                adapter = rememberScrollbarAdapter(scroll),
            )
        }
        Spacer(Modifier.height(8.dp))
        Divider(orientation = Orientation.Horizontal)
        Spacer(Modifier.height(8.dp))
        val delete: () -> Unit = {
            scope.launch {
                store.delete(plan.id)
                onClose()
            }
        }
        EditorButtons(
            canSave = fields.canSave(units),
            onSave = ::save,
            onClose = onClose,
            onDelete = delete.takeIf { plan.id != 0L },
        )
    }
}

/** The editor's fields as the user sets them, from [plan]'s; the book is read when the editor opens. */
@Stable
internal class PlanFields(
    plan: StudyPlan,
) {
    var book by mutableStateOf<Book?>(null)
    var bookLoaded by mutableStateOf(plan.id == 0L)

    // Pardes: a whole category studied, its unit by its name, and a part for several days (request 64 of stage 3)
    var byCategory by mutableStateOf(plan.category != 0L)
    var category by mutableStateOf<Category?>(null)
    var baseBooksOnly by mutableStateOf(plan.baseBooksOnly)
    var unitName by mutableStateOf(plan.unitName)
    var periodDays by mutableIntStateOf(plan.periodDays)
    var level by mutableIntStateOf(plan.level)
    var start by mutableStateOf(plan.start)
    val perDayField = TextFieldState(plan.perDay.toString())
    var perDay by mutableIntStateOf(plan.perDay)
    var startDay by mutableStateOf(plan.startDay)
    var weekdays by mutableStateOf(plan.weekdays)
    var restart by mutableStateOf(plan.restart)

    // Pardes (the daily portion's upgrade): the name, the books chosen, the end, how days are reported, a unit of the user's
    val extras = PlanExtras(plan)

    /** Another book, or another depth: the start goes back to its first unit. */
    fun pickBook(picked: Book) {
        book = picked
        byCategory = false
        unitName = ""
        start = emptyList()
        extras.end = emptyList()
    }

    fun pickLevel(picked: Int) {
        level = picked
        unitName = ""
        start = emptyList()
        extras.custom = false
        extras.end = emptyList()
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
        // Its books are read again and chosen as a category's are: its base books, not its commentaries
        extras.chosen = null
        extras.end = emptyList()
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

    /** Reads [plan]'s category or book from the library, the editor's fields set to them. */
    suspend fun load(
        plan: StudyPlan,
        repository: SeforimRepository,
    ) {
        if (plan.id != 0L && plan.category != 0L) {
            category = runSuspendCatching { repository.categoryOf(plan) }.getOrNull()
        } else if (plan.id != 0L) {
            book = runSuspendCatching { repository.bookOf(plan) }.getOrNull()
        }
        bookLoaded = true
    }

    /** The units' names a plan can be studied by: a category's [books]' ones, or a book's depths ([levels]) and a daf. */
    fun unitNames(
        books: List<PlanBook>,
        levels: List<StudyLevel>,
    ): List<UnitName> = if (byCategory) categoryUnitNames(books) else bookUnitNames(levels)

    /** A category's unit among [names]: the one chosen while its books have it, else their first; none for a book. */
    fun shownName(names: List<UnitName>): UnitName? =
        if (byCategory) names.firstOrNull { it.one == unitName } ?: names.firstOrNull() else null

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
            // A unit of the user's: so many lines of the book, whatever its contents
            val chunk = chunkOf(unitName)
            if (chunk != null) {
                book?.let { chunkUnits(it.totalLines, chunk) }.orEmpty()
            } else {
                shownLevel?.let { bookUnits(entries, it.level, unitName) }.orEmpty()
            }
        }

    /** Whether the plan can be saved: its category or its book chosen, with [units] to study. */
    fun canSave(units: List<StudyUnit>): Boolean = (if (byCategory) category != null else book != null) && units.isNotEmpty()

    /** Follows the field of how many a day: a whole number from 1 to 999 is taken, anything else keeps the last. */
    suspend fun readPerDay() {
        snapshotFlow { perDayField.text.toString() }.collect { text ->
            text
                .trim()
                .toIntOrNull()
                ?.takeIf { it in 1..999 }
                ?.let { perDay = it }
        }
    }

    /** [plan] with these fields: the book [chosen], under [path], studied by [level] from [start]. */
    fun planFrom(
        plan: StudyPlan,
        chosen: Book,
        path: List<String>,
        level: Int,
        start: List<String>,
    ): StudyPlan =
        extras.applyTo(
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
            ),
            emptyList(),
        )

    /**
     * [plan] with these fields: the category [chosen], its [path] its own, studied by the unit [unit] from [start], in the
     * [books] the user chose (its base books alone no longer means anything once they are kept).
     */
    fun planOf(
        plan: StudyPlan,
        chosen: Category,
        path: List<String>,
        unit: String,
        start: List<String>,
        books: List<PlanBookRef>,
    ): StudyPlan =
        extras.applyTo(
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
                baseBooksOnly = books.isEmpty() && baseBooksOnly,
                unitName = unit,
                periodDays = periodDays,
            ),
            books,
        )
}

/**
 * The day's part the fields give today, as the card will show it, with the units it is of (cut to where the plan starts and
 * ends); null while the book has no units. A goal changed once the plan has begun holds from today, as the store keeps it.
 */
@Composable
private fun rememberPreview(
    fields: PlanFields,
    plan: StudyPlan,
    units: List<StudyUnit>,
    state: HomeWidgetsState,
    stops: Map<LocalDate, Int>,
): Pair<DayPart, List<StudyUnit>>? {
    val inIsrael = state.inIsrael
    val change = fields.extras.dayChange
    val now = state.studyNow(change)
    return remember(
        units,
        plan,
        fields.start,
        fields.extras.end,
        fields.perDay,
        fields.startDay,
        fields.weekdays,
        fields.restart,
        fields.periodDays,
        inIsrael,
        change,
        fields.extras.evolving,
        stops,
    ) {
        if (units.isEmpty()) {
            null
        } else {
            val (range, from) = planRange(units, fields.start, fields.extras.end)
            val clock = state.studyClock(change)
            val today = clock.dayAt(now)
            val began = plan.id != 0L && today >= plan.firstDay
            val draft =
                plan.copy(
                    startDay = fields.startDay,
                    weekdays = fields.weekdays,
                    restart = fields.restart,
                    periodDays = fields.periodDays,
                    perDay = fields.perDay,
                    evolving = fields.extras.evolving,
                    startGoal = if (began) plan.startGoal else fields.perDay,
                    goalChanges =
                        plan.goalChanges + listOfNotNull(GoalChange(today, fields.perDay).takeIf { began && fields.perDay != plan.perDay }),
                )
            val calendar = draft.calendar(inIsrael, clock, stops)
            val row = calendar.days(today).lastOrNull()
            val before = today < calendar.firstDay || today == calendar.firstDay && !calendar.startedBy(now)
            val part =
                dayPartFrom(
                    startIndex = from,
                    count = range.size,
                    perDay = calendar.goalOn(today),
                    restart = fields.restart,
                    unitsBefore = row?.unitsBefore ?: 0L,
                    day = (row?.partsBefore ?: 0) + 1,
                    studyDay = row?.studyDay == true,
                    beforeStart = before,
                    paused = row?.paused == true,
                )
            part to range
        }
    }
}

/** The editor's window, with its [title] (the history's too): its title bar, and [content] in a column over the panel's background. */
@Composable
internal fun EditorWindow(
    onClose: () -> Unit,
    title: String = "תוכנית לימוד",
    content: @Composable ColumnScope.() -> Unit,
) {
    with(LocalNucleusApplicationScope.current) {
        IntUiTheme(theme = ThemeUtils.buildThemeDefinition(), styling = ThemeUtils.buildComponentStyling()) {
            JewelDecoratedDialog(
                onCloseRequest = onClose,
                title = title,
                state = rememberDialogState(position = WindowPosition.Aligned(Alignment.Center), size = DpSize(600.dp, 680.dp)),
                visible = true,
                resizable = true,
            ) {
                JewelDialogTitleBar(
                    modifier = Modifier.newFullscreenControls(),
                    gradientStartColor = ThemeUtils.titleBarGradientColor(),
                    controlButtonsDirection = ControlButtonsDirection.SystemNative,
                ) {
                    Text(title)
                }
                Column(
                    Modifier
                        .trackActivation()
                        .fillMaxSize()
                        .background(JewelTheme.globalColors.panelBackground)
                        .padding(16.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * A book or a whole category (request 64 of stage 3), the depth of its contents or the unit studied by ([names],
 * [shownName]), where to start and how much for how many days.
 */
@Suppress("LongParameterList") // the rows' data, as the editor works it out
@Composable
private fun BookRows(
    fields: PlanFields,
    levels: List<StudyLevel>,
    shownLevel: StudyLevel?,
    units: List<StudyUnit>,
    startIndex: Int,
    names: List<UnitName> = emptyList(),
    shownName: UnitName? = null,
) {
    // A book or a whole category, found as the search's bar finds them
    FormRow("לומדים") {
        val title = fields.category?.title
        // A category in its base books alone, as the bar's chip names it
        val category = if (title != null && fields.baseBooksOnly) stringResource(Res.string.scope_base_books_label, title) else title
        val chosen = if (fields.byCategory) category else fields.book?.title
        if (fields.bookLoaded) SourceField(chosen, onPickBook = fields::pickBook, onPickCategory = fields::pickCategory)
    }
    UnitRows(fields, levels, shownLevel, names, shownName)
    if (units.isNotEmpty()) {
        FormRow("מתחילים מ־") {
            ListComboBox(
                items = units.map { it.headings.joinToString(", ") },
                selectedIndex = startIndex,
                onSelectedItemChange = { index -> units.getOrNull(index)?.let { fields.start = it.headings } },
                modifier = Modifier.fillMaxWidth().testTag("study-start"),
            )
        }
        // How much for how many days: a part a day, or for a few days or a week (request 64 of stage 3)
        val name = shownName ?: names.firstOrNull { it.one == fields.unitName } ?: shownLevel?.name
        // A plan that evolves has no goal: it goes on from where the user stopped
        if (!fields.extras.evolving) {
            FormRow("הספק") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(fields.perDayField, Modifier.width(72.dp).testTag("study-per-day"))
                    Text(if (fields.perDay == 1) name?.one.orEmpty() else name?.many.orEmpty())
                    ListComboBox(
                        items = PERIOD_DAYS.map(::periodLabel),
                        selectedIndex = PERIOD_DAYS.indexOf(fields.periodDays).coerceAtLeast(0),
                        onSelectedItemChange = { index -> fields.periodDays = PERIOD_DAYS[index] },
                        modifier = Modifier.width(140.dp).testTag("study-period"),
                    )
                }
            }
        }
    }
}

// The unit studied by: a category's units by their names (request 64 of stage 3), or a book's depths, and a daf where
// it goes by amud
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    names.forEach { option -> Choice(option.one, chosen = option == shownName) { fields.pickUnit(option.one) } }
                }
                Hint("ספר אחרי ספר, כסדר רשימת הספרים")
            }
        }
    }
    if (!fields.byCategory && fields.book != null && levels.isEmpty() && !fields.extras.custom) {
        Hint("לספר הזה אין תוכן עניינים לחלק לפיו. אפשר להגדיר יחידה משלך.")
    }
    if (!fields.byCategory && (levels.isNotEmpty() || fields.book != null)) {
        FormRow("לומדים לפי") {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    levels.forEach { option ->
                        val chosen = !fields.extras.custom && fields.unitName.isEmpty() && option.level == shownLevel?.level
                        Choice(option.name.one, chosen = chosen) { fields.pickLevel(option.level) }
                    }
                    // Pardes: a daf, two amudim, where the book goes by amud (request 64 of stage 3)
                    names.drop(levels.size).forEach { option ->
                        Choice(option.one, chosen = !fields.extras.custom && fields.unitName == option.one) {
                            fields.extras.custom = false
                            fields.pickUnit(option.one)
                        }
                    }
                    // Pardes: a unit of the user's own, for a book with no division or not the one wanted
                    Choice("יחידה משלי", chosen = fields.extras.custom) { fields.extras.custom = true }
                }
                Hint("הרמות שבתוכן העניינים של הספר")
            }
        }
        CustomUnitRows(fields)
    }
}

/** One of a row's choices: full while chosen, outlined otherwise, as the depths' buttons are. */
@Composable
internal fun Choice(
    text: String,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    if (chosen) DefaultButton(onClick = onClick) { Text(text) } else OutlinedButton(onClick = onClick) { Text(text) }
}

/** From which date, on which days, and whether to start again at the book's end. */
@Composable
private fun ScheduleRows(
    fields: PlanFields,
    inIsrael: Boolean,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    // One column, with the editor's spacing between its rows
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormRow("מתאריך") {
            LuachDateButton(
                label = hebrewFormatter.format(JewishCalendar(fields.startDay.toKotlinLocalDate(), inIsrael)),
                selected = fields.startDay,
                inIsrael = inIsrael,
                accent = accent,
                onSelect = { fields.startDay = it },
            )
        }
        // Pardes: the days of a part a day; a part for several days is learnt on any of them (request 64 of stage 3)
        if (fields.periodDays <= 1 || fields.extras.evolving) {
            FormRow("בימים") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WEEK.forEach { day -> DayToggle(weekdayLetter(day), day in fields.weekdays, accent) { fields.toggle(day) } }
                    }
                    Hint("כששבת לא מסומנת, מדלגים גם על יום טוב")
                }
            }
        }
        FormRow("") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Checkbox(checked = fields.restart, onCheckedChange = { fields.restart = it })
                Text(if (fields.byCategory) "בסוף הקטגוריה, להתחיל מחדש" else "בסוף הספר, להתחיל מחדש")
            }
        }
    }
}

/** Save and cancel, and with [onDelete] (a plan already saved) a delete asked for twice. */
@Composable
private fun EditorButtons(
    canSave: Boolean,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    var deleting by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DefaultButton(onClick = onSave, enabled = canSave) { Text("שמור") }
        OutlinedButton(onClick = onClose) { Text("ביטול") }
        Spacer(Modifier.weight(1f))
        if (onDelete != null) {
            HoverBox(onClick = { if (deleting) onDelete() else deleting = true }) {
                Text(
                    if (deleting) "לחיצה נוספת מוחקת" else "מחק תוכנית",
                    color = Color(0xFFC62828),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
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

private const val DELETE_CONFIRM_MS = 4_000L

// Sunday first, as the week is counted
private val WEEK = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

/** A field of the form: its [label] beside it. */
@Composable
internal fun FormRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, modifier = Modifier.width(110.dp).padding(top = 6.dp), fontWeight = FontWeight.Medium)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = JewelTheme.globalColors.text.info, modifier = Modifier.padding(top = 4.dp))
}

/** A day of the week, a round toggle: full in the accent while chosen. */
@Composable
private fun DayToggle(
    letter: String,
    chosen: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (chosen) accent else Color.Transparent)
            .border(1.dp, if (chosen) accent else JewelTheme.globalColors.borders.normal, CircleShape)
            .clickable(onClick = onClick)
            .testTag("study-day-$letter"),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = if (chosen) Color.White else JewelTheme.globalColors.text.normal, fontWeight = FontWeight.SemiBold)
    }
}

/** The day's part as the card will show it (its period's, for a part of [periodDays] days), and how it is reckoned. */
@Composable
private fun PreviewBox(
    part: DayPart,
    units: List<StudyUnit>,
    periodDays: Int = 1,
) {
    val text =
        when (part) {
            is DayPart.Part -> partLabel(part.indexes.map { units[it] })
            DayPart.Rest -> "אין לימוד היום"
            DayPart.Paused -> "התוכנית מושהית"
            DayPart.NotYet -> "התוכנית עוד לא התחילה"
            DayPart.Finished -> "התוכנית הגיעה לסופה"
        }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, JewelTheme.globalColors.borders.normal, RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        val now =
            when (periodDays) {
                1 -> "היום"
                7 -> "השבוע"
                else -> "בחלק הזה"
            }
        Text(now, fontSize = 12.sp, color = JewelTheme.globalColors.text.info)
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Hint(if (periodDays <= 1) "החלק של כל יום נקבע לפי התאריך, מיום ההתחלה ובימים שסומנו" else "החלק נקבע לפי התאריך, מיום ההתחלה")
    }
}

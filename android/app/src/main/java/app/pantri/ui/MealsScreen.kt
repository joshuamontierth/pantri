package app.pantri.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.pantri.data.Connection
import app.pantri.data.LocalView
import app.pantri.data.MealDto
import app.pantri.data.SyncStatus
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val SLOTS = listOf("lunch" to "Lunch", "dinner" to "Dinner")
private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)

/** The first day (first: 0 = Monday ... 6 = Sunday; Saturday unless set) of the week with this day in it (actions.week_start). */
fun weekStart(day: LocalDate, first: Int = 5): LocalDate = day.minusDays((((day.dayOfWeek.value - 1 - first) % 7 + 7) % 7).toLong())

private fun dayName(day: LocalDate) = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)

/** The meal calendar (the website's Meals page): a week of lunches and dinners. */
@Composable
fun MealsScreen(vm: AppViewModel, view: LocalView, status: SyncStatus, snackbar: SnackbarHostState) {
    val today = LocalDate.now()
    val first = view.weekStart
    val thisWeek = weekStart(today, first)
    val start = vm.mealsWeek?.let { weekStart(it, first) } ?: thisWeek
    val days = (0L..6L).map { start.plusDays(it) }
    val byDay = view.meals.groupBy { it.day to it.slot }
    // The week's recipe meals in calendar order, for choosing which to shop for.
    val weekMeals = days.flatMap { d -> SLOTS.flatMap { (slot, _) -> byDay[d.toString() to slot].orEmpty().sortedWith(compareBy<MealDto> { it.position }.thenBy { it.id }) } }
        .filter(view::hasRecipe)
    var adding by remember { mutableStateOf<Pair<LocalDate, String>?>(null) }
    var choosing by remember(start) { mutableStateOf(false) }
    val chosen = remember(start) { mutableStateListOf<Long>() }
    fun toggle(id: Long) {
        if (id in chosen) chosen.remove(id) else chosen.add(id)
    }
    fun setWeek(d: LocalDate) {
        vm.mealsWeek = if (d == thisWeek) null else d
    }
    BackHandler(choosing) { choosing = false }

    Page(
        snackbar,
        topBar = {
            Column {
                // Drawn last: the awning hangs over the week.
                Box(Modifier.zIndex(1f)) { MainBar("Meals", status, onSettings = { vm.go(Screen.Settings) }) }
                WeekBar(start, thisWeek, ::setWeek)
            }
        },
        fab = {
            if (weekMeals.isNotEmpty() && !choosing) Fab("Shop for meals", AppIcons.Basket) {
                // Meals still ahead start checked; past days don't.
                chosen.clear()
                chosen.addAll(weekMeals.filter { it.day >= today.toString() }.map { it.id })
                choosing = true
            }
        },
        bottomBar = {
            if (choosing) ActionBar {
                val n = chosen.count { id -> weekMeals.any { it.id == id } }
                TonalButton("Cancel", { choosing = false }, Modifier.heightIn(min = 56.dp))
                PrimaryButton(
                    if (n == 0) "Shop for meals" else "Shop for $n meal${if (n == 1) "" else "s"}", enabled = n > 0, modifier = Modifier.weight(1f),
                    onClick = {
                        // Once per meal: a recipe cooked twice needs twice the ingredients.
                        val counts = weekMeals.filter { it.id in chosen }.mapNotNull { it.recipeId }.groupingBy { it }.eachCount()
                        choosing = false
                        vm.go(Screen.Plan(counts.keys.toList(), counts))
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = if (choosing) Space.xl else FabSpace)) {
            if (choosing) item(key = "all") {
                val all = weekMeals.all { it.id in chosen }
                SelectAllHeader("Meals to shop for", all) {
                    chosen.clear()
                    if (!all) chosen.addAll(weekMeals.map { it.id })
                }
            }
            items(days, key = { it.toString() }) { day ->
                DaySection(vm, view, day, today, byDay, if (choosing) chosen else null, ::toggle, onAdd = { slot ->
                    if (status.connection == Connection.Offline) vm.message("Changing meals needs a connection.")
                    else adding = day to slot
                })
            }
        }
    }
    adding?.let { (day, slot) -> AddMealSheet(vm, view, day, slot, onDismiss = { adding = null }) }
}

/** Which week, and the way to the ones around it. */
@Composable
private fun WeekBar(start: LocalDate, thisWeek: LocalDate, onWeek: (LocalDate) -> Unit) {
    val end = start.plusDays(6)
    val dates = start.format(MONTH_DAY) + " – " + if (end.month == start.month) end.dayOfMonth.toString() else end.format(MONTH_DAY)
    val label = when (ChronoUnit.WEEKS.between(thisWeek, start)) {
        0L -> "This week"
        1L -> "Next week"
        -1L -> "Last week"
        else -> start.year.toString()
    }
    Row(Modifier.fillMaxWidth().readable().background(colors.surface).padding(start = Gutter, end = Space.s, top = Space.l, bottom = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(dates, style = type.titleMedium, color = colors.onSurface, maxLines = 1)
            Text(label, style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        if (start != thisWeek) TextAction("Today", { onWeek(thisWeek) })
        IconAction(AppIcons.Back, "Previous week", { onWeek(start.minusWeeks(1)) }, tint = colors.onSurface)
        IconAction(AppIcons.ChevronRight, "Next week", { onWeek(start.plusWeeks(1)) }, tint = colors.onSurface)
    }
}

/** One day: its date down the left, its lunch and dinner beside it. */
@Composable
private fun DaySection(
    vm: AppViewModel, view: LocalView, day: LocalDate, today: LocalDate, byDay: Map<Pair<String, String>, List<MealDto>>,
    chosen: List<Long>?, onToggle: (Long) -> Unit, onAdd: (String) -> Unit,
) {
    val isToday = day == today
    Row(Modifier.fillMaxWidth().padding(start = Space.m, end = Space.s, top = Space.s, bottom = Space.s)) {
        Column(
            Modifier.width(48.dp).semantics(mergeDescendants = true) { contentDescription = "${dayName(day)}, ${day.format(MONTH_DAY)}" + if (isToday) ", today" else "" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US), Modifier.padding(top = 6.dp), style = type.labelMedium, color = if (isToday) colors.onSurface else colors.onSurfaceVariant)
            Box(Modifier.padding(top = 2.dp).size(36.dp).clip(CircleShape).background(if (isToday) colors.tertiaryContainer else Color.Transparent), contentAlignment = Alignment.Center) {
                Text(
                    day.dayOfMonth.toString(), style = type.titleLarge,
                    color = if (isToday) colors.onTertiaryContainer else if (day < today) colors.onSurfaceVariant else colors.onSurface,
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = Space.m)) {
            for ((slot, label) in SLOTS) {
                val meals = byDay[day.toString() to slot].orEmpty().sortedWith(compareBy<MealDto> { it.position }.thenBy { it.id })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(label, Modifier.width(with(LocalDensity.current) { 52.sp.toDp() }).padding(top = 15.dp), style = type.bodySmall, color = colors.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        for (m in meals) MealRow(view, m, chosen, onToggle, onOpen = { m.recipeId?.let { vm.go(Screen.Recipe(it)) } }, onRemove = { vm.deleteMeal(m.id) })
                        if (meals.isEmpty() && chosen == null) {
                            // An empty meal is one big place to tap.
                            Box(Modifier.fillMaxWidth().height(48.dp).clip(ControlShape).clickable(onClickLabel = "Add") { onAdd(slot) })
                        }
                    }
                    if (chosen == null) {
                        IconAction(AppIcons.Plus, "Add to ${dayName(day)} ${label.lowercase()}", { onAdd(slot) }, size = 20.dp)
                    }
                }
            }
        }
    }
}

/** chosen: while choosing meals to shop for, the meals checked (tapping a recipe checks it); null otherwise. */
@Composable
private fun MealRow(view: LocalView, meal: MealDto, chosen: List<Long>?, onToggle: (Long) -> Unit, onOpen: () -> Unit, onRemove: () -> Unit) {
    val recipe = view.hasRecipe(meal)
    val name = view.mealName(meal)
    val on = chosen != null && meal.id in chosen
    val bg by animateColorAsState(
        when {
            on -> colors.primaryContainer
            recipe -> colors.surfaceContainerHigh
            else -> Color.Transparent
        }, label = "meal",
    )
    Row(
        Modifier.padding(vertical = 2.dp).fillMaxWidth().heightIn(min = 44.dp).clip(ControlShape).background(bg)
            .then(
                when {
                    !recipe -> Modifier
                    chosen != null -> Modifier.toggleable(on, role = Role.Checkbox) { onToggle(meal.id) }
                    else -> Modifier.clickable(onClick = onOpen)
                },
            ).padding(start = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chosen != null && recipe) {
            CheckMark(on, 22.dp)
            Spacer(Modifier.width(Space.m))
        }
        Text(
            name, Modifier.weight(1f).padding(vertical = Space.s), style = type.labelLarge,
            color = if (chosen != null && !recipe) colors.onSurfaceVariant else if (on) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (chosen == null) IconAction(AppIcons.Close, "Remove $name", onRemove, size = 16.dp)
    }
}

/** Add recipes and/or a meal without one (the website's sheet). Shopping for them comes later ("Shop for meals"). */
@Composable
private fun AddMealSheet(vm: AppViewModel, view: LocalView, day: LocalDate, slot: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<Long>() }
    val shown = view.recipes.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    val n = chosen.size
    val typed = title.isNotBlank()

    fun save() {
        saving = true
        error = null
        scope.launch {
            val ids = view.recipes.map { it.id }.filter { it in chosen } // in the list's order, like the website
            val failed = vm.addMeals(day, slot, ids, title)
            saving = false
            if (failed != null) {
                error = failed
                return@launch
            }
            onDismiss()
        }
    }

    AppSheet("${dayName(day)} ${SLOTS.first { it.first == slot }.second.lowercase()}", onDismiss) {
        error?.let { Alert(it) }
        if (view.recipes.isNotEmpty()) {
            SearchField(query, { query = it }, "Search recipes")
            Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                for (r in shown) {
                    val on = r.id in chosen
                    val toggle = { if (on) chosen.remove(r.id) else chosen.add(r.id); Unit }
                    Row(Modifier.fillMaxWidth().clip(ControlShape).clickable(onClick = toggle).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckBox(on, toggle, label = r.name)
                        Text(r.name, Modifier.padding(vertical = Space.s), style = type.titleSmall, color = colors.onSurface)
                    }
                }
            }
        }
        Field(
            title, { title = it }, label = if (view.recipes.isNotEmpty()) "Meal without a recipe" else "Meal",
            placeholder = "Leftovers, eating out",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        PrimaryButton(
            when {
                n == 0 && !typed -> "Add"
                n == 0 -> "Add ${title.trim()}"
                else -> "Add $n recipe${if (n == 1) "" else "s"}" + if (typed) " and ${title.trim()}" else ""
            },
            enabled = (n > 0 || typed) && !saving, busy = saving,
            onClick = ::save, modifier = Modifier.fillMaxWidth(),
        )
    }
}

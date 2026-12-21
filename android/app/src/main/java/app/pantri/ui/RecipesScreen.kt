package app.pantri.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pantri.data.Directions
import app.pantri.data.Part
import app.pantri.data.Quantities
import app.pantri.data.RecipeDto
import app.pantri.data.SyncStatus
import kotlinx.coroutines.launch
import java.net.URI
import app.pantri.data.LocalView as Household

private fun ingredientCount(r: RecipeDto) = "${r.ingredients.size} ingredient${if (r.ingredients.size == 1) "" else "s"}"

/** The website's recipes page. */
@Composable
fun RecipesScreen(vm: AppViewModel, view: Household, status: SyncStatus, snackbar: SnackbarHostState) {
    var query by rememberSaveable { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    val shown = view.recipes.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Page(
        snackbar,
        topBar = {
            MainBar("Recipes", status, onSettings = { vm.go(Screen.Settings) }) {
                IconAction(AppIcons.Import, "Import a recipe", { importing = true })
                IconAction(AppIcons.Plus, "New recipe", { vm.newRecipe() })
            }
        },
        fab = { if (view.recipes.isNotEmpty()) Fab("Add to lists", AppIcons.Basket) { vm.go(Screen.PlanChoose()) } },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = FabSpace)) {
            if (view.recipes.isEmpty()) {
                item {
                    EmptyState("No recipes yet") {
                        PrimaryButton("New recipe", onClick = { vm.newRecipe() })
                        TonalButton("Import a recipe", icon = AppIcons.Import, onClick = { importing = true })
                    }
                }
            } else {
                item { SearchField(query, { query = it }, "Search ${view.recipes.size} recipes", Modifier.padding(start = Gutter, end = Gutter, top = UnderAwning).padding(bottom = Space.s)) }
                if (shown.isEmpty()) item { EmptyState("No recipes match") }
            }
            items(shown, key = { it.id }) { r ->
                ListRow(r.name, Modifier.animateItem(), detail = ingredientCount(r), onClick = { vm.go(Screen.Recipe(r.id)) }, trailing = { Chevron() })
            }
        }
    }
    if (importing) ImportSheet(vm, recipeId = null, onDismiss = { importing = false })
}

/** The website's recipe page. */
@Composable
fun RecipeScreen(vm: AppViewModel, view: Household, recipeId: Long, snackbar: SnackbarHostState) {
    val found = view.recipes.firstOrNull { it.id == recipeId }
    val last = remember { mutableStateOf(found) }
    if (found != null) last.value = found
    // Just deleted: it stays on screen while the screen goes.
    val recipe = found ?: last.value.takeIf { vm.screen != Screen.Recipe(recipeId) }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var addingDetails by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val others = vm.households.filter { it.id != view.householdId }
    Page(
        snackbar,
        topBar = {
            BackBar("", onBack = { vm.back() }) {
                if (recipe != null) {
                    IconAction(AppIcons.Pencil, "Edit", { vm.editRecipe(recipe.id) }, size = 22.dp)
                    Box {
                        IconAction(AppIcons.More, "More", { menu = true })
                        AppMenu(menu, { menu = false }) {
                            MenuItem("Add details", { menu = false; addingDetails = true }, icon = AppIcons.Import)
                            for (h in others) {
                                MenuItem("Copy to ${h.name}", {
                                    menu = false
                                    scope.launch { error = vm.copyRecipe(recipe.id, h) }
                                }, icon = AppIcons.Paste)
                            }
                            MenuItem("Delete recipe", { menu = false; confirmDelete = true }, icon = AppIcons.Trash, danger = true)
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (recipe == null) {
            Box(Modifier.padding(padding)) { EmptyState("This recipe was deleted") }
            return@Page
        }
        val steps = remember(recipe.directions) { Directions.steps(recipe.directions) }
        val done = remember(recipe.id) { mutableStateMapOf<Int, Boolean>() }
        var keepOn by rememberSaveable { mutableStateOf(false) }
        KeepScreenOn(keepOn)

        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xxl)) {
            item {
                Column(Modifier.padding(horizontal = Gutter)) {
                    error?.let { Alert(it, modifier = Modifier.padding(bottom = Space.m)) }
                    Text(recipe.name, style = type.headlineMedium, color = colors.onSurface)
                    if (recipe.sourceUrl.isNotBlank()) {
                        val host = runCatching { URI(recipe.sourceUrl).host?.removePrefix("www.") }.getOrNull() ?: recipe.sourceUrl
                        Row(
                            Modifier.heightIn(min = 48.dp).clickable { runCatching { uri.openUri(recipe.sourceUrl) } },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(host, style = type.labelLarge, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Icon(AppIcons.External, null, Modifier.size(16.dp), tint = colors.primary)
                        }
                    }
                }
                if (recipe.ingredients.isNotEmpty()) {
                    // In the page, not floating: nothing may cover the directions while you cook.
                    PrimaryButton("Add to lists", onClick = { vm.go(Screen.Plan(listOf(recipe.id))) }, modifier = Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = Space.m))
                    SectionHeader("Ingredients", Modifier.padding(horizontal = Gutter))
                }
            }
            items(recipe.ingredients) { ing ->
                val ranks = ing.catalogId?.let { view.catalogById[it]?.ranks }.orEmpty().filter { r -> view.stores.any { it.id == r } }
                ListRow(
                    ing.name, under = { StoreNames(view, ranks, view.otherLabel) },
                    onClick = if (ing.catalogId != null) ({ vm.go(Screen.CatalogEdit(ing.catalogId)) }) else null,
                    trailing = { if (ing.qty.isNotBlank()) Amount(ing.qty) },
                )
            }
            item {
                SectionHeader("Directions", Modifier.padding(start = Gutter, end = Gutter)) {
                    if (steps.isNotEmpty()) {
                        Chip("Keep screen on", keepOn, { keepOn = !keepOn }, leading = {
                            Icon(AppIcons.Sun, null, Modifier.padding(start = Space.xs).size(20.dp), tint = if (keepOn) colors.onPrimaryContainer else colors.onSurfaceVariant)
                        })
                    }
                }
                if (steps.isEmpty()) {
                    TonalButton("Add details", icon = AppIcons.Import, onClick = { addingDetails = true }, modifier = Modifier.padding(horizontal = Gutter, vertical = Space.s))
                } else if (steps.size == 1 && steps[0] is Directions.Step) {
                    Text((steps[0] as Directions.Step).text, Modifier.padding(horizontal = Gutter, vertical = Space.s), style = type.bodyLarge, color = colors.onSurface)
                }
            }
            if (steps.size > 1 || (steps.size == 1 && steps[0] is Directions.Heading)) {
                items(steps.size) { i ->
                    when (val b = steps[i]) {
                        is Directions.Heading -> Text(
                            b.text, Modifier.padding(start = Gutter, end = Gutter, top = if (i == 0) Space.s else Space.xl, bottom = Space.xs),
                            style = type.titleMedium, color = colors.onSurface,
                        )
                        is Directions.Step -> StepRow(b.n, b.text, done[b.n] == true) { done[b.n] = done[b.n] != true }
                    }
                }
            }
        }
        if (addingDetails) ImportSheet(vm, recipeId = recipe.id, onDismiss = { addingDetails = false })
        if (confirmDelete) {
            Confirm("Delete the recipe ${recipe.name}?", "Delete", onDismiss = { confirmDelete = false }, onConfirm = {
                scope.launch {
                    error = vm.deleteRecipe(recipe.id)
                    if (error == null) vm.back()
                }
            })
        }
    }
}

/** A step to cook by. Tapping it marks it done. */
@Composable
private fun StepRow(n: Int, text: String, done: Boolean, onToggle: () -> Unit) {
    val bg by animateColorAsState(if (done) colors.primary else colors.surfaceContainerHigh, label = "step")
    val fg by animateColorAsState(if (done) colors.onSurfaceVariant else colors.onSurface, label = "step-text")
    Row(Modifier.fillMaxWidth().toggleable(done, role = Role.Checkbox) { onToggle() }.padding(horizontal = Gutter, vertical = Space.m)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            if (done) Icon(AppIcons.Check, null, Modifier.size(20.dp), tint = colors.onPrimary)
            else Text("$n", style = type.labelLarge, color = colors.onSurface)
        }
        Spacer(Modifier.width(Space.l))
        Text(text, Modifier.weight(1f).padding(top = 2.dp), style = type.bodyLarge, color = fg)
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Step 1 of adding recipes to the lists (the website's "Choose recipes"). */
@Composable
fun PlanChooseScreen(vm: AppViewModel, view: Household, preselected: List<Long>, snackbar: SnackbarHostState) {
    var query by rememberSaveable { mutableStateOf("") }
    // Kept while you're on the next step, so coming back to add or remove one starts from what you picked.
    var chosen by rememberSaveable { mutableStateOf(preselected.toLongArray()) }
    val picked = view.recipes.filter { it.id in chosen }
    val shown = view.recipes.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    Page(
        snackbar,
        topBar = { BackBar("Choose recipes", onBack = { vm.back() }) },
        bottomBar = {
            ActionBar {
                PrimaryButton(
                    if (picked.isEmpty()) "Next" else "Next with ${picked.size} recipe${if (picked.size == 1) "" else "s"}",
                    enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth(),
                    onClick = { vm.go(Screen.Plan(picked.map { it.id })) },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
            item {
                if (view.recipes.isEmpty()) EmptyState("No recipes yet")
                else SearchField(query, { query = it }, "Search recipes", Modifier.padding(horizontal = Gutter).padding(bottom = Space.s))
            }
            items(shown, key = { it.id }) { r ->
                val on = r.id in chosen
                val toggle = { chosen = (if (on) chosen.filter { it != r.id } else chosen.toList() + r.id).toLongArray() }
                ListRow(r.name, detail = ingredientCount(r), onClick = toggle, leading = { CheckBox(on, toggle, label = r.name) })
            }
        }
    }
}

/** One ingredient across the chosen recipes. */
private data class PlanRow(val key: String, val name: String, val catalogId: Long?, val parts: List<Part>, val tags: List<String>, val ranks: List<Long>)

private fun planRows(view: Household, recipes: List<Pair<RecipeDto, Double>>): List<PlanRow> {
    val storeIds = view.stores.map { it.id }.toSet()
    val rows = LinkedHashMap<String, PlanRow>()
    for ((r, m) in recipes) {
        for (ing in r.ingredients) {
            val key = ing.catalogId?.let { "c$it" } ?: "n${ing.name.lowercase()}"
            val parts = if (ing.amount != null) listOf(Part(ing.amount * m, ing.unit)) else emptyList()
            val existing = rows[key]
            rows[key] = if (existing == null) {
                PlanRow(key, ing.name, ing.catalogId, parts, listOf(r.name), ing.catalogId?.let { view.catalogById[it]?.ranks }.orEmpty().filter { it in storeIds })
            } else {
                existing.copy(parts = Quantities.combine(existing.parts, parts), tags = (existing.tags + r.name).distinct())
            }
        }
    }
    return rows.values.toList()
}

private fun ordinal(i: Int) = listOf("1st", "2nd", "3rd").getOrElse(i) { "${i + 1}th" }

/** Step 2: check the ingredients you need and pick a store for each (the website's "Choose ingredients"). */
@Composable
fun PlanScreen(vm: AppViewModel, view: Household, recipeIds: List<Long>, multipliers: Map<Long, Int>, snackbar: SnackbarHostState) {
    val recipes = recipeIds.mapNotNull { id -> view.recipes.firstOrNull { it.id == id } }
    val multText = remember { mutableStateMapOf<Long, String>().apply { multipliers.forEach { (id, n) -> if (n > 1) put(id, n.toString()) } } }
    val include = remember { mutableStateMapOf<String, Boolean>() }
    val storeChoice = remember { mutableStateMapOf<String, Long?>() }
    val focus = LocalFocusManager.current
    val errors = mutableListOf<String>()
    val scaled = recipes.map { r ->
        val text = multText[r.id] ?: "1"
        val m = Quantities.parseAmount(text)
        if (m == null || m <= 0 || m > 100) {
            errors += "Couldn't read the multiplier for ${r.name}: “$text”."
            r to 1.0
        } else r to m
    }
    val rows = planRows(view, scaled)
    fun storeFor(row: PlanRow): Long? = if (storeChoice.containsKey(row.key)) storeChoice[row.key] else row.ranks.firstOrNull()
    val picked = rows.filter { include[it.key] == true }

    Page(
        snackbar,
        topBar = { BackBar("Choose ingredients", onBack = { vm.back() }) },
        bottomBar = {
            ActionBar {
                val perStore = picked.groupingBy { view.storeName(storeFor(it)) }.eachCount()
                PrimaryButton(
                    if (picked.isEmpty()) "Add to lists" else "Add ${picked.size} item${if (picked.size == 1) "" else "s"} to lists",
                    sub = perStore.entries.joinToString(", ") { "${it.key} ${it.value}" }.ifEmpty { null },
                    enabled = picked.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        vm.addFromRecipes(picked.map { PlanAdd(it.name, it.parts, storeFor(it), it.tags) })
                        if (vm.stack.first() == Screen.Meals) {
                            // Started from the meal calendar: back to the week you were on (vm.mealsWeek).
                            vm.tab(Screen.Meals)
                        } else {
                            // Like the website: on to the lists, open at the first store something went to.
                            vm.setListPage(view.listIds.indexOf(storeFor(picked.first())).coerceAtLeast(0))
                            vm.tab(Screen.Lists)
                        }
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
            item {
                for (r in recipes) {
                    ListRow(r.name, trailing = {
                        Text("×", color = colors.onSurfaceVariant, style = type.bodyLarge, modifier = Modifier.padding(horizontal = Space.s))
                        MultiplierField(multText[r.id] ?: "1", { multText[r.id] = it }, focus, "Multiplier for ${r.name}")
                        Spacer(Modifier.width(Space.m))
                    })
                }
                TextAction("Add or remove recipes", {
                    if (vm.stack.getOrNull(vm.stack.lastIndex - 1) is Screen.PlanChoose) vm.back() else vm.replace(Screen.PlanChoose(recipeIds))
                }, Modifier.padding(start = Space.s))
                val all = rows.isNotEmpty() && rows.all { include[it.key] == true }
                SelectAllHeader("Ingredients you need", all) { rows.forEach { include[it.key] = !all } }
                for (e in errors) Alert(e, modifier = Modifier.padding(horizontal = Gutter).padding(bottom = Space.s))
                if (rows.isEmpty()) EmptyState("No ingredients")
            }
            items(rows, key = { it.key }) { row ->
                val on = include[row.key] == true
                val already = view.items.filter { !it.checked && ((row.catalogId != null && it.catalogId == row.catalogId) || it.name.equals(row.name, ignoreCase = true)) }
                Row(
                    Modifier.fillMaxWidth().clickable { include[row.key] = !on }.heightIn(min = 60.dp).padding(start = Space.s, end = Gutter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckBox(on, { include[row.key] = !on }, label = row.name)
                    Column(Modifier.weight(1f).padding(start = Space.xs, end = Space.s, top = Space.s, bottom = Space.s)) {
                        Text(row.name, style = type.titleSmall, color = colors.onSurface)
                        if (row.parts.isNotEmpty()) Text(Quantities.format(row.parts), style = type.bodyMedium, color = colors.onSurfaceVariant)
                        if (row.tags.size > 1) Text("for " + row.tags.joinToString(", "), style = type.bodyMedium, color = colors.onSurfaceVariant)
                        if (already.isNotEmpty()) {
                            Text("Already on " + already.joinToString(", ") { a -> view.storeName(a.storeId) + if (a.qty.isNotBlank()) ": ${a.qty}" else "" },
                                style = type.bodyMedium, color = more.warn)
                        }
                    }
                    StorePicker(view, row.ranks, storeFor(row), enabled = on) {
                        storeChoice[row.key] = it
                        include[row.key] = true // picking a store means you want it, as on the website
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiplierField(value: String, onChange: (String) -> Unit, focus: FocusManager, label: String) {
    OutlinedTextField(
        value, onChange, Modifier.width(72.dp).heightIn(min = 48.dp).semantics { contentDescription = label }, singleLine = true,
        textStyle = type.labelLarge.copy(color = colors.onSurface, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        shape = ControlShape,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.primary, unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainerHigh, cursorColor = colors.primary),
    )
}

@Composable
internal fun StorePicker(view: Household, ranks: List<Long>, selected: Long?, enabled: Boolean, onPick: (Long?) -> Unit) {
    fun label(id: Long?): String {
        val i = ranks.indexOf(id)
        return if (id != null && i >= 0) "${view.storeName(id)}, ${ordinal(i)}" else view.storeName(id)
    }
    val options: List<Long?> = ranks + view.stores.map { it.id }.filter { it !in ranks } + listOf(null)
    Dropdown(view.storeName(selected), enabled, dot = storeTint(view, selected).ink) { close ->
        if (ranks.isNotEmpty()) MenuLabel("Your stores for this")
        for ((i, id) in options.withIndex()) {
            if (i == ranks.size && i < options.size - 1) MenuLabel("Other stores")
            MenuItem(label(id), { onPick(id); close() })
        }
    }
}

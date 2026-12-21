package app.pantri.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pantri.data.CatalogDto
import app.pantri.data.Connection
import app.pantri.data.LocalView
import app.pantri.data.SyncStatus
import kotlinx.coroutines.launch

private fun matches(c: CatalogDto, filter: String, storeIds: Set<Long>): Boolean {
    val ranks = c.ranks.filter { it in storeIds }
    return when (filter) {
        "all" -> true
        "none" -> ranks.isEmpty()
        else -> filter.toLongOrNull() in ranks
    }
}

/** The website's catalog page: every item and the stores you buy it at, filterable by store. */
@Composable
fun CatalogScreen(vm: AppViewModel, view: LocalView, status: SyncStatus, snackbar: SnackbarHostState) {
    val storeIds = view.stores.map { it.id }.toSet()
    var filter by remember { mutableStateOf(vm.catalogFilter.takeIf { it == "all" || it == "none" || it.toLongOrNull() in storeIds } ?: "all") }
    var query by rememberSaveable { mutableStateOf("") }
    val filters = listOf("all" to "All") + view.stores.map { it.id.toString() to it.name } + listOf("none" to view.otherLabel)
    val inFilter = view.catalog.filter { matches(it, filter, storeIds) }
    val shown = inFilter.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Page(
        snackbar,
        topBar = {
            MainBar("Catalog", status, onSettings = { vm.go(Screen.Settings) }) {
                if (view.catalog.size > 1) TextAction("Find duplicates", {
                    if (status.connection == Connection.Offline) vm.message("That needs a connection.") else vm.findDuplicates()
                })
            }
        },
        fab = { Fab("New item", AppIcons.Plus) { vm.go(Screen.CatalogEdit(null)) } },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = FabSpace)) {
            if (view.catalog.isNotEmpty()) item(key = "head") {
                SearchField(query, { query = it }, "Search ${inFilter.size} item${if (inFilter.size != 1) "s" else ""}", Modifier.padding(start = Gutter, end = Gutter, top = UnderAwning))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    for ((key, label) in filters) {
                        Chip(label, key == filter, { filter = key; vm.catalogFilter = key }, count = view.catalog.count { matches(it, key, storeIds) },
                            leading = if (key == "all") null else ({ Box(Modifier.padding(start = Space.s)) { Dot(storeTint(view, key.toLongOrNull()).ink) } }))
                    }
                }
            }
            if (shown.isEmpty()) item(key = "empty") {
                EmptyState(
                    when {
                        view.catalog.isEmpty() -> "No items yet"
                        inFilter.isNotEmpty() -> "No items match"
                        filter == "none" -> "Every item has a store"
                        else -> "Nothing at ${filters.first { it.first == filter }.second}"
                    },
                )
            }
            items(shown, key = { it.id }) { c ->
                val ranks = c.ranks.filter { it in storeIds }
                ListRow(
                    c.name, Modifier.animateItem(), under = { StoreNames(view, ranks, "No stores yet") },
                    onClick = { vm.go(Screen.CatalogEdit(c.id)) }, trailing = { Chevron() },
                )
            }
        }
    }
}

/** New or edit a catalog item: its name and store ranking (the website's catalog form). */
@Composable
fun CatalogEditScreen(vm: AppViewModel, view: LocalView, itemId: Long?, startName: String, snackbar: SnackbarHostState) {
    val item = itemId?.let { view.catalogById[it] }
    var name by rememberSaveable(itemId, item?.name) { mutableStateOf(item?.name ?: startName) }
    var ranks by remember(itemId, item?.ranks) { mutableStateOf(item?.ranks?.filter { r -> view.stores.any { it.id == r } }.orEmpty()) }
    var merging by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val usedBy = if (item == null) emptyList() else view.recipes.filter { r -> r.ingredients.any { it.catalogId == item.id } }

    Page(
        snackbar,
        topBar = {
            BackBar(if (itemId == null) "New item" else item?.name.orEmpty(), onBack = { vm.back() }) {
                if (item != null && (usedBy.isEmpty() || view.catalog.size > 1)) Box {
                    IconAction(AppIcons.More, "More", { menu = true })
                    AppMenu(menu, { menu = false }) {
                        if (view.catalog.size > 1) MenuItem("Merge with another item", { menu = false; merging = true }, icon = AppIcons.Merge)
                        // An item a recipe uses can't be deleted.
                        if (usedBy.isEmpty()) MenuItem("Delete item", { menu = false; confirmDelete = true }, icon = AppIcons.Trash, danger = true)
                    }
                }
            }
        },
        bottomBar = {
            if (itemId == null || item != null) ActionBar {
                PrimaryButton("Save", busy = busy, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        error = vm.saveCatalogItem(itemId, name, ranks)
                        busy = false
                        if (error == null) vm.back()
                    }
                })
            }
        },
    ) { padding ->
        if (itemId != null && item == null) {
            Box(Modifier.padding(padding)) { EmptyState("This item was deleted") }
            return@Page
        }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) {
            Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                error?.let { Alert(it) }
                Field(name, { name = it }, label = "Name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    FieldLabel("Stores, first choice first")
                    RankPicker(view, ranks) { ranks = it }
                }
            }
            if (usedBy.isNotEmpty()) {
                SectionHeader("Used in", Modifier.padding(start = Gutter, end = Gutter, top = Space.s))
                for (r in usedBy) ListRow(r.name, onClick = { vm.go(Screen.Recipe(r.id)) }, trailing = { Chevron() })
            }
        }
    }
    if (merging && item != null) {
        MergeSheet(vm, view, item, onDismiss = { merging = false }) { kept ->
            merging = false
            if (kept != item.id) vm.replace(Screen.CatalogEdit(kept))
            vm.message("Merged. Recipes and lists that used the other item use this one now.")
        }
    }
    if (confirmDelete && item != null) {
        Confirm("Delete ${item.name} from the catalog?", "Delete", onDismiss = { confirmDelete = false }, onConfirm = {
            scope.launch {
                error = vm.deleteCatalogItem(item.id)
                if (error == null) vm.back()
            }
        })
    }
}

/** Merge this item with another (the website's "Merge with another item"): pick it, and whose name stays. */
@Composable
private fun MergeSheet(vm: AppViewModel, view: LocalView, item: CatalogDto, onDismiss: () -> Unit, onMerged: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var other by remember { mutableStateOf<CatalogDto?>(null) }
    var keepThis by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val others = view.catalog.filter { it.id != item.id && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }

    AppSheet("Merge ${item.name}", onDismiss) {
        error?.let { Alert(it) }
        SearchField(query, { query = it }, "Search ${view.catalog.size - 1} items")
        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
            for (c in others) Choice(c.name, other?.id == c.id) { other = c }
        }
        other?.let { o ->
            Column {
                FieldLabel("Keep the name", Modifier.padding(bottom = Space.xs))
                Choice(item.name, keepThis) { keepThis = true }
                Choice(o.name, !keepThis) { keepThis = false }
            }
        }
        PrimaryButton(
            other?.let { "Merge into ${if (keepThis) item.name else it.name}" } ?: "Merge",
            enabled = other != null && !busy, busy = busy, modifier = Modifier.fillMaxWidth(),
            onClick = { confirm = true },
        )
    }
    val o = other
    if (confirm && o != null) {
        val (keep, gone) = if (keepThis) item to o else o to item
        Confirm("Merge ${gone.name} into ${keep.name}? Recipes and lists will use ${keep.name}, and ${gone.name} is removed.", "Merge", danger = false,
            onDismiss = { confirm = false },
            onConfirm = {
                busy = true
                scope.launch {
                    error = vm.mergeCatalog(keep.id, listOf(gone.id))
                    busy = false
                    if (error == null) onMerged(keep.id)
                }
            })
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(ControlShape).clickable(onClick = onClick).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioDot(selected, onClick)
        Text(text, style = type.titleSmall, color = colors.onSurface)
    }
}

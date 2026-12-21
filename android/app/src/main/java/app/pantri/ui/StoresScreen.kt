package app.pantri.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pantri.data.LocalView
import app.pantri.data.StoreDto
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** The website's stores page: add, rename, drag to reorder, delete. Changes need a connection. */
@Composable
fun StoresScreen(vm: AppViewModel, view: LocalView, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<StoreDto?>(null) }
    var deleting by remember { mutableStateOf<StoreDto?>(null) }
    var order by remember { mutableStateOf(view.stores) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(view.stores) { if (!dragging) order = view.stores }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = order.indexOfFirst { it.id == from.key }
        val b = order.indexOfFirst { it.id == to.key }
        if (a >= 0 && b >= 0) order = order.toMutableList().apply { add(b, removeAt(a)) }
    }
    fun run(block: suspend () -> String?) = scope.launch { error = block() }
    fun add() = run { vm.addStore(newName).also { if (it == null) newName = "" } }

    Page(snackbar, topBar = { BackBar("Stores", onBack = { vm.back() }) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = Space.xxl)) {
            item {
                Column(Modifier.padding(horizontal = Gutter).padding(bottom = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    error?.let { Alert(it) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Field(
                            newName, { newName = it }, Modifier.weight(1f), placeholder = "Store name",
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (newName.isNotBlank()) add() }),
                        )
                        PrimaryButton("Add", enabled = newName.isNotBlank(), onClick = { add() })
                    }
                }
            }
            items(order, key = { it.id }) { store ->
                ReorderableItem(reorder, key = store.id) { lifted ->
                    ListRow(
                        store.name, Modifier.background(if (lifted) colors.surfaceContainerHigh else colors.surface), onClick = { renaming = store },
                        leading = { Box(Modifier.padding(start = Space.m, end = Space.l)) { Dot(storeTint(view, store.id).ink, 14.dp) } },
                        trailing = {
                            IconAction(AppIcons.Trash, "Delete ${store.name}", { deleting = store }, size = 20.dp)
                            Icon(
                                AppIcons.Grip, "Move ${store.name}",
                                Modifier.size(48.dp).padding(14.dp).draggableHandle(
                                    onDragStarted = { dragging = true },
                                    onDragStopped = {
                                        dragging = false
                                        if (order.map { it.id } != view.stores.map { it.id }) run { vm.reorderStores(order.map { it.id }) }
                                    },
                                ),
                                tint = colors.outline,
                            )
                        },
                    )
                }
            }
        }
    }
    renaming?.let { s ->
        var name by remember(s.id) { mutableStateOf(s.name) }
        AppSheet("Rename ${s.name}", { renaming = null }) {
            Field(name, { name = it }, label = "Name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            PrimaryButton("Save", enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                renaming = null
                if (name.trim() != s.name) run { vm.renameStore(s.id, name) }
            })
        }
    }
    deleting?.let { s ->
        val n = view.count(s.id)
        val moves = if (n > 0) " Its $n unchecked item${if (n != 1) "s" else ""} will move to ${view.otherLabel}." else ""
        Confirm("Delete ${s.name}?$moves It will also be removed from every item's store ranking.", "Delete",
            onDismiss = { deleting = null }, onConfirm = { run { vm.deleteStore(s.id) } })
    }
}

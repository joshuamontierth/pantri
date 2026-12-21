package app.pantri.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.lerp
import kotlin.math.roundToInt
import app.pantri.data.Connection
import app.pantri.data.LocalItem
import app.pantri.data.LocalView
import app.pantri.data.SyncStatus
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(vm: AppViewModel, view: LocalView, status: SyncStatus, snackbar: SnackbarHostState) {
    val listIds = view.listIds
    val pager = rememberPagerState(initialPage = vm.listPage().coerceIn(0, listIds.lastIndex)) { listIds.size }
    LaunchedEffect(pager.currentPage) { vm.setListPage(pager.currentPage) }
    val currentStore = listIds.getOrNull(pager.currentPage)
    var editing by remember { mutableStateOf<LocalItem?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Page(
        snackbar,
        topBar = {
            StoreAwning(view, pager, status, onSettings = { vm.go(Screen.Settings) })
        },
        bottomBar = {
            // Scan a shopping list: like the website, only with the reader set up, and it needs a connection.
            val onScan = if (!vm.scanEnabled) null else {
                { if (status.connection == Connection.Offline) vm.message("Reading a list needs a connection.") else scanning = true }
            }
            Tinted(storeTint(view, currentStore)) { QuickAdd(vm, view, currentStore, onScan) }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    vm.refresh()
                    refreshing = false
                }
            },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { listIds.getOrNull(it) ?: -1L }) { page ->
                val store = listIds.getOrNull(page)
                Tinted(storeTint(view, store)) { StoreList(vm, view, store, onEdit = { editing = it }) }
            }
        }
    }

    editing?.let { started ->
        // Follow the item as syncs come in; it may have merged or gone.
        val item = view.items.firstOrNull { it.uiKey == started.uiKey } ?: started
        EditSheet(vm, view, item, onDismiss = { editing = null })
    }
    if (scanning) ScanListSheet(vm, onDismiss = { scanning = false })
}

/** The stores' names along the awning, the open one first. Names and colour both travel with your finger as you swipe. */
@Composable
private fun StoreAwning(view: LocalView, pager: PagerState, status: SyncStatus, onSettings: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val last = view.listIds.lastIndex
    val lefts = remember(view.listIds) { mutableStateMapOf<Int, Float>() }
    fun at() = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, last.toFloat())
    LaunchedEffect(view.listIds) {
        snapshotFlow {
            val i = at().toInt()
            val a = lefts[i]
            if (a == null) null else lerp(a, lefts[i + 1] ?: a, at() - i)
        }.collect { x -> if (x != null) scroll.scrollTo(x.roundToInt()) }
    }
    val tints = view.listIds.map { storeTint(view, it).bar }
    val i = at().toInt()
    Awning(lerp(tints[i], tints[(i + 1).coerceAtMost(last)], at() - i)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val room = maxWidth
            Row(Modifier.horizontalScroll(scroll)) {
                view.listIds.forEachIndexed { n, id ->
                    val on = n == pager.currentPage
                    val fade by animateFloatAsState(if (on) 1f else 0.66f, label = "store")
                    val count = view.count(id)
                    Row(
                        Modifier.onGloballyPositioned { lefts[n] = it.positionInParent().x }.widthIn(min = if (n == last) room else 0.dp)
                            .selectable(on, role = Role.Tab) { scope.launch { pager.animateScrollToPage(n) } }
                            .heightIn(min = 64.dp).padding(start = Gutter, end = Space.xs).alpha(fade),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(view.storeName(id), style = type.headlineLarge, color = colors.onSurface, maxLines = 1)
                        if (count > 0) Text("$count", Modifier.align(Alignment.Top).padding(top = 14.dp), style = type.labelLarge, color = colors.onSurface)
                    }
                }
            }
        }
        SyncPill(status, onSettings)
        IconAction(AppIcons.Gear, "Settings", onSettings)
    }
}

@Composable
private fun StoreList(vm: AppViewModel, view: LocalView, storeId: Long?, onEdit: (LocalItem) -> Unit) {
    val unchecked = view.unchecked(storeId)
    val checked = view.checked(storeId)
    val haptics = LocalHapticFeedback.current
    // While dragging (and until the new order comes back from the data), rows follow dragOrder.
    // It holds keys, not items, so an item checked off meanwhile can't show up twice.
    var dragOrder by remember(storeId) { mutableStateOf<List<String>?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(unchecked)
    fun ordered(): List<LocalItem> {
        val keys = dragOrder ?: return latest
        val byKey = latest.associateBy { it.uiKey }
        return keys.mapNotNull { byKey[it] } + latest.filter { it.uiKey !in keys }
    }
    LaunchedEffect(unchecked) { if (!dragging) dragOrder = null }
    val order = ordered()
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val keys = ordered().map { it.uiKey }.toMutableList()
        val a = keys.indexOf(from.key)
        val b = keys.indexOf(to.key)
        if (a >= 0 && b >= 0) {
            keys.add(b, keys.removeAt(a))
            dragOrder = keys
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = UnderAwning, bottom = Space.xl)) {
        if (unchecked.isEmpty()) {
            item(key = "empty") { Box(Modifier.animateItem()) { EmptyState(if (checked.isEmpty()) "Nothing on ${view.storeName(storeId)}" else "All done") } }
        }
        items(order, key = { it.uiKey }) { item ->
            ReorderableItem(reorderState, key = item.uiKey) { isDragging ->
                ItemRow(
                    item = item,
                    lifted = isDragging,
                    onToggle = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        vm.setChecked(item, true)
                    },
                    onClick = { onEdit(item) },
                    handle = {
                        Icon(
                            AppIcons.Grip, "Move ${item.name}",
                            Modifier.size(48.dp).padding(14.dp).draggableHandle(
                                onDragStarted = {
                                    dragging = true
                                    dragOrder = ordered().map { it.uiKey }
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragStopped = {
                                    dragging = false
                                    val now = ordered()
                                    if (now.map { it.uiKey } != latest.map { it.uiKey }) vm.reorder(storeId, now.map { it.key })
                                    else dragOrder = null
                                },
                            ),
                            tint = colors.outline,
                        )
                    },
                )
            }
        }
        if (checked.isNotEmpty()) {
            item(key = "checked-head") {
                SectionHeader("Checked", Modifier.animateItem().padding(start = Gutter, end = Space.s)) {
                    TextAction("Clear checked", { vm.clearChecked(checked) })
                }
            }
            items(checked, key = { it.uiKey }) { item ->
                Box(Modifier.animateItem()) {
                    ItemRow(item = item, lifted = false, onToggle = { vm.setChecked(item, false) }, onClick = { onEdit(item) }, handle = null)
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: LocalItem, lifted: Boolean, onToggle: () -> Unit, onClick: () -> Unit, handle: (@Composable () -> Unit)?) {
    val bg by animateColorAsState(if (lifted) colors.surfaceContainerHigh else colors.surface, label = "row")
    Row(
        Modifier.fillMaxWidth().shadow(if (lifted) 6.dp else 0.dp, if (lifted) ControlShape else RectangleShape).background(bg)
            .clickable(onClick = onClick).heightIn(min = 56.dp).padding(start = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(item.checked, onToggle, label = item.name)
        Column(Modifier.weight(1f).padding(start = Space.xs, top = Space.s, bottom = Space.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    item.name, Modifier.weight(1f, fill = false), style = type.titleSmall,
                    color = if (item.checked) colors.onSurfaceVariant else colors.onSurface,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (item.pending) Dot(colors.outline, 6.dp) // not on the server yet
            }
            if (item.note.isNotBlank()) Text(item.note, style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.tags.isNotEmpty() && !item.checked) {
                Text("for " + item.tags.joinToString(", "), style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (item.qty.isNotBlank()) Amount(item.qty, on = !item.checked)
        if (handle != null) handle() else Spacer(Modifier.width(Space.s))
    }
}

/** Add an item to the open list. The amount and the add button come out once you start; the scan button makes way. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAdd(vm: AppViewModel, view: LocalView, storeId: Long?, onScan: (() -> Unit)?) {
    var name by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("") }
    val nameFocus = remember { MutableInteractionSource() }
    val qtyFocus = remember { MutableInteractionSource() }
    val inName by nameFocus.collectIsFocusedAsState()
    val inQty by qtyFocus.collectIsFocusedAsState()
    val typed = name.trim()
    val writing = inName || inQty || typed.isNotEmpty() || qty.isNotEmpty()
    val suggestions = remember(typed, view.catalog) {
        if (typed.isEmpty()) emptyList()
        else view.catalog.filter { it.name.contains(typed, ignoreCase = true) && !it.name.equals(typed, ignoreCase = true) }
            .sortedBy { !it.name.startsWith(typed, ignoreCase = true) }
            .take(5)
    }
    // Done typing: with nothing written the bar goes back to how it was.
    val keyboard = WindowInsets.isImeVisible
    val focus = LocalFocusManager.current
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(keyboard) {
        if (wasOpen && !keyboard) focus.clearFocus()
        wasOpen = keyboard
    }
    fun add(n: String, store: Long?) {
        vm.addItem(n, qty, store)
        name = ""
        qty = ""
    }

    Column(Modifier.fillMaxWidth().background(colors.surfaceContainer).navigationBarsPadding().imePadding().readable()) {
        for (s in suggestions) {
            val usual = view.usualStore(s.name)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(end = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.name, Modifier.weight(1f).clickable { add(s.name, storeId) }.padding(start = 28.dp, end = Space.s, top = Space.m, bottom = Space.m),
                    style = type.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (usual != storeId) TextAction(view.storeName(usual), { add(s.name, usual) }, icon = AppIcons.Plus)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(CircleShape).background(colors.surface),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlineField(
                    name, { name = it }, "Add to ${view.storeName(storeId)}", nameFocus, Modifier.weight(1f).padding(start = Space.l),
                    KeyboardCapitalization.Sentences, onDone = { if (typed.isNotEmpty()) add(typed, storeId) },
                )
                AnimatedVisibility(writing, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VerticalDivider(Modifier.height(24.dp), color = colors.outlineVariant)
                        InlineField(
                            qty, { qty = it }, "Qty", qtyFocus, Modifier.width(80.dp).padding(horizontal = Space.m),
                            KeyboardCapitalization.None, onDone = { if (typed.isNotEmpty()) add(typed, storeId) },
                        )
                    }
                }
                // Out of the way while typing, as on the website.
                if (onScan != null && !writing) IconAction(AppIcons.Scan, "Scan a shopping list", onScan, Modifier.padding(end = Space.xs), tint = colors.primary)
            }
            AnimatedVisibility(writing, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                FilledIconButton(
                    onClick = { add(typed, storeId) }, enabled = typed.isNotEmpty(), modifier = Modifier.padding(start = Space.s).size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = barColor, contentColor = Color.White,
                        disabledContainerColor = colors.surfaceContainerHighest, disabledContentColor = colors.onSurfaceVariant,
                    ),
                ) { Icon(AppIcons.Plus, "Add") }
            }
        }
    }
}

@Composable
private fun InlineField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, focus: MutableInteractionSource, modifier: Modifier,
    capitalization: KeyboardCapitalization, onDone: () -> Unit,
) {
    BasicTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, singleLine = true, interactionSource = focus,
        textStyle = type.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = type.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditSheet(vm: AppViewModel, view: LocalView, item: LocalItem, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(item.uiKey) { mutableStateOf(item.name) }
    var qty by remember(item.uiKey) { mutableStateOf(item.qtyText) }
    var note by remember(item.uiKey) { mutableStateOf(item.note) }
    var store by remember(item.uiKey) { mutableStateOf(item.storeId) }
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        then()
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    AppSheet(item.name, onDismiss, sheetState) {
        Field(name, { name = it }, label = "Name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Field(qty, { qty = it }, label = "Quantity", placeholder = "2 lb, 1 1/2 cups")
        Field(note, { note = it }, label = "Note", placeholder = "Brand, size", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            FieldLabel("Store")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                for (id in view.listIds) Chip(view.storeName(id), id == store, { store = id }, leading = { Box(Modifier.padding(start = Space.s)) { Dot(storeTint(view, id).ink) } })
            }
        }
        Row(Modifier.padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            IconAction(AppIcons.Trash, "Delete", { close { vm.deleteItem(item) } }, tint = colors.error)
            PrimaryButton("Save", onClick = { close { vm.saveItem(item, name, qty, note, store) } }, modifier = Modifier.weight(1f), enabled = name.isNotBlank())
        }
    }
}

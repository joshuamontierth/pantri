package app.pantri.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import app.pantri.data.LocalView

/**
 * "Add from your list" (the website's page after scanning a list): check the items, fix what was
 * misread, pick stores. Items in the catalog start at their usual store; a renamed item is matched
 * to the catalog again. Adding needs a connection, as on the website.
 */
@Composable
fun ScanReviewScreen(vm: AppViewModel, view: LocalView, review: ScanReview, snackbar: SnackbarHostState) {
    val focus = LocalFocusManager.current
    val picked = review.rows.filter { it.include }
    val fresh = picked.count { it.isNew(view) }
    val keyboardCrowds = keyboardCrowdsForm()

    Page(
        snackbar,
        topBar = { BackBar("Add from your list", onBack = { vm.closeScanReview() }) },
        bottomBar = {
            if (!keyboardCrowds) ActionBar {
                val perStore = picked.groupingBy { view.storeName(it.store(view)) }.eachCount()
                PrimaryButton(
                    if (picked.isEmpty()) "Add to lists" else "Add ${picked.size} item${if (picked.size == 1) "" else "s"} to lists",
                    sub = perStore.entries.joinToString(", ") { "${it.key} ${it.value}" }.ifEmpty { null },
                    enabled = picked.isNotEmpty() && !review.adding,
                    busy = review.adding,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        focus.clearFocus()
                        vm.addScanned()
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.scaffoldContent(padding, keyboardCrowds).fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
            item {
                Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    review.error?.let { Alert(it) }
                    if (review.notice.isNotEmpty()) Alert(review.notice, kind = "info")
                }
                val all = review.rows.all { it.include }
                SelectAllHeader("Items you need", all) { review.rows.forEach { it.include = !all } }
            }
            items(review.rows, key = { it.key }) { row -> ScanRowItem(view, row) }
            if (fresh > 0) {
                item {
                    val toggle = { review.saveNew = !review.saveNew }
                    ListRow(
                        "Save ${if (fresh == 1) "the new item" else "$fresh new items"} to the catalog", Modifier.padding(top = Space.m),
                        onClick = toggle, leading = { CheckBox(review.saveNew, toggle) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanRowItem(view: LocalView, row: ScanRow) {
    Row(Modifier.fillMaxWidth().padding(start = Space.s, end = Gutter, top = Space.s, bottom = Space.m), verticalAlignment = Alignment.Top) {
        CheckBox(row.include, { row.include = !row.include }, Modifier.padding(top = Space.xs), label = row.name) // level with the name box
        Column(Modifier.weight(1f).padding(start = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                SmallField(row.name, { row.name = it }, "Item", Modifier.weight(1f), bold = true, capitalize = true)
                SmallField(row.qty, { row.qty = it }, "Qty", Modifier.width(96.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                StorePicker(view, row.ranks(view), row.store(view), enabled = row.include) {
                    row.pickedByHand = true
                    row.pickedStore = it
                    row.include = true // picking a store means you want it, as on the website
                }
                if (row.isNew(view)) Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) { Badge("New") }
                if (row.readAs.isNotEmpty()) Text("Written “${row.readAs}”", Modifier.padding(top = 11.dp), style = type.bodyMedium, color = colors.onSurfaceVariant)
                if (row.showOnList()) Text("Already on " + row.onList.joinToString(", "), Modifier.padding(top = 11.dp), style = type.bodyMedium, color = more.warn)
            }
        }
    }
}

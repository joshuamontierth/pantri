package app.pantri.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pantri.data.LocalView

/** Possible duplicates in the catalog (the website's page): pick the name to keep, then merge or not. */
@Composable
fun DuplicatesScreen(vm: AppViewModel, view: LocalView, review: DuplicatesReview, snackbar: SnackbarHostState) {
    val group = review.groups.getOrNull(review.index)
    // Items merged or deleted since the search are left out; a group with fewer than two is passed over.
    val items = group?.items?.filter { it.id in view.catalogById }.orEmpty()
    LaunchedEffect(review.index, items.size) {
        if (group != null && items.size < 2) review.next()
    }
    val keep = review.keep?.takeIf { k -> items.any { it.id == k } } ?: group?.keep?.takeIf { k -> items.any { it.id == k } } ?: items.firstOrNull()?.id
    val included = items.filter { it.id !in review.leftOut || it.id == keep }

    val total = review.groups.size
    Page(
        snackbar,
        topBar = { BackBar("Duplicates", onBack = { vm.closeDuplicates() }) { if (group != null) FieldLabel("${review.index + 1} of $total", Modifier.padding(end = Space.m)) } },
        bottomBar = {
            if (group != null && items.size >= 2) ActionBar {
                TonalButton("Not the same", { vm.decideDuplicates(false, keep ?: 0, emptyList()) }, Modifier.weight(1f).heightIn(min = 56.dp), enabled = !review.busy)
                PrimaryButton(
                    "Merge", busy = review.busy, enabled = !review.busy && keep != null, modifier = Modifier.weight(1f),
                    onClick = { keep?.let { k -> vm.decideDuplicates(true, k, included.map { it.id }.filter { it != k }) } },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) {
            review.error?.let { Alert(it, modifier = Modifier.padding(horizontal = Gutter)) }
            if (group == null || items.size < 2) {
                EmptyState(if (review.groups.isEmpty()) "No duplicates found" else "Merged ${review.merged}" + if (review.skipped > 0) ", kept ${review.skipped} apart" else "") {
                    TonalButton("Back to the catalog", onClick = { vm.closeDuplicates() })
                }
                return@Column
            }
            val progress by animateFloatAsState((review.index + 1) / total.toFloat(), label = "progress")
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(horizontal = Gutter), color = colors.primary, trackColor = colors.surfaceContainerHighest, gapSize = 0.dp, drawStopIndicator = {})
            SectionHeader("Name to keep", Modifier.padding(horizontal = Gutter))
            if (group.reason.isNotBlank()) {
                Text(group.reason, Modifier.padding(horizontal = Gutter).padding(bottom = Space.s), color = colors.onSurfaceVariant, style = type.bodyMedium)
            }
            for (it in items) {
                val isKeep = it.id == keep
                val details = listOfNotNull(
                    it.stores.ifBlank { "No stores yet" },
                    if (it.recipes > 0) "in ${it.recipes} recipe${if (it.recipes == 1) "" else "s"}" else null,
                    if (it.onList) "on a list" else null,
                )
                val on = it.id !in review.leftOut || isKeep
                ListRow(
                    it.name, detail = details.joinToString(", "), onClick = { review.keep = it.id }, leading = { RadioDot(isKeep, { review.keep = it.id }) },
                    // In a group of three or more, any that don't belong can be left out.
                    trailing = if (items.size <= 2) null else {
                        { CheckBox(on, { if (!isKeep) { if (on) review.leftOut.add(it.id) else review.leftOut.remove(it.id) } }, label = "Merge ${it.name}") }
                    },
                )
            }
        }
    }
}

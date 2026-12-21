package app.pantri.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pantri.data.LocalView

/** A row in a list: a name, a detail under it, and something at either end. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    under: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = colors.onSurface,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 56.dp)
            .padding(start = if (leading == null) Gutter else Space.s, end = if (trailing == null) Gutter else Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f).padding(start = if (leading == null) 0.dp else Space.xs, top = Space.s, bottom = Space.s)) {
            Text(title, style = type.titleSmall, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            under?.invoke()
        }
        trailing?.invoke(this)
    }
}

/** The stores an item comes from, best first, each with its colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreNames(view: LocalView, ids: List<Long>, none: String) {
    if (ids.isEmpty()) return Text(none, style = type.bodyMedium, color = colors.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        for (id in ids) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Dot(storeTint(view, id).ink)
            Text(view.storeName(id), style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** "This opens something" at the end of a [ListRow]. */
@Composable
fun Chevron() = Icon(AppIcons.ChevronRight, null, Modifier.padding(end = Space.m).size(20.dp), tint = colors.outline)

/** An amount at the end of a row. */
@Composable
fun Amount(text: String, on: Boolean = true) {
    Text(text, Modifier.padding(start = Space.s, end = Space.m), style = type.labelLarge, color = if (on) colors.onSurface else colors.onSurfaceVariant, maxLines = 1)
}

/** One of a few to choose from. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, count: Int? = null, leading: (@Composable () -> Unit)? = null) {
    val bg by animateColorAsState(if (selected) colors.primaryContainer else colors.surfaceContainerHigh, label = "chip")
    val fg by animateColorAsState(if (selected) colors.onPrimaryContainer else colors.onSurface, label = "chip-text")
    Row(
        modifier.heightIn(min = 44.dp).clip(CircleShape).background(bg).selectable(selected, role = Role.Button, onClick = onClick)
            .padding(start = if (leading != null) Space.s else Space.l, end = Space.l),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        leading?.invoke()
        Text(text, style = type.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = if (count == null) Modifier.weight(1f, fill = false) else Modifier) // chips with counts are in a row that scrolls
        if (count != null) Text("$count", style = type.labelMedium, color = if (selected) fg else colors.onSurfaceVariant)
    }
}

/** What's chosen now, opening a menu of the others. */
@Composable
fun Dropdown(value: String, enabled: Boolean = true, dot: Color? = null, menu: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.heightIn(min = 44.dp).clip(CircleShape).background(colors.surfaceContainerHigh).clickable { open = true }.padding(start = Space.l, end = Space.m),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dot != null) Dot(dot)
            Text(value, style = type.labelLarge, color = if (enabled) colors.onSurface else colors.onSurfaceVariant, maxLines = 1)
            Icon(AppIcons.ChevronDown, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        AppMenu(open, { open = false }) { menu { open = false } }
    }
}

@Composable
fun AppMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, shape = ControlShape, content = content)
}

@Composable
fun MenuItem(text: String, onClick: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, danger: Boolean = false) {
    val tint = if (danger) colors.error else colors.onSurface
    DropdownMenuItem(
        text = { Text(text, style = type.bodyLarge, color = tint) }, onClick = onClick,
        leadingIcon = icon?.let { { Icon(it, null, Modifier.size(20.dp), tint = if (danger) tint else colors.onSurfaceVariant) } },
        contentPadding = PaddingValues(horizontal = Space.l),
    )
}

@Composable
fun MenuLabel(text: String) = FieldLabel(text, Modifier.padding(horizontal = Space.l, vertical = Space.s))

/** Above a list with check boxes: what they're for, and all or none. */
@Composable
fun SelectAllHeader(text: String, all: Boolean, onToggle: () -> Unit) {
    SectionHeader(text, Modifier.padding(start = Gutter, end = Space.s)) { TextAction(if (all) "Select none" else "Select all", onToggle) }
}

/** Tap stores in order of preference; tap again to remove (the website's rank picker). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RankPicker(view: LocalView, ranks: List<Long>, onChange: (List<Long>) -> Unit) {
    val stores = view.stores
    if (stores.isEmpty()) {
        Text("No stores yet", color = colors.onSurfaceVariant, style = type.bodyMedium)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        for (s in stores) {
            val rank = ranks.indexOf(s.id) + 1
            Chip(
                s.name, selected = rank > 0, onClick = { onChange(if (rank > 0) ranks - s.id else ranks + s.id) },
                leading = if (rank == 0) null else {
                    {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(storeTint(view, s.id).bar), contentAlignment = Alignment.Center) {
                            Text("$rank", color = Color.White, style = type.labelMedium)
                        }
                    }
                },
            )
        }
    }
}

/** Something to know before going on: an error, or what just happened. */
@Composable
fun Alert(text: String, kind: String = "error", modifier: Modifier = Modifier) {
    val (bg, fg) = if (kind == "error") colors.errorContainer to colors.onErrorContainer else colors.primaryContainer to colors.onPrimaryContainer
    Text(text, modifier.fillMaxWidth().clip(ControlShape).background(bg).padding(horizontal = Space.l, vertical = Space.m), color = fg, style = type.bodyMedium)
}

/** "Are you sure?" for deletes, like the website's confirm prompts. */
@Composable
fun Confirm(text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLow,
        text = { Text(text, color = colors.onSurface, style = type.bodyLarge) },
        confirmButton = { TextAction(action, { onDismiss(); onConfirm() }, danger = danger) },
        dismissButton = { TextAction("Cancel", onDismiss) },
    )
}

/** A small "Admin" / "Added" tag. */
@Composable
fun Badge(text: String) {
    Text(
        text, Modifier.clip(CircleShape).background(colors.primaryContainer).padding(horizontal = Space.s, vertical = 2.dp),
        color = colors.onPrimaryContainer, style = type.labelSmall,
    )
}

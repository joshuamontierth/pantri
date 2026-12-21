package app.pantri.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pantri.data.Connection
import app.pantri.data.SyncStatus
import kotlinx.coroutines.delay

/**
 * The keyboard is up in a window too short (a phone turned sideways, a half-folded screen) to keep a bar
 * pinned above it and still show the field being typed in. The bar steps aside until the keyboard closes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun keyboardCrowdsForm(): Boolean = WindowInsets.isImeVisible && LocalConfiguration.current.screenHeightDp < 480

/** A Scaffold's content. With the bottom bar stepped aside (see [keyboardCrowdsForm]) it makes room for the keyboard itself. */
fun Modifier.scaffoldContent(padding: PaddingValues, keyboardCrowds: Boolean): Modifier =
    padding(padding).then(if (keyboardCrowds) Modifier.consumeWindowInsets(padding).imePadding() else Modifier)

// ---------- screens ----------

/** Every screen's frame: its bar, what's pinned at the bottom, the floating button and the messages. */
@Composable
fun Page(
    snackbar: SnackbarHostState,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    fab: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = colors.surface,
        topBar = topBar,
        bottomBar = bottomBar,
        floatingActionButton = fab,
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, shape = ControlShape, actionColor = colors.inversePrimary) } },
    ) { padding -> Box(Modifier.fillMaxSize().readable()) { content(padding) } }
}

/** On an open foldable or a tablet, bars run edge to edge and what's in them stays a readable width. */
fun Modifier.readable() = wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 720.dp).fillMaxWidth()

private val BarHeight = 64.dp

/** The top of a tab: its awning with the name, the sync state when there's something to say, and settings. */
@Composable
fun MainBar(title: String, status: SyncStatus, onSettings: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Awning(beet) {
        Text(
            title, Modifier.weight(1f).padding(start = Gutter).semantics { heading() },
            style = type.headlineLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        SyncPill(status, onSettings)
        actions()
        IconAction(AppIcons.Gear, "Settings", onSettings)
    }
}

/** What goes on an awning, in white. */
@Composable
fun Awning(color: Color, content: @Composable RowScope.() -> Unit) = OnAwning {
    Row(
        Modifier.fillMaxWidth().awning(color).statusBarsPadding().readable().padding(end = Space.s).heightIn(min = BarHeight),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** Space under an awning for its scallops. */
val UnderAwning = 20.dp

/** The top of the screens below a tab. */
@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(colors.surface).statusBarsPadding().readable().padding(horizontal = Space.s).heightIn(min = BarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(AppIcons.Back, "Back", onBack, tint = colors.onSurface)
        Text(
            title, Modifier.weight(1f).padding(horizontal = Space.xs).semantics { heading() },
            style = type.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** Offline, or changes that have been waiting a moment. Quiet while everything is fine; Settings has the details. */
@Composable
fun SyncPill(status: SyncStatus, onClick: () -> Unit) {
    val offline = status.connection == Connection.Offline
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(status.pending > 0) {
        slow = false
        if (status.pending > 0) {
            delay(1_200) // most changes are sent before anyone could read a word about it
            slow = true
        }
    }
    AnimatedVisibility(offline || slow, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = onClick).padding(horizontal = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(if (offline) AppIcons.CloudOff else AppIcons.Refresh, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            val waiting = if (status.pending > 0) " ${status.pending}" else ""
            Text(if (offline) "Offline$waiting" else "Syncing", style = type.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    Tab(Screen.Lists, "Lists", AppIcons.List), Tab(Screen.Meals, "Meals", AppIcons.Calendar),
    Tab(Screen.Recipes, "Recipes", AppIcons.Book), Tab(Screen.Catalog, "Catalog", AppIcons.Jar),
)

val NavBarHeight = 64.dp

/** The four tabs along the bottom. */
@Composable
fun NavBar(current: Screen, onTab: (Screen) -> Unit) {
    NavigationBar(
        Modifier.height(NavBarHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        containerColor = colors.surfaceContainer, tonalElevation = 0.dp,
    ) {
        for (t in Tabs) {
            NavigationBarItem(
                selected = t.screen == current, onClick = { onTab(t.screen) },
                icon = { Icon(t.icon, null, Modifier.size(24.dp)) }, label = { Text(t.label, style = type.labelSmall, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onSurface, selectedTextColor = colors.onSurface, indicatorColor = colors.surfaceContainerHighest,
                    unselectedIconColor = colors.onSurfaceVariant, unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}

/** The tabs down the side of a wide window (an open foldable, a phone turned sideways). */
@Composable
fun NavRail(current: Screen, onTab: (Screen) -> Unit) {
    NavigationRail(containerColor = beet) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically)) {
            for (t in Tabs) {
                NavigationRailItem(
                    selected = t.screen == current, onClick = { onTab(t.screen) },
                    icon = { Icon(t.icon, null, Modifier.size(24.dp)) }, label = { Text(t.label, style = type.labelSmall, maxLines = 1) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = Color.White, selectedTextColor = Color.White, indicatorColor = Color.White.copy(alpha = 0.2f),
                        unselectedIconColor = Color.White.copy(alpha = 0.86f), unselectedTextColor = Color.White.copy(alpha = 0.86f),
                    ),
                )
            }
        }
    }
}

/** What a screen is waiting for you to do, pinned at the bottom above the keyboard. */
@Composable
fun ActionBar(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding().imePadding().readable().padding(horizontal = Gutter, vertical = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** A tab's one main action. */
@Composable
fun Fab(text: String, icon: ImageVector, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick, containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shape = MaterialTheme.shapes.large,
        elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 3.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Spacer(Modifier.width(Space.s))
        Text(text, style = type.labelLarge)
    }
}

/** Room at the end of a list so its last row isn't under the [Fab]. */
val FabSpace = 96.dp

/** A sheet from the bottom: its title, then whatever it's for. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    AppSheet(title, onDismiss, rememberModalBottomSheetState(skipPartiallyExpanded = true), content)

/** With its state, for a sheet that closes itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(title: String, onDismiss: () -> Unit, state: SheetState, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state, containerColor = colors.surfaceContainerLow,
        dragHandle = { Box(Modifier.padding(vertical = Space.m).size(32.dp, 4.dp).clip(CircleShape).background(colors.outlineVariant)) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Gutter).padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            Text(title, Modifier.semantics { heading() }, style = type.headlineSmall, color = colors.onSurface)
            content()
        }
    }
}

// ---------- text ----------

/** A heading inside a screen, with an optional action at its end. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = Space.l).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = type.titleMedium, color = colors.onSurface)
        trailing()
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = type.labelMedium, color = colors.onSurfaceVariant)
}

@Composable
fun EmptyState(title: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Text(title, style = type.titleMedium, color = colors.onSurfaceVariant)
        action()
    }
}

// ---------- buttons ----------

val RoundedPill = CircleShape

/** The main thing to do. [sub] is for what it's about to do ("Costco 3, Walmart 1"). */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, sub: String? = null) {
    Button(
        onClick = onClick, enabled = enabled && !busy, modifier = modifier.heightIn(min = 56.dp), shape = RoundedPill,
        colors = ButtonDefaults.buttonColors(
            containerColor = barColor, contentColor = Color.White,
            disabledContainerColor = if (busy) barColor else colors.surfaceContainerHighest,
            disabledContentColor = if (busy) Color.White else colors.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = Space.xl, vertical = Space.s),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, style = type.labelLarge)
                if (sub != null) Text(sub, style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Anything else to do. */
@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedPill, enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) colors.errorContainer else colors.surfaceContainerHigh,
            contentColor = if (danger) colors.onErrorContainer else colors.onSurface,
            disabledContainerColor = colors.surfaceContainerHigh, disabledContentColor = colors.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(start = if (icon != null) Space.l else 20.dp, end = 20.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(Space.s))
        }
        Text(text, style = type.labelLarge, maxLines = 1)
    }
}

/** An action in words, for the end of a heading or a row. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, icon: ImageVector? = null) {
    TextButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedPill, contentPadding = PaddingValues(horizontal = Space.m),
        colors = ButtonDefaults.textButtonColors(contentColor = if (danger) colors.error else colors.primary),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = type.labelLarge, maxLines = 1)
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = colors.onSurfaceVariant, size: Dp = 24.dp) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) { Icon(icon, label, Modifier.size(size), tint = tint) }
}

// ---------- fields ----------

@Composable
private fun fieldColors(container: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = colors.primary, unfocusedBorderColor = Color.Transparent,
    focusedContainerColor = container, unfocusedContainerColor = container,
    focusedPlaceholderColor = colors.onSurfaceVariant, unfocusedPlaceholderColor = colors.onSurfaceVariant,
    cursorColor = colors.primary,
)

@Composable
fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    icon: ImageVector? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean = true,
    minLines: Int = 1,
    textStyle: TextStyle = type.bodyLarge,
    labelTrailing: @Composable () -> Unit = {},
) {
    Column(modifier) {
        if (label != null) {
            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                FieldLabel(label)
                labelTrailing()
            }
        }
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
            placeholder = placeholder?.let { { Text(it, style = textStyle, maxLines = if (singleLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis) } },
            leadingIcon = icon?.let { { Icon(it, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant) } },
            keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, visualTransformation = visualTransformation,
            singleLine = singleLine, minLines = minLines, textStyle = textStyle.copy(color = colors.onSurface),
            shape = ControlShape, colors = fieldColors(colors.surfaceContainerHigh),
        )
    }
}

/** Search, at the top of a list. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, onValueChange, modifier.fillMaxWidth(), singleLine = true, shape = RoundedPill, colors = fieldColors(colors.surfaceContainerHigh),
        textStyle = type.bodyLarge.copy(color = colors.onSurface),
        placeholder = { Text(placeholder, style = type.bodyLarge, maxLines = 1) },
        leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant) },
        trailingIcon = if (value.isEmpty()) null else { { IconAction(AppIcons.Close, "Clear search", { onValueChange("") }, size = 18.dp) } },
        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
    )
}

// ---------- marks ----------

/** The check box, for "got it" and for choosing. Fills with blue. */
@Composable
fun CheckBox(checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    Box(
        modifier.size(48.dp).clip(CircleShape).toggleable(checked, role = Role.Checkbox, onValueChange = { onClick() })
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) { CheckMark(checked) }
}

@Composable
fun CheckMark(checked: Boolean, size: Dp = 24.dp) {
    val fill by animateColorAsState(if (checked) colors.primary else Color.Transparent, label = "fill")
    val edge by animateColorAsState(if (checked) colors.primary else colors.outline, label = "edge")
    val tick by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "tick")
    Box(Modifier.size(size).clip(MarkShape).background(fill).border(2.dp, edge, MarkShape), contentAlignment = Alignment.Center) {
        if (tick > 0.01f) Icon(AppIcons.Check, null, Modifier.size(size * 0.7f).scale(tick), tint = colors.onPrimary)
    }
}

/** A round choice, to match the check boxes. */
@Composable
fun RadioDot(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ring by animateColorAsState(if (selected) colors.primary else colors.outline, label = "ring")
    val dot by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "dot")
    Box(modifier.size(48.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(24.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(12.dp).scale(dot).clip(CircleShape).background(colors.primary))
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

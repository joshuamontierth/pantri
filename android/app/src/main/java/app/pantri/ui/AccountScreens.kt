package app.pantri.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.pantri.BuildConfig
import app.pantri.data.Connection
import app.pantri.data.SyncStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val noAutocorrect = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None)

/** Log in, or create an account (the website's login and signup pages). */
@Composable
fun SetupScreen(vm: AppViewModel) {
    var signingUp by rememberSaveable { mutableStateOf(false) }
    var server by rememberSaveable { mutableStateOf(vm.serverUrl.ifEmpty { BuildConfig.SERVER_URL }) }
    var username by rememberSaveable { mutableStateOf(vm.username) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            error = vm.login(server, username, password, if (signingUp) confirm else null)
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().background(colors.surface).navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.zIndex(1f)) { Awning(beet) { Text("Pantri", Modifier.padding(start = Space.xl, top = Space.xxl, bottom = Space.l), style = type.displayLarge, color = colors.onSurface) } }
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.xl).padding(top = Space.xxl, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            error?.let { Alert(it) }
            Field(
                server, { server = it }, label = "Server", placeholder = AppViewModel.EXAMPLE_SERVER,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            )
            Field(username, { username = it }, label = "Username", keyboardOptions = noAutocorrect.copy(imeAction = ImeAction.Next))
            Field(
                password, { password = it }, label = "Password", placeholder = if (signingUp) "At least 8 characters" else null,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (signingUp) ImeAction.Next else ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
            )
            if (signingUp) {
                Field(
                    confirm, { confirm = it }, label = "Confirm password", visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                )
            }
            PrimaryButton(
                if (signingUp) "Sign up" else "Log in", onClick = ::submit, busy = busy, modifier = Modifier.fillMaxWidth().padding(top = Space.s),
                enabled = server.isNotBlank() && username.isNotBlank() && password.isNotEmpty() && (!signingUp || confirm.isNotEmpty()),
            )
            TextAction(if (signingUp) "Log in instead" else "Create an account", { signingUp = !signingUp; error = null }, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** A form or menu that scrolls. */
@Composable
private fun ScrollPage(title: String, onBack: (() -> Unit)?, snackbar: SnackbarHostState = remember { SnackbarHostState() }, content: @Composable ColumnScope.() -> Unit) {
    Page(
        snackbar,
        topBar = {
            if (onBack != null) BackBar(title, onBack)
            else Awning(beet) { Text(title, Modifier.padding(horizontal = Gutter), style = type.headlineLarge, color = colors.onSurface) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(top = if (onBack == null) UnderAwning else 0.dp, bottom = Space.xxl), content = content)
    }
}

/** A field and its button on one line. */
@Composable
private fun InlineForm(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Change password; forced after an admin reset (then nothing else is possible until it's done). */
@Composable
fun ChangePasswordScreen(vm: AppViewModel, forced: Boolean) {
    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ScrollPage(if (forced) "Choose a new password" else "Change password", if (forced) null else ({ vm.back() })) {
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(Space.l)) {
            if (forced) Alert("An admin reset your password. Choose a new one to continue.", kind = "info")
            error?.let { Alert(it) }
            val pw = KeyboardOptions(keyboardType = KeyboardType.Password)
            if (!forced) Field(current, { current = it }, label = "Current password", visualTransformation = PasswordVisualTransformation(), keyboardOptions = pw)
            Field(password, { password = it }, label = "New password", visualTransformation = PasswordVisualTransformation(), keyboardOptions = pw)
            Field(confirm, { confirm = it }, label = "Confirm new password", visualTransformation = PasswordVisualTransformation(), keyboardOptions = pw)
            PrimaryButton("Save password", busy = busy, enabled = password.isNotEmpty() && confirm.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = Space.s), onClick = {
                busy = true
                scope.launch {
                    error = vm.changePassword(current, password, confirm)
                    busy = false
                }
            })
            if (forced) TextAction("Log out", { vm.logout() }, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** The website's households page: invites, your households, and making a new one. */
@Composable
fun HouseholdsScreen(vm: AppViewModel, canGoBack: Boolean) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    val me = vm.me
    LaunchedEffect(Unit) { vm.refreshMe() }
    ScrollPage("Households", if (canGoBack) ({ vm.back() }) else null) {
        error?.let { Alert(it, modifier = Modifier.padding(horizontal = Gutter)) }
        val invites = me?.invites.orEmpty()
        if (invites.isNotEmpty()) {
            Section("Invites")
            for (inv in invites) {
                ListRow(inv.household, detail = "from ${inv.invitedBy ?: "someone"}", trailing = {
                    TextAction("Decline", { scope.launch { error = vm.declineInvite(inv.id) } })
                    PrimaryButton("Join", onClick = { scope.launch { error = vm.acceptInvite(inv.id) } }, modifier = Modifier.padding(end = Space.m))
                })
            }
        }
        if (vm.households.isNotEmpty()) {
            if (invites.isNotEmpty()) Section("Yours")
            for (h in vm.households) {
                ListRow(h.name, onClick = { vm.chooseHousehold(h) }, trailing = {
                    if (h.role == "admin") Badge("Admin")
                    Spacer(Modifier.width(Space.s))
                    Chevron()
                })
            }
        } else if (invites.isEmpty()) {
            Text(
                buildAnnotatedString {
                    append("Create a household, or ask someone to invite your username, ")
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.onSurface)) { append(vm.username) }
                    append(".")
                },
                Modifier.padding(horizontal = Gutter), color = colors.onSurfaceVariant, style = type.bodyMedium,
            )
        }
        Section("New household")
        InlineForm {
            Field(name, { name = it }, Modifier.weight(1f), placeholder = "Home", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            PrimaryButton("Create", enabled = name.isNotBlank(), onClick = { scope.launch { error = vm.createHousehold(name) } })
        }
        if (!canGoBack) TextAction("Log out", { vm.logout() }, Modifier.padding(start = Space.s, top = Space.xl))
    }
}

/** The website's account page. */
@Composable
fun AccountScreen(vm: AppViewModel) {
    ScrollPage(vm.username, { vm.back() }) {
        ListRow("Households", onClick = { vm.go(Screen.Households) }, trailing = { Amount("${vm.households.size}", on = false); Chevron() })
        ListRow("Change password", onClick = { vm.go(Screen.ChangePassword) }, trailing = { Chevron() })
        LogoutRow(vm)
        ListRow("Server", Modifier.padding(top = Space.xl), detail = vm.serverUrl)
        ListRow("Version", detail = BuildConfig.VERSION_NAME)
    }
}

@Composable
private fun LogoutRow(vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    ListRow("Log out", titleColor = colors.error, onClick = { if (vm.pendingCount() > 0) confirm = true else vm.logout() })
    if (confirm) LogoutConfirm(vm) { confirm = false }
}

@Composable
private fun LogoutConfirm(vm: AppViewModel, onDismiss: () -> Unit) {
    val n = vm.pendingCount()
    Confirm(
        "Log out? $n change${if (n == 1) " hasn't" else "s haven't"} reached the server yet and will be lost.",
        "Log out", onConfirm = { vm.logout() }, onDismiss = onDismiss,
    )
}

private fun ago(ms: Long?, now: Long): String {
    if (ms == null) return "not yet"
    val s = (now - ms) / 1000
    return when {
        s < 10 -> "just now"
        s < 60 -> "${s}s ago"
        s < 3600 -> "${s / 60} min ago"
        s < 86400 -> "${s / 3600} h ago"
        else -> "${s / 86400} days ago"
    }
}

@Composable
private fun Section(title: String) = SectionHeader(title, Modifier.padding(start = Gutter, end = Gutter, top = Space.s))

/** The website's settings page (stores, households, members, invites, account, leave/delete), plus sync. */
@Composable
fun SettingsScreen(vm: AppViewModel, status: SyncStatus, snackbar: SnackbarHostState) {
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmLeave by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Long?>(null) }
    var resetting by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(vm.householdId) { vm.loadHouseholdSettings() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            now = System.currentTimeMillis()
        }
    }
    val hs = vm.householdSettings
    val isAdmin = hs?.role == "admin"
    val current = vm.households.firstOrNull { it.id == vm.householdId }
    fun act(block: suspend () -> String?) = scope.launch { error = block() }

    ScrollPage(hs?.household?.name ?: current?.name ?: "Settings", { vm.back() }, snackbar) {
        error?.let { Alert(it, modifier = Modifier.padding(horizontal = Gutter)) }
        ListRow("Stores", onClick = { vm.go(Screen.Stores) }, trailing = { Chevron() })
        ListRow("Weeks start on", trailing = {
            WeekStartPicker(vm.view.value?.weekStart ?: 5) { day ->
                act { vm.setWeekStart(day).also { if (it == null) vm.message("Weeks start on ${WEEKDAYS[day]} now.") } }
            }
            Spacer(Modifier.width(Space.m))
        })

        HomeAddress(vm)

        Section("Households")
        for (h in vm.households) {
            val on = h.id == vm.householdId
            ListRow(h.name, onClick = { if (!on) vm.chooseHousehold(h) }, trailing = {
                if (on) Icon(AppIcons.Check, "Open now", Modifier.padding(end = Space.m).size(20.dp), tint = colors.primary) else Chevron()
            })
        }
        val invites = vm.me?.invites?.size ?: 0
        ListRow("New household or invites", onClick = { vm.go(Screen.Households) }, trailing = {
            if (invites > 0) Badge("$invites")
            Spacer(Modifier.width(Space.s))
            Chevron()
        })

        if (hs == null) {
            if (status.connection == Connection.Offline) Text(NEEDS_CONNECTION, Modifier.padding(horizontal = Gutter, vertical = Space.l), color = colors.onSurfaceVariant, style = type.bodyMedium)
            else CircularProgressIndicator(Modifier.padding(Space.xl).size(24.dp).align(Alignment.CenterHorizontally), color = colors.primary, strokeWidth = 2.dp)
        } else {
            if (isAdmin) {
                Section("Household name")
                var name by remember(hs.household.name) { mutableStateOf(hs.household.name) }
                InlineForm {
                    Field(name, { name = it }, Modifier.weight(1f), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    TonalButton("Rename", onClick = { act { vm.renameHousehold(name) } })
                }
            }

            Section("Members")
            for (m in hs.members) {
                var menu by remember(m.id) { mutableStateOf(false) }
                ListRow(m.username, detail = if (m.isMe) "You" else null, trailing = {
                    if (m.role == "admin") Badge("Admin")
                    if (isAdmin && !m.isMe) Box {
                        IconAction(AppIcons.More, "Manage ${m.username}", { menu = true })
                        AppMenu(menu, { menu = false }) {
                            MenuItem(if (m.role == "admin") "Make regular member" else "Make admin", { menu = false; act { vm.setRole(m.id, if (m.role == "admin") "member" else "admin") } })
                            MenuItem("Reset password", { menu = false; resetting = m.id })
                            MenuItem("Remove from household", { menu = false; removing = m.id }, danger = true)
                        }
                    } else Spacer(Modifier.width(Space.m))
                })
            }
            if (isAdmin) {
                for (inv in hs.invites) ListRow(inv.username, detail = "Invited", trailing = { TextAction("Cancel", { act { vm.cancelInvite(inv.id) } }) })
                var who by remember { mutableStateOf("") }
                InlineForm {
                    Field(who, { who = it }, Modifier.weight(1f), placeholder = "Username to invite", keyboardOptions = noAutocorrect)
                    PrimaryButton("Invite", enabled = who.isNotBlank(), onClick = { act { vm.inviteMember(who).also { if (it == null) who = "" } } })
                }
            }
        }

        // The app's own part: syncing (the website shows this as the "Offline" pill).
        Section("Sync")
        val (dot, line) = when (status.connection) {
            Connection.Live, Connection.Online -> more.success to "Connected"
            Connection.Offline -> more.warn to "Can't reach the server"
            Connection.Connecting -> colors.outline to "Connecting"
        }
        val waiting = if (status.pending == 0) "" else "${status.pending} change${if (status.pending == 1) "" else "s"} waiting, "
        ListRow(line, detail = "${waiting}last synced ${ago(status.lastSynced, now)}".replaceFirstChar { it.uppercase() }, trailing = {
            Dot(dot)
            Spacer(Modifier.width(Space.m))
        })
        Row(Modifier.padding(horizontal = Gutter, vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TonalButton(if (syncing) "Syncing" else "Sync now", icon = AppIcons.Refresh, onClick = {
                if (!syncing) scope.launch {
                    syncing = true
                    vm.refresh()
                    syncing = false
                }
            })
            TonalButton("Open the website", icon = AppIcons.External, onClick = { runCatching { uri.openUri(vm.webUrl("/h/${vm.householdId}/settings")) } })
        }

        Section("Account")
        ListRow(vm.username, onClick = { vm.go(Screen.Account) }, trailing = { Chevron() })
        LogoutRow(vm)

        if (hs != null) {
            Spacer(Modifier.size(Space.xl))
            if (hs.members.size > 1) ListRow("Leave household", titleColor = colors.error, onClick = { confirmLeave = true })
            if (isAdmin) ListRow("Delete household", titleColor = colors.error, onClick = { deleting = true })
        }
    }
    if (deleting && hs != null) {
        var typed by remember { mutableStateOf("") }
        AppSheet("Delete ${hs.household.name}", { deleting = false }) {
            Text("Deletes all of its lists, stores, catalog and recipes, for everyone in it.", style = type.bodyMedium, color = colors.onSurfaceVariant)
            Field(typed, { typed = it }, label = "Type ${hs.household.name} to confirm", keyboardOptions = noAutocorrect)
            TonalButton("Delete household", danger = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), onClick = {
                deleting = false
                act { vm.leaveOrDelete(typed) }
            })
        }
    }
    resetting?.let { id ->
        val m = hs?.members?.firstOrNull { it.id == id } ?: return@let
        var temp by remember(id) { mutableStateOf("") }
        AppSheet("Reset ${m.username}'s password", { resetting = null }) {
            Field(temp, { temp = it }, label = "Temporary password", keyboardOptions = noAutocorrect)
            PrimaryButton("Reset password", enabled = temp.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                resetting = null
                act { vm.resetPassword(id, temp) }
            })
        }
    }
    if (confirmLeave && hs != null) {
        Confirm("Leave ${hs.household.name}? You'll need a new invite to come back.", "Leave",
            onDismiss = { confirmLeave = false }, onConfirm = { act { vm.leaveOrDelete(null) } })
    }
    removing?.let { id ->
        val m = hs?.members?.firstOrNull { it.id == id }
        if (m != null && hs != null) {
            Confirm("Remove ${m.username} from ${hs.household.name}?", "Remove", onDismiss = { removing = null }, onConfirm = { act { vm.removeMember(id) } })
        }
    }
}


private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** The meal calendar's first day, for the whole household (like the website). */
@Composable
private fun WeekStartPicker(current: Int, onPick: (Int) -> Unit) {
    Dropdown(WEEKDAYS.getOrElse(current) { "Saturday" }) { close ->
        for (day in listOf(6, 0, 1, 2, 3, 4, 5)) {
            MenuItem(WEEKDAYS[day], {
                close()
                if (day != current) onPick(day)
            })
        }
    }
}

/** Where home is: opening the app there starts on Recipes, anywhere else on Lists. Kept on this phone only. */
@Composable
private fun HomeAddress(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    var address by remember(vm.homeAddress) { mutableStateOf(vm.homeAddress) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] != true) error = "Allow precise location for Pantri to open on Recipes at home."
    }
    fun save() {
        busy = true
        error = null
        scope.launch {
            error = vm.saveHomeAddress(address)
            busy = false
            // Only now is there a use for it. (Android asks for both and offers "approximate"; it has to be precise.)
            if (error == null && vm.homeAddress.isNotEmpty()) {
                ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
    }
    Section("Open on Recipes at home")
    Column(Modifier.padding(horizontal = Gutter).padding(bottom = Space.s)) { error?.let { Alert(it) } }
    InlineForm {
        Field(address, { address = it }, Modifier.weight(1f), placeholder = "Home address", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (address.trim() != vm.homeAddress) save() }))
        PrimaryButton("Save", busy = busy, enabled = address.trim() != vm.homeAddress, onClick = ::save)
    }
}

package app.pantri

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import android.app.Activity
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalView as LocalRootView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pantri.data.Connection
import app.pantri.data.LocalView
import app.pantri.data.SyncStatus
import app.pantri.ui.*

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PantriTheme { AppRoot(vm) } }
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.returned()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.left()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** A recipe link or photos shared from another app (Chrome, Photos...). */
    private fun handleShare(intent: Intent?) {
        intent ?: return
        val photos = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                streamExtra(intent)?.let(photos::add)
                if (photos.isEmpty() && intent.getStringExtra(Intent.EXTRA_TEXT) == null) return
            }
            Intent.ACTION_SEND_MULTIPLE -> photos += streamsExtra(intent)
            else -> return
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        vm.share(text, if (intent.type?.startsWith("image/") == true) photos else emptyList())
    }

    @Suppress("DEPRECATION")
    private fun streamExtra(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamsExtra(intent: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
}

@Composable
private fun AppRoot(vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            val label = msg.actionLabel ?: if (msg.undo != null) "Undo" else null
            val result = snackbar.showSnackbar(
                msg.text,
                actionLabel = label,
                duration = if (label != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                msg.undo?.let(vm::undo)
                msg.action?.invoke()
            }
        }
    }
    // White clock and battery over an awning.
    val dark = isSystemInDarkTheme()
    val underAwning = !vm.loggedIn || vm.mustChangePassword || vm.householdId < 0 || (vm.screen.isTab && !vm.starting)
    val root = LocalRootView.current
    SideEffect {
        (root.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, root).isAppearanceLightStatusBars = !dark && !underAwning }
    }
    Box(Modifier.fillMaxSize().background(colors.surface)) {
        when {
            !vm.loggedIn -> SetupScreen(vm)
            vm.mustChangePassword -> ChangePasswordScreen(vm, forced = true)
            vm.householdId < 0 -> HouseholdsScreen(vm, canGoBack = false)
            vm.starting -> Unit // a moment, to see whether this is home
            else -> MainScreens(vm, snackbar)
        }
        vm.reading?.let { ReadingOverlay(it) }
    }
}

@Composable
private fun MainScreens(vm: AppViewModel, snackbar: SnackbarHostState) {
    val view by vm.view.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    BackHandler(enabled = vm.stack.size > 1) {
        when (vm.screen) {
            Screen.Editor -> vm.closeEditor()
            Screen.ScanReview -> vm.closeScanReview()
            Screen.Duplicates -> vm.closeDuplicates()
            else -> vm.back()
        }
    }

    if (vm.householdGone) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = colors.surfaceContainerLow,
            title = { Text("Household unavailable", style = type.headlineSmall) },
            text = { Text("It was deleted, or you're no longer a member.") },
            confirmButton = { TextAction("Pick another", { vm.forgetHousehold() }) },
        )
    }

    val snack = snackbar
    val place = Place(vm.stack.size, vm.screen)
    val saved = rememberSaveableStateHolder()
    val seen = remember { mutableSetOf<String>() }
    fun key(depth: Int, screen: Screen) = "${vm.householdId}/$depth/$screen"
    val live = vm.stack.mapIndexed { i, s -> key(i + 1, s) }
    LaunchedEffect(live) {
        // Screens still under the open one come back as they were (scrolled, searched); the others start fresh.
        for (k in seen.toList()) if (k !in live) {
            saved.removeState(k)
            seen.remove(k)
        }
    }

    @Composable
    fun show(depth: Int, screen: Screen) {
        val k = key(depth, screen)
        seen.add(k)
        saved.SaveableStateProvider(k) { ScreenContent(vm, screen, view, status, snack) }
    }

    AnimatedContent(
        place, Modifier.fillMaxSize().background(colors.surface),
        transitionSpec = {
            // Going in slides from the right, coming back from the left; both short.
            val way = targetState.depth.compareTo(initialState.depth)
            (fadeIn(tween(200, 40)) + slideInHorizontally(tween(260, easing = LinearOutSlowInEasing)) { way * it / 12 })
                .togetherWith(fadeOut(tween(90))).using(null)
        },
        contentKey = { if (it.screen.isTab) "tabs" else "${it.depth}/${it.screen}" }, label = "screen",
    ) { at ->
        if (at.screen.isTab) {
            val wide = LocalConfiguration.current.screenWidthDp >= 600
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Row(Modifier.fillMaxSize()) {
                if (wide) NavRail(at.screen, vm::tab)
                Column(Modifier.weight(1f)) {
                    // The keyboard opens over the tabs along the bottom, so what's above only makes room for the rest of it.
                    Box(Modifier.weight(1f).then(if (wide) Modifier else Modifier.consumeWindowInsets(PaddingValues(bottom = NavBarHeight + bottom)))) {
                        AnimatedContent(
                            at.screen, transitionSpec = { fadeIn(tween(150, 30)).togetherWith(fadeOut(tween(70))).using(null) }, label = "tab",
                        ) { tab -> show(1, tab) }
                    }
                    if (!wide) NavBar(at.screen, vm::tab)
                }
            }
        } else {
            show(at.depth, at.screen)
        }
    }
}

private data class Place(val depth: Int, val screen: Screen)

private val Screen.isTab get() = this == Screen.Lists || this == Screen.Meals || this == Screen.Recipes || this == Screen.Catalog

/** The last thing [value] was, so a screen on its way out still has something to show. */
@Composable
private fun <T : Any> held(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null && last.value !== value) last.value = value
    return value ?: last.value
}

@Composable
private fun ScreenContent(vm: AppViewModel, screen: Screen, view: LocalView?, status: SyncStatus, snackbar: SnackbarHostState) {
    // Screens that don't need the household's copy.
    when (screen) {
        Screen.Settings -> return SettingsScreen(vm, status, snackbar)
        Screen.Households -> return HouseholdsScreen(vm, canGoBack = true)
        Screen.Account -> return AccountScreen(vm)
        Screen.ChangePassword -> return ChangePasswordScreen(vm, forced = false)
        else -> Unit
    }
    if (view == null) {
        // First launch for this household: nothing saved on the phone yet.
        Page(snackbar, topBar = { MainBar("Pantri", status, { vm.go(Screen.Settings) }) }) { padding -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
            if (status.connection == Connection.Offline) {
                EmptyState("Can't reach the server") { TonalButton("Settings", { vm.go(Screen.Settings) }) }
            } else {
                CircularProgressIndicator(Modifier.size(36.dp), color = colors.primary)
            }
        } }
        return
    }
    val editor = held(vm.editor)
    val scan = held(vm.scanReview)
    val duplicates = held(vm.duplicates)
    val gone = when (screen) {
        Screen.Editor -> vm.editor == null
        Screen.ScanReview -> vm.scanReview == null
        Screen.Duplicates -> vm.duplicates == null
        else -> false
    }
    LaunchedEffect(gone) { if (gone && vm.screen == screen) vm.back() }

    when (screen) {
        Screen.Lists -> ListsScreen(vm, view, status, snackbar)
        Screen.Meals -> MealsScreen(vm, view, status, snackbar)
        Screen.Recipes -> RecipesScreen(vm, view, status, snackbar)
        Screen.Catalog -> CatalogScreen(vm, view, status, snackbar)
        is Screen.Recipe -> RecipeScreen(vm, view, screen.id, snackbar)
        is Screen.PlanChoose -> PlanChooseScreen(vm, view, screen.preselected, snackbar)
        is Screen.Plan -> PlanScreen(vm, view, screen.recipeIds, screen.multipliers, snackbar)
        is Screen.CatalogEdit -> CatalogEditScreen(vm, view, screen.itemId, screen.name, snackbar)
        Screen.Stores -> StoresScreen(vm, view, snackbar)
        Screen.Editor -> editor?.let { EditorScreen(vm, view, it, snackbar) }
        Screen.ScanReview -> scan?.let { ScanReviewScreen(vm, view, it, snackbar) }
        Screen.Duplicates -> duplicates?.let { DuplicatesScreen(vm, view, it, snackbar) }
        else -> Unit
    }
}

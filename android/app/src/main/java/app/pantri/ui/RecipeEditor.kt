package app.pantri.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.pantri.data.LocalView
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** New or edit a recipe (the website's recipe form). Saving needs a connection, as on the website. */
@Composable
fun EditorScreen(vm: AppViewModel, view: LocalView, ed: EditorState, snackbar: SnackbarHostState) {
    var importing by remember { mutableStateOf(false) }
    val known = remember(view.catalog) { view.catalog.map { it.name.lowercase() }.toSet() }
    val keyboardCrowds = keyboardCrowdsForm()

    Page(
        snackbar,
        topBar = {
            BackBar(if (ed.recipeId != null) "Edit recipe" else "New recipe", onBack = { vm.closeEditor() }) {
                if (ed.recipeId == null && ed.notice == null) TextAction("Import", { importing = true }, icon = AppIcons.Import)
            }
        },
        bottomBar = {
            if (!keyboardCrowds) ActionBar { PrimaryButton("Save recipe", onClick = { vm.saveEditor() }, busy = ed.saving, modifier = Modifier.fillMaxWidth()) }
        },
    ) { padding ->
        Column(
            Modifier.scaffoldContent(padding, keyboardCrowds).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter).padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            ed.notice?.let { Alert(it, kind = "info") }
            for (e in ed.errors) Alert(e)
            Field(ed.name, { ed.name = it }, label = "Name", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            Column {
                SectionHeader("Ingredients")
                for (row in ed.rows) key(row.key) { IngredientRow(view, ed, row, known) }
                TonalButton("Add ingredient", icon = AppIcons.Plus, onClick = { ed.rows.add(EditorRow("", "", "", emptyList())) }, modifier = Modifier.padding(top = Space.s))
            }
            Field(
                ed.directions, { ed.directions = it }, Modifier.padding(top = Space.l), label = "Directions", singleLine = false, minLines = 6,
                placeholder = "Number the steps, or leave a blank line between them",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                labelTrailing = { if (ed.freshDirections) Badge("Added") },
            )
            Field(
                ed.sourceUrl, { ed.sourceUrl = it }, label = "Recipe link", placeholder = "https://",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                labelTrailing = { if (ed.freshLink) Badge("Added") },
            )
        }
    }
    if (importing) ImportSheet(vm, recipeId = null, onDismiss = { importing = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientRow(view: LocalView, ed: EditorState, row: EditorRow, known: Set<String>) {
    val name = row.name.trim()
    val isKnown = name.lowercase() in known
    val typed = name.lowercase()
    val suggestions = if (typed.isEmpty() || isKnown) emptyList()
    else view.catalog.filter { it.name.lowercase().contains(typed) }.sortedBy { !it.name.lowercase().startsWith(typed) }.take(3)

    fun setName(value: String) {
        row.name = value
        val c = view.catalogItem(value)
        if (c != null) {
            row.ranks = c.ranks.filter { r -> view.stores.any { it.id == r } }
            row.ranksChanged = false
            row.showRanks = false
        } else if (value.isNotBlank()) {
            row.showRanks = true
        }
    }

    Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallField(row.name, ::setName, "Ingredient", Modifier.weight(1f), bold = true, capitalize = true)
            SmallField(row.amount, { row.amount = it }, "Amount", Modifier.width(92.dp))
            SmallField(row.unit, { row.unit = it }, "Unit", Modifier.width(80.dp))
            IconAction(AppIcons.Close, "Remove ingredient", {
                if (ed.rows.size > 1) ed.rows.remove(row) else { row.name = ""; row.amount = ""; row.unit = "" }
            }, Modifier.offset(x = Space.m), size = 18.dp)
        }
        if (suggestions.isNotEmpty()) {
            FlowRow(Modifier.padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                for (s in suggestions) Chip(s.name, false, { setName(s.name) })
            }
        }
        if (name.isNotEmpty()) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.fresh?.let { Badge(it) }
                if (isKnown) {
                    val summary = row.ranks.joinToString(", ") { view.storeName(it) }.ifEmpty { view.otherLabel }
                    Text(
                        summary + if (row.ranksChanged) " (changed)" else "", Modifier.weight(1f, fill = false).padding(start = Space.xs),
                        style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    TextAction(if (row.showRanks) "Done" else "Change", { row.showRanks = !row.showRanks })
                } else {
                    Text("New item. Tap its stores, first choice first.", Modifier.padding(start = Space.xs), style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            if (row.showRanks || !isKnown) {
                RankPicker(view, row.ranks) {
                    row.ranks = it
                    row.ranksChanged = true
                }
            }
        }
    }
}

@Composable
internal fun SmallField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier, bold: Boolean = false, capitalize: Boolean = false) {
    Field(
        value, onChange, modifier, placeholder = placeholder, textStyle = if (bold) type.titleSmall else type.bodyMedium,
        keyboardOptions = KeyboardOptions(capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, autoCorrectEnabled = capitalize),
    )
}

/**
 * Import a recipe (recipeId = null) or add details to one: take photos, choose photos, or paste a link.
 * The same choices as the website's Import / Add details sheet.
 */
@Composable
fun ImportSheet(vm: AppViewModel, recipeId: Long?, onDismiss: () -> Unit) = PhotosOrTextSheet(vm, recipeId, forList = false, onDismiss)

/** Scan a shopping list: take photos, choose photos, or paste the list (the website's sheet on the lists page). */
@Composable
fun ScanListSheet(vm: AppViewModel, onDismiss: () -> Unit) = PhotosOrTextSheet(vm, null, forList = true, onDismiss)

@Composable
private fun PhotosOrTextSheet(vm: AppViewModel, recipeId: Long?, forList: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val photos = remember { mutableStateListOf<Uri>() }
    // Without the photo reader a recipe can still come from a link (a list can't be read at all).
    var textMode by remember { mutableStateOf(!vm.scanEnabled) }
    var text by remember { mutableStateOf("") }
    var pendingShot by remember { mutableStateOf<Uri?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        pendingShot?.let { if (ok && photos.size < 4) photos.add(it) }
        pendingShot = null
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        photos.addAll(uris.take(4 - photos.size))
    }
    fun shoot() {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", File(dir, "shot-${System.currentTimeMillis()}.jpg"))
        pendingShot = uri
        takePicture.launch(uri)
    }
    fun read() {
        onDismiss()
        when {
            forList -> if (textMode) vm.scanList(emptyList(), text.trim()) else vm.scanList(photos.toList(), null)
            textMode -> vm.importRecipe(emptyList(), text.trim(), recipeId)
            else -> vm.importRecipe(photos.toList(), null, recipeId)
        }
    }
    fun paste() {
        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        clip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { text = it }
    }
    val pick = { choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val readLabel = if (forList) "Read list" else "Read recipe"

    AppSheet(
        when {
            forList -> "Scan a shopping list"
            recipeId == null -> "Import a recipe"
            else -> "Add details"
        },
        onDismiss,
    ) {
        when {
            textMode && forList -> {
                Field(text, { text = it }, Modifier.fillMaxWidth(), label = "Your list", placeholder = "Milk\nEggs x2\n2 lb ground beef",
                    singleLine = false, minLines = 5, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    TonalButton("Paste", onClick = ::paste, icon = AppIcons.Paste, modifier = Modifier.heightIn(min = 56.dp))
                    PrimaryButton(readLabel, onClick = ::read, enabled = text.isNotBlank(), modifier = Modifier.weight(1f))
                }
            }
            textMode -> {
                Field(text, { text = it }, label = "Recipe link", placeholder = "https://",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    TonalButton("Paste", onClick = ::paste, icon = AppIcons.Paste, modifier = Modifier.heightIn(min = 56.dp))
                    PrimaryButton(if (recipeId == null) "Import" else "Add details", onClick = ::read, enabled = text.isNotBlank(), modifier = Modifier.weight(1f))
                }
            }
            photos.isNotEmpty() -> {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    for (uri in photos.toList()) {
                        Box(Modifier.weight(1f, fill = false).size(76.dp).clip(ControlShape).clickable { photos.remove(uri) }) {
                            Thumbnail(uri)
                            Box(Modifier.align(Alignment.TopEnd).padding(Space.xs).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Close, "Remove photo", Modifier.size(14.dp), tint = Color.White)
                            }
                        }
                    }
                }
                if (photos.size < 4) Column {
                    Choice(AppIcons.Camera, "Take another photo", ::shoot)
                    Choice(AppIcons.Image, "Choose photos") { pick() }
                }
                PrimaryButton(if (photos.size > 1) "Read ${photos.size} photos" else readLabel, onClick = ::read, modifier = Modifier.fillMaxWidth())
            }
            else -> Column {
                Choice(AppIcons.Camera, "Take a photo", ::shoot)
                Choice(AppIcons.Image, "Choose up to 4 photos") { pick() }
                if (forList) Choice(AppIcons.Paste, "Paste a list") { textMode = true }
                else Choice(AppIcons.Link, "Paste a link") { textMode = true }
            }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(ControlShape).clickable(onClick = onClick).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = colors.primary)
        }
        Text(title, style = type.titleSmall, color = colors.onSurface)
    }
}

@Composable
private fun Thumbnail(uri: Uri) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 16 }) }?.asImageBitmap()
            }.getOrNull()
        }
    }
    image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Box(Modifier.fillMaxSize().background(colors.surfaceContainerHighest))
}

/** Over everything while the model reads (the website's "Reading the recipe" / "Reading the list" card). */
@Composable
fun ReadingOverlay(title: String) {
    Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = 0.5f)).clickable(enabled = true, onClick = {}), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 320.dp).clip(MaterialTheme.shapes.extraLarge).background(colors.surfaceContainerLow).padding(Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xl),
        ) {
            CircularProgressIndicator(Modifier.size(40.dp), color = colors.primary, trackColor = colors.surfaceContainerHighest, strokeWidth = 3.dp)
            Text(title, style = type.titleLarge, color = colors.onSurface)
        }
    }
}

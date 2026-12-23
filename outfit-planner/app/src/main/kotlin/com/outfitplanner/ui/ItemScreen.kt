package com.outfitplanner.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.outfitplanner.core.*
import com.outfitplanner.outfits
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One item being added or edited. Survives turning the phone. */
class ItemDraft(app: Application) : AndroidViewModel(app) {
    private val app = app.outfits
    private var opened: String? = null
    private var id = ""
    private var original: Item? = null

    var cutout by mutableStateOf<Bitmap?>(null); private set
    var pressed by mutableStateOf<Bitmap?>(null); private set
    var usePressed by mutableStateOf(false)
    var busy by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var labels by mutableStateOf(Labels())
    var wearLimit by mutableStateOf<Int?>(Category.TOP.defaultLimit)

    fun open(itemId: String?) {
        val name = itemId ?: "new"
        if (opened == name) return
        opened = name
        val state = app.repository.state.value
        original = itemId?.let(state::item)
        id = original?.id ?: UUID.randomUUID().toString()
        cutout = null
        pressed = null
        problem = null
        usePressed = id in state.pressed
        labels = original?.let { Labels(it.name, it.category, it.colors, it.warmth, it.dressiness) } ?: Labels()
        wearLimit = original.let { if (it == null) labels.category.defaultLimit else it.wearLimit }
        if (original != null) viewModelScope.launch {
            cutout = withContext(Dispatchers.IO) { app.photos.load(id, false, 1000) }
            if (app.photos.has(id, true)) pressed = withContext(Dispatchers.IO) { app.photos.load(id, true, 1000) }
        }
    }

    fun close() { opened = null }

    fun setCategory(category: Category) {
        labels = labels.copy(category = category)
        wearLimit = category.defaultLimit
    }

    fun photo(uri: Uri) = work("Cutting it out…") {
        val cut = app.photos.cutOut(withContext(Dispatchers.IO) { app.photos.read(uri) })
        cutout = cut
        pressed = null
        usePressed = false
        val gemini = app.gemini() ?: return@work
        val upload = withContext(Dispatchers.IO) { app.photos.forUpload(cut) }
        busy = "Reading the labels…"
        if (original == null) {
            val found = withContext(Dispatchers.IO) { gemini.label(upload) }
            labels = found
            wearLimit = found.category.defaultLimit
        }
        press(gemini, upload)
    }

    fun pressAgain() = work("Pressing it…") {
        val gemini = app.gemini() ?: return@work
        val cut = cutout ?: return@work
        press(gemini, withContext(Dispatchers.IO) { app.photos.forUpload(cut) })
    }

    private suspend fun press(gemini: GeminiClient, upload: ByteArray) {
        busy = "Pressing it…"
        pressed = app.photos.readPressed(withContext(Dispatchers.IO) { gemini.press(upload) })
        usePressed = true
    }

    fun save(onSaved: () -> Unit) {
        val cut = cutout ?: return
        val old = original
        val item = Item(
            id, labels.name.trim().ifEmpty { "Unnamed item" }, labels.category, labels.colors,
            labels.warmth, labels.dressiness, wearLimit, old?.wears ?: 0, old?.markedDirty ?: false,
        )
        val showPressed = usePressed && pressed != null
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.photos.save(id, cut, false)
                pressed?.let { app.photos.save(id, it, true) }
            }
            app.change {
                it.saveItem(item).copy(pressed = if (showPressed) it.pressed + id else it.pressed - id)
            }
            app.prepareToday()
            close()
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            app.change { it.deleteItem(id) }
            withContext(Dispatchers.IO) { app.photos.delete(id) }
            app.prepareToday()
            close()
            onDeleted()
        }
    }

    private fun work(message: String, step: suspend () -> Unit) {
        if (busy != null) return
        busy = message
        problem = null
        viewModelScope.launch {
            try {
                step()
            } catch (e: ServiceError) {
                problem = e.message
            } catch (e: CancellationException) {
                throw e
            } finally {
                busy = null
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemScreen(itemId: String?, onDone: () -> Unit) {
    val app = LocalContext.current.outfits
    val draft = viewModel<ItemDraft>()
    LaunchedEffect(itemId) { draft.open(itemId) }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken -> if (taken) cameraUri?.let(draft::photo) }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(draft::photo) }
    val busy = draft.busy
    val hasKey = remember { app.settings.hasKey }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Title(if (itemId == null) "Add clothes" else "Edit item")
        val cut = draft.cutout
        if (cut == null) Text("Lay one item flat on a plain background, in good light.", color = Quiet)
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice("Your photo", cut, !draft.usePressed, Modifier.weight(1f)) { draft.usePressed = false }
            draft.pressed?.let { Choice("Pressed", it, draft.usePressed, Modifier.weight(1f)) { draft.usePressed = true } }
        }
        if (draft.pressed != null) Text("Check that logos, patterns and colors still match before you pick the pressed picture.", color = Quiet)
        if (busy != null) Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(busy, Modifier.padding(start = 10.dp))
        }
        draft.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val first = cut == null
            val take = { app.photos.cameraUri().let { cameraUri = it; camera.launch(it) } }
            if (first) Button(take, enabled = busy == null) { Text("Take photo") }
            else OutlinedButton(take, enabled = busy == null) { Text("Retake") }
            OutlinedButton({ gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, enabled = busy == null) { Text("Choose photo") }
            if (cut != null && hasKey) OutlinedButton({ draft.pressAgain() }, enabled = busy == null) {
                Text(if (draft.pressed == null) "Make pressed picture" else "Press again")
            }
        }
        if (!hasKey) Text("To get pressed pictures and automatic labels, add your Google key in Settings.", color = Quiet)

        if (cut != null) {
            val labels = draft.labels
            OutlinedTextField(labels.name, { draft.labels = labels.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c ->
                    FilterChip(labels.category == c, { draft.setCategory(c) }, { Text(c.label) })
                }
            }
            // Kept as typed, so a comma or space isn't removed while writing.
            var colors by remember(labels.colors) { mutableStateOf(labels.colors.joinToString()) }
            OutlinedTextField(
                colors,
                { typed ->
                    colors = typed
                    val list = typed.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                    if (!typed.trimEnd().endsWith(",") && !typed.endsWith(" ")) draft.labels = labels.copy(colors = list)
                },
                Modifier.fillMaxWidth(), label = { Text("Colors, such as navy, white") }, singleLine = true,
            )
            Level("Warmth", "Light", "Very warm", labels.warmth) { draft.labels = labels.copy(warmth = it) }
            Level("Style", "Relaxed", "Dressy", labels.dressiness) { draft.labels = labels.copy(dressiness = it) }
            WearLimit(draft.wearLimit) { draft.wearLimit = it }
            Button({ draft.save(onDone) }, Modifier.fillMaxWidth().height(48.dp), enabled = busy == null) { Text("Save") }
            if (itemId != null) TextButton({ deleting = true }, Modifier.fillMaxWidth()) {
                Text("Delete item", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete ${draft.labels.name}?") },
        text = { Text("Its pictures and wear count will be erased. You can't undo this.") },
        confirmButton = { TextButton({ deleting = false; draft.delete(onDone) }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Keep") } },
    )
}

@Composable
private fun Choice(name: String, picture: Bitmap, on: Boolean, modifier: Modifier, onPick: () -> Unit) = Column(
    modifier.background(Color.White, Tile)
        .border(if (on) 2.dp else 1.dp, if (on) Blue else Color(0xFFD5DAE1), Tile)
        .selectable(on, onClick = onPick).padding(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Image(picture.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp))
    Text(if (on) "$name ✓" else name, Modifier.padding(top = 8.dp), color = if (on) Blue else Ink)
}

@Composable
private fun Level(name: String, low: String, high: String, value: Int, onChange: (Int) -> Unit) = Column {
    Text(name)
    Slider(value.toFloat(), { onChange(it.roundToInt()) }, valueRange = 1f..5f, steps = 3)
    Row {
        Text(low, Modifier.weight(1f), color = Quiet)
        Text(high, color = Quiet)
    }
}

@Composable
private fun WearLimit(limit: Int?, onChange: (Int?) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        when (limit) { null -> "Never gets dirty from wear"; 1 -> "Dirty after 1 wear"; else -> "Dirty after $limit wears" },
        Modifier.weight(1f),
    )
    OutlinedButton({ onChange(if (limit == null) 20 else (limit - 1).coerceAtLeast(1)) }, enabled = limit != 1) { Text("Fewer") }
    Spacer(Modifier.width(8.dp))
    OutlinedButton({ onChange(if (limit == null || limit >= 20) null else limit + 1) }, enabled = limit != null) { Text("More") }
}

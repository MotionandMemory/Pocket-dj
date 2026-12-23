package com.outfitplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.outfitplanner.*
import com.outfitplanner.R
import com.outfitplanner.core.*
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TodayScreen(state: AppState, does: Doing, openItem: String?, onOpened: () -> Unit, onEdit: (String) -> Unit, onAdd: () -> Unit) {
    val app = LocalContext.current.outfits
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val day = todayNumber()
    var request by rememberSaveable { mutableStateOf("") }
    var answers by remember { mutableStateOf<List<Outfit>>(emptyList()) }
    var asking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var swap by remember { mutableStateOf<Swap?>(null) }
    val today = state.today

    LaunchedEffect(openItem) { if (openItem != null) { picked = openItem; onOpened() } }

    fun ask() {
        if (request.isBlank() || asking) return
        focus.clearFocus()
        asking = true
        note = null
        scope.launch {
            val wish = localWish(request, state.tempC)
            val gemini = app.gemini()
            val reply = try {
                if (gemini == null) "" else withContext(Dispatchers.IO) {
                    gemini.ask(outfitPrompt(request, state.wardrobe.items, state.tempC))
                }
            } catch (e: ServiceError) {
                note = "${e.message} These come from the app's own rules."
                ""
            }
            app.change { it.copy(wish = wish) }
            answers = app.repository.state.value.wardrobe.acceptOutfits(reply, wish)
            if (answers.isEmpty()) note = "Not enough clean clothes for an outfit. It might be laundry day."
            asking = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                Title("Today", Modifier.weight(1f))
                state.tempC?.let { Text("Feels like ${temperature(it)}", color = Quiet) }
            }
        }
        if (today == null) item {
            if (state.wardrobe.items.isEmpty())
                EmptyNote("Start with your first photo", "Add a top, some pants and shoes, and your first outfit appears here.", "Add clothes", onAdd)
            else
                EmptyNote("No outfit yet", "An outfit needs a clean dress, or a clean top or sweater with pants or a skirt.", "Add clothes", onAdd)
        } else item {
            val worn = state.isWorn(day)
            val broken = !worn && state.unavailable(today).isNotEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LookBoard(today, state, Modifier.fillMaxWidth().height(400.dp), 700) { picked = it.id }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val wide = Modifier.weight(1f).height(48.dp)
                    when {
                        broken -> Button({ swap = state.fix(today) }, wide) { Text("Replace dirty item") }
                        worn -> FilledTonalButton({ does.change { it.undo() } }, wide, enabled = state.canUndoWear(day)) {
                            Text(if (state.canUndoWear(day)) "Worn today · Undo" else "Worn today")
                        }
                        else -> Button({ does.change { it.wearToday(day) } }, wide) { Text("Wear this") }
                    }
                    OutlinedButton({ does.change { it.another(day) } }, Modifier.height(48.dp)) { Text("Another") }
                    Heart(state.isFavorite(today)) { does.change { it.toggleFavorite(today) } }
                }
            }
        }
        if (state.wardrobe.items.isNotEmpty()) item {
            OutlinedTextField(
                request, { request = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("What do you feel like wearing?") },
                placeholder = { Text("It's cold out, I want to be comfy") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { ask() }),
                trailingIcon = {
                    if (asking) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else TextButton({ ask() }, enabled = request.isNotBlank()) { Text("Ask") }
                },
            )
        }
        note?.let { item { Text(it, color = Quiet) } }
        items(answers) { answer ->
            Row(Modifier.fillMaxWidth().background(Color.White, Tile), verticalAlignment = Alignment.CenterVertically) {
                LookBoard(answer, state, Modifier.width(150.dp).height(180.dp), 300)
                Column(Modifier.weight(1f).padding(end = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Text(answer.reason.ifBlank { closest(state.currentWish) })
                    Button({
                        does.change { it.choose(answer, day) }
                        answers = emptyList()
                        request = ""
                    }) { Text("Choose") }
                }
            }
        }
    }

    swap?.let { SwapDialog(it, state, { o -> does.change { s -> s.choose(o, day) } }) { swap = null } }

    picked?.let(state::item)?.let { item ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Clothing(item, state, 500, Modifier.fillMaxWidth().height(200.dp))
                    Text(item.status, color = Quiet)
                    val inLook = today != null && item.id in today.itemIds
                    if (inLook) OutlinedButton({
                        picked = null
                        swap = state.wardrobe.swap(today, item.id, item.category, state.currentWish)
                    }, Modifier.fillMaxWidth()) { Text("Swap for something else") }
                    if (!item.isDirty) OutlinedButton({
                        picked = null
                        does.change("${item.name} is in the dirty pile") { it.markDirty(item.id) }
                        if (inLook) swap = state.markDirty(item.id).fix(today)
                    }, Modifier.fillMaxWidth()) { Text("Mark as dirty") }
                    OutlinedButton({ picked = null; onEdit(item.id) }, Modifier.fillMaxWidth()) { Text("Edit item") }
                }
            },
            confirmButton = { TextButton({ picked = null }) { Text("Close") } },
        )
    }
}

@Composable
fun Heart(on: Boolean, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp)) {
    Icon(
        painterResource(if (on) R.drawable.ic_heart_filled else R.drawable.ic_heart),
        if (on) "Remove from favorites" else "Add to favorites", tint = Color.Unspecified,
    )
}

private fun closest(wish: Wish): String {
    val warmth = if (wish.warmth >= 4) "warm" else if (wish.warmth <= 2) "light" else "medium-weight"
    val style = if (wish.dressiness >= 4) "dressy" else if (wish.dressiness <= 2) "relaxed" else "everyday"
    return "Your closest match for something $warmth and $style."
}

private fun temperature(c: Double): String =
    if (Locale.getDefault().country in setOf("US", "LR", "BS", "BZ", "KY", "PW")) "${(c * 9 / 5 + 32).roundToInt()}°F"
    else "${c.roundToInt()}°C"

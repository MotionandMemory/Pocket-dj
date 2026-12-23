package com.outfitplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.outfitplanner.core.*
import com.outfitplanner.todayNumber

private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Grid(content: LazyGridScope.() -> Unit) = LazyVerticalGrid(
    GridCells.Adaptive(104.dp), Modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
private fun ItemTile(item: Item, state: AppState, onClick: () -> Unit) = Column(
    Modifier.background(Color.White, Tile).clickable(onClick = onClick).padding(10.dp),
) {
    Clothing(item, state, 300, Modifier.fillMaxWidth().aspectRatio(0.9f))
    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    Text(item.status, color = if (item.isDirty) Dirty else Quiet, fontSize = 13.sp)
}

@Composable
fun ClosetScreen(state: AppState, onItem: (String) -> Unit, onAdd: () -> Unit) = Grid {
    wide {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("Closet", Modifier.weight(1f))
            if (state.wardrobe.items.isNotEmpty()) Button(onAdd) { Text("Add clothes") }
        }
    }
    if (state.wardrobe.items.isEmpty()) wide {
        EmptyNote("Your closet is empty", "Lay one item flat on a plain background and take its picture.", "Add clothes", onAdd)
    }
    Category.entries.forEach { category ->
        val these = state.wardrobe.items.filter { it.category == category }
        if (these.isEmpty()) return@forEach
        wide { Section(category.label, Modifier.padding(top = 10.dp)) }
        items(these, key = { it.id }) { ItemTile(it, state) { onItem(it.id) } }
    }
}

@Composable
fun DirtyScreen(state: AppState, does: Doing) {
    var adding by remember { mutableStateOf(false) }
    var washing by remember { mutableStateOf(false) }
    val (dirty, clean) = state.wardrobe.items.partition { it.isDirty }

    Grid {
        wide { Title("Dirty pile") }
        wide {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ washing = true }, Modifier.weight(1f).height(48.dp), enabled = state.wardrobe.items.any { it.isDirty || it.wears > 0 }) {
                    Text("Laundry day")
                }
                OutlinedButton({ adding = true }, Modifier.height(48.dp), enabled = clean.isNotEmpty()) { Text("Add to pile") }
            }
        }
        if (dirty.isEmpty()) wide { EmptyNote("Nothing's dirty", "Clothes land here when they reach their wear limit, or when you add them.") }
        items(dirty, key = { it.id }) { ItemTile(it, state) {} }
    }

    if (adding) PickItems("Add to the dirty pile", clean, emptySet(), "Add", { adding = false }) { ids ->
        if (ids.isNotEmpty()) does.change("Added to the dirty pile") { s ->
            // One undo step for the whole batch.
            ids.fold(s) { now, id -> now.markDirty(id) }.copy(undo = s.wardrobe)
        }
    }
    if (washing) PickItems(
        "Anything you didn't wash?", state.wardrobe.items.filter { it.isDirty || it.wears > 0 }, emptySet(),
        "Everything else is clean", { washing = false },
    ) { kept -> does.change("Fresh start: your clothes are clean") { it.laundryDay(kept) } }
}

@Composable
private fun PickItems(title: String, from: List<Item>, start: Set<String>, confirm: String, onClose: () -> Unit, onDone: (Set<String>) -> Unit) {
    var chosen by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(from, key = { it.id }) { item ->
                    val toggle = { chosen = if (item.id in chosen) chosen - item.id else chosen + item.id }
                    Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(item.id in chosen, { toggle() })
                        Text(item.name, Modifier.weight(1f))
                        Text(item.status, color = Quiet, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { Button({ onDone(chosen); onClose() }) { Text(if (chosen.isEmpty() && confirm != "Add") "Washed it all" else confirm) } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
fun FavoritesScreen(state: AppState, does: Doing, onChosen: () -> Unit) {
    var swap by remember { mutableStateOf<Swap?>(null) }
    fun choose(outfit: Outfit) {
        does.change { it.choose(outfit, todayNumber()) }
        onChosen()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Title("Favorites") }
        if (state.favorites.isEmpty()) item { EmptyNote("No favorites yet", "Tap the heart on an outfit you like and it's saved here.") }
        items(state.favorites) { look ->
            val missing = state.unavailable(look)
            Column(Modifier.background(Color.White, Tile)) {
                LookBoard(look, state, Modifier.fillMaxWidth().height(280.dp))
                Row(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (missing.isEmpty()) Button({ choose(look) }, Modifier.weight(1f)) { Text("Pick for today") }
                    else OutlinedButton({ swap = state.fix(look) }, Modifier.weight(1f)) {
                        Text(if (missing.any { state.item(it) == null }) "Item deleted · Find a swap" else "Not clean · Find a swap")
                    }
                    Heart(true) { does.change { it.toggleFavorite(look) } }
                }
            }
        }
    }
    swap?.let { SwapDialog(it, state, ::choose) { swap = null } }
}

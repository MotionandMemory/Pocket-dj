package com.outfitplanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.outfitplanner.core.*
import com.outfitplanner.outfits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Ink = Color(0xFF14171C)
val Quiet = Color(0xFF59616D)
val Ground = Color(0xFFF3F5F7)
val Blue = Color(0xFF2447D8)
val Dirty = Color(0xFF8A4310)
val Tile = RoundedCornerShape(20.dp)

@Composable
fun OutfitTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Blue, onPrimary = Color.White, background = Ground, onBackground = Ink,
        surface = Ground, onSurface = Ink, onSurfaceVariant = Quiet, surfaceContainer = Color.White,
        surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
        secondaryContainer = Color(0xFFDFE5FC), onSecondaryContainer = Ink, outline = Color(0xFF7C8592), error = Color(0xFFB3261E),
    ),
    content = content,
)

val Category.label: String get() = when (this) {
    Category.TOP -> "Tops"
    Category.SWEATER -> "Sweaters"
    Category.BOTTOM -> "Pants & skirts"
    Category.DRESS -> "Dresses"
    Category.OUTERWEAR -> "Outerwear"
    Category.SHOES -> "Shoes"
    Category.ACCESSORY -> "Accessories"
}

val Item.status: String get() = when {
    isDirty -> "Dirty"
    wearLimit == null || wears == 0 -> "Clean"
    else -> "Worn $wears of $wearLimit"
}

@Composable
fun Clothing(item: Item, state: AppState, side: Int, modifier: Modifier = Modifier) {
    val photos = LocalContext.current.outfits.photos
    val pressed = item.id in state.pressed
    val picture by produceState<Bitmap?>(null, item, pressed) {
        value = withContext(Dispatchers.IO) { photos.load(item.id, pressed, side) }
    }
    Box(modifier, Alignment.Center) {
        val shown = picture
        if (shown != null) Image(shown.asImageBitmap(), item.name, Modifier.fillMaxSize())
        else Text(item.name, color = Quiet, textAlign = TextAlign.Center)
    }
}

/** The outfit laid out flat, as on a shop page. */
@Composable
fun LookBoard(outfit: Outfit, state: AppState, modifier: Modifier = Modifier, side: Int = 500, onItem: ((Item) -> Unit)? = null) {
    val (main, extras) = layOut(outfit.itemIds.mapNotNull(state::item))
    Row(
        modifier.background(Color.White, Tile).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        @Composable
        fun column(items: List<Item>, width: Float) = Column(Modifier.weight(width).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                val worn = state.isWorn(com.outfitplanner.todayNumber()) && state.today == outfit
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .then(if (onItem == null) Modifier else Modifier.clickable(onClickLabel = "Change") { onItem(item) }),
                ) {
                    Clothing(item, state, side, Modifier.fillMaxSize())
                    if (item.isDirty && !worn) DirtyTag(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        if (main.isNotEmpty()) column(main, 1.4f)
        if (extras.isNotEmpty()) column(extras, 1f)
        if (main.isEmpty() && extras.isEmpty()) Text("These clothes were deleted", color = Quiet)
    }
}

@Composable
fun DirtyTag(modifier: Modifier = Modifier) = Text(
    "Dirty",
    modifier.background(Color(0xFFFBE9DC), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
    color = Dirty, fontSize = 13.sp, fontWeight = FontWeight.Medium,
)

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)

@Composable
fun Section(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun EmptyNote(title: String, body: String, action: String? = null, onAction: () -> Unit = {}) = Column(
    Modifier.fillMaxWidth().background(Color.White, Tile).padding(24.dp),
    Arrangement.spacedBy(8.dp),
) {
    Section(title)
    Text(body, color = Quiet)
    if (action != null) Button(onAction, Modifier.padding(top = 8.dp)) { Text(action) }
}

/** Shows what could replace the missing piece, and lets the person decide. */
@Composable
fun SwapDialog(swap: Swap, state: AppState, onUse: (Outfit) -> Unit, onDismiss: () -> Unit) {
    val offer = when (swap) {
        is Swap.Replace -> swap.outfit
        is Swap.NewOutfit -> swap.outfit
        Swap.NothingClean -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(when (swap) {
                is Swap.Replace -> "Swap in ${state.item(swap.newId)?.name ?: "this"}?"
                is Swap.NewOutfit -> "Try this outfit instead?"
                Swap.NothingClean -> "Nothing clean fits"
            })
        },
        text = {
            if (offer != null) LookBoard(offer, state, Modifier.fillMaxWidth().height(300.dp))
            else Text("You don't have enough clean clothes for an outfit. It might be laundry day.")
        },
        confirmButton = {
            if (offer != null) Button({ onUse(offer); onDismiss() }) { Text("Use this") }
            else TextButton(onDismiss) { Text("OK") }
        },
        dismissButton = { if (offer != null) TextButton(onDismiss) { Text("Not now") } },
    )
}

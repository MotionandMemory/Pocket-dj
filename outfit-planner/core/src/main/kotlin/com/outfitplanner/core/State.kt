package com.outfitplanner.core

import kotlinx.serialization.Serializable

/** Rounded position, kept so the widget can look up the weather while the app is closed. */
@Serializable
data class Place(val lat: Double, val lon: Double)

/** Everything the app remembers. Every change returns a new state. */
@Serializable
data class AppState(
    val wardrobe: Wardrobe = Wardrobe(emptyList()),
    val today: Outfit? = null,
    val day: Long = 0,
    /** Outfits already offered today, so Another does not repeat itself. */
    val seen: List<Set<String>> = emptyList(),
    val wish: Wish? = null,
    val favorites: List<Outfit> = emptyList(),
    /** Items showing the pressed picture instead of the plain cutout. */
    val pressed: Set<String> = emptySet(),
    /** Categories of deleted items, so favorites that used them can still be repaired. */
    val removed: Map<String, Category> = emptyMap(),
    val undo: Wardrobe? = null,
    val tempC: Double? = null,
    val tempDay: Long = 0,
    val place: Place? = null,
)

val AppState.currentWish: Wish get() = wish ?: localWish("", tempC)

fun AppState.item(id: String): Item? = wardrobe.items.firstOrNull { it.id == id }

fun AppState.isWorn(onDay: Long): Boolean =
    today != null && WearLog(onDay, today.itemIds.toSet()) in wardrobe.log

fun AppState.isFavorite(outfit: Outfit): Boolean = favorites.any { it.sameItems(outfit) }

fun AppState.unavailable(outfit: Outfit): List<String> =
    outfit.itemIds.filter { id -> item(id)?.isDirty ?: true }

/** Makes sure there is an outfit for [newDay]; keeps the current one if it is already that day's. */
fun AppState.forDay(newDay: Long): AppState {
    if (day == newDay && today != null) return this
    val yesterday = listOfNotNull(today?.itemIds?.toSet())
    return copy(day = newDay, wish = wish.takeIf { day == newDay }, today = null, seen = yesterday).another(newDay)
}

fun AppState.another(onDay: Long): AppState {
    val current = today?.itemIds?.toSet()
    val next = wardrobe.suggest(currentWish, 1, seen.toSet()).firstOrNull()
    if (next != null) return choose(next, onDay)
    // Everything has been shown: start over, but not with the one on screen.
    val again = wardrobe.suggest(currentWish, 1, setOfNotNull(current)).firstOrNull()
        ?: wardrobe.suggest(currentWish, 1).firstOrNull()
    return copy(seen = emptyList()).let { if (again != null) it.choose(again, onDay) else it }
}

fun AppState.choose(outfit: Outfit, onDay: Long): AppState =
    copy(today = outfit, day = onDay, seen = (seen + listOf(outfit.itemIds.toSet())).distinct())

fun AppState.wearToday(onDay: Long): AppState {
    if (today == null || isWorn(onDay) || unavailable(today).isNotEmpty()) return this
    return copy(wardrobe = wardrobe.wear(today, onDay), undo = wardrobe)
}

fun AppState.markDirty(id: String): AppState = copy(wardrobe = wardrobe.markDirty(id), undo = wardrobe)

fun AppState.laundryDay(except: Set<String>): AppState = copy(wardrobe = wardrobe.laundryDay(except), undo = wardrobe)

/** True only while wearing today's outfit is the change that Undo would take back. */
fun AppState.canUndoWear(onDay: Long): Boolean =
    undo != null && isWorn(onDay) && undo.log.size < wardrobe.log.size

fun AppState.undo(): AppState = if (undo == null) this else copy(wardrobe = undo, undo = null)

fun AppState.toggleFavorite(outfit: Outfit): AppState = copy(
    favorites = if (isFavorite(outfit)) favorites.filterNot { it.sameItems(outfit) } else favorites + outfit,
)

/** Offers a wearable version of [outfit], or null when it is fine as it is. */
fun AppState.fix(outfit: Outfit): Swap? {
    val id = unavailable(outfit).firstOrNull() ?: return null
    val category = item(id)?.category ?: removed[id] ?: Category.ACCESSORY
    return wardrobe.swap(outfit, id, category, currentWish)
}

/** Adds the item, or replaces the one with the same id. */
fun AppState.saveItem(item: Item): AppState {
    val exists = item(item.id) != null
    val items = if (exists) wardrobe.items.map { if (it.id == item.id) item else it } else wardrobe.items + item
    return copy(wardrobe = wardrobe.copy(items = items), undo = null)
}

/** Saves edited details without touching the wears counted since editing began. */
fun AppState.editItem(edited: Item): AppState {
    val now = item(edited.id) ?: return saveItem(edited)
    return saveItem(edited.copy(wears = now.wears, markedDirty = now.markedDirty))
}

fun AppState.deleteItem(id: String): AppState {
    val gone = item(id) ?: return this
    return copy(
        wardrobe = wardrobe.copy(items = wardrobe.items - gone),
        removed = removed + (id to gone.category),
        today = today?.takeIf { id !in it.itemIds },
        pressed = pressed - id,
        undo = null,
    )
}

private fun Outfit.sameItems(other: Outfit) = itemIds.toSet() == other.itemIds.toSet()

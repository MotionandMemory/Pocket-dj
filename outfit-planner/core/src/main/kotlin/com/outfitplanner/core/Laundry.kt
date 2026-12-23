package com.outfitplanner.core

/** Adds one wear to each item. The same outfit on the same day counts once. */
fun Wardrobe.wear(outfit: Outfit, epochDay: Long): Wardrobe {
    val entry = WearLog(epochDay, outfit.itemIds.toSet())
    if (entry in log) return this
    return copy(
        items = items.map { if (it.id in entry.itemIds) it.copy(wears = it.wears + 1) else it },
        log = log + entry,
    )
}

fun Wardrobe.markDirty(id: String): Wardrobe =
    copy(items = items.map { if (it.id == id) it.copy(markedDirty = true) else it })

/** Makes everything clean, apart from the items in [except] that were not washed. */
fun Wardrobe.laundryDay(except: Set<String> = emptySet()): Wardrobe =
    copy(items = items.map { if (it.id in except) it else it.copy(wears = 0, markedDirty = false) })

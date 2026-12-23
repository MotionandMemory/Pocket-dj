package com.outfitplanner.core

import kotlinx.serialization.Serializable

/** [defaultLimit] is how many wears make an item dirty; null means never. */
enum class Category(val defaultLimit: Int?) {
    TOP(1), SWEATER(3), BOTTOM(5), DRESS(1), OUTERWEAR(null), SHOES(null), ACCESSORY(null)
}

/** [warmth] and [dressiness] run from 1 to 5. */
@Serializable
data class Item(
    val id: String,
    val name: String,
    val category: Category,
    val colors: List<String>,
    val warmth: Int,
    val dressiness: Int,
    val wearLimit: Int?,
    val wears: Int = 0,
    val markedDirty: Boolean = false,
)

val Item.isDirty: Boolean get() = markedDirty || (wearLimit != null && wears >= wearLimit)

@Serializable
data class Outfit(val itemIds: List<String>, val reason: String = "")

@Serializable
data class WearLog(val epochDay: Long, val itemIds: Set<String>)

@Serializable
data class Wardrobe(val items: List<Item>, val log: List<WearLog> = emptyList())

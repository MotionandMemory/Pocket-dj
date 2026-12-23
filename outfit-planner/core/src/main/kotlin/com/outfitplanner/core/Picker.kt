package com.outfitplanner.core

import com.outfitplanner.core.Category.*
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** What the day calls for, on the same 1 to 5 scales as [Item]. */
@Serializable
data class Wish(val warmth: Int, val dressiness: Int)

sealed interface Swap {
    data class Replace(val outfit: Outfit, val newId: String) : Swap
    data class NewOutfit(val outfit: Outfit) : Swap
    data object NothingClean : Swap
}

private const val COAT_WARMTH = 4
private const val MAX_BRIGHT_COLORS = 2
private val neutrals =
    setOf("black", "white", "gray", "grey", "navy", "beige", "cream", "tan", "brown", "khaki", "denim")

fun isComplete(items: List<Item>): Boolean {
    val worn = items.map { it.category }.toSet()
    return DRESS in worn || (BOTTOM in worn && (TOP in worn || SWEATER in worn))
}

/** Higher is better; 0 is a perfect match. */
fun score(items: List<Item>, wish: Wish): Double {
    if (items.isEmpty()) return Double.NEGATIVE_INFINITY
    val bright = items.flatMap { it.colors }.map { it.lowercase() }.toSet() - neutrals
    val clash = (bright.size - MAX_BRIGHT_COLORS).coerceAtLeast(0)
    return -items.map { distance(it, wish) }.average() - clash
}

private fun distance(item: Item, to: Wish) = abs(item.warmth - to.warmth) + abs(item.dressiness - to.dressiness)

fun Wardrobe.suggest(wish: Wish, count: Int = 3, avoid: Set<Set<String>> = emptySet()): List<Outfit> {
    val clean = items.filterNot { it.isDirty }.groupBy { it.category }
    fun of(category: Category) = clean[category].orEmpty()

    val bases = of(DRESS).map { listOf(it) } +
        (of(TOP) + of(SWEATER)).flatMap { top -> of(BOTTOM).map { listOf(top, it) } }

    fun List<Item>.plusBest(category: Category) =
        of(category).map { this + it }.maxByOrNull { score(it, wish) } ?: this

    return bases
        .map { base ->
            val withShoes = base.plusBest(SHOES)
            if (wish.warmth >= COAT_WARMTH) withShoes.plusBest(OUTERWEAR) else withShoes
        }
        .sortedByDescending { score(it, wish) }
        .map { look -> Outfit(look.map { it.id }) }
        .filterNot { it.itemIds.toSet() in avoid }
        .take(count)
}

/**
 * Replaces [missingId], and anything else in the outfit that is dirty or deleted, with the closest
 * clean item of the same category. Falls back to a new outfit when a slot cannot be filled.
 */
fun Wardrobe.swap(outfit: Outfit, missingId: String, missingCategory: Category, wish: Wish): Swap {
    val known = items.associateBy { it.id }
    val result = mutableListOf<Item>()
    var newId: String? = null
    var filled = true

    for (id in outfit.itemIds) {
        val current = known[id]
        if (current != null && !current.isDirty && id != missingId) {
            result += current
            continue
        }
        val category = current?.category ?: missingCategory.takeIf { id == missingId }
        val target = current?.let { Wish(it.warmth, it.dressiness) } ?: wish
        val best = items
            .filter { it.category == category && !it.isDirty && it.id !in outfit.itemIds && it !in result }
            .minByOrNull { distance(it, target) }
        if (best == null) {
            filled = false
        } else {
            result += best
            if (id == missingId) newId = best.id
        }
    }

    val replacement = newId
    if (filled && replacement != null && isComplete(result)) {
        return Swap.Replace(Outfit(result.map { it.id }), replacement)
    }
    val fresh = copy(items = items.filterNot { it.id == missingId }).suggest(wish, 1).firstOrNull()
    return if (fresh != null) Swap.NewOutfit(fresh) else Swap.NothingClean
}

/** How a look is laid out: the clothes in one column, the extras beside them. */
fun layOut(items: List<Item>): Pair<List<Item>, List<Item>> {
    val order = listOf(OUTERWEAR, ACCESSORY, SHOES, TOP, SWEATER, DRESS, BOTTOM)
    val (extras, main) = items.sortedBy { order.indexOf(it.category) }
        .partition { it.category == OUTERWEAR || it.category == ACCESSORY || it.category == SHOES }
    return main to extras
}

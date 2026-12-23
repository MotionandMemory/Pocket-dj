package com.outfitplanner.core

import kotlinx.serialization.json.*

private const val ANSWERS = 3

fun outfitPrompt(request: String, clean: List<Item>, tempC: Double?): String = buildString {
    appendLine("Pick $ANSWERS different outfits for this request: ${JsonPrimitive(request)}")
    if (tempC != null) appendLine("It is $tempC C outside.")
    appendLine("Use only the item ids below. Each outfit needs a DRESS, or a BOTTOM with a TOP or SWEATER.")
    appendLine("Warmth and dressiness run from 1 (low) to 5 (high).")
    clean.filterNot { it.isDirty }.forEach {
        appendLine(buildJsonObject {
            put("id", it.id)
            put("name", it.name)
            put("category", it.category.name)
            put("colors", it.colors.joinToString())
            put("warmth", it.warmth)
            put("dressiness", it.dressiness)
        })
    }
    append("""Reply with JSON only: {"outfits":[{"itemIds":["id"],"reason":"one short sentence"}]}""")
}

/** Keeps only outfits that are real, clean and complete, then tops up from the local picker. */
fun Wardrobe.acceptOutfits(json: String, wish: Wish): List<Outfit> {
    val clean = items.filterNot { it.isDirty }.associateBy { it.id }
    val good = parseOutfits(json)
        .filter { look -> look.itemIds.all { it in clean } && isComplete(look.itemIds.map { clean.getValue(it) }) }
        .distinctBy { it.itemIds.toSet() }
        .take(ANSWERS)
    return good + suggest(wish, ANSWERS - good.size, good.map { it.itemIds.toSet() }.toSet())
}

private fun parseOutfits(text: String): List<Outfit> = try {
    // The model sometimes wraps its JSON in other text.
    val body = text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1)
    Json.parseToJsonElement(body).jsonObject.getValue("outfits").jsonArray.map { entry ->
        val look = entry.jsonObject
        Outfit(
            look.getValue("itemIds").jsonArray.map { it.jsonPrimitive.content }.distinct(),
            look["reason"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }
} catch (_: IllegalArgumentException) {
    emptyList()
} catch (_: IndexOutOfBoundsException) {
    emptyList()
} catch (_: NoSuchElementException) {
    emptyList()
}

private val coldWords = setOf("cold", "freezing", "chilly", "snow", "snowy", "winter", "warm", "cozy")
private val hotWords = setOf("hot", "summer", "beach", "humid", "sunny")
private val casualWords = setOf("comfy", "comfortable", "casual", "relaxed", "lazy", "cozy", "errands", "home")
private val dressyWords = setOf("dressy", "formal", "fancy", "smart", "wedding", "interview", "dinner", "date", "office")

/** Reads a request without AI. Typed words win over the weather. */
fun localWish(request: String, tempC: Double?): Wish {
    val words = request.lowercase().split(Regex("[^a-z]+")).toSet()
    fun says(any: Set<String>) = words.any { it in any }
    val warmth = when {
        says(coldWords) -> 5
        says(hotWords) -> 1
        tempC == null -> 3
        tempC < 5 -> 5
        tempC < 12 -> 4
        tempC < 19 -> 3
        tempC < 25 -> 2
        else -> 1
    }
    val dressiness = when {
        says(dressyWords) -> 4
        says(casualWords) -> 1
        else -> 3
    }
    return Wish(warmth, dressiness)
}

package com.outfitplanner.core

import com.outfitplanner.core.Category.*

fun item(id: String, c: Category, warmth: Int = 3, dress: Int = 3, color: String = "black", wears: Int = 0) =
    Item(id, id, c, listOf(color), warmth, dress, c.defaultLimit, wears)

val tee = item("tee", TOP, 1, 1)
val shirt = item("shirt", TOP, 2, 4)
val knit = item("knit", SWEATER, 5, 2)
val jeans = item("jeans", BOTTOM, 3, 2)
val slacks = item("slacks", BOTTOM, 3, 5)
val coat = item("coat", OUTERWEAR, 5, 3)
val boots = item("boots", SHOES, 4, 3)
val closet = Wardrobe(listOf(tee, shirt, knit, jeans, slacks, coat, boots))
fun Wardrobe.get(id: String) = items.first { it.id == id }

package com.outfitplanner.core

import kotlin.test.*

class AskingTest {
    private val wish = Wish(2, 3)
    private fun json(vararg o: String) = """{"outfits":[${o.joinToString(",") { """{"itemIds":[$it],"reason":"AI"}""" }}]}"""
    private fun Wardrobe.fromAi(s: String) = acceptOutfits(s, wish).filter { it.reason == "AI" }

    @Test fun promptListsOnlyCleanItems() {
        val p = outfitPrompt("comfy", closet.markDirty("jeans").items, 4.0)
        assertTrue("slacks" in p && "comfy" in p && "jeans" !in p)
    }
    @Test fun goodAnswerIsKeptAndToppedUpToThree() {
        val r = closet.acceptOutfits(json(""""tee","jeans""""), wish)
        assertEquals(listOf("tee", "jeans"), r.first().itemIds)
        assertEquals(3, r.map { it.itemIds.toSet() }.distinct().size)
    }
    @Test fun unknownIdDropped() = assertEquals(emptyList(), closet.fromAi(json(""""tee","jeans","ghost"""")))
    @Test fun dirtyIdDropped() = assertEquals(emptyList(), closet.markDirty("tee").fromAi(json(""""tee","jeans"""")))
    @Test fun incompleteOutfitDropped() = assertEquals(emptyList(), closet.fromAi(json(""""tee"""")))
    @Test fun duplicateOutfitDropped() =
        assertEquals(1, closet.fromAi(json(""""tee","jeans"""", """"jeans","tee"""")).size)
    @Test fun brokenJsonFallsBackToPicker() {
        for (bad in listOf("sorry!", "", "[]", """{"outfits":3}""")) assertEquals(3, closet.acceptOutfits(bad, wish).size)
    }
    @Test fun coldAndComfyIsWarmAndCasual() {
        val w = localWish("It's cold out, I want to be comfy", null)
        assertTrue(w.warmth >= 4 && w.dressiness <= 2)
    }
    @Test fun weatherSetsWarmthWhenNotTyped() {
        assertTrue(localWish("dinner date", -5.0).warmth >= 4)
        assertTrue(localWish("dinner date", 30.0).warmth <= 2)
        assertTrue(localWish("dinner date", 30.0).dressiness >= 4)
    }
}

package com.outfitplanner.core

import com.outfitplanner.core.Category.*
import kotlin.test.*

class PickerTest {
    private val mild = Wish(2, 3)
    private val cold = Wish(5, 2)
    @Test fun neverSuggestsDirty() {
        val all = closet.markDirty("jeans").suggest(mild, 50)
        assertTrue(all.isNotEmpty() && all.none { "jeans" in it.itemIds })
    }
    @Test fun noCleanBottomsAndNoDressGivesEmpty() =
        assertEquals(emptyList(), closet.markDirty("jeans").markDirty("slacks").suggest(mild))
    @Test fun dressNeedsNoBottom() =
        assertEquals(listOf("gown"), Wardrobe(listOf(item("gown", DRESS))).suggest(mild).single().itemIds)
    @Test fun coldWishAddsOuterwear() {
        assertTrue(closet.suggest(cold).all { "coat" in it.itemIds })
        assertTrue(closet.suggest(mild).none { "coat" in it.itemIds })
    }
    @Test fun coldAndCasualPrefersKnitAndJeans() =
        assertTrue(closet.suggest(cold).first().itemIds.containsAll(listOf("knit", "jeans")))
    @Test fun clashingColorsScoreLower() {
        val calm = listOf(item("a", TOP, color = "red"), item("b", BOTTOM, color = "black"), item("c", SHOES, color = "white"))
        val loud = listOf(item("a", TOP, color = "red"), item("b", BOTTOM, color = "green"), item("c", SHOES, color = "purple"))
        assertTrue(score(calm, mild) > score(loud, mild))
    }
    @Test fun avoidGivesDifferentOutfit() {
        val first = closet.suggest(mild, 1).single().itemIds.toSet()
        assertNotEquals(first, closet.suggest(mild, 1, setOf(first)).single().itemIds.toSet())
    }
    @Test fun swapKeepsOtherItemsAndCategory() {
        val s = closet.markDirty("tee").swap(Outfit(listOf("tee", "jeans", "boots")), "tee", TOP, mild)
        assertEquals(listOf("shirt", "jeans", "boots"), assertIs<Swap.Replace>(s).outfit.itemIds)
        assertEquals("shirt", s.newId)
    }
    @Test fun swapPicksClosestWarmthAndDressiness() {
        val w = Wardrobe(closet.items + item("polo", TOP, 2, 3) + item("henley", TOP, 1, 1)).markDirty("tee")
        assertEquals("henley", assertIs<Swap.Replace>(w.swap(Outfit(listOf("tee", "jeans")), "tee", TOP, mild)).newId)
    }
    @Test fun swapFallsBackToNewOutfit() {
        val w = closet.markDirty("tee").markDirty("shirt")
        val s = w.swap(Outfit(listOf("tee", "jeans")), "tee", TOP, mild)
        assertTrue("knit" in assertIs<Swap.NewOutfit>(s).outfit.itemIds)
    }
    @Test fun swapNeverKeepsAnotherDirtyItem() {
        val s = closet.markDirty("tee").markDirty("jeans").swap(Outfit(listOf("tee", "jeans")), "tee", TOP, mild)
        assertEquals(listOf("shirt", "slacks"), assertIs<Swap.Replace>(s).outfit.itemIds)
    }
    @Test fun swapReportsNothingClean() = assertEquals(
        Swap.NothingClean,
        Wardrobe(listOf(tee, jeans)).markDirty("tee").swap(Outfit(listOf("tee", "jeans")), "tee", TOP, mild))
    @Test fun swapWorksWhenItemWasDeleted() {
        val w = Wardrobe(closet.items - tee)
        assertEquals("shirt", assertIs<Swap.Replace>(w.swap(Outfit(listOf("tee", "jeans")), "tee", TOP, mild)).newId)
    }
}

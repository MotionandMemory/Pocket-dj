package com.outfitplanner.core

import kotlin.test.*

class LaundryTest {
    private val look = Outfit(listOf("tee", "jeans"))
    @Test fun shirtDirtyAfterOneWear() = assertTrue(closet.wear(look, 1).get("tee").isDirty)
    @Test fun pantsDirtyOnFifthWear() {
        var w = closet
        for (d in 1L..4L) w = w.wear(look, d)
        assertFalse(w.get("jeans").isDirty)
        assertTrue(w.wear(look, 5).get("jeans").isDirty)
    }
    @Test fun accessoryNeverDirtyFromWear() {
        var w = Wardrobe(listOf(item("belt", Category.ACCESSORY)))
        for (d in 1L..50L) w = w.wear(Outfit(listOf("belt")), d)
        assertFalse(w.get("belt").isDirty)
    }
    @Test fun sameOutfitSameDayCountsOnce() =
        assertEquals(1, closet.wear(look, 1).wear(Outfit(look.itemIds.reversed()), 1).get("jeans").wears)
    @Test fun sameOutfitNextDayCountsAgain() = assertEquals(2, closet.wear(look, 1).wear(look, 2).get("jeans").wears)
    @Test fun markedDirtyIsDirtyAtZeroWears() = assertTrue(closet.markDirty("coat").get("coat").isDirty)
    @Test fun laundryResetsWearsAndMarks() =
        assertEquals(closet.items, closet.wear(look, 1).markDirty("coat").laundryDay().items)
    @Test fun laundryLeavesExceptedItemsUnchanged() {
        val w = closet.wear(look, 1).markDirty("coat").laundryDay(setOf("tee"))
        assertTrue(w.get("tee").isDirty)
        assertFalse(w.get("coat").isDirty)
    }
}

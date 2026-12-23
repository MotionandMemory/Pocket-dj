package com.outfitplanner.core

import kotlin.test.*

class StateTest {
    private val start = AppState(closet).forDay(1)
    private fun AppState.todaySet() = today!!.itemIds.toSet()

    @Test fun staysTheSameAllDay() = assertEquals(start, start.forDay(1))
    @Test fun newDayGivesDifferentOutfit() = assertNotEquals(start.todaySet(), start.forDay(2).todaySet())
    @Test fun emptyClosetHasNoOutfitUntilClothesArrive() {
        val empty = AppState().forDay(1)
        assertNull(empty.today)
        assertNotNull(empty.saveItem(tee).saveItem(jeans).forDay(1).today)
    }
    @Test fun anotherGoesThroughEveryOutfitThenRepeats() {
        var s = start
        val seen = mutableListOf(s.todaySet())
        repeat(5) { s = s.another(1); seen += s.todaySet() }
        assertEquals(6, seen.toSet().size)
        assertNotNull(s.another(1).today)
        assertNotEquals(s.todaySet(), s.another(1).todaySet())
    }
    @Test fun wornOutfitStaysOnShow() {
        val worn = start.wearToday(1)
        assertTrue(worn.isWorn(1))
        assertEquals(start.today, worn.forDay(1).today)
        assertEquals(worn, worn.wearToday(1))
    }
    @Test fun wearIgnoredWhenTodayHasDirtyItem() {
        val s = start.markDirty(start.today!!.itemIds.first())
        assertEquals(s, s.wearToday(1))
    }
    @Test fun undoRestoresAfterLaundry() {
        val dirty = start.wearToday(1).markDirty("coat")
        assertEquals(dirty.wardrobe, dirty.laundryDay(emptySet()).undo().wardrobe)
    }
    @Test fun undoAfterDoubleTapStillUndoesTheWear() =
        assertEquals(start.wardrobe, start.wearToday(1).wearToday(1).undo().wardrobe)
    @Test fun wearUndoIsOnlyOfferedWhileWearIsTheLastChange() {
        val worn = start.wearToday(1)
        assertTrue(worn.canUndoWear(1))
        assertFalse(worn.markDirty("coat").canUndoWear(1))
        assertFalse(start.canUndoWear(1))
    }
    @Test fun editingKeepsTheCurrentWearCount() {
        val before = start.item("jeans")!!
        val s = AppState(closet).choose(Outfit(listOf("tee", "jeans")), 1).wearToday(1).editItem(before.copy(name = "Old jeans"))
        assertEquals("Old jeans" to 1, s.item("jeans")!!.let { it.name to it.wears })
    }
    @Test fun addingClothesIsNotLostByUndo() {
        val s = start.wearToday(1).saveItem(item("new", Category.TOP)).undo()
        assertTrue(s.wardrobe.items.any { it.id == "new" })
    }
    @Test fun favoriteKeepsOriginalItemsAfterSwap() {
        val fav = Outfit(listOf("tee", "jeans"))
        val s = start.toggleFavorite(fav).markDirty("tee")
        assertIs<Swap.Replace>(s.fix(fav))
        assertEquals(listOf(fav), s.favorites)
        assertFalse(s.toggleFavorite(Outfit(listOf("jeans", "tee"))).isFavorite(fav))
    }
    @Test fun fixUsesCategoryOfDeletedItem() {
        val s = start.deleteItem("tee")
        assertEquals(listOf("shirt", "jeans"), assertIs<Swap.Replace>(s.fix(Outfit(listOf("tee", "jeans")))).outfit.itemIds)
    }
    @Test fun fixReturnsNullWhenNothingIsWrong() = assertNull(start.fix(Outfit(listOf("tee", "jeans"))))
    @Test fun deletedItemLeavesToday() {
        val id = start.today!!.itemIds.first()
        assertFalse(id in start.deleteItem(id).forDay(1).todaySet())
    }
    @Test fun coldDayPicksCoat() = assertTrue("coat" in AppState(closet, tempC = -3.0).forDay(1).todaySet())
}

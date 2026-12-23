package com.outfitplanner.core

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.*
import kotlin.test.*

class RepositoryTest {
    private val file = File(Files.createTempDirectory("closet").toFile(), "closet.json")

    @Test fun wearSurvivesReopen() = runBlocking {
        val r = WardrobeRepository(file)
        r.update { AppState(closet).forDay(1).wearToday(1) }
        assertEquals(r.state.value, WardrobeRepository(file).state.value)
        assertTrue(WardrobeRepository(file).state.value.isWorn(1))
    }
    @Test fun simultaneousChangesAreAllKept() = runBlocking {
        val r = WardrobeRepository(file)
        (1..40).map { launch(Dispatchers.Default) { r.update { s -> s.saveItem(item("i$it", Category.TOP)) } } }.joinAll()
        assertEquals(40, WardrobeRepository(file).state.value.wardrobe.items.size)
    }
    @Test fun damagedFileIsSetAsideNotErased() {
        file.writeText("{half a file")
        assertEquals(AppState(), WardrobeRepository(file).state.value)
        assertEquals("{half a file", file.parentFile.listFiles()!!.single { "damaged" in it.name }.readText())
    }
}

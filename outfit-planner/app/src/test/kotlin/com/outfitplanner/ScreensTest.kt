package com.outfitplanner

import android.graphics.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.outfitplanner.core.*
import com.outfitplanner.ui.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule val screen = createComposeRule()
    private val app: OutfitApp = ApplicationProvider.getApplicationContext()
    private val state get() = app.repository.state.value

    private fun put(id: String, name: String, c: Category, color: Int, w: Int, h: Int) {
        val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(picture).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 60f, 60f, Paint().apply { this.color = color })
        app.photos.save(id, picture, false)
        runBlocking { app.repository.update { it.saveItem(Item(id, name, c, listOf("navy"), 3, 3, c.defaultLimit)) } }
    }

    private fun fill() {
        put("tee", "White tee", Category.TOP, 0xFFB9C2CE.toInt(), 600, 620)
        put("polo", "Green polo", Category.TOP, 0xFF2F6B4F.toInt(), 600, 640)
        put("jeans", "Blue jeans", Category.BOTTOM, 0xFF33507A.toInt(), 420, 900)
        put("boots", "Brown boots", Category.SHOES, 0xFF6B4A32.toInt(), 600, 380)
        runBlocking { app.repository.update { it.choose(Outfit(listOf("tee", "jeans", "boots")), todayNumber()) } }
    }

    private fun shoot(name: String) {
        screen.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { screen.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun emptyClosetInvitesFirstPhoto() {
        screen.setContent { OutfitTheme { OutfitsUi() } }
        screen.onNodeWithText("Start with your first photo").assertIsDisplayed()
        screen.onNodeWithText("Add clothes").performClick()
        screen.onNodeWithText("Take photo").assertIsDisplayed()
    }

    @Test fun wearThisCountsOnceAndUndoes() {
        fill()
        screen.setContent { OutfitTheme { OutfitsUi() } }
        Thread.sleep(500)
        shoot("today")
        screen.onNodeWithText("Wear this").performClick()
        screen.waitUntil(5000) { state.isWorn(todayNumber()) }
        assertTrue(state.item("tee")!!.isDirty)
        screen.onNodeWithText("Worn today · Undo").performClick()
        screen.waitUntil(5000) { !state.item("tee")!!.isDirty }
    }

    @Test fun dirtyItemOffersSwap() {
        fill()
        screen.setContent { OutfitTheme { OutfitsUi("tee") } }
        screen.onNodeWithText("Mark as dirty").performClick()
        screen.onNodeWithText("Swap in Green polo?").assertIsDisplayed()
        screen.onNodeWithText("Use this").performClick()
        screen.waitUntil(5000) { state.today!!.itemIds == listOf("polo", "jeans", "boots") }
    }

    @Test fun laundryDayEmptiesPile() {
        fill()
        runBlocking { app.repository.update { it.markDirty("tee").markDirty("jeans") } }
        screen.setContent { OutfitTheme { OutfitsUi(startTab = Tab.Dirty) } }
        Thread.sleep(500)
        shoot("dirty")
        screen.onNodeWithText("Laundry day").performClick()
        screen.onAllNodesWithText("Blue jeans").onLast().performClick()
        screen.onNodeWithText("Everything else is clean").performClick()
        screen.waitUntil(5000) { !state.item("tee")!!.isDirty }
        assertTrue(state.item("jeans")!!.isDirty)
    }

    @Test fun closetShowsEveryItem() {
        fill()
        screen.setContent { OutfitTheme { OutfitsUi(startTab = Tab.Closet) } }
        Thread.sleep(500)
        listOf("White tee", "Blue jeans", "Brown boots").forEach { screen.onNodeWithText(it).assertExists() }
        shoot("closet")
    }
}

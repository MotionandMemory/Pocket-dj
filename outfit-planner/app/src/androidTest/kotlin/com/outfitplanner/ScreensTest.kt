package com.outfitplanner

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.outfitplanner.core.*
import com.outfitplanner.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val screen = createComposeRule()
    private val app: OutfitApp = ApplicationProvider.getApplicationContext()
    private val state get() = app.repository.state.value

    @Before fun startEmpty() = app.reset()

    private fun shoot(name: String) {
        screen.waitForIdle()
        saveScreen(name, screen.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test fun emptyClosetInvitesFirstPhoto() {
        screen.setContent { OutfitTheme { OutfitsUi() } }
        screen.onNodeWithText("Start with your first photo").assertIsDisplayed()
        screen.onNodeWithText("Add clothes").performClick()
        screen.onNodeWithText("Take photo").assertIsDisplayed()
    }

    @Test fun wearThisCountsOnceAndUndoes() {
        app.fill()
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
        app.fill()
        screen.setContent { OutfitTheme { OutfitsUi("tee") } }
        screen.onNodeWithText("Mark as dirty").performClick()
        screen.onNodeWithText("Swap in Green polo?").assertIsDisplayed()
        screen.onNodeWithText("Use this").performClick()
        screen.waitUntil(5000) { state.today!!.itemIds == listOf("polo", "jeans", "boots") }
    }

    @Test fun laundryDayEmptiesPile() {
        app.fill()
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
        app.fill()
        screen.setContent { OutfitTheme { OutfitsUi(startTab = Tab.Closet) } }
        Thread.sleep(500)
        listOf("White tee", "Blue jeans", "Brown boots").forEach { screen.onNodeWithText(it).assertExists() }
        shoot("closet")
    }
}

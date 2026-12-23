package com.outfitplanner

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.outfitplanner.core.*
import com.outfitplanner.widget.OutfitWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Draws the real widget the way a home screen does, and taps it. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
class WidgetTest {
    @get:Rule val screen = createComposeRule()
    private val app: OutfitApp = ApplicationProvider.getApplicationContext()
    private val state get() = app.repository.state.value
    private lateinit var widget: FrameLayout

    @Before fun startEmpty() = app.reset()

    private fun show(name: String) {
        val views = runBlocking { OutfitWidget().compose(app, size = DpSize(340.dp, 220.dp)) }
        screen.setContent {
            AndroidView({ FrameLayout(it).also { f -> f.addView(views.apply(it, f)); widget = f } }, Modifier.size(340.dp, 220.dp))
        }
        screen.waitForIdle()
        saveScreen(name, screen.onRoot().captureToImage().asAndroidBitmap())
    }

    private fun View.all(): List<View> =
        listOf(this) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).all() } }.orEmpty())

    private fun texts() = widget.all().filterIsInstance<TextView>().map { it.text.toString() }

    private fun tap(find: (View) -> Boolean) = screen.runOnUiThread {
        var view: View? = widget.all().first(find)
        while (view != null && !view.hasOnClickListeners()) view = view.parent as? View
        assertTrue(view!!.performClick())
    }

    @Test fun wearButtonWorks() {
        app.fill()
        show("widget")
        assertTrue(texts().containsAll(listOf("Wear this", "Another")))
        tap { it is TextView && it.text.toString() == "Wear this" }
        screen.waitUntil(10_000) { state.isWorn(todayNumber()) }
        assertEquals(1, state.item("jeans")!!.wears)
    }

    @Test fun anotherButtonWorks() {
        app.fill()
        show("widget-another")
        tap { it is TextView && it.text.toString() == "Another" }
        screen.waitUntil(10_000) { "polo" in state.today!!.itemIds }
    }

    @Test fun heartWorks() {
        app.fill()
        show("widget-heart")
        tap { it.contentDescription == "Add to favorites" }
        screen.waitUntil(10_000) { state.favorites.size == 1 }
    }

    @Test fun dirtyItemAsksForAFix() {
        app.fill()
        runBlocking { app.repository.update { it.markDirty("tee") } }
        show("widget-dirty")
        assertTrue("Fix dirty item" in texts())
    }

    @Test fun nothingCleanShowsLaundryPrompt() {
        app.fill()
        runBlocking { app.repository.update { it.markDirty("jeans").copy(today = null) } }
        show("widget-laundry")
        assertTrue("Is it laundry day?" in texts())
    }

    @Test fun emptyClosetInvitesFirstClothes() {
        show("widget-empty")
        assertTrue("Add your first clothes" in texts())
    }
}

package com.outfitplanner

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.outfitplanner.core.*
import com.outfitplanner.widget.WidgetContent
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private fun item(id: String, c: Category) = Item(id, id, c, listOf("black"), 3, 3, c.defaultLimit)
    private val ready = AppState(Wardrobe(listOf(item("tee", Category.TOP), item("jeans", Category.BOTTOM)))).forDay(7)

    private fun expect(state: AppState, vararg texts: String) = runGlanceAppWidgetUnitTest {
        setContext(ApplicationProvider.getApplicationContext())
        setAppWidgetSize(DpSize(320.dp, 220.dp))
        provideComposable { WidgetContent(state, 7) }
        texts.forEach { onNode(hasText(it)).assertExists() }
    }

    @Test fun showsTodaysItems() = expect(ready, "tee", "jeans", "Wear this", "Another")
    @Test fun wornOutfitStaysOnShow() = expect(ready.wearToday(7), "tee", "Worn today")
    @Test fun dirtyItemAsksForAFix() = expect(ready.markDirty("tee"), "Fix dirty item")
    @Test fun nothingCleanShowsLaundryPrompt() = expect(ready.copy(today = null), "Is it laundry day?")
    @Test fun emptyClosetInvitesFirstClothes() = expect(AppState(), "Add your first clothes")
}

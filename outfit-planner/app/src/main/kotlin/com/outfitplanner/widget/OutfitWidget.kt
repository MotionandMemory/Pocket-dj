package com.outfitplanner.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.outfitplanner.R
import com.outfitplanner.core.*
import com.outfitplanner.outfits
import com.outfitplanner.todayNumber
import com.outfitplanner.ui.*

private const val PICTURE_SIDE = 300

class OutfitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.outfits
        app.prepareToday()
        provideContent {
            val state by app.repository.state.collectAsState()
            WidgetContent(state, todayNumber())
        }
    }
}

class OutfitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = OutfitWidget()
}

class WearAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.outfits.change { it.forDay(todayNumber()).wearToday(todayNumber()) }
    }
}

class AnotherAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.outfits.change { it.forDay(todayNumber()).another(todayNumber()) }
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.outfits.change { s -> s.today?.let(s::toggleFavorite) ?: s }
    }
}

private fun open(context: Context, itemId: String? = null): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (itemId != null) {
            // The address makes each item's tap distinct to Android.
            data = "outfits://item/$itemId".toUri()
            putExtra(EXTRA_ITEM, itemId)
        }
    }

@Composable
fun WidgetContent(state: AppState, day: Long) {
    val context = LocalContext.current
    val look = state.today
    Column(GlanceModifier.fillMaxSize().background(ColorProvider(Color.White)).cornerRadius(24.dp).padding(12.dp)) {
        if (look == null) {
            val clothes = state.wardrobe.items
            val (title, hint) = when {
                clothes.isEmpty() -> "Add your first clothes" to "Tap to open your closet"
                clothes.none { it.isDirty } -> "Add more clothes" to "An outfit needs a top and pants, or a dress"
                else -> "Nothing clean to wear" to "Is it laundry day?"
            }
            Column(
                GlanceModifier.fillMaxSize().clickable(actionStartActivity(open(context))),
                Alignment.CenterVertically, Alignment.CenterHorizontally,
            ) {
                Line(title, Ink, 17)
                Line(hint, Quiet, 14)
            }
            return@Column
        }
        val worn = state.isWorn(day)
        val broken = !worn && state.unavailable(look).isNotEmpty()
        val (main, extras) = layOut(look.itemIds.mapNotNull(state::item))
        // Side by side, because a widget is wider than it is tall.
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            (main + extras).take(5).forEach { item ->
                val picture = remember(item.id, item.id in state.pressed) {
                    context.outfits.photos.load(item.id, item.id in state.pressed, PICTURE_SIDE)
                }
                Box(
                    GlanceModifier.defaultWeight().fillMaxHeight().padding(4.dp).clickable(actionStartActivity(open(context, item.id))),
                    Alignment.Center,
                ) {
                    if (picture == null) Line(item.name, Quiet, 13)
                    else Image(ImageProvider(picture), item.name, GlanceModifier.fillMaxSize())
                }
            }
        }
        Row(GlanceModifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                worn -> Pill("Worn today", Color(0xFFDFE5FC), Ink, GlanceModifier.defaultWeight())
                broken -> Pill("Fix dirty item", Blue, Color.White, GlanceModifier.defaultWeight().clickable(actionStartActivity(open(context))))
                else -> Pill("Wear this", Blue, Color.White, GlanceModifier.defaultWeight().clickable(actionRunCallback<WearAction>()))
            }
            Spacer(GlanceModifier.width(8.dp))
            Pill("Another", Ground, Ink, GlanceModifier.width(88.dp).clickable(actionRunCallback<AnotherAction>()))
            Spacer(GlanceModifier.width(4.dp))
            val on = state.isFavorite(look)
            Box(GlanceModifier.size(44.dp).clickable(actionRunCallback<FavoriteAction>()), Alignment.Center) {
                Image(
                    ImageProvider(if (on) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                    if (on) "Remove from favorites" else "Add to favorites", GlanceModifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun Pill(text: String, fill: Color, ink: Color, modifier: GlanceModifier) = Box(
    modifier.height(44.dp).background(ColorProvider(fill)).cornerRadius(22.dp), Alignment.Center,
) { Line(text, ink, 15) }

@Composable
private fun Line(text: String, ink: Color, size: Int) = Text(
    text,
    style = TextStyle(ColorProvider(ink), size.sp, FontWeight.Medium, textAlign = TextAlign.Center),
    maxLines = 2,
)

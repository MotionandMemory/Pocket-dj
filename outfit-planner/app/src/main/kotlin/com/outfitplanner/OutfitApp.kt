package com.outfitplanner

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.updateAll
import com.outfitplanner.core.*
import com.outfitplanner.photo.PhotoStore
import com.outfitplanner.widget.OutfitWidget
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Context.outfits: OutfitApp get() = applicationContext as OutfitApp

fun todayNumber(): Long = LocalDate.now().toEpochDay()

class OutfitApp : Application() {
    val repository by lazy { WardrobeRepository(File(filesDir, "closet.json")) }
    val photos by lazy { PhotoStore(this) }
    val settings by lazy { Settings(this) }

    /** Changes the wardrobe, then redraws the home screen. */
    suspend fun change(edit: (AppState) -> AppState): AppState {
        val next = repository.update(edit)
        OutfitWidget().updateAll(this)
        return next
    }

    /** Gets today's weather and outfit if they are not there yet. */
    suspend fun prepareToday(): AppState {
        val day = todayNumber()
        val state = repository.state.value
        val place = state.place
        if (state.tempDay != day) {
            val temp = place?.let { withContext(Dispatchers.IO) { WeatherClient().tempC(it.lat, it.lon) } }
            repository.update { it.copy(tempC = temp, tempDay = if (temp == null) 0 else day) }
        }
        return repository.update { it.forDay(day) }
    }

    /** Null when no key has been entered. */
    fun gemini(): GeminiClient? =
        settings.key?.let { GeminiClient(it, settings.imageModel, settings.textModel) }
}

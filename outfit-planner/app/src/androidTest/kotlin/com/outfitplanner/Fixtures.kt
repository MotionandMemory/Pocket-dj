package com.outfitplanner

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.outfitplanner.core.*
import java.io.File
import kotlinx.coroutines.runBlocking

fun OutfitApp.reset() = runBlocking { repository.update { AppState() }; Unit }

private fun OutfitApp.put(id: String, name: String, c: Category, color: Int, w: Int, h: Int) {
    val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(picture).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 60f, 60f, Paint().apply { this.color = color })
    photos.save(id, picture, false)
    runBlocking { repository.update { it.saveItem(Item(id, name, c, listOf("navy"), 3, 3, c.defaultLimit)) } }
}

fun OutfitApp.fill() {
    put("tee", "White tee", Category.TOP, 0xFFB9C2CE.toInt(), 600, 620)
    put("polo", "Green polo", Category.TOP, 0xFF2F6B4F.toInt(), 600, 640)
    put("jeans", "Blue jeans", Category.BOTTOM, 0xFF33507A.toInt(), 420, 900)
    put("boots", "Brown boots", Category.SHOES, 0xFF6B4A32.toInt(), 600, 380)
    runBlocking { repository.update { it.choose(Outfit(listOf("tee", "jeans", "boots")), todayNumber()) } }
}

/** Gradle copies this folder off the device after the tests. */
fun saveScreen(name: String, picture: Bitmap) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    val small = Bitmap.createScaledBitmap(picture.copy(Bitmap.Config.ARGB_8888, false), 411, 411 * picture.height / picture.width, true)
    File(folder).mkdirs()
    File(folder, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
}

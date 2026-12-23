package com.outfitplanner.core

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Keeps the state in one file. The app and the widget share a single instance. */
class WardrobeRepository(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val current = MutableStateFlow(load())
    val state: StateFlow<AppState> = current.asStateFlow()

    suspend fun update(change: (AppState) -> AppState): AppState = withContext(Dispatchers.IO) {
        lock.withLock {
            val next = change(current.value)
            if (next != current.value) {
                save(next)
                current.value = next
            }
            next
        }
    }

    private fun load(): AppState {
        if (!file.exists()) return AppState()
        return try {
            json.decodeFromString(file.readText())
        } catch (_: IllegalArgumentException) {
            file.renameTo(File(file.parentFile, "${file.name}.damaged-${System.currentTimeMillis()}"))
            AppState()
        }
    }

    /** Writes beside the real file first, so a crash cannot leave half a wardrobe. */
    private fun save(state: AppState) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(json.encodeToString(state))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

package com.outfitplanner

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {
    private val app: OutfitApp = ApplicationProvider.getApplicationContext()
    @After fun clear() { app.settings.key = null }

    @Test fun keyIsReadableByTheAppButStoredEncrypted() {
        app.settings.key = " secret-key "
        assertEquals("secret-key", Settings(app).key)
        val stored = app.getSharedPreferences("settings", Context.MODE_PRIVATE).all.values.toString()
        assertFalse("secret-key" in stored)
    }
}

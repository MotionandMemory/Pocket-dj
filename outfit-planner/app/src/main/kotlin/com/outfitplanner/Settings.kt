package com.outfitplanner

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.outfitplanner.core.DEFAULT_IMAGE_MODEL
import com.outfitplanner.core.DEFAULT_TEXT_MODEL
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ALIAS = "outfits"
private const val IV_BYTES = 12

/** Holds the Google key, encrypted with a key that never leaves this phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var key: String?
        get() = prefs.getString("key", null)?.let(::decrypt)
        set(value) = prefs.edit {
            if (value.isNullOrBlank()) remove("key") else putString("key", encrypt(value.trim()))
        }

    val hasKey: Boolean get() = prefs.contains("key")

    var imageModel: String
        get() = prefs.getString("imageModel", null) ?: DEFAULT_IMAGE_MODEL
        set(value) = prefs.edit { putString("imageModel", value.trim().ifEmpty { null }) }

    var textModel: String
        get() = prefs.getString("textModel", null) ?: DEFAULT_TEXT_MODEL
        set(value) = prefs.edit { putString("textModel", value.trim().ifEmpty { null }) }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String? = try {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    } catch (_: GeneralSecurityException) {
        null
    }
}

package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface ApiKeyStorage {
    fun saveApiKey(apiKey: String)
    fun getApiKey(): String?
    fun clearApiKey()
    fun hasApiKey(): Boolean
    fun isAutoTranslateEnabled(): Boolean
    fun setAutoTranslateEnabled(enabled: Boolean)
}

/**
 * Encrypts the user's Gemini API key with an AES-256-GCM key held in Android Keystore
 * and persists the ciphertext + IV in private SharedPreferences.
 */
class KeystoreApiKeyStorage(context: Context) : ApiKeyStorage {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return
        }
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val encrypted = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
        val ivEncoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val dataEncoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)

        prefs.edit()
            .putString(KEY_API_CIPHERTEXT, dataEncoded)
            .putString(KEY_API_IV, ivEncoded)
            .apply()
    }

    override fun getApiKey(): String? {
        val dataEncoded = prefs.getString(KEY_API_CIPHERTEXT, null) ?: return null
        val ivEncoded = prefs.getString(KEY_API_IV, null) ?: return null
        return try {
            val secretKey = getOrCreateSecretKey()
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            val encrypted = Base64.decode(dataEncoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    override fun clearApiKey() {
        prefs.edit()
            .remove(KEY_API_CIPHERTEXT)
            .remove(KEY_API_IV)
            .apply()
    }

    override fun hasApiKey(): Boolean = !getApiKey().isNullOrBlank()

    override fun isAutoTranslateEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_TRANSLATE, true)

    override fun setAutoTranslateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_TRANSLATE, enabled).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec =
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "emojiboard_gemini_key_aes"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val PREFS_NAME = "emojiboard_secure_prefs"
        private const val KEY_API_CIPHERTEXT = "encrypted_gemini_key"
        private const val KEY_API_IV = "encrypted_gemini_iv"
        private const val KEY_AUTO_TRANSLATE = "auto_translate_on_pause"
    }
}

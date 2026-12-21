package com.bochishido.nexus.skydive.gemini

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-local encrypted storage for the user's personal Gemini API key.
 * The key is not placed in BuildConfig, resources, logs, diagnostics or source.
 *
 * Google recommends server-side API-key use for production mobile applications.
 * This device-side option is a private-use convenience and is not an unextractable
 * server credential: a compromised device/runtime can expose a key while in use.
 */
class GeminiCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun save(rawApiKey: String) {
        val apiKey = GeminiProviderPolicy.normalizeApiKey(rawApiKey)
            ?: throw IllegalArgumentException("GEMINI_API_KEY_INVALID")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(cipher.iv.size + encrypted.size)
        System.arraycopy(cipher.iv, 0, packed, 0, cipher.iv.size)
        System.arraycopy(encrypted, 0, packed, cipher.iv.size, encrypted.size)
        check(
            preferences.edit()
                .putString(CREDENTIAL_RECORD_PREFERENCE, Base64.encodeToString(packed, Base64.NO_WRAP))
                .commit(),
        ) { "GEMINI_CREDENTIAL_SAVE_FAILED" }
    }

    @Synchronized
    fun load(): String? {
        val stored = preferences.getString(CREDENTIAL_RECORD_PREFERENCE, null) ?: return null
        return try {
            val packed = Base64.decode(stored, Base64.NO_WRAP)
            if (packed.size <= GCM_IV_BYTES + GCM_TAG_BYTES) {
                throw IllegalStateException("GEMINI_CREDENTIAL_INVALID")
            }
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext)
            GeminiProviderPolicy.normalizeApiKey(String(plaintext, Charsets.UTF_8))
                ?: throw IllegalStateException("GEMINI_CREDENTIAL_INVALID")
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        check(preferences.edit().remove(CREDENTIAL_RECORD_PREFERENCE).commit()) {
            "GEMINI_CREDENTIAL_CLEAR_FAILED"
        }
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
            // Ciphertext is already removed; stale unreferenced key material cannot decrypt it.
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nexus_skydive_gemini_api_aes_gcm_v1"
        private const val PREFERENCES_NAME = "nexus_gemini_secure_settings"
        private const val CREDENTIAL_RECORD_PREFERENCE = "gemini_credential_record_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    }
}

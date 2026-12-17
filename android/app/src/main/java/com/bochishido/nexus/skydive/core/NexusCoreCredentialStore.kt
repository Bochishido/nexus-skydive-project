package com.bochishido.nexus.skydive.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * Stores the Core Worker URL and bearer token as one AES-256-GCM encrypted
 * record. The encryption key is non-exportable and held by Android Keystore.
 */
class NexusCoreCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun save(config: CoreConnectionConfig) {
        val normalizedUrl = CoreEndpointPolicy.normalizeBaseUrl(config.baseUrl)
            ?: throw IllegalArgumentException("INVALID_CORE_ENDPOINT")
        require(CoreEndpointPolicy.isValidAccessToken(config.accessToken)) {
            "INVALID_CORE_TOKEN"
        }

        val plaintext = JSONObject()
            .put("baseUrl", normalizedUrl)
            .put("accessToken", config.accessToken)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext)
        val packed = ByteArray(cipher.iv.size + encrypted.size)
        System.arraycopy(cipher.iv, 0, packed, 0, cipher.iv.size)
        System.arraycopy(encrypted, 0, packed, cipher.iv.size, encrypted.size)

        check(preferences.edit()
            .putString(ENCRYPTED_CONFIG_KEY, Base64.encodeToString(packed, Base64.NO_WRAP))
            .commit()
        ) { "CORE_SETTINGS_SAVE_FAILED" }
    }

    @Synchronized
    fun load(): CoreConnectionConfig? {
        val stored = preferences.getString(ENCRYPTED_CONFIG_KEY, null) ?: return null
        return try {
            val packed = Base64.decode(stored, Base64.NO_WRAP)
            if (packed.size <= GCM_IV_BYTES + GCM_TAG_BYTES) {
                throw IllegalStateException("INVALID_ENCRYPTED_CORE_SETTINGS")
            }
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext)
            val json = JSONObject(String(plaintext, Charsets.UTF_8))
            val baseUrl = CoreEndpointPolicy.normalizeBaseUrl(json.optString("baseUrl"))
                ?: throw IllegalStateException("INVALID_STORED_CORE_ENDPOINT")
            val token = json.optString("accessToken")
            if (!CoreEndpointPolicy.isValidAccessToken(token)) {
                throw IllegalStateException("INVALID_STORED_CORE_TOKEN")
            }
            CoreConnectionConfig(baseUrl, token)
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        check(preferences.edit().remove(ENCRYPTED_CONFIG_KEY).commit()) {
            "CORE_SETTINGS_CLEAR_FAILED"
        }
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
            // The encrypted record is already removed; a stale unreferenced key
            // is not usable without its ciphertext.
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
        private const val KEY_ALIAS = "nexus_skydive_core_settings_aes_gcm_v1"
        private const val PREFERENCES_NAME = "nexus_core_secure_settings"
        private const val ENCRYPTED_CONFIG_KEY = "encrypted_core_config_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    }
}

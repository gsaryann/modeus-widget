package org.gsaryann.modeuswidget.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class EncryptedSessionStore(context: Context) : SessionStore {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    override fun read(): SessionMaterial? {
        val ivEncoded = preferences.getString(KEY_IV, null) ?: return null
        val cipherEncoded = preferences.getString(KEY_CIPHER, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(TAG_LENGTH_BITS, Base64.decode(ivEncoded, Base64.NO_WRAP))
            )
            val clear = cipher.doFinal(Base64.decode(cipherEncoded, Base64.NO_WRAP))
            val json = JSONObject(String(clear, Charsets.UTF_8))
            val expiry = if (json.isNull("expiresAt")) null else Instant.ofEpochSecond(json.getLong("expiresAt"))
            val session = SessionMaterial(
                idToken = json.getString("idToken"),
                commonAuthId = if (json.isNull("commonAuthId")) null else json.getString("commonAuthId"),
                expiresAt = expiry,
                tokenType = json.optString("tokenType", "Bearer").ifBlank { "Bearer" }
            )
            if (session.isExpired()) {
                clear()
                null
            } else session
        } catch (_: Exception) {
            clear()
            null
        }
    }

    override fun write(session: SessionMaterial) {
        val json = JSONObject()
            .put("idToken", session.idToken)
            .put("commonAuthId", session.commonAuthId)
            .put("expiresAt", session.expiresAt?.epochSecond)
            .put("tokenType", session.tokenType)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    override fun clear() {
        preferences.edit().remove(KEY_IV).remove(KEY_CIPHER).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES = "modeus_secure_session"
        const val KEY_IV = "session_iv"
        const val KEY_CIPHER = "session_ciphertext"
        const val KEY_ALIAS = "modeus_session_aes"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
    }
}

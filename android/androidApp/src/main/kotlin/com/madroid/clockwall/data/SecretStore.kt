package com.madroid.clockwall.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the secret iCal link is kept. It's never logged and never leaves the tablet except to fetch the calendar. */
interface SecretStore {
    /** Whether a link is saved, without decrypting it. */
    val hasCalendarUrl: Flow<Boolean>
    suspend fun calendarUrl(): String?
    suspend fun setCalendarUrl(url: String?)
}

private val Context.secretStore: DataStore<Preferences> by preferencesDataStore(name = "secrets")

/**
 * The iCal link, encrypted with AES-GCM under a key that lives in the Android Keystore and can't be
 * exported; only the ciphertext is saved, in DataStore. Jetpack Security's EncryptedSharedPreferences
 * is deprecated, so it isn't used.
 */
class KeystoreSecretStore(private val context: Context) : SecretStore {
    private val key = stringPreferencesKey("ical")

    override val hasCalendarUrl: Flow<Boolean> = context.secretStore.data.map { it[key] != null }

    override suspend fun calendarUrl(): String? {
        val stored = context.secretStore.data.first()[key] ?: return null
        return runCatching { decrypt(stored) }.getOrNull()   // a lost key (e.g. after a restore) reads as "no link"
    }

    override suspend fun setCalendarUrl(url: String?) {
        context.secretStore.edit { p ->
            val t = url?.trim().orEmpty()
            if (t.isEmpty()) p.remove(key) else p[key] = encrypt(t)
        }
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = c.iv
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(byteArrayOf(iv.size.toByte()) + iv + ct, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val all = Base64.decode(stored, Base64.NO_WRAP)
        val ivLen = all[0].toInt()
        val iv = all.copyOfRange(1, 1 + ivLen)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(c.doFinal(all, 1 + ivLen, all.size - 1 - ivLen), Charsets.UTF_8)
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "clockwall-ical"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}

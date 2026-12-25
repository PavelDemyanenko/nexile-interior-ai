package com.app.data.network

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

actual fun createSecureStorage(): SecureStorage {
    val context = AppContextHolder.context
        ?: throw IllegalStateException("AppContextHolder not initialized")
    return AndroidSecureStorage(context)
}

object AppContextHolder {
    var context: Context? = null
}

private class AndroidSecureStorage(context: Context) : SecureStorage {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "designgen_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key)
            else putString(key, value)
        }.apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }
}

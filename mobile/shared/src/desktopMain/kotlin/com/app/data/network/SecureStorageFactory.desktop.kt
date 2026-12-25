package com.app.data.network

import java.util.prefs.Preferences

actual fun createSecureStorage(): SecureStorage = DesktopSecureStorage()

private class DesktopSecureStorage : SecureStorage {
    private val prefs = Preferences.userRoot().node("com_app_designgen")

    override fun getString(key: String): String? = prefs.get(key, null)

    override fun putString(key: String, value: String?) {
        if (value == null) prefs.remove(key)
        else prefs.put(key, value)
    }

    override fun clear() {
        try {
            prefs.clear()
        } catch (_: Exception) {
        }
    }
}

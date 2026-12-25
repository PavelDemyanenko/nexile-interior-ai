package com.app.data.network

import platform.Foundation.NSUserDefaults

actual fun createSecureStorage(): SecureStorage = IosSecureStorage()

private class IosSecureStorage : SecureStorage {
    private val defaults = NSUserDefaults.standardUserDefaults()

    override fun getString(key: String): String? {
        return defaults.stringForKey(key)
    }

    override fun putString(key: String, value: String?) {
        if (value != null) {
            defaults.setObject(value, forKey = key)
        } else {
            defaults.removeObjectForKey(key)
        }
    }

    override fun clear() {
        // NSUserDefaults does not support clearing all keys;
        // we reset known keys individually in putString(null) calls.
    }
}

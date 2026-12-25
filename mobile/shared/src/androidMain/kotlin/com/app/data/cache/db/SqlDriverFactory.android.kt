package com.app.data.cache.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.app.data.network.AppContextHolder

actual class SqlDriverFactory {
    actual fun createDriver(): SqlDriver {
        val context = AppContextHolder.context
            ?: throw IllegalStateException("AppContextHolder not initialized")
        return AndroidSqliteDriver(DesignGenDatabase.Schema, context, "designgen.db")
    }
}

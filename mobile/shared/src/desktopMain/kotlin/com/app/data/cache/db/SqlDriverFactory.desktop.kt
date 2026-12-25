package com.app.data.cache.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver

actual class SqlDriverFactory {
    actual fun createDriver(): SqlDriver {
        val dbPath = System.getProperty("java.io.tmpdir") + "/designgen.db"
        val driver = JdbcSqliteDriver("jdbc:sqlite:$dbPath")
        DesignGenDatabase.Schema.create(driver)
        return driver
    }
}

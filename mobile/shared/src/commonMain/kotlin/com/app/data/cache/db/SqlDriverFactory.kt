package com.app.data.cache.db

import app.cash.sqldelight.db.SqlDriver

expect class SqlDriverFactory() {
    fun createDriver(): SqlDriver
}

package com.dailybabel.shared.platform

import app.cash.sqldelight.db.SqlDriver

/**
 * Platform bridge for the bundled SQLite database.
 *
 * `commonMain` never imports Android/Room/JDBC types — it only sees [SqlDriver].
 * Android supplies `AndroidSqliteDriver` (which copies `assets/daily_babel.db`
 * on first launch); iOS will supply `NativeSqliteDriver`; Web a worker driver.
 */
expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

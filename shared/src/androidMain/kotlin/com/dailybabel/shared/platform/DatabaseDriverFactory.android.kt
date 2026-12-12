package com.dailybabel.shared.platform

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.dailybabel.db.BabelDatabase
import com.dailybabel.shared.DatabaseConfig

/**
 * Android actual for the bundled database.
 *
 * Milestone 1 will place the verifier-approved `daily_babel.db` under
 * `clients/android-app/src/main/assets/`. Until then the copy step is a no-op
 * and `AndroidSqliteDriver` creates an empty schema, so Milestone 0 has no
 * runtime dependency on pipeline output.
 */
actual class DatabaseDriverFactory(private val context: Context) {

    actual fun createDriver(): SqlDriver {
        copyBundledDatabaseIfPresent()

        // TODO(M2): register an AndroidSqliteDriver.Callback that enables
        //          `PRAGMA foreign_keys = ON` for every connection.
        return AndroidSqliteDriver(
            schema = BabelDatabase.Schema,
            context = context,
            name = DatabaseConfig.DB_FILE_NAME
        )
    }

    private fun copyBundledDatabaseIfPresent() {
        val databaseFile = context.getDatabasePath(DatabaseConfig.DB_FILE_NAME)
        if (databaseFile.exists()) return

        // Absence is expected during Milestone 0 (no verified asset yet).
        runCatching {
            context.assets.open(DatabaseConfig.DB_FILE_NAME).use { input ->
                databaseFile.parentFile?.mkdirs()
                databaseFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}

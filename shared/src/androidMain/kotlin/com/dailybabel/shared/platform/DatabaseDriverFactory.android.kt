package com.dailybabel.shared.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.dailybabel.db.BabelDatabase
import com.dailybabel.shared.config.DatabaseConfig
import java.io.File

/**
 * Android actual for the bundled database (M2 contract, spec 02 §4).
 *
 * Responsibilities:
 *  1. copy `assets/daily_babel.db` to the app database directory on first launch
 *     (`AndroidSqliteDriver` never copies assets itself), and
 *  2. assert the copied bundle's `PRAGMA user_version == 1`.
 *
 * A version-0 bundle looks like a fresh database to `SQLiteOpenHelper`, which
 * would replay `onCreate` and crash with "table ... already exists". Failing
 * loudly here is the release gate, not an inconvenience.
 *
 * Absence of the asset is tolerated only for the pre-bundle bootstrapping path:
 * `AndroidSqliteDriver` then creates the schema at [BabelDatabase.Schema]'s
 * version, which is exactly what the verifier stamps into the shipped bundle.
 */
actual class DatabaseDriverFactory(private val context: Context) {

    actual fun createDriver(): SqlDriver {
        // Drift guard: the config constant and the generated schema must agree.
        check(DatabaseConfig.SCHEMA_VERSION == BabelDatabase.Schema.version) {
            "DatabaseConfig.SCHEMA_VERSION=${DatabaseConfig.SCHEMA_VERSION} does not match " +
                "BabelDatabase.Schema.version=${BabelDatabase.Schema.version}."
        }

        copyBundledDatabaseOnFirstLaunch()

        return AndroidSqliteDriver(
            schema = BabelDatabase.Schema,
            context = context,
            name = DatabaseConfig.DB_FILE_NAME,
            callback = ForeignKeyEnforcingCallback(BabelDatabase.Schema),
        )
    }

    private fun copyBundledDatabaseOnFirstLaunch() {
        val databaseFile = context.getDatabasePath(DatabaseConfig.DB_FILE_NAME)
        if (databaseFile.exists()) {
            verifySchemaVersion(databaseFile)
            return
        }

        val copied = runCatching {
            context.assets.open(DatabaseConfig.DB_FILE_NAME).use { input ->
                databaseFile.parentFile?.mkdirs()
                databaseFile.outputStream().use { output -> input.copyTo(output) }
            }
            true
        }.getOrDefault(false)

        if (copied) verifySchemaVersion(databaseFile)
    }

    private fun verifySchemaVersion(databaseFile: File) {
        if (!databaseFile.exists() || databaseFile.length() == 0L) return

        val database: SQLiteDatabase = try {
            SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
        } catch (error: SQLiteException) {
            throw IllegalStateException(
                "Bundled ${DatabaseConfig.DB_FILE_NAME} is unreadable; rebuild it with " +
                    "verifier/packs/ja/scripts/build_verified_db.py.",
                error,
            )
        }

        try {
            database.rawQuery("PRAGMA user_version", null).use { cursor ->
                val version = if (cursor.moveToFirst()) cursor.getLong(0) else 0L
                check(version == DatabaseConfig.SCHEMA_VERSION) {
                    "Bundled ${DatabaseConfig.DB_FILE_NAME} has PRAGMA user_version=$version, " +
                        "expected ${DatabaseConfig.SCHEMA_VERSION}. Version 0 would be treated as a " +
                        "fresh database and replay onCreate."
                }
            }
        } finally {
            database.close()
        }
    }
}

/** Enables `PRAGMA foreign_keys = ON` for every connection. */
private class ForeignKeyEnforcingCallback(
    schema: SqlSchema<app.cash.sqldelight.db.QueryResult.Value<Unit>>,
) : AndroidSqliteDriver.Callback(schema) {
    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.setForeignKeyConstraintsEnabled(true)
    }
}

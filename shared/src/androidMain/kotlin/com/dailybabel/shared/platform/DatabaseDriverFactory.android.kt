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
import java.io.FileNotFoundException

/**
 * Android actual for the bundled database (M2 contract, spec 02 §4).
 *
 * Responsibilities:
 *  1. copy `assets/daily_babel.db` into the app database directory on first
 *     launch (`AndroidSqliteDriver` never copies assets itself),
 *  2. do that copy **atomically** so an interrupted launch can never leave a
 *     half-written database behind, and
 *  3. verify the copied bundle against [BundledDatabasePolicy] (user_version
 *     *and* the additive-column markers) and re-copy a stale database instead
 *     of cold-booting into "no such column" crashes (audit DEF-01).
 *
 * A version-0 bundle looks like a fresh database to `SQLiteOpenHelper`, which
 * would replay `onCreate` and crash with "table ... already exists". Failing
 * loudly here is the release gate, not an inconvenience.
 *
 * A corrupt or truncated destination file is deleted and re-copied from the
 * asset. Absence of the asset is tolerated for the pre-bundle bootstrapping
 * path: `AndroidSqliteDriver` then creates the schema at
 * [BabelDatabase.Schema]'s version, exactly what the verifier stamps into the
 * shipped bundle.
 */
actual class DatabaseDriverFactory(private val context: Context) {

    actual fun createDriver(): SqlDriver {
        // Drift guard: the config constant and the generated schema must agree.
        check(DatabaseConfig.SCHEMA_VERSION == BabelDatabase.Schema.version) {
            "DatabaseConfig.SCHEMA_VERSION=${DatabaseConfig.SCHEMA_VERSION} does not match " +
                "BabelDatabase.Schema.version=${BabelDatabase.Schema.version}."
        }

        prepareBundledDatabase()

        return AndroidSqliteDriver(
            schema = BabelDatabase.Schema,
            context = context,
            name = DatabaseConfig.DB_FILE_NAME,
            callback = ForeignKeyEnforcingCallback(BabelDatabase.Schema),
        )
    }

    /**
     * Make sure [DatabaseConfig.DB_FILE_NAME] is present and valid before the
     * driver opens it. Never leaves a partial file in place.
     */
    private fun prepareBundledDatabase() {
        val databaseFile = context.getDatabasePath(DatabaseConfig.DB_FILE_NAME)

        if (databaseFile.exists() && databaseFile.length() > 0L && isCompatibleBundle(databaseFile)) {
            return
        }

        // A 0-byte or corrupt file (e.g. from a killed first launch) is not a
        // valid bundle; remove it before falling back to the asset.
        if (databaseFile.exists() && !databaseFile.delete()) {
            throw IllegalStateException(
                "Unable to replace unreadable ${DatabaseConfig.DB_FILE_NAME} at " +
                    "${databaseFile.absolutePath}.",
            )
        }

        copyBundledDatabase(databaseFile)
    }

    private fun copyBundledDatabase(destination: File) {
        val asset = try {
            context.assets.open(DatabaseConfig.DB_FILE_NAME)
        } catch (missing: FileNotFoundException) {
            // Bootstrapping path: no verified bundle shipped yet. Let
            // SQLDelight create the schema so the app still runs.
            return
        } catch (error: Exception) {
            throw IllegalStateException(
                "Unable to read bundled ${DatabaseConfig.DB_FILE_NAME} from assets.",
                error,
            )
        }

        destination.parentFile?.mkdirs()
        val temp = File(destination.parentFile, "${destination.name}.tmp")
        try {
            asset.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (error: Exception) {
            temp.delete()
            throw IllegalStateException(
                "Failed to copy bundled ${DatabaseConfig.DB_FILE_NAME} from assets.",
                error,
            )
        }

        if (!isCompatibleBundle(temp)) {
            temp.delete()
            throw IllegalStateException(
                "Bundled ${DatabaseConfig.DB_FILE_NAME} does not match the v${DatabaseConfig.SCHEMA_VERSION} " +
                    "schema (user_version or required columns). Rebuild it with " +
                    "verifier/packs/ja/scripts/build_verified_db.py.",
            )
        }

        // Same-directory rename is atomic on Android; the copy fallback only
        // runs on the rare filesystem that refuses it.
        if (!temp.renameTo(destination)) {
            try {
                temp.copyTo(destination, overwrite = true)
            } catch (error: Exception) {
                throw IllegalStateException(
                    "Failed to install bundled ${DatabaseConfig.DB_FILE_NAME}.",
                    error,
                )
            } finally {
                temp.delete()
            }
        }
    }

    private fun isCompatibleBundle(databaseFile: File): Boolean {
        if (!databaseFile.exists() || databaseFile.length() == 0L) return false

        val database: SQLiteDatabase = try {
            SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
        } catch (error: SQLiteException) {
            return false
        }

        return database.use { db ->
            try {
                val userVersion = db.rawQuery("PRAGMA user_version", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else -1L
                }
                val columns = buildSet {
                    // requiredColumns spans several tables (M5.1), so every
                    // referenced table has to contribute its qualified names.
                    BundledDatabasePolicy.requiredTables.forEach { table ->
                        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                            while (cursor.moveToNext()) {
                                add("$table." + cursor.getString(1))
                            }
                        }
                    }
                }
                BundledDatabasePolicy.isCompatible(
                    userVersion = userVersion,
                    requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                    presentColumns = columns,
                )
            } catch (error: SQLiteException) {
                false
            }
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

package com.dailybabel.shared.platform

import app.cash.sqldelight.db.SqlDriver

/**
 * Platform bridge for the bundled SQLite database.
 *
 * `commonMain` never imports Android/Room/JDBC types — it only sees [SqlDriver].
 *
 * M2 CONTRACT — the Android driver factory MUST:
 * 1. copy `assets/daily_babel.db` to `context.getDatabasePath(DB_FILE_NAME)`
 *    on first run (`AndroidSqliteDriver` itself never copies assets), and
 * 2. verify the copied file's `PRAGMA user_version` equals the release
 *    `SCHEMA_VERSION` (currently `1`, stamped by
 *    `verifier/packs/ja/scripts/build_verified_db.py`). A version-0 bundle is
 *    treated as a fresh database, so SQLiteOpenHelper would replay
 *    `onCreate` and fail with "table ... already exists".
 *
 * iOS supplies `NativeSqliteDriver`; Web a worker driver — both must perform
 * the same user_version check against the bundled file.
 */
expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

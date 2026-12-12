package com.dailybabel.shared.config

/**
 * Single source of truth for the bundled database artifact.
 *
 * The verified bundle is compiled by `verifier/` (`daily_babel.db`,
 * `PRAGMA user_version = 1`) and copied into
 * `clients/android-app/src/main/assets/`. Every platform (Android now;
 * iOS/Web later) resolves the file through these constants so the name and
 * schema version are never duplicated in platform code.
 *
 * Contract note (M1 F1): a bundle carrying `user_version = 0` is treated by
 * SQLiteOpenHelper as a *fresh* database, which would replay `onCreate` and
 * fail with "table ... already exists". [SCHEMA_VERSION] is therefore asserted
 * by `DatabaseDriverFactory` on every launch.
 */
object DatabaseConfig {
    const val DB_FILE_NAME: String = "daily_babel.db"
    const val DEFAULT_LANGUAGE_CODE: String = "ja"
    const val SCHEMA_VERSION: Long = 1L
}

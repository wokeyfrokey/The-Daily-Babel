package com.dailybabel.shared

/**
 * Single source of truth for the bundled database artifact.
 *
 * The verified bundle is compiled by `verifier/` and copied into
 * `clients/android-app/src/main/assets/` at Milestone 1. Every platform
 * (Android now; iOS/Web later) resolves the file through this constant so the
 * name is never duplicated in code.
 */
object DatabaseConfig {
    const val DB_FILE_NAME: String = "daily_babel.db"
    const val DEFAULT_LANGUAGE_CODE: String = "ja"
}

package com.dailybabel.shared

/**
 * Compatibility shim retained for code written against the Milestone 0
 * contract (`com.dailybabel.shared.DatabaseConfig`).
 *
 * The canonical home is now [com.dailybabel.shared.config.DatabaseConfig].
 * Both objects expose compile-time constants, so no runtime indirection or
 * allocation is introduced.
 */
object DatabaseConfig {
    const val DB_FILE_NAME: String = com.dailybabel.shared.config.DatabaseConfig.DB_FILE_NAME
    const val DEFAULT_LANGUAGE_CODE: String =
        com.dailybabel.shared.config.DatabaseConfig.DEFAULT_LANGUAGE_CODE
    const val SCHEMA_VERSION: Long = com.dailybabel.shared.config.DatabaseConfig.SCHEMA_VERSION
}

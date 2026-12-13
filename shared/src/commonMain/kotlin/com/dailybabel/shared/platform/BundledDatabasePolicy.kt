package com.dailybabel.shared.platform

/**
 * Pure compatibility policy for an on-device database against the bundled
 * asset (spec 02 §4, audit DEF-01).
 *
 * `PRAGMA user_version` alone is not enough: v5.0.0 shipped *additive* schema
 * columns (`scene_badge_id`, external provenance) without bumping the version,
 * so an install that kept a pre-5.0 database passed the version check and then
 * cold-booted into "no such column" crashes. The factory must therefore
 * verify the marker columns the runtime queries actually touch, and treat a
 * mismatched database as stale (delete + re-copy from the asset).
 */
object BundledDatabasePolicy {

    /**
     * Columns whose presence marks a database as carrying the M5.1 shape.
     * Keep this list to columns `SELECT`ed unconditionally on the boot path.
     *
     * These are the *additive* columns shipped after the first 5.x database
     * (scene badges, archive distribution state, edition-scoped telemetry).
     * A pre-M5.1 install kept `user_version = 1`, so version equality alone
     * let it through and the first query crashed with "no such column".
     */
    val requiredColumns: Set<String> = setOf(
        "newspaper_editions.scene_badge_id",
        "edition_progress.is_distributed",
        "player_mistake_logs.edition_id",
        "player_mistake_logs.block_id",
    )

    /**
     * Distinct tables named by [requiredColumns]. The factory must run
     * `PRAGMA table_info` once per table before calling [isCompatible].
     */
    val requiredTables: Set<String> =
        requiredColumns.mapTo(linkedSetOf()) { it.substringBefore('.') }

    /**
     * @param userVersion `PRAGMA user_version` of the candidate database.
     * @param requiredVersion [com.dailybabel.shared.config.DatabaseConfig.SCHEMA_VERSION].
     * @param presentColumns qualified `table.column` names from `PRAGMA table_info`.
     */
    fun isCompatible(
        userVersion: Long,
        requiredVersion: Long,
        presentColumns: Set<String>,
    ): Boolean = userVersion == requiredVersion && presentColumns.containsAll(requiredColumns)

    /** Builds the qualified column set for one `PRAGMA table_info(x)` result. */
    fun qualifiedColumns(table: String, columns: Iterable<String>): Set<String> =
        columns.map { "$table.$it" }.toSet()
}

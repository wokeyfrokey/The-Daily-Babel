package com.dailybabel.shared.platform

import com.dailybabel.shared.config.DatabaseConfig
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * DEF-01: a pre-v5.0.0 database carries the same `user_version` as the
 * shipped bundle but lacks the additive columns the boot path selects. The
 * policy must reject it so the factory re-copies the asset.
 */
class BundledDatabasePolicyTest {

    private val v5Columns = BundledDatabasePolicy.requiredColumns + setOf(
        "newspaper_editions.id",
        "newspaper_editions.edition_key",
    )

    @Test
    fun `matching version and additive columns is compatible`() {
        assertTrue(
            BundledDatabasePolicy.isCompatible(
                userVersion = DatabaseConfig.SCHEMA_VERSION,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = v5Columns,
            ),
        )
    }

    @Test
    fun `stale database missing scene_badge_id is rejected`() {
        val legacy = setOf("newspaper_editions.id", "newspaper_editions.edition_key")
        assertFalse(
            BundledDatabasePolicy.isCompatible(
                userVersion = DatabaseConfig.SCHEMA_VERSION,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = legacy,
            ),
        )
    }

    @Test
    fun `wrong user_version is rejected even with full columns`() {
        assertFalse(
            BundledDatabasePolicy.isCompatible(
                userVersion = 0,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = v5Columns,
            ),
        )
    }

    /**
     * A pre-M5.1 database still carries `user_version = 1` *and* the v5.0
     * `scene_badge_id`, so it must be rejected on the other additive columns.
     * Rejection makes `isCompatibleBundle()` return false, which drives
     * `prepareBundledDatabase()` into a clean delete + re-copy from assets.
     */
    @Test
    fun `stale database missing edition_progress_is_distributed is rejected`() {
        val legacy = v5Columns - "edition_progress.is_distributed"
        assertFalse(
            BundledDatabasePolicy.isCompatible(
                userVersion = DatabaseConfig.SCHEMA_VERSION,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = legacy,
            ),
        )
    }

    @Test
    fun `stale database missing player_mistake_logs_edition_id is rejected`() {
        val legacy = v5Columns - "player_mistake_logs.edition_id"
        assertFalse(
            BundledDatabasePolicy.isCompatible(
                userVersion = DatabaseConfig.SCHEMA_VERSION,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = legacy,
            ),
        )
    }

    @Test
    fun `stale database missing player_mistake_logs_block_id is rejected`() {
        val legacy = v5Columns - "player_mistake_logs.block_id"
        assertFalse(
            BundledDatabasePolicy.isCompatible(
                userVersion = DatabaseConfig.SCHEMA_VERSION,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = legacy,
            ),
        )
    }

    @Test
    fun `required tables cover every qualified required column`() {
        assertTrue(
            BundledDatabasePolicy.requiredTables == setOf(
                "newspaper_editions",
                "edition_progress",
                "player_mistake_logs",
            ),
        )
        BundledDatabasePolicy.requiredColumns.forEach { qualified ->
            assertTrue(
                qualified.substringBefore('.') in BundledDatabasePolicy.requiredTables,
                "requiredTables is missing the table for $qualified",
            )
        }
    }

    @Test
    fun `qualifiedColumns prefixes table names`() {
        assertTrue(
            BundledDatabasePolicy.qualifiedColumns(
                "newspaper_editions",
                listOf("scene_badge_id", "id"),
            ) == setOf("newspaper_editions.scene_badge_id", "newspaper_editions.id"),
        )
    }
}

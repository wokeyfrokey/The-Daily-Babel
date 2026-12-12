package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.TelemetrySummary
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary
import com.dailybabel.shared.domain.telemetry.ErrorCategoryBreakdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Silent telemetry (`player_mistake_logs`) for First-Try Accuracy, Hint
 * Dependency and Delayed SM-2 Retention analytics (spec 03 §4), plus the
 * v5.0.0 edition-scoped Reader Grading recap (spec 02 §5).
 *
 * `edition_id` / `block_id` are nullable: script-lab and lexicon reviews are
 * standalone, while newspaper desks always stamp their edition scope.
 */
class SrsTelemetryRepository(private val driver: SqlDriver) :
    TelemetryStore,
    EditionGradingStore {

    override suspend fun record(entry: MistakeLogEntry) {
        withContext(Dispatchers.Default) {
            val editionId = entry.editionId
            val blockId = entry.blockId
            if (editionId == null || blockId == null) {
                // Standalone lab review: both scope columns stay NULL. A literal
                // NULL insert avoids relying on a nullable-bind API that older
                // SQLDelight drivers do not expose.
                driver.runUpdate(
                    sql = INSERT_LOG_STANDALONE,
                    parameters = 7,
                    binders = {
                        bindString(0, entry.languageCode)
                        bindString(1, entry.itemType.databaseKey)
                        bindString(2, entry.itemRefId)
                        bindString(3, entry.errorCategory)
                        bindLong(4, if (entry.usedHint) 1L else 0L)
                        bindLong(5, if (entry.firstTrySuccess) 1L else 0L)
                        bindLong(6, entry.occurredAtMillis)
                    },
                )
            } else {
                driver.runUpdate(
                    sql = INSERT_LOG_SCOPED,
                    parameters = 9,
                    binders = {
                        bindString(0, entry.languageCode)
                        bindLong(1, editionId)
                        bindLong(2, blockId)
                        bindString(3, entry.itemType.databaseKey)
                        bindString(4, entry.itemRefId)
                        bindString(5, entry.errorCategory)
                        bindLong(6, if (entry.usedHint) 1L else 0L)
                        bindLong(7, if (entry.firstTrySuccess) 1L else 0L)
                        bindLong(8, entry.occurredAtMillis)
                    },
                )
            }
        }
    }

    override suspend fun summary(languageCode: String): TelemetrySummary =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_SUMMARY,
                parameters = 1,
                binders = { bindString(0, languageCode) },
            ) { cursor ->
                TelemetrySummary(
                    totalReviews = cursor.getIntOr(0),
                    firstTryCorrect = cursor.getIntOr(1),
                    hintUses = cursor.getIntOr(2),
                )
            }.firstOrNull() ?: TelemetrySummary(0, 0, 0)
        }

    /**
     * Session-scoped recap for one edition (spec 02 §5).
     *
     * Counts are distinct blocks, not raw log rows, so a block retried inside
     * the same session can never inflate the denominator. `firstTryCleanCount`
     * excludes any block that also logged a failure row.
     */
    override suspend fun editionGradingSummary(editionId: Long): EditionGradingSummary =
        withContext(Dispatchers.Default) {
            val totalBlocks = driver.runQuery(
                sql = COUNT_BLOCKS,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor -> cursor.getIntOr(0) }.firstOrNull() ?: 0

            val cleanCount = driver.runQuery(
                sql = COUNT_FIRST_TRY_CLEAN,
                parameters = 2,
                binders = {
                    bindLong(0, editionId)
                    bindLong(1, editionId)
                },
            ) { cursor -> cursor.getIntOr(0) }.firstOrNull() ?: 0

            val hintCount = driver.runQuery(
                sql = COUNT_HINT_ASSISTED,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor -> cursor.getIntOr(0) }.firstOrNull() ?: 0

            val ripCount = driver.runQuery(
                sql = COUNT_RIP_ITEMS,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor -> cursor.getIntOr(0) }.firstOrNull() ?: 0

            val byCategory = LinkedHashMap<String, MutableList<String>>()
            driver.runQuery(
                sql = SELECT_CATEGORY_ROWS,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor ->
                val category = cursor.getStringOr(0)
                val refId = cursor.getStringOr(1)
                byCategory.getOrPut(category) { mutableListOf() }
                    .let { refs -> if (refId.isNotBlank() && refId !in refs) refs += refId }
            }
            val breakdowns = byCategory.entries
                .filter { it.key.isNotBlank() }
                .map { (category, refs) ->
                    ErrorCategoryBreakdown(
                        category = category,
                        mistakeCount = refs.size,
                        sampleItemRefIds = refs.take(3),
                    )
                }
                .sortedByDescending { it.mistakeCount }

            EditionGradingSummary.of(
                editionId = editionId,
                totalBlocks = totalBlocks,
                firstTryCleanCount = cleanCount,
                hintAssistedCount = hintCount,
                mistakeBreakdowns = breakdowns,
                dueRipKanjiCount = ripCount,
            )
        }

    /** Rows for one item, newest first — used by the pilot CSV export. */
    suspend fun historyFor(
        itemType: String,
        itemRefId: String,
        limit: Int = 100,
        languageCode: String = "ja",
    ): List<MistakeLogEntry> = withContext(Dispatchers.Default) {
        driver.runQuery(
            sql = SELECT_HISTORY,
            parameters = 4,
            binders = {
                bindString(0, languageCode)
                bindString(1, itemType)
                bindString(2, itemRefId)
                bindLong(3, limit.toLong())
            },
        ) { cursor ->
            MistakeLogEntry(
                languageCode = cursor.getStringOr(0),
                itemType = com.dailybabel.shared.domain.srs.ItemType
                    .fromDatabaseKey(cursor.getStringOr(1)) ?: com.dailybabel.shared.domain.srs.ItemType.LEX,
                itemRefId = cursor.getStringOr(2),
                errorCategory = cursor.getStringOr(3),
                usedHint = cursor.getIntOr(4) == 1,
                firstTrySuccess = cursor.getIntOr(5) == 1,
                occurredAtMillis = cursor.getLong(6) ?: 0L,
                editionId = cursor.getLong(7),
                blockId = cursor.getLong(8),
            )
        }
    }

    private companion object {
        const val INSERT_LOG_SCOPED = """
            INSERT INTO player_mistake_logs
                (language_code, edition_id, block_id, item_type, item_ref_id,
                 error_category, used_hint, first_try_success, occurred_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """

        const val INSERT_LOG_STANDALONE = """
            INSERT INTO player_mistake_logs
                (language_code, edition_id, block_id, item_type, item_ref_id,
                 error_category, used_hint, first_try_success, occurred_at)
            VALUES (?, NULL, NULL, ?, ?, ?, ?, ?, ?)
        """

        const val SELECT_SUMMARY = """
            SELECT COUNT(*),
                   COALESCE(SUM(first_try_success), 0),
                   COALESCE(SUM(used_hint), 0)
            FROM player_mistake_logs
            WHERE language_code = ?
        """

        const val SELECT_HISTORY = """
            SELECT language_code, item_type, item_ref_id, error_category,
                   used_hint, first_try_success, occurred_at, edition_id, block_id
            FROM player_mistake_logs
            WHERE language_code = ? AND item_type = ? AND item_ref_id = ?
            ORDER BY occurred_at DESC
            LIMIT ?
        """

        const val COUNT_BLOCKS = """
            SELECT COUNT(*) FROM newspaper_blocks WHERE edition_id = ?
        """

        const val COUNT_FIRST_TRY_CLEAN = """
            SELECT COUNT(DISTINCT block_id)
            FROM player_mistake_logs
            WHERE edition_id = ? AND first_try_success = 1
              AND block_id NOT IN (
                  SELECT block_id FROM player_mistake_logs
                  WHERE edition_id = ? AND first_try_success = 0
              )
        """

        const val COUNT_HINT_ASSISTED = """
            SELECT COUNT(DISTINCT block_id)
            FROM player_mistake_logs
            WHERE edition_id = ? AND used_hint = 1
        """

        const val COUNT_RIP_ITEMS = """
            SELECT COUNT(DISTINCT item_ref_id)
            FROM player_mistake_logs
            WHERE edition_id = ?
              AND error_category IN ('hiraganization', 'stroke_order')
        """

        const val SELECT_CATEGORY_ROWS = """
            SELECT error_category, item_ref_id
            FROM player_mistake_logs
            WHERE edition_id = ?
            ORDER BY occurred_at DESC
        """
    }
}

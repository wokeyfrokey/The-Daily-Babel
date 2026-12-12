package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.TelemetrySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Silent telemetry (`player_mistake_logs`) for First-Try Accuracy, Hint
 * Dependency and Delayed SM-2 Retention analytics (spec 03 §4).
 */
class SrsTelemetryRepository(private val driver: SqlDriver) : TelemetryStore {

    override suspend fun record(entry: MistakeLogEntry) {
        withContext(Dispatchers.Default) {
            driver.runUpdate(
                sql = INSERT_LOG,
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
            )
        }
    }

    private companion object {
        const val INSERT_LOG = """
            INSERT INTO player_mistake_logs
                (language_code, item_type, item_ref_id, error_category,
                 used_hint, first_try_success, occurred_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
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
                   used_hint, first_try_success, occurred_at
            FROM player_mistake_logs
            WHERE language_code = ? AND item_type = ? AND item_ref_id = ?
            ORDER BY occurred_at DESC
            LIMIT ?
        """
    }
}

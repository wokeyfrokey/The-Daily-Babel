package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
import com.dailybabel.shared.data.internal.runUpdateCount
import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.MinigamePayloadCodec
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.domain.model.CommercialLicensePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Newspaper editions, blocks and task-driven progress (`edition_progress`).
 *
 * `saveProgress` is called by `NewspaperStateHolder` after **every** solved
 * block, which is what keeps the sticky masthead at a truthful 0%–100% even if
 * the process dies mid-edition.
 */
class NewspaperRepository(private val driver: SqlDriver) :
    EditionProgressStore,
    NewspaperContentStore,
    LibraryCatalogStore {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun editions(languageCode: String): List<EditionSummary> =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_EDITIONS,
                parameters = 1,
                binders = { bindString(0, languageCode) },
            ) { cursor ->
                EditionSummary(
                    editionId = cursor.getLong(0) ?: 0L,
                    languageCode = cursor.getStringOr(1),
                    jlptLevel = cursor.getStringOr(2),
                    editionNumber = cursor.getIntOr(3),
                    sectionType = cursor.getStringOr(4),
                    titleTarget = cursor.getStringOr(5),
                    titleGloss = cursor.getStringOr(6),
                    isBenchmarkTest = cursor.getIntOr(7) == 1,
                    percentComplete = cursor.getIntOr(8),
                    sceneBadgeId = cursor.getStringOr(9, "bulletin"),
                )
            }
        }

    override suspend fun blocks(editionId: Long): List<NewspaperBlockDto> =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_BLOCKS,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor ->
                val rawPayload = cursor.getStringOr(10)
                // Never drop a block: an unknown payload degrades to
                // `MinigamePayload.Unknown`, so `totalBlocks` (and therefore the
                // 0%–100% auto-save) always matches the database row count.
                NewspaperBlockDto(
                    blockId = cursor.getLong(0) ?: 0L,
                    editionId = cursor.getLong(1) ?: 0L,
                    blockOrder = cursor.getIntOr(2),
                    minigameType = cursor.getStringOr(3),
                    targetText = cursor.getStringOr(4),
                    phoneticMarkup = cursor.getString(5),
                    englishTranslation = cursor.getStringOr(6),
                    targetGrammarId = cursor.getString(7),
                    payload = MinigamePayloadCodec.decode(rawPayload),
                )
            }
        }

    override suspend fun loadProgress(editionId: Long): EditionProgressSnapshot? =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_PROGRESS,
                parameters = 1,
                binders = { bindLong(0, editionId) },
            ) { cursor ->
                EditionProgressSnapshot(
                    editionId = editionId,
                    completedBlockIds = decodeBlockIds(cursor.getStringOr(1, "[]")),
                    percentComplete = cursor.getIntOr(2).coerceIn(0, 100),
                    lastUpdatedAtMillis = cursor.getLong(3) ?: 0L,
                    isDistributed = cursor.getIntOr(4) == 1,
                )
            }.firstOrNull()
        }

    override suspend fun saveProgress(snapshot: EditionProgressSnapshot) {
        withContext(Dispatchers.Default) {
            val completedIds = snapshot.completedBlockIds.sorted()
            val encoded = json.encodeToString(ListSerializer(Long.serializer()), completedIds)
            val bindAll: SqlPreparedStatement.() -> Unit = {
                bindString(0, encoded)
                bindLong(1, snapshot.percentComplete.toLong())
                bindLong(2, if (snapshot.isDistributed) 1L else 0L)
                bindLong(3, snapshot.lastUpdatedAtMillis)
                bindLong(4, snapshot.editionId)
            }
            // SQLite 3.18 has no UPSERT (3.24+). `INSERT OR REPLACE` would delete
            // and re-insert the row, which is not what an auto-save means; update
            // first and only insert when the row does not exist yet.
            val updated = driver.runUpdateCount(
                sql = UPDATE_PROGRESS,
                parameters = 5,
                binders = bindAll,
            )
            if (updated == 0L) {
                driver.runUpdate(
                    sql = INSERT_PROGRESS,
                    parameters = 5,
                    binders = bindAll,
                )
            }
        }
    }

    override suspend fun setDistributed(editionId: Long, isDistributed: Boolean) {
        withContext(Dispatchers.Default) {
            val flag = if (isDistributed) 1L else 0L
            val updated = driver.runUpdateCount(
                sql = UPDATE_DISTRIBUTED,
                parameters = 2,
                binders = {
                    bindLong(0, flag)
                    bindLong(1, editionId)
                },
            )
            if (updated == 0L) {
                driver.runUpdate(
                    sql = INSERT_DISTRIBUTED,
                    parameters = 2,
                    binders = {
                        bindLong(0, flag)
                        bindLong(1, editionId)
                    },
                )
            }
        }
    }

    override suspend fun publishedEditions(languageCode: String): List<EditionSummary> =
        editions(languageCode).filter { it.isPublished }

    override suspend fun attributions(): List<DataSourceAttribution> =
        withContext(Dispatchers.Default) {
            driver.runQuery(sql = SELECT_ATTRIBUTIONS) { cursor ->
                DataSourceAttribution(
                    sourceId = cursor.getStringOr(0),
                    datasetName = cursor.getStringOr(1),
                    licenseSpdx = cursor.getStringOr(2),
                    attributionText = cursor.getStringOr(3),
                    sourceUrl = cursor.getStringOr(4),
                    retrievedDate = cursor.getStringOr(5),
                    isCommercialSafe = CommercialLicensePolicy.isCommercialSafe(
                        cursor.getStringOr(2),
                    ),
                )
            }
        }

    /** Decode `edition_progress.completed_block_ids_json` without throwing. */
    fun decodeBlockIds(rawJson: String): Set<Long> {
        val parsed = runCatching {
            json.decodeFromString(ListSerializer(Long.serializer()), rawJson)
        }.getOrNull() ?: return emptySet()
        return parsed.toSet()
    }

    /** Utility for callers that already hold a decoded payload. */
    fun payloadOrNull(rawJson: String): MinigamePayload? =
        MinigamePayloadCodec.decodeOrNull(rawJson)

    private companion object {
        const val SELECT_EDITIONS = """
            SELECT e.edition_id, e.language_code, e.jlpt_level, e.edition_number,
                   e.section_type, e.title_target, e.title_gloss, e.is_benchmark_test,
                   COALESCE(p.percent_complete, 0), e.scene_badge_id
            FROM newspaper_editions e
            LEFT JOIN edition_progress p ON p.edition_id = e.edition_id
            WHERE e.language_code = ?
            ORDER BY e.jlpt_level, e.edition_number
        """

        const val SELECT_BLOCKS = """
            SELECT block_id, edition_id, block_order, minigame_type, target_text,
                   phonetic_markup, english_translation, target_grammar_id,
                   source_id, external_sentence_id, interactive_payload_json
            FROM newspaper_blocks
            WHERE edition_id = ?
            ORDER BY block_order
        """

        const val SELECT_PROGRESS = """
            SELECT edition_id, completed_block_ids_json, percent_complete,
                   last_updated_at, is_distributed
            FROM edition_progress
            WHERE edition_id = ?
        """

        const val UPDATE_PROGRESS = """
            UPDATE edition_progress
               SET completed_block_ids_json = ?, percent_complete = ?,
                   is_distributed = ?, last_updated_at = ?
             WHERE edition_id = ?
        """

        const val INSERT_PROGRESS = """
            INSERT INTO edition_progress
                (completed_block_ids_json, percent_complete, is_distributed,
                 last_updated_at, edition_id)
            VALUES (?, ?, ?, ?, ?)
        """

        const val UPDATE_DISTRIBUTED = """
            UPDATE edition_progress SET is_distributed = ? WHERE edition_id = ?
        """

        const val INSERT_DISTRIBUTED = """
            INSERT INTO edition_progress
                (is_distributed, completed_block_ids_json, percent_complete,
                 last_updated_at, edition_id)
            VALUES (?, '[]', 0, 0, ?)
        """

        const val SELECT_ATTRIBUTIONS = """
            SELECT source_id, dataset_name, license_spdx, attribution_text, source_url, retrieved_date
            FROM data_sources_attribution
            ORDER BY dataset_name
        """
    }
}

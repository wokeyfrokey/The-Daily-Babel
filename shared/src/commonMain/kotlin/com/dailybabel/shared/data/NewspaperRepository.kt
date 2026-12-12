package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.MinigamePayloadCodec
import com.dailybabel.shared.data.model.NewspaperBlockDto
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
                val payload = runCatching {
                    MinigamePayloadCodec.decode(rawPayload)
                }.getOrNull()
                if (payload == null) {
                    null
                } else {
                    NewspaperBlockDto(
                        blockId = cursor.getLong(0) ?: 0L,
                        editionId = cursor.getLong(1) ?: 0L,
                        blockOrder = cursor.getIntOr(2),
                        minigameType = cursor.getStringOr(3),
                        targetText = cursor.getStringOr(4),
                        phoneticMarkup = cursor.getString(5),
                        englishTranslation = cursor.getStringOr(6),
                        targetGrammarId = cursor.getString(7),
                        payload = payload,
                    )
                }
            }.filterNotNull()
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
                )
            }.firstOrNull()
        }

    override suspend fun saveProgress(snapshot: EditionProgressSnapshot) {
        withContext(Dispatchers.Default) {
            val completedIds = snapshot.completedBlockIds.sorted()
            val encoded = json.encodeToString(ListSerializer(Long.serializer()), completedIds)
            driver.runUpdate(
                sql = UPSERT_PROGRESS,
                parameters = 4,
                binders = {
                    bindLong(0, snapshot.editionId)
                    bindString(1, encoded)
                    bindLong(2, snapshot.percentComplete.toLong())
                    bindLong(3, snapshot.lastUpdatedAtMillis)
                },
            )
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
        runCatching { MinigamePayloadCodec.decode(rawJson) }.getOrNull()

    private companion object {
        const val SELECT_EDITIONS = """
            SELECT e.edition_id, e.language_code, e.jlpt_level, e.edition_number,
                   e.section_type, e.title_target, e.title_gloss, e.is_benchmark_test,
                   COALESCE(p.percent_complete, 0)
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
            SELECT edition_id, completed_block_ids_json, percent_complete, last_updated_at
            FROM edition_progress
            WHERE edition_id = ?
        """

        const val UPSERT_PROGRESS = """
            INSERT OR REPLACE INTO edition_progress
                (edition_id, completed_block_ids_json, percent_complete, last_updated_at)
            VALUES (?, ?, ?, ?)
        """

        const val SELECT_ATTRIBUTIONS = """
            SELECT source_id, dataset_name, license_spdx, attribution_text, source_url, retrieved_date
            FROM data_sources_attribution
            ORDER BY dataset_name
        """
    }
}

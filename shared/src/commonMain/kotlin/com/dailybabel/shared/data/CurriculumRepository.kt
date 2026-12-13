package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getLongOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
import com.dailybabel.shared.data.internal.runUpdateCount
import com.dailybabel.shared.data.model.GrammarPatternSummary
import com.dailybabel.shared.data.model.LexicalItemSummary
import com.dailybabel.shared.data.model.toSrsSchedule
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.SrsSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One hydrated `grammar_attachment_rules` row. */
data class GrammarAttachmentRuleRow(
    val grammarId: String,
    val precedingPos: String,
    val requiredInflection: String,
    val forbiddenFormsJson: String?,
    val polarityConstraint: String,
)

/**
 * Curriculum reads: the dual-track due queue plus lexical/grammar hydration for
 * `MorphophonemicValidator`.
 */
class CurriculumRepository(private val driver: SqlDriver) :
    SrsQueueStore,
    LexicalCatalogStore {

    override suspend fun dueSchedules(
        nowMillis: Long,
        languageCode: String,
        limit: Int,
    ): List<SrsSchedule> = withContext(Dispatchers.Default) {
        driver.runQuery(
            sql = SELECT_DUE,
            parameters = 3,
            binders = {
                bindString(0, languageCode)
                bindLong(1, nowMillis)
                bindLong(2, limit.toLong())
            },
        ) { cursor ->
            toSrsSchedule(
                languageCode = cursor.getStringOr(0),
                itemType = cursor.getStringOr(1),
                itemRefId = cursor.getStringOr(2),
                masteryStageLevel = cursor.getIntOr(3, 1),
                consecutiveCleanReviews = cursor.getIntOr(4),
                easeFactor = cursor.getDouble(5) ?: SrsSchedule.INITIAL_EASE_FACTOR,
                intervalDays = cursor.getIntOr(6),
                repetitions = cursor.getIntOr(7),
                nextDueAt = cursor.getLongOr(8),
            )
        }.filterNotNull()
    }

    override suspend fun dueCount(nowMillis: Long, languageCode: String): Int =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_DUE_COUNT,
                parameters = 2,
                binders = {
                    bindString(0, languageCode)
                    bindLong(1, nowMillis)
                },
            ) { cursor -> cursor.getIntOr(0) }.firstOrNull() ?: 0
        }

    override suspend fun upsert(schedule: SrsSchedule) {
        withContext(Dispatchers.Default) {
            val bindAll: SqlPreparedStatement.() -> Unit = {
                bindLong(0, schedule.masteryStage.level.toLong())
                bindLong(1, schedule.consecutiveCleanReviews.toLong())
                bindDouble(2, schedule.easeFactor)
                bindLong(3, schedule.intervalDays.toLong())
                bindLong(4, schedule.repetitions.toLong())
                bindLong(5, schedule.nextDueAtMillis)
                bindString(6, schedule.languageCode)
                bindString(7, schedule.itemType.databaseKey)
                bindString(8, schedule.itemRefId)
            }
            // SQLite 3.18 has no UPSERT. Update by the UNIQUE triple first so the
            // AUTOINCREMENT `srs_id` is preserved across reviews, then insert only
            // when the item has never been introduced.
            val updated = driver.runUpdateCount(
                sql = UPDATE_SCHEDULE,
                parameters = 9,
                binders = bindAll,
            )
            if (updated == 0L) {
                driver.runUpdate(
                    sql = INSERT_SCHEDULE,
                    parameters = 9,
                    binders = bindAll,
                )
            }
        }
    }

    /** Read one persisted schedule without requiring the item to be due. */
    override suspend fun scheduleFor(
        itemType: ItemType,
        itemRefId: String,
        languageCode: String,
    ): SrsSchedule? = withContext(Dispatchers.Default) {
        driver.runQuery(
            sql = SELECT_SCHEDULE,
            parameters = 3,
            binders = {
                bindString(0, languageCode)
                bindString(1, itemType.databaseKey)
                bindString(2, itemRefId)
            },
        ) { cursor ->
            toSrsSchedule(
                languageCode = cursor.getStringOr(0),
                itemType = cursor.getStringOr(1),
                itemRefId = cursor.getStringOr(2),
                masteryStageLevel = cursor.getIntOr(3, 1),
                consecutiveCleanReviews = cursor.getIntOr(4),
                easeFactor = cursor.getDouble(5) ?: SrsSchedule.INITIAL_EASE_FACTOR,
                intervalDays = cursor.getIntOr(6),
                repetitions = cursor.getIntOr(7),
                nextDueAt = cursor.getLongOr(8),
            )
        }.firstOrNull()
    }

    override suspend fun lexicalItem(lexId: Long): LexicalItemSummary? =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_LEXICAL,
                parameters = 1,
                binders = { bindLong(0, lexId) },
            ) { cursor ->
                LexicalItemSummary(
                    lexId = cursor.getLongOr(0),
                    languageCode = cursor.getStringOr(1),
                    headwordScript = cursor.getString(2),
                    primaryReading = cursor.getStringOr(3),
                    posTag = cursor.getStringOr(4),
                    lexicalStratum = cursor.getStringOr(5),
                    jlptTag = cursor.getStringOr(6),
                    glossEn = cursor.getStringOr(7),
                    funFactNote = cursor.getString(8),
                )
            }.firstOrNull()
        }

    /**
     * Real distractor rows for THE RIP's reading / meaning choices.
     *
     * The query deliberately excludes the item under review by both reading and
     * gloss so a distractor can never accidentally be correct.
     */
    override suspend fun lexicalDistractors(
        correctReading: String,
        correctGloss: String,
        languageCode: String,
        limit: Int,
    ): List<LexicalItemSummary> = withContext(Dispatchers.Default) {
        if (limit <= 0) return@withContext emptyList()
        driver.runQuery(
            sql = SELECT_DISTRACTORS,
            parameters = 4,
            binders = {
                bindString(0, languageCode)
                bindString(1, correctReading)
                bindString(2, correctGloss)
                bindLong(3, limit.toLong())
            },
        ) { cursor ->
            LexicalItemSummary(
                lexId = cursor.getLongOr(0),
                languageCode = cursor.getStringOr(1),
                headwordScript = cursor.getString(2),
                primaryReading = cursor.getStringOr(3),
                posTag = cursor.getStringOr(4),
                lexicalStratum = cursor.getStringOr(5),
                jlptTag = cursor.getStringOr(6),
                glossEn = cursor.getStringOr(7),
                funFactNote = cursor.getString(8),
            )
        }
    }

    suspend fun grammarPattern(grammarId: String): GrammarPatternSummary? =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_GRAMMAR,
                parameters = 1,
                binders = { bindString(0, grammarId) },
            ) { cursor ->
                GrammarPatternSummary(
                    grammarId = cursor.getStringOr(0),
                    languageCode = cursor.getStringOr(1),
                    jlptLevel = cursor.getStringOr(2),
                    patternName = cursor.getStringOr(3),
                    structuralCategory = cursor.getStringOr(4),
                    meaningGloss = cursor.getStringOr(5),
                    registerRestriction = cursor.getStringOr(6),
                    sourceCitation = cursor.getStringOr(7),
                )
            }.firstOrNull()
        }

    suspend fun attachmentRules(grammarId: String): List<GrammarAttachmentRuleRow> =
        withContext(Dispatchers.Default) {
            driver.runQuery(
                sql = SELECT_ATTACHMENT_RULES,
                parameters = 1,
                binders = { bindString(0, grammarId) },
            ) { cursor ->
                GrammarAttachmentRuleRow(
                    grammarId = cursor.getStringOr(0),
                    precedingPos = cursor.getStringOr(1),
                    requiredInflection = cursor.getStringOr(2),
                    forbiddenFormsJson = cursor.getString(3),
                    polarityConstraint = cursor.getStringOr(4, "any"),
                )
            }
        }

    /** Item types that belong to the grammar track, for dual-track filtering. */
    fun grammarDueTypes(): List<String> = listOf(ItemType.GRAMMAR.databaseKey)

    /**
     * Raw statements mirror `BabelDatabase.sq` verbatim. The `kumon_stage`
     * column is a persisted M1 identifier frozen by the contract tag; the
     * Kotlin model exposes it as [com.dailybabel.shared.domain.srs.SrsSchedule.masteryStage].
     */
    private companion object {
        const val SELECT_DUE = """
            SELECT language_code, item_type, item_ref_id, kumon_stage,
                   consecutive_clean_reviews, ease_factor, interval_days,
                   repetitions, next_due_at
            FROM player_srs_state
            WHERE language_code = ? AND next_due_at <= ?
            ORDER BY next_due_at
            LIMIT ?
        """

        const val SELECT_DUE_COUNT = """
            SELECT COUNT(*) FROM player_srs_state
            WHERE language_code = ? AND next_due_at <= ?
        """

        const val UPDATE_SCHEDULE = """
            UPDATE player_srs_state
               SET kumon_stage = ?, consecutive_clean_reviews = ?, ease_factor = ?,
                   interval_days = ?, repetitions = ?, next_due_at = ?
             WHERE language_code = ? AND item_type = ? AND item_ref_id = ?
        """

        const val INSERT_SCHEDULE = """
            INSERT INTO player_srs_state
                (kumon_stage, consecutive_clean_reviews, ease_factor, interval_days,
                 repetitions, next_due_at, language_code, item_type, item_ref_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """

        const val SELECT_SCHEDULE = """
            SELECT language_code, item_type, item_ref_id, kumon_stage,
                   consecutive_clean_reviews, ease_factor, interval_days,
                   repetitions, next_due_at
            FROM player_srs_state
            WHERE language_code = ? AND item_type = ? AND item_ref_id = ?
            LIMIT 1
        """

        const val SELECT_LEXICAL = """
            SELECT lex_id, language_code, headword_script, primary_reading, pos_tag,
                   lexical_stratum, jlpt_tag, gloss_en, fun_fact_note
            FROM lexical_items
            WHERE lex_id = ?
        """

        const val SELECT_DISTRACTORS = """
            SELECT lex_id, language_code, headword_script, primary_reading, pos_tag,
                   lexical_stratum, jlpt_tag, gloss_en, fun_fact_note
            FROM lexical_items
            WHERE language_code = ?
              AND primary_reading != ?
              AND gloss_en != ?
            ORDER BY RANDOM()
            LIMIT ?
        """

        const val SELECT_GRAMMAR = """
            SELECT grammar_id, language_code, jlpt_level, pattern_name,
                   structural_category, meaning_gloss, register_restriction, source_citation
            FROM grammar_patterns
            WHERE grammar_id = ?
        """

        const val SELECT_ATTACHMENT_RULES = """
            SELECT grammar_id, preceding_pos, required_inflection, forbidden_forms,
                   polarity_constraint
            FROM grammar_attachment_rules
            WHERE grammar_id = ?
            ORDER BY rule_id
        """
    }
}

package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getLongOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.internal.runUpdate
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
class CurriculumRepository(private val driver: SqlDriver) : SrsQueueStore {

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
                kumonStage = cursor.getIntOr(3, 1),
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
            driver.runUpdate(
                sql = UPSERT_SCHEDULE,
                parameters = 9,
                binders = {
                    bindString(0, schedule.languageCode)
                    bindString(1, schedule.itemType.databaseKey)
                    bindString(2, schedule.itemRefId)
                    bindLong(3, schedule.kumonStage.level.toLong())
                    bindLong(4, schedule.consecutiveCleanReviews.toLong())
                    bindDouble(5, schedule.easeFactor)
                    bindLong(6, schedule.intervalDays.toLong())
                    bindLong(7, schedule.repetitions.toLong())
                    bindLong(8, schedule.nextDueAtMillis)
                },
            )
        }
    }

    suspend fun lexicalItem(lexId: Long): LexicalItemSummary? =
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

        const val UPSERT_SCHEDULE = """
            INSERT OR REPLACE INTO player_srs_state
                (language_code, item_type, item_ref_id, kumon_stage,
                 consecutive_clean_reviews, ease_factor, interval_days,
                 repetitions, next_due_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """

        const val SELECT_LEXICAL = """
            SELECT lex_id, language_code, headword_script, primary_reading, pos_tag,
                   lexical_stratum, jlpt_tag, gloss_en, fun_fact_note
            FROM lexical_items
            WHERE lex_id = ?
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

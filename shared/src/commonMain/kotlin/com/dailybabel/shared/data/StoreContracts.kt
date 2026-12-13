package com.dailybabel.shared.data

import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.LexicalItemSummary
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.data.model.ScriptCharacter
import com.dailybabel.shared.data.model.TelemetrySummary
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary

/**
 * Narrow read/write ports consumed by the presentation StateHolders.
 *
 * Keeping the ports small is deliberate: StateHolder tests substitute an
 * in-memory fake and the SQLDelight repositories stay replaceable (spec 09 §3).
 */

interface ScriptCatalogStore {
    suspend fun characters(
        scriptType: String,
        languageCode: String = "ja",
    ): List<ScriptCharacter>

    suspend fun character(
        literal: String,
        languageCode: String = "ja",
    ): ScriptCharacter?
}

/** `edition_progress` auto-save contract (0%–100% after every solved block). */
interface EditionProgressStore {
    suspend fun loadProgress(editionId: Long): EditionProgressSnapshot?

    suspend fun saveProgress(snapshot: EditionProgressSnapshot)

    /**
     * Flip the v5.0.0 `is_distributed` flag when the edition goes to press.
     *
     * Separate from [saveProgress] so a late auto-save can never un-publish a
     * distributed edition.
     */
    suspend fun setDistributed(editionId: Long, isDistributed: Boolean)
}

interface NewspaperContentStore {
    suspend fun editions(languageCode: String = "ja"): List<EditionSummary>

    suspend fun blocks(editionId: Long): List<NewspaperBlockDto>
}

/** Due-queue + SRS persistence shared by Home, THE RIP and the newspaper. */
interface SrsQueueStore {
    suspend fun dueSchedules(
        nowMillis: Long,
        languageCode: String = "ja",
        limit: Int = 50,
    ): List<SrsSchedule>

    suspend fun dueCount(
        nowMillis: Long,
        languageCode: String = "ja",
    ): Int

    suspend fun upsert(schedule: SrsSchedule)

    /**
     * Read one persisted schedule even when it is **not due**.
     *
     * THE RIP deep-links items that may not be in today's queue; rebuilding
     * their schedule from scratch would wipe EF / interval / mastery history.
     */
    suspend fun scheduleFor(
        itemType: ItemType,
        itemRefId: String,
        languageCode: String = "ja",
    ): SrsSchedule?
}

/**
 * Lexical lookup for THE RIP's multi-option distractors.
 *
 * The English `glossEn` values are answer choices that the StateHolder gates
 * behind the opt-in `? Hint` drawer; the gameplay canvas itself stays
 * Japanese-first.
 */
interface LexicalCatalogStore {
    /** One `lexical_items` row, or `null` when the schema has no such id. */
    suspend fun lexicalItem(lexId: Long): LexicalItemSummary?

    /**
     * Real distractor candidates from the same language pack, excluding the
     * item under review. Empty when the database has no other lexical rows.
     */
    suspend fun lexicalDistractors(
        correctReading: String,
        correctGloss: String,
        languageCode: String = "ja",
        limit: Int = 3,
    ): List<LexicalItemSummary>
}

interface LibraryCatalogStore {
    suspend fun publishedEditions(languageCode: String = "ja"): List<EditionSummary>

    suspend fun attributions(): List<DataSourceAttribution>
}

interface TelemetryStore {
    suspend fun record(entry: MistakeLogEntry)

    suspend fun summary(languageCode: String = "ja"): TelemetrySummary
}

/** Edition-scoped Reader Grading recap (spec 02 §5, spec 10 §2). */
interface EditionGradingStore {
    suspend fun editionGradingSummary(editionId: Long): EditionGradingSummary
}

package com.dailybabel.shared.data.model

import com.dailybabel.shared.domain.grammar.LexicalEntry
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsSchedule
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Archive / edition-selector row. */
data class EditionSummary(
    val editionId: Long,
    val languageCode: String,
    val jlptLevel: String,
    val editionNumber: Int,
    val sectionType: String,
    val titleTarget: String,
    val titleGloss: String,
    val isBenchmarkTest: Boolean,
    val percentComplete: Int = 0,
    /** v5.0.0 non-verbal scene cue (`bulletin`, `weather`, `train`, `cafe`, ...). */
    val sceneBadgeId: String = "bulletin",
) {
    val isPublished: Boolean
        get() = percentComplete >= 100
}

/** One rendered newspaper block, payload already decoded. */
data class NewspaperBlockDto(
    val blockId: Long,
    val editionId: Long,
    val blockOrder: Int,
    val minigameType: String,
    val targetText: String,
    val phoneticMarkup: String?,
    val englishTranslation: String,
    val targetGrammarId: String?,
    val payload: MinigamePayload,
)

/** Mirror of one `edition_progress` row. */
data class EditionProgressSnapshot(
    val editionId: Long,
    val completedBlockIds: Set<Long> = emptySet(),
    val percentComplete: Int = 0,
    val lastUpdatedAtMillis: Long = 0L,
    /** v5.0.0: true once the edition has gone to press (`PUBLISHED`). */
    val isDistributed: Boolean = false,
) {
    init {
        require(percentComplete in 0..100) {
            "percentComplete must be within 0..100, was $percentComplete"
        }
    }
}

/** Mirror of one `script_characters` row (kana or kanji). */
data class ScriptCharacter(
    val languageCode: String,
    val literal: String,
    val scriptType: String,
    val grade: Int?,
    val acceptedStrokeCount: Int,
    val classicalRadical: Int?,
    val targetLevel: String,
    val strokePathsJson: String,
)

/**
 * Mirror of one `data_sources_attribution` row (spec 06 licensing screen).
 *
 * Also serializable so the generated `licenses.json` asset (M6) decodes into
 * exactly the same shape the SQLite-backed path returns.
 */
@Serializable
data class DataSourceAttribution(
    @SerialName("source_id") val sourceId: String,
    @SerialName("dataset_name") val datasetName: String,
    @SerialName("license_spdx") val licenseSpdx: String,
    @SerialName("attribution_text") val attributionText: String,
    @SerialName("source_url") val sourceUrl: String,
    @SerialName("retrieved_date") val retrievedDate: String,
    /** Optional digest of the upstream dump recorded by the verifier (M6). */
    @SerialName("sha256") val sha256: String? = null,
    /** `false` for `NC`/`NOASSERTION` licenses; enforced by verifier gates. */
    @SerialName("is_commercial_safe") val isCommercialSafe: Boolean = true,
)

/** Telemetry write model (`player_mistake_logs`). */
data class MistakeLogEntry(
    val languageCode: String,
    val itemType: ItemType,
    val itemRefId: String,
    val errorCategory: String,
    val usedHint: Boolean,
    val firstTrySuccess: Boolean,
    val occurredAtMillis: Long,
    /** v5.0.0 edition scope; `null` for standalone labs (script/lexicon). */
    val editionId: Long? = null,
    /** v5.0.0 block scope; `null` for standalone labs. */
    val blockId: Long? = null,
)

/** Aggregate telemetry used by the pilot dashboards (spec 03 §4). */
data class TelemetrySummary(
    val totalReviews: Int,
    val firstTryCorrect: Int,
    val hintUses: Int,
) {
    val firstTryAccuracy: Double
        get() = if (totalReviews == 0) 0.0 else firstTryCorrect.toDouble() / totalReviews

    val hintDependency: Double
        get() = if (totalReviews == 0) 0.0 else hintUses.toDouble() / totalReviews
}

/**
 * Lexical row reduced to exactly what the morphophonemic validator needs.
 *
 * `forms` is populated from curated columns when the pack ships them; the
 * validator derives the rest from `posTag` without ever guessing the verb class.
 */
data class LexicalItemSummary(
    val lexId: Long,
    val languageCode: String,
    val headwordScript: String?,
    val primaryReading: String,
    val posTag: String,
    val lexicalStratum: String,
    val jlptTag: String,
    val glossEn: String,
    val funFactNote: String?,
) {
    val surface: String
        get() = headwordScript ?: primaryReading

    fun toLexicalEntry(): LexicalEntry = LexicalEntry(
        itemId = lexId.toString(),
        surface = surface,
        reading = primaryReading,
        posTag = posTag,
    )
}

/** Grammar pattern row used to hydrate an attachment socket. */
data class GrammarPatternSummary(
    val grammarId: String,
    val languageCode: String,
    val jlptLevel: String,
    val patternName: String,
    val structuralCategory: String,
    val meaningGloss: String,
    val registerRestriction: String,
    val sourceCitation: String,
)

/**
 * Convenience mapping from a persisted row to the pure scheduler model.
 *
 * Defensive against corrupt/hand-migrated rows: a negative interval or a
 * nonsensical ease factor must not take down the entire due queue, so the
 * values are clamped to the ranges [SrsSchedule] enforces.
 */
internal fun toSrsSchedule(
    languageCode: String,
    itemType: String,
    itemRefId: String,
    masteryStageLevel: Int,
    consecutiveCleanReviews: Int,
    easeFactor: Double,
    intervalDays: Int,
    repetitions: Int,
    nextDueAt: Long,
): SrsSchedule? {
    val type = ItemType.fromDatabaseKey(itemType) ?: return null
    return SrsSchedule(
        itemType = type,
        itemRefId = itemRefId,
        languageCode = languageCode,
        masteryStage = MasteryStage.fromLevel(masteryStageLevel),
        consecutiveCleanReviews = consecutiveCleanReviews.coerceAtLeast(0),
        easeFactor = easeFactor
            .takeIf { it.isFinite() }
            ?.coerceAtLeast(1.0)
            ?: SrsSchedule.INITIAL_EASE_FACTOR,
        intervalDays = intervalDays.coerceAtLeast(0),
        repetitions = repetitions.coerceAtLeast(0),
        nextDueAtMillis = nextDueAt.coerceAtLeast(0L),
    )
}

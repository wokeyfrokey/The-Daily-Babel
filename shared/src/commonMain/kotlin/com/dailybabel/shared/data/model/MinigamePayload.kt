package com.dailybabel.shared.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A draggable word tile in the Headline Press typesetter tray. */
@Serializable
data class WordTile(
    val text: String,
    val posTag: String? = null,
    val reading: String? = null,
)

/**
 * Character span inside a newspaper block, used to highlight the target of a
 * minigame in the rendered column text.
 */
@Serializable
data class TextSpan(
    val start: Int,
    val end: Int,
    val text: String? = null,
)

/**
 * Polymorphic `newspaper_blocks.interactive_payload_json` contract
 * (spec 09 §2.1).
 *
 * Adding a seventh minigame means adding one `@Serializable` subclass here plus
 * one isolated renderer on the client — never a schema migration and never a
 * giant `when (minigameType)` in the newspaper screen.
 */
@Serializable
sealed interface MinigamePayload {

    @Serializable
    @SerialName("headline_press")
    data class HeadlinePress(
        val tiles: List<WordTile>,
        val targetSlotIndex: Int,
        val slotCount: Int = tiles.size,
    ) : MinigamePayload

    @Serializable
    @SerialName("kanji_magnifier")
    data class KanjiMagnifier(
        val targetSpan: TextSpan,
        val distractors: List<String>,
        val correctReading: String? = null,
    ) : MinigamePayload

    @Serializable
    @SerialName("red_pen")
    data class RedPen(
        val errorSpan: TextSpan,
        val options: List<String>,
        val ruleId: String,
        val diagnostic: String? = null,
    ) : MinigamePayload

    @Serializable
    @SerialName("quote_vs_column")
    data class QuoteVsColumn(
        val quote: String,
        val column: String,
        val options: List<String>,
        val correctBucket: Bucket = Bucket.QUOTE,
    ) : MinigamePayload {
        @Serializable
        enum class Bucket { QUOTE, COLUMN }
    }

    @Serializable
    @SerialName("anaphora")
    data class Anaphora(
        val antecedent: String,
        val verbSpan: TextSpan,
        val distractors: List<String> = emptyList(),
    ) : MinigamePayload

    /**
     * Contextual Hiraganization / edge-case meaning clipping (Loop 2 Tab B).
     *
     * Stored as an embedded payload; the frozen schema's `minigame_type` CHECK
     * does not list `the_rip`, so the client renders it from the generic
     * `interactive_payload_json` column.
     */
    @Serializable
    @SerialName("the_rip")
    data class TheRip(
        val clipping: String,
        val targetWord: String,
        val readingOptions: List<String>,
        val meaningOptions: List<String>,
    ) : MinigamePayload
}

/** Canonical JSON configuration for every persisted payload. */
val MinigameJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

object MinigamePayloadCodec {

    /** Decode a payload that already carries its `type` discriminator. */
    fun decode(rawJson: String): MinigamePayload =
        MinigameJson.decodeFromString(MinigamePayload.serializer(), rawJson)

    fun encode(payload: MinigamePayload): String =
        MinigameJson.encodeToString(MinigamePayload.serializer(), payload)
}

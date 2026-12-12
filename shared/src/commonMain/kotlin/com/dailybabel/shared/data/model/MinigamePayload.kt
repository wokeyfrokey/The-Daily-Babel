@file:OptIn(ExperimentalSerializationApi::class)

package com.dailybabel.shared.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A draggable word tile in the Headline Press typesetter tray. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WordTile(
    val text: String = "",
    @JsonNames("pos_tag") val posTag: String? = null,
    val reading: String? = null,
)

/**
 * Character span inside a newspaper block, used to highlight the target of a
 * minigame in the rendered column text.
 */
@Serializable
data class TextSpan(
    val start: Int = 0,
    val end: Int = 0,
    val text: String? = null,
)

/** One kanji highlighted by the Kanji Magnifier (`kanji_magnifier.focus[]`). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class FocusCharacter(
    val character: String = "",
    @JsonNames("context_reading_prefix") val contextReadingPrefix: String? = null,
)

/**
 * Polymorphic `newspaper_blocks.interactive_payload_json` contract
 * (spec 09 §2.1).
 *
 * ### Wire format
 * The discriminator key is **`minigame`**, because that is what the M2 Python
 * pipeline (`laboratory/packs/ja/src/build_candidates.py`) actually writes into
 * `interactive_payload_json`. The six canonical names come from the frozen
 * schema CHECK in `BabelDatabase.sq`, which is the single source of truth:
 * `morning_clipping`, `headline_press`, `kanji_magnifier`, `red_pen`,
 * `quote_vs_column`, `anaphora`.
 *
 * Every field has a default and unknown keys are ignored, so:
 *  * a pack that omits a newly-added field still decodes,
 *  * a pack that adds a **seventh** minigame decodes to [Unknown] instead of
 *    crashing the newspaper (the spec's "add a plugin, not a migration" rule).
 *
 * Adding a seventh minigame means adding one `@Serializable` subclass here plus
 * one isolated renderer on the client — never a schema migration.
 */
@Serializable
sealed interface MinigamePayload {

    /** Canonical `minigame_type` string for this payload. */
    val minigameType: String

    @Serializable
    @SerialName("headline_press")
    data class HeadlinePress(
        val tiles: List<WordTile> = emptyList(),
        @JsonNames("target_slot_index") val targetSlotIndex: Int = 0,
        @JsonNames("slot_count") val slotCount: Int = 0,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "headline_press"
        }
    }

    @Serializable
    @SerialName("kanji_magnifier")
    data class KanjiMagnifier(
        @JsonNames("target_span") val targetSpan: TextSpan = TextSpan(),
        val distractors: List<String> = emptyList(),
        @JsonNames("correct_reading") val correctReading: String? = null,
        /** M2 shape: the kanji actually targeted inside the block. */
        val focus: List<FocusCharacter> = emptyList(),
        val reveal: String? = null,
        @JsonNames("source_sentence_id") val sourceSentenceId: String? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "kanji_magnifier"
        }
    }

    @Serializable
    @SerialName("red_pen")
    data class RedPen(
        @JsonNames("error_span") val errorSpan: TextSpan = TextSpan(),
        @JsonNames("choices") val options: List<String> = emptyList(),
        @JsonNames("rule_id") val ruleId: String = "",
        val diagnostic: String? = null,
        /** M2 shape: `meaning_choice` or a future repair mode. */
        val mode: String? = null,
        @JsonNames("answer_text") val answerText: String? = null,
        @JsonNames("distractor_provenance") val distractorProvenance: String? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "red_pen"
        }
    }

    @Serializable
    @SerialName("quote_vs_column")
    data class QuoteVsColumn(
        val quote: String = "",
        val column: String = "",
        val options: List<String> = emptyList(),
        @JsonNames("correct_bucket") val correctBucket: Bucket = Bucket.QUOTE,
    ) : MinigamePayload {
        @Serializable
        enum class Bucket { QUOTE, COLUMN }

        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "quote_vs_column"
        }
    }

    @Serializable
    @SerialName("anaphora")
    data class Anaphora(
        val antecedent: String = "",
        @JsonNames("verb_span") val verbSpan: TextSpan = TextSpan(),
        val distractors: List<String> = emptyList(),
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "anaphora"
        }
    }

    /**
     * Loop 2 clipping: contextual hiraganization / edge-case meaning.
     *
     * The feature is called **THE RIP** in the UI, but the frozen schema stores
     * the discriminator `morning_clipping`. `the_rip` (the older spec 01 name) is
     * still accepted on decode by [MinigamePayloadCodec].
     */
    @Serializable
    @SerialName("morning_clipping")
    data class TheRip(
        val clipping: String = "",
        @JsonNames("target_word") val targetWord: String = "",
        @JsonNames("reading_options") val readingOptions: List<String> = emptyList(),
        @JsonNames("meaning_options") val meaningOptions: List<String> = emptyList(),
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "morning_clipping"

            /** Historical discriminator accepted on decode only. */
            const val LEGACY_TYPE: String = "the_rip"
        }
    }

    /**
     * Forward-compatible fallback for a payload this client build has never
     * seen (7th minigame, corrupt row, partially shipped pack).
     *
     * The raw JSON is preserved so the block can still render its text and the
     * block count — and therefore the edition percentage — stays truthful.
     */
    @Serializable
    @SerialName("__unknown__")
    data class Unknown(
        @JsonNames("minigame") val declaredType: String = "",
        val raw: String = "",
    ) : MinigamePayload {
        override val minigameType: String get() = declaredType
    }
}

/**
 * Canonical JSON configuration for every persisted payload.
 *
 * `classDiscriminator` matches the M2 pipeline (`"minigame"`), not the
 * illustrative key used in the prose spec.
 */
val MinigameJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = MinigamePayloadCodec.DISCRIMINATOR
}

/**
 * Decodes `interactive_payload_json` defensively.
 *
 * Guarantees:
 *  * never throws — an unparseable or unknown payload becomes
 *    [MinigamePayload.Unknown] so a block is never silently dropped;
 *  * accepts the legacy `the_rip` discriminator from spec 01;
 *  * ignores unknown keys and fills missing optional fields with defaults.
 */
object MinigamePayloadCodec {

    const val DISCRIMINATOR: String = "minigame"

    /** Legacy discriminator -> frozen schema discriminator. */
    private val LEGACY_TYPES = mapOf(
        MinigamePayload.TheRip.LEGACY_TYPE to MinigamePayload.TheRip.TYPE,
    )

    /** Decode a payload that already carries its `minigame` discriminator. */
    fun decode(rawJson: String): MinigamePayload {
        val root = runCatching { MinigameJson.parseToJsonElement(rawJson) }.getOrNull()
        val obj = root as? JsonObject
            ?: return MinigamePayload.Unknown(raw = rawJson)

        val declared = (obj[DISCRIMINATOR] as? JsonPrimitive)
            ?.contentOrNull
            ?.takeIf { it.isNotBlank() }

        val canonical = declared?.let { LEGACY_TYPES[it] ?: it }
        if (canonical == null) {
            return MinigamePayload.Unknown(raw = rawJson)
        }

        val normalized = if (canonical == declared) {
            obj
        } else {
            JsonObject(obj + (DISCRIMINATOR to JsonPrimitive(canonical)))
        }

        return runCatching {
            MinigameJson.decodeFromJsonElement(MinigamePayload.serializer(), normalized)
        }.getOrElse {
            MinigamePayload.Unknown(declaredType = canonical, raw = rawJson)
        }
    }

    /** Decode, returning `null` only when the payload is not a known minigame. */
    fun decodeOrNull(rawJson: String): MinigamePayload? =
        decode(rawJson).takeUnless { it is MinigamePayload.Unknown }

    fun encode(payload: MinigamePayload): String = when (payload) {
        is MinigamePayload.Unknown -> payload.raw.takeIf { it.isNotBlank() }
            ?: MinigameJson.encodeToString(MinigamePayload.serializer(), payload)

        else -> MinigameJson.encodeToString(MinigamePayload.serializer(), payload)
    }
}

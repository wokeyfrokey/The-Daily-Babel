@file:OptIn(ExperimentalSerializationApi::class)

package com.dailybabel.shared.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/** One draggable word tile in the Headline Press typesetter tray. */
@Serializable
data class WordTile(
    val surface: String = "",
    val reading: String = "",
    @SerialName("english") @JsonNames("english_gloss") val english: String = "",
)

/** v5.0.0 syntactic chunk role for a Headline Press slot (spec 10 §1). */
@Serializable
enum class SyntacticRole {
    TOPIC,
    BODY,
    ENDING,
}

/**
 * One intact clipping card (spec 02 §4.3).
 *
 * `surface` is always a whole word or predicate — never a bare particle or
 * punctuation — and [start]/[end] index [contextSentence].
 */
@Serializable
data class ClippingCard(
    val surface: String = "",
    val reading: String = "",
    val contextSentence: String = "",
    val start: Int = 0,
    val end: Int = 0,
    val syntacticRole: SyntacticRole = SyntacticRole.BODY,
)

/** One written-vs-spoken register strip (Quote vs. Column). */
@Serializable
data class RegisterStrip(
    val text: String = "",
    /** `spoken` or `written`. */
    val register: String = "",
)

/** One accepted Headline Press tile, carrying its canonical slot position. */
@Serializable
data class HeadlineTile(
    val surface: String = "",
    val reading: String = "",
    @JsonNames("slot_index") val slotIndex: Int = 0,
    @SerialName("english") @JsonNames("english_gloss") val english: String = "",
)

/** One summary slot in the Morning Clipping strip. */
@Serializable
data class SummarySlot(
    val surface: String = "",
    @JsonNames("slot_index") val slotIndex: Int = 0,
)

/**
 * Contract A (M7) cross-edition sentence pointer.
 *
 * A multi-sentence clipping at N3-N1 can point at the article/sentence a card
 * was clipped from without duplicating the full text in every payload.
 */
@Serializable
data class SentenceReference(
    @JsonNames("article_id") val articleId: String = "",
    @JsonNames("sentence_id") val sentenceId: String = "",
    @JsonNames("context_sentence") val contextSentence: String = "",
)

/**
 * Character span inside a newspaper block, used to highlight the target of a
 * minigame in the rendered column text.
 *
 * Offsets are BMP code-point offsets (`0 <= start < end <= length`), identical
 * between Python `len()` and Kotlin `String.length` for every curated row
 * (enforced by the verifier's `[gate 4]` payload contract).
 */
@Serializable
data class TextSpan(
    val start: Int = 0,
    val end: Int = 0,
    val surface: String? = null,
    /** Red-pen only: the correct replacement for the marked span. */
    val expected: String? = null,
)

/**
 * Polymorphic `newspaper_blocks.interactive_payload_json` contract
 * (spec 09 §2.1).
 *
 * ### Wire format
 * The discriminator key is **`type`**, because that is the
 * `kotlinx.serialization` default the M2 Python pipeline
 * (`laboratory/packs/ja/src/build_candidates.py`) writes into
 * `interactive_payload_json`; `build_verified_db.py` rejects any other key.
 * The six canonical names come from the frozen schema CHECK in
 * `BabelDatabase.sq`, which is the single source of truth:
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

    // ------------------------------------------------------------------
    // Contract A (M7): flat, backward-compatible additive fields.
    //
    // Every field has a default, so a pre-M7 payload still decodes; the
    // discriminator and frozen schema DDL are untouched.
    // ------------------------------------------------------------------

    /** Contract A wire version; 1 is the only shape this client writes. */
    val payloadVersion: Int

    /** Owning article for multi-tier cross-sentence clipping. */
    val articleId: String?

    /** Owning sentence inside [articleId]. */
    val sentenceId: String?

    /** Cross-edition sentence pointers (N3-N1 multi-clause readers). */
    val sentenceReferences: List<SentenceReference>

    /** Tokyo-dialect pitch accent position, in morae; `null` when unknown. */
    val pitchAccentMora: Int?

    /** Reserved for the M8+ variant engine; decoded but ignored in M7. */
    val variantChallenges: List<JsonElement>?

    @Serializable
    @SerialName("headline_press")
    data class HeadlinePress(
        @SerialName("schema_version") val schemaVersion: Int = 1,
        val tiles: List<HeadlineTile> = emptyList(),
        /** One role per tile, aligned by index (v5.0.0). */
        val slotRoles: List<SyntacticRole> = emptyList(),
        /** Non-verbal scene cue copied from the edition (v5.0.0). */
        @JsonNames("scene_badge_id") val sceneBadgeId: String = "",
        @JsonNames("target_slot_index") val targetSlotIndex: Int = 0,
        @JsonNames("correct_order") val correctOrder: List<Int> = emptyList(),
        @JsonNames("distractor_tiles") val distractorTiles: List<WordTile> = emptyList(),
        /**
         * v5.1 (DEF-04): baked render order over tiles+distractors so the tray
         * never prints the solution; empty for pre-v5.1 payloads (UI falls back
         * to identity order).
         */
        @JsonNames("tray_order") val trayOrder: List<Int> = emptyList(),
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "headline_press"
        }
    }

    @Serializable
    @SerialName("kanji_magnifier")
    data class KanjiMagnifier(
        @SerialName("schema_version") val schemaVersion: Int = 1,
        /** v5.0.0 context clipping; `targetSpan` indexes this sentence. */
        val contextSentence: String = "",
        @JsonNames("target_span") val targetSpan: TextSpan = TextSpan(),
        @JsonNames("reading", "correct_reading") val correctReading: String = "",
        val distractors: List<String> = emptyList(),
        /**
         * v5.1 (DEF-03): baked render order of the reading options with the
         * correct reading guaranteed off index 0; empty for pre-v5.1 payloads.
         */
        @JsonNames("reading_options", "readingOptions") val readingOptions: List<String> = emptyList(),
        val reveal: String? = null,
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "kanji_magnifier"
        }
    }

    @Serializable
    @SerialName("red_pen")
    data class RedPen(
        @SerialName("schema_version") val schemaVersion: Int = 1,
        /** `particle_choice` or `token_choice` (M2), open for future modes. */
        val mode: String? = null,
        /** v5.0.0 sentence containing the injected mutation; `errorSpan` indexes it. */
        @JsonNames("draft_sentence") val draftSentence: String = "",
        @JsonNames("error_span") val errorSpan: TextSpan = TextSpan(),
        @JsonNames("mutated_token") val mutatedToken: String = "",
        @JsonNames("correct_token") val correctToken: String = "",
        val options: List<String> = emptyList(),
        /** Concise one-line Japanese diagnostic revealed after a repair. */
        @JsonNames("diagnostic_ja") val diagnosticJa: String = "",
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "red_pen"
        }
    }

    @Serializable
    @SerialName("quote_vs_column")
    data class QuoteVsColumn(
        @SerialName("schema_version") val schemaVersion: Int = 1,
        /** v5.0.0 written-vs-spoken strips; never identical modulo 「」. */
        val strips: List<RegisterStrip> = emptyList(),
        @JsonNames("quote_span") val quoteSpan: TextSpan? = null,
        @JsonNames("column_claim") val columnClaim: String = "",
        @JsonNames("evidence_span") val evidenceSpan: TextSpan = TextSpan(),
        /** `quote` or `column`. */
        val answer: String = Answer.COLUMN,
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = TYPE

        companion object {
            const val TYPE: String = "quote_vs_column"
        }

        /** Canonical `answer` values. */
        object Answer {
            const val QUOTE: String = "quote"
            const val COLUMN: String = "column"
        }
    }

    @Serializable
    @SerialName("anaphora")
    data class Anaphora(
        @SerialName("schema_version") val schemaVersion: Int = 1,
        /** v5.0.0 multi-clause context; spans index this paragraph. */
        @JsonNames("paragraph_text") val paragraphText: String = "",
        @JsonNames("target_span") val targetSpan: TextSpan? = null,
        @JsonNames("candidate_spans") val candidateSpans: List<TextSpan> = emptyList(),
        val pronoun: String? = null,
        @JsonNames("pronoun_span") val pronounSpan: TextSpan? = null,
        val antecedent: String? = null,
        @JsonNames("antecedent_span") val antecedentSpan: TextSpan? = null,
        val answer: String = "",
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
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
        @SerialName("schema_version") val schemaVersion: Int = 1,
        /** v5.0.0 host sentence for the intact clipping cards. */
        @JsonNames("context_sentence") val contextSentence: String = "",
        val cards: List<ClippingCard> = emptyList(),
        @JsonNames("clipping_span") val clippingSpan: TextSpan = TextSpan(),
        @JsonNames("headline_gloss") val headlineGloss: String = "",
        @JsonNames("summary_slots") val summarySlots: List<SummarySlot> = emptyList(),
        @JsonNames("rule_id") val ruleId: String = "",
        @JsonNames("payload_version") override val payloadVersion: Int = 1,
        @JsonNames("article_id") override val articleId: String? = null,
        @JsonNames("sentence_id") override val sentenceId: String? = null,
        @JsonNames("sentence_references")
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        @JsonNames("pitch_accent_mora") override val pitchAccentMora: Int? = null,
        @JsonNames("variant_challenges")
        override val variantChallenges: List<JsonElement>? = null,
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
        val declaredType: String = "",
        val raw: String = "",
        // The raw JSON is preserved verbatim, so Contract A fields are only
        // surfaced as defaults; nothing is lost by round-tripping `raw`.
        override val payloadVersion: Int = 1,
        override val articleId: String? = null,
        override val sentenceId: String? = null,
        override val sentenceReferences: List<SentenceReference> = emptyList(),
        override val pitchAccentMora: Int? = null,
        override val variantChallenges: List<JsonElement>? = null,
    ) : MinigamePayload {
        override val minigameType: String get() = declaredType
    }
}

/**
 * Canonical JSON configuration for every persisted payload.
 *
 * `classDiscriminator` matches the M2 pipeline (`"type"`), and nulls are omitted
 * so an encoded payload stays byte-close to what `json.dumps` produced.
 */
val MinigameJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    classDiscriminator = MinigamePayloadCodec.DISCRIMINATOR
}

/**
 * Decodes `interactive_payload_json` defensively.
 *
 * Guarantees:
 *  * never throws — an unparseable or unknown payload becomes
 *    [MinigamePayload.Unknown] so a block is never silently dropped;
 *  * accepts the legacy `the_rip` discriminator from spec 01;
 *  * accepts the pre-M5 `minigame` discriminator **key** on decode only;
 *  * ignores unknown keys and fills missing optional fields with defaults.
 */
object MinigamePayloadCodec {

    /** M2 / kotlinx.serialization discriminator key. */
    const val DISCRIMINATOR: String = "type"

    /** Pre-M5 payloads used this key; read-only compatibility. */
    private const val LEGACY_DISCRIMINATOR: String = "minigame"

    /** Legacy discriminator -> frozen schema discriminator. */
    private val LEGACY_TYPES = mapOf(
        MinigamePayload.TheRip.LEGACY_TYPE to MinigamePayload.TheRip.TYPE,
    )

    /** Decode a payload that already carries its `type` discriminator. */
    fun decode(rawJson: String): MinigamePayload {
        val root = runCatching { MinigameJson.parseToJsonElement(rawJson) }.getOrNull()
        val obj = root as? JsonObject
            ?: return MinigamePayload.Unknown(raw = rawJson)

        val declared = discriminatorOf(obj)
        val canonical = declared?.let { LEGACY_TYPES[it] ?: it }
        if (canonical == null) {
            return MinigamePayload.Unknown(raw = rawJson)
        }

        val normalized = buildJsonObject {
            obj.forEach { (key, value) ->
                if (key != LEGACY_DISCRIMINATOR) put(key, value)
            }
            put(DISCRIMINATOR, JsonPrimitive(canonical))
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

    private fun discriminatorOf(obj: JsonObject): String? =
        listOf(DISCRIMINATOR, LEGACY_DISCRIMINATOR)
            .asSequence()
            .mapNotNull { key -> (obj[key] as? JsonPrimitive)?.contentOrNull }
            .firstOrNull { it.isNotBlank() }
}

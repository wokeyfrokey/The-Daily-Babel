package com.dailybabel.shared.domain.grammar

/**
 * Inflection required by a `grammar_attachment_rules.required_inflection` row.
 */
enum class Inflection {
    MASU_STEM,
    TE_FORM,
    PLAIN_DICT,
    NAI_FORM,
    TA_FORM,
    KU_FORM,
}

/**
 * Closed set of parts of speech the validator understands.
 *
 * The validator **never** infers verb class from the surface form: [fromPosTag]
 * is the only entry point and it reads `lexical_items.pos_tag` verbatim. That is
 * what makes `帰る (kaeru, u-verb) -> kaerimasu` and
 * `変える (kaeru, ru-verb) -> kaemasu` distinguishable.
 */
enum class PartOfSpeech(private val aliases: Set<String>) {
    RU_VERB(
        setOf("ru_verb", "ichidan", "ichidan_verb", "v1", "verb_ichidan", "ru_verb_ichidan"),
    ),
    U_VERB(
        setOf("u_verb", "godan", "godan_verb", "v5", "verb_godan", "u_verb_godan"),
    ),
    IRREGULAR_VERB(
        setOf("irregular_verb", "irregular", "suru_verb", "kuru_verb", "vk", "vs", "irr_verb"),
    ),
    I_ADJ(
        setOf("i_adj", "i_adjective", "adj_i", "adjective_i", "i_keiyoushi", "i_adj_keiyoushi"),
    ),
    NA_ADJ(
        setOf("na_adj", "na_adjective", "adj_na", "adjective_na", "na_keiyoushi", "na_adj_keiyoushi"),
    ),
    NOUN(setOf("noun", "n", "meishi", "common_noun")),
    UNKNOWN(emptySet());

    val isVerb: Boolean
        get() = this == RU_VERB || this == U_VERB || this == IRREGULAR_VERB

    val isAdjective: Boolean
        get() = this == I_ADJ || this == NA_ADJ

    companion object {
        fun fromPosTag(posTag: String): PartOfSpeech {
            val key = posTag.trim().lowercase().replace('-', '_').replace(' ', '_')
            if (key.isEmpty()) return UNKNOWN
            return entries.firstOrNull { key in it.aliases } ?: UNKNOWN
        }
    }
}

/** Prenominal linker stored with an adjectival noun (`kirei na`, `byōki no`). */
enum class PrenominalParticle { NA, NO, NOT_APPLICABLE }

/** `grammar_attachment_rules.polarity_constraint`. */
enum class PolarityConstraint { ANY, POSITIVE_ONLY, NEGATIVE_ONLY }

/**
 * Curated inflection forms for one lexeme.
 *
 * Only forms that the pack ships are populated; [JapaneseConjugator] fills the
 * gaps for regular verbs so sparse data never blocks a Headline Press socket.
 */
data class LexicalForms(
    val plainDict: String? = null,
    val masuStem: String? = null,
    val teForm: String? = null,
    val naiForm: String? = null,
    val taForm: String? = null,
    val kuForm: String? = null,
) {
    fun formFor(inflection: Inflection): String? = when (inflection) {
        Inflection.MASU_STEM -> masuStem
        Inflection.TE_FORM -> teForm
        Inflection.PLAIN_DICT -> plainDict
        Inflection.NAI_FORM -> naiForm
        Inflection.TA_FORM -> taForm
        Inflection.KU_FORM -> kuForm
    }
}

/**
 * Lexical data required to validate one attachment.
 *
 * @param posTag raw `lexical_items.pos_tag`; never inferred from [surface].
 */
data class LexicalEntry(
    val itemId: String,
    val surface: String,
    val reading: String = surface,
    val posTag: String,
    val forms: LexicalForms = LexicalForms(),
    val prenominalParticle: PrenominalParticle = PrenominalParticle.NOT_APPLICABLE,
) {
    val partOfSpeech: PartOfSpeech
        get() = PartOfSpeech.fromPosTag(posTag)

    /** Plain dictionary form, preferring curated data over the headword. */
    val plainDictForm: String
        get() = forms.plainDict ?: surface
}

/**
 * One word-socket attachment request (Headline Press / Red Pen).
 *
 * @param producedForm the inflected word form the learner dropped into the
 *   socket **without** the grammar suffix (e.g. `たべ` before `〜たい`).
 * @param requiredInflection normally read from `grammar_attachment_rules`;
 *   when null it is resolved from [patternName].
 */
data class GrammarAttachment(
    val lexicalEntry: LexicalEntry,
    val producedForm: String,
    val requiredInflection: Inflection? = null,
    val patternName: String? = null,
    val polarityConstraint: PolarityConstraint = PolarityConstraint.ANY,
    val predicateIsNegative: Boolean = false,
    val usedHint: Boolean = false,
)

/** Minimal clause token; `pos_tag` is required for adjectival rules. */
data class ClauseToken(
    val surface: String,
    val posTag: String? = null,
    val isPredicate: Boolean = false,
    val isNegative: Boolean = false,
    val prenominalParticle: PrenominalParticle = PrenominalParticle.NOT_APPLICABLE,
) {
    val partOfSpeech: PartOfSpeech?
        get() = posTag?.let(PartOfSpeech::fromPosTag)
}

/** A single clause / sentence fragment under validation. */
data class Clause(val tokens: List<ClauseToken>) {
    val surfaces: List<String> = tokens.map { it.surface.trim() }
}

/** A compound whose reading must already exist in the bundle. */
data class CompoundReading(
    val components: List<String>,
    val candidateReading: String,
    val storedReading: String?,
)

enum class GrammarViolationCode {
    UNKNOWN_PART_OF_SPEECH,
    UNKNOWN_GRAMMAR_PATTERN,
    WRONG_INFLECTION,
    I_ADJ_COPULA,
    ADJ_NOUN_PARTICLE,
    POLARITY,
    SUBORDINATE_INTERJECTION,
    RENDAKU,
    MISSING_STORED_READING,
}

data class GrammarViolation(
    val code: GrammarViolationCode,
    val message: String,
    val offendingUnit: String? = null,
)

/** Result of any validator call; [isValid] is true for an empty violation list. */
data class ValidationResult(val violations: List<GrammarViolation> = emptyList()) {
    val isValid: Boolean
        get() = violations.isEmpty()

    val codes: List<GrammarViolationCode>
        get() = violations.map { it.code }

    fun hasCode(code: GrammarViolationCode): Boolean = violations.any { it.code == code }

    companion object {
        val VALID: ValidationResult = ValidationResult()
    }
}

/**
 * Swappable morphophonemic contract (spec 09 §3).
 *
 * `MorphophonemicValidator` is the default binding; N2/N1 pragmatic and keigo
 * modules can replace it without touching UI or StateHolders.
 */
interface GrammarValidator {
    /** Validate a single word-socket attachment. */
    fun validateAttachment(attachment: GrammarAttachment): ValidationResult

    /** Validate sentence-level particles, copula and polarity. */
    fun validateClause(clause: Clause): ValidationResult

    /** Validate a compound reading strictly against the stored JMdict reading. */
    fun validateCompoundReading(compound: CompoundReading): ValidationResult

    /** Expected inflected form for a lexeme, or null when not derivable. */
    fun inflect(entry: LexicalEntry, inflection: Inflection): String?
}

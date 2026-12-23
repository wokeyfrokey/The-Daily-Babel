@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.domain.models.FuriganaDisplayMode
import com.dailybabel.shared.domain.models.KanjiHintState

/**
 * Per-page kanji hint state (spec 11 §3).
 *
 * Minigame pages provide the current [KanjiHintState] once; every
 * [FuriganaRubyText] under them follows the `あ` toggle without threading a
 * parameter through six renderers.
 */
val LocalKanjiHintState = compositionLocalOf<KanjiHintState> {
    KanjiHintState.forBlock()
}

/**
 * Whether ruby is painted on this page (spec 11 §3).
 *
 * Separate from [LocalKanjiHintState] because the toggle is a *session-scoped
 * reveal*: a VISIBLE page can self-test by hiding ruby, while a faded page
 * reveals it as a hint. The mode still decides the badge and `usedHint`.
 */
val LocalFuriganaVisible = compositionLocalOf { true }

/**
 * Target jukugo blanked to `[ ？ ]` (spec 11 §2, `TARGET_BLANKED_TEST`).
 *
 * Non-null only on reading-test pages (Kanji Magnifier, THE RIP hiraganization).
 */
val LocalBlankedTarget = compositionLocalOf<String?> { null }

/**
 * How much ruby furigana a run of text is allowed to show.
 *
 * Mastery-based scaffolding fade is expressed here (not in screens):
 * Stage 1 GUIDED = every reading, Stage 2 SEMI = first appearance only,
 * Stage 3 BLIND = no readings. The learner's global toggle always wins.
 */
enum class RubyPolicy {
    All,
    FirstOccurrence,
    None;

    companion object {
        fun forMasteryStage(stage: Int, furiganaEnabled: Boolean): RubyPolicy = when {
            !furiganaEnabled -> None
            stage <= 1 -> All
            stage == 2 -> FirstOccurrence
            else -> None
        }
    }
}

/** Parsed piece of `[食|た]べます`-style markup. Never contains romaji. */
sealed interface RubySegment {
    data class Plain(val text: String) : RubySegment
    data class Annotated(val base: String, val reading: String) : RubySegment
}

private val RUBY_TAG = Regex("\\[([^\\[\\]|]+)\\|([^\\[\\]]+)]")
private val EMPTY_RUBY_TAG = Regex("\\[([^\\[\\]|]+)\\|]")

/**
 * Parser for the database's `phonetic_markup` convention: `[食|た]べます`.
 *
 * Unbalanced or empty tags degrade to plain text instead of throwing, because
 * curated content must never crash a lesson.
 */
object FuriganaMarkup {

    fun parse(markup: String): List<RubySegment> {
        if (markup.isBlank()) return emptyList()
        // Normalize empty readings (`[食|]` -> `食`) before parsing so malformed
        // corpus rows degrade to text instead of leaking markup characters.
        val normalized = EMPTY_RUBY_TAG.replace(markup) { it.groupValues[1] }
        val segments = mutableListOf<RubySegment>()
        var cursor = 0
        RUBY_TAG.findAll(normalized).forEach { match ->
            if (match.range.first > cursor) {
                segments += RubySegment.Plain(normalized.substring(cursor, match.range.first))
            }
            val base = match.groupValues[1]
            val reading = match.groupValues[2]
            when {
                // Zero-romaji guardrail (spec 11 §2.3): a malformed corpus
                // reading that contains Latin letters degrades to plain text.
                base.isNotBlank() && reading.isNotBlank() && containsLatin(reading) ->
                    segments += RubySegment.Plain(base)
                // Empty ruby (`[食|]`): show the base, never the raw brackets.
                base.isNotBlank() && reading.isNotBlank() ->
                    segments += RubySegment.Annotated(base, reading)
                base.isNotBlank() ->
                    segments += RubySegment.Plain(base)
                else -> segments += RubySegment.Plain(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < normalized.length) {
            segments += RubySegment.Plain(normalized.substring(cursor))
        }
        return segments
    }

    /** `[食|た]べます` -> `食べます` (for titles, accessibility labels, archive cards). */
    fun strip(markup: String): String =
        parse(markup).joinToString(separator = "") { segment ->
            when (segment) {
                is RubySegment.Plain -> segment.text
                is RubySegment.Annotated -> segment.base
            }
        }

    /** Latin letters are romaji and must never be painted as ruby. */
    internal fun containsLatin(text: String): Boolean =
        text.any { it in 'A'..'Z' || it in 'a'..'z' }
}

private sealed interface DisplayUnit {
    data class Word(val text: String) : DisplayUnit
    data class Space(val text: String) : DisplayUnit
    data class Ruby(val base: String, val reading: String) : DisplayUnit
}

/**
 * Aligned ruby renderer (spec 03 §2.1).
 *
 * Kana/kanji runs are laid out per character with the reading stacked directly
 * above its base glyph; Latin runs stay whole so English glosses are not
 * shredded. Wrapping is delegated to [FlowRow], which keeps ruby attached to
 * its base at every line break.
 */
@Composable
fun FuriganaRubyText(
    markup: String,
    modifier: Modifier = Modifier,
    policy: RubyPolicy = RubyPolicy.All,
    baseStyle: TextStyle = BabelTheme.typography.articleBody,
    color: Color = BabelTheme.colors.inkPrimary,
    rubyColor: Color = BabelTheme.colors.inkSecondary
) {
    val furiganaVisible = LocalFuriganaVisible.current
    val blankTarget = LocalBlankedTarget.current
    val units = remember(markup, policy, furiganaVisible, blankTarget) {
        buildUnits(
            markup = markup,
            policy = if (furiganaVisible) policy else RubyPolicy.None,
            blankTarget = blankTarget,
        )
    }
    val rubyStyle = BabelTheme.typography.furiganaRuby
    val spacing = BabelTheme.spacing

    FlowRow(modifier = modifier) {
        units.forEach { unit ->
            when (unit) {
                is DisplayUnit.Space -> Spacer(Modifier.width(spacing.xs))
                is DisplayUnit.Word -> Text(
                    text = unit.text,
                    style = baseStyle,
                    color = color
                )
                is DisplayUnit.Ruby -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = unit.reading,
                        style = rubyStyle,
                        color = rubyColor,
                        maxLines = 1
                    )
                    Text(
                        text = unit.base,
                        style = baseStyle,
                        color = color,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun buildUnits(
    markup: String,
    policy: RubyPolicy,
    blankTarget: String? = null,
): List<DisplayUnit> {
    val seenBases = mutableMapOf<String, Int>()
    val units = mutableListOf<DisplayUnit>()
    FuriganaMarkup.parse(markup).forEach { segment ->
        when (segment) {
            is RubySegment.Plain -> units += splitPlain(segment.text)
            is RubySegment.Annotated -> {
                val seen = seenBases.getOrDefault(segment.base, 0)
                seenBases[segment.base] = seen + 1
                // The target jukugo is the puzzle: never leak its reading.
                if (blankTarget != null && segment.base == blankTarget) {
                    units += DisplayUnit.Ruby(segment.base, "？")
                    return@forEach
                }
                val showRuby = when (policy) {
                    RubyPolicy.All -> true
                    RubyPolicy.FirstOccurrence -> seen == 0
                    RubyPolicy.None -> false
                }
                if (showRuby) {
                    units += DisplayUnit.Ruby(segment.base, segment.reading)
                } else {
                    units += DisplayUnit.Word(segment.base)
                }
            }
        }
    }
    return units
}

/**
 * Split a plain run into wrap-friendly units: one unit per CJK/kana glyph,
 * one unit per contiguous Latin/digit run, one unit per whitespace run.
 */
private fun splitPlain(text: String): List<DisplayUnit> {
    val units = mutableListOf<DisplayUnit>()
    val buffer = StringBuilder()

    fun flushBuffer() {
        if (buffer.isNotEmpty()) {
            units += DisplayUnit.Word(buffer.toString())
            buffer.clear()
        }
    }

    text.forEach { char ->
        when {
            char.isWhitespace() -> {
                flushBuffer()
                units += DisplayUnit.Space(char.toString())
            }
            isCjkOrKana(char) -> {
                flushBuffer()
                units += DisplayUnit.Word(char.toString())
            }
            else -> buffer.append(char)
        }
    }
    flushBuffer()
    return units
}

private fun isCjkOrKana(char: Char): Boolean {
    val code = char.code
    return code in 0x3040..0x30FF || // hiragana + katakana
        code in 0x3400..0x4DBF || // CJK extension A
        code in 0x4E00..0x9FFF || // CJK unified ideographs
        code in 0xFF66..0xFF9D // half-width katakana
}

/**
 * Single base+reading ruby pair (spec 03 §2.1): the reading is stacked above
 * its base with the shared [BabelTheme.typography] furigana scale, mirroring
 * the layout [FuriganaRubyText] uses per annotated run.
 *
 * Honors [LocalFuriganaVisible] and the zero-romaji guardrail: a blank,
 * identical, or Latin-containing reading degrades to a plain [base] Text —
 * no ruby is ever synthesized or painted from romaji.
 */
@Composable
fun RubyStackedText(
    base: String,
    reading: String,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = BabelTheme.typography.articleBody,
    color: Color = BabelTheme.colors.inkPrimary,
    rubyColor: Color = BabelTheme.colors.inkSecondary,
) {
    val showRuby = LocalFuriganaVisible.current &&
        reading.isNotBlank() &&
        reading != base &&
        // Zero-romaji guardrail (spec 11 §2.3): Latin is never painted as ruby.
        !FuriganaMarkup.containsLatin(reading) &&
        !FuriganaMarkup.containsLatin(base)
    if (!showRuby) {
        Text(
            text = base,
            modifier = modifier,
            style = baseStyle,
            color = color,
        )
        return
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = reading,
            style = BabelTheme.typography.furiganaRuby,
            color = rubyColor,
            maxLines = 1,
        )
        Text(
            text = base,
            style = baseStyle,
            color = color,
            maxLines = 1,
        )
    }
}

/** Small helper for screens that only need a plain-text line with ruby support. */
@Composable
fun RubyHeadline(
    markup: String,
    modifier: Modifier = Modifier,
    policy: RubyPolicy = RubyPolicy.All
) {
    FuriganaRubyText(
        markup = markup,
        modifier = modifier,
        policy = policy,
        baseStyle = BabelTheme.typography.headline,
        color = BabelTheme.colors.inkPrimary
    )
}

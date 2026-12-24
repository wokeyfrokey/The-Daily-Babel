package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaMarkup
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.RedPenBlock
import com.dailybabel.android.ui.newspaper.RedPenOption
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.data.model.TextSpan

/**
 * Minigame 4 — Fact-Checker's Red Pen (`red_pen` — Zack).
 *
 * Marks the mutated error inline inside the draft passage with a red squiggle
 * underline (`InlineHighlightKind.RedSquiggle`), keeps `diagnosticJa` strictly
 * post-repair, and adds a post-repair `SpeechEngine` listen trigger.
 */
@Composable
fun RedPenFactCheck(
    block: RedPenBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var picked by remember(block.blockId) { mutableStateOf<RedPenOption?>(null) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current
    val repaired = picked?.isCorrect == true || block.solved

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        SlotPrompt(text = "Draft copy — tap the form that repairs the red squiggle")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas {
            HighlightedRubyText(
                markup = block.draftMarkup,
                targetSurface = block.errorMarkup,
                targetSpan = block.errorSpan,
                highlightKind = InlineHighlightKind.RedSquiggle,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.articleBody,
            )

            Spacer(Modifier.height(BabelTheme.spacing.sm))

            Surface(
                shape = BabelTheme.shapes.card,
                color = BabelTheme.colors.paperSubtle,
                border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.redPenAccent),
            ) {
                Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
                    Text(
                        text = "赤ペン · てにをは",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.redPenAccent,
                    )
                    FuriganaRubyText(
                        markup = block.errorMarkup,
                        policy = RubyPolicy.All,
                        baseStyle = BabelTheme.typography.headline,
                    )
                }
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        if (block.options.isEmpty()) {
            SlotPrompt(text = "この草稿にはまだかいせつがのっていません。")
            return@SkeletonMinigameCard
        }

        SlotTray(label = "Repair Options") {
            block.options.forEach { option ->
                BabelButton(
                    label = option.text,
                    onClick = {
                        picked = option
                        if (option.isCorrect) onSolved(block.blockId) else onWrongAttempt()
                    },
                    tone = if (picked == option && option.isCorrect) {
                        BabelButtonTone.Stamp
                    } else {
                        BabelButtonTone.Outline
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = BabelTheme.spacing.xs),
                )
                if (picked == option) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    SlotFeedback(
                        text = option.diagnostic,
                        correct = option.isCorrect,
                        detailText = if (option.isCorrect && block.diagnosticJa.isNotBlank()) {
                            block.diagnosticJa
                        } else {
                            null
                        },
                    )
                }
            }
        }

        if (repaired) {
            val replacement = picked?.takeIf { it.isCorrect }?.text ?: block.correctToken
            val repairedSentence = buildRepairedSentence(
                draftMarkup = block.draftMarkup,
                errorMarkup = block.errorMarkup,
                errorSpan = block.errorSpan,
                replacement = replacement,
            )
            if (repairedSentence.isNotBlank()) {
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                // Figma 1:246 red-pen correction sheet: explicit before → after
                // diff so the mutation is visible, not just announced.
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = BabelTheme.shapes.card,
                    color = BabelTheme.colors.paperSubtle,
                    border = BorderStroke(
                        BabelTheme.spacing.hairline,
                        BabelTheme.colors.stampGreen,
                    ),
                ) {
                    Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
                        Text(
                            text = "直前 · がざん",
                            style = BabelTheme.typography.boardMeta,
                            color = BabelTheme.colors.redPenAccent,
                        )
                        Text(
                            text = FuriganaMarkup.strip(block.draftMarkup),
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary,
                        )
                        Spacer(Modifier.height(BabelTheme.spacing.xs))
                        Text(
                            text = "直後 · かいせいずみ",
                            style = BabelTheme.typography.boardMeta,
                            color = BabelTheme.colors.stampGreen,
                        )
                        Text(
                            text = repairedSentence,
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                SlotActions {
                    BabelButton(
                        label = "Listen to the Fixed Sentence",
                        onClick = {
                            runCatching { speechEngine?.speak(repairedSentence, speechRate) }
                        },
                        tone = BabelButtonTone.Listen,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun buildRepairedSentence(
    draftMarkup: String,
    errorMarkup: String,
    errorSpan: TextSpan?,
    replacement: String,
): String {
    val plain = FuriganaMarkup.strip(draftMarkup)
    if (plain.isBlank() || replacement.isBlank()) return plain
    if (errorSpan != null &&
        errorSpan.start >= 0 &&
        errorSpan.end > errorSpan.start &&
        errorSpan.end <= plain.length
    ) {
        return plain.substring(0, errorSpan.start) + replacement + plain.substring(errorSpan.end)
    }
    val needle = FuriganaMarkup.strip(errorMarkup)
    return if (needle.isNotBlank() && plain.contains(needle)) {
        plain.replaceFirst(needle, replacement)
    } else {
        plain
    }
}

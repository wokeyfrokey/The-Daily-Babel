@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.ReferenceLinkerBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 6 — Reference Linker (`anaphora` — Alphonse).
 *
 * Highlights the target pronoun/omitted-subject verb inline inside
 * `paragraphMarkup` (preferring the last match when `targetSpan` is absent),
 * provides a backward-looking `SlotDirectionalCue`, and supports passage audio.
 */
@Composable
fun ReferenceLinker(
    block: ReferenceLinkerBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var selectedNoun by remember(block.blockId) { mutableStateOf<String?>(null) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        SlotPrompt(text = "The subject is missing — who or what does the glowing word point to?")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas {
            HighlightedRubyText(
                markup = block.paragraphMarkup,
                targetSurface = block.verb,
                targetSpan = block.targetSpan,
                preferLastMatch = true,
                highlightKind = InlineHighlightKind.Accent,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.articleBody,
            )

            Spacer(Modifier.height(BabelTheme.spacing.sm))
            LetterBlockTile(
                text = "→ ${block.verb}",
                isHinted = true,
            )

            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotDirectionalCue(
                cueText = "← Back up to the previous sentence — find who or what " +
                    "「${block.verb}」 points to.",
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        SlotActions {
            BabelButton(
                label = "Listen to the Passage",
                onClick = {
                    runCatching {
                        speechEngine?.speak(block.paragraphMarkup.rubyBaseText(), speechRate)
                    }
                },
                tone = BabelButtonTone.Listen,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))

        SlotTray(label = "Earlier Nouns") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
            ) {
                block.nounOptions.forEach { noun ->
                    val isSelected = selectedNoun == noun
                    LetterBlockTile(
                        text = noun,
                        isPlaced = isSelected && noun == block.correctNoun,
                        isError = isSelected && noun != block.correctNoun,
                        enabled = !block.solved,
                        onClick = {
                            selectedNoun = noun
                            if (noun == block.correctNoun) onSolved(block.blockId) else onWrongAttempt()
                        },
                    )
                }
            }
        }

        if (selectedNoun != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotFeedback(
                text = if (selectedNoun == block.correctNoun) {
                    "つながった。どうしがさしているもの、みつけたね。"
                } else {
                    "そのことばはこの文中にあるけど、「${block.verb}」より前の流れを見直してみよう。"
                },
                correct = selectedNoun == block.correctNoun,
            )
        }
    }
}

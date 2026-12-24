@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.KanjiMagnifierBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 3 — Typesetter's Kanji Magnifier (`kanji_magnifier` — Aaron).
 *
 * Keeps `Modifier.blur(...)` and `LocalBlankedTarget` intact, adds a
 * tap-to-focus `SlotClue` on the blurred jukugo, and presents mora-matched
 * reading options inside `SlotTray`.
 */
@Composable
fun KanjiMagnifier(
    block: KanjiMagnifierBlock,
    onSolved: (Long) -> Unit,
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var revealed by remember(block.blockId) { mutableStateOf(block.solved) }
    var selectedReading by remember(block.blockId) { mutableStateOf<String?>(null) }
    var clueExpanded by remember(block.blockId) { mutableStateOf(false) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current
    val blurFactor by animateFloatAsState(
        targetValue = if (revealed) 0f else 1f,
        animationSpec = BabelTheme.motion.focusReveal,
        label = "magnifierBlur",
    )

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        if (block.readingOptions.isEmpty() && !block.solved) {
            SlotPrompt(text = "このことばのよみはまだ入稿されていません。")
            return@SkeletonMinigameCard
        }

        SlotPrompt(text = "Pick the reading used in this sentence and the loupe snaps into focus")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas {
            Text(
                text = block.jukugo,
                modifier = Modifier
                    .blur(BabelTheme.spacing.magnifierBlur * blurFactor)
                    .printedTextInk(enabled = revealed)
                    .clickable(enabled = !revealed) { clueExpanded = !clueExpanded },
                style = BabelTheme.typography.kanjiDisplay,
                color = BabelTheme.colors.inkPrimary,
            )

            Spacer(Modifier.height(BabelTheme.spacing.xs))
            FuriganaRubyText(
                markup = block.sentenceMarkup,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.articleBody,
            )

            if (!revealed && block.clueHintJa.isNotBlank()) {
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                SlotClue(
                    clueText = block.clueHintJa,
                    expanded = clueExpanded,
                    onToggle = { clueExpanded = !clueExpanded },
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotTray(label = "Reading Options") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
                block.readingOptions.forEach { reading ->
                    val isSelected = selectedReading == reading
                    LetterBlockTile(
                        text = reading,
                        isPlaced = isSelected && revealed,
                        isError = isSelected && !revealed,
                        enabled = !block.solved,
                        onClick = {
                            selectedReading = reading
                            if (reading == block.correctReading) {
                                revealed = true
                                runCatching { speechEngine?.speak(block.jukugo, speechRate) }
                                onSolved(block.blockId)
                            } else {
                                onWrongAttempt()
                            }
                        },
                    )
                }
            }
        }

        if (revealed) {
            if (LocalEnglishVisible.current && block.gloss.isNotBlank()) {
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = block.gloss,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotActions {
                BabelButton(
                    label = "Inspect in THE RIP",
                    onClick = { onInspectWord(block.wordId) },
                    tone = BabelButtonTone.Outline,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (selectedReading != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotFeedback(
                text = "そのよみはちがう熟語のもの。文脈とヒントを手がかりにもう一度えらぼう。",
                correct = false,
            )
        }
    }
}

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.animation.core.animateFloatAsState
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
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelWordTile
import com.dailybabel.android.ui.components.primitives.WordTileSocket
import com.dailybabel.android.ui.newspaper.KanjiMagnifierBlock
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 3 — Typesetter's Kanji Magnifier.
 *
 * A blurred inline jukugo sharpens only when the learner selects the reading
 * used by this sentence. Blur amount comes from the design tokens.
 */
@Composable
fun KanjiMagnifier(
    block: KanjiMagnifierBlock,
    onSolved: (Long) -> Unit,
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {}
) {
    var revealed by remember(block.blockId) { mutableStateOf(block.solved) }
    var selectedReading by remember(block.blockId) { mutableStateOf<String?>(null) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current
    val blurFactor by animateFloatAsState(
        targetValue = if (revealed) 0f else 1f,
        animationSpec = BabelTheme.motion.focusReveal,
        label = "magnifierBlur"
    )

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        if (block.readingOptions.isEmpty() && !block.solved) {
            Text(
                text = "このことばのよみはまだ入稿されていません。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@MinigameShell
        }

        Text(
            text = "この文中でつかわれているよみをえらぶと、ルーペがピントをあわせます。",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Text(
            text = block.jukugo,
            modifier = Modifier.blur(BabelTheme.spacing.magnifierBlur * blurFactor),
            style = BabelTheme.typography.kanjiDisplay,
            color = BabelTheme.colors.inkPrimary
        )

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            block.readingOptions.forEach { reading ->
                BabelWordTile(
                    text = reading,
                    socket = when {
                        selectedReading != reading -> WordTileSocket.None
                        revealed -> WordTileSocket.Valid
                        else -> WordTileSocket.Rejected
                    },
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
                    }
                )
            }
        }

        if (revealed) {
            Spacer(Modifier.height(BabelTheme.spacing.md))
            FuriganaRubyText(
                markup = block.sentenceMarkup,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.articleBody
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            if (LocalEnglishVisible.current) {
                Text(
                    text = block.gloss,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            BabelButton(
                label = "THE RIP で調べる",
                onClick = { onInspectWord(block.wordId) },
                tone = BabelButtonTone.Outline,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (selectedReading != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            MinigameFeedback(
                text = "そのよみはちがう熟語のもの。やりなおしても減点なし。",
                correct = false
            )
        }
    }
}

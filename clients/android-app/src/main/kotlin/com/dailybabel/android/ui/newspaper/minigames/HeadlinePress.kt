@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelWordTile
import com.dailybabel.android.ui.components.primitives.WordTileSocket
import com.dailybabel.android.ui.newspaper.HeadlinePressBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 2 — Headline Press.
 *
 * Typesetter Tray tiles snap into ordered Star-Slots. Tapping a tile places it
 * in the next empty socket (the accessible equivalent of the drag gesture); the
 * morphology check is delegated to the ViewModel/validator.
 */
@Composable
fun HeadlinePress(
    block: HeadlinePressBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {}
) {
    var assembled by remember(block.blockId) { mutableStateOf<List<String>>(emptyList()) }
    var correct by remember(block.blockId) { mutableStateOf<Boolean?>(null) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current
    val canCheck = assembled.size == block.slots.size &&
        block.solution.isNotEmpty() &&
        !block.solved

    // Repeated particles (は, の, を ...) are separate physical tiles. Consume
    // one tray copy per placed string so duplicates never vanish at once.
    val remainingTray = block.tray.toMutableList().also { remaining ->
        assembled.forEach { placed -> remaining.remove(placed) }
    }

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        Text(
            text = block.prompt,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        if (block.slots.isEmpty()) {
            Text(
                text = "この号にはまだ見出しの活字がのっていません。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@MinigameShell
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
        ) {
            block.slots.indices.forEach { index ->
                val placed = assembled.getOrNull(index)
                BabelWordTile(
                    text = placed ?: block.slots[index],
                    socket = if (placed != null) WordTileSocket.Valid else WordTileSocket.Empty,
                    modifier = Modifier.weight(1f),
                    enabled = placed != null
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        Text(
            text = "活字ばこ",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            remainingTray.forEach { tile ->
                BabelWordTile(
                    text = tile,
                    enabled = !block.solved,
                    onClick = {
                        assembled = assembled + tile
                        correct = null
                    }
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        correct?.let { answer ->
            MinigameFeedback(
                text = if (answer) {
                    "カチッとはまった。見出しがよみとおせた。"
                } else {
                    "はまりがわるい。まだ見出しの並びではない。"
                },
                correct = answer
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
        ) {
            BabelButton(
                label = "刷ってみる",
                onClick = {
                    val answer = assembled == block.solution
                    correct = answer
                    if (answer) {
                        runCatching { speechEngine?.speak(assembled.joinToString(""), speechRate) }
                        onSolved(block.blockId)
                    } else {
                        onWrongAttempt()
                    }
                },
                enabled = canCheck,
                modifier = Modifier.weight(1f)
            )
            BabelButton(
                label = "ばらす",
                onClick = {
                    assembled = emptyList()
                    correct = null
                },
                tone = BabelButtonTone.Outline,
                enabled = assembled.isNotEmpty() && !block.solved,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

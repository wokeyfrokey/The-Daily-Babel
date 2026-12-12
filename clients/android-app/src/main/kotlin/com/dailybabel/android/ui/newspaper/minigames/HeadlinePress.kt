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
    onSolved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var assembled by remember(block.blockId) { mutableStateOf<List<String>>(emptyList()) }
    var correct by remember(block.blockId) { mutableStateOf<Boolean?>(null) }
    val canCheck = assembled.size == block.slots.size &&
        block.solution.isNotEmpty() &&
        !block.solved

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        Text(
            text = block.prompt,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        if (block.slots.isEmpty()) {
            Text(
                text = "No typesetter sockets are loaded for this block yet.",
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
            text = "TYPESETTER TRAY",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            block.tray.forEach { tile ->
                if (tile !in assembled) {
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
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        correct?.let { answer ->
            MinigameFeedback(
                text = if (answer) {
                    "Socket snap accepted. The headline reads in the intended order."
                } else {
                    "Attachment rejected: the tiles are not in the headline's order yet."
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
                label = "Check headline",
                onClick = {
                    val answer = assembled == block.solution
                    correct = answer
                    if (answer) onSolved(block.blockId)
                },
                enabled = canCheck,
                modifier = Modifier.weight(1f)
            )
            BabelButton(
                label = "Clear",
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

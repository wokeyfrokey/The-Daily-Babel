package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.QuoteTile
import com.dailybabel.android.ui.newspaper.QuoteVsColumnBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 5 — Quote vs. Column.
 *
 * Sort formal written variants into the Article column and polite/modalized
 * spoken variants into the Interview box. Register, not just meaning, decides.
 */
@Composable
fun QuoteVsColumn(
    block: QuoteVsColumnBlock,
    onSolved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var assignment by remember(block.blockId) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var checked by remember(block.blockId) { mutableStateOf(false) }

    val articleTiles = block.tiles.filter { assignment[it.id] == false }
    val interviewTiles = block.tiles.filter { assignment[it.id] == true }

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        if (block.tiles.isEmpty()) {
            Text(
                text = "No register tiles are loaded for this block yet.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@MinigameShell
        }

        Text(
            text = block.columnQuote,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Text(
            text = block.interviewQuote,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
        ) {
            RegisterBox(
                title = "ARTICLE",
                tiles = articleTiles,
                modifier = Modifier.weight(1f)
            )
            RegisterBox(
                title = "INTERVIEW",
                tiles = interviewTiles,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))

        block.tiles.forEach { tile ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = BabelTheme.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tile.text,
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)) {
                    BabelButton(
                        label = "Column",
                        onClick = {
                            assignment = assignment + (tile.id to false)
                            checked = false
                        },
                        tone = if (assignment[tile.id] == false) {
                            BabelButtonTone.Ink
                        } else {
                            BabelButtonTone.Outline
                        }
                    )
                    BabelButton(
                        label = "Interview",
                        onClick = {
                            assignment = assignment + (tile.id to true)
                            checked = false
                        },
                        tone = if (assignment[tile.id] == true) {
                            BabelButtonTone.Ink
                        } else {
                            BabelButtonTone.Outline
                        }
                    )
                }
            }
        }

        checked.takeIf { it }?.let {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            MinigameFeedback(
                text = "Complete. Written register stays in the column; spoken register goes to the interview.",
                correct = true
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = "Check placement",
            onClick = {
                val allPlaced = block.tiles.isNotEmpty() &&
                    block.tiles.all { it.id in assignment }
                val allCorrect = block.tiles.isNotEmpty() && block.tiles.all {
                    assignment[it.id] == it.belongsToInterview
                }
                checked = allPlaced && allCorrect
                if (checked) onSolved(block.blockId)
            },
            enabled = assignment.size >= block.tiles.size && !block.solved,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RegisterBox(
    title: String,
    tiles: List<QuoteTile>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
        border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.inkHairline)
    ) {
        Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
            Text(
                text = title,
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            if (tiles.isEmpty()) {
                Text(
                    text = "—",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkHairline
                )
            } else {
                tiles.forEach { tile ->
                    Text(
                        text = tile.text,
                        style = BabelTheme.typography.uiLabel,
                        color = BabelTheme.colors.inkPrimary
                    )
                }
            }
        }
    }
}

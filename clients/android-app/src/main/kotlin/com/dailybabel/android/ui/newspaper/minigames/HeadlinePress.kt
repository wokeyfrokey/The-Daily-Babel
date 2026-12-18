@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.HeadlinePressBlock
import com.dailybabel.android.ui.newspaper.HeadlineTileAnatomy
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.data.model.SyntacticRole
import com.dailybabel.shared.domain.grammar.GrammarAttachmentRules
import com.dailybabel.shared.domain.grammar.Inflection

/**
 * Minigame 2 — Headline Press (`headline_press` — Remy).
 *
 * Typesetter Tray tiles snap into wrapping role sockets (`FlowRow`). Tapping
 * a tray tile places it in the first empty socket and reveals its Word Anatomy;
 * tapping an individual placed slot pops just that tile back to the tray.
 */
@Composable
fun HeadlinePress(
    block: HeadlinePressBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var placedTrayIndices by remember(block.blockId, block.slots.size) {
        mutableStateOf<List<Int?>>(List(block.slots.size) { null })
    }
    var correct by remember(block.blockId) { mutableStateOf<Boolean?>(null) }
    var failureCue by remember(block.blockId) { mutableStateOf<String?>(null) }
    var inspectedTrayIndex by remember(block.blockId) { mutableStateOf<Int?>(null) }
    var shakeKey by remember(block.blockId) { mutableIntStateOf(0) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current

    val hasPlacedAny = placedTrayIndices.any { it != null }
    val canCheck = placedTrayIndices.isNotEmpty() &&
        placedTrayIndices.all { it != null } &&
        block.solution.isNotEmpty() &&
        !block.solved

    // Each physical tile is tracked by its unique tray index so repeated
    // particles (は, の, を ...) stay distinct and never vanish together.
    val placedIndexSet = placedTrayIndices.filterNotNull().toSet()
    val remainingTrayIndices = block.tray.indices.filter { it !in placedIndexSet }

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        SlotPrompt(text = block.prompt)
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        if (block.slots.isEmpty()) {
            Text(
                text = "この号にはまだ見出しの活字がのっていません。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
            return@SkeletonMinigameCard
        }

        SlotCanvas(shakeKey = shakeKey) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
            ) {
                block.slots.indices.forEach { slotIndex ->
                    val trayIdx = placedTrayIndices.getOrNull(slotIndex)
                    val placed = trayIdx?.let { block.tray.getOrNull(it) }
                    val role = block.slotRoles.getOrNull(slotIndex)
                    val emptyLabel = slotLabelFor(slotIndex, block.slots[slotIndex], role)
                    val isMismatch = placed != null &&
                        correct == false &&
                        placed != block.solution.getOrNull(slotIndex)
                    LetterBlockTile(
                        text = placed ?: emptyLabel,
                        isPlaced = placed != null && !isMismatch,
                        isError = isMismatch,
                        isHinted = placed == null && role == SyntacticRole.TOPIC,
                        enabled = placed != null && !block.solved,
                        onClick = if (placed != null && !block.solved) {
                            {
                                inspectedTrayIndex = trayIdx
                                placedTrayIndices = placedTrayIndices.toMutableList().apply {
                                    this[slotIndex] = null
                                }
                                correct = null
                                failureCue = null
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        val anatomy: HeadlineTileAnatomy? = inspectedTrayIndex?.let { trayIdx ->
            val surface = block.tray.getOrNull(trayIdx).orEmpty()
            block.tileAnatomyByTrayIndex[trayIdx] ?: if (surface.isNotBlank()) {
                HeadlineTileAnatomy(
                    surface = surface,
                    reading = "",
                    posLabel = "語句",
                    socketLabel = "おく場所を確かめよう",
                )
            } else {
                null
            }
        }
        if (anatomy != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotWordAnatomy(
                surface = anatomy.surface,
                reading = anatomy.reading,
                posLabel = anatomy.posLabel,
                socketLabel = anatomy.socketLabel,
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        SlotTray(label = "活字ばこ") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
            ) {
                remainingTrayIndices.forEach { trayIdx ->
                    val tile = block.tray[trayIdx]
                    LetterBlockTile(
                        text = tile,
                        selected = inspectedTrayIndex == trayIdx,
                        enabled = !block.solved,
                        onClick = {
                            inspectedTrayIndex = trayIdx
                            val nextEmpty = placedTrayIndices.indexOfFirst { it == null }
                            if (nextEmpty >= 0) {
                                placedTrayIndices = placedTrayIndices.toMutableList().apply {
                                    this[nextEmpty] = trayIdx
                                }
                                correct = null
                                failureCue = null
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        correct?.let { answer ->
            SlotFeedback(
                text = if (answer) {
                    "カチッとはまった。見出しがよみとおせた。"
                } else {
                    failureCue ?: "はまりがわるい。まだ見出しの並びではない。"
                },
                correct = answer,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
        }

        SlotActions {
            BabelButton(
                label = "刷ってみる",
                onClick = {
                    val assembled = placedTrayIndices.mapNotNull { idx -> idx?.let(block.tray::getOrNull) }
                    val answer = assembled == block.solution
                    correct = answer
                    if (answer) {
                        failureCue = null
                        runCatching { speechEngine?.speak(assembled.joinToString(""), speechRate) }
                        onSolved(block.blockId)
                    } else {
                        failureCue = buildAttachmentCue(
                            assembled = assembled,
                            solution = block.solution,
                            slotRoles = block.slotRoles,
                            ruleId = block.ruleId,
                        )
                        shakeKey += 1
                        onWrongAttempt()
                    }
                },
                enabled = canCheck,
                modifier = Modifier.weight(1f),
            )
            BabelButton(
                label = "ばらす",
                onClick = {
                    placedTrayIndices = List(block.slots.size) { null }
                    correct = null
                    failureCue = null
                },
                tone = BabelButtonTone.Outline,
                enabled = hasPlacedAny && !block.solved,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun slotLabelFor(
    index: Int,
    fallback: String,
    role: SyntacticRole?,
): String = when (role) {
    SyntacticRole.TOPIC -> "${index + 1} 主題"
    SyntacticRole.BODY -> "${index + 1} 語幹"
    SyntacticRole.ENDING -> "${index + 1} 結び"
    null -> fallback
}

private val PARTICLE_SET = setOf(
    "は", "が", "を", "に", "で", "と", "へ", "から", "まで", "より", "の", "も", "や", "か",
)

private fun buildAttachmentCue(
    assembled: List<String>,
    solution: List<String>,
    slotRoles: List<SyntacticRole>,
    ruleId: String,
): String {
    val solutionSet = solution.toSet()
    val distractor = assembled.firstOrNull { it !in solutionSet }
    if (distractor != null) {
        return "「$distractor」はこの見出しに使わない候補活字。外して組みなおそう。"
    }
    val mismatchIdx = assembled.indices.firstOrNull { i ->
        assembled[i] != solution.getOrNull(i)
    } ?: 0
    val placed = assembled.getOrNull(mismatchIdx).orEmpty()
    val role = slotRoles.getOrNull(mismatchIdx)
    val required = GrammarAttachmentRules.requiredInflectionFor(ruleId)

    return when {
        placed in PARTICLE_SET ->
            "${mismatchIdx + 1}番目：助詞「$placed」のつく位置がちがう。前の語との格・つながりを見直そう。"
        role == SyntacticRole.TOPIC || mismatchIdx == 0 ->
            "${mismatchIdx + 1}番目（主題の場所）：だれ・何の話かを先に置こう。"
        role == SyntacticRole.ENDING || mismatchIdx == solution.lastIndex -> when (required) {
            Inflection.MASU_STEM ->
                "結びの接続が合わない。ます語幹につく形か確かめよう。"
            Inflection.TE_FORM ->
                "結びの接続が合わない。て形につく形か確かめよう。"
            Inflection.PLAIN_DICT ->
                "結びの接続が合わない。辞書形につく形か確かめよう。"
            else ->
                "結び（文末）の語順・接続が合わない。述部の形を見直そう。"
        }
        else ->
            "${mismatchIdx + 1}番目（「$placed」）：前の活字の役割・接続に合う並べ方をえらぼう。"
    }
}

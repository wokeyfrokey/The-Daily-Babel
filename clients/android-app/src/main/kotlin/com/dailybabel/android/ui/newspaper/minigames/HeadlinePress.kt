@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.LocalEnglishVisible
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
    // Japanese cue stays primary; the second element is the gated English gloss.
    var failureCue by remember(block.blockId) { mutableStateOf<Pair<String, String>?>(null) }
    var inspectedTrayIndex by remember(block.blockId) { mutableStateOf<Int?>(null) }
    var shakeKey by remember(block.blockId) { mutableIntStateOf(0) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current
    val englishVisible = LocalEnglishVisible.current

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
                    val emptyLabel = slotLabelFor(slotIndex, block.slots[slotIndex], role, englishVisible)
                    val isMismatch = placed != null &&
                        correct == false &&
                        placed != block.solution.getOrNull(slotIndex)
                    LetterBlockTile(
                        text = placed ?: emptyLabel,
                        reading = tileReadingFor(block, trayIdx),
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
                // UI-N5-01: the reading comes from the block's ruby markup
                // (`readingBySurface`). No markup match keeps the tile bare —
                // the documented no-guess fallback (never a synthesized or
                // romanized reading).
                HeadlineTileAnatomy(
                    surface = surface,
                    reading = block.readingBySurface[surface].orEmpty(),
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
                glossEn = anatomy.glossEn,
                sentenceGloss = block.gloss,
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        SlotTray(label = "活字ばこ", glossEn = "Letter tray") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
            ) {
                remainingTrayIndices.forEach { trayIdx ->
                    val tile = block.tray[trayIdx]
                    LetterBlockTile(
                        text = tile,
                        reading = tileReadingFor(block, trayIdx),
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
            val cue = if (answer) {
                "カチッとはまった。見出しがよみとおせた。" to
                    "It clicks into place — the headline reads straight through."
            } else {
                failureCue ?: ("はまりがわるい。まだ見出しの並びではない。" to
                    "The fit is wrong — this isn't the headline order yet.")
            }
            SlotFeedback(
                text = cue.first,
                correct = answer,
                detailText = if (englishVisible) cue.second else null,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
        }

        SlotActions {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
                    modifier = Modifier.fillMaxWidth(),
                )
                if (englishVisible) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "Print & check",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BabelButton(
                    label = "ばらす",
                    onClick = {
                        placedTrayIndices = List(block.slots.size) { null }
                        correct = null
                        failureCue = null
                    },
                    tone = BabelButtonTone.Outline,
                    enabled = hasPlacedAny && !block.solved,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (englishVisible) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "Reset",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            }
        }
    }
}

/**
 * Reading for a tray tile (UI-N5-01): the payload anatomy first, then the
 * block's ruby markup as fallback. A blank stays blank — the tile renders
 * bare and a reading is never guessed.
 */
private fun tileReadingFor(block: HeadlinePressBlock, trayIdx: Int?): String {
    if (trayIdx == null) return ""
    val fromAnatomy = block.tileAnatomyByTrayIndex[trayIdx]?.reading.orEmpty()
    if (fromAnatomy.isNotBlank()) return fromAnatomy
    return block.readingBySurface[block.tray.getOrNull(trayIdx).orEmpty()].orEmpty()
}

private fun slotLabelFor(
    index: Int,
    fallback: String,
    role: SyntacticRole?,
    englishVisible: Boolean = false,
): String {
    val roleJa = when (role) {
        SyntacticRole.TOPIC -> "主題"
        SyntacticRole.BODY -> "語幹"
        SyntacticRole.ENDING -> "結び"
        null -> return fallback
    }
    val ja = "${index + 1} $roleJa"
    if (!englishVisible) return ja
    val roleEn = when (role) {
        SyntacticRole.TOPIC -> "Topic"
        SyntacticRole.BODY -> "Stem"
        SyntacticRole.ENDING -> "Ending"
    }
    return "$ja\n${index + 1} $roleEn"
}

private val PARTICLE_SET = setOf(
    "は", "が", "を", "に", "で", "と", "へ", "から", "まで", "より", "の", "も", "や", "か",
)

/**
 * One-line Japanese diagnostic (primary) plus the gated English gloss
 * (UI-N5-03): every in-game error stays Japanese-first with the English as a
 * secondary line inside the `? Hint` visibility scope.
 */
private fun buildAttachmentCue(
    assembled: List<String>,
    solution: List<String>,
    slotRoles: List<SyntacticRole>,
    ruleId: String,
): Pair<String, String> {
    val solutionSet = solution.toSet()
    val distractor = assembled.firstOrNull { it !in solutionSet }
    if (distractor != null) {
        return (
            "「$distractor」はこの見出しに使わない候補活字。外して組みなおそう。" to
                "\"$distractor\" is a spare letter — it doesn't belong in this headline."
            )
    }
    val mismatchIdx = assembled.indices.firstOrNull { i ->
        assembled[i] != solution.getOrNull(i)
    } ?: 0
    val placed = assembled.getOrNull(mismatchIdx).orEmpty()
    val role = slotRoles.getOrNull(mismatchIdx)
    val required = GrammarAttachmentRules.requiredInflectionFor(ruleId)

    return when {
        placed in PARTICLE_SET ->
            "${mismatchIdx + 1}番目：助詞「$placed」のつく位置がちがう。前の語との格・つながりを見直そう。" to
                "Position ${mismatchIdx + 1}: the particle 「$placed」 sits in the wrong slot — re-check its case and its link to the word before it."
        role == SyntacticRole.TOPIC || mismatchIdx == 0 ->
            "${mismatchIdx + 1}番目（主題の場所）：だれ・何の話かを先に置こう。" to
                "Position ${mismatchIdx + 1} (topic slot): put who or what the story is about first."
        role == SyntacticRole.ENDING || mismatchIdx == solution.lastIndex -> when (required) {
            Inflection.MASU_STEM ->
                "結びの接続が合わない。ます語幹につく形か確かめよう。" to
                    "Ending doesn't attach here — check the form that joins the ます-stem."
            Inflection.TE_FORM ->
                "結びの接続が合わない。て形につく形か確かめよう。" to
                    "Ending doesn't attach here — check the form that joins the て-form."
            Inflection.PLAIN_DICT ->
                "結びの接続が合わない。辞書形につく形か確かめよう。" to
                    "Ending doesn't attach here — check the form that joins the dictionary form."
            else ->
                "結び（文末）の語順・接続が合わない。述部の形を見直そう。" to
                    "The ending's order or attachment is off — review the predicate form."
        }
        else ->
            "${mismatchIdx + 1}番目（「$placed」）：前の活字の役割・接続に合う並べ方をえらぼう。" to
                "Position ${mismatchIdx + 1} (\"$placed\"): arrange it to fit the previous letter's role and attachment."
    }
}

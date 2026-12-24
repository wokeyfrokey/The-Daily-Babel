@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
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
import kotlinx.coroutines.launch

/**
 * Minigame 2 — Headline Press (`headline_press` — Remy).
 *
 * Typesetter Tray tiles snap into wrapping role sockets (`FlowRow`). Dual
 * input: tap a tray tile to place it in the first empty socket, or drag it
 * straight onto a chosen socket (lifted ghost tile, hovered-slot highlight,
 * springy snap-in, spring-back when dropped outside). Tapping a placed slot
 * pops just that tile back to the tray. The Word Anatomy strip reserves a
 * fixed height so inspection never shoves the tray or Print & Check down.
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
    val haptic = LocalHapticFeedback.current
    val dragScope = rememberCoroutineScope()
    // Composable token reads hoisted so the plain drag/gesture lambdas can use them.
    val liftTiltDeg = BabelTheme.spacing.paperTiltMediumDeg
    val snapSpec = BabelTheme.motion.letterBlockSnap

    // --- Drag & drop state (unique-per-tray-index; particles never dedupe) ---
    var draggingTrayIndex by remember(block.blockId) { mutableStateOf<Int?>(null) }
    var hoveredSlotIndex by remember(block.blockId) { mutableStateOf<Int?>(null) }
    // X/Y animate independently so the shared Float spring tokens apply.
    val dragX = remember(block.blockId) { Animatable(0f) }
    val dragY = remember(block.blockId) { Animatable(0f) }
    // Slot & tray-tile geometry in root coordinates, refreshed by layout.
    val slotBounds = remember(block.blockId) { mutableStateMapOf<Int, Rect>() }
    val trayTileBounds = remember(block.blockId) { mutableStateMapOf<Int, Rect>() }
    val currentPlaced by rememberUpdatedState(placedTrayIndices)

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
                    val isHovered = draggingTrayIndex != null &&
                        hoveredSlotIndex == slotIndex &&
                        currentPlaced.getOrElse(slotIndex) { null } == null
                    LetterBlockTile(
                        text = placed ?: emptyLabel,
                        reading = tileReadingFor(block, trayIdx),
                        isPlaced = placed != null && !isMismatch,
                        isError = isMismatch,
                        isHinted = placed == null && (role == SyntacticRole.TOPIC || isHovered),
                        isDragging = isHovered,
                        enabled = placed != null && !block.solved,
                        modifier = Modifier
                            .onGloballyPositioned { slotBounds[slotIndex] = it.boundsInRoot() }
                            .socketEdgeKit(
                                active = placed == null && (role == SyntacticRole.TOPIC || isHovered),
                                mismatched = isMismatch,
                                notches = true,
                            ),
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
                    // Operational cue chrome (English-first); the reading and
                    // surface above stay Japanese-first content.
                    socketLabel = "Check which socket this letter fits",
                )
            } else {
                null
            }
        }
        // Reserved anatomy strip: same fixed height for idle and revealed, so
        // inspection never shoves the Letter Tray or Print & Check downward.
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BabelTheme.spacing.anatomyPanelHeight),
        ) {
            if (anatomy != null) {
                SlotWordAnatomy(
                    surface = anatomy.surface,
                    reading = anatomy.reading,
                    posLabel = anatomy.posLabel,
                    socketLabel = anatomy.socketLabel,
                    glossEn = anatomy.glossEn,
                    sentenceGloss = block.gloss,
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = BabelTheme.shapes.card,
                    color = BabelTheme.colors.paperSubtle,
                    border = BorderStroke(
                        BabelTheme.spacing.hairline,
                        BabelTheme.colors.inkHairline,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = "Tap or drag a letter to inspect its anatomy",
                            style = BabelTheme.typography.boardMeta,
                            color = BabelTheme.colors.inkMuted,
                            modifier = Modifier.padding(horizontal = BabelTheme.spacing.md),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        SlotTray(label = "Letter Tray") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = BabelTheme.motion.trayReflow),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                ) {
                    remainingTrayIndices.forEach { trayIdx ->
                        val tile = block.tray[trayIdx]
                        val isDragging = draggingTrayIndex == trayIdx
                        Box(
                            modifier = Modifier
                                .zIndex(if (isDragging) 1f else 0f)
                                .onGloballyPositioned { trayTileBounds[trayIdx] = it.boundsInRoot() }
                                .graphicsLayer {
                                    translationX = if (isDragging) dragX.value else 0f
                                    translationY = if (isDragging) dragY.value else 0f
                                    scaleX = if (isDragging) 1.06f else 1f
                                    scaleY = if (isDragging) 1.06f else 1f
                                    rotationZ = if (isDragging) {
                                        liftTiltDeg
                                    } else {
                                        0f
                                    }
                                }
                                .pointerInput(trayIdx, block.solved) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingTrayIndex = trayIdx
                                            hoveredSlotIndex = null
                                            dragScope.launch {
                                                dragX.snapTo(0f)
                                                dragY.snapTo(0f)
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragScope.launch {
                                                dragX.snapTo(dragX.value + amount.x)
                                                dragY.snapTo(dragY.value + amount.y)
                                            }
                                            val tileRect = trayTileBounds[trayIdx]
                                            if (tileRect != null) {
                                                val ghost = Rect(
                                                    tileRect.left + dragX.value,
                                                    tileRect.top + dragY.value,
                                                    tileRect.right + dragX.value,
                                                    tileRect.bottom + dragY.value,
                                                )
                                                hoveredSlotIndex = slotBounds.entries
                                                    .firstOrNull { (slot, rect) ->
                                                        rect.overlaps(ghost) &&
                                                            currentPlaced.getOrElse(slot) { null } == null
                                                    }?.key
                                            }
                                        },
                                        onDragEnd = {
                                            val target = hoveredSlotIndex
                                            draggingTrayIndex = null
                                            hoveredSlotIndex = null
                                            if (target != null) {
                                                // Snap into the hovered socket.
                                                inspectedTrayIndex = trayIdx
                                                placedTrayIndices =
                                                    placedTrayIndices.toMutableList().apply {
                                                        this[target] = trayIdx
                                                    }
                                                correct = null
                                                failureCue = null
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove,
                                                )
                                                dragScope.launch {
                                                    dragX.snapTo(0f)
                                                    dragY.snapTo(0f)
                                                }
                                            } else {
                                                // Spring the block back to the tray.
                                                dragScope.launch {
                                                    dragX.animateTo(0f, snapSpec)
                                                    dragY.animateTo(0f, snapSpec)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            draggingTrayIndex = null
                                            hoveredSlotIndex = null
                                            dragScope.launch {
                                                dragX.snapTo(0f)
                                                dragY.snapTo(0f)
                                            }
                                        },
                                    )
                                },
                        ) {
                            LetterBlockTile(
                                text = tile,
                                reading = tileReadingFor(block, trayIdx),
                                isDragging = isDragging,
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
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                        }
                    }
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
                    label = "Print & Check",
                    tone = BabelButtonTone.Cta,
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
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BabelButton(
                    label = "Reset",
                    onClick = {
                        placedTrayIndices = List(block.slots.size) { null }
                        correct = null
                        failureCue = null
                    },
                    tone = BabelButtonTone.Outline,
                    enabled = hasPlacedAny && !block.solved,
                    modifier = Modifier.fillMaxWidth(),
                )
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

/**
 * Slot role labels are operational chrome (AGENTS §3): single-line English.
 * The fallback (raw slot text from the payload) is learned content and stays JP.
 */
private fun slotLabelFor(
    index: Int,
    fallback: String,
    role: SyntacticRole?,
): String {
    val roleEn = when (role) {
        SyntacticRole.TOPIC -> "Topic"
        SyntacticRole.BODY -> "Stem"
        SyntacticRole.ENDING -> "Ending"
        null -> return fallback
    }
    return "${index + 1} · $roleEn"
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

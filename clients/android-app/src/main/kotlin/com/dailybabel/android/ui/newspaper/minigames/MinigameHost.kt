package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.newspaper.HeadlinePressBlock
import com.dailybabel.android.ui.newspaper.KanjiMagnifierBlock
import com.dailybabel.android.ui.newspaper.MinigameKind
import com.dailybabel.android.ui.newspaper.MorningClippingBlock
import com.dailybabel.android.ui.newspaper.NewspaperBlockUi
import com.dailybabel.android.ui.newspaper.QuoteVsColumnBlock
import com.dailybabel.android.ui.newspaper.RedPenBlock
import com.dailybabel.android.ui.newspaper.ReferenceLinkerBlock

/**
 * Shared shell for every inline minigame block.
 *
 * Keeps the newspaper rhythm (eyebrow label, hairline rule, stamped solved
 * state) identical across all six plugins.
 */
@Composable
fun MinigameShell(
    kind: MinigameKind,
    solved: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    SkeletonMinigameCard(
        kind = kind,
        solved = solved,
        modifier = modifier,
        content = content
    )
}

/** One-line inline diagnostic under a minigame interaction. */
@Composable
fun MinigameFeedback(
    text: String,
    correct: Boolean
) {
    SlotFeedback(
        text = text,
        correct = correct
    )
}

/**
 * Plugin dispatcher: the edition screen never knows which minigame is which.
 * Adding a seventh minigame means adding one branch here plus one file.
 */
@Composable
fun MinigameHost(
    block: NewspaperBlockUi,
    onSolved: (Long) -> Unit,
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {}
) {
    when (block) {
        is MorningClippingBlock -> MorningClippingStrip(
            block = block,
            onSolved = onSolved,
            modifier = modifier
        )
        is HeadlinePressBlock -> HeadlinePress(
            block = block,
            onSolved = onSolved,
            onWrongAttempt = onWrongAttempt,
            modifier = modifier
        )
        is KanjiMagnifierBlock -> KanjiMagnifier(
            block = block,
            onSolved = onSolved,
            onWrongAttempt = onWrongAttempt,
            onInspectWord = onInspectWord,
            modifier = modifier
        )
        is RedPenBlock -> RedPenFactCheck(
            block = block,
            onSolved = onSolved,
            onWrongAttempt = onWrongAttempt,
            modifier = modifier
        )
        is QuoteVsColumnBlock -> QuoteVsColumn(
            block = block,
            onSolved = onSolved,
            onWrongAttempt = onWrongAttempt,
            modifier = modifier
        )
        is ReferenceLinkerBlock -> ReferenceLinker(
            block = block,
            onSolved = onSolved,
            onWrongAttempt = onWrongAttempt,
            modifier = modifier
        )
    }
}

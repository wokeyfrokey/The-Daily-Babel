package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalBlankedTarget
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.LocalFuriganaVisible
import com.dailybabel.android.ui.components.LocalKanjiHintState
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.SpeechRateToggle
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.minigames.MinigameHost
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.domain.models.FuriganaDisplayMode
import com.dailybabel.shared.domain.models.KanjiHintState
import com.dailybabel.shared.domain.newspaper.NewsroomRole
import com.dailybabel.shared.platform.SpeechEngine
import com.dailybabel.shared.presentation.newspaper.EditionSessionState
import org.koin.compose.koinInject

/**
 * Stage 2 — `MinigamePageRoute` (spec 12 §2).
 *
 * One block fills the page. The uniform chrome stays constant across all six
 * plugins: back to desk, newsroom role, the `あ` hint toggle and the `?`
 * zero-English drawer. The SM-2 result is recorded with `usedHint` whenever
 * furigana was revealed on a mastery-faded page.
 */
@Composable
fun MinigamePageRoute(
    edition: NewspaperEdition,
    active: EditionSessionState.ActiveMinigame,
    onBack: () -> Unit,
    onSolved: (usedHint: Boolean, wrongAttempts: Int) -> Unit,
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiBlock = remember(active.block.blockId, active.payload) {
        active.block.toUiBlock(solved = false)
    }
    val targetIsPuzzle = active.role == NewsroomRole.GALLEY_PROOFREADER
    val baseHint = remember(edition.editionId, active.block.blockId, targetIsPuzzle, active.masteryStage) {
        KanjiHintState.forBlock(
            isBenchmarkTest = edition.isBenchmark,
            targetIsPuzzle = targetIsPuzzle,
            stage = active.masteryStage,
        )
    }
    var rubyVisible by remember(baseHint) {
        mutableStateOf(baseHint.displayMode != FuriganaDisplayMode.FADED_BY_MASTERY)
    }
    var englishOpen by remember(active.block.blockId) { mutableStateOf(false) }
    var submitted by remember(active.block.blockId) { mutableStateOf(false) }
    // Rejected attempts are counted here so the SM-2 result is honest: a desk
    // that needed retries must never be persisted as a first-try clean solve.
    var wrongAttempts by remember(active.block.blockId) { mutableStateOf(0) }
    val speechEngine: SpeechEngine = koinInject()
    var speechRate by remember { mutableStateOf(1.0f) }

    // DEF-13: opening the `?` English drawer counts as a hint exactly like
    // pulling furigana back on a faded page; the bypass button is gone so the
    // only way to record a solve is solving the desk.
    val usedHint = (baseHint.displayMode == FuriganaDisplayMode.FADED_BY_MASTERY && rubyVisible) ||
        englishOpen
    val blankTarget = if (baseHint.displayMode == FuriganaDisplayMode.TARGET_BLANKED_TEST) {
        (uiBlock as? KanjiMagnifierBlock)?.jukugo
    } else {
        null
    }

    CompositionLocalProvider(
        LocalKanjiHintState provides baseHint.copy(isHintActive = rubyVisible),
        LocalFuriganaVisible provides rubyVisible,
        LocalBlankedTarget provides blankTarget,
        LocalEnglishVisible provides englishOpen,
        LocalSpeechEngine provides speechEngine,
        LocalSpeechRate provides speechRate,
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(BabelTheme.colors.paperBase)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BabelTheme.spacing.md),
        ) {
            Spacer(Modifier.height(BabelTheme.spacing.md))
            NewspaperTopBar(
                eyebrow = active.role.titleJa,
                title = active.role.characterNameJa,
                onBack = onBack,
                backLabel = "← デスクへ",
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpeechRateToggle(
                            rate = speechRate,
                            onRateChange = { speechRate = it },
                        )
                        KanjiHintToggle(
                            mode = baseHint.displayMode,
                            active = rubyVisible,
                            onToggle = { rubyVisible = !rubyVisible },
                        )
                        BabelButton(
                            label = if (englishOpen) "? とじる" else "?",
                            onClick = { englishOpen = !englishOpen },
                            tone = BabelButtonTone.Outline,
                        )
                    }
                },
            )

            // Spec 13 desk voice: one-line Japanese quip, always diegetic.
            Text(
                text = "「${active.role.quipJa}」 ― ${active.role.characterNameJa}",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkSecondary,
                modifier = Modifier.padding(top = BabelTheme.spacing.xs),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = BabelTheme.spacing.xs),
            ) {
                BabelBadge(text = edition.tier.label, tone = BabelBadgeTone.Tier)
                BabelBadge(text = sceneBadgeLabel(edition.sceneBadgeId), tone = BabelBadgeTone.Section)
                FuriganaModeBadge(baseHint.displayMode)
            }

            if (englishOpen) {
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                ZeroEnglishHintPanel(
                    title = active.role.titleEn,
                    body = active.role.description,
                )
            }

            Spacer(Modifier.height(BabelTheme.spacing.sm))
            BabelDivider(doubleRule = true)
            Spacer(Modifier.height(BabelTheme.spacing.sm))

            if (uiBlock == null) {
                BabelCard {
                    Text(
                        text = "この記事のおおみそかが よみこめません。",
                        style = BabelTheme.typography.uiLabel,
                        color = BabelTheme.colors.redPenAccent,
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = active.block.targetText,
                        style = BabelTheme.typography.articleBody,
                        color = BabelTheme.colors.inkPrimary,
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    BabelButton(
                        label = "デスクにもどる",
                        onClick = onBack,
                        tone = BabelButtonTone.Outline,
                    )
                }
            } else {
                MinigameHost(
                    block = uiBlock,
                    onSolved = {
                        if (!submitted) {
                            submitted = true
                            onSolved(usedHint, wrongAttempts)
                        }
                    },
                    onWrongAttempt = { wrongAttempts += 1 },
                    onInspectWord = onInspectWord,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(BabelTheme.spacing.md))
                Text(
                    text = if (LocalEnglishVisible.current) {
                        "Hints never cost hearts — a reveal only caps today's SM-2 " +
                            "quality at q = 3 so the interval grows a little slower."
                    } else {
                        "ヒントをひらいても ハートはへらない。きょうの SM-2 しつは q=3 でとまるだけ。"
                    },
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                    modifier = Modifier.padding(vertical = BabelTheme.spacing.sm),
                )
            }
        }
    }
}

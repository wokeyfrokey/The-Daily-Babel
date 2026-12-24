@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.domain.models.FuriganaDisplayMode

/** Text/visual stand-in for a v5.0.0 `scene_badge_id` (diegetic desk cues). */
fun sceneBadgeLabel(sceneBadgeId: String): String = when (sceneBadgeId) {
    "weather" -> "天気欄外"
    "sports" -> "運動欄"
    "interview" -> "インタビュー"
    "editorial" -> "社説"
    "train" -> "電車案内"
    "cafe" -> "喫茶案内"
    else -> "掲示"
}

/**
 * The `あ` Kanji Hint Toggle (spec 11 §3.2).
 *
 * Disabled only for `LOCKED_BENCHMARK`, where the lock is explicit instead of
 * silently missing ruby. Turning it on during a faded read is a hint; there are
 * no hearts and no failure state.
 */
@Composable
fun KanjiHintToggle(
    mode: FuriganaDisplayMode,
    active: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = mode != FuriganaDisplayMode.LOCKED_BENCHMARK
    BabelButton(
        label = when {
            !enabled -> "あ 🔒"
            active -> "あ Ruby ON"
            else -> "あ Ruby"
        },
        onClick = { if (enabled) onToggle() },
        tone = if (active && enabled) BabelButtonTone.Ink else BabelButtonTone.Outline,
        enabled = enabled,
        modifier = modifier,
    )
}

/** Explicit badge so missing ruby is never mistaken for a rendering bug. */
@Composable
fun FuriganaModeBadge(mode: FuriganaDisplayMode) {
    when (mode) {
        FuriganaDisplayMode.TARGET_BLANKED_TEST -> BabelBadge(
            text = "[ ？ ] よみテスト",
            tone = BabelBadgeTone.Hint,
        )

        FuriganaDisplayMode.LOCKED_BENCHMARK -> BabelBadge(
            text = "テスト中・ルビなし",
            tone = BabelBadgeTone.Published,
        )

        FuriganaDisplayMode.FADED_BY_MASTERY -> BabelBadge(
            text = "ふりがな うすめ",
            tone = BabelBadgeTone.Section,
        )

        FuriganaDisplayMode.VISIBLE -> BabelBadge(
            text = "ふりがな ON",
            tone = BabelBadgeTone.Section,
        )
    }
}

/** The `?` drawer body (title + English hint), without its own trigger. */
@Composable
fun ZeroEnglishHintPanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    // Figma 43:868 hint drawer: neutral recessed paper with a thin teal rule —
    // never the orange CTA wash (hints are support, not action).
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
        border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.brandTeal700),
    ) {
        Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
            Text(
                text = title,
                style = BabelTheme.typography.boardMeta,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = body,
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkPrimary,
            )
        }
    }
}

/** The `?` Zero-English Hint Drawer (spec 12 §2, Stage 2 chrome). */
@Composable
fun ZeroEnglishHintDrawer(
    expanded: Boolean,
    onToggle: () -> Unit,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BabelButton(
                label = if (expanded) "? Close" else "? Hint",
                onClick = onToggle,
                tone = BabelButtonTone.Outline,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            ZeroEnglishHintPanel(title = title, body = body)
        }
    }
}

/** Compact top bar shared by the dashboard, minigame and grading pages. */
@Composable
fun NewspaperTopBar(
    eyebrow: String,
    title: String,
    onBack: () -> Unit,
    backLabel: String = "← Editions",
    trailing: @Composable () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
        ) {
            BabelButton(
                label = backLabel,
                onClick = onBack,
                tone = BabelButtonTone.Outline,
            )
            trailing()
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = eyebrow.uppercase(),
            style = BabelTheme.typography.boardMeta,
            color = BabelTheme.colors.redPenAccent,
            maxLines = 1,
        )
        Text(
            text = title,
            style = BabelTheme.typography.headline,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.padding(bottom = BabelTheme.spacing.xs),
        )
    }
}

package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.domain.models.FuriganaDisplayMode

/**
 * Zero-English-by-default (spec 12 §1): English glosses live behind the `?`
 * drawer, never inline beside the Japanese.
 */
val LocalEnglishVisible = compositionLocalOf { false }

/** Text/visual stand-in for a v5.0.0 `scene_badge_id`. */
fun sceneBadgeLabel(sceneBadgeId: String): String = when (sceneBadgeId) {
    "weather" -> "WEATHER DESK"
    "sports" -> "SPORTS DESK"
    "interview" -> "INTERVIEW"
    "editorial" -> "EDITORIAL"
    "train" -> "TRAIN NOTICE"
    "cafe" -> "CAFÉ NOTICE"
    else -> "BULLETIN"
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
            active -> "あ ふりがな ON"
            else -> "あ ふりがな"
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
            text = "テスト中 (No Ruby)",
            tone = BabelBadgeTone.Published,
        )

        FuriganaDisplayMode.FADED_BY_MASTERY -> BabelBadge(
            text = "SCAFFOLD FADED",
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
    BabelCard(modifier = modifier) {
        Text(
            text = title,
            style = BabelTheme.typography.stampLabel,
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
                label = if (expanded) "? とじる" else "? ヒント",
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
    backLabel: String = "Back",
    trailing: @Composable () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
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
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.redPenAccent,
        )
        Text(
            text = title,
            style = BabelTheme.typography.headline,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.padding(bottom = BabelTheme.spacing.xs),
        )
    }
}

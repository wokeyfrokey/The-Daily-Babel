package com.dailybabel.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.platform.SpeechEngine

/**
 * Offline TTS bridge for the gameplay canvas.
 *
 * Feature screens inject the single Koin [SpeechEngine] and provide it once;
 * minigame plugins read it here so they never touch DI wiring themselves.
 */
val LocalSpeechEngine = compositionLocalOf<SpeechEngine?> { null }

/** Global playback speed shared by every speaker button (0.75x / 1.0x). */
val LocalSpeechRate = compositionLocalOf { 1.0f }

/** Normal and slowed playback speeds offered across every desk. */
val SpeechRates: List<Float> = listOf(1.0f, 0.75f)

/**
 * Two-pill speed selector. Chrome-only: English numerals, no raw styling.
 */
@Composable
fun SpeechRateToggle(
    rate: Float,
    onRateChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
    ) {
        SpeechRates.forEach { candidate ->
            BabelButton(
                label = if (candidate == 1.0f) "1.0x" else "0.75x",
                onClick = { onRateChange(candidate) },
                tone = if (rate == candidate) BabelButtonTone.Ink else BabelButtonTone.Outline
            )
        }
    }
}

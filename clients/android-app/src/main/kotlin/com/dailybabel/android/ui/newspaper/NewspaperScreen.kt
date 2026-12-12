package com.dailybabel.android.ui.newspaper

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelLoopPlaceholder

/**
 * Tab 3 — The Daily Newspaper (center tab, core loop).
 *
 * Milestone 0 placeholder. Edition selector, LazyColumn edition screen, the six
 * diegetic minigames, and auto-saved progress arrive in Milestone 4.
 */
@Composable
fun NewspaperScreen(modifier: Modifier = Modifier) {
    BabelLoopPlaceholder(
        eyebrow = "TAB 03 · THE DAILY NEWSPAPER",
        title = "The Daily Newspaper",
        body = "Core reading loop placeholder. Scrollable editions, Word Anatomy, " +
            "the six minigames, and auto-saved progress are implemented in Milestone 4.",
        modifier = modifier
    )
}

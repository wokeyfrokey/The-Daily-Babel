package com.dailybabel.android.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelLoopPlaceholder

/**
 * Tab 1 — Home / Desk.
 *
 * Milestone 0 placeholder. Future: daily streak, due SM-2 clippings, active
 * edition resume card, language/proficiency selector, placement skip tests.
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    BabelLoopPlaceholder(
        eyebrow = "TAB 01 · HOME DESK",
        title = "The Daily Babel",
        body = "Landing desk placeholder. Daily due reviews, the resume-edition card, " +
            "language and proficiency selection, and placement skip tests arrive in later milestones.",
        modifier = modifier
    )
}

package com.dailybabel.android.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelLoopPlaceholder

/**
 * Tab 5 — Library (desk drawer: reference, archive, resources, settings).
 *
 * Milestone 0 placeholder. Offline dictionary/grammar reference, Newspaper
 * Archive, TTS voice manager, and the attribution/licences screen arrive in
 * Milestones 4–5.
 */
@Composable
fun LibraryScreen(modifier: Modifier = Modifier) {
    BabelLoopPlaceholder(
        eyebrow = "TAB 05 · LIBRARY",
        title = "Library",
        body = "Reference and archive placeholder. Offline dictionary, Newspaper Archive, " +
            "audio settings, and open-source attributions arrive in later milestones.",
        modifier = modifier
    )
}

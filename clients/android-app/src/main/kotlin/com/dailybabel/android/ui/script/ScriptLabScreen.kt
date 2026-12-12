package com.dailybabel.android.ui.script

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.primitives.BabelLoopPlaceholder

/**
 * Tab 2 — Script Lab (currently the Kana Super Identifier slot).
 *
 * Milestone 0 placeholder. The tab will adapt or hide itself for language packs
 * that do not need a separate syllabary (German, Italian, French).
 */
@Composable
fun ScriptLabScreen(modifier: Modifier = Modifier) {
    BabelLoopPlaceholder(
        eyebrow = "TAB 02 · SCRIPT LAB",
        title = "Script Lab",
        body = "Script and phonetics placeholder. Guided stroke practice, audio-to-glyph " +
            "drills, and look-alike discrimination are implemented in Milestone 3.",
        modifier = modifier
    )
}

package com.dailybabel.android.ui.components

import androidx.compose.runtime.compositionLocalOf

/**
 * Zero-English canvas gate (spec 12 §2).
 *
 * Chrome is Japanese-first everywhere; the English gloss only becomes visible
 * while the learner holds the `?` hint drawer open. The local lives in the
 * shared `ui/components` layer so every loop (newspaper, THE RIP) can read it
 * without importing another loop's package.
 */
val LocalEnglishVisible = compositionLocalOf { false }

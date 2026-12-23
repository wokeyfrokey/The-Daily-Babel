package com.dailybabel.android.ui.components

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Client-side 3-tier Reading Support preference.
 *
 * Sets the initial defaults for furigana visibility, TTS playback speed, and
 * the `? Hint` drawer (`LocalEnglishVisible`), while keeping per-page
 * overrides (`あ`, `0.75x`/`1.0x`, `? Hint`) intact. Zero romaji anywhere.
 */
enum class SupportTier(
    val label: String,
    val description: String,
    val defaultFurigana: Boolean,
    val defaultSpeechRate: Float,
    val defaultHintOpen: Boolean,
) {
    GUIDED(
        label = "Guided",
        description = "Furigana ON, 0.75x audio, ? Hint open by default (caps SM-2 at q <= 3).",
        defaultFurigana = true,
        defaultSpeechRate = 0.75f,
        defaultHintOpen = true,
    ),
    INTERMEDIATE(
        label = "Intermediate",
        description = "Furigana ON, 1.0x audio, ? Hint closed until tapped.",
        defaultFurigana = true,
        defaultSpeechRate = 1.0f,
        defaultHintOpen = false,
    ),
    IMMERSION(
        label = "Immersion",
        description = "Furigana OFF by default, 1.0x audio, ? Hint closed.",
        defaultFurigana = false,
        defaultSpeechRate = 1.0f,
        defaultHintOpen = false,
    ),
}

val LocalSupportTier = compositionLocalOf { SupportTier.GUIDED }

/**
 * Lightweight SharedPreferences-backed store for [SupportTier] so the
 * preference persists across app restarts and updates [LocalSupportTier] live.
 *
 * UI-N5-05: cold-start default is GUIDED so N5 Day-1 players land on furigana
 * + open hints; Immersion/Intermediate stay opt-down from Library → Reading
 * Support. Players who already picked a tier keep their persisted choice.
 */
object SupportTierStore {
    private const val PREFS_NAME = "daily_babel_ui_prefs"
    private const val KEY_SUPPORT_TIER = "support_tier"

    private val _tier = MutableStateFlow(SupportTier.GUIDED)
    val tier: StateFlow<SupportTier> = _tier.asStateFlow()

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SUPPORT_TIER, null)
        val resolved = SupportTier.entries.firstOrNull { it.name == saved } ?: SupportTier.GUIDED
        _tier.value = resolved
    }

    fun setTier(context: Context, tier: SupportTier) {
        _tier.value = tier
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUPPORT_TIER, tier.name)
            .apply()
    }
}

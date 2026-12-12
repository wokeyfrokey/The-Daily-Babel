package com.dailybabel.shared.config

/**
 * Centralised feature flags (spec 09 §5.2).
 *
 * Unfinished or post-MVP work is wrapped here so a half-built feature can never
 * break the playable N5 MVP. Values are compile-time constants: flipping a flag
 * is a deliberate one-line release decision, not runtime configuration.
 */
object FeatureFlags {
    /** N3–N1 newspaper tiers stay dark until the N5 vertical slice ships. */
    const val ENABLE_N3_TO_N1_TIERS: Boolean = false

    /** Reference Linker (anaphora) is an N3+ minigame. */
    const val ENABLE_ANAPHORA_MINIGAME: Boolean = false

    /** Radio-broadcast audio block (post-MVP). */
    const val ENABLE_RADIO_AUDIO_BLOCK: Boolean = false

    /** Silent telemetry CSV export for pilot QA (spec 03 §4). */
    const val ENABLE_TELEMETRY_CSV_EXPORT: Boolean = true

    /** Placement / benchmark skip tests unlock a tier early (spec 03 §3). */
    const val ENABLE_BENCHMARK_SKIP_TEST: Boolean = true

    /** Offline TTS replay buttons. Safe to disable on silent devices. */
    const val ENABLE_SPEECH_SYNTHESIS: Boolean = true
}

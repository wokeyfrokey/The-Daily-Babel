package com.dailybabel.shared.platform

/**
 * Offline text-to-speech contract (spec 02 §4, spec 09 §3).
 *
 * Implementations are injected via Koin so the engine can be swapped without
 * touching UI code (Android `TextToSpeech` now; `AVSpeechSynthesizer` on iOS and
 * the Web Speech API later). The interface carries no platform imports.
 */
interface SpeechEngine {
    fun isJapaneseAvailable(): Boolean

    fun speak(text: String, speechRate: Float = 1.0f)

    fun stop()
}

/**
 * Platform factory for [SpeechEngine] (mirrors [DatabaseDriverFactory]).
 *
 * TODO(M6): generalize [SpeechEngine] to a `languageCode` parameter once the
 * German/Italian/French/Chinese packs are activated.
 */
expect class SpeechEngineFactory {
    fun create(): SpeechEngine
}

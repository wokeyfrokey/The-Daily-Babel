package com.dailybabel.shared.platform

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Android TTS actual (spec 02 §4, spec 03 §4).
 *
 * Offline `TextToSpeech` with `Locale.JAPANESE`: no bundled audio, so the APK
 * stays inside the 35–55 MB budget. Voice-pack installation prompting and the
 * persisted "Continue Without Audio" opt-out are handled by the UI layer via
 * [isJapaneseAvailable]; this class only owns the engine lifecycle.
 */
internal class AndroidSpeechEngine(private val context: Context) : SpeechEngine {

    private var initialized: Boolean = false
    private var initialisationFailed: Boolean = false
    private var engine: TextToSpeech? = null

    private val textToSpeech: TextToSpeech = TextToSpeech(context) { status ->
        initialized = status == TextToSpeech.SUCCESS
        initialisationFailed = status != TextToSpeech.SUCCESS
        if (initialized) {
            engine?.language = Locale.JAPANESE
        }
    }.also { engine = it }

    override fun isJapaneseAvailable(): Boolean {
        if (!initialized) {
            // Before init completes (or after a failed init) the language pack
            // cannot be queried reliably; report unavailable instead of throwing.
            return false
        }
        return runCatching {
            textToSpeech.isLanguageAvailable(Locale.JAPANESE) >= TextToSpeech.LANG_AVAILABLE
        }.getOrDefault(false)
    }

    override fun speak(text: String, speechRate: Float) {
        if (text.isBlank() || initialisationFailed) return
        runCatching {
            textToSpeech.apply {
                language = Locale.JAPANESE
                setSpeechRate(speechRate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE))
                speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
            }
        }
    }

    override fun stop() {
        runCatching { textToSpeech.stop() }
    }

    /** Release the native engine; called by the platform lifecycle owner. */
    fun shutdown() {
        runCatching { textToSpeech.shutdown() }
        initialized = false
    }

    private companion object {
        const val UTTERANCE_ID = "daily-babel-utterance"
        const val MIN_SPEECH_RATE = 0.5f
        const val MAX_SPEECH_RATE = 2.0f
    }
}

actual class SpeechEngineFactory(private val context: Context) {
    actual fun create(): SpeechEngine = AndroidSpeechEngine(context)
}

package com.dailybabel.shared.platform

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Android TTS actual (spec 02 §4, spec 03 §4).
 *
 * Milestone 0 stub: 0 MB APK bloat, no bundled audio. The Day-1 voice-pack
 * check, non-blocking install prompt, and persisted "Continue Without Audio"
 * opt-out are wired in Milestone 5.
 */
internal class AndroidSpeechEngine(private val context: Context) : SpeechEngine {

    private val textToSpeech: TextToSpeech by lazy {
        // TODO(M5): handle TextToSpeech engine init failure and voice-data intent.
        TextToSpeech(context) { /* init status handled in Milestone 5 */ }
    }

    override fun isJapaneseAvailable(): Boolean =
        textToSpeech.isLanguageAvailable(Locale.JAPANESE) >= TextToSpeech.LANG_AVAILABLE

    override fun speak(text: String, speechRate: Float) {
        textToSpeech.apply {
            language = Locale.JAPANESE
            setSpeechRate(speechRate)
            speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
        }
    }

    override fun stop() {
        textToSpeech.stop()
    }

    // TODO(M5): release the engine on lifecycle teardown.
    private companion object {
        const val UTTERANCE_ID = "daily-babel-utterance"
    }
}

actual class SpeechEngineFactory(private val context: Context) {
    actual fun create(): SpeechEngine = AndroidSpeechEngine(context)
}

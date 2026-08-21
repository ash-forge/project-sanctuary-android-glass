package xyz.sanctuary.app

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class TextToSpeechHelper(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var isReady = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US

            // Select highest quality neural/natural female voice available
            val voices = tts?.voices
            if (!voices.isNullOrEmpty()) {
                val bestVoice = voices.firstOrNull { v ->
                    v.locale == Locale.US && (
                        v.name.lowercase().contains("neural") ||
                        v.name.lowercase().contains("natural") ||
                        v.name.lowercase().contains("female") ||
                        v.name.lowercase().contains("sfn") ||
                        v.name.lowercase().contains("local")
                    )
                } ?: voices.firstOrNull { it.locale == Locale.US }

                if (bestVoice != null) {
                    tts?.voice = bestVoice
                }
            }

            tts?.setPitch(1.05f)
            tts?.setSpeechRate(0.98f)
            isReady = true
        }
    }

    fun speak(text: String) {
        if (isReady && tts != null) {
            val cleanText = text.replace(Regex("\\*.*?\\*"), "").replace("<pause>", "").trim()
            if (cleanText.isNotBlank()) {
                tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "sanctuary_tts_id")
            }
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {}
    }

    fun isSpeaking(): Boolean {
        return try {
            tts?.isSpeaking == true
        } catch (_: Exception) { false }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {}
    }
}

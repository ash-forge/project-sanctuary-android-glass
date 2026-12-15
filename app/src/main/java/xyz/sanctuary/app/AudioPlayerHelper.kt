package xyz.sanctuary.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AudioPlayerHelper(private val context: Context, private val fallbackTts: TextToSpeechHelper) {
    private var mediaPlayer: MediaPlayer? = null
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun isPlaying(): Boolean {
        return try {
            mediaPlayer?.isPlaying == true || fallbackTts.isSpeaking()
        } catch (_: Exception) {
            false
        }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
        }
        fallbackTts.stop()
    }

    suspend fun playNeuralVoice(
        text: String,
        cardId: String = "default_card",
        voiceModel: String? = null,
        onStarted: () -> Unit = {},
        onCompleted: () -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        stop()
        val clean = text
            .replace(Regex("\\*[^*]*\\*"), "")
            .replace(Regex("\\([^)]*\\)"), "")
            .replace("<pause>", "")
            .trim()
        if (clean.isBlank()) return@withContext

        try {
            val json = JSONObject().apply {
                put("text", clean)
                put("cardId", cardId)
                if (!voiceModel.isNullOrBlank()) put("voice", voiceModel)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val baseUrl = SanctuaryNetwork.serverBaseUrl.trimEnd('/')
            val request = Request.Builder().url("$baseUrl/api/voice/tts").post(body).build()

            client.newCall(request).execute().use { resp ->
                if (resp.code == 423) {
                    SanctuaryNetwork.notifyVaultLocked()
                    return@withContext
                }
                if (resp.isSuccessful) {
                    val respJson = JSONObject(resp.body?.string() ?: "")
                    val rawAudioUrl = respJson.optString("audioUrl", "")
                    if (rawAudioUrl.isNotBlank()) {
                        val fullAudioUrl = if (rawAudioUrl.startsWith("http://") || rawAudioUrl.startsWith("https://")) {
                            rawAudioUrl
                        } else {
                            "$baseUrl/${rawAudioUrl.trimStart('/')}"
                        }

                        withContext(Dispatchers.Main) {
                            try {
                                mediaPlayer = MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                            .build()
                                    )
                                    setDataSource(fullAudioUrl)
                                    prepareAsync()
                                    setOnPreparedListener { mp ->
                                        mp.start()
                                        onStarted()
                                    }
                                    setOnCompletionListener {
                                        stop()
                                        onCompleted()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        stop()
                                        fallbackTts.speak(clean)
                                        true
                                    }
                                }
                            } catch (_: Exception) {
                                fallbackTts.speak(clean)
                            }
                        }
                        return@withContext
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to local Android offline TTS
        }

        withContext(Dispatchers.Main) {
            fallbackTts.speak(clean)
        }
    }

    fun shutdown() {
        stop()
        fallbackTts.shutdown()
    }
}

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
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun isPlaying(): Boolean {
        return try {
            mediaPlayer?.isPlaying == true || fallbackTts.isSpeaking()
        } catch (_: Exception) { false }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {}
        fallbackTts.stop()
    }

    suspend fun playNeuralVoice(text: String, cardId: String = "default_card", onStarted: () -> Unit = {}, onCompleted: () -> Unit = {}) = withContext(Dispatchers.IO) {
        stop()

        try {
            val json = JSONObject().apply {
                put("text", text)
                put("cardId", cardId)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val baseUrl = SanctuaryNetwork.serverBaseUrl.trimEnd('/')
            val request = Request.Builder().url("$baseUrl/api/voice/tts").post(body).build()

            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val respJson = JSONObject(resp.body?.string() ?: "")
                    val rawAudioUrl = respJson.optString("audioUrl", "")
                    if (rawAudioUrl.isNotBlank()) {
                        val fullAudioUrl = if (rawAudioUrl.startsWith("http")) rawAudioUrl else "$baseUrl/$rawAudioUrl".replace("//", "/").replace("http:/", "http://")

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
                                        fallbackTts.speak(text)
                                        true
                                    }
                                }
                            } catch (_: Exception) {
                                fallbackTts.speak(text)
                            }
                        }
                        return@withContext
                    }
                }
            }
        } catch (e: Exception) {
            // Fallback to local TTS if server request failed
            withContext(Dispatchers.Main) {
                fallbackTts.speak(text)
            }
        }
    }

    fun shutdown() {
        stop()
        fallbackTts.shutdown()
    }
}

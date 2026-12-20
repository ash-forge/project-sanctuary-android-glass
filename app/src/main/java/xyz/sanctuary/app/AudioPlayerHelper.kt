package xyz.sanctuary.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Sovereign neural voice player with prefetched 240-char sentence chunking, 180s CPU-safe
 * read timeout, live playback state, and automatic Stop/Switch toggle so long replies play
 * through haven-voice / Kokoro instead of timing out to robotic Android TTS.
 */
class AudioPlayerHelper(
    private val context: Context,
    private val fallbackTts: TextToSpeechHelper
) {
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private val generation = AtomicLong(0L)

    // 180s read timeout matches sanctuary-server so CPU neural voices never prematurely time out
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    fun isPlaying(): Boolean {
        val st = _playbackState.value
        if (st.isLoading || st.isPlaying) return true
        return try {
            mediaPlayer?.isPlaying == true || fallbackTts.isSpeaking()
        } catch (_: Exception) {
            false
        }
    }

    fun isActiveFor(key: String): Boolean {
        val st = _playbackState.value
        return (st.isLoading || st.isPlaying) && st.activeKey == key
    }

    fun stop() {
        generation.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        releaseMediaPlayer()
        fallbackTts.stop()
        _playbackState.value = VoicePlaybackState()
    }

    private fun releaseMediaPlayer() {
        val mp = mediaPlayer
        mediaPlayer = null
        try {
            mp?.setOnPreparedListener(null)
            mp?.setOnCompletionListener(null)
            mp?.setOnErrorListener(null)
            if (mp?.isPlaying == true) mp.stop()
            mp?.reset()
            mp?.release()
        } catch (_: Exception) {
        }
    }

    fun toggleNeuralVoice(
        messageKey: String,
        text: String,
        cardId: String = "default_card",
        voiceModel: String? = null
    ) {
        if (isActiveFor(messageKey)) {
            stop()
        } else {
            playNeuralVoiceAsync(text, cardId, voiceModel, messageKey)
        }
    }

    fun playNeuralVoiceAsync(
        text: String,
        cardId: String = "default_card",
        voiceModel: String? = null,
        messageKey: String = "auto_${System.currentTimeMillis()}"
    ) {
        stop()
        val myGen = generation.incrementAndGet()
        val clean = sanitizeForSpeech(text)
        if (clean.isBlank()) return

        val chunks = chunkTextForNeuralTts(clean, maxChars = 240)
        if (chunks.isEmpty()) return

        _playbackState.value = VoicePlaybackState(
            isLoading = true,
            isPlaying = false,
            activeKey = messageKey,
            chunkIndex = 0,
            totalChunks = chunks.size
        )

        activeJob = playerScope.launch {
            try {
                // Prefetch chunk 0 immediately; while chunk i plays, prefetch chunk i+1
                var nextDeferred = async { synthesizeChunkUrl(chunks[0], cardId, voiceModel) }

                for (i in chunks.indices) {
                    if (generation.get() != myGen) return@launch
                    val synth = nextDeferred.await()

                    // Start prefetching next chunk right away so transitions are seamless
                    if (i + 1 < chunks.size && generation.get() == myGen) {
                        val nextText = chunks[i + 1]
                        nextDeferred = async { synthesizeChunkUrl(nextText, cardId, voiceModel) }
                    }

                    if (generation.get() != myGen) return@launch

                    if (synth.vaultLocked) {
                        stop()
                        return@launch
                    }

                    if (synth.audioUrl == null) {
                        // Only fall back to local Android TTS if the first chunk itself couldn't reach server
                        if (i == 0) {
                            withContext(Dispatchers.Main) {
                                if (generation.get() == myGen) {
                                    _playbackState.value = VoicePlaybackState(
                                        isLoading = false,
                                        isPlaying = true,
                                        activeKey = messageKey,
                                        chunkIndex = 0,
                                        totalChunks = 1,
                                        engine = "android-fallback"
                                    )
                                    fallbackTts.speak(clean)
                                }
                            }
                        }
                        return@launch
                    }

                    _playbackState.value = VoicePlaybackState(
                        isLoading = false,
                        isPlaying = true,
                        activeKey = messageKey,
                        chunkIndex = i,
                        totalChunks = chunks.size,
                        engine = synth.engine
                    )

                    val playedOk = playAudioUrlSuspending(synth.audioUrl, myGen)
                    if (!playedOk && generation.get() == myGen && i == 0) {
                        withContext(Dispatchers.Main) {
                            if (generation.get() == myGen) fallbackTts.speak(clean)
                        }
                        return@launch
                    }
                }
            } finally {
                if (generation.get() == myGen) {
                    releaseMediaPlayer()
                    _playbackState.value = VoicePlaybackState()
                }
            }
        }
    }

    private data class SynthResult(
        val audioUrl: String? = null,
        val engine: String = "",
        val vaultLocked: Boolean = false
    )

    private fun synthesizeChunkUrl(chunk: String, cardId: String, voiceModel: String?): SynthResult {
        return try {
            val json = JSONObject().apply {
                put("text", chunk)
                put("cardId", cardId)
                if (!voiceModel.isNullOrBlank()) put("voice", voiceModel)
            }
            val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val baseUrl = SanctuaryNetwork.serverBaseUrl.trimEnd('/')
            val request = Request.Builder().url("$baseUrl/api/voice/tts").post(body).build()

            client.newCall(request).execute().use { resp ->
                if (resp.code == 423) {
                    SanctuaryNetwork.notifyVaultLocked()
                    return SynthResult(vaultLocked = true)
                }
                if (!resp.isSuccessful) return SynthResult()
                val respJson = JSONObject(resp.body?.string() ?: "{}")
                val rawAudioUrl = respJson.optString("audioUrl", "")
                val engine = respJson.optString("engine", "neural")
                if (rawAudioUrl.isBlank()) return SynthResult()
                val fullAudioUrl = if (rawAudioUrl.startsWith("http://") || rawAudioUrl.startsWith("https://")) {
                    rawAudioUrl
                } else {
                    "$baseUrl/${rawAudioUrl.trimStart('/')}"
                }
                SynthResult(audioUrl = fullAudioUrl, engine = engine)
            }
        } catch (_: Exception) {
            SynthResult()
        }
    }

    private suspend fun playAudioUrlSuspending(fullAudioUrl: String, expectedGen: Long): Boolean =
        withContext(Dispatchers.Main) {
            if (generation.get() != expectedGen) return@withContext false
            suspendCancellableCoroutine { cont ->
                releaseMediaPlayer()
                try {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        setDataSource(fullAudioUrl)
                        setOnPreparedListener { prepared ->
                            if (generation.get() != expectedGen) {
                                releaseMediaPlayer()
                                if (cont.isActive) cont.resume(false)
                            } else {
                                prepared.start()
                            }
                        }
                        setOnCompletionListener {
                            releaseMediaPlayer()
                            if (cont.isActive) cont.resume(true)
                        }
                        setOnErrorListener { _, _, _ ->
                            releaseMediaPlayer()
                            if (cont.isActive) cont.resume(false)
                            true
                        }
                        prepareAsync()
                    }
                    mediaPlayer = mp
                    cont.invokeOnCancellation {
                        releaseMediaPlayer()
                    }
                } catch (_: Exception) {
                    releaseMediaPlayer()
                    if (cont.isActive) cont.resume(false)
                }
            }
        }

    fun shutdown() {
        stop()
        playerScope.cancel()
        fallbackTts.shutdown()
    }

    companion object {
        fun sanitizeForSpeech(raw: String): String {
            val stripped = raw
                .replace(Regex("\\[SCENE:[^\\]]*\\]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[OUTFIT:[^\\]]*\\]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[SELFIE[^\\]]*\\]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\*[^*]*\\*"), " ")
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace("<pause>", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return stripped.ifBlank {
                raw.replace(Regex("[*_`#]"), " ").replace(Regex("\\s+"), " ").trim()
            }
        }

        fun chunkTextForNeuralTts(text: String, maxChars: Int = 240): List<String> {
            val cleaned = text.trim()
            if (cleaned.isEmpty()) return emptyList()
            if (cleaned.length <= maxChars) return listOf(cleaned)

            val sentences = cleaned.split(Regex("(?<=[.!?…])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val chunks = mutableListOf<String>()
            val current = StringBuilder()

            fun flushCurrent() {
                val s = current.toString().trim()
                if (s.isNotEmpty()) chunks.add(s)
                current.clear()
            }

            for (sentence in sentences) {
                if (sentence.length > maxChars) {
                    flushCurrent()
                    // Split very long run-on sentence on commas or spaces
                    val words = sentence.split(Regex("\\s+"))
                    for (word in words) {
                        if (current.isNotEmpty() && current.length + 1 + word.length > maxChars) {
                            flushCurrent()
                        }
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(word)
                    }
                    flushCurrent()
                } else if (current.isNotEmpty() && current.length + 1 + sentence.length > maxChars) {
                    flushCurrent()
                    current.append(sentence)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
            flushCurrent()
            return chunks
        }
    }
}

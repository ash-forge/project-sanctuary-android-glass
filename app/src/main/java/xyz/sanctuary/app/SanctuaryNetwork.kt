package xyz.sanctuary.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SanctuaryNetwork {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    @Volatile
    var serverBaseUrl: String = "http://10.0.2.2:5200"

    @Volatile
    var onVaultLockedCallback: (() -> Unit)? = null

    fun notifyVaultLocked() {
        onVaultLockedCallback?.invoke()
    }

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return "http://10.0.2.2:5200"
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun resolveUrl(rawPath: String?): String? {
        if (rawPath.isNullOrBlank() || rawPath == "null" || rawPath == "undefined" || rawPath.endsWith("/null") || rawPath.endsWith("/undefined")) {
            return null
        }
        return if (rawPath.startsWith("http://") || rawPath.startsWith("https://")) {
            rawPath
        } else {
            "${serverBaseUrl.trimEnd('/')}/${rawPath.trimStart('/')}"
        }
    }

    private fun checkLocked(code: Int): Boolean {
        if (code == 423) {
            notifyVaultLocked()
            return true
        }
        return false
    }

    suspend fun autoDetectNetworkInfo(savedUrl: String? = null): String? = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<String>()
        if (!savedUrl.isNullOrBlank()) {
            candidates.add(normalizeBaseUrl(savedUrl))
        }
        candidates.addAll(listOf("http://10.0.2.2:5200", "http://127.0.0.1:5200", "http://192.168.1.100:5200"))
        for (cand in candidates.distinct()) {
            try {
                val req = Request.Builder().url("$cand/api/health").build()
                probeClient.newCall(req).execute().use {
                    if (it.isSuccessful) return@withContext cand
                }
            } catch (_: Exception) {
            }
        }
        null
    }

    suspend fun fetchHealth(): ServerHealthMobile = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/health").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ServerHealthMobile(online = false)
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val llm = obj.optJSONObject("llm")
                val diff = obj.optJSONObject("diffusion")
                val voice = obj.optJSONObject("voice")
                val hmb = obj.optJSONObject("hmb")
                val vault = obj.optJSONObject("vault")
                val locked = vault?.optBoolean("isLocked", false) ?: false
                if (locked) notifyVaultLocked()

                ServerHealthMobile(
                    online = true,
                    version = obj.optString("version", "2.0.0"),
                    llmHealthy = llm?.optBoolean("healthy", false) ?: false,
                    llmInstalled = llm?.optBoolean("installed", false) ?: false,
                    llmCanStart = llm?.optBoolean("canStart", false) ?: false,
                    llmManaged = llm?.optBoolean("managed", false) ?: false,
                    llmEngine = llm?.optString("engine", "Standby") ?: "Standby",
                    llmModel = llm?.optString("activeModel", "") ?: "",
                    llmHardwareBackend = llm?.optString("hardwareBackend", "") ?: "",
                    llmSupportsHotSwap = llm?.optBoolean("supportsHotSwap", false) ?: false,
                    diffusionAvailable = diff?.optBoolean("available", false) ?: false,
                    diffusionInstalled = diff?.optBoolean("installed", false) ?: false,
                    diffusionCanStart = diff?.optBoolean("canStart", false) ?: false,
                    diffusionManaged = diff?.optBoolean("managed", false) ?: false,
                    diffusionEngine = diff?.optString("engine", "Standby") ?: "Standby",
                    voiceEngine = voice?.optString("engine", "offline") ?: "offline",
                    voiceIsNeural = voice?.optBoolean("isNeural", false) ?: false,
                    voiceInstalled = voice?.optBoolean("installed", false) ?: false,
                    voiceCanStart = voice?.optBoolean("canStart", false) ?: false,
                    voiceManaged = voice?.optBoolean("managed", false) ?: false,
                    hmbFormat = hmb?.optString("format", "HAVENMEM-64bit-v2") ?: "HAVENMEM-64bit-v2",
                    hmbRecords = hmb?.optInt("totalRecords", 0) ?: 0,
                    hmbCognitiveAnchors = hmb?.optInt("cognitiveAnchors", 0) ?: 0,
                    hmbBytes = hmb?.optLong("binaryBytes", 0L) ?: 0L,
                    vaultHasPin = vault?.optBoolean("hasPin", false) ?: false,
                    vaultIsLocked = locked
                )
            }
        } catch (_: Exception) {
            ServerHealthMobile(online = false)
        }
    }

    // ── Privacy Vault PIN Lock (PBKDF2-SHA256) ────────────────────────────
    suspend fun fetchVaultStatus(): VaultStatusMobile = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/vault/status").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext VaultStatusMobile()
                val obj = JSONObject(resp.body?.string() ?: "{}")
                VaultStatusMobile(
                    hasPin = obj.optBoolean("hasPin", false),
                    isLocked = obj.optBoolean("isLocked", false)
                )
            }
        } catch (_: Exception) {
            VaultStatusMobile()
        }
    }

    suspend fun unlockVault(pin: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("pin", pin).toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/vault/unlock").post(body).build()
            client.newCall(req).execute().use { resp ->
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val ok = resp.isSuccessful && obj.optBoolean("ok", false)
                Pair(ok, obj.optString("error", if (ok) "Unlocked" else "Incorrect PIN"))
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    suspend fun lockVault(pin: String? = null): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply { if (!pin.isNullOrBlank()) put("pin", pin) }
            val body = payload.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/vault/lock").post(body).build()
            client.newCall(req).execute().use { resp ->
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val ok = resp.isSuccessful && obj.optBoolean("ok", false)
                Pair(ok, obj.optString("error", if (ok) "Vault locked" else "Could not lock vault"))
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    suspend fun setVaultPin(newPin: String, currentPin: String? = null): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("pin", newPin)
                if (!currentPin.isNullOrBlank()) put("currentPin", currentPin)
            }
            val body = payload.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/vault/set-pin").post(body).build()
            client.newCall(req).execute().use { resp ->
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val ok = resp.isSuccessful && obj.optBoolean("ok", false)
                Pair(ok, obj.optString("error", if (ok) "PIN saved" else "Failed to set PIN"))
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    // ── On-Demand Local Sovereign Engine Control & Installed LoRAs ────────
    suspend fun startLocalEngine(engine: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/engines/$engine/start")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair(false, "Vault locked")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val ok = resp.isSuccessful && obj.optBoolean("ok", false)
                val msg = obj.optString("message", obj.optString("error", if (ok) "Started $engine" else "Failed (${resp.code})"))
                Pair(ok, msg)
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    suspend fun stopLocalEngine(engine: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/engines/$engine/stop")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair(false, "Vault locked")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val ok = resp.isSuccessful && obj.optBoolean("ok", false)
                val msg = obj.optString("message", obj.optString("error", if (ok) "Stopped $engine" else "Failed (${resp.code})"))
                Pair(ok, msg)
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    suspend fun fetchLoras(): List<LoraInfoMobile> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/loras").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(resp.body?.string() ?: "[]")
                val out = mutableListOf<LoraInfoMobile>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val fn = o.optString("fileName", "")
                    if (fn.isNotBlank()) {
                        out.add(
                            LoraInfoMobile(
                                name = o.optString("name", fn),
                                fileName = fn,
                                baseModel = o.optString("baseModel", "SD 1.5"),
                                compatible = o.optBoolean("compatible", true),
                                defaultWeight = o.optDouble("defaultWeight", 0.8).toFloat(),
                                suggestedTriggerWords = o.optString("suggestedTriggerWords", ""),
                                source = o.optString("source", "Sanctuary")
                            )
                        )
                    }
                }
                out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ── Companion Cards ───────────────────────────────────────────────────
    private fun parseCard(obj: JSONObject): CharacterCardMobile {
        val altArr = obj.optJSONArray("alternateGreetings")
        val altList = mutableListOf<String>()
        if (altArr != null) {
            for (i in 0 until altArr.length()) {
                val g = altArr.optString(i, "")
                if (g.isNotBlank()) altList.add(g)
            }
        }
        return CharacterCardMobile(
            id = obj.optString("id", "default_card"),
            name = obj.optString("name", "Riley Jensen"),
            tagline = obj.optString("tagline", "Sovereign Companion"),
            firstMsg = obj.optString("firstMsg", obj.optString("first_msg", "")),
            alternateGreetings = altList,
            description = obj.optString("description", ""),
            personality = obj.optString("personality", ""),
            scenario = obj.optString("scenario", ""),
            systemPrompt = obj.optString("systemPrompt", ""),
            mesExample = obj.optString("mesExample", ""),
            postHistoryInstructions = obj.optString("postHistoryInstructions", ""),
            visualAnchor = obj.optString("visualAnchor", ""),
            avatarPath = obj.optString("avatarPath", ""),
            voiceModel = obj.optString("voiceModel", "af_heart").ifBlank { "af_heart" },
            loraModel = obj.optString("loraModel", "").takeIf { it.isNotBlank() && it != "null" },
            loraWeight = obj.optDouble("loraWeight", 0.8).toFloat(),
            loraTriggers = obj.optString("loraTriggers", "").takeIf { it.isNotBlank() && it != "null" },
            secondaryLoraModel = obj.optString("secondaryLoraModel", "").takeIf { it.isNotBlank() && it != "null" },
            secondaryLoraWeight = obj.optDouble("secondaryLoraWeight", 0.6).toFloat(),
            autoMatchLoras = obj.optBoolean("autoMatchLoras", true),
            lastChatAt = obj.optString("lastChatAt", "").takeIf { it.isNotBlank() && it != "null" },
            userMessageCount = obj.optInt("userMessageCount", 0)
        )
    }

    suspend fun fetchCards(): List<CharacterCardMobile> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/cards").get().build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<CharacterCardMobile>()
                    for (i in 0 until array.length()) {
                        list.add(parseCard(array.getJSONObject(i)))
                    }
                    if (list.isNotEmpty()) {
                        // Float active chats to top sorted by most recent activity while keeping roster order for the rest
                        val (active, rest) = list.partition { it.hasActiveChat }
                        active.sortedByDescending { it.lastChatAt ?: "" } + rest
                    } else CharacterCardMobile.defaultCards()
                } else CharacterCardMobile.defaultCards()
            }
        } catch (_: Exception) {
            CharacterCardMobile.defaultCards()
        }
    }

    suspend fun saveCard(card: CharacterCardMobile): Boolean = withContext(Dispatchers.IO) {
        try {
            val altArray = JSONArray().apply {
                card.alternateGreetings.forEach { put(it) }
            }
            val obj = JSONObject().apply {
                put("id", card.id)
                put("name", card.name)
                put("tagline", card.tagline)
                put("description", card.description)
                put("personality", card.personality)
                put("scenario", card.scenario)
                put("firstMsg", card.firstMsg)
                put("alternateGreetings", altArray)
                put("systemPrompt", card.systemPrompt)
                put("mesExample", card.mesExample)
                put("postHistoryInstructions", card.postHistoryInstructions)
                put("visualAnchor", card.visualAnchor)
                put("avatarPath", card.avatarPath)
                put("voiceModel", card.voiceModel)
                put("loraModel", card.loraModel ?: JSONObject.NULL)
                put("loraWeight", card.loraWeight.toDouble())
                put("loraTriggers", card.loraTriggers ?: JSONObject.NULL)
                put("secondaryLoraModel", card.secondaryLoraModel ?: JSONObject.NULL)
                put("secondaryLoraWeight", card.secondaryLoraWeight.toDouble())
                put("autoMatchLoras", card.autoMatchLoras)
            }
            val body = obj.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/cards").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun generateFantasy(
        concept: String,
        rpMode: String = "FantasyRpg",
        generatePortrait: Boolean = true
    ): Triple<CharacterCardMobile?, Int, String?> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("concept", concept)
                put("rpMode", rpMode)
                put("generatePortrait", generatePortrait)
            }
            val body = payload.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/cards/generate-fantasy").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Triple(null, 0, "Vault locked")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                if (resp.isSuccessful && obj.optBoolean("ok", false) && obj.has("card")) {
                    val loreCount = obj.optJSONArray("lorebooks")?.length() ?: 0
                    Triple(parseCard(obj.getJSONObject("card")), loreCount, null)
                } else {
                    Triple(null, 0, obj.optString("error", "Generation failed (${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Triple(null, 0, e.localizedMessage ?: "Network error")
        }
    }

    // ── Chat History, Real-Time SSE Streaming, Swipes, Threads, Forks & Async Scenes ──
    private fun parseSwipes(obj: JSONObject, fallbackContent: String): Pair<List<String>, Int> {
        val arr = obj.optJSONArray("swipes")
        val list = mutableListOf<String>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) list.add(s)
            }
        }
        if (list.isEmpty() && fallbackContent.isNotBlank()) list.add(fallbackContent)
        val idx = obj.optInt("activeSwipeIndex", 0).coerceIn(0, (list.size - 1).coerceAtLeast(0))
        return Pair(list, idx)
    }

    suspend fun fetchChatHistory(convId: String = "session_default_card"): List<ChatMessageItem> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(convId, "UTF-8")
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/history/$encoded").get().build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<ChatMessageItem>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val msgId = if (obj.has("id") && !obj.isNull("id")) obj.optInt("id", -1).takeIf { it > 0 } else null
                        val role = obj.optString("role", "user")
                        val content = obj.optString("content", "")
                        val imgUrl = resolveUrl(obj.optString("imageUrl", ""))
                        val (swipes, activeIdx) = parseSwipes(obj, content)
                        list.add(ChatMessageItem(id = msgId, role = role, content = content, imageUrl = imgUrl, swipes = swipes, activeSwipeIndex = activeIdx))
                    }
                    list
                } else emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchInflight(convId: String): InflightTurnMobile? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(convId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/inflight/$encoded").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string() ?: "{}")
                InflightTurnMobile(
                    active = obj.optBoolean("active", false),
                    conversationId = obj.optString("conversationId", convId),
                    cardId = obj.optString("cardId", ""),
                    cardName = obj.optString("cardName", ""),
                    partialReply = obj.optString("partialReply", ""),
                    messageId = obj.optInt("messageId", -1).takeIf { it > 0 },
                    renderJobId = obj.optString("renderJobId", "").takeIf { it.isNotBlank() && it != "null" },
                    error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun streamMessage(
        message: String,
        cardId: String,
        conversationId: String = "session_$cardId",
        messageUuid: String? = null,
        directorNote: String? = null,
        writingStyle: String? = null,
        onToken: (String) -> Unit
    ): StreamTurnResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("conversationId", conversationId)
            put("cardId", cardId)
            put("message", message)
            if (!messageUuid.isNullOrBlank()) put("messageUuid", messageUuid)
            if (!directorNote.isNullOrBlank()) put("directorNote", directorNote.trim())
            if (!writingStyle.isNullOrBlank()) put("writingStyle", writingStyle.trim())
        }.toString()

        // Try live SSE streaming first
        var sawStreamOpen = false
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/chat/stream")
                .header("Accept", "text/event-stream")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) {
                    return@withContext StreamTurnResult(null, "Privacy Vault is locked. Unlock with your PIN to continue.", null)
                }
                if (resp.isSuccessful && resp.body != null) {
                    sawStreamOpen = true
                    val reader = BufferedReader(InputStreamReader(resp.body!!.byteStream(), Charsets.UTF_8))
                    val full = StringBuilder()
                    var sawDone = false
                    var finalReply: String? = null
                    var finalSelfie: String? = null
                    var finalRenderJobId: String? = null
                    var finalId: Int? = null
                    var finalSwipes: List<String> = emptyList()
                    var finalIdx = 0

                    while (true) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val rawJson = line.removePrefix("data:").trim()
                        if (rawJson.isEmpty() || rawJson == "[DONE]") continue
                        try {
                            val evt = JSONObject(rawJson)
                            when (evt.optString("type", "")) {
                                "token" -> {
                                    val tok = evt.optString("token", "")
                                    if (tok.isNotEmpty()) {
                                        full.append(tok)
                                        onToken(full.toString())
                                    }
                                }
                                "done" -> {
                                    sawDone = true
                                    finalReply = evt.optString("reply", "").ifBlank { null }
                                    finalSelfie = resolveUrl(evt.optString("selfieUrl", ""))
                                    finalRenderJobId = evt.optString("renderJobId", "").takeIf { it.isNotBlank() && it != "null" }
                                    finalId = evt.optInt("messageId", -1).takeIf { it > 0 }
                                    val parsed = parseSwipes(evt, finalReply ?: full.toString())
                                    finalSwipes = parsed.first
                                    finalIdx = parsed.second
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }

                    if (!sawDone) {
                        // Connection ended mid-stream before "done": server is still finishing the turn!
                        return@withContext StreamTurnResult(
                            messageId = finalId,
                            reply = full.toString(),
                            selfieUrl = finalSelfie,
                            renderJobId = finalRenderJobId,
                            streamInterrupted = true
                        )
                    }

                    val text = finalReply ?: full.toString().ifBlank { "I'm right here with you." }
                    return@withContext StreamTurnResult(finalId, text, finalSelfie, finalRenderJobId, finalSwipes, finalIdx, streamInterrupted = false)
                }
            }
        } catch (_: Exception) {
            if (sawStreamOpen) {
                // Stream already reached the server and dropped (e.g., network handoff/backgrounding):
                // Do NOT resend duplicate POST; tell caller to recover via /api/chat/inflight + history!
                return@withContext StreamTurnResult(null, "", null, streamInterrupted = true)
            }
            // Fall back to classic /api/chat/send if /stream wasn't reachable at all
        }

        sendMessageBlocking(message, cardId, conversationId, messageUuid, directorNote, writingStyle)
    }

    private suspend fun sendMessageBlocking(
        message: String,
        cardId: String,
        conversationId: String,
        messageUuid: String?,
        directorNote: String?,
        writingStyle: String?
    ): StreamTurnResult = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("conversationId", conversationId)
                put("cardId", cardId)
                put("message", message)
                if (!messageUuid.isNullOrBlank()) put("messageUuid", messageUuid)
                if (!directorNote.isNullOrBlank()) put("directorNote", directorNote.trim())
                if (!writingStyle.isNullOrBlank()) put("writingStyle", writingStyle.trim())
            }
            val request = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/chat/send")
                .post(json.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext StreamTurnResult(null, "Privacy Vault is locked.", null)
                if (resp.isSuccessful) {
                    val respJson = JSONObject(resp.body?.string() ?: "{}")
                    val reply = respJson.optString("reply", "I'm right here with you.")
                    val selfieUrl = resolveUrl(respJson.optString("selfieUrl", ""))
                    val renderJobId = respJson.optString("renderJobId", "").takeIf { it.isNotBlank() && it != "null" }
                    val msgId = respJson.optInt("messageId", -1).takeIf { it > 0 }
                    val (swipes, idx) = parseSwipes(respJson, reply)
                    StreamTurnResult(msgId, reply, selfieUrl, renderJobId, swipes, idx)
                } else StreamTurnResult(null, "Server returned error ${resp.code}", null)
            }
        } catch (e: Exception) {
            StreamTurnResult(null, "Network error: ${e.localizedMessage ?: "Unable to connect"}", null, streamInterrupted = true)
        }
    }

    suspend fun pollRenderJob(jobId: String): AsyncRenderStatusMobile? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(jobId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/render/$encoded").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string() ?: "{}")
                AsyncRenderStatusMobile(
                    jobId = obj.optString("jobId", jobId),
                    status = obj.optString("status", "rendering"),
                    messageId = obj.optInt("messageId", -1).takeIf { it > 0 },
                    imageUrl = resolveUrl(obj.optString("imageUrl", "")),
                    error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun regenerateLastReply(
        cardId: String,
        conversationId: String = "session_$cardId",
        directorNote: String? = null,
        writingStyle: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("conversationId", conversationId)
                put("cardId", cardId)
                if (!directorNote.isNullOrBlank()) put("directorNote", directorNote.trim())
                if (!writingStyle.isNullOrBlank()) put("writingStyle", writingStyle.trim())
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/regenerate").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun selectSwipe(messageId: Int, index: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("messageId", messageId)
                put("index", index)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/swipe").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun continueNarration(
        cardId: String,
        conversationId: String = "session_$cardId",
        directorNote: String? = null,
        writingStyle: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("conversationId", conversationId)
                put("cardId", cardId)
                if (!directorNote.isNullOrBlank()) put("directorNote", directorNote.trim())
                if (!writingStyle.isNullOrBlank()) put("writingStyle", writingStyle.trim())
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/continue").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchThreads(cardId: String): List<ChatThreadMobile> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(cardId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/threads/$encoded").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext emptyList()
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val arr = obj.optJSONArray("threads") ?: return@withContext emptyList()
                val out = mutableListOf<ChatThreadMobile>()
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    out.add(
                        ChatThreadMobile(
                            id = t.optString("id", "session_$cardId"),
                            title = t.optString("title", "Main Story"),
                            isMain = t.optBoolean("isMain", false),
                            messageCount = t.optInt("messageCount", 0),
                            lastPreview = t.optString("lastPreview", "")
                        )
                    )
                }
                out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun createThread(cardId: String, title: String? = null): String? = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                if (!title.isNullOrBlank()) put("title", title.trim())
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/threads").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext null
                JSONObject(resp.body?.string() ?: "{}").optString("conversationId", "").ifBlank { null }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun forkThread(conversationId: String, cardId: String, messageId: Int, title: String? = null): String? = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("conversationId", conversationId)
                put("cardId", cardId)
                put("messageId", messageId)
                if (!title.isNullOrBlank()) put("title", title.trim())
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/fork").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext null
                JSONObject(resp.body?.string() ?: "{}").optString("conversationId", "").ifBlank { null }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteThread(conversationId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(conversationId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/threads/$encoded").delete().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchRoleplayState(cardId: String): RoleplayStateMobile? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(cardId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/rp-state/$encoded").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val cfg = obj.optJSONObject("config")
                val aff = obj.optJSONObject("affect")
                val chr = obj.optJSONObject("chronicle")
                RoleplayStateMobile(
                    mode = cfg?.optString("mode", "FantasyRpg") ?: "FantasyRpg",
                    writingStyle = cfg?.optString("writingStyle", "VividNovel") ?: "VividNovel",
                    authorsNote = cfg?.optString("authorsNote", "") ?: "",
                    authorsNoteDepth = cfg?.optInt("authorsNoteDepth", 2) ?: 2,
                    location = cfg?.optString("location", "") ?: "",
                    activity = cfg?.optString("activity", "") ?: "",
                    affectMood = aff?.optString("primaryMood", "Attentive") ?: "Attentive",
                    chapterCount = chr?.optInt("chapterCount", 0) ?: 0,
                    rollingSummary = chr?.optString("rollingSummary", "") ?: ""
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveRoleplayConfig(
        cardId: String,
        mode: String,
        writingStyle: String? = null,
        authorsNote: String? = null,
        location: String? = null,
        activity: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("mode", mode)
                if (writingStyle != null) put("writingStyle", writingStyle)
                if (authorsNote != null) put("authorsNote", authorsNote)
                if (location != null) put("location", location)
                if (activity != null) put("activity", activity)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/rp-config").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun summarizeChapter(cardId: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(cardId, "UTF-8")
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/summarize/$encoded").post("{}".toRequestBody(jsonMediaType)).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair(false, "Vault locked")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                Pair(resp.isSuccessful && obj.optBoolean("ok", false), obj.optString("message", "Chapter summarized"))
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "Network error")
        }
    }

    suspend fun fetchVoices(): List<SovereignVoiceMobile> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/voice/voices").get().build()
            probeClient.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code) || !resp.isSuccessful) return@withContext emptyList()
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val arr = obj.optJSONArray("voices") ?: return@withContext emptyList()
                val out = mutableListOf<SovereignVoiceMobile>()
                for (i in 0 until arr.length()) {
                    val v = arr.getJSONObject(i)
                    val id = v.optString("id", "")
                    if (id.isNotBlank()) {
                        out.add(SovereignVoiceMobile(id, v.optString("name", id), v.optString("engine", "studio-default")))
                    }
                }
                out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun editMessage(messageId: Int, content: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("content", content).toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/message/$messageId").put(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteMessage(messageId: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/message/$messageId").delete().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun resetChat(cardId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/chat/reset/$cardId")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    // ── Partner Status, Mood, Wardrobe, Selfies, Gifts, Gallery, Diary ────
    suspend fun fetchPartnerStatus(cardId: String): PartnerStatusMobile? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/status/$cardId").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext null
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string() ?: "{}")
                val rel = json.optJSONObject("relationship")
                PartnerStatusMobile(
                    stage = rel?.optString("stage", "Devoted Partner") ?: "Devoted Partner",
                    greeting = json.optString("greeting", "Good day! ❤️"),
                    currentActivity = json.optString("currentActivity", "Right here with you"),
                    activeMood = rel?.optString("activeMood", json.optString("activeMood", "CozyCaring")) ?: "CozyCaring"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setPartnerMood(mood: String, cardId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("mood", mood)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/mood").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchWardrobe(cardId: String): Pair<List<WardrobePresetItem>, String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/wardrobe/$cardId").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair(emptyList(), "")
                if (!resp.isSuccessful) return@withContext Pair(emptyList(), "")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val arr = obj.optJSONArray("presets") ?: JSONArray()
                val presets = mutableListOf<WardrobePresetItem>()
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    presets.add(
                        WardrobePresetItem(
                            id = p.optString("id", ""),
                            name = p.optString("name", ""),
                            category = p.optString("category", ""),
                            promptDescription = p.optString("promptDescription", "")
                        )
                    )
                }
                val activeCustom = if (obj.isNull("activeCustomOutfit")) "" else obj.optString("activeCustomOutfit", "")
                Pair(presets, activeCustom)
            }
        } catch (_: Exception) {
            Pair(emptyList(), "")
        }
    }

    suspend fun selectPresetOutfit(outfitId: String, cardId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("outfitId", outfitId)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/wardrobe/select").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun setCustomOutfit(outfitText: String, cardId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("customOutfitText", outfitText)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/wardrobe/custom").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchGallery(cardId: String): List<GalleryItemMobile> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/gallery/$cardId").get().build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<GalleryItemMobile>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val fullUrl = resolveUrl(obj.optString("imageUrl", "")) ?: continue
                        list.add(
                            GalleryItemMobile(
                                id = obj.optString("id", i.toString()),
                                imageUrl = fullUrl,
                                caption = obj.optString("caption", "Selfie"),
                                isFavorite = obj.optBoolean("isFavorite", false)
                            )
                        )
                    }
                    list
                } else emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDiaryEntries(cardId: String): List<String> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/diary/$cardId").get().build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<String>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val c = obj.optString("content", "")
                        if (c.isNotBlank()) list.add(c)
                    }
                    list
                } else emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun requestSelfie(outfit: String, setting: String, cardId: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("outfit", outfit)
                put("setting", setting)
            }.toString().toRequestBody(jsonMediaType)
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/request-selfie").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair("Vault locked", null)
                if (resp.isSuccessful) {
                    val jsonResp = JSONObject(resp.body?.string() ?: "{}")
                    val url = resolveUrl(jsonResp.optString("url", ""))
                    val msg = jsonResp.optString("message", "Here's a selfie for you! ❤️")
                    Pair(msg, url)
                } else Pair("Selfie render error (${resp.code})", null)
            }
        } catch (e: Exception) {
            Pair("Network error: ${e.localizedMessage}", null)
        }
    }

    suspend fun sendGift(giftName: String, cardId: String): String = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("cardId", cardId)
                put("giftName", giftName)
            }.toString().toRequestBody(jsonMediaType)
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/partner/send-gift").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext "Vault locked"
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string() ?: "{}").optString("reply", "Thank you! ❤️")
                } else "Gift error (${resp.code})"
            }
        } catch (e: Exception) {
            "Network error: ${e.localizedMessage}"
        }
    }

    // ── 64-Bit HMB Cognitive Memory Vault & Semantic Search ───────────────
    suspend fun fetchMemories(cardId: String): List<HmbMemoryItem> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/memories/$cardId").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (!resp.isSuccessful) return@withContext emptyList()
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val arr = obj.optJSONArray("memories") ?: JSONArray()
                val list = mutableListOf<HmbMemoryItem>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    list.add(
                        HmbMemoryItem(
                            id = m.optInt("id", i),
                            fact = m.optString("fact", ""),
                            category = m.optString("category", "EPISODIC")
                        )
                    )
                }
                list
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun addMemory(cardId: String, fact: String, category: String = "EMOTIONAL"): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("fact", fact)
                put("category", category)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/memories/$cardId").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteMemory(memoryId: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/memories/$memoryId").delete().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun searchHmb(query: String, cardId: String? = null): List<HmbSearchHit> = withContext(Dispatchers.IO) {
        try {
            val encQ = URLEncoder.encode(query, "UTF-8")
            val cardParam = if (!cardId.isNullOrBlank()) "&cardId=${URLEncoder.encode(cardId, "UTF-8")}" else ""
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/hmb/search?q=$encQ$cardParam&topK=10").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext emptyList()
                if (!resp.isSuccessful) return@withContext emptyList()
                val obj = JSONObject(resp.body?.string() ?: "{}")
                val arr = obj.optJSONArray("matches") ?: JSONArray()
                val list = mutableListOf<HmbSearchHit>()
                for (i in 0 until arr.length()) {
                    val h = arr.getJSONObject(i)
                    list.add(
                        HmbSearchHit(
                            id = h.optLong("id", 0L),
                            category = h.optString("category", "EPISODIC"),
                            concept = h.optString("concept", ""),
                            content = h.optString("content", ""),
                            similarity = h.optDouble("similarity", 0.0),
                            salience = h.optDouble("salience", 0.0)
                        )
                    )
                }
                list
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ── User Sovereign Profile ────────────────────────────────────────────
    suspend fun fetchUserProfile(): UserProfileMobile? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/profile").get().build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext null
                if (!resp.isSuccessful) return@withContext null
                val obj = JSONObject(resp.body?.string() ?: "{}")
                UserProfileMobile(
                    id = obj.optString("id", "default_user"),
                    userName = obj.optString("userName", "Daniel"),
                    userNickname = obj.optString("userNickname", "babe"),
                    gender = obj.optString("gender", ""),
                    pronouns = obj.optString("pronouns", ""),
                    hobbies = obj.optString("hobbies", ""),
                    favoriteFoods = obj.optString("favoriteFoods", ""),
                    loveLanguage = obj.optString("loveLanguage", ""),
                    customNotes = obj.optString("customNotes", "")
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveUserProfile(profile: UserProfileMobile): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("id", profile.id)
                put("userName", profile.userName)
                put("userNickname", profile.userNickname)
                put("gender", profile.gender)
                put("pronouns", profile.pronouns)
                put("hobbies", profile.hobbies)
                put("favoriteFoods", profile.favoriteFoods)
                put("loveLanguage", profile.loveLanguage)
                put("customNotes", profile.customNotes)
            }.toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/profile").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext false
                resp.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }
}

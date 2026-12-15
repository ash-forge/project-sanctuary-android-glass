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
                    llmEngine = llm?.optString("engine", "Standby") ?: "Standby",
                    llmModel = llm?.optString("activeModel", "") ?: "",
                    diffusionAvailable = diff?.optBoolean("available", false) ?: false,
                    diffusionEngine = diff?.optString("engine", "Standby") ?: "Standby",
                    voiceEngine = voice?.optString("engine", "offline") ?: "offline",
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

    // ── Companion Cards ───────────────────────────────────────────────────
    private fun parseCard(obj: JSONObject): CharacterCardMobile = CharacterCardMobile(
        id = obj.optString("id", "default_card"),
        name = obj.optString("name", "Riley Jensen"),
        tagline = obj.optString("tagline", "Sovereign Companion"),
        firstMsg = obj.optString("firstMsg", obj.optString("first_msg", "")),
        description = obj.optString("description", ""),
        personality = obj.optString("personality", ""),
        scenario = obj.optString("scenario", ""),
        visualAnchor = obj.optString("visualAnchor", ""),
        avatarPath = obj.optString("avatarPath", ""),
        voiceModel = obj.optString("voiceModel", "af_heart").ifBlank { "af_heart" }
    )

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
                    if (list.isNotEmpty()) list else CharacterCardMobile.defaultCards()
                } else CharacterCardMobile.defaultCards()
            }
        } catch (_: Exception) {
            CharacterCardMobile.defaultCards()
        }
    }

    suspend fun saveCard(card: CharacterCardMobile): Boolean = withContext(Dispatchers.IO) {
        try {
            val obj = JSONObject().apply {
                put("id", card.id)
                put("name", card.name)
                put("tagline", card.tagline)
                put("description", card.description)
                put("personality", card.personality)
                put("scenario", card.scenario)
                put("firstMsg", card.firstMsg)
                put("visualAnchor", card.visualAnchor)
                put("avatarPath", card.avatarPath)
                put("voiceModel", card.voiceModel)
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

    suspend fun generateFantasy(concept: String): Pair<CharacterCardMobile?, String?> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("concept", concept).toString().toRequestBody(jsonMediaType)
            val req = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/cards/generate-fantasy").post(body).build()
            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Pair(null, "Vault locked")
                val obj = JSONObject(resp.body?.string() ?: "{}")
                if (resp.isSuccessful && obj.optBoolean("ok", false) && obj.has("card")) {
                    Pair(parseCard(obj.getJSONObject("card")), null)
                } else {
                    Pair(null, obj.optString("error", "Generation failed (${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Pair(null, e.localizedMessage ?: "Network error")
        }
    }

    // ── Chat History, Real-Time SSE Streaming & Message CRUD ──────────────
    suspend fun fetchChatHistory(convId: String = "session_default_card"): List<ChatMessageItem> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("${serverBaseUrl.trimEnd('/')}/api/chat/history/$convId").get().build()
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
                        list.add(ChatMessageItem(id = msgId, role = role, content = content, imageUrl = imgUrl))
                    }
                    list
                } else emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun streamMessage(
        message: String,
        cardId: String,
        onToken: (String) -> Unit
    ): Triple<Int?, String, String?> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("conversationId", "session_$cardId")
            put("cardId", cardId)
            put("message", message)
        }.toString()

        // Try live SSE streaming first
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/chat/stream")
                .header("Accept", "text/event-stream")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                if (checkLocked(resp.code)) {
                    return@withContext Triple(null, "Privacy Vault is locked. Unlock with your PIN to continue.", null)
                }
                if (resp.isSuccessful && resp.body != null) {
                    val reader = BufferedReader(InputStreamReader(resp.body!!.byteStream(), Charsets.UTF_8))
                    val full = StringBuilder()
                    var finalReply: String? = null
                    var finalSelfie: String? = null
                    var finalId: Int? = null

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
                                    finalReply = evt.optString("reply", "").ifBlank { null }
                                    finalSelfie = resolveUrl(evt.optString("selfieUrl", ""))
                                    finalId = evt.optInt("messageId", -1).takeIf { it > 0 }
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }

                    val text = finalReply ?: full.toString().ifBlank { "I'm right here with you." }
                    return@withContext Triple(finalId, text, finalSelfie)
                }
            }
        } catch (_: Exception) {
            // Fall back to classic /api/chat/send
        }

        val (reply, selfie, msgId) = sendMessageBlocking(message, cardId)
        Triple(msgId, reply, selfie)
    }

    private suspend fun sendMessageBlocking(message: String, cardId: String): Triple<String, String?, Int?> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("conversationId", "session_$cardId")
                put("cardId", cardId)
                put("message", message)
            }
            val request = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/chat/send")
                .post(json.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { resp ->
                if (checkLocked(resp.code)) return@withContext Triple("Privacy Vault is locked.", null, null)
                if (resp.isSuccessful) {
                    val respJson = JSONObject(resp.body?.string() ?: "{}")
                    val reply = respJson.optString("reply", "I'm right here with you.")
                    val selfieUrl = resolveUrl(respJson.optString("selfieUrl", ""))
                    val msgId = respJson.optInt("messageId", -1).takeIf { it > 0 }
                    Triple(reply, selfieUrl, msgId)
                } else Triple("Server returned error ${resp.code}", null, null)
            }
        } catch (e: Exception) {
            Triple("Network error: ${e.localizedMessage ?: "Unable to connect"}", null, null)
        }
    }

    suspend fun regenerateLastReply(cardId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("conversationId", "session_$cardId")
                put("cardId", cardId)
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

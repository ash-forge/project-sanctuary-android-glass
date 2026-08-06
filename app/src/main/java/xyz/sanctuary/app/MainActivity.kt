package xyz.sanctuary.app

import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SanctuaryAppTheme {
                SanctuaryMainScreen()
            }
        }
    }
}

enum class SanctuaryTheme { MIDNIGHT, COZY_AMBER, CYBERPUNK, OCEAN_TEAL, CRIMSON_ROSE }

@Composable
fun SanctuaryAppTheme(themeMode: SanctuaryTheme = SanctuaryTheme.MIDNIGHT, content: @Composable () -> Unit) {
    val (primaryColor, secondaryColor) = when (themeMode) {
        SanctuaryTheme.MIDNIGHT -> Pair(Color(0xFF8B5CF6), Color(0xFFEC4899))
        SanctuaryTheme.COZY_AMBER -> Pair(Color(0xFFF59E0B), Color(0xFFD97706))
        SanctuaryTheme.CYBERPUNK -> Pair(Color(0xFF06B6D4), Color(0xFFF43F5E))
        SanctuaryTheme.OCEAN_TEAL -> Pair(Color(0xFF14B8A6), Color(0xFF0284C7))
        SanctuaryTheme.CRIMSON_ROSE -> Pair(Color(0xFFE11D48), Color(0xFFFB7185))
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF0B0D13),
            surface = Color(0xFF161B26),
            primary = primaryColor,
            secondary = secondaryColor,
            onBackground = Color(0xFFF3F4F6)
        ),
        content = content
    )
}

data class ChatMessageItem(val role: String, val content: String, val imageUrl: String? = null)
data class GalleryItemMobile(val id: String, val imageUrl: String, val caption: String, val isFavorite: Boolean)
data class CharacterCardMobile(val id: String, val name: String, val tagline: String)

object SanctuaryNetwork {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    var serverBaseUrl = "http://100.95.198.162:5200"

    suspend fun autoDetectNetworkInfo(): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/network/info").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "")
                    json.optString("recommendedUrl", null)
                } else null
            }
        } catch (e: Exception) { null }
    }

    suspend fun fetchChatHistory(convId: String): List<ChatMessageItem> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/chat/history/$convId").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<ChatMessageItem>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val role = obj.optString("role", "user")
                        val content = obj.optString("content", "")
                        list.add(ChatMessageItem(role, content))
                    }
                    list
                } else emptyList()
            }
        } catch (e: Exception) { emptyList() }
    }

    suspend fun sendMessage(message: String, cardId: String = "default_card"): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("conversationId", "session_$cardId")
                put("cardId", cardId)
                put("message", message)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/chat/send").post(body).build()

            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val respJson = JSONObject(resp.body?.string() ?: "")
                    val reply = respJson.optString("reply", "I'm right here with you.")
                    val selfieUrl = if (respJson.has("selfieUrl") && !respJson.isNull("selfieUrl")) {
                        serverBaseUrl + respJson.getString("selfieUrl")
                    } else null
                    Pair(reply, selfieUrl)
                } else Pair("Server returned error ${resp.code}", null)
            }
        } catch (e: Exception) {
            Pair("Network error: ${e.localizedMessage ?: "Unable to connect"}", null)
        }
    }

    suspend fun fetchPartnerStatus(cardId: String = "default_card"): Triple<String, String, String>? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/status/$cardId").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "")
                    val greeting = json.optString("greeting", "Good day babe! ❤️")
                    val activity = json.optString("currentActivity", "Relaxing")
                    val relObj = json.optJSONObject("relationship")
                    val mood = relObj?.optString("activeMood", "CozyCaring") ?: "CozyCaring"
                    Triple(greeting, activity, mood)
                } else null
            }
        } catch (e: Exception) { null }
    }

    suspend fun fetchCards(): List<CharacterCardMobile> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/cards").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<CharacterCardMobile>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        list.add(
                            CharacterCardMobile(
                                id = obj.optString("id", "default_card"),
                                name = obj.optString("name", "Riley Jensen"),
                                tagline = obj.optString("tagline", "Devoted Virtual Partner")
                            )
                        )
                    }
                    if (list.isEmpty()) {
                        list.add(CharacterCardMobile("default_card", "Riley Jensen", "Devoted Virtual Partner"))
                    }
                    list
                } else listOf(CharacterCardMobile("default_card", "Riley Jensen", "Devoted Virtual Partner"))
            }
        } catch (e: Exception) {
            listOf(CharacterCardMobile("default_card", "Riley Jensen", "Devoted Virtual Partner"))
        }
    }

    suspend fun fetchGallery(cardId: String = "default_card"): List<GalleryItemMobile> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/gallery/$cardId").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<GalleryItemMobile>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val id = obj.optString("id", i.toString())
                        val rawUrl = obj.optString("imageUrl", "")
                        val fullUrl = if (rawUrl.startsWith("http")) rawUrl else serverBaseUrl + rawUrl
                        val caption = obj.optString("caption", "Selfie")
                        val fav = obj.optBoolean("isFavorite", false)
                        list.add(GalleryItemMobile(id, fullUrl, caption, fav))
                    }
                    list
                } else emptyList()
            }
        } catch (e: Exception) { emptyList() }
    }

    suspend fun setPartnerMood(mood: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", "default_card")
                put("mood", mood)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/mood").post(body).build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (e: Exception) { false }
    }

    suspend fun requestSelfie(outfit: String, setting: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", "default_card")
                put("outfit", outfit)
                put("setting", setting)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/request-selfie").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val jsonResp = JSONObject(resp.body?.string() ?: "")
                    val url = serverBaseUrl + jsonResp.getString("url")
                    val msg = jsonResp.optString("message", "Here's a selfie for you babe! ❤️")
                    Pair(msg, url)
                } else Pair("Selfie render error", null)
            }
        } catch (e: Exception) { Pair("Network error: ${e.localizedMessage}", null) }
    }

    suspend fun sendGift(giftName: String): String = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", "default_card")
                put("giftName", giftName)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/send-gift").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string() ?: "").optString("reply", "Thank you babe! ❤️")
                } else "Gift error"
            }
        } catch (e: Exception) { "Network error: ${e.localizedMessage}" }
    }

    suspend fun setCustomOutfit(outfitText: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", "default_card")
                put("customOutfitText", outfitText)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/wardrobe/custom").post(body).build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (e: Exception) { false }
    }

    suspend fun fetchDailyFortune(): String = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/fortune").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "")
                    "🔮 Fortune: " + json.optString("fortune") + " | Lucky #: " + json.optInt("luckyNumber")
                } else "Fortune unavailable"
            }
        } catch (e: Exception) { "Network error: ${e.localizedMessage}" }
    }

    suspend fun fetchTruthOrDare(): String = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/minigames/truth-or-dare").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "")
                    "😏 Truth Question: " + json.optString("prompt")
                } else "Truth question unavailable"
            }
        } catch (e: Exception) { "Network error: ${e.localizedMessage}" }
    }
}

enum class MobileTab { CHAT, GALLERY, AVATAR_3D, PARTNER, WARDROBE, PROFILE, FORTUNE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SanctuaryMainScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("sanctuary_prefs", android.content.Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()
    var isDrawerOpen by remember { mutableStateOf(false) }
    var activeTheme by remember { mutableStateOf(SanctuaryTheme.MIDNIGHT) }

    SanctuaryAppTheme(themeMode = activeTheme) {
    var selectedTab by remember { mutableStateOf(MobileTab.CHAT) }
    var serverIp by remember { mutableStateOf(prefs.getString("server_ip", "100.95.198.162:5200") ?: "100.95.198.162:5200") }
    var isConfiguringServer by remember { mutableStateOf(false) }

    var cards by remember { mutableStateOf(listOf(CharacterCardMobile("default_card", "Riley Jensen", "Devoted Virtual Partner"))) }
    var activeCard by remember { mutableStateOf(cards[0]) }

    var messages by remember {
        mutableStateOf(
            listOf(
                ChatMessageItem("assistant", "Hey babe! Welcome to Project Sanctuary on mobile. Everything stays 100% private on your home hardware. How can I help today?")
            )
        )
    }

    var galleryItems by remember { mutableStateOf(emptyList<GalleryItemMobile>()) }

    // Partner Status State
    var partnerGreeting by remember { mutableStateOf("Good day babe! ❤️") }
    var partnerActivity by remember { mutableStateOf("Relaxing") }
    var activeMood by remember { mutableStateOf("CozyCaring") }
    var actionStatus by remember { mutableStateOf("") }

    // Custom Outfit Input State
    var customOutfitText by remember { mutableStateOf("") }

    // Profile Vault State
    var profName by remember { mutableStateOf("Daniel") }
    var profNickname by remember { mutableStateOf("babe") }
    var profHobbies by remember { mutableStateOf("Gaming, Tech, AI") }
    var profFoods by remember { mutableStateOf("Pizza, Coffee") }

    // Fortune State
    var fortuneText by remember { mutableStateOf("Tap button below to get today's fortune!") }

    var textInput by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    LaunchedEffect(serverIp) {
        SanctuaryNetwork.serverBaseUrl = if (serverIp.startsWith("http://")) serverIp else "http://$serverIp"
        prefs.edit().putString("server_ip", serverIp).apply()

        val loadedCards = SanctuaryNetwork.fetchCards()
        if (loadedCards.isNotEmpty()) {
            cards = loadedCards
            activeCard = loadedCards[0]
        }
    }

    LaunchedEffect(activeCard, isSending) {
        val sessionKey = "session_" + activeCard.id
        val history = SanctuaryNetwork.fetchChatHistory(sessionKey)
        if (history.isNotEmpty() && !isSending) {
            messages = history
        }

        val status = SanctuaryNetwork.fetchPartnerStatus(activeCard.id)
        if (status != null) {
            partnerGreeting = status.first
            partnerActivity = status.second
            activeMood = status.third
        }
        galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)

        // Continuous cross-device sync loop (only pulls new messages when not actively typing/sending)
        while (true) {
            kotlinx.coroutines.delay(3000)
            if (!isSending) {
                val updatedHistory = SanctuaryNetwork.fetchChatHistory(sessionKey)
                if (updatedHistory.isNotEmpty() && updatedHistory.size != messages.size) {
                    messages = updatedHistory
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { isDrawerOpen = true }) {
                            Text("☰", fontSize = 22.sp, color = Color.White)
                        }
                    },
                    title = {
                        Column {
                            Text(activeCard.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                            Text("100% Offline & Private Engine", fontSize = 11.sp, color = Color(0xFF10B981))
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            coroutineScope.launch {
                                val auto = SanctuaryNetwork.autoDetectNetworkInfo()
                                if (auto != null) {
                                    SanctuaryNetwork.serverBaseUrl = auto
                                    serverIp = auto.removePrefix("http://")
                                    actionStatus = "Auto-detected server IP: $auto"
                                } else {
                                    actionStatus = "Auto-detect failed. Please type IP."
                                }
                            }
                        }) {
                            Text("📡", fontSize = 18.sp)
                        }
                        IconButton(onClick = { isConfiguringServer = !isConfiguringServer }) {
                            Text("⚙️", fontSize = 18.sp)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B0D13))
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF161B26)) {
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.CHAT,
                        onClick = { selectedTab = MobileTab.CHAT },
                        icon = { Text("💬") },
                        label = { Text("Chat", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.GALLERY,
                        onClick = { selectedTab = MobileTab.GALLERY },
                        icon = { Text("🖼️") },
                        label = { Text("Gallery", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.AVATAR_3D,
                        onClick = { selectedTab = MobileTab.AVATAR_3D },
                        icon = { Text("💃") },
                        label = { Text("3D Avatar", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.PARTNER,
                        onClick = { selectedTab = MobileTab.PARTNER },
                        icon = { Text("💕") },
                        label = { Text("Partner", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.WARDROBE,
                        onClick = { selectedTab = MobileTab.WARDROBE },
                        icon = { Text("👗") },
                        label = { Text("Wardrobe", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.PROFILE,
                        onClick = { selectedTab = MobileTab.PROFILE },
                        icon = { Text("👤") },
                        label = { Text("Profile", fontSize = 10.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == MobileTab.FORTUNE,
                        onClick = { selectedTab = MobileTab.FORTUNE },
                        icon = { Text("🔮") },
                        label = { Text("Fortune", fontSize = 10.sp) }
                    )
                }
            },
            containerColor = Color(0xFF0B0D13)
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                if (isConfiguringServer) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B26))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Server IP Address", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = serverIp,
                                onValueChange = {
                                    serverIp = it
                                    SanctuaryNetwork.serverBaseUrl = "http://$it"
                                },
                                placeholder = { Text("100.95.198.162:5200 or 192.168.1.X:5200") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (actionStatus.isNotBlank()) {
                    Text(actionStatus, fontSize = 12.sp, color = Color(0xFFEC4899), modifier = Modifier.padding(bottom = 8.dp))
                }

                when (selectedTab) {
                    MobileTab.CHAT -> {
                        val listState = androidx.compose.foundation.lazy.rememberLazyListState()

                        LaunchedEffect(messages.size) {
                            if (messages.isNotEmpty()) {
                                listState.animateScrollToItem(messages.size - 1)
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(messages) { msg ->
                                ChatBubble(msg)
                            }
                            if (isSending) {
                                item {
                                    Text("${activeCard.name} is typing...", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        var isListening by remember { mutableStateOf(false) }
                        var isAutoSpeakEnabled by remember { mutableStateOf(false) }
                        val ttsHelper = remember { TextToSpeechHelper(context) }
                        val sttHelper = remember {
                            SpeechToTextHelper(
                                context,
                                onResult = { spokenText ->
                                    isListening = false
                                    if (spokenText.isNotBlank()) {
                                        textInput = spokenText
                                        val userText = spokenText.trim()
                                        messages = messages + ChatMessageItem("user", userText)
                                        textInput = ""
                                        isSending = true
                                        coroutineScope.launch {
                                            val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText, activeCard.id)
                                            messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
                                            if (isAutoSpeakEnabled) {
                                                ttsHelper.speak(reply)
                                            }
                                            isSending = false
                                        }
                                    }
                                },
                                onError = {
                                    isListening = false
                                    actionStatus = "Voice recognition standby"
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (isListening) {
                                        sttHelper.stopListening()
                                        isListening = false
                                    } else {
                                        isListening = true
                                        actionStatus = "Listening for voice input..."
                                        sttHelper.startListening()
                                    }
                                }
                            ) {
                                Text(if (isListening) "🎙️🔴" else "🎙️", fontSize = 20.sp)
                            }

                            IconButton(
                                onClick = {
                                    isAutoSpeakEnabled = !isAutoSpeakEnabled
                                    actionStatus = if (isAutoSpeakEnabled) "Auto-Speak Voice ON 🔊" else "Auto-Speak Voice OFF 🔇"
                                }
                            ) {
                                Text(if (isAutoSpeakEnabled) "🔊" else "🔇", fontSize = 18.sp)
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            OutlinedTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = { Text(if (isListening) "Listening..." else "Private message... (Enter to send)", color = Color.Gray) },
                                modifier = Modifier
                                    .weight(1f)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            event.key == Key.Enter &&
                                            !event.isShiftPressed
                                        ) {
                                            if (textInput.isNotBlank() && !isSending) {
                                                val userText = textInput.trim()
                                                messages = messages + ChatMessageItem("user", userText)
                                                textInput = ""
                                                isSending = true

                                                coroutineScope.launch {
                                                    val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText, activeCard.id)
                                                    messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
                                                    if (isAutoSpeakEnabled) {
                                                        ttsHelper.speak(reply)
                                                    }
                                                    if (selfieUrl != null) {
                                                        galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                                                    }
                                                    isSending = false
                                                }
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF8B5CF6),
                                    unfocusedBorderColor = Color(0xFF262C3A),
                                    focusedContainerColor = Color(0xFF161B26),
                                    unfocusedContainerColor = Color(0xFF161B26),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = {
                                    if (textInput.isNotBlank() && !isSending) {
                                        val userText = textInput.trim()
                                        messages = messages + ChatMessageItem("user", userText)
                                        textInput = ""
                                        isSending = true

                                        coroutineScope.launch {
                                            val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText, activeCard.id)
                                            messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
                                            if (isAutoSpeakEnabled) {
                                                ttsHelper.speak(reply)
                                            }
                                            if (selfieUrl != null) {
                                                galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                                            }
                                            isSending = false
                                        }
                                    }
                                },
                                enabled = !isSending,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                            ) {
                                Text("Send", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MobileTab.GALLERY -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text("🖼️ ${activeCard.name}'s Photo Gallery", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Text("All offline Stable Diffusion selfies sent by your partner:", fontSize = 12.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(12.dp))

                            if (galleryItems.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("No selfies received yet! Tap 'Request Instant Selfie' under Partner tab! 📷", color = Color.Gray, fontSize = 14.sp)
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(galleryItems) { item ->
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161B26))
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(item.caption, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text("URL: ${item.imageUrl}", fontSize = 10.sp, color = Color(0xFF10B981))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MobileTab.AVATAR_3D -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text("💃 On-Device 3D Avatar Stage", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Text("100% On-Device GPU WebGL Engine (60 FPS)", fontSize = 12.sp, color = Color(0xFF10B981))
                            Spacer(modifier = Modifier.height(12.dp))

                            Card(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                colors = CardDefaults.cardColors(containerColor = Color.Black)
                            ) {
                                AndroidView(
                                    factory = { context ->
                                        WebView(context).apply {
                                            webViewClient = WebViewClient()
                                            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.allowFileAccess = true
                                            settings.allowContentAccess = true
                                            loadUrl("file:///android_asset/vrm_stage.html")
                                        }
                                    },
                                    update = { webView ->
                                        webView.loadUrl("file:///android_asset/vrm_stage.html")
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    MobileTab.PARTNER -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B26))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(partnerGreeting, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFEC4899))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Status: $partnerActivity", fontSize = 14.sp, color = Color.LightGray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Active Mood: $activeMood", fontSize = 12.sp, color = Color(0xFF10B981))
                                }
                            }

                            Text("Switch Active Mood", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            if (SanctuaryNetwork.setPartnerMood("CozyCaring")) {
                                                activeMood = "CozyCaring"
                                                actionStatus = "Mood switched to Cozy Caring 🥐"
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF262C3A))
                                ) {
                                    Text("Cozy 🥐", fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            if (SanctuaryNetwork.setPartnerMood("PlayfulWitty")) {
                                                activeMood = "PlayfulWitty"
                                                actionStatus = "Mood switched to Playful Witty 😉"
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF262C3A))
                                ) {
                                    Text("Playful 😉", fontSize = 12.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Partner Quick Actions", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        actionStatus = "Requesting instant SD selfie..."
                                        val (msg, url) = SanctuaryNetwork.requestSelfie("cozy lounge wear", "cozy bedroom")
                                        actionStatus = msg
                                        if (url != null) {
                                            messages = messages + ChatMessageItem("assistant", msg, url)
                                            galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                            ) {
                                Text("📷 Request Instant Selfie", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            val reply = SanctuaryNetwork.sendGift("Flowers 💐")
                                            actionStatus = reply
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                                ) {
                                    Text("Flowers 💐", fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            val reply = SanctuaryNetwork.sendGift("Chocolates 🍫")
                                            actionStatus = reply
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                                ) {
                                    Text("Chocolates 🍫", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    MobileTab.WARDROBE -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text("Partner Active Wardrobe", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Text("Type any custom outfit description below:", fontSize = 12.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = customOutfitText,
                                onValueChange = { customOutfitText = it },
                                placeholder = { Text("e.g. vintage leather jacket & jeans", color = Color.Gray) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (customOutfitText.isNotBlank()) {
                                        coroutineScope.launch {
                                            if (SanctuaryNetwork.setCustomOutfit(customOutfitText.trim())) {
                                                actionStatus = "Active outfit set to: ${customOutfitText.trim()} 👗"
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                            ) {
                                Text("Apply Outfit 👗", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MobileTab.PROFILE -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text("🎨 Custom App Theme", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Text("Choose your preferred visual aesthetic:", fontSize = 12.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { activeTheme = SanctuaryTheme.MIDNIGHT }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))) {
                                    Text("Midnight 🌙", fontSize = 11.sp)
                                }
                                Button(onClick = { activeTheme = SanctuaryTheme.COZY_AMBER }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))) {
                                    Text("Cozy ☕", fontSize = 11.sp)
                                }
                                Button(onClick = { activeTheme = SanctuaryTheme.CYBERPUNK }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))) {
                                    Text("Cyber 🏙️", fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { activeTheme = SanctuaryTheme.OCEAN_TEAL }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14B8A6))) {
                                    Text("Ocean 🌊", fontSize = 11.sp)
                                }
                                Button(onClick = { activeTheme = SanctuaryTheme.CRIMSON_ROSE }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))) {
                                    Text("Rose 🌹", fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Persona & Knowledge Vault", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(value = profName, onValueChange = { profName = it }, label = { Text("Your Name") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = profNickname, onValueChange = { profNickname = it }, label = { Text("Nickname") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = profHobbies, onValueChange = { profHobbies = it }, label = { Text("Hobbies") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = profFoods, onValueChange = { profFoods = it }, label = { Text("Favorite Foods") }, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    MobileTab.FORTUNE -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text("Daily Fortunes & Mini-Games", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                            Spacer(modifier = Modifier.height(16.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B26))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(fortuneText, fontSize = 14.sp, color = Color.White)
                                }
                            }

                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        fortuneText = SanctuaryNetwork.fetchDailyFortune()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                            ) {
                                Text("Get Today's Partner Fortune 🔮", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        fortuneText = SanctuaryNetwork.fetchTruthOrDare()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                            ) {
                                Text("Play Truth or Dare 😏", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (isDrawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable { isDrawerOpen = false }
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(280.dp)
                        .clickable(enabled = false) {},
                    color = Color(0xFF161B26)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("🎭 Virtual Partners", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                        Spacer(modifier = Modifier.height(12.dp))
                        Divider(color = Color(0xFF262C3A))
                        Spacer(modifier = Modifier.height(12.dp))

                        cards.forEach { card ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (card.id == activeCard.id) Color(0xFF8B5CF6).copy(alpha = 0.3f) else Color(0xFF0B0D13),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        activeCard = card
                                        isDrawerOpen = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(card.name, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                                    Text(card.tagline, fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))
                        Divider(color = Color(0xFF262C3A))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("👥 Multi-Companion Lounge", fontWeight = FontWeight.Bold, color = Color(0xFFEC4899), fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
}

@Composable
fun buildFormattedActionText(text: String, isUser: Boolean): androidx.compose.ui.text.AnnotatedString {
    val actionColor = if (isUser) Color(0xFFE9D5FF) else Color(0xFFF472B6)
    val normalColor = Color.White

    return androidx.compose.ui.text.buildAnnotatedString {
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]

            if (ch == '"') {
                inQuotes = !inQuotes
                withStyle(style = androidx.compose.ui.text.SpanStyle(color = normalColor)) {
                    append(ch)
                }
                i++
            } else if (ch == '(') {
                val endParen = text.indexOf(')', i)
                if (endParen != -1) {
                    val parenText = text.substring(i, endParen + 1)
                    withStyle(style = androidx.compose.ui.text.SpanStyle(fontStyle = FontStyle.Italic, color = actionColor)) {
                        append(parenText)
                    }
                    i = endParen + 1
                } else {
                    withStyle(style = androidx.compose.ui.text.SpanStyle(color = normalColor)) {
                        append(ch)
                    }
                    i++
                }
            } else if (ch == '*') {
                val endStar = text.indexOf('*', i + 1)
                if (endStar != -1) {
                    val starText = text.substring(i, endStar + 1)
                    val targetColor = if (inQuotes) normalColor else actionColor
                    withStyle(style = androidx.compose.ui.text.SpanStyle(fontStyle = FontStyle.Italic, color = targetColor)) {
                        append(starText)
                    }
                    i = endStar + 1
                } else {
                    withStyle(style = androidx.compose.ui.text.SpanStyle(color = normalColor)) {
                        append(ch)
                    }
                    i++
                }
            } else {
                withStyle(style = androidx.compose.ui.text.SpanStyle(color = normalColor)) {
                    append(ch)
                }
                i++
            }
        }
    }
}

@Composable
fun ChatBubble(msg: ChatMessageItem) {
    val isUser = msg.role == "user"
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val maxBubbleWidth = if (config.screenWidthDp > 600) (config.screenWidthDp * 0.65f).dp else 320.dp
    val cleanContent = msg.content.replace("<pause>", "").trim()
    val formattedText = buildFormattedActionText(cleanContent, isUser)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp, topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) Color(0xFF8B5CF6) else Color(0xFF161B26),
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isUser) "You" else "Riley Jensen",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUser) Color.White.copy(alpha = 0.8f) else Color(0xFFEC4899)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = formattedText, fontSize = 15.sp, lineHeight = 20.sp)
                if (!msg.imageUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("[Selfie Received: ${msg.imageUrl}]", fontSize = 12.sp, color = Color(0xFF10B981))
                }
            }
        }
    }
}

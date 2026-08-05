package xyz.sanctuary.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

@Composable
fun SanctuaryAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF0B0D13),
            surface = Color(0xFF161B26),
            primary = Color(0xFF8B5CF6),
            secondary = Color(0xFFEC4899),
            onBackground = Color(0xFFF3F4F6)
        ),
        content = content
    )
}

data class ChatMessageItem(val role: String, val content: String, val imageUrl: String? = null)

object SanctuaryNetwork {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    // Default to localhost emulator IP (10.0.2.2) or local Wi-Fi / Mesh VPN IP
    var serverBaseUrl = "http://10.0.2.2:5200"

    suspend fun autoDetectNetworkInfo(): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/network/info").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val respStr = resp.body?.string() ?: ""
                    val json = JSONObject(respStr)
                    json.optString("recommendedUrl", null)
                } else null
            }
        } catch (e: Exception) { null }
    }

    suspend fun sendMessage(message: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("conversationId", "mobile_session")
                put("cardId", "default_card")
                put("message", message)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url("$serverBaseUrl/api/chat/send")
                .post(body)
                .build()

            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val respStr = resp.body?.string() ?: ""
                    val respJson = JSONObject(respStr)
                    val reply = respJson.optString("reply", "I'm right here with you.")
                    val selfieUrl = if (respJson.has("selfieUrl") && !respJson.isNull("selfieUrl")) {
                        serverBaseUrl + respJson.getString("selfieUrl")
                    } else null
                    Pair(reply, selfieUrl)
                } else {
                    Pair("Server returned error ${resp.code}", null)
                }
            }
        } catch (e: Exception) {
            Pair("Network error: ${e.localizedMessage ?: "Unable to connect to Sanctuary Server"}", null)
        }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SanctuaryMainScreen() {
    val coroutineScope = rememberCoroutineScope()
    var serverIp by remember { mutableStateOf("10.0.2.2:5200") }
    var isConfiguringServer by remember { mutableStateOf(false) }

    var messages by remember {
        mutableStateOf(
            listOf(
                ChatMessageItem("assistant", "Hey. Welcome to Project Sanctuary on mobile. Everything stays 100% private on your home hardware. How can I help today?")
            )
        )
    }
    var textInput by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Project Sanctuary", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                        Text("100% Offline & Self-Hosted", fontSize = 12.sp, color = Color(0xFF10B981))
                    }
                },
                actions = {
                    IconButton(onClick = { isConfiguringServer = !isConfiguringServer }) {
                        Text("⚙️", fontSize = 18.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B0D13))
            )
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
                            placeholder = { Text("192.168.1.X:5200") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages) { msg ->
                    ChatBubble(msg)
                }
                if (isSending) {
                    item {
                        Text("Riley Jensen is typing...", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("Private message...", color = Color.Gray) },
                    modifier = Modifier.weight(1f),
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
                                val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText)
                                messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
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
    }
}

@Composable
fun ChatBubble(msg: ChatMessageItem) {
    val isUser = msg.role == "user"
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
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = if (isUser) "You" else "Riley Jensen",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUser) Color.White.copy(alpha = 0.8f) else Color(0xFFEC4899)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = msg.content, fontSize = 14.sp, color = Color.White)
                if (!msg.imageUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("[Selfie Received: ${msg.imageUrl}]", fontSize = 12.sp, color = Color(0xFF10B981))
                }
            }
        }
    }
}

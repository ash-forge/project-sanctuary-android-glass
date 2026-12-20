package xyz.sanctuary.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        SanctuaryBackgroundService.ensureChannels(this)
        handleDeepLinkIntent(intent)
        setContent {
            SanctuaryMainScreen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        SanctuarySessionStore.isAppInForeground = true
    }

    override fun onStop() {
        SanctuarySessionStore.isAppInForeground = false
        super.onStop()
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val cardId = intent?.getStringExtra(SanctuaryBackgroundService.EXTRA_CARD_ID) ?: return
        val convId = intent.getStringExtra(SanctuaryBackgroundService.EXTRA_CONV_ID) ?: "session_$cardId"
        SanctuarySessionStore.queueDeepLink(cardId, convId)
    }
}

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
            background = Color(0xFF090B12),
            surface = Color(0xFF131825),
            primary = primaryColor,
            secondary = secondaryColor,
            onBackground = Color(0xFFF3F4F6),
            onSurface = Color(0xFFF3F4F6)
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SanctuaryMainScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sanctuary_prefs", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()

    val initialTheme = remember {
        val savedName = prefs.getString("active_theme", SanctuaryTheme.MIDNIGHT.name)
        SanctuaryTheme.entries.find { it.name == savedName } ?: SanctuaryTheme.MIDNIGHT
    }
    var activeTheme by remember { mutableStateOf(initialTheme) }
    var selectedTab by remember { mutableStateOf(SanctuarySessionStore.savedTab ?: MobileTab.CHAT) }
    var partnerSubTab by remember { mutableStateOf(SanctuarySessionStore.savedPartnerSubTab) } // 0=Bond, 1=HMB Memory, 2=Profile, 3=Vault & Server
    var isDrawerOpen by remember { mutableStateOf(false) }

    var serverIp by remember { mutableStateOf(prefs.getString("server_ip", "10.0.2.2:5200") ?: "10.0.2.2:5200") }
    var serverHealth by remember { mutableStateOf(ServerHealthMobile()) }
    var vaultLocked by remember { mutableStateOf(false) }
    var vaultUnlockError by remember { mutableStateOf("") }
    var isUnlockingVault by remember { mutableStateOf(false) }

    val initialCards = remember {
        SanctuarySessionStore.cachedCards.ifEmpty { CharacterCardMobile.defaultCards() }
    }
    val savedCardId = remember {
        SanctuarySessionStore.activeCardId ?: prefs.getString("last_card_id", null)
    }
    val initialActiveCard = remember {
        initialCards.find { it.id == savedCardId }
            ?: savedCardId?.takeIf { it.isNotBlank() }?.let {
                CharacterCardMobile(id = it, name = "Loading…", tagline = "Restoring session")
            }
            ?: initialCards.first()
    }
    val initialConvId = remember {
        SanctuarySessionStore.activeConversationId
            ?: prefs.getString("last_conv_id", null)?.takeIf { it.isNotBlank() }
            ?: "session_${initialActiveCard.id}"
    }

    var cards by remember { mutableStateOf(initialCards) }
    var activeCard by remember { mutableStateOf(initialActiveCard) }
    var discoveryFilter by remember { mutableStateOf("🔥 All") }
    var discoverySearch by remember { mutableStateOf("") }
    var fantasyConceptInput by remember { mutableStateOf("") }
    var forgeRpMode by remember { mutableStateOf("FantasyRpg") }

    var activeConversationId by remember { mutableStateOf(initialConvId) }
    var cardThreads by remember { mutableStateOf(emptyList<ChatThreadMobile>()) }
    var showThreadPicker by remember { mutableStateOf(false) }
    var rpState by remember { mutableStateOf(RoleplayStateMobile()) }
    var availableVoices by remember { mutableStateOf(emptyList<SovereignVoiceMobile>()) }
    var installedLoras by remember { mutableStateOf(emptyList<LoraInfoMobile>()) }
    var loraTriggersInput by remember { mutableStateOf("") }
    var engineActionBusy by remember { mutableStateOf<String?>(null) }
    var showDirectorBar by remember { mutableStateOf(SanctuarySessionStore.savedDirectorNote.isNotBlank()) }
    var directorNoteInput by remember { mutableStateOf(SanctuarySessionStore.savedDirectorNote) }

    // Process-scoped live state (survives backgrounding, screen lock, and Activity recreation)
    val messagesByConv by SanctuarySessionStore.messagesByConv.collectAsState()
    val streamingByConv by SanctuarySessionStore.streamingByConv.collectAsState()
    val sendingConvs by SanctuarySessionStore.sendingConvs.collectAsState()
    val activeTasks by SanctuarySessionStore.activeTasks.collectAsState()
    val pendingDeepLink by SanctuarySessionStore.pendingDeepLink.collectAsState()

    val messages = messagesByConv[activeConversationId].orEmpty()
    val streamingReply = streamingByConv[activeConversationId]
    val isSending = sendingConvs.contains(activeConversationId)
    val isGeneratingFantasy = activeTasks.keys.any { it.startsWith("forge_") }

    var textInput by remember { mutableStateOf(SanctuarySessionStore.savedDraftInput) }
    var editingMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var confirmResetOpen by remember { mutableStateOf(false) }
    var isGiftSheetOpen by remember { mutableStateOf(false) }
    var selectedImageForViewer by remember { mutableStateOf<Pair<String, String>?>(null) }

    var galleryItems by remember { mutableStateOf(emptyList<GalleryItemMobile>()) }
    var diaryEntries by remember { mutableStateOf(emptyList<String>()) }
    var momentsSubTab by remember { mutableStateOf(SanctuarySessionStore.savedMomentsSubTab) }

    // Persist active session state across rotation, Activity recreation, and app restarts
    LaunchedEffect(activeCard.id, activeConversationId) {
        SanctuarySessionStore.activeCardId = activeCard.id
        SanctuarySessionStore.activeConversationId = activeConversationId
        prefs.edit()
            .putString("last_card_id", activeCard.id)
            .putString("last_conv_id", activeConversationId)
            .apply()
    }
    LaunchedEffect(cards) {
        if (cards.isNotEmpty()) SanctuarySessionStore.cachedCards = cards
    }
    LaunchedEffect(selectedTab, partnerSubTab, momentsSubTab) {
        SanctuarySessionStore.savedTab = selectedTab
        SanctuarySessionStore.savedPartnerSubTab = partnerSubTab
        SanctuarySessionStore.savedMomentsSubTab = momentsSubTab
    }
    LaunchedEffect(activeTheme) {
        prefs.edit().putString("active_theme", activeTheme.name).apply()
    }
    LaunchedEffect(textInput, directorNoteInput) {
        SanctuarySessionStore.savedDraftInput = textInput
        SanctuarySessionStore.savedDirectorNote = directorNoteInput
    }

    var partnerStatus by remember { mutableStateOf(PartnerStatusMobile()) }
    var wardrobePresets by remember { mutableStateOf(emptyList<WardrobePresetItem>()) }
    var customOutfitText by remember { mutableStateOf("") }
    var activeSceneStage by remember { mutableStateOf("🏠 Bedroom") }

    var hmbMemories by remember { mutableStateOf(emptyList<HmbMemoryItem>()) }
    var newMemoryText by remember { mutableStateOf("") }
    var newMemoryCategory by remember { mutableStateOf("EMOTIONAL") }
    var hmbSearchQuery by remember { mutableStateOf("") }
    var hmbSearchHits by remember { mutableStateOf<List<HmbSearchHit>?>(null) }

    var userProfile by remember { mutableStateOf(UserProfileMobile()) }
    var vaultPinNew by remember { mutableStateOf("") }
    var vaultPinCur by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf("") }

    var isListening by remember { mutableStateOf(false) }
    var callSeconds by remember { mutableStateOf(0) }
    var isCallMuted by remember { mutableStateOf(false) }

    val fallbackTts = remember { TextToSpeechHelper(context) }
    val audioHelper = remember { AudioPlayerHelper(context, fallbackTts) }
    val voiceState by audioHelper.playbackState.collectAsState()
    DisposableEffect(Unit) {
        SanctuaryNetwork.onVaultLockedCallback = { vaultLocked = true }
        onDispose {
            SanctuaryNetwork.onVaultLockedCallback = null
            audioHelper.shutdown()
        }
    }

    fun showBanner(msg: String) {
        statusBanner = msg
        coroutineScope.launch {
            delay(3600)
            if (statusBanner == msg) statusBanner = ""
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* User choice respected; foreground transfer still works regardless */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !prefs.getBoolean("asked_notif_perm", false)) {
                prefs.edit().putBoolean("asked_notif_perm", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(activeCard.id, activeCard.loraTriggers) {
        loraTriggersInput = activeCard.loraTriggers ?: ""
    }

    suspend fun refreshCardData(card: CharacterCardMobile, preserveConvId: String? = null) {
        val convId = preserveConvId?.takeIf { it.isNotBlank() } ?: "session_${card.id}"
        activeConversationId = convId
        val history = SanctuaryNetwork.fetchChatHistory(convId)
        val resolved = if (history.isNotEmpty()) {
            history
        } else if (card.firstMsg.isNotBlank()) {
            listOf(ChatMessageItem(role = "assistant", content = card.firstMsg))
        } else {
            listOf(ChatMessageItem(role = "assistant", content = "Hey! I'm right here with you. ❤️"))
        }
        if (!SanctuarySessionStore.isSending(convId)) {
            SanctuarySessionStore.setConversationMessages(convId, resolved)
        }
        SanctuarySessionStore.reattachIfInflight(context, card, convId)
        cardThreads = SanctuaryNetwork.fetchThreads(card.id)
        SanctuaryNetwork.fetchRoleplayState(card.id)?.let { rpState = it }
        val voices = SanctuaryNetwork.fetchVoices()
        if (voices.isNotEmpty()) availableVoices = voices
        val loras = SanctuaryNetwork.fetchLoras()
        if (loras.isNotEmpty()) installedLoras = loras
        galleryItems = SanctuaryNetwork.fetchGallery(card.id)
        diaryEntries = SanctuaryNetwork.fetchDiaryEntries(card.id)
        SanctuaryNetwork.fetchPartnerStatus(card.id)?.let { partnerStatus = it }
        val (presets, outfit) = SanctuaryNetwork.fetchWardrobe(card.id)
        wardrobePresets = presets
        customOutfitText = outfit
        hmbMemories = SanctuaryNetwork.fetchMemories(card.id)
        hmbSearchHits = null
    }

    suspend fun refreshAllServerData() {
        val health = SanctuaryNetwork.fetchHealth()
        serverHealth = health
        vaultLocked = health.vaultIsLocked
        if (vaultLocked) return

        val desiredCardId = SanctuarySessionStore.activeCardId ?: prefs.getString("last_card_id", null) ?: activeCard.id
        val loadedCards = SanctuaryNetwork.fetchCards()
        if (loadedCards.isNotEmpty()) {
            cards = loadedCards
            SanctuarySessionStore.cachedCards = loadedCards
            activeCard = loadedCards.find { it.id == desiredCardId } ?: loadedCards.first()
        }
        val desiredConv = (SanctuarySessionStore.activeConversationId ?: prefs.getString("last_conv_id", null))
            ?.takeIf { it.isNotBlank() && (it == "session_${activeCard.id}" || it.contains(activeCard.id)) }
        SanctuaryNetwork.fetchUserProfile()?.let { userProfile = it }
        refreshCardData(activeCard, desiredConv)
    }

    fun sendChatMessage(rawText: String, autoSpeakReply: Boolean = false) {
        val userText = rawText.trim()
        if (userText.isEmpty() || isSending) return
        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
        val oocNote = directorNoteInput.trim().takeIf { it.isNotEmpty() }
        if (oocNote != null) directorNoteInput = ""
        textInput = ""

        SanctuarySessionStore.sendMessage(
            context = context,
            card = activeCard,
            convId = convId,
            rawText = userText,
            directorNote = oocNote,
            writingStyle = rpState.writingStyle,
            autoSpeakReply = autoSpeakReply
        )
    }

    // Receive completion events from process-scoped background tasks
    LaunchedEffect(Unit) {
        SanctuarySessionStore.events.collect { evt ->
            if (!evt.banner.isNullOrBlank()) showBanner(evt.banner)
            if (evt.refreshCards) {
                val loaded = SanctuaryNetwork.fetchCards()
                if (loaded.isNotEmpty()) {
                    cards = loaded
                    if (evt.createdCard != null) {
                        activeCard = loaded.find { it.id == evt.createdCard.id } ?: evt.createdCard
                        selectedTab = MobileTab.CHAT
                    } else {
                        loaded.find { it.id == activeCard.id }?.let { activeCard = it }
                    }
                }
            }
            if (evt.cardId == activeCard.id) {
                if (evt.refreshGallery) {
                    galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                }
                SanctuaryNetwork.fetchRoleplayState(activeCard.id)?.let { rpState = it }
                cardThreads = SanctuaryNetwork.fetchThreads(activeCard.id)
                if (evt.autoSpeak && !isCallMuted && !evt.replyText.isNullOrBlank()) {
                    audioHelper.playNeuralVoiceAsync(
                        text = evt.replyText,
                        cardId = evt.cardId,
                        voiceModel = evt.voiceModel ?: activeCard.voiceModel,
                        messageKey = "call_${System.currentTimeMillis()}"
                    )
                }
            }
        }
    }

    // Handle tapping a background "Reply Ready" or "Scene Ready" notification
    LaunchedEffect(pendingDeepLink, cards) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        val targetCard = cards.find { it.id == link.first }
        if (targetCard != null) {
            SanctuarySessionStore.consumeDeepLink()
            activeCard = targetCard
            selectedTab = MobileTab.CHAT
            refreshCardData(targetCard, link.second)
        }
    }

    val sttHelper = remember {
        SpeechToTextHelper(
            context,
            onResult = { spokenText ->
                isListening = false
                if (spokenText.isNotBlank()) {
                    sendChatMessage(spokenText, autoSpeakReply = (selectedTab == MobileTab.CALL))
                }
            },
            onError = { errMsg ->
                isListening = false
                showBanner(errMsg.ifBlank { "Voice recognition standby" })
            }
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isListening = true
            showBanner("🎙️ Listening…")
            sttHelper.startListening()
        } else {
            showBanner("Microphone permission is needed for voice input")
        }
    }

    fun toggleVoiceRecognition() {
        if (isListening) {
            sttHelper.stopListening()
            isListening = false
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            isListening = true
            showBanner("🎙️ Listening…")
            sttHelper.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == MobileTab.CALL) {
            callSeconds = 0
            while (selectedTab == MobileTab.CALL) {
                delay(1000)
                callSeconds++
            }
        }
    }

    LaunchedEffect(serverIp) {
        SanctuaryNetwork.serverBaseUrl = SanctuaryNetwork.normalizeBaseUrl(serverIp)
        prefs.edit().putString("server_ip", serverIp).apply()
        refreshAllServerData()
    }

    LaunchedEffect(activeCard.id) {
        if (!vaultLocked) {
            SanctuaryNetwork.serverBaseUrl = SanctuaryNetwork.normalizeBaseUrl(serverIp)
            val preserved = activeConversationId.takeIf {
                it == "session_${activeCard.id}" || it.startsWith("thread_${activeCard.id}_")
            }
            refreshCardData(activeCard, preserved)
        }
    }

    // Refresh relevant server state immediately whenever switching tabs
    LaunchedEffect(selectedTab, activeCard.id, vaultLocked) {
        if (vaultLocked) return@LaunchedEffect
        when (selectedTab) {
            MobileTab.CHAT -> {
                val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                SanctuarySessionStore.reattachIfInflight(context, activeCard, convId)
                if (!isSending) {
                    val synced = SanctuaryNetwork.fetchChatHistory(convId)
                    if (synced.isNotEmpty() && synced != messages) {
                        SanctuarySessionStore.setConversationMessages(convId, synced)
                    }
                }
            }
            MobileTab.MOMENTS -> {
                galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                diaryEntries = SanctuaryNetwork.fetchDiaryEntries(activeCard.id)
            }
            MobileTab.DISCOVERY -> {
                val loaded = SanctuaryNetwork.fetchCards()
                if (loaded.isNotEmpty()) cards = loaded
            }
            MobileTab.PARTNER -> {
                SanctuaryNetwork.fetchPartnerStatus(activeCard.id)?.let { partnerStatus = it }
                SanctuaryNetwork.fetchRoleplayState(activeCard.id)?.let { rpState = it }
                hmbMemories = SanctuaryNetwork.fetchMemories(activeCard.id)
                val loras = SanctuaryNetwork.fetchLoras()
                if (loras.isNotEmpty()) installedLoras = loras
                serverHealth = SanctuaryNetwork.fetchHealth()
            }
            MobileTab.CALL -> Unit
        }
    }

    // Continuous cross-device sync (Chat + Moments + Partner, paused during active streaming or vault lock)
    LaunchedEffect(activeCard.id, activeConversationId, selectedTab, isSending, vaultLocked) {
        if (vaultLocked) return@LaunchedEffect
        while (true) {
            delay(3500)
            if (isSending || vaultLocked) continue
            when (selectedTab) {
                MobileTab.CHAT -> {
                    val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                    val updated = SanctuaryNetwork.fetchChatHistory(convId)
                    val hasPendingRender = messages.any { !it.renderJobId.isNullOrBlank() }
                    if (updated.isNotEmpty() && !hasPendingRender && updated != messages) {
                        SanctuarySessionStore.setConversationMessages(convId, updated)
                        galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                    }
                }
                MobileTab.MOMENTS -> {
                    val freshGallery = SanctuaryNetwork.fetchGallery(activeCard.id)
                    if (freshGallery != galleryItems) galleryItems = freshGallery
                    val freshDiaries = SanctuaryNetwork.fetchDiaryEntries(activeCard.id)
                    if (freshDiaries != diaryEntries) diaryEntries = freshDiaries
                }
                MobileTab.PARTNER -> {
                    serverHealth = SanctuaryNetwork.fetchHealth()
                }
                else -> Unit
            }
        }
    }

    SanctuaryAppTheme(themeMode = activeTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(getCompanionAtmosphereGradient(activeCard, activeSceneStage))
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { isDrawerOpen = true }) {
                                Text("☰", fontSize = 21.sp, color = Color.White)
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SanctuaryAvatar(
                                    card = activeCard,
                                    size = 34.dp,
                                    fontSize = 13,
                                    onAvatarZoom = { url, cap -> selectedImageForViewer = Pair(url, cap) }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.clickable { isDrawerOpen = true }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            activeCard.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (serverHealth.llmHealthy) Color(0xFF10B981) else Color(0xFFFBBF24))
                                        )
                                    }
                                    Text(
                                        if (serverHealth.llmHealthy) "🧠 ${serverHealth.llmEngine} · 64-Bit HMB"
                                        else if (serverHealth.online) "🏛️ Sanctuary v${serverHealth.version} · HMB64"
                                        else "📡 Connect to Sanctuary Server",
                                        fontSize = 10.sp,
                                        color = if (serverHealth.online) Color(0xFF34D399) else Color(0xFFFBBF24),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                coroutineScope.launch {
                                    refreshAllServerData()
                                    showBanner("🔄 Synced with Sanctuary HMB64")
                                }
                            }) {
                                Text("🔄", fontSize = 16.sp)
                            }
                            IconButton(onClick = {
                                coroutineScope.launch {
                                    if (serverHealth.vaultHasPin) {
                                        val (ok, msg) = SanctuaryNetwork.lockVault(null)
                                        if (ok) vaultLocked = true else showBanner(msg)
                                    } else {
                                        selectedTab = MobileTab.PARTNER
                                        partnerSubTab = 3
                                        showBanner("Set a Privacy PIN below to arm Vault Lock")
                                    }
                                }
                            }) {
                                Text("🔒", fontSize = 17.sp)
                            }
                            IconButton(onClick = {
                                selectedTab = MobileTab.PARTNER
                                partnerSubTab = 3
                            }) {
                                Text("⚙️", fontSize = 17.sp)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xCC090B12))
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = Color(0xE60B0E17)) {
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.DISCOVERY,
                            onClick = { selectedTab = MobileTab.DISCOVERY },
                            icon = { Text("✨", fontSize = 18.sp) },
                            label = { Text("Lounge", fontSize = 10.sp, maxLines = 1) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.CHAT,
                            onClick = { selectedTab = MobileTab.CHAT },
                            icon = { Text("💬", fontSize = 18.sp) },
                            label = { Text("Chat", fontSize = 10.sp, maxLines = 1) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.CALL,
                            onClick = { selectedTab = MobileTab.CALL },
                            icon = { Text("📞", fontSize = 18.sp) },
                            label = { Text("Call", fontSize = 10.sp, maxLines = 1) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.MOMENTS,
                            onClick = { selectedTab = MobileTab.MOMENTS },
                            icon = { Text("📸", fontSize = 18.sp) },
                            label = { Text("Moments", fontSize = 10.sp, maxLines = 1) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.PARTNER,
                            onClick = { selectedTab = MobileTab.PARTNER },
                            icon = { Text("💖", fontSize = 18.sp) },
                            label = { Text("Vault", fontSize = 10.sp, maxLines = 1) }
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 840.dp)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        if (activeTasks.isNotEmpty()) {
                            val topTask = activeTasks.values.lastOrNull()
                            if (topTask != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xCC161E34),
                                    border = BorderStroke(1.dp, Color(0x668B5CF6)),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF34D399),
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "${topTask.title} · Safe to leave app",
                                            fontSize = 11.sp,
                                            color = Color(0xFFC4B5FD),
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (statusBanner.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xD9192033),
                                border = BorderStroke(1.dp, Color(0x66EC4899)),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Text(
                                    text = statusBanner,
                                    fontSize = 12.sp,
                                    color = Color(0xFFF9A8D4),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        when (selectedTab) {
                            // ── 1. EXPLORE LOUNGE ─────────────────────────
                            MobileTab.DISCOVERY -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Text("🔥 Companion Lounge", fontSize = 21.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    Text("Sovereign local companions backed by 64-bit HMB.", fontSize = 12.sp, color = Color(0xFF94A3B8))
                                    Spacer(modifier = Modifier.height(10.dp))

                                    // 1-Click Sovereign Fantasy Character Forge
                                    Surface(
                                        shape = RoundedCornerShape(15.dp),
                                        color = Color(0x99161B26),
                                        border = BorderStroke(1.dp, Color(0x558B5CF6)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(
                                                    value = fantasyConceptInput,
                                                    onValueChange = { fantasyConceptInput = it },
                                                    placeholder = { Text("✨ 1-Click Fantasy Forge (Card + Lore + Portrait)…", fontSize = 12.sp, color = Color(0xFF94A3B8)) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = Color.Transparent,
                                                        unfocusedBorderColor = Color.Transparent,
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.White
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Button(
                                                    onClick = {
                                                        val concept = fantasyConceptInput.trim()
                                                        if (concept.isNotEmpty() && !isGeneratingFantasy) {
                                                            fantasyConceptInput = ""
                                                            showBanner("✨ Forging fantasy companion in background…")
                                                            SanctuarySessionStore.generateFantasy(context, concept, forgeRpMode)
                                                        }
                                                    },
                                                    enabled = !isGeneratingFantasy && fantasyConceptInput.isNotBlank(),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Text(if (isGeneratingFantasy) "…" else "Forge", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                val modes = listOf("FantasyRpg" to "⚔️ Fantasy RPG", "SlowBurn" to "🕯️ Slow-Burn", "DevotedPartner" to "❤️ Devoted", "SliceOfLife" to "☕ Cozy", "CardPure" to "🎴 Card-Pure")
                                                items(modes) { (mKey, mLabel) ->
                                                    val sel = forgeRpMode == mKey
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (sel) Color(0xFF8B5CF6) else Color(0x331E293B),
                                                        border = BorderStroke(1.dp, if (sel) Color(0xFFEC4899) else Color(0x22FFFFFF)),
                                                        modifier = Modifier.clickable { forgeRpMode = mKey }
                                                    ) {
                                                        Text(mLabel, fontSize = 10.5.sp, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = discoverySearch,
                                        onValueChange = { discoverySearch = it },
                                        placeholder = { Text("🔍 Search ${cards.size} companions…", fontSize = 13.sp, color = Color(0xFF64748B)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color(0xFF8B5CF6),
                                            unfocusedBorderColor = Color(0x22FFFFFF),
                                            focusedContainerColor = Color(0x66131825),
                                            unfocusedContainerColor = Color(0x55131825),
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    val tags = listOf("🔥 All", "🍆 Futa", "🦊 Kitsune & Neko", "🧛‍♀️ Vampire & Demon", "🐉 Dragon", "🧝‍♀️ Elf & Siren", "👽 Sci-Fi", "👯‍♀️ Twins", "🔧 Human")
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(tags) { tag ->
                                            val isSel = tag == discoveryFilter
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSel) Color(0xFF8B5CF6) else Color(0x44161B26),
                                                border = BorderStroke(1.dp, if (isSel) Color(0xFFEC4899) else Color(0x28FFFFFF)),
                                                modifier = Modifier.clickable { discoveryFilter = tag }
                                            ) {
                                                Text(
                                                    tag,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    val filteredCards = remember(cards, discoveryFilter, discoverySearch) {
                                        val q = discoverySearch.trim().lowercase()
                                        cards.filter { c ->
                                            val arch = getCompanionArchetype(c)
                                            val catOk = when (discoveryFilter) {
                                                "🍆 Futa" -> arch.key == "futa"
                                                "🦊 Kitsune & Neko" -> arch.key == "kemono"
                                                "🧛‍♀️ Vampire & Demon" -> arch.key == "demon"
                                                "🐉 Dragon" -> arch.key == "dragon"
                                                "🧝‍♀️ Elf & Siren" -> arch.key == "mythic"
                                                "👽 Sci-Fi" -> arch.key == "scifi"
                                                "👯‍♀️ Twins" -> arch.key == "twins"
                                                "🔧 Human" -> arch.key == "human"
                                                else -> true
                                            }
                                            val searchOk = q.isEmpty() ||
                                                c.name.lowercase().contains(q) ||
                                                c.tagline.lowercase().contains(q) ||
                                                c.description.lowercase().contains(q)
                                            catOk && searchOk
                                        }
                                    }

                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(bottom = 12.dp)
                                    ) {
                                        items(filteredCards, key = { it.id }) { card ->
                                            val arch = getCompanionArchetype(card)
                                            Surface(
                                                shape = RoundedCornerShape(18.dp),
                                                color = Color(0xD9131825),
                                                border = BorderStroke(1.dp, Color(0x24FFFFFF)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        SanctuaryAvatar(
                                                            card = card,
                                                            size = 48.dp,
                                                            fontSize = 18,
                                                            onAvatarZoom = { url, cap -> selectedImageForViewer = Pair(url, cap) }
                                                        )
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Text(card.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                                                if (card.hasActiveChat) {
                                                                    Spacer(modifier = Modifier.width(6.dp))
                                                                    Surface(
                                                                        shape = RoundedCornerShape(999.dp),
                                                                        color = Color(0x44EC4899),
                                                                        border = BorderStroke(1.dp, Color(0x88EC4899))
                                                                    ) {
                                                                        Text("💬 Active · ${card.userMessageCount}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBCFE8), modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                                                    }
                                                                }
                                                            }
                                                            Text(card.tagline, fontSize = 12.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            Spacer(modifier = Modifier.height(4.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(999.dp),
                                                                color = arch.accent.copy(alpha = 0.16f),
                                                                border = BorderStroke(1.dp, arch.accent.copy(alpha = 0.45f))
                                                            ) {
                                                                Text(arch.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = arch.accent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    Text(
                                                        text = card.description.ifBlank { "Private sovereign companion stored natively in 64-bit HMB." },
                                                        fontSize = 12.5.sp,
                                                        color = Color(0xFFCBD5E1),
                                                        lineHeight = 18.sp,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                        Button(
                                                            onClick = {
                                                                activeCard = card
                                                                selectedTab = MobileTab.CHAT
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Text("💬 Chat Now", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                activeCard = card
                                                                selectedTab = MobileTab.CALL
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                            shape = RoundedCornerShape(12.dp),
                                                            border = BorderStroke(1.dp, Color(0xFFEC4899))
                                                        ) {
                                                            Text("📞 Call", fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), fontSize = 13.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // ── 2. PRIVATE STREAMING CHAT ─────────────────
                            MobileTab.CHAT -> {
                                val listState = rememberLazyListState()
                                LaunchedEffect(messages.size, streamingReply) {
                                    val count = messages.size + if (streamingReply != null) 1 else 0
                                    if (count > 0) listState.animateScrollToItem(count - 1)
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .imePadding()
                                ) {
                                    // Slim RP Craft + Thread + Style + Continue + Director OOC + Selfie bar
                                    val activeThreadTitle = cardThreads.find { it.id == activeConversationId }?.title ?: "Main Story"
                                    val styleLabels = listOf(
                                        "VividNovel" to "✍️ Vivid",
                                        "ActionRpg" to "⚔️ Action",
                                        "SlowBurnProse" to "🕯️ Slow-Burn",
                                        "SnappyChat" to "⚡ Snappy",
                                        "Unchained" to "🔥 Unchained"
                                    )
                                    val activeStyleLabel = styleLabels.find { it.first == rpState.writingStyle }?.second ?: "✍️ Vivid"

                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x388B5CF6),
                                                border = BorderStroke(1.dp, Color(0x77C084FC)),
                                                modifier = Modifier.clickable {
                                                    coroutineScope.launch {
                                                        cardThreads = SanctuaryNetwork.fetchThreads(activeCard.id)
                                                        showThreadPicker = true
                                                    }
                                                }
                                            ) {
                                                Text("📖 $activeThreadTitle ▾", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x33EC4899),
                                                border = BorderStroke(1.dp, Color(0x66EC4899)),
                                                modifier = Modifier.clickable {
                                                    val idx = styleLabels.indexOfFirst { it.first == rpState.writingStyle }.coerceAtLeast(0)
                                                    val next = styleLabels[(idx + 1) % styleLabels.size]
                                                    rpState = rpState.copy(writingStyle = next.first)
                                                    coroutineScope.launch {
                                                        SanctuaryNetwork.saveRoleplayConfig(activeCard.id, rpState.mode, writingStyle = next.first)
                                                        showBanner("Style: ${next.second}")
                                                    }
                                                }
                                            ) {
                                                Text(activeStyleLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF9A8D4), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x3010B981),
                                                border = BorderStroke(1.dp, Color(0x6610B981)),
                                                modifier = Modifier.clickable {
                                                    if (!isSending) {
                                                        showBanner("▶ Continuing narration…")
                                                        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                        val ooc = directorNoteInput.trim().takeIf { it.isNotEmpty() }
                                                        if (ooc != null) directorNoteInput = ""
                                                        SanctuarySessionStore.continueNarration(context, activeCard, convId, ooc, rpState.writingStyle)
                                                    }
                                                }
                                            ) {
                                                Text("▶ Continue", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA7F3D0), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = if (showDirectorBar) Color(0x66EC4899) else Color(0x28FFFFFF),
                                                border = BorderStroke(1.dp, if (showDirectorBar) Color(0xFFEC4899) else Color(0x33FFFFFF)),
                                                modifier = Modifier.clickable { showDirectorBar = !showDirectorBar }
                                            ) {
                                                Text("🎬 OOC", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x338B5CF6),
                                                border = BorderStroke(1.dp, Color(0x668B5CF6)),
                                                modifier = Modifier.clickable {
                                                    showBanner("📷 Generating local selfie in background…")
                                                    val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                    SanctuarySessionStore.requestSelfie(context, activeCard, convId, "", rpState.location.ifBlank { activeSceneStage })
                                                }
                                            ) {
                                                Text("📷 Selfie", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x22FFFFFF),
                                                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                                modifier = Modifier.clickable { confirmResetOpen = true }
                                            ) {
                                                Text("🧹 Reset", fontSize = 11.sp, color = Color(0xFFCBD5E1), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                    }

                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        itemsIndexed(messages) { idx, msg ->
                                            val isLastAssistant = idx == messages.lastIndex && msg.role == "assistant"
                                            val msgVoiceKey = "${activeConversationId}_${msg.id ?: idx}"
                                            val isThisLoading = voiceState.isLoading && voiceState.activeKey == msgVoiceKey
                                            val isThisPlaying = voiceState.isPlaying && voiceState.activeKey == msgVoiceKey
                                            ChatBubble(
                                                msg = msg,
                                                partnerName = activeCard.name,
                                                isLastAssistant = isLastAssistant,
                                                isVoiceLoading = isThisLoading,
                                                isVoicePlaying = isThisPlaying,
                                                onImageClick = { url, cap -> selectedImageForViewer = Pair(url, cap) },
                                                onPlayVoice = { text ->
                                                    audioHelper.toggleNeuralVoice(msgVoiceKey, text, activeCard.id, activeCard.voiceModel)
                                                },
                                                onRegenerate = {
                                                    if (!isSending) {
                                                        showBanner("↻ Generating new swipe take…")
                                                        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                        val ooc = directorNoteInput.trim().takeIf { it.isNotEmpty() }
                                                        if (ooc != null) directorNoteInput = ""
                                                        SanctuarySessionStore.regenerateLastReply(context, activeCard, convId, ooc, rpState.writingStyle)
                                                    }
                                                },
                                                onSwipe = { msgId, targetIdx ->
                                                    coroutineScope.launch {
                                                        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                        if (SanctuaryNetwork.selectSwipe(msgId, targetIdx)) {
                                                            val synced = SanctuaryNetwork.fetchChatHistory(convId)
                                                            if (synced.isNotEmpty()) SanctuarySessionStore.setConversationMessages(convId, synced)
                                                        }
                                                    }
                                                },
                                                onFork = { target ->
                                                    val id = target.id ?: return@ChatBubble
                                                    coroutineScope.launch {
                                                        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                        val newConv = SanctuaryNetwork.forkThread(convId, activeCard.id, id)
                                                        if (newConv != null) {
                                                            refreshCardData(activeCard, newConv)
                                                            showBanner("🌿 Branched into new story timeline!")
                                                        }
                                                    }
                                                },
                                                onEdit = { editingMessage = it },
                                                onDelete = { target ->
                                                    val id = target.id ?: return@ChatBubble
                                                    coroutineScope.launch {
                                                        val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                        if (SanctuaryNetwork.deleteMessage(id)) {
                                                            SanctuarySessionStore.updateConversationMessages(convId) { list -> list.filterNot { it.id == id } }
                                                            showBanner("Message removed")
                                                        }
                                                    }
                                                }
                                            )
                                        }

                                        if (streamingReply != null) {
                                            item(key = "streaming_bubble") {
                                                ChatBubble(
                                                    msg = ChatMessageItem(
                                                        role = "assistant",
                                                        content = streamingReply.ifBlank { "*thinking privately on your hardware…*" }
                                                    ),
                                                    partnerName = activeCard.name,
                                                    isStreaming = true
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    ) {
                                        val suggestions = listOf(
                                            "*Hug her gently*",
                                            "*Lean in close & tease*",
                                            "📷 Can you send me a cute selfie?",
                                            "*Hold her hand*",
                                            "🥐 How was your day?"
                                        )
                                        items(suggestions) { chip ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0x441E293B),
                                                border = BorderStroke(1.dp, Color(0x38EC4899)),
                                                modifier = Modifier.clickable { sendChatMessage(chip) }
                                            ) {
                                                Text(chip, fontSize = 11.sp, color = Color(0xFFE2E8F0), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    if (showDirectorBar) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0x388B5CF6),
                                            border = BorderStroke(1.dp, Color(0x66C084FC)),
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("🎬 OOC", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFDDD6FE))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                OutlinedTextField(
                                                    value = directorNoteInput,
                                                    onValueChange = { directorNoteInput = it },
                                                    placeholder = { Text("Secret scene direction for next turn…", fontSize = 11.5.sp, color = Color(0xFFCBD5E1)) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = Color.Transparent,
                                                        unfocusedBorderColor = Color.Transparent,
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.White
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    // Compact Floating Glass Composer
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = Color(0xE0131825),
                                        border = BorderStroke(1.dp, Color(0x508B5CF6)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { isGiftSheetOpen = true }, modifier = Modifier.size(38.dp)) {
                                                Text("🎁", fontSize = 17.sp)
                                            }
                                            IconButton(
                                                onClick = { toggleVoiceRecognition() },
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Text(if (isListening) "🔴" else "🎙️", fontSize = 17.sp)
                                            }
                                            OutlinedTextField(
                                                value = textInput,
                                                onValueChange = { textInput = it },
                                                placeholder = { Text(if (isListening) "Listening…" else "Message ${activeCard.name}…", color = Color(0xFF94A3B8), fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                maxLines = 4,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onPreviewKeyEvent { ev ->
                                                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter && !ev.isShiftPressed) {
                                                            sendChatMessage(textInput)
                                                            true
                                                        } else false
                                                    },
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = Color.Transparent,
                                                    unfocusedBorderColor = Color.Transparent,
                                                    focusedContainerColor = Color.Transparent,
                                                    unfocusedContainerColor = Color.Transparent,
                                                    focusedTextColor = Color.White,
                                                    unfocusedTextColor = Color.White
                                                )
                                            )
                                            Button(
                                                onClick = { sendChatMessage(textInput) },
                                                enabled = !isSending && textInput.isNotBlank(),
                                                shape = RoundedCornerShape(18.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Text("Send", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            // ── 3. SOVEREIGN VOICE CALL ───────────────────
                            MobileTab.CALL -> {
                                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                                val pulseScale by infiniteTransition.animateFloat(
                                    initialValue = 1f,
                                    targetValue = 1.15f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(1200, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "pulseScale"
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Brush.verticalGradient(listOf(Color(0xCC1E1B4B), Color(0xCC0F172A), Color(0xE6090B12))))
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(activeCard.name, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "🔒 Sovereign Offline Call · ${String.format("%02d:%02d", callSeconds / 60, callSeconds % 60)}",
                                            fontSize = 12.5.sp,
                                            color = Color(0xFF34D399)
                                        )
                                    }

                                    Box(contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier.size(156.dp).scale(pulseScale).clip(CircleShape).background(Color(0x33EC4899))
                                        )
                                        SanctuaryAvatar(
                                            card = activeCard,
                                            size = 114.dp,
                                            fontSize = 40,
                                            onAvatarZoom = { url, cap -> selectedImageForViewer = Pair(url, cap) }
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        listOf(14, 28, 40, 26, 46, 22, 34, 18).forEach { h ->
                                            Box(
                                                modifier = Modifier.width(5.dp).height(h.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFF472B6))
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0x99131825),
                                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = (streamingReply ?: messages.lastOrNull { it.role == "assistant" }?.content ?: "Tap 🗣️ to speak privately…").take(180),
                                            fontSize = 13.sp,
                                            color = Color(0xFFE2E8F0),
                                            fontStyle = FontStyle.Italic,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                isCallMuted = !isCallMuted
                                                if (isCallMuted) audioHelper.stop()
                                            },
                                            modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0x33FFFFFF))
                                        ) {
                                            Text(if (isCallMuted) "🔇" else "🔊", fontSize = 21.sp)
                                        }
                                        IconButton(
                                            onClick = { toggleVoiceRecognition() },
                                            modifier = Modifier.size(70.dp).clip(CircleShape).background(if (isListening) Color(0xFFEC4899) else Color(0xFF8B5CF6))
                                        ) {
                                            Text(if (isListening) "🔴" else "🗣️", fontSize = 26.sp)
                                        }
                                        IconButton(
                                            onClick = {
                                                audioHelper.stop()
                                                selectedTab = MobileTab.CHAT
                                            },
                                            modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0xFFE11D48))
                                        ) {
                                            Text("✕", fontSize = 20.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // ── 4. MOMENTS & SECRET DIARY ─────────────────
                            MobileTab.MOMENTS -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("📸 Private Vault", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                onClick = { momentsSubTab = 0 },
                                                colors = ButtonDefaults.buttonColors(containerColor = if (momentsSubTab == 0) Color(0xFF8B5CF6) else Color(0x44161B26)),
                                                shape = RoundedCornerShape(11.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) { Text("Photos", fontSize = 11.5.sp) }
                                            Button(
                                                onClick = { momentsSubTab = 1 },
                                                colors = ButtonDefaults.buttonColors(containerColor = if (momentsSubTab == 1) Color(0xFFEC4899) else Color(0x44161B26)),
                                                shape = RoundedCornerShape(11.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) { Text("Diary", fontSize = 11.5.sp) }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    if (momentsSubTab == 0) {
                                        if (galleryItems.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text("📸", fontSize = 44.sp)
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    Text("No moments saved for ${activeCard.name} yet.", color = Color(0xFF94A3B8), fontSize = 13.5.sp)
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Button(
                                                        onClick = {
                                                            showBanner("📷 Generating local selfie in background…")
                                                            val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                                                            SanctuarySessionStore.requestSelfie(context, activeCard, convId, "", activeSceneStage)
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                    ) {
                                                        Text("📷 Generate Selfie Now")
                                                    }
                                                }
                                            }
                                        } else {
                                            LazyVerticalGrid(
                                                columns = GridCells.Fixed(2),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                items(galleryItems, key = { it.id }) { item ->
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = Color(0xFF131825),
                                                        border = BorderStroke(1.dp, Color(0x3AEC4899)),
                                                        modifier = Modifier.clickable { selectedImageForViewer = Pair(item.imageUrl, item.caption) }
                                                    ) {
                                                        Column {
                                                            AsyncImage(
                                                                model = item.imageUrl,
                                                                contentDescription = item.caption,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxWidth().height(170.dp)
                                                            )
                                                            Text(item.caption, fontSize = 11.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        if (diaryEntries.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text("📖 No secret diary entries logged yet.", color = Color(0xFF94A3B8), fontSize = 14.sp)
                                            }
                                        } else {
                                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                items(diaryEntries) { entry ->
                                                    Surface(
                                                        shape = RoundedCornerShape(16.dp),
                                                        color = Color(0xD9131825),
                                                        border = BorderStroke(1.dp, Color(0x388B5CF6)),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Column(modifier = Modifier.padding(14.dp)) {
                                                            Text("📖 ${activeCard.name}'s Diary", fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), fontSize = 13.sp)
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text(entry, fontSize = 13.sp, color = Color(0xFFE2E8F0), lineHeight = 20.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // ── 5. PARTNER, HMB MEMORY, PROFILE & VAULT ───
                            MobileTab.PARTNER -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Scrollable sub-tab pills
                                    val subTabs = listOf("💖 Bond", "🧠 HMB64", "👤 Profile", "⚙️ Vault")
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                                    ) {
                                        itemsIndexed(subTabs) { idx, label ->
                                            val sel = partnerSubTab == idx
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (sel) Color(0xFF8B5CF6) else Color(0x44131825),
                                                border = BorderStroke(1.dp, if (sel) Color(0xFFEC4899) else Color(0x22FFFFFF)),
                                                modifier = Modifier.clickable { partnerSubTab = idx }
                                            ) {
                                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        when (partnerSubTab) {
                                            0 -> {
                                                // Bond, 4 Moods, Wardrobe, Voice, Theme
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = Color(0xD9131825),
                                                    border = BorderStroke(1.dp, Color(0x44EC4899)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        SanctuaryAvatar(
                                                            card = activeCard,
                                                            size = 50.dp,
                                                            fontSize = 19,
                                                            onAvatarZoom = { url, cap -> selectedImageForViewer = Pair(url, cap) }
                                                        )
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column {
                                                            Text(activeCard.name, fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 16.sp)
                                                            Text(partnerStatus.stage, fontSize = 11.5.sp, color = Color(0xFFCBD5E1))
                                                            Text("✨ ${partnerStatus.currentActivity}", fontSize = 12.sp, color = Color(0xFFF472B6), fontWeight = FontWeight.SemiBold)
                                                        }
                                                    }
                                                }

                                                Text("⚔️ Roleplay Mode & Scene Brain (${rpState.affectMood})", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    val rpModes = listOf(
                                                        "FantasyRpg" to "⚔️ Fantasy RPG",
                                                        "SlowBurn" to "🕯️ Slow-Burn",
                                                        "DevotedPartner" to "❤️ Devoted",
                                                        "SliceOfLife" to "☕ Slice of Life",
                                                        "CardPure" to "🎴 Card-Pure"
                                                    )
                                                    items(rpModes) { (mKey, mLabel) ->
                                                        val sel = rpState.mode == mKey
                                                        Surface(
                                                            shape = RoundedCornerShape(11.dp),
                                                            color = if (sel) Color(0xFF8B5CF6) else Color(0x441E2436),
                                                            border = BorderStroke(1.dp, if (sel) Color(0xFFEC4899) else Color(0x26FFFFFF)),
                                                            modifier = Modifier.clickable {
                                                                rpState = rpState.copy(mode = mKey)
                                                                coroutineScope.launch {
                                                                    SanctuaryNetwork.saveRoleplayConfig(activeCard.id, mKey, rpState.writingStyle, rpState.authorsNote, rpState.location, rpState.activity)
                                                                    SanctuaryNetwork.fetchPartnerStatus(activeCard.id)?.let { partnerStatus = it }
                                                                    showBanner("RP Mode: $mLabel")
                                                                }
                                                            }
                                                        ) {
                                                            Text(mLabel, fontSize = 11.5.sp, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                        }
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = rpState.location,
                                                    onValueChange = { rpState = rpState.copy(location = it) },
                                                    placeholder = { Text("Scene location (e.g. Moonspire Tavern)…", color = Color(0xFF64748B)) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = rpState.authorsNote,
                                                    onValueChange = { rpState = rpState.copy(authorsNote = it) },
                                                    placeholder = { Text("Depth-injected Author's Note (pinned near chat end)…", color = Color(0xFF64748B)) },
                                                    maxLines = 3,
                                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = {
                                                            coroutineScope.launch {
                                                                if (SanctuaryNetwork.saveRoleplayConfig(activeCard.id, rpState.mode, rpState.writingStyle, rpState.authorsNote, rpState.location, rpState.activity)) {
                                                                    showBanner("💾 Saved Fantasy RP Brain!")
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                    ) { Text("💾 Save RP", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                                    OutlinedButton(
                                                        onClick = {
                                                            coroutineScope.launch {
                                                                showBanner("📜 Distilling chapter into .hmb…")
                                                                val (_, msg) = SanctuaryNetwork.summarizeChapter(activeCard.id)
                                                                SanctuaryNetwork.fetchRoleplayState(activeCard.id)?.let { rpState = it }
                                                                showBanner(msg)
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(12.dp),
                                                        border = BorderStroke(1.dp, Color(0xFF8B5CF6))
                                                    ) { Text("📜 Summarize (${rpState.chapterCount})", fontSize = 11.5.sp, color = Color(0xFFDDD6FE)) }
                                                }
                                                if (rpState.rollingSummary.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color(0x440F172A),
                                                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(rpState.rollingSummary, fontSize = 11.5.sp, color = Color(0xFFCBD5E1), lineHeight = 16.sp, modifier = Modifier.padding(10.dp))
                                                    }
                                                }

                                                Text("Active Mood", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                                val moods = listOf(
                                                    "CozyCaring" to "🥐 Cozy Caring",
                                                    "PlayfulWitty" to "😉 Playful Witty",
                                                    "PassionateIntimate" to "🔥 Passionate",
                                                    "LoyalProtective" to "🛡️ Protective"
                                                )
                                                moods.chunked(2).forEach { pair ->
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        pair.forEach { (key, label) ->
                                                            val sel = partnerStatus.activeMood == key
                                                            Button(
                                                                onClick = {
                                                                    coroutineScope.launch {
                                                                        if (SanctuaryNetwork.setPartnerMood(key, activeCard.id)) {
                                                                            partnerStatus = partnerStatus.copy(activeMood = key)
                                                                            showBanner("Mood set to $label")
                                                                        }
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                shape = RoundedCornerShape(12.dp),
                                                                colors = ButtonDefaults.buttonColors(
                                                                    containerColor = if (sel) Color(0xFF8B5CF6) else Color(0xFF1E2436)
                                                                )
                                                            ) { Text(label, fontSize = 12.sp, maxLines = 1) }
                                                        }
                                                    }
                                                }

                                                Text("Wardrobe & Selfie Attire", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                                if (wardrobePresets.isNotEmpty()) {
                                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        items(wardrobePresets) { preset ->
                                                            val isSel = customOutfitText.equals(preset.promptDescription, ignoreCase = true)
                                                            Surface(
                                                                shape = RoundedCornerShape(12.dp),
                                                                color = if (isSel) Color(0xFFEC4899) else Color(0x441E2436),
                                                                border = BorderStroke(1.dp, if (isSel) Color(0xFFF9A8D4) else Color(0x26FFFFFF)),
                                                                modifier = Modifier.clickable {
                                                                    coroutineScope.launch {
                                                                        if (SanctuaryNetwork.selectPresetOutfit(preset.id, activeCard.id)) {
                                                                            customOutfitText = preset.promptDescription
                                                                            showBanner("Outfit: ${preset.name}")
                                                                        }
                                                                    }
                                                                }
                                                            ) {
                                                                Text(preset.name, fontSize = 11.5.sp, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = customOutfitText,
                                                    onValueChange = { customOutfitText = it },
                                                    placeholder = { Text("Custom outfit description…", color = Color(0xFF64748B)) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = Color(0xFF8B5CF6),
                                                        unfocusedBorderColor = Color(0x28FFFFFF),
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.White
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Button(
                                                    onClick = {
                                                        if (customOutfitText.isNotBlank()) {
                                                            coroutineScope.launch {
                                                                if (SanctuaryNetwork.setCustomOutfit(customOutfitText.trim(), activeCard.id)) {
                                                                    showBanner("👗 Saved outfit!")
                                                                }
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                ) { Text("Apply Outfit 👗", fontWeight = FontWeight.Bold) }

                                                Text("Offline Neural Voice (${activeCard.voiceModel})", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                                val voices = if (availableVoices.isNotEmpty()) {
                                                    availableVoices.map { it.id to it.name }
                                                } else {
                                                    listOf("af_heart" to "Heart", "af_bella" to "Bella", "af_sarah" to "Sarah", "af_nicole" to "Nicole", "af_sky" to "Sky", "bf_emma" to "Emma", "am_adam" to "Adam")
                                                }
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    items(voices) { (vid, vlabel) ->
                                                        val sel = activeCard.voiceModel == vid
                                                        Surface(
                                                            shape = RoundedCornerShape(11.dp),
                                                            color = if (sel) Color(0xFF8B5CF6) else Color(0x441E2436),
                                                            border = BorderStroke(1.dp, if (sel) Color(0xFFEC4899) else Color(0x22FFFFFF)),
                                                            modifier = Modifier.clickable {
                                                                val updated = activeCard.copy(voiceModel = vid)
                                                                activeCard = updated
                                                                cards = cards.map { if (it.id == updated.id) updated else it }
                                                                coroutineScope.launch {
                                                                    SanctuaryNetwork.saveCard(updated)
                                                                    audioHelper.playNeuralVoiceAsync(
                                                                        text = "Hey, it's ${updated.name}, speaking offline from Sanctuary.",
                                                                        cardId = updated.id,
                                                                        voiceModel = vid,
                                                                        messageKey = "preview_${updated.id}_$vid"
                                                                    )
                                                                    showBanner("🎙️ Voice set to $vlabel")
                                                                }
                                                            }
                                                        ) {
                                                            Text("🔊 $vlabel", fontSize = 12.sp, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                        }
                                                    }
                                                }

                                                // 🎨 Dual-LoRA & Diffusion Trigger Controls
                                                Surface(
                                                    shape = RoundedCornerShape(15.dp),
                                                    color = Color(0xD9131825),
                                                    border = BorderStroke(1.dp, Color(0x448B5CF6)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text("🎨 LoRA Style & Triggers (${activeCard.name})", fontWeight = FontWeight.Bold, color = Color(0xFFC084FC), fontSize = 14.sp)
                                                        val compatLoras = installedLoras.filter { it.compatible }
                                                        val loraChoices = listOf<LoraInfoMobile?>(null) + (if (compatLoras.isNotEmpty()) compatLoras else installedLoras)

                                                        Text("Primary LoRA (${activeCard.loraModel ?: "None"}) · ${String.format("%.2f", activeCard.loraWeight)}", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            items(loraChoices) { item ->
                                                                val sel = (item == null && activeCard.loraModel.isNullOrBlank()) ||
                                                                    (item != null && item.fileName.equals(activeCard.loraModel, ignoreCase = true))
                                                                Surface(
                                                                    shape = RoundedCornerShape(10.dp),
                                                                    color = if (sel) Color(0xFF8B5CF6) else Color(0x441E2436),
                                                                    border = BorderStroke(1.dp, if (sel) Color(0xFFEC4899) else Color(0x26FFFFFF)),
                                                                    modifier = Modifier.clickable {
                                                                        val nextTrig = if (item != null && loraTriggersInput.isBlank() && item.suggestedTriggerWords.isNotBlank()) item.suggestedTriggerWords else loraTriggersInput
                                                                        loraTriggersInput = nextTrig
                                                                        activeCard = activeCard.copy(
                                                                            loraModel = item?.fileName,
                                                                            loraWeight = item?.defaultWeight ?: activeCard.loraWeight,
                                                                            loraTriggers = nextTrig.ifBlank { null }
                                                                        )
                                                                    }
                                                                ) {
                                                                    Text(item?.name ?: "None", fontSize = 11.sp, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                                                }
                                                            }
                                                        }
                                                        if (!activeCard.loraModel.isNullOrBlank()) {
                                                            Slider(
                                                                value = activeCard.loraWeight.coerceIn(0.1f, 1.5f),
                                                                onValueChange = { v -> activeCard = activeCard.copy(loraWeight = (v * 20f).roundToInt() / 20f) },
                                                                valueRange = 0.1f..1.5f,
                                                                colors = SliderDefaults.colors(thumbColor = Color(0xFFEC4899), activeTrackColor = Color(0xFF8B5CF6))
                                                            )
                                                        }

                                                        Text("Secondary LoRA (${activeCard.secondaryLoraModel ?: "None"}) · ${String.format("%.2f", activeCard.secondaryLoraWeight)}", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            items(loraChoices) { item ->
                                                                val sel = (item == null && activeCard.secondaryLoraModel.isNullOrBlank()) ||
                                                                    (item != null && item.fileName.equals(activeCard.secondaryLoraModel, ignoreCase = true))
                                                                Surface(
                                                                    shape = RoundedCornerShape(10.dp),
                                                                    color = if (sel) Color(0xFFEC4899) else Color(0x441E2436),
                                                                    border = BorderStroke(1.dp, if (sel) Color(0xFFF9A8D4) else Color(0x26FFFFFF)),
                                                                    modifier = Modifier.clickable {
                                                                        activeCard = activeCard.copy(
                                                                            secondaryLoraModel = item?.fileName,
                                                                            secondaryLoraWeight = item?.defaultWeight ?: activeCard.secondaryLoraWeight
                                                                        )
                                                                    }
                                                                ) {
                                                                    Text(item?.name ?: "None", fontSize = 11.sp, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                                                }
                                                            }
                                                        }
                                                        if (!activeCard.secondaryLoraModel.isNullOrBlank()) {
                                                            Slider(
                                                                value = activeCard.secondaryLoraWeight.coerceIn(0.1f, 1.5f),
                                                                onValueChange = { v -> activeCard = activeCard.copy(secondaryLoraWeight = (v * 20f).roundToInt() / 20f) },
                                                                valueRange = 0.1f..1.5f,
                                                                colors = SliderDefaults.colors(thumbColor = Color(0xFF8B5CF6), activeTrackColor = Color(0xFFEC4899))
                                                            )
                                                        }

                                                        OutlinedTextField(
                                                            value = loraTriggersInput,
                                                            onValueChange = {
                                                                loraTriggersInput = it
                                                                activeCard = activeCard.copy(loraTriggers = it.trim().ifBlank { null })
                                                            },
                                                            placeholder = { Text("LoRA trigger words (comma separated)…", fontSize = 12.sp, color = Color(0xFF64748B)) },
                                                            singleLine = true,
                                                            colors = OutlinedTextFieldDefaults.colors(
                                                                focusedBorderColor = Color(0xFF8B5CF6),
                                                                unfocusedBorderColor = Color(0x28FFFFFF),
                                                                focusedTextColor = Color.White,
                                                                unfocusedTextColor = Color.White
                                                            ),
                                                            modifier = Modifier.fillMaxWidth()
                                                        )

                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text("Auto-Match Context LoRAs", fontSize = 12.5.sp, color = Color(0xFFCBD5E1))
                                                            Switch(
                                                                checked = activeCard.autoMatchLoras,
                                                                onCheckedChange = { activeCard = activeCard.copy(autoMatchLoras = it) }
                                                            )
                                                        }

                                                        Button(
                                                            onClick = {
                                                                val updated = activeCard.copy(loraTriggers = loraTriggersInput.trim().ifBlank { null })
                                                                activeCard = updated
                                                                cards = cards.map { if (it.id == updated.id) updated else it }
                                                                coroutineScope.launch {
                                                                    if (SanctuaryNetwork.saveCard(updated)) {
                                                                        showBanner("🎨 Saved LoRA config for ${updated.name}!")
                                                                    } else {
                                                                        showBanner("Could not save LoRA config")
                                                                    }
                                                                }
                                                            },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(12.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                        ) { Text("💾 Save LoRA Config", fontWeight = FontWeight.Bold) }
                                                    }
                                                }

                                                Text("Glass Theme", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(onClick = { activeTheme = SanctuaryTheme.MIDNIGHT }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))) { Text("Midnight", fontSize = 11.sp) }
                                                    Button(onClick = { activeTheme = SanctuaryTheme.CYBERPUNK }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))) { Text("Cyber", fontSize = 11.sp) }
                                                    Button(onClick = { activeTheme = SanctuaryTheme.CRIMSON_ROSE }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))) { Text("Rose", fontSize = 11.sp) }
                                                }
                                            }

                                            1 -> {
                                                // 64-Bit HMB Cognitive Memory Vault + Semantic Search
                                                Text("🧠 64-Bit HMB Cognitive Vault", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 17.sp)
                                                Text("Native 64-bit HAVENMEM binary memory with 128-dim semantic recall for ${activeCard.name}.", fontSize = 12.sp, color = Color(0xFF94A3B8))

                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    val cats = listOf("EMOTIONAL", "CORE_IDENTITY", "SEMANTIC", "EPISODIC")
                                                    items(cats) { cat ->
                                                        val sel = newMemoryCategory == cat
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (sel) Color(0xFF8B5CF6) else Color(0x441E2436),
                                                            modifier = Modifier.clickable { newMemoryCategory = cat }
                                                        ) {
                                                            Text(cat, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                                        }
                                                    }
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    OutlinedTextField(
                                                        value = newMemoryText,
                                                        onValueChange = { newMemoryText = it },
                                                        placeholder = { Text("Commit permanent HMB anchor…", fontSize = 12.5.sp, color = Color(0xFF64748B)) },
                                                        singleLine = true,
                                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Button(
                                                        onClick = {
                                                            val fact = newMemoryText.trim()
                                                            if (fact.isNotEmpty()) {
                                                                coroutineScope.launch {
                                                                    if (SanctuaryNetwork.addMemory(activeCard.id, fact, newMemoryCategory)) {
                                                                        newMemoryText = ""
                                                                        hmbMemories = SanctuaryNetwork.fetchMemories(activeCard.id)
                                                                        serverHealth = SanctuaryNetwork.fetchHealth()
                                                                        showBanner("🧠 Committed to 64-bit HMB!")
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                        shape = RoundedCornerShape(12.dp)
                                                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    OutlinedTextField(
                                                        value = hmbSearchQuery,
                                                        onValueChange = { hmbSearchQuery = it },
                                                        placeholder = { Text("🔎 Semantic vector recall…", fontSize = 12.5.sp, color = Color(0xFF64748B)) },
                                                        singleLine = true,
                                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFEC4899), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Button(
                                                        onClick = {
                                                            val q = hmbSearchQuery.trim()
                                                            if (q.isEmpty()) hmbSearchHits = null
                                                            else coroutineScope.launch {
                                                                hmbSearchHits = SanctuaryNetwork.searchHmb(q, activeCard.id)
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                                                        shape = RoundedCornerShape(12.dp)
                                                    ) { Text("Find", fontWeight = FontWeight.Bold) }
                                                }

                                                val hits = hmbSearchHits
                                                if (hits != null) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Text("Semantic Matches (${hits.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC))
                                                        TextButton(onClick = { hmbSearchHits = null; hmbSearchQuery = "" }) { Text("Clear", color = Color(0xFFF472B6), fontSize = 12.sp) }
                                                    }
                                                    if (hits.isEmpty()) {
                                                        Text("No vector matches found.", fontSize = 12.5.sp, color = Color(0xFF94A3B8))
                                                    } else {
                                                        hits.forEach { hit ->
                                                            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xCC131825), border = BorderStroke(1.dp, Color(0x4438BDF8)), modifier = Modifier.fillMaxWidth()) {
                                                                Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                    Column(modifier = Modifier.weight(1f)) {
                                                                        Text("[${hit.category}]", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC084FC))
                                                                        Text(hit.content, fontSize = 12.5.sp, color = Color(0xFFE2E8F0))
                                                                    }
                                                                    Text("sim ${String.format("%.2f", hit.similarity)}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC))
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else if (hmbMemories.isEmpty()) {
                                                    Text("No saved memories for ${activeCard.name} yet.", fontSize = 12.5.sp, color = Color(0xFF94A3B8))
                                                } else {
                                                    hmbMemories.forEach { mem ->
                                                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xCC131825), border = BorderStroke(1.dp, Color(0x28FFFFFF)), modifier = Modifier.fillMaxWidth()) {
                                                            Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text("[${mem.category}]", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC084FC))
                                                                    Text(mem.fact, fontSize = 12.5.sp, color = Color(0xFFE2E8F0))
                                                                }
                                                                IconButton(onClick = {
                                                                    coroutineScope.launch {
                                                                        if (SanctuaryNetwork.deleteMemory(mem.id)) {
                                                                            hmbMemories = hmbMemories.filterNot { it.id == mem.id }
                                                                            showBanner("Removed anchor")
                                                                        }
                                                                    }
                                                                }, modifier = Modifier.size(32.dp)) {
                                                                    Text("🗑", fontSize = 14.sp)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            2 -> {
                                                // Sovereign User Profile
                                                Text("👤 Your Sovereign Profile", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 17.sp)
                                                Text("Saved locally in 64-bit HMB and injected privately into all companion chats.", fontSize = 12.sp, color = Color(0xFF94A3B8))

                                                @Composable
                                                fun profileField(label: String, value: String, onChange: (String) -> Unit) {
                                                    OutlinedTextField(
                                                        value = value,
                                                        onValueChange = onChange,
                                                        label = { Text(label, fontSize = 12.sp) },
                                                        singleLine = true,
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedBorderColor = Color(0xFF8B5CF6),
                                                            unfocusedBorderColor = Color(0x28FFFFFF),
                                                            focusedTextColor = Color.White,
                                                            unfocusedTextColor = Color.White,
                                                            focusedLabelColor = Color(0xFFC084FC),
                                                            unfocusedLabelColor = Color(0xFF94A3B8)
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }

                                                profileField("Your Name", userProfile.userName) { userProfile = userProfile.copy(userName = it) }
                                                profileField("Nickname / Pet Name", userProfile.userNickname) { userProfile = userProfile.copy(userNickname = it) }

                                                val genderPresets = listOf("Male", "Female", "Non-Binary", "Transgender Woman", "Transgender Man", "Genderfluid", "Agender", "Prefer not to say")
                                                val defaultPronounsForGender = mapOf(
                                                    "Male" to "he/him",
                                                    "Transgender Man" to "he/him",
                                                    "Female" to "she/her",
                                                    "Transgender Woman" to "she/her",
                                                    "Non-Binary" to "they/them",
                                                    "Genderfluid" to "they/them",
                                                    "Agender" to "they/them"
                                                )
                                                Text("Your Gender", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFC084FC))
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                    items(genderPresets) { preset ->
                                                        val selected = userProfile.gender.equals(preset, ignoreCase = true)
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (selected) Color(0x558B5CF6) else Color(0xCC131825),
                                                            border = BorderStroke(1.dp, if (selected) Color(0xFFC084FC) else Color(0x28FFFFFF)),
                                                            modifier = Modifier.clickable {
                                                                val nextGender = if (selected) "" else preset
                                                                val curP = userProfile.pronouns.trim().lowercase()
                                                                val suggested = defaultPronounsForGender[nextGender]
                                                                val nextPronouns = if (suggested != null && (curP.isEmpty() || curP == "he/him" || curP == "she/her" || curP == "they/them")) {
                                                                    suggested
                                                                } else if (nextGender.isEmpty() && (curP == "he/him" || curP == "she/her" || curP == "they/them")) {
                                                                    ""
                                                                } else {
                                                                    userProfile.pronouns
                                                                }
                                                                userProfile = userProfile.copy(gender = nextGender, pronouns = nextPronouns)
                                                            }
                                                        ) {
                                                            Text(
                                                                preset,
                                                                fontSize = 12.sp,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (selected) Color.White else Color(0xFFCBD5E1),
                                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                profileField("Gender (or custom)", userProfile.gender) { userProfile = userProfile.copy(gender = it) }

                                                val pronounPresets = listOf("he/him", "she/her", "they/them", "he/they", "she/they", "any pronouns")
                                                Text("Your Pronouns", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFC084FC))
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                    items(pronounPresets) { preset ->
                                                        val selected = userProfile.pronouns.equals(preset, ignoreCase = true)
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (selected) Color(0x558B5CF6) else Color(0xCC131825),
                                                            border = BorderStroke(1.dp, if (selected) Color(0xFFC084FC) else Color(0x28FFFFFF)),
                                                            modifier = Modifier.clickable {
                                                                userProfile = userProfile.copy(pronouns = if (selected) "" else preset)
                                                            }
                                                        ) {
                                                            Text(
                                                                preset,
                                                                fontSize = 12.sp,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (selected) Color.White else Color(0xFFCBD5E1),
                                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                profileField("Pronouns (e.g. he/him, she/her, they/them)", userProfile.pronouns) { userProfile = userProfile.copy(pronouns = it) }

                                                profileField("Hobbies & Interests", userProfile.hobbies) { userProfile = userProfile.copy(hobbies = it) }
                                                profileField("Favorite Foods & Drinks", userProfile.favoriteFoods) { userProfile = userProfile.copy(favoriteFoods = it) }
                                                profileField("Love Language", userProfile.loveLanguage) { userProfile = userProfile.copy(loveLanguage = it) }
                                                profileField("Personal Notes", userProfile.customNotes) { userProfile = userProfile.copy(customNotes = it) }

                                                Button(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            if (SanctuaryNetwork.saveUserProfile(userProfile)) {
                                                                showBanner("💾 Profile saved to 64-bit HMB!")
                                                            } else {
                                                                showBanner("Could not save profile")
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(13.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                ) { Text("💾 Save Sovereign Profile", fontWeight = FontWeight.Bold) }
                                            }

                                            else -> {
                                                // Server Connection, Telemetry & Privacy Vault PIN
                                                Text("⚙️ Server & Privacy Vault", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 17.sp)

                                                Surface(shape = RoundedCornerShape(15.dp), color = Color(0xD9131825), border = BorderStroke(1.dp, Color(0x388B5CF6)), modifier = Modifier.fillMaxWidth()) {
                                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text("Sanctuary Server Address", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.5.sp)
                                                        OutlinedTextField(
                                                            value = serverIp,
                                                            onValueChange = { serverIp = it },
                                                            placeholder = { Text("e.g. 192.168.1.50:5200") },
                                                            singleLine = true,
                                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                            Button(
                                                                onClick = {
                                                                    SanctuaryNetwork.serverBaseUrl = SanctuaryNetwork.normalizeBaseUrl(serverIp)
                                                                    prefs.edit().putString("server_ip", serverIp).apply()
                                                                    coroutineScope.launch {
                                                                        refreshAllServerData()
                                                                        showBanner(if (serverHealth.online) "🟢 Connected to Sanctuary v${serverHealth.version}" else "Could not reach $serverIp")
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                            ) { Text("Connect", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                                                            OutlinedButton(
                                                                onClick = {
                                                                    coroutineScope.launch {
                                                                        val auto = SanctuaryNetwork.autoDetectNetworkInfo(serverIp)
                                                                        if (auto != null) {
                                                                            serverIp = auto.removePrefix("http://")
                                                                            showBanner("📡 Found: $auto")
                                                                        } else {
                                                                            showBanner("Auto-detect did not find a local server")
                                                                        }
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                border = BorderStroke(1.dp, Color(0x55FFFFFF))
                                                            ) { Text("📡 Detect", fontSize = 12.5.sp, color = Color.White) }
                                                        }
                                                    }
                                                }

                                                Surface(shape = RoundedCornerShape(15.dp), color = Color(0xD9131825), border = BorderStroke(1.dp, Color(0x3310B981)), modifier = Modifier.fillMaxWidth()) {
                                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                                        Text("🏛️ Live Engine Telemetry & Control", fontWeight = FontWeight.Bold, color = Color(0xFF34D399), fontSize = 13.5.sp)

                                                        @Composable
                                                        fun EngineControlRow(
                                                            label: String,
                                                            engineKey: String,
                                                            canStart: Boolean,
                                                            managed: Boolean
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(label, fontSize = 12.sp, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                                                                if (canStart) {
                                                                    Button(
                                                                        onClick = {
                                                                            engineActionBusy = engineKey
                                                                            coroutineScope.launch {
                                                                                val (_, msg) = SanctuaryNetwork.startLocalEngine(engineKey)
                                                                                serverHealth = SanctuaryNetwork.fetchHealth()
                                                                                engineActionBusy = null
                                                                                showBanner(msg)
                                                                            }
                                                                        },
                                                                        enabled = engineActionBusy == null,
                                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                                        shape = RoundedCornerShape(9.dp),
                                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                                                    ) { Text(if (engineActionBusy == engineKey) "…" else "▶ Start", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                                                } else if (managed) {
                                                                    OutlinedButton(
                                                                        onClick = {
                                                                            engineActionBusy = engineKey
                                                                            coroutineScope.launch {
                                                                                val (_, msg) = SanctuaryNetwork.stopLocalEngine(engineKey)
                                                                                serverHealth = SanctuaryNetwork.fetchHealth()
                                                                                engineActionBusy = null
                                                                                showBanner(msg)
                                                                            }
                                                                        },
                                                                        enabled = engineActionBusy == null,
                                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                                        shape = RoundedCornerShape(9.dp),
                                                                        border = BorderStroke(1.dp, Color(0x66EF4444))
                                                                    ) { Text(if (engineActionBusy == engineKey) "…" else "⏹ Stop", fontSize = 11.sp, color = Color(0xFFFCA5A5)) }
                                                                }
                                                            }
                                                        }

                                                        EngineControlRow(
                                                            label = "LLM: ${if (serverHealth.llmHealthy) "🟢 ${serverHealth.llmEngine} (${serverHealth.llmModel})" else "🟡 Standby"}",
                                                            engineKey = "llm",
                                                            canStart = serverHealth.llmCanStart,
                                                            managed = serverHealth.llmManaged
                                                        )
                                                        EngineControlRow(
                                                            label = "Diffusion: ${if (serverHealth.diffusionAvailable) "🟢 ${serverHealth.diffusionEngine}" else "🟡 Standby"}",
                                                            engineKey = "diffusion",
                                                            canStart = serverHealth.diffusionCanStart,
                                                            managed = serverHealth.diffusionManaged
                                                        )
                                                        EngineControlRow(
                                                            label = "Voice TTS: ${if (serverHealth.voiceIsNeural) "🟢" else "🟡"} ${serverHealth.voiceEngine}",
                                                            engineKey = "voice",
                                                            canStart = serverHealth.voiceCanStart,
                                                            managed = serverHealth.voiceManaged
                                                        )
                                                        Text("Storage: 🧠 ${serverHealth.hmbFormat} (${serverHealth.hmbRecords} rec · ${String.format("%.1f", serverHealth.hmbBytes / 1024.0)} KB)", fontSize = 12.sp, color = Color(0xFFC084FC))
                                                    }
                                                }

                                                Surface(shape = RoundedCornerShape(15.dp), color = Color(0xD9131825), border = BorderStroke(1.dp, Color(0x44EC4899)), modifier = Modifier.fillMaxWidth()) {
                                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text("🔐 Privacy Vault PIN (PBKDF2-SHA256)", fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), fontSize = 13.5.sp)
                                                        Text(if (serverHealth.vaultHasPin) "🛡️ PIN Armed (Unlocked)" else "⚪ No PIN configured yet", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                                                        if (serverHealth.vaultHasPin) {
                                                            OutlinedTextField(
                                                                value = vaultPinCur,
                                                                onValueChange = { vaultPinCur = it },
                                                                placeholder = { Text("Current PIN") },
                                                                singleLine = true,
                                                                visualTransformation = PasswordVisualTransformation(),
                                                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                        OutlinedTextField(
                                                            value = vaultPinNew,
                                                            onValueChange = { vaultPinNew = it },
                                                            placeholder = { Text("New PIN (4+ chars)") },
                                                            singleLine = true,
                                                            visualTransformation = PasswordVisualTransformation(),
                                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF8B5CF6), unfocusedBorderColor = Color(0x28FFFFFF), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                            Button(
                                                                onClick = {
                                                                    if (vaultPinNew.trim().length < 4) {
                                                                        showBanner("PIN must be at least 4 chars")
                                                                        return@Button
                                                                    }
                                                                    coroutineScope.launch {
                                                                        val (ok, msg) = SanctuaryNetwork.setVaultPin(vaultPinNew.trim(), vaultPinCur.trim().ifEmpty { null })
                                                                        showBanner(msg)
                                                                        if (ok) {
                                                                            vaultPinNew = ""
                                                                            vaultPinCur = ""
                                                                            serverHealth = SanctuaryNetwork.fetchHealth()
                                                                        }
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                                            ) { Text("Save PIN", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                                                            OutlinedButton(
                                                                onClick = {
                                                                    coroutineScope.launch {
                                                                        val pinArg = if (serverHealth.vaultHasPin) null else vaultPinNew.trim().takeIf { it.length >= 4 }
                                                                        if (!serverHealth.vaultHasPin && pinArg == null) {
                                                                            showBanner("Enter a 4+ char PIN above first")
                                                                            return@launch
                                                                        }
                                                                        val (ok, msg) = SanctuaryNetwork.lockVault(pinArg)
                                                                        if (ok) {
                                                                            vaultLocked = true
                                                                            vaultPinNew = ""
                                                                        } else showBanner(msg)
                                                                    }
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                                border = BorderStroke(1.dp, Color(0x66EC4899))
                                                            ) { Text("🔒 Lock Now", fontSize = 12.5.sp, color = Color(0xFFF9A8D4)) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Gift Sheet
            if (isGiftSheetOpen) {
                Dialog(onDismissRequest = { isGiftSheetOpen = false }) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF131825),
                        border = BorderStroke(1.2.dp, Color(0x88EC4899)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("🎁 Surprise Gift for ${activeCard.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                            Spacer(modifier = Modifier.height(12.dp))
                            listOf("Flowers 💐", "Chocolates 🍫", "Diamond Ring 💍", "Warm Coffee ☕").forEach { gift ->
                                Button(
                                    onClick = {
                                        isGiftSheetOpen = false
                                        coroutineScope.launch {
                                            SanctuaryNetwork.sendGift(gift, activeCard.id)
                                            refreshCardData(activeCard)
                                            showBanner("🎁 Sent $gift to ${activeCard.name}!")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2638))
                                ) {
                                    Text(gift, fontSize = 14.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Edit Message Dialog
            editingMessage?.let { target ->
                EditMessageDialog(
                    initialText = target.content,
                    onDismiss = { editingMessage = null },
                    onSave = { updatedText ->
                        val id = target.id
                        editingMessage = null
                        if (id != null) {
                            val convId = activeConversationId.ifBlank { "session_${activeCard.id}" }
                            coroutineScope.launch {
                                if (SanctuaryNetwork.editMessage(id, updatedText)) {
                                    SanctuarySessionStore.updateConversationMessages(convId) { list ->
                                        list.map { if (it.id == id) it.copy(content = updatedText) else it }
                                    }
                                    showBanner("Message updated")
                                }
                            }
                        }
                    }
                )
            }

            // Reset Chat Confirmation Dialog
            if (confirmResetOpen) {
                AlertDialog(
                    onDismissRequest = { confirmResetOpen = false },
                    containerColor = Color(0xFF131825),
                    title = { Text("🧹 Reset Private Chat", color = Color.White, fontWeight = FontWeight.Bold) },
                    text = { Text("Clear chat messages with ${activeCard.name}? Her 64-bit HMB memories and card remain safe.", color = Color(0xFFCBD5E1)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmResetOpen = false
                                coroutineScope.launch {
                                    if (SanctuaryNetwork.resetChat(activeCard.id)) {
                                        refreshCardData(activeCard)
                                        showBanner("Started a fresh chat with ${activeCard.name}")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) { Text("Clear Chat", color = Color.White) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmResetOpen = false }) { Text("Cancel", color = Color(0xFF94A3B8)) }
                    }
                )
            }

            // Fullscreen Photo Lightbox
            selectedImageForViewer?.let { (imgUrl, caption) ->
                FullscreenImageViewer(imgUrl = imgUrl, caption = caption, onDismiss = { selectedImageForViewer = null })
            }

            // Story Threads & Branches Modal
            if (showThreadPicker) {
                ThreadPickerDialog(
                    companionName = activeCard.name,
                    threads = cardThreads.ifEmpty { listOf(ChatThreadMobile("session_${activeCard.id}", "Main Story", true, messages.size)) },
                    activeThreadId = activeConversationId,
                    onSelect = { convId ->
                        showThreadPicker = false
                        coroutineScope.launch { refreshCardData(activeCard, convId) }
                    },
                    onCreateNew = { title ->
                        coroutineScope.launch {
                            val newId = SanctuaryNetwork.createThread(activeCard.id, title.ifBlank { null })
                            if (newId != null) {
                                showThreadPicker = false
                                refreshCardData(activeCard, newId)
                                showBanner("✨ Started new story thread!")
                            }
                        }
                    },
                    onDeleteBranch = { convId ->
                        coroutineScope.launch {
                            if (SanctuaryNetwork.deleteThread(convId)) {
                                val nextConv = if (activeConversationId == convId) "session_${activeCard.id}" else activeConversationId
                                refreshCardData(activeCard, nextConv)
                                showBanner("Story branch deleted")
                            }
                        }
                    },
                    onDismiss = { showThreadPicker = false }
                )
            }

            // Scrollable Companions Slide Drawer (with edge-to-edge safe insets)
            if (isDrawerOpen) {
                CompanionSlideDrawer(
                    cards = cards,
                    activeCard = activeCard,
                    health = serverHealth,
                    onSelectCard = { card ->
                        activeCard = card
                        isDrawerOpen = false
                        selectedTab = MobileTab.CHAT
                    },
                    onAvatarZoom = { url, cap -> selectedImageForViewer = Pair(url, cap) },
                    onOpenSettings = {
                        selectedTab = MobileTab.PARTNER
                        partnerSubTab = 3
                    },
                    onClose = { isDrawerOpen = false }
                )
            }

            // PBKDF2-SHA256 Privacy Vault Lock Overlay (HTTP 423 Gate)
            if (vaultLocked) {
                VaultLockOverlay(
                    errorText = vaultUnlockError,
                    isUnlocking = isUnlockingVault,
                    onUnlock = { pin ->
                        isUnlockingVault = true
                        vaultUnlockError = ""
                        coroutineScope.launch {
                            val (ok, msg) = SanctuaryNetwork.unlockVault(pin)
                            isUnlockingVault = false
                            if (ok) {
                                vaultLocked = false
                                refreshAllServerData()
                                showBanner("🔓 Sanctuary unlocked")
                            } else {
                                vaultUnlockError = msg
                            }
                        }
                    }
                )
            }
        }
    }
}

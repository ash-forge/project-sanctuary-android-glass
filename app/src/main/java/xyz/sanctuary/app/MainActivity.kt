package xyz.sanctuary.app

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            SanctuaryMainScreen()
        }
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

    var activeTheme by remember { mutableStateOf(SanctuaryTheme.MIDNIGHT) }
    var selectedTab by remember { mutableStateOf(MobileTab.CHAT) }
    var partnerSubTab by remember { mutableStateOf(0) } // 0=Bond, 1=HMB Memory, 2=Profile, 3=Vault & Server
    var isDrawerOpen by remember { mutableStateOf(false) }

    var serverIp by remember { mutableStateOf(prefs.getString("server_ip", "10.0.2.2:5200") ?: "10.0.2.2:5200") }
    var serverHealth by remember { mutableStateOf(ServerHealthMobile()) }
    var vaultLocked by remember { mutableStateOf(false) }
    var vaultUnlockError by remember { mutableStateOf("") }
    var isUnlockingVault by remember { mutableStateOf(false) }

    var cards by remember { mutableStateOf(CharacterCardMobile.defaultCards()) }
    var activeCard by remember { mutableStateOf(cards.first()) }
    var discoveryFilter by remember { mutableStateOf("🔥 All") }
    var discoverySearch by remember { mutableStateOf("") }
    var fantasyConceptInput by remember { mutableStateOf("") }
    var isGeneratingFantasy by remember { mutableStateOf(false) }

    var messages by remember { mutableStateOf(emptyList<ChatMessageItem>()) }
    var streamingReply by remember { mutableStateOf<String?>(null) }
    var textInput by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var confirmResetOpen by remember { mutableStateOf(false) }
    var isGiftSheetOpen by remember { mutableStateOf(false) }
    var selectedImageForViewer by remember { mutableStateOf<Pair<String, String>?>(null) }

    var galleryItems by remember { mutableStateOf(emptyList<GalleryItemMobile>()) }
    var diaryEntries by remember { mutableStateOf(emptyList<String>()) }
    var momentsSubTab by remember { mutableStateOf(0) }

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

    suspend fun refreshCardData(card: CharacterCardMobile) {
        val history = SanctuaryNetwork.fetchChatHistory("session_${card.id}")
        messages = if (history.isNotEmpty()) {
            history
        } else if (card.firstMsg.isNotBlank()) {
            listOf(ChatMessageItem(role = "assistant", content = card.firstMsg))
        } else {
            listOf(ChatMessageItem(role = "assistant", content = "Hey! I'm right here with you. ❤️"))
        }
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

        val loadedCards = SanctuaryNetwork.fetchCards()
        if (loadedCards.isNotEmpty()) {
            cards = loadedCards
            activeCard = loadedCards.find { it.id == activeCard.id } ?: loadedCards.first()
        }
        SanctuaryNetwork.fetchUserProfile()?.let { userProfile = it }
        refreshCardData(activeCard)
    }

    fun sendChatMessage(rawText: String, autoSpeakReply: Boolean = false) {
        val userText = rawText.trim()
        if (userText.isEmpty() || isSending) return
        messages = messages + ChatMessageItem(role = "user", content = userText)
        textInput = ""
        isSending = true
        streamingReply = ""

        coroutineScope.launch {
            val (msgId, finalReply, selfieUrl) = SanctuaryNetwork.streamMessage(
                message = userText,
                cardId = activeCard.id,
                onToken = { partial -> streamingReply = partial }
            )
            streamingReply = null
            messages = messages + ChatMessageItem(id = msgId, role = "assistant", content = finalReply, imageUrl = selfieUrl)
            isSending = false
            if (selfieUrl != null) {
                galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
            }
            if (autoSpeakReply && !isCallMuted) {
                audioHelper.playNeuralVoice(finalReply, activeCard.id, activeCard.voiceModel)
            }
            // Refresh message IDs cleanly from server
            val synced = SanctuaryNetwork.fetchChatHistory("session_${activeCard.id}")
            if (synced.isNotEmpty()) messages = synced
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
            onError = {
                isListening = false
                showBanner("Voice recognition standby")
            }
        )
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
        if (!vaultLocked) refreshCardData(activeCard)
    }

    // Refresh relevant server state immediately whenever switching tabs
    LaunchedEffect(selectedTab, activeCard.id, vaultLocked) {
        if (vaultLocked) return@LaunchedEffect
        when (selectedTab) {
            MobileTab.CHAT -> {
                if (!isSending) {
                    val synced = SanctuaryNetwork.fetchChatHistory("session_${activeCard.id}")
                    if (synced.isNotEmpty() && synced != messages) messages = synced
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
                hmbMemories = SanctuaryNetwork.fetchMemories(activeCard.id)
                serverHealth = SanctuaryNetwork.fetchHealth()
            }
            MobileTab.CALL -> Unit
        }
    }

    // Continuous cross-device sync (Chat + Moments + Partner, paused during active streaming or vault lock)
    LaunchedEffect(activeCard.id, selectedTab, isSending, vaultLocked) {
        if (vaultLocked) return@LaunchedEffect
        while (true) {
            delay(3500)
            if (isSending || vaultLocked) continue
            when (selectedTab) {
                MobileTab.CHAT -> {
                    val updated = SanctuaryNetwork.fetchChatHistory("session_${activeCard.id}")
                    if (updated.isNotEmpty() && updated != messages) {
                        messages = updated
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
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { isDrawerOpen = true }
                            ) {
                                SanctuaryAvatar(card = activeCard, size = 34.dp, fontSize = 13)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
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

                                    // Instant Fantasy Generator
                                    Surface(
                                        shape = RoundedCornerShape(15.dp),
                                        color = Color(0x99161B26),
                                        border = BorderStroke(1.dp, Color(0x558B5CF6)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = fantasyConceptInput,
                                                onValueChange = { fantasyConceptInput = it },
                                                placeholder = { Text("✨ Describe a new companion…", fontSize = 12.5.sp, color = Color(0xFF94A3B8)) },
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
                                                        isGeneratingFantasy = true
                                                        coroutineScope.launch {
                                                            val (created, err) = SanctuaryNetwork.generateFantasy(concept)
                                                            isGeneratingFantasy = false
                                                            if (created != null) {
                                                                fantasyConceptInput = ""
                                                                cards = SanctuaryNetwork.fetchCards()
                                                                activeCard = created
                                                                selectedTab = MobileTab.CHAT
                                                                showBanner("✨ Manifested ${created.name}!")
                                                            } else {
                                                                showBanner(err ?: "Could not generate companion")
                                                            }
                                                        }
                                                    }
                                                },
                                                enabled = !isGeneratingFantasy && fantasyConceptInput.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Text(if (isGeneratingFantasy) "…" else "Create", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                                        SanctuaryAvatar(card = card, size = 48.dp, fontSize = 18)
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(card.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    // Slim Scene + Selfie + Reset bar
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x33EC4899),
                                                border = BorderStroke(1.dp, Color(0x66EC4899)),
                                                modifier = Modifier.clickable {
                                                    selectedTab = MobileTab.PARTNER
                                                    partnerSubTab = 0
                                                }
                                            ) {
                                                Text("💖 ${partnerStatus.activeMood}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF9A8D4), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0x338B5CF6),
                                                border = BorderStroke(1.dp, Color(0x668B5CF6)),
                                                modifier = Modifier.clickable {
                                                    showBanner("📷 Generating local selfie…")
                                                    coroutineScope.launch {
                                                        val (msg, url) = SanctuaryNetwork.requestSelfie("", activeSceneStage, activeCard.id)
                                                        if (url != null) {
                                                            refreshCardData(activeCard)
                                                            showBanner("✨ Selfie saved to Chat & Moments!")
                                                        } else {
                                                            showBanner(msg)
                                                        }
                                                    }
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
                                        val scenes = listOf("🏠 Bedroom", "⛩️ Shrine", "🏙️ Cyber City", "🏰 Manor", "🌊 Springs")
                                        items(scenes) { sc ->
                                            val isSel = activeSceneStage == sc
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = if (isSel) Color(0x55EC4899) else Color(0x1EFFFFFF),
                                                border = BorderStroke(1.dp, if (isSel) Color(0xFFEC4899) else Color(0x18FFFFFF)),
                                                modifier = Modifier.clickable { activeSceneStage = sc }
                                            ) {
                                                Text(sc, fontSize = 11.sp, color = if (isSel) Color.White else Color(0xFF94A3B8), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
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
                                            ChatBubble(
                                                msg = msg,
                                                partnerName = activeCard.name,
                                                isLastAssistant = isLastAssistant,
                                                onImageClick = { url, cap -> selectedImageForViewer = Pair(url, cap) },
                                                onPlayVoice = { text ->
                                                    if (audioHelper.isPlaying()) audioHelper.stop()
                                                    else coroutineScope.launch { audioHelper.playNeuralVoice(text, activeCard.id, activeCard.voiceModel) }
                                                },
                                                onRegenerate = {
                                                    if (!isSending) {
                                                        isSending = true
                                                        showBanner("↻ Regenerating response…")
                                                        coroutineScope.launch {
                                                            SanctuaryNetwork.regenerateLastReply(activeCard.id)
                                                            val synced = SanctuaryNetwork.fetchChatHistory("session_${activeCard.id}")
                                                            if (synced.isNotEmpty()) messages = synced
                                                            isSending = false
                                                        }
                                                    }
                                                },
                                                onEdit = { editingMessage = it },
                                                onDelete = { target ->
                                                    val id = target.id ?: return@ChatBubble
                                                    coroutineScope.launch {
                                                        if (SanctuaryNetwork.deleteMessage(id)) {
                                                            messages = messages.filterNot { it.id == id }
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
                                                        content = streamingReply!!.ifBlank { "*thinking privately on your hardware…*" }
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
                                                onClick = {
                                                    if (isListening) {
                                                        sttHelper.stopListening()
                                                        isListening = false
                                                    } else {
                                                        isListening = true
                                                        showBanner("🎙️ Listening…")
                                                        sttHelper.startListening()
                                                    }
                                                },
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
                                        SanctuaryAvatar(card = activeCard, size = 114.dp, fontSize = 40)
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
                                            onClick = {
                                                if (isListening) {
                                                    sttHelper.stopListening()
                                                    isListening = false
                                                } else {
                                                    isListening = true
                                                    sttHelper.startListening()
                                                }
                                            },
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
                                                            showBanner("📷 Generating local selfie…")
                                                            coroutineScope.launch {
                                                                val (_, url) = SanctuaryNetwork.requestSelfie("", activeSceneStage, activeCard.id)
                                                                if (url != null) {
                                                                    galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                                                                    showBanner("✨ Selfie saved!")
                                                                }
                                                            }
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
                                                        SanctuaryAvatar(card = activeCard, size = 50.dp, fontSize = 19)
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column {
                                                            Text(activeCard.name, fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 16.sp)
                                                            Text(partnerStatus.stage, fontSize = 11.5.sp, color = Color(0xFFCBD5E1))
                                                            Text("✨ ${partnerStatus.currentActivity}", fontSize = 12.sp, color = Color(0xFFF472B6), fontWeight = FontWeight.SemiBold)
                                                        }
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
                                                val voices = listOf("af_heart" to "Heart", "af_bella" to "Bella", "af_sarah" to "Sarah", "af_nicole" to "Nicole", "af_sky" to "Sky", "bf_emma" to "Emma", "am_adam" to "Adam")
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
                                                                coroutineScope.launch {
                                                                    SanctuaryNetwork.saveCard(updated)
                                                                    audioHelper.playNeuralVoice("Hey, it's ${updated.name}, speaking offline from Sanctuary.", updated.id, vid)
                                                                    showBanner("🎙️ Voice set to $vlabel")
                                                                }
                                                            }
                                                        ) {
                                                            Text("🔊 $vlabel", fontSize = 12.sp, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                        }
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
                                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text("🏛️ Live Engine Telemetry", fontWeight = FontWeight.Bold, color = Color(0xFF34D399), fontSize = 13.5.sp)
                                                        Text("LLM: ${if (serverHealth.llmHealthy) "🟢 ${serverHealth.llmEngine} (${serverHealth.llmModel})" else "🟡 Standby"}", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                        Text("Diffusion: ${if (serverHealth.diffusionAvailable) "🟢 ${serverHealth.diffusionEngine}" else "🟡 Standby"}", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                                                        Text("Voice TTS: 🔇 Zero-Cloud (${serverHealth.voiceEngine})", fontSize = 12.sp, color = Color(0xFFE2E8F0))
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
                            coroutineScope.launch {
                                if (SanctuaryNetwork.editMessage(id, updatedText)) {
                                    messages = messages.map { if (it.id == id) it.copy(content = updatedText) else it }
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

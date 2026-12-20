package xyz.sanctuary.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest

fun resolveAvatarUrl(card: CharacterCardMobile): String? {
    val raw = card.avatarPath.takeIf {
        it.isNotBlank() && it != "/images/default_avatar.png" && it != "null" && it != "undefined"
    } ?: return null
    return if (raw.startsWith("http://") || raw.startsWith("https://")) raw
    else "${SanctuaryNetwork.serverBaseUrl.trimEnd('/')}/${raw.trimStart('/')}"
}

@Composable
fun SanctuaryAvatar(
    card: CharacterCardMobile,
    size: Dp = 44.dp,
    fontSize: Int = 17,
    onAvatarZoom: ((String, String) -> Unit)? = null
) {
    val arch = remember(card.id, card.description) { getCompanionArchetype(card) }
    val validAvatar = resolveAvatarUrl(card)

    val clickModifier = if (validAvatar != null && onAvatarZoom != null) {
        Modifier.clickable { onAvatarZoom(validAvatar, "${card.name} — Portrait") }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(arch.gradient))
            .then(clickModifier),
        contentAlignment = Alignment.Center
    ) {
        if (validAvatar != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(validAvatar).crossfade(true).build(),
                contentDescription = card.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    Text(card.initials(), fontWeight = FontWeight.Black, color = Color.White, fontSize = fontSize.sp)
                },
                loading = {
                    Text(card.initials(), fontWeight = FontWeight.Black, color = Color.White, fontSize = fontSize.sp)
                }
            )
        } else {
            Text(card.initials(), fontWeight = FontWeight.Black, color = Color.White, fontSize = fontSize.sp)
        }
    }
}

@Composable
fun buildFormattedActionText(text: String, isUser: Boolean): AnnotatedString {
    val actionColor = if (isUser) Color(0xFFE9D5FF) else Color(0xFFF472B6)
    val quoteColor = Color.White
    val normalColor = Color(0xFFE2E8F0)

    val normalizedText = text
        .replace("\\r\\n", "\n")
        .replace("\\n", "\n")
        .replace("<pause>", "")

    return buildAnnotatedString {
        var inQuotes = false
        var i = 0
        val n = normalizedText.length

        while (i < n) {
            val ch = normalizedText[i]
            if (ch == '*' && i + 1 < n && normalizedText[i + 1] == '*') {
                val endDoubleStar = normalizedText.indexOf("**", i + 2)
                if (endDoubleStar != -1) {
                    val speakerName = normalizedText.substring(i + 2, endDoubleStar)
                    withStyle(SpanStyle(fontWeight = FontWeight.Black, color = Color(0xFFF472B6))) {
                        append("👯‍♀️ $speakerName")
                    }
                    i = endDoubleStar + 2
                } else {
                    withStyle(SpanStyle(color = if (inQuotes) quoteColor else normalColor)) { append(ch) }
                    i++
                }
            } else if (ch == '"' || ch == '“' || ch == '”') {
                inQuotes = !inQuotes
                withStyle(SpanStyle(color = quoteColor, fontWeight = FontWeight.SemiBold)) { append(ch) }
                i++
            } else if (ch == '(') {
                val endParen = normalizedText.indexOf(')', i)
                if (endParen != -1) {
                    val parenText = normalizedText.substring(i, endParen + 1)
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = actionColor)) { append(parenText) }
                    i = endParen + 1
                } else {
                    withStyle(SpanStyle(color = if (inQuotes) quoteColor else normalColor)) { append(ch) }
                    i++
                }
            } else if (ch == '*') {
                val endStar = normalizedText.indexOf('*', i + 1)
                if (endStar != -1) {
                    val starText = normalizedText.substring(i, endStar + 1)
                    val targetColor = if (inQuotes) quoteColor else actionColor
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = targetColor)) { append(starText) }
                    i = endStar + 1
                } else {
                    withStyle(SpanStyle(color = if (inQuotes) quoteColor else normalColor)) { append(ch) }
                    i++
                }
            } else {
                withStyle(SpanStyle(color = if (inQuotes) quoteColor else normalColor)) { append(ch) }
                i++
            }
        }
    }
}

@Composable
fun ChatBubble(
    msg: ChatMessageItem,
    partnerName: String = "Partner",
    isLastAssistant: Boolean = false,
    isStreaming: Boolean = false,
    isVoiceLoading: Boolean = false,
    isVoicePlaying: Boolean = false,
    onImageClick: (String, String) -> Unit = { _, _ -> },
    onPlayVoice: (String) -> Unit = {},
    onRegenerate: () -> Unit = {},
    onSwipe: (Int, Int) -> Unit = { _, _ -> },
    onFork: (ChatMessageItem) -> Unit = {},
    onEdit: (ChatMessageItem) -> Unit = {},
    onDelete: (ChatMessageItem) -> Unit = {}
) {
    val isUser = msg.role == "user"
    val config = LocalConfiguration.current
    val maxBubbleWidth = if (config.screenWidthDp > 600) (config.screenWidthDp * 0.74f).dp else (config.screenWidthDp * 0.90f).dp
    val cleanContent = msg.content
        .replace("\\r\\n", "\n")
        .replace("\\n", "\n")
        .replace("<pause>", "")
        .trim()
    val formattedText = buildFormattedActionText(cleanContent, isUser)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 5.dp,
                bottomEnd = if (isUser) 5.dp else 18.dp
            ),
            color = if (isUser) Color(0xDF7C3AED) else Color(0xEB131825),
            border = BorderStroke(
                1.dp,
                if (isUser) Color(0x55C084FC) else Color(0x3AEC4899)
            ),
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isUser) "You" else partnerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isUser) Color.White.copy(alpha = 0.92f) else Color(0xFFF472B6),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isStreaming) {
                            Text("streaming…", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        } else {
                            if (!isUser) {
                                if (msg.id != null && msg.swipes.size > 1) {
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = Color(0x388B5CF6),
                                        border = BorderStroke(1.dp, Color(0x66C084FC))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                "‹",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (msg.activeSwipeIndex > 0) Color.White else Color(0x55FFFFFF),
                                                modifier = Modifier
                                                    .clickable(enabled = msg.activeSwipeIndex > 0) {
                                                        onSwipe(msg.id, msg.activeSwipeIndex - 1)
                                                    }
                                                    .padding(horizontal = 4.dp)
                                            )
                                            Text(
                                                "${msg.activeSwipeIndex + 1}/${msg.swipes.size}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDDD6FE)
                                            )
                                            Text(
                                                "›",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (msg.activeSwipeIndex < msg.swipes.lastIndex) Color.White else Color(0x55FFFFFF),
                                                modifier = Modifier
                                                    .clickable(enabled = msg.activeSwipeIndex < msg.swipes.lastIndex) {
                                                        onSwipe(msg.id, msg.activeSwipeIndex + 1)
                                                    }
                                                    .padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                                val voiceLabel = when {
                                    isVoiceLoading -> "⏳"
                                    isVoicePlaying -> "⏹ Stop"
                                    else -> "🔊"
                                }
                                val voiceBg = if (isVoicePlaying) Color(0xCCEF4444) else Color(0x40EC4899)
                                val voiceBorder = if (isVoicePlaying) Color(0xFFFCA5A5) else Color(0x66EC4899)
                                MiniBubblePill(voiceLabel, voiceBg, voiceBorder) { onPlayVoice(cleanContent) }
                                if (isLastAssistant) {
                                    MiniBubblePill("↻", Color(0x28FFFFFF), Color(0x33FFFFFF)) { onRegenerate() }
                                }
                            }
                            if (msg.id != null) {
                                MiniBubblePill("🌿", Color(0x2610B981), Color(0x5510B981)) { onFork(msg) }
                                MiniBubblePill("✏️", Color(0x22FFFFFF), Color(0x2EFFFFFF)) { onEdit(msg) }
                                MiniBubblePill("🗑", Color(0x28EF4444), Color(0x55EF4444)) { onDelete(msg) }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))
                Text(text = formattedText, fontSize = 14.5.sp, lineHeight = 22.5.sp)

                val validImgUrl = msg.imageUrl?.takeIf {
                    it.isNotBlank() && it != "null" && it != "undefined" && !it.endsWith("/null") && !it.endsWith("/undefined")
                }
                if (validImgUrl != null) {
                    val fullUrl = if (validImgUrl.startsWith("http://") || validImgUrl.startsWith("https://")) {
                        validImgUrl
                    } else {
                        "${SanctuaryNetwork.serverBaseUrl.trimEnd('/')}/${validImgUrl.trimStart('/')}"
                    }
                    var isLoadFailed by remember(fullUrl) { mutableStateOf(false) }

                    if (!isLoadFailed) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0E131F),
                            border = BorderStroke(1.2.dp, Color(0xAAEC4899)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onImageClick(fullUrl, "Private Moment from $partnerName ❤️") }
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current).data(fullUrl).crossfade(true).build(),
                                    contentDescription = "Partner Selfie",
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    loading = {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().height(230.dp).background(Color(0xFF0F172A)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = Color(0xFFEC4899), modifier = Modifier.size(30.dp), strokeWidth = 2.5.dp)
                                        }
                                    },
                                    onError = { isLoadFailed = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 10.dp),
                                    color = Color(0xCCEC4899),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "✨ UNLOCKED MOMENT",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (!msg.renderJobId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = Color(0x338B5CF6),
                        border = BorderStroke(1.dp, Color(0x77C084FC)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFFEC4899),
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                "🎨 Rendering scene asynchronously on haven-diff-server…",
                                fontSize = 11.5.sp,
                                color = Color(0xFFE9D5FF),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThreadPickerDialog(
    companionName: String,
    threads: List<ChatThreadMobile>,
    activeThreadId: String,
    onSelect: (String) -> Unit,
    onCreateNew: (String) -> Unit,
    onDeleteBranch: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newTitle by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFA131825),
            border = BorderStroke(1.dp, Color(0x558B5CF6)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📖 Story Threads · $companionName", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("✕", fontSize = 16.sp, color = Color(0xFF94A3B8), modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        placeholder = { Text("New thread title (optional)…", fontSize = 12.sp, color = Color(0xFF64748B)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF8B5CF6),
                            unfocusedBorderColor = Color(0x28FFFFFF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onCreateNew(newTitle.trim())
                            newTitle = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text("+ New", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(threads, key = { it.id }) { t ->
                        val isActive = t.id == activeThreadId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) Color(0x448B5CF6) else Color(0x441E293B),
                            border = BorderStroke(1.dp, if (isActive) Color(0xFFEC4899) else Color(0x22FFFFFF)),
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(t.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${if (t.isMain) "📖" else "🌿"} ${t.title} (${t.messageCount})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (t.lastPreview.isNotBlank()) {
                                        Text(
                                            t.lastPreview,
                                            fontSize = 11.sp,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!t.isMain) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    MiniBubblePill("🗑", Color(0x33EF4444), Color(0x66EF4444)) {
                                        onDeleteBranch(t.id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBubblePill(
    label: String,
    bg: Color,
    border: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun VaultLockOverlay(
    errorText: String,
    isUnlocking: Boolean,
    onUnlock: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF507090F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF131825),
            border = BorderStroke(1.2.dp, Color(0x778B5CF6)),
            modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("🔐", fontSize = 40.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Sanctuary Privacy Vault Locked",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "100% Local & Offline — Enter your PBKDF2-SHA256 PIN to unlock chats, 64-bit HMB memories, diaries, and media.",
                    fontSize = 12.5.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    placeholder = { Text("Enter Privacy PIN", color = Color(0xFF64748B)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (pin.isNotBlank() && !isUnlocking) onUnlock(pin.trim()) }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF8B5CF6),
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorText, fontSize = 12.sp, color = Color(0xFFF87171))
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { if (pin.isNotBlank()) onUnlock(pin.trim()) },
                    enabled = !isUnlocking && pin.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(if (isUnlocking) "Unlocking…" else "🔓 Unlock Sanctuary", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun CompanionSlideDrawer(
    cards: List<CharacterCardMobile>,
    activeCard: CharacterCardMobile,
    health: ServerHealthMobile,
    onSelectCard: (CharacterCardMobile) -> Unit,
    onAvatarZoom: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(cards, search) {
        val q = search.trim().lowercase()
        val base = if (q.isEmpty()) cards
        else cards.filter {
            it.name.lowercase().contains(q) ||
                it.tagline.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
        val (active, rest) = base.partition { it.hasActiveChat }
        Pair(active.sortedByDescending { it.lastChatAt ?: "" }, rest)
    }
    val activeList = filtered.first
    val rosterList = filtered.second

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onClose)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .width(296.dp)
                .clickable(enabled = false) {},
            color = Color(0xFF101522),
            border = BorderStroke(1.dp, Color(0x22FFFFFF))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("🏛️ Sanctuary", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color.White)
                        Text("v${BuildConfig.VERSION_NAME} Glass · ${cards.size} Companions", fontSize = 11.sp, color = Color(0xFF34D399), fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onClose) {
                        Text("✕", color = Color(0xFF94A3B8), fontSize = 18.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Filter companions…", fontSize = 13.sp, color = Color(0xFF64748B)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF8B5CF6),
                        unfocusedBorderColor = Color(0x28FFFFFF),
                        focusedContainerColor = Color(0x66000000),
                        unfocusedContainerColor = Color(0x55000000),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                @Composable
                fun DrawerCardRow(card: CharacterCardMobile) {
                    val isSelected = card.id == activeCard.id
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = if (isSelected) Color(0x338B5CF6) else Color(0x16FFFFFF),
                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF8B5CF6) else Color(0x14FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCard(card) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SanctuaryAvatar(card = card, size = 38.dp, fontSize = 14, onAvatarZoom = onAvatarZoom)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        card.name,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (card.userMessageCount > 0) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0x44EC4899)
                                        ) {
                                            Text(
                                                "${card.userMessageCount}",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFBCFE8),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    card.tagline.ifBlank { "Sovereign Companion" },
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeList.isNotEmpty()) {
                        item(key = "hdr_active") {
                            Text(
                                "💬 ACTIVE CHATS (${activeList.size})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF472B6),
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
                            )
                        }
                        items(activeList, key = { "act_${it.id}" }) { card -> DrawerCardRow(card) }
                    }
                    if (rosterList.isNotEmpty()) {
                        if (activeList.isNotEmpty()) {
                            item(key = "hdr_roster") {
                                Text(
                                    "🎭 COMPANION ROSTER (${rosterList.size})",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                                )
                            }
                        }
                        items(rosterList, key = { "ros_${it.id}" }) { card -> DrawerCardRow(card) }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x55000000),
                    border = BorderStroke(1.dp, Color(0x26FFFFFF)),
                    modifier = Modifier.fillMaxWidth().clickable {
                        onClose()
                        onOpenSettings()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (health.llmHealthy) Color(0xFF10B981) else Color(0xFFFBBF24))
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (health.llmHealthy) "${health.llmEngine} · ${health.llmModel.ifBlank { "Online" }}" else if (health.online) "Sanctuary Online (Standby)" else "Offline / Check IP",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "64-Bit HMB · ${health.hmbRecords} rec · ${String.format("%.1f", health.hmbBytes / 1024.0)} KB",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text("›", color = Color(0xFF94A3B8), fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun EditMessageDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var edited by remember { mutableStateOf(initialText) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF131825),
            border = BorderStroke(1.2.dp, Color(0x778B5CF6)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("✏️ Edit Message", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = edited,
                    onValueChange = { edited = it },
                    minLines = 3,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF8B5CF6),
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFF94A3B8)) }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { if (edited.isNotBlank()) onSave(edited.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenImageViewer(
    imgUrl: String,
    caption: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(onClick = onDismiss)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = caption,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Text("✕", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(imgUrl).crossfade(true).build(),
                    contentDescription = caption,
                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFFEC4899))
                        }
                    },
                    error = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Failed to load image from server", color = Color(0xFFF472B6))
                        }
                    }
                )
            }
        }
    }
}

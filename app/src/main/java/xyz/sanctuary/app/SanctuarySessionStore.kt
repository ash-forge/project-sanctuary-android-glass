package xyz.sanctuary.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ActiveBackgroundTask(
    val key: String,
    val title: String,
    val detail: String,
    val cardId: String,
    val conversationId: String
)

data class BackgroundTurnEvent(
    val cardId: String,
    val conversationId: String,
    val replyText: String? = null,
    val autoSpeak: Boolean = false,
    val voiceModel: String? = null,
    val banner: String? = null,
    val refreshGallery: Boolean = false,
    val refreshCards: Boolean = false,
    val createdCard: CharacterCardMobile? = null
)

/**
 * Process-scoped session & background transmission coordinator.
 * Runs inside an independent SupervisorJob scope + SanctuaryBackgroundService so leaving the app,
 * locking the screen, or rotating the device NEVER cancels in-flight messages, SSE streams,
 * regenerations, continuations, or async scene renders.
 */
object SanctuarySessionStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var isAppInForeground: Boolean = true

    // Process-scoped UI session state (survives rotation, split-screen, and Activity recreation)
    @Volatile
    var cachedCards: List<CharacterCardMobile> = emptyList()

    @Volatile
    var activeCardId: String? = null

    @Volatile
    var activeConversationId: String? = null

    @Volatile
    var savedTab: MobileTab? = null

    @Volatile
    var savedPartnerSubTab: Int = 0

    @Volatile
    var savedMomentsSubTab: Int = 0

    @Volatile
    var savedDraftInput: String = ""

    @Volatile
    var savedDirectorNote: String = ""

    private val _messagesByConv = MutableStateFlow<Map<String, List<ChatMessageItem>>>(emptyMap())
    val messagesByConv: StateFlow<Map<String, List<ChatMessageItem>>> = _messagesByConv.asStateFlow()

    private val _streamingByConv = MutableStateFlow<Map<String, String>>(emptyMap())
    val streamingByConv: StateFlow<Map<String, String>> = _streamingByConv.asStateFlow()

    private val _sendingConvs = MutableStateFlow<Set<String>>(emptySet())
    val sendingConvs: StateFlow<Set<String>> = _sendingConvs.asStateFlow()

    private val _activeTasks = MutableStateFlow<Map<String, ActiveBackgroundTask>>(emptyMap())
    val activeTasks: StateFlow<Map<String, ActiveBackgroundTask>> = _activeTasks.asStateFlow()

    private val _events = MutableSharedFlow<BackgroundTurnEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<BackgroundTurnEvent> = _events.asSharedFlow()

    private val _pendingDeepLink = MutableStateFlow<Pair<String, String>?>(null)
    val pendingDeepLink: StateFlow<Pair<String, String>?> = _pendingDeepLink.asStateFlow()

    private val activeRenderWatchers = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val activeReattachPollers = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun queueDeepLink(cardId: String, convId: String) {
        if (cardId.isNotBlank()) {
            _pendingDeepLink.value = Pair(cardId, convId.ifBlank { "session_$cardId" })
        }
    }

    fun consumeDeepLink(): Pair<String, String>? {
        val current = _pendingDeepLink.value
        _pendingDeepLink.value = null
        return current
    }

    fun setConversationMessages(convId: String, list: List<ChatMessageItem>) {
        _messagesByConv.update { current ->
            val existing = current[convId].orEmpty()
            // Preserve any active renderJobId indicator if server hasn't attached imageUrl yet
            val pendingJobsByMsgId = existing
                .filter { it.id != null && !it.renderJobId.isNullOrBlank() }
                .associate { it.id!! to it.renderJobId!! }
            val merged = if (pendingJobsByMsgId.isEmpty()) list else list.map { m ->
                val jobId = m.id?.let { pendingJobsByMsgId[it] }
                if (jobId != null && m.imageUrl.isNullOrBlank()) m.copy(renderJobId = jobId) else m
            }
            current + (convId to merged)
        }
    }

    fun updateConversationMessages(convId: String, transform: (List<ChatMessageItem>) -> List<ChatMessageItem>) {
        _messagesByConv.update { current ->
            current + (convId to transform(current[convId].orEmpty()))
        }
    }

    fun isSending(convId: String): Boolean = _sendingConvs.value.contains(convId)

    private fun registerTask(context: Context, task: ActiveBackgroundTask) {
        _activeTasks.update { it + (task.key to task) }
        SanctuaryBackgroundService.startForTask(
            context = context,
            title = task.title,
            detail = task.detail,
            cardId = task.cardId,
            convId = task.conversationId
        )
    }

    private fun clearTask(key: String) {
        _activeTasks.update { it - key }
    }

    fun sendMessage(
        context: Context,
        card: CharacterCardMobile,
        convId: String,
        rawText: String,
        directorNote: String? = null,
        writingStyle: String? = null,
        autoSpeakReply: Boolean = false
    ) {
        val userText = rawText.trim()
        if (userText.isEmpty() || _sendingConvs.value.contains(convId)) return

        val appCtx = context.applicationContext
        val messageUuid = UUID.randomUUID().toString()
        val taskKey = "chat_$convId"
        val prevCount = _messagesByConv.value[convId]?.size ?: 0

        updateConversationMessages(convId) { it + ChatMessageItem(role = "user", content = userText) }
        _sendingConvs.update { it + convId }
        _streamingByConv.update { it + (convId to "") }

        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "💬 ${card.name} is replying…",
                detail = "Keeping private stream alive in background",
                cardId = card.id,
                conversationId = convId
            )
        )

        scope.launch {
            try {
                val res = SanctuaryNetwork.streamMessage(
                    message = userText,
                    cardId = card.id,
                    conversationId = convId,
                    messageUuid = messageUuid,
                    directorNote = directorNote,
                    writingStyle = writingStyle,
                    onToken = { partial ->
                        _streamingByConv.update { it + (convId to partial) }
                    }
                )

                if (res.streamInterrupted) {
                    // Socket dropped (e.g. Wi-Fi <-> 5G handoff); server continues generating!
                    // Poll /api/chat/inflight + history until the server finishes committing to .hmb.
                    recoverInterruptedTurn(
                        appCtx = appCtx,
                        card = card,
                        convId = convId,
                        expectedMinCount = prevCount + 2,
                        autoSpeakReply = autoSpeakReply
                    )
                } else {
                    _streamingByConv.update { it - convId }
                    updateConversationMessages(convId) { list ->
                        list + ChatMessageItem(
                            id = res.messageId,
                            role = "assistant",
                            content = res.reply,
                            imageUrl = res.selfieUrl,
                            swipes = res.swipes,
                            activeSwipeIndex = res.activeSwipeIndex,
                            renderJobId = res.renderJobId
                        )
                    }

                    val synced = SanctuaryNetwork.fetchChatHistory(convId)
                    if (synced.isNotEmpty()) {
                        val merged = if (!res.renderJobId.isNullOrBlank()) {
                            synced.map { m ->
                                if (m.id == res.messageId && m.imageUrl == null) m.copy(renderJobId = res.renderJobId) else m
                            }
                        } else synced
                        _messagesByConv.update { it + (convId to merged) }
                    }

                    if (!res.renderJobId.isNullOrBlank()) {
                        watchAsyncSceneRender(appCtx, res.renderJobId, res.messageId, card, convId)
                    }

                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "💬 ${card.name}",
                        preview = res.reply,
                        cardId = card.id,
                        convId = convId
                    )

                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = card.id,
                            conversationId = convId,
                            replyText = res.reply,
                            autoSpeak = autoSpeakReply,
                            voiceModel = card.voiceModel,
                            refreshGallery = res.selfieUrl != null,
                            refreshCards = true
                        )
                    )
                }
            } finally {
                _streamingByConv.update { it - convId }
                _sendingConvs.update { it - convId }
                clearTask(taskKey)
            }
        }
    }

    private suspend fun recoverInterruptedTurn(
        appCtx: Context,
        card: CharacterCardMobile,
        convId: String,
        expectedMinCount: Int,
        autoSpeakReply: Boolean
    ) {
        var foundRenderJob: String? = null
        var foundMsgId: Int? = null
        var finalReplyText: String? = null

        // Poll server inflight status up to ~3 minutes
        repeat(150) {
            delay(1200)
            val snap = SanctuaryNetwork.fetchInflight(convId)
            if (snap != null) {
                if (snap.active) {
                    if (snap.partialReply.isNotBlank()) {
                        _streamingByConv.update { it + (convId to snap.partialReply) }
                    }
                    return@repeat
                } else {
                    foundRenderJob = snap.renderJobId
                    foundMsgId = snap.messageId
                    if (snap.partialReply.isNotBlank()) finalReplyText = snap.partialReply
                    // Completed on server — sync history and finish!
                    val synced = SanctuaryNetwork.fetchChatHistory(convId)
                    if (synced.isNotEmpty()) {
                        val merged = if (!foundRenderJob.isNullOrBlank()) {
                            synced.map { m ->
                                if (m.id == foundMsgId && m.imageUrl == null) m.copy(renderJobId = foundRenderJob) else m
                            }
                        } else synced
                        _messagesByConv.update { it + (convId to merged) }
                        finalReplyText = merged.lastOrNull { it.role == "assistant" }?.content ?: finalReplyText
                    }
                    if (!foundRenderJob.isNullOrBlank()) {
                        watchAsyncSceneRender(appCtx, foundRenderJob, foundMsgId, card, convId)
                    }
                    if (!finalReplyText.isNullOrBlank()) {
                        SanctuaryBackgroundService.postBackgroundCompletionNotification(
                            context = appCtx,
                            title = "💬 ${card.name}",
                            preview = finalReplyText,
                            cardId = card.id,
                            convId = convId
                        )
                    }
                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = card.id,
                            conversationId = convId,
                            replyText = finalReplyText,
                            autoSpeak = autoSpeakReply,
                            voiceModel = card.voiceModel,
                            banner = "🔄 Recovered reply cleanly from server",
                            refreshCards = true
                        )
                    )
                    return
                }
            } else {
                // Older server without /api/chat/inflight — fall back to history polling
                val synced = SanctuaryNetwork.fetchChatHistory(convId)
                if (synced.size >= expectedMinCount && synced.lastOrNull()?.role == "assistant") {
                    _messagesByConv.update { it + (convId to synced) }
                    val lastText = synced.last().content
                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "💬 ${card.name}",
                        preview = lastText,
                        cardId = card.id,
                        convId = convId
                    )
                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = card.id,
                            conversationId = convId,
                            replyText = lastText,
                            autoSpeak = autoSpeakReply,
                            voiceModel = card.voiceModel,
                            refreshCards = true
                        )
                    )
                    return
                }
            }
        }

        val finalSynced = SanctuaryNetwork.fetchChatHistory(convId)
        if (finalSynced.isNotEmpty()) _messagesByConv.update { it + (convId to finalSynced) }
    }

    /**
     * Called when returning to foreground or switching into a conversation: if the server
     * is currently generating a reply for this thread (e.g., started before a process restart
     * or from the desktop Web UI), automatically attach and stream progress until finished.
     */
    fun reattachIfInflight(context: Context, card: CharacterCardMobile, convId: String) {
        if (_sendingConvs.value.contains(convId)) return
        if (!activeReattachPollers.add(convId)) return
        val appCtx = context.applicationContext

        scope.launch {
            try {
                val snap = SanctuaryNetwork.fetchInflight(convId)
                if (snap != null && snap.active) {
                    _sendingConvs.update { it + convId }
                    _streamingByConv.update { it + (convId to snap.partialReply) }
                    val taskKey = "reattach_$convId"
                    registerTask(
                        appCtx,
                        ActiveBackgroundTask(
                            key = taskKey,
                            title = "💬 ${card.name} is finishing reply…",
                            detail = "Reattached to active server generation",
                            cardId = card.id,
                            conversationId = convId
                        )
                    )
                    try {
                        recoverInterruptedTurn(
                            appCtx = appCtx,
                            card = card,
                            convId = convId,
                            expectedMinCount = (_messagesByConv.value[convId]?.size ?: 0) + 1,
                            autoSpeakReply = false
                        )
                    } finally {
                        _streamingByConv.update { it - convId }
                        _sendingConvs.update { it - convId }
                        clearTask(taskKey)
                    }
                } else if (snap != null && !snap.active && !snap.renderJobId.isNullOrBlank()) {
                    watchAsyncSceneRender(appCtx, snap.renderJobId, snap.messageId, card, convId)
                }
            } finally {
                activeReattachPollers.remove(convId)
            }
        }
    }

    fun regenerateLastReply(
        context: Context,
        card: CharacterCardMobile,
        convId: String,
        directorNote: String? = null,
        writingStyle: String? = null
    ) {
        if (_sendingConvs.value.contains(convId)) return
        val appCtx = context.applicationContext
        val taskKey = "regen_$convId"
        _sendingConvs.update { it + convId }
        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "↻ Regenerating ${card.name}…",
                detail = "Generating alternate swipe take",
                cardId = card.id,
                conversationId = convId
            )
        )
        scope.launch {
            try {
                SanctuaryNetwork.regenerateLastReply(card.id, convId, directorNote, writingStyle)
                val synced = SanctuaryNetwork.fetchChatHistory(convId)
                if (synced.isNotEmpty()) _messagesByConv.update { it + (convId to synced) }
                val snap = SanctuaryNetwork.fetchInflight(convId)
                if (snap?.renderJobId != null) {
                    watchAsyncSceneRender(appCtx, snap.renderJobId, snap.messageId, card, convId)
                }
                val preview = synced.lastOrNull { it.role == "assistant" }?.content
                if (!preview.isNullOrBlank()) {
                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "↻ New take from ${card.name}",
                        preview = preview,
                        cardId = card.id,
                        convId = convId
                    )
                }
                _events.tryEmit(BackgroundTurnEvent(card.id, convId, banner = "↻ New swipe take ready!"))
            } finally {
                _sendingConvs.update { it - convId }
                clearTask(taskKey)
            }
        }
    }

    fun continueNarration(
        context: Context,
        card: CharacterCardMobile,
        convId: String,
        directorNote: String? = null,
        writingStyle: String? = null
    ) {
        if (_sendingConvs.value.contains(convId)) return
        val appCtx = context.applicationContext
        val taskKey = "cont_$convId"
        _sendingConvs.update { it + convId }
        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "▶ ${card.name} is continuing…",
                detail = "Extending narration in background",
                cardId = card.id,
                conversationId = convId
            )
        )
        scope.launch {
            try {
                val ok = SanctuaryNetwork.continueNarration(card.id, convId, directorNote, writingStyle)
                val synced = SanctuaryNetwork.fetchChatHistory(convId)
                if (synced.isNotEmpty()) _messagesByConv.update { it + (convId to synced) }
                val preview = synced.lastOrNull { it.role == "assistant" }?.content
                if (ok && !preview.isNullOrBlank()) {
                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "▶ ${card.name} continued",
                        preview = preview,
                        cardId = card.id,
                        convId = convId
                    )
                }
                _events.tryEmit(
                    BackgroundTurnEvent(
                        cardId = card.id,
                        conversationId = convId,
                        banner = if (ok) "▶ Narration continued!" else "Could not continue narration"
                    )
                )
            } finally {
                _sendingConvs.update { it - convId }
                clearTask(taskKey)
            }
        }
    }

    fun requestSelfie(
        context: Context,
        card: CharacterCardMobile,
        convId: String,
        outfit: String,
        setting: String
    ) {
        val appCtx = context.applicationContext
        val taskKey = "selfie_${card.id}_${System.currentTimeMillis()}"
        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "📷 Rendering selfie for ${card.name}…",
                detail = "haven-diff-server is painting locally",
                cardId = card.id,
                conversationId = convId
            )
        )
        scope.launch {
            try {
                val (msg, url) = SanctuaryNetwork.requestSelfie(outfit, setting, card.id)
                if (url != null) {
                    val synced = SanctuaryNetwork.fetchChatHistory(convId)
                    if (synced.isNotEmpty()) _messagesByConv.update { it + (convId to synced) }
                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "📷 New selfie from ${card.name}",
                        preview = msg,
                        cardId = card.id,
                        convId = convId
                    )
                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = card.id,
                            conversationId = convId,
                            banner = "✨ Selfie saved to Chat & Moments!",
                            refreshGallery = true
                        )
                    )
                } else {
                    _events.tryEmit(BackgroundTurnEvent(card.id, convId, banner = msg))
                }
            } finally {
                clearTask(taskKey)
            }
        }
    }

    fun watchAsyncSceneRender(
        context: Context,
        jobId: String,
        targetMsgId: Int?,
        card: CharacterCardMobile,
        targetConvId: String
    ) {
        if (!activeRenderWatchers.add(jobId)) return
        val appCtx = context.applicationContext
        val taskKey = "render_$jobId"
        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "🎨 Rendering scene for ${card.name}…",
                detail = "Async haven-diff-server render in progress",
                cardId = card.id,
                conversationId = targetConvId
            )
        )
        scope.launch {
            try {
                repeat(120) {
                    delay(1000)
                    val job = SanctuaryNetwork.pollRenderJob(jobId) ?: return@repeat
                    if (job.status == "completed" && !job.imageUrl.isNullOrBlank()) {
                        updateConversationMessages(targetConvId) { list ->
                            list.map { m ->
                                if ((targetMsgId != null && m.id == targetMsgId) || m.renderJobId == jobId) {
                                    m.copy(imageUrl = job.imageUrl, renderJobId = null)
                                } else m
                            }
                        }
                        SanctuaryBackgroundService.postBackgroundCompletionNotification(
                            context = appCtx,
                            title = "🎨 Scene ready from ${card.name}",
                            preview = "Tap to view your newly rendered private moment.",
                            cardId = card.id,
                            convId = targetConvId
                        )
                        _events.tryEmit(
                            BackgroundTurnEvent(
                                cardId = card.id,
                                conversationId = targetConvId,
                                banner = "🎨 Scene rendered & synced to Moments!",
                                refreshGallery = true
                            )
                        )
                        return@launch
                    } else if (job.status == "failed") {
                        updateConversationMessages(targetConvId) { list ->
                            list.map { m -> if (m.renderJobId == jobId) m.copy(renderJobId = null) else m }
                        }
                        return@launch
                    }
                }
                val refreshed = SanctuaryNetwork.fetchChatHistory(targetConvId)
                if (refreshed.isNotEmpty()) _messagesByConv.update { it + (targetConvId to refreshed) }
            } finally {
                activeRenderWatchers.remove(jobId)
                clearTask(taskKey)
            }
        }
    }

    fun generateFantasy(
        context: Context,
        concept: String,
        rpMode: String
    ) {
        val appCtx = context.applicationContext
        val taskKey = "forge_${System.currentTimeMillis()}"
        registerTask(
            appCtx,
            ActiveBackgroundTask(
                key = taskKey,
                title = "✨ Forging Fantasy Companion…",
                detail = concept.take(60),
                cardId = "",
                conversationId = ""
            )
        )
        scope.launch {
            try {
                val (created, loreCnt, err) = SanctuaryNetwork.generateFantasy(concept, rpMode, true)
                if (created != null) {
                    SanctuaryBackgroundService.postBackgroundCompletionNotification(
                        context = appCtx,
                        title = "✨ Forged ${created.name}",
                        preview = created.tagline.ifBlank { "Ready in Sanctuary with $loreCnt lorebooks." },
                        cardId = created.id,
                        convId = "session_${created.id}"
                    )
                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = created.id,
                            conversationId = "session_${created.id}",
                            banner = "✨ Forged ${created.name} ($loreCnt lorebooks)!",
                            refreshCards = true,
                            createdCard = created
                        )
                    )
                } else {
                    _events.tryEmit(
                        BackgroundTurnEvent(
                            cardId = "",
                            conversationId = "",
                            banner = err ?: "Could not forge companion"
                        )
                    )
                }
            } finally {
                clearTask(taskKey)
            }
        }
    }
}

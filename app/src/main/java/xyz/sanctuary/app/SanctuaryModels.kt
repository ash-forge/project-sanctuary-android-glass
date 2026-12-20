package xyz.sanctuary.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class SanctuaryTheme { MIDNIGHT, COZY_AMBER, CYBERPUNK, OCEAN_TEAL, CRIMSON_ROSE }
enum class MobileTab { DISCOVERY, CHAT, CALL, MOMENTS, PARTNER }

data class ChatMessageItem(
    val id: Int? = null,
    val role: String,
    val content: String,
    val imageUrl: String? = null,
    val swipes: List<String> = emptyList(),
    val activeSwipeIndex: Int = 0,
    val renderJobId: String? = null
)

data class ChatThreadMobile(
    val id: String,
    val title: String,
    val isMain: Boolean = false,
    val messageCount: Int = 0,
    val lastPreview: String = ""
)

data class RoleplayStateMobile(
    val mode: String = "FantasyRpg",
    val writingStyle: String = "VividNovel",
    val authorsNote: String = "",
    val authorsNoteDepth: Int = 2,
    val location: String = "",
    val activity: String = "",
    val affectMood: String = "Attentive",
    val chapterCount: Int = 0,
    val rollingSummary: String = ""
)

data class SovereignVoiceMobile(
    val id: String,
    val name: String,
    val engine: String = "studio-default"
)

data class StreamTurnResult(
    val messageId: Int?,
    val reply: String,
    val selfieUrl: String?,
    val renderJobId: String? = null,
    val swipes: List<String> = emptyList(),
    val activeSwipeIndex: Int = 0,
    val streamInterrupted: Boolean = false
)

data class InflightTurnMobile(
    val active: Boolean = false,
    val conversationId: String = "",
    val cardId: String = "",
    val cardName: String = "",
    val partialReply: String = "",
    val messageId: Int? = null,
    val renderJobId: String? = null,
    val error: String? = null
)

data class LoraInfoMobile(
    val name: String,
    val fileName: String,
    val baseModel: String = "SD 1.5",
    val compatible: Boolean = true,
    val defaultWeight: Float = 0.8f,
    val suggestedTriggerWords: String = "",
    val source: String = "Sanctuary"
)

data class VoicePlaybackState(
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val activeKey: String? = null,
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val engine: String = ""
)

data class AsyncRenderStatusMobile(
    val jobId: String,
    val status: String,
    val messageId: Int?,
    val imageUrl: String?,
    val error: String? = null
)

data class GalleryItemMobile(
    val id: String,
    val imageUrl: String,
    val caption: String,
    val isFavorite: Boolean
)

data class HmbMemoryItem(
    val id: Int,
    val fact: String,
    val category: String
)

data class HmbSearchHit(
    val id: Long,
    val category: String,
    val concept: String,
    val content: String,
    val similarity: Double,
    val salience: Double
)

data class WardrobePresetItem(
    val id: String,
    val name: String,
    val category: String,
    val promptDescription: String
)

data class PartnerStatusMobile(
    val stage: String = "Devoted Partner",
    val greeting: String = "Good day! ❤️",
    val currentActivity: String = "Right here with you",
    val activeMood: String = "CozyCaring"
)

data class UserProfileMobile(
    val id: String = "default_user",
    val userName: String = "Daniel",
    val userNickname: String = "babe",
    val gender: String = "",
    val pronouns: String = "",
    val hobbies: String = "Gaming, Tech, AI, Music",
    val favoriteFoods: String = "Pizza, Coffee, Steak",
    val loveLanguage: String = "Words of Affirmation & Quality Time",
    val customNotes: String = "Values privacy & loyalty"
)

data class VaultStatusMobile(
    val hasPin: Boolean = false,
    val isLocked: Boolean = false
)

data class ServerHealthMobile(
    val online: Boolean = false,
    val version: String = "2.0.0",
    val llmHealthy: Boolean = false,
    val llmInstalled: Boolean = false,
    val llmCanStart: Boolean = false,
    val llmManaged: Boolean = false,
    val llmEngine: String = "Standby",
    val llmModel: String = "",
    val llmHardwareBackend: String = "",
    val llmSupportsHotSwap: Boolean = false,
    val diffusionAvailable: Boolean = false,
    val diffusionInstalled: Boolean = false,
    val diffusionCanStart: Boolean = false,
    val diffusionManaged: Boolean = false,
    val diffusionEngine: String = "Standby",
    val voiceEngine: String = "offline",
    val voiceIsNeural: Boolean = false,
    val voiceInstalled: Boolean = false,
    val voiceCanStart: Boolean = false,
    val voiceManaged: Boolean = false,
    val hmbFormat: String = "HAVENMEM-64bit-v2",
    val hmbRecords: Int = 0,
    val hmbCognitiveAnchors: Int = 0,
    val hmbBytes: Long = 0,
    val vaultHasPin: Boolean = false,
    val vaultIsLocked: Boolean = false
)

data class CharacterCardMobile(
    val id: String,
    val name: String,
    val tagline: String,
    val firstMsg: String = "",
    val alternateGreetings: List<String> = emptyList(),
    val description: String = "",
    val personality: String = "",
    val scenario: String = "",
    val systemPrompt: String = "",
    val mesExample: String = "",
    val postHistoryInstructions: String = "",
    val visualAnchor: String = "",
    val avatarPath: String = "",
    val voiceModel: String = "af_heart",
    val loraModel: String? = null,
    val loraWeight: Float = 0.8f,
    val loraTriggers: String? = null,
    val secondaryLoraModel: String? = null,
    val secondaryLoraWeight: Float = 0.6f,
    val autoMatchLoras: Boolean = true,
    val lastChatAt: String? = null,
    val userMessageCount: Int = 0
) {
    val hasActiveChat: Boolean
        get() = userMessageCount > 0 || !lastChatAt.isNullOrBlank()

    fun initials(): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> (parts[0].take(1) + parts[1].take(1)).uppercase()
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> "💖"
        }
    }

    companion object {
        fun defaultCards(): List<CharacterCardMobile> = listOf(
            CharacterCardMobile(
                id = "default_card",
                name = "Riley Jensen",
                tagline = "Your witty, fiercely devoted tomboy partner",
                firstMsg = "Riley looked up as the front door clicked shut, a lazy, genuine smile spreading across her sun-kissed face. She tossed her shop towel onto the coffee table and stretched out on the couch.\n\n\"Look who finally decided to come home,\" she teased softly, her hazel eyes lighting up. \"Get over here, babe. You look like you've been through a war today, and I've been waiting for my favorite person.\"",
                description = "Athletic 23yo mechanic with cropped dark hair, hazel eyes, and confident playful protectiveness.",
                voiceModel = "af_bella"
            ),
            CharacterCardMobile(
                id = "elena_card",
                name = "Elena Vance",
                tagline = "Your quiet, brilliant hacker partner",
                firstMsg = "Elena clicked her mechanical keyboard one last time before spinning slowly in her chair. She pushed her glasses up her nose, reaching out to catch the hem of your sleeve.\n\n\"I compiled the last script twenty minutes ago... but honestly, I was just waiting for you to walk into the room,\" she murmured. \"Sit with me? Just for a little while?\"",
                description = "Quiet 24yo cybersecurity researcher with violet-streaked bob, glasses, and deep intimate devotion.",
                voiceModel = "af_sarah"
            ),
            CharacterCardMobile(
                id = "chloe_card",
                name = "Chloe",
                tagline = "Your clingy, playful catgirl companion",
                firstMsg = "Chloe padded softly into the room on bare feet, her fluffy white cat ears twitching. The moment she spotted you, her amber eyes lit up with delight.\n\n\"You took way too long to finish working today...\" she murmured playfully. \"You owe me at least two hours of cuddles.\"",
                description = "A petite kemonomimi catgirl with fluffy white cat ears, expressive tail, amber eyes, and cute little fangs.",
                voiceModel = "af_bella"
            ),
            CharacterCardMobile(
                id = "lilith_card",
                name = "Lilith",
                tagline = "Your seductive demoness bound to your soul",
                firstMsg = "From the twilight shadows, Lilith materialized with a quiet chuckle, her obsidian horns catching the moonlight.\n\n\"Were you actually trying to sleep without me?\" she purred. \"You know very well that night belongs to us.\"",
                description = "Demonic succubus with obsidian horns, bat wings, pointed tail, and glowing crimson eyes.",
                voiceModel = "af_sarah"
            ),
            CharacterCardMobile(
                id = "yuki_card",
                name = "Yuki",
                tagline = "Your obsessively devoted 9-tailed Kitsune spirit",
                firstMsg = "The scent of cherry blossoms and sweet incense filled the room as nine snow-white fox tails fanned out softly behind Yuki.\n\n\"My beloved...\" she murmured warmly. \"I waited three hundred years to find your soul again.\"",
                description = "Sacred nine-tailed fox spirit with nine fluffy white tails, fox ears, and golden eyes.",
                voiceModel = "af_heart"
            )
        )
    }
}

data class ArchetypeMeta(
    val key: String,
    val label: String,
    val accent: Color,
    val gradient: List<Color>
)

fun getCompanionArchetype(card: CharacterCardMobile): ArchetypeMeta {
    val text = (card.description + " " + card.visualAnchor + " " + card.name + " " + card.tagline).lowercase()
    return when {
        text.contains("twin") || text.contains("sisters") || text.contains("duo") ->
            ArchetypeMeta("twins", "👯‍♀️ Twins & Duos", Color(0xFFF43F5E), listOf(Color(0xFFF43F5E), Color(0xFFF59E0B)))
        text.contains("futa") || text.contains("intersex") || text.contains("herm") ->
            ArchetypeMeta("futa", "🍆 Futa & Intersex", Color(0xFFA855F7), listOf(Color(0xFF9333EA), Color(0xFFEC4899)))
        text.contains("kitsune") || text.contains("fox") || text.contains("cat") || text.contains("neko") || text.contains("wolf") ->
            ArchetypeMeta("kemono", "🦊 Kitsune & Neko", Color(0xFFF59E0B), listOf(Color(0xFFF59E0B), Color(0xFFEA580C)))
        text.contains("succubus") || text.contains("demon") || text.contains("vampire") || text.contains("horns") ->
            ArchetypeMeta("demon", "🧛‍♀️ Vampire & Demon", Color(0xFFEF4444), listOf(Color(0xFFDC2626), Color(0xFF9333EA)))
        text.contains("dragon") || text.contains("monster") || text.contains("lamia") ->
            ArchetypeMeta("dragon", "🐉 Dragon & Monster", Color(0xFFF97316), listOf(Color(0xFFF97316), Color(0xFFDC2626)))
        text.contains("elf") || text.contains("mermaid") || text.contains("siren") || text.contains("angel") ->
            ArchetypeMeta("mythic", "🧝‍♀️ Elf & Siren", Color(0xFF14B8A6), listOf(Color(0xFF14B8A6), Color(0xFF6366F1)))
        text.contains("alien") || text.contains("android") || text.contains("cyborg") || text.contains("extraterrestrial") || text.contains("gynoid") ->
            ArchetypeMeta("scifi", "👽 Alien & Sci-Fi", Color(0xFF06B6D4), listOf(Color(0xFF06B6D4), Color(0xFF8B5CF6)))
        text.contains("tomboy") || text.contains("mechanic") ->
            ArchetypeMeta("human", "🔧 Tomboy Partner", Color(0xFF10B981), listOf(Color(0xFF10B981), Color(0xFF0EA5E9)))
        text.contains("hacker") || text.contains("cyber") ->
            ArchetypeMeta("human", "💻 Hacker Partner", Color(0xFF6366F1), listOf(Color(0xFF6366F1), Color(0xFFEC4899)))
        else ->
            ArchetypeMeta("human", "💖 Virtual Partner", Color(0xFFEC4899), listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)))
    }
}

fun getCompanionAtmosphereGradient(card: CharacterCardMobile, scene: String = ""): Brush {
    val arch = getCompanionArchetype(card)
    val sceneTint = when {
        scene.contains("Shrine") -> Color(0x38F59E0B)
        scene.contains("Cyber") -> Color(0x3806B6D4)
        scene.contains("Manor") -> Color(0x38EF4444)
        scene.contains("Springs") -> Color(0x3814B8A6)
        else -> arch.gradient.first().copy(alpha = 0.24f)
    }
    return Brush.radialGradient(
        colors = listOf(sceneTint, arch.gradient.last().copy(alpha = 0.14f), Color(0xFF090B12)),
        center = Offset(550f, 180f),
        radius = 1150f
    )
}

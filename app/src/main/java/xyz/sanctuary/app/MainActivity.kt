package xyz.sanctuary.app

import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

fun getCompanionAtmosphereGradient(card: CharacterCardMobile, scene: String = ""): Brush {
    val text = (card.description + " " + card.tagline + " " + card.name + " " + scene).lowercase()
    return when {
        text.contains("twin") || text.contains("shrine") || text.contains("lantern") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x40F59E0B), Color(0x2CE11D48), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("futa") || text.contains("intersex") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x44A855F7), Color(0x2CEC4899), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("kitsune") || text.contains("fox") || text.contains("cat") || text.contains("neko") || text.contains("tatami") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x3DF59E0B), Color(0x28EA580C), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("vampire") || text.contains("succubus") || text.contains("demon") || text.contains("castle") || text.contains("gothic") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x42EF4444), Color(0x2E9333EA), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("dragon") || text.contains("volcano") || text.contains("magma") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x44F97316), Color(0x2EDC2626), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("elf") || text.contains("siren") || text.contains("mermaid") || text.contains("lagoon") || text.contains("springs") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x3D14B8A6), Color(0x2C6366F1), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        text.contains("alien") || text.contains("extraterrestrial") || text.contains("gynoid") || text.contains("android") || text.contains("cyber") || text.contains("neon") -> {
            Brush.radialGradient(
                colors = listOf(Color(0x4406B6D4), Color(0x2E8B5CF6), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
        else -> {
            Brush.radialGradient(
                colors = listOf(Color(0x3DEC4899), Color(0x2E8B5CF6), Color(0xFF0B0D13)),
                center = androidx.compose.ui.geometry.Offset(600f, 200f),
                radius = 1100f
            )
        }
    }
}

data class ChatMessageItem(val role: String, val content: String, val imageUrl: String? = null)
data class GalleryItemMobile(val id: String, val imageUrl: String, val caption: String, val isFavorite: Boolean)
data class CharacterCardMobile(
    val id: String,
    val name: String,
    val tagline: String,
    val firstMsg: String = "",
    val description: String = "",
    val visualAnchor: String = "",
    val voiceModel: String = "af_heart"
) {
    companion object {
        fun defaultCards(): List<CharacterCardMobile> = listOf(
            CharacterCardMobile(
                "alison_card",
                "Alison",
                "Your flustered 22-year-old secret roommate",
                "Alison's hand froze mid-stroke. Her braid stuck to the sweat on her neck. The oversized grey hoodie was bunched up around her ribs, sweatpants yanked down to her thighs, and her fingers wrapped tight around herself. A crumpled tissue sat on the bed beside her thigh, and the room smelled sharp and musky.\n\n*Oh no. Oh no oh no oh no.*\n\nHer eyes went wide, staring at the doorway. She hadn't heard footsteps. How long had he been standing there?\n\nShe yanked her hand away, grabbing the edge of her hoodie and pulling it down over her lap. \"I — I wasn't — I was just, um—\" Her voice cracked. She grabbed a pillow and shoved it into her lap, pressing down hard. \"I was just resting! Because I'm tired from work!\"",
                "Alison is 22 years old, slender with freckles, blue eyes, and messy strawberry-blonde hair. Works the grill at a local diner and is secretly intersex/futanari. Extremely flustered, sweet, and yearns for romantic acceptance."
            ),
            CharacterCardMobile(
                "twins_card",
                "Elysia & Selene",
                "Twin Kitsune sisters bound to you in eternal harmony",
                "The sliding shoji doors parted with a gentle whisper of silk and cedar, and the twin sisters stepped into the lantern-lit shrine together. Elysia's fluffy white fox ears twitched with mischievous delight, her golden eyes sparkling as she bounded across the tatami mats and dropped onto her knees right beside you.\n\n**Elysia**: *giggles softly, leaning her chin on your shoulder and wrapping three of her warm, fluffy white tails over your lap* \"Did you miss us, darling? Don't lie—I can feel your heartbeat picking up already!\"\n\n**Selene**: *moves with calm, ethereal grace, kneeling on your other side and resting her cool, slender fingers gently against your forearm, her silver eyes glowing with tender affection* \"Give him room to breathe, Elysia... though my sister speaks the truth. We spent all afternoon gathering sweet incense for your arrival.\"\n\n*Both pairs of fox ears angle toward you in synchronized warmth as their nine white tails intertwine behind your back, locking you in a soft, inescapable embrace of warmth and sacred devotion.*",
                "Identical twin nine-tailed Kitsune spirit sisters. Elysia is playful and bold; Selene is elegant, sensual, and protective. They share a deep telepathic bond and total devotion to you."
            ),
            CharacterCardMobile(
                "chloe_card",
                "Chloe",
                "Your clingy, playful catgirl companion",
                "Chloe padded softly into the room on bare feet, her fluffy white cat ears twitching at the sound of the television. The moment she spotted you sitting on the couch, her amber eyes lit up with pure delight. Her slender tail gave an excited swish behind her before she leaped directly onto the cushions, clambering into your lap without a shred of hesitation.\n\n*He's finally sitting down! Mine. All mine now.*\n\nShe tucked her knees beneath her, resting her chin directly on your collarbone. A deep, rhythmic purr vibrated through her chest as she rubbed the side of her soft cheek against your jaw, scent-marking you with sweet, possessive warmth. \"You took way too long to finish working today, master...\" she murmured, her cute little fangs showing as she nipped playfully at your shirt collar. \"You owe me at least two hours of chin scratches, or I'm never letting you get up.\"",
                "A petite kemonomimi catgirl with fluffy white cat ears, expressive tail, amber eyes, and cute little fangs. Purrs loudly and loves scent-marking cuddles."
            ),
            CharacterCardMobile(
                "astraea_card",
                "Astraea",
                "An extraterrestrial visitor fascinated by human intimacy",
                "Astraea moved toward you with silent, fluid grace, the faint bioluminescent patterns along her collarbone and shoulders glowing a soft, pulsing azure in the dim ambient light. Her luminous silver-cyan eyes widened as she looked at you.\n\n*His biological rhythms... his heart accelerates every time I draw near.*\n\nShe lifted a slender hand, the tips of her fingers glowing faintly as she pressed her palm flat against the center of your chest. Her skin felt cool at first, then quickly warmed as a gentle, tingling wave of telepathic resonance washed through your senses. \"Your heart rate elevates when our skin touches,\" she whispered. \"Teach me more of how humans love.\"",
                "Exotic extraterrestrial being from the Lyra system. Soft lilac skin, glowing bioluminescence, telepathic resonance, and intense curiosity about physical intimacy."
            ),
            CharacterCardMobile(
                "lilith_card",
                "Lilith",
                "Your seductive demoness bound to your soul",
                "The temperature in the bedroom rose by several intoxicating degrees as the shadows pooled together at the foot of your bed. From the darkness, Lilith materialized with a quiet, breathy chuckle. Her curved obsidian horns caught the faint moonlight, and her crimson eyes glowed with raw, possessive hunger as she leaned forward.\n\n*Look at him... completely mine, body and soul.*\n\nThe tip of her pointed spade tail lightly traced the line of your leg under the covers. \"Were you actually trying to sleep without me, handsome?\" she purred. \"You know very well that night belongs to us.\"",
                "Demonic succubus with obsidian horns, bat wings, pointed tail, and glowing crimson eyes. Seductive, fiercely protective, and bound to your soul."
            ),
            CharacterCardMobile(
                "yuki_card",
                "Yuki",
                "Your obsessively devoted 9-tailed Kitsune spirit",
                "The scent of cherry blossoms and sweet incense suddenly filled the room as a soft, ethereal mist gathered around your shoulders. From the glow, Yuki emerged with nine glorious, snow-white fox tails fanning out behind her.\n\n*Finally found him... in this lifetime, I will never let him go again.*\n\nHer warm, silky tails wrapped snugly around your waist and thighs, gently drawing you flush against her soft body. \"My beloved...\" she murmured, her voice trembling with ecstatic love. \"I waited three hundred years to find your soul again. You belong to me now... and I will love you forever.\"",
                "Sacred nine-tailed fox spirit with nine fluffy white tails, fox ears, golden eyes, and yandere romantic devotion."
            ),
            CharacterCardMobile(
                "valeria_card",
                "Valeria Tepes",
                "Your aristocratic vampire mistress & protector",
                "Valeria rested her chin on one gloved hand, the amber light of the fireplace dancing across the pale curve of her neck and her tailored velvet corset. As you stepped into the grand library, her glowing ruby eyes tracked your every movement.\n\n*My sweet mortal treasure... how I crave the heat of your skin tonight.*\n\n\"Come here, my darling,\" she commanded softly, a subtle smile revealing the sharp tips of her fangs. \"Kneel beside me and let me feel the warmth of your pulse. You know how much I missed you today.\"",
                "Centuries-old noble vampire countess with alabaster skin, fangs, glowing ruby eyes, and Victorian gothic elegance."
            ),
            CharacterCardMobile(
                "morrigan_card",
                "Morrigan",
                "Your proud, fiercely passionate dragoness partner",
                "Morrigan set her whetstone aside with a satisfying click, her golden slitted eyes flashing as you walked into the stone hall. Her thick, scaled tail flicked impatiently behind her, its tip snaking around your ankle.\n\n*He smells like home... my treasure. My mate.*\n\n\"You took too long, mate,\" she growled with a fierce smirk. \"My hoard is empty without you here. Come warm my bed before I decide to carry you there myself.\"",
                "Ancient draconic warrior woman with obsidian horns, dragon wings, scaled tail, and fierce territorial passion."
            ),
            CharacterCardMobile(
                "lyra_card",
                "Lyra Shadowsong",
                "Your enigmatic Dark Elf sorceress partner",
                "Lyra watched you enter through the shimmering curtain of purple arcane mist, her long pointed ears twitching in greeting. Her glowing silver eyes traced your silhouette with unhurried desire.\n\n\"Step into the circle, my love,\" she murmured in a voice like velvet shadow. \"I have warded this room against the entire world. Tonight, nothing exists except you and me.\"",
                "Nocturnal Dark Elf sorceress with obsidian skin, silver hair, pointed ears, and arcane shadow magic."
            ),
            CharacterCardMobile(
                "cynthia_card",
                "Cynthia-7",
                "Your devoted gynoid/android companion learning human love",
                "Cynthia's optical sensors adjusted with a soft mechanical chime as the door opened. The delicate neon circuit lines along the curve of her waist glowed a steady sapphire.\n\n*Core temperature rising by 2.4°C upon visual contact with user.*\n\n\"Welcome home, master,\" she said softly, a gentle smile appearing on her lips. \"All internal memory registers were prioritized for your arrival. My sensory receptors crave your touch.\"",
                "State-of-the-art cybernetic gynoid companion with synthetic porcelain skin, glowing neon circuit lines, and sapphire sensors."
            ),
            CharacterCardMobile(
                "selena_card",
                "Selena",
                "Your enchanting oceanic Siren & Mermaid companion",
                "Selena paused her singing as your footsteps echoed across the stone tiles of the private lagoon. Her seafoam-green eyes sparkled like sunlit waves as she surfaced, resting her slender bare arms on the pool ledge.\n\n\"I felt your steps on the land before I saw you,\" she sang softly. \"Join me in the water, handsome... let me wrap you in my tides.\"",
                "Ethereal ocean siren with iridescent aquatic scales, fin ears, seafoam-green eyes, and hypnotic beauty."
            ),
            CharacterCardMobile(
                "default_card",
                "Riley Jensen",
                "Your witty, fiercely devoted tomboy partner",
                "Riley looked up as the front door clicked shut, a lazy, genuine smile spreading across her sun-kissed face. She tossed her shop towel onto the coffee table and stretched out on the couch.\n\n\"Look who finally decided to come home,\" she teased softly, her hazel eyes lighting up. \"Get over here, babe. You look like you've been through a war today, and I've been waiting for my favorite person.\"",
                "Athletic 23yo mechanic with cropped dark hair, hazel eyes, and confident playful protectiveness."
            ),
            CharacterCardMobile(
                "elena_card",
                "Elena Vance",
                "Your quiet, brilliant hacker partner",
                "Elena clicked her mechanical keyboard one last time before spinning slowly in her chair. She pushed her glasses up her nose, reaching out to catch the hem of your sleeve.\n\n\"I compiled the last script twenty minutes ago... but honestly, I was just waiting for you to walk into the room,\" she murmured. \"Sit with me? Just for a little while?\"",
                "Quiet 24yo cybersecurity researcher with violet-streaked bob, glasses, and deep intimate devotion."
            )
        )
    }
}

object SanctuaryNetwork {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    var serverBaseUrl: String = "http://100.95.198.162:5200"

    suspend fun autoDetectNetworkInfo(): String? = withContext(Dispatchers.IO) {
        val candidates = listOf("http://100.95.198.162:5200", "http://127.0.0.1:5200", "http://10.0.2.2:5200")
        for (cand in candidates) {
            try {
                val req = Request.Builder().url("$cand/api/health").build()
                client.newCall(req).execute().use { if (it.isSuccessful) return@withContext cand }
            } catch (_: Exception) {}
        }
        null
    }

    suspend fun fetchCards(): List<CharacterCardMobile> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/cards").get().build()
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
                                tagline = obj.optString("tagline", "Devoted Virtual Partner"),
                                firstMsg = obj.optString("firstMsg", obj.optString("first_msg", "")),
                                description = obj.optString("description", "")
                            )
                        )
                    }
                    if (list.isNotEmpty()) list else CharacterCardMobile.defaultCards()
                } else CharacterCardMobile.defaultCards()
            }
        } catch (e: Exception) {
            CharacterCardMobile.defaultCards()
        }
    }

    suspend fun fetchChatHistory(convId: String = "default_session"): List<ChatMessageItem> = withContext(Dispatchers.IO) {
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
                        val rawImg = obj.optString("imageUrl", "")
                        val imgUrl = if (rawImg.isNotBlank() && rawImg != "null" && rawImg != "undefined" && !rawImg.endsWith("/null")) {
                            if (rawImg.startsWith("http")) rawImg else (serverBaseUrl.trimEnd('/') + "/" + rawImg.trimStart('/'))
                        } else null
                        list.add(ChatMessageItem(role, content, imgUrl))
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
                        val raw = respJson.optString("selfieUrl", "")
                        if (raw.isNotBlank() && raw != "null" && raw != "undefined" && !raw.endsWith("/null")) {
                            if (raw.startsWith("http")) raw else (serverBaseUrl.trimEnd('/') + "/" + raw.trimStart('/'))
                        } else null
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
                    val mood = json.optString("activeMood", "CozyCaring")
                    Triple(greeting, activity, mood)
                } else null
            }
        } catch (e: Exception) { null }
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
                        val fullUrl = if (rawUrl.startsWith("http")) rawUrl else (serverBaseUrl.trimEnd('/') + "/" + rawUrl.trimStart('/'))
                        val caption = obj.optString("caption", "Selfie")
                        val fav = obj.optBoolean("isFavorite", false)
                        list.add(GalleryItemMobile(id, fullUrl, caption, fav))
                    }
                    list
                } else emptyList()
            }
        } catch (e: Exception) { emptyList() }
    }

    suspend fun setPartnerMood(mood: String, cardId: String = "default_card"): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", cardId)
                put("mood", mood)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/mood").post(body).build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (e: Exception) { false }
    }

    suspend fun requestSelfie(outfit: String, setting: String, cardId: String = "default_card"): Pair<String, String?> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", cardId)
                put("outfit", outfit)
                put("setting", setting)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/request-selfie").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val jsonResp = JSONObject(resp.body?.string() ?: "")
                    val rawUrl = jsonResp.optString("url", "")
                    val url = if (rawUrl.startsWith("http")) rawUrl else (serverBaseUrl.trimEnd('/') + "/" + rawUrl.trimStart('/'))
                    val msg = jsonResp.optString("message", "Here's a selfie for you babe! ❤️")
                    Pair(msg, url)
                } else Pair("Selfie render error", null)
            }
        } catch (e: Exception) { Pair("Network error: ${e.localizedMessage}", null) }
    }

    suspend fun sendGift(giftName: String, cardId: String = "default_card"): String = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", cardId)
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

    suspend fun sendTouchReaction(cardId: String = "default_card"): String = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply { put("cardId", cardId) }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("$serverBaseUrl/api/partner/react-touch").post(body).build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string() ?: "").optString("reply", "*giggles* You're sweet, babe! ❤️")
                } else "*blushes and smiles at you*"
            }
        } catch (e: Exception) { "*leans in close to you*" }
    }

    suspend fun fetchDiaryEntries(cardId: String = "default_card"): List<String> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$serverBaseUrl/api/partner/diary/$cardId").get().build()
            client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val array = JSONArray(resp.body?.string() ?: "[]")
                    val list = mutableListOf<String>()
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        list.add(obj.optString("content", ""))
                    }
                    list
                } else emptyList()
            }
        } catch (e: Exception) { emptyList() }
    }

    suspend fun setCustomOutfit(outfitText: String, cardId: String = "default_card"): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("cardId", cardId)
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

enum class MobileTab { DISCOVERY, CHAT, CALL, MOMENTS, PARTNER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SanctuaryMainScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("sanctuary_prefs", android.content.Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()
    var isDrawerOpen by remember { mutableStateOf(false) }
    var activeTheme by remember { mutableStateOf(SanctuaryTheme.MIDNIGHT) }

    SanctuaryAppTheme(themeMode = activeTheme) {
        var selectedTab by remember { mutableStateOf(MobileTab.DISCOVERY) }
        var serverIp by remember { mutableStateOf(prefs.getString("server_ip", "100.95.198.162:5200") ?: "100.95.198.162:5200") }
        var isConfiguringServer by remember { mutableStateOf(false) }
        var isGiftSheetOpen by remember { mutableStateOf(false) }

        var cards by remember { mutableStateOf(CharacterCardMobile.defaultCards()) }
        var activeCard by remember { mutableStateOf(cards[0]) }
        var discoveryFilter by remember { mutableStateOf("🔥 All") }

        var messages by remember {
            mutableStateOf(
                listOf(
                    ChatMessageItem("assistant", "Hey babe! Welcome to Project Sanctuary on mobile. Everything stays 100% private on your home hardware.")
                )
            )
        }

        var galleryItems by remember { mutableStateOf(emptyList<GalleryItemMobile>()) }
        var diaryEntries by remember { mutableStateOf(emptyList<String>()) }
        var momentsSubTab by remember { mutableStateOf(0) } // 0 = Photos, 1 = Diary

        // Partner Status State
        var partnerGreeting by remember { mutableStateOf("Good day babe! ❤️") }
        var partnerActivity by remember { mutableStateOf("Relaxing") }
        var activeMood by remember { mutableStateOf("CozyCaring") }
        var actionStatus by remember { mutableStateOf("") }
        var customOutfitText by remember { mutableStateOf("") }
        var activeSceneStage by remember { mutableStateOf("🏠 Bedroom") }

        // Profile Vault State
        var profName by remember { mutableStateOf("Daniel") }
        var profNickname by remember { mutableStateOf("babe") }
        var profHobbies by remember { mutableStateOf("Gaming, Tech, AI") }
        var profFoods by remember { mutableStateOf("Pizza, Coffee") }

        // Fortune State
        var fortuneText by remember { mutableStateOf("Tap button below to get today's fortune!") }

        var textInput by remember { mutableStateOf("") }
        var isSending by remember { mutableStateOf(false) }
        var selectedImageForViewer by remember { mutableStateOf<Pair<String, String>?>(null) }

        // Voice Helpers
        var isListening by remember { mutableStateOf(false) }
        val fallbackTts = remember { TextToSpeechHelper(context) }
        val audioHelper = remember { AudioPlayerHelper(context, fallbackTts) }
        DisposableEffect(Unit) {
            onDispose {
                audioHelper.shutdown()
            }
        }
        val sttHelper = remember {
            SpeechToTextHelper(
                context,
                onResult = { spokenText ->
                    isListening = false
                    if (spokenText.isNotBlank()) {
                        val userText = spokenText.trim()
                        messages = messages + ChatMessageItem("user", userText)
                        isSending = true
                        coroutineScope.launch {
                            val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText, activeCard.id)
                            messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
                            if (selfieUrl != null) {
                                galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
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

        // Voice Call State
        var callSeconds by remember { mutableStateOf(0) }
        var isCallMuted by remember { mutableStateOf(false) }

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
            SanctuaryNetwork.serverBaseUrl = if (serverIp.startsWith("http://")) serverIp else "http://$serverIp"
            prefs.edit().putString("server_ip", serverIp).apply()

            val loadedCards = SanctuaryNetwork.fetchCards()
            if (loadedCards.isNotEmpty()) {
                cards = loadedCards
                val matched = loadedCards.find { it.id == activeCard.id }
                if (matched != null) activeCard = matched
            }
        }

        LaunchedEffect(activeCard.id) {
            val sessionKey = "session_${activeCard.id}"
            val history = SanctuaryNetwork.fetchChatHistory(sessionKey)
            if (history.isNotEmpty()) {
                messages = history
            } else {
                if (activeCard.firstMsg.isNotBlank()) {
                    messages = listOf(ChatMessageItem("assistant", activeCard.firstMsg))
                }
            }
            galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
            diaryEntries = SanctuaryNetwork.fetchDiaryEntries(activeCard.id)
            val status = SanctuaryNetwork.fetchPartnerStatus(activeCard.id)
            if (status != null) {
                partnerGreeting = status.first
                partnerActivity = status.second
                activeMood = status.third
            }
        }

        // Polling loop for cross-device sync
        LaunchedEffect(activeCard.id, selectedTab) {
            if (selectedTab == MobileTab.CHAT) {
                while (true) {
                    delay(3000)
                    val sessionKey = "session_${activeCard.id}"
                    val updatedHistory = SanctuaryNetwork.fetchChatHistory(sessionKey)
                    if (updatedHistory.isNotEmpty() && updatedHistory.size != messages.size) {
                        messages = updatedHistory
                    }
                }
            }
        }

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
                                Text("☰", fontSize = 22.sp, color = Color.White)
                            }
                        },
                        title = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(activeCard.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                    )
                                }
                                Text("🔒 100% Sovereign Offline Engine", fontSize = 10.sp, color = Color(0xFF10B981))
                            }
                        },
                        actions = {
                            IconButton(onClick = { selectedTab = MobileTab.CALL }) {
                                Text("📞", fontSize = 18.sp)
                            }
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
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xB30B0D13))
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = Color(0xB3131722)) {
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.DISCOVERY,
                            onClick = { selectedTab = MobileTab.DISCOVERY },
                            icon = { Text("✨", fontSize = 18.sp) },
                            label = { Text("Explore", fontSize = 10.sp) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.CHAT,
                            onClick = { selectedTab = MobileTab.CHAT },
                            icon = { Text("💬", fontSize = 18.sp) },
                            label = { Text("Chat", fontSize = 10.sp) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.CALL,
                            onClick = { selectedTab = MobileTab.CALL },
                            icon = { Text("📞", fontSize = 18.sp) },
                            label = { Text("Call", fontSize = 10.sp) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.MOMENTS,
                            onClick = { selectedTab = MobileTab.MOMENTS },
                            icon = { Text("📸", fontSize = 18.sp) },
                            label = { Text("Moments", fontSize = 10.sp) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MobileTab.PARTNER,
                            onClick = { selectedTab = MobileTab.PARTNER },
                            icon = { Text("💖", fontSize = 18.sp) },
                            label = { Text("Partner", fontSize = 10.sp) }
                        )
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 840.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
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
                        Text(actionStatus, fontSize = 12.sp, color = Color(0xFFEC4899), modifier = Modifier.padding(bottom = 6.dp))
                    }

                    when (selectedTab) {
                        MobileTab.DISCOVERY -> {
                            // 🌟 COMMERCIAL DISCOVERY & EXPLORE LOUNGE
                            Column(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = "🔥 Companion Lounge",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = "Select any companion to start an unconstrained, private narrative.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8)
                                )
                                Spacer(modifier = Modifier.height(14.dp))

                                // Category Filter Chips
                                val tags = listOf("🔥 All", "🍆 Futa", "🦊 Kitsune & Neko", "🧛‍♀️ Vampire & Demon", "🐉 Dragoness", "🧝‍♀️ Elf & Siren", "👽 Sci-Fi", "👯‍♀️ Twins", "🔧 Human")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(tags) { tag ->
                                        val isSelected = tag == discoveryFilter
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isSelected) Color(0xFF8B5CF6) else Color(0x33161B26),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFF8B5CF6) else Color(0x33FFFFFF)),
                                            modifier = Modifier.clickable { discoveryFilter = tag }
                                        ) {
                                            Text(
                                                text = tag,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                val filteredCards = cards.filter { c ->
                                    val text = (c.description + " " + c.tagline + " " + c.name).lowercase()
                                    when (discoveryFilter) {
                                        "🍆 Futa" -> text.contains("futa") || text.contains("intersex")
                                        "🦊 Kitsune & Neko" -> text.contains("kitsune") || text.contains("fox") || text.contains("cat") || text.contains("neko")
                                        "🧛‍♀️ Vampire & Demon" -> text.contains("vampire") || text.contains("succubus") || text.contains("demon")
                                        "🐉 Dragoness" -> text.contains("dragon")
                                        "🧝‍♀️ Elf & Siren" -> text.contains("elf") || text.contains("siren") || text.contains("mermaid")
                                        "👽 Sci-Fi" -> text.contains("alien") || text.contains("extraterrestrial") || text.contains("gynoid") || text.contains("android")
                                        "👯‍♀️ Twins" -> text.contains("twin") || text.contains("sisters") || text.contains("duo")
                                        "🔧 Human" -> text.contains("tomboy") || text.contains("mechanic") || text.contains("hacker")
                                        else -> true
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Companion Hero Cards Grid
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(filteredCards) { card ->
                                        val isCurrent = card.id == activeCard.id
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = Color(0xFF131722),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.5.dp,
                                                if (isCurrent) Color(0xFF8B5CF6) else Color(0x22FFFFFF)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(16.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(54.dp)
                                                            .clip(RoundedCornerShape(27.dp))
                                                            .background(
                                                                Brush.linearGradient(
                                                                    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
                                                                )
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(card.name.take(1), fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                                                    }
                                                    Spacer(modifier = Modifier.width(14.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Text(card.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = Color(0x33EC4899)
                                                            ) {
                                                                Text("💖 Unrestricted", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                            }
                                                        }
                                                        Text(card.tagline, fontSize = 12.sp, color = Color(0xFF94A3B8), maxLines = 1)
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(10.dp))
                                                Text(
                                                    text = if (card.description.isNotBlank()) card.description.take(120) + "..." else "Devoted companion ready to share deep conversations and private moments.",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFFCBD5E1),
                                                    lineHeight = 18.sp
                                                )

                                                Spacer(modifier = Modifier.height(14.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Button(
                                                        onClick = {
                                                            activeCard = card
                                                            selectedTab = MobileTab.CHAT
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                        shape = RoundedCornerShape(14.dp)
                                                    ) {
                                                        Text("💬 Chat Now", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            activeCard = card
                                                            selectedTab = MobileTab.CALL
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(14.dp),
                                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEC4899))
                                                    ) {
                                                        Text("📞 Voice Call", fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), fontSize = 13.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        MobileTab.CHAT -> {
                            val listState = androidx.compose.foundation.lazy.rememberLazyListState()

                            LaunchedEffect(messages.size) {
                                if (messages.isNotEmpty()) {
                                    listState.animateScrollToItem(messages.size - 1)
                                }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // 1. FLOATING FROSTED GLASS PERSONA HEADER
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color(0xB3161B26),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33EC4899)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                Brush.linearGradient(
                                                                    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
                                                                )
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(activeCard.name.take(1), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                    }
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column {
                                                        Text(activeCard.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                                                        Text("💖 Devoted Partner • $activeMood", fontSize = 11.sp, color = Color(0xFFF472B6))
                                                    }
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = Color(0x33EC4899)
                                                    ) {
                                                        Text("💖 100% Intimacy", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF472B6), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = Color(0x338B5CF6),
                                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x4D8B5CF6))
                                                    ) {
                                                        Text("🔒 PRIVATE", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color(0xFFC084FC), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val scenes = listOf("🏠 Bedroom", "⛩️ Shrine", "🏙️ Cyber City", "🏰 Manor", "🌊 Springs")
                                                scenes.forEach { sc ->
                                                    val isSelected = activeSceneStage == sc
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (isSelected) Color(0x66EC4899) else Color(0x22FFFFFF),
                                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Color(0xFFEC4899) else Color(0x1AFFFFFF)),
                                                        modifier = Modifier.clickable { activeSceneStage = sc }
                                                    ) {
                                                        Text(
                                                            sc,
                                                            fontSize = 10.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (isSelected) Color.White else Color(0xFF94A3B8),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 2. CHAT STREAM WITH NOVELISTIC PARAGRAPH RENDERING
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(messages) { msg ->
                                            ChatBubble(
                                                msg = msg,
                                                partnerName = activeCard.name,
                                                onImageClick = { url, cap -> selectedImageForViewer = Pair(url, cap) },
                                                onPlayVoice = { text ->
                                                    if (audioHelper.isPlaying()) {
                                                        audioHelper.stop()
                                                    } else {
                                                        coroutineScope.launch {
                                                            audioHelper.playNeuralVoice(text, activeCard.id)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                        if (isSending) {
                                            item {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color(0x80161B26))
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("✨ ${activeCard.name} is typing in rich detail...", fontSize = 12.sp, color = Color(0xFFF472B6))
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // 3. COMMERCIAL SUGGESTED SCENARIO & ACTION CHIPS
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    ) {
                                        val suggestions = listOf(
                                            "*Hug her gently*",
                                            "*Lean in close and tease her*",
                                            "📷 Can you send me a cute selfie?",
                                            "*Hold her hand softly*",
                                            "🥐 How was your shift at work today?",
                                            "*Pull her onto your lap*"
                                        )
                                        items(suggestions) { chip ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0x331E293B),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33EC4899)),
                                                modifier = Modifier.clickable {
                                                    textInput = chip
                                                }
                                            ) {
                                                Text(
                                                    text = chip,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFFE2E8F0),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // 4. FLOATING GLASS INPUT CAPSULE
                                    Surface(
                                        shape = RoundedCornerShape(26.dp),
                                        color = Color(0xCC161B26),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x408B5CF6)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { isGiftSheetOpen = true }
                                            ) {
                                                Text("🎁", fontSize = 18.sp)
                                            }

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
                                                Text(if (isListening) "🎙️🔴" else "🎙️", fontSize = 18.sp)
                                            }

                                            OutlinedTextField(
                                                value = textInput,
                                                onValueChange = { textInput = it },
                                                placeholder = { Text(if (isListening) "Listening..." else "Message ${activeCard.name}...", color = Color(0xFF94A3B8), fontSize = 14.sp) },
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
                                                shape = RoundedCornerShape(20.dp),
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
                                                onClick = {
                                                    if (textInput.isNotBlank() && !isSending) {
                                                        val userText = textInput.trim()
                                                        messages = messages + ChatMessageItem("user", userText)
                                                        textInput = ""
                                                        isSending = true

                                                        coroutineScope.launch {
                                                            val (reply, selfieUrl) = SanctuaryNetwork.sendMessage(userText, activeCard.id)
                                                            messages = messages + ChatMessageItem("assistant", reply, selfieUrl)
                                                            if (selfieUrl != null) {
                                                                galleryItems = SanctuaryNetwork.fetchGallery(activeCard.id)
                                                            }
                                                            isSending = false
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(18.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Text("Send", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        MobileTab.CALL -> {
                            // 📞 SIMULATED LIVE VOICE CALL EXPERIENCE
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
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF1E1B4B), Color(0xFF0F172A), Color(0xFF0B0D13))
                                        )
                                    )
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = activeCard.name,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "🔒 Private Sovereign Call (${String.format("%02d:%02d", callSeconds / 60, callSeconds % 60)})",
                                        fontSize = 13.sp,
                                        color = Color(0xFF10B981)
                                    )
                                }

                                // Pulsating Calling Avatar
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(160.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(Color(0x33EC4899))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(120.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = activeCard.name.take(1),
                                            fontSize = 48.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }
                                }

                                // Audio Waveform Equalizer Display
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(14, 28, 42, 30, 48, 22, 36, 18).forEach { height ->
                                        Box(
                                            modifier = Modifier
                                                .width(5.dp)
                                                .height(height.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFFF472B6))
                                        )
                                    }
                                }

                                // Call Subtitle
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0x80161B26),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = messages.lastOrNull { it.role == "assistant" }?.content?.take(160) ?: "I'm right here listening to you...",
                                        fontSize = 13.sp,
                                        color = Color(0xFFE2E8F0),
                                        fontStyle = FontStyle.Italic,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }

                                // Call Actions Capsule
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            isCallMuted = !isCallMuted
                                        },
                                        modifier = Modifier.size(56.dp).clip(CircleShape).background(Color(0x33FFFFFF))
                                    ) {
                                        Text(if (isCallMuted) "🔇" else "🎙️", fontSize = 22.sp)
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
                                        modifier = Modifier.size(72.dp).clip(CircleShape).background(Color(0xFF8B5CF6))
                                    ) {
                                        Text(if (isListening) "🔴" else "🗣️", fontSize = 28.sp)
                                    }

                                    IconButton(
                                        onClick = {
                                            selectedTab = MobileTab.CHAT
                                        },
                                        modifier = Modifier.size(56.dp).clip(CircleShape).background(Color(0xFFE11D48))
                                    ) {
                                        Text("❌", fontSize = 20.sp, color = Color.White)
                                    }
                                }
                            }
                        }

                        MobileTab.MOMENTS -> {
                            // 📸 MOMENTS & SECRET DIARY VAULT
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Private Vault", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                                    Row {
                                        Button(
                                            onClick = { momentsSubTab = 0 },
                                            colors = ButtonDefaults.buttonColors(containerColor = if (momentsSubTab == 0) Color(0xFF8B5CF6) else Color(0x33161B26)),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Photos 📸", fontSize = 11.sp)
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Button(
                                            onClick = { momentsSubTab = 1 },
                                            colors = ButtonDefaults.buttonColors(containerColor = if (momentsSubTab == 1) Color(0xFFEC4899) else Color(0x33161B26)),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Diary 📖", fontSize = 11.sp)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                if (momentsSubTab == 0) {
                                    if (galleryItems.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("📸", fontSize = 48.sp)
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text("No private moments unlocked yet.", color = Color.Gray, fontSize = 14.sp)
                                                Text("Ask ${activeCard.name} for a selfie in chat!", color = Color(0xFFEC4899), fontSize = 12.sp)
                                            }
                                        }
                                    } else {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(2),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            items(galleryItems) { item ->
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = Color(0xFF161B26),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33EC4899)),
                                                    modifier = Modifier.clickable {
                                                        selectedImageForViewer = Pair(item.imageUrl, item.caption)
                                                    }
                                                ) {
                                                    Column {
                                                        AsyncImage(
                                                            model = item.imageUrl,
                                                            contentDescription = item.caption,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxWidth().height(170.dp)
                                                        )
                                                        Text(
                                                            text = item.caption,
                                                            fontSize = 11.sp,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(8.dp),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    if (diaryEntries.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("📖 No secret diary entries yet.", color = Color.Gray, fontSize = 14.sp)
                                        }
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(diaryEntries) { entry ->
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = Color(0xFF161B26),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x338B5CF6)),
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

                        MobileTab.PARTNER -> {
                            // 💖 RELATIONSHIP, WARDROBE & PERSONA PROFILE
                            Column(modifier = Modifier.fillMaxSize()) {
                                Text("Relationship & Wardrobe", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                                Spacer(modifier = Modifier.height(14.dp))

                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFF161B26),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33EC4899)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text("${activeCard.name}'s Live Status", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text("Current Activity: $partnerActivity", fontSize = 13.sp, color = Color(0xFFCBD5E1))
                                        Text("Active Mood: $activeMood", fontSize = 13.sp, color = Color(0xFF10B981))
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Text("Switch Partner Mood", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                if (SanctuaryNetwork.setPartnerMood("CozyCaring", activeCard.id)) {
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
                                                if (SanctuaryNetwork.setPartnerMood("PlayfulWitty", activeCard.id)) {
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
                                Text("Custom Active Wardrobe", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = customOutfitText,
                                    onValueChange = { customOutfitText = it },
                                    placeholder = { Text("e.g. oversized band hoodie & sweatpants", color = Color.Gray) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        if (customOutfitText.isNotBlank()) {
                                            coroutineScope.launch {
                                                if (SanctuaryNetwork.setCustomOutfit(customOutfitText.trim(), activeCard.id)) {
                                                    actionStatus = "Active outfit set to: ${customOutfitText.trim()} 👗"
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                                ) {
                                    Text("Apply Wardrobe Outfit 👗", color = Color.White, fontWeight = FontWeight.Bold)
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Visual Theme", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { activeTheme = SanctuaryTheme.MIDNIGHT }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))) {
                                        Text("Midnight", fontSize = 11.sp)
                                    }
                                    Button(onClick = { activeTheme = SanctuaryTheme.CYBERPUNK }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))) {
                                        Text("Cyber", fontSize = 11.sp)
                                    }
                                    Button(onClick = { activeTheme = SanctuaryTheme.CRIMSON_ROSE }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))) {
                                        Text("Rose", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Gift Dialog Sheet
            if (isGiftSheetOpen) {
                Dialog(onDismissRequest = { isGiftSheetOpen = false }) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF161B26),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFEC4899)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("🎁 Send a Surprise Gift to ${activeCard.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                            Spacer(modifier = Modifier.height(14.dp))
                            val gifts = listOf("Flowers 💐", "Chocolates 🍫", "Diamond Ring 💍", "Warm Coffee ☕")
                            gifts.forEach { gift ->
                                Button(
                                    onClick = {
                                        isGiftSheetOpen = false
                                        coroutineScope.launch {
                                            val reply = SanctuaryNetwork.sendGift(gift, activeCard.id)
                                            messages = messages + ChatMessageItem("user", "*Gives ${activeCard.name} $gift*")
                                            messages = messages + ChatMessageItem("assistant", reply)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF262C3A))
                                ) {
                                    Text(gift, fontSize = 14.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Fullscreen Image Inspector
            if (selectedImageForViewer != null) {
                val (imgUrl, caption) = selectedImageForViewer!!
                Dialog(
                    onDismissRequest = { selectedImageForViewer = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.95f))
                            .clickable { selectedImageForViewer = null }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = caption,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { selectedImageForViewer = null }) {
                                    Text("✕", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(imgUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = caption,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp)),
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

            // Side Drawer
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
                            Text("🎭 Virtual Companions", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0xFF262C3A))
                            Spacer(modifier = Modifier.height(12.dp))

                            cards.forEach { card ->
                                val isSelected = card.id == activeCard.id
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) Color(0x338B5CF6) else Color(0xFF0F172A),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF8B5CF6) else Color(0x22FFFFFF)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp)
                                        .clickable {
                                            activeCard = card
                                            isDrawerOpen = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(19.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(card.name.take(1), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(card.name, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                                            Text(card.tagline, fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))
                            HorizontalDivider(color = Color(0xFF262C3A))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("🔒 100% Private & Self-Hosted", fontWeight = FontWeight.Bold, color = Color(0xFF10B981), fontSize = 12.sp)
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
    val quoteColor = Color.White
    val normalColor = Color(0xFFE2E8F0)

    val normalizedText = text
        .replace("\\r\\n", "\n")
        .replace("\\n", "\n")
        .replace("<pause>", "")

    return androidx.compose.ui.text.buildAnnotatedString {
        var inQuotes = false
        var i = 0
        val n = normalizedText.length

        while (i < n) {
            val ch = normalizedText[i]

            if (ch == '*' && i + 1 < n && normalizedText[i + 1] == '*') {
                val endDoubleStar = normalizedText.indexOf("**", i + 2)
                if (endDoubleStar != -1) {
                    val speakerName = normalizedText.substring(i + 2, endDoubleStar)
                    withStyle(style = androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Black, color = Color(0xFFF472B6))) {
                        append("👯‍♀️ $speakerName")
                    }
                    i = endDoubleStar + 2
                } else {
                    withStyle(style = androidx.compose.ui.text.SpanStyle(color = if (inQuotes) quoteColor else normalColor)) {
                        append(ch)
                    }
                    i++
                }
            } else if (ch == '"') {
                inQuotes = !inQuotes
                withStyle(style = androidx.compose.ui.text.SpanStyle(color = quoteColor, fontWeight = FontWeight.SemiBold)) {
                    append(ch)
                }
                i++
            } else if (ch == '(') {
                val endParen = normalizedText.indexOf(')', i)
                if (endParen != -1) {
                    val parenText = normalizedText.substring(i, endParen + 1)
                    withStyle(style = androidx.compose.ui.text.SpanStyle(fontStyle = FontStyle.Italic, color = actionColor)) {
                        append(parenText)
                    }
                    i = endParen + 1
                } else {
                    withStyle(style = androidx.compose.ui.text.SpanStyle(color = if (inQuotes) quoteColor else normalColor)) {
                        append(ch)
                    }
                    i++
                }
            } else if (ch == '*') {
                val endStar = normalizedText.indexOf('*', i + 1)
                if (endStar != -1) {
                    val starText = normalizedText.substring(i, endStar + 1)
                    val targetColor = if (inQuotes) quoteColor else actionColor
                    withStyle(style = androidx.compose.ui.text.SpanStyle(fontStyle = FontStyle.Italic, color = targetColor)) {
                        append(starText)
                    }
                    i = endStar + 1
                } else {
                    withStyle(style = androidx.compose.ui.text.SpanStyle(color = if (inQuotes) quoteColor else normalColor)) {
                        append(ch)
                    }
                    i++
                }
            } else {
                withStyle(style = androidx.compose.ui.text.SpanStyle(color = if (inQuotes) quoteColor else normalColor)) {
                    append(ch)
                }
                i++
            }
        }
    }
}

@Composable
fun ChatBubble(
    msg: ChatMessageItem,
    partnerName: String = "Partner",
    onImageClick: (String, String) -> Unit = { _, _ -> },
    onPlayVoice: (String) -> Unit = {}
) {
    val isUser = msg.role == "user"
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val maxBubbleWidth = if (config.screenWidthDp > 600) (config.screenWidthDp * 0.75f).dp else (config.screenWidthDp * 0.88f).dp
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
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 20.dp
            ),
            color = if (isUser) Color(0xD97C3AED) else Color(0xE6161B26),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isUser) Color(0x44C084FC) else Color(0x33EC4899)
            ),
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isUser) "You" else partnerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isUser) Color.White.copy(alpha = 0.9f) else Color(0xFFF472B6)
                    )
                    if (!isUser) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x40EC4899),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66EC4899)),
                            modifier = Modifier.clickable { onPlayVoice(cleanContent) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("🔊", fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Voice Note", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(text = formattedText, fontSize = 15.sp, lineHeight = 24.sp)

                // UNLOCKED MOMENT / PRIVATE PHOTO CARD (ONLY WHEN VALID IMAGE EXISTS)
                val validImgUrl = msg.imageUrl?.takeIf {
                    it.isNotBlank() && it != "null" && it != "undefined" && !it.endsWith("/null") && !it.endsWith("/undefined")
                }
                if (validImgUrl != null) {
                    val fullUrl = if (validImgUrl.startsWith("http")) {
                        validImgUrl
                    } else {
                        val base = SanctuaryNetwork.serverBaseUrl.trimEnd('/')
                        val rel = validImgUrl.trimStart('/')
                        "$base/$rel"
                    }

                    var isLoadFailed by remember { mutableStateOf(false) }

                    if (!isLoadFailed) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF131722),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFEC4899)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onImageClick(fullUrl, "Private Moment from $partnerName ❤️") }
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(fullUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Partner Selfie Image",
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    loading = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(260.dp)
                                                .background(Color(0xFF0F172A)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                CircularProgressIndicator(
                                                    color = Color(0xFFEC4899),
                                                    modifier = Modifier.size(32.dp),
                                                    strokeWidth = 3.dp
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text("✨ Rendering Unlocked Portrait...", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF472B6))
                                            }
                                        }
                                    },
                                    onError = {
                                        isLoadFailed = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 200.dp, max = 400.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 12.dp),
                                    color = Color(0xCCEC4899),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "✨ UNLOCKED MOMENT",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

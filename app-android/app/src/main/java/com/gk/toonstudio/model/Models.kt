package com.gk.toonstudio.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Teen languages jo voice, captions aur on-screen text ke liye chuni ja sakti hain. */
enum class Lang(val label: String) { HINDI("Hindi"), ENGLISH("English"), HINGLISH("Hinglish") }

/** Hindi / English / Hinglish teeno ek saath, taaki bina naya script banaye language badal sake. */
@Serializable
data class Tri(val en: String = "", val hi: String = "", val hinglish: String = "") {
    fun get(lang: Lang): String {
        val v = when (lang) { Lang.ENGLISH -> en; Lang.HINDI -> hi; Lang.HINGLISH -> hinglish }
        return v.ifBlank { listOf(hinglish, en, hi).firstOrNull { it.isNotBlank() } ?: "" }
    }
    fun isBlank() = en.isBlank() && hi.isBlank() && hinglish.isBlank()
}

// ---------------------------------------------------------------- Characters

/** Body ke upar ki extra lines/shapes (jaise brain ki silvatein). Coordinates 0..100 box mein. */
@Serializable
data class DetailPath(
    val path: String,
    val fill: String? = null,
    val stroke: String? = null,
    val width: Float = 2.2f,
)

@Serializable
data class FaceSpec(
    val x: Float = 50f,
    val y: Float = 52f,
    val size: Float = 1f,
    /** round | oval | sleepy | sharp */
    val eyeStyle: String = "round",
    val blush: Boolean = false,
    val brows: Boolean = true,
)

@Serializable
data class LimbSpec(
    /** Haath kahan se nikalte hain (body box mein). */
    val armY: Float = 58f,
    val armLX: Float = 14f,
    val armRX: Float = 86f,
    val armLength: Float = 30f,
    /** Pair kahan se nikalte hain. */
    val legY: Float = 90f,
    val legLX: Float = 40f,
    val legRX: Float = 60f,
    val legLength: Float = 22f,
    val color: String = "#2B2233",
)

@Serializable
data class VoiceSpec(
    /** Gemini TTS prebuilt voice ka naam (Puck, Kore, Charon ...). */
    val name: String = "Puck",
    /** Awaaz ka andaaz, TTS ko style instruction ke roop mein jaata hai. */
    val style: String = "friendly and expressive",
    /** Android (offline) TTS fallback ke liye. */
    val pitch: Float = 1f,
    val rate: Float = 1f,
)

@Serializable
data class CharacterSpec(
    val id: String,
    val name: String,
    val nameHi: String = "",
    val role: String = "",
    val personality: String = "",
    val catchphrase: String = "",
    val body: String = "",
    val fill: String = "#F29BB5",
    val outline: String? = null,
    val details: List<DetailPath> = emptyList(),
    val face: FaceSpec = FaceSpec(),
    val limbs: LimbSpec = LimbSpec(),
    /** none | glasses | crown | headband | cap | mustache | bow | sunhat | tophat | scarf */
    val accessory: String = "none",
    val accessoryColor: String = "#3A3A3A",
    val voice: VoiceSpec = VoiceSpec(),
    /** Sutradhar jaisa character jiska body screen par nahi dikhta. */
    val invisible: Boolean = false,
    /** Kitna bada dikhe (1 = normal). */
    val scale: Float = 1f,
    val builtIn: Boolean = false,
)

// ---------------------------------------------------------------- Plan

@Serializable
data class Line(
    val who: String,
    /** Jo TTS bolega (voice language mein). */
    val say: String,
    /** Awaaz ka tone, jaise "angrily", "whispering". */
    val tone: String = "",
    val emotion: String = "neutral",
    val action: String = "talk",
    /** Kisko dekh kar / kiski taraf point karke bol raha hai. */
    val target: String? = null,
    val cap: Tri = Tri(),
    /** Haath mein emoji prop, jaise "🍪". */
    val prop: String? = null,
    val fx: String? = null,
    /** wide | close | auto */
    val shot: String = "auto",
    /** Baaki characters ka reaction: id -> emotion. */
    val reactions: Map<String, String> = emptyMap(),
)

@Serializable
data class OnScreen(
    val text: Tri = Tri(),
    val sub: Tri = Tri(),
    /** stat | title | label | banner | tip */
    val style: String = "stat",
    /** Scene ki kis line par dikhe (0 se). */
    val atLine: Int = 0,
    /** Kitni lines tak dikhe; null = scene ke ant tak. */
    val forLines: Int? = null,
    /** style=label ke liye: kis character ke upar. */
    val on: String? = null,
    val emoji: String? = null,
)

@Serializable
data class Chart(
    /** line | bar | meter | counter */
    val type: String = "line",
    val title: Tri = Tri(),
    val values: List<Float> = emptyList(),
    val labels: List<String> = emptyList(),
    val unit: String = "",
    /** line chart par chalne wala emoji. */
    val rider: String? = null,
    val atLine: Int = 0,
)

@Serializable
data class Scene(
    val bg: String = "pink_hills",
    val cast: List<String> = emptyList(),
    val lines: List<Line> = emptyList(),
    val onScreen: List<OnScreen> = emptyList(),
    val chart: Chart? = null,
    /** Scene se pehle chhota sa card, jaise "DAY 7". */
    val card: Tri? = null,
)

@Serializable
data class YouTubeMeta(
    val title: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val thumbnailText: String = "",
)

@Serializable
data class Plan(
    val title: Tri = Tri(),
    val voiceLanguage: String = "hinglish",
    val scenes: List<Scene> = emptyList(),
    val newCharacters: List<CharacterSpec> = emptyList(),
    val youtube: YouTubeMeta = YouTubeMeta(),
)

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    prettyPrint = true
    encodeDefaults = true
    allowTrailingComma = true
}

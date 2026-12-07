package com.gk.drawai.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Aspect(val label: String, val ratio: String) {
    LANDSCAPE("16:9 YouTube", "16:9"),
    PORTRAIT("9:16 Shorts/Reels", "9:16"),
    SQUARE("1:1 Post", "1:1");

    /** Export video ka size. */
    fun videoSize(hd1080: Boolean): Pair<Int, Int> = when (this) {
        LANDSCAPE -> if (hd1080) 1920 to 1080 else 1280 to 720
        PORTRAIT -> if (hd1080) 1080 to 1920 else 720 to 1280
        SQUARE -> if (hd1080) 1080 to 1080 else 720 to 720
    }

    /** Preview ke liye halka size. */
    fun previewSize(): Pair<Int, Int> = when (this) {
        LANDSCAPE -> 960 to 540
        PORTRAIT -> 540 to 960
        SQUARE -> 720 to 720
    }

    val widthOverHeight: Float
        get() = when (this) {
            LANDSCAPE -> 16f / 9f
            PORTRAIT -> 9f / 16f
            SQUARE -> 1f
        }
}

enum class RevealStyle(val label: String) {
    SKETCH_BRUSH("Sketch → Brush paint"),
    SKETCH_FOLLOW("Sketch → Paint along lines"),
    SKETCH_SPOT("Sketch → Color from center"),
    SKETCH_FADE("Sketch → Fade in color"),
}

data class ArtStyle(val name: String, val prompt: String)

val ART_STYLES = listOf(
    ArtStyle(
        "Colorful Cartoon",
        "colorful 2D cartoon illustration, bold clean black outlines, flat vibrant colors, simple clean background, explainer video style"
    ),
    ArtStyle(
        "Whiteboard Doodle",
        "hand-drawn doodle illustration on plain white background, clean black ink outlines, bright marker colors, whiteboard explainer style"
    ),
    ArtStyle(
        "Kids Storybook",
        "children's storybook illustration, cute characters, soft bright colors, clean outlines, warm and friendly"
    ),
    ArtStyle(
        "Flat Vector",
        "flat vector illustration, minimal clean shapes, bright colors, clear outlines, plain light background"
    ),
    ArtStyle(
        "Anime",
        "anime style illustration, clean line art, vibrant cel shading, expressive characters"
    ),
    ArtStyle(
        "Comic Book",
        "comic book illustration, thick ink outlines, bold colors, halftone shading, dynamic composition"
    ),
    ArtStyle(
        "Watercolor",
        "watercolor illustration with ink outlines, soft colorful washes, paper texture"
    ),
    ArtStyle(
        "Realistic",
        "realistic colorful digital painting, detailed, cinematic lighting"
    ),
)

data class Cue(val startMs: Long, val endMs: Long, val text: String) {
    fun toJson() = JSONObject().put("s", startMs).put("e", endMs).put("t", text)

    companion object {
        fun fromJson(o: JSONObject) = Cue(o.getLong("s"), o.getLong("e"), o.optString("t"))
    }
}

data class Scene(
    val id: String = UUID.randomUUID().toString().take(8),
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val prompt: String = "",
    val imageFile: String? = null,
) {
    val durationMs get() = (endMs - startMs).coerceAtLeast(1)

    fun toJson() = JSONObject()
        .put("id", id).put("text", text).put("s", startMs).put("e", endMs)
        .put("prompt", prompt).put("img", imageFile ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = Scene(
            id = o.getString("id"),
            text = o.optString("text"),
            startMs = o.getLong("s"),
            endMs = o.getLong("e"),
            prompt = o.optString("prompt"),
            imageFile = if (o.isNull("img")) null else o.optString("img"),
        )
    }
}

data class Project(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "New Video",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val script: String = "",
    val audioFile: String? = null,
    val audioName: String? = null,
    val audioDurationMs: Long = 0,
    val cues: List<Cue> = emptyList(),
    val hasSrt: Boolean = false,
    /** Timing kahan se aayi: "auto" (offline), "srt", "ai", "estimate". */
    val syncMode: String = "",
    /** true = images are made 4 at a time as one 2x2 grid image, then split. */
    val gridMode: Boolean = true,
    val scenes: List<Scene> = emptyList(),
    val aspect: Aspect = Aspect.LANDSCAPE,
    val styleIndex: Int = 0,
    val characterNotes: String = "",
    val secondsPerImage: Int = 6,
    val reveal: RevealStyle = RevealStyle.SKETCH_BRUSH,
    val sketchPortion: Float = 0.5f,
    val showCaptions: Boolean = true,
    val hd1080: Boolean = false,
    val fps: Int = 30,
    val seed: Long = (Math.random() * 1_000_000).toLong(),
) {
    val style: ArtStyle get() = ART_STYLES[styleIndex.coerceIn(0, ART_STYLES.lastIndex)]

    /** Video ki total lambai. */
    val totalDurationMs: Long
        get() = maxOf(audioDurationMs, scenes.lastOrNull()?.endMs ?: 0L, 1000L)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("createdAt", createdAt).put("updatedAt", updatedAt)
        .put("script", script)
        .put("audioFile", audioFile ?: JSONObject.NULL)
        .put("audioName", audioName ?: JSONObject.NULL)
        .put("audioDurationMs", audioDurationMs)
        .put("cues", JSONArray().apply { cues.forEach { put(it.toJson()) } })
        .put("hasSrt", hasSrt)
        .put("syncMode", syncMode)
        .put("gridMode", gridMode)
        .put("scenes", JSONArray().apply { scenes.forEach { put(it.toJson()) } })
        .put("aspect", aspect.name).put("styleIndex", styleIndex)
        .put("characterNotes", characterNotes).put("secondsPerImage", secondsPerImage)
        .put("reveal", reveal.name).put("sketchPortion", sketchPortion.toDouble())
        .put("showCaptions", showCaptions).put("hd1080", hd1080).put("fps", fps).put("seed", seed)

    companion object {
        fun fromJson(o: JSONObject): Project {
            val cues = o.optJSONArray("cues")?.let { a -> (0 until a.length()).map { Cue.fromJson(a.getJSONObject(it)) } } ?: emptyList()
            val scenes = o.optJSONArray("scenes")?.let { a -> (0 until a.length()).map { Scene.fromJson(a.getJSONObject(it)) } } ?: emptyList()
            return Project(
                id = o.getString("id"),
                name = o.optString("name", "Video"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                script = o.optString("script"),
                audioFile = if (o.isNull("audioFile")) null else o.optString("audioFile"),
                audioName = if (o.isNull("audioName")) null else o.optString("audioName"),
                audioDurationMs = o.optLong("audioDurationMs"),
                cues = cues,
                hasSrt = o.optBoolean("hasSrt"),
                syncMode = o.optString("syncMode"),
                gridMode = o.optBoolean("gridMode", true),
                scenes = scenes,
                aspect = runCatching { Aspect.valueOf(o.optString("aspect")) }.getOrDefault(Aspect.LANDSCAPE),
                styleIndex = o.optInt("styleIndex"),
                characterNotes = o.optString("characterNotes"),
                secondsPerImage = o.optInt("secondsPerImage", 6),
                reveal = runCatching { RevealStyle.valueOf(o.optString("reveal")) }.getOrDefault(RevealStyle.SKETCH_BRUSH),
                sketchPortion = o.optDouble("sketchPortion", 0.5).toFloat(),
                showCaptions = o.optBoolean("showCaptions", true),
                hd1080 = o.optBoolean("hd1080"),
                fps = o.optInt("fps", 30),
                seed = o.optLong("seed", 42),
            )
        }
    }
}

fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val tenth = (ms % 1000) / 100
    return "%d:%02d.%d".format(totalSec / 60, totalSec % 60, tenth)
}

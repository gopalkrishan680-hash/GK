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
    /** How this visual comes onto the board. */
    val anim: VisualAnim = VisualAnim.AUTO,
    /** 0 = auto, 1 = always start a new board here, -1 = keep on the same board. */
    val boardBreak: Int = 0,
    /** Cut this visual out of its background on doodle boards. */
    val removeBg: Boolean = true,
    /** On-screen text: null = automatic, "" = none, otherwise this text. */
    val onText: String? = null,
    val textAnim: TextAnim = TextAnim.AUTO,
    /** Colour filling style id for this scene, -1 = from the project setting. */
    val fillStyle: Int = -1,
) {
    val durationMs get() = (endMs - startMs).coerceAtLeast(1)

    fun toJson() = JSONObject()
        .put("id", id).put("text", text).put("s", startMs).put("e", endMs)
        .put("prompt", prompt).put("img", imageFile ?: JSONObject.NULL)
        .put("anim", anim.name).put("boardBreak", boardBreak).put("removeBg", removeBg)
        .put("onText", onText ?: JSONObject.NULL).put("textAnim", textAnim.name).put("fill", fillStyle)

    companion object {
        fun fromJson(o: JSONObject) = Scene(
            id = o.getString("id"),
            text = o.optString("text"),
            startMs = o.getLong("s"),
            endMs = o.getLong("e"),
            prompt = o.optString("prompt"),
            imageFile = if (o.isNull("img")) null else o.optString("img"),
            anim = runCatching { VisualAnim.valueOf(o.optString("anim")) }.getOrDefault(VisualAnim.AUTO),
            boardBreak = o.optInt("boardBreak", 0),
            removeBg = o.optBoolean("removeBg", true),
            onText = if (!o.has("onText") || o.isNull("onText")) null else o.optString("onText"),
            textAnim = runCatching { TextAnim.valueOf(o.optString("textAnim")) }.getOrDefault(TextAnim.AUTO),
            fillStyle = o.optInt("fill", -1),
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
    val gridLayout: GridLayout = GridLayout.G2x2,
    val scenes: List<Scene> = emptyList(),
    val aspect: Aspect = Aspect.LANDSCAPE,
    val styleIndex: Int = 1,
    val characterNotes: String = "",
    val secondsPerImage: Int = 4,
    val reveal: RevealStyle = RevealStyle.SKETCH_BRUSH,
    val sketchPortion: Float = 0.5f,
    val showCaptions: Boolean = true,
    val hd1080: Boolean = true,
    val fps: Int = 30,
    val seed: Long = (Math.random() * 1_000_000).toLong(),
    /** Doodle board (free placement, VideoScribe style) or one full-screen scene at a time. */
    val boardMode: BoardMode = BoardMode.FREE,
    /** Most visuals on one board (the real number varies with the script). */
    val maxPerBoard: Int = 4,
    /** Seed for board layouts; "Shuffle layouts" changes it. */
    val layoutSeed: Long = (Math.random() * 1_000_000_000).toLong(),
    val boardTransition: BoardTransition = BoardTransition.AUTO,
    /** Camera zooms to the visual being drawn, then shows the whole board. */
    val cameraMoves: Boolean = true,
    /** Remove the plain background of AI images so they look like doodles on the board. */
    val cutout: Boolean = true,
    /** A different colour-filling style for every scene (true) or [fillStyle] everywhere. */
    val fillMix: Boolean = true,
    val fillStyle: Int = 0,
    /** Families allowed in the mix (names of FillFamily); empty = all. */
    val fillFamilies: Set<String> = emptySet(),
    /** Put key words / numbers from the script on screen automatically. */
    val autoText: Boolean = true,
    /** 0 = only important bits, 1 = normal, 2 = lots. */
    val textAmount: Int = 1,
    val textAnim: TextAnim = TextAnim.AUTO,
    /** Balance mode: visuals and texts share the board space ([textShare] % goes to the texts). */
    val textBalance: Boolean = true,
    /** Share of the space for on-screen text, in percent (the rest is for the visuals). 40 = 60:40. */
    val textShare: Int = 40,
    /** Script the text plan was made for (to warn when the script changed after it). */
    val textPlanFor: String = "",
    /** Captions highlight the word being spoken. */
    val karaoke: Boolean = true,
    /** Language of the on-screen texts (SAME = as the script, no translation). */
    val textLang: TextLang = TextLang.SAME,
    /** Translations of on-screen texts: key "LANG|source text" → text shown. Made by AI, editable. */
    val textTr: Map<String, String> = emptyMap(),
    /** Text plan from ChatGPT / Gemini / Claude: where texts go and each text in English, Hindi and Hinglish. */
    val textPlan: List<TextPlanItem> = emptyList(),
    /** Background music: a built-in mood, your own file (CUSTOM) or none. */
    val music: MusicMood = MusicMood.CURIOUS,
    /** Your own music file in the project folder (for CUSTOM). */
    val musicFile: String? = null,
    val musicName: String = "",
    /** 0..1 */
    val musicVolume: Float = 0.5f,
    /** Music gets quieter while the narrator speaks. */
    val duck: Boolean = true,
    /** Pen scribbles, pops, dings and soft whooshes. */
    val sfx: Boolean = true,
    val sfxVolume: Float = 0.6f,
    /** Whooshes on their own, kept low by default. */
    val whooshVolume: Float = 0.2f,
    val boardTheme: BoardTheme = BoardTheme.PAPER,
    val vignette: Boolean = true,
    /** Marker circles / arrows on key points (numbers, amounts, words in caps). */
    val emphasis: Boolean = true,
    /** Big title + zoom in the first seconds. */
    val hook: Boolean = true,
    /** Title of the hook ("" = automatic). */
    val hookText: String = "",
    /** Upscale and sharpen small images (grid panels) when they are saved. */
    val enhance: Boolean = true,
    /** End card after the voiceover: title + "Like & Subscribe". */
    val outro: Boolean = true,
    val outroText: String = "Like & Subscribe",
    /** End card shows the channel logo (if one is uploaded) instead of the title. */
    val outroLogo: Boolean = true,
    /** Logo cut to a circle, like a YouTube profile picture. */
    val logoRound: Boolean = true,
    val yt: YtKit = YtKit(),
) {
    /** Doodle boards use cut-out objects → square images work best. */
    val imageAspect: Aspect
        get() = if (boardMode == BoardMode.FREE) Aspect.SQUARE else aspect

    /** Shape of one whole grid image: panel shape × columns / rows, nearest shape the AI can make. */
    val gridImageAspect: Aspect
        get() {
            val r = imageAspect.widthOverHeight * gridLayout.cols / gridLayout.rows
            return when {
                r > 1.3f -> Aspect.LANDSCAPE
                r < 0.77f -> Aspect.PORTRAIT
                else -> Aspect.SQUARE
            }
        }

    val isolatedObjects: Boolean get() = boardMode == BoardMode.FREE && cutout

    val style: ArtStyle get() = ART_STYLES[styleIndex.coerceIn(0, ART_STYLES.lastIndex)]

    /** Length of the outro card after the voiceover. */
    val outroMs: Long get() = if (outro && scenes.isNotEmpty()) 3500L else 0L

    /** Length of the finished video (voiceover + outro). */
    val videoDurationMs: Long get() = totalDurationMs + outroMs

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
        .put("boardMode", boardMode.name).put("maxPerBoard", maxPerBoard).put("layoutSeed", layoutSeed)
        .put("boardTransition", boardTransition.name).put("cameraMoves", cameraMoves).put("cutout", cutout)
        .put("fillMix", fillMix).put("fillStyle", fillStyle).put("fillFamilies", org.json.JSONArray(fillFamilies.toList()))
        .put("autoText", autoText).put("textAmount", textAmount).put("textAnim", textAnim.name).put("karaoke", karaoke)
        .put("textBalance", textBalance).put("textShare", textShare).put("textPlanFor", textPlanFor)
        .put("outro", outro).put("outroText", outroText).put("outroLogo", outroLogo).put("logoRound", logoRound).put("gridLayout", gridLayout.name)
        .put("music", music.name).put("musicFile", musicFile ?: JSONObject.NULL).put("musicName", musicName)
        .put("musicVolume", musicVolume.toDouble()).put("duck", duck).put("sfx", sfx).put("sfxVolume", sfxVolume.toDouble())
        .put("whooshVolume", whooshVolume.toDouble()).put("boardTheme", boardTheme.name).put("vignette", vignette)
        .put("emphasis", emphasis).put("hook", hook).put("hookText", hookText).put("enhance", enhance)
        .put("textLang", textLang.name).put("textTr", JSONObject().apply { textTr.forEach { (k, v) -> put(k, v) } })
        .put("textPlan", JSONArray().apply { textPlan.forEach { put(it.toJson()) } })
        .put("yt", yt.toJson())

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
                // Old projects (before doodle boards) keep one scene per screen
                boardMode = runCatching { BoardMode.valueOf(o.optString("boardMode")) }.getOrDefault(BoardMode.SINGLE),
                maxPerBoard = o.optInt("maxPerBoard", 5),
                layoutSeed = o.optLong("layoutSeed", o.optLong("seed", 42) * 7 + 3),
                boardTransition = runCatching { BoardTransition.valueOf(o.optString("boardTransition")) }.getOrDefault(BoardTransition.AUTO),
                cameraMoves = o.optBoolean("cameraMoves", true),
                cutout = o.optBoolean("cutout", true),
                // Old projects keep their single reveal style
                fillMix = o.optBoolean("fillMix", false),
                fillStyle = if (o.has("fillStyle")) o.optInt("fillStyle") else com.gk.drawai.draw.FillStyles.legacy(
                    runCatching { RevealStyle.valueOf(o.optString("reveal")) }.getOrDefault(RevealStyle.SKETCH_BRUSH)
                ),
                fillFamilies = o.optJSONArray("fillFamilies")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
                autoText = o.optBoolean("autoText", false),
                textAmount = o.optInt("textAmount", 1),
                textAnim = runCatching { TextAnim.valueOf(o.optString("textAnim")) }.getOrDefault(TextAnim.AUTO),
                karaoke = o.optBoolean("karaoke", false),
                outro = o.optBoolean("outro", false),
                gridLayout = runCatching { GridLayout.valueOf(o.optString("gridLayout")) }.getOrDefault(GridLayout.G2x2),
                outroText = o.optString("outroText", "Like & Subscribe"),
                outroLogo = o.optBoolean("outroLogo", true),
                logoRound = o.optBoolean("logoRound", true),
                // Old projects stay as they were: no music, sounds, theme, hook or marks
                music = runCatching { MusicMood.valueOf(o.optString("music")) }.getOrDefault(MusicMood.OFF),
                musicFile = o.optString("musicFile").takeIf { o.has("musicFile") && !o.isNull("musicFile") && it.isNotBlank() },
                musicName = o.optString("musicName", ""),
                musicVolume = o.optDouble("musicVolume", 0.5).toFloat(),
                duck = o.optBoolean("duck", true),
                sfx = o.optBoolean("sfx", false),
                sfxVolume = o.optDouble("sfxVolume", 0.6).toFloat(),
                whooshVolume = o.optDouble("whooshVolume", 0.2).toFloat(),
                boardTheme = runCatching { BoardTheme.valueOf(o.optString("boardTheme")) }.getOrDefault(BoardTheme.WHITE),
                vignette = o.optBoolean("vignette", false),
                emphasis = o.optBoolean("emphasis", false),
                hook = o.optBoolean("hook", false),
                hookText = o.optString("hookText", ""),
                enhance = o.optBoolean("enhance", true),
                textLang = runCatching { TextLang.valueOf(o.optString("textLang")) }.getOrDefault(TextLang.SAME),
                textTr = o.optJSONObject("textTr")?.let { j -> j.keys().asSequence().associateWith { j.optString(it) } } ?: emptyMap(),
                textBalance = o.optBoolean("textBalance", true),
                textShare = o.optInt("textShare", 40).coerceIn(10, 60),
                textPlanFor = o.optString("textPlanFor", ""),
                textPlan = o.optJSONArray("textPlan")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(TextPlanItem::fromJson) } } ?: emptyList(),
                yt = o.optJSONObject("yt")?.let { YtKit.fromJson(it) } ?: YtKit(),
            )
        }
    }
}

fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val tenth = (ms % 1000) / 100
    return "%d:%02d.%d".format(totalSec / 60, totalSec % 60, tenth)
}

enum class BoardTransition(val label: String) {
    AUTO("Auto mix"), SLIDE("Slide"), FADE("Fade"), ZOOM("Zoom"), MORPH("Morph"), CUT("Cut")
}

enum class BoardMode(val label: String) {
    FREE("Doodle board (free placement)"),
    SINGLE("One scene per screen"),
}

/** How many scenes one generated grid image holds. */
enum class GridLayout(val cols: Int, val rows: Int, val label: String) {
    G2x2(2, 2, "2x2 (4 scenes)"), G3x2(3, 2, "3x2 (6 scenes)"), G3x3(3, 3, "3x3 (9 scenes)");
    val size get() = cols * rows
}

/** Background music. Built-in moods are made by the app itself (no copyright issues). */
enum class MusicMood(val label: String) {
    OFF("No music"), CALM("Calm"), CURIOUS("Curious"), UPBEAT("Upbeat"), INSPIRING("Inspiring"),
    SUSPENSE("Suspense"), CUSTOM("My music"),
}

/** What the board looks like. */
enum class BoardTheme(val label: String, val paper: Int, val dark: Boolean) {
    WHITE("White", 0xFFFDFBF5.toInt(), false),
    PAPER("Paper", 0xFFF8F3E6.toInt(), false),
    NOTEBOOK("Grid notebook", 0xFFFCFCF8.toInt(), false),
    LINED("Lined page", 0xFFFDFCF6.toInt(), false),
    CHALK("Chalkboard", 0xFF2E3B36.toInt(), true),
    DOTS("Dot grid", 0xFFFCFBF7.toInt(), false),
    WHITEBOARD("Whiteboard", 0xFFF6F8F9.toInt(), false),
    KRAFT("Kraft paper", 0xFFD9BF95.toInt(), false),
    SKETCHBOOK("Sketchbook", 0xFFFBF7EC.toInt(), false),
    PASTEL("Pastel", 0xFFFDF8F3.toInt(), false),
    DOODLE("Doodle frame", 0xFFFDFCF8.toInt(), false),
    GREEN_BOARD("Green board", 0xFF2C4D3D.toInt(), true),
    BLUEPRINT("Blueprint", 0xFF1D4470.toInt(), true),
}

/** Language of the on-screen texts. */
enum class TextLang(val label: String, val prompt: String) {
    SAME("Same as script", ""),
    ENGLISH("English", "English"),
    HINDI("Hindi", "Hindi in Devanagari script"),
    HINGLISH("Hinglish", "Hinglish (Hindi written in Roman/English letters)"),
}

/**
 * One on-screen text of the text plan: [say] = the exact words of the script where it appears (it is timed to
 * them), and the text itself in each language.
 */
data class TextPlanItem(
    val say: String,
    val en: String,
    val hi: String,
    val hinglish: String,
) {
    /** The text in [lang] (falls back to another language when that one is empty). */
    fun text(lang: TextLang): String = when (lang) {
        TextLang.HINDI -> hi.ifBlank { hinglish.ifBlank { en } }
        TextLang.HINGLISH -> hinglish.ifBlank { en.ifBlank { hi } }
        else -> en.ifBlank { hinglish.ifBlank { hi } }
    }

    fun with(lang: TextLang, v: String) = when (lang) {
        TextLang.HINDI -> copy(hi = v)
        TextLang.HINGLISH -> copy(hinglish = v)
        else -> copy(en = v)
    }

    fun toJson(): JSONObject = JSONObject().put("say", say).put("en", en).put("hi", hi).put("hinglish", hinglish)

    companion object {
        fun fromJson(o: JSONObject) = TextPlanItem(o.optString("say"), o.optString("en"), o.optString("hi"), o.optString("hinglish"))
    }
}

/** How on-screen text appears. */
enum class TextAnim(val label: String) {
    AUTO("Auto mix"), DRAW("Handwrite"), POP("Pop up"), TYPE("Typewriter"), PAN("Pan in"),
    BOUNCE("Bounce"), HIGHLIGHT("Marker"), ZOOM("Zoom"), STAMP("Stamp"), WAVE("Wave")
}

/** How a visual appears. MORPH = the previous visual smoothly turns into this one. */
enum class VisualAnim(val label: String) {
    AUTO("Auto"), DRAW("Draw"), POP("Pop"), SLIDE("Slide in"), FADE("Fade"), MORPH("Morph")
}

/** YouTube kit: everything needed to upload the video. */
/** One thumbnail idea of the kit: what it shows ([idea]), the big words ([text]) and the image prompt. */
data class ThumbIdea(
    val prompt: String,
    val text: String = "",
    val idea: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("prompt", prompt).put("text", text).put("idea", idea)

    companion object {
        fun fromJson(o: JSONObject) = ThumbIdea(o.optString("prompt"), o.optString("text"), o.optString("idea"))
    }
}

/** YouTube kit (as in Vox Studio): titles, description with chapters, tags, hashtags, 3 thumbnail prompts + the thumbnail maker. */
data class YtKit(
    val titles: List<String> = emptyList(),
    val title: String = "",
    val description: String = "",
    val tags: String = "",
    val hashtags: String = "",
    /** "Auto" = like the script; or Hinglish / Hindi / English. */
    val language: String = "Auto",
    /** 3 thumbnail prompts (make all three, keep the best). */
    val thumbIdeas: List<ThumbIdea> = emptyList(),
    /** The description that was already made English automatically (so it is not done twice). */
    val autoEn: String = "",
    // thumbnail maker
    val thumbText: String = "",
    val thumbHighlight: String = "",
    /** Scene id of the picture, or [FRAME_PICTURE] for a frame of the video. */
    val thumbSceneId: String? = null,
    /** "right" / "left": where the person goes. */
    val thumbSide: String = "right",
    /** "yellow" / "red" / "accent": the highlight word colour. */
    val thumbCol: String = "yellow",
    /** "circle" / "arrow" / "both" / "none". */
    val thumbExtra: String = "circle",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("titles", JSONArray().apply { titles.forEach { put(it) } })
        .put("title", title).put("description", description).put("tags", tags).put("hashtags", hashtags).put("language", language)
        .put("thumbIdeas", JSONArray().apply { thumbIdeas.forEach { put(it.toJson()) } }).put("autoEn", autoEn)
        .put("thumbText", thumbText).put("thumbHighlight", thumbHighlight).put("thumbSceneId", thumbSceneId ?: JSONObject.NULL)
        .put("thumbSide", thumbSide).put("thumbCol", thumbCol).put("thumbExtra", thumbExtra)

    companion object {
        fun fromJson(o: JSONObject) = YtKit(
            titles = o.optJSONArray("titles")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
            title = o.optString("title"), description = o.optString("description"),
            tags = o.optString("tags"), hashtags = o.optString("hashtags"),
            language = o.optString("language", "Auto"),
            thumbIdeas = o.optJSONArray("thumbIdeas")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(ThumbIdea::fromJson) } } ?: emptyList(),
            autoEn = o.optString("autoEn"),
            thumbText = o.optString("thumbText"), thumbHighlight = o.optString("thumbHighlight"),
            thumbSceneId = if (o.isNull("thumbSceneId")) null else o.optString("thumbSceneId"),
            thumbSide = o.optString("thumbSide", "right"), thumbCol = o.optString("thumbCol", "yellow"), thumbExtra = o.optString("thumbExtra", "circle"),
        )
    }
}

const val FRAME_PICTURE = "__frame"

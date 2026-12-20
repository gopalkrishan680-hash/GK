package com.gk.toonstudio.data

import android.content.Context
import android.content.SharedPreferences
import com.gk.toonstudio.audio.MixOptions
import com.gk.toonstudio.model.AppJson
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.model.Plan
import com.gk.toonstudio.render.RenderSettings
import com.gk.toonstudio.tts.VoiceSettings
import kotlinx.serialization.Serializable
import java.io.File

data class AppSettings(
    val apiKey: String = "",
    val ttsModel: String = com.gk.toonstudio.tts.GeminiTts.DEFAULT_MODEL,
    val gapSeconds: Float = 21f,
    val engine: String = "gemini",
    val vertical: Boolean = false,
    val hd1080: Boolean = false,
    val fps: Int = 30,
    val captionsOn: Boolean = true,
    val captionLang: Lang = Lang.HINGLISH,
    val onScreenOn: Boolean = true,
    val onScreenLang: Lang = Lang.ENGLISH,
    val titleCard: Boolean = true,
    val outro: Boolean = true,
    val sfx: Boolean = true,
    val musicPath: String? = null,
    val musicName: String = "",
    val musicVolume: Float = 0.12f,
    val channelName: String = "",
    val watermark: Boolean = true,
) {
    fun render(): RenderSettings {
        val (w, h) = if (hd1080) Pair(1920, 1080) else Pair(1280, 720)
        return RenderSettings(
            width = if (vertical) h else w, height = if (vertical) w else h, fps = fps,
            captionsOn = captionsOn, captionLang = captionLang, onScreenOn = onScreenOn, onScreenLang = onScreenLang,
            titleCard = titleCard, outro = outro, channelName = channelName, watermark = watermark,
        )
    }
    fun voice() = VoiceSettings(engine, apiKey, ttsModel, gapSeconds)
    fun mix() = MixOptions(sfx = sfx, musicPath = musicPath?.takeIf { File(it).exists() }, musicVolume = musicVolume)
}

class SettingsStore(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load() = AppSettings(
        apiKey = p.getString("apiKey", "") ?: "",
        // purane (band ho chuke) 2.5 / 3.1 TTS models apne aap naye model par
        ttsModel = (p.getString("ttsModel", null) ?: AppSettings().ttsModel)
            .let { if (com.gk.toonstudio.tts.GeminiTts.isLegacy(it)) AppSettings().ttsModel else it },
        gapSeconds = p.getFloat("gapSeconds", 21f),
        engine = p.getString("engine", "gemini") ?: "gemini",
        vertical = p.getBoolean("vertical", false),
        hd1080 = p.getBoolean("hd1080", false),
        fps = p.getInt("fps", 30),
        captionsOn = p.getBoolean("captionsOn", true),
        captionLang = Lang.valueOf(p.getString("captionLang", Lang.HINGLISH.name)!!),
        onScreenOn = p.getBoolean("onScreenOn", true),
        onScreenLang = Lang.valueOf(p.getString("onScreenLang", Lang.ENGLISH.name)!!),
        titleCard = p.getBoolean("titleCard", true),
        outro = p.getBoolean("outro", true),
        sfx = p.getBoolean("sfx", true),
        musicPath = p.getString("musicPath", null),
        musicName = p.getString("musicName", "") ?: "",
        musicVolume = p.getFloat("musicVolume", 0.12f),
        channelName = p.getString("channelName", "") ?: "",
        watermark = p.getBoolean("watermark", true),
    )

    fun save(s: AppSettings) = p.edit()
        .putString("apiKey", s.apiKey).putString("ttsModel", s.ttsModel).putFloat("gapSeconds", s.gapSeconds)
        .putString("engine", s.engine).putBoolean("vertical", s.vertical).putBoolean("hd1080", s.hd1080).putInt("fps", s.fps)
        .putBoolean("captionsOn", s.captionsOn).putString("captionLang", s.captionLang.name)
        .putBoolean("onScreenOn", s.onScreenOn).putString("onScreenLang", s.onScreenLang.name)
        .putBoolean("titleCard", s.titleCard).putBoolean("outro", s.outro).putBoolean("sfx", s.sfx)
        .putString("musicPath", s.musicPath).putString("musicName", s.musicName).putFloat("musicVolume", s.musicVolume)
        .putString("channelName", s.channelName).putBoolean("watermark", s.watermark)
        .apply()

    fun usedTopics(): Set<Int> = p.getStringSet("usedTopics", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
    fun markUsed(id: Int) = p.edit().putStringSet("usedTopics", usedTopics().map { it.toString() }.toSet() + id.toString()).apply()
    var currentProject: String?
        get() = p.getString("currentProject", null)
        set(v) { p.edit().putString("currentProject", v).apply() }
}

@Serializable
data class Project(
    val id: String,
    val topic: String,
    val created: Long,
    val plan: Plan,
    val lastVideo: String? = null,
)

class ProjectStore(private val dir: File) {
    init { dir.mkdirs() }

    fun list(): List<Project> = dir.listFiles()?.mapNotNull { d ->
        runCatching { AppJson.decodeFromString(Project.serializer(), File(d, "project.json").readText()) }.getOrNull()
    }?.sortedByDescending { it.created } ?: emptyList()

    fun load(id: String): Project? = runCatching {
        AppJson.decodeFromString(Project.serializer(), File(dir, "$id/project.json").readText())
    }.getOrNull()

    fun save(p: Project) {
        val d = File(dir, p.id).apply { mkdirs() }
        File(d, "project.json").writeText(AppJson.encodeToString(Project.serializer(), p))
    }

    fun delete(id: String) = File(dir, id).deleteRecursively()
    fun folder(id: String) = File(dir, id).apply { mkdirs() }
}

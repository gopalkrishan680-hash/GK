package com.gk.voicetwin.data

import com.gk.voicetwin.dsp.VoiceStyle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class VoiceProfile(
    val id: String,
    val name: String,
    val createdAt: Long,
    val dir: File,
    val hasClean: Boolean = false,
    val embedding: FloatArray? = null,
    val qualityScore: Int? = null,
    val cleanQualityScore: Int? = null,
    val styleId: String = VoiceStyle.NATURAL.id,
    val customStyle: VoiceStyle? = null,
    val consent: Boolean = false,
    val f0: Double? = null,   // median speaking pitch in Hz
    val engineVersion: Int = 1, // 2 = built with the v1.3 cleaner (harmonics-safe)
) {
    val rawFile get() = File(dir, "raw.wav")
    val cleanFile get() = File(dir, "clean.wav")
    val stylesDir get() = File(dir, "styles")
    fun styleFile(id: String) = File(stylesDir, "$id.wav")
    val isReady get() = embedding != null && consent
    val selectedStyle: VoiceStyle get() = if (styleId == "custom" && customStyle != null) customStyle else VoiceStyle.byId(styleId)
}

data class OutputItem(
    val id: String,
    val title: String,
    val createdAt: Long,
    val dir: File,
    val voiceName: String,
    val styleName: String,
    val durationSec: Double,
    val similarity: Int? = null,
    val kind: String = "convert",          // "convert" or "script"
    val musicDb: Double? = null,           // background music level (null = no music)
    val duckDb: Double = 12.0,
) {
    val inputFile get() = File(dir, "input.wav")       // voiceover as recorded/imported (22.05 kHz)
    val convertedFile get() = File(dir, "converted.wav") // raw AI output, before style
    val finalFile get() = File(dir, "final.wav")       // styled, 44.1 kHz, watermarked
    val linesFile get() = File(dir, "lines.json")      // sentence timings (script voiceovers)
    val srtFile get() = File(dir, "subtitles.srt")
    val musicFile get() = File(dir, "music.wav")
    val scriptFile get() = File(dir, "script.txt")
    val hasMusic get() = musicDb != null && musicFile.exists()
}

object Json {
    fun style(s: VoiceStyle) = JSONObject().apply {
        put("id", s.id); put("name", s.name); put("description", s.description)
        put("pitch", s.pitch); put("speed", s.speed); put("bass", s.bassDb); put("presence", s.presenceDb)
        put("treble", s.trebleDb); put("punch", s.punch); put("volume", s.volumeDb); put("variation", s.variation)
    }

    fun style(o: JSONObject) = VoiceStyle(
        o.getString("id"), o.getString("name"), o.optString("description"),
        o.optDouble("pitch", 0.0), o.optDouble("speed", 1.0), o.optDouble("bass", 0.0), o.optDouble("presence", 0.0),
        o.optDouble("treble", 0.0), o.optDouble("punch", 0.3), o.optDouble("volume", 0.0), o.optDouble("variation", 0.3),
    )

    fun profile(p: VoiceProfile) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("createdAt", p.createdAt); put("hasClean", p.hasClean)
        p.embedding?.let { e -> put("embedding", JSONArray().apply { e.forEach { put(it.toDouble()) } }) }
        p.qualityScore?.let { put("quality", it) }
        p.cleanQualityScore?.let { put("cleanQuality", it) }
        put("styleId", p.styleId); put("consent", p.consent); p.f0?.let { put("f0", it) }; put("engineVersion", p.engineVersion)
        p.customStyle?.let { put("customStyle", style(it)) }
    }

    fun profile(o: JSONObject, dir: File) = VoiceProfile(
        id = o.getString("id"), name = o.getString("name"), createdAt = o.getLong("createdAt"), dir = dir,
        hasClean = o.optBoolean("hasClean"),
        embedding = o.optJSONArray("embedding")?.let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } },
        qualityScore = if (o.has("quality")) o.getInt("quality") else null,
        cleanQualityScore = if (o.has("cleanQuality")) o.getInt("cleanQuality") else null,
        styleId = o.optString("styleId", VoiceStyle.NATURAL.id),
        customStyle = o.optJSONObject("customStyle")?.let { style(it) },
        consent = o.optBoolean("consent"),
        f0 = if (o.has("f0")) o.getDouble("f0") else null,
        engineVersion = o.optInt("engineVersion", 1),
    )

    fun output(i: OutputItem) = JSONObject().apply {
        put("id", i.id); put("title", i.title); put("createdAt", i.createdAt); put("voiceName", i.voiceName)
        put("styleName", i.styleName); put("duration", i.durationSec); i.similarity?.let { put("similarity", it) }
        put("kind", i.kind); i.musicDb?.let { put("musicDb", it) }; put("duckDb", i.duckDb)
    }

    fun output(o: JSONObject, dir: File) = OutputItem(
        o.getString("id"), o.getString("title"), o.getLong("createdAt"), dir, o.optString("voiceName"),
        o.optString("styleName"), o.optDouble("duration"), if (o.has("similarity")) o.getInt("similarity") else null,
        kind = o.optString("kind", "convert"),
        musicDb = if (o.has("musicDb")) o.getDouble("musicDb") else null,
        duckDb = o.optDouble("duckDb", 12.0),
    )
}

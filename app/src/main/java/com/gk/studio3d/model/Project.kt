package com.gk.studio3d.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ClipType { PHOTO, VIDEO }

enum class Aspect(val label: String, val w: Int, val h: Int) {
    PORTRAIT("9:16 Shorts", 9, 16),
    LANDSCAPE("16:9 YouTube", 16, 9),
    SQUARE("1:1", 1, 1),
    FOUR_FIVE("4:5 Insta", 4, 5);

    val ratio: Float get() = w.toFloat() / h
}

enum class TextPos(val label: String) { TOP("Upar"), CENTER("Beech"), BOTTOM("Neeche") }

data class Clip(
    val id: String = UUID.randomUUID().toString(),
    val type: ClipType,
    /** PHOTO: absolute path of the imported image. VIDEO: content uri string. */
    val source: String,
    val name: String = "",
    // ---- photo (3D) settings ----
    val durationMs: Long = 5000,
    val preset: MotionPreset = MotionPreset.ZOOM_IN,
    val intensity: Float = 0.5f,
    val focus: Float = 0f,
    val vignette: Float = 0f,
    // ---- video settings ----
    val sourceDurationMs: Long = 0,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = 0,
    val muteOriginal: Boolean = false,
) {
    /** Length of this clip in the final video. */
    val playMs: Long
        get() = when (type) {
            ClipType.PHOTO -> durationMs
            ClipType.VIDEO -> {
                val end = if (trimEndMs > 0) trimEndMs else sourceDurationMs
                (end - trimStartMs).coerceAtLeast(100)
            }
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type.name); put("source", source); put("name", name)
        put("durationMs", durationMs); put("preset", preset.name); put("intensity", intensity.toDouble())
        put("focus", focus.toDouble()); put("vignette", vignette.toDouble())
        put("sourceDurationMs", sourceDurationMs); put("trimStartMs", trimStartMs); put("trimEndMs", trimEndMs)
        put("muteOriginal", muteOriginal)
    }

    companion object {
        fun fromJson(o: JSONObject) = Clip(
            id = o.getString("id"),
            type = ClipType.valueOf(o.getString("type")),
            source = o.getString("source"),
            name = o.optString("name"),
            durationMs = o.optLong("durationMs", 5000),
            preset = runCatching { MotionPreset.valueOf(o.optString("preset")) }.getOrDefault(MotionPreset.ZOOM_IN),
            intensity = o.optDouble("intensity", 0.5).toFloat(),
            focus = o.optDouble("focus", 0.0).toFloat(),
            vignette = o.optDouble("vignette", 0.0).toFloat(),
            sourceDurationMs = o.optLong("sourceDurationMs"),
            trimStartMs = o.optLong("trimStartMs"),
            trimEndMs = o.optLong("trimEndMs"),
            muteOriginal = o.optBoolean("muteOriginal"),
        )
    }
}

data class TextItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val position: TextPos = TextPos.BOTTOM,
    /** Text height as a fraction of the video height. */
    val size: Float = 0.045f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val background: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("text", text); put("startMs", startMs); put("endMs", endMs)
        put("position", position.name); put("size", size.toDouble()); put("color", color); put("background", background)
    }

    companion object {
        fun fromJson(o: JSONObject) = TextItem(
            id = o.getString("id"),
            text = o.getString("text"),
            startMs = o.getLong("startMs"),
            endMs = o.getLong("endMs"),
            position = runCatching { TextPos.valueOf(o.optString("position")) }.getOrDefault(TextPos.BOTTOM),
            size = o.optDouble("size", 0.045).toFloat(),
            color = o.optInt("color", 0xFFFFFFFF.toInt()),
            background = o.optBoolean("background", true),
        )
    }
}

data class Project(
    val clips: List<Clip> = emptyList(),
    val aspect: Aspect = Aspect.PORTRAIT,
    /** Short side of the output in pixels: 720 or 1080. */
    val quality: Int = 1080,
    val fps: Int = 30,
    val fade: Boolean = true,
    val fadeMs: Long = 400,
    val musicUri: String? = null,
    val musicName: String = "",
    val musicVolume: Float = 0.8f,
    val originalVolume: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val grayscale: Boolean = false,
    val texts: List<TextItem> = emptyList(),
) {
    val totalMs: Long get() = clips.sumOf { it.playMs }

    /** Output size, both sides even and the short side = quality. */
    val outWidth: Int get() = if (aspect.w <= aspect.h) quality else even(quality * aspect.ratio)
    val outHeight: Int get() = if (aspect.w <= aspect.h) even(quality / aspect.ratio) else quality

    fun toJson(): JSONObject = JSONObject().apply {
        put("clips", JSONArray().apply { clips.forEach { put(it.toJson()) } })
        put("aspect", aspect.name); put("quality", quality); put("fps", fps)
        put("fade", fade); put("fadeMs", fadeMs)
        put("musicUri", musicUri ?: ""); put("musicName", musicName)
        put("musicVolume", musicVolume.toDouble()); put("originalVolume", originalVolume.toDouble())
        put("brightness", brightness.toDouble()); put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble()); put("grayscale", grayscale)
        put("texts", JSONArray().apply { texts.forEach { put(it.toJson()) } })
    }

    companion object {
        /** Video encoders are happiest with sizes divisible by 8. */
        private fun even(v: Float): Int = (Math.round(v / 8f) * 8)

        fun fromJson(o: JSONObject): Project {
            val clips = o.optJSONArray("clips")?.let { a -> (0 until a.length()).map { Clip.fromJson(a.getJSONObject(it)) } } ?: emptyList()
            val texts = o.optJSONArray("texts")?.let { a -> (0 until a.length()).map { TextItem.fromJson(a.getJSONObject(it)) } } ?: emptyList()
            return Project(
                clips = clips,
                aspect = runCatching { Aspect.valueOf(o.optString("aspect")) }.getOrDefault(Aspect.PORTRAIT),
                quality = o.optInt("quality", 1080),
                fps = o.optInt("fps", 30),
                fade = o.optBoolean("fade", true),
                fadeMs = o.optLong("fadeMs", 400),
                musicUri = o.optString("musicUri").ifBlank { null },
                musicName = o.optString("musicName"),
                musicVolume = o.optDouble("musicVolume", 0.8).toFloat(),
                originalVolume = o.optDouble("originalVolume", 1.0).toFloat(),
                brightness = o.optDouble("brightness", 0.0).toFloat(),
                contrast = o.optDouble("contrast", 0.0).toFloat(),
                saturation = o.optDouble("saturation", 0.0).toFloat(),
                grayscale = o.optBoolean("grayscale"),
                texts = texts,
            )
        }
    }
}

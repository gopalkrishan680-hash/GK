package com.gk.drawai.data

import android.content.Context
import com.gk.drawai.model.Project
import org.json.JSONObject
import java.io.File

class ProjectStore(context: Context) {
    private val root = File(context.filesDir, "projects").apply { mkdirs() }

    /** The channel logo, one for the whole app (used on every video's end card). */
    val logoFile: File = File(context.filesDir, "channel_logo.png")

    fun logo(): android.graphics.Bitmap? =
        logoFile.takeIf { it.exists() }?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it.path) }.getOrNull() }

    /** Logo for this project's end card, or null (no logo / title chosen). */
    fun outroLogo(project: Project): android.graphics.Bitmap? = if (project.outro && project.outroLogo) logo() else null

    fun dir(id: String): File = File(root, id).apply { mkdirs() }

    fun file(project: Project, name: String): File = File(dir(project.id), name)

    /** Saved loudness envelope of the voiceover (made by the offline sync), if any. */
    fun envelope(project: Project): com.gk.drawai.timing.Envelope? =
        file(project, "voiceover.env").takeIf { it.exists() && project.audioFile != null }?.let { com.gk.drawai.timing.Envelope.load(it) }

    fun list(): List<Project> =
        root.listFiles()?.mapNotNull { load(it.name) }?.sortedByDescending { it.updatedAt } ?: emptyList()

    fun load(id: String): Project? = runCatching {
        Project.fromJson(JSONObject(File(File(root, id), "project.json").readText()))
    }.getOrNull()

    @Synchronized
    fun save(project: Project) {
        val d = dir(project.id)
        val tmp = File(d, "project.json.tmp")
        tmp.writeText(project.toJson().toString())
        tmp.renameTo(File(d, "project.json"))
    }

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }
}

enum class ImageProviderType(val label: String) {
    POLLINATIONS("Pollinations (free key from enter.pollinations.ai)"),
    GEMINI("Google Gemini (API key)"),
    OPENAI("OpenAI / compatible (API key)"),
}

class AppSettings(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var provider: ImageProviderType
        get() = runCatching { ImageProviderType.valueOf(p.getString("provider", null)!!) }
            .getOrDefault(ImageProviderType.POLLINATIONS)
        set(v) = p.edit().putString("provider", v.name).apply()

    var geminiKey: String by str("geminiKey", "")
    var geminiTextModel: String by str("geminiTextModel", "gemini-2.5-flash")
    var geminiImageModel: String by str("geminiImageModel", "gemini-2.5-flash-image")
    var openaiKey: String by str("openaiKey", "")
    var openaiBase: String by str("openaiBase", "https://api.openai.com/v1")
    var openaiImageModel: String by str("openaiImageModel", "gpt-image-1")
    var openaiTextModel: String by str("openaiTextModel", "gpt-4o-mini")
    var pollinationsModel: String by str("pollinationsModel", "")
    var pollinationsToken: String by str("pollinationsToken", "")

    private fun str(key: String, def: String) = object : kotlin.properties.ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): String =
            p.getString(key, def) ?: def

        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: String) {
            p.edit().putString(key, value.trim()).apply()
        }
    }
}

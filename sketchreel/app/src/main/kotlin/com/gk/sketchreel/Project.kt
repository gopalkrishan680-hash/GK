package com.gk.sketchreel

import android.content.Context
import com.gk.sketchreel.core.PromptBuilder
import com.gk.sketchreel.core.PromptScene
import com.gk.sketchreel.core.SceneKind
import com.gk.sketchreel.core.ScriptSplitter
import com.gk.sketchreel.core.VoiceSync
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Scene(
    val text: String,
    val kind: SceneKind,
    val prompt: String,
    /** File names inside the project folder. Several files share the scene's time equally. */
    val media: List<String> = emptyList(),
)

data class Voice(val file: String, val pcm: String, val rate: Int, val channels: Int, val durationMs: Int, val pauses: List<VoiceSync.Pause>)

data class Project(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val script: String = "",
    val characters: String = "",
    val vertical: Boolean = true,
    val hook: Boolean = true,
    val sceneSec: Int = 9,
    val voice: Voice? = null,
    val scenes: List<Scene> = emptyList(),
    /** Scene starts plus the end, in ms; size = scenes + 1, or empty. */
    val cuts: List<Int> = emptyList(),
    val updated: Long = 0,
) {
    val promptScenes get() = scenes.map { PromptScene(it.text, it.kind) }

    /** Splits the script again; pictures and prompts stay with scenes whose words did not change. */
    fun rebuilt(): Project {
        val old = scenes.groupBy { it.text }.mapValues { it.value.toMutableList() }
        val texts = ScriptSplitter.split(script, voice?.let { it.durationMs / 1000.0 }, sceneSec.toDouble())
        val fresh = texts.mapIndexed { i, t ->
            old[t]?.removeFirstOrNull() ?: newScene(t, if (i == 0 && hook) SceneKind.CINEMATIC else SceneKind.SKETCH)
        }
        return copy(scenes = fresh).retimed()
    }

    fun newScene(text: String, kind: SceneKind) =
        Scene(text, kind, PromptBuilder.simple(PromptScene(text, kind), characters, vertical))

    /** New characters or shape: untouched prompts are written again, the user's own keep their words. */
    fun restyled(characters: String = this.characters, vertical: Boolean = this.vertical): Project {
        val next = copy(characters = characters, vertical = vertical)
        return next.copy(scenes = scenes.map { s ->
            val oldStyle = PromptBuilder.suffix(s.kind, this.vertical)
            when {
                s.prompt == newScene(s.text, s.kind).prompt -> s.copy(prompt = next.newScene(s.text, s.kind).prompt)
                s.prompt.endsWith(oldStyle) -> s.copy(prompt = s.prompt.removeSuffix(oldStyle) + PromptBuilder.suffix(s.kind, vertical))
                else -> s
            }
        })
    }

    fun retimed(): Project {
        if (scenes.isEmpty()) return copy(cuts = emptyList())
        val total = voice?.durationMs ?: (ScriptSplitter.estimateSeconds(script) * 1000).toInt().coerceAtLeast(scenes.size * 1000)
        return copy(cuts = VoiceSync.cuts(scenes.map { it.text }, total, voice?.pauses.orEmpty()).toList())
    }

    fun withScene(i: Int, change: (Scene) -> Scene) = copy(scenes = scenes.mapIndexed { k, s -> if (k == i) change(s) else s })

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("script", script); put("characters", characters)
        put("vertical", vertical); put("hook", hook); put("sceneSec", sceneSec); put("updated", updated)
        put("cuts", JSONArray(cuts))
        voice?.let { v ->
            put("voice", JSONObject().apply {
                put("file", v.file); put("pcm", v.pcm); put("rate", v.rate); put("channels", v.channels); put("durationMs", v.durationMs)
                put("pauses", JSONArray(v.pauses.flatMap { listOf(it.startMs, it.endMs) }))
            })
        }
        put("scenes", JSONArray(scenes.map { s ->
            JSONObject().apply { put("text", s.text); put("kind", s.kind.name); put("prompt", s.prompt); put("media", JSONArray(s.media)) }
        }))
    }

    companion object {
        fun fromJson(j: JSONObject) = Project(
            id = j.getString("id"), title = j.optString("title"), script = j.optString("script"), characters = j.optString("characters"),
            vertical = j.optBoolean("vertical", true), hook = j.optBoolean("hook", true), sceneSec = j.optInt("sceneSec", 9),
            updated = j.optLong("updated"),
            cuts = j.getJSONArray("cuts").let { a -> List(a.length()) { a.getInt(it) } },
            voice = j.optJSONObject("voice")?.let { v ->
                val p = v.getJSONArray("pauses")
                Voice(v.getString("file"), v.getString("pcm"), v.getInt("rate"), v.getInt("channels"), v.getInt("durationMs"),
                    List(p.length() / 2) { VoiceSync.Pause(p.getInt(it * 2), p.getInt(it * 2 + 1)) })
            },
            scenes = j.getJSONArray("scenes").let { a ->
                List(a.length()) { i ->
                    val s = a.getJSONObject(i); val m = s.getJSONArray("media")
                    Scene(s.getString("text"), SceneKind.valueOf(s.getString("kind")), s.getString("prompt"), List(m.length()) { m.getString(it) })
                }
            },
        )
    }
}

class Store(context: Context) {
    private val root = File(context.filesDir, "projects")

    fun dir(id: String) = File(root, id).apply { mkdirs() }

    fun list(): List<Project> = root.listFiles().orEmpty().mapNotNull { runCatching { load(it.name) }.getOrNull() }.sortedByDescending { it.updated }

    fun load(id: String): Project = Project.fromJson(JSONObject(File(dir(id), "project.json").readText()))

    @Synchronized fun save(p: Project) {
        val tmp = File(dir(p.id), "project.json.tmp")
        tmp.writeText(p.toJson().toString())
        tmp.renameTo(File(dir(p.id), "project.json"))
    }

    fun delete(id: String) { File(root, id).deleteRecursively() }
}

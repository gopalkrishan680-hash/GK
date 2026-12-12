package com.gk.drawai.audio

import com.gk.drawai.data.ProjectStore
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.model.MusicMood
import com.gk.drawai.model.Project
import com.gk.drawai.timing.AudioAnalyzer
import org.json.JSONObject
import java.io.File

/**
 * The video's soundtrack: voiceover + background music + sound effects, mixed into one WAV that both
 * the preview and the export use. It is kept in the project folder and made again only when something
 * that changes the sound changes.
 */
object SoundTrack {
    private const val MIX = "soundtrack.wav"
    private const val KEY = "soundtrack.key"
    private const val ENV = "voiceover.env"

    fun hasMusic(p: Project) = p.music != MusicMood.OFF && (p.music != MusicMood.CUSTOM || p.musicFile != null)

    /** True when the video needs more than the plain voiceover. */
    fun wanted(p: Project) = hasMusic(p) || p.sfx

    private fun key(store: ProjectStore, p: Project): String {
        val o = JSONObject(p.toJson().toString())
        for (k in listOf("updatedAt", "yt", "textTr", "name", "enhance")) o.remove(k)
        val audio = p.audioFile?.let { store.file(p, it) }
        val music = p.musicFile?.let { store.file(p, it) }
        val logo = if (p.outro && p.outroLogo && store.logoFile.exists()) 1 else 0
        return "v1|" + o.toString().hashCode() + "|" + (audio?.lastModified() ?: 0) + "|" + (music?.lastModified() ?: 0) + "|" + logo
    }

    /** The mixed soundtrack if it is already up to date (no work), else null. */
    fun ready(store: ProjectStore, p: Project): File? {
        val f = store.file(p, MIX)
        val k = store.file(p, KEY)
        return if (f.exists() && k.exists() && k.readText() == key(store, p)) f else null
    }

    /** Makes (or reuses) the soundtrack. @return null when only the voiceover is needed. */
    fun build(store: ProjectStore, p: Project, onProgress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): File? {
        if (!wanted(p)) return null
        ready(store, p)?.let { return it }
        val voiceFile = p.audioFile?.let { store.file(p, it) }?.takeIf { it.exists() }
        // when is the narrator speaking? (also improves the text timing)
        val env = store.envelope(p) ?: voiceFile?.let { f ->
            runCatching { AudioAnalyzer.envelope(f) { onProgress(it * 0.2f) }.also { it.save(store.file(p, ENV)) } }.getOrNull()
        }
        val (w, h) = p.aspect.videoSize(false)
        val composer = FrameComposer(p, (w / 4).coerceAtLeast(16), (h / 4).coerceAtLeast(16), env, store.outroLogo(p))
        val events = if (p.sfx) composer.soundEvents() else emptyList()
        val music: PcmSource? = when {
            !hasMusic(p) -> null
            p.music == MusicMood.CUSTOM -> store.file(p, p.musicFile!!).takeIf { it.exists() }?.let { f -> LoopingSource { DecodedSource(f) } }
            else -> SynthSource(MusicSynth(p.music, p.layoutSeed))
        }
        val voice = voiceFile?.let { DecodedSource(it) }
        val tmp = store.file(p, "$MIX.tmp")
        try {
            AudioMixer.mix(
                tmp, p.videoDurationMs, voice, music, env?.let { AudioMixer.voicedFrames(it) }, events,
                AudioMixer.Settings(p.musicVolume, p.duck, p.sfxVolume, p.whooshVolume),
                { onProgress(0.2f + it * 0.8f) }, cancelled,
            )
        } finally {
            voice?.close(); music?.close()
        }
        val out = store.file(p, MIX)
        out.delete()
        tmp.renameTo(out)
        store.file(p, KEY).writeText(key(store, p))
        return out
    }
}

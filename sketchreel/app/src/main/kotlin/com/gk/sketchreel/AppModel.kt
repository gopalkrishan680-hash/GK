package com.gk.sketchreel

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gk.sketchreel.core.PromptBuilder
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    var projects by mutableStateOf(store.list()); private set
    var project by mutableStateOf<Project?>(null); private set
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)
    var playingFrom by mutableStateOf<Int?>(null); private set

    private var player: MediaPlayer? = null
    private var stopper: Job? = null
    private var saver: Job? = null

    fun open(p: Project) { project = p }
    fun create() { val p = Project(updated = System.currentTimeMillis()); store.save(p); project = p }
    fun close() { stopAudio(); flush(); project = null; projects = store.list() }
    fun delete(p: Project) { store.delete(p.id); projects = store.list() }

    fun edit(change: (Project) -> Project) {
        project = project?.let(change)?.copy(updated = System.currentTimeMillis())
        saver?.cancel()
        saver = viewModelScope.launch { delay(400); project?.let { p -> withContext(Dispatchers.IO) { store.save(p) } } }
    }

    fun flush() { saver?.cancel(); project?.let { store.save(it) } }

    private fun work(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = e.message ?: "Kuch gadbad hui" } finally { busy = null }
        }
    }

    private fun copyIn(uri: Uri, target: File) {
        getApplication<Application>().contentResolver.openInputStream(uri).use { i ->
            requireNotNull(i) { "File nahi khuli" }; target.outputStream().use { i.copyTo(it) }
        }
    }

    fun setVoice(uri: Uri) = work("Voiceover padh rahe hain…") {
        val p = project ?: return@work
        stopAudio()
        val dir = store.dir(p.id)
        val tag = System.currentTimeMillis()
        val source = File(dir, "voice_$tag.audio"); val pcm = File(dir, "voice_$tag.pcm")
        val voice = try {
            withContext(Dispatchers.IO) { copyIn(uri, source); VoiceImport.decode(source, pcm) }
        } catch (e: Throwable) { source.delete(); pcm.delete(); throw e }
        val old = project?.voice
        edit { it.copy(voice = voice).retimed() }
        flush()
        old?.let { File(dir, it.file).delete(); File(dir, it.pcm).delete() }
    }

    fun buildScenes() = edit { it.rebuilt() }

    /** With [scene]: adds to that scene. Without: fills empty scenes in order. */
    fun addMedia(uris: List<Uri>, scene: Int?) = work("Images aa rahi hain…") {
        val p = project ?: return@work
        val dir = store.dir(p.id)
        val names = withContext(Dispatchers.IO) {
            uris.map { u ->
                val video = getApplication<Application>().contentResolver.getType(u)?.startsWith("video/") == true
                val name = "m_${UUID.randomUUID()}" + if (video) ".vid" else ".img"
                copyIn(u, File(dir, name)); name
            }
        }
        if (scene != null) edit { it.withScene(scene) { s -> s.copy(media = s.media + names) } }
        else {
            val queue = ArrayDeque(names)
            edit { it.copy(scenes = it.scenes.map { s -> if (s.media.isEmpty() && queue.isNotEmpty()) s.copy(media = listOf(queue.removeFirst())) else s }) }
            if (queue.isNotEmpty()) message = "${queue.size} image zyada thi, wo nahi lagi"
            queue.forEach { File(dir, it).delete() }
        }
    }

    fun removeMedia(scene: Int, name: String) {
        edit { it.withScene(scene) { s -> s.copy(media = s.media - name) } }
        project?.let { File(store.dir(it.id), name).delete() }
    }

    /** Swaps the pictures of two scenes, for fixing a wrong order. */
    fun swapMedia(a: Int, b: Int) = edit { p ->
        if (a !in p.scenes.indices || b !in p.scenes.indices) p
        else p.withScene(a) { it.copy(media = p.scenes[b].media) }.withScene(b) { it.copy(media = p.scenes[a].media) }
    }

    fun applyReply(reply: String) {
        val p = project ?: return
        val found = PromptBuilder.parseReply(reply, p.promptScenes, p.vertical)
        if (found.isEmpty()) { message = "Jawab mein [[1]], [[2]] wale prompts nahi mile"; return }
        edit { it.copy(scenes = it.scenes.mapIndexed { i, s -> found[i]?.let { x -> s.copy(prompt = x) } ?: s }) }
        message = "${found.size}/${p.scenes.size} prompts update ho gaye"
    }

    fun moveCut(scene: Int, deltaMs: Int) = edit { p ->
        val c = p.cuts.toMutableList()
        c[scene] = (c[scene] + deltaMs).coerceIn(c[scene - 1] + 500, maxOf(c[scene - 1] + 500, c[scene + 1] - 500))
        p.copy(cuts = c)
    }

    fun toggleScene(i: Int) {
        val p = project ?: return
        val was = playingFrom
        stopAudio()
        if (was != i) play(p, i, p.cuts[i], p.cuts[i + 1])
    }

    private fun play(p: Project, mark: Int, from: Int, to: Int) {
        val v = p.voice ?: run { message = "Pehle voiceover daalein"; return }
        try {
            player = MediaPlayer().apply { setDataSource(File(store.dir(p.id), v.file).path); prepare(); seekTo(from.toLong(), MediaPlayer.SEEK_CLOSEST); start() }
        } catch (e: Exception) { stopAudio(); message = "Audio nahi chala"; return }
        playingFrom = mark
        stopper = viewModelScope.launch { delay((to - from).toLong()); stopAudio() }
    }

    fun stopAudio() { stopper?.cancel(); player?.release(); player = null; playingFrom = null }

    fun render(draft: Boolean) { stopAudio(); flush(); project?.let { RenderService.start(getApplication(), it.id, draft) } }

    override fun onCleared() { stopAudio(); flush() }
}

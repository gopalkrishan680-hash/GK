package com.gk.drawai.ui

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gk.drawai.ai.ImageGenerator
import com.gk.drawai.ai.Prompts
import com.gk.drawai.ai.TextAi
import com.gk.drawai.data.AppSettings
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.export.VideoExporter
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.timing.AudioAnalyzer
import com.gk.drawai.timing.Envelope
import com.gk.drawai.timing.Timing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed interface Screen {
    data object Home : Screen
    data object Editor : Screen
    data object Player : Screen
    data object Settings : Screen
}

private const val ENV_FILE = "voiceover.env"

class ExportResult(val file: File, val savedTo: String?)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val store = ProjectStore(app)
    val settings = AppSettings(app)

    var screen by mutableStateOf<Screen>(Screen.Home)
    var projects by mutableStateOf(listOf<Project>())
        private set
    var project by mutableStateOf<Project?>(null)
        private set

    /** Lambe kaam ka status (null = kuch nahi chal raha). */
    var busy by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf<Float?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var exportResult by mutableStateOf<ExportResult?>(null)
    val sceneStatus = mutableStateMapOf<String, String>()
    var imageVersion by mutableIntStateOf(0)
        private set

    private var job: Job? = null
    private var saveJob: Job? = null
    @Volatile private var cancelFlag = false

    init { refresh() }

    fun refresh() {
        viewModelScope.launch { projects = withContext(Dispatchers.IO) { store.list() } }
    }

    // ---------------- Project ----------------

    fun newProject() {
        val p = Project(name = "Video ${projects.size + 1}")
        store.save(p)
        project = p
        screen = Screen.Editor
        refresh()
    }

    fun open(p: Project) {
        project = store.load(p.id) ?: p
        sceneStatus.clear()
        screen = Screen.Editor
    }

    fun delete(p: Project) {
        store.delete(p.id)
        refresh()
    }

    fun duplicate(p: Project) {
        val src = store.dir(p.id)
        val copy = p.copy(id = java.util.UUID.randomUUID().toString(), name = p.name + " (copy)", updatedAt = System.currentTimeMillis())
        src.copyRecursively(store.dir(copy.id), overwrite = true)
        store.save(copy)
        refresh()
    }

    fun closeEditor() {
        flushSave()
        screen = Screen.Home
        refresh()
    }

    /** Project badlo aur thodi der baad save karo (typing ke time baar-baar disk na likhe). */
    fun update(immediate: Boolean = false, t: (Project) -> Project) {
        val p = project ?: return
        val np = t(p).copy(updatedAt = System.currentTimeMillis())
        project = np
        saveJob?.cancel()
        if (immediate) {
            viewModelScope.launch(Dispatchers.IO) { store.save(np) }
        } else {
            saveJob = viewModelScope.launch(Dispatchers.IO) { delay(500); store.save(np) }
        }
    }

    fun flushSave() {
        saveJob?.cancel()
        project?.let { store.save(it) }
    }

    fun updateScene(id: String, t: (Scene) -> Scene) = update { p ->
        p.copy(scenes = p.scenes.map { if (it.id == id) t(it) else it })
    }

    // ---------------- Imports ----------------

    private fun displayName(uri: Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun readText(uri: Uri): String =
        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }

    fun importAudio(uri: Uri) = runTask("Voiceover import ho raha hai…") {
        val p = project ?: return@runTask
        val name = displayName(uri) ?: "voiceover.mp3"
        val ext = name.substringAfterLast('.', "mp3").lowercase().take(5)
        val fileName = "voiceover.$ext"
        store.dir(p.id).listFiles()?.filter { it.name.startsWith("voiceover.") }?.forEach { it.delete() }
        val f = store.file(p, fileName)
        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
            FileOutputStream(f).use { input.copyTo(it) }
        }
        val dur = MediaMetadataRetriever().run {
            try {
                setDataSource(f.path)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally { release() }
        }
        if (dur <= 0) throw IllegalStateException("Ye audio file padhi nahi ja sakti")
        store.file(p, ENV_FILE).delete()
        withContext(Dispatchers.Main) {
            update(true) { it.copy(audioFile = fileName, audioName = name, audioDurationMs = dur) }
        }
        // By default: script ho to turant offline auto-sync karke scenes bana do
        val cur = project
        if (cur != null && cur.script.isNotBlank() && !cur.hasSrt) {
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) { message = "Voiceover jud gaya. $msg" }
        } else {
            busy = "Voiceover analyse ho raha hai…"
            envelopeFor(cur ?: p)
            withContext(Dispatchers.Main) { message = "Voiceover jud gaya (${com.gk.drawai.model.formatMs(dur)}). Ab script likh kar 'Scenes banao' dabao — sync apne aap hoga." }
        }
    }

    /** Voiceover ka loudness envelope (cache file mein, dobara decode na karna pade). */
    private fun envelopeFor(p: Project): Envelope? {
        val audio = p.audioFile?.let { store.file(p, it) }?.takeIf { it.exists() } ?: return null
        val cache = store.file(p, ENV_FILE)
        if (cache.exists() && cache.lastModified() >= audio.lastModified()) Envelope.load(cache)?.let { return it }
        busy = "Voiceover sun raha hoon (offline)…"
        val env = AudioAnalyzer.envelope(audio) { progress = it }
        progress = null
        runCatching { env.save(cache) }
        return env
    }

    /** Scenes banao + auto-sync. Background thread par chalta hai. @return user ke liye message */
    private suspend fun doBuildScenes(): String {
        val p = withContext(Dispatchers.Main) { flushSave(); project } ?: return ""
        val env = if (!(p.hasSrt && p.cues.isNotEmpty())) {
            runCatching { envelopeFor(p) }.getOrNull()
        } else null
        busy = "Scenes ban rahe hain…"
        val built = Timing.build(p, env)
        // Agar same text wala scene pehle se tha to uski image/prompt rakh lo
        val old = p.scenes.associateBy { it.text }
        val merged = built.scenes.map { s ->
            old[s.text]?.let { o -> s.copy(id = o.id, prompt = o.prompt, imageFile = o.imageFile) } ?: s
        }
        withContext(Dispatchers.Main) { update(true) { cur -> built.copy(scenes = merged, script = cur.script, name = cur.name) } }
        val how = when (built.syncMode) {
            "auto" -> "Voiceover se auto-sync (offline) ho gaya ✓"
            "srt" -> "SRT timing se sync ✓"
            "ai" -> "AI timing se sync ✓"
            else -> "Voiceover nahi hai, time andaze se"
        }
        return "${merged.size} scenes ban gaye. $how"
    }

    fun importSrt(uri: Uri) = runTask("Subtitles padh raha hoon…") {
        val cues = Timing.parseSrt(readText(uri))
        if (cues.isEmpty()) throw IllegalStateException("SRT file mein koi line nahi mili")
        withContext(Dispatchers.Main) {
            update(true) { p ->
                p.copy(
                    cues = cues, hasSrt = true, syncMode = "srt",
                    script = p.script.ifBlank { cues.joinToString("\n") { it.text } },
                )
            }
            message = "${cues.size} subtitle lines mil gayi. Ab 'Scenes banao' dabao."
        }
    }

    /** SRT/AI timing hatao → wapas default offline auto-sync. */
    fun clearSrt() {
        update(true) { it.copy(hasSrt = false, cues = emptyList(), syncMode = "") }
        buildScenes()
    }

    fun importScript(uri: Uri) = runTask("Script padh raha hoon…") {
        val text = readText(uri)
        withContext(Dispatchers.Main) { update(true) { it.copy(script = text) } }
    }

    // ---------------- Scenes / AI ----------------

    fun buildScenes() {
        val p = project ?: return
        if (p.script.isBlank() && !(p.hasSrt && p.cues.isNotEmpty())) {
            message = "Pehle script likho ya SRT import karo"; return
        }
        runTask("Scenes ban rahe hain…") {
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) { message = msg }
        }
    }

    fun aiSync() {
        val p = project ?: return
        val audio = p.audioFile?.let { store.file(p, it) }
        if (audio == null || !audio.exists()) { message = "Pehle voiceover import karo"; return }
        val sentences = Timing.splitSentences(p.script)
        if (sentences.isEmpty()) { message = "Pehle script likho"; return }
        runTask("AI voiceover sun raha hai… (1-2 min)") {
            val starts = TextAi(settings).alignAudio(audio, sentences)
            val cues = Timing.cuesFromStarts(sentences, starts, p.audioDurationMs)
            withContext(Dispatchers.Main) {
                update(true) { it.copy(cues = cues, hasSrt = true, syncMode = "ai") }
            }
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) {
                message = "AI Sync ho gaya! $msg"
            }
        }
    }

    fun smartPrompts() {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Pehle 'Scenes banao' dabao"; return }
        runTask("AI har scene ka prompt likh raha hai…") {
            val prompts = TextAi(settings).planPrompts(p) { progress = it }
            withContext(Dispatchers.Main) {
                update(true) { cur ->
                    cur.copy(scenes = cur.scenes.mapIndexed { i, s -> if (i < prompts.size && prompts[i].isNotBlank()) s.copy(prompt = prompts[i]) else s })
                }
                message = "Smart prompts taiyaar! Ab images banao."
            }
        }
    }

    private suspend fun generateOne(p: Project, scene: Scene): Boolean {
        sceneStatus[scene.id] = "banaa raha hai…"
        return try {
            val bmp = ImageGenerator(settings).generate(Prompts.imagePrompt(p, scene), p.aspect, p.seed + scene.startMs / 100)
            val name = "img_${scene.id}_${System.currentTimeMillis()}.jpg"
            withContext(Dispatchers.IO) { saveJpeg(bmp, store.file(p, name)) }
            withContext(Dispatchers.Main) {
                val oldName = project?.scenes?.firstOrNull { it.id == scene.id }?.imageFile
                updateScene(scene.id) { it.copy(imageFile = name) }
                flushSave()
                if (oldName != null && oldName != name) store.file(p, oldName).delete()
                sceneStatus.remove(scene.id)
                imageVersion++
            }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            sceneStatus.remove(scene.id); throw e
        } catch (e: Exception) {
            sceneStatus[scene.id] = "Error: ${e.message?.take(120)}"
            false
        }
    }

    private fun saveJpeg(bmp: Bitmap, f: File) {
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    }

    fun generateAll(onlyMissing: Boolean) {
        val p = project ?: return
        val todo = p.scenes.filter { !onlyMissing || it.imageFile == null }
        if (todo.isEmpty()) { message = if (p.scenes.isEmpty()) "Pehle 'Scenes banao' dabao" else "Sab images pehle se bani hain"; return }
        runTask("Images ban rahi hain…") {
            var ok = 0
            todo.forEachIndexed { i, s ->
                if (!isActive) return@runTask
                busy = "Image ${i + 1}/${todo.size} ban rahi hai…"
                progress = i / todo.size.toFloat()
                if (generateOne(project ?: p, s)) ok++
            }
            progress = 1f
            withContext(Dispatchers.Main) {
                message = "$ok/${todo.size} images ban gayi" + if (ok < todo.size) " — fail wale dobara try karo" else ""
            }
        }
    }

    fun generateScene(id: String) {
        val p = project ?: return
        val s = p.scenes.firstOrNull { it.id == id } ?: return
        viewModelScope.launch(Dispatchers.IO) { generateOne(p, s) }
    }

    fun replaceImage(id: String, uri: Uri) = runTask("Image lag rahi hai…") {
        val p = project ?: return@runTask
        val bmp = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
            ?: throw IllegalStateException("Image khul nahi payi")
        val name = "img_${id}_${System.currentTimeMillis()}.jpg"
        saveJpeg(bmp, store.file(p, name))
        withContext(Dispatchers.Main) {
            val oldName = project?.scenes?.firstOrNull { it.id == id }?.imageFile
            updateScene(id) { it.copy(imageFile = name) }
            flushSave()
            if (oldName != null) store.file(p, oldName).delete()
            imageVersion++
        }
    }

    fun deleteScene(id: String) = update(true) { p ->
        val idx = p.scenes.indexOfFirst { it.id == id }
        if (idx < 0 || p.scenes.size <= 1) return@update p
        val list = p.scenes.toMutableList()
        val removed = list.removeAt(idx)
        // Uska time pados wale scene ko de do
        if (idx > 0) list[idx - 1] = list[idx - 1].copy(endMs = removed.endMs, text = list[idx - 1].text + " " + removed.text)
        else list[0] = list[0].copy(startMs = 0, text = removed.text + " " + list[0].text)
        p.copy(scenes = list)
    }

    fun splitScene(id: String) = update(true) { p ->
        val idx = p.scenes.indexOfFirst { it.id == id }
        if (idx < 0) return@update p
        val s = p.scenes[idx]
        if (s.durationMs < 1500) return@update p
        val words = s.text.split(" ")
        val half = words.size / 2
        val mid = s.startMs + s.durationMs / 2
        val a = s.copy(endMs = mid, text = words.take(half).joinToString(" ").ifBlank { s.text })
        val b = Scene(text = words.drop(half).joinToString(" ").ifBlank { s.text }, startMs = mid, endMs = s.endMs, prompt = s.prompt)
        p.copy(scenes = p.scenes.toMutableList().apply { set(idx, a); add(idx + 1, b) })
    }

    /** Scene ki shuruaat ko khiskao (pichhle scene ka end bhi saath badlega). */
    fun shiftSceneStart(id: String, deltaMs: Long) = update { p ->
        val idx = p.scenes.indexOfFirst { it.id == id }
        if (idx <= 0) return@update p
        val prev = p.scenes[idx - 1]
        val cur = p.scenes[idx]
        val ns = (cur.startMs + deltaMs).coerceIn(prev.startMs + 500, cur.endMs - 500)
        p.copy(scenes = p.scenes.toMutableList().apply {
            set(idx - 1, prev.copy(endMs = ns)); set(idx, cur.copy(startMs = ns))
        })
    }

    // ---------------- Export ----------------

    fun export() {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Pehle scenes aur images banao"; return }
        val missing = p.scenes.count { it.imageFile == null }
        if (missing > 0) message = "$missing scenes ki image nahi hai — wo khaali dikhenge"
        flushSave()
        cancelFlag = false
        exportResult = null
        runTask("Video export ho raha hai…") {
            val app = getApplication<Application>()
            val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
            outDir.listFiles()?.forEach { it.delete() }
            val safe = p.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "video" }
            val out = File(outDir, "${safe}_${System.currentTimeMillis() / 1000}.mp4")
            VideoExporter(store, p, app.cacheDir).export(out, { pr, msg -> progress = pr; busy = msg }, { cancelFlag })
            val saved = saveToGallery(out)
            withContext(Dispatchers.Main) {
                exportResult = ExportResult(out, saved)
                message = if (saved != null) "Video save ho gayi: $saved" else "Video ban gayi — Share se bhejo"
            }
        }
    }

    private fun saveToGallery(f: File): String? = runCatching {
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, f.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AIDrawStudio")
            }
            val uri = app.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            app.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            "Movies/AIDrawStudio/${f.name}"
        } else {
            val dir = app.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: return null
            val dst = File(dir, f.name)
            f.copyTo(dst, overwrite = true)
            dst.path
        }
    }.getOrNull()

    fun cancel() {
        cancelFlag = true
        job?.cancel()
    }

    private fun runTask(label: String, block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        if (job?.isActive == true) { message = "Ek kaam pehle se chal raha hai"; return }
        busy = label
        progress = null
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { message = "Cancel kar diya" }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) { message = "Error: ${e.message ?: e.javaClass.simpleName}" }
            } finally {
                busy = null
                progress = null
            }
        }
    }
}

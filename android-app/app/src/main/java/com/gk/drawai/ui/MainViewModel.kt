package com.gk.drawai.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gk.drawai.ai.Http
import com.gk.drawai.ai.ImageGenerator
import com.gk.drawai.ai.Prompts
import com.gk.drawai.ai.TextAi
import com.gk.drawai.data.AppSettings
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.draw.GridSplitter
import com.gk.drawai.export.VideoExporter
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.formatMs
import com.gk.drawai.timing.AudioAnalyzer
import com.gk.drawai.timing.Envelope
import com.gk.drawai.timing.Timing
import com.gk.drawai.youtube.YtTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

sealed interface Screen {
    data object Home : Screen
    data object Editor : Screen
    data object Player : Screen
    data object Settings : Screen
}

private const val ENV_FILE = "voiceover.env"

class ExportResult(val file: File, val savedTo: String?)

/** Where an image should go: one scene, or a whole 2x2 grid (split into 4 scenes). */
sealed interface ImageTarget {
    data class SceneTarget(val sceneId: String) : ImageTarget
    data class GridTarget(val grid: Int) : ImageTarget
}

fun gridKey(g: Int) = "grid_$g"

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val store = ProjectStore(app)
    val settings = AppSettings(app)

    var screen by mutableStateOf<Screen>(Screen.Home)
    /** Selected tab in the editor. */
    var tab by mutableIntStateOf(0)
    var projects by mutableStateOf(listOf<Project>())
        private set
    var project by mutableStateOf<Project?>(null)
        private set

    /** Status of a long task (null = nothing running). */
    var busy by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf<Float?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var exportResult by mutableStateOf<ExportResult?>(null)
    /** Per scene / per grid status ("Generating…" or "Error: …"). */
    val sceneStatus = mutableStateMapOf<String, String>()
    var imageVersion by mutableIntStateOf(0)
        private set
    /** Image shared into the app from another app (ChatGPT, Gemini, Gallery…). */
    var sharedImage by mutableStateOf<File?>(null)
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
        tab = 0
        screen = Screen.Editor
        refresh()
    }

    fun open(p: Project) {
        project = store.load(p.id) ?: p
        sceneStatus.clear()
        tab = 0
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

    /** Change the project and save a moment later (so typing doesn't hit the disk every key). */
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

    fun gridSize(p: Project): Int = p.gridLayout.size
    fun gridScenes(p: Project, g: Int): List<Scene> = p.scenes.drop(g * gridSize(p)).take(gridSize(p))
    fun gridCount(p: Project): Int = (p.scenes.size + gridSize(p) - 1) / gridSize(p)

    // ---------------- Imports ----------------

    private val app get() = getApplication<Application>()

    private fun displayName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun readText(uri: Uri): String =
        app.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }

    fun importAudio(uri: Uri) = runTask("Importing voiceover…") {
        val p = project ?: return@runTask
        val name = displayName(uri) ?: "voiceover.mp3"
        val ext = name.substringAfterLast('.', "mp3").lowercase().take(5)
        val fileName = "voiceover.$ext"
        store.dir(p.id).listFiles()?.filter { it.name.startsWith("voiceover.") }?.forEach { it.delete() }
        val f = store.file(p, fileName)
        app.contentResolver.openInputStream(uri)!!.use { input -> FileOutputStream(f).use { input.copyTo(it) } }
        val dur = MediaMetadataRetriever().run {
            try {
                setDataSource(f.path)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally { release() }
        }
        if (dur <= 0) throw IllegalStateException("This audio file can't be read")
        store.file(p, ENV_FILE).delete()
        withContext(Dispatchers.Main) {
            update(true) { it.copy(audioFile = fileName, audioName = name, audioDurationMs = dur) }
        }
        // Default: if a script exists, auto-sync offline and build the scenes right away
        val cur = project
        if (cur != null && cur.script.isNotBlank() && !cur.hasSrt) {
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) { message = "Voiceover added. $msg" }
        } else {
            busy = "Analysing voiceover…"
            envelopeFor(cur ?: p)
            withContext(Dispatchers.Main) {
                message = "Voiceover added (${formatMs(dur)}). Write the script and tap 'Create scenes' — it syncs automatically."
            }
        }
    }

    /** Loudness envelope of the voiceover (cached, so it is decoded only once). */
    private fun envelopeFor(p: Project): Envelope? {
        val audio = p.audioFile?.let { store.file(p, it) }?.takeIf { it.exists() } ?: return null
        val cache = store.file(p, ENV_FILE)
        if (cache.exists() && cache.lastModified() >= audio.lastModified()) Envelope.load(cache)?.let { return it }
        busy = "Listening to voiceover (offline)…"
        val env = AudioAnalyzer.envelope(audio) { progress = it }
        progress = null
        runCatching { env.save(cache) }
        return env
    }

    /** Builds scenes + auto-sync. Runs on a background thread. @return message for the user */
    private suspend fun doBuildScenes(): String {
        val p = withContext(Dispatchers.Main) { flushSave(); project } ?: return ""
        val env = if (!(p.hasSrt && p.cues.isNotEmpty())) runCatching { envelopeFor(p) }.getOrNull() else null
        busy = "Creating scenes…"
        val built = Timing.build(p, env)
        // Keep image/prompt of scenes whose text didn't change
        val old = p.scenes.associateBy { it.text }
        val merged = built.scenes.map { s ->
            old[s.text]?.let { o -> s.copy(id = o.id, prompt = o.prompt, imageFile = o.imageFile) } ?: s
        }
        withContext(Dispatchers.Main) { update(true) { cur -> built.copy(scenes = merged, script = cur.script, name = cur.name) } }
        val how = when (built.syncMode) {
            "auto" -> "Auto-synced to voiceover (offline) ✓"
            "srt" -> "Synced from SRT ✓"
            "ai" -> "Synced by AI ✓"
            else -> "No voiceover — timing is estimated"
        }
        return "${merged.size} scenes created. $how"
    }

    fun importSrt(uri: Uri) = runTask("Reading subtitles…") {
        val cues = Timing.parseSrt(readText(uri))
        if (cues.isEmpty()) throw IllegalStateException("No subtitle lines found in this file")
        withContext(Dispatchers.Main) {
            update(true) { p ->
                p.copy(cues = cues, hasSrt = true, syncMode = "srt", script = p.script.ifBlank { cues.joinToString("\n") { it.text } })
            }
            message = "${cues.size} subtitle lines found. Now tap 'Create scenes'."
        }
    }

    /** Drop SRT/AI timing → back to the default offline auto-sync. */
    fun clearSrt() {
        update(true) { it.copy(hasSrt = false, cues = emptyList(), syncMode = "") }
        buildScenes()
    }

    fun importScript(uri: Uri) = runTask("Reading script…") {
        val text = readText(uri)
        withContext(Dispatchers.Main) { update(true) { it.copy(script = text) } }
    }

    // ---------------- Scenes / AI ----------------

    fun buildScenes() {
        val p = project ?: return
        if (p.script.isBlank() && !(p.hasSrt && p.cues.isNotEmpty())) {
            message = "Write a script or import an SRT first"; return
        }
        runTask("Creating scenes…") {
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) { message = msg }
        }
    }

    fun aiSync() {
        val p = project ?: return
        val audio = p.audioFile?.let { store.file(p, it) }
        if (audio == null || !audio.exists()) { message = "Add a voiceover first"; return }
        val sentences = Timing.splitSentences(p.script)
        if (sentences.isEmpty()) { message = "Write a script first"; return }
        runTask("AI is listening to the voiceover… (1-2 min)") {
            val starts = TextAi(settings).alignAudio(audio, sentences)
            val cues = Timing.cuesFromStarts(sentences, starts, p.audioDurationMs)
            withContext(Dispatchers.Main) { update(true) { it.copy(cues = cues, hasSrt = true, syncMode = "ai") } }
            val msg = doBuildScenes()
            withContext(Dispatchers.Main) { message = "AI Sync done! $msg" }
        }
    }

    fun smartPrompts() {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Tap 'Create scenes' first"; return }
        runTask("AI is writing a prompt for every scene…") {
            val prompts = TextAi(settings).planPrompts(p) { progress = it }
            withContext(Dispatchers.Main) {
                update(true) { cur ->
                    cur.copy(scenes = cur.scenes.mapIndexed { i, s -> if (i < prompts.size && prompts[i].isNotBlank()) s.copy(prompt = prompts[i]) else s })
                }
                message = "Smart prompts ready! Now create the images."
            }
        }
    }

    // ---------------- Music & look ----------------

    fun importMusic(uri: Uri) = runTask("Adding your music…") {
        val p = project ?: return@runTask
        val name = displayName(uri) ?: "music.mp3"
        val ext = name.substringAfterLast('.', "mp3").lowercase().take(5)
        val fileName = "music.$ext"
        store.dir(p.id).listFiles()?.filter { it.name.startsWith("music.") }?.forEach { it.delete() }
        val f = store.file(p, fileName)
        app.contentResolver.openInputStream(uri)!!.use { input -> FileOutputStream(f).use { input.copyTo(it) } }
        // check the phone can read it
        com.gk.drawai.audio.DecodedSource(f).close()
        withContext(Dispatchers.Main) {
            update(true) { it.copy(music = com.gk.drawai.model.MusicMood.CUSTOM, musicFile = fileName, musicName = name) }
            message = "Music added ✓ — it gets quieter while you speak"
        }
    }

    /** Changes whenever the channel logo changes (so its preview refreshes). */
    var logoVersion by mutableStateOf(0L)
        private set

    fun hasLogo() = store.logoFile.exists()
    fun logoPath(): String = store.logoFile.path

    fun importLogo(uri: Uri) = runTask("Adding your logo…") {
        val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("This file is not a picture")
        val sc = kotlin.math.min(1f, 1024f / kotlin.math.max(b.width, b.height))
        val s = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(b, (b.width * sc).toInt(), (b.height * sc).toInt(), true) else b
        val tmp = java.io.File(store.logoFile.path + ".tmp")
        FileOutputStream(tmp).use { s.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(store.logoFile)
        withContext(Dispatchers.Main) {
            logoVersion = System.currentTimeMillis()
            update(true) { it.copy(outro = true, outroLogo = true) }
            message = "Logo added ✓ — it shows on the end card of every video"
        }
    }

    fun removeLogo() {
        store.logoFile.delete()
        logoVersion = System.currentTimeMillis()
        update(true) { it }
        message = "Logo removed — the end card shows the title again"
    }

    /** Small images already in the project: enlarge + sharpen them. */
    fun enhanceAllImages() {
        val p = project ?: return
        runTask("Sharpening small images…") {
            var done = 0
            val todo = p.scenes.filter { it.imageFile != null }
            todo.forEachIndexed { i, s ->
                progress = i / todo.size.toFloat()
                val f = store.file(p, s.imageFile!!)
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                if (o.outWidth <= 0 || maxOf(o.outWidth, o.outHeight) >= com.gk.drawai.draw.ImageEnhance.MIN_SIDE) return@forEachIndexed
                val b = BitmapFactory.decodeFile(f.path) ?: return@forEachIndexed
                saveSceneImage(s.id, com.gk.drawai.draw.ImageEnhance.enhance(b))
                done++
            }
            withContext(Dispatchers.Main) { message = if (done == 0) "All images are already big enough ✓" else "$done images sharpened ✓" }
        }
    }

    // ---------------- On-screen text language ----------------

    fun setTextLang(lang: com.gk.drawai.model.TextLang) {
        update(true) { it.copy(textLang = lang) }
        if (lang != com.gk.drawai.model.TextLang.SAME) translateTexts(all = false)
    }

    /** Your own correction of one translation. */
    fun setTranslation(source: String, value: String) = update { p ->
        val k = com.gk.drawai.board.TextPicker.key(p.textLang, source)
        p.copy(textTr = if (value.isBlank()) p.textTr - k else p.textTr + (k to value))
    }

    /** Translates the on-screen texts with AI ([all] = again, also the ones already done). */
    fun translateTexts(all: Boolean) {
        val p = project ?: return
        if (p.scenes.isEmpty()) return
        val todo = com.gk.drawai.board.TextPicker.untranslated(p, all)
        if (todo.isEmpty()) { if (all) message = "No texts need translating"; return }
        runTask("Translating ${todo.size} on-screen texts into ${p.textLang.label}…") {
            val tr = doTranslate(p, todo)
            withContext(Dispatchers.Main) {
                update(true) { it.copy(textTr = it.textTr + tr) }
                message = "On-screen texts translated into ${p.textLang.label} ✓ (check them in the Scenes tab)"
            }
        }
    }

    private suspend fun doTranslate(p: Project, todo: List<Pair<Int, String>>): Map<String, String> {
        val items = todo.distinctBy { it.second }
        val out = TextAi(settings).translateTexts(p, p.textLang, items.map { (i, t) -> t to p.scenes[i].text }) { progress = it }
        return items.indices.filter { out[it].isNotBlank() }
            .associate { com.gk.drawai.board.TextPicker.key(p.textLang, items[it].second) to out[it] }
    }

    // ---------------- Prompts / clipboard ----------------

    fun scenePrompt(sceneId: String): String {
        val p = project ?: return ""
        val s = p.scenes.firstOrNull { it.id == sceneId } ?: return ""
        return Prompts.imagePrompt(p, s)
    }

    fun gridPrompt(g: Int): String {
        val p = project ?: return ""
        return Prompts.gridPrompt(p, gridScenes(p, g))
    }

    fun allGridPrompts(): String {
        val p = project ?: return ""
        return (0 until gridCount(p)).joinToString("\n\n---\n\n") { g -> "GRID ${g + 1}\n" + gridPrompt(g) }
    }

    /** Plain text on the clipboard (for "Paste"). */
    fun clipboardText(): String {
        val cm = app.getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip ?: return ""
        return (0 until clip.itemCount).joinToString("\n") { clip.getItemAt(it).coerceToText(app)?.toString() ?: "" }.trim()
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        if (Build.VERSION.SDK_INT < 33) message = "$label copied"
    }

    /** Reads an image from the clipboard (image copy, image link, or data URL). Call on the main thread. */
    private fun clipboardSource(): Any? {
        val cm = app.getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip ?: return null
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            item.uri?.let { return it }
            val t = item.text?.toString()?.trim().orEmpty()
            if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("data:image")) return t
        }
        return null
    }

    private fun loadBitmap(src: Any): Bitmap {
        val bmp = when (src) {
            is Uri -> app.contentResolver.openInputStream(src)?.use { BitmapFactory.decodeStream(it) }
            is File -> BitmapFactory.decodeFile(src.path)
            is String -> if (src.startsWith("data:image")) {
                val bytes = Base64.decode(src.substringAfter(","), Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                val bytes = Http.get(src)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            else -> null
        }
        return bmp ?: throw IOException("That is not an image")
    }

    fun pasteImage(target: ImageTarget) {
        val src = clipboardSource()
        if (src == null) {
            message = "No image in clipboard. In ChatGPT / Gemini long-press the image → Copy (or Share → AI Draw Studio), then tap Paste."
            return
        }
        applyImage(target, src)
    }

    fun pickedImage(target: ImageTarget, uri: Uri) = applyImage(target, uri)

    fun useSharedImage(target: ImageTarget) {
        val f = sharedImage ?: return
        applyImage(target, f)
        sharedImage = null
    }

    fun dismissShared() { sharedImage = null }

    /** Called by MainActivity when another app shares an image into this app. */
    fun receiveShared(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val f = File(app.cacheDir, "shared_${System.currentTimeMillis()}.img")
                app.contentResolver.openInputStream(uri)!!.use { i -> FileOutputStream(f).use { i.copyTo(it) } }
                withContext(Dispatchers.Main) {
                    sharedImage?.delete()
                    sharedImage = f
                    message = if (project != null) "Image received — tap 'Use shared image' on a grid or scene"
                    else "Image received — open a project to use it"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { message = "Could not read the shared image" }
            }
        }
    }

    private fun applyImage(target: ImageTarget, src: Any) = runTask("Adding image…") {
        val bmp = loadBitmap(src)
        when (target) {
            is ImageTarget.SceneTarget -> saveSceneImage(target.sceneId, bmp)
            is ImageTarget.GridTarget -> saveGridImage(target.grid, bmp)
        }
        withContext(Dispatchers.Main) {
            message = if (target is ImageTarget.GridTarget) "Grid split into 4 scene images ✓" else "Image added ✓"
        }
    }

    private suspend fun saveSceneImage(sceneId: String, src: Bitmap) {
        val p = withContext(Dispatchers.Main) { project } ?: return
        val name = "img_${sceneId}_${System.currentTimeMillis()}.jpg"
        // small pictures (grid panels) are enlarged and sharpened so they stay crisp in 1080p
        val bmp = if (p.enhance) withContext(Dispatchers.Default) { com.gk.drawai.draw.ImageEnhance.enhance(src) } else src
        withContext(Dispatchers.IO) { FileOutputStream(store.file(p, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        withContext(Dispatchers.Main) {
            val oldName = project?.scenes?.firstOrNull { it.id == sceneId }?.imageFile
            updateScene(sceneId) { it.copy(imageFile = name) }
            flushSave()
            if (oldName != null && oldName != name) store.file(p, oldName).delete()
            imageVersion++
        }
    }

    /** Splits a grid image (2x2 / 3x2 / 3x3) and gives each panel to the matching scene. */
    private suspend fun saveGridImage(g: Int, grid: Bitmap) {
        val p = withContext(Dispatchers.Main) { project } ?: return
        val scenes = gridScenes(p, g)
        val panels = withContext(Dispatchers.Default) { GridSplitter.split(grid, p.gridLayout.cols, p.gridLayout.rows) }
        scenes.forEachIndexed { i, s -> saveSceneImage(s.id, panels[i]) }
    }

    // ---------------- AI image generation ----------------

    private suspend fun generateSceneImage(p: Project, scene: Scene): Boolean {
        sceneStatus[scene.id] = "Generating…"
        return try {
            val bmp = ImageGenerator(settings).generate(Prompts.imagePrompt(p, scene), p.imageAspect, p.seed + scene.startMs / 100)
            saveSceneImage(scene.id, bmp)
            sceneStatus.remove(scene.id)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            sceneStatus.remove(scene.id); throw e
        } catch (e: Exception) {
            sceneStatus[scene.id] = "Error: ${e.message?.take(220)}"
            false
        }
    }

    private suspend fun generateGridImage(p: Project, g: Int): Boolean {
        val key = gridKey(g)
        sceneStatus[key] = "Generating 2x2 grid…"
        return try {
            val bmp = ImageGenerator(settings).generate(Prompts.gridPrompt(p, gridScenes(p, g)), p.gridImageAspect, p.seed + g, large = true)
            saveGridImage(g, bmp)
            sceneStatus.remove(key)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            sceneStatus.remove(key); throw e
        } catch (e: Exception) {
            sceneStatus[key] = "Error: ${e.message?.take(220)}"
            false
        }
    }

    fun generateAll(onlyMissing: Boolean) {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Tap 'Create scenes' first"; return }
        if (p.gridMode) {
            val grids = (0 until gridCount(p)).filter { g -> !onlyMissing || gridScenes(p, g).any { it.imageFile == null } }
            if (grids.isEmpty()) { message = "All images are already made"; return }
            runTask("Generating images…") {
                var ok = 0
                var lastError: String? = null
                grids.forEachIndexed { i, g ->
                    if (!isActive) return@runTask
                    busy = "Grid ${i + 1}/${grids.size} (scenes ${g * gridSize(p) + 1}-${minOf((g + 1) * gridSize(p), p.scenes.size)})…"
                    progress = i / grids.size.toFloat()
                    if (generateGridImage(project ?: p, g)) ok++ else lastError = sceneStatus[gridKey(g)]
                }
                withContext(Dispatchers.Main) { message = resultMessage(ok, grids.size, "grids", lastError) }
            }
        } else {
            val todo = p.scenes.filter { !onlyMissing || it.imageFile == null }
            if (todo.isEmpty()) { message = "All images are already made"; return }
            runTask("Generating images…") {
                var ok = 0
                var lastError: String? = null
                todo.forEachIndexed { i, s ->
                    if (!isActive) return@runTask
                    busy = "Image ${i + 1}/${todo.size}…"
                    progress = i / todo.size.toFloat()
                    if (generateSceneImage(project ?: p, s)) ok++ else lastError = sceneStatus[s.id]
                }
                withContext(Dispatchers.Main) { message = resultMessage(ok, todo.size, "images", lastError) }
            }
        }
    }

    private fun resultMessage(ok: Int, total: Int, what: String, err: String?) =
        if (ok == total) "$ok/$total $what made ✓"
        else "$ok/$total $what made. ${err ?: ""}".trim()

    fun generateScene(id: String) {
        val p = project ?: return
        val s = p.scenes.firstOrNull { it.id == id } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (!generateSceneImage(p, s)) withContext(Dispatchers.Main) { message = sceneStatus[s.id] }
        }
    }

    fun generateGrid(g: Int) {
        val p = project ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (!generateGridImage(p, g)) withContext(Dispatchers.Main) { message = sceneStatus[gridKey(g)] }
        }
    }

    // ---------------- Scene editing ----------------

    fun deleteScene(id: String) = update(true) { p ->
        val idx = p.scenes.indexOfFirst { it.id == id }
        if (idx < 0 || p.scenes.size <= 1) return@update p
        val list = p.scenes.toMutableList()
        val removed = list.removeAt(idx)
        // Give its time to the neighbour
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

    /** Move a scene's start (the previous scene's end moves with it). */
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

    // ---------------- YouTube kit ----------------

    fun updateYt(t: (com.gk.drawai.model.YtKit) -> com.gk.drawai.model.YtKit) = update { it.copy(yt = t(it.yt)) }

    fun chapters(): String = project?.let { YtTools.chapters(it) } ?: ""

    /** A · the request to paste into ChatGPT / Gemini / Claude. */
    fun ytRequest(): String? {
        val p = project ?: return null
        if (p.script.isBlank()) { message = "Write the script first"; return null }
        return YtTools.kitRequest(p, YtTools.chapters(p), channelLook.family)
    }

    fun copyYtRequest(): Boolean {
        val r = ytRequest() ?: return false
        copyToClipboard("Request", r)
        message = "Request copied ✓ — paste it into the chat"
        return true
    }

    /** A · the answer pasted back from the chat. @return true when it worked. */
    fun applyYtAnswer(text: String): Boolean {
        val p = project ?: return false
        return try {
            val kit = YtTools.parseKit(p.yt, text, YtTools.chapters(p), p.id.hashCode())
            update(true) { it.copy(yt = kit) }
            message = "YouTube kit filled ✓ — ${kit.titles.size} titles, ${kit.thumbIdeas.size} thumbnail ideas"
            true
        } catch (e: Exception) {
            message = "Could not read the answer: ${e.message?.take(90)}"
            false
        }
    }

    /** B · automatic with the AI key from Settings. */
    fun generateYtKit() {
        val p = project ?: return
        if (p.script.isBlank()) { message = "Write the script first"; return }
        runTask("AI is writing titles, description, tags and thumbnail ideas…") {
            val kit = TextAi(settings).youtubeKit(p, YtTools.chapters(p), channelLook.family)
            withContext(Dispatchers.Main) {
                update(true) { it.copy(yt = kit) }
                message = "YouTube kit ready ✓"
            }
        }
    }

    /** C · quick offline kit (no AI). */
    fun quickYtKit() {
        val p = project ?: return
        if (p.script.isBlank()) { message = "Write the script first"; return }
        update(true) { it.copy(yt = YtTools.localKit(it)) }
        message = "Quick kit made from the script ✓"
    }

    /** 🌐 Make it English (or another language) with the AI key. */
    fun translateYtKit(lang: String) {
        val p = project ?: return
        if (p.yt.title.isBlank() && p.yt.description.isBlank()) { message = "Make the kit first"; return }
        runTask("Translating the kit to $lang…") {
            val kit = TextAi(settings).translateKit(p.yt, lang)
            withContext(Dispatchers.Main) {
                update(true) { it.copy(yt = kit) }
                message = "Kit is now in $lang ✓"
            }
        }
    }

    private var ideaRound = 0

    /**
     * 🔄 New thumbnail texts + prompts: all 3 ideas, or only idea [only]. Asks the AI for fresh ones
     * (other words, another angle, other layouts); without AI it makes new ones offline from the script.
     */
    fun refreshThumbIdeas(only: Int = -1) {
        val p = project ?: return
        if (p.script.isBlank()) { message = "Write the script first"; return }
        val round = ++ideaRound
        val old = p.yt.thumbIdeas
        runTask(if (only >= 0) "New idea ${only + 1}…" else "Thinking of new thumbnail ideas…") {
            var offline = false
            val fresh = try {
                TextAi(settings).freshThumbIdeas(p, old, round, channelLook.family)
            } catch (e: Exception) {
                offline = true
                YtTools.freshIdeas(p, old, round, channelLook.family)
            }
            withContext(Dispatchers.Main) {
                val cur = project ?: return@withContext
                val now = cur.yt.thumbIdeas
                val next = if (only in now.indices && now.size >= 1) {
                    // keep the other ideas; take the fresh one whose layout the others do not use
                    val others = now.filterIndexed { k, _ -> k != only }.map { it.layout }.toSet()
                    val pick = fresh.firstOrNull { it.layout !in others && it.text != now[only].text } ?: fresh.first()
                    now.toMutableList().also { it[only] = pick }
                } else fresh
                // drop the pictures of ideas that were replaced
                now.forEachIndexed { k, idea -> if (idea.file != null && next.getOrNull(k)?.file != idea.file) store.file(cur, idea.file).delete() }
                update(true) {
                    it.copy(yt = it.yt.copy(
                        thumbIdeas = next,
                        thumbPick = if (it.yt.thumbPick == com.gk.drawai.model.CUSTOM_THUMB) it.yt.thumbPick
                            else if (only >= 0 && it.yt.thumbPick != only) it.yt.thumbPick else -1,
                    ))
                }
                message = (if (only >= 0) "Idea ${only + 1} is new ✓" else "3 new thumbnail ideas ✓") +
                    if (offline) " (made offline — AI not reachable)" else ""
            }
        }
    }

    /** Makes the picture of thumbnail idea [i] (or all ideas without a picture when i < 0). */
    fun makeThumbIdeas(i: Int) {
        val p = project ?: return
        val todo = if (i >= 0) listOf(i) else p.yt.thumbIdeas.indices.filter { p.yt.thumbIdeas[it].file == null }.ifEmpty { p.yt.thumbIdeas.indices.toList() }
        if (todo.isEmpty()) { message = "Make the kit first (A, B or C) to get thumbnail ideas"; return }
        runTask(if (todo.size > 1) "Making ${todo.size} thumbnails…" else "Making thumbnail ${i + 1}…") {
            val gen = ImageGenerator(settings)
            var made = 0
            var lastError: String? = null
            for ((n, k) in todo.withIndex()) {
                val idea = project?.yt?.thumbIdeas?.getOrNull(k) ?: continue
                withContext(Dispatchers.Main) { busy = "Making thumbnail ${k + 1} (${n + 1}/${todo.size})…" }
                val yt = project?.yt ?: p.yt
                val prompt = YtTools.thumbPrompt(idea.prompt, yt.thumbStyle, yt.thumbPos)
                val bmp = try {
                    gen.generate(prompt, com.gk.drawai.model.Aspect.LANDSCAPE, System.currentTimeMillis() % 100_000, large = true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e.message?.take(80); continue
                }
                val name = "thumbidea_${k}_${System.currentTimeMillis() / 1000}.jpg"
                FileOutputStream(store.file(p, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                withContext(Dispatchers.Main) {
                    update(true) { cur ->
                        val old = cur.yt.thumbIdeas.getOrNull(k)?.file
                        if (old != null && old != name) store.file(cur, old).delete()
                        val ideas = cur.yt.thumbIdeas.mapIndexed { j, t -> if (j == k) t.copy(file = name) else t }
                        val pick = if (cur.yt.thumbPick < 0) k else cur.yt.thumbPick
                        val first = cur.yt.thumbPick < 0 && ideas[k].text.isNotBlank()
                        cur.copy(yt = cur.yt.copy(thumbIdeas = ideas, thumbPick = pick,
                            thumbText = if (first) ideas[k].text else cur.yt.thumbText,
                            thumbHighlight = if (first) ideas[k].highlight else cur.yt.thumbHighlight))
                    }
                    imageVersion++
                }
                made++
            }
            withContext(Dispatchers.Main) {
                message = when {
                    made == todo.size -> if (made > 1) "$made thumbnails ready — tap the best one ✓" else "Thumbnail ready ✓"
                    made > 0 -> "$made of ${todo.size} made (${lastError ?: "error"}) — try the others again"
                    else -> "Could not make the thumbnail: ${lastError ?: "unknown error"}"
                }
            }
        }
    }

    // ---------------- My character (thumbnails) ----------------

    val characters by lazy { com.gk.drawai.youtube.CharacterStore(app) }
    /** Changes whenever a pose is added or removed. */
    var characterVersion by mutableIntStateOf(0)
        private set

    fun characterPoses(): List<File> = characters.poses()

    fun addCharacterPose(uri: Uri) = runTask("Adding your character…") {
        val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("This file is not a picture")
        val err = characters.add(b)
        withContext(Dispatchers.Main) {
            characterVersion++
            message = err ?: "Character pose added ✓"
        }
    }

    fun removeCharacterPose(f: File) {
        characters.remove(f)
        characterVersion++
    }

    /** Draws a new character from a description (any image AI), cut out from its green background. */
    fun createCharacter(description: String) {
        if (description.isBlank()) { message = "Describe your character first"; return }
        runTask("Drawing your character…") {
            val prompt = com.gk.drawai.youtube.CharacterStore.createPrompt(description, com.gk.drawai.youtube.CharacterStore.POSES[0])
            val bmp = ImageGenerator(settings).generate(prompt, com.gk.drawai.model.Aspect.SQUARE, System.currentTimeMillis() % 100_000, large = true)
            val err = characters.add(bmp)
            withContext(Dispatchers.Main) {
                characterVersion++
                message = err ?: "Character ready ✓ — make more poses next"
            }
        }
    }

    /** Same character in new poses (Gemini looks at the first pose). */
    fun makeCharacterPoses(count: Int = 3) {
        val first = characters.poses().firstOrNull() ?: run { message = "Add or create your character first"; return }
        runTask("Making new poses…") {
            val ref = characters.load(first, 1024) ?: error("Could not read the character picture")
            // the reference goes on green so Gemini keeps the backdrop the same
            val onGreen = Bitmap.createBitmap(ref.width, ref.height, Bitmap.Config.ARGB_8888).also {
                val c = android.graphics.Canvas(it); c.drawColor(android.graphics.Color.rgb(0, 177, 64)); c.drawBitmap(ref, 0f, 0f, null)
            }
            val have = characters.poses().size
            val todo = com.gk.drawai.youtube.CharacterStore.POSES.drop(1).shuffled().take(count)
            var made = 0
            var lastErr: String? = null
            for ((n, pose) in todo.withIndex()) {
                if (have + made >= 8) break
                withContext(Dispatchers.Main) { busy = "Making pose ${n + 1}/${todo.size}…" }
                try {
                    val b = ImageGenerator(settings).withReference(com.gk.drawai.youtube.CharacterStore.posePrompt(pose), onGreen, com.gk.drawai.model.Aspect.SQUARE)
                    val err = characters.add(b)
                    if (err == null) made++ else lastErr = err
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e.message?.take(100)
                }
                withContext(Dispatchers.Main) { characterVersion++ }
            }
            withContext(Dispatchers.Main) {
                message = if (made > 0) "$made new pose${if (made > 1) "s" else ""} ✓" else "No pose made: ${lastErr ?: "unknown error"}"
            }
        }
    }

    /** Small, evenly spread scene images of the video, for the thumbnail cards. */
    private fun sceneCards(p: Project, n: Int): List<Bitmap> {
        val withImg = p.scenes.filter { it.imageFile != null }
        if (withImg.isEmpty()) return emptyList()
        val k = kotlin.math.min(n, withImg.size)
        val picks = (0 until k).map { withImg[(it + 1) * withImg.size / (k + 1)] }.distinct()
        return picks.mapNotNull { s ->
            val f = store.file(p, s.imageFile!!).takeIf { it.exists() } ?: return@mapNotNull null
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 })
        }
    }

    /** The idea drawn as a full creator-style thumbnail (character, title, cards, layout). Off the main thread. */
    fun composeIdea(p: Project, i: Int, maxPreview: Boolean = false): Bitmap? {
        val idea = p.yt.thumbIdeas.getOrNull(i) ?: return null
        val pic = idea.file?.let { store.file(p, it) }?.takeIf { it.exists() }?.let {
            BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = if (maxPreview) 2 else 1 })
        }
        val poses = if (p.yt.useCharacter) characters.poses() else emptyList()
        val pose = if (poses.isEmpty()) null else {
            val k = if (idea.pose >= 0) idea.pose else Math.floorMod(p.id.hashCode() + i * 7, poses.size)
            characters.load(poses[k % poses.size], 900)
        }
        val spec = com.gk.drawai.youtube.ThumbComposer.Spec(
            idea.layout, idea.text.ifBlank { p.yt.title }, idea.highlight, idea.left, idea.right, idea.leftNote, idea.rightNote,
            p.yt.thumbColor, p.id.hashCode() + i,
        )
        return com.gk.drawai.youtube.ThumbComposer.compose(spec, pic, sceneCards(p, 3), pose)
    }

    // ---------------- ChatGPT thumbnail maker ----------------

    /** The ChatGPT prompt for thumbnail idea [i]. */
    /** My channel look for ChatGPT thumbnails (same for every video). */
    var channelLook by mutableStateOf(com.gk.drawai.youtube.ThumbDesigns.load(app.filesDir))
        private set

    fun changeChannelLook(look: com.gk.drawai.youtube.ThumbDesigns.ChannelLook) {
        channelLook = look
        runCatching { com.gk.drawai.youtube.ThumbDesigns.save(getApplication<Application>().filesDir, look) }
    }

    /** The ideas with their ChatGPT design filled in (automatic ones differ per video, never twice in a video). */
    fun designedIdeas(): List<com.gk.drawai.model.ThumbIdea> {
        val p = project ?: return emptyList()
        return com.gk.drawai.youtube.ThumbDesigns.assign(p.yt.thumbIdeas, p.id.hashCode(), channelLook.family)
    }

    fun setIdeaDesign(i: Int, design: String) = updateYt { yt ->
        yt.copy(thumbIdeas = yt.thumbIdeas.mapIndexed { k, idea -> if (k == i) idea.copy(design = design) else idea })
    }

    fun chatGptThumbPrompt(i: Int): String? {
        val p = project ?: return null
        val idea = designedIdeas().getOrNull(i) ?: return null
        val hasChar = p.yt.useCharacter && characters.poses().isNotEmpty()
        return YtTools.chatGptThumbPrompt(idea, p.yt, p.yt.title.ifBlank { p.name }, hasChar, channelLook)
    }

    /**
     * The character picture to attach in ChatGPT: the chosen pose on a plain light background
     * (a cut-out with transparency can show up black in some apps). Null when there is no character.
     */
    fun characterForChat(i: Int): File? {
        val p = project ?: return null
        if (!p.yt.useCharacter) return null
        val poses = characters.poses()
        if (poses.isEmpty()) return null
        val idea = p.yt.thumbIdeas.getOrNull(i)
        val k = if (idea != null && idea.pose >= 0) idea.pose else Math.floorMod(p.id.hashCode() + i * 7, poses.size)
        val b = characters.load(poses[k % poses.size], 1024) ?: return null
        val pad = b.height / 12
        val out = Bitmap.createBitmap(b.width + 2 * pad, b.height + pad, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).apply { drawColor(android.graphics.Color.rgb(236, 236, 240)); drawBitmap(b, pad.toFloat(), pad.toFloat(), null) }
        val f = File(app.cacheDir, "exports/my_character.jpg").apply { parentFile?.mkdirs() }
        FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return f
    }

    /** Brings the thumbnail made in ChatGPT back into the app (cropped to 1280x720) and uses it. */
    fun importChatGptThumb(uri: Uri) = runTask("Adding your thumbnail…") {
        val p = project ?: return@runTask
        val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("This file is not a picture")
        val out = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val s = kotlin.math.max(1280f / src.width, 720f / src.height)
        android.graphics.Canvas(out).drawBitmap(src, android.graphics.Matrix().apply {
            postScale(s, s); postTranslate((1280 - src.width * s) / 2f, (720 - src.height * s) / 2f)
        }, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val name = "thumb_chatgpt_${System.currentTimeMillis() / 1000}.jpg"
        FileOutputStream(store.file(p, name)).use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        withContext(Dispatchers.Main) {
            update(true) { cur ->
                cur.yt.customThumb?.takeIf { it != name }?.let { store.file(cur, it).delete() }
                cur.copy(yt = cur.yt.copy(customThumb = name, thumbPick = com.gk.drawai.model.CUSTOM_THUMB))
            }
            imageVersion++
            message = if (kotlin.math.abs(src.width / src.height.toFloat() - 16f / 9f) > 0.05f)
                "Thumbnail added ✓ (it was not 16:9, so the edges were cropped)" else "Thumbnail added ✓"
        }
    }

    /** Uses thumbnail idea [i] (its picture and its text) for the thumbnail. */
    fun pickThumbIdea(i: Int) = updateYt { yt ->
        val idea = yt.thumbIdeas.getOrNull(i)
        yt.copy(thumbPick = i, thumbText = idea?.text?.takeIf { it.isNotBlank() } ?: yt.thumbText,
            thumbHighlight = if (idea?.text?.isNotBlank() == true) idea.highlight else yt.thumbHighlight)
    }

    /** Renders the thumbnail (call off the main thread). */
    fun renderThumbnail(p: Project): Bitmap {
        if (p.yt.thumbPick == com.gk.drawai.model.CUSTOM_THUMB) {
            p.yt.customThumb?.let { store.file(p, it) }?.takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.path)?.let { return it } }
        }
        if (p.yt.thumbPick in p.yt.thumbIdeas.indices) composeIdea(p, p.yt.thumbPick)?.let { return it }
        val idea = p.yt.thumbIdeas.getOrNull(p.yt.thumbPick)?.file?.let { store.file(p, it) }?.takeIf { it.exists() }
        val sceneId = p.yt.thumbSceneId ?: p.scenes.firstOrNull { it.imageFile != null }?.id
        val file = idea ?: p.scenes.firstOrNull { it.id == sceneId }?.imageFile?.let { store.file(p, it) }
        val bg = file?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        return YtTools.thumbnail(bg, p.yt.thumbText.ifBlank { p.yt.title }, p.yt.thumbColor, p.yt.thumbHighlight, p.yt.thumbPos)
    }

    /** Thumbnail idea [i] as it would look finished (its picture + its own text). Off the main thread. */
    fun renderThumbIdea(p: Project, i: Int): Bitmap? = composeIdea(p, i, maxPreview = true)


    var lastShareFile by mutableStateOf<File?>(null)

    fun saveThumbnail() {
        val p = project ?: return
        runTask("Saving thumbnail…") {
            val bmp = renderThumbnail(p)
            val f = File(app.cacheDir, "exports/thumbnail_${System.currentTimeMillis() / 1000}.jpg").apply { parentFile?.mkdirs() }
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            val saved = runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AIDrawStudio")
                    }
                    val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                    app.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                    "Pictures/AIDrawStudio/${f.name}"
                } else null
            }.getOrNull()
            withContext(Dispatchers.Main) {
                lastShareFile = f
                message = if (saved != null) "Thumbnail saved: $saved" else "Thumbnail ready — use Share"
            }
        }
    }

    /** Writes the .srt subtitle file and returns it (for sharing / YouTube upload). */
    fun srtFile(): File? {
        val p = project ?: return null
        if (p.scenes.isEmpty()) { message = "Create scenes first"; return null }
        val f = File(app.cacheDir, "exports/${p.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "subtitles" }}.srt")
        f.parentFile?.mkdirs()
        f.writeText(YtTools.srt(p))
        return f
    }

    // ---------------- Export ----------------

    fun export() {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Create scenes and images first"; return }
        val missing = p.scenes.count { it.imageFile == null }
        if (missing > 0) message = "$missing scenes have no image — they will be blank"
        flushSave()
        cancelFlag = false
        exportResult = null
        runTask("Exporting video…") {
            var p = p
            val todo = com.gk.drawai.board.TextPicker.untranslated(p)
            if (todo.isNotEmpty()) {
                busy = "Translating on-screen texts…"
                try {
                    val tr = doTranslate(p, todo)
                    p = p.copy(textTr = p.textTr + tr)
                    withContext(Dispatchers.Main) { update(true) { it.copy(textTr = it.textTr + tr) } }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { message = "Could not translate texts (${e.message?.take(60)}) — they stay in the script language" }
                }
                busy = "Exporting video…"
            }
            val outDir = File(app.cacheDir, "exports").apply { mkdirs() }
            outDir.listFiles()?.forEach { it.delete() }
            val safe = p.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "video" }
            val out = File(outDir, "${safe}_${System.currentTimeMillis() / 1000}.mp4")
            VideoExporter(store, p, app.cacheDir).export(out, { pr, msg -> progress = pr; busy = msg }, { cancelFlag })
            val saved = saveToGallery(out)
            withContext(Dispatchers.Main) {
                exportResult = ExportResult(out, saved)
                message = if (saved != null) "Video saved: $saved" else "Video ready — use Share"
            }
        }
    }

    private fun saveToGallery(f: File): String? = runCatching {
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
        if (job?.isActive == true) { message = "Another task is still running"; return }
        busy = label
        progress = null
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { message = "Cancelled" }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) { message = "Error: ${e.message ?: e.javaClass.simpleName}" }
            } finally {
                busy = null
                progress = null
            }
        }
    }
}

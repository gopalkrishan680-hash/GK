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
import com.gk.drawai.youtube.VoxKit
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

    // ---------------- Text plan (ChatGPT / Gemini / Claude) ----------------

    /** What happened with the last pasted text plan (shown under the box). */
    var textPlanInfo by mutableStateOf("")

    fun copyTextPlanRequest() {
        val p = project ?: return
        if (p.script.isBlank() && p.scenes.isEmpty()) { message = "Paste your script first"; return }
        copyToClipboard("Text plan request", com.gk.drawai.board.TextPlan.request(p))
        message = "Text plan copied — paste it into ChatGPT, Gemini or Claude"
    }

    /** The chat's answer pasted back. @return true when it worked. */
    fun applyTextPlan(reply: String): Boolean {
        if (project == null) return false
        return try {
            val items = com.gk.drawai.board.TextPlan.parse(reply)
            update(true) { it.copy(textPlan = items, autoText = true, textPlanFor = it.script) }
            val p = project!!
            textPlanInfo = if (p.scenes.isEmpty())
                "✔ ${items.size} texts saved in English, Hindi and Hinglish. They go onto the scenes when you tap 'Create scenes'."
            else {
                val placed = com.gk.drawai.board.TextPlan.placed(p)
                "✔ ${items.size} texts saved, $placed placed on scenes" +
                    (if (placed < items.size) " (${items.size - placed} not found in the script words)" else "") +
                    ". Pick the language below."
            }
            true
        } catch (e: Exception) {
            textPlanInfo = "⚠ " + (e.message ?: "Could not read the answer")
            false
        }
    }

    fun clearTextPlan() {
        update(true) { it.copy(textPlan = emptyList()) }
        textPlanInfo = "Text plan removed — back to automatic texts"
    }

    /** Your own correction of one text-plan text in the language now shown. */
    fun setPlanText(index: Int, value: String) = update { p ->
        val lang = com.gk.drawai.board.TextPicker.shownLang(p)
        p.copy(textPlan = p.textPlan.mapIndexed { i, it -> if (i == index) it.with(lang, value) else it })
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

    // ---------------- YouTube kit (as in Vox Studio) ----------------

    fun updateYt(t: (com.gk.drawai.model.YtKit) -> com.gk.drawai.model.YtKit) = update { it.copy(yt = t(it.yt)) }

    /** The line under the A / B / C cards. */
    var ytInfo by mutableStateOf("")

    val hasAiKey get() = settings.geminiKey.isNotBlank() || settings.openaiKey.isNotBlank() || settings.pollinationsToken.isNotBlank()

    private fun ytReady(p: Project): Boolean {
        if (p.scenes.isEmpty() && p.script.isBlank()) { message = "Make the scenes first (step 1)"; return false }
        return true
    }

    /** A · copies the request for ChatGPT / Gemini / Claude. */
    fun copyYtRequest() {
        val p = project ?: return
        if (!ytReady(p)) return
        copyToClipboard("YouTube kit request", VoxKit.request(p))
        message = "Request copied — paste it into the chat"
    }

    /** A · the answer pasted back. @return true when it worked. */
    fun applyYtAnswer(text: String): Boolean {
        val p = project ?: return false
        return try {
            val kit = VoxKit.apply(p.yt, VoxKit.parseReply(text))
            update(true) { it.copy(yt = kit) }
            ytInfo = "✔ YouTube kit ready below."
            true
        } catch (e: Exception) {
            ytInfo = "⚠ " + (e.message ?: "Could not read the answer")
            false
        }
    }

    /** B · automatic with the AI key from Settings. */
    fun generateYtKit() {
        val p = project ?: return
        if (!ytReady(p)) return
        ytInfo = "Asking the AI…"
        runTask("Asking the AI for the YouTube kit…") {
            try {
                val txt = TextAi(settings).ask(VoxKit.request(p), 0.8)
                val kit = VoxKit.apply(p.yt, VoxKit.parseReply(txt))
                withContext(Dispatchers.Main) { update(true) { it.copy(yt = kit) }; ytInfo = "✔ The AI made the YouTube kit." }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { ytInfo = "⚠ " + (e.message ?: "The AI did not answer") }
            }
        }
    }

    /** C · quick offline kit (no AI). */
    fun quickYtKit() {
        val p = project ?: return
        try {
            val kit = VoxKit.quick(p)
            update(true) { it.copy(yt = kit) }
            ytInfo = "✔ Quick kit made from the script (offline). For better titles and thumbnails use A or B."
        } catch (e: Exception) {
            ytInfo = "⚠ " + e.message
        }
    }

    /** 🌐 Rewrites the description in English (with an AI key automatically; else copies a request for the chat). */
    fun ytMakeEnglish() {
        val p = project ?: return
        if (p.yt.description.isBlank()) { message = "Make the YouTube kit first"; return }
        if (!hasAiKey) {
            copyToClipboard("Request", VoxKit.englishRequest(p.yt.description))
            ytInfo = "📋 Request copied. Paste it in ChatGPT / Gemini / Claude, then paste the English answer into the Description box below. (With an AI key in Settings this happens automatically.)"
            return
        }
        ytInfo = "Making the description English…"
        val before = p.yt.description
        updateYt { it.copy(autoEn = before) }
        runTask("Making the description English…") {
            try {
                val d = VoxKit.cleanEnglish(TextAi(settings).ask(VoxKit.englishRequest(before), 0.4))
                require(d.isNotBlank()) { "The AI did not answer" }
                withContext(Dispatchers.Main) { updateYt { it.copy(description = d, autoEn = d) }; ytInfo = "✔ The description is now in English." }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { ytInfo = "⚠ " + (e.message ?: "The AI did not answer") }
            }
        }
    }

    /** 🛡 AI-safe: copies thumbnail prompt [i] made safe for image AIs. */
    fun copySafeThumb(i: Int) {
        val t = project?.yt?.thumbIdeas?.getOrNull(i) ?: return
        val (text, changes) = VoxKit.safePrompt(t.prompt)
        copyToClipboard("Thumbnail prompt", text + " " + VoxKit.SAFE_SUFFIX)
        message = "AI-safe thumbnail prompt copied" + if (changes.isNotEmpty()) ": " + changes.joinToString(", ") else ""
    }

    // ---- thumbnail maker

    /** A frame of the video, when "Use a video frame as picture" was tapped (not saved). */
    var thumbFrame by mutableStateOf<Bitmap?>(null)
        private set
    private val cutCache = HashMap<String, Bitmap?>()

    /** Pictures for the thumbnail: id → label. */
    fun thumbPictures(p: Project): List<Pair<String, String>> =
        (if (thumbFrame != null) listOf(com.gk.drawai.model.FRAME_PICTURE to "Video frame") else emptyList()) +
            p.scenes.withIndex().filter { it.value.imageFile != null }.map { (i, s) ->
                s.id to "Scene ${i + 1}: " + s.text.split(Regex("\\s+")).take(5).joinToString(" ")
            }

    private fun thumbKey(p: Project): String? {
        val pics = thumbPictures(p).map { it.first }
        return p.yt.thumbSceneId?.takeIf { it in pics } ?: p.scenes.firstOrNull { it.imageFile != null }?.id ?: pics.firstOrNull()
    }

    /** The thumbnail as the maker draws it (off the main thread). */
    fun renderThumbnail(p: Project): Bitmap {
        val key = thumbKey(p)
        var src: Bitmap? = null
        var cut: Bitmap? = null
        if (key == com.gk.drawai.model.FRAME_PICTURE) src = thumbFrame
        else if (key != null) {
            val f = p.scenes.firstOrNull { it.id == key }?.imageFile?.let { store.file(p, it) }?.takeIf { it.exists() }
            if (f != null) {
                src = decodeSized(f, 1600)
                val ck = f.path + "|" + f.lastModified()
                cut = synchronized(cutCache) { cutCache[ck] } ?: src?.let { b ->
                    runCatching { com.gk.drawai.draw.Cutout.process(b).takeIf { it.cut }?.bitmap }.getOrNull()
                }.also { r -> synchronized(cutCache) { if (cutCache.size > 12) cutCache.clear(); cutCache[ck] = r } }
            }
        }
        val yt = p.yt
        return VoxKit.drawThumbnail(src, cut, yt.thumbText.ifBlank { VoxKit.hookText(p) }, yt.thumbHighlight, yt.thumbSide != "left", yt.thumbCol, yt.thumbExtra)
    }

    private fun decodeSized(f: File, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Takes a 1280×720 frame of the video (the end of the picked scene, fully drawn) as the thumbnail picture. */
    fun useFrameAsPicture() {
        val p = project ?: return
        if (p.scenes.isEmpty()) { message = "Make the scenes first"; return }
        runTask("Taking a video frame…") {
            val idx = p.scenes.indexOfFirst { it.id == p.yt.thumbSceneId }.takeIf { it >= 0 }
                ?: p.scenes.indexOfFirst { it.imageFile != null }.coerceAtLeast(0)
            val composer = com.gk.drawai.draw.FrameComposer(p, 1280, 720, store.envelope(p), store.outroLogo(p))
            val assets = HashMap<Int, com.gk.drawai.draw.SceneAsset>()
            val bmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
            composer.render(android.graphics.Canvas(bmp), (p.scenes[idx].endMs - 80).coerceAtLeast(0)) { i ->
                assets.getOrPut(i) { composer.loadAsset(store, i) }
            }
            withContext(Dispatchers.Main) {
                thumbFrame = bmp
                updateYt { it.copy(thumbSceneId = com.gk.drawai.model.FRAME_PICTURE) }
            }
        }
    }

    var lastShareFile by mutableStateOf<File?>(null)

    /** Saves the thumbnail as a PNG in Pictures/AIDrawStudio. */
    fun saveThumbnail() {
        val p = project ?: return
        runTask("Saving thumbnail…") {
            val bmp = renderThumbnail(p)
            val safe = p.name.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "video" }
            val f = File(app.cacheDir, "exports/${safe}-thumbnail.png").apply { parentFile?.mkdirs() }
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val saved = runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "${safe}-thumbnail-${System.currentTimeMillis() / 1000}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AIDrawStudio")
                    }
                    val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                    app.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
                    "Pictures/AIDrawStudio"
                } else null
            }.getOrNull()
            withContext(Dispatchers.Main) {
                lastShareFile = f
                message = if (saved != null) "Thumbnail saved in $saved" else "Thumbnail ready — use Share"
            }
        }
    }

    /** Writes the .srt subtitle file and returns it (for sharing / YouTube upload). */
    fun srtFile(): File? {
        val p = project ?: return null
        if (p.scenes.isEmpty()) { message = "Make the scenes first"; return null }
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

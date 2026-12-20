package com.gk.toonstudio.ui

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gk.toonstudio.audio.Mixer
import com.gk.toonstudio.audio.Wav
import com.gk.toonstudio.audio.writeWavStreaming
import com.gk.toonstudio.content.Formats
import com.gk.toonstudio.content.PlanParser
import com.gk.toonstudio.content.Prompts
import com.gk.toonstudio.content.Topic
import com.gk.toonstudio.content.Topics
import com.gk.toonstudio.data.AppSettings
import com.gk.toonstudio.data.CharacterLibrary
import com.gk.toonstudio.data.Project
import com.gk.toonstudio.data.ProjectStore
import com.gk.toonstudio.data.SettingsStore
import com.gk.toonstudio.export.ExportCancelled
import com.gk.toonstudio.export.VideoExporter
import com.gk.toonstudio.model.AppJson
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Plan
import com.gk.toonstudio.render.FrameRenderer
import com.gk.toonstudio.render.Timeline
import com.gk.toonstudio.render.VoiceClip
import com.gk.toonstudio.tts.GeminiTts
import com.gk.toonstudio.tts.VoiceGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val settingsStore = SettingsStore(app)
    val lib = CharacterLibrary.from(app)
    val projects = ProjectStore(File(app.filesDir, "projects"))
    private val voiceCache = File(app.filesDir, "voices")
    val voices = VoiceGenerator(app, voiceCache)

    var settings by mutableStateOf(settingsStore.load()); private set
    var characters by mutableStateOf(lib.all()); private set
    var tab by mutableStateOf(0)
    var toast by mutableStateOf<String?>(null)

    // ------------------------------------------------ script tab
    var selectedTopic by mutableStateOf<Topic?>(null)
    var customTopic by mutableStateOf("")
    var durationIdx by mutableStateOf(3)
    var formatIdx by mutableStateOf(0)
    var twist by mutableStateOf(Formats.randomTwist())
    var humour by mutableStateOf(Formats.randomHumour())
    var voiceLang by mutableStateOf("hinglish")
    var extraNotes by mutableStateOf("")
    var usedTopics by mutableStateOf(settingsStore.usedTopics())

    fun topicTitle() = customTopic.trim().ifBlank { selectedTopic?.title ?: "" }

    fun surpriseMe() {
        val fresh = Topics.all.filter { it.id !in usedTopics }
        selectedTopic = (fresh.ifEmpty { Topics.all }).random(); customTopic = ""
        formatIdx = Random.nextInt(Formats.all.size); rerollTwist()
    }

    fun rerollTwist() { twist = Formats.randomTwist(); humour = Formats.randomHumour() }

    fun buildPrompt(): String {
        val d = Topics.durations[durationIdx]
        return Prompts.planPrompt(topicTitle(), d.seconds, d.shorts, Formats.all[formatIdx], twist, humour, voiceLang, characters, extraNotes)
    }

    // ------------------------------------------------ plan / project
    var project by mutableStateOf<Project?>(settingsStore.currentProject?.let { projects.load(it) }); private set
    var planIssues by mutableStateOf<List<String>>(emptyList())
    var pendingNewChars by mutableStateOf<List<CharacterSpec>>(emptyList())

    fun importPlan(raw: String): Boolean = try {
        val plan = PlanParser.parse(raw)
        val known = characters.map { it.id }.toSet()
        pendingNewChars = plan.newCharacters.filter { it.id !in known }
        // naye characters library mein jud jaate hain, aage ki videos mein bhi milenge
        pendingNewChars.forEach { lib.save(it) }
        characters = lib.all()
        planIssues = PlanParser.check(plan, characters.map { it.id }.toSet())
        val p = Project(id = "p" + System.currentTimeMillis(), topic = topicTitle().ifBlank { plan.title.en }, created = System.currentTimeMillis(), plan = plan)
        projects.save(p); openProject(p)
        selectedTopic?.let { settingsStore.markUsed(it.id); usedTopics = settingsStore.usedTopics() }
        if (Topics.durations[durationIdx].shorts != settings.vertical) {
            updateSettings(settings.copy(vertical = Topics.durations[durationIdx].shorts))
        }
        toast = "Plan ready: ${plan.scenes.size} scenes, ${plan.scenes.sumOf { it.lines.size }} lines" +
            (if (pendingNewChars.isNotEmpty()) ". New characters: ${pendingNewChars.joinToString { it.name }}" else "")
        true
    } catch (e: Exception) {
        toast = "Could not read the plan: ${e.message?.take(160)}"
        false
    }

    fun loadDemo() {
        val raw = ctx.assets.open("demo_plan.json").bufferedReader().use { it.readText() }
        customTopic = "Demo: 3L water daily for 30 days"
        importPlan(raw)
    }

    fun openProject(p: Project) {
        project = p; settingsStore.currentProject = p.id
        previewMix = null; refreshVoiceStatus()
    }

    fun deleteProject(p: Project) {
        projects.delete(p.id)
        if (project?.id == p.id) { project = null; settingsStore.currentProject = null }
    }

    fun updatePlan(plan: Plan) {
        val p = project ?: return
        val np = p.copy(plan = plan); projects.save(np); project = np
        previewMix = null; refreshVoiceStatus()
    }

    fun planJson(): String = project?.plan?.let { AppJson.encodeToString(Plan.serializer(), it) } ?: ""

    // ------------------------------------------------ characters
    fun saveCharacter(c: CharacterSpec) { lib.save(c); characters = lib.all(); refreshVoiceStatus() }
    fun deleteCharacter(id: String) { lib.delete(id); characters = lib.all() }
    fun charMap() = characters.associateBy { it.id }

    var testingVoice by mutableStateOf(false)
    fun testVoice(c: CharacterSpec, onReady: (File) -> Unit) {
        if (settings.apiKey.isBlank()) { toast = "Add your API key in Settings first"; return }
        testingVoice = true
        viewModelScope.launch {
            try {
                val f = File(ctx.cacheDir, "voice_test.wav")
                withContext(Dispatchers.IO) {
                    val pcm = GeminiTts(settings.apiKey.trim(), settings.ttsModel.trim()).speak(
                        if (c.catchphrase.isNotBlank()) c.catchphrase else "Namaste! I am ${c.name}.", c.voice.name, c.voice.style, "", "hinglish")
                    Wav.write(f, pcm)
                }
                onReady(f)
            } catch (e: Exception) { toast = "Voice test fail: ${e.message?.take(150)}" }
            testingVoice = false
        }
    }

    // ------------------------------------------------ voices
    var voiceDone by mutableStateOf(0)
    var voiceTotal by mutableStateOf(0)
    var voiceMsg by mutableStateOf("")
    var voiceRunning by mutableStateOf(false)
    private var voiceJob: Job? = null

    fun refreshVoiceStatus() {
        val p = project ?: run { voiceDone = 0; voiceTotal = 0; return }
        val jobs = voices.jobs(p.plan, charMap(), settings.voice())
        voiceTotal = jobs.size; voiceDone = voices.ready(jobs).size
    }

    fun generateVoices(onlyKeys: Set<String>? = null) {
        val p = project ?: return
        if (voiceRunning) return
        voiceRunning = true
        voiceJob = viewModelScope.launch {
            try {
                ensureLatestModel()
                val jobs = voices.jobs(p.plan, charMap(), settings.voice())
                voices.generate(p.plan, jobs, settings.voice(), { d, t, m -> voiceDone = d; voiceTotal = t; voiceMsg = m }, onlyKeys)
                voiceMsg = "All voices ready ✔"
                previewMix = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                voiceMsg = "Stopped. Press again to resume where it left off."
            } catch (e: Exception) {
                voiceMsg = "Stopped: ${e.message}"
            } finally {
                voiceRunning = false; refreshVoiceStatus()
            }
        }
    }

    fun stopVoices() { voiceJob?.cancel() }

    // ------------------------------------------------ timeline / preview
    fun clips(): Map<String, VoiceClip> {
        val p = project ?: return emptyMap()
        val ready = voices.ready(voices.jobs(p.plan, charMap(), settings.voice()))
        return ready.mapNotNull { (k, f) -> Wav.clip(f)?.let { k to it } }.toMap()
    }

    fun buildTimeline(): Timeline? = project?.let { Timeline.build(it.plan, charMap(), clips(), settings.render()) }

    var previewMix by mutableStateOf<File?>(null)
    var preparing by mutableStateOf(false)

    /** Preview ke liye timeline + mila hua audio. */
    fun preparePreview(onReady: (Timeline, File?) -> Unit) {
        val p = project ?: return
        preparing = true
        viewModelScope.launch {
            try {
                val (tl, mix) = withContext(Dispatchers.Default) {
                    val tl = buildTimeline()!!
                    val files = voices.ready(voices.jobs(p.plan, charMap(), settings.voice()))
                    val mixFile = if (files.isEmpty()) null else File(ctx.cacheDir, "preview_mix.wav").also {
                        writeWavStreaming(it, Mixer.mix(tl, files, settings.mix()))
                    }
                    Pair(tl, mixFile)
                }
                previewMix = mix
                onReady(tl, mix)
            } catch (e: Exception) { toast = "Preview fail: ${e.message}" }
            preparing = false
        }
    }

    // ------------------------------------------------ export
    var exportProgress by mutableStateOf<Float?>(null)
    var exportStatus by mutableStateOf("")
    var lastVideo by mutableStateOf<File?>(null)
    var lastVideoUri by mutableStateOf<Uri?>(null)
    private var exporter: VideoExporter? = null

    fun export() {
        val p = project ?: return
        if (exportProgress != null) return
        exportProgress = 0f; exportStatus = "Mixing audio…"
        viewModelScope.launch {
            try {
                val out = File(projects.folder(p.id), "video_${System.currentTimeMillis()}.mp4")
                withContext(Dispatchers.Default) {
                    val st = settings.render()
                    val tl = Timeline.build(p.plan, charMap(), clips(), st)
                    val files = voices.ready(voices.jobs(p.plan, charMap(), settings.voice()))
                    val audio = Mixer.mix(tl, files, settings.mix())
                    exportStatus = "Rendering video… (keep the app open)"
                    val ex = VideoExporter(FrameRenderer(tl, st), st, tl.total, audio, out)
                    exporter = ex
                    ex.run { exportProgress = it }
                }
                lastVideo = out
                lastVideoUri = withContext(Dispatchers.IO) { saveToGallery(out, "video/mp4", Environment.DIRECTORY_MOVIES) }
                projects.save(p.copy(lastVideo = out.absolutePath))
                exportStatus = "Video ready ✔ Saved to Gallery (Movies/GKToonStudio)"
            } catch (e: ExportCancelled) {
                exportStatus = "Export cancelled"
            } catch (e: Throwable) {
                exportStatus = "Export fail: ${e.message}"
            } finally {
                exportProgress = null; exporter = null
            }
        }
    }

    fun cancelExport() { exporter?.cancelled = true }

    /** Ek frame ko thumbnail PNG ki tarah save karta hai. */
    fun exportThumbnail(t: Float) {
        val tl = buildTimeline() ?: return
        viewModelScope.launch {
            val st = settings.render()
            val uri = withContext(Dispatchers.Default) {
                val bmp = Bitmap.createBitmap(st.width, st.height, Bitmap.Config.ARGB_8888)
                FrameRenderer(tl, st).draw(Canvas(bmp), t)
                val f = File(ctx.cacheDir, "thumb_${System.currentTimeMillis()}.png")
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                saveToGallery(f, "image/png", Environment.DIRECTORY_PICTURES)
            }
            toast = if (uri != null) "Frame saved to Pictures/GKToonStudio" else "Could not save"
        }
    }

    private fun saveToGallery(f: File, mime: String, dir: String): Uri? = runCatching {
        if (Build.VERSION.SDK_INT < 29) return@runCatching null
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/GKToonStudio")
        }
        val col = if (mime.startsWith("video")) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = ctx.contentResolver.insert(col, cv) ?: return@runCatching null
        ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        uri
    }.getOrNull()

    // ------------------------------------------------ settings
    fun updateSettings(s: AppSettings) { settings = s; settingsStore.save(s); refreshVoiceStatus() }

    fun setMusic(uri: Uri?, name: String) {
        if (uri == null) { updateSettings(settings.copy(musicPath = null, musicName = "")); return }
        viewModelScope.launch {
            val f = File(ctx.filesDir, "music_bg")
            withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } } }
            updateSettings(settings.copy(musicPath = f.absolutePath, musicName = name))
        }
    }

    var modelsFound by mutableStateOf<List<String>>(emptyList())
    fun checkKey() {
        viewModelScope.launch {
            try {
                modelsFound = withContext(Dispatchers.IO) { GeminiTts(settings.apiKey.trim(), settings.ttsModel).listTtsModels() }
                val switched = switchToLatestIfMissing()
                toast = when {
                    modelsFound.isEmpty() -> "Key works, but no TTS model was found"
                    switched != null -> "Key works ✔ Switched TTS model to $switched"
                    else -> "Key works ✔ ${modelsFound.size} TTS models"
                }
            } catch (e: Exception) { toast = e.message }
        }
    }

    /** Agar chuna hua model key par available nahi, to sabse naya TTS model chun lo. */
    private fun switchToLatestIfMissing(): String? {
        if (modelsFound.isEmpty() || settings.ttsModel in modelsFound) return null
        val best = GeminiTts.pickLatest(modelsFound) ?: return null
        updateSettings(settings.copy(ttsModel = best))
        return best
    }

    private suspend fun ensureLatestModel() {
        if (settings.engine != "gemini" || settings.apiKey.isBlank()) return
        runCatching {
            modelsFound = withContext(Dispatchers.IO) { GeminiTts(settings.apiKey.trim(), settings.ttsModel).listTtsModels() }
            switchToLatestIfMissing()?.let { voiceMsg = "Using latest TTS model: $it" }
        }
    }

    init { refreshVoiceStatus() }
}

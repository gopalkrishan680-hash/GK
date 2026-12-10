package com.gk.voicetwin.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.audio.AudioDecoder
import com.gk.voicetwin.audio.AudioRecorder
import com.gk.voicetwin.audio.Player
import com.gk.voicetwin.audio.WavIO
import com.gk.voicetwin.data.OutputItem
import com.gk.voicetwin.data.Repository
import com.gk.voicetwin.data.VoiceProfile
import com.gk.voicetwin.dsp.CleanOptions
import com.gk.voicetwin.dsp.Clarity
import com.gk.voicetwin.dsp.Cleaner
import com.gk.voicetwin.dsp.Dynamics
import com.gk.voicetwin.dsp.QualityAnalyzer
import com.gk.voicetwin.dsp.QualityReport
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.dsp.VoiceStyle
import com.gk.voicetwin.dsp.Watermark
import com.gk.voicetwin.ml.OpenVoiceEngine
import com.gk.voicetwin.dsp.MusicMixer
import com.gk.voicetwin.dsp.PitchTracker
import com.gk.voicetwin.script.AutoEmotion
import com.gk.voicetwin.script.BaseVoice
import com.gk.voicetwin.script.BaseVoices
import com.gk.voicetwin.script.Emotion
import com.gk.voicetwin.script.ScriptLanguage
import com.gk.voicetwin.script.ScriptParser
import com.gk.voicetwin.script.ScriptRenderer
import com.gk.voicetwin.script.Segment
import com.gk.voicetwin.script.Subtitles
import com.gk.voicetwin.script.TimedLine
import com.gk.voicetwin.script.TtsEngine
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab { Voice, Script, Convert, Library, Tools }
enum class RecordTarget { Sample, Voiceover }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    val engine = OpenVoiceEngine.forAndroid(app)
    val recorder = AudioRecorder()
    private val workDir = File(app.filesDir, "work").apply { mkdirs() }
    val voiceoverFile = File(workDir, "voiceover.wav")

    var tab by mutableStateOf(Tab.Voice)
    var voices by mutableStateOf(listOf<VoiceProfile>()); private set
    var outputs by mutableStateOf(listOf<OutputItem>()); private set
    var currentVoiceId by mutableStateOf<String?>(null); private set
    val currentVoice: VoiceProfile? get() = voices.firstOrNull { it.id == currentVoiceId }

    // Busy state
    var busy by mutableStateOf<String?>(null); private set
    var progress by mutableStateOf(0f); private set
    var message by mutableStateOf<String?>(null)

    // Recording
    var recordingTarget by mutableStateOf<RecordTarget?>(null); private set

    // Current voice details
    var rawPeaks by mutableStateOf<FloatArray?>(null); private set
    var cleanPeaks by mutableStateOf<FloatArray?>(null); private set
    var rawQuality by mutableStateOf<QualityReport?>(null); private set
    var cleanQuality by mutableStateOf<QualityReport?>(null); private set
    var cleanOptions by mutableStateOf(CleanOptions())
    var stylesVersion by mutableStateOf(0); private set

    // Convert screen
    var voPeaks by mutableStateOf<FloatArray?>(null); private set
    var voDuration by mutableStateOf(0.0); private set
    var cleanVoiceover by mutableStateOf(true)
    var lastResult by mutableStateOf<OutputItem?>(null); private set

    // Tools
    var watermarkResult by mutableStateOf<String?>(null); private set

    val modelsAvailable = OpenVoiceEngine.modelsBundled(app)

    // ---------------- Script studio state ----------------
    val tts = TtsEngine(app)
    val ttsAvailable = tts.available()
    private val prefs = app.getSharedPreferences("script", 0)
    private val scriptFile = File(workDir, "script.txt")
    private val dictFile = File(app.filesDir, "pronunciations.json")
    var script by mutableStateOf(TextFieldValue(if (scriptFile.exists()) scriptFile.readText() else ""))
        private set
    var scriptLanguage by mutableStateOf(ScriptLanguage.entries.getOrElse(prefs.getInt("lang", 1)) { ScriptLanguage.HINDI })
        private set
    var baseVoiceId by mutableStateOf(prefs.getInt("baseVoice", -1))   // -1 = auto
        private set
    var emotionIntensity by mutableStateOf(prefs.getFloat("intensity", 1f))
        private set
    var scriptSpeed by mutableStateOf(prefs.getFloat("speed", 1f))
        private set
    var voicePitch by mutableStateOf(prefs.getFloat("pitch", 0f))          // semitones, formant-safe
        private set
    var expressiveness by mutableStateOf(prefs.getFloat("expr", ScriptRenderer.DEFAULT_EXPRESSIVENESS.toFloat()))
        private set
    var pronunciations by mutableStateOf(loadDict())
        private set

    init {
        refresh()
        currentVoiceId = voices.firstOrNull()?.id
        loadVoiceDetails()
        if (voiceoverFile.exists()) viewModelScope.launch(Dispatchers.IO) {
            WavIO.read(voiceoverFile)?.let { a -> voPeaks = a.peaks(); voDuration = a.durationSec }
        }
    }

    private fun refresh() { voices = repo.voices(); outputs = repo.outputs() }

    // ---------------- Script studio ----------------
    fun updateScript(v: TextFieldValue) {
        script = v
        scriptFile.writeText(v.text)
    }

    private fun setScriptText(t: String) = updateScript(TextFieldValue(t, TextRange(t.length)))

    fun setLanguage(l: ScriptLanguage) { scriptLanguage = l; baseVoiceId = -1; prefs.edit().putInt("lang", l.ordinal).putInt("baseVoice", -1).apply() }
    fun setBaseVoice(id: Int) { baseVoiceId = id; prefs.edit().putInt("baseVoice", id).apply() }
    fun setIntensity(v: Float) { emotionIntensity = v; prefs.edit().putFloat("intensity", v).apply() }
    fun setSpeed(v: Float) { scriptSpeed = v; prefs.edit().putFloat("speed", v).apply() }
    fun changeVoicePitch(v: Float) { voicePitch = v; prefs.edit().putFloat("pitch", v).apply() }
    fun changeExpressiveness(v: Float) { expressiveness = v; prefs.edit().putFloat("expr", v).apply() }

    fun segments(): List<Segment> = ScriptParser.parse(script.text, emotionIntensity.toDouble())

    fun autoEmotions() {
        if (script.text.isBlank()) { message = "Paste or type your script first"; return }
        setScriptText(AutoEmotion.tag(script.text))
        message = "Emotions added. Tap any line below to change it."
    }

    fun clearEmotions() = setScriptText(ScriptParser.stripTagsKeepPauses(script.text))

    fun setLineEmotion(index: Int, e: Emotion) {
        val segs = ScriptParser.parse(script.text).toMutableList()
        if (index !in segs.indices) return
        val s = segs[index]
        segs[index] = s.copy(emotion = e, pauseAfter = s.pauseAfter - s.emotion.pauseAfter + e.pauseAfter)
        // keep the following lines' own emotion explicit so the change does not "carry over"
        setScriptText(ScriptParser.serialize(segs))
    }

    fun insertTag(tag: String) {
        val t = script.text; val sel = script.selection.start.coerceIn(0, t.length)
        val ins = (if (sel > 0 && !t[sel - 1].isWhitespace()) " " else "") + tag + " "
        updateScript(TextFieldValue(t.substring(0, sel) + ins + t.substring(sel), TextRange(sel + ins.length)))
    }

    private fun loadDict(): List<Pair<String, String>> = runCatching {
        val a = JSONArray(dictFile.readText())
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("w") to o.getString("s") } }
    }.getOrDefault(emptyList())

    fun savePronunciations(list: List<Pair<String, String>>) {
        pronunciations = list.filter { it.first.isNotBlank() }
        dictFile.writeText(JSONArray().apply { pronunciations.forEach { (w, s) -> put(JSONObject().put("w", w).put("s", s)) } }.toString())
    }

    private fun applyDict(text: String): String {
        var t = text
        for ((w, s) in pronunciations) t = t.replace(Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(w) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE), s)
        return t
    }

    var showAllActors by mutableStateOf(prefs.getBoolean("allActors", false))
        private set
    fun toggleAllActors(b: Boolean) { showAllActors = b; prefs.edit().putBoolean("allActors", b).apply() }

    fun baseVoiceFor(v: VoiceProfile?): BaseVoice =
        BaseVoices.forLanguage(scriptLanguage, all = true).firstOrNull { it.id == baseVoiceId } ?: BaseVoices.auto(scriptLanguage, v?.f0)

    /** Plays the actor's own voice (no conversion) so you can choose the acting style you like. */
    fun previewActor(b: BaseVoice) = run("Loading ${b.label}...") {
        Player.stop()
        tts.load(scriptLanguage)
        val a = tts.speak(tts.prepare(BaseVoices.sampleLine(scriptLanguage), scriptLanguage), b.id, scriptSpeed)
        val f = File(workDir, "actor.wav")
        WavIO.write(f, a)
        withContext(Dispatchers.Main) { Player.toggle(f) }
    }

    private fun ensureF0(v: VoiceProfile): VoiceProfile {
        if (v.f0 != null) return v
        val src = if (v.cleanFile.exists()) v.cleanFile else v.rawFile
        val a = WavIO.read(src) ?: return v
        val f0 = PitchTracker.medianF0(Resampler.resample(a, 22050).samples, 22050) ?: return v
        val nv = v.copy(f0 = f0); repo.save(nv); return nv
    }

    private fun renderScript(segs: List<Segment>, v0: VoiceProfile, label: String): Pair<com.gk.voicetwin.script.ScriptRender, Int> {
        step("Loading voices...", 0f)
        val v = ensureF0(v0)
        engine.load(); tts.load(scriptLanguage)
        val actor = baseVoiceFor(v)
        val tau = v.selectedStyle.variation.toFloat().coerceIn(0.05f, 0.9f)
        val r = ScriptRenderer.render(
            segs, emotionIntensity.toDouble(), scriptSpeed.toDouble(),
            speak = { text, sp ->
                val t = tts.prepare(applyDict(text), scriptLanguage)
                Resampler.resample(tts.speak(t, actor.id, sp.toFloat()), ScriptRenderer.SR).samples
            },
            convert = { x, p -> engine.convert(x, engine.embedding(x), v.embedding!!, tau, p) },
            progress = { t, p -> step(if (label.isEmpty()) t else label, p) },
            pitchOffset = voicePitch.toDouble(),
            expressiveness = expressiveness.toDouble(),
        )
        return r to engine.similarity(engine.embedding(r.voice.samples), v.embedding!!)
    }

    fun previewLine(index: Int) {
        val v = currentVoice
        if (v?.embedding == null || !v.consent) { message = "Create your AI voice first (My Voice tab)"; return }
        val seg = segments().getOrNull(index) ?: return
        run("Previewing line...") {
            Player.stop()
            val (r, _) = renderScript(listOf(seg), v, "Previewing line...")
            val f = File(workDir, "preview.wav")
            val styled = AudioData(v.selectedStyle.apply(r.voice.samples, r.voice.sampleRate), r.voice.sampleRate)
            WavIO.write(f, styled)
            withContext(Dispatchers.Main) { Player.toggle(f) }
        }
    }

    fun generateFromScript(title: String) {
        val v = currentVoice
        if (v?.embedding == null || !v.consent) { message = "Create your AI voice first (My Voice tab)"; return }
        val segs = segments()
        if (segs.isEmpty()) { message = "Paste or type your script first"; return }
        run("Creating voiceover...") {
            Player.stop()
            val (r, sim) = renderScript(segs, v, "")
            val id = repo.newId(); val dir = repo.newOutputDir(id)
            val name = title.ifBlank { "Script " + SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date()) }
            WavIO.write(File(dir, "input.wav"), r.base)
            WavIO.write(File(dir, "converted.wav"), r.voice)
            File(dir, "script.txt").writeText(script.text)
            File(dir, "lines.json").writeText(JSONArray().apply {
                r.lines.forEach { put(JSONObject().put("t", it.text).put("s", it.start).put("e", it.end)) }
            }.toString())
            val style = currentVoice?.selectedStyle ?: v.selectedStyle
            val item = OutputItem(id, name, System.currentTimeMillis(), dir, v.name, style.name, r.voice.durationSec, sim, kind = "script")
            step("Applying style & finishing...", 0.96f)
            renderFinal(item, style)
            repo.save(item)
            lastScriptResult = item
            message = "Voiceover ready! Voice match: $sim%"
        }
    }

    var lastScriptResult by mutableStateOf<OutputItem?>(null)
        private set

    private fun styleFor(item: OutputItem): VoiceStyle =
        VoiceStyle.PRESETS.firstOrNull { it.name == item.styleName }
            ?: voices.firstNotNullOfOrNull { it.customStyle }?.takeIf { it.name == item.styleName } ?: VoiceStyle.NATURAL

    fun addMusic(item: OutputItem, uri: Uri, musicDb: Double, duckDb: Double) = run("Adding background music...") {
        Player.stop()
        val m = Resampler.resample(AudioDecoder.decode(getApplication(), uri), Watermark.SR)
        WavIO.write(item.musicFile, m)
        val updated = item.copy(musicDb = musicDb, duckDb = duckDb)
        renderFinal(updated, styleFor(item)); repo.save(updated); replaceResult(updated)
        message = "Music added (it dips automatically while you speak)"
    }

    fun setMusicLevel(item: OutputItem, musicDb: Double, duckDb: Double) = run("Updating music...") {
        val updated = item.copy(musicDb = musicDb, duckDb = duckDb)
        renderFinal(updated, styleFor(item)); repo.save(updated); replaceResult(updated)
    }

    fun removeMusic(item: OutputItem) = run("Removing music...") {
        item.musicFile.delete()
        val updated = item.copy(musicDb = null)
        renderFinal(updated, styleFor(item)); repo.save(updated); replaceResult(updated)
    }

    private fun replaceResult(item: OutputItem) {
        if (lastResult?.id == item.id) lastResult = item
        if (lastScriptResult?.id == item.id) lastScriptResult = item
    }

    fun exportSrt(item: OutputItem) = run("Saving subtitles...") {
        if (!item.srtFile.exists()) { message = "No subtitles for this item"; return@run }
        message = "Subtitles saved to " + repo.exportToDownloads(item.srtFile, item.title + ".srt", "application/x-subrip")
    }

    fun shareAll(item: OutputItem): Intent {
        val files = mutableListOf(item.finalFile to item.title + ".wav")
        if (item.srtFile.exists()) files += item.srtFile to item.title + ".srt"
        return repo.shareFiles(files, if (files.size > 1) "*/*" else "audio/wav")
    }

    fun loadScriptFrom(item: OutputItem) {
        if (item.scriptFile.exists()) { setScriptText(item.scriptFile.readText()); tab = Tab.Script }
    }

    private fun run(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label; progress = 0f
        viewModelScope.launch {
            try { withContext(Dispatchers.Default) { block() } }
            catch (e: OutOfMemoryError) { message = "Not enough memory. Try a shorter audio (under 10 minutes)." }
            catch (e: Exception) { message = "Error: ${e.message ?: e.javaClass.simpleName}" }
            finally { busy = null; progress = 0f; refresh() }
        }
    }

    private fun step(label: String, p: Float) { busy = label; progress = p }

    // ---------------- Voices ----------------
    fun createVoice(name: String) {
        val p = repo.newVoice(name.ifBlank { "My Voice ${voices.size + 1}" })
        refresh(); selectVoice(p.id)
    }

    fun selectVoice(id: String) { Player.stop(); currentVoiceId = id; loadVoiceDetails() }

    fun renameVoice(name: String) { currentVoice?.let { repo.save(it.copy(name = name)); refresh() } }

    fun deleteVoice() {
        currentVoice?.let { Player.stop(); repo.delete(it) }
        refresh(); currentVoiceId = voices.firstOrNull()?.id; loadVoiceDetails()
    }

    private fun updateVoice(f: (VoiceProfile) -> VoiceProfile) {
        currentVoice?.let { repo.save(f(it)); refresh() }
    }

    private fun loadVoiceDetails() {
        rawPeaks = null; cleanPeaks = null; rawQuality = null; cleanQuality = null
        val v = currentVoice ?: return
        viewModelScope.launch(Dispatchers.Default) {
            if (v.rawFile.exists()) WavIO.read(v.rawFile)?.let { rawPeaks = it.peaks(); rawQuality = QualityAnalyzer.analyze(it) }
            if (v.cleanFile.exists()) WavIO.read(v.cleanFile)?.let { cleanPeaks = it.peaks(); cleanQuality = QualityAnalyzer.analyze(it) }
        }
    }

    private fun setSample(a: AudioData) {
        val v = currentVoice ?: repo.newVoice("My Voice").also { refresh(); currentVoiceId = it.id }
        val voice = currentVoice ?: v
        WavIO.write(voice.rawFile, a)
        voice.cleanFile.delete(); voice.stylesDir.deleteRecursively()
        val q = QualityAnalyzer.analyze(a)
        repo.save(voice.copy(hasClean = false, embedding = null, qualityScore = q.score, cleanQualityScore = null))
        refresh(); stylesVersion++
        rawPeaks = a.peaks(); rawQuality = q; cleanPeaks = null; cleanQuality = null
    }

    // ---------------- Recording / import ----------------
    fun startRecording(target: RecordTarget) {
        if (recordingTarget != null || busy != null) return
        Player.stop()
        recordingTarget = target
        viewModelScope.launch {
            val a = try { recorder.record() } catch (e: Exception) { message = "Microphone error: ${e.message}"; null }
            recordingTarget = null
            if (a == null || a.durationSec < 1.0) { if (a != null) message = "Recording too short"; return@launch }
            withContext(Dispatchers.Default) { onAudio(target, a) }
        }
    }

    fun stopRecording() = recorder.stop()

    fun importAudio(target: RecordTarget, uri: Uri) = run("Reading audio file...") {
        val a = AudioDecoder.decode(getApplication(), uri)
        require(a.durationSec >= 1.0) { "Audio is too short" }
        require(a.durationSec <= 20 * 60) { "Audio is longer than 20 minutes. Please split it." }
        onAudio(target, a)
    }

    private fun onAudio(target: RecordTarget, a: AudioData) {
        when (target) {
            RecordTarget.Sample -> setSample(Resampler.resample(a, 44100))
            RecordTarget.Voiceover -> {
                val r = Resampler.resample(a, 44100)
                WavIO.write(voiceoverFile, r); voPeaks = r.peaks(); voDuration = r.durationSec; lastResult = null
            }
        }
    }

    /** True once the sample has been cleaned with the v1.3 (harmonics-safe) cleaner in this or a later session. */
    private val cleanedWithNewEngine get() = currentVoice?.let { File(it.dir, ".clean-v2").exists() } == true

    /** One tap: re-clean the original sample with the new cleaner and re-learn the voice. */
    fun upgradeVoice() {
        val v = currentVoice ?: return
        if (!v.consent) { message = "Please confirm the consent checkbox first"; return }
        run("Upgrading your voice...") {
            Player.stop()
            engine.load()
            var nv = v
            if (v.rawFile.exists()) {
                val clean = Cleaner.clean(WavIO.read(v.rawFile)!!, cleanOptions) { step("Re-cleaning your sample (new cleaner)...", 0.6f * it) }
                WavIO.write(v.cleanFile, clean)
                File(v.dir, ".clean-v2").writeText("1")
                v.stylesDir.deleteRecursively()
                val q = QualityAnalyzer.analyze(clean)
                nv = nv.copy(hasClean = true, cleanQualityScore = q.score)
                cleanPeaks = clean.peaks(); cleanQuality = q; stylesVersion++
            }
            val src = if (nv.cleanFile.exists()) nv.cleanFile else nv.rawFile
            val a = Resampler.resample(WavIO.read(src)!!, OpenVoiceEngine.SR)
            val g = engine.embedding(a.samples) { step("Learning your voice (offline AI)...", 0.6f + 0.4f * it) }
            repo.save(nv.copy(embedding = g, f0 = PitchTracker.medianF0(a.samples, a.sampleRate), engineVersion = 2))
            message = "Voice upgraded! New voiceovers will sound clearer."
        }
    }

    // ---------------- Clean ----------------
    fun cleanSample() {
        val v = currentVoice ?: return
        if (!v.rawFile.exists()) { message = "Record or import a voice sample first"; return }
        run("Cleaning your voice sample...") {
            Player.stop()
            val raw = WavIO.read(v.rawFile)!!
            val clean = Cleaner.clean(raw, cleanOptions) { step("Cleaning your voice sample...", it) }
            WavIO.write(v.cleanFile, clean)
            File(v.dir, ".clean-v2").writeText("1")
            v.stylesDir.deleteRecursively()
            val q = QualityAnalyzer.analyze(clean)
            repo.save(v.copy(hasClean = true, cleanQualityScore = q.score, embedding = null))
            cleanPeaks = clean.peaks(); cleanQuality = q; stylesVersion++
        }
    }

    // ---------------- Styles ----------------
    fun generateStyles() {
        val v = currentVoice ?: return
        val src = if (v.cleanFile.exists()) v.cleanFile else v.rawFile
        if (!src.exists()) { message = "Record or import a voice sample first"; return }
        run("Creating style samples...") {
            Player.stop()
            val a = WavIO.read(src)!!
            val preview = AudioData(a.samples.copyOf(minOf(a.samples.size, a.sampleRate * 20)), a.sampleRate)
            v.stylesDir.mkdirs()
            val all = VoiceStyle.PRESETS + listOfNotNull(v.customStyle)
            all.forEachIndexed { i, s ->
                step("Creating style: ${s.name}", i.toFloat() / all.size)
                WavIO.write(v.styleFile(s.id), AudioData(s.apply(preview.samples, preview.sampleRate), preview.sampleRate))
            }
            stylesVersion++
        }
    }

    fun selectStyle(id: String) = updateVoice { it.copy(styleId = id) }

    fun saveCustomStyle(s: VoiceStyle, preview: Boolean) {
        val v = currentVoice ?: return
        val custom = s.copy(id = "custom", name = "Custom", description = "Your own mix")
        repo.save(v.copy(customStyle = custom, styleId = "custom")); refresh()
        if (preview) {
            val src = if (v.cleanFile.exists()) v.cleanFile else v.rawFile
            if (!src.exists()) return
            run("Rendering custom style...") {
                val a = WavIO.read(src)!!
                val p = a.samples.copyOf(minOf(a.samples.size, a.sampleRate * 20))
                WavIO.write(v.styleFile("custom"), AudioData(custom.apply(p, a.sampleRate), a.sampleRate))
                stylesVersion++
                withContext(Dispatchers.Main) { Player.stop(); Player.toggle(v.styleFile("custom")) }
            }
        }
    }

    // ---------------- Build voice ----------------
    fun setConsent(c: Boolean) = updateVoice { it.copy(consent = c) }

    fun buildVoice() {
        val v = currentVoice ?: return
        if (!v.consent) { message = "Please confirm the consent checkbox first"; return }
        val src = if (v.cleanFile.exists()) v.cleanFile else v.rawFile
        if (!src.exists()) { message = "Record or import a voice sample first"; return }
        run("Learning your voice (offline AI)...") {
            step("Loading AI model (first time takes a few seconds)...", 0f)
            engine.load()
            val a = Resampler.resample(WavIO.read(src)!!, OpenVoiceEngine.SR)
            val g = engine.embedding(a.samples) { step("Learning your voice (offline AI)...", it) }
            val f0 = PitchTracker.medianF0(a.samples, a.sampleRate)
            repo.save(v.copy(embedding = g, f0 = f0, engineVersion = if (v.cleanFile.exists() && v.engineVersion < 2 && !cleanedWithNewEngine) 1 else 2))
            message = "Your voice is ready! Go to the Convert tab."
        }
    }

    // ---------------- Convert ----------------
    fun convert(title: String) {
        val v = currentVoice
        if (v?.embedding == null || !v.consent) { message = "Create your AI voice first (Voice tab, step 4)"; return }
        if (!voiceoverFile.exists()) { message = "Record or import a voiceover first"; return }
        run("Converting...") {
            Player.stop()
            step("Loading AI model...", 0f); engine.load()
            var vo = Resampler.resample(WavIO.read(voiceoverFile)!!, OpenVoiceEngine.SR)
            if (cleanVoiceover) {
                vo = Cleaner.clean(vo, CleanOptions(noiseReduction = 0.45f), keepTiming = true) { step("Cleaning voiceover...", it * 0.15f) }
            }
            step("Analysing the voiceover voice...", 0.15f)
            val gSrc = engine.embedding(vo.samples) { step("Analysing the voiceover voice...", 0.15f + 0.1f * it) }
            val style = v.selectedStyle
            val tau = style.variation.toFloat().coerceIn(0.05f, 0.9f)
            val out = engine.convert(vo.samples, gSrc, v.embedding, tau) { step("Converting to your voice (offline AI)...", 0.25f + 0.6f * it) }
            val id = repo.newId()
            val dir = repo.newOutputDir(id)
            val name = title.ifBlank { "Voiceover " + SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date()) }
            val converted = AudioData(out, OpenVoiceEngine.SR)
            WavIO.write(File(dir, "converted.wav"), converted)
            voiceoverFile.copyTo(File(dir, "input.wav"), overwrite = true)
            step("Checking voice match...", 0.88f)
            val sim = engine.similarity(engine.embedding(out), v.embedding)
            var item = OutputItem(id, name, System.currentTimeMillis(), dir, v.name, style.name, converted.durationSec, sim)
            step("Applying style & finishing...", 0.93f)
            renderFinal(item, style)
            repo.save(item)
            lastResult = item
            message = "Done! Voice match: $sim%"
        }
    }

    /** Style + 44.1 kHz + watermark. Re-runs instantly without the AI step. */
    private fun renderFinal(item: OutputItem, style: VoiceStyle) {
        val c = WavIO.read(item.convertedFile)!!
        val styled = AudioData(style.apply(c.samples, c.sampleRate), c.sampleRate)
        val hi = Resampler.resample(styled, Watermark.SR)
        Clarity.process(hi.samples, Watermark.SR)   // restores the airy top end the 22 kHz AI model cannot make
        val mixed = if (item.hasMusic) {
            val m = WavIO.read(item.musicFile)!!
            MusicMixer.mix(hi.samples, m.samples, Watermark.SR, item.musicDb!!, item.duckDb)
        } else hi.samples
        val marked = Watermark.embed(mixed)
        Dynamics.limit(marked, Watermark.SR, -1.0)
        WavIO.write(item.finalFile, AudioData(marked, Watermark.SR),
            comment = "AI-generated voice made with VoiceTwin from the creator's own voice. Contains an inaudible AI watermark.")
        if (item.linesFile.exists()) {
            val a = JSONArray(item.linesFile.readText())
            val k = 1.0 / style.speed
            val lines = (0 until a.length()).map { a.getJSONObject(it).let { o -> TimedLine(o.getString("t"), o.getDouble("s") * k, o.getDouble("e") * k) } }
            item.srtFile.writeText(Subtitles.srt(lines))
        }
    }

    fun restyle(item: OutputItem, style: VoiceStyle) = run("Applying ${style.name}...") {
        Player.stop()
        renderFinal(item, style)
        val updated = item.copy(styleName = style.name)
        repo.save(updated)
        replaceResult(updated)
    }

    fun export(item: OutputItem) = run("Saving to Music...") {
        val where = repo.exportToMusic(item.finalFile, item.title)
        val srt = if (item.srtFile.exists()) " + subtitles in " + repo.exportToDownloads(item.srtFile, item.title + ".srt", "application/x-subrip") else ""
        message = "Saved to $where$srt"
    }

    fun shareIntent(item: OutputItem): Intent = repo.shareIntent(item.finalFile, item.title)

    fun deleteOutput(item: OutputItem) {
        Player.stop(); repo.delete(item)
        if (lastResult?.id == item.id) lastResult = null
        if (lastScriptResult?.id == item.id) lastScriptResult = null
        refresh()
    }

    fun openResult(item: OutputItem) {
        if (item.kind == "script") { lastScriptResult = item; tab = Tab.Script } else { lastResult = item; tab = Tab.Convert }
    }

    // ---------------- Tools ----------------
    fun checkWatermark(uri: Uri) = run("Checking for AI watermark...") {
        val a = AudioDecoder.decode(getApplication(), uri)
        val r = Watermark.detect(a)
        watermarkResult = when {
            r.analyzedSec < 3 -> "Audio too short to check (need at least 3 seconds)."
            r.found -> "✅ VoiceTwin AI watermark FOUND (confidence score %.1f). This audio was generated by VoiceTwin.".format(r.confidence)
            else -> "No VoiceTwin watermark found (score %.1f, needs > %.0f).".format(r.confidence, Watermark.THRESHOLD)
        }
    }
}

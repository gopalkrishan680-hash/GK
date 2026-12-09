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
import com.gk.voicetwin.dsp.Cleaner
import com.gk.voicetwin.dsp.Dynamics
import com.gk.voicetwin.dsp.QualityAnalyzer
import com.gk.voicetwin.dsp.QualityReport
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.dsp.VoiceStyle
import com.gk.voicetwin.dsp.Watermark
import com.gk.voicetwin.ml.OpenVoiceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab { Voice, Convert, Library, Tools }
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

    init {
        refresh()
        currentVoiceId = voices.firstOrNull()?.id
        loadVoiceDetails()
        if (voiceoverFile.exists()) viewModelScope.launch(Dispatchers.IO) {
            WavIO.read(voiceoverFile)?.let { a -> voPeaks = a.peaks(); voDuration = a.durationSec }
        }
    }

    private fun refresh() { voices = repo.voices(); outputs = repo.outputs() }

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

    // ---------------- Clean ----------------
    fun cleanSample() {
        val v = currentVoice ?: return
        if (!v.rawFile.exists()) { message = "Record or import a voice sample first"; return }
        run("Cleaning your voice sample...") {
            Player.stop()
            val raw = WavIO.read(v.rawFile)!!
            val clean = Cleaner.clean(raw, cleanOptions) { step("Cleaning your voice sample...", it) }
            WavIO.write(v.cleanFile, clean)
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
            repo.save(v.copy(embedding = g))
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
        val marked = Watermark.embed(hi.samples)
        Dynamics.limit(marked, Watermark.SR, -1.0)
        WavIO.write(item.finalFile, AudioData(marked, Watermark.SR),
            comment = "AI-generated voice made with VoiceTwin from the creator's own voice. Contains an inaudible AI watermark.")
    }

    fun restyle(item: OutputItem, style: VoiceStyle) = run("Applying ${style.name}...") {
        Player.stop()
        renderFinal(item, style)
        val updated = item.copy(styleName = style.name)
        repo.save(updated)
        if (lastResult?.id == item.id) lastResult = updated
    }

    fun export(item: OutputItem) = run("Saving to Music...") {
        val where = repo.exportToMusic(item.finalFile, item.title)
        message = "Saved to $where"
    }

    fun shareIntent(item: OutputItem): Intent = repo.shareIntent(item.finalFile, item.title)

    fun deleteOutput(item: OutputItem) {
        Player.stop(); repo.delete(item)
        if (lastResult?.id == item.id) lastResult = null
        refresh()
    }

    fun openInConvert(item: OutputItem) { lastResult = item; tab = Tab.Convert }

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

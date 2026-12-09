package com.gk.voicetwin.script

import android.content.Context
import com.gk.voicetwin.audio.AudioData
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import java.io.File

enum class ScriptLanguage(val label: String, val espeak: String, val hint: String) {
    ENGLISH("English", "en-us", "Write normally in English."),
    HINDI("Hindi / Hinglish", "hi", "Write in हिंदी, Roman Hinglish (\"aaj ka video\") or mix both - Roman Hindi is converted to Devanagari automatically, English words stay English."),
    HINGLISH_ROMAN("Hinglish (Roman)", "hi", "Roman Hindi like \"aaj ka video bahut amazing hai\" is auto-converted to Devanagari; English words stay English."),
}

/** Kokoro base speakers that VoiceTwin uses to "act" the script before it is converted to your voice. */
data class BaseVoice(val id: Int, val name: String, val male: Boolean, val languages: Set<ScriptLanguage>)

object BaseVoices {
    private val hi = setOf(ScriptLanguage.HINDI, ScriptLanguage.HINGLISH_ROMAN)
    private val en = setOf(ScriptLanguage.ENGLISH)
    val ALL = listOf(
        BaseVoice(33, "Omega (Hindi, male)", true, hi),
        BaseVoice(34, "Psi (Hindi, male)", true, hi),
        BaseVoice(31, "Alpha (Hindi, female)", false, hi),
        BaseVoice(32, "Beta (Hindi, female)", false, hi),
        BaseVoice(16, "Michael (US, male)", true, en),
        BaseVoice(11, "Adam (US, male)", true, en),
        BaseVoice(18, "Puck (US, male, lively)", true, en),
        BaseVoice(26, "George (UK, male)", true, en),
        BaseVoice(3, "Heart (US, female)", false, en),
        BaseVoice(2, "Bella (US, female, lively)", false, en),
        BaseVoice(21, "Emma (UK, female)", false, en),
    )

    fun forLanguage(l: ScriptLanguage) = ALL.filter { l in it.languages }

    /** Picks a male/female speaker that matches your pitch (lower than ~165 Hz = male range). */
    fun auto(l: ScriptLanguage, userF0: Double?): BaseVoice {
        val male = (userF0 ?: 120.0) < 165.0
        return forLanguage(l).first { it.male == male }
    }
}

/** Offline text-to-speech with Kokoro-82M (Apache-2.0) through sherpa-onnx. */
class TtsEngine(private val context: Context) {
    private var tts: OfflineTts? = null
    private var lang: ScriptLanguage? = null
    private val dir = File(context.filesDir, "tts")

    fun available(): Boolean = context.assets.list("tts")?.contains("model.int8.onnx") == true

    private fun ensureFiles() {
        val marker = File(dir, ".copied-v1")
        if (marker.exists()) return
        dir.deleteRecursively(); dir.mkdirs()
        copyAssetDir("tts", dir)
        marker.writeText("ok")
    }

    private fun copyAssetDir(path: String, to: File) {
        val list = context.assets.list(path).orEmpty()
        if (list.isEmpty()) {  // a file
            to.parentFile?.mkdirs()
            context.assets.open(path).use { i -> to.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
            return
        }
        to.mkdirs()
        for (name in list) copyAssetDir("$path/$name", File(to, name))
    }

    @Synchronized
    fun load(l: ScriptLanguage) {
        if (tts != null && lang == l) return
        check(available()) { "The text-to-speech model is missing from this build." }
        ensureFiles()
        tts?.release(); tts = null
        val kokoro = OfflineTtsKokoroModelConfig(
            model = File(dir, "model.int8.onnx").path,
            voices = File(dir, "voices.bin").path,
            tokens = File(dir, "tokens.txt").path,
            dataDir = File(dir, "espeak-ng-data").path,
            lexicon = if (l == ScriptLanguage.ENGLISH) File(dir, "lexicon-us-en.txt").path else "",
            lang = l.espeak,
            dictDir = "",
            lengthScale = 1.0f,
        )
        val cfg = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                kokoro = kokoro,
                numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
                debug = false,
                provider = "cpu",
            ),
        )
        tts = OfflineTts(assetManager = null, config = cfg)
        lang = l
    }

    /** Speaks [text] with base speaker [sid]. Returns mono audio at the model rate (24 kHz). */
    @Synchronized
    fun speak(text: String, sid: Int, speed: Float): AudioData {
        val t = tts ?: error("TTS not loaded")
        val a = t.generate(text = text, sid = sid, speed = speed)
        return AudioData(a.samples, a.sampleRate)
    }

    /** English words (from the TTS lexicon) stay in English when Hinglish is transliterated. */
    private val translit: Transliterator by lazy {
        ensureFiles()
        val words = HashSet<String>(150_000)
        File(dir, "lexicon-us-en.txt").forEachLine { l -> val w = l.substringBefore(' ').substringBefore('\t'); if (w.isNotEmpty()) words.add(w.lowercase()) }
        Transliterator(words::contains)
    }

    /** Prepares text for the selected language (Roman Hinglish → Devanagari). */
    fun prepare(text: String, l: ScriptLanguage): String = if (l == ScriptLanguage.ENGLISH) text else translit.text(text)

    fun release() { tts?.release(); tts = null; lang = null }
}

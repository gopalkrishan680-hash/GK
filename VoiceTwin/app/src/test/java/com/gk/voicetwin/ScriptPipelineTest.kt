package com.gk.voicetwin

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.audio.WavIO
import com.gk.voicetwin.dsp.PitchTracker
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.ml.OpenVoiceEngine
import com.gk.voicetwin.script.AutoEmotion
import com.gk.voicetwin.script.Emotion
import com.gk.voicetwin.script.ScriptParser
import com.gk.voicetwin.script.ScriptRenderer
import com.gk.voicetwin.script.Subtitles
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ScriptPipelineTest {
    @Test fun autoEmotionsAndParser() {
        val tagged = AutoEmotion.tag("Namaste doston! Aaj ka video bahut amazing hai.\nलेकिन एक राज़ है...\n\nWhy did this happen? I am so sad.\nSubscribe zaroor karna!")
        println(tagged)
        val segs = ScriptParser.parse(tagged)
        assertEquals(6, segs.size)
        assertEquals(Emotion.EXCITED, segs[0].emotion)
        assertEquals(Emotion.SUSPENSE, segs[2].emotion)
        assertEquals(Emotion.CURIOUS, segs[3].emotion)
        assertEquals(Emotion.SAD, segs[4].emotion)
        assertTrue(segs[2].paragraphEnd)
        // round trip keeps the same segments
        assertEquals(segs.map { it.text to it.emotion }, ScriptParser.parse(ScriptParser.serialize(segs)).map { it.text to it.emotion })
        val withPause = ScriptParser.parse("[sad] One. [pause 2] Two.")
        assertEquals(Emotion.SAD.pauseAfter + 2.0, withPause[0].pauseAfter, 1e-6)
    }

    @Test fun subtitles() {
        val srt = Subtitles.srt(listOf(com.gk.voicetwin.script.TimedLine("Hello world this is a test", 1.0, 2.5)))
        assertTrue(srt.startsWith("1\n00:00:01,000 --> 00:00:02,500\nHello world this is a test"))
    }

    @Test fun fullScriptToMyVoiceOffline() {
        val fx = System.getenv("VT_FIXTURES")?.let(::File)
        val assets = File("src/main/assets/tts")
        assumeTrue(fx != null && System.getProperty("java.library.path").contains("sherpa") && File(assets, "model.int8.onnx").exists())
        val engine = OpenVoiceEngine { File(fx, "onnx/$it").takeIf(File::exists)?.path }
        val me = Resampler.resample(WavIO.read(File(fx, "voice_a.wav"))!!, 22050).samples   // "my" sample (male)
        val gMe = engine.embedding(me)
        val myF0 = PitchTracker.medianF0(me, 22050)
        println("my f0 = $myF0")

        fun tts(lang: String) = OfflineTts(null, OfflineTtsConfig(model = OfflineTtsModelConfig(
            kokoro = OfflineTtsKokoroModelConfig(
                model = File(assets, "model.int8.onnx").path, voices = File(assets, "voices.bin").path,
                tokens = File(assets, "tokens.txt").path, dataDir = File(assets, "espeak-ng-data").path,
                lexicon = if (lang == "en-us") File(assets, "lexicon-us-en.txt").path else "", lang = lang, dictDir = "", lengthScale = 1f),
            numThreads = 4, debug = false, provider = "cpu")))

        val cases = listOf(
            Triple("hi", 33, "नमस्ते दोस्तों! आज का video बहुत amazing है।\nलेकिन एक राज़ है... [pause 1]\n[sad] मुझे बहुत दुख हुआ।\n[whisper] यह बात किसी को मत बताना।"),
            Triple("en-us", 16, "Welcome back everyone! This is absolutely incredible.\nBut wait... nobody knew the truth.\nWhy did this happen?"),
        )
        // every actor in the list must produce speech, in its own language and cross-language
        for (l in listOf("en-us", "hi")) {
            val t = tts(l)
            for (b in com.gk.voicetwin.script.BaseVoices.ALL) {
                val a = t.generate(if (l == "hi") "नमस्ते दोस्तों, आज की कहानी।" else "Hello everyone, welcome back.", b.id, 1f)
                val dur = a.samples.size.toDouble() / a.sampleRate
                val peak = a.samples.maxOf { kotlin.math.abs(it) }
                assertTrue("${b.name} [$l] silent ($dur s, peak $peak)", dur > 0.8 && peak > 0.05)
            }
            println("all ${com.gk.voicetwin.script.BaseVoices.ALL.size} actors speak [$l]")
            t.release()
        }
        for ((lang, sid, text) in cases) {
            val t = tts(lang)
            val segs = ScriptParser.parse(AutoEmotion.tag(text).let { if (text.contains("[sad]")) text.replace("[pause 1]", "[pause 1]") else it })
            val t0 = System.currentTimeMillis()
            val r = ScriptRenderer.render(segs, 1.0, 1.0, myF0,
                speak = { s, sp -> val a = t.generate(s, sid, sp.toFloat()); Resampler.resample(AudioData(a.samples, a.sampleRate), 22050).samples },
                convert = { x, p -> engine.convert(x, engine.embedding(x), gMe, 0.3f, p) },
                progress = { _, _ -> })
            val ms = System.currentTimeMillis() - t0
            val sim = engine.similarity(engine.embedding(r.voice.samples), gMe)
            val simBase = engine.similarity(engine.embedding(r.base.samples), gMe)
            println("[$lang] ${segs.map { it.emotion.tag }} -> ${"%.1f".format(r.voice.durationSec)}s in ${ms}ms; match actor=$simBase% me=$sim%")
            WavIO.write(File(fx, "script_$lang.wav"), r.voice)
            File(fx, "script_$lang.srt").writeText(Subtitles.srt(r.lines))
            assertEquals(r.base.samples.size, r.voice.samples.size)
            assertEquals(segs.size, r.lines.size)
            assertTrue(sim > 80)
            t.release()
        }
    }
}

class TransliteratorTest {
    @Test fun hinglishToDevanagari() {
        val eng = setOf("video", "amazing", "end", "channel", "subscribe")
        val t = com.gk.voicetwin.script.Transliterator { it in eng }
        val out = t.text("Doston, aaj ka video bahut amazing hai, ise end tak zaroor dekhna. Hindi mein samjhate hain, chalo shuru karte hain!")
        println(out)
        java.io.File(System.getenv("VT_FIXTURES") ?: "/tmp", "translit.txt").writeText(out)
        assertTrue(out.startsWith("दोस्तों, आज का video बहुत amazing है, इसे end तक ज़रूर देखना."))
    }
}

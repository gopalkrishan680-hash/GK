package com.gk.voicetwin

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.audio.WavIO
import com.gk.voicetwin.dsp.PitchTracker
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.ml.OpenVoiceEngine
import com.gk.voicetwin.script.ScriptParser
import com.gk.voicetwin.script.ScriptRenderer
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Renders fixtures/diag_script.txt stage by stage into fixtures/diag/ for listening + ASR checks. */
class DiagTest {
    @Test fun diag() {
        val fx = System.getenv("VT_FIXTURES")?.let(::File)
        assumeTrue(fx != null && File(fx, "diag_script.txt").exists() && System.getProperty("java.library.path").contains("sherpa"))
        val out = File(fx, "diag").apply { mkdirs() }
        val assets = File("src/main/assets/tts")
        val sid = (System.getenv("VT_SID") ?: File(fx, "diag_sid.txt").takeIf { it.exists() }?.readText()?.trim() ?: "34").toInt()
        val engine = OpenVoiceEngine { File(fx, "onnx/$it").takeIf(File::exists)?.path }
        val me = Resampler.resample(WavIO.read(File(fx, "voice_a.wav"))!!, 22050).samples
        val embMode = File(fx, "diag_emb.txt").takeIf { it.exists() }?.readText()?.trim() ?: "raw"
        val meSrc = when (embMode) {
            "clean" -> com.gk.voicetwin.dsp.Cleaner.clean(AudioData(me, 22050), com.gk.voicetwin.dsp.CleanOptions()).let { Resampler.resample(it, 22050).samples }
            "noisy" -> { val r = java.util.Random(1); val n = FloatArray(me.size) { me[it] + 0.01f * r.nextGaussian().toFloat() }
                com.gk.voicetwin.dsp.Cleaner.clean(AudioData(n, 22050), com.gk.voicetwin.dsp.CleanOptions()).let { Resampler.resample(it, 22050).samples } }
            else -> me
        }
        val gMe = engine.embedding(meSrc)
        WavIO.write(File(out, "me_$embMode.wav"), AudioData(meSrc, 22050))
        val myF0 = File(fx, "diag_f0.txt").takeIf { it.exists() }?.readText()?.trim()?.toDouble() ?: PitchTracker.medianF0(me, 22050)
        val t = OfflineTts(null, OfflineTtsConfig(model = OfflineTtsModelConfig(
            kokoro = OfflineTtsKokoroModelConfig(model = File(assets, "model.int8.onnx").path, voices = File(assets, "voices.bin").path,
                tokens = File(assets, "tokens.txt").path, dataDir = File(assets, "espeak-ng-data").path, lexicon = "", lang = "hi", dictDir = "", lengthScale = 1f),
            numThreads = 4, debug = false, provider = "cpu")))
        val script = File(fx, "diag_script.txt").readText()
        val speak = { s: String, sp: Double -> val a = t.generate(if (File(fx, "diag_norm.txt").exists()) com.gk.voicetwin.script.HindiText.normalize(s) else s, sid, sp.toFloat()); Resampler.resample(AudioData(a.samples, a.sampleRate), 22050).samples }
        // raw actor, no emotions
        val raw = ScriptParser.parse(ScriptParser.stripTags(script)).flatMap { speak(it.text, 1.0).toList() + List(6000) { 0f } }.toFloatArray()
        WavIO.write(File(out, "0_raw.wav"), AudioData(raw, 22050))
        println("myF0=$myF0 actorF0=${PitchTracker.medianF0(raw, 22050)} sid=$sid")
        val variants = (System.getenv("VT_VARIANTS") ?: File(fx, "diag_variants.txt").takeIf { it.exists() }?.readText() ?: "1.0,1.6,0.3")
            .trim().lines().map { l -> l.split(",").map { it.trim().toDouble() } }
        for (v in variants) {
            val (k, ex, tau) = v; val legacy = v.size > 3 && v[3] == 1.0; val noMatch = v.size > 3 && v[3] == 2.0
            val tag = "${embMode}_k${k}_x${ex}_t${tau}" + (if (legacy) "_old" else "") + (if (noMatch) "_nomatch" else "")
            val segs = ScriptParser.parse(script, k)
            var convOut: FloatArray? = null
            val t0 = System.currentTimeMillis()
            val r = ScriptRenderer.render(segs, k, 1.0, speak,
                convert = { x, p -> engine.convert(x, engine.embedding(x), gMe, tau.toFloat(), p).also { convOut = it } },
                progress = { _, _ -> }, expressiveness = ex, shapeMelody = !legacy)
            WavIO.write(File(out, "${tag}_1_base.wav"), r.base)
            WavIO.write(File(out, "${tag}_2_conv.wav"), AudioData(convOut!!, 22050))
            WavIO.write(File(out, "${tag}_3_final.wav"), r.voice)
            println("$tag dur=${r.voice.durationSec} ms=${System.currentTimeMillis() - t0} match=${engine.similarity(engine.embedding(r.voice.samples), gMe)}")
        }
        t.release()
    }

    @Test fun psolaCheck() {
        val fx = System.getenv("VT_FIXTURES")?.let(::File)
        assumeTrue(fx != null && File(fx, "diag/0_raw.wav").exists())
        val out = File(fx, "diag")
        val x = WavIO.read(File(out, "0_raw.wav"))!!.samples
        val sr = 22050
        val t0 = System.currentTimeMillis()
        val f0 = com.gk.voicetwin.dsp.Psola.track(x, sr)
        println("track ms=${System.currentTimeMillis() - t0} voiced=${f0.count { it > 0 }.toDouble() / f0.size}")
        fun w(n: String, a: FloatArray) = WavIO.write(File(out, "p_$n.wav"), AudioData(a, sr))
        w("id", com.gk.voicetwin.dsp.Psola.modify(x, sr, f0, DoubleArray(f0.size) { 1.0 }))
        w("dn3", com.gk.voicetwin.dsp.Psola.shape(x, sr, { 1.0 }, { -3.0 }))
        w("x16", com.gk.voicetwin.dsp.Psola.shape(x, sr, { 1.6 }, { 0.0 }))
        w("wsola_dn3", com.gk.voicetwin.dsp.TimeStretch.pitchAndSpeed(x, sr, -3.0, 1.0))
    }
}

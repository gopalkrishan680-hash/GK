package com.gk.voicetwin

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.audio.WavIO
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.ml.OpenVoiceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/** Runs the real offline AI pipeline (needs VT_FIXTURES with onnx/ models and test voices). */
class EngineTest {
    @Test fun convertsTowardTargetVoice() {
        val dir = System.getenv("VT_FIXTURES")?.let(::File)
        assumeTrue(dir != null && File(dir, "onnx/ov_converter.onnx").exists() && File(dir, "voice_a.wav").exists())
        val engine = OpenVoiceEngine { File(dir, "onnx/$it").takeIf(File::exists)?.path }
        fun load(n: String) = Resampler.resample(WavIO.read(File(dir!!, n))!!, OpenVoiceEngine.SR).samples
        val a = load("voice_a.wav")   // voiceover speaker
        val b = load("voice_b.wav")   // "my" voice sample
        val gA = engine.embedding(a); val gB = engine.embedding(b)
        val t0 = System.currentTimeMillis()
        val out = engine.convert(a, gA, gB, 0.3f) { }
        val ms = System.currentTimeMillis() - t0
        assertEquals(a.size, out.size)
        val gOut = engine.embedding(out)
        val before = engine.similarity(gA, gB); val after = engine.similarity(gOut, gB)
        println("audio ${a.size / 22050}s converted in ${ms}ms; similarity to target before=$before% after=$after%")
        WavIO.write(File(dir, "kt_converted.wav"), AudioData(out, OpenVoiceEngine.SR))
        assertTrue(after > before + 20)
        assertTrue(out.any { kotlin.math.abs(it) > 0.05f })
    }
}

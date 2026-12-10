package com.gk.voicetwin

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.audio.WavIO
import com.gk.voicetwin.dsp.Cleaner
import com.gk.voicetwin.dsp.CleanOptions
import com.gk.voicetwin.dsp.Fft
import com.gk.voicetwin.dsp.NoiseReducer
import com.gk.voicetwin.dsp.OvSpectrogram
import com.gk.voicetwin.dsp.QualityAnalyzer
import com.gk.voicetwin.dsp.Resampler
import com.gk.voicetwin.dsp.TimeStretch
import com.gk.voicetwin.dsp.VoiceStyle
import com.gk.voicetwin.dsp.Watermark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class DspTest {
    private val fixtures = System.getenv("VT_FIXTURES")?.let(::File)

    /** Synthetic "speech": harmonic tone bursts with a moving pitch and pauses. */
    private fun fakeSpeech(sr: Int, sec: Double, seed: Int = 1): FloatArray {
        val r = Random(seed)
        val n = (sr * sec).toInt()
        val x = FloatArray(n)
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val f0 = 140 + 30 * sin(2 * PI * 0.7 * t)
            ph += 2 * PI * f0 / sr
            val gate = if ((t % 1.3) < 0.9) 1.0 else 0.0
            var v = 0.0
            for (h in 1..12) v += sin(h * ph) / h
            x[i] = (0.2 * gate * v + 0.002 * (r.nextDouble() - 0.5)).toFloat()
        }
        return x
    }

    private fun dominantFreq(x: FloatArray, sr: Int): Double {
        val n = 8192
        val fft = Fft(n)
        val re = DoubleArray(n) { x[it + 2000].toDouble() }; val im = DoubleArray(n)
        fft.forward(re, im)
        var best = 1
        for (k in 1 until n / 2) if (re[k] * re[k] + im[k] * im[k] > re[best] * re[best] + im[best] * im[best]) best = k
        return best.toDouble() * sr / n
    }

    @Test fun fftRoundTrip() {
        val f = Fft(256); val r = Random(3)
        val re = DoubleArray(256) { r.nextDouble() }; val orig = re.copyOf(); val im = DoubleArray(256)
        f.forward(re, im); f.inverse(re, im)
        for (i in 0 until 256) assertEquals(orig[i], re[i], 1e-9)
    }

    @Test fun pitchShiftOctaveKeepsDuration() {
        val sr = 22050
        val x = FloatArray(sr * 2) { (0.5 * sin(2 * PI * 200 * it / sr)).toFloat() }
        val y = TimeStretch.pitchAndSpeed(x, sr, 12.0, 1.0)
        assertEquals(x.size.toDouble(), y.size.toDouble(), sr * 0.02)
        assertEquals(400.0, dominantFreq(y, sr), 8.0)
        val z = TimeStretch.pitchAndSpeed(x, sr, 0.0, 1.25)
        assertEquals(x.size / 1.25, z.size.toDouble(), sr * 0.02)
        assertEquals(200.0, dominantFreq(z, sr), 6.0)
    }

    @Test fun noiseReducerLowersNoiseFloor() {
        val sr = 22050; val r = Random(5)
        val clean = fakeSpeech(sr, 6.0)
        val noisy = FloatArray(clean.size) { clean[it] + (0.03 * (r.nextDouble() - 0.5)).toFloat() }
        val out = NoiseReducer.process(noisy, sr, 0.8f)
        // measure in the pauses (t % 1.3 in 0.95..1.25)
        fun pauseRms(a: FloatArray): Double {
            var s = 0.0; var c = 0
            for (i in a.indices) { val t = i.toDouble() / sr; if (t % 1.3 in 0.95..1.25) { s += a[i] * a[i]; c++ } }
            return kotlin.math.sqrt(s / c)
        }
        val before = pauseRms(noisy); val after = pauseRms(out)
        println("noise rms before=$before after=$after")
        assertTrue(after < before * 0.3)
    }

    @Test fun cleanerAndStylesRun() {
        val sr = 44100
        val a = AudioData(fakeSpeech(sr, 8.0), sr)
        val c = Cleaner.clean(a, CleanOptions())
        assertTrue(c.samples.isNotEmpty())
        assertTrue(c.samples.all { abs(it) <= 1f })
        VoiceStyle.PRESETS.forEach { s ->
            val y = s.apply(c.samples, sr)
            assertTrue("${s.name} produced silence", y.any { abs(it) > 0.01f })
            assertTrue("${s.name} clipped", y.all { abs(it) <= 0.95f })
        }
        val q = QualityAnalyzer.analyze(c)
        println("quality=${q.score} ${q.tips}")
    }

    @Test fun watermarkDetectsAndIgnoresClean() {
        val sr = Watermark.SR
        val x = fakeSpeech(sr, 30.0, seed = 9)
        val marked = Watermark.embed(x)
        val r1 = Watermark.detect(AudioData(marked, sr))
        val r0 = Watermark.detect(AudioData(x, sr))
        println("marked=${r1.confidence} clean=${r0.confidence}")
        assertTrue(r1.found); assertFalse(r0.found)
        // resampled to 22.05 kHz, quieter and trimmed
        val down = Resampler.resample(AudioData(marked.copyOfRange(7777, marked.size).map { it * 0.5f }.toFloatArray(), sr), 22050)
        val r2 = Watermark.detect(down)
        println("resampled+trimmed=${r2.confidence}")
        assertTrue(r2.found)
    }

    @Test fun spectrogramMatchesPython() {
        assumeTrue(fixtures != null)
        val a = WavIO.read(File(fixtures, "fx_src3.wav"))!!
        val (spec, t) = OvSpectrogram.compute(a.samples)
        val bytes = File(fixtures, "fx_spec.f32").readBytes()
        val ref = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        assertEquals(ref.remaining(), spec.size)
        assertEquals(ref.remaining() / 513, t)
        var maxRel = 0.0
        for (i in spec.indices) { val d = abs(spec[i] - ref.get(i)) / (abs(ref.get(i)) + 1e-2); if (d > maxRel) maxRel = d.toDouble() }
        println("spectrogram max rel diff = $maxRel")
        assertTrue(maxRel < 1e-3)
    }

    @Test fun watermarkSurvivesMp3OnRealVoice() {
        assumeTrue(fixtures != null && File(fixtures, "test_out_en-india.wav").exists())
        val dir = fixtures!!
        val v = WavIO.read(File(dir, "test_out_en-india.wav"))!!
        val hi = Resampler.resample(v, Watermark.SR)
        val marked = Watermark.embed(hi.samples)
        val wav = File(dir, "kt_marked.wav"); WavIO.write(wav, AudioData(marked, Watermark.SR))
        val mp3 = File(dir, "kt_marked.mp3"); val back = File(dir, "kt_back.wav")
        ProcessBuilder("ffmpeg", "-v", "error", "-y", "-i", wav.path, "-b:a", "96k", mp3.path).inheritIO().start().waitFor()
        ProcessBuilder("ffmpeg", "-v", "error", "-y", "-i", mp3.path, "-ar", "48000", "-ac", "2", back.path).inheritIO().start().waitFor()
        val r = Watermark.detect(WavIO.read(back)!!)
        val r0 = Watermark.detect(hi)
        println("real voice: mp3->48k stereo score=${r.confidence}, unmarked=${r0.confidence}")
        assertTrue(r.found); assertFalse(r0.found)
    }

    @Test fun psolaKeepsDurationAndShiftsPitch() {
        val sr = 22050; val n = sr * 2; val t = 157
        val e = FloatArray(n).also { var i = 777; while (i < n) { it[i] = 1f; i += t } }
        val bq = listOf(com.gk.voicetwin.dsp.Biquad.bandPass(sr, 700.0, 5.0), com.gk.voicetwin.dsp.Biquad.bandPass(sr, 1200.0, 6.0))
        val x = FloatArray(n).also { o -> bq.forEach { b -> val c = e.copyOf(); b.processInPlace(c); for (i in o.indices) o[i] += c[i] } }
        val f0 = com.gk.voicetwin.dsp.Psola.track(x, sr)
        val med = com.gk.voicetwin.dsp.Psola.median(f0)!!
        assertEquals(sr.toDouble() / t, med, 3.0)
        val same = com.gk.voicetwin.dsp.Psola.modify(x, sr, f0, DoubleArray(f0.size) { 1.0 })
        var err = 0.0; var en = 0.0
        for (i in x.indices) { err += (same[i] - x[i]).let { it * it }; en += x[i] * x[i] }
        assertTrue("identity must reconstruct (err ${err / en})", err / en < 0.01)
        val up = com.gk.voicetwin.dsp.Psola.shape(x, sr, { 1.0 }, { 3.0 })
        assertEquals(x.size, up.size)
        val m2 = com.gk.voicetwin.dsp.Psola.median(com.gk.voicetwin.dsp.Psola.track(up, sr))!!
        assertEquals(3.0, 12 * kotlin.math.ln(m2 / med) / kotlin.math.ln(2.0), 0.4)
    }

    @Test fun cleanerKeepsMaleVoiceFundamental() {
        // a 110 Hz voice with no hum must not be notched
        val sr = 22050
        val x = FloatArray(sr * 3) { (0.3 * kotlin.math.sin(2 * Math.PI * 110 * it / sr) + 0.1 * kotlin.math.sin(2 * Math.PI * 220 * it / sr)).toFloat() * (if ((it / (sr / 2)) % 2 == 0) 1f else 0.02f) }
        assertEquals(null, com.gk.voicetwin.dsp.Cleaner.detectHum(x, sr))
        val hum = FloatArray(sr * 3) { x[it] + 0.02f * kotlin.math.sin(2 * Math.PI * 50 * it / sr).toFloat() }
        assertEquals(50.0, com.gk.voicetwin.dsp.Cleaner.detectHum(hum, sr))
    }

    @Test fun clarityAddsAir() {
        val fx = System.getenv("VT_FIXTURES")?.let(::File)
        assumeTrue(fx != null && File(fx, "voice_a.wav").exists())
        val sr = 44100
        // the AI output is 22.05 kHz: nothing above 11 kHz
        val x = Resampler.resample(Resampler.resample(WavIO.read(File(fx, "voice_a.wav"))!!, 22050), sr).samples
        fun band(a: FloatArray): Double { val c = a.copyOf(); repeat(3) { com.gk.voicetwin.dsp.Biquad.highPass(sr, 11500.0).processInPlace(c) }; return c.sumOf { (it * it).toDouble() } }
        val total = x.sumOf { (it * it).toDouble() }
        val y = x.copyOf(); com.gk.voicetwin.dsp.Clarity.process(y, sr)
        val before = band(x); val after = band(y)
        val shareDb = 10 * kotlin.math.log10(after / total)
        println("air above 11.5k: before ${10 * kotlin.math.log10(before / total)} dB, after $shareDb dB")
        assertTrue(after > before * 10)
        assertTrue("air must stay subtle", shareDb < -25 && shareDb > -55)
        assertTrue(y.all { it.isFinite() })
    }

    @Test fun hindiNormalize() {
        assertEquals("दिल्ली की सबसे खतरनाक चीज़,", com.gk.voicetwin.script.HindiText.normalize("दिल्ली की सबसे ख़तरनाक चीज़…") + ",")
        assertEquals("वो ना धुआँ है, ना धूल।", com.gk.voicetwin.script.HindiText.normalize("वो न धुआँ है, न धूल।"))
        assertEquals("नमक", com.gk.voicetwin.script.HindiText.normalize("नमक"))
    }
}

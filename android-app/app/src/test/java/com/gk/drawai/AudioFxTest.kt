package com.gk.drawai

import com.gk.drawai.audio.ArraySource
import com.gk.drawai.audio.AudioMixer
import com.gk.drawai.audio.MusicSynth
import com.gk.drawai.audio.SR
import com.gk.drawai.audio.SfxBank
import com.gk.drawai.audio.SoundEvent
import com.gk.drawai.audio.SynthSource
import com.gk.drawai.model.MusicMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
class AudioFxTest {
    private val out = File(System.getProperty("testOut") ?: System.getProperty("java.io.tmpdir"), "audio").apply { mkdirs() }

    /** 16-bit stereo WAV → float stereo interleaved. */
    fun readWav(f: File): FloatArray {
        val bytes = f.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val size = bb.getInt(pos + 4)
            if (id == "data") {
                val n = minOf(size, bytes.size - pos - 8) / 2
                return FloatArray(n) { bb.getShort(pos + 8 + it * 2) / 32768f }
            }
            pos += 8 + size
        }
        error("no data chunk")
    }

    private fun rms(a: FloatArray, from: Int, to: Int): Float {
        var s = 0.0
        for (i in from until to) s += a[i] * a[i]
        return sqrt(s / max(1, to - from)).toFloat()
    }

    @Test
    fun everyMoodMakesMusic() {
        for (m in MusicMood.entries.filter { it != MusicMood.OFF && it != MusicMood.CUSTOM }) {
            val t0 = System.currentTimeMillis()
            val s = MusicSynth(m, 1)
            var peak = 0f
            var nan = false
            for (v in s.loop) { peak = max(peak, abs(v)); if (v.isNaN()) nan = true }
            val r = rms(s.loop, 0, s.loop.size)
            println("$m: loop ${s.loopFrames / SR}s, rms $r, peak $peak, made in ${System.currentTimeMillis() - t0} ms")
            assertTrue(!nan && peak <= 0.81f && r > 0.04f)
            // loops have no click at the seam
            val a = s.loop[s.loop.size - 2]; val b = s.loop[0]
            assertTrue("$m seam ${abs(a - b)}", abs(a - b) < 0.2f)
            val f = File(out, "music_${m.name.lowercase()}.wav")
            AudioMixer.mix(f, 15_000, null, SynthSource(s), null, emptyList(), AudioMixer.Settings(0.5f, true, 0f, 0f))
        }
    }

    @Test
    fun musicDucksUnderTheVoice() {
        // voice 0-2 s, pause 2-4 s, voice 4-6 s
        val voiced = BooleanArray(600) { it < 200 || it >= 400 }
        val g = AudioMixer.musicGain(6 * SR, voiced, AudioMixer.Settings(0.5f, true, 0.6f, 0.2f), hasVoice = true)
        val talking = g[100]; val pause = g[320]
        println("music gain: talking $talking, pause $pause")
        assertTrue(pause > talking * 3)
        // already down 100 ms before the voice comes back (look-ahead)
        assertTrue(g[390] < pause * 0.6f)
        val flat = AudioMixer.musicGain(6 * SR, voiced, AudioMixer.Settings(0.5f, false, 0.6f, 0.2f), hasVoice = true)
        assertEquals(flat[100], flat[320], 0.001f)
    }

    @Test
    fun whooshStaysQuiet() {
        fun peakOf(e: SoundEvent): Float {
            val f = File(out, "fx_${e.kind}.wav")
            AudioMixer.mix(f, 2000, null, null, null, listOf(e), AudioMixer.Settings(0.5f, true, 0.6f, 0.2f))
            return readWav(f).maxOf { abs(it) }
        }
        val pop = peakOf(SoundEvent(SfxBank.Kind.POP, 200))
        val ding = peakOf(SoundEvent(SfxBank.Kind.DING, 200))
        val whoosh = peakOf(SoundEvent(SfxBank.Kind.WHOOSH, 200))
        val scribble = peakOf(SoundEvent(SfxBank.Kind.SCRIBBLE, 200, 1500))
        println("peaks: pop $pop, ding $ding, whoosh $whoosh, scribble $scribble")
        assertTrue(whoosh in 0.005f..0.06f)
        assertTrue(whoosh < pop / 3 && whoosh < ding / 2)
    }

    @Test
    fun mixKeepsTheVoiceClean() {
        // a 440 Hz "voice" with a pause; music + effects must not clip it
        val n = 6 * SR
        val v = FloatArray(n * 2) { i -> val k = i / 2; if (k < 2 * SR || k >= 4 * SR) 0.7f * kotlin.math.sin(2 * Math.PI * 440 * k / SR).toFloat() else 0f }
        val voiced = BooleanArray(600) { it < 200 || it >= 400 }
        val f = File(out, "mix_test.wav")
        AudioMixer.mix(f, 6000, ArraySource(v), SynthSource(MusicSynth(MusicMood.UPBEAT, 3)), voiced,
            listOf(SoundEvent(SfxBank.Kind.POP, 1000), SoundEvent(SfxBank.Kind.WHOOSH, 3000)), AudioMixer.Settings(0.5f, true, 0.6f, 0.2f))
        val m = readWav(f)
        assertEquals(n * 2, m.size)
        val peak = m.maxOf { abs(it) }
        val voiceRms = rms(m, 0, 2 * SR * 2)
        val pauseRms = rms(m, 2 * SR * 2 + SR, 4 * SR * 2 - SR / 2)
        println("mix peak $peak, voice part rms $voiceRms, pause (music) rms $pauseRms")
        assertTrue(peak < 1f && pauseRms > 0.02f && voiceRms > pauseRms)
    }
}

package com.gk.drawai.audio

import com.gk.drawai.model.MusicMood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

const val SR = 44100

/** Fast sine from a table (phase in cycles). */
internal object Wave {
    private const val N = 8192
    private val table = FloatArray(N + 1) { kotlin.math.sin(2 * PI * it / N).toFloat() }
    fun sin(cycles: Double): Float {
        val x = (cycles - Math.floor(cycles)) * N
        val i = x.toInt()
        val f = (x - i).toFloat()
        return table[i] + (table[i + 1] - table[i]) * f
    }
}

private fun midiHz(m: Float) = 440.0 * 2.0.pow((m - 69) / 12.0)

/**
 * Background music made by the app itself: chords, a soft pad, plucked or piano-like arpeggios, bass
 * and light drums, in a seamless loop (16 bars, two variations). Every mood has its own tempo,
 * chords and instruments. No samples, no copyright.
 */
class MusicSynth(private val mood: MusicMood, seed: Long) {
    private class Chord(val root: Int, val iv: IntArray)

    private class Style(
        val bpm: Int, val chords: List<Chord>, val pad: Float, val arp: Float, val arpPluck: Boolean,
        val arpStep: Int, // 2 = 8ths, 1 = quarters
        val bass: Float, val bassEights: Boolean, val kick: Float, val fourOnFloor: Boolean,
        val snare: Float, val hat: Float, val bell: Float,
    )

    private val maj7 = intArrayOf(0, 4, 7, 11)
    private val min7 = intArrayOf(0, 3, 7, 10)
    private val dom7 = intArrayOf(0, 4, 7, 10)
    private val maj = intArrayOf(0, 4, 7, 14)
    private val min = intArrayOf(0, 3, 7, 12)
    private val sus2 = intArrayOf(0, 2, 7, 12)

    private val style: Style = when (mood) {
        MusicMood.CALM -> Style(72, listOf(Chord(60, maj7), Chord(57, min7), Chord(53, maj7), Chord(55, sus2)),
            pad = 0.55f, arp = 0.30f, arpPluck = false, arpStep = 2, bass = 0.35f, bassEights = false,
            kick = 0f, fourOnFloor = false, snare = 0f, hat = 0f, bell = 0.10f)
        MusicMood.UPBEAT -> Style(112, listOf(Chord(60, maj), Chord(55, maj), Chord(57, min), Chord(53, maj)),
            pad = 0.25f, arp = 0.34f, arpPluck = true, arpStep = 2, bass = 0.42f, bassEights = true,
            kick = 0.42f, fourOnFloor = true, snare = 0.16f, hat = 0.07f, bell = 0f)
        MusicMood.INSPIRING -> Style(84, listOf(Chord(53, maj7), Chord(60, maj), Chord(55, maj), Chord(57, min7)),
            pad = 0.50f, arp = 0.30f, arpPluck = false, arpStep = 2, bass = 0.38f, bassEights = false,
            kick = 0.30f, fourOnFloor = false, snare = 0f, hat = 0.035f, bell = 0.12f)
        MusicMood.SUSPENSE -> Style(64, listOf(Chord(57, min), Chord(53, maj), Chord(50, min), Chord(52, maj)),
            pad = 0.55f, arp = 0.22f, arpPluck = true, arpStep = 1, bass = 0.40f, bassEights = true,
            kick = 0.22f, fourOnFloor = false, snare = 0f, hat = 0.045f, bell = 0.08f)
        else -> Style(96, listOf(Chord(62, min7), Chord(55, dom7), Chord(60, maj7), Chord(57, min7)), // CURIOUS
            pad = 0.32f, arp = 0.34f, arpPluck = true, arpStep = 2, bass = 0.36f, bassEights = false,
            kick = 0.26f, fourOnFloor = false, snare = 0.08f, hat = 0.05f, bell = 0.06f)
    }

    private val beat = 60.0 / style.bpm
    private val bars = 16
    val loopFrames: Int = (bars * 4 * beat * SR).toInt()
    /** The loop, stereo interleaved, peak about 0.8. */
    val loop = FloatArray(loopFrames * 2)
    private val rnd = Random(seed)

    init { render(); normalise() }

    private fun add(frame: Int, l: Float, r: Float) {
        val i = ((frame % loopFrames) + loopFrames) % loopFrames * 2
        loop[i] += l; loop[i + 1] += r
    }

    private fun into(range: Int, from: Int, start: Double, gain: Float, pan: Float, f: (Int, Double) -> Float) {
        val s = (start * SR).toInt()
        val gl = gain * (1 - max(0f, pan)); val gr = gain * (1 + min(0f, pan))
        for (k in from until range) { val v = f(k, k.toDouble() / SR); add(s + k, v * gl, v * gr) }
    }

    private fun fit(m: Int, lo: Int): Int { var x = m; while (x < lo) x += 12; while (x >= lo + 12) x -= 12; return x }

    private fun render() {
        val st = style
        for (bar in 0 until bars) {
            val ch = st.chords[bar % st.chords.size]
            val t0 = bar * 4 * beat
            val partB = bar >= 8
            // pad: the whole bar, soft attack and release, slightly detuned left/right
            if (st.pad > 0) for (iv in ch.iv) pad(midiHz(fit(ch.root + iv, 55).toFloat()), t0, 4 * beat, st.pad * 0.16f)
            // bass
            val bassNote = fit(ch.root, 36).toFloat()
            if (st.bassEights) for (e in 0 until 8) bass(midiHz(bassNote), t0 + e * beat / 2, beat / 2 * 0.9, st.bass * (if (e % 2 == 0) 1f else 0.7f))
            else { bass(midiHz(bassNote), t0, 2 * beat, st.bass); bass(midiHz(bassNote), t0 + 2 * beat, 2 * beat, st.bass * 0.85f) }
            // arpeggio over the chord, a different pattern in the second half
            val tones = ch.iv.map { fit(ch.root + it, 64) }.sorted() + listOf(fit(ch.root, 64) + 12)
            val pattern = if (!partB) intArrayOf(0, 1, 2, 3, 4, 3, 2, 1) else intArrayOf(0, 2, 4, 2, 1, 3, 4, 3)
            val steps = 4 * st.arpStep
            for (k in 0 until steps) {
                if (partB && rnd.nextFloat() < 0.15f) continue // a little breathing room
                val note = tones[pattern[k % pattern.size] % tones.size]
                val t = t0 + k * beat / st.arpStep
                val vel = st.arp * (if (k % st.arpStep == 0) 1f else 0.75f) * (0.9f + rnd.nextFloat() * 0.2f)
                val pan = if (k % 2 == 0) -0.25f else 0.25f
                if (st.arpPluck) pluck(midiHz(note.toFloat()), t, vel * 0.5f, pan) else piano(midiHz(note.toFloat()), t, vel * 0.32f, pan)
            }
            // bell on the first beat of some bars
            if (st.bell > 0 && (bar % 4 == 0 || (partB && bar % 2 == 0))) bell(midiHz((tones.last() + 12).toFloat()), t0, st.bell * 0.22f)
            // drums
            for (b in 0 until 4) {
                val t = t0 + b * beat
                if (st.kick > 0 && (st.fourOnFloor || b == 0 || (b == 2 && partB))) kick(t, st.kick * 0.55f)
                if (st.snare > 0 && (b == 1 || b == 3)) snare(t, st.snare * 0.5f)
                if (st.hat > 0) { hat(t + beat / 2, st.hat); if (st.bpm < 100 && partB) hat(t, st.hat * 0.5f) }
            }
        }
    }

    private fun pad(hz: Double, start: Double, dur: Double, gain: Float) {
        val n = ((dur + 0.9) * SR).toInt()
        val att = 0.5; val rel = 0.9
        into(n, 0, start, gain, 0f) { _, t ->
            val env = (min(1.0, t / att) * if (t > dur) max(0.0, 1 - (t - dur) / rel) else 1.0).toFloat()
            var v = 0f
            for (h in 1..5) v += Wave.sin(hz * h * t) / h * (if (h == 1) 1f else 0.5f)
            v += 0.5f * Wave.sin(hz * 1.004 * t)
            v * env * (0.85f + 0.15f * Wave.sin(0.3 * t))
        }
    }

    private fun piano(hz: Double, start: Double, gain: Float, pan: Float) {
        val n = (1.6 * SR).toInt()
        into(n, 0, start, gain, pan) { _, t ->
            val env = (min(1.0, t / 0.004) * exp(-t / 0.55)).toFloat()
            (Wave.sin(hz * t) + 0.35f * Wave.sin(2 * hz * t) * exp(-t / 0.25).toFloat() + 0.12f * Wave.sin(3 * hz * t)) * env
        }
    }

    /** Karplus-Strong plucked string. */
    private fun pluck(hz: Double, start: Double, gain: Float, pan: Float) {
        val n = (1.0 * SR).toInt()
        val period = max(2, (SR / hz).toInt())
        val buf = FloatArray(period) { rnd.nextFloat() * 2 - 1 }
        var idx = 0
        val s = (start * SR).toInt()
        val gl = gain * (1 - max(0f, pan)); val gr = gain * (1 + min(0f, pan))
        var prev = 0f
        for (k in 0 until n) {
            val cur = buf[idx]
            val next = buf[(idx + 1) % period]
            buf[idx] = 0.497f * (cur + next)
            idx = (idx + 1) % period
            val v = 0.6f * cur + 0.4f * prev // soften the attack a little
            prev = cur
            val env = if (k < 40) k / 40f else 1f
            add(s + k, v * env * gl, v * env * gr)
        }
    }

    private fun bass(hz: Double, start: Double, dur: Double, gain: Float) {
        val n = ((dur + 0.15) * SR).toInt()
        into(n, 0, start, gain * 0.5f, 0f) { _, t ->
            val env = (min(1.0, t / 0.01) * (if (t > dur) max(0.0, 1 - (t - dur) / 0.15) else 1.0) * (0.6 + 0.4 * exp(-t / 0.3))).toFloat()
            (Wave.sin(hz * t) + 0.25f * Wave.sin(2 * hz * t)) * env
        }
    }

    private fun bell(hz: Double, start: Double, gain: Float) {
        val n = (2.5 * SR).toInt()
        into(n, 0, start, gain, 0.15f) { _, t ->
            val e = min(1.0, t / 0.003)
            ((Wave.sin(hz * t) * exp(-t / 0.9) + 0.4 * Wave.sin(hz * 2.76 * t) * exp(-t / 0.4) + 0.2 * Wave.sin(hz * 5.4 * t) * exp(-t / 0.2)) * e).toFloat()
        }
    }

    private fun kick(start: Double, gain: Float) {
        val n = (0.35 * SR).toInt()
        var phase = 0.0
        into(n, 0, start, gain, 0f) { _, t ->
            val f = 45 + 75 * exp(-t / 0.04)
            phase += f / SR
            (Wave.sin(phase) * exp(-t / 0.12)).toFloat()
        }
    }

    private fun snare(start: Double, gain: Float) {
        val n = (0.2 * SR).toInt()
        var lp = 0f
        into(n, 0, start, gain, 0f) { _, t ->
            val noise = rnd.nextFloat() * 2 - 1
            lp += 0.5f * (noise - lp)
            ((noise - lp) * 0.8f * exp(-t / 0.07) + 0.4 * Wave.sin(190 * t) * exp(-t / 0.05)).toFloat()
        }
    }

    private fun hat(start: Double, gain: Float) {
        val n = (0.06 * SR).toInt()
        var last = 0f
        into(n, 0, start, gain, 0.3f) { _, t ->
            val noise = rnd.nextFloat() * 2 - 1
            val hp = noise - last; last = noise
            (hp * exp(-t / 0.018)).toFloat()
        }
    }

    private fun normalise() {
        var peak = 0f
        for (v in loop) peak = max(peak, abs(v))
        if (peak <= 0f) return
        val g = 0.8f / peak
        for (i in loop.indices) loop[i] *= g
    }
}

/** Short sound effects, made once. Mono. */
object SfxBank {
    enum class Kind { POP, DING, WHOOSH, SCRIBBLE, IMPACT }

    private fun gen(seconds: Double, f: (Int, Double, Random) -> Float): FloatArray {
        val r = Random(11)
        return FloatArray((seconds * SR).toInt()) { f(it, it.toDouble() / SR, r) }
    }

    val pop: FloatArray by lazy {
        var phase = 0.0
        gen(0.16) { _, t, r ->
            val f = 330 + 600 * exp(-t / 0.025)
            phase += f / SR
            val click = if (t < 0.003) (r.nextFloat() * 2 - 1) * 0.3f else 0f
            (Wave.sin(phase) * exp(-t / 0.045)).toFloat() + click
        }
    }

    val ding: FloatArray by lazy {
        gen(1.2) { _, t, _ ->
            val a = min(1.0, t / 0.002)
            ((Wave.sin(1568 * t) * exp(-t / 0.4) + 0.35 * Wave.sin(2349 * t) * exp(-t / 0.25) + 0.15 * Wave.sin(3136 * t) * exp(-t / 0.12)) * a).toFloat()
        }
    }

    /** A soft air swish (low, not sharp): noise through a moving low-pass filter. */
    val whoosh: FloatArray by lazy {
        var lp1 = 0f; var lp2 = 0f
        val len = 0.55
        gen(len) { _, t, r ->
            val x = t / len
            val env = sin(PI * x).pow(2.0).toFloat()
            val cut = (0.02 + 0.10 * sin(PI * x)).toFloat() // cutoff rises then falls
            val n = r.nextFloat() * 2 - 1
            lp1 += cut * (n - lp1); lp2 += cut * (lp1 - lp2)
            lp2 * env * 3f
        }
    }

    /** Marker on paper: short strokes of filtered noise. Loops (4 s). */
    val scribble: FloatArray by lazy {
        val r = Random(5)
        val out = FloatArray(4 * SR)
        var hpPrev = 0f; var lp = 0f
        var k = 0
        while (k < out.size) {
            val stroke = ((0.08 + r.nextDouble() * 0.18) * SR).toInt()
            val gap = ((0.02 + r.nextDouble() * 0.07) * SR).toInt()
            val level = 0.6f + r.nextFloat() * 0.4f
            for (j in 0 until stroke) {
                if (k + j >= out.size) break
                val n = r.nextFloat() * 2 - 1
                val hp = n - hpPrev * 0.92f; hpPrev = n
                lp += 0.45f * (hp - lp)
                val env = sin(PI * j / stroke).toFloat().let { it * it }
                val grain = 0.75f + 0.25f * Wave.sin(j / 35.0)
                out[k + j] = lp * env * level * grain
            }
            k += stroke + gap
        }
        out
    }

    /** Soft low "boom" for the title of the hook. */
    val impact: FloatArray by lazy {
        var phase = 0.0
        var lp = 0f
        gen(0.9) { _, t, r ->
            val f = 42 + 50 * exp(-t / 0.08)
            phase += f / SR
            val n = r.nextFloat() * 2 - 1
            lp += 0.03f * (n - lp)
            (Wave.sin(phase) * exp(-t / 0.3) + lp * 2.5 * exp(-t / 0.15)).toFloat()
        }
    }

    fun of(k: Kind) = when (k) {
        Kind.POP -> pop; Kind.DING -> ding; Kind.WHOOSH -> whoosh; Kind.SCRIBBLE -> scribble; Kind.IMPACT -> impact
    }
}

/** One sound effect at a moment of the video. [durMs] only for scribbles. */
data class SoundEvent(val kind: SfxBank.Kind, val atMs: Long, val durMs: Long = 0, val gain: Float = 1f, val pan: Float = 0f)

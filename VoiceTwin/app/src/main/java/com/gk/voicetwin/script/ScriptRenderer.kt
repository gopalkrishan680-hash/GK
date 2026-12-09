package com.gk.voicetwin.script

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.dsp.Biquad
import com.gk.voicetwin.dsp.Dynamics
import com.gk.voicetwin.dsp.PitchTracker
import com.gk.voicetwin.dsp.TimeStretch
import com.gk.voicetwin.dsp.Vad
import com.gk.voicetwin.dsp.Whisperizer

class ScriptRender(
    val base: AudioData,        // the acted base voice (after pitch matching), 22.05 kHz
    val voice: AudioData,       // converted to your voice + emotions, 22.05 kHz
    val lines: List<TimedLine>, // sentence timings on that timeline
)

/**
 * Script → acted speech (TTS, per-sentence emotion speed + pauses) → pitch matched to you →
 * converted to your voice → emotion colouring (pitch, tone, energy, volume, whisper) per sentence.
 */
object ScriptRenderer {
    const val SR = 22050

    fun render(
        segments: List<Segment>,
        intensity: Double,
        speed: Double,
        userF0: Double?,
        speak: (text: String, speed: Double) -> FloatArray,   // must return 22.05 kHz audio
        convert: (FloatArray, (Float) -> Unit) -> FloatArray,
        progress: (String, Float) -> Unit,
    ): ScriptRender {
        require(segments.isNotEmpty()) { "The script is empty" }
        val parts = ArrayList<FloatArray>()
        val spans = ArrayList<IntArray>()
        var pos = (0.25 * SR).toInt()
        parts.add(FloatArray(pos))
        segments.forEachIndexed { i, s ->
            progress("Acting line ${i + 1} of ${segments.size}...", 0.45f * i / segments.size)
            var a = speak(s.text, (s.emotion.speedAt(intensity) * speed).coerceIn(0.5, 2.0))
            a = Vad.trim(a, SR, keepMs = 60)
            parts.add(a); spans.add(intArrayOf(pos, pos + a.size)); pos += a.size
            val gap = FloatArray((s.pauseAfter / speed * SR).toInt().coerceAtLeast(SR / 20))
            parts.add(gap); pos += gap.size
        }
        var base = FloatArray(pos)
        var o = 0
        for (p in parts) { p.copyInto(base, o); o += p.size }

        // Match the actor's pitch to yours so the converted voice sounds like you, not like the actor.
        progress("Matching pitch to your voice...", 0.46f)
        val ttsF0 = PitchTracker.medianF0(base, SR)
        if (userF0 != null && ttsF0 != null) {
            val st = PitchTracker.semitones(ttsF0, userF0).coerceIn(-8.0, 8.0)
            if (kotlin.math.abs(st) > 0.3) base = fitLength(TimeStretch.pitchAndSpeed(base, SR, st, 1.0), base.size)
        }
        Dynamics.normalize(base, SR, -18.0, -1.0)

        val converted = fitLength(convert(base) { progress("Converting to your voice (offline AI)...", 0.5f + 0.4f * it) }, base.size)

        progress("Adding emotions...", 0.92f)
        val out = converted.copyOf()
        val fade = SR / 100  // 10 ms
        segments.forEachIndexed { i, s ->
            val e = s.emotion
            if (e == Emotion.NEUTRAL && intensity > 0) return@forEachIndexed
            val st = maxOf(0, spans[i][0] - fade); val en = minOf(out.size, spans[i][1] + fade)
            var piece = converted.copyOfRange(st, en)
            val k = intensity
            if (e.pitch != 0.0) piece = fitLength(TimeStretch.pitchAndSpeed(piece, SR, e.pitch * k, 1.0), en - st)
            if (e.whisper && k > 0.3) piece = Whisperizer.process(piece, SR)
            if (e.bassDb != 0.0) Biquad.lowShelf(SR, 220.0, e.bassDb * k).processInPlace(piece)
            if (e.presenceDb != 0.0) Biquad.peaking(SR, 3000.0, 0.9, e.presenceDb * k).processInPlace(piece)
            if (e.trebleDb != 0.0) Biquad.highShelf(SR, 6500.0, e.trebleDb * k).processInPlace(piece)
            Dynamics.compress(piece, SR, (e.punch * k).coerceIn(0.0, 1.0))
            Dynamics.gain(piece, e.volumeDb * k)
            for (j in piece.indices) {
                val w = when {
                    j < fade -> j.toFloat() / fade
                    j >= piece.size - fade -> (piece.size - j).toFloat() / fade
                    else -> 1f
                }
                out[st + j] = converted[st + j] * (1 - w) + piece[j] * w
            }
        }
        Dynamics.limit(out, SR, -1.0)
        val lines = segments.mapIndexed { i, s -> TimedLine(s.text, spans[i][0].toDouble() / SR, spans[i][1].toDouble() / SR) }
        return ScriptRender(AudioData(base, SR), AudioData(out, SR), lines)
    }

    fun fitLength(x: FloatArray, n: Int): FloatArray = if (x.size == n) x else x.copyOf(n)
}

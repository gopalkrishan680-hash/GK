package com.gk.voicetwin.script

import com.gk.voicetwin.audio.AudioData
import com.gk.voicetwin.dsp.Biquad
import com.gk.voicetwin.dsp.Dynamics
import com.gk.voicetwin.dsp.Psola
import com.gk.voicetwin.dsp.Vad
import com.gk.voicetwin.dsp.Whisperizer

class ScriptRender(
    val base: AudioData,        // the acted base voice (after pitch matching), 22.05 kHz
    val voice: AudioData,       // converted to your voice + emotions, 22.05 kHz
    val lines: List<TimedLine>, // sentence timings on that timeline
)

/**
 * Script → acted speech (TTS, per-sentence emotion speed + pauses) → converted to your voice (the AI sets your pitch)
 * → melody widened + emotion pitch (formant-safe PSOLA) → emotion colouring (tone, energy, volume, whisper).
 */
object ScriptRenderer {
    const val SR = 22050
    const val DEFAULT_EXPRESSIVENESS = 1.25

    fun render(
        segments: List<Segment>,
        intensity: Double,
        speed: Double,
        speak: (text: String, speed: Double) -> FloatArray,   // must return 22.05 kHz audio
        convert: (FloatArray, (Float) -> Unit) -> FloatArray,
        progress: (String, Float) -> Unit,
        pitchOffset: Double = 0.0,      // semitones on top of "match my pitch" (voice higher/lower)
        expressiveness: Double = DEFAULT_EXPRESSIVENESS, // melody width before conversion (the AI flattens it ~40 %)
        shapeMelody: Boolean = true,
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

        // No pitch matching before conversion: the AI sets the pitch to yours anyway, and shifting the actor first
        // (v1.2) darkened the voice ("thick") and flattened its melody. The acted voice goes in untouched.
        Dynamics.normalize(base, SR, -18.0, -1.0)
        val k = intensity

        val converted = fitLength(convert(base) { progress("Converting to your voice (offline AI)...", 0.5f + 0.4f * it) }, base.size)

        // Melody & pitch on your converted voice with formant-preserving PSOLA (no chipmunk / giant effect):
        // the AI flattens intonation, so it is widened back, more for lively emotions, less for calm ones.
        progress("Adding melody & emotions...", 0.91f)
        val segAt = IntArray(converted.size) { -1 }
        spans.forEachIndexed { i, sp -> for (j in sp[0] until minOf(sp[1], segAt.size)) segAt[j] = i }
        fun segOf(pos: Int) = segAt.getOrNull(pos)?.takeIf { it >= 0 }?.let { segments[it] }
        val shaped = if (!shapeMelody) converted else Psola.shape(converted, SR,
            expandAt = { pos -> expressiveness * (segOf(pos)?.emotion?.melodyAt(k) ?: 1.0) },
            semitonesAt = { pos -> pitchOffset + (segOf(pos)?.emotion?.pitch?.times(k) ?: 0.0) },
        )
        val out = shaped.copyOf()
        val fade = SR / 100  // 10 ms
        segments.forEachIndexed { i, s ->
            val e = s.emotion
            if (e == Emotion.NEUTRAL || k <= 0) return@forEachIndexed
            val st = maxOf(0, spans[i][0] - fade); val en = minOf(out.size, spans[i][1] + fade)
            var piece = converted.copyOfRange(st, en)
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
                out[st + j] = shaped[st + j] * (1 - w) + piece[j] * w
            }
        }
        Dynamics.limit(out, SR, -1.0)
        val lines = segments.mapIndexed { i, s -> TimedLine(s.text, spans[i][0].toDouble() / SR, spans[i][1].toDouble() / SR) }
        return ScriptRender(AudioData(base, SR), AudioData(out, SR), lines)
    }

    fun fitLength(x: FloatArray, n: Int): FloatArray = if (x.size == n) x else x.copyOf(n)
}

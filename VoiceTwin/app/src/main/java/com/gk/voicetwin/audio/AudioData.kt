package com.gk.voicetwin.audio

/** Mono PCM audio in the range [-1, 1]. */
class AudioData(val samples: FloatArray, val sampleRate: Int) {
    val durationSec: Double get() = samples.size.toDouble() / sampleRate
    val isEmpty: Boolean get() = samples.isEmpty()

    fun copy(): AudioData = AudioData(samples.copyOf(), sampleRate)

    /** Peaks for drawing a waveform: [buckets] values in 0..1. */
    fun peaks(buckets: Int = 160): FloatArray {
        val out = FloatArray(buckets)
        if (samples.isEmpty()) return out
        val per = samples.size.toDouble() / buckets
        for (b in 0 until buckets) {
            val s = (b * per).toInt()
            val e = minOf(samples.size, ((b + 1) * per).toInt().coerceAtLeast(s + 1))
            var m = 0f
            for (i in s until e) { val v = kotlin.math.abs(samples[i]); if (v > m) m = v }
            out[b] = m.coerceIn(0f, 1f)
        }
        return out
    }
}

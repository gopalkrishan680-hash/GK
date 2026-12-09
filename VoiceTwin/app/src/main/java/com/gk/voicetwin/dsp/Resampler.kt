package com.gk.voicetwin.dsp

import com.gk.voicetwin.audio.AudioData

object Resampler {
    /** Converts to [dstRate] with anti-alias low-pass + linear interpolation (good enough for speech). */
    fun resample(a: AudioData, dstRate: Int): AudioData {
        if (a.sampleRate == dstRate || a.isEmpty) return a
        val src = a.samples.copyOf()
        val cutoff = 0.45 * minOf(a.sampleRate, dstRate)
        if (dstRate < a.sampleRate) {
            // 4th-order Butterworth before decimation
            Biquad.lowPass(a.sampleRate, cutoff, 0.5412).processInPlace(src)
            Biquad.lowPass(a.sampleRate, cutoff, 1.3066).processInPlace(src)
        }
        val out = byFactor(src, a.sampleRate.toDouble() / dstRate)
        if (dstRate > a.sampleRate) {
            Biquad.lowPass(dstRate, cutoff, 0.5412).processInPlace(out)
            Biquad.lowPass(dstRate, cutoff, 1.3066).processInPlace(out)
        }
        return AudioData(out, dstRate)
    }

    /** Reads the input with step [step]; output length = len / step. */
    fun byFactor(x: FloatArray, step: Double): FloatArray {
        val n = (x.size / step).toInt()
        val out = FloatArray(n)
        for (i in 0 until n) {
            val p = i * step
            val j = p.toInt()
            val f = (p - j).toFloat()
            val a = x[minOf(j, x.size - 1)]
            val b = x[minOf(j + 1, x.size - 1)]
            out[i] = a + (b - a) * f
        }
        return out
    }
}

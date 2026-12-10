package com.gk.voicetwin.dsp

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Spectral-gating noise reduction. Learns the noise spectrum from the quietest frames of the
 * recording itself (fan, AC, room hiss), then attenuates each frequency bin that is close to it.
 */
object NoiseReducer {
    fun process(x: FloatArray, sr: Int, strength: Float, progress: (Float) -> Unit = {}): FloatArray {
        if (strength <= 0.01f || x.size < 4096) return x.copyOf()
        val n = if (sr <= 24000) 1024 else 2048
        val hop = n / 4
        val bins = n / 2 + 1
        val fft = Fft(n)
        val win = hannPeriodic(n)
        val frames = (x.size - n) / hop + 1
        val pad = FloatArray(frames * hop + n).also { x.copyInto(it) }

        // Pass 1: magnitude spectra + frame energy
        val mags = Array(frames) { FloatArray(bins) }
        val energy = DoubleArray(frames)
        val re = DoubleArray(n); val im = DoubleArray(n)
        for (f in 0 until frames) {
            val o = f * hop
            for (i in 0 until n) { re[i] = pad[o + i] * win[i]; im[i] = 0.0 }
            fft.forward(re, im)
            var e = 0.0
            for (k in 0 until bins) { val m = hypot(re[k], im[k]); mags[f][k] = m.toFloat(); e += m * m }
            energy[f] = e
            if (f % 200 == 0) progress(0.4f * f / frames)
        }
        // Noise profile = mean spectrum of the quietest 10% of frames
        val order = energy.indices.sortedBy { energy[it] }
        val count = max(5, frames / 10).coerceAtMost(frames)
        val noise = FloatArray(bins)
        for (idx in 0 until count) { val m = mags[order[idx]]; for (k in 0 until bins) noise[k] += m[k] / count }

        // Gentle by default: over-subtraction tears holes in the voice's harmonics and makes it sound hoarse/robotic.
        // If the room is already quiet (speech >> noise), back off further.
        val speechE = energy.sorted()[frames * 9 / 10].coerceAtLeast(1e-12)
        val noiseE = order.take(count).sumOf { energy[it] } / count
        val snrDb = 10 * kotlin.math.log10(speechE / (noiseE + 1e-12))
        val s = if (snrDb > 45) strength * 0.4f else if (snrDb > 30) strength * 0.7f else strength
        val over = 1.0f + 1.0f * s
        val floor = 0.12f + (1f - s) * 0.25f
        val out = FloatArray(pad.size); val wsum = FloatArray(pad.size)
        var prev = FloatArray(bins) { 1f }
        val g = FloatArray(bins)
        for (f in 0 until frames) {
            val o = f * hop
            for (i in 0 until n) { re[i] = pad[o + i] * win[i]; im[i] = 0.0 }
            fft.forward(re, im)
            val m = mags[f]
            for (k in 0 until bins) {
                val gk = 1f - over * noise[k] / (m[k] + 1e-9f)
                g[k] = max(floor, gk)
            }
            // smooth across frequency and time to avoid "musical noise"
            val gs = FloatArray(bins)
            for (k in 0 until bins) {
                val a = g[max(0, k - 1)]; val b = g[k]; val c = g[minOf(bins - 1, k + 1)]
                gs[k] = 0.6f * ((a + 2 * b + c) / 4f) + 0.4f * prev[k]
                gs[k] = max(gs[k], floor)
            }
            prev = gs
            for (k in 0 until bins) {
                re[k] *= gs[k]; im[k] *= gs[k]
                if (k in 1 until n / 2) { re[n - k] = re[k]; im[n - k] = -im[k] }
            }
            fft.inverse(re, im)
            for (i in 0 until n) { out[o + i] += (re[i] * win[i]).toFloat(); wsum[o + i] += (win[i] * win[i]).toFloat() }
            if (f % 200 == 0) progress(0.4f + 0.6f * f / frames)
        }
        val res = FloatArray(x.size)
        for (i in res.indices) res[i] = if (wsum[i] > 1e-3f) out[i] / wsum[i] else x[i] * floor
        progress(1f)
        return res
    }

    fun rms(x: FloatArray): Double = if (x.isEmpty()) 0.0 else sqrt(x.sumOf { (it * it).toDouble() } / x.size)
}

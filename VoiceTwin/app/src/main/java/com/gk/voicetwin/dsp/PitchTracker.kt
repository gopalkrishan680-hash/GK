package com.gk.voicetwin.dsp

import kotlin.math.ln
import kotlin.math.sqrt

/** Median speaking pitch (F0) using normalized autocorrelation on voiced frames. */
object PitchTracker {
    fun medianF0(x: FloatArray, sr: Int): Double? {
        val n = (sr * 0.04).toInt()
        val hop = n / 2
        val lo = sr / 400; val hi = sr / 65
        val f0s = ArrayList<Double>()
        var i = 0
        val maxFrames = 1500
        val step = maxOf(hop, (x.size - n) / maxFrames)
        while (i + n + hi < x.size) {
            var e = 0.0
            for (j in 0 until n) e += x[i + j] * x[i + j]
            val rms = sqrt(e / n)
            if (rms > 0.01) {
                var bestLag = -1; var best = 0.0
                for (lag in lo..hi) {
                    var c = 0.0; var e2 = 0.0
                    for (j in 0 until n) { c += x[i + j] * x[i + j + lag]; e2 += x[i + j + lag] * x[i + j + lag] }
                    val r = c / (sqrt(e * e2) + 1e-12)
                    if (r > best) { best = r; bestLag = lag }
                }
                if (best > 0.6 && bestLag > 0) f0s.add(sr.toDouble() / bestLag)
            }
            i += step
        }
        if (f0s.size < 10) return null
        f0s.sort()
        return f0s[f0s.size / 2]
    }

    fun semitones(from: Double, to: Double) = 12 * ln(to / from) / ln(2.0)
}

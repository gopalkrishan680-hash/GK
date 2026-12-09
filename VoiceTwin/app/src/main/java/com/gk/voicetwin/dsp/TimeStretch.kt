package com.gk.voicetwin.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow

/** WSOLA time-stretching and pitch shifting for speech. */
object TimeStretch {
    /** Changes speed without changing pitch. rate > 1 = faster/shorter. */
    fun stretch(x: FloatArray, sr: Int, rate: Double): FloatArray {
        if (abs(rate - 1.0) < 1e-3 || x.size < sr / 10) return x.copyOf()
        val n = ((sr * 0.04).toInt() / 2) * 2
        val hs = n / 2
        val tol = n / 4
        val win = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }
        val outLen = (x.size / rate).toInt()
        val out = FloatArray(outLen + n)
        val wsum = FloatArray(outLen + n)
        var prev = 0
        var k = 0
        while (true) {
            val outPos = k * hs
            if (outPos >= outLen) break
            val pos: Int
            if (k == 0) pos = 0 else {
                val nominal = (outPos * rate).toInt()
                val natural = prev + hs
                val lo = max(0, nominal - tol)
                val hi = minOf(x.size - 1, nominal + tol)
                pos = if (hi <= lo) lo.coerceAtMost(x.size - 1) else {
                    var best = lo; var bestC = -Double.MAX_VALUE
                    var p = lo
                    while (p <= hi) {
                        val c = corr(x, p, natural, n)
                        if (c > bestC) { bestC = c; best = p }
                        p += 2
                    }
                    for (q in max(lo, best - 1)..minOf(hi, best + 1)) {
                        val c = corr(x, q, natural, n)
                        if (c > bestC) { bestC = c; best = q }
                    }
                    best
                }
            }
            for (j in 0 until n) {
                val src = pos + j
                if (src >= x.size) break
                out[outPos + j] += x[src] * win[j]
                wsum[outPos + j] += win[j]
            }
            prev = pos
            k++
        }
        val res = FloatArray(outLen)
        for (i in 0 until outLen) res[i] = if (wsum[i] > 1e-3f) out[i] / wsum[i] else 0f
        return res
    }

    private fun corr(x: FloatArray, a: Int, b: Int, n: Int): Double {
        var s = 0.0
        var j = 0
        val lim = minOf(n, x.size - a, x.size - b)
        while (j < lim) { s += x[a + j] * x[b + j]; j += 8 }
        return s
    }

    /** Pitch shift by [semitones] and speed change by [speed] in one pass (duration = len / speed). */
    fun pitchAndSpeed(x: FloatArray, sr: Int, semitones: Double, speed: Double): FloatArray {
        if (abs(semitones) < 0.01 && abs(speed - 1) < 1e-3) return x.copyOf()
        val f = 2.0.pow(semitones / 12.0)
        val stretched = stretch(x, sr, speed / f)
        return if (abs(f - 1) < 1e-4) stretched else Resampler.byFactor(stretched, f)
    }
}

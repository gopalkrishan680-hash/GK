package com.gk.voicetwin.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.random.Random

/** Turns voiced speech into a whisper: keeps the mouth shape (LPC envelope), replaces the voice buzz with breath noise. */
object Whisperizer {
    fun process(x: FloatArray, sr: Int): FloatArray {
        val n = (sr * 0.025).toInt(); val hop = n / 2; val order = 18
        val win = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }
        val out = FloatArray(x.size + n); val wsum = FloatArray(x.size + n)
        val rnd = Random(7)
        val frame = DoubleArray(n)
        var i = 0
        while (i + n <= x.size) {
            var e = 0.0
            for (j in 0 until n) { frame[j] = x[i + j] * win[j].toDouble(); e += frame[j] * frame[j] }
            if (e > 1e-8) {
                val r = DoubleArray(order + 1) { k -> var s = 0.0; for (j in k until n) s += frame[j] * frame[j - k]; s }
                r[0] *= 1.0001
                val a = levinson(r, order)
                // residual energy
                var res = 0.0
                for (j in order until n) { var p = frame[j]; for (k in 1..order) p += a[k] * frame[j - k]; res += p * p }
                val g = sqrt(res / (n - order))
                val y = DoubleArray(n)
                for (j in 0 until n) {
                    var v = g * (rnd.nextDouble() * 2 - 1) * 1.7
                    for (k in 1..order) if (j - k >= 0) v -= a[k] * y[j - k]
                    y[j] = v
                }
                for (j in 0 until n) { out[i + j] += (y[j] * win[j]).toFloat(); wsum[i + j] += win[j] * win[j] }
            }
            i += hop
        }
        val res = FloatArray(x.size) { if (wsum[it] > 1e-3f) out[it] / wsum[it] else 0f }
        Biquad.highPass(sr, 300.0).processInPlace(res)
        val target = Vad.rmsDb(x); val got = Vad.rmsDb(res)
        Dynamics.gain(res, (target - got).coerceIn(-20.0, 20.0))
        return res
    }

    private fun levinson(r: DoubleArray, p: Int): DoubleArray {
        val a = DoubleArray(p + 1); a[0] = 1.0
        var err = r[0]
        for (i in 1..p) {
            var acc = r[i]
            for (j in 1 until i) acc += a[j] * r[i - j]
            val k = -acc / err
            val tmp = a.copyOf()
            for (j in 1 until i) a[j] = tmp[j] + k * tmp[i - j]
            a[i] = k
            err *= (1 - k * k)
            if (err <= 0) break
        }
        return a
    }
}

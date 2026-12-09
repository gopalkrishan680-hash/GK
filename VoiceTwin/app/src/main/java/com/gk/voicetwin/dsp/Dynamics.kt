package com.gk.voicetwin.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

object Dynamics {
    fun dbToLin(db: Double) = 10.0.pow(db / 20)
    fun linToDb(v: Double) = 20 * log10(max(v, 1e-9))

    fun gain(x: FloatArray, db: Double) {
        if (db == 0.0) return
        val g = dbToLin(db).toFloat()
        for (i in x.indices) x[i] *= g
    }

    fun removeDc(x: FloatArray) {
        if (x.isEmpty()) return
        val m = x.average().toFloat()
        for (i in x.indices) x[i] -= m
    }

    fun peak(x: FloatArray): Double { var m = 0f; for (v in x) { val a = abs(v); if (a > m) m = a }; return m.toDouble() }

    /** RMS over the loud (speech) part only, so long pauses do not skew loudness. */
    fun speechRms(x: FloatArray, sr: Int): Double {
        val f = sr / 50
        val rms = ArrayList<Double>()
        var i = 0
        while (i + f <= x.size) {
            var s = 0.0
            for (j in i until i + f) s += x[j] * x[j]
            rms.add(sqrt(s / f)); i += f
        }
        if (rms.isEmpty()) return 0.0
        val sorted = rms.sorted()
        val gate = sorted[(sorted.size * 0.9).toInt().coerceAtMost(sorted.size - 1)] * 0.1
        val loud = rms.filter { it > gate }
        return if (loud.isEmpty()) 0.0 else sqrt(loud.sumOf { it * it } / loud.size)
    }

    /** Normalizes speech loudness to [targetDb] dBFS RMS, then limits peaks to [ceilingDb]. */
    fun normalize(x: FloatArray, sr: Int, targetDb: Double = -18.0, ceilingDb: Double = -1.0) {
        val r = speechRms(x, sr)
        if (r < 1e-6) return
        gain(x, (targetDb - linToDb(r)).coerceIn(-30.0, 30.0))
        limit(x, sr, ceilingDb)
    }

    /** Feed-forward compressor. [amount] 0..1 maps to ratio 1..6 and threshold 0..-30 dB. */
    fun compress(x: FloatArray, sr: Int, amount: Double) {
        if (amount <= 0.01) return
        val thr = -12.0 - 18.0 * amount
        val ratio = 1.0 + 5.0 * amount
        val att = exp(-1.0 / (0.005 * sr)); val rel = exp(-1.0 / (0.12 * sr))
        var env = 0.0
        for (i in x.indices) {
            val a = abs(x[i]).toDouble()
            env = if (a > env) att * env + (1 - att) * a else rel * env + (1 - rel) * a
            val lvl = linToDb(env)
            if (lvl > thr) {
                val gr = (lvl - thr) * (1 - 1 / ratio)
                x[i] = (x[i] * dbToLin(-gr)).toFloat()
            }
        }
        gain(x, (18.0 * amount) * (1 - 1 / ratio) * 0.5)  // partial make-up gain
    }

    /** Smooth peak limiter with 2 ms look-ahead. */
    fun limit(x: FloatArray, sr: Int, ceilingDb: Double = -1.0) {
        val ceil = dbToLin(ceilingDb)
        val la = (0.002 * sr).toInt().coerceAtLeast(1)
        val rel = exp(-1.0 / (0.06 * sr))
        val need = DoubleArray(x.size)
        for (i in x.indices) { val a = abs(x[i]); need[i] = if (a > ceil) ceil / a else 1.0 }
        // look-ahead minimum, then release smoothing
        var g = 1.0
        val out = FloatArray(x.size)
        val dq = ArrayDeque<Int>()
        for (i in 0 until x.size + la) {
            if (i < x.size) {
                while (dq.isNotEmpty() && need[dq.last()] >= need[i]) dq.removeLast()
                dq.addLast(i)
            }
            val o = i - la
            if (o < 0) continue
            while (dq.isNotEmpty() && dq.first() < o) dq.removeFirst()
            val target = if (dq.isEmpty()) 1.0 else need[dq.first()]
            g = if (target < g) target else rel * g + (1 - rel) * target
            out[o] = (x[o] * g).toFloat()
        }
        for (i in x.indices) x[i] = out[i].coerceIn(-ceil.toFloat(), ceil.toFloat())
    }

    /** Short linear fades to avoid clicks at the edges. */
    fun fadeEdges(x: FloatArray, sr: Int, ms: Double = 8.0) {
        val n = minOf((sr * ms / 1000).toInt(), x.size / 2)
        for (i in 0 until n) { val g = i.toFloat() / n; x[i] *= g; x[x.size - 1 - i] *= g }
    }
}

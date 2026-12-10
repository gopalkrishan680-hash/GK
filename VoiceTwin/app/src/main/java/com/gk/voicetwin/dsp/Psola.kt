package com.gk.voicetwin.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pitch contour tracking + TD-PSOLA pitch modification for speech.
 * Keeps duration and formants (no "chipmunk"/"giant" effect) and supports a pitch change that varies over time,
 * e.g. widening the intonation of a sentence so the voice sounds less flat.
 */
object Psola {
    const val HOP_SEC = 0.005

    /** F0 per 5 ms frame (0 = unvoiced), YIN-style, median smoothed. */
    fun track(x: FloatArray, sr: Int, fmin: Double = 60.0, fmax: Double = 400.0): DoubleArray {
        val hop = (sr * HOP_SEC).roundToInt()
        val w = (sr * 0.03).roundToInt()
        val tMin = (sr / fmax).toInt(); val tMax = min((sr / fmin).toInt(), w)
        val nFrames = max(0, x.size / hop)
        val f0 = DoubleArray(nFrames)
        val d = DoubleArray(tMax + 2)
        for (f in 0 until nFrames) {
            val s = f * hop - w / 2
            if (s < 0 || s + w + tMax >= x.size) continue
            var e = 0.0
            for (j in 0 until w) e += x[s + j] * x[s + j]
            if (e / w < 1e-5) continue
            var cum = 0.0
            var best = -1
            for (t in 1..tMax) {
                var acc = 0.0
                var j = 0
                while (j < w) { val df = x[s + j] - x[s + j + t]; acc += df * df; j += 2 }
                cum += acc
                d[t] = if (cum > 0) acc * t / cum else 1.0
            }
            var t = tMin
            while (t <= tMax) {
                if (d[t] < 0.25) {
                    while (t + 1 <= tMax && d[t + 1] < d[t]) t++
                    best = t; break
                }
                t++
            }
            if (best > 0) {
                // parabolic refinement
                val a = d[best - 1]; val b = d[best]; val c = if (best + 1 <= tMax) d[best + 1] else b
                val den = a - 2 * b + c
                val off = if (abs(den) > 1e-12) 0.5 * (a - c) / den else 0.0
                f0[f] = sr / (best + off.coerceIn(-0.5, 0.5))
            }
        }
        // remove isolated voiced frames and smooth with a 5-frame median
        val out = f0.copyOf()
        for (i in f0.indices) {
            if (f0[i] <= 0) continue
            val win = (max(0, i - 2)..min(f0.size - 1, i + 2)).map { f0[it] }.filter { it > 0 }
            out[i] = if (win.size < 3) 0.0 else win.sorted()[win.size / 2]
        }
        // bridge short unvoiced dropouts inside a vowel (they would break the grain sequence)
        var i = 0
        while (i < out.size) {
            if (out[i] > 0) { i++; continue }
            var j = i
            while (j < out.size && out[j] <= 0) j++
            if (i > 0 && j < out.size && j - i <= 6) {
                val a = out[i - 1]; val b = out[j]
                if (max(a, b) / min(a, b) < 1.3) for (q in i until j) out[q] = a + (b - a) * (q - i + 1) / (j - i + 1)
            }
            i = j
        }
        return out
    }

    fun median(f0: DoubleArray): Double? {
        val v = f0.filter { it > 0 }.sorted()
        return if (v.size < 20) null else v[v.size / 2]
    }

    /**
     * Changes the pitch of [x]: at frame i the new pitch is f0 * ratio[i] (ratio per 5 ms frame, same length as [f0]).
     */
    fun modify(x: FloatArray, sr: Int, f0: DoubleArray, ratio: DoubleArray): FloatArray {
        val hop = sr * HOP_SEC
        fun frame(pos: Int) = (pos / hop).toInt().coerceIn(0, max(0, f0.size - 1))
        val defT = sr / 100  // 10 ms grains for unvoiced parts
        // analysis marks
        val marks = ArrayList<Int>()
        var p = 0
        while (p < x.size) {
            val fr = frame(p)
            val fv = if (f0.isEmpty()) 0.0 else f0[fr]
            if (fv > 0) {
                val t = (sr / fv).roundToInt()
                var m = p
                if (marks.isEmpty() || f0[frame(marks.last())] <= 0) {
                    // voicing onset: start on the strongest pulse, then step exactly one period at a time
                    var bv = -1f
                    for (i in p until min(x.size, p + t)) if (abs(x[i]) > bv) { bv = abs(x[i]); m = i }
                }
                marks.add(m)
                p = m + t
            } else {
                marks.add(p)
                p += defT
            }
        }
        if (marks.size < 3) return x.copyOf()
        val out = FloatArray(x.size)
        var ts = marks[0].toDouble()
        var k = 0
        while (ts < x.size) {
            val tsi = ts.toInt()
            while (k + 1 < marks.size && abs(marks[k + 1] - tsi) <= abs(marks[k] - tsi)) k++
            val m = marks[k]
            val ta = if (k + 1 < marks.size) marks[k + 1] - m else m - marks[k - 1]
            val fr = frame(tsi)
            val voiced = f0.isNotEmpty() && f0[fr] > 0
            val r = if (voiced) ratio[fr].coerceIn(0.5, 2.0) else 1.0
            // grain of two analysis periods, Hann window; 1/r keeps loudness when grains get denser/sparser
            val g = (1.0 / r).toFloat()
            val len = 2 * ta
            for (j in -ta until ta) {
                val src = m + j; val dst = tsi + j
                if (src < 0 || src >= x.size || dst < 0 || dst >= out.size) continue
                val wv = (0.5 + 0.5 * cos(PI * j / ta)).toFloat()
                out[dst] += x[src] * wv * g
            }
            ts += ta / r
            if (len <= 0) break
        }
        return out
    }

    /**
     * Shifts the median pitch by [semitones] (per frame, via [semitonesAt]) and widens/narrows the intonation around
     * the median by [expandAt] (1 = unchanged, 1.5 = 50 % more melody).
     */
    fun shape(x: FloatArray, sr: Int, expandAt: (Int) -> Double, semitonesAt: (Int) -> Double): FloatArray {
        val f0 = track(x, sr)
        val med = median(f0) ?: return x.copyOf()
        val hop = sr * HOP_SEC
        val ratio = DoubleArray(f0.size) { i ->
            val pos = (i * hop).toInt()
            val st = semitonesAt(pos)
            val expand = expandAt(pos)
            if (f0[i] <= 0) 2.0.pow(st / 12) else {
                val dev = ln(f0[i] / med)                 // natural intonation around the median
                kotlin.math.exp(dev * (expand - 1)) * 2.0.pow(st / 12)
            }
        }
        return modify(x, sr, f0, ratio)
    }
}

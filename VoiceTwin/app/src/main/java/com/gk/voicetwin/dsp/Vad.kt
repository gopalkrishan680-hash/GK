package com.gk.voicetwin.dsp

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Energy-based voice activity detection and silence tools. */
object Vad {
    class Analysis(val frameLen: Int, val db: DoubleArray, val speech: BooleanArray, val noiseFloorDb: Double, val speechDb: Double)

    fun analyze(x: FloatArray, sr: Int, hangoverMs: Int = 200): Analysis {
        val fl = sr / 50  // 20 ms
        val nf = max(1, x.size / fl)
        val db = DoubleArray(nf)
        for (f in 0 until nf) {
            var s = 0.0
            val o = f * fl
            for (i in o until minOf(x.size, o + fl)) s += x[i] * x[i]
            db[f] = 10 * log10(s / fl + 1e-12)
        }
        val sorted = db.sorted()
        val floorDb = sorted[(nf * 0.1).toInt().coerceAtMost(nf - 1)]
        val loudDb = sorted[(nf * 0.9).toInt().coerceAtMost(nf - 1)]
        val thr = maxOf(floorDb + 8, loudDb - 30, -60.0)
        val raw = BooleanArray(nf) { db[it] > thr }
        val hang = hangoverMs / 20
        val speech = BooleanArray(nf)
        var last = -10000
        // dilate both directions by hangover
        last = -10000
        for (f in 0 until nf) { if (raw[f]) last = f; if (f - last <= hang) speech[f] = true }
        last = 10000000
        for (f in nf - 1 downTo 0) { if (raw[f]) last = f; if (last - f <= hang / 2) speech[f] = true }
        return Analysis(fl, db, speech, floorDb, loudDb)
    }

    /** Only the voiced parts, concatenated (used for speaker-embedding extraction). */
    fun speechOnly(x: FloatArray, sr: Int): FloatArray {
        val a = analyze(x, sr)
        val out = FloatArray(x.size)
        var n = 0
        for (f in a.speech.indices) if (a.speech[f]) {
            val o = f * a.frameLen
            val e = minOf(x.size, o + a.frameLen)
            for (i in o until e) out[n++] = x[i]
        }
        return if (n < sr) x.copyOf() else out.copyOf(n)
    }

    /** Removes leading and trailing silence, keeping [keepMs] of padding. */
    fun trim(x: FloatArray, sr: Int, keepMs: Int = 150): FloatArray {
        val a = analyze(x, sr, hangoverMs = 0)
        val first = a.speech.indexOfFirst { it }
        val last = a.speech.indexOfLast { it }
        if (first < 0) return x.copyOf()
        val keep = sr * keepMs / 1000
        val s = max(0, first * a.frameLen - keep)
        val e = minOf(x.size, (last + 1) * a.frameLen + keep)
        return x.copyOfRange(s, e)
    }

    /** Shortens pauses longer than [maxPauseMs] down to that length (with tiny crossfades). */
    fun shortenPauses(x: FloatArray, sr: Int, maxPauseMs: Int = 600): FloatArray {
        val a = analyze(x, sr, hangoverMs = 100)
        val maxF = maxPauseMs / 20
        val out = FloatArray(x.size)
        var n = 0
        var f = 0
        val fl = a.frameLen
        while (f < a.speech.size) {
            if (a.speech[f]) {
                val o = f * fl; val e = minOf(x.size, o + fl)
                for (i in o until e) out[n++] = x[i]
                f++
            } else {
                var g = f
                while (g < a.speech.size && !a.speech[g]) g++
                val len = g - f
                val keep = if (len > maxF) maxF else len
                val half = keep / 2
                val ranges = if (len > maxF) listOf(f until f + half, g - (keep - half) until g) else listOf(f until g)
                for (r in ranges) for (ff in r) {
                    val o = ff * fl; val e = minOf(x.size, o + fl)
                    for (i in o until e) out[n++] = x[i]
                }
                f = g
            }
        }
        // copy tail samples not covered by full frames
        val covered = a.speech.size * fl
        for (i in covered until x.size) out[n++] = x[i]
        return out.copyOf(n)
    }

    /** Cut points (sample indexes) splitting audio into chunks of at most [maxSec], cutting at the quietest moment. */
    fun splitPoints(x: FloatArray, sr: Int, maxSec: Double, searchSec: Double = 6.0): List<Int> {
        val a = analyze(x, sr)
        val fl = a.frameLen
        val maxF = (maxSec * 50).toInt()
        val searchF = (searchSec * 50).toInt()
        val cuts = ArrayList<Int>()
        var start = 0
        while (a.db.size - start > maxF) {
            val lo = start + maxF - searchF; val hi = start + maxF
            var best = hi; var bestDb = Double.MAX_VALUE
            for (f in lo until hi) if (a.db[f] < bestDb) { bestDb = a.db[f]; best = f }
            cuts.add(best * fl + fl / 2)
            start = best
        }
        return cuts
    }

    fun rmsDb(x: FloatArray): Double {
        if (x.isEmpty()) return -120.0
        var s = 0.0; for (v in x) s += v * v
        return 20 * log10(sqrt(s / x.size) + 1e-9)
    }
}

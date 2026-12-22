package com.gk.sketchreel.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Finds pauses in the voiceover and places the scene cuts on them. */
object VoiceSync {
    const val WINDOW_MS = 20

    data class Pause(val startMs: Int, val endMs: Int) {
        /** Cut just before the next words start, so the new scene opens with its own line. */
        val cutMs get() = max((startMs + endMs) / 2, endMs - 120)
        val lengthMs get() = endMs - startMs
    }

    /** [rms]: loudness of every 20 ms window, any linear scale. */
    fun pauses(rms: FloatArray, minMs: Int = 160): List<Pause> {
        if (rms.isEmpty()) return emptyList()
        val sorted = rms.sortedArray()
        val loud = sorted[(sorted.size * 0.9).toInt().coerceAtMost(sorted.lastIndex)]
        val floor = sorted[(sorted.size * 0.05).toInt()]
        if (loud <= 0f) return emptyList()
        val threshold = max(loud * 0.06f, min(floor * 2.2f, loud * 0.25f))
        val out = mutableListOf<Pause>()
        var start = -1
        for (i in 0..rms.size) {
            val quiet = i < rms.size && rms[i] < threshold
            if (quiet && start < 0) start = i
            if (!quiet && start >= 0) {
                if ((i - start) * WINDOW_MS >= minMs) out += Pause(start * WINDOW_MS, i * WINDOW_MS)
                start = -1
            }
        }
        return out
    }

    /** Start time of every scene plus the end of the audio: size = scenes + 1, strictly increasing. */
    fun cuts(texts: List<String>, totalMs: Int, pauses: List<Pause>): IntArray {
        val n = texts.size
        require(n > 0)
        val inner = pauses.filter { it.startMs > 0 && it.endMs < totalMs }
        // Expected cut positions, measured in speech time so long pauses do not shift them.
        val speechTotal = max(1, totalMs - pauses.sumOf { it.lengthMs })
        val weights = texts.map { max(1, ScriptSplitter.weight(it)) }
        val sum = weights.sum().toDouble()
        val expected = IntArray(n - 1)
        var acc = 0
        for (i in 0 until n - 1) {
            acc += weights[i]
            expected[i] = speechToReal(acc / sum * speechTotal, pauses, totalMs)
        }
        val avg = totalMs / n
        val minGap = min(1500, max(1, avg / 3))

        // Dynamic programme: every cut takes a pause or its plain estimate; cuts must stay in order.
        data class Option(val ms: Int, val cost: Double)
        val options = expected.map { e ->
            val near = inner.filter { abs(it.cutMs - e) <= max(2500, avg / 2) }
                .map { Option(it.cutMs, abs(it.cutMs - e) / 1000.0 - min(it.lengthMs, 900) / 1000.0 * 2.0) }
            (near + Option(e, 1.5)).sortedBy { it.ms }
        }
        val cost = options.map { DoubleArray(it.size) { Double.MAX_VALUE } }
        val from = options.map { IntArray(it.size) { -1 } }
        for (i in options.indices) for ((j, o) in options[i].withIndex()) {
            if (o.ms < minGap * (i + 1) || o.ms > totalMs - minGap * (n - 1 - i)) continue
            if (i == 0) cost[i][j] = o.cost
            else for ((k, p) in options[i - 1].withIndex()) {
                if (cost[i - 1][k] == Double.MAX_VALUE || o.ms - p.ms < minGap) continue
                val c = cost[i - 1][k] + o.cost
                if (c < cost[i][j]) { cost[i][j] = c; from[i][j] = k }
            }
        }
        val result = IntArray(n + 1)
        result[n] = totalMs
        if (n == 1) return result
        var j = cost.last().indices.minByOrNull { cost.last()[it] } ?: -1
        if (j < 0 || cost.last()[j] == Double.MAX_VALUE) {
            for (i in 1 until n) result[i] = (totalMs.toLong() * i / n).toInt()
            return result
        }
        for (i in options.indices.reversed()) { result[i + 1] = options[i][j].ms; j = from[i][j] }
        return result
    }

    private fun speechToReal(speechMs: Double, pauses: List<Pause>, totalMs: Int): Int {
        var t = speechMs
        for (p in pauses) if (p.startMs < t) t += p.lengthMs else break
        return t.toInt().coerceIn(0, totalMs)
    }
}

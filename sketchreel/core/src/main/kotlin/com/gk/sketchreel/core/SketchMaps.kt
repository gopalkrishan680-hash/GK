package com.gk.sketchreel.core

import kotlin.math.max
import kotlin.math.min

/**
 * Everything needed to "draw" one finished colour picture:
 * its line art, and for every spot when the pencil and when the brush gets there (0..255).
 */
class SketchMaps(
    val width: Int, val height: Int, val line: ByteArray,
    val mapWidth: Int, val mapHeight: Int, val lineTime: ByteArray, val colorTime: ByteArray,
) {
    companion object {
        private const val STEP = 2
        private const val LEVELS = 32

        fun build(argb: IntArray, w: Int, h: Int): SketchMaps {
            require(argb.size == w * h)
            val luma = FloatArray(w * h)
            for (i in argb.indices) {
                val c = argb[i]
                luma[i] = 0.30f * (c shr 16 and 255) + 0.59f * (c shr 8 and 255) + 0.11f * (c and 255)
            }
            // Colour-dodge sketch: a pixel darker than its neighbourhood is ink, flat colour becomes white.
            val blur = luma.copyOf()
            val radius = max(1, min(w, h) / 200)
            repeat(3) { boxBlur(blur, w, h, radius) }
            val line = ByteArray(w * h)
            for (i in luma.indices) {
                val ratio = (luma[i] + 14f) / (blur[i] + 14f)
                val v = ((ratio - 0.42f) / 0.53f).coerceIn(0f, 1f)
                line[i] = (v * 255f).toInt().toByte()
            }

            val mw = (w + STEP - 1) / STEP
            val mh = (h + STEP - 1) / STEP
            val ink = FloatArray(mw * mh)
            val tone = FloatArray(mw * mh)   // how strongly painted: 0 = paper, 1 = vivid or dark
            for (my in 0 until mh) for (mx in 0 until mw) {
                var inkMax = 0f; var toneSum = 0f; var n = 0
                for (y in my * STEP until min(h, my * STEP + STEP)) for (x in mx * STEP until min(w, mx * STEP + STEP)) {
                    val i = y * w + x
                    val c = argb[i]
                    val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
                    inkMax = max(inkMax, 1f - (line[i].toInt() and 255) / 255f)
                    toneSum += max((max(r, max(g, b)) - min(r, min(g, b))) / 150f, (235f - luma[i]) / 235f).coerceIn(0f, 1f)
                    n++
                }
                val m = my * mw + mx
                ink[m] = inkMax; tone[m] = toneSum / n
            }
            val density = ink.copyOf().also { boxBlur(it, mw, mh, 4) }
            val body = tone.copyOf().also { repeat(2) { _ -> boxBlur(it, mw, mh, 3) } }

            // Pencil: follow the ink, finish a dense drawing before jumping over blank paper.
            val pencil = flood(mw, mh, seed(density, mw, mh)) { m ->
                ((1f - max(ink[m], min(1f, density[m] * 2f))) * (LEVELS - 1)).toInt()
            }
            // Brush: stay inside the outlines, main (vivid) figures first, pale background last.
            val brush = flood(mw, mh, seed(body, mw, mh)) { m ->
                val pale = (1f - min(1f, body[m] * 1.9f)) * 20f
                val outline = if (ink[m] > 0.55f) 7f else 0f
                (pale + outline).toInt()
            }
            return SketchMaps(
                w, h, line, mw, mh,
                timing(pencil) { ink[it] + 0.004f },
                timing(brush) { 0.02f + min(1f, tone[it] * 2f) },
            )
        }

        /** Upper-left-most cell that belongs to something substantial. */
        private fun seed(strength: FloatArray, w: Int, h: Int): Int {
            var peak = 0f
            for (v in strength) peak = max(peak, v)
            var best = 0; var bestScore = Float.MAX_VALUE
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                if (strength[i] < peak * 0.6f) continue
                val score = y.toFloat() / h + 0.5f * x / w
                if (score < bestScore) { bestScore = score; best = i }
            }
            return best
        }

        /** Visits every cell, always growing into the cheapest neighbour; returns the visiting order. */
        private inline fun flood(w: Int, h: Int, start: Int, cost: (Int) -> Int): IntArray {
            val n = w * h
            val next = IntArray(n) { -1 }
            val head = IntArray(LEVELS) { -1 }
            val tail = IntArray(LEVELS) { -1 }
            val seen = BooleanArray(n)
            val order = IntArray(n)
            var count = 0
            seen[start] = true; head[0] = start; tail[0] = start
            while (true) {
                var level = 0
                while (level < LEVELS && head[level] < 0) level++
                if (level == LEVELS) break
                val c = head[level]
                head[level] = next[c]
                if (head[level] < 0) tail[level] = -1
                order[count++] = c
                val x = c % w; val y = c / w
                for (d in 0 until 4) {
                    val nx = x + (if (d == 0) 1 else if (d == 1) -1 else 0)
                    val ny = y + (if (d == 2) 1 else if (d == 3) -1 else 0)
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                    val m = ny * w + nx
                    if (seen[m]) continue
                    seen[m] = true
                    val l = cost(m).coerceIn(0, LEVELS - 1)
                    next[m] = -1
                    if (tail[l] < 0) head[l] = m else next[tail[l]] = m
                    tail[l] = m
                }
            }
            return order
        }

        /** Spreads the visiting order over 0..255 so that visible work appears at an even speed. */
        private inline fun timing(order: IntArray, weight: (Int) -> Float): ByteArray {
            var total = 0.0
            for (c in order) total += weight(c)
            val out = ByteArray(order.size)
            var acc = 0.0
            for (c in order) {
                acc += weight(c)
                out[c] = (acc / total * 255.0).toInt().coerceIn(0, 255).toByte()
            }
            return out
        }

        private fun boxBlur(a: FloatArray, w: Int, h: Int, r: Int) {
            val row = FloatArray(max(w, h))
            for (y in 0 until h) { pass(a, y * w, 1, w, r, row) }
            for (x in 0 until w) { pass(a, x, w, h, r, row) }
        }

        private fun pass(a: FloatArray, off: Int, step: Int, n: Int, r: Int, tmp: FloatArray) {
            for (i in 0 until n) tmp[i] = a[off + i * step]
            var sum = 0f
            for (i in -r..r) sum += tmp[i.coerceIn(0, n - 1)]
            val k = 1f / (2 * r + 1)
            for (i in 0 until n) {
                a[off + i * step] = sum * k
                sum += tmp[min(n - 1, i + r + 1)] - tmp[max(0, i - r)]
            }
        }
    }
}

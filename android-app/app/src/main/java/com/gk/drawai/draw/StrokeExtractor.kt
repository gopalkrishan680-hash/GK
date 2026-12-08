package com.gk.drawai.draw

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Ek image ki "drawing" — lines (strokes) jis order mein kheenchi jayengi.
 * Coordinates (w x h) analysis grid mein hain; renderer unhe output size par scale karta hai.
 */
class DrawingPlan(val w: Int, val h: Int, val strokes: List<FloatArray>) {
    /** Har stroke kitne points se shuru hota hai (cumulative). */
    val starts: IntArray
    val totalPoints: Int

    init {
        starts = IntArray(strokes.size)
        var acc = 0
        strokes.forEachIndexed { i, s -> starts[i] = acc; acc += s.size / 2 }
        totalPoints = acc
    }

    /** Global point index -> stroke index (binary search). */
    fun strokeOf(point: Int): Int {
        var lo = 0
        var hi = starts.lastIndex
        var ans = 0
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            if (starts[m] <= point) { ans = m; lo = m + 1 } else hi = m - 1
        }
        return ans
    }
}

/**
 * Colour image se line-art nikalta hai:
 * grayscale → blur → Sobel edges → thinning (1px lines) → lines ko trace karke strokes →
 * strokes ko paas-paas wale order mein lagana (taaki drawing natural lage, idhar-udhar na kude).
 */
object StrokeExtractor {

    fun extract(src: Bitmap, maxSide: Int = 420, edgeFraction: Float = 0.10f): DrawingPlan {
        val scale = maxSide.toFloat() / max(src.width, src.height)
        val w = max(16, (src.width * scale).roundToInt())
        val h = max(16, (src.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()

        val gray = FloatArray(w * h) {
            val c = px[it]
            0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
        }
        val g = blur(blur(gray, w, h), w, h)

        // Sobel
        val mag = FloatArray(w * h)
        var maxMag = 1f
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = -g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1] + g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1]
                val gy = -g[i - w - 1] - 2 * g[i - w] - g[i - w + 1] + g[i + w - 1] + 2 * g[i + w] + g[i + w + 1]
                val m = sqrt(gx * gx + gy * gy)
                mag[i] = m
                if (m > maxMag) maxMag = m
            }
        }

        // Threshold: sabse strong ~10% pixels edge maane jayenge (par bahut halke edges nahi).
        val bins = 1024
        val hist = IntArray(bins)
        for (m in mag) hist[((m / maxMag) * (bins - 1)).toInt()]++
        val target = (w * h * edgeFraction).toInt()
        var acc = 0
        var bin = bins - 1
        while (bin > 0 && acc + hist[bin] < target) { acc += hist[bin]; bin-- }
        val thr = max(bin.toFloat() / (bins - 1) * maxMag, 60f)

        // Dark "ink" outlines only count when they are thin lines, not a dark picture (night scene)
        var dark = 0
        for (v in g) if (v < 70f) dark++
        val useInk = dark < w * h * 0.12f
        val img = ByteArray(w * h)
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            val i = y * w + x
            // Edge ho, ya gehri "ink" line ho (cartoon outlines) — dono ko mila kar
            // thinning se ek hi saaf centre-line banti hai, double line nahi.
            if (mag[i] >= thr || (useInk && g[i] < 70f)) img[i] = 1
        }
        thin(img, w, h)
        val chains = trace(img, w, h)
        return DrawingPlan(w, h, order(chains, w, h))
    }

    private fun blur(src: FloatArray, w: Int, h: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val l = src[y * w + max(0, x - 1)]
            val r = src[y * w + minOf(w - 1, x + 1)]
            tmp[y * w + x] = (l + 2 * src[y * w + x] + r) / 4f
        }
        for (y in 0 until h) for (x in 0 until w) {
            val u = tmp[max(0, y - 1) * w + x]
            val d = tmp[minOf(h - 1, y + 1) * w + x]
            out[y * w + x] = (u + 2 * tmp[y * w + x] + d) / 4f
        }
        return out
    }

    /** Zhang–Suen thinning: moti edges ko 1-pixel lines bana deta hai. */
    private fun thin(img: ByteArray, w: Int, h: Int) {
        val rm = ArrayList<Int>()
        var changed = true
        var guard = 0
        while (changed && guard++ < 40) {
            changed = false
            for (step in 0..1) {
                rm.clear()
                for (y in 1 until h - 1) for (x in 1 until w - 1) {
                    val i = y * w + x
                    if (img[i].toInt() == 0) continue
                    val p2 = img[i - w].toInt(); val p3 = img[i - w + 1].toInt()
                    val p4 = img[i + 1].toInt(); val p5 = img[i + w + 1].toInt()
                    val p6 = img[i + w].toInt(); val p7 = img[i + w - 1].toInt()
                    val p8 = img[i - 1].toInt(); val p9 = img[i - w - 1].toInt()
                    val b = p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9
                    if (b < 2 || b > 6) continue
                    var a = 0
                    if (p2 == 0 && p3 == 1) a++; if (p3 == 0 && p4 == 1) a++
                    if (p4 == 0 && p5 == 1) a++; if (p5 == 0 && p6 == 1) a++
                    if (p6 == 0 && p7 == 1) a++; if (p7 == 0 && p8 == 1) a++
                    if (p8 == 0 && p9 == 1) a++; if (p9 == 0 && p2 == 1) a++
                    if (a != 1) continue
                    if (step == 0) {
                        if (p2 * p4 * p6 != 0 || p4 * p6 * p8 != 0) continue
                    } else {
                        if (p2 * p4 * p8 != 0 || p2 * p6 * p8 != 0) continue
                    }
                    rm.add(i)
                }
                if (rm.isNotEmpty()) { changed = true; for (i in rm) img[i] = 0 }
            }
        }
    }

    private val DX = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
    private val DY = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)

    private fun trace(img: ByteArray, w: Int, h: Int): List<FloatArray> {
        val visited = BooleanArray(w * h)
        val chains = ArrayList<FloatArray>()
        fun isEdge(x: Int, y: Int) = x in 0 until w && y in 0 until h && img[y * w + x].toInt() == 1
        fun neighbours(x: Int, y: Int): Int {
            var n = 0
            for (k in 0 until 8) if (isEdge(x + DX[k], y + DY[k])) n++
            return n
        }

        fun follow(sx: Int, sy: Int) {
            val pts = ArrayList<Float>()
            var x = sx
            var y = sy
            var dir = 0
            visited[y * w + x] = true
            pts.add(x.toFloat()); pts.add(y.toFloat())
            while (true) {
                var found = -1
                // Pehle wahi direction try karo jismein ja rahe the — smooth lines.
                for (off in intArrayOf(0, 1, -1, 2, -2, 3, -3, 4)) {
                    val k = (dir + off + 8) % 8
                    val nx = x + DX[k]
                    val ny = y + DY[k]
                    if (isEdge(nx, ny) && !visited[ny * w + nx]) { found = k; break }
                }
                if (found < 0) break
                dir = found
                x += DX[found]; y += DY[found]
                visited[y * w + x] = true
                pts.add(x.toFloat()); pts.add(y.toFloat())
            }
            if (pts.size >= 16) chains.add(smoothChain(pts.toFloatArray())) // drop crumbs (< 8 points)
        }

        // Pehle line ke siron (endpoints) se shuru karo, phir bache hue loops.
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (img[i].toInt() == 1 && !visited[i] && neighbours(x, y) == 1) follow(x, y)
        }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (img[i].toInt() == 1 && !visited[i]) follow(x, y)
        }
        return chains
    }

    /**
     * Greedy nearest-neighbour order: agla stroke wahi jo pen ke sabse paas ho.
     * Isse drawing ek jagah se dusri jagah logically badhti hai (jaise artist banata hai).
     */
    private fun order(chainsIn: List<FloatArray>, w: Int, h: Int): List<FloatArray> {
        // Bahut zyada strokes ho to chhote wale hata do.
        var chains = chainsIn
        val maxPoints = 45_000
        if (chains.sumOf { it.size / 2 } > maxPoints) {
            val sorted = chains.sortedByDescending { it.size }
            var acc = 0
            chains = sorted.takeWhile { acc += it.size / 2; acc <= maxPoints }
        }
        val n = chains.size
        val used = BooleanArray(n)
        val out = ArrayList<FloatArray>(n)
        // Upar-left se shuru, thoda centre ki taraf.
        var cx = w * 0.3f
        var cy = h * 0.2f
        repeat(n) {
            var best = -1
            var bestD = Float.MAX_VALUE
            var reverse = false
            for (i in 0 until n) {
                if (used[i]) continue
                val c = chains[i]
                val d1 = abs(c[0] - cx) + abs(c[1] - cy)
                val d2 = abs(c[c.size - 2] - cx) + abs(c[c.size - 1] - cy)
                // Lambi lines ko thodi priority.
                val bonus = 1f / (1f + c.size / 60f)
                if (d1 * bonus < bestD) { bestD = d1 * bonus; best = i; reverse = false }
                if (d2 * bonus < bestD) { bestD = d2 * bonus; best = i; reverse = true }
            }
            used[best] = true
            val c = if (reverse) reversed(chains[best]) else chains[best]
            out.add(c)
            cx = c[c.size - 2]; cy = c[c.size - 1]
        }
        return out
    }

    /** Pixel ki seedhiyan (staircase) hatane ke liye halka smoothing. */
    private fun smoothChain(c: FloatArray): FloatArray {
        val n = c.size / 2
        if (n < 4) return c
        var a = c
        repeat(2) {
            val b = a.copyOf()
            for (i in 1 until n - 1) {
                b[2 * i] = (a[2 * i - 2] + 2 * a[2 * i] + a[2 * i + 2]) / 4f
                b[2 * i + 1] = (a[2 * i - 1] + 2 * a[2 * i + 1] + a[2 * i + 3]) / 4f
            }
            a = b
        }
        return a
    }

    private fun reversed(c: FloatArray): FloatArray {
        val r = FloatArray(c.size)
        val n = c.size / 2
        for (i in 0 until n) {
            r[2 * i] = c[2 * (n - 1 - i)]
            r[2 * i + 1] = c[2 * (n - 1 - i) + 1]
        }
        return r
    }
}

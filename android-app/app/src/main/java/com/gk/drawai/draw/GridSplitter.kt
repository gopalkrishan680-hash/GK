package com.gk.drawai.draw

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Splits a 2x2 storyboard grid image (4 panels) into 4 separate images.
 * Finds the real gutters (thin white/black lines between panels) near the centre,
 * so panels are cut cleanly even when the grid is not perfectly even, and trims
 * plain outer borders.
 */
object GridSplitter {

    /** @return panels in reading order: top-left, top-right, bottom-left, bottom-right. */
    fun split(src: Bitmap): List<Bitmap> {
        val scale = min(1f, 640f / max(src.width, src.height))
        val w = max(32, (src.width * scale).roundToInt())
        val h = max(32, (src.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()
        val lum = FloatArray(w * h) {
            val c = px[it]
            0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
        }

        val colStd = FloatArray(w) { x -> stdLine(lum, w, h, x, vertical = true) }
        val rowStd = FloatArray(h) { y -> stdLine(lum, w, h, y, vertical = false) }
        val (cx0, cx1) = gutter(colStd, w)
        val (ry0, ry1) = gutter(rowStd, h)

        val fx = src.width / w.toFloat()
        val fy = src.height / h.toFloat()
        val xs = intArrayOf(0, (cx0 * fx).toInt(), (cx1 * fx).toInt(), src.width)
        val ys = intArrayOf(0, (ry0 * fy).toInt(), (ry1 * fy).toInt(), src.height)

        val out = ArrayList<Bitmap>(4)
        for (r in 0..1) for (c in 0..1) {
            val left = xs[c * 2]; val right = xs[c * 2 + 1]
            val top = ys[r * 2]; val bottom = ys[r * 2 + 1]
            val panel = Bitmap.createBitmap(src, left, top, max(1, right - left), max(1, bottom - top))
            out.add(trimBorders(panel))
        }
        return out
    }

    /** Standard deviation of luminance along one column (vertical) or row. */
    private fun stdLine(lum: FloatArray, w: Int, h: Int, i: Int, vertical: Boolean): Float {
        val n = if (vertical) h else w
        var s = 0.0
        var s2 = 0.0
        for (k in 0 until n) {
            val v = if (vertical) lum[k * w + i] else lum[i * w + k]
            s += v; s2 += v * v
        }
        val m = s / n
        return sqrt(max(0.0, s2 / n - m * m)).toFloat()
    }

    /** Finds the gutter band near the middle; returns [start, end) of the band. */
    private fun gutter(std: FloatArray, n: Int): Pair<Int, Int> {
        val lo = (n * 0.40f).toInt()
        val hi = (n * 0.60f).toInt()
        // Lowest variation wins; a small penalty for being far from the centre
        fun score(i: Int) = std[i] + abs(i - n / 2) * 40f / n
        var best = n / 2
        for (i in lo..hi) if (score(i) < score(best)) best = i
        // A real gutter is a clean line: far flatter than a normal column/row of the picture.
        val median = std.sortedArray()[n / 2]
        if (std[best] > 6f || std[best] > median * 0.3f) return n / 2 to n / 2 // no clear gutter: cut in half
        val limit = max(std[best] * 2f + 3f, 7f)
        val maxBand = (n * 0.06f).toInt()
        var a = best
        var b = best + 1
        while (a > lo && std[a - 1] < limit && b - a < maxBand) a--
        while (b < hi && std[b] < limit && b - a < maxBand) b++
        return a to b
    }

    /** Removes plain white/black borders around a panel, at most 10% per side. */
    fun trimBorders(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        if (w < 20 || h < 20) return b
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        fun uniform(i: Int, vertical: Boolean): Boolean {
            val n = if (vertical) h else w
            val step = max(1, n / 60)
            val first = if (vertical) px[i] else px[i * w]
            // Only white-ish or black-ish lines are gutters/borders (not a blue sky edge)
            val r = (first shr 16) and 255; val g = (first shr 8) and 255; val bl = first and 255
            val white = r > 225 && g > 225 && bl > 225
            val black = r < 35 && g < 35 && bl < 35
            if (!white && !black) return false
            var k = 0
            while (k < n) {
                val c = if (vertical) px[k * w + i] else px[i * w + k]
                if (abs(((c shr 16) and 255) - ((first shr 16) and 255)) > 24 ||
                    abs(((c shr 8) and 255) - ((first shr 8) and 255)) > 24 ||
                    abs((c and 255) - (first and 255)) > 24
                ) return false
                k += step
            }
            return true
        }
        val maxX = (w * 0.10f).toInt()
        val maxY = (h * 0.10f).toInt()
        var l = 0; while (l < maxX && uniform(l, true)) l++
        var r = w - 1; while (w - 1 - r < maxX && uniform(r, true)) r--
        var t = 0; while (t < maxY && uniform(t, false)) t++
        var bt = h - 1; while (h - 1 - bt < maxY && uniform(bt, false)) bt--
        if (l == 0 && t == 0 && r == w - 1 && bt == h - 1) return b
        if (r - l < w / 2 || bt - t < h / 2) return b
        return Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1)
    }
}

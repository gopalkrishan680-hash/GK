package com.gk.drawai.draw

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Splits a storyboard grid image (2x2, 3x2, 3x3 panels) into separate images.
 * Finds the real gutters (thin white/black lines between panels) near where they should be,
 * so panels are cut cleanly even when the grid is not perfectly even, and trims
 * plain outer borders.
 */
object GridSplitter {

    /** @return panels in reading order (row by row, left to right). Works for 2x2, 3x2, 3x3… */
    fun split(src: Bitmap, cols: Int = 2, rows: Int = 2): List<Bitmap> {
        val scale = min(1f, 900f / max(src.width, src.height))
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
        // share of each column/row that is plain gutter (white, black or gray, no colour)
        val colPlain = FloatArray(w) { x -> plainShare(px, w, h, x, vertical = true) }
        val rowPlain = FloatArray(h) { y -> plainShare(px, w, h, y, vertical = false) }
        val fx = src.width / w.toFloat()
        val fy = src.height / h.toFloat()
        // cut positions: [0, end of panel 1, start of panel 2, …, full size]
        fun cuts(std: FloatArray, plain: FloatArray, n: Int, parts: Int, f: Float): IntArray {
            val out = IntArray(parts * 2)
            out[0] = 0
            out[parts * 2 - 1] = (n * f).toInt()
            for (k in 1 until parts) {
                val (a, b) = gutter(std, plain, n, n * k / parts, n / parts / 5)
                out[2 * k - 1] = (a * f).toInt()
                out[2 * k] = (b * f).toInt()
            }
            return out
        }
        val xs = cuts(colStd, colPlain, w, cols, fx)
        val ys = cuts(rowStd, rowPlain, h, rows, fy)
        xs[xs.lastIndex] = src.width
        ys[ys.lastIndex] = src.height

        val out = ArrayList<Bitmap>(cols * rows)
        for (r in 0 until rows) for (c in 0 until cols) {
            val left = xs[c * 2]; val right = xs[c * 2 + 1]
            val top = ys[r * 2]; val bottom = ys[r * 2 + 1]
            val panel = Bitmap.createBitmap(src, left, top, max(1, right - left), max(1, bottom - top))
            out.add(cleanEdges(trimBorders(panel)))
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

    private fun isPlain(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val l = (r * 299 + g * 587 + b * 114) / 1000
        val sat = max(r, max(g, b)) - min(r, min(g, b))
        return sat < 40 && (l > 205 || l < 95)
    }

    /** Share (0..1) of a column/row made of gutter-like pixels (white or dark, no colour). */
    private fun plainShare(px: IntArray, w: Int, h: Int, i: Int, vertical: Boolean): Float {
        val n = if (vertical) h else w
        var k = 0
        for (j in 0 until n) if (isPlain(if (vertical) px[j * w + i] else px[i * w + j])) k++
        return k / n.toFloat()
    }

    /** Finds the gutter band near [expected] (± [half]); returns [start, end) of the band. */
    private fun gutter(std: FloatArray, plain: FloatArray, n: Int, expected: Int, half: Int): Pair<Int, Int> {
        val lo = max(1, expected - half)
        val hi = min(n - 2, expected + half)
        // 1) Cut through the middle of the cleanest gap (all white / black / frame lines). One cut only:
        //    the empty space left on each side is trimmed later, so no pixel of a drawing is ever lost,
        //    even when a shoulder or an elbow comes very close to the gap.
        var maxP = 0f
        for (i in lo..hi) maxP = max(maxP, plain[i])
        if (maxP >= 0.9f) {
            val need = maxP - 0.004f
            var bestCut = -1
            var bestDist = Int.MAX_VALUE
            var i = lo
            while (i <= hi) {
                if (plain[i] < need) { i++; continue }
                val a = i
                while (i <= hi && plain[i] >= need) i++
                val mid = (a + i - 1) / 2
                val d = abs(mid - expected)
                if (d < bestDist) { bestDist = d; bestCut = mid }
            }
            return bestCut to bestCut
        }
        // Lowest variation wins; a small penalty for being far from where the line should be
        fun score(i: Int) = std[i] + abs(i - expected) * 8f / max(1, half)
        var best = expected
        for (i in lo..hi) if (score(i) < score(best)) best = i
        // A real gutter is a clean line: far flatter than a normal column/row of the picture.
        val median = std.sortedArray()[n / 2]
        if (std[best] > 6f || std[best] > median * 0.3f) return expected to expected // no clear gutter: even cut
        val limit = max(std[best] * 2f + 3f, 7f)
        val maxBand = (n * 0.06f).toInt()
        var a = best
        var b = best + 1
        while (a > lo && std[a - 1] < limit && b - a < maxBand) a--
        while (b < hi && std[b] < limit && b - a < maxBand) b++
        return a to b
    }

    /**
     * Removes what is left of gutters and panel frames at the edges of a panel: plain white, gray or black
     * lines (even broken, anti-aliased or with rounded corners), up to 8% per side, then shaves a hair more
     * so no sliver of a line stays in the video.
     */
    fun cleanEdges(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        if (w < 40 || h < 40) return b
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        // A line is "border" if all of it (ignoring the ends, for round corners) is one plain tone (1),
        // or if most of it is dark grey/black (2: a frame line). A mostly white line with a bit of drawing
        // in it is NOT border: on white-background panels that is the picture itself.
        fun border(i: Int, vertical: Boolean): Int {
            val n = if (vertical) h else w
            val from = n / 16
            val to = n - n / 16
            val lums = IntArray(to - from)
            var colourful = 0
            var dark = 0
            for (k in from until to) {
                val c = if (vertical) px[k * w + i] else px[i * w + k]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
                val l = (r * 299 + g * 587 + bl * 114) / 1000
                val sat = max(r, max(g, bl)) - min(r, min(g, bl))
                if (sat >= 45) colourful++
                if (l < 110 && sat < 45) dark++
                lums[k - from] = l
            }
            val cnt = to - from
            if (dark >= cnt * 0.7f) return 2
            if (colourful > cnt * 0.01f) return 0
            lums.sort()
            val med = lums[cnt / 2]
            var near = 0
            for (l in lums) if (abs(l - med) <= 28) near++
            return if (near >= cnt * 0.97f) 1 else 0
        }
        val frame = BooleanArray(4) // left, right, top, bottom: a frame line was found
        fun edge(side: Int, n: Int, line: (Int) -> Int): Int {
            val limit = (n * 0.08f).toInt()
            var cut = 0
            var i = 0
            var misses = 0
            while (i < limit) {
                val k = line(i)
                if (k > 0) { cut = i + 1; misses = 0; if (k == 2) frame[side] = true }
                else if (++misses > 2) break
                i++
            }
            return cut
        }
        val shaveX = max(2, (w * 0.008f).toInt())
        val shaveY = max(2, (h * 0.008f).toInt())
        // shave a hair more only where a frame or border line was really there (its anti-aliased edge);
        // where the picture itself starts, nothing more is cut
        fun shave(cut: Int, side: Int, full: Int) = when { frame[side] -> full; cut > 0 -> 1; else -> 0 }
        var l = edge(0, w) { border(it, true) }.let { it + shave(it, 0, shaveX) }
        var r = edge(1, w) { border(w - 1 - it, true) }.let { it + shave(it, 1, shaveX) }
        var t = edge(2, h) { border(it, false) }.let { it + shave(it, 2, shaveY) }
        var bt = edge(3, h) { border(h - 1 - it, false) }.let { it + shave(it, 3, shaveY) }
        // Round frame corners leave small arcs in the corners: cut a little more until the corners are clean
        fun ink(x: Int, y: Int): Boolean {
            val c = px[y * w + x]
            val rr = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
            return (rr * 299 + g * 587 + bl * 114) / 1000 < 120 && max(rr, max(g, bl)) - min(rr, min(g, bl)) < 45
        }
        fun cornerInk(cx: Int, cy: Int, dx: Int, dy: Int): Boolean {
            // the L-shaped edge ring (3 px) of one corner, 6% long each way
            val lx = max(4, (w - l - r) * 6 / 100)
            val ly = max(4, (h - t - bt) * 6 / 100)
            for (k in 0 until lx) for (d in 0 until 3) if (ink(cx + dx * k, cy + dy * d)) return true
            for (k in 0 until ly) for (d in 0 until 3) if (ink(cx + dx * d, cy + dy * k)) return true
            return false
        }
        val maxX = (w * 0.10f).toInt()
        val maxY = (h * 0.10f).toInt()
        // only where a frame was really found on both sides of the corner (else it is the drawing)
        repeat(60) {
            var moved = false
            val corners = listOf(
                cornerInk(l, t, 1, 1) to intArrayOf(0, 2), cornerInk(w - 1 - r, t, -1, 1) to intArrayOf(1, 2),
                cornerInk(l, h - 1 - bt, 1, -1) to intArrayOf(0, 3), cornerInk(w - 1 - r, h - 1 - bt, -1, -1) to intArrayOf(1, 3),
            )
            for ((dirty, sides) in corners) if (dirty && frame[sides[0]] && frame[sides[1]]) for (sd in sides) when (sd) {
                0 -> if (l < maxX) { l++; moved = true }
                1 -> if (r < maxX) { r++; moved = true }
                2 -> if (t < maxY) { t++; moved = true }
                3 -> if (bt < maxY) { bt++; moved = true }
            }
            if (!moved) return@repeat
        }
        if (w - l - r < w / 2 || h - t - bt < h / 2) return b
        return Bitmap.createBitmap(b, l, t, w - l - r, h - t - bt)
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

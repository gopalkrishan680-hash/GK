package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Offline background removal for AI images (no internet, no key).
 *
 * AI images for doodle boards are asked for "one subject on a plain white background".
 * This finds that background colour from the image border, flood-fills it from the edges,
 * also clears enclosed background holes (between arms, inside handles…), softens the edge,
 * removes the background tint from edge pixels and crops to the subject.
 *
 * If the image is a full scene (sky, room…) nothing is cut: it gets soft rounded corners instead,
 * so it still sits nicely on the board like a card.
 */
object Cutout {

    class Result(val bitmap: Bitmap, val cut: Boolean)

    fun process(src: Bitmap): Result {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        val bg = backgroundColor(px, w, h) ?: return Result(card(src), false)
        val (br, bgG, bb) = bg
        val tol = bg.tolerance

        fun dist(c: Int): Float {
            val dr = ((c shr 16) and 255) - br
            val dg = ((c shr 8) and 255) - bgG
            val db = (c and 255) - bb
            return sqrt((dr * dr + dg * dg + db * db).toFloat())
        }

        // 1) Flood fill the background from the whole border
        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var qh = 0
        var qt = 0
        fun seed(i: Int) { if (!isBg[i] && dist(px[i]) < tol) { isBg[i] = true; queue[qt++] = i } }
        for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
        for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
        while (qh < qt) {
            val i = queue[qh++]
            val x = i % w
            val y = i / w
            if (x > 0) seed(i - 1)
            if (x < w - 1) seed(i + 1)
            if (y > 0) seed(i - w)
            if (y < h - 1) seed(i + w)
        }

        // 2) Enclosed holes: big patches of almost exactly the background colour
        val holeTol = tol * 0.55f
        val minHole = (w * h * 0.002f).toInt().coerceAtLeast(30)
        val seen = BooleanArray(w * h)
        for (start in 0 until w * h) {
            if (isBg[start] || seen[start] || dist(px[start]) >= holeTol) continue
            qh = 0; qt = 0
            queue[qt++] = start; seen[start] = true
            while (qh < qt) {
                val i = queue[qh++]
                val x = i % w
                val y = i / w
                fun add(j: Int) { if (!isBg[j] && !seen[j] && dist(px[j]) < holeTol) { seen[j] = true; queue[qt++] = j } }
                if (x > 0) add(i - 1)
                if (x < w - 1) add(i + 1)
                if (y > 0) add(i - w)
                if (y < h - 1) add(i + w)
            }
            if (qt >= minHole) for (k in 0 until qt) isBg[queue[k]] = true
        }

        var removed = 0
        for (b in isBg) if (b) removed++
        // Almost nothing (or everything) removed → it is a full scene, not an object
        if (removed < w * h * 0.06f || removed > w * h * 0.985f) return Result(card(src), false)

        // 3) Soft alpha: 3x3 average of the foreground mask, then a tiny erosion of halos
        val alpha = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx
                val yy = y + dy
                if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
                n++
                if (!isBg[yy * w + xx]) s++
            }
            val a = s / n.toFloat()
            alpha[y * w + x] = ((a - 0.15f) / 0.85f).coerceIn(0f, 1f)
        }

        // 4) Remove the background tint from soft edge pixels (no white fringe on paper)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (i in 0 until w * h) {
            val a = alpha[i]
            if (a <= 0f) { px[i] = 0; continue }
            val c = px[i]
            var r = (c shr 16) and 255
            var g = (c shr 8) and 255
            var b = c and 255
            if (a < 1f) {
                r = ((r - br * (1 - a)) / a).toInt().coerceIn(0, 255)
                g = ((g - bgG * (1 - a)) / a).toInt().coerceIn(0, 255)
                b = ((b - bb * (1 - a)) / a).toInt().coerceIn(0, 255)
            }
            px[i] = ((a * 255).toInt() shl 24) or (r shl 16) or (g shl 8) or b
            if (a > 0.12f) {
                val x = i % w
                val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < minX) return Result(card(src), false)

        // 5) Crop to the subject with a little margin
        val pad = (max(maxX - minX, maxY - minY) * 0.04f).toInt() + 2
        val x0 = max(0, minX - pad)
        val y0 = max(0, minY - pad)
        val x1 = min(w - 1, maxX + pad)
        val y1 = min(h - 1, maxY + pad)
        val cw = x1 - x0 + 1
        val ch = y1 - y0 + 1
        val out = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        out.setPixels(px, y0 * w + x0, w, 0, 0, cw, ch)
        return Result(out, true)
    }

    private class Bg(val r: Int, val g: Int, val b: Int, val tolerance: Float) {
        operator fun component1() = r
        operator fun component2() = g
        operator fun component3() = b
    }

    /**
     * Background colour = median of the border pixels, if the border is mostly that one plain colour
     * and it looks like a "studio" background (light or dark), not a sky or a room.
     */
    private fun backgroundColor(px: IntArray, w: Int, h: Int): Bg? {
        val border = ArrayList<Int>(2 * (w + h))
        val step = max(1, (w + h) / 400)
        for (x in 0 until w step step) { border.add(px[x]); border.add(px[(h - 1) * w + x]) }
        for (y in 0 until h step step) { border.add(px[y * w]); border.add(px[y * w + w - 1]) }
        // also a 2px inset ring (AI images sometimes have a thin dark edge)
        if (w > 8 && h > 8) {
            for (x in 2 until w - 2 step step) { border.add(px[2 * w + x]); border.add(px[(h - 3) * w + x]) }
            for (y in 2 until h - 2 step step) { border.add(px[y * w + 2]); border.add(px[y * w + w - 3]) }
        }
        fun med(shift: Int): Int {
            val v = border.map { (it shr shift) and 255 }.sorted()
            return v[v.size / 2]
        }
        val r = med(16)
        val g = med(8)
        val b = med(0)
        var close = 0
        var sq = 0.0
        for (c in border) {
            val dr = ((c shr 16) and 255) - r
            val dg = ((c shr 8) and 255) - g
            val db = (c and 255) - b
            val d = sqrt((dr * dr + dg * dg + db * db).toDouble())
            if (d < 40) { close++; sq += d * d }
        }
        val uniform = close / border.size.toFloat()
        val luma = 0.299f * r + 0.587f * g + 0.114f * b
        val sat = max(r, max(g, b)) - min(r, min(g, b))
        val studio = (luma > 185f && sat < 60) || luma < 45f
        val std = if (close > 0) sqrt(sq / close).toFloat() else 0f
        // green screen (character pictures are asked on #00B140): flat, clearly green, even if the subject covers part of the border
        val chroma = g > r + 60 && g > b + 40 && std < 14f && uniform >= 0.55f
        if (chroma) return Bg(r, g, b, (34f + 2.2f * std).coerceIn(34f, 60f))
        if (uniform < 0.6f || (!studio && uniform < 0.93f)) return croppedOnWhite(px, w, h, border)
        return Bg(r, g, b, (26f + 2.2f * std).coerceIn(26f, 58f))
    }

    /**
     * Drawing on white whose subject runs off the image edges (a blanket off the bottom, a crowd
     * along the lower edge): the border is then mostly *subject*, so the median is not the background.
     * If a good part of the border (and at least two corners) is still clean studio white, that white
     * is the background. Real scenes rarely have a clean, flat near-white border plus white corners.
     */
    private fun croppedOnWhite(px: IntArray, w: Int, h: Int, border: List<Int>): Bg? {
        fun light(c: Int): Boolean {
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            return l > 212f && max(r, max(g, b)) - min(r, min(g, b)) < 32
        }
        val white = border.filter { light(it) }
        if (white.size < border.size * 0.28f) return null
        // corners: a small patch in each, mostly light
        val pw = max(3, min(w, h) / 30)
        var corners = 0
        for ((cx, cy) in listOf(0 to 0, w - pw to 0, 0 to h - pw, w - pw to h - pw)) {
            var n = 0
            var t = 0
            for (y in cy until cy + pw) for (x in cx until cx + pw) { t++; if (light(px[y * w + x])) n++ }
            if (n >= t * 0.8f) corners++
        }
        if (corners < 2) return null
        fun med(shift: Int): Int {
            val v = white.map { (it shr shift) and 255 }.sorted()
            return v[v.size / 2]
        }
        val r = med(16)
        val g = med(8)
        val b = med(0)
        var sq = 0.0
        for (c in white) {
            val dr = ((c shr 16) and 255) - r
            val dg = ((c shr 8) and 255) - g
            val db = (c and 255) - b
            sq += (dr * dr + dg * dg + db * db).toDouble()
        }
        val std = sqrt(sq / white.size).toFloat()
        if (std > 14f) return null // textured light area (cloud, wall), not a flat studio white
        return Bg(r, g, b, (26f + 2.2f * std).coerceIn(26f, 50f))
    }

    /** Full scene → soft rounded card so it still looks good on the paper. */
    fun card(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = min(src.width, src.height) * 0.06f
        c.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    /** Transparent pixels → white, so line extraction only sees the subject's own lines. */
    fun onWhite(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(src, 0f, 0f, null)
        return out
    }
}

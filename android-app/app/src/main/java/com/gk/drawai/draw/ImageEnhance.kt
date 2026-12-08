package com.gk.drawai.draw

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Makes small pictures (grid panels, small AI images) look crisp in a 1080p video:
 * enlarges them in gentle 2x steps and then sharpens edges (unsharp mask). Flat areas and
 * fine noise are left alone, so JPEG blocks and grain are not made worse.
 */
object ImageEnhance {
    /** Pictures at least this big (longer side) are left as they are. */
    const val MIN_SIDE = 1200
    private const val TARGET = 1440

    fun needs(b: Bitmap) = max(b.width, b.height) < MIN_SIDE

    fun enhance(src: Bitmap): Bitmap {
        if (!needs(src)) return src
        val scale = TARGET.toFloat() / max(src.width, src.height)
        val tw = (src.width * scale).roundToInt()
        val th = (src.height * scale).roundToInt()
        var cur = src
        while (cur.width * 2 < tw) {
            val n = Bitmap.createScaledBitmap(cur, cur.width * 2, cur.height * 2, true)
            if (cur !== src) cur.recycle()
            cur = n
        }
        val up = Bitmap.createScaledBitmap(cur, tw, th, true)
        if (cur !== src && cur !== up) cur.recycle()
        // the more it was enlarged, the more it needs sharpening
        val amount = (0.5f + 0.32f * (scale - 1f)).coerceIn(0.5f, 1.4f)
        return sharpen(up, amount, radius = if (scale > 2.2f) 2 else 1)
    }

    /** Unsharp mask: out = in + amount * (in - blur), only where the difference is a real edge. */
    fun sharpen(b: Bitmap, amount: Float, radius: Int = 1, threshold: Int = 4): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val blur = boxBlur(boxBlur(px, w, h, radius), w, h, radius)
        val out = IntArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val bl = blur[i]
            var o = c and 0xFF000000.toInt()
            for (sh in intArrayOf(16, 8, 0)) {
                val v = (c shr sh) and 255
                val d = v - ((bl shr sh) and 255)
                val nv = if (abs(d) < threshold) v else (v + amount * d).roundToInt().coerceIn(0, 255)
                o = o or (nv shl sh)
            }
            out[i] = o
        }
        val r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        r.setPixels(out, 0, w, 0, 0, w, h)
        if (r !== b) b.recycle()
        return r
    }

    /** Separable box blur on RGB (alpha kept). */
    private fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val tmp = IntArray(src.size)
        val out = IntArray(src.size)
        val d = 2 * r + 1
        for (y in 0 until h) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val c = src[y * w + k.coerceIn(0, w - 1)]; sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255 }
            for (x in 0 until w) {
                tmp[y * w + x] = (src[y * w + x] and 0xFF000000.toInt()) or ((sr / d) shl 16) or ((sg / d) shl 8) or (sb / d)
                val a = src[y * w + max(0, x - r)]
                val b = src[y * w + min(w - 1, x + r + 1)]
                sr += ((b shr 16) and 255) - ((a shr 16) and 255)
                sg += ((b shr 8) and 255) - ((a shr 8) and 255)
                sb += (b and 255) - (a and 255)
            }
        }
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val c = tmp[k.coerceIn(0, h - 1) * w + x]; sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255 }
            for (y in 0 until h) {
                out[y * w + x] = (tmp[y * w + x] and 0xFF000000.toInt()) or ((sr / d) shl 16) or ((sg / d) shl 8) or (sb / d)
                val a = tmp[max(0, y - r) * w + x]
                val b = tmp[min(h - 1, y + r + 1) * w + x]
                sr += ((b shr 16) and 255) - ((a shr 16) and 255)
                sg += ((b shr 8) and 255) - ((a shr 8) and 255)
                sb += (b and 255) - (a and 255)
            }
        }
        return out
    }
}

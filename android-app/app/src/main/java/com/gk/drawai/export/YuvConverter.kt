package com.gk.drawai.export

import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

/**
 * ARGB → YUV 4:2:0 (BT.601, video range) for the video encoder, for any plane layout
 * (I420, NV12, NV21: whatever rowStride / pixelStride the encoder gives).
 *
 * Same numbers as before (same picture), only faster: no allocations per pixel, whole rows
 * copied at once where the layout allows it, and the frame split into bands on several cores.
 */
object YuvConverter {
    class Plane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)

    /** Converts [argb] (w×h) into the three planes. With [pool], bands run in parallel. */
    fun convert(argb: IntArray, w: Int, h: Int, y: Plane, u: Plane, v: Plane, pool: ExecutorService? = null, bands: Int = 1) {
        val rows = h / 2 // chroma rows; every band does 2 luma rows per chroma row
        val n = if (pool == null) 1 else bands.coerceIn(1, maxOf(1, rows))
        if (n == 1) {
            band(argb, w, h, y, u, v, 0, rows)
            return
        }
        val jobs = ArrayList<Future<*>>(n)
        for (k in 0 until n) {
            val j0 = rows * k / n
            val j1 = rows * (k + 1) / n
            jobs.add(pool!!.submit { band(argb, w, h, y, u, v, j0, j1) })
        }
        for (f in jobs) f.get()
    }

    private fun band(argb: IntArray, w: Int, h: Int, yP: Plane, uP: Plane, vP: Plane, j0: Int, j1: Int) {
        // own views: bulk puts move the position, so every thread needs its own
        val yBuf = yP.buffer.duplicate()
        val uBuf = uP.buffer.duplicate()
        val vBuf = vP.buffer.duplicate()
        val cw = w / 2
        val row = ByteArray(w)
        val uRow = ByteArray(cw)
        val vRow = ByteArray(cw)
        for (j in j0 until j1) {
            // two luma rows
            for (dy in 0..1) {
                val yy = 2 * j + dy
                if (yy >= h) break
                val base = yy * w
                for (i in 0 until w) {
                    val c = argb[base + i]
                    val r = (c shr 16) and 255
                    val g = (c shr 8) and 255
                    val b = c and 255
                    row[i] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
                }
                put(yBuf, yy * yP.rowStride, yP.pixelStride, row, w)
            }
            // one chroma row: average of each 2x2 block
            val i0 = 2 * j * w
            for (i in 0 until cw) {
                val a = i0 + 2 * i
                val c0 = argb[a]
                val c1 = argb[a + 1]
                val c2 = argb[a + w]
                val c3 = argb[a + w + 1]
                val r = (((c0 shr 16) and 255) + ((c1 shr 16) and 255) + ((c2 shr 16) and 255) + ((c3 shr 16) and 255)) shr 2
                val g = (((c0 shr 8) and 255) + ((c1 shr 8) and 255) + ((c2 shr 8) and 255) + ((c3 shr 8) and 255)) shr 2
                val b = ((c0 and 255) + (c1 and 255) + (c2 and 255) + (c3 and 255)) shr 2
                uRow[i] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte()
                vRow[i] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte()
            }
            put(uBuf, j * uP.rowStride, uP.pixelStride, uRow, cw)
            put(vBuf, j * vP.rowStride, vP.pixelStride, vRow, cw)
        }
    }

    private fun put(buf: ByteBuffer, start: Int, pixelStride: Int, src: ByteArray, n: Int) {
        if (pixelStride == 1) {
            buf.position(start)
            buf.put(src, 0, n)
        } else {
            var p = start
            for (i in 0 until n) { buf.put(p, src[i]); p += pixelStride }
        }
    }
}

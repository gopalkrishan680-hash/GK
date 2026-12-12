package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.draw.SceneAsset
import com.gk.drawai.export.YuvConverter
import com.gk.drawai.model.BoardTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportSpeedTest {
    /** The previous converter, kept here to prove the new one gives the very same bytes. */
    private fun oldConvert(argb: IntArray, w: Int, h: Int, y: YuvConverter.Plane, u: YuvConverter.Plane, v: YuvConverter.Plane) {
        val yBuf = y.buffer; val row = ByteArray(w)
        for (j in 0 until h) {
            val base = j * w
            for (i in 0 until w) {
                val c = argb[base + i]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                row[i] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
            }
            if (y.pixelStride == 1) { yBuf.position(j * y.rowStride); yBuf.put(row, 0, w) }
            else for (i in 0 until w) yBuf.put(j * y.rowStride + i * y.pixelStride, row[i])
        }
        for (j in 0 until h / 2) for (i in 0 until w / 2) {
            val i0 = (2 * j) * w + 2 * i
            var r = 0; var g = 0; var b = 0
            for (k in intArrayOf(i0, i0 + 1, i0 + w, i0 + w + 1)) {
                val c = argb[k]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255
            }
            r = r shr 2; g = g shr 2; b = b shr 2
            u.buffer.put(j * u.rowStride + i * u.pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
            v.buffer.put(j * v.rowStride + i * v.pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
        }
    }

    /** I420 (separate planes) or NV12 (U and V interleaved in one buffer). */
    private fun planes(w: Int, h: Int, nv12: Boolean): Triple<YuvConverter.Plane, YuvConverter.Plane, YuvConverter.Plane> {
        val all = ByteBuffer.allocateDirect(w * h * 3 / 2)
        fun slice(off: Int, len: Int): ByteBuffer { val d = all.duplicate(); d.position(off); d.limit(off + len); return d.slice() }
        val y = YuvConverter.Plane(slice(0, w * h), w, 1)
        return if (nv12) Triple(y, YuvConverter.Plane(slice(w * h, w * h / 2), w, 2), YuvConverter.Plane(slice(w * h + 1, w * h / 2 - 1), w, 2))
        else Triple(y, YuvConverter.Plane(slice(w * h, w * h / 4), w / 2, 1), YuvConverter.Plane(slice(w * h * 5 / 4, w * h / 4), w / 2, 1))
    }

    private fun bytes(p: Triple<YuvConverter.Plane, YuvConverter.Plane, YuvConverter.Plane>, w: Int, h: Int): ByteArray {
        // planes share one buffer: read it back from the Y slice's parent region
        val out = ByteArray(w * h * 3 / 2)
        val y = p.first.buffer.duplicate(); y.clear(); y.get(out, 0, w * h)
        val u = p.second.buffer.duplicate(); u.clear(); val v = p.third.buffer.duplicate(); v.clear()
        val ub = ByteArray(u.remaining()); u.get(ub); val vb = ByteArray(v.remaining()); v.get(vb)
        System.arraycopy(ub, 0, out, w * h, ub.size)
        // in NV12 the V slice overlaps U; in I420 it follows it
        if (p.second.pixelStride == 1) System.arraycopy(vb, 0, out, w * h + ub.size, vb.size)
        return out
    }

    @Test
    fun yuvIsIdenticalAndFaster() {
        val w = 1920; val h = 1080
        val rnd = Random(5)
        val argb = IntArray(w * h) { (0xFF shl 24) or rnd.nextInt(0xFFFFFF) }
        val pool = Executors.newFixedThreadPool(4)
        for (nv12 in listOf(false, true)) {
            val a = planes(w, h, nv12); val b = planes(w, h, nv12)
            oldConvert(argb, w, h, a.first, a.second, a.third)
            YuvConverter.convert(argb, w, h, b.first, b.second, b.third, pool, 4)
            assertArrayEquals("same bytes nv12=$nv12", bytes(a, w, h), bytes(b, w, h))
            fun time(block: () -> Unit): Double { repeat(3) { block() }; val t0 = System.nanoTime(); repeat(10) { block() }; return (System.nanoTime() - t0) / 1e7 }
            val old = time { oldConvert(argb, w, h, a.first, a.second, a.third) }
            val one = time { YuvConverter.convert(argb, w, h, b.first, b.second, b.third) }
            val par = time { YuvConverter.convert(argb, w, h, b.first, b.second, b.third, pool, 4) }
            println("1080p ${if (nv12) "NV12" else "I420"}: old %.1f ms, new 1 core %.1f ms, new 4 cores %.1f ms per frame".format(old, one, par))
        }
        pool.shutdown()
    }

    /** Where export time goes: image preparation per scene vs drawing per frame. */
    @Test
    fun measureRender() {
        val dir = File(System.getProperty("testStory") ?: return)
        val (p0, store) = StoryRenderTest().story(dir, BoardTheme.PAPER)
        val p = p0.copy(hd1080 = true)
        val comp = FrameComposer(p, 1920, 1080)
        var t0 = System.nanoTime()
        val assets = HashMap<Int, SceneAsset>()
        for (i in 0 until p.scenes.size) assets[i] = comp.loadAsset(store, i)
        val load = (System.nanoTime() - t0) / 1e6 / p.scenes.size
        val frame = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val argb = IntArray(1920 * 1080)
        var n = 0; var draw = 0L; var pix = 0L
        var t = 0L
        while (t < p.videoDurationMs) {
            val a = System.nanoTime(); comp.render(c, t) { assets[it] }; val b = System.nanoTime()
            frame.getPixels(argb, 0, 1920, 0, 0, 1920, 1080); val e = System.nanoTime()
            draw += b - a; pix += e - b; n++; t += 1000L / 30
        }
        println("scenes ${p.scenes.size}: image prep %.0f ms each; frames $n: draw %.1f ms, getPixels %.1f ms per frame".format(load, draw / 1e6 / n, pix / 1e6 / n))
    }

    /** Frames from several parallel composers must look the same as from one, and come faster. */
    @Test
    fun parallelFramesMatch() {
        val dir = File(System.getProperty("testStory") ?: return)
        val (p0, store) = StoryRenderTest().story(dir, BoardTheme.PAPER)
        val p = p0.copy(hd1080 = true)
        val w = 1920; val h = 1080; val fps = 30
        val total = (p.videoDurationMs * fps / 1000).toInt()
        val check = setOf(10, 151, 400, 777, 1200, 1555, 1990, 2000, 2010, total - 3)
        // Robolectric's native graphics must be started on the test thread first (Android does this at boot)
        FrameComposer(p, w, h).let { c ->
            val warm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            c.render(Canvas(warm), 9000L) { i -> c.loadAsset(store, i) }
            c.render(Canvas(warm), p.videoDurationMs - 10) { i -> c.loadAsset(store, i) }
        }
        fun run(workers: Int): Pair<Double, Map<Int, IntArray>> {
            val keep = HashMap<Int, IntArray>()
            val src = com.gk.drawai.export.FrameSource(store, p, w, h, fps, total, workers) { FrameComposer(p, w, h) }.start()
            val t0 = System.nanoTime()
            src.use {
                for (n in 0 until total) {
                    val a = it.frame(n) { false }
                    if (n in check) keep[n] = a.copyOf()
                    it.release(n, a)
                }
            }
            return (System.nanoTime() - t0) / 1e9 to keep
        }
        val (t1, one) = run(1)
        val (t3, three) = run(3)
        println("$total frames 1080p: 1 worker %.1fs, 3 workers %.1fs (%.2fx)".format(t1, t3, t1 / t3))
        for (n in check) {
            val a = one[n]!!; val b = three[n]!!
            var diff = 0L; var big = 0
            for (i in a.indices) {
                val d = kotlin.math.abs((a[i] and 255) - (b[i] and 255)) + kotlin.math.abs(((a[i] shr 8) and 255) - ((b[i] shr 8) and 255)) + kotlin.math.abs(((a[i] shr 16) and 255) - ((b[i] shr 16) and 255))
                diff += d; if (d > 30) big++
            }
            System.getProperty("testOut")?.let { o ->
                for ((name, px) in listOf("one" to a, "three" to b)) {
                    val bm = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
                    java.io.FileOutputStream(File(o, "par_${n}_$name.png")).use { f -> bm.compress(Bitmap.CompressFormat.PNG, 100, f) }
                }
            }
            println("frame $n: mean diff %.3f, pixels clearly different %.3f%%".format(diff / a.size.toDouble(), big * 100.0 / a.size))
            org.junit.Assert.assertTrue("frame $n differs", big < a.size * 0.002)
        }
    }
}

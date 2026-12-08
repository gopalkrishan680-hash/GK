package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.draw.ImageEnhance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageEnhanceTest {
    /** Steepest brightness step across a dark line (higher = crisper). */
    private fun edge(b: Bitmap, y: Int): Int {
        var best = 0
        for (x in 1 until b.width) {
            val a = Color.red(b.getPixel(x - 1, y)); val c = Color.red(b.getPixel(x, y))
            best = maxOf(best, kotlin.math.abs(a - c))
        }
        return best
    }

    @Test
    fun smallPanelsGetBigAndSharp() {
        val src = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 3f; style = Paint.Style.STROKE }
        c.drawCircle(240f, 180f, 120f, p)
        c.drawLine(40f, 40f, 440f, 320f, p)
        val plain = Bitmap.createScaledBitmap(src, 1440, 1080, true)
        val out = ImageEnhance.enhance(src.copy(Bitmap.Config.ARGB_8888, false))
        assertEquals(1440, out.width); assertEquals(1080, out.height)
        val e0 = edge(plain, 540); val e1 = edge(out, 540)
        println("edge step: plain $e0, enhanced $e1")
        assertTrue(e1 > e0 * 1.15f)
        // white stays white (no halos or noise in flat areas)
        assertEquals(Color.WHITE, out.getPixel(20, 1000))
        System.getProperty("testOut")?.let { d -> FileOutputStream(File(d, "enhanced.png")).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // big pictures are left alone
        val big = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
        assertSame(big, ImageEnhance.enhance(big))
    }
}

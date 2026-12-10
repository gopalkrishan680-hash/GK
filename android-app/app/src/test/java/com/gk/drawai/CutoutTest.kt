package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.draw.Cutout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CutoutTest {
    private fun alphaAt(b: Bitmap, fx: Float, fy: Float) = Color.alpha(b.getPixel((b.width * fx).toInt(), (b.height * fy).toInt()))

    /** Synthetic doodle on white: a filled circle with an outline, a ring (hole) and a soft shadow. */
    @Test
    fun cutsObjectOnWhite() {
        val src = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawColor(Color.rgb(252, 252, 250))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(230, 80, 60); c.drawCircle(140f, 200f, 80f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.color = Color.BLACK; c.drawCircle(140f, 200f, 80f, p)
        p.strokeWidth = 26f; p.color = Color.rgb(40, 120, 220); c.drawCircle(300f, 200f, 60f, p) // ring with a white hole
        val r = Cutout.process(src)
        assertTrue(r.cut)
        val b = r.bitmap
        assertTrue("cropped", b.width < 380)
        // find where the source's left/top edge of the objects landed (outer edge at x=56, y=116)
        var left = b.width; var top = b.height
        for (y in 0 until b.height) for (x in 0 until b.width) if (Color.alpha(b.getPixel(x, y)) > 128) {
            if (x < left) left = x; if (y < top) top = y
        }
        val ox = left - 56; val oy = top - 116
        println("cut size ${b.width}x${b.height} offset $ox,$oy")
        assertEquals("circle centre opaque", 255, Color.alpha(b.getPixel(140 + ox, 200 + oy)))
        assertEquals("ring hole removed", 0, Color.alpha(b.getPixel(300 + ox, 200 + oy)))
        assertEquals("corner removed", 0, alphaAt(b, 0.01f, 0.01f))
    }

    /** Subject on white that runs off the bottom and right edges (blanket, crowd…) must still be cut. */
    @Test
    fun cutsSubjectTouchingEdges() {
        val src = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawColor(Color.rgb(251, 250, 248))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // blanket: big blob from the middle off the bottom-right corner
        p.color = Color.rgb(70, 110, 190); c.drawRect(90f, 170f, 400f, 300f, p)
        p.color = Color.rgb(230, 190, 150); c.drawCircle(130f, 150f, 45f, p) // head
        // crowd along the whole bottom edge
        p.color = Color.rgb(200, 60, 60)
        for (i in 0 until 6) c.drawCircle(15f + i * 70f, 290f, 40f, p)
        val r = Cutout.process(src)
        assertTrue("cut", r.cut)
        val b = r.bitmap
        assertEquals("top-left white removed", 0, alphaAt(b, 0.02f, 0.02f))
        assertEquals("blanket kept", 255, alphaAt(b, 0.9f, 0.9f))
    }

    @Test
    fun keepsFullScene() {
        val src = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        val p = Paint()
        for (y in 0 until 300) { p.color = Color.rgb(100 + y / 4, 160, 240 - y / 3); c.drawRect(0f, y.toFloat(), 300f, y + 1f, p) }
        val r = Cutout.process(src)
        assertTrue(!r.cut)
        assertEquals(255, alphaAt(r.bitmap, 0.5f, 0.5f))
    }

    /** Real-looking test images from -DtestDir: writes before/after sheets to -DtestOut. */
    @Test
    fun sampleImages() {
        val dir = File(System.getProperty("testDir") ?: return)
        val out = File(System.getProperty("testOut")!!).apply { mkdirs() }
        val files = dir.listFiles { f -> f.name.endsWith(".jpg") || f.name.endsWith(".png") }!!.sortedBy { it.name }
        val cell = 300
        val sheet = Bitmap.createBitmap(cell * 2, cell * files.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawColor(Color.rgb(253, 251, 245))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        files.forEachIndexed { i, f ->
            val src = BitmapFactory.decodeFile(f.path)
            val r = Cutout.process(src)
            println("${f.name}: cut=${r.cut} ${r.bitmap.width}x${r.bitmap.height}")
            fun put(b: Bitmap, x: Int) {
                val s = minOf(cell / b.width.toFloat(), cell / b.height.toFloat()) * 0.92f
                val m = android.graphics.Matrix().apply { postScale(s, s); postTranslate(x + (cell - b.width * s) / 2, i * cell + (cell - b.height * s) / 2) }
                c.drawBitmap(b, m, paint)
            }
            put(src, 0)
            // checker behind the cut-out half so transparency is visible
            val ck = Paint()
            for (yy in 0 until cell step 20) for (xx in 0 until cell step 20) {
                ck.color = if ((xx + yy) / 20 % 2 == 0) Color.rgb(205, 205, 215) else Color.rgb(240, 240, 245)
                c.drawRect((cell + xx).toFloat(), (i * cell + yy).toFloat(), (cell + xx + 20).toFloat(), (i * cell + yy + 20).toFloat(), ck)
            }
            put(r.bitmap, cell)
            val expectCut = !f.name.startsWith("scene")
            assertEquals(f.name, expectCut, r.cut)
        }
        FileOutputStream(File(out, "cutout_sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

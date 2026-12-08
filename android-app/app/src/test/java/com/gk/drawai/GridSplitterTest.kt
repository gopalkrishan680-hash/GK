package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.ai.Prompts
import com.gk.drawai.draw.GridSplitter
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GridSplitterTest {
    private val colors = intArrayOf(Color.RED, Color.rgb(0, 160, 0), Color.BLUE, Color.rgb(230, 180, 0))

    /** Panel with some detail (stripes) so it isn't uniform. */
    private fun grid(w: Int, h: Int, splitX: Int, splitY: Int, gutter: Int, border: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        val p = Paint()
        val rects = listOf(
            intArrayOf(border, border, splitX - gutter / 2, splitY - gutter / 2),
            intArrayOf(splitX + gutter / 2, border, w - border, splitY - gutter / 2),
            intArrayOf(border, splitY + gutter / 2, splitX - gutter / 2, h - border),
            intArrayOf(splitX + gutter / 2, splitY + gutter / 2, w - border, h - border),
        )
        rects.forEachIndexed { i, r ->
            p.color = colors[i]
            c.drawRect(r[0].toFloat(), r[1].toFloat(), r[2].toFloat(), r[3].toFloat(), p)
            p.color = Color.BLACK
            var x = r[0] + 10 + i * 13
            while (x < r[2] - 10) { c.drawRect(x.toFloat(), (r[1] + 20).toFloat(), (x + 4).toFloat(), (r[3] - 20).toFloat(), p); x += 37 }
        }
        return b
    }

    private fun dominant(b: Bitmap): Int = b.getPixel(b.width / 2 + 2, 15.coerceAtMost(b.height - 1))

    private fun close(a: Int, b: Int) = abs(Color.red(a) - Color.red(b)) < 40 && abs(Color.green(a) - Color.green(b)) < 40 && abs(Color.blue(a) - Color.blue(b)) < 40

    @Test
    fun splitsGridWithGuttersAndBorders() {
        // Uneven split + white gutters + outer border, like real AI output
        val g = grid(1920, 1088, 1000, 520, 24, 18)
        val panels = GridSplitter.split(g)
        assertEquals(4, panels.size)
        val expect = listOf(1000 - 12 - 18 to 520 - 12 - 18, 1920 - 18 - 1012 to 520 - 12 - 18,
            1000 - 12 - 18 to 1088 - 18 - 532, 1920 - 18 - 1012 to 1088 - 18 - 532)
        panels.forEachIndexed { i, b ->
            println("panel $i: ${b.width}x${b.height} expected ~${expect[i]}")
            assertTrue("panel $i width ${b.width}", abs(b.width - expect[i].first) <= 12)
            assertTrue("panel $i height ${b.height}", abs(b.height - expect[i].second) <= 12)
            // no white gutter left on the panel edges
            assertTrue("panel $i colour", close(b.getPixel(3, b.height / 2), colors[i]) || close(b.getPixel(3, b.height / 2), Color.BLACK))
        }
    }

    @Test
    fun splitsGridWithoutGutters() {
        val g = grid(1280, 720, 640, 360, 0, 0)
        val panels = GridSplitter.split(g)
        panels.forEach { println("nogutter ${it.width}x${it.height}"); assertTrue(abs(it.width - 640) <= 8 && abs(it.height - 360) <= 8) }
    }

    @Test
    fun gridPromptHasFourPanels() {
        val p = Project(characterNotes = "Rohan: boy in blue shirt")
        val scenes = listOf(Scene(text = "एक लड़का स्कूल जाता है", startMs = 0, endMs = 1), Scene(text = "He reads a book", startMs = 1, endMs = 2))
        val s = Prompts.gridPrompt(p, scenes)
        assertTrue(s, s.contains("2 columns × 2 rows = 4 equal panels"))
        assertTrue(s, s.contains("Panel 4 (row 2 bottom, right)"))
        val s9 = Prompts.gridPrompt(p.copy(gridLayout = com.gk.drawai.model.GridLayout.G3x3), scenes)
        assertTrue(s9, s9.contains("3 columns × 3 rows = 9 equal panels"))
        assertTrue(s9, s9.contains("Panel 5 (row 2 middle, centre)"))
        assertTrue(s9, s9.contains("Panel 9 (row 3 bottom, right)"))
        assertTrue(s.contains("Rohan"))
        assertTrue(s.contains("एक लड़का"))
    }

    /** cols x rows grid with uneven gutters and an outer border, each panel its own colour. */
    private fun gridN(w: Int, h: Int, cols: Int, rows: Int, gutter: Int, border: Int): Pair<Bitmap, List<IntArray>> {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        val p = Paint()
        val rects = ArrayList<IntArray>()
        // slightly uneven cuts like real AI output
        val xs = (0..cols).map { k -> if (k == 0) border else if (k == cols) w - border else w * k / cols + (if (k % 2 == 0) 9 else -7) }
        val ys = (0..rows).map { k -> if (k == 0) border else if (k == rows) h - border else h * k / rows + (if (k % 2 == 0) -6 else 8) }
        for (r in 0 until rows) for (q in 0 until cols) {
            val rect = intArrayOf(xs[q] + if (q > 0) gutter / 2 else 0, ys[r] + if (r > 0) gutter / 2 else 0,
                xs[q + 1] - if (q < cols - 1) gutter / 2 else 0, ys[r + 1] - if (r < rows - 1) gutter / 2 else 0)
            rects.add(rect)
            val i = r * cols + q
            p.color = Color.HSVToColor(floatArrayOf(i * 360f / (cols * rows), 0.8f, 0.85f))
            c.drawRect(rect[0].toFloat(), rect[1].toFloat(), rect[2].toFloat(), rect[3].toFloat(), p)
            p.color = Color.BLACK
            var x = rect[0] + 8 + i * 5
            while (x < rect[2] - 8) { c.drawRect(x.toFloat(), (rect[1] + 12).toFloat(), (x + 3).toFloat(), (rect[3] - 12).toFloat(), p); x += 29 }
        }
        return b to rects
    }

    @Test
    fun splitsThreeByTwoAndThreeByThree() {
        for ((cols, rows) in listOf(3 to 2, 3 to 3)) {
            val (img, rects) = gridN(1536, if (rows == 3) 1536 else 1024, cols, rows, 20, 14)
            val panels = GridSplitter.split(img, cols, rows)
            assertEquals(cols * rows, panels.size)
            panels.forEachIndexed { i, b ->
                val r = rects[i]
                val ew = r[2] - r[0]; val eh = r[3] - r[1]
                println("${cols}x$rows panel $i: ${b.width}x${b.height} expected ~${ew}x$eh")
                assertTrue("${cols}x$rows panel $i width ${b.width} vs $ew", abs(b.width - ew) <= 14)
                assertTrue("${cols}x$rows panel $i height ${b.height} vs $eh", abs(b.height - eh) <= 14)
                val expect = Color.HSVToColor(floatArrayOf(i * 360f / (cols * rows), 0.8f, 0.85f))
                assertTrue("${cols}x$rows panel $i colour", close(b.getPixel(3, b.height / 2), expect) || close(b.getPixel(3, b.height / 2), Color.BLACK))
            }
        }
    }
}

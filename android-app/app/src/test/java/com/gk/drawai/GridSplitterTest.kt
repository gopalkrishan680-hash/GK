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
        assertTrue(s.contains("2x2 grid"))
        assertTrue(s.contains("Panel 4 (bottom-right)"))
        assertTrue(s.contains("Rohan"))
        assertTrue(s.contains("एक लड़का"))
    }
}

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
            assertTrue("panel $i width ${b.width}", abs(b.width - expect[i].first) <= 12 + expect[i].first / 50)
            assertTrue("panel $i height ${b.height}", abs(b.height - expect[i].second) <= 12 + expect[i].second / 50)
            // no white gutter left on the panel edges
            assertTrue("panel $i colour", close(b.getPixel(3, b.height / 2), colors[i]) || close(b.getPixel(3, b.height / 2), Color.BLACK))
        }
    }

    @Test
    fun splitsGridWithoutGutters() {
        val g = grid(1280, 720, 640, 360, 0, 0)
        val panels = GridSplitter.split(g)
        panels.forEach { println("nogutter ${it.width}x${it.height}"); assertTrue(abs(it.width - 640) <= 8 + 13 && abs(it.height - 360) <= 8 + 8) }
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
                assertTrue("${cols}x$rows panel $i width ${b.width} vs $ew", abs(b.width - ew) <= 14 + ew / 50)
                assertTrue("${cols}x$rows panel $i height ${b.height} vs $eh", abs(b.height - eh) <= 14 + eh / 50)
                val expect = Color.HSVToColor(floatArrayOf(i * 360f / (cols * rows), 0.8f, 0.85f))
                assertTrue("${cols}x$rows panel $i colour", close(b.getPixel(3, b.height / 2), expect) || close(b.getPixel(3, b.height / 2), Color.BLACK))
            }
        }
    }

    /**
     * The hard case seen in real AI grids: each panel has its own dark frame (anti-aliased, round corners,
     * broken in places) inside noisy off-white gutters. No piece of a frame may stay on a panel.
     */
    @Test
    fun framedPanelsLeaveNoBoundary() {
        for ((cols, rows) in listOf(2 to 2, 3 to 2, 3 to 3)) {
            val w = 1536; val h = if (rows == 3) 1536 else 1024
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.drawColor(Color.rgb(246, 245, 241))
            val rnd = java.util.Random(7)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val pw = w / cols; val ph = h / rows
            for (r in 0 until rows) for (q in 0 until cols) {
                val i = r * cols + q
                val x0 = q * pw + 14f + (if (q % 2 == 0) 5 else -4); val y0 = r * ph + 14f + (if (r % 2 == 0) -3 else 6)
                val x1 = (q + 1) * pw - 14f; val y1 = (r + 1) * ph - 14f
                p.style = Paint.Style.FILL
                p.color = Color.HSVToColor(floatArrayOf(i * 360f / (cols * rows), 0.55f, 0.95f))
                c.drawRoundRect(x0, y0, x1, y1, 18f, 18f, p)
                // a black character outline well inside the panel (content must stay)
                p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = Color.BLACK
                c.drawCircle((x0 + x1) / 2, (y0 + y1) / 2, (y1 - y0) / 4, p)
                // the panel frame: dark gray, anti-aliased, slightly broken
                p.strokeWidth = 4.5f; p.color = Color.rgb(40, 40, 44)
                c.drawRoundRect(x0, y0, x1, y1, 18f, 18f, p)
                p.color = Color.rgb(246, 245, 241); p.strokeWidth = 6f
                c.drawLine(x0 + 60, y0, x0 + 75, y0, p)
            }
            // JPEG-like noise everywhere
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            for (k in px.indices) {
                val n = rnd.nextInt(13) - 6
                val v = px[k]
                px[k] = Color.rgb((Color.red(v) + n).coerceIn(0, 255), (Color.green(v) + n).coerceIn(0, 255), (Color.blue(v) + n).coerceIn(0, 255))
            }
            b.setPixels(px, 0, w, 0, 0, w, h)
            val panels = GridSplitter.split(b, cols, rows)
            assertEquals(cols * rows, panels.size)
            panels.forEachIndexed { i, pan ->
                // outer 3-pixel ring must not contain frame ink
                var dark = 0; var total = 0
                for (y in 0 until pan.height) for (x in 0 until pan.width) {
                    if (x in 3 until pan.width - 3 && y in 3 until pan.height - 3) continue
                    total++
                    val v = pan.getPixel(x, y)
                    if (Color.red(v) + Color.green(v) + Color.blue(v) < 3 * 120) dark++
                }
                println("framed ${cols}x$rows panel $i: ${pan.width}x${pan.height}, dark edge px $dark/$total")
                assertTrue("${cols}x$rows panel $i has a boundary: $dark dark edge pixels", dark <= total / 200)
                assertTrue("${cols}x$rows panel $i too small", pan.width > pw * 0.8f && pan.height > ph * 0.8f)
                // the black circle inside is kept
                val mid = pan.getPixel(pan.width / 2, pan.height / 2 - (pan.height / 4))
                assertTrue(Color.red(mid) + Color.green(mid) + Color.blue(mid) < 3 * 140 ||
                    (0 until pan.height).any { y -> val v = pan.getPixel(pan.width / 2, y); Color.red(v) < 60 && y in pan.height / 5 until pan.height * 4 / 5 })
            }
        }
    }

    /**
     * Real AI grids often have no lines at all: drawings on white, with parts (a map's tip, a shoulder,
     * a "?") reaching close to the empty space between panels. Nothing of a drawing may be cut off.
     */
    @Test
    fun whiteBackgroundDrawingsAreNotCut() {
        for ((cols, rows) in listOf(3 to 2, 2 to 2, 3 to 3)) {
            val w = 1672; val h = if (rows == 3) 1400 else 941
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.drawColor(Color.WHITE)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val cw = w / cols; val ch = h / rows
            val colours = ArrayList<Int>()
            for (r in 0 until rows) for (q in 0 until cols) {
                val i = r * cols + q
                val col = Color.HSVToColor(floatArrayOf(i * 360f / (cols * rows), 0.9f, 0.9f))
                colours.add(col)
                p.color = col
                val x0 = q * cw + 60f; val x1 = (q + 1) * cw - 60f
                val y0 = r * ch + 50f; val y1 = (r + 1) * ch - 50f
                c.drawOval(x0 + 40, y0 + 30, x1 - 40, y1 - 30, p)
                // thin parts that reach close to the gap on the left and right (only ~15% of the height)
                c.drawRect(x0, (y0 + y1) / 2 - ch * 0.07f, x0 + 60, (y0 + y1) / 2 + ch * 0.07f, p)
                c.drawRect(x1 - 60, y0 + 20, x1, y0 + 20 + ch * 0.12f, p)
                // a tiny "elbow" almost touching the gap (2% of the height, 15 px from the cell edge)
                if (q < cols - 1) {
                    p.color = Color.rgb(110, 55, 5)
                    c.drawRect(x1, y1 - ch * 0.12f, (q + 1) * cw - 15f, y1 - ch * 0.12f + h * 0.02f, p)
                }
            }
            // how many pixels of each colour the drawing has
            fun count(bmp: Bitmap, col: Int): Int {
                val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                return px.count { close(it, col) && Color.red(it) + Color.green(it) + Color.blue(it) < 3 * 245 }
            }
            val elbow = Color.rgb(110, 55, 5)
            val wantElbows = count(b, elbow)
            val panels = GridSplitter.split(b, cols, rows)
            val gotElbows = panels.sumOf { count(it, elbow) }
            println("white ${cols}x$rows elbows kept ${gotElbows * 100 / wantElbows}%")
            assertTrue("${cols}x$rows elbows cut: $gotElbows of $wantElbows", gotElbows >= wantElbows * 0.97f)
            panels.forEachIndexed { i, pan ->
                val want = count(b, colours[i])
                val got = count(pan, colours[i])
                println("white ${cols}x$rows panel $i: ${pan.width}x${pan.height}, drawing kept ${got * 100 / want}%")
                assertTrue("${cols}x$rows panel $i cut its drawing: $got of $want", got >= want * 0.99f)
            }
        }
    }
}

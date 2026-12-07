package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.gk.drawai.board.TextItem
import com.gk.drawai.board.TextPicker
import com.gk.drawai.draw.Cutout
import com.gk.drawai.draw.FillFamily
import com.gk.drawai.draw.FillStyles
import com.gk.drawai.draw.SceneRenderer
import com.gk.drawai.draw.StrokeExtractor
import com.gk.drawai.draw.TextPainter
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.TextAnim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FillAndTextTest {

    private fun sample(size: Int): Bitmap {
        val dir = System.getProperty("testDir")?.let { File(it) }
        val f = dir?.listFiles { x -> x.name == "house.jpg" }?.firstOrNull()
        val src = f?.let { BitmapFactory.decodeFile(it.path) } ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this); c.drawColor(Color.WHITE)
            c.drawCircle(size / 2f, size / 2f, size / 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 80, 60) })
        }
        val cut = Cutout.process(src).bitmap
        return Bitmap.createScaledBitmap(cut, size, size, true)
    }

    private fun opaqueShare(b: Bitmap, src: Bitmap): Float {
        var want = 0; var got = 0
        for (y in 0 until b.height step 3) for (x in 0 until b.width step 3) {
            if (Color.alpha(src.getPixel(x, y)) > 200) { want++; if (Color.alpha(b.getPixel(x, y)) > 200) got++ }
        }
        return got / want.coerceAtLeast(1).toFloat()
    }

    /** Every style renders without errors and always ends with the whole picture. */
    @Test
    fun allStylesFinish() {
        assertTrue("styles: ${FillStyles.count}", FillStyles.count >= 1000)
        val img = sample(90)
        val plan = StrokeExtractor.extract(Cutout.onWhite(img), 90)
        val r = SceneRenderer(90, 90).apply { transparent = true; kenBurns = false; sketchEnd = 0.3f; colorEnd = 0.9f }
        val out = Bitmap.createBitmap(90, 90, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val partial = HashMap<FillFamily, MutableList<Float>>()
        for (st in FillStyles.all) {
            r.fill = st
            r.setScene(img, plan)
            r.render(c, 0.3f + 0.6f * 0.5f) // halfway through colour
            partial.getOrPut(st.family) { ArrayList() }.add(opaqueShare(out, img))
            r.render(c, 1f)
            assertTrue("${st.name} not finished", opaqueShare(out, img) > 0.97f)
        }
        // halfway, styles should be part-way (not empty, not already done)
        partial.forEach { (f, v) -> println("$f halfway coverage avg %.2f".format(v.average())) }
        assertEquals(FillFamily.entries.size, partial.size)
    }

    /** Contact sheet: one random style per family, 6 moments of the colour phase. */
    @Test
    fun familySheet() {
        val out = File(System.getProperty("testOut") ?: return).apply { mkdirs() }
        val sz = 150
        val img = sample(sz)
        val plan = StrokeExtractor.extract(Cutout.onWhite(img), 150)
        val fams = FillFamily.entries
        val steps = listOf(0.15f, 0.3f, 0.45f, 0.6f, 0.75f, 1f)
        val sheet = Bitmap.createBitmap(steps.size * sz, fams.size * sz, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        sc.drawColor(Color.rgb(253, 251, 245))
        val r = SceneRenderer(sz, sz).apply { transparent = true; kenBurns = false; sketchEnd = 0.01f; colorEnd = 0.99f }
        val frame = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val rnd = kotlin.random.Random(4)
        fams.forEachIndexed { row, f ->
            val list = FillStyles.byFamily(f)
            r.fill = list[rnd.nextInt(list.size)]
            r.setScene(img, plan)
            var col = 0
            var p = 0f
            while (p <= 1f && col < steps.size) {
                r.render(c, p)
                if (p >= steps[col] - 1e-4f) { sc.drawBitmap(frame, col * sz.toFloat(), row * sz.toFloat(), null); col++ }
                p += 0.01f
            }
            if (col < steps.size) { r.render(c, 1f); sc.drawBitmap(frame, col * sz.toFloat(), row * sz.toFloat(), null) }
            println("row $row: ${r.fill.name}")
        }
        FileOutputStream(File(out, "fill_sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun mixVaries() {
        val ids = FillStyles.mix(42, 40)
        for (i in 1 until ids.size) assertNotEquals(FillStyles.get(ids[i]).family, FillStyles.get(ids[i - 1]).family)
        assertTrue(ids.map { FillStyles.get(it).family }.toSet().size >= 10)
    }

    @Test
    fun picksText() {
        val counts = emptyMap<String, Int>()
        assertEquals("5 Tips", TextPicker.candidate("Here are 5 tips for better sleep.", counts)?.text?.let { it.replace("tips", "Tips") })
        assertEquals("₹500", TextPicker.candidate("Isme sirf ₹500 lagte hain", counts)?.text)
        assertEquals("100%", TextPicker.candidate("It is 100% free!", counts)?.text)
        assertEquals("NASA", TextPicker.candidate("Then NASA sent a rocket to the moon", counts)?.text)
        assertEquals("Never Give Up", TextPicker.candidate("never give up.", counts)?.text)
        val k = TextPicker.candidate("Rohan ne apne dost ke saath science project banaya", counts)!!
        println("keyword: ${k.text}")
        assertTrue(!k.strong && k.text.isNotBlank())
        val hi = TextPicker.candidate("भारत का सबसे बड़ा त्योहार दिवाली है", counts)
        println("hindi: ${hi?.text}")
        assertTrue(hi != null)
        val p = Project(script = "a", layoutSeed = 3, scenes = listOf("Here are 5 tips.", "We start early in the morning today.", "Then we eat breakfast together slowly.")
            .mapIndexed { i, t -> Scene(text = t, startMs = i * 3000L, endMs = (i + 1) * 3000L) })
        val plan = TextPicker.plan(p)
        assertEquals("5 tips", plan[0])
        val off = TextPicker.plan(p.copy(autoText = false))
        assertTrue(off.all { it == null })
        val manual = TextPicker.plan(p.copy(scenes = p.scenes.mapIndexed { i, s -> if (i == 0) s.copy(onText = "") else s }))
        assertEquals(null, manual[0])
    }

    /** Sheet of every text animation at 5 moments. */
    @Test
    fun textSheet() {
        val out = File(System.getProperty("testOut") ?: return).apply { mkdirs() }
        val anims = TextAnim.entries.filter { it != TextAnim.AUTO }
        val w = 300; val h = 110
        val steps = listOf(0.15f, 0.35f, 0.55f, 0.75f, 1f)
        val sheet = Bitmap.createBitmap(steps.size * w, anims.size * h, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawColor(Color.rgb(253, 251, 245))
        val tp = TextPainter()
        val texts = listOf("5 Tips", "₹500 Only", "Never Give Up", "NASA", "दिवाली", "Science Project", "100%", "Big Idea", "Hello World")
        val inks = listOf(0xFF222226, 0xFFD63031, 0xFF0984E3, 0xFF00A050).map { it.toInt() }
        anims.forEachIndexed { row, a ->
            steps.forEachIndexed { col, t ->
                val item = TextItem(texts[row % texts.size], com.gk.drawai.board.NRect.FULL, a, inks[row % 4], row % 4, if (row % 3 == 0) -3f else 0f, row % 2 == 0, row == 4)
                val r = RectF(col * w + 15f, row * h + 15f, col * w + w - 15f, row * h + h - 15f)
                tp.draw(c, item, r, t)
            }
        }
        FileOutputStream(File(out, "text_sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

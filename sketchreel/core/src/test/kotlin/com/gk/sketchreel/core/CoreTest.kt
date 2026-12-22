package com.gk.sketchreel.core

import java.io.File
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
import kotlin.test.*

class CoreTest {
    private val script = """
        कुरुक्षेत्र का युद्ध खत्म हो चुका था। 36 साल तक पांडवों ने राज किया। फिर एक दिन खबर आई कि कृष्ण नहीं रहे!
        युधिष्ठिर ने मुकुट उतार दिया, और परीक्षित को राजा बना दिया। पांचों भाई और द्रौपदी हिमालय की ओर चल पड़े।
        उनके साथ एक कुत्ता भी था। रास्ते में सबसे पहले द्रौपदी गिरी। भीम ने पूछा, ऐसा क्यों हुआ?
        Version 2.5 ke saath bhi sab theek hai. Phir Sahadev gir gaya.
    """.trimIndent()

    private fun words(s: String) = s.split(Regex("""\s+""")).filter { ScriptSplitter.weight(it) > 0 }

    @Test fun splitKeepsEveryWordInOrder() {
        for (sec in listOf(10.0, 30.0, 60.0, 144.0, null)) {
            assertEquals(words(script), ScriptSplitter.split(script, sec).flatMap { words(it) }, "sec=$sec")
        }
    }

    @Test fun splitGivesRoughlyTargetLength() {
        assertTrue(ScriptSplitter.split(script, 60.0).size in 5..9)
        val oneLong = "shabd ".repeat(120)
        assertTrue(ScriptSplitter.split(oneLong, 60.0).size in 5..9)
        assertTrue(ScriptSplitter.split("  \n । ", null).isEmpty())
    }

    @Test fun decimalNumberIsNotASentenceEnd() {
        assertTrue(ScriptSplitter.sentences("Version 2.5 aaya. Phir gaya.").size == 2)
    }

    @Test fun masterReplyParses() {
        val scenes = listOf(PromptScene("a", SceneKind.CINEMATIC), PromptScene("b", SceneKind.SKETCH), PromptScene("c", SceneKind.SKETCH))
        val r = PromptBuilder.parseReply("Sure!\n**[[1]]** A king\non a hill\n[[3]]: A dog\n[[9]] no\n[[2]]\n", scenes, true)
        assertEquals(setOf(0, 2), r.keys)
        assertTrue(r[0]!!.startsWith("A king\non a hill\nStyle: Photorealistic"))
        assertTrue(r[2]!!.startsWith("A dog\nStyle: Hand-drawn"))
        assertTrue("[[3]] (SKETCH) c" in PromptBuilder.master(scenes, "", true))
    }

    @Test fun cutsLandOnTheRealPauses() {
        // Three sentences of different length; long pauses between them, short ones inside.
        val texts = listOf("a".repeat(60), "b".repeat(100), "c".repeat(40))
        val rms = FloatArray(1000) { 1000f + it % 7 * 100 }        // 20 s
        fun quiet(from: Int, to: Int) { for (i in from / 20 until to / 20) rms[i] = 5f }
        quiet(6400, 7000); quiet(3000, 3200); quiet(11000, 11200); quiet(16500, 17100)
        val cuts = VoiceSync.cuts(texts, 20000, VoiceSync.pauses(rms))
        assertEquals(4, cuts.size)
        assertTrue(cuts[1] in 6400..7000, "${cuts.toList()}")
        assertTrue(cuts[2] in 16500..17100, "${cuts.toList()}")
    }

    @Test fun cutsAlwaysIncrease() {
        val texts = List(17) { "x".repeat(1 + it * 7 % 40) }
        for (total in listOf(500, 9000, 144000)) {
            for (p in listOf(emptyList(), listOf(VoiceSync.Pause(0, 200), VoiceSync.Pause(300, 480)))) {
                val c = VoiceSync.cuts(texts, total, p)
                assertEquals(0, c.first()); assertEquals(total, c.last())
                assertTrue((1 until c.size).all { c[it] > c[it - 1] }, "$total ${c.toList()}")
            }
        }
    }

    @Test fun silentAudioDoesNotCrash() {
        assertTrue(VoiceSync.pauses(FloatArray(100)).isEmpty())
        assertTrue(VoiceSync.pauses(FloatArray(0)).isEmpty())
    }

    @Test fun revealStartsBlankAndEndsComplete() {
        val w = 60; val h = 80
        val px = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            if (x in 10..40 && y in 10..60) (if (x == 10 || x == 40 || y == 10 || y == 60) 0xFF101010.toInt() else 0xFFE03020.toInt()) else -1
        }
        val m = SketchMaps.build(px, w, h)
        for (d in listOf(1.0, 3.0, 9.0, 30.0)) {
            assertContentEquals(IntArray(w * h) { -1 }, compose(px, m, RevealTiming.at(0.0, d)))
            assertContentEquals(px, compose(px, m, RevealTiming.at(d, d)))
        }
        // Halfway through colouring some of the box is red and some still white.
        val mid = compose(px, m, RevealTiming.State(2f, 0.4f))
        assertTrue(px[30 * w + 20] in mid.toList() && -1 in (15..55).map { mid[it * w + 25] })
    }

    @Test fun creamPaperBecomesWhiteButFullBleedPicturesStay() {
        val cream = IntArray(400) { if (it == 210) 0xFF102030.toInt() else 0xFFF5EEDC.toInt() }
        PaperWhite.apply(cream, 20, 20)
        assertEquals(-1, cream[0]); assertTrue((cream[210] and 255) < 60)
        val dark = IntArray(400) { 0xFF405060.toInt() }
        PaperWhite.apply(dark, 20, 20); assertEquals(0xFF405060.toInt(), dark[5])
    }

    @Test fun plainImagesDoNotCrash() {
        SketchMaps.build(IntArray(50 * 50) { -1 }, 50, 50)
        SketchMaps.build(IntArray(51 * 33) { 0xFF000000.toInt() }, 51, 33)
    }

    /** Same maths as the fragment shader in the app. */
    private fun compose(px: IntArray, m: SketchMaps, s: RevealTiming.State): IntArray {
        fun step(t: Float, p: Float): Float {
            val k = ((p - t + RevealTiming.EDGE) / (2 * RevealTiming.EDGE)).coerceIn(0f, 1f); return k * k * (3 - 2 * k)
        }
        fun sample(a: ByteArray, x: Int, y: Int): Float {
            val fx = ((x + .5f) * m.mapWidth / m.width - .5f).coerceIn(0f, m.mapWidth - 1f)
            val fy = ((y + .5f) * m.mapHeight / m.height - .5f).coerceIn(0f, m.mapHeight - 1f)
            val x0 = fx.toInt(); val y0 = fy.toInt(); val x1 = minOf(x0 + 1, m.mapWidth - 1); val y1 = minOf(y0 + 1, m.mapHeight - 1)
            fun v(xx: Int, yy: Int) = (a[yy * m.mapWidth + xx].toInt() and 255) / 255f
            val tx = fx - x0; val ty = fy - y0
            return (v(x0, y0) * (1 - tx) + v(x1, y0) * tx) * (1 - ty) + (v(x0, y1) * (1 - tx) + v(x1, y1) * tx) * ty
        }
        return IntArray(px.size) { i ->
            val x = i % m.width; val y = i / m.width
            val l = 1f - (1f - (m.line[i].toInt() and 255) / 255f) * step(sample(m.lineTime, x, y), s.line)
            val c = step(sample(m.colorTime, x, y), s.color)
            fun ch(sh: Int): Int = (((l * 255f) * (1 - c) + (px[i] shr sh and 255) * c) + .5f).toInt()
            (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }

    /** Not a check: writes contact sheets when -PframesDir and -PpreviewOut are given. */
    @Test fun preview() {
        val dir = System.getProperty("framesDir") ?: return
        val out = File(System.getProperty("previewOut")).apply { mkdirs() }
        File(dir).listFiles()!!.filter { it.extension in listOf("png", "jpg") }.sorted().parallelStream().forEach { f ->
            val src = ImageIO.read(f); val w = src.width; val h = src.height
            val px = src.getRGB(0, 0, w, h, null, 0, w)
            val t0 = System.nanoTime(); val m = SketchMaps.build(px, w, h)
            println("${f.name} ${w}x$h maps ${(System.nanoTime() - t0) / 1_000_000} ms")
            val times = listOf(0.5, 1.0, 1.7, 3.0, 4.2, 5.4, 6.6, 7.6)
            val sheet = BufferedImage(times.size * w / 3, h / 3, BufferedImage.TYPE_INT_RGB)
            times.forEachIndexed { k, t ->
                val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
                img.setRGB(0, 0, w, h, compose(px, m, RevealTiming.at(t, 8.5)), 0, w)
                if (t == 4.2) ImageIO.write(img, "png", File(out, "full_" + f.nameWithoutExtension + ".png"))
                sheet.createGraphics().apply {
                    setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                    drawImage(img.getScaledInstance(w / 3, h / 3, java.awt.Image.SCALE_AREA_AVERAGING), k * w / 3, 0, null)
                }
            }
            ImageIO.write(sheet, "png", File(out, "sheet_" + f.nameWithoutExtension + ".png"))
        }
    }
}

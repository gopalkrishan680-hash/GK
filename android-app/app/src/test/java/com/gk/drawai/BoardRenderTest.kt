package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.gk.drawai.draw.BitmapUtil
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.draw.SceneAsset
import com.gk.drawai.draw.StrokeExtractor
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.youtube.YtTools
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
class BoardRenderTest {
    private fun project(n: Int, perBoard: Int): Project {
        val scenes = (0 until n).map { Scene(text = "Line number ${it + 1} of the story is spoken here", startMs = it * 4000L, endMs = (it + 1) * 4000L) }
        return Project(scenes = scenes, scenesPerBoard = perBoard, cues = scenes.map { Cue(it.startMs, it.endMs, it.text) }, audioDurationMs = n * 4000L)
    }

    @Test
    fun rendersBoards() {
        val input = File(System.getProperty("testImage") ?: return)
        val outDir = File(System.getProperty("testOut")!!).apply { mkdirs() }
        val p = project(8, 4)
        val comp = FrameComposer(p, 960, 540)
        println("slot ${comp.slotW}x${comp.slotH} imageAspect=${p.imageAspect}")
        val base = BitmapUtil.loadCropped(input, comp.slotW, comp.slotH)!!
        // A different hue per scene so we can tell them apart
        val assets = (0 until 8).map { i ->
            val b = Bitmap.createBitmap(comp.slotW, comp.slotH, Bitmap.Config.ARGB_8888)
            val cm = ColorMatrix().apply { setRotate(0, i * 45f) }
            Canvas(b).drawBitmap(base, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
            SceneAsset(b, StrokeExtractor.extract(b))
        }
        val frame = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val times = listOf(1500L, 3900L, 6000L, 10000L, 15900L, 16200L, 18000L, 31900L)
        var t = 0L
        var shot = 0
        // Sequential playback at 30 fps like the real player/exporter
        while (t <= 32000L) {
            comp.render(c, t) { assets[it] }
            if (shot < times.size && t >= times[shot]) {
                FileOutputStream(File(outDir, "board_$shot.png")).use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
                shot++
            }
            t += 33
        }
        assertEquals(times.size, shot)
    }

    @Test
    fun youtubeTools() {
        val p = project(20, 4)
        val ch = YtTools.chapters(p)
        println(ch)
        val lines = ch.lines()
        assertTrue(lines.size >= 3)
        assertTrue(lines[0].startsWith("0:00 "))
        val srt = YtTools.srt(p)
        assertTrue(srt.startsWith("1\n00:00:00,000 --> 00:00:04,000\n"))
        val kit = YtTools.localKit(p.copy(script = "Rohan school jaata hai. Rohan padhai karta hai. School mein masti."))
        assertTrue(kit.title.isNotBlank())
        assertTrue(kit.tags.contains("rohan"))
        val out = System.getProperty("testOut")
        if (out != null) {
            val th = YtTools.thumbnail(null, "Rohan ki kahani", 0xFFFFD600.toInt())
            assertEquals(1280, th.width)
            FileOutputStream(File(out, "thumb.png")).use { th.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

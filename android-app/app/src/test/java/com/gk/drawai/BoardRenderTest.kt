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
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.VisualAnim
import com.gk.drawai.data.ProjectStore
import org.robolectric.RuntimeEnvironment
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
    private fun project(n: Int, perBoard: Int = 4): Project {
        val scenes = (0 until n).map { Scene(text = "Line number ${it + 1} of the story is spoken here", startMs = it * 4000L, endMs = (it + 1) * 4000L) }
        return Project(
            scenes = scenes, maxPerBoard = perBoard, layoutSeed = 11, boardMode = BoardMode.FREE,
            cues = scenes.map { Cue(it.startMs, it.endMs, it.text) }, audioDurationMs = n * 4000L
        )
    }

    /** Renders a free doodle board video with real cut-outs and saves frames as a contact sheet. */
    @Test
    fun rendersBoards() {
        val dir = File(System.getProperty("testDir") ?: return)
        val outDir = File(System.getProperty("testOut")!!).apply { mkdirs() }
        val imgs = dir.listFiles { f -> f.name.endsWith(".jpg") }!!.sortedBy { it.name }
        if (imgs.isEmpty()) return
        val store = ProjectStore(RuntimeEnvironment.getApplication())
        var p = project(10, 5)
        p = p.copy(scenes = p.scenes.mapIndexed { i, s ->
            val name = "img_$i.jpg"
            imgs[i % imgs.size].copyTo(store.file(p, name), overwrite = true)
            s.copy(imageFile = name, anim = if (i == 6) VisualAnim.MORPH else VisualAnim.AUTO)
        })
        val comp = FrameComposer(p, 960, 540)
        comp.boards.forEach { b -> println("board ${b.index}: ${b.transition} " + b.items.joinToString { "s${it.scene}:${it.anim}" }) }
        val cache = HashMap<Int, com.gk.drawai.draw.SceneAsset>()
        val frame = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val shots = ArrayList<Bitmap>()
        val every = 1300L
        var t = 0L
        var next = 500L
        while (t <= p.totalDurationMs) {
            comp.render(c, t) { i -> cache.getOrPut(i) { comp.loadAsset(store, i) } }
            if (t >= next) { shots.add(Bitmap.createScaledBitmap(frame, 320, 180, true)); next += every }
            t += 33
        }
        val cols = 5
        val rows = (shots.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(cols * 324, rows * 184, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        sc.drawColor(android.graphics.Color.DKGRAY)
        shots.forEachIndexed { i, b -> sc.drawBitmap(b, (i % cols) * 324f + 2, (i / cols) * 184f + 2, null) }
        FileOutputStream(File(outDir, "board_sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(File(outDir, "board_last.png")).use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(shots.size > 20)
    }

    @Test
    fun youtubeTools() {
        val p = project(20, 4)
        val ch = com.gk.drawai.youtube.VoxKit.chapters(p)
        println(ch)
        assertTrue(ch.size >= 3)
        assertEquals(0L, ch[0].first)
        assertEquals("Intro", ch[0].second)
        val srt = YtTools.srt(p)
        assertTrue(srt.startsWith("1\n00:00:00,000 --> 00:00:04,000\n"))
        val kit = com.gk.drawai.youtube.VoxKit.quick(p.copy(script = "Rohan school jaata hai. Rohan padhai karta hai. School mein masti."))
        assertTrue(kit.title.isNotBlank())
        assertEquals(3, kit.thumbIdeas.size)
        val out = System.getProperty("testOut")
        if (out != null) {
            val th = com.gk.drawai.youtube.VoxKit.drawThumbnail(null, null, "Rohan ki kahani", "", true, "yellow", "circle")
            assertEquals(1280, th.width)
            FileOutputStream(File(out, "thumb.png")).use { th.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

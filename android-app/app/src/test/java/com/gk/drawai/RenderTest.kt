package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import com.gk.drawai.draw.BitmapUtil
import com.gk.drawai.draw.SceneRenderer
import com.gk.drawai.draw.StrokeExtractor
import com.gk.drawai.draw.FillFamily
import com.gk.drawai.draw.FillStyles
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderTest {
    @Test
    fun rendersDrawingFrames() {
        val input = File(System.getProperty("testImage") ?: return)
        val outDir = File(System.getProperty("testOut")!!).apply { mkdirs() }
        val w = 960; val h = 540
        val bmp = BitmapUtil.loadCropped(input, w, h)!!
        val t0 = System.currentTimeMillis()
        val plan = StrokeExtractor.extract(bmp)
        println("plan: ${plan.strokes.size} strokes, ${plan.totalPoints} points in ${System.currentTimeMillis() - t0} ms")
        assertTrue(plan.totalPoints > 500)
        for (fam in listOf(FillFamily.ROWS, FillFamily.FOLLOW, FillFamily.SPOT, FillFamily.FADE)) {
            val style = FillStyles.byFamily(fam).first()
            val r = SceneRenderer(w, h).apply { fill = style; sketchEnd = 0.5f; colorEnd = 0.88f }
            r.setScene(bmp, plan)
            val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(frame)
            // Sequential frames jaise playback mein
            var f = 0
            val total = 120
            val snaps = setOf(20, 45, 60, 75, 90, 119)
            while (f < total) {
                r.render(c, f / (total - 1f))
                if (f in snaps) FileOutputStream(File(outDir, "${fam.name}_$f.png")).use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
                f++
            }
        }
    }
}

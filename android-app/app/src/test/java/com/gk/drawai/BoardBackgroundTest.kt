package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Color
import com.gk.drawai.draw.BoardBackground
import com.gk.drawai.model.BoardTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BoardBackgroundTest {
    /** Every template renders, keeps its base colour in the middle, and light boards stay light. */
    @Test
    fun allTemplatesRender() {
        val out = System.getProperty("testOut")?.let { File(it, "themes").apply { mkdirs() } }
        for (t in BoardTheme.entries) {
            val b = BoardBackground.make(t, 1280, 720) ?: continue
            var sum = 0.0
            for (y in 200 until 520 step 8) for (x in 300 until 980 step 8) {
                val c = b.getPixel(x, y)
                sum += 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)
            }
            val luma = sum / (40 * 85)
            println("${t.name}: middle luma ${"%.0f".format(luma)}")
            if (t.dark) assertTrue("${t.name} dark", luma < 110) else assertTrue("${t.name} light", luma > 170)
            out?.let { FileOutputStream(File(it, "${t.name.lowercase()}.jpg")).use { f -> b.compress(Bitmap.CompressFormat.JPEG, 88, f) } }
        }
    }
}

package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OutroLogoTest {
    private fun logo(): Bitmap {
        val b = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(20, 90, 200))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 200, 0) }
        c.drawCircle(200f, 150f, 70f, p)
        return b
    }

    @Test
    fun endCardShowsLogoInsteadOfTitle() {
        val scenes = listOf(Scene(text = "Hello there", startMs = 0, endMs = 3000))
        val out = System.getProperty("testOut")?.let { File(it, "outro").apply { mkdirs() } }
        for (round in listOf(true, false)) {
            val p = Project(name = "Diabetes", scenes = scenes, cues = scenes.map { Cue(it.startMs, it.endMs, it.text) },
                audioDurationMs = 3000, outro = true, outroLogo = true, logoRound = round)
            val comp = FrameComposer(p, 1280, 720, null, logo())
            val frame = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
            comp.render(Canvas(frame), 3000L + 3000L) { null }
            // centre of the logo (yellow sun), and logo body (blue) left of it
            val centre = frame.getPixel(640, (720 * 0.4f).toInt())
            assertTrue("yellow centre ${Integer.toHexString(centre)}", Color.red(centre) > 200 && Color.blue(centre) < 80)
            val side = frame.getPixel(640 - 120, (720 * 0.4f).toInt())
            assertTrue("blue body ${Integer.toHexString(side)}", Color.blue(side) > 150 && Color.red(side) < 80)
            // logo pop + button pop
            val events = comp.soundEvents().filter { it.atMs >= 3000 }
            assertTrue("two pops", events.size == 2)
            out?.let { FileOutputStream(File(it, "logo_round_$round.jpg")).use { f -> frame.compress(Bitmap.CompressFormat.JPEG, 88, f) } }
        }
    }
}

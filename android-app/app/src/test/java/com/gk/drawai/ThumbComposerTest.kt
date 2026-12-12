package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.gk.drawai.draw.Cutout
import com.gk.drawai.youtube.ThumbComposer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThumbComposerTest {
    @Test
    fun allLayoutsRender() {
        val story = System.getProperty("testStory")?.let { File(it) }
        val pics = story?.listFiles { f -> f.name.endsWith(".jpg") }?.sortedBy { it.name }?.mapNotNull { BitmapFactory.decodeFile(it.path) } ?: emptyList()
        val chFile = System.getProperty("testDir")?.let { File(it, "p2.png") }?.takeIf { it.exists() }
        val ch = chFile?.let { Cutout.process(BitmapFactory.decodeFile(it.path)).bitmap }
        val specs = listOf(
            ThumbComposer.Spec("HERO", "SUGAR KA SACH", "SACH", leftNote = "250 mg/dL", rightNote = "110 mg/dL", accent = 0xFFFFC400.toInt(), seed = 1),
            ThumbComposer.Spec("VERSUS", "", "", "DAY 1", "DAY 30", "250 SUGAR", "110 SUGAR", 0xFFFFC400.toInt(), 2),
            ThumbComposer.Spec("SIDE", "YEH GALTI MAT KARNA", "GALTI", accent = 0xFFFF1744.toInt(), seed = 3),
            ThumbComposer.Spec("SCREEN", "DIABETES IS EASY", "DIABETES EASY", accent = 0xFF00E5FF.toInt(), seed = 4),
            ThumbComposer.Spec("STATS", "30 DIN CHALLENGE", "", "Weight", "Sugar", "-8 kg", "-40%", 0xFF00E676.toInt(), 5),
            ThumbComposer.Spec("BIGWORD", "SUGAR", "", accent = 0xFFFFC400.toInt(), seed = 6),
        )
        val shots = specs.mapIndexed { i, s ->
            ThumbComposer.compose(s, pics.getOrNull(i % maxOf(1, pics.size)), pics.drop(i + 1).take(2), ch)
        }
        // also without a character
        val bare = ThumbComposer.compose(specs[1], pics.firstOrNull(), pics.drop(1).take(2), null)
        shots.forEach { assertEquals(1280, it.width) }
        val out = System.getProperty("testOut") ?: return
        val all = shots + bare
        val sheet = Bitmap.createBitmap(1280, 360 * ((all.size + 1) / 2), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        all.forEachIndexed { i, b ->
            c.drawBitmap(b, null, RectF((i % 2) * 640f, (i / 2) * 360f, (i % 2) * 640f + 636f, (i / 2) * 360f + 356f), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        FileOutputStream(File(out, "creator_thumbs.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

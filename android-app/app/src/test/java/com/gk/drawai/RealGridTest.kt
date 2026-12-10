package com.gk.drawai

import android.graphics.BitmapFactory
import com.gk.drawai.draw.GridSplitter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Splits a real grid image: -DtestGrid=<png> -DtestGridLayout=3x2 -DtestOut=<dir>. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RealGridTest {
    @Test
    fun splitsRealGrid() {
        val f = File(System.getProperty("testGrid") ?: return)
        val (c, r) = (System.getProperty("testGridLayout") ?: "3x2").split("x").map { it.toInt() }
        val b = BitmapFactory.decodeFile(f.path)
        val out = File(System.getProperty("testOut")!!, "realgrid").apply { deleteRecursively(); mkdirs() }
        GridSplitter.split(b, c, r).forEachIndexed { i, p ->
            println("panel $i: ${p.width}x${p.height}")
            FileOutputStream(File(out, "p$i.png")).use { p.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

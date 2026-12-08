package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.gk.drawai.model.BoardTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Board textures, made in code (same every time for the same size). */
object BoardBackground {

    /** @return the board picture, or null for the plain white board. */
    fun make(theme: BoardTheme, w: Int, h: Int): Bitmap? {
        if (theme == BoardTheme.WHITE) return null
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(theme.paper)
        val rnd = Random(7)
        val u = min(w, h).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (theme) {
            BoardTheme.CHALK -> {
                // chalk dust and old erased smudges
                blotches(c, rnd, w, h, 26, Color.WHITE, 8..20)
                blotches(c, rnd, w, h, 14, Color.BLACK, 10..26)
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                repeat(18) {
                    p.color = Color.argb(6 + rnd.nextInt(8), 255, 255, 255)
                    p.strokeWidth = u * (0.03f + rnd.nextFloat() * 0.05f)
                    val cx = rnd.nextFloat() * w; val cy = rnd.nextFloat() * h; val r = u * (0.08f + rnd.nextFloat() * 0.2f)
                    c.drawArc(cx - r, cy - r * 0.6f, cx + r, cy + r * 0.6f, rnd.nextFloat() * 360f, 80f + rnd.nextFloat() * 160f, false, p)
                }
                grain(c, w, h, 14, true)
            }
            else -> {
                blotches(c, rnd, w, h, 10, Color.rgb(160, 130, 80), 4..9)
                grain(c, w, h, if (theme == BoardTheme.PAPER) 12 else 7, false)
                if (theme == BoardTheme.PAPER) fibres(c, rnd, w, h, u)
                p.style = Paint.Style.STROKE
                when (theme) {
                    BoardTheme.NOTEBOOK -> {
                        val step = h / 18f
                        p.strokeWidth = max(1f, u / 900f)
                        p.color = Color.argb(70, 90, 150, 210)
                        var x = (w % step) / 2
                        while (x < w) { c.drawLine(x, 0f, x, h.toFloat(), p); x += step }
                        var y = (h % step) / 2
                        while (y < h) { c.drawLine(0f, y, w.toFloat(), y, p); y += step }
                    }
                    BoardTheme.LINED -> {
                        val step = h / 14f
                        p.strokeWidth = max(1.2f, u / 700f)
                        p.color = Color.argb(85, 90, 150, 210)
                        var y = step * 1.6f
                        while (y < h) { c.drawLine(0f, y, w.toFloat(), y, p); y += step }
                        p.color = Color.argb(95, 220, 80, 80)
                        val mx = w * 0.075f
                        c.drawLine(mx, 0f, mx, h.toFloat(), p)
                        c.drawLine(mx + p.strokeWidth * 3, 0f, mx + p.strokeWidth * 3, h.toFloat(), p)
                    }
                    else -> {}
                }
            }
        }
        return b
    }

    private fun blotches(c: Canvas, rnd: Random, w: Int, h: Int, n: Int, color: Int, alpha: IntRange) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(n) {
            val cx = rnd.nextFloat() * w; val cy = rnd.nextFloat() * h
            val r = min(w, h) * (0.15f + rnd.nextFloat() * 0.45f)
            val a = alpha.first + rnd.nextInt(alpha.last - alpha.first + 1)
            p.shader = RadialGradient(cx, cy, r, Color.argb(a, Color.red(color), Color.green(color), Color.blue(color)),
                Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
        }
    }

    /** Fine paper / chalk grain: a small noise tile repeated over the board. */
    private fun grain(c: Canvas, w: Int, h: Int, strength: Int, light: Boolean) {
        val n = 192
        val rnd = Random(3)
        val px = IntArray(n * n) {
            val v = rnd.nextInt(strength * 2 + 1) - strength
            if (light) Color.argb(if (v > 0) v * 2 else 0, 255, 255, 255)
            else Color.argb(kotlin.math.abs(v), if (v > 0) 255 else 70, if (v > 0) 255 else 55, if (v > 0) 255 else 30)
        }
        val tile = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    /** A few faint fibres, like real paper. */
    private fun fibres(c: Canvas, rnd: Random, w: Int, h: Int, u: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        repeat(160) {
            p.color = if (rnd.nextBoolean()) Color.argb(14, 120, 95, 60) else Color.argb(22, 255, 255, 255)
            p.strokeWidth = max(1f, u / 1400f)
            val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
            val len = u * (0.01f + rnd.nextFloat() * 0.03f)
            val a = rnd.nextFloat() * 6.28f
            c.drawLine(x, y, x + kotlin.math.cos(a) * len, y + kotlin.math.sin(a) * len, p)
        }
    }
}

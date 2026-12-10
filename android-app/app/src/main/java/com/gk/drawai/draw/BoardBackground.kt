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
            BoardTheme.DOTS -> {
                blotches(c, rnd, w, h, 8, Color.rgb(160, 130, 80), 3..7)
                grain(c, w, h, 6, false)
                val step = h / 22f
                p.color = Color.argb(95, 110, 120, 140)
                val r = max(1.2f, u / 520f)
                var y = (h % step) / 2
                while (y < h) {
                    var x = (w % step) / 2
                    while (x < w) { c.drawCircle(x, y, r, p); x += step }
                    y += step
                }
            }
            BoardTheme.WHITEBOARD -> {
                // ghosts of old erased marker, then glossy light streaks
                blotches(c, rnd, w, h, 10, Color.rgb(120, 140, 170), 3..8)
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                repeat(14) {
                    p.color = Color.argb(7 + rnd.nextInt(7), 70, 90, 130)
                    p.strokeWidth = u * (0.006f + rnd.nextFloat() * 0.01f)
                    val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
                    c.drawLine(x, y, x + u * (0.1f + rnd.nextFloat() * 0.25f), y + (rnd.nextFloat() - 0.5f) * u * 0.06f, p)
                }
                p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
                for ((x0, wd) in listOf(0.18f to 0.22f, 0.5f to 0.08f, 0.62f to 0.14f)) {
                    p.shader = android.graphics.LinearGradient(w * x0, 0f, w * (x0 + wd), 0f,
                        intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)), null, Shader.TileMode.CLAMP)
                    val path = android.graphics.Path().apply {
                        moveTo(w * x0 + h * 0.35f, 0f); lineTo(w * (x0 + wd) + h * 0.35f, 0f)
                        lineTo(w * (x0 + wd) - h * 0.35f, h.toFloat()); lineTo(w * x0 - h * 0.35f, h.toFloat()); close()
                    }
                    c.drawPath(path, p)
                }
                p.shader = null
                grain(c, w, h, 4, false)
            }
            BoardTheme.KRAFT -> {
                blotches(c, rnd, w, h, 22, Color.rgb(120, 80, 35), 8..20)
                blotches(c, rnd, w, h, 10, Color.rgb(255, 235, 200), 8..18)
                grain(c, w, h, 18, false)
                fibres(c, rnd, w, h, u, 420, Color.argb(34, 95, 60, 25))
            }
            BoardTheme.SKETCHBOOK -> {
                blotches(c, rnd, w, h, 10, Color.rgb(160, 130, 80), 4..9)
                grain(c, w, h, 12, false)
                fibres(c, rnd, w, h, u)
                // spiral binding along the top edge
                val hole = u * 0.012f
                val gap = u * 0.045f
                var x = gap
                p.style = Paint.Style.FILL
                while (x < w - gap * 0.5f) {
                    p.color = Color.argb(120, 60, 55, 50); c.drawCircle(x, u * 0.05f, hole, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.007f; p.strokeCap = Paint.Cap.ROUND
                    p.color = Color.argb(200, 120, 125, 135)
                    c.drawArc(x - hole * 1.4f, -u * 0.035f, x + hole * 1.4f, u * 0.05f + hole * 0.4f, 200f, 300f, false, p)
                    p.style = Paint.Style.FILL
                    x += gap
                }
            }
            BoardTheme.PASTEL -> {
                val colors = listOf(Color.rgb(255, 205, 190), Color.rgb(190, 230, 215), Color.rgb(205, 200, 250), Color.rgb(255, 235, 170))
                val spots = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f, 0.55f to -0.1f, 0.4f to 1.1f)
                spots.forEachIndexed { i, (fx, fy) ->
                    val col = colors[i % colors.size]
                    val cx = fx * w + (rnd.nextFloat() - 0.5f) * u * 0.2f
                    val cy = fy * h + (rnd.nextFloat() - 0.5f) * u * 0.2f
                    val r = u * (0.35f + rnd.nextFloat() * 0.2f)
                    p.shader = RadialGradient(cx, cy, r, Color.argb(150, Color.red(col), Color.green(col), Color.blue(col)),
                        Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, r, p)
                }
                p.shader = null
                grain(c, w, h, 6, false)
            }
            BoardTheme.DOODLE -> {
                blotches(c, rnd, w, h, 8, Color.rgb(160, 130, 80), 3..7)
                grain(c, w, h, 7, false)
                doodles(c, rnd, w, h, u)
            }
            BoardTheme.GREEN_BOARD -> {
                blotches(c, rnd, w, h, 24, Color.WHITE, 7..18)
                blotches(c, rnd, w, h, 14, Color.BLACK, 10..24)
                smears(c, rnd, w, h, u, p)
                grain(c, w, h, 14, true)
            }
            BoardTheme.BLUEPRINT -> {
                blotches(c, rnd, w, h, 16, Color.rgb(10, 25, 50), 14..30)
                blotches(c, rnd, w, h, 10, Color.rgb(90, 150, 220), 8..18)
                p.style = Paint.Style.STROKE
                val step = h / 24f
                var i = 0
                var x = (w % step) / 2
                while (x < w) {
                    p.strokeWidth = if (i % 4 == 0) max(1.4f, u / 600f) else max(1f, u / 1100f)
                    p.color = Color.argb(if (i % 4 == 0) 60 else 30, 200, 225, 255)
                    c.drawLine(x, 0f, x, h.toFloat(), p); x += step; i++
                }
                i = 0
                var y = (h % step) / 2
                while (y < h) {
                    p.strokeWidth = if (i % 4 == 0) max(1.4f, u / 600f) else max(1f, u / 1100f)
                    p.color = Color.argb(if (i % 4 == 0) 60 else 30, 200, 225, 255)
                    c.drawLine(0f, y, w.toFloat(), y, p); y += step; i++
                }
                grain(c, w, h, 8, true)
            }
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

    /** Erased chalk smears. */
    private fun smears(c: Canvas, rnd: Random, w: Int, h: Int, u: Float, p: Paint) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        repeat(18) {
            p.color = Color.argb(6 + rnd.nextInt(8), 255, 255, 255)
            p.strokeWidth = u * (0.03f + rnd.nextFloat() * 0.05f)
            val cx = rnd.nextFloat() * w; val cy = rnd.nextFloat() * h; val r = u * (0.08f + rnd.nextFloat() * 0.2f)
            c.drawArc(cx - r, cy - r * 0.6f, cx + r, cy + r * 0.6f, rnd.nextFloat() * 360f, 80f + rnd.nextFloat() * 160f, false, p)
        }
        p.style = Paint.Style.FILL
    }

    /**
     * Faint hand-drawn doodles (stars, swirls, hearts, bulbs, arrows…) along the edges only,
     * so the middle stays clean for the drawings and texts.
     */
    private fun doodles(c: Canvas, rnd: Random, w: Int, h: Int, u: Float) {
        val inks = listOf(Color.rgb(70, 110, 190), Color.rgb(220, 90, 80), Color.rgb(60, 160, 120), Color.rgb(230, 160, 40), Color.rgb(140, 100, 200))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val margin = 0.13f
        var placed = 0
        var tries = 0
        while (placed < 26 && tries < 400) {
            tries++
            val fx = rnd.nextFloat(); val fy = rnd.nextFloat()
            if (fx > margin && fx < 1 - margin && fy > margin * 1.4f && fy < 1 - margin * 1.4f) continue
            placed++
            val cx = fx * w; val cy = fy * h
            val s = u * (0.025f + rnd.nextFloat() * 0.025f)
            val ink = inks[rnd.nextInt(inks.size)]
            p.color = Color.argb(70, Color.red(ink), Color.green(ink), Color.blue(ink))
            p.strokeWidth = max(1.5f, u / 330f)
            val path = android.graphics.Path()
            when (rnd.nextInt(8)) {
                0 -> { // star
                    for (k in 0..10) {
                        val a = -Math.PI / 2 + k * Math.PI / 5
                        val r = if (k % 2 == 0) s else s * 0.45f
                        val x = cx + (kotlin.math.cos(a) * r).toFloat(); val y = cy + (kotlin.math.sin(a) * r).toFloat()
                        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                }
                1 -> { // swirl
                    for (k in 0..40) {
                        val a = k * 0.42f; val r = s * k / 40f
                        val x = cx + kotlin.math.cos(a) * r; val y = cy + kotlin.math.sin(a) * r
                        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                }
                2 -> { // heart
                    path.moveTo(cx, cy + s * 0.8f)
                    path.cubicTo(cx - s * 1.3f, cy - s * 0.1f, cx - s * 0.5f, cy - s * 1.1f, cx, cy - s * 0.35f)
                    path.cubicTo(cx + s * 0.5f, cy - s * 1.1f, cx + s * 1.3f, cy - s * 0.1f, cx, cy + s * 0.8f)
                }
                3 -> { // light bulb
                    path.addCircle(cx, cy - s * 0.2f, s * 0.6f, android.graphics.Path.Direction.CW)
                    path.moveTo(cx - s * 0.3f, cy + s * 0.45f); path.lineTo(cx - s * 0.3f, cy + s * 0.85f); path.lineTo(cx + s * 0.3f, cy + s * 0.85f); path.lineTo(cx + s * 0.3f, cy + s * 0.45f)
                    for (k in 0 until 3) {
                        val a = -Math.PI / 2 + (k - 1) * 0.7
                        path.moveTo(cx + (kotlin.math.cos(a) * s * 0.85f).toFloat(), cy - s * 0.2f + (kotlin.math.sin(a) * s * 0.85f).toFloat())
                        path.lineTo(cx + (kotlin.math.cos(a) * s * 1.2f).toFloat(), cy - s * 0.2f + (kotlin.math.sin(a) * s * 1.2f).toFloat())
                    }
                }
                4 -> { // curvy arrow
                    path.moveTo(cx - s, cy + s * 0.4f)
                    path.quadTo(cx, cy - s, cx + s, cy)
                    path.moveTo(cx + s * 0.55f, cy - s * 0.3f); path.lineTo(cx + s, cy); path.lineTo(cx + s * 0.5f, cy + s * 0.25f)
                }
                5 -> { // sparkle +
                    path.moveTo(cx - s * 0.6f, cy); path.lineTo(cx + s * 0.6f, cy)
                    path.moveTo(cx, cy - s * 0.6f); path.lineTo(cx, cy + s * 0.6f)
                }
                6 -> { // cloud
                    path.addCircle(cx - s * 0.45f, cy, s * 0.4f, android.graphics.Path.Direction.CW)
                    path.addCircle(cx, cy - s * 0.25f, s * 0.5f, android.graphics.Path.Direction.CW)
                    path.addCircle(cx + s * 0.5f, cy, s * 0.38f, android.graphics.Path.Direction.CW)
                }
                else -> { // squiggle
                    path.moveTo(cx - s, cy)
                    for (k in 1..4) path.quadTo(cx - s + (k - 0.5f) * s / 2, cy + if (k % 2 == 0) s * 0.4f else -s * 0.4f, cx - s + k * s / 2, cy)
                }
            }
            c.save(); c.rotate((rnd.nextFloat() - 0.5f) * 40f, cx, cy); c.drawPath(path, p); c.restore()
        }
    }

    /** A few faint fibres, like real paper. */
    private fun fibres(c: Canvas, rnd: Random, w: Int, h: Int, u: Float, count: Int = 160, tint: Int = Color.argb(14, 120, 95, 60)) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        repeat(count) {
            p.color = if (rnd.nextBoolean()) tint else Color.argb(22, 255, 255, 255)
            p.strokeWidth = max(1f, u / 1400f)
            val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
            val len = u * (0.01f + rnd.nextFloat() * 0.03f)
            val a = rnd.nextFloat() * 6.28f
            c.drawLine(x, y, x + kotlin.math.cos(a) * len, y + kotlin.math.sin(a) * len, p)
        }
    }
}

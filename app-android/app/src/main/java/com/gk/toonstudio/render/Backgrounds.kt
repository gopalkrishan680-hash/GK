package com.gk.toonstudio.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Procedural pastel backgrounds. Koi image file nahi chahiye. */
object Backgrounds {
    val all = listOf(
        "pink_hills", "sky_hill", "warm_orange", "purple_dream", "mint_meadow", "inside_body", "night",
        "lab", "courtroom", "news_studio", "classroom", "game_stage", "kitchen", "white",
    )

    /** Har theme ka ek main rang (cards / transitions ke liye). */
    fun accent(theme: String): Int = when (theme) {
        "sky_hill" -> Color.rgb(120, 160, 240)
        "warm_orange" -> Color.rgb(245, 130, 70)
        "purple_dream" -> Color.rgb(150, 110, 220)
        "mint_meadow" -> Color.rgb(70, 190, 150)
        "inside_body" -> Color.rgb(200, 50, 70)
        "night" -> Color.rgb(60, 70, 150)
        "lab" -> Color.rgb(60, 150, 220)
        "courtroom" -> Color.rgb(150, 90, 50)
        "news_studio" -> Color.rgb(30, 90, 200)
        "classroom" -> Color.rgb(60, 130, 90)
        "game_stage" -> Color.rgb(220, 60, 140)
        "kitchen" -> Color.rgb(240, 170, 60)
        "white" -> Color.rgb(90, 110, 160)
        else -> Color.rgb(235, 100, 150)
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun draw(c: Canvas, theme: String, w: Float, h: Float, groundY: Float, t: Float) {
        p.shader = null; p.style = Paint.Style.FILL
        when (theme) {
            "sky_hill" -> {
                grad(c, w, h, Color.rgb(204, 214, 250), Color.rgb(250, 214, 232))
                clouds(c, w, h, t, Color.WHITE)
                bigHill(c, w, h, groundY, Color.rgb(240, 140, 160))
            }
            "warm_orange" -> {
                grad(c, w, h, Color.rgb(250, 176, 120), Color.rgb(248, 120, 110))
                rays(c, w, h, t, Color.argb(30, 255, 240, 200))
                hills(c, w, h, groundY, Color.rgb(246, 150, 120), Color.rgb(236, 110, 100), Color.rgb(230, 95, 95))
                blobs(c, w, groundY, h, t, Color.rgb(250, 196, 70))
            }
            "purple_dream" -> {
                grad(c, w, h, Color.rgb(196, 176, 245), Color.rgb(240, 180, 220))
                sparkles(c, w, h, t)
                hills(c, w, h, groundY, Color.rgb(214, 160, 225), Color.rgb(196, 140, 215), Color.rgb(180, 125, 205))
            }
            "mint_meadow" -> {
                grad(c, w, h, Color.rgb(200, 240, 240), Color.rgb(230, 250, 220))
                clouds(c, w, h, t, Color.WHITE)
                hills(c, w, h, groundY, Color.rgb(150, 220, 170), Color.rgb(120, 205, 150), Color.rgb(100, 190, 135))
                flowers(c, w, groundY, h)
            }
            "inside_body" -> {
                grad(c, w, h, Color.rgb(150, 30, 50), Color.rgb(90, 15, 35))
                veins(c, w, h, t)
                floatingCells(c, w, h, t)
                p.color = Color.rgb(120, 25, 45); c.drawRect(0f, groundY, w, h, p)
                p.color = Color.argb(60, 255, 150, 170); c.drawRect(0f, groundY, w, groundY + h * 0.01f, p)
            }
            "night" -> {
                grad(c, w, h, Color.rgb(25, 30, 75), Color.rgb(80, 60, 130))
                stars(c, w, h, t)
                p.color = Color.rgb(255, 245, 210); c.drawCircle(w * 0.82f, h * 0.18f, h * 0.07f, p)
                p.color = Color.rgb(40, 45, 100); c.drawCircle(w * 0.84f, h * 0.165f, h * 0.06f, p)
                hills(c, w, h, groundY, Color.rgb(70, 60, 130), Color.rgb(55, 50, 110), Color.rgb(45, 40, 95))
            }
            "lab" -> {
                grad(c, w, h, Color.rgb(220, 240, 255), Color.rgb(190, 220, 250))
                grid(c, w, groundY, Color.argb(40, 60, 120, 200), h * 0.06f)
                bubbles(c, w, h, groundY, t)
                p.color = Color.rgb(160, 195, 235); c.drawRect(0f, groundY, w, h, p)
                p.color = Color.rgb(140, 175, 220); c.drawRect(0f, groundY, w, groundY + h * 0.015f, p)
            }
            "courtroom" -> {
                grad(c, w, h, Color.rgb(196, 140, 95), Color.rgb(150, 95, 60))
                panels(c, w, groundY, Color.argb(50, 70, 35, 10))
                p.color = Color.rgb(110, 65, 35); c.drawRect(0f, groundY, w, h, p)
                // judge ki bench
                p.color = Color.rgb(120, 70, 40)
                c.drawRoundRect(RectF(w * 0.36f, groundY - h * 0.32f, w * 0.64f, groundY - h * 0.2f), 10f, 10f, p)
                p.color = Color.rgb(250, 210, 90); c.drawCircle(w * 0.5f, groundY - h * 0.26f, h * 0.025f, p)
            }
            "news_studio" -> {
                grad(c, w, h, Color.rgb(20, 50, 130), Color.rgb(10, 25, 70))
                rays(c, w, h, t, Color.argb(22, 120, 180, 255))
                p.color = Color.argb(80, 80, 150, 255)
                for (i in 0..2) {
                    val x = w * (0.12f + i * 0.3f)
                    c.drawRoundRect(RectF(x, h * 0.1f, x + w * 0.16f, h * 0.38f), 12f, 12f, p)
                }
                p.color = Color.rgb(15, 30, 80); c.drawRect(0f, groundY, w, h, p)
                p.color = Color.rgb(230, 50, 60); c.drawRect(0f, groundY, w, groundY + h * 0.012f, p)
            }
            "classroom" -> {
                grad(c, w, h, Color.rgb(250, 236, 200), Color.rgb(240, 220, 180))
                p.color = Color.rgb(140, 90, 50)
                c.drawRoundRect(RectF(w * 0.15f, h * 0.08f, w * 0.85f, h * 0.5f), 14f, 14f, p)
                p.color = Color.rgb(45, 95, 70)
                c.drawRoundRect(RectF(w * 0.165f, h * 0.1f, w * 0.835f, h * 0.48f), 10f, 10f, p)
                p.color = Color.argb(70, 255, 255, 255)
                text.textSize = h * 0.05f; text.color = Color.argb(90, 255, 255, 255)
                c.drawText("A + B = Healthy :)", w * 0.5f, h * 0.3f, text)
                p.color = Color.rgb(200, 150, 100); c.drawRect(0f, groundY, w, h, p)
                planks(c, w, h, groundY)
            }
            "game_stage" -> {
                grad(c, w, h, Color.rgb(70, 20, 90), Color.rgb(160, 40, 110))
                spotlights(c, w, h, groundY, t)
                p.color = Color.rgb(200, 40, 70)
                c.drawRect(0f, 0f, w * 0.08f, groundY, p); c.drawRect(w * 0.92f, 0f, w, groundY, p)
                p.color = Color.rgb(60, 15, 70); c.drawRect(0f, groundY, w, h, p)
                bulbs(c, w, groundY, t)
            }
            "kitchen" -> {
                grad(c, w, h, Color.rgb(255, 244, 220), Color.rgb(250, 228, 196))
                tiles(c, w, groundY, h)
                p.color = Color.rgb(200, 140, 90); c.drawRect(0f, groundY, w, h, p)
                p.color = Color.rgb(230, 175, 120); c.drawRect(0f, groundY, w, groundY + h * 0.03f, p)
            }
            "white" -> {
                grad(c, w, h, Color.rgb(246, 246, 252), Color.rgb(232, 234, 246))
                grid(c, w, h, Color.argb(25, 80, 90, 160), h * 0.08f)
            }
            else -> { // pink_hills
                grad(c, w, h, Color.rgb(250, 200, 215), Color.rgb(245, 170, 190))
                clouds(c, w, h, t, Color.argb(160, 255, 255, 255))
                hills(c, w, h, groundY, Color.rgb(246, 170, 190), Color.rgb(240, 150, 175), Color.rgb(236, 135, 165))
                blobs(c, w, groundY, h, t, Color.rgb(250, 200, 80))
            }
        }
        p.shader = null
    }

    private fun grad(c: Canvas, w: Float, h: Float, top: Int, bottom: Int) {
        // shader paint ke alpha se dim hota hai, isliye pehle poora opaque rang
        p.color = Color.WHITE
        p.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(-w, -h, w * 2, h * 2, p)
        p.shader = null
    }

    private fun clouds(c: Canvas, w: Float, h: Float, t: Float, col: Int) {
        p.color = col
        for (i in 0 until 4) {
            val sp = 6f + i * 3f
            val x = ((w * (0.15f + i * 0.27f) + t * sp) % (w * 1.3f)) - w * 0.15f
            val y = h * (0.08f + (i % 2) * 0.1f)
            val r = h * 0.035f * (1f + (i % 3) * 0.25f)
            c.drawCircle(x, y, r, p); c.drawCircle(x + r * 1.1f, y - r * 0.4f, r * 1.25f, p)
            c.drawCircle(x + r * 2.2f, y, r, p); c.drawRect(x, y - r * 0.2f, x + r * 2.2f, y + r, p)
        }
    }

    private fun bigHill(c: Canvas, w: Float, h: Float, gy: Float, col: Int) {
        p.color = Col.lighten(col, 0.25f)
        c.drawOval(-w * 0.2f, gy - h * 0.08f, w * 0.55f, gy + h * 0.6f, p)
        c.drawOval(w * 0.45f, gy - h * 0.05f, w * 1.2f, gy + h * 0.6f, p)
        p.color = col
        c.drawRect(0f, gy, w, h * 2, p)
        p.color = Col.darken(col, 0.08f)
        val r = Rng(7)
        for (i in 0 until 26) c.drawCircle(r.next() * w, gy + r.next() * (h - gy), h * 0.004f, p)
    }

    private fun hills(c: Canvas, w: Float, h: Float, gy: Float, c1: Int, c2: Int, c3: Int) {
        wave(c, w, h, gy - h * 0.12f, h * 0.05f, 1.3f, 0.3f, c1)
        wave(c, w, h, gy - h * 0.05f, h * 0.04f, 2.1f, 1.7f, c2)
        p.color = c3; c.drawRect(0f, gy, w, h * 2, p)
        // ghaas ke tinke
        p.color = Col.darken(c3, 0.12f)
        val r = Rng(11)
        for (i in 0 until 18) {
            val x = r.next() * w; val y = gy + h * 0.03f + r.next() * (h - gy) * 0.8f
            path.reset(); path.moveTo(x - 6f, y); path.lineTo(x - 2f, y - 10f); path.lineTo(x, y - 3f)
            path.lineTo(x + 3f, y - 12f); path.lineTo(x + 6f, y); path.close()
            c.drawPath(path, p)
        }
    }

    private fun wave(c: Canvas, w: Float, h: Float, base: Float, amp: Float, freq: Float, ph: Float, col: Int) {
        p.color = col
        path.reset(); path.moveTo(0f, h * 2)
        var x = 0f
        val step = w / 40f
        while (x <= w + step) {
            path.lineTo(x, base - amp * sin(x / w * freq * 6.283f + ph))
            x += step
        }
        path.lineTo(w, h * 2); path.close()
        c.drawPath(path, p)
    }

    private fun blobs(c: Canvas, w: Float, gy: Float, h: Float, t: Float, col: Int) {
        val r = Rng(3)
        for (i in 0 until 7) {
            val x = r.next() * w
            val y = gy + (h - gy) * (0.15f + r.next() * 0.6f)
            val s = minOf(w, h) * (0.012f + r.next() * 0.012f) * (1f + 0.04f * sin(t * 2f + i))
            p.color = Col.darken(col, 0.15f)
            for (k in 0 until 4) c.drawCircle(x + cos(k * 1.7f) * s * 1.3f, y + sin(k * 1.7f) * s * 0.6f + s * 0.3f, s, p)
            p.color = col
            for (k in 0 until 4) c.drawCircle(x + cos(k * 1.7f) * s * 1.3f, y + sin(k * 1.7f) * s * 0.6f, s, p)
        }
    }

    private fun flowers(c: Canvas, w: Float, gy: Float, h: Float) {
        val r = Rng(5)
        for (i in 0 until 12) {
            val x = r.next() * w; val y = gy + (h - gy) * (0.1f + r.next() * 0.7f); val s = h * 0.008f
            p.color = listOf(Color.rgb(255, 150, 180), Color.rgb(255, 230, 120), Color.WHITE)[i % 3]
            for (k in 0 until 5) c.drawCircle(x + cos(k * 1.256f) * s * 1.4f, y + sin(k * 1.256f) * s * 1.4f, s, p)
            p.color = Color.rgb(250, 200, 60); c.drawCircle(x, y, s * 0.8f, p)
        }
    }

    private fun rays(c: Canvas, w: Float, h: Float, t: Float, col: Int) {
        p.color = col
        val cx = w * 0.5f; val cy = -h * 0.1f
        for (i in 0 until 9) {
            val a = (i / 9f) * 3.14f + t * 0.05f
            path.reset(); path.moveTo(cx, cy)
            path.lineTo(cx + cos(a) * w * 1.5f, cy + sin(a) * w * 1.5f)
            path.lineTo(cx + cos(a + 0.12f) * w * 1.5f, cy + sin(a + 0.12f) * w * 1.5f); path.close()
            c.drawPath(path, p)
        }
    }

    private fun sparkles(c: Canvas, w: Float, h: Float, t: Float) {
        val r = Rng(21)
        for (i in 0 until 22) {
            val x = r.next() * w; val y = r.next() * h * 0.6f
            val a = 0.5f + 0.5f * sin(t * 2.5f + i * 1.3f)
            p.color = Color.argb((200 * a).toInt(), 255, 255, 255)
            star4(c, x, y, h * 0.008f * (0.6f + a))
        }
    }

    private fun star4(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x, y - s * 2.5f); path.quadTo(x, y, x + s * 2.5f, y); path.quadTo(x, y, x, y + s * 2.5f)
        path.quadTo(x, y, x - s * 2.5f, y); path.quadTo(x, y, x, y - s * 2.5f); path.close(); c.drawPath(path, p)
    }

    private fun stars(c: Canvas, w: Float, h: Float, t: Float) {
        val r = Rng(31)
        for (i in 0 until 60) {
            val a = 0.4f + 0.6f * (0.5f + 0.5f * sin(t * 3f + i))
            p.color = Color.argb((255 * a).toInt(), 255, 255, 230)
            c.drawCircle(r.next() * w, r.next() * h * 0.6f, h * 0.0025f * (1 + i % 3), p)
        }
    }

    private fun veins(c: Canvas, w: Float, h: Float, t: Float) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.color = Color.argb(45, 255, 120, 140); p.strokeWidth = h * 0.02f
        for (i in 0 until 4) {
            path.reset(); path.moveTo(-10f, h * (0.1f + i * 0.17f))
            path.cubicTo(w * 0.3f, h * (0.05f + i * 0.2f) + sin(t + i) * 10f, w * 0.6f, h * (0.25f + i * 0.12f), w + 10f, h * (0.12f + i * 0.16f))
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun floatingCells(c: Canvas, w: Float, h: Float, t: Float) {
        val r = Rng(41)
        for (i in 0 until 14) {
            val sp = 20f + r.next() * 40f
            val x = ((r.next() * w + t * sp) % (w + 80f)) - 40f
            val y = r.next() * h * 0.7f + sin(t + i) * 8f
            val s = h * (0.015f + r.next() * 0.02f)
            p.color = Color.argb(110, 235, 70, 70); c.drawOval(x - s, y - s * 0.7f, x + s, y + s * 0.7f, p)
            p.color = Color.argb(90, 190, 40, 50); c.drawOval(x - s * 0.5f, y - s * 0.3f, x + s * 0.5f, y + s * 0.3f, p)
        }
    }

    private fun grid(c: Canvas, w: Float, bottom: Float, col: Int, step: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = col
        var x = 0f; while (x < w) { c.drawLine(x, 0f, x, bottom, p); x += step }
        var y = 0f; while (y < bottom) { c.drawLine(0f, y, w, y, p); y += step }
        p.style = Paint.Style.FILL
    }

    private fun bubbles(c: Canvas, w: Float, h: Float, gy: Float, t: Float) {
        val r = Rng(51)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f
        for (i in 0 until 14) {
            val sp = 15f + r.next() * 25f
            val x = r.next() * w + sin(t + i) * 10f
            val y = gy - ((r.next() * gy + t * sp) % gy)
            p.color = Color.argb(90, 80, 150, 230)
            c.drawCircle(x, y, h * (0.008f + r.next() * 0.012f), p)
        }
        p.style = Paint.Style.FILL
    }

    private fun panels(c: Canvas, w: Float, gy: Float, col: Int) {
        p.color = col
        var x = w * 0.02f
        while (x < w) { c.drawRoundRect(RectF(x, gy * 0.12f, x + w * 0.1f, gy * 0.85f), 8f, 8f, p); x += w * 0.125f }
    }

    private fun planks(c: Canvas, w: Float, h: Float, gy: Float) {
        p.color = Color.argb(40, 90, 50, 20)
        var y = gy + (h - gy) * 0.25f
        while (y < h) { c.drawRect(0f, y, w, y + 3f, p); y += (h - gy) * 0.25f }
    }

    private fun spotlights(c: Canvas, w: Float, h: Float, gy: Float, t: Float) {
        for (i in 0 until 3) {
            val cx = w * (0.25f + i * 0.25f) + sin(t * 0.8f + i * 2f) * w * 0.05f
            p.color = Color.WHITE
            p.shader = RadialGradient(cx, gy, w * 0.25f, Color.argb(70, 255, 240, 200), Color.argb(0, 255, 240, 200), Shader.TileMode.CLAMP)
            path.reset(); path.moveTo(cx - w * 0.02f, 0f); path.lineTo(cx + w * 0.02f, 0f)
            path.lineTo(cx + w * 0.14f, gy); path.lineTo(cx - w * 0.14f, gy); path.close()
            c.drawPath(path, p)
        }
        p.shader = null
    }

    private fun bulbs(c: Canvas, w: Float, gy: Float, t: Float) {
        var x = w * 0.1f; var i = 0
        while (x < w * 0.9f) {
            val on = ((t * 4f).toInt() + i) % 2 == 0
            p.color = if (on) Color.rgb(255, 230, 120) else Color.rgb(160, 120, 60)
            c.drawCircle(x, gy + 6f, 5f, p); x += w * 0.04f; i++
        }
    }

    private fun tiles(c: Canvas, w: Float, gy: Float, h: Float) {
        p.color = Color.argb(30, 200, 140, 80)
        val s = h * 0.08f
        var y = 0f; var row = 0
        while (y < gy) {
            var x = if (row % 2 == 0) 0f else -s / 2
            while (x < w) { c.drawRoundRect(RectF(x + 2, y + 2, x + s - 2, y + s - 2), 4f, 4f, p); x += s }
            y += s; row++
        }
    }
}

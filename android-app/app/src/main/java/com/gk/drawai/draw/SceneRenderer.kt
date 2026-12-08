package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Ek scene ko "bina haath ke" draw karta hai, progress p (0..1) ke hisaab se:
 *   0 … sketchEnd       : pen se outline lines kheenchi jaati hain
 *   sketchEnd … colorEnd: rang bhara jaata hai (style ke hisaab se)
 *   colorEnd … 1        : poori image, halka sa zoom (Ken Burns)
 * Progress voiceover ke time se aata hai, isliye drawing awaaz ke saath chalti hai.
 * Layers incremental hain — har frame sirf naye hisse draw hote hain.
 */
class SceneRenderer(val outW: Int, val outH: Int) {
    var paperColor = Color.rgb(253, 251, 245)
    /** Colour filling style (one of [FillStyles.all]); set before [setScene]. */
    var fill: FillStyle = FillStyles.DEFAULT
    var sketchEnd = 0.5f
    var colorEnd = 0.9f
    /** Draw on a transparent layer (doodle-board objects) instead of paper. */
    var transparent = false
    /** Gentle zoom at the end (full-screen mode only; boards use the camera instead). */
    var kenBurns = true
    /** Pen colour for the outline. */
    var inkColor = Color.rgb(34, 34, 38)
    /** Outline width as a share of the picture's short side (thicker for small board visuals). */
    var penScale = 0.0045f

    private var color: Bitmap? = null
    private var plan: DrawingPlan? = null

    private val sketch = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val sketchCanvas = Canvas(sketch)
    private val painter = FillPainter(outW, outH)
    private var sketchDrawn = 0

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun setScene(colorBitmap: Bitmap?, drawingPlan: DrawingPlan?) {
        color = colorBitmap
        plan = drawingPlan
        sketch.eraseColor(Color.TRANSPARENT)
        sketchDrawn = 0
        pen.strokeWidth = max(1.6f, min(outW, outH) * penScale)
        pen.color = inkColor
        painter.setup(fill, colorBitmap, drawingPlan)
    }

    private fun smooth(x: Float) = x * x * (3 - 2 * x)

    fun render(canvas: Canvas, p: Float) {
        if (transparent) canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR) else canvas.drawColor(paperColor)
        color ?: return
        val pl = plan
        val sp = (p / sketchEnd).coerceIn(0f, 1f)
        val cp = ((p - sketchEnd) / (colorEnd - sketchEnd)).coerceIn(0f, 1f)
        val hp = ((p - colorEnd) / (1f - colorEnd)).coerceIn(0f, 1f)

        if (pl != null) {
            val target = (smooth(sp) * pl.totalPoints).toInt()
            if (target < sketchDrawn) { sketch.eraseColor(Color.TRANSPARENT); sketchDrawn = 0 }
            if (target > sketchDrawn) {
                drawPoints(pl, sketchCanvas, pen, sketchDrawn, target)
                sketchDrawn = target
            }
        }

        val zoom = if (kenBurns) 1f + 0.04f * smooth(hp) else 1f
        canvas.save()
        canvas.scale(zoom, zoom, outW / 2f, outH / 2f)
        painter.draw(canvas, cp)
        // Outline stays lightly on top of the colour (cartoon look) and softens over time.
        bmpPaint.alpha = (255 - 165 * smooth(cp)).toInt()
        canvas.drawBitmap(sketch, 0f, 0f, bmpPaint)
        bmpPaint.alpha = 255
        canvas.restore()
    }

    private val lineBuf = FloatArray(4096)

    /** Plan ke points [from, to) ko line segments ki tarah draw karo. */
    private fun drawPoints(pl: DrawingPlan, cv: Canvas, paint: Paint, from: Int, to: Int) {
        val sx = outW / pl.w.toFloat()
        val sy = outH / pl.h.toFloat()
        var n = 0
        var g = from
        var s = pl.strokeOf(g)
        while (g < to && s < pl.strokes.size) {
            val stroke = pl.strokes[s]
            val local = g - pl.starts[s]
            val count = stroke.size / 2
            if (local >= count) { s++; continue }
            if (n + 4 > lineBuf.size) { cv.drawLines(lineBuf, 0, n, paint); n = 0 }
            if (local == 0) {
                val x = stroke[0] * sx; val y = stroke[1] * sy
                lineBuf[n++] = x; lineBuf[n++] = y; lineBuf[n++] = x + 0.01f; lineBuf[n++] = y
            } else {
                lineBuf[n++] = stroke[2 * local - 2] * sx; lineBuf[n++] = stroke[2 * local - 1] * sy
                lineBuf[n++] = stroke[2 * local] * sx; lineBuf[n++] = stroke[2 * local + 1] * sy
            }
            g++
        }
        if (n > 0) cv.drawLines(lineBuf, 0, n, paint)
    }
}

/** Neeche subtitle (caption) — voiceover ki current line. */
class CaptionPainter(private val outW: Int, private val outH: Int) {
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = min(outW, outH) / 17f
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 2f, Color.BLACK)
    }
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(165, 0, 0, 0) }
    private var lastText: String? = null
    private var lastWord = -2
    private var layout: StaticLayout? = null
    private val rect = RectF()

    /** @param progress 0..1 through the line → the word being spoken is highlighted; -1 = no highlight. */
    fun draw(canvas: Canvas, text: String?, progress: Float = -1f) {
        if (text.isNullOrBlank()) return
        // which word is being spoken (by letters, like the offline sync)
        val words = Regex("\\S+").findAll(text).toList()
        var word = -1
        if (progress >= 0f && words.isNotEmpty()) {
            val total = words.sumOf { it.value.length }.toFloat()
            var acc = 0f
            word = words.lastIndex
            for ((i, m) in words.withIndex()) { acc += m.value.length; if (acc / total >= progress) { word = i; break } }
        }
        if (text != lastText || word != lastWord) {
            val width = (outW * 0.86f).toInt()
            val styled: CharSequence = if (word >= 0) android.text.SpannableString(text).apply {
                val r = words[word].range
                setSpan(android.text.style.ForegroundColorSpan(Color.rgb(255, 214, 0)), r.first, r.last + 1, 0)
            } else text
            layout = StaticLayout.Builder.obtain(styled, 0, styled.length, tp, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build()
            lastText = text
            lastWord = word
        }
        val l = layout ?: return
        val pad = tp.textSize * 0.45f
        val left = (outW - l.width) / 2f
        val top = outH - l.height - outH * 0.06f
        var lw = 0f
        for (i in 0 until l.lineCount) lw = max(lw, l.getLineWidth(i))
        rect.set(outW / 2f - lw / 2 - pad, top - pad, outW / 2f + lw / 2 + pad, top + l.height + pad)
        canvas.drawRoundRect(rect, pad, pad, bg)
        canvas.save()
        canvas.translate(left, top)
        l.draw(canvas)
        canvas.restore()
    }
}

object BitmapUtil {
    /** File ko decode karke exact outW x outH mein centre-crop karo. */
    fun loadCropped(file: File, outW: Int, outH: Int): Bitmap? {
        if (!file.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (o.outWidth / (sample * 2) >= outW && o.outHeight / (sample * 2) >= outH) sample *= 2
        val src = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val s = max(outW / src.width.toFloat(), outH / src.height.toFloat())
        val m = Matrix().apply {
            postScale(s, s)
            postTranslate((outW - src.width * s) / 2f, (outH - src.height * s) / 2f)
        }
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        return out
    }

    fun clear(canvas: Canvas) = canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
}

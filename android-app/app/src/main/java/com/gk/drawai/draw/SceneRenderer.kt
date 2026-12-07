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
import com.gk.drawai.model.RevealStyle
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
    var style = RevealStyle.SKETCH_BRUSH
    var sketchEnd = 0.5f
    var colorEnd = 0.9f
    /** Draw on a transparent layer (doodle-board objects) instead of paper. */
    var transparent = false
    /** Gentle zoom at the end (full-screen mode only; boards use the camera instead). */
    var kenBurns = true

    private var color: Bitmap? = null
    private var plan: DrawingPlan? = null

    private val sketch = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val sketchCanvas = Canvas(sketch)
    private val colorLayer = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val colorCanvas = Canvas(colorLayer)

    private var sketchDrawn = 0
    private var followDrawn = 0
    private var brushDrawn = 0f

    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.rgb(34, 34, 38)
    }
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    // Zig-zag brush ka raasta (painter jaise line-by-line rang bharta hai)
    private val brushPath: FloatArray
    private val brushCum: FloatArray
    private val brushWidth = outH.coerceAtMost(outW) / 4.2f

    init {
        val pts = ArrayList<Float>()
        val rowGap = brushWidth * 0.62f
        val rows = ((outH + brushWidth) / rowGap).toInt() + 1
        val seg = 24
        for (r in 0 until rows) {
            val baseY = -brushWidth * 0.2f + r * rowGap
            for (k in 0..seg) {
                val t = k / seg.toFloat()
                val tt = if (r % 2 == 0) t else 1 - t
                val x = -brushWidth * 0.4f + tt * (outW + brushWidth * 0.8f)
                val y = baseY + tt * rowGap * 0.35f + sin(tt * 9f + r) * brushWidth * 0.08f
                pts.add(x); pts.add(y)
            }
        }
        brushPath = pts.toFloatArray()
        brushCum = FloatArray(brushPath.size / 2)
        for (i in 1 until brushCum.size) {
            brushCum[i] = brushCum[i - 1] + hypot(
                brushPath[2 * i] - brushPath[2 * i - 2], brushPath[2 * i + 1] - brushPath[2 * i - 1]
            )
        }
    }

    fun setScene(colorBitmap: Bitmap?, drawingPlan: DrawingPlan?) {
        color = colorBitmap
        plan = drawingPlan
        sketch.eraseColor(Color.TRANSPARENT)
        colorLayer.eraseColor(Color.TRANSPARENT)
        sketchDrawn = 0; followDrawn = 0; brushDrawn = 0f
        val sc = drawingPlan?.let { outW / it.w.toFloat() } ?: 1f
        pen.strokeWidth = max(1.6f, sc * 0.95f)
        if (colorBitmap != null) {
            val shader = BitmapShader(colorBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            brush.shader = shader
            fill.shader = shader
        } else {
            brush.shader = null; fill.shader = null
        }
    }

    private fun smooth(x: Float) = x * x * (3 - 2 * x)

    fun render(canvas: Canvas, p: Float) {
        if (transparent) canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR) else canvas.drawColor(paperColor)
        val c = color ?: return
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

        when (style) {
            RevealStyle.SKETCH_BRUSH -> {
                val total = brushCum.last()
                val target = smooth(cp) * total
                if (target < brushDrawn) { colorLayer.eraseColor(Color.TRANSPARENT); brushDrawn = 0f }
                if (target > brushDrawn) {
                    brush.strokeWidth = brushWidth
                    drawBrush(brushDrawn, target)
                    brushDrawn = target
                }
                if (cp > 0f) canvas.drawBitmap(colorLayer, 0f, 0f, bmpPaint)
                if (cp >= 1f) canvas.drawBitmap(c, 0f, 0f, bmpPaint)
            }
            RevealStyle.SKETCH_FOLLOW -> {
                if (pl != null) {
                    brush.strokeWidth = min(outW, outH) / 9f
                    val target = (min(1f, cp / 0.8f) * pl.totalPoints).toInt()
                    if (target < followDrawn) { colorLayer.eraseColor(Color.TRANSPARENT); followDrawn = 0 }
                    if (target > followDrawn) {
                        drawPoints(pl, colorCanvas, brush, followDrawn, target)
                        followDrawn = target
                    }
                }
                if (cp > 0f) canvas.drawBitmap(colorLayer, 0f, 0f, bmpPaint)
                // Aakhri hisse mein bachi jagah bhi bhar do
                val a = ((cp - 0.6f) / 0.4f).coerceIn(0f, 1f)
                if (a > 0f) { bmpPaint.alpha = (255 * smooth(a)).toInt(); canvas.drawBitmap(c, 0f, 0f, bmpPaint); bmpPaint.alpha = 255 }
            }
            RevealStyle.SKETCH_SPOT -> {
                if (cp > 0f) {
                    val r = smooth(cp) * hypot(outW / 2f, outH / 2f) * 1.02f
                    fill.style = Paint.Style.FILL
                    canvas.drawCircle(outW / 2f, outH / 2f, r, fill)
                }
            }
            RevealStyle.SKETCH_FADE -> {
                if (cp > 0f) { bmpPaint.alpha = (255 * smooth(cp)).toInt(); canvas.drawBitmap(c, 0f, 0f, bmpPaint); bmpPaint.alpha = 255 }
            }
        }

        // Outline rang ke upar halki rehti hai (cartoon look), dheere-dheere soft hoti hai.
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
            if (local == 0) {
                // stroke ka pehla point: ek chhota dot
                if (n + 4 > lineBuf.size) { cv.drawLines(lineBuf, 0, n, paint); n = 0 }
                val x = stroke[0] * sx; val y = stroke[1] * sy
                lineBuf[n++] = x; lineBuf[n++] = y; lineBuf[n++] = x + 0.01f; lineBuf[n++] = y
            } else {
                if (n + 4 > lineBuf.size) { cv.drawLines(lineBuf, 0, n, paint); n = 0 }
                lineBuf[n++] = stroke[2 * local - 2] * sx; lineBuf[n++] = stroke[2 * local - 1] * sy
                lineBuf[n++] = stroke[2 * local] * sx; lineBuf[n++] = stroke[2 * local + 1] * sy
            }
            g++
        }
        if (n > 0) cv.drawLines(lineBuf, 0, n, paint)
    }

    private fun pointAt(len: Float, out: FloatArray): Int {
        var lo = 0
        var hi = brushCum.lastIndex
        while (lo < hi) {
            val m = (lo + hi + 1) ushr 1
            if (brushCum[m] <= len) lo = m else hi = m - 1
        }
        val i = lo
        if (i >= brushCum.lastIndex) { out[0] = brushPath[2 * i]; out[1] = brushPath[2 * i + 1]; return i }
        val segLen = brushCum[i + 1] - brushCum[i]
        val t = if (segLen > 0) (len - brushCum[i]) / segLen else 0f
        out[0] = brushPath[2 * i] + (brushPath[2 * i + 2] - brushPath[2 * i]) * t
        out[1] = brushPath[2 * i + 1] + (brushPath[2 * i + 3] - brushPath[2 * i + 1]) * t
        return i
    }

    private val tmpA = FloatArray(2)
    private val tmpB = FloatArray(2)

    private fun drawBrush(fromLen: Float, toLen: Float) {
        val i0 = pointAt(fromLen, tmpA)
        val i1 = pointAt(toLen, tmpB)
        var px = tmpA[0]
        var py = tmpA[1]
        for (k in i0 + 1..i1) {
            val x = brushPath[2 * k]; val y = brushPath[2 * k + 1]
            colorCanvas.drawLine(px, py, x, y, brush)
            px = x; py = y
        }
        colorCanvas.drawLine(px, py, tmpB[0], tmpB[1], brush)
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
    private var layout: StaticLayout? = null
    private val rect = RectF()

    fun draw(canvas: Canvas, text: String?) {
        if (text.isNullOrBlank()) return
        if (text != lastText) {
            val width = (outW * 0.86f).toInt()
            layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build()
            lastText = text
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

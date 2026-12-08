package com.gk.drawai.draw

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.gk.drawai.board.BoardPlanner
import com.gk.drawai.board.TextItem
import com.gk.drawai.model.TextAnim
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws on-screen text with its animation (handwrite, pop, typewriter, pan, bounce, marker, zoom, stamp, wave). */
class TextPainter {

    private class Unit(val line: Int, val start: Int, val end: Int, val dx: Float)
    private class Line(val text: String, val x: Float, val baseline: Float, val width: Float)

    private class Prepared(
        val paint: TextPaint,
        val lines: List<Line>,
        val units: List<Unit>,
        val contours: List<Path>,
        val measures: List<PathMeasure>,
        val lengths: FloatArray,
        val total: Float,
        val top: Float,
        val bottom: Float,
    )

    private val cache = LinkedHashMap<String, Prepared>(16, 0.75f, true)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 225, 77) }
    private val sticker = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 252) }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 0, 0, 0) }
    private val seg = Path()
    private val under = Path()

    private fun typeface(i: Int): Typeface = when (i) {
        1 -> Typeface.create("casual", Typeface.BOLD)
        2 -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        3 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        else -> Typeface.DEFAULT_BOLD
    }

    private fun prepare(t: TextItem, r: RectF): Prepared {
        val key = "${t.text}|${t.font}|${t.color}|${r.width().toInt()}x${r.height().toInt()}"
        cache[key]?.let { return it }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(t.font); color = t.color }
        val maxW = max(10, r.width().toInt())
        var size = r.height() * 0.8f
        var layout: StaticLayout
        while (true) {
            paint.textSize = size
            layout = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 0.95f).build()
            var widest = 0f
            for (i in 0 until layout.lineCount) widest = max(widest, layout.getLineWidth(i))
            if ((layout.lineCount <= 2 && layout.height <= r.height() && widest <= maxW + 1) || size <= 12f) break
            size *= 0.93f
        }
        val oy = (r.height() - layout.height) / 2f
        val lines = (0 until layout.lineCount).map { i ->
            val s = layout.getLineStart(i)
            val e = layout.getLineEnd(i)
            val text = t.text.substring(s, e).trimEnd()
            Line(text, layout.getLineLeft(i), layout.getLineBaseline(i) + oy, paint.measureText(text))
        }
        // animation units: letters for Latin text, words otherwise (keeps Hindi letters joined)
        val latin = t.text.all { it.code < 0x0250 }
        val units = ArrayList<Unit>()
        lines.forEachIndexed { li, l ->
            if (latin) {
                for (c in l.text.indices) if (!l.text[c].isWhitespace()) units.add(Unit(li, c, c + 1, paint.measureText(l.text, 0, c)))
            } else {
                Regex("\\S+").findAll(l.text).forEach { m -> units.add(Unit(li, m.range.first, m.range.last + 1, paint.measureText(l.text, 0, m.range.first))) }
            }
        }
        // outlines of the letters, for handwriting
        val contours = ArrayList<Path>()
        lines.forEach { l ->
            val full = Path()
            paint.getTextPath(l.text, 0, l.text.length, l.x, l.baseline, full)
            val pm = PathMeasure(full, false)
            do {
                if (pm.length > 1f) {
                    val c = Path()
                    pm.getSegment(0f, pm.length, c, true)
                    contours.add(c)
                }
            } while (pm.nextContour())
        }
        val measures = contours.map { PathMeasure(it, false) }
        val lengths = FloatArray(measures.size) { measures[it].length }
        val top = (lines.firstOrNull()?.baseline ?: 0f) - size * 0.95f
        val bottom = (lines.lastOrNull()?.baseline ?: 0f) + size * 0.25f
        val p = Prepared(paint, lines, units, contours, measures, lengths, lengths.sum(), top, bottom)
        cache[key] = p
        while (cache.size > 24) cache.remove(cache.keys.first())
        return p
    }

    private fun ease(x: Float) = BoardPlanner.ease(x)

    /** Where the letters really are inside the box [r] (for marker circles and boxes). */
    fun inkBounds(item: TextItem, r: RectF): RectF {
        val p = prepare(item, r)
        if (p.lines.isEmpty()) return RectF(r)
        val l = p.lines.minOf { it.x }
        val rt = p.lines.maxOf { it.x + it.width }
        return RectF(r.left + l, r.top + p.top + p.paint.textSize * 0.15f, r.left + rt, r.top + p.bottom)
    }

    /**
     * @param r text box in canvas pixels
     * @param t animation progress 0..1 (≥1 = fully shown)
     */
    fun draw(canvas: Canvas, item: TextItem, r: RectF, t: Float) {
        if (t <= 0f || item.text.isBlank()) return
        val p = prepare(item, r)
        val paint = p.paint
        val size = paint.textSize
        canvas.save()
        if (item.rotation != 0f) canvas.rotate(item.rotation, r.centerX(), r.centerY())
        if (item.sticker) {
            val a = min(1f, t * 3f)
            val box = RectF(r.left, r.top + p.top - size * 0.2f, r.right, r.top + p.bottom + size * 0.2f)
            var widest = 0f
            p.lines.forEach { widest = max(widest, it.width) }
            box.left = r.centerX() - widest / 2 - size * 0.45f
            box.right = r.centerX() + widest / 2 + size * 0.45f
            shadow.alpha = (60 * a).toInt(); sticker.alpha = (235 * a).toInt()
            canvas.drawRoundRect(RectF(box.left + 4, box.top + 6, box.right + 4, box.bottom + 6), size * 0.3f, size * 0.3f, shadow)
            canvas.drawRoundRect(box, size * 0.3f, size * 0.3f, sticker)
        }
        canvas.translate(r.left, r.top)
        val cx = r.width() / 2
        val cy = (p.top + p.bottom) / 2
        when (item.anim) {
            TextAnim.DRAW -> {
                // pen traces the letter outlines, then the ink fills in
                stroke.color = item.color
                stroke.strokeWidth = max(1.5f, size / 24f)
                val target = (t / 0.7f).coerceIn(0f, 1f) * p.total
                var acc = 0f
                for (i in p.contours.indices) {
                    val len = p.lengths[i]
                    if (acc + len <= target) canvas.drawPath(p.contours[i], stroke)
                    else {
                        if (target > acc) { seg.reset(); p.measures[i].getSegment(0f, target - acc, seg, true); canvas.drawPath(seg, stroke) }
                        break
                    }
                    acc += len
                }
                val f = ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
                if (f > 0f) drawAll(canvas, p, (255 * ease(f)).toInt())
            }
            TextAnim.POP -> {
                val s = BoardPlanner.backOut(t)
                canvas.scale(s, s, cx, cy)
                drawAll(canvas, p, (255 * min(1f, t * 4)).toInt())
            }
            TextAnim.TYPE -> {
                val n = p.units.size
                val shown = floor(t * 1.05f * n).toInt().coerceAtMost(n)
                for (k in 0 until shown) drawUnit(canvas, p, p.units[k], 0f, 255)
                if (t < 1f && n > 0) {
                    // blinking caret after the last letter
                    val u = p.units[(shown - 1).coerceAtLeast(0)]
                    val l = p.lines[u.line]
                    val x = l.x + if (shown == 0) 0f else paint.measureText(l.text, 0, u.end)
                    if ((t * 12).toInt() % 2 == 0) { stroke.color = item.color; stroke.strokeWidth = size / 14; canvas.drawLine(x + 3, l.baseline - size * 0.75f, x + 3, l.baseline + size * 0.1f, stroke) }
                }
            }
            TextAnim.PAN -> {
                val e = ease(t)
                val dir = if (item.font % 2 == 0) -1f else 1f
                canvas.translate(dir * (1 - e) * r.width() * 0.7f, 0f)
                drawAll(canvas, p, (255 * e).toInt())
            }
            TextAnim.BOUNCE -> {
                val n = max(1, p.units.size)
                p.units.forEachIndexed { k, u ->
                    val st = k / n.toFloat() * 0.6f
                    val lt = ((t - st) / 0.4f).coerceIn(0f, 1f)
                    if (lt > 0f) drawUnit(canvas, p, u, -(1 - BoardPlanner.backOut(lt)) * size * 1.3f, (255 * min(1f, lt * 3)).toInt())
                }
            }
            TextAnim.HIGHLIGHT -> {
                val m = ease((t / 0.5f).coerceIn(0f, 1f))
                p.lines.forEach { l ->
                    canvas.drawRoundRect(l.x - size * 0.1f, l.baseline - size * 0.62f, l.x - size * 0.1f + (l.width + size * 0.2f) * m, l.baseline + size * 0.14f, size * 0.12f, size * 0.12f, marker)
                }
                drawAll(canvas, p, (255 * ease(((t - 0.2f) / 0.5f).coerceIn(0f, 1f))).toInt())
            }
            TextAnim.ZOOM -> {
                val e = ease(t)
                val s = 1f + 0.8f * (1 - e)
                canvas.scale(s, s, cx, cy)
                drawAll(canvas, p, (255 * e).toInt())
            }
            TextAnim.STAMP -> {
                val tt = (t / 0.45f).coerceIn(0f, 1f)
                val s = if (tt < 1f) 1.7f - 0.7f * tt * tt else 1f + 0.06f * sin((t - 0.45f) * 25f) * (1 - t)
                canvas.rotate((1 - tt) * -10f, cx, cy)
                canvas.scale(s, s, cx, cy)
                drawAll(canvas, p, (255 * min(1f, tt * 2.5f)).toInt())
            }
            TextAnim.WAVE -> {
                val n = max(1, p.units.size)
                p.units.forEachIndexed { k, u ->
                    val st = k / n.toFloat() * 0.5f
                    val lt = ((t - st) / 0.5f).coerceIn(0f, 1f)
                    if (lt > 0f) drawUnit(canvas, p, u, sin(lt * 6.28f) * (1 - lt) * size * 0.45f, (255 * lt).toInt())
                }
            }
            TextAnim.AUTO -> drawAll(canvas, p, 255)
        }
        if (item.underline) {
            val u = ((t - 0.7f) / 0.3f).coerceIn(0f, 1f)
            if (u > 0f) {
                val l = p.lines.last()
                under.reset()
                val y = l.baseline + size * 0.2f
                val steps = 24
                for (k in 0..steps) {
                    val x = l.x + l.width * k / steps
                    val yy = y + sin(k * 0.9f) * size * 0.05f
                    if (k == 0) under.moveTo(x, yy) else under.lineTo(x, yy)
                }
                val pm = PathMeasure(under, false)
                seg.reset(); pm.getSegment(0f, pm.length * u, seg, true)
                stroke.color = item.color; stroke.strokeWidth = max(2f, size / 12f)
                canvas.drawPath(seg, stroke)
            }
        }
        canvas.restore()
    }

    private fun drawAll(canvas: Canvas, p: Prepared, alpha: Int) {
        if (alpha <= 0) return
        p.paint.alpha = alpha.coerceIn(0, 255)
        p.lines.forEach { canvas.drawText(it.text, it.x, it.baseline, p.paint) }
        p.paint.alpha = 255
    }

    private fun drawUnit(canvas: Canvas, p: Prepared, u: Unit, dy: Float, alpha: Int) {
        val l = p.lines[u.line]
        p.paint.alpha = alpha.coerceIn(0, 255)
        canvas.drawText(l.text, u.start, u.end, l.x + u.dx, l.baseline + dy, p.paint)
        p.paint.alpha = 255
    }
}

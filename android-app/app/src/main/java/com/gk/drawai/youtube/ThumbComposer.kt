package com.gk.drawai.youtube

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Creator-style YouTube thumbnails (1280x720): the channel's own character, a glowing golden title,
 * image cards from the video and a layout that changes from video to video.
 *
 * Everything is drawn by the app, so the text is always sharp and spelled right and the
 * character looks the same in every thumbnail.
 */
object ThumbComposer {
    const val W = 1280
    const val H = 720

    /** key → label, and what the layout is good for (told to the AI). */
    val LAYOUTS = listOf(
        Triple("HERO", "Hero", "big title on top, character in the middle, two picture cards left and right"),
        Triple("VERSUS", "Versus", "before/after or bad/good: two labels (like NOOB / PRO, DAY 1 / DAY 30, OFF / ON) over two cards with a number each, character in the middle"),
        Triple("SIDE", "Side text", "3-5 big words stacked on the left with one highlighted, character on the right"),
        Triple("SCREEN", "Screen", "character on the left, title top right, a big screen/card showing the topic"),
        Triple("STATS", "Stats", "title on top, a picture card, character, and two result cards with numbers (views, money, kg, %, days)"),
        Triple("BIGWORD", "Big word", "one huge shiny 3D word (1-2 words) on top, character below it"),
    )

    class Spec(
        val layout: String,
        val title: String,
        val highlight: String = "",
        val left: String = "",
        val right: String = "",
        val leftNote: String = "",
        val rightNote: String = "",
        val accent: Int = 0xFFFFC400.toInt(),
        val seed: Int = 0,
    )

    private fun heavy(): Typeface =
        if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 900, false) else Typeface.DEFAULT_BOLD

    /**
     * @param picture the topic picture (AI-made or a scene image): blurred as background and shown in cards
     * @param cards more pictures for the cards (scene images of the video)
     * @param character the channel character, cut out (transparent), or null
     */
    fun compose(spec: Spec, picture: Bitmap?, cards: List<Bitmap>, character: Bitmap?): Bitmap {
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val rnd = Random(spec.seed)
        val pics = listOfNotNull(picture) + cards
        background(c, picture ?: cards.firstOrNull(), spec.accent, rnd)
        val title = spec.title.trim().uppercase(Locale.ROOT)
        when (spec.layout) {
            "VERSUS" -> versus(c, spec, title, pics, character)
            "SIDE" -> side(c, spec, pics, character)
            "SCREEN" -> screen(c, spec, title, pics, character)
            "STATS" -> stats(c, spec, title, pics, character)
            "BIGWORD" -> bigWord(c, spec, title, pics, character, rnd)
            else -> hero(c, spec, title, pics, character)
        }
        vignette(c)
        return out
    }

    // ---------------- layouts ----------------

    private fun hero(c: Canvas, s: Spec, title: String, pics: List<Bitmap>, ch: Bitmap?) {
        val l = pics.getOrNull(1) ?: pics.getOrNull(0)
        val r = pics.getOrNull(2) ?: pics.getOrNull(0)
        l?.let { card(c, it, RectF(40f, 250f, 400f, 640f), -6f, s.accent) }
        r?.let { card(c, it, RectF(880f, 250f, 1240f, 640f), 6f, s.accent) }
        if (ch != null) character(c, ch, 640f, H * 0.80f, s.accent, W * 0.4f)
        else pics.firstOrNull()?.let { card(c, it, RectF(430f, 240f, 850f, 690f), 0f, s.accent) }
        if (s.leftNote.isNotBlank()) badge(c, s.leftNote, 220f, 610f, -1)
        if (s.rightNote.isNotBlank()) badge(c, s.rightNote, 1060f, 610f, 1)
        goldTitle(c, title, RectF(30f, 18f, 1250f, 205f), s.accent)
    }

    private fun versus(c: Canvas, s: Spec, title: String, pics: List<Bitmap>, ch: Bitmap?) {
        val hasTitle = title.isNotBlank()
        val labelTop = if (hasTitle) 168f else 40f
        val cardTop = labelTop + 105f
        val left = s.left.ifBlank { "BEFORE" }.uppercase(Locale.ROOT)
        val right = s.right.ifBlank { "AFTER" }.uppercase(Locale.ROOT)
        val lp = pics.getOrNull(1) ?: pics.getOrNull(0)
        val rp = pics.getOrNull(0)
        lp?.let { card(c, it, RectF(50f, cardTop, 410f, 680f), -3f, Color.rgb(255, 40, 60), dull = true) }
        rp?.let { card(c, it, RectF(870f, cardTop, 1230f, 680f), 3f, Color.rgb(0, 230, 118)) }
        label(c, left, RectF(40f, labelTop, 420f, labelTop + 100f), Color.rgb(255, 45, 60))
        goldTitle(c, right, RectF(860f, labelTop, 1240f, labelTop + 100f), s.accent)
        if (ch != null) character(c, ch, 640f, H * (if (hasTitle) 0.80f else 0.92f), s.accent, W * 0.36f)
        if (s.leftNote.isNotBlank()) badge(c, s.leftNote, 230f, 640f, -1)
        if (s.rightNote.isNotBlank()) badge(c, s.rightNote, 1050f, 640f, 1)
        if (hasTitle) goldTitle(c, title, RectF(30f, 12f, 1250f, 160f), s.accent)
    }

    private fun side(c: Canvas, s: Spec, pics: List<Bitmap>, ch: Bitmap?) {
        // equaliser bars along the bottom, in the accent colour
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.accent; alpha = 200 }
        val rnd = Random(s.seed + 3)
        var x = 0f
        while (x < W) {
            val bh = 40f + rnd.nextFloat() * 140f
            c.drawRect(x, H - bh, x + 18f, H.toFloat(), bar)
            x += 26f
        }
        if (ch != null) character(c, ch, 980f, H * 0.95f, s.accent, W * 0.46f)
        else pics.firstOrNull()?.let { card(c, it, RectF(720f, 120f, 1230f, 600f), 4f, s.accent) }
        val words = s.title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        YtTools.stackText(c, words, s.highlight, s.accent, RectF(50f, 50f, 700f, 560f), "LEFT", H * 0.25f)
    }

    private fun screen(c: Canvas, s: Spec, title: String, pics: List<Bitmap>, ch: Bitmap?) {
        val r = RectF(500f, 245f, 1245f, 700f)
        // monitor bezel
        val bezel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 25, 32) }
        shadowRect(c, RectF(r.left - 14f, r.top - 14f, r.right + 14f, r.bottom + 14f), 22f)
        c.drawRoundRect(RectF(r.left - 14f, r.top - 14f, r.right + 14f, r.bottom + 14f), 22f, 22f, bezel)
        pics.firstOrNull()?.let { cover(c, it, r, 10f) }
        // accent glow line under the screen
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.accent; maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRect(r.left, r.bottom + 10f, r.right, r.bottom + 18f, glow)
        if (ch != null) character(c, ch, 250f, H * 0.90f, s.accent, W * 0.4f)
        // title: highlight words golden, the rest white
        mixedTitle(c, title, s.highlight, RectF(470f, 22f, 1250f, 225f), s.accent)
    }

    private fun stats(c: Canvas, s: Spec, title: String, pics: List<Bitmap>, ch: Bitmap?) {
        pics.firstOrNull()?.let { card(c, it, RectF(40f, 250f, 470f, 620f), -4f, s.accent) }
        if (ch != null) character(c, ch, 670f, H * 0.80f, s.accent, W * 0.34f)
        statCard(c, s.left.ifBlank { "Views" }, s.leftNote.ifBlank { "10X" }, RectF(880f, 240f, 1240f, 400f))
        statCard(c, s.right.ifBlank { "Result" }, s.rightNote.ifBlank { "100%" }, RectF(850f, 430f, 1240f, 590f))
        // little arrow from the card to the stats
        val ar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 5f; strokeCap = Paint.Cap.ROUND }
        val p = Path().apply { moveTo(800f, 380f); quadTo(820f, 320f, 870f, 300f) }
        c.drawPath(p, ar)
        c.drawLine(870f, 300f, 846f, 296f, ar); c.drawLine(870f, 300f, 856f, 320f, ar)
        goldTitle(c, title, RectF(30f, 18f, 1250f, 205f), s.accent)
    }

    private fun bigWord(c: Canvas, s: Spec, title: String, pics: List<Bitmap>, ch: Bitmap?, rnd: Random) {
        sparkles(c, s.accent, rnd)
        if (ch == null) pics.firstOrNull()?.let { card(c, it, RectF(360f, 330f, 920f, 700f), 0f, s.accent) }
        goldTitle(c, title, RectF(30f, 30f, 1250f, 300f), s.accent, extrude = true)
        if (ch != null) character(c, ch, 640f, H * 0.72f, s.accent, W * 0.44f)
    }

    // ---------------- pieces ----------------

    private fun background(c: Canvas, pic: Bitmap?, accent: Int, rnd: Random) {
        c.drawColor(Color.rgb(10, 10, 16))
        if (pic != null) {
            // blurred, dark copy of the picture (cheap blur: tiny copy scaled up twice)
            val small = Bitmap.createScaledBitmap(pic, max(8, pic.width / 24), max(5, pic.height / 24), true)
            val mid = Bitmap.createScaledBitmap(small, W / 6, H / 6, true)
            val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 120 }
            cover(c, mid, RectF(0f, 0f, W.toFloat(), H.toFloat()), 0f, p)
            c.drawColor(Color.argb(150, 0, 0, 0))
        }
        // accent glow behind the middle
        val g = Paint().apply {
            shader = RadialGradient(W / 2f, H * 0.55f, W * 0.55f,
                Color.argb(140, Color.red(accent), Color.green(accent), Color.blue(accent)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), g)
        // soft bokeh lights
        val b = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(14) {
            val x = rnd.nextFloat() * W; val y = rnd.nextFloat() * H; val r = 20f + rnd.nextFloat() * 70f
            b.shader = RadialGradient(x, y, r, Color.argb(40 + rnd.nextInt(40), 255, 220, 160), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, b)
        }
    }

    private fun vignette(c: Canvas) {
        val v = Paint().apply {
            shader = RadialGradient(W / 2f, H / 2f, W * 0.75f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), v)
    }

    private fun cover(c: Canvas, b: Bitmap, r: RectF, radius: Float, paint: Paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) {
        val s = max(r.width() / b.width, r.height() / b.height)
        val m = Matrix().apply {
            postScale(s, s)
            postTranslate(r.centerX() - b.width * s / 2f, r.centerY() - b.height * s / 2f)
        }
        c.save()
        if (radius > 0f) c.clipPath(Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }) else c.clipRect(r)
        c.drawBitmap(b, m, paint)
        c.restore()
    }

    private fun shadowRect(c: Canvas, r: RectF, radius: Float) {
        val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 0, 0, 0); maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(r.left + 8f, r.top + 14f, r.right + 8f, r.bottom + 14f), radius, radius, sh)
    }

    /** A picture card with shadow and a glowing border; [dull] = greyed (the "bad"/"before" side). */
    private fun card(c: Canvas, b: Bitmap, r: RectF, rot: Float, border: Int, dull: Boolean = false) {
        c.save()
        c.rotate(rot, r.centerX(), r.centerY())
        shadowRect(c, r, 24f)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = border; style = Paint.Style.STROKE; strokeWidth = 10f; maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(r, 24f, 24f, glow)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (dull) p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.25f) })
        cover(c, b, r, 24f, p)
        if (dull) c.drawRoundRect(r, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 0, 30) })
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 5f }
        c.drawRoundRect(r, 24f, 24f, line)
        c.restore()
    }

    /** The character, standing on the bottom edge, [height] tall, with a coloured rim glow. */
    private fun character(c: Canvas, ch: Bitmap, cx: Float, maxHeight: Float, accent: Int, maxWidth: Float) {
        val s = min(maxHeight / ch.height, maxWidth / ch.width)
        val height = ch.height * s
        val w = ch.width * s
        val r = RectF(cx - w / 2, H - height, cx + w / 2, H.toFloat())
        val alpha = ch.extractAlpha()
        val glow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = accent; maskFilter = BlurMaskFilter(max(8f, 26f / s), BlurMaskFilter.Blur.OUTER)
        }
        c.save()
        c.translate(r.left, r.top)
        c.scale(s, s)
        c.drawBitmap(alpha, 0f, 0f, glow)
        c.restore()
        alpha.recycle()
        c.drawBitmap(ch, null, r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun fitSize(tp: TextPaint, text: String, box: RectF, maxSize: Float): Float {
        tp.textSize = 100f
        val w = tp.measureText(text)
        return min(maxSize, min(box.width() / w * 100f, box.height() * 0.95f))
    }

    /** Glowing golden gradient title, one line, as big as fits; [extrude] adds a 3D depth. */
    private fun goldTitle(c: Canvas, text: String, box: RectF, accent: Int, extrude: Boolean = false) {
        if (text.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy(); textAlign = Paint.Align.CENTER }
        val size = fitSize(tp, text, box, box.height())
        tp.textSize = size
        val base = box.centerY() + size * 0.36f
        val x = box.centerX()
        if (extrude) {
            val depth = Paint(tp).apply { color = Color.rgb(150, 70, 0) }
            val steps = (size / 18f).toInt().coerceIn(3, 10)
            for (k in steps downTo 1) c.drawText(text, x, base + k * 1.6f, depth)
        }
        val glow = Paint(tp).apply {
            color = Color.argb(255, Color.red(accent), min(255, Color.green(accent) + 30), Color.blue(accent))
            maskFilter = BlurMaskFilter(size * 0.22f, BlurMaskFilter.Blur.NORMAL)
            alpha = 170
        }
        c.drawText(text, x, base, glow)
        val stroke = Paint(tp).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.07f; strokeJoin = Paint.Join.ROUND; color = Color.rgb(60, 25, 0) }
        c.drawText(text, x, base, stroke)
        val fill = Paint(tp).apply {
            shader = LinearGradient(0f, base - size * 0.75f, 0f, base + size * 0.05f,
                intArrayOf(Color.rgb(255, 250, 200), Color.rgb(255, 214, 0), Color.rgb(255, 140, 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawText(text, x, base, fill)
    }

    /** A one-line coloured label (like "NOOB" in red) with a dark outline. */
    private fun label(c: Canvas, text: String, box: RectF, color: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy(); textAlign = Paint.Align.CENTER }
        val size = fitSize(tp, text, box, box.height())
        tp.textSize = size
        val base = box.centerY() + size * 0.36f
        val glow = Paint(tp).apply { this.color = color; maskFilter = BlurMaskFilter(size * 0.2f, BlurMaskFilter.Blur.NORMAL); alpha = 150 }
        c.drawText(text, box.centerX(), base, glow)
        c.drawText(text, box.centerX(), base, Paint(tp).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.08f; this.color = Color.rgb(40, 0, 5); strokeJoin = Paint.Join.ROUND })
        c.drawText(text, box.centerX(), base, Paint(tp).apply { this.color = color })
    }

    /** Title where highlight words are golden and the others white (fits 1-2 lines). */
    private fun mixedTitle(c: Canvas, text: String, highlight: String, box: RectF, accent: Int) {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val hl = highlight.uppercase(Locale.ROOT).split(Regex("[\\s,]+")).filter { it.isNotBlank() }.toSet()
        val gold = words.map { w -> w.trim { !it.isLetterOrDigit() } in hl }.let { g -> if (g.none { it }) g.mapIndexed { i, _ -> i == 0 } else g }
        val lines = if (words.size >= 3) listOf(0 until (words.size + 1) / 2, (words.size + 1) / 2 until words.size) else listOf(words.indices)
        val lineH = box.height() / lines.size
        lines.forEachIndexed { li, range ->
            val lb = RectF(box.left, box.top + li * lineH, box.right, box.top + (li + 1) * lineH)
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy() }
            val line = range.joinToString(" ") { words[it] }
            val size = fitSize(tp, line, lb, lineH)
            tp.textSize = size
            var x = lb.left + (lb.width() - tp.measureText(line)) / 2f
            val base = lb.centerY() + size * 0.36f
            for (k in range) {
                val word = words[k]
                val wb = RectF(x, lb.top, x + tp.measureText(word), lb.bottom)
                if (gold[k]) goldTitle(c, word, RectF(wb.left - 2f, lb.top, wb.right + 2f, lb.bottom), accent)
                else {
                    c.drawText(word, x, base, Paint(tp).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.08f; color = Color.BLACK; strokeJoin = Paint.Join.ROUND })
                    c.drawText(word, x, base, Paint(tp).apply { color = Color.WHITE })
                }
                x += tp.measureText("$word ")
            }
        }
    }

    /** Dark pill with a number and a red-down / green-up arrow. [dir] -1 = down, 1 = up. */
    private fun badge(c: Canvas, text: String, cx: Float, cy: Float, dir: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy(); color = Color.WHITE; textSize = 52f }
        val tw = min(tp.measureText(text), 250f)
        if (tp.measureText(text) > 250f) tp.textSize *= 250f / tp.measureText(text)
        val h = 82f
        val r = RectF(cx - tw / 2 - 30f, cy - h / 2, cx + tw / 2 + 80f, cy + h / 2)
        shadowRect(c, r, h / 2)
        c.drawRoundRect(r, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 18, 18, 24) })
        c.drawRoundRect(r, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 3f })
        c.drawText(text, r.left + 22f, cy + tp.textSize * 0.36f, tp)
        arrowCircle(c, r.right - 40f, cy, 24f, dir)
    }

    private fun arrowCircle(c: Canvas, cx: Float, cy: Float, rad: Float, dir: Int) {
        c.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dir < 0) Color.rgb(255, 45, 60) else Color.rgb(0, 200, 83) })
        val a = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = rad * 0.22f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val d = rad * 0.5f * dir
        c.drawLine(cx, cy + d, cx, cy - d, a)
        c.drawLine(cx, cy - d, cx - rad * 0.38f, cy - d + rad * 0.38f * dir, a)
        c.drawLine(cx, cy - d, cx + rad * 0.38f, cy - d + rad * 0.38f * dir, a)
    }

    /** Dashboard-like card: small label, big number, green up arrow. */
    private fun statCard(c: Canvas, label: String, value: String, r: RectF) {
        shadowRect(c, r, 20f)
        c.drawRoundRect(r, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 28, 28, 34) })
        c.drawRoundRect(r, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = 2.5f })
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(220, 220, 225); textSize = r.height() * 0.2f }
        c.drawText(label, r.left + 24f, r.top + r.height() * 0.3f, small)
        arrowCircle(c, r.left + 34f + small.measureText(label) + 16f, r.top + r.height() * 0.3f - small.textSize * 0.35f, small.textSize * 0.45f, 1)
        val big = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy(); color = Color.WHITE }
        big.textSize = fitSize(big, value, RectF(0f, 0f, r.width() - 48f, r.height() * 0.52f), r.height() * 0.5f)
        c.drawText(value, r.left + 24f, r.bottom - r.height() * 0.16f, big)
    }

    private fun sparkles(c: Canvas, accent: Int, rnd: Random) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(26) {
            val x = rnd.nextFloat() * W
            val y = rnd.nextFloat() * H * 0.6f
            val r = 2f + rnd.nextFloat() * 5f
            p.color = if (rnd.nextBoolean()) accent else Color.WHITE
            p.alpha = 120 + rnd.nextInt(120)
            c.drawCircle(x, y, r, p)
        }
    }
}

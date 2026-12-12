package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Shader
import com.gk.drawai.model.RevealStyle
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Families of colour filling. Path families paint with a brush along a path; shape families grow shapes. */
enum class FillFamily(val label: String, val path: Boolean) {
    ROWS("Brush rows", true),
    WAVE("Wavy brush", true),
    CROSSHATCH("Cross-hatch", true),
    SCRIBBLE("Loopy scribble", true),
    DABS("Brush dabs", true),
    SPIRAL_OUT("Spiral out", true),
    SPIRAL_IN("Spiral in", true),
    RINGS("Rings", true),
    RADIAL("Radial strokes", true),
    FOLLOW("Paint along lines", true),
    SPOT("Spot grow", false),
    SPOTS("Multi spots", false),
    WIPE("Soft wipe", false),
    BLINDS("Blinds", false),
    IRIS("Shape iris", false),
    TILES("Tiles", false),
    FADE("Fade / develop", false),
}

/**
 * One colour-filling style. Thousands are generated from family × direction/origin × size × speed × texture.
 * @param dir 0..7 — angle (×45°) for linear families, start point for radial ones (0 = centre).
 * @param size 0..2 — brush width / count / softness, depending on the family.
 * @param ease 0 smooth, 1 steady, 2 fast start.
 * @param soft watercolour texture (semi-transparent strokes that build up).
 */
data class FillStyle(val id: Int, val family: FillFamily, val dir: Int, val size: Int, val ease: Int, val soft: Boolean) {
    val name: String
        get() {
            val d = when (family) {
                FillFamily.SPIRAL_OUT, FillFamily.SPIRAL_IN, FillFamily.RINGS, FillFamily.RADIAL, FillFamily.SPOT ->
                    if (dir == 0) "centre" else ORIGIN_NAMES[dir]
                FillFamily.FADE -> if (dir % 2 == 0) "fade" else "develop"
                FillFamily.TILES -> TILE_ORDERS[dir]
                FillFamily.SPOTS -> "set ${dir + 1}"
                FillFamily.FOLLOW -> ""
                else -> ARROWS[dir]
            }
            val s = when (family) {
                FillFamily.SPOTS -> "${SPOT_COUNTS[size]} spots"
                FillFamily.BLINDS -> "${BLIND_COUNTS[size]} blinds"
                FillFamily.IRIS -> IRIS_NAMES[size]
                FillFamily.TILES -> listOf("big", "medium", "small")[size] + " tiles"
                FillFamily.WIPE -> listOf("sharp", "soft", "very soft")[size]
                FillFamily.SPOT, FillFamily.FADE -> ""
                else -> listOf("fine", "medium", "wide")[size] + " brush"
            }
            return listOf("#${id + 1}", family.label, d, s, EASE_NAMES[ease], if (soft) "watercolour" else "")
                .filter { it.isNotEmpty() }.joinToString(" · ")
        }

    companion object {
        val ARROWS = listOf("→", "↘", "↓", "↙", "←", "↖", "↑", "↗")
        val ORIGIN_NAMES = listOf("centre", "right", "bottom-right", "bottom", "bottom-left", "left", "top-left", "top")
        val TILE_ORDERS = listOf("random", "left→right", "top→down", "right→left", "bottom→up", "centre-out", "diagonal", "checker")
        val EASE_NAMES = listOf("smooth", "steady", "quick start")
        val SPOT_COUNTS = listOf(3, 5, 8)
        val BLIND_COUNTS = listOf(3, 6, 10)
        val IRIS_SIDES = listOf(3, 4, 5, 6, 8, 40)
        val IRIS_NAMES = listOf("triangle", "diamond", "pentagon", "hexagon", "octagon", "circle-ish")
    }
}

object FillStyles {
    /** Every style, in a fixed order (id = index). */
    val all: List<FillStyle> by lazy {
        val out = ArrayList<FillStyle>()
        fun add(f: FillFamily, dir: Int, size: Int, ease: Int, soft: Boolean) = out.add(FillStyle(out.size, f, dir, size, ease, soft))
        for (f in FillFamily.entries) {
            when {
                f == FillFamily.FOLLOW -> for (s in 0..2) for (e in 0..2) for (soft in listOf(false, true)) add(f, 0, s, e, soft)
                f.path -> for (d in 0..7) for (s in 0..2) for (e in 0..2) for (soft in listOf(false, true)) add(f, d, s, e, soft)
                f == FillFamily.SPOT -> for (d in 0..7) for (e in 0..2) add(f, d, 0, e, false)
                f == FillFamily.FADE -> for (d in 0..1) for (e in 0..2) add(f, d, 0, e, false)
                f == FillFamily.IRIS -> for (d in 0..7) for (s in 0..5) for (e in 0..2) add(f, d, s, e, false)
                else -> for (d in 0..7) for (s in 0..2) for (e in 0..2) add(f, d, s, e, false)
            }
        }
        out
    }

    val count: Int get() = all.size

    fun get(id: Int): FillStyle = all[id.mod(all.size)]

    val DEFAULT: FillStyle get() = all.first { it.family == FillFamily.ROWS && it.dir == 0 && it.size == 1 && it.ease == 0 && !it.soft }

    fun legacy(r: RevealStyle): Int = when (r) {
        RevealStyle.SKETCH_BRUSH -> DEFAULT.id
        RevealStyle.SKETCH_FOLLOW -> all.first { it.family == FillFamily.FOLLOW }.id
        RevealStyle.SKETCH_SPOT -> all.first { it.family == FillFamily.SPOT && it.dir == 0 }.id
        RevealStyle.SKETCH_FADE -> all.first { it.family == FillFamily.FADE }.id
    }

    fun byFamily(f: FillFamily): List<FillStyle> = all.filter { it.family == f }

    /**
     * A different style for every scene: picks a family (never the same as the scene before),
     * then a random variant of it. Deterministic for a given seed.
     */
    fun mix(seed: Long, count: Int, allowed: Set<FillFamily> = FillFamily.entries.toSet()): IntArray {
        val rnd = Random(seed * 1_000_003 + 17)
        val fams = FillFamily.entries.filter { it in allowed }.ifEmpty { FillFamily.entries }
        val groups = fams.associateWith { byFamily(it) }
        var last: FillFamily? = null
        return IntArray(count) {
            var f = fams[rnd.nextInt(fams.size)]
            if (fams.size > 1) while (f == last) f = fams[rnd.nextInt(fams.size)]
            last = f
            val g = groups.getValue(f)
            g[rnd.nextInt(g.size)].id
        }
    }

    /** Colour-filling style id of every scene: its own choice, the project's single style, or the mix. */
    fun forProject(project: com.gk.drawai.model.Project): IntArray {
        val allowed = project.fillFamilies.mapNotNull { n -> runCatching { FillFamily.valueOf(n) }.getOrNull() }.toSet()
        val mix = mix(project.layoutSeed, project.scenes.size, allowed.ifEmpty { FillFamily.entries.toSet() })
        return IntArray(project.scenes.size) { i ->
            val own = project.scenes[i].fillStyle
            when {
                own >= 0 -> own
                project.fillMix -> mix[i]
                else -> project.fillStyle
            }
        }
    }

    fun ease(style: FillStyle, t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (style.ease) {
            1 -> x
            2 -> 1 - (1 - x) * (1 - x) * (1 - x)
            else -> x * x * (3 - 2 * x)
        }
    }
}

/**
 * Paints the colour of an image in the chosen [FillStyle], progress 0..1.
 * Path styles accumulate brush strokes on a layer (only new parts are painted each frame);
 * shape styles redraw their shapes each frame. The last 15% always blends in the full picture,
 * so every style ends with the complete image.
 */
class FillPainter(private val w: Int, private val h: Int) {
    private val layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val layerCanvas = Canvas(layer)
    private var style: FillStyle = FillStyles.DEFAULT
    private var image: Bitmap? = null
    private var plan: DrawingPlan? = null

    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        this.style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val grey = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }

    // brush path: points, "connect to previous" flags, cumulative length
    private var px = FloatArray(0)
    private var py = FloatArray(0)
    private var conn = BooleanArray(0)
    private var cum = FloatArray(1)
    private var drawn = 0f
    private var followDrawn = 0

    // shape data
    private var spotX = FloatArray(0)
    private var spotY = FloatArray(0)
    private var tileOrder = FloatArray(0)
    private val path = Path()
    private val m = Matrix()

    private val minSide get() = min(w, h).toFloat()
    private val diag get() = hypot(w.toFloat(), h.toFloat())

    fun setup(style: FillStyle, image: Bitmap?, plan: DrawingPlan?) {
        this.style = style
        this.image = image
        this.plan = plan
        layer.eraseColor(Color.TRANSPARENT)
        drawn = 0f; followDrawn = 0
        val sh = image?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        brush.shader = sh; fill.shader = sh
        brush.alpha = if (style.soft) 150 else 255
        brush.strokeWidth = brushWidth()
        buildPath()
        buildShapes()
    }

    private fun brushWidth(): Float {
        val i = style.size.coerceIn(0, 2)
        return minSide * when (style.family) {
            FillFamily.FOLLOW -> listOf(0.07f, 0.11f, 0.16f)[i]
            FillFamily.DABS -> listOf(0.12f, 0.17f, 0.24f)[i]
            else -> listOf(0.13f, 0.2f, 0.29f)[i]
        }
    }

    // ---------------- path building ----------------

    private val bx = ArrayList<Float>()
    private val by = ArrayList<Float>()
    private val bc = ArrayList<Boolean>()
    private var pendingBreak = true

    private fun inside(x: Float, y: Float, pad: Float) = x >= -pad && y >= -pad && x <= w + pad && y <= h + pad

    /** Adds a point; points outside the image are skipped (with [breakOnGap] the line is lifted there). */
    private fun pt(x: Float, y: Float, breakOnGap: Boolean) {
        val pad = brush.strokeWidth * 0.5f
        if (!inside(x, y, pad)) { if (breakOnGap) pendingBreak = true; return }
        bx.add(x); by.add(y); bc.add(!pendingBreak); pendingBreak = false
    }

    private fun lift() { pendingBreak = true }

    private fun origin(): Pair<Float, Float> {
        if (style.dir == 0) return w / 2f to h / 2f
        val a = (style.dir - 1) * (2 * PI / 7) // 7 points around the centre
        return (w / 2f + cos(a).toFloat() * w * 0.33f) to (h / 2f + sin(a).toFloat() * h * 0.33f)
    }

    private fun farthest(ox: Float, oy: Float) =
        maxOf(hypot(ox, oy), hypot(w - ox, oy), hypot(ox, h - oy), hypot(w - ox, h - oy))

    private fun rows(angleDeg: Float, gapMul: Float, wave: Float, loops: Boolean) {
        val bw = brush.strokeWidth
        val gap = bw * 0.62f * gapMul
        val d = diag
        val a = Math.toRadians(angleDeg.toDouble())
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        val n = ceil(d / gap).toInt() + 1
        val step = bw * (if (loops) 0.12f else 0.35f)
        val seg = max(16, (d / step).toInt())
        for (r in 0 until n) {
            val v = -d / 2 + r * gap
            for (k in 0..seg) {
                val t = k / seg.toFloat()
                val tt = if (r % 2 == 0) t else 1 - t
                var u = -d / 2 + tt * d
                var vv = v + sin(tt * 9f + r) * bw * 0.08f + wave * gap * sin(tt * d / (bw * 2.2f) + r)
                if (loops) {
                    val ph = tt * d / (bw * 0.55f)
                    u += cos(ph) * gap * 0.55f
                    vv += sin(ph) * gap * 0.55f
                }
                pt(w / 2f + u * ca - vv * sa, h / 2f + u * sa + vv * ca, false)
            }
        }
    }

    private fun spiral(outward: Boolean) {
        val (ox, oy) = origin()
        val rMax = farthest(ox, oy)
        val gap = brush.strokeWidth * 0.62f
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        var th = 0.0
        val turnStart = style.dir * 0.8
        while (true) {
            val r = (th / (2 * PI) * gap).toFloat()
            if (r > rMax) break
            xs.add(ox + cos(th + turnStart).toFloat() * r)
            ys.add(oy + sin(th + turnStart).toFloat() * r)
            th += max(0.04, brush.strokeWidth * 0.3 / max(r.toDouble(), gap.toDouble()))
        }
        val idx = if (outward) xs.indices else xs.indices.reversed()
        for (i in idx) pt(xs[i], ys[i], true)
    }

    private fun rings() {
        val (ox, oy) = origin()
        val rMax = farthest(ox, oy)
        val gap = brush.strokeWidth * 0.62f
        var r = gap * 0.4f
        while (r < rMax + gap) {
            val n = max(12, (2 * PI * r / (brush.strokeWidth * 0.3f)).toInt())
            for (k in 0..n) {
                val a = 2 * PI * k / n
                pt(ox + cos(a).toFloat() * r, oy + sin(a).toFloat() * r, true)
            }
            r += gap
        }
    }

    private fun radial() {
        val (ox, oy) = origin()
        val rMax = farthest(ox, oy)
        val gap = brush.strokeWidth * 0.62f
        val spokes = max(8, (2 * PI * rMax / gap).toInt())
        val stepR = brush.strokeWidth * 0.35f
        val steps = max(4, (rMax / stepR).toInt())
        val start = style.dir * 0.7
        for (i in 0 until spokes) {
            val a = start + 2 * PI * i / spokes
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            for (k in 0..steps) {
                val t = if (i % 2 == 0) k / steps.toFloat() else 1 - k / steps.toFloat()
                pt(ox + c * rMax * t, oy + s * rMax * t, true)
            }
        }
    }

    private fun dabs() {
        val rnd = Random(style.id * 7919L + 3)
        val c = brush.strokeWidth * 0.7f
        val cols = ceil(w / c).toInt() + 1
        val rows = ceil(h / c).toInt() + 1
        val a = Math.toRadians(style.dir * 45.0)
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        val cells = ArrayList<FloatArray>()
        for (r in 0 until rows) for (q in 0 until cols) {
            val x = q * c + (rnd.nextFloat() - 0.5f) * c * 0.5f
            val y = r * c + (rnd.nextFloat() - 0.5f) * c * 0.5f
            cells.add(floatArrayOf(x, y, x * ca + y * sa + rnd.nextFloat() * diag * 0.18f))
        }
        cells.sortBy { it[2] }
        for (cell in cells) {
            val ang = rnd.nextFloat() * PI.toFloat()
            val len = c * (0.5f + rnd.nextFloat() * 0.5f)
            lift()
            for (k in 0..3) {
                val t = k / 3f - 0.5f
                pt(cell[0] + cos(ang) * len * t, cell[1] + sin(ang) * len * t, true)
            }
        }
    }

    private fun buildPath() {
        bx.clear(); by.clear(); bc.clear(); pendingBreak = true
        val angle = style.dir * 45f
        when (style.family) {
            FillFamily.ROWS -> rows(angle, 1f, 0f, false)
            FillFamily.WAVE -> rows(angle, 1f, 0.9f, false)
            FillFamily.CROSSHATCH -> { rows(angle, 1.7f, 0f, false); lift(); rows(angle + 90f, 1.7f, 0f, false) }
            FillFamily.SCRIBBLE -> rows(angle, 1.25f, 0f, true)
            FillFamily.DABS -> dabs()
            FillFamily.SPIRAL_OUT -> spiral(true)
            FillFamily.SPIRAL_IN -> spiral(false)
            FillFamily.RINGS -> rings()
            FillFamily.RADIAL -> radial()
            else -> {}
        }
        val n = bx.size
        px = FloatArray(n) { bx[it] }
        py = FloatArray(n) { by[it] }
        conn = BooleanArray(n) { bc[it] }
        cum = FloatArray(max(1, n))
        for (i in 1 until n) cum[i] = cum[i - 1] + if (conn[i]) hypot(px[i] - px[i - 1], py[i] - py[i - 1]) else brush.strokeWidth * 0.3f
        bx.clear(); by.clear(); bc.clear()
    }

    private fun buildShapes() {
        val rnd = Random(style.id * 31L + 5)
        if (style.family == FillFamily.SPOTS) {
            val n = FillStyle.SPOT_COUNTS[style.size]
            spotX = FloatArray(n) { w * (0.1f + 0.8f * rnd.nextFloat()) }
            spotY = FloatArray(n) { h * (0.1f + 0.8f * rnd.nextFloat()) }
        }
        if (style.family == FillFamily.TILES) {
            val cell = minSide / listOf(5, 9, 15)[style.size]
            val cols = ceil(w / cell).toInt()
            val rows = ceil(h / cell).toInt()
            tileOrder = FloatArray(cols * rows) { i ->
                val q = i % cols
                val r = i / cols
                val nx = q / max(1f, cols - 1f)
                val ny = r / max(1f, rows - 1f)
                val jitter = rnd.nextFloat() * 0.12f
                when (style.dir) {
                    0 -> rnd.nextFloat()
                    1 -> nx * 0.88f + jitter
                    2 -> ny * 0.88f + jitter
                    3 -> (1 - nx) * 0.88f + jitter
                    4 -> (1 - ny) * 0.88f + jitter
                    5 -> hypot(nx - 0.5f, ny - 0.5f) * 1.2f + jitter
                    6 -> (nx + ny) / 2 * 0.88f + jitter
                    else -> (if ((q + r) % 2 == 0) 0f else 0.5f) + rnd.nextFloat() * 0.45f
                }
            }
            val mx = tileOrder.maxOrNull() ?: 1f
            for (i in tileOrder.indices) tileOrder[i] /= mx
        }
    }

    // ---------------- drawing ----------------

    private fun pointAt(len: Float): Int {
        var lo = 0
        var hi = cum.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (cum[mid] <= len) lo = mid else hi = mid - 1
        }
        return lo
    }

    /**
     * Brush strokes up to length [target]: whole segments go into the layer for good, the last
     * unfinished bit is drawn on [canvas] only for this frame. So the picture depends only on the
     * time, not on how often frames were drawn before (same result at any frame rate / in parallel).
     */
    private fun strokeTo(target: Float, canvas: Canvas) {
        if (px.isEmpty()) return
        if (target < drawn) { layer.eraseColor(Color.TRANSPARENT); drawn = 0f }
        val i1 = pointAt(target)
        if (target > drawn) {
            val i0 = pointAt(drawn)
            for (k in i0 + 1..i1) if (conn[k]) layerCanvas.drawLine(px[k - 1], py[k - 1], px[k], py[k], brush)
            drawn = cum[i1]
        }
        canvas.drawBitmap(layer, 0f, 0f, bmp)
        // partial segment up to the exact target length (this frame only)
        if (i1 + 1 < px.size && conn[i1 + 1]) {
            val segLen = cum[i1 + 1] - cum[i1]
            val t = if (segLen > 0) ((target - cum[i1]) / segLen).coerceIn(0f, 1f) else 0f
            if (t > 0f) canvas.drawLine(px[i1], py[i1], px[i1] + (px[i1 + 1] - px[i1]) * t, py[i1] + (py[i1 + 1] - py[i1]) * t, brush)
        }
    }

    private fun followTo(e: Float) {
        val pl = plan ?: return
        val target = (min(1f, e / 0.85f) * pl.totalPoints).toInt()
        if (target < followDrawn) { layer.eraseColor(Color.TRANSPARENT); followDrawn = 0 }
        if (target <= followDrawn) return
        val sx = w / pl.w.toFloat()
        val sy = h / pl.h.toFloat()
        var g = followDrawn
        var s = pl.strokeOf(g)
        while (g < target && s < pl.strokes.size) {
            val st = pl.strokes[s]
            val local = g - pl.starts[s]
            if (local >= st.size / 2) { s++; continue }
            if (local > 0) layerCanvas.drawLine(st[2 * local - 2] * sx, st[2 * local - 1] * sy, st[2 * local] * sx, st[2 * local + 1] * sy, brush)
            g++
        }
        followDrawn = target
    }

    /** Paints the colour for progress [cp] (0..1, already inside the colour phase) onto [canvas]. */
    fun draw(canvas: Canvas, cp: Float) {
        val img = image ?: return
        if (cp <= 0f) return
        val e = FillStyles.ease(style, cp)
        when (style.family) {
            FillFamily.FOLLOW -> { followTo(e); canvas.drawBitmap(layer, 0f, 0f, bmp) }
            FillFamily.SPOT -> {
                val (ox, oy) = origin()
                canvas.drawCircle(ox, oy, e * farthest(ox, oy) * 1.02f, fill)
            }
            FillFamily.SPOTS -> {
                val n = spotX.size
                val r = diag / sqrt(n.toFloat()) * 0.75f
                for (i in 0 until n) {
                    val st = i / n.toFloat() * 0.45f
                    val t = ((e - st) / 0.55f).coerceIn(0f, 1f)
                    if (t > 0f) canvas.drawCircle(spotX[i], spotY[i], t * r, fill)
                }
            }
            FillFamily.WIPE -> {
                val soft = diag * listOf(0.02f, 0.12f, 0.25f)[style.size]
                val pos = -diag / 2 + e * (diag + soft)
                wipeRegion(canvas, pos - soft, 255)
                for (j in 1..4) wipeRegion(canvas, pos - soft + soft * j / 4f, 55)
            }
            FillFamily.BLINDS -> {
                val n = FillStyle.BLIND_COUNTS[style.size]
                val band = diag / n
                path.reset()
                for (i in 0 until n) {
                    val c = -diag / 2 + band * (i + 0.5f)
                    val half = band / 2 * e * 1.02f
                    path.addRect(-diag / 2, c - half, diag / 2, c + half, Path.Direction.CW)
                }
                m.setRotate(style.dir * 45f); m.postTranslate(w / 2f, h / 2f)
                path.transform(m)
                canvas.drawPath(path, fill)
            }
            FillFamily.IRIS -> {
                val sides = FillStyle.IRIS_SIDES[style.size]
                val r = e * (diag / 2) / cos(PI / sides).toFloat() * 1.02f
                path.reset()
                for (k in 0 until sides) {
                    val a = 2 * PI * k / sides + Math.toRadians(style.dir * 15.0)
                    val x = w / 2f + cos(a).toFloat() * r
                    val y = h / 2f + sin(a).toFloat() * r
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, fill)
            }
            FillFamily.TILES -> {
                val cell = minSide / listOf(5, 9, 15)[style.size]
                val cols = ceil(w / cell).toInt()
                for (i in tileOrder.indices) {
                    val t = ((e * 1.25f - tileOrder[i]) / 0.25f).coerceIn(0f, 1f)
                    if (t <= 0f) continue
                    val cx = (i % cols + 0.5f) * cell
                    val cy = (i / cols + 0.5f) * cell
                    val half = cell / 2 * (if (t >= 1f) 1.02f else 0.3f + 0.75f * t)
                    canvas.drawRect(cx - half, cy - half, cx + half, cy + half, fill)
                }
            }
            FillFamily.FADE -> {
                if (style.dir % 2 == 1) {
                    grey.alpha = (255 * min(1f, e * 2)).toInt(); canvas.drawBitmap(img, 0f, 0f, grey)
                    val c = ((e - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    bmp.alpha = (255 * c).toInt(); canvas.drawBitmap(img, 0f, 0f, bmp); bmp.alpha = 255
                } else {
                    bmp.alpha = (255 * e).toInt(); canvas.drawBitmap(img, 0f, 0f, bmp); bmp.alpha = 255
                }
            }
            else -> strokeTo(e * cum.last() * 1.001f, canvas)
        }
        // Finish: blend in the full picture so no gaps remain
        val fin = ((cp - 0.85f) / 0.15f).coerceIn(0f, 1f)
        if (fin > 0f) { bmp.alpha = (255 * fin).toInt(); canvas.drawBitmap(img, 0f, 0f, bmp); bmp.alpha = 255 }
    }

    private fun wipeRegion(canvas: Canvas, edge: Float, alpha: Int) {
        if (edge <= -diag / 2) return
        path.reset()
        path.addRect(-diag / 2 - 2, -diag / 2, min(edge, diag / 2 + 2), diag / 2, Path.Direction.CW)
        m.setRotate(style.dir * 45f); m.postTranslate(w / 2f, h / 2f)
        path.transform(m)
        fill.alpha = alpha
        canvas.drawPath(path, fill)
        fill.alpha = 255
    }

    fun clearLayer(c: Canvas) = c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
}

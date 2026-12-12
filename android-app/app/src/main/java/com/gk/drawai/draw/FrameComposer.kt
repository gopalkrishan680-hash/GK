package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.gk.drawai.audio.SfxBank
import com.gk.drawai.audio.SoundEvent
import com.gk.drawai.board.BoardItem
import com.gk.drawai.board.BoardPlanner
import com.gk.drawai.board.BoardSpec
import com.gk.drawai.board.NRect
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.BoardTransition
import com.gk.drawai.model.Project
import com.gk.drawai.model.VisualAnim
import com.gk.drawai.draw.FillFamily
import com.gk.drawai.timing.Timing
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SceneAsset(val bitmap: Bitmap?, val plan: DrawingPlan?)

/** Cache of drawing plans (by image file + modified time + how it was prepared). */
object PlanCache {
    private val map = LinkedHashMap<String, DrawingPlan>(32, 0.75f, true)

    fun get(file: File, variant: String, compute: () -> DrawingPlan): DrawingPlan {
        val key = file.path + ":" + file.lastModified() + ":" + variant
        synchronized(map) { map[key]?.let { return it } }
        val plan = compute()
        synchronized(map) {
            map[key] = plan
            while (map.size > 60) map.remove(map.keys.first())
        }
        return plan
    }
}

/** Decodes an image so that its longer side is about [maxSide] px. */
private fun decodeMax(file: File, maxSide: Int): Bitmap? {
    if (!file.exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, o)
    if (o.outWidth <= 0) return null
    var sample = 1
    while (max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val b = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val s = maxSide.toFloat() / max(b.width, b.height)
    if (s >= 1f) return b
    val r = Bitmap.createScaledBitmap(b, max(1, (b.width * s).roundToInt()), max(1, (b.height * s).roundToInt()), true)
    if (r !== b) b.recycle()
    return r
}

/** For preview: loads the current board's images in the background (plus the next ones). */
class AsyncAssets(private val store: ProjectStore, private val composer: FrameComposer) {
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = HashMap<Int, SceneAsset>()
    private val loading = HashSet<Int>()

    @Synchronized
    fun get(i: Int): SceneAsset? {
        val a = cache[i]
        if (a == null) request(i)
        request(i + 1)
        request(i + 2)
        val firstOnBoard = composer.boardFirstScene(i)
        cache.keys.filter { it < firstOnBoard || it > i + 4 }.forEach { cache.remove(it) }
        return a
    }

    @Synchronized
    private fun request(i: Int) {
        if (i !in 0 until composer.sceneCount || cache.containsKey(i) || i in loading) return
        loading.add(i)
        exec.execute {
            val a = runCatching { composer.loadAsset(store, i) }.getOrDefault(SceneAsset(null, null))
            synchronized(this) { cache[i] = a; loading.remove(i) }
        }
    }

    fun shutdown() = exec.shutdownNow()
}

/**
 * Builds the video frame for any time (ms), VideoScribe style:
 * scenes are spread over boards (planned by [BoardPlanner]); every visual appears at its own
 * free spot on the board exactly when its line is spoken — drawn, popped, slid, faded or morphed —
 * while the camera glides to it; then the board pulls back and the next board comes in.
 * Used by both preview and export, so both look identical.
 */
class FrameComposer(
    private val project: Project,
    val outW: Int,
    val outH: Int,
    /** Loudness of the voiceover (from the offline sync), used to time on-screen text to the words. */
    envelope: com.gk.drawai.timing.Envelope? = null,
    /** Channel logo for the end card (shown instead of the title), or null. */
    logo: Bitmap? = null,
) {
    private val timer = com.gk.drawai.timing.WordTimer(envelope)
    private val free = project.boardMode == BoardMode.FREE
    val boards: List<BoardSpec> = BoardPlanner.plan(project, outW / outH.toFloat())
    val sceneCount = project.scenes.size
    private val boardOf = IntArray(sceneCount)
    private val itemOf = IntArray(sceneCount)

    /** Colour-filling style of every scene: its own choice, the project's single style, or the mix. */
    private val fills: IntArray = FillStyles.forProject(project)

    fun fillOf(scene: Int): FillStyle = FillStyles.get(fills.getOrElse(scene) { 0 })

    private val textPainter = TextPainter()
    private val textRect = RectF()

    /** When each scene's on-screen text appears: the moment its words are spoken. */
    private val textStart = LongArray(sceneCount)
    /** How long the text's animation takes: about as long as saying the words. */
    private val textAnimMs = FloatArray(sceneCount) { 600f }

    init {
        boards.forEachIndexed { bi, b -> b.items.forEachIndexed { k, it -> boardOf[it.scene] = bi; itemOf[it.scene] = k } }
        boards.forEach { b ->
            b.items.forEach {
                val tx = it.text ?: return@forEach
                val sc = project.scenes[it.scene]
                textStart[it.scene] = timer.phraseStart(sc, project.cues, tx.source)
                val letters = { t: String -> t.count { c -> c.isLetterOrDigit() }.coerceAtLeast(1) }
                val spoken = sc.durationMs * 0.85f * letters(tx.source) / letters(sc.text)
                val cap = when (tx.anim) {
                    com.gk.drawai.model.TextAnim.DRAW -> 1500f
                    com.gk.drawai.model.TextAnim.TYPE, com.gk.drawai.model.TextAnim.BOUNCE, com.gk.drawai.model.TextAnim.WAVE -> 1200f
                    else -> 700f
                }
                textAnimMs[it.scene] = (spoken + 250f).coerceIn(350f, cap)
            }
        }
    }

    /** Time (ms) the on-screen text of [scene] starts (for tests and the editor). */
    fun textStartOf(scene: Int): Long = textStart.getOrElse(scene) { 0L }

    fun boardFirstScene(scene: Int): Int = boards.getOrNull(boardOf.getOrElse(scene) { 0 })?.first ?: 0

    private fun itemFor(scene: Int): BoardItem? = boards.getOrNull(boardOf.getOrElse(scene) { -1 })?.items?.getOrNull(itemOf[scene])

    /** Pixel size each scene's image is prepared at (bigger than its spot, so camera zoom stays sharp). */
    fun assetSize(scene: Int): Pair<Int, Int> {
        if (!free) return outW to outH
        val r = itemFor(scene)?.rect ?: NRect.FULL
        val side = max(r.w * outW, r.h * outH)
        val s = (side * 1.5f).roundToInt().coerceIn(64, 760)
        return s to s
    }

    /** Loads (and, on doodle boards, cuts out) one scene image. Safe to call on any thread. */
    fun loadAsset(store: ProjectStore, index: Int): SceneAsset {
        val scene = project.scenes.getOrNull(index) ?: return SceneAsset(null, null)
        val name = scene.imageFile ?: return SceneAsset(null, null)
        val f = store.file(project, name)
        val (aw, ah) = assetSize(index)
        if (!free) {
            val bmp = BitmapUtil.loadCropped(f, aw, ah) ?: return SceneAsset(null, null)
            return SceneAsset(bmp, PlanCache.get(f, "full${aw}x$ah") { StrokeExtractor.extract(bmp) })
        }
        val src = decodeMax(f, 720) ?: return SceneAsset(null, null)
        val cut = project.cutout && scene.removeBg
        val piece = if (cut) Cutout.process(src).bitmap else Cutout.card(src)
        if (piece !== src) src.recycle()
        // Fit the piece into the square asset, centred, on transparent
        val out = Bitmap.createBitmap(aw, ah, Bitmap.Config.ARGB_8888)
        val s = min(aw / piece.width.toFloat(), ah / piece.height.toFloat())
        val m = Matrix().apply {
            postScale(s, s)
            postTranslate((aw - piece.width * s) / 2f, (ah - piece.height * s) / 2f)
        }
        Canvas(out).drawBitmap(piece, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        piece.recycle()
        val plan = PlanCache.get(f, "free$aw:$cut") {
            val white = Cutout.onWhite(out)
            StrokeExtractor.extract(white).also { white.recycle() }
        }
        return SceneAsset(out, plan)
    }

    // ---------- per-item drawing state of the current board ----------

    private class Slot {
        var asset: SceneAsset? = null
        var renderer: SceneRenderer? = null
        var bmp: Bitmap? = null
        var canvas: Canvas? = null
        var done = false
    }

    private var slots = Array(0) { Slot() }
    private val rendererPool = HashMap<Long, ArrayDeque<Pair<SceneRenderer, Bitmap>>>()

    private fun key(w: Int, h: Int) = w.toLong() * 100_000 + h

    private fun releaseSlots() {
        for (s in slots) {
            val r = s.renderer ?: continue
            rendererPool.getOrPut(key(r.outW, r.outH)) { ArrayDeque() }.apply { if (size < 4) add(r to s.bmp!!) }
        }
    }

    private fun obtain(w: Int, h: Int): Pair<SceneRenderer, Bitmap> =
        rendererPool[key(w, h)]?.removeLastOrNull() ?: (newRenderer(w, h) to Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))

    private fun newRenderer(w: Int, h: Int) = SceneRenderer(w, h).apply {
        sketchEnd = project.sketchPortion.coerceIn(0.2f, 0.8f)
        colorEnd = (sketchEnd + 0.38f).coerceAtMost(0.93f)
        transparent = free
        kenBurns = !free
        penScale = if (free) 0.009f else 0.0045f
        paperColor = theme.paper
        if (theme.dark) inkColor = Color.rgb(240, 238, 230) // chalk lines
    }

    private val theme = project.boardTheme
    private val paper = theme.paper
    /** Board texture (paper grain, grid, lines, chalkboard), drawn in board space so it moves with the camera. */
    private val boardBg: Bitmap? = BoardBackground.make(theme, outW, outH)
    private val vignette: Paint? = if (!project.vignette) null else Paint().apply {
        shader = android.graphics.RadialGradient(
            outW / 2f, outH / 2f, kotlin.math.hypot(outW / 2f, outH / 2f),
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(if (theme.dark) 110 else 62, 20, 16, 10)),
            floatArrayOf(0f, 0.62f, 1f), android.graphics.Shader.TileMode.CLAMP,
        )
    }
    private val cur = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val curCanvas = Canvas(cur)
    private val prev = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val prevCanvas = Canvas(prev)
    private var hasPrev = false
    private var currentBoard = -1

    // last visual of the previous board (for a morph across boards)
    private var morphSrc: Bitmap? = null
    private var morphSrcRect = NRect.FULL
    private var morphSrcRot = 0f

    private val captions = CaptionPainter(outW, outH)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val m = Matrix()
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY; textSize = minOf(outW, outH) / 24f; textAlign = Paint.Align.CENTER
    }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.LTGRAY; strokeWidth = max(2f, minOf(outW, outH) / 300f)
        pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }

    private fun ease(t: Float) = BoardPlanner.ease(t)

    /** @return true if the frame is complete (all needed images were ready). */
    fun render(canvas: Canvas, tMs: Long, assets: (Int) -> SceneAsset?): Boolean {
        if (hookMs > 0 && tMs < hookMs + 700) {
            // Hook: the board starts zoomed in and eases out while the big title punches in
            val z = 1f + 0.14f * (1 - ease((tMs / (hookMs + 700f)).coerceIn(0f, 1f)))
            canvas.save()
            canvas.scale(z, z, outW / 2f, outH / 2f)
            val ok = renderBoard(canvas, tMs, assets, tMs > hookMs)
            canvas.restore()
            drawHook(canvas, tMs)
            return ok
        }
        val end = project.totalDurationMs
        val outroT = tMs - end
        if (project.outroMs <= 0L || outroT < 0) return renderBoard(canvas, tMs, assets, true)
        // Outro: the finished last board stays behind the end card
        val ok = renderBoard(canvas, end - 1, assets, false)
        drawOutro(canvas, outroT)
        return ok
    }

    /** End card logo, ready to draw (round-cut if wanted, with a white rim). */
    private val outroLogo: Bitmap? = logo?.let { prepareLogo(it, project.logoRound) }
    private val outroTitle: String? = if (outroLogo != null) null else (project.yt.title.ifBlank { project.name })
        .takeIf { it.isNotBlank() && !it.startsWith("New Video") && !it.startsWith("Video ") }
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val logoShadow = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun prepareLogo(src: Bitmap, round: Boolean): Bitmap {
        val maxSide = 640
        val sc = min(1f, maxSide / max(src.width, src.height).toFloat())
        if (!round) return if (sc < 1f) Bitmap.createScaledBitmap(src, (src.width * sc).toInt().coerceAtLeast(1), (src.height * sc).toInt().coerceAtLeast(1), true) else src
        // centre square → circle with a white rim
        val side = min(src.width, src.height)
        val d = min(maxSide, side)
        val out = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val rim = d * 0.035f
        p.color = Color.WHITE
        c.drawCircle(d / 2f, d / 2f, d / 2f, p)
        val inner = d / 2f - rim
        c.save()
        val clip = android.graphics.Path().apply { addCircle(d / 2f, d / 2f, inner, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        val sx = (src.width - side) / 2
        val sy = (src.height - side) / 2
        c.drawBitmap(src, android.graphics.Rect(sx, sy, sx + side, sy + side), RectF(d / 2f - inner, d / 2f - inner, d / 2f + inner, d / 2f + inner), p)
        c.restore()
        return out
    }

    /** Logo pops in (small bounce and turn), then floats gently. */
    private fun drawOutroLogo(canvas: Canvas, logo: Bitmap, t: Long) {
        val pt = ((t - 250) / 650f).coerceIn(0f, 1f)
        if (pt <= 0f) return
        val s = BoardPlanner.backOut(pt)
        val box = min(outH * 0.44f, outW * 0.5f)
        val k = box / max(logo.width, logo.height)
        val lw = logo.width * k
        val lh = logo.height * k
        val cx = outW / 2f
        val cy = outH * 0.4f + kotlin.math.sin(t / 520.0).toFloat() * outH * 0.006f * pt
        val r = RectF(cx - lw / 2, cy - lh / 2, cx + lw / 2, cy + lh / 2)
        canvas.save()
        canvas.rotate(-10f * (1 - pt), cx, cy)
        canvas.scale(s, s, cx, cy)
        // soft shadow under the logo
        logoShadow.color = Color.argb((50 * pt).toInt(), 0, 0, 0)
        logoShadow.maskFilter = android.graphics.BlurMaskFilter(box * 0.04f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        val off = box * 0.025f
        if (project.logoRound) canvas.drawCircle(cx + off * 0.3f, cy + off, lw / 2, logoShadow)
        else canvas.drawRoundRect(RectF(r.left + off * 0.3f, r.top + off, r.right + off * 0.3f, r.bottom + off), box * 0.04f, box * 0.04f, logoShadow)
        canvas.drawBitmap(logo, null, r, logoPaint)
        canvas.restore()
    }
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 33, 23) }
    private val pillText = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val veil = Paint().apply { color = paper }
    private val inkDark = if (theme.dark) Color.rgb(244, 241, 232) else Color.rgb(34, 34, 38)

    /** Title of the hook ("" in the project = automatic), null = no hook. */
    val hookTitle: String? = if (!project.hook || project.scenes.isEmpty()) null else project.hookText.trim()
        .ifBlank { project.yt.title.trim() }
        .ifBlank { project.name.trim().takeIf { !it.startsWith("New Video") && !it.startsWith("Video ") } ?: "" }
        .ifBlank { project.scenes.first().text.trim().split(Regex("\\s+")).take(7).joinToString(" ").trimEnd('.', '।', ',') }
        .take(60).ifBlank { null }
    /** How long the hook title stays (ms); 0 = no hook. */
    val hookMs: Long = if (hookTitle == null) 0L else min(2800L, max(1500L, project.totalDurationMs / 3))

    private fun drawHook(canvas: Canvas, t: Long) {
        val title = hookTitle ?: return
        val out = ((t - (hookMs - 500)) / 500f).coerceIn(0f, 1f)
        val a = ((t / 250f).coerceIn(0f, 1f) * (1 - ease(out)))
        if (a <= 0f) return
        veil.alpha = (205 * a).toInt()
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), veil)
        veil.alpha = 255
        val item = com.gk.drawai.board.TextItem(title, NRect.FULL, com.gk.drawai.model.TextAnim.STAMP, inkDark, 0, -1.5f, true, false)
        canvas.saveLayerAlpha(0f, 0f, outW.toFloat(), outH.toFloat(), (255 * a).toInt())
        val sc = 1f + 0.05f * (t / hookMs.toFloat()).coerceIn(0f, 1f) // keeps moving a little
        canvas.scale(sc, sc, outW / 2f, outH / 2f)
        textRect.set(outW * 0.08f, outH * 0.27f, outW * 0.92f, outH * 0.68f)
        textPainter.draw(canvas, item, textRect, ((t - 60) / 420f).coerceIn(0f, 1f))
        canvas.restore()
    }

    /** End card: paper veil, the title written by hand, then a "Like & Subscribe" button pops up. */
    private fun drawOutro(canvas: Canvas, t: Long) {
        val v = ease(t / 600f)
        veil.alpha = (225 * v).toInt()
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), veil)
        val title = outroTitle
        val logo = outroLogo
        if (logo != null) drawOutroLogo(canvas, logo, t)
        if (title != null) {
            val item = com.gk.drawai.board.TextItem(title, NRect.FULL, com.gk.drawai.model.TextAnim.DRAW, inkDark, 0, 0f, true, false)
            textRect.set(outW * 0.1f, outH * 0.2f, outW * 0.9f, outH * 0.46f)
            textPainter.draw(canvas, item, textRect, ((t - 300) / 1600f).coerceIn(0f, 1f))
        }
        val label = project.outroText.ifBlank { "Like & Subscribe" }
        val pt = ((t - (if (title != null) 1500 else if (logo != null) 1100 else 400)) / 600f).coerceIn(0f, 1f)
        if (pt <= 0f) return
        val s = BoardPlanner.backOut(pt)
        pillText.textSize = minOf(outW, outH) / 13f
        val tw = pillText.measureText(label)
        val cy = outH * (if (title != null) 0.64f else if (logo != null) 0.78f else 0.5f)
        val h = pillText.textSize * 1.9f
        val r = RectF(outW / 2f - tw / 2 - h * 0.6f, cy - h / 2, outW / 2f + tw / 2 + h * 0.6f, cy + h / 2)
        canvas.save()
        canvas.scale(s, s, r.centerX(), r.centerY())
        canvas.drawRoundRect(r, h / 2, h / 2, pill)
        canvas.drawText(label, r.centerX(), r.centerY() + pillText.textSize * 0.35f, pillText)
        canvas.restore()
    }

    private var extraScale = 1f

    private fun renderBoard(canvas: Canvas, tMs: Long, assets: (Int) -> SceneAsset?, withCaptions: Boolean): Boolean {
        val scenes = project.scenes
        val idx = Timing.sceneIndexAt(scenes, tMs)
        if (idx < 0 || boards.isEmpty()) {
            canvas.drawColor(paper)
            canvas.drawText("Create scenes first", outW / 2f, outH / 2f, hint)
            return true
        }
        val bi = boardOf[idx]
        val spec = boards[bi]
        if (bi != currentBoard) {
            hasPrev = currentBoard >= 0 && bi == currentBoard + 1 && spec.transition != BoardTransition.CUT
            if (hasPrev) {
                prevCanvas.drawBitmap(cur, 0f, 0f, null)
                // remember the old board's last visual for a morph into this board
                val last = slots.lastOrNull()
                morphSrc?.recycle()
                morphSrc = last?.takeIf { it.asset?.bitmap != null }?.bmp?.copy(Bitmap.Config.ARGB_8888, false)
                boards[currentBoard].items.lastOrNull()?.let { morphSrcRect = it.rect; morphSrcRot = it.rotation }
            }
            releaseSlots()
            slots = Array(spec.items.size) { Slot() }
            currentBoard = bi
        }

        val boardStart = scenes[spec.first].startMs
        val trDur = min(650f, scenes[spec.first].durationMs * 0.4f).coerceAtLeast(1f)
        val tr = ((tMs - boardStart) / trDur).coerceIn(0f, 1f)
        val inTransition = hasPrev && tr < 1f

        // ---- the board, seen through the camera ----
        curCanvas.drawColor(paper)
        val cam = camera(spec, idx, tMs)
        if (boardBg != null) {
            curCanvas.save()
            curCanvas.scale(1f / cam.w, 1f / cam.h)
            curCanvas.translate(-cam.x * outW, -cam.y * outH)
            curCanvas.drawBitmap(boardBg, 0f, 0f, bmpPaint)
            curCanvas.restore()
        }
        if (inTransition && spec.transition == BoardTransition.MORPH) {
            // old board clears quickly, so only the morphing visual travels (no ghosting)
            bmpPaint.alpha = (255 * (1 - ease((tr * 2.5f).coerceAtMost(1f)))).toInt()
            curCanvas.drawBitmap(prev, 0f, 0f, bmpPaint)
            bmpPaint.alpha = 255
        }
        curCanvas.save()
        curCanvas.scale(1f / cam.w, 1f / cam.h)
        curCanvas.translate(-cam.x * outW, -cam.y * outH)

        var complete = true
        // a visual that has morphed into a later one is no longer shown
        val hidden = BooleanArray(spec.items.size)
        spec.items.forEachIndexed { k, it -> if (it.scene <= idx && it.morphFrom >= 0) hidden[it.morphFrom] = true }

        spec.items.forEachIndexed { k, item ->
            if (item.scene > idx) return@forEachIndexed
            val sc = scenes[item.scene]
            val a = assets(item.scene)
            if (a == null) { complete = false; return@forEachIndexed }
            val slot = slots[k]
            if (!prepare(slot, a, item.scene)) {
                drawPlaceholder(item)
                return@forEachIndexed
            }
            val local = (tMs - sc.startMs).toFloat()
            val current = item.scene == idx
            // drawing progress: only DRAW really draws; the others show the finished picture
            val drawn = item.anim == VisualAnim.DRAW || item.anim == VisualAnim.MORPH
            val p = when {
                !drawn || !current -> 1f
                else -> (local / sc.durationMs).coerceIn(0f, 1f)
            }
            if (p >= 1f) {
                if (!slot.done) { slot.renderer!!.render(slot.canvas!!, 1f); slot.done = true }
            } else {
                slot.renderer!!.render(slot.canvas!!, p); slot.done = false
            }
            if (hidden[k]) return@forEachIndexed
            // the visual being talked about "breathes" a little once it is complete
            val settled = if (drawn) p >= slot.renderer!!.colorEnd else local > 1200f
            extraScale = if (current && settled) 1f + 0.012f * kotlin.math.sin(local / 2600f * 6.283f) else 1f
            drawEntering(item, slot.bmp!!, local, sc.durationMs.toFloat(), spec)
            extraScale = 1f
        }
        // On-screen texts, each a moment after its visual starts
        spec.items.forEachIndexed { k, item ->
            val tx = item.text ?: return@forEachIndexed
            if (item.scene > idx || hidden[k]) return@forEachIndexed
            val sc = scenes[item.scene]
            val animMs = textAnimMs[item.scene]
            // starts exactly when its words are spoken (the text stays once shown)
            val tt = if (item.scene < idx && tMs >= sc.endMs) 1f else ((tMs - textStart[item.scene]) / animMs).coerceIn(0f, 1f)
            textRect.set(tx.rect.x * outW, tx.rect.y * outH, tx.rect.right * outW, tx.rect.bottom * outH)
            textPainter.draw(curCanvas, tx, textRect, tt)
            if (tx.emphasis > 0) {
                val shown = if (item.scene < idx && tMs >= sc.endMs) 1f
                else ((tMs - emphasisStart(item.scene)) / 550f).coerceIn(0f, 1f)
                if (shown > 0f) drawEmphasis(item, textRect, shown)
            }
        }
        curCanvas.restore()

        // ---- board → screen, with the transition from the previous board ----
        if (inTransition) {
            val e = ease(tr)
            when (spec.transition) {
                BoardTransition.SLIDE -> {
                    canvas.drawBitmap(prev, -e * outW, 0f, null)
                    canvas.drawBitmap(cur, (1 - e) * outW, 0f, null)
                }
                BoardTransition.ZOOM -> {
                    canvas.drawColor(paper)
                    val sIn = 0.9f + 0.1f * e
                    canvas.save(); canvas.scale(sIn, sIn, outW / 2f, outH / 2f)
                    bmpPaint.alpha = (255 * e).toInt(); canvas.drawBitmap(cur, 0f, 0f, bmpPaint)
                    canvas.restore()
                    val sOut = 1f + 0.6f * e
                    canvas.save(); canvas.scale(sOut, sOut, outW / 2f, outH / 2f)
                    bmpPaint.alpha = (255 * (1 - e)).toInt(); canvas.drawBitmap(prev, 0f, 0f, bmpPaint)
                    canvas.restore()
                    bmpPaint.alpha = 255
                }
                BoardTransition.FADE -> {
                    canvas.drawBitmap(prev, 0f, 0f, null)
                    bmpPaint.alpha = (255 * e).toInt(); canvas.drawBitmap(cur, 0f, 0f, bmpPaint); bmpPaint.alpha = 255
                }
                else -> canvas.drawBitmap(cur, 0f, 0f, null) // MORPH (blended above) / CUT
            }
        } else {
            canvas.drawBitmap(cur, 0f, 0f, null)
        }

        vignette?.let { canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), it) }

        if (project.showCaptions && withCaptions) {
            val cue = Timing.cueAt(project.cues, tMs)
            val (text, a, b) = when {
                cue != null -> Triple(cue.text, cue.startMs, cue.endMs)
                project.cues.isEmpty() -> Triple(scenes[idx].text, scenes[idx].startMs, scenes[idx].endMs)
                else -> Triple(null, 0L, 1L)
            }
            val prog = if (project.karaoke) timer.spokenShare(a, b, tMs) else -1f
            captions.draw(canvas, text, prog)
        }
        return complete
    }

    /** Makes sure the slot has a renderer for this asset. @return false if the scene has no image. */
    private fun prepare(slot: Slot, a: SceneAsset, scene: Int): Boolean {
        val bmp = a.bitmap ?: return false
        if (slot.asset !== a) {
            if (slot.renderer == null || slot.renderer!!.outW != bmp.width || slot.renderer!!.outH != bmp.height) {
                slot.renderer?.let { r -> rendererPool.getOrPut(key(r.outW, r.outH)) { ArrayDeque() }.add(r to slot.bmp!!) }
                val (r, b) = obtain(bmp.width, bmp.height)
                slot.renderer = r; slot.bmp = b; slot.canvas = Canvas(b)
            }
            slot.renderer!!.fill = fillOf(scene)
            slot.renderer!!.setScene(bmp, a.plan)
            slot.asset = a
            slot.done = false
        }
        return true
    }

    /** Draws one visual with its entrance animation. Coordinates are board pixels (camera applied). */
    private fun drawEntering(item: BoardItem, bmp: Bitmap, local: Float, dur: Float, spec: BoardSpec) {
        fun animT(maxMs: Float, frac: Float) = (local / min(maxMs, dur * frac).coerceAtLeast(1f)).coerceIn(0f, 1f)
        when (item.anim) {
            VisualAnim.POP -> {
                val t = animT(650f, 0.35f)
                val s = BoardPlanner.backOut(t).coerceAtLeast(0f)
                if (s > 0.01f) drawBitmapIn(bmp, item.rect, item.rotation * (2 - t), s, 0f, 0f, (255 * min(1f, t * 3)).toInt())
            }
            VisualAnim.SLIDE -> {
                val e = ease(animT(850f, 0.4f))
                val r = item.rect
                val off = 1 - e
                val (dx, dy) = when (item.slideFrom) {
                    0 -> -(r.right + 0.05f) * outW * off to 0f
                    1 -> 0f to -(r.bottom + 0.05f) * outH * off
                    2 -> (1.05f - r.x) * outW * off to 0f
                    else -> 0f to (1.05f - r.y) * outH * off
                }
                drawBitmapIn(bmp, r, item.rotation + 8f * off, 1f, dx, dy, 255)
            }
            VisualAnim.FADE -> {
                val e = ease(animT(900f, 0.4f))
                drawBitmapIn(bmp, item.rect, item.rotation, 0.94f + 0.06f * e, 0f, 0f, (255 * e).toInt())
            }
            VisualAnim.MORPH -> {
                val e = ease(animT(1100f, 0.45f))
                val (src, srcRect, srcRot) = if (item.morphFrom >= 0) {
                    val j = item.morphFrom
                    Triple(slots[j].bmp.takeIf { slots[j].asset?.bitmap != null }, spec.items[j].rect, spec.items[j].rotation)
                } else Triple(morphSrc, morphSrcRect, morphSrcRot)
                val rect = NRect.lerp(srcRect, item.rect, e)
                val rot = srcRot + (item.rotation - srcRot) * e
                // squash-and-stretch so it reads as a shape change, not just a crossfade
                val squash = 1f - 0.12f * kotlin.math.sin(e * Math.PI.toFloat())
                if (src != null && e < 1f) drawBitmapIn(src, rect, rot, squash, 0f, 0f, (255 * (1 - e)).toInt())
                drawBitmapIn(bmp, rect, rot, squash, 0f, 0f, if (src == null) (255 * e).toInt() else (255 * min(1f, e * 1.3f)).toInt())
            }
            else -> drawBitmapIn(bmp, item.rect, item.rotation, 1f, 0f, 0f, 255) // DRAW: the renderer animates
        }
    }

    private fun drawBitmapIn(bmp: Bitmap, r: NRect, rotation: Float, scale: Float, dx: Float, dy: Float, alpha: Int) {
        if (alpha <= 0) return
        val rw = r.w * outW
        val rh = r.h * outH
        val s = min(rw / bmp.width, rh / bmp.height) * scale * extraScale
        m.reset()
        m.postTranslate(-bmp.width / 2f, -bmp.height / 2f)
        m.postScale(s, s)
        if (rotation != 0f) m.postRotate(rotation)
        m.postTranslate(r.cx * outW + dx, r.cy * outH + dy)
        bmpPaint.alpha = alpha.coerceIn(0, 255)
        curCanvas.drawBitmap(bmp, m, bmpPaint)
        bmpPaint.alpha = 255
    }

    private fun drawPlaceholder(item: BoardItem) {
        val r = RectF(item.rect.x * outW, item.rect.y * outH, item.rect.right * outW, item.rect.bottom * outH)
        r.inset(r.width() * 0.08f, r.height() * 0.08f)
        curCanvas.drawRoundRect(r, 18f, 18f, dash)
        curCanvas.drawText("(No image yet)", r.centerX(), r.centerY(), hint)
    }

    // ---------- marker marks on key points ----------

    /** When the marker mark of [scene] starts: right after its text has appeared. */
    private fun emphasisStart(scene: Int): Long = textStart[scene] + textAnimMs[scene].toLong() + 150

    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        color = if (theme.dark) Color.rgb(255, 214, 102) else Color.argb(235, 214, 48, 49)
        strokeWidth = max(3f, minOf(outW, outH) / 150f)
    }
    private val markPaths = HashMap<Int, android.graphics.PathMeasure>()
    private val markHeads = HashMap<Int, FloatArray>()
    private val segment = android.graphics.Path()

    private fun drawEmphasis(item: BoardItem, tr: RectF, t: Float) {
        val tx = item.text ?: return
        val pm = markPaths.getOrPut(item.scene) { markPath(item, tx.emphasis, textPainter.inkBounds(tx, tr)) }
        segment.reset()
        pm.getSegment(0f, pm.length * ease(t), segment, true)
        curCanvas.drawPath(segment, marker)
        val head = markHeads[item.scene]
        if (head != null && t > 0.8f) {
            val hl = marker.strokeWidth * 5f * (t - 0.8f) / 0.2f
            for (sgn in intArrayOf(-1, 1)) {
                val ang = head[2] + Math.PI.toFloat() + sgn * 0.5f
                curCanvas.drawLine(head[0], head[1], head[0] + kotlin.math.cos(ang) * hl, head[1] + kotlin.math.sin(ang) * hl, marker)
            }
        }
    }

    /** Where a line from ([fx],[fy]) in direction ([dx],[dy]) leaves [r] (0..1 of the direction). */
    private fun exitT(r: RectF, fx: Float, fy: Float, dx: Float, dy: Float): Float {
        var best = 1f
        if (dx != 0f) for (x in floatArrayOf(r.left, r.right)) {
            val t = (x - fx) / dx
            if (t > 0 && t < best && kotlin.math.abs(fy + dy * t - r.centerY()) <= r.height() / 2) best = t
        }
        if (dy != 0f) for (y in floatArrayOf(r.top, r.bottom)) {
            val t = (y - fy) / dy
            if (t > 0 && t < best && kotlin.math.abs(fx + dx * t - r.centerX()) <= r.width() / 2) best = t
        }
        return best
    }

    private fun markPath(item: BoardItem, kind: Int, tr: RectF): android.graphics.PathMeasure {
        val rnd = kotlin.random.Random(project.layoutSeed + item.scene * 977L)
        val path = android.graphics.Path()
        val vis = RectF(item.rect.x * outW, item.rect.y * outH, item.rect.right * outW, item.rect.bottom * outH)
        var k = kind
        if (k == 2) {
            // arrow from the text to its picture; if they are too close, circle the text instead
            val sx = tr.centerX(); val sy = tr.centerY()
            val dx = vis.centerX() - sx; val dy = vis.centerY() - sy
            val dist = kotlin.math.hypot(dx, dy)
            val pad = marker.strokeWidth * 3
            val t0 = exitT(RectF(tr).apply { inset(-pad, -pad) }, sx, sy, dx, dy)
            val inner = RectF(vis).apply { inset(vis.width() * 0.16f, vis.height() * 0.16f) }
            val t1 = 1f - exitT(inner, vis.centerX(), vis.centerY(), -dx, -dy)
            if (t1 - t0 > 0.12f && dist * (t1 - t0) > minOf(outW, outH) * 0.06f) {
                val ax = sx + dx * t0; val ay = sy + dy * t0
                val bx = sx + dx * t1; val by = sy + dy * t1
                val bend = (if (rnd.nextBoolean()) 1 else -1) * 0.22f
                val cx = (ax + bx) / 2 - (by - ay) * bend; val cy = (ay + by) / 2 + (bx - ax) * bend
                path.moveTo(ax, ay)
                path.quadTo(cx, cy, bx, by)
                markHeads[item.scene] = floatArrayOf(bx, by, kotlin.math.atan2(by - cy, bx - cx))
                return android.graphics.PathMeasure(path, false)
            }
            k = 1
        }
        val r = RectF(tr).apply { inset(-tr.height() * 0.35f - marker.strokeWidth * 2, -tr.height() * 0.3f - marker.strokeWidth * 2) }
        if (k == 3) {
            // a quick hand-drawn box, corners overshooting a little
            val j = { rnd.nextFloat() * marker.strokeWidth * 1.5f }
            path.moveTo(r.left - j(), r.top + j())
            path.lineTo(r.right + j() * 2, r.top - j())
            path.lineTo(r.right - j(), r.bottom + j())
            path.lineTo(r.left + j(), r.bottom - j())
            path.lineTo(r.left + j(), r.top - j() * 2)
        } else {
            // a circle in one stroke, a bit more than once round
            val phase = rnd.nextFloat() * 6.28f
            val a0 = -2.6 + rnd.nextDouble() * 0.6
            val steps = 72
            for (i in 0..steps) {
                val f = i / steps.toFloat()
                val ang = a0 + f * 2 * Math.PI * 1.12
                val wob = 1f + 0.035f * kotlin.math.sin(3 * ang.toFloat() + phase) + 0.05f * f
                val x = r.centerX() + kotlin.math.cos(ang).toFloat() * r.width() / 2 * 1.12f * wob
                val y = r.centerY() + kotlin.math.sin(ang).toFloat() * r.height() / 2 * 1.22f * wob
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        return android.graphics.PathMeasure(path, false)
    }

    // ---------- sound ----------

    /** Every sound effect of the video, at the moment its picture, text or mark appears. */
    fun soundEvents(): List<SoundEvent> {
        val S = SfxBank.Kind.SCRIBBLE
        val P = SfxBank.Kind.POP
        val W = SfxBank.Kind.WHOOSH
        val D = SfxBank.Kind.DING
        fun ev(k: SfxBank.Kind, at: Long, dur: Long = 0, gain: Float = 1f, pan: Float = 0f) = SoundEvent(k, max(0L, at), dur, gain, pan)
        val out = ArrayList<SoundEvent>()
        val sketch = project.sketchPortion.coerceIn(0.2f, 0.8f)
        val scenes = project.scenes
        if (hookMs > 0) out.add(ev(SfxBank.Kind.IMPACT, 60))
        boards.forEachIndexed { bi, b ->
            if (bi > 0) when (b.transition) {
                BoardTransition.SLIDE, BoardTransition.ZOOM -> out.add(ev(W, scenes[b.first].startMs - 80))
                BoardTransition.MORPH -> out.add(ev(W, scenes[b.first].startMs, gain = 0.7f))
                else -> {}
            }
            for (item in b.items) {
                val sc = scenes[item.scene]
                val pan = ((item.rect.cx - 0.5f) * 0.6f).coerceIn(-0.4f, 0.4f)
                when (item.anim) {
                    VisualAnim.DRAW, VisualAnim.MORPH -> out.add(ev(S, sc.startMs + 60, min(7000L, (sc.durationMs * sketch).toLong()), pan = pan))
                    VisualAnim.POP -> out.add(ev(P, sc.startMs, pan = pan))
                    VisualAnim.SLIDE -> out.add(ev(W, sc.startMs - 60, gain = 0.6f, pan = pan))
                    else -> {}
                }
                val tx = item.text ?: continue
                val ts = textStart[item.scene]
                val tp = ((tx.rect.cx - 0.5f) * 0.6f).coerceIn(-0.4f, 0.4f)
                when (tx.anim) {
                    com.gk.drawai.model.TextAnim.DRAW -> out.add(ev(S, ts, (textAnimMs[item.scene] * 0.9f).toLong(), 0.8f, tp))
                    com.gk.drawai.model.TextAnim.POP, com.gk.drawai.model.TextAnim.STAMP, com.gk.drawai.model.TextAnim.BOUNCE,
                    com.gk.drawai.model.TextAnim.ZOOM -> out.add(ev(P, ts, gain = 0.6f, pan = tp))
                    else -> {}
                }
                if (tx.emphasis > 0) {
                    out.add(ev(D, ts + 80, gain = 0.9f, pan = tp))
                    out.add(ev(S, emphasisStart(item.scene), 480, 0.9f, tp))
                }
            }
        }
        if (project.outroMs > 0) {
            val end = project.totalDurationMs
            if (outroTitle != null) out.add(ev(S, end + 300, 1500, 0.8f))
            if (outroLogo != null) out.add(ev(P, end + 300))
            out.add(ev(P, end + (if (outroTitle != null) 1500 else if (outroLogo != null) 1100 else 400)))
        }
        return out.sortedBy { it.atMs }
    }

    /**
     * Camera: glides to the visual being drawn (with some board around it), and pulls back
     * to show the whole board near the end of the board's last line.
     */
    private fun camera(spec: BoardSpec, idx: Int, t: Long): NRect {
        if (!free || !project.cameraMoves) return NRect.FULL
        val k = itemOf[idx]
        val sc = project.scenes[idx]
        val from = if (k == 0) NRect.FULL else spec.focus[k - 1]
        var cam = NRect.lerp(from, spec.focus[k], ease((t - sc.startMs) / 900f))
        // slow push-in while the line is spoken, so the picture never feels frozen
        val push = 1f - 0.06f * ((t - sc.startMs).toFloat() / sc.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        cam = NRect(cam.cx - cam.w * push / 2, cam.cy - cam.h * push / 2, cam.w * push, cam.h * push)
        if (idx == spec.last) {
            val back = min(1600f, sc.durationMs * 0.3f)
            val bs = sc.endMs - back
            if (t > bs) cam = NRect.lerp(cam, NRect.FULL, ease((t - bs) / back))
        }
        return cam
    }
}

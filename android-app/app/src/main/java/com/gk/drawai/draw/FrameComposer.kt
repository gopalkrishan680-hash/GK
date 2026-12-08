package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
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
    }

    private val paper = Color.rgb(253, 251, 245)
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
        val end = project.totalDurationMs
        val outroT = tMs - end
        if (project.outroMs <= 0L || outroT < 0) return renderBoard(canvas, tMs, assets, true)
        // Outro: the finished last board stays behind the end card
        val ok = renderBoard(canvas, end - 1, assets, false)
        drawOutro(canvas, outroT)
        return ok
    }

    private val outroTitle: String? = (project.yt.title.ifBlank { project.name })
        .takeIf { it.isNotBlank() && !it.startsWith("New Video") && !it.startsWith("Video ") }
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 33, 23) }
    private val pillText = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val veil = Paint().apply { color = paperColorForVeil() }

    private fun paperColorForVeil() = Color.rgb(253, 251, 245)

    /** End card: paper veil, the title written by hand, then a "Like & Subscribe" button pops up. */
    private fun drawOutro(canvas: Canvas, t: Long) {
        val v = ease(t / 600f)
        veil.alpha = (225 * v).toInt()
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), veil)
        val title = outroTitle
        if (title != null) {
            val item = com.gk.drawai.board.TextItem(title, NRect.FULL, com.gk.drawai.model.TextAnim.DRAW, Color.rgb(34, 34, 38), 0, 0f, true, false)
            textRect.set(outW * 0.1f, outH * 0.2f, outW * 0.9f, outH * 0.46f)
            textPainter.draw(canvas, item, textRect, ((t - 300) / 1600f).coerceIn(0f, 1f))
        }
        val label = project.outroText.ifBlank { "Like & Subscribe" }
        val pt = ((t - (if (title != null) 1500 else 400)) / 600f).coerceIn(0f, 1f)
        if (pt <= 0f) return
        val s = BoardPlanner.backOut(pt)
        pillText.textSize = minOf(outW, outH) / 13f
        val tw = pillText.measureText(label)
        val cy = outH * (if (title != null) 0.64f else 0.5f)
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
        if (inTransition && spec.transition == BoardTransition.MORPH) {
            // old board clears quickly, so only the morphing visual travels (no ghosting)
            bmpPaint.alpha = (255 * (1 - ease((tr * 2.5f).coerceAtMost(1f)))).toInt()
            curCanvas.drawBitmap(prev, 0f, 0f, bmpPaint)
            bmpPaint.alpha = 255
        }
        val cam = camera(spec, idx, tMs)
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

package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.model.BoardLayout
import com.gk.drawai.model.BoardTransition
import com.gk.drawai.model.Project
import com.gk.drawai.timing.Timing
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

class SceneAsset(val bitmap: Bitmap?, val plan: DrawingPlan?)

/** Cache of drawing plans (by image file + modified time). */
object PlanCache {
    private val map = LinkedHashMap<String, DrawingPlan>(32, 0.75f, true)

    fun get(file: File, compute: () -> DrawingPlan): DrawingPlan {
        val key = file.path + ":" + file.lastModified()
        synchronized(map) { map[key]?.let { return it } }
        val plan = compute()
        synchronized(map) {
            map[key] = plan
            while (map.size > 60) map.remove(map.keys.first())
        }
        return plan
    }
}

fun loadAsset(store: ProjectStore, project: Project, index: Int, outW: Int, outH: Int): SceneAsset {
    val name = project.scenes.getOrNull(index)?.imageFile ?: return SceneAsset(null, null)
    val f = store.file(project, name)
    val bmp = BitmapUtil.loadCropped(f, outW, outH) ?: return SceneAsset(null, null)
    val plan = PlanCache.get(f) { StrokeExtractor.extract(bmp) }
    return SceneAsset(bmp, plan)
}

/** For preview: loads scenes in the background (current board + the next scene). */
class AsyncAssets(
    private val store: ProjectStore,
    private val project: Project,
    private val outW: Int,
    private val outH: Int,
) {
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = HashMap<Int, SceneAsset>()
    private val loading = HashSet<Int>()
    private val keepBack = project.perBoard + 1

    @Synchronized
    fun get(i: Int): SceneAsset? {
        val a = cache[i]
        if (a == null) request(i)
        request(i + 1)
        cache.keys.filter { it < i - keepBack || it > i + 3 }.forEach { cache.remove(it) }
        return a
    }

    @Synchronized
    private fun request(i: Int) {
        if (i !in project.scenes.indices || cache.containsKey(i) || i in loading) return
        loading.add(i)
        exec.execute {
            val a = runCatching { loadAsset(store, project, i, outW, outH) }.getOrDefault(SceneAsset(null, null))
            synchronized(this) { cache[i] = a; loading.remove(i) }
        }
    }

    fun shutdown() = exec.shutdownNow()
}

/**
 * Builds the frame for any time (ms). Scenes are grouped into boards: each scene of a board
 * is drawn in its own spot when its line is spoken, earlier scenes stay on the board,
 * then the next board comes in (slide / fade / cut). Used by both preview and export.
 */
class FrameComposer(private val project: Project, val outW: Int, val outH: Int) {
    private val perBoard = project.perBoard
    private val slotRects: List<RectF> = BoardLayout.slots(perBoard, outW, outH).map {
        RectF(it.x * outW, it.y * outH, (it.x + it.w) * outW, (it.y + it.h) * outH)
    }
    /** Size every scene image must be loaded at. */
    val slotW = max(16, slotRects[0].width().roundToInt())
    val slotH = max(16, slotRects[0].height().roundToInt())

    private val renderers = List(perBoard) {
        SceneRenderer(slotW, slotH).apply {
            style = project.reveal
            sketchEnd = project.sketchPortion.coerceIn(0.2f, 0.8f)
            colorEnd = (sketchEnd + 0.38f).coerceAtMost(0.93f)
        }
    }
    private val paper = renderers[0].paperColor
    private val slotBmps = List(perBoard) { Bitmap.createBitmap(slotW, slotH, Bitmap.Config.ARGB_8888) }
    private val slotCanvases = slotBmps.map { Canvas(it) }
    private val slotAsset = arrayOfNulls<SceneAsset>(perBoard)
    private val slotDone = BooleanArray(perBoard)

    private val board = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val boardCanvas = Canvas(board)
    private val prevBoard = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    private val prevCanvas = Canvas(prevBoard)
    private var hasPrev = false
    private var currentBoard = -1

    private val captions = CaptionPainter(outW, outH)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY; textSize = minOf(outW, outH) / 22f; textAlign = Paint.Align.CENTER
    }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        color = Color.rgb(40, 40, 46); strokeWidth = max(2f, minOf(outW, outH) / 300f)
    }
    private val frameMeasures = slotRects.map { r ->
        val inset = framePaint.strokeWidth
        val path = Path().apply { addRoundRect(RectF(r.left - inset, r.top - inset, r.right + inset, r.bottom + inset), inset * 4, inset * 4, Path.Direction.CW) }
        PathMeasure(path, true)
    }
    private val frameSeg = Path()

    /** @return true if the frame is complete (all needed images were ready). */
    fun render(canvas: Canvas, tMs: Long, assets: (Int) -> SceneAsset?): Boolean {
        val scenes = project.scenes
        val idx = Timing.sceneIndexAt(scenes, tMs)
        if (idx < 0) {
            canvas.drawColor(paper)
            canvas.drawText("Create scenes first", outW / 2f, outH / 2f, hint)
            return true
        }
        val b = idx / perBoard
        if (b != currentBoard) {
            // Moving forward one board: keep the old board for the transition
            hasPrev = b == currentBoard + 1 && currentBoard >= 0 && project.boardTransition != BoardTransition.CUT
            if (hasPrev) prevCanvas.drawBitmap(board, 0f, 0f, null)
            currentBoard = b
            slotAsset.fill(null)
            slotDone.fill(false)
        }

        boardCanvas.drawColor(paper)
        var complete = true
        val first = b * perBoard
        for (k in 0 until perBoard) {
            val si = first + k
            if (si > idx || si >= scenes.size) break
            val a = assets(si)
            if (a == null) { complete = false; drawHint(k, "Loading…"); continue }
            val r = renderers[k]
            if (slotAsset[k] !== a) { r.setScene(a.bitmap, a.plan); slotAsset[k] = a; slotDone[k] = false }
            val sc = scenes[si]
            val p = if (si < idx) 1f else ((tMs - sc.startMs).toFloat() / sc.durationMs).coerceIn(0f, 1f)
            if (si < idx) {
                if (!slotDone[k]) { r.render(slotCanvases[k], 1f); slotDone[k] = true }
            } else {
                r.render(slotCanvases[k], p)
                slotDone[k] = false
            }
            val rect = slotRects[k]
            boardCanvas.drawBitmap(slotBmps[k], rect.left, rect.top, bmpPaint)
            if (a.bitmap == null) drawHint(k, "(No image yet)")
            if (perBoard > 1 && project.panelFrames) drawFrame(k, (p / (r.sketchEnd * 0.35f)).coerceIn(0f, 1f))
        }

        // Board → screen, with the transition from the previous board
        val boardStart = scenes[first].startMs
        val tr = ((tMs - boardStart) / 450f).coerceIn(0f, 1f)
        if (hasPrev && tr < 1f) {
            val e = tr * tr * (3 - 2 * tr)
            when (project.boardTransition) {
                BoardTransition.SLIDE -> {
                    canvas.drawBitmap(prevBoard, -e * outW, 0f, null)
                    canvas.drawBitmap(board, (1 - e) * outW, 0f, null)
                }
                else -> {
                    canvas.drawBitmap(prevBoard, 0f, 0f, null)
                    bmpPaint.alpha = (255 * e).toInt()
                    canvas.drawBitmap(board, 0f, 0f, bmpPaint)
                    bmpPaint.alpha = 255
                }
            }
        } else {
            canvas.drawBitmap(board, 0f, 0f, null)
        }

        if (project.showCaptions) {
            val text = Timing.cueAt(project.cues, tMs)?.text ?: if (project.cues.isEmpty()) scenes[idx].text else null
            captions.draw(canvas, text)
        }
        return complete
    }

    private fun drawHint(k: Int, text: String) {
        val r = slotRects[k]
        boardCanvas.drawText(text, r.centerX(), r.centerY(), hint)
    }

    /** Sketched frame around a board spot, drawn progressively. */
    private fun drawFrame(k: Int, progress: Float) {
        if (progress <= 0f) return
        val pm = frameMeasures[k]
        frameSeg.reset()
        pm.getSegment(0f, pm.length * progress, frameSeg, true)
        boardCanvas.drawPath(frameSeg, framePaint)
    }
}

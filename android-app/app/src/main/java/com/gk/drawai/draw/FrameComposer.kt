package com.gk.drawai.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.model.Project
import com.gk.drawai.timing.Timing
import java.io.File
import java.util.concurrent.Executors

class SceneAsset(val bitmap: Bitmap?, val plan: DrawingPlan?)

/** Drawing plans ka cache (image file + modify time ke hisaab se). */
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

/** Preview ke liye: background mein agla scene pehle se load karta hai. */
class AsyncAssets(
    private val store: ProjectStore,
    private val project: Project,
    private val outW: Int,
    private val outH: Int,
) {
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = HashMap<Int, SceneAsset>()
    private val loading = HashSet<Int>()

    @Synchronized
    fun get(i: Int): SceneAsset? {
        val a = cache[i]
        request(i + 1)
        if (a == null) request(i)
        // Door wale scenes memory se hatao
        cache.keys.filter { it < i - 1 || it > i + 2 }.forEach { cache.remove(it) }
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

/** Kisi bhi time (ms) ka poora frame banata hai: scene drawing + caption. Preview aur export dono yahi use karte hain. */
class FrameComposer(private val project: Project, val outW: Int, val outH: Int) {
    private val renderer = SceneRenderer(outW, outH).apply {
        style = project.reveal
        sketchEnd = project.sketchPortion.coerceIn(0.2f, 0.8f)
        colorEnd = (sketchEnd + 0.38f).coerceAtMost(0.93f)
    }
    private val captions = CaptionPainter(outW, outH)
    private var currentIndex = -1
    private var currentAsset: SceneAsset? = null
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY; textSize = minOf(outW, outH) / 22f; textAlign = Paint.Align.CENTER
    }

    /** @return true agar frame poora bana (asset ready tha). */
    fun render(canvas: Canvas, tMs: Long, assets: (Int) -> SceneAsset?): Boolean {
        val scenes = project.scenes
        val idx = Timing.sceneIndexAt(scenes, tMs)
        if (idx < 0) {
            canvas.drawColor(renderer.paperColor)
            canvas.drawText("Create scenes first", outW / 2f, outH / 2f, hint)
            return true
        }
        val asset = assets(idx)
        if (asset == null) {
            canvas.drawColor(renderer.paperColor)
            canvas.drawText("Loading…", outW / 2f, outH / 2f, hint)
            return false
        }
        if (idx != currentIndex || asset !== currentAsset) {
            renderer.setScene(asset.bitmap, asset.plan)
            currentIndex = idx
            currentAsset = asset
        }
        val sc = scenes[idx]
        val p = ((tMs - sc.startMs).toFloat() / sc.durationMs).coerceIn(0f, 1f)
        renderer.render(canvas, p)
        if (asset.bitmap == null) {
            canvas.drawText("(No image for this scene yet)", outW / 2f, outH / 2f, hint)
        }
        if (project.showCaptions) {
            val text = Timing.cueAt(project.cues, tMs)?.text ?: if (project.cues.isEmpty()) sc.text else null
            captions.draw(canvas, text)
        }
        return true
    }
}

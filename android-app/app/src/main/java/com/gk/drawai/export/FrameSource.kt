package com.gk.drawai.export

import android.graphics.Bitmap
import android.graphics.Canvas
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.draw.SceneAsset
import com.gk.drawai.model.Project
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Makes the video frames on several CPU cores at once, in the right order.
 *
 * Every frame only depends on its time, so [workers] composers take turns:
 * worker k draws frames k, k+n, k+2n… Each one keeps two frames ready, so the encoder never waits
 * while the next frame is being drawn. Scene images (cut-out + line tracing) are prepared ahead
 * on their own threads and shared by all workers (they only read them).
 *
 * Pixels are exactly what one composer would draw: same code, same times.
 */
class FrameSource(
    private val store: ProjectStore,
    private val project: Project,
    private val w: Int,
    private val h: Int,
    private val fps: Int,
    val totalFrames: Int,
    val workers: Int = defaultWorkers(w, h),
    private val makeComposer: () -> FrameComposer,
) : AutoCloseable {

    companion object {
        /** How many composers draw at once: by CPU cores and memory (a 1080p composer needs ~70 MB). */
        fun defaultWorkers(w: Int, h: Int): Int {
            val cores = Runtime.getRuntime().availableProcessors()
            val memMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
            val big = w.toLong() * h >= 1920L * 1080
            val byCores = when {
                cores >= 8 -> 3
                cores >= 4 -> 2
                else -> 1
            }
            val byMem = when {
                memMb >= (if (big) 384 else 256) -> 3
                memMb >= (if (big) 256 else 160) -> 2
                else -> 1
            }
            return min(byCores, byMem)
        }

        private fun threads(name: String, priority: Int) = ThreadFactory { r ->
            Thread(r, name).apply { isDaemon = true; this.priority = priority }
        }
    }

    private class Ready(val index: Int, val argb: IntArray)

    private val composers = List(workers) { makeComposer() }
    private val drawPool: ExecutorService = Executors.newFixedThreadPool(workers, threads("frame-draw", Thread.NORM_PRIORITY))
    private val assetPool: ExecutorService = Executors.newFixedThreadPool(2, threads("frame-assets", Thread.NORM_PRIORITY - 1))
    private val assets = ConcurrentHashMap<Int, Future<SceneAsset>>()
    private val readyQ = List(workers) { ArrayBlockingQueue<Ready>(2) }
    private val freeQ = List(workers) { ArrayBlockingQueue<IntArray>(3).apply { repeat(3) { add(IntArray(w * h)) } } }
    @Volatile private var error: Throwable? = null
    @Volatile private var stopped = false
    private val jobs = ArrayList<Future<*>>()

    /** Scene images: prepared ahead, shared; old boards are let go. */
    private fun asset(i: Int): SceneAsset {
        val loader = composers[0]
        for (k in i..min(loader.sceneCount - 1, i + 6)) {
            assets.computeIfAbsent(k) { idx -> assetPool.submit<SceneAsset> { runCatching { loader.loadAsset(store, idx) }.getOrDefault(SceneAsset(null, null)) } }
        }
        // keep this board and the one before it (another worker may still be finishing it)
        val first = loader.boardFirstScene(i)
        val keepFrom = if (first > 0) loader.boardFirstScene(first - 1) else 0
        assets.keys.filter { it < keepFrom }.forEach { assets.remove(it) }
        val f = assets[i] ?: assetPool.submit<SceneAsset> { loader.loadAsset(store, i) }.also { assets[i] = it }
        return f.get()
    }

    fun start(): FrameSource {
        for (k in 0 until workers) jobs.add(drawPool.submit {
            val comp = composers[k]
            val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            val local = HashMap<Int, SceneAsset>()
            try {
                var n = k
                while (n < totalFrames && !stopped) {
                    val t = n * 1000L / fps
                    comp.render(canvas, t) { i -> local.getOrPut(i) { asset(i) } }
                    // forget images of boards this worker has left
                    if (local.size > 12) {
                        val keep = comp.boardFirstScene(local.keys.max())
                        local.keys.filter { it < keep }.forEach { local.remove(it) }
                    }
                    val buf = take(freeQ[k]) ?: break
                    frame.getPixels(buf, 0, w, 0, 0, w, h)
                    while (!stopped && !readyQ[k].offer(Ready(n, buf), 50, TimeUnit.MILLISECONDS)) { /* encoder is busy */ }
                    n += workers
                }
            } catch (e: Throwable) {
                if (!stopped) error = e
            } finally {
                frame.recycle()
            }
        })
        return this
    }

    private fun <T> take(q: ArrayBlockingQueue<T>): T? {
        while (!stopped) {
            q.poll(50, TimeUnit.MILLISECONDS)?.let { return it }
            error?.let { throw it }
        }
        return null
    }

    /**
     * The pixels of frame [n] (frames must be asked for in order 0, 1, 2…).
     * Give the array back with [release] once it is encoded.
     */
    fun frame(n: Int, cancelled: () -> Boolean): IntArray {
        val q = readyQ[n % workers]
        while (true) {
            if (cancelled()) throw CancellationException("Export cancelled")
            error?.let { throw it }
            val r = q.poll(50, TimeUnit.MILLISECONDS) ?: continue
            check(r.index == n) { "Frame order mixed up: wanted $n, got ${r.index}" }
            return r.argb
        }
    }

    fun release(n: Int, argb: IntArray) {
        freeQ[n % workers].offer(argb)
    }

    override fun close() {
        stopped = true
        drawPool.shutdown()
        runCatching { drawPool.awaitTermination(3, TimeUnit.SECONDS) }
        drawPool.shutdownNow()
        assetPool.shutdownNow()
        assets.clear()
    }

    /** Cores left for the colour conversion (at least 2 bands, so it overlaps a little). */
    fun convertBands(): Int = max(2, Runtime.getRuntime().availableProcessors() - workers)
}

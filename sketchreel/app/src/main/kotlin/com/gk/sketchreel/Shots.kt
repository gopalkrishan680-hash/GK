package com.gk.sketchreel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.opengl.GLES11Ext
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.gk.sketchreel.core.PaperWhite
import com.gk.sketchreel.core.RevealTiming
import com.gk.sketchreel.core.SceneKind
import com.gk.sketchreel.core.SketchMaps
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

data class ShotSpec(val file: File, val kind: SceneKind, val startMs: Int, val endMs: Int) {
    val seconds get() = (endMs - startMs) / 1000.0
    val isVideo get() = isVideoFile(file.name)
}

fun isVideoFile(name: String) = name.endsWith(".vid")

fun shotsOf(p: Project, dir: File): List<ShotSpec> = p.scenes.flatMapIndexed { i, s ->
    val a = p.cuts[i]; val b = p.cuts[i + 1]
    s.media.mapIndexed { k, m -> ShotSpec(File(dir, m), s.kind, a + (b - a) * k / s.media.size, a + (b - a) * (k + 1) / s.media.size) }
}

/** The slow part of a shot, done on a worker thread while the previous shot is being encoded. */
class PreparedShot(val bitmap: Bitmap?, val maps: SketchMaps?) {
    companion object {
        fun load(s: ShotSpec, w: Int, h: Int): PreparedShot {
            if (s.isVideo) return PreparedShot(null, null)
            val sketch = s.kind == SceneKind.SKETCH
            val src = ImageDecoder.decodeBitmap(ImageDecoder.createSource(s.file)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val k = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
                if (k < 1f) d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
            }
            val cover = max(w.toFloat() / src.width, h.toFloat() / src.height)
            val contain = min(w.toFloat() / src.width, h.toFloat() / src.height)
            // Drawings must not lose people at the edges: crop only when little is lost.
            val scale = if (!sketch || cover / contain < 1.15f) cover else contain
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            if (sketch) {
                val px = IntArray(src.width * src.height)
                val flat = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(src, 0f, 0f, null) }
                flat.getPixels(px, 0, flat.width, 0, 0, flat.width, flat.height)
                PaperWhite.apply(px, flat.width, flat.height)
                flat.setPixels(px, 0, flat.width, 0, 0, flat.width, flat.height)
                place(flat, out, scale); flat.recycle()
            } else place(src, out, scale)
            src.recycle()
            if (!sketch) return PreparedShot(out, null)
            val px = IntArray(w * h)
            out.getPixels(px, 0, w, 0, 0, w, h)
            return PreparedShot(out, SketchMaps.build(px, w, h))
        }

        private fun place(src: Bitmap, out: Bitmap, k: Float) {
            val sw = src.width * k; val sh = src.height * k
            val x = (out.width - sw) / 2; val y = (out.height - sh) / 2
            Canvas(out).apply { drawColor(Color.WHITE); drawBitmap(src, null, RectF(x, y, x + sw, y + sh), Paint(Paint.FILTER_BITMAP_FLAG)) }
        }
    }
}

interface GlShot { fun draw(p: Painter, t: Double, alpha: Float, multiply: Boolean); fun release() }

class SketchShot(private val s: ShotSpec, prep: PreparedShot) : GlShot {
    private val color = Painter.texture(prep.bitmap!!)
    private val line = Painter.lineTexture(prep.maps!!)
    private val map = Painter.mapTexture(prep.maps!!)
    init { prep.bitmap!!.recycle() }
    override fun draw(p: Painter, t: Double, alpha: Float, multiply: Boolean) =
        p.sketch(color, line, map, RevealTiming.at(t, s.seconds), alpha, multiply)
    override fun release() = Painter.delete(color, line, map)
}

class PhotoShot(private val s: ShotSpec, prep: PreparedShot) : GlShot {
    private val tex = Painter.texture(prep.bitmap!!)
    init { prep.bitmap!!.recycle() }
    override fun draw(p: Painter, t: Double, alpha: Float, multiply: Boolean) = p.photo(tex, (1.0 + 0.08 * t / s.seconds).toFloat(), alpha)
    override fun release() = Painter.delete(tex)
}

/** Plays a video clip; a clip shorter than its scene is slowed (at most to half speed), then held. */
class ClipShot(s: ShotSpec, outW: Int, outH: Int) : GlShot {
    private val thread = HandlerThread("clip").apply { start() }
    private val ready = Semaphore(0)
    private val tex = Painter.texture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
    private val frames: SurfaceTexture = SurfaceTexture(tex).apply { setOnFrameAvailableListener({ ready.release() }, Handler(thread.looper)) }
    private val surface = Surface(frames)
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private val matrix = FloatArray(16)
    private val speed: Double
    private val sx: Float
    private val sy: Float
    private var firstPts = -1L
    private var shownUs = -1L
    private var fed = false
    private var ended = false

    init {
        extractor.setDataSource(s.file.path)
        val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        extractor.selectTrack(track)
        val f = extractor.getTrackFormat(track)
        val turned = f.containsKey(MediaFormat.KEY_ROTATION) && f.getInteger(MediaFormat.KEY_ROTATION) % 180 != 0
        val w = f.getInteger(if (turned) MediaFormat.KEY_HEIGHT else MediaFormat.KEY_WIDTH).toFloat()
        val h = f.getInteger(if (turned) MediaFormat.KEY_WIDTH else MediaFormat.KEY_HEIGHT).toFloat()
        val aspect = (w / h) / (outW.toFloat() / outH)
        sx = if (aspect > 1) 1 / aspect else 1f
        sy = if (aspect > 1) 1f else aspect
        val length = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1e6 else s.seconds
        speed = (length / s.seconds).coerceIn(0.5, 1.0)
        codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(f, surface, null, 0)
        codec.start()
    }

    override fun draw(p: Painter, t: Double, alpha: Float, multiply: Boolean) {
        val wanted = (t * speed * 1e6).toLong()
        while (!ended && (shownUs < 0 || shownUs < wanted - 16_000)) advance()
        p.clip(tex, matrix, sx, sy, alpha)
    }

    private fun advance() {
        if (!fed) {
            val i = codec.dequeueInputBuffer(2000)
            if (i >= 0) {
                val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                else { codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance() }
            }
        }
        val o = codec.dequeueOutputBuffer(info, 2000)
        if (o < 0) return
        val show = info.size > 0
        codec.releaseOutputBuffer(o, show)
        if (show) {
            check(ready.tryAcquire(20, TimeUnit.SECONDS)) { "Video clip padhne mein dikkat" }
            frames.updateTexImage(); frames.getTransformMatrix(matrix)
            if (firstPts < 0) firstPts = info.presentationTimeUs
            shownUs = info.presentationTimeUs - firstPts
        }
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) ended = true
    }

    override fun release() {
        runCatching { codec.stop() }; codec.release(); extractor.release(); surface.release(); frames.release(); thread.quitSafely(); Painter.delete(tex)
    }
}

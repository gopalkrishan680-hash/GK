package com.gk.studio3d.depth

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Makes a depth map (white = near, black = far) for a photo, fully on the phone.
 * Uses Depth Anything V2 Small (Apache-2.0), downloaded once (~27 MB) on first use.
 * If the model can't be downloaded, falls back to a simple "bottom is near" guess.
 */
class DepthEstimator(context: Context) {
    private val modelFile = File(context.filesDir, "models/depth_anything_v2_small_q8.onnx")
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null

    val modelReady: Boolean get() = modelFile.exists() && modelFile.length() > 20_000_000

    /** Downloads the model if needed. Returns true when the AI model is available. */
    @Synchronized
    fun ensureModel(onProgress: (Float) -> Unit = {}): Boolean {
        if (modelReady) return true
        return runCatching {
            modelFile.parentFile?.mkdirs()
            val part = File(modelFile.path + ".part")
            val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.connect()
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: MODEL_SIZE
            conn.inputStream.use { input ->
                FileOutputStream(part).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            check(part.length() > 20_000_000) { "Download incomplete" }
            part.renameTo(modelFile)
            modelReady
        }.getOrDefault(false)
    }

    @Synchronized
    private fun session(): OrtSession {
        session?.let { return it }
        val e = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(max(1, Runtime.getRuntime().availableProcessors() - 1).coerceAtMost(4))
        }
        return e.createSession(modelFile.absolutePath, opts).also { env = e; session = it }
    }

    /** Returns a grayscale depth bitmap. [usedAi] tells whether the AI model or the fallback was used. */
    fun estimate(image: Bitmap): Pair<Bitmap, Boolean> {
        if (!modelReady) return heuristic(image) to false
        return runCatching { runModel(image) to true }.getOrElse { heuristic(image) to false }
    }

    @Synchronized
    private fun runModel(image: Bitmap): Bitmap {
        // Long side 518, both sides multiples of 14 (what the model expects).
        val scale = 518f / max(image.width, image.height)
        val w = ((image.width * scale / 14f).roundToInt().coerceAtLeast(1)) * 14
        val h = ((image.height * scale / 14f).roundToInt().coerceAtLeast(1)) * 14
        val small = Bitmap.createScaledBitmap(image, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== image) small.recycle()

        val plane = w * h
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val c = px[i]
            data[i] = ((Color.red(c) / 255f) - 0.485f) / 0.229f
            data[plane + i] = ((Color.green(c) / 255f) - 0.456f) / 0.224f
            data[2 * plane + i] = ((Color.blue(c) / 255f) - 0.406f) / 0.225f
        }
        val s = session()
        val e = env!!
        OnnxTensor.createTensor(e, FloatBuffer.wrap(data), longArrayOf(1, 3, h.toLong(), w.toLong())).use { input ->
            s.run(mapOf(s.inputNames.first() to input)).use { result ->
                val out = (result.get(0) as OnnxTensor)
                val shape = out.info.shape // [1, h, w]
                val oh = shape[shape.size - 2].toInt()
                val ow = shape[shape.size - 1].toInt()
                val fb = out.floatBuffer
                val depth = FloatArray(ow * oh)
                fb.get(depth)
                return toBitmap(smooth(depth, ow, oh), ow, oh)
            }
        }
    }

    /** Fallback: lower part of the photo is nearer, plus a soft bump in the centre. */
    private fun heuristic(image: Bitmap): Bitmap {
        val w = 256
        val h = (256f * image.height / image.width).roundToInt().coerceAtLeast(16)
        val d = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val fy = y.toFloat() / (h - 1)
            val dx = x.toFloat() / (w - 1) - 0.5f
            val dy = fy - 0.55f
            val bump = max(0f, 1f - (dx * dx + dy * dy) * 4f)
            d[y * w + x] = 0.6f * fy + 0.4f * bump
        }
        return toBitmap(d, w, h)
    }

    /** Two box-blur passes: removes jagged depth edges that cause tearing. */
    private fun smooth(src: FloatArray, w: Int, h: Int): FloatArray {
        var a = src
        repeat(2) {
            val b = FloatArray(a.size)
            val r = 1
            for (y in 0 until h) for (x in 0 until w) {
                var sum = 0f; var n = 0
                for (yy in (y - r).coerceAtLeast(0)..(y + r).coerceAtMost(h - 1))
                    for (xx in (x - r).coerceAtLeast(0)..(x + r).coerceAtMost(w - 1)) { sum += a[yy * w + xx]; n++ }
                b[y * w + x] = sum / n
            }
            a = b
        }
        return a
    }

    private fun toBitmap(d: FloatArray, w: Int, h: Int): Bitmap {
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (v in d) { if (v < lo) lo = v; if (v > hi) hi = v }
        val range = (hi - lo).takeIf { it > 1e-6f } ?: 1f
        val px = IntArray(w * h) { i ->
            val g = (((d[i] - lo) / range) * 255f).roundToInt().coerceIn(0, 255)
            Color.rgb(g, g, g)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    companion object {
        const val MODEL_URL = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/main/onnx/model_quantized.onnx"
        const val MODEL_SIZE = 27_258_801L

        fun load(file: File): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
    }
}

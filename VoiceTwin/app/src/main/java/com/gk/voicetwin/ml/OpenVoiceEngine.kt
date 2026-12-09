package com.gk.voicetwin.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.gk.voicetwin.dsp.Vad
import com.gk.voicetwin.dsp.OvSpectrogram
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Offline voice conversion with OpenVoice V2 (MIT license) running in ONNX Runtime on the phone.
 * Works at 22.05 kHz. Nothing leaves the device.
 */
class OpenVoiceEngine(
    /** Returns a local file path for a model file name, or null if it is not available. */
    private val modelPath: (String) -> String?,
) {
    companion object {
        const val SR = 22050
        private const val N_FFT = 1024
        private const val HOP = 256
        private const val BINS = N_FFT / 2 + 1
        private const val REF = "ov_ref_enc.onnx"
        private const val CONV = "ov_converter.onnx"
        const val CHUNK_SEC = 20.0

        fun modelsBundled(context: Context): Boolean =
            context.assets.list("models")?.toSet()?.containsAll(listOf(REF, CONV)) == true

        /** Engine that uses the model bundled in the APK (copied once to app storage). */
        fun forAndroid(context: Context) = OpenVoiceEngine { name ->
            if (!modelsBundled(context)) return@OpenVoiceEngine null
            val f = File(File(context.filesDir, "models").apply { mkdirs() }, name)
            val size = context.assets.openFd("models/$name").use { it.length }
            if (!f.exists() || f.length() != size) {
                val tmp = File(f.path + ".tmp")
                context.assets.open("models/$name").use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
                tmp.renameTo(f)
            }
            f.absolutePath
        }
    }

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var ref: OrtSession? = null
    private var conv: OrtSession? = null

    @Synchronized
    fun load() {
        if (ref != null && conv != null) return
        val refPath = modelPath(REF); val convPath = modelPath(CONV)
        check(refPath != null && convPath != null) { "AI model files are missing from this build." }
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        ref = env.createSession(refPath, opts)
        conv = env.createSession(convPath, opts)
    }

    /** Linear magnitude spectrogram identical to OpenVoice's spectrogram_torch. Returns frame-major [T][513]. */
    private fun spectrogram(x: FloatArray): Pair<FloatArray, Int> = OvSpectrogram.compute(x)

    private fun transposeToBinMajor(s: FloatArray, t: Int): FloatArray {
        val o = FloatArray(s.size)
        for (f in 0 until t) for (k in 0 until BINS) o[k * t + f] = s[f * BINS + k]
        return o
    }

    /** Speaker embedding ("voice fingerprint", 256 numbers) from speech at 22.05 kHz. */
    fun embedding(x: FloatArray, progress: (Float) -> Unit = {}): FloatArray {
        load()
        val speech = Vad.speechOnly(x, SR)
        val num = maxOf(1, (speech.size / (10.0 * SR)).roundToInt())
        val seg = speech.size / num
        val acc = FloatArray(256)
        for (i in 0 until num) {
            val part = speech.copyOfRange(i * seg, minOf(speech.size, (i + 1) * seg))
            if (part.size < HOP * 4) continue
            val (spec, t) = spectrogram(part)
            OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), longArrayOf(1, t.toLong(), BINS.toLong())).use { inp ->
                ref!!.run(mapOf("spec" to inp)).use { r ->
                    val g = (r[0] as OnnxTensor).floatBuffer
                    for (j in 0 until 256) acc[j] += g.get(j) / num
                }
            }
            progress((i + 1f) / num)
        }
        return acc
    }

    /** Converts speech [x] (22.05 kHz) from voice [gSrc] to voice [gTgt]. Timing is preserved. */
    fun convert(x: FloatArray, gSrc: FloatArray, gTgt: FloatArray, tau: Float, progress: (Float) -> Unit = {}): FloatArray {
        load()
        val cuts = listOf(0) + Vad.splitPoints(x, SR, CHUNK_SEC) + listOf(x.size)
        val out = FloatArray(x.size)
        val fade = SR / 200  // 5 ms
        for (c in 0 until cuts.size - 1) {
            val s = cuts[c]; val e = cuts[c + 1]
            val len = e - s
            if (len < HOP * 2) continue
            val padded = FloatArray(((len + HOP - 1) / HOP) * HOP)
            x.copyInto(padded, 0, s, e)
            val y = convertChunk(padded, gSrc, gTgt, tau)
            val n = minOf(len, y.size)
            for (i in 0 until n) {
                var g = 1f
                if (c > 0 && i < fade) g = i.toFloat() / fade
                if (c < cuts.size - 2 && i > n - fade) g = minOf(g, (n - i).toFloat() / fade)
                out[s + i] = y[i] * g
            }
            progress((c + 1f) / (cuts.size - 1))
        }
        return out
    }

    private fun convertChunk(x: FloatArray, gSrc: FloatArray, gTgt: FloatArray, tau: Float): FloatArray {
        val (specF, t) = spectrogram(x)
        val spec = transposeToBinMajor(specF, t)
        val inputs = mapOf(
            "spec" to OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), longArrayOf(1, BINS.toLong(), t.toLong())),
            "g_src" to OnnxTensor.createTensor(env, FloatBuffer.wrap(gSrc), longArrayOf(1, 256, 1)),
            "g_tgt" to OnnxTensor.createTensor(env, FloatBuffer.wrap(gTgt), longArrayOf(1, 256, 1)),
            "tau" to OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(tau)), longArrayOf(1)),
        )
        try {
            conv!!.run(inputs).use { r ->
                val fb = (r[0] as OnnxTensor).floatBuffer
                val y = FloatArray(fb.remaining()); fb.get(y)
                return y
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }

    /** Similarity (0..100%) between two voice fingerprints. */
    fun similarity(a: FloatArray, b: FloatArray): Int {
        var d = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return (100 * (d / (sqrt(na * nb) + 1e-9))).roundToInt().coerceIn(0, 100)
    }
}

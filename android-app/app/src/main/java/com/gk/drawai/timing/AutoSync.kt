package com.gk.drawai.timing

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** Voiceover ki loudness har 10ms par (dB). */
class Envelope(val frameMs: Int, val db: FloatArray) {
    val durationMs get() = db.size.toLong() * frameMs

    fun save(f: File) = DataOutputStream(f.outputStream().buffered()).use { o ->
        o.writeInt(frameMs); o.writeInt(db.size); db.forEach { o.writeFloat(it) }
    }

    companion object {
        fun load(f: File): Envelope? = runCatching {
            DataInputStream(f.inputStream().buffered()).use { i ->
                val ms = i.readInt(); val n = i.readInt()
                Envelope(ms, FloatArray(n) { i.readFloat() })
            }
        }.getOrNull()
    }
}

/** Audio file → Envelope (pura offline, phone ke apne decoder se). */
object AudioAnalyzer {
    const val FRAME_MS = 10

    fun envelope(src: File, onProgress: (Float) -> Unit = {}): Envelope {
        val ex = MediaExtractor()
        ex.setDataSource(src.path)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IOException("No audio track found in the voiceover file")
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
        val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0)
        dec.start()

        var sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        var channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
        var isFloat = false
        val out = ArrayList<Float>()
        var acc = 0.0
        var accN = 0
        var frameLen = sampleRate * FRAME_MS / 1000
        val info = MediaCodec.BufferInfo()
        var inDone = false
        var outDone = false
        try {
            while (!outDone) {
                if (!inDone) {
                    val i = dec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (n < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else {
                            dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            if (durUs > 0) onProgress((ex.sampleTime.toFloat() / durUs).coerceIn(0f, 1f))
                            ex.advance()
                        }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = dec.outputFormat
                    sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    frameLen = sampleRate * FRAME_MS / 1000
                } else if (o >= 0) {
                    val b = dec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                    b.position(info.offset); b.limit(info.offset + info.size)
                    if (isFloat) {
                        val fb = b.asFloatBuffer()
                        while (fb.remaining() >= channels) {
                            var s = 0f
                            for (c in 0 until channels) s += fb.get()
                            s /= channels
                            acc += (s * s).toDouble(); accN++
                            if (accN >= frameLen) { out.add(toDb(acc / accN)); acc = 0.0; accN = 0 }
                        }
                    } else {
                        val sb = b.asShortBuffer()
                        while (sb.remaining() >= channels) {
                            var s = 0f
                            for (c in 0 until channels) s += sb.get() / 32768f
                            s /= channels
                            acc += (s * s).toDouble(); accN++
                            if (accN >= frameLen) { out.add(toDb(acc / accN)); acc = 0.0; accN = 0 }
                        }
                    }
                    dec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            runCatching { dec.stop() }; dec.release(); ex.release()
        }
        if (accN > 0) out.add(toDb(acc / accN))
        return Envelope(FRAME_MS, out.toFloatArray())
    }

    private fun toDb(meanSq: Double) = (10 * log10(meanSq + 1e-10)).toFloat()
}

/**
 * Offline auto-sync: voiceover ke pauses (chup wale hisse) dhoondh kar har sentence ko
 * uske sahi pause par jodta hai. Sentence jitna lamba, utna lamba bolna — is andaze aur
 * asli pauses ko mila kar Dynamic Programming se sabse sahi boundaries chunta hai.
 */
object OfflineAligner {

    class Pause(val startMs: Long, val endMs: Long) {
        val strength get() = min(endMs - startMs, 700L) / 700f
    }

    class Analysis(val speechStartMs: Long, val speechEndMs: Long, val pauses: List<Pause>)

    fun analyse(env: Envelope, minPauseMs: Int = 120): Analysis {
        val n = env.db.size
        if (n < 10) return Analysis(0, env.durationMs, emptyList())
        // halka smoothing
        val d = FloatArray(n) { i ->
            val a = env.db[max(0, i - 1)]; val b = env.db[i]; val c = env.db[min(n - 1, i + 1)]
            (a + 2 * b + c) / 4f
        }
        val sorted = d.sortedArray()
        val noise = sorted[(n * 0.08).toInt()]
        val loud = sorted[(n * 0.92).toInt().coerceAtMost(n - 1)]
        val thr = noise + max(6f, (loud - noise) * 0.32f)
        val silent = BooleanArray(n) { d[it] < thr }

        // Bolna kab shuru / khatam (kam se kam 60ms lagatar awaaz)
        val run = 6
        fun firstSpeech(): Int {
            var c = 0
            for (i in 0 until n) { if (!silent[i]) { c++; if (c >= run) return i - run + 1 } else c = 0 }
            return 0
        }
        fun lastSpeech(): Int {
            var c = 0
            for (i in n - 1 downTo 0) { if (!silent[i]) { c++; if (c >= run) return i + run - 1 } else c = 0 }
            return n - 1
        }
        val s0 = firstSpeech()
        val s1 = max(s0 + 1, lastSpeech())
        val minFrames = minPauseMs / env.frameMs
        val pauses = ArrayList<Pause>()
        var i = s0
        while (i <= s1) {
            if (silent[i]) {
                var j = i
                while (j <= s1 && silent[j]) j++
                if (j - i >= minFrames && j <= s1) pauses.add(Pause(i.toLong() * env.frameMs, j.toLong() * env.frameMs))
                i = j
            } else i++
        }
        return Analysis(s0.toLong() * env.frameMs, (s1 + 1).toLong() * env.frameMs, pauses)
    }

    /** Sentence bolne mein kitna "bhaari" hai (akshar + matra). */
    fun weight(s: String): Double {
        var w = 0.0
        for (ch in s) {
            val t = Character.getType(ch)
            when {
                Character.isLetterOrDigit(ch) -> w += 1.0
                t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt() -> w += 0.6
                ch == ',' || ch == ';' || ch == ':' || ch == '—' -> w += 2.0
            }
        }
        return w + 3.0
    }

    /** @return har sentence ka start time (ms). */
    fun align(env: Envelope, sentences: List<String>): List<Long> {
        val nS = sentences.size
        if (nS == 0) return emptyList()
        val a = analyse(env)
        val lead = 120L // drawing awaaz se thoda pehle shuru ho
        if (nS == 1) return listOf(max(0, a.speechStartMs - lead))

        val w = sentences.map { weight(it) }
        val rate = (a.speechEndMs - a.speechStartMs).toDouble() / w.sum()

        // Candidate boundaries: har pause ka end (jab agla bolna shuru hota hai)
        val candT = ArrayList<Long>()
        val candS = ArrayList<Float>()
        a.pauses.forEach { p -> candT.add(p.endMs); candS.add(p.strength) }
        // Pause kam hon to beech mein grid points bhi (bina reward ke)
        if (candT.size < (nS - 1) * 2) {
            var t = a.speechStartMs + 250
            while (t < a.speechEndMs - 250) {
                if (candT.none { kotlin.math.abs(it - t) < 200 }) { candT.add(t); candS.add(0f) }
                t += 250
            }
            val order = candT.indices.sortedBy { candT[it] }
            val t2 = order.map { candT[it] }; val s2 = order.map { candS[it] }
            candT.clear(); candT.addAll(t2); candS.clear(); candS.addAll(s2)
        }
        val k = candT.size
        if (k < nS - 1) return Timing.estimateCues(sentences, env.durationMs).map { it.startMs }

        val alpha = 2.0 // pause par boundary rakhne ka inaam
        val beta = 3.0  // sentence ki lambai andaze se kitni alag — uski saza
        fun cost(i: Int, s: Long, e: Long): Double {
            val d = max(e - s, 60L).toDouble()
            val exp = w[i] * rate
            val r = ln(d / exp)
            return beta * r * r
        }

        val inf = Double.MAX_VALUE / 4
        // dp[i][c]: boundary i (sentence i+1 ka start) candidate c par
        var prev = DoubleArray(k) { c ->
            if (candT[c] - a.speechStartMs < 150) inf else cost(0, a.speechStartMs, candT[c]) - alpha * candS[c]
        }
        val back = Array(nS - 1) { IntArray(k) { -1 } }
        for (i in 1 until nS - 1) {
            val cur = DoubleArray(k) { inf }
            val maxLen = (w[i] * rate * 4 + 3000).toLong()
            for (c in i until k) {
                var best = inf
                var bi = -1
                var c2 = c - 1
                while (c2 >= i - 1) {
                    val len = candT[c] - candT[c2]
                    if (len > maxLen) break
                    if (len >= 150 && prev[c2] < inf) {
                        val v = prev[c2] + cost(i, candT[c2], candT[c])
                        if (v < best) { best = v; bi = c2 }
                    }
                    c2--
                }
                if (bi >= 0) { cur[c] = best - alpha * candS[c]; back[i][c] = bi }
            }
            prev = cur
        }
        var bestC = -1
        var bestV = inf
        for (c in 0 until k) {
            if (prev[c] >= inf) continue
            val v = prev[c] + cost(nS - 1, candT[c], a.speechEndMs)
            if (v < bestV) { bestV = v; bestC = c }
        }
        if (bestC < 0) return Timing.estimateCues(sentences, env.durationMs).map { it.startMs }

        val bounds = LongArray(nS - 1)
        var c = bestC
        for (i in nS - 2 downTo 0) {
            bounds[i] = candT[c]
            if (i > 0) c = back[i][c]
        }
        return listOf(max(0, a.speechStartMs - lead)) + bounds.map { max(0, it - lead) }
    }
}

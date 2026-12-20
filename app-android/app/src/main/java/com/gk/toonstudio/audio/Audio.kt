package com.gk.toonstudio.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.gk.toonstudio.render.Timeline
import com.gk.toonstudio.render.VoiceClip
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Mono 16-bit PCM. */
class Pcm(val rate: Int, val data: ShortArray) {
    val duration get() = data.size.toFloat() / rate
}

object Wav {
    fun write(f: File, pcm: Pcm) {
        f.parentFile?.mkdirs()
        val bytes = ByteBuffer.allocate(44 + pcm.data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()); bytes.putInt(36 + pcm.data.size * 2); bytes.put("WAVE".toByteArray())
        bytes.put("fmt ".toByteArray()); bytes.putInt(16); bytes.putShort(1); bytes.putShort(1)
        bytes.putInt(pcm.rate); bytes.putInt(pcm.rate * 2); bytes.putShort(2); bytes.putShort(16)
        bytes.put("data".toByteArray()); bytes.putInt(pcm.data.size * 2)
        for (s in pcm.data) bytes.putShort(s)
        f.writeBytes(bytes.array())
    }

    /** Kisi bhi PCM WAV ko mono 16-bit mein padhta hai (stereo ho to mila deta hai). */
    fun read(f: File): Pcm {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        var rate = 24000; var ch = 1; var bits = 16
        b.position(12)
        while (b.remaining() >= 8) {
            val id = ByteArray(4).also { b.get(it) }.toString(Charsets.US_ASCII)
            val size = b.int
            if (id == "fmt ") {
                val start = b.position()
                b.short; ch = b.short.toInt(); rate = b.int; b.int; b.short; bits = b.short.toInt()
                b.position(start + size)
            } else if (id == "data") {
                val n = min(size, b.remaining()) / (bits / 8) / ch
                val out = ShortArray(n)
                for (i in 0 until n) {
                    var acc = 0
                    for (c in 0 until ch) acc += if (bits == 16) b.short.toInt() else ((b.get().toInt() and 0xFF) - 128) shl 8
                    out[i] = (acc / ch).toShort()
                }
                return Pcm(rate, out)
            } else {
                b.position(min(b.limit(), b.position() + size + (size and 1)))
            }
        }
        return Pcm(rate, ShortArray(0))
    }

    fun fromRawLE(bytes: ByteArray, rate: Int): Pcm {
        val sb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val arr = ShortArray(sb.remaining()); sb.get(arr)
        return Pcm(rate, arr)
    }

    fun resample(p: Pcm, rate: Int): Pcm {
        if (p.rate == rate || p.data.isEmpty()) return p
        val n = (p.data.size.toLong() * rate / p.rate).toInt()
        val out = ShortArray(n)
        val step = p.rate.toDouble() / rate
        for (i in 0 until n) {
            val x = i * step
            val i0 = x.toInt().coerceAtMost(p.data.size - 1)
            val i1 = min(p.data.size - 1, i0 + 1)
            val f = x - i0
            out[i] = (p.data[i0] * (1 - f) + p.data[i1] * f).toInt().toShort()
        }
        return Pcm(rate, out)
    }

    /** Shuru aur ant ki khamoshi kaat deta hai (thoda padding chhod kar). */
    fun trimSilence(p: Pcm, thresh: Int = 500, pad: Float = 0.06f): Pcm {
        val d = p.data
        if (d.isEmpty()) return p
        var a = 0; while (a < d.size && abs(d[a].toInt()) < thresh) a++
        var b = d.size - 1; while (b > a && abs(d[b].toInt()) < thresh) b--
        if (a >= b) return p
        val padN = (p.rate * pad).toInt()
        return Pcm(p.rate, d.copyOfRange(max(0, a - padN), min(d.size, b + padN)))
    }

    /** Munh hilane ke liye 60 Hz volume envelope (0..1). */
    fun envelope(p: Pcm, hz: Int = 60): FloatArray {
        val win = max(1, p.rate / hz)
        val n = p.data.size / win + 1
        val env = FloatArray(n)
        for (i in 0 until n) {
            var sum = 0.0
            val s = i * win; val e = min(p.data.size, s + win)
            for (k in s until e) { val v = p.data[k] / 32768.0; sum += v * v }
            val rms = if (e > s) sqrt(sum / (e - s)).toFloat() else 0f
            env[i] = rms
        }
        val ref = env.sortedArray().let { it[(it.size * 0.95f).toInt().coerceAtMost(it.size - 1)] }.coerceAtLeast(0.01f)
        var prev = 0f
        for (i in env.indices) {
            val v = (env[i] / ref).coerceIn(0f, 1f)
            // jaldi khule, dheere band ho
            prev = if (v > prev) prev + (v - prev) * 0.7f else prev + (v - prev) * 0.35f
            env[i] = if (prev < 0.08f) 0f else prev
        }
        return env
    }

    fun clip(f: File): VoiceClip? = runCatching {
        val p = read(f)
        if (p.data.isEmpty()) null else VoiceClip(p.duration, envelope(p))
    }.getOrNull()
}

/** Code se bane chhote sound effects: na koi file, na copyright ka jhanjhat. */
object Sfx {
    fun pop(rate: Int): ShortArray = synth(rate, 0.12f) { t, k -> sin(2 * PI * (380 + 900 * k) * t) * exp(-k * 5.0) * 0.5 }
    fun ding(rate: Int): ShortArray = synth(rate, 0.5f) { t, k ->
        (sin(2 * PI * 1320 * t) * 0.5 + sin(2 * PI * 1980 * t) * 0.25) * exp(-k * 6.0) * 0.45
    }
    fun whoosh(rate: Int): ShortArray {
        val r = java.util.Random(3)
        var lp = 0.0
        return synth(rate, 0.45f) { _, k ->
            val a = 0.05 + 0.5 * sin(PI * k)
            lp += (r.nextGaussian() - lp) * (0.05 + 0.25 * k)
            lp * a * 0.55
        }
    }

    private fun synth(rate: Int, dur: Float, f: (Double, Double) -> Double): ShortArray {
        val n = (rate * dur).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / rate
            (f(t, i.toDouble() / n).coerceIn(-1.0, 1.0) * 32767).toInt().toShort()
        }
    }
}

object MusicDecoder {
    /** Phone ki kisi bhi audio file (mp3/m4a/wav...) ko mono PCM mein badalta hai. */
    fun decode(path: String, rate: Int, maxSeconds: Float = 900f): Pcm? = runCatching {
        val ex = MediaExtractor(); ex.setDataSource(path)
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0); codec.start()
        var srcRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val out = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var inDone = false; var outDone = false
        val maxBytes = (maxSeconds * srcRate * ch * 2).toLong()
        while (!outDone) {
            if (!inDone) {
                val i = codec.dequeueInputBuffer(5000)
                if (i >= 0) {
                    val buf = codec.getInputBuffer(i)!!
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0 || out.size() > maxBytes) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 5000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                srcRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                ch = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (o >= 0) {
                val b = codec.getOutputBuffer(o)!!
                val arr = ByteArray(info.size); b.position(info.offset); b.get(arr)
                out.write(arr)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
            }
        }
        codec.stop(); codec.release(); ex.release()
        val raw = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val frames = raw.remaining() / ch
        val mono = ShortArray(frames) { i -> var a = 0; for (c in 0 until ch) a += raw.get(i * ch + c); (a / ch).toShort() }
        Wav.resample(Pcm(srcRate, mono), rate)
    }.getOrNull()
}

data class MixOptions(
    val sfx: Boolean = true,
    val musicPath: String? = null,
    val musicVolume: Float = 0.12f,
    val voiceVolume: Float = 1f,
)

/** Saari lines ki awaaz, effects aur music ko timeline ke hisaab se ek track mein milata hai. */
object Mixer {
    const val RATE = 44100

    fun mix(tl: Timeline, voiceFiles: Map<String, File>, opt: MixOptions): Pcm {
        val n = (tl.total * RATE).toInt() + RATE / 2
        val acc = IntArray(n)
        val voiceMask = BooleanArray(n / 441 + 1)
        fun add(at: Float, s: ShortArray, gain: Float) {
            val o = (at * RATE).toInt()
            for (i in s.indices) {
                val j = o + i; if (j < 0 || j >= n) continue
                acc[j] += (s[i] * gain).toInt()
            }
        }
        for (slot in tl.scenes) for (ls in slot.lines) {
            val f = voiceFiles[Timeline.lineKey(ls.scene, ls.index)] ?: continue
            val p = Wav.resample(Wav.read(f), RATE)
            add(ls.start, p.data, opt.voiceVolume)
            val a = (ls.start * RATE).toInt() / 441; val b = ((ls.start * RATE).toInt() + p.data.size) / 441
            for (k in a..min(b, voiceMask.size - 1)) voiceMask[k] = true
        }
        if (opt.sfx) {
            val whoosh = Sfx.whoosh(RATE); val pop = Sfx.pop(RATE); val ding = Sfx.ding(RATE)
            for (slot in tl.scenes) {
                if (slot.index > 0 || tl.titleEnd > 0) add(slot.start - 0.2f, whoosh, 0.5f)
                if (slot.bodyStart > slot.start) add(slot.start + 0.05f, ding, 0.6f)
                val sc = tl.plan.scenes[slot.index]
                for (os in sc.onScreen) slot.lines.getOrNull(os.atLine)?.let { add(it.start, pop, 0.45f) }
                sc.chart?.let { ch -> slot.lines.getOrNull(ch.atLine)?.let { add(it.start, pop, 0.45f) } }
            }
            if (tl.titleEnd > 0) add(0.2f, ding, 0.5f)
            if (tl.outroStart < tl.total) add(tl.outroStart - 0.2f, whoosh, 0.5f)
        }
        opt.musicPath?.let { path ->
            val m = MusicDecoder.decode(path, RATE) ?: return@let
            if (m.data.isEmpty()) return@let
            var duck = 1f
            for (j in 0 until n) {
                val target = if (voiceMask[j / 441]) 0.45f else 1f
                duck += (target - duck) * 0.0004f
                // shuru mein fade-in, ant mein fade-out
                val fade = min(1f, min(j / (RATE * 1.5f), (n - j) / (RATE * 2f)))
                acc[j] += (m.data[j % m.data.size] * opt.musicVolume * duck * fade).toInt()
            }
        }
        // soft limiter
        val out = ShortArray(n)
        for (i in 0 until n) {
            val x = acc[i] / 32768f
            val y = if (abs(x) < 0.8f) x else Math.signum(x) * (0.8f + 0.2f * kotlin.math.tanh((abs(x) - 0.8f) / 0.2f))
            out[i] = (y * 32767).toInt().toShort()
        }
        return Pcm(RATE, out)
    }
}

/** Bada PCM WAV seedha file mein (preview playback ke liye). */
fun writeWavStreaming(f: File, pcm: Pcm) {
    RandomAccessFile(f, "rw").use { raf ->
        raf.setLength(0)
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray()); hdr.putInt(36 + pcm.data.size * 2); hdr.put("WAVE".toByteArray())
        hdr.put("fmt ".toByteArray()); hdr.putInt(16); hdr.putShort(1); hdr.putShort(1)
        hdr.putInt(pcm.rate); hdr.putInt(pcm.rate * 2); hdr.putShort(2); hdr.putShort(16)
        hdr.put("data".toByteArray()); hdr.putInt(pcm.data.size * 2)
        raf.write(hdr.array())
        val chunk = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i < pcm.data.size) {
            chunk.clear()
            while (chunk.remaining() >= 2 && i < pcm.data.size) chunk.putShort(pcm.data[i++])
            raf.write(chunk.array(), 0, chunk.position())
        }
    }
}

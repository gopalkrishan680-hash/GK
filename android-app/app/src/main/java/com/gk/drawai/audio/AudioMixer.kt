package com.gk.drawai.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/** Stereo float PCM at [SR] Hz, read in blocks. */
interface PcmSource {
    /** Fills [dst] with up to [frames] stereo frames (interleaved). @return frames written, 0 at the end. */
    fun read(dst: FloatArray, frames: Int): Int
    fun close() {}
}

/** PCM already in memory (tests, small clips). */
class ArraySource(private val data: FloatArray) : PcmSource {
    private var pos = 0
    override fun read(dst: FloatArray, frames: Int): Int {
        val n = min(frames, (data.size - pos) / 2)
        System.arraycopy(data, pos, dst, 0, n * 2)
        pos += n * 2
        return n
    }
}

/** Any audio file (mp3, m4a, wav…) decoded by the phone and converted to stereo 44.1 kHz. */
class DecodedSource(file: File) : PcmSource {
    private val ex = MediaExtractor()
    private val dec: MediaCodec
    private var rate = 44100
    private var ch = 2
    private var isFloat = false
    private var inDone = false
    private var outDone = false
    private val info = MediaCodec.BufferInfo()
    // decoded frames waiting (stereo, source rate)
    private var buf = FloatArray(0)
    private var bufFrames = 0
    private var bufPos = 0.0 // fractional read position (resampling)

    init {
        ex.setDataSource(file.path)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IOException("No audio in ${file.name}")
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0)
        dec.start()
    }

    /** Decodes more into [buf]. @return false at the end of the file. */
    private fun pull(): Boolean {
        while (!outDone) {
            if (!inDone) {
                val i = dec.dequeueInputBuffer(5_000)
                if (i >= 0) {
                    val n = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                    if (n < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else { dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = dec.dequeueOutputBuffer(info, 5_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val of = dec.outputFormat
                rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (o >= 0) {
                val b = dec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                b.position(info.offset); b.limit(info.offset + info.size)
                val frames = info.size / ((if (isFloat) 4 else 2) * ch)
                // keep what was not read yet
                val keepFrom = bufPos.toInt().coerceAtMost(bufFrames)
                val keep = bufFrames - keepFrom
                val nb = FloatArray((keep + frames) * 2 + 2)
                System.arraycopy(buf, keepFrom * 2, nb, 0, keep * 2)
                bufPos -= keepFrom
                var w = keep * 2
                if (isFloat) {
                    val fb = b.asFloatBuffer()
                    for (k in 0 until frames) {
                        val l = fb.get(); val r = if (ch > 1) fb.get() else l
                        for (c in 2 until ch) fb.get()
                        nb[w++] = l; nb[w++] = r
                    }
                } else {
                    val sb = b.asShortBuffer()
                    for (k in 0 until frames) {
                        val l = sb.get() / 32768f; val r = if (ch > 1) sb.get() / 32768f else l
                        for (c in 2 until ch) sb.get()
                        nb[w++] = l; nb[w++] = r
                    }
                }
                buf = nb; bufFrames = keep + frames
                dec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                if (frames > 0) return true
            }
        }
        return false
    }

    override fun read(dst: FloatArray, frames: Int): Int {
        val step = rate.toDouble() / SR
        var n = 0
        while (n < frames) {
            if (bufPos + 1 >= bufFrames) { if (!pull()) break; continue }
            val i = bufPos.toInt()
            val f = (bufPos - i).toFloat()
            dst[n * 2] = buf[i * 2] + (buf[i * 2 + 2] - buf[i * 2]) * f
            dst[n * 2 + 1] = buf[i * 2 + 1] + (buf[i * 2 + 3] - buf[i * 2 + 1]) * f
            n++
            bufPos += step
        }
        return n
    }

    override fun close() {
        runCatching { dec.stop() }; dec.release(); ex.release()
    }
}

/** Plays a source again and again (your own music), with a short fade at each restart. */
class LoopingSource(private val open: () -> PcmSource) : PcmSource {
    private var cur: PcmSource = open()
    private var sinceStart = 0
    override fun read(dst: FloatArray, frames: Int): Int {
        var n = cur.read(dst, frames)
        if (n < frames) {
            cur.close(); cur = open(); sinceStart = 0
            val rest = FloatArray((frames - n) * 2)
            val m = cur.read(rest, frames - n)
            if (m == 0) { java.util.Arrays.fill(dst, n * 2, frames * 2, 0f); return frames } // empty file
            System.arraycopy(rest, 0, dst, n * 2, m * 2)
            n += m
        }
        // fade in over 50 ms after a restart
        val fade = SR / 20
        for (k in 0 until n) if (sinceStart + k < fade) { val g = (sinceStart + k).toFloat() / fade; dst[k * 2] *= g; dst[k * 2 + 1] *= g }
        sinceStart += n
        return n
    }
    override fun close() = cur.close()
}

class SynthSource(private val synth: MusicSynth) : PcmSource {
    private var pos = 0
    override fun read(dst: FloatArray, frames: Int): Int {
        val loop = synth.loop
        for (k in 0 until frames) {
            dst[k * 2] = loop[pos * 2]; dst[k * 2 + 1] = loop[pos * 2 + 1]
            pos = (pos + 1) % synth.loopFrames
        }
        return frames
    }
}

/**
 * Mixes the voiceover, the background music and the sound effects into one 16-bit stereo WAV.
 * The music "ducks" (gets quieter) under the voice and comes back up in the pauses, with a short look-ahead
 * so it is already down when a sentence starts.
 */
object AudioMixer {

    class Settings(
        val musicVolume: Float,
        val duck: Boolean,
        val sfxVolume: Float,
        val whooshVolume: Float,
    )

    /**
     * @param voiced for every 10 ms of the voiceover: is someone speaking? (null = no voiceover or unknown)
     */
    fun mix(
        out: File, totalMs: Long, voice: PcmSource?, music: PcmSource?, voiced: BooleanArray?,
        events: List<SoundEvent>, s: Settings, onProgress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false },
    ) {
        val total = (totalMs * SR / 1000).toInt()
        val gainCurve = if (music != null) musicGain(total, voiced, s, voice != null) else null
        val fadeIn = (1.2 * SR).toInt()
        val fadeOut = (2.5 * SR).toInt()
        fun gainAt(i: Int): Float {
            val c = gainCurve!!
            val f = i / 441
            val a = c[min(f, c.size - 1)]
            val b = c[min(f + 1, c.size - 1)]
            var v = a + (b - a) * ((i % 441) / 441f)
            if (i < fadeIn) v *= i / fadeIn.toFloat()
            if (total - i < fadeOut) v *= (total - i) / fadeOut.toFloat()
            return v
        }
        val evs = events.filter { it.atMs < totalMs }.sortedBy { it.atMs }
        val block = 4096
        val vb = FloatArray(block * 2)
        val mb = FloatArray(block * 2)
        val mix = FloatArray(block * 2)
        val bytes = ByteArray(block * 4)
        RandomAccessFile(out, "rw").use { it.setLength(0) }
        BufferedOutputStream(out.outputStream(), 1 shl 16).use { o ->
            o.write(wavHeader(total))
            var pos = 0
            var voiceEnded = voice == null
            while (pos < total) {
                if (cancelled()) throw java.util.concurrent.CancellationException("Cancelled")
                val n = min(block, total - pos)
                java.util.Arrays.fill(mix, 0, n * 2, 0f)
                if (!voiceEnded) {
                    val got = voice!!.read(vb, n)
                    for (k in 0 until got * 2) mix[k] = vb[k]
                    if (got < n) voiceEnded = true
                }
                if (music != null) {
                    val got = music.read(mb, n)
                    for (k in 0 until got) {
                        val g = gainAt(pos + k)
                        mix[k * 2] += mb[k * 2] * g; mix[k * 2 + 1] += mb[k * 2 + 1] * g
                    }
                }
                addEffects(mix, pos, n, evs, s, voiced)
                // fade the very end, soft-limit, write
                for (k in 0 until n) {
                    val left = total - (pos + k)
                    val fade = if (left < SR * 3 / 10) left / (SR * 0.3f) else 1f
                    for (c in 0..1) {
                        val v = limit(mix[k * 2 + c] * fade)
                        val q = (v * 32767f).toInt().coerceIn(-32768, 32767)
                        bytes[k * 4 + c * 2] = (q and 0xFF).toByte()
                        bytes[k * 4 + c * 2 + 1] = ((q shr 8) and 0xFF).toByte()
                    }
                }
                o.write(bytes, 0, n * 4)
                pos += n
                onProgress(pos / total.toFloat())
            }
        }
    }

    private fun limit(x: Float): Float {
        val a = abs(x)
        if (a <= 0.9f) return x
        val y = 0.9f + 0.099f * tanh(((a - 0.9f) / 0.1f).toDouble()).toFloat()
        return if (x < 0) -y else y
    }

    /** Music level for every 10 ms: down under the voice, up in the pauses. */
    fun musicGain(total: Int, voiced: BooleanArray?, s: Settings, hasVoice: Boolean): FloatArray {
        val base = 0.32f * (s.musicVolume * 2f).coerceIn(0f, 2f)
        val under = base * 0.26f // about -12 dB under the voice
        val frames = (total + 440) / 441 // 10 ms frames
        val target = FloatArray(frames) { f ->
            when {
                !hasVoice -> base * 0.8f
                !s.duck -> base * 0.42f
                voiced == null -> under * 1.3f
                else -> {
                    // speaking now, in the next 250 ms, or in the last 250 ms → down
                    var talk = false
                    for (j in max(0, f - 25)..min(voiced.size - 1, f + 25)) if (voiced[j]) { talk = true; break }
                    if (talk) under else base
                }
            }
        }
        // smooth: fast down (80 ms), slow up (600 ms)
        val sm = FloatArray(frames)
        var g = target.firstOrNull() ?: 0f
        for (f in 0 until frames) {
            val t = target[f]
            g += (t - g) * (if (t < g) 0.12f else 0.016f)
            sm[f] = g
        }
        return sm
    }

    private fun addEffects(mix: FloatArray, pos: Int, n: Int, evs: List<SoundEvent>, s: Settings, voiced: BooleanArray?) {
        if (evs.isEmpty()) return
        val endMs = (pos + n) * 1000L / SR
        for (e in evs) {
            if (e.atMs > endMs) break
            val start = (e.atMs * SR / 1000).toInt()
            val kindGain = when (e.kind) {
                SfxBank.Kind.POP -> 0.30f * s.sfxVolume
                SfxBank.Kind.DING -> 0.20f * s.sfxVolume
                SfxBank.Kind.SCRIBBLE -> 0.10f * s.sfxVolume
                SfxBank.Kind.IMPACT -> 0.45f * s.sfxVolume
                // whooshes have their own (low) volume
                SfxBank.Kind.WHOOSH -> 0.22f * s.whooshVolume
            } * e.gain
            if (kindGain <= 0f) continue
            val src = SfxBank.of(e.kind)
            val len = if (e.kind == SfxBank.Kind.SCRIBBLE) (e.durMs * SR / 1000).toInt() else src.size
            if (start + len < pos) continue
            val gl = kindGain * (1 - max(0f, e.pan)); val gr = kindGain * (1 + min(0f, e.pan))
            val fade = SR / 25 // 40 ms in/out for scribbles
            // effects step back a little while the narrator speaks
            for (k in max(0, start - pos) until min(n, start + len - pos)) {
                val j = pos + k - start
                var v = if (e.kind == SfxBank.Kind.SCRIBBLE) {
                    val f = min(1f, min(j, len - j) / fade.toFloat())
                    src[(j + (e.atMs % 4000).toInt() * 11) % src.size] * f
                } else src[j]
                if (voiced != null) { val fi = (pos + k) / 441; if (fi < voiced.size && voiced[fi]) v *= 0.75f }
                mix[k * 2] += v * gl; mix[k * 2 + 1] += v * gr
            }
        }
    }

    private fun wavHeader(frames: Int): ByteArray {
        val data = frames * 4
        val b = java.nio.ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(SR).putInt(SR * 4).putShort(4).putShort(16)
        b.put("data".toByteArray()).putInt(data)
        return b.array()
    }

    /** Voice / no voice for every 10 ms frame of an envelope (same rule as the word timer). */
    fun voicedFrames(env: com.gk.drawai.timing.Envelope): BooleanArray {
        if (env.db.size < 10) return BooleanArray(env.db.size)
        val sorted = env.db.sortedArray()
        val floor = sorted[(sorted.size * 0.1f).toInt()]
        val loud = sorted[(sorted.size * 0.9f).toInt()]
        val thr = floor + 0.35f * (loud - floor)
        val step = env.frameMs / 10f
        return BooleanArray((env.db.size * step).toInt()) { f -> env.db[min(env.db.size - 1, (f / step).toInt())] > thr }
    }
}

package com.gk.sketchreel

import android.media.*
import com.gk.sketchreel.core.RevealTiming
import com.gk.sketchreel.core.SceneKind
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Pictures + voiceover in, finished MP4 out. Runs on the calling thread. */
class VideoRenderer(
    private val project: Project, private val dir: File, private val output: File, private val draft: Boolean,
    private val progress: (Float) -> Unit, private val cancelled: () -> Boolean,
) {
    private class Packet(val data: ByteArray, val ptsUs: Long, val flags: Int)

    fun render() {
        val voice = requireNotNull(project.voice) { "Voiceover nahi hai" }
        val shots = shotsOf(project, dir)
        require(project.scenes.isNotEmpty() && project.scenes.all { it.media.isNotEmpty() }) { "Kuch scenes ki image baaki hai" }

        val (audioFormat, audio) = encodeAudio(File(dir, voice.pcm), voice)
        val (w, h) = size()
        val format = videoFormat(w, h)
        val codec = MediaCodec.createByCodecName(requireNotNull(MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)) { "Is phone mein H.264 encoder nahi mila" })
        val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val worker = Executors.newSingleThreadExecutor()
        var egl: EncoderSurface? = null
        var muxing = false
        val live = HashMap<Int, GlShot>()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            egl = EncoderSurface(codec.createInputSurface())
            codec.start()
            val painter = Painter()
            val pending = HashMap<Int, Future<PreparedShot>>()
            fun prepare(i: Int) { if (i in shots.indices && i !in pending) pending[i] = worker.submit<PreparedShot> { PreparedShot.load(shots[i], w, h) } }
            fun shot(i: Int): GlShot = live.getOrPut(i) {
                prepare(i)
                val ready = pending.remove(i)!!.get()
                val s = shots[i]
                when { s.isVideo -> ClipShot(s, w, h); s.kind == SceneKind.SKETCH -> SketchShot(s, ready); else -> PhotoShot(s, ready) }
            }

            var videoTrack = -1; var audioTrack = -1; var nextAudio = 0
            val info = MediaCodec.BufferInfo()
            fun writeAudio(untilUs: Long) {
                while (nextAudio < audio.size && audio[nextAudio].ptsUs <= untilUs) {
                    val a = audio[nextAudio++]
                    muxer.writeSampleData(audioTrack, ByteBuffer.wrap(a.data), MediaCodec.BufferInfo().apply { set(0, a.data.size, a.ptsUs, a.flags) })
                }
            }
            fun drain(end: Boolean) {
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (end) continue else return }
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        videoTrack = muxer.addTrack(codec.outputFormat); audioTrack = muxer.addTrack(audioFormat)
                        muxer.start(); muxing = true
                    } else if (o >= 0) {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            writeAudio(info.presentationTimeUs)
                            muxer.writeSampleData(videoTrack, codec.getOutputBuffer(o)!!, info)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }

            val frames = (project.cuts.last().toLong() * FPS / 1000).toInt().coerceAtLeast(1)
            var i = 0
            for (f in 0 until frames) {
                if (cancelled()) throw CancellationException()
                val ms = f * 1000.0 / FPS
                while (i < shots.lastIndex && ms >= shots[i].endMs) i++
                prepare(i); prepare(i + 1)
                live.keys.filter { it < i - 1 }.forEach { live.remove(it)!!.release() }
                val s = shots[i]
                val t = (ms - s.startMs) / 1000.0
                val current = shot(i)
                painter.clear(w, h)
                if (s.kind == SceneKind.SKETCH && !s.isVideo) {
                    val fading = i > 0 && t < RevealTiming.FADE
                    if (fading) {
                        val before = shots[i - 1]
                        shot(i - 1).draw(painter, before.seconds + t, (1 - t / RevealTiming.FADE).toFloat(), false)
                    }
                    current.draw(painter, t, 1f, fading)
                } else current.draw(painter, t, 1f, false)
                egl.swap(f * 1_000_000_000L / FPS)
                drain(false)
                if (f % 10 == 0) progress(f.toFloat() / frames)
            }
            codec.signalEndOfInputStream()
            drain(true)
            writeAudio(Long.MAX_VALUE)
            muxer.stop(); muxing = false
            progress(1f)
        } catch (e: Throwable) {
            if (muxing) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            output.delete()
            throw e
        } finally {
            worker.shutdownNow()
            live.values.forEach { runCatching { it.release() } }
            runCatching { egl?.release() }
            runCatching { codec.stop() }
            codec.release()
            runCatching { muxer.release() }
        }
    }

    private fun size(): Pair<Int, Int> {
        val options = if (draft) listOf(576 to 1024) else listOf(1080 to 1920, 720 to 1280)
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val all = options.map { (a, b) -> if (project.vertical) a to b else b to a }
        return all.firstOrNull { (w, h) -> list.findEncoderForFormat(videoFormat(w, h)) != null } ?: all.last()
    }

    private fun videoFormat(w: Int, h: Int) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, w * h * 5)
        setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }

    private fun encodeAudio(pcm: File, v: Voice): Pair<MediaFormat, List<Packet>> {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, v.rate, v.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, if (v.rate < 32000) 64_000 else 96_000 * v.channels)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val out = ArrayList<Packet>()
        val frameBytes = v.channels * 2
        try {
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            var format: MediaFormat? = null
            var sent = 0L; var fed = false
            val info = MediaCodec.BufferInfo()
            RandomAccessFile(pcm, "r").use { file ->
                while (true) {
                    if (cancelled()) throw CancellationException()
                    if (!fed) {
                        val i = codec.dequeueInputBuffer(5000)
                        if (i >= 0) {
                            val b = codec.getInputBuffer(i)!!
                            val chunk = ByteArray(minOf(b.capacity(), 16384) / frameBytes * frameBytes)
                            val n = file.read(chunk)
                            val pts = sent / frameBytes * 1_000_000 / v.rate
                            if (n <= 0) { codec.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                            else { b.clear(); b.put(chunk, 0, n); codec.queueInputBuffer(i, 0, n, pts, 0); sent += n }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 5000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
                    else if (o >= 0) {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val d = ByteArray(info.size)
                            codec.getOutputBuffer(o)!!.apply { position(info.offset); get(d) }
                            out += Packet(d, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
            return format!! to out
        } finally { runCatching { codec.stop() }; codec.release() }
    }

    companion object { const val FPS = 30 }
}

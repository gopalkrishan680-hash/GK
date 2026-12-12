package com.gk.drawai.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.model.Project
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException
import kotlin.math.ceil
import kotlin.math.min

/**
 * Project ko MP4 video mein badalta hai: har frame FrameComposer se banta hai,
 * H.264 mein encode hota hai, aur voiceover AAC mein saath jodta hai.
 */
class VideoExporter(
    private val store: ProjectStore,
    private val project: Project,
    private val cacheDir: File,
) {
    fun export(out: File, onProgress: (Float, String) -> Unit, cancelled: () -> Boolean) {
        val (w, h) = project.aspect.videoSize(project.hd1080)
        val fps = project.fps
        val durationMs = project.videoDurationMs
        val totalFrames = ceil(durationMs * fps / 1000.0).toInt()

        // 1) Audio → AAC
        var audioTmp: File? = null
        // voiceover + music + sound effects (or just the voiceover)
        val mixed = if (com.gk.drawai.audio.SoundTrack.wanted(project)) {
            onProgress(0f, "Mixing music & sound effects…")
            com.gk.drawai.audio.SoundTrack.build(store, project, { onProgress(it * 0.05f, "Mixing music & sound effects…") }, cancelled)
        } else null
        val audioSrc = mixed ?: project.audioFile?.let { store.file(project, it) }?.takeIf { it.exists() }
        if (audioSrc != null) {
            onProgress(0f, "Preparing voiceover…")
            audioTmp = File(cacheDir, "export_audio.m4a").apply { delete() }
            AudioTranscoder.toAac(audioSrc, audioTmp, { onProgress(0.05f + it * 0.05f, "Preparing audio…") }, cancelled)
        }

        // 2) Video encoder
        fun videoFormat() = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, (w * h * 6).coerceAtMost(16_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        // Ask for variable bitrate (sharper lines); some encoders refuse it, then use their default
        val configured = runCatching {
            encoder.configure(videoFormat().apply {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }.isSuccess
        if (!configured) {
            encoder.reset()
            encoder.configure(videoFormat(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        encoder.start()

        out.delete()
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1
        var audioTrack = -1
        var audioEx: MediaExtractor? = null
        var muxerStarted = false

        val composer = FrameComposer(project, w, h, store.envelope(project), store.outroLogo(project))
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        val argb = IntArray(w * h)
        val info = MediaCodec.BufferInfo()
        // Images of the current board (each loaded once, at board-spot size)
        val cache = HashMap<Int, com.gk.drawai.draw.SceneAsset>()

        var frameNo = 0
        var inputDone = false
        var outputDone = false
        try {
            while (!outputDone) {
                if (cancelled()) throw CancellationException("Export cancelled")
                if (!inputDone) {
                    val idx = encoder.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val pts = frameNo * 1_000_000L / fps
                        if (frameNo >= totalFrames) {
                            encoder.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val t = frameNo * 1000L / fps
                            composer.render(canvas, t) { i ->
                                cache.getOrPut(i) {
                                    val first = composer.boardFirstScene(i)
                                    cache.keys.filter { it < first }.forEach { cache.remove(it) }
                                    composer.loadAsset(store, i)
                                }
                            }
                            frame.getPixels(argb, 0, w, 0, 0, w, h)
                            val cap = encoder.getInputBuffer(idx)?.capacity() ?: (w * h * 3 / 2)
                            val img = encoder.getInputImage(idx) ?: throw IOException("Encoder gave no input image")
                            fillYuv(img, argb, w, h)
                            encoder.queueInputBuffer(idx, 0, min(cap, w * h * 3 / 2), pts, 0)
                            frameNo++
                            if (frameNo % 5 == 0) onProgress(0.08f + 0.92f * frameNo / totalFrames, "Rendering video… ${frameNo}/$totalFrames frames")
                        }
                    }
                }
                // Encoder output nikalo
                while (true) {
                    val o = encoder.dequeueOutputBuffer(info, if (inputDone) 10_000 else 0)
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        videoTrack = muxer.addTrack(encoder.outputFormat)
                        if (audioTmp != null) {
                            val ex = MediaExtractor()
                            ex.setDataSource(audioTmp.path)
                            ex.selectTrack(0)
                            audioTrack = muxer.addTrack(ex.getTrackFormat(0))
                            audioEx = ex
                        }
                        muxer.start()
                        muxerStarted = true
                        continue
                    }
                    if (o < 0) continue
                    val buf = encoder.getOutputBuffer(o)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && muxerStarted) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(videoTrack, buf, info)
                    }
                    encoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { outputDone = true; break }
                }
            }

            // 3) Audio samples copy karo
            val ex = audioEx
            if (ex != null && audioTrack >= 0) {
                val buf = ByteBuffer.allocate(1 shl 20)
                val limitUs = durationMs * 1000
                val ai = MediaCodec.BufferInfo()
                while (true) {
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0) break
                    val t = ex.sampleTime
                    if (t > limitUs) break
                    ai.set(0, n, t, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(audioTrack, buf, ai)
                    ex.advance()
                }
            }
            onProgress(1f, "Done!")
        } finally {
            runCatching { encoder.stop() }
            encoder.release()
            audioEx?.release()
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            frame.recycle()
            audioTmp?.delete()
        }
    }

    /** ARGB → YUV420 (BT.601), kisi bhi plane layout (I420/NV12/NV21) ke liye. */
    private fun fillYuv(img: Image, argb: IntArray, w: Int, h: Int) {
        val planes = img.planes
        val yP = planes[0]
        val yBuf = yP.buffer
        val yRow = yP.rowStride
        val yPix = yP.pixelStride
        val row = ByteArray(w)
        for (j in 0 until h) {
            val base = j * w
            for (i in 0 until w) {
                val c = argb[base + i]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                row[i] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
            }
            if (yPix == 1) {
                yBuf.position(j * yRow)
                yBuf.put(row, 0, w)
            } else {
                for (i in 0 until w) yBuf.put(j * yRow + i * yPix, row[i])
            }
        }
        val uP = planes[1]; val vP = planes[2]
        val uBuf = uP.buffer; val vBuf = vP.buffer
        val uRow = uP.rowStride; val uPix = uP.pixelStride
        val vRow = vP.rowStride; val vPix = vP.pixelStride
        for (j in 0 until h / 2) {
            for (i in 0 until w / 2) {
                // 2x2 ka average
                val i0 = (2 * j) * w + 2 * i
                var r = 0; var g = 0; var b = 0
                for (k in intArrayOf(i0, i0 + 1, i0 + w, i0 + w + 1)) {
                    val c = argb[k]
                    r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255
                }
                r = r shr 2; g = g shr 2; b = b shr 2
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                uBuf.put(j * uRow + i * uPix, u.toByte())
                vBuf.put(j * vRow + i * vPix, v.toByte())
            }
        }
    }
}

object AudioTranscoder {
    /** Koi bhi audio (mp3/wav/m4a/…) → AAC .m4a */
    fun toAac(src: File, dst: File, onProgress: (Float) -> Unit, cancelled: () -> Boolean) {
        val ex = MediaExtractor()
        ex.setDataSource(src.path)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IOException("No audio track found in the voiceover file")
        ex.selectTrack(track)
        val inFmt = ex.getTrackFormat(track)
        val durUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) else 0L

        val dec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(inFmt, null, null, 0)
        dec.start()
        var enc: MediaCodec? = null
        val mux = MediaMuxer(dst.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxTrack = -1
        var muxStarted = false
        var sampleRate = 44100
        var channels = 2
        val pending = ArrayDeque<ByteArray>()
        var pendingOffset = 0
        var extractorDone = false
        var decoderDone = false
        var encInputDone = false
        var encDone = false
        var framesFed = 0L
        val info = MediaCodec.BufferInfo()

        fun createEncoder(fmt: MediaFormat) {
            sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val ef = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, if (channels > 1) 192_000 else 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(ef, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        }

        try {
            while (!encDone) {
                if (cancelled()) throw CancellationException("Export cancelled")
                if (!extractorDone) {
                    val i = dec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val b = dec.getInputBuffer(i)!!
                        val n = ex.readSampleData(b, 0)
                        if (n < 0) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            if (durUs > 0) onProgress((ex.sampleTime.toFloat() / durUs).coerceIn(0f, 1f))
                            ex.advance()
                        }
                    }
                }
                if (!decoderDone) {
                    val o = dec.dequeueOutputBuffer(info, 5_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (enc == null) createEncoder(dec.outputFormat)
                    } else if (o >= 0) {
                        if (enc == null) createEncoder(dec.outputFormat)
                        if (info.size > 0) {
                            val b = dec.getOutputBuffer(o)!!
                            b.position(info.offset); b.limit(info.offset + info.size)
                            val arr = ByteArray(info.size); b.get(arr)
                            pending.addLast(arr)
                        }
                        dec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decoderDone = true
                    }
                }
                val e = enc
                if (e == null) {
                    if (decoderDone) throw IOException("Could not decode the voiceover")
                    continue
                }
                if (!encInputDone) {
                    val bpf = 2 * channels
                    while (true) {
                        if (pending.isEmpty()) {
                            if (decoderDone) {
                                val i = e.dequeueInputBuffer(5_000)
                                if (i >= 0) {
                                    e.queueInputBuffer(i, 0, 0, framesFed * 1_000_000L / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    encInputDone = true
                                }
                            }
                            break
                        }
                        val i = e.dequeueInputBuffer(0)
                        if (i < 0) break
                        val buf = e.getInputBuffer(i)!!
                        buf.clear()
                        val cap = (buf.remaining() / bpf) * bpf
                        var written = 0
                        while (pending.isNotEmpty() && written < cap) {
                            val head = pending.first()
                            val n = min(cap - written, head.size - pendingOffset)
                            buf.put(head, pendingOffset, n)
                            pendingOffset += n; written += n
                            if (pendingOffset >= head.size) { pending.removeFirst(); pendingOffset = 0 }
                        }
                        e.queueInputBuffer(i, 0, written, framesFed * 1_000_000L / sampleRate, 0)
                        framesFed += written / bpf
                    }
                }
                while (true) {
                    val o = e.dequeueOutputBuffer(info, 0)
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        muxTrack = mux.addTrack(e.outputFormat); mux.start(); muxStarted = true
                        continue
                    }
                    if (o < 0) continue
                    val b = e.getOutputBuffer(o)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && muxStarted) {
                        b.position(info.offset); b.limit(info.offset + info.size)
                        mux.writeSampleData(muxTrack, b, info)
                    }
                    e.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { encDone = true; break }
                }
            }
        } finally {
            runCatching { dec.stop() }; dec.release()
            enc?.let { runCatching { it.stop() }; it.release() }
            ex.release()
            if (muxStarted) runCatching { mux.stop() }
            runCatching { mux.release() }
        }
    }
}

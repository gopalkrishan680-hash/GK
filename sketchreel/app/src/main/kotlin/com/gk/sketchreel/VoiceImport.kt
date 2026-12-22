package com.gk.sketchreel

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.gk.sketchreel.core.VoiceSync
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

object VoiceImport {
    /** Decodes any audio Android can play into 16-bit PCM and finds its pauses. */
    fun decode(source: File, pcm: File): Voice {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(source.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            } ?: error("Is file mein audio nahi mila")
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(input, null, null, 0)
            codec.start()

            var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var inCh = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var frames = 0L
            var sum = 0.0; var inWindow = 0
            val rms = ArrayList<Float>()
            val info = MediaCodec.BufferInfo()
            var fed = false
            pcm.outputStream().buffered(1 shl 16).use { out ->
                while (true) {
                    if (!fed) {
                        val i = codec.dequeueInputBuffer(5000)
                        if (i >= 0) {
                            val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                            if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                            else { codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance() }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 5000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); inCh = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    } else if (o >= 0) {
                        val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val sampleBytes = when (encoding) {
                            AudioFormat.ENCODING_PCM_FLOAT, 22 /* 32 bit */ -> 4
                            21 /* 24 bit packed */ -> 3
                            AudioFormat.ENCODING_PCM_8BIT -> 1
                            else -> 2
                        }
                        val outCh = minOf(2, inCh)
                        val n = buf.remaining() / (sampleBytes * inCh)
                        val bytes = ByteBuffer.allocate(n * outCh * 2).order(ByteOrder.LITTLE_ENDIAN)
                        val window = rate * VoiceSync.WINDOW_MS / 1000
                        repeat(n) {
                            var mono = 0.0
                            for (c in 0 until inCh) {
                                val v = when (encoding) {
                                    AudioFormat.ENCODING_PCM_FLOAT -> (buf.float * 32767f).toInt()
                                    22 -> buf.int shr 16
                                    21 -> { val lo = buf.get().toInt() and 255; val mid = buf.get().toInt() and 255; (((buf.get().toInt() shl 16) or (mid shl 8) or lo) shr 8) }
                                    AudioFormat.ENCODING_PCM_8BIT -> ((buf.get().toInt() and 255) - 128) shl 8
                                    else -> buf.short.toInt()
                                }.coerceIn(-32768, 32767)
                                if (c < outCh) { bytes.putShort(v.toShort()); mono += v }
                            }
                            mono /= outCh
                            sum += mono * mono
                            if (++inWindow == window) { rms += sqrt(sum / window).toFloat(); sum = 0.0; inWindow = 0 }
                        }
                        frames += n
                        out.write(bytes.array())
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
            val ms = (frames * 1000 / rate).toInt()
            check(ms > 0) { "Audio khaali hai" }
            return Voice(source.name, pcm.name, rate, minOf(2, inCh), ms, VoiceSync.pauses(rms.toFloatArray()))
        } finally {
            runCatching { codec?.stop() }; codec?.release(); extractor.release()
        }
    }
}

package com.gk.voicetwin.audio

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavIO {
    /** Writes 16-bit mono PCM WAV with an optional LIST/INFO comment (ICMT) and software tag. */
    fun write(file: File, a: AudioData, comment: String? = null) {
        file.parentFile?.mkdirs()
        val info = buildInfo(comment)
        val dataBytes = a.samples.size * 2
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray()); hdr.putInt(36 + dataBytes + info.size); hdr.put("WAVE".toByteArray())
        hdr.put("fmt ".toByteArray()); hdr.putInt(16); hdr.putShort(1); hdr.putShort(1)
        hdr.putInt(a.sampleRate); hdr.putInt(a.sampleRate * 2); hdr.putShort(2); hdr.putShort(16)
        BufferedOutputStream(FileOutputStream(file), 1 shl 16).use { os ->
            os.write(hdr.array(), 0, 36)
            os.write(info)
            val dh = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            dh.put("data".toByteArray()); dh.putInt(dataBytes)
            os.write(dh.array())
            val buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            for (v in a.samples) {
                if (buf.remaining() < 2) { os.write(buf.array(), 0, buf.position()); buf.clear() }
                buf.putShort((v.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            }
            os.write(buf.array(), 0, buf.position())
        }
    }

    private fun buildInfo(comment: String?): ByteArray {
        if (comment == null) return ByteArray(0)
        fun sub(id: String, text: String): ByteArray {
            var b = (text + "\u0000").toByteArray(Charsets.UTF_8)
            if (b.size % 2 == 1) b += 0
            return ByteBuffer.allocate(8 + b.size).order(ByteOrder.LITTLE_ENDIAN)
                .put(id.toByteArray()).putInt(b.size).put(b).array()
        }
        val body = "INFO".toByteArray() + sub("ICMT", comment) + sub("ISFT", "VoiceTwin (offline AI voice)")
        return ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("LIST".toByteArray()).putInt(body.size).put(body).array()
    }

    /** Reads PCM16 / float32 WAV files; returns null for formats it does not handle. */
    fun read(file: File): AudioData? = try {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(12); raf.readFully(head)
            if (String(head, 0, 4) != "RIFF" || String(head, 8, 4) != "WAVE") return null
            var fmt = 0; var ch = 1; var sr = 0; var bits = 16
            while (raf.filePointer + 8 <= raf.length()) {
                val ck = ByteArray(8); raf.readFully(ck)
                val bb = ByteBuffer.wrap(ck).order(ByteOrder.LITTLE_ENDIAN)
                val id = String(ck, 0, 4); bb.position(4); val size = bb.int.toLong() and 0xffffffffL
                if (id == "fmt ") {
                    val f = ByteArray(size.toInt()); raf.readFully(f)
                    val fb = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN)
                    fmt = fb.short.toInt(); ch = fb.short.toInt(); sr = fb.int; fb.int; fb.short; bits = fb.short.toInt()
                    if (fmt == 0xFFFE.toShort().toInt() || fmt == -2) fmt = if (bits == 32) 3 else 1
                } else if (id == "data") {
                    val n = minOf(size, raf.length() - raf.filePointer).toInt()
                    val d = ByteArray(n); raf.readFully(d)
                    val db = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
                    return when {
                        fmt == 1 && bits == 16 -> {
                            val frames = n / (2 * ch)
                            AudioData(FloatArray(frames) { var s = 0f; repeat(ch) { s += db.short / 32768f }; s / ch }, sr)
                        }
                        fmt == 3 && bits == 32 -> {
                            val frames = n / (4 * ch)
                            AudioData(FloatArray(frames) { var s = 0f; repeat(ch) { s += db.float }; s / ch }, sr)
                        }
                        else -> null
                    }
                } else {
                    raf.seek(raf.filePointer + size + (size and 1))
                }
            }
            null
        }
    } catch (e: Exception) { null }
}

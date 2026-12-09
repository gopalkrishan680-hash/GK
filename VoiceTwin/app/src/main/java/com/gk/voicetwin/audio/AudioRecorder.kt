package com.gk.voicetwin.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Simple 44.1 kHz mono recorder with a live input-level meter. */
class AudioRecorder {
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level
    private val _seconds = MutableStateFlow(0.0)
    val seconds: StateFlow<Double> = _seconds
    @Volatile private var running = false

    val isRecording get() = running

    /** Blocks (on IO) until [stop] is called; returns the recording. */
    @SuppressLint("MissingPermission")
    suspend fun record(sampleRate: Int = 44100): AudioData = withContext(Dispatchers.IO) {
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,  // unprocessed, no auto-gain on most phones
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192) * 2,
        )
        val out = FloatBuilder(sampleRate * 60)
        val buf = ShortArray(2048)
        running = true
        rec.startRecording()
        try {
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                var peak = 0
                for (i in 0 until n) { out.add(buf[i] / 32768f); peak = maxOf(peak, abs(buf[i].toInt())) }
                _level.value = peak / 32768f
                _seconds.value = out.size.toDouble() / sampleRate
            }
        } finally {
            rec.stop(); rec.release(); running = false; _level.value = 0f
        }
        AudioData(out.toArray(), sampleRate)
    }

    fun stop() { running = false }
}

package com.gk.voicetwin.audio

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** One global player so only one clip plays at a time. */
object Player {
    var playingPath by mutableStateOf<String?>(null)
        private set
    private var mp: MediaPlayer? = null

    fun toggle(file: File) {
        if (playingPath == file.absolutePath) { stop(); return }
        stop()
        if (!file.exists()) return
        mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { this@Player.stop() }
            prepare(); start()
        }
        playingPath = file.absolutePath
    }

    fun positionFraction(): Float {
        val p = mp ?: return 0f
        return try { if (p.duration > 0) p.currentPosition.toFloat() / p.duration else 0f } catch (e: Exception) { 0f }
    }

    fun stop() {
        mp?.runCatching { stop(); release() }
        mp = null
        playingPath = null
    }
}

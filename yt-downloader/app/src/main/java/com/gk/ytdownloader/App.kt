package com.gk.ytdownloader

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

class App : Application() {

    /** Unpacks python + yt-dlp + ffmpeg once in the background; awaited before every download. */
    lateinit var engineReady: kotlinx.coroutines.Deferred<Result<Unit>>
        private set

    override fun onCreate() {
        super.onCreate()
        engineReady = CoroutineScope(SupervisorJob() + Dispatchers.IO).async {
            runCatching {
                YoutubeDL.getInstance().init(this@App)
                FFmpeg.getInstance().init(this@App)
            }.onFailure { Log.e("App", "Engine init failed", it) }
        }
    }
}

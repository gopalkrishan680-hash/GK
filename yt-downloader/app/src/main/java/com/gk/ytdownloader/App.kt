package com.gk.ytdownloader

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

class App : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Unpacks python + yt-dlp + ffmpeg once in the background; awaited before every lookup/download. */
    lateinit var engineReady: Deferred<Result<Unit>>
        private set

    /**
     * The yt-dlp bundled in the app ages quickly and YouTube then answers with HTTP 403,
     * so it is updated on start (at most once a day). Downloads wait for this.
     */
    lateinit var autoUpdate: Deferred<Unit>
        private set

    override fun onCreate() {
        super.onCreate()
        engineReady = scope.async {
            runCatching {
                YoutubeDL.getInstance().init(this@App)
                FFmpeg.getInstance().init(this@App)
            }.onFailure { Log.e("App", "Engine init failed", it) }
        }
        autoUpdate = scope.async {
            if (engineReady.await().isFailure) return@async
            if (!Updater.isDue(this@App)) return@async
            runCatching { Updater.update(this@App, Updater.channel(this@App)) }
                .onFailure { Log.w("App", "yt-dlp auto-update failed", it) }
        }
    }
}

package com.gk.ytdownloader

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

sealed interface InfoState {
    data object None : InfoState
    data object Loading : InfoState
    data class Ready(
        val title: String,
        val durationSec: Int,
        val sizes: Map<Quality, SizeEstimate>,
    ) : InfoState
    data class Failed(val message: String) : InfoState
}

sealed interface UiState {
    data object Idle : UiState
    data class Working(val message: String, val percent: Int?) : UiState
    data class Done(val message: String) : UiState
    data class Error(val message: String) : UiState
}

class DownloadViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableLiveData<UiState>(UiState.Idle)
    val state: LiveData<UiState> = _state

    private val _info = MutableLiveData<InfoState>(InfoState.None)
    val info: LiveData<InfoState> = _info
    private var infoJob: Job? = null
    private var infoUrl: String? = null

    /** Looks up the video (title, length, size of each quality) as soon as a link is entered. */
    fun fetchInfo(url: String?) {
        if (url == infoUrl) return
        infoUrl = url
        infoJob?.cancel()
        if (url == null) {
            _info.value = InfoState.None
            return
        }
        _info.value = InfoState.Loading
        infoJob = viewModelScope.launch {
            val result = runCatching {
                getApplication<App>().engineReady.await().getOrThrow()
                withContext(Dispatchers.IO) {
                    val req = YoutubeDLRequest(url).apply { addOption("--no-playlist") }
                    YoutubeDL.getInstance().getInfo(req)
                }
            }
            if (url != infoUrl) return@launch // a newer link was entered meanwhile
            _info.value = result.fold(
                onSuccess = { info ->
                    InfoState.Ready(
                        title = info.title ?: info.fulltitle ?: "Video",
                        durationSec = info.duration,
                        sizes = SizeEstimator.fromInfo(info),
                    )
                },
                onFailure = { InfoState.Failed(it.message?.lineSequence()?.firstOrNull { l -> l.contains("ERROR") } ?: "Video ki jaankari nahi mili") }
            )
        }
    }

    private var job: Job? = null
    private val processId = "yt-download"

    val isBusy get() = job?.isActive == true

    fun download(url: String, quality: Quality) {
        if (isBusy) return
        job = viewModelScope.launch {
            _state.value = UiState.Working("Engine taiyaar ho raha hai…", null)
            val ready = getApplication<App>().engineReady.await()
            if (ready.isFailure) {
                _state.value = UiState.Error("Engine start nahi hua: ${ready.exceptionOrNull()?.message}")
                return@launch
            }
            // Make sure the start-up yt-dlp update has finished (max ~45 s) before downloading.
            _state.value = UiState.Working("yt-dlp check ho raha hai…", null)
            withTimeoutOrNull(45_000) { getApplication<App>().autoUpdate.await() }

            _state.value = UiState.Working("Download shuru…", 0)
            try {
                val saved = try {
                    withContext(Dispatchers.IO) { runDownload(url, quality) }
                } catch (e: Exception) {
                    if (e is YoutubeDL.CanceledException || e is CancellationException) throw e
                    if (!looksLikeYoutubeBlock(e)) throw e
                    // YouTube changed something: get the newest yt-dlp (nightly) and try once more.
                    _state.value = UiState.Working("YouTube ne roka — yt-dlp ka naya version la rahe hain…", null)
                    withContext(Dispatchers.IO) { Updater.update(getApplication(), Updater.Channel.NIGHTLY) }
                    _state.value = UiState.Working("Dobara try kar rahe hain…", 0)
                    withContext(Dispatchers.IO) { runDownload(url, quality) }
                }
                _state.value = UiState.Done("Ho gaya ✅\nSaved: $saved")
            } catch (e: YoutubeDL.CanceledException) {
                _state.value = UiState.Error("Download cancel kar diya gaya.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val version = runCatching { Updater.version(getApplication()) }.getOrDefault("?")
                _state.value = UiState.Error(
                    "Download fail hua.\n${errorLines(e)}\n\n(yt-dlp $version)"
                )
            }
        }
    }

    private fun looksLikeYoutubeBlock(e: Exception): Boolean {
        val m = e.message.orEmpty()
        return listOf("403", "Forbidden", "Sign in to confirm", "Requested format is not available",
            "nsig", "Precondition", "SABR", "Unable to extract", "player").any { m.contains(it, true) }
    }

    /** Only the "ERROR:" lines from yt-dlp, without the noisy warnings. */
    private fun errorLines(e: Exception): String {
        val lines = e.message.orEmpty().lines().filter { it.startsWith("ERROR") }
        return (if (lines.isNotEmpty()) lines.joinToString("\n") else e.message.orEmpty()).take(600)
    }

    private fun runDownload(url: String, quality: Quality): String {
        val app = getApplication<App>()
        val workDir = File(app.cacheDir, "downloads").apply {
            deleteRecursively()
            mkdirs()
        }

        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("-o", "${workDir.absolutePath}/%(title).80s.%(ext)s")
            quality.args.forEachIndexed { i, arg ->
                // Pair up "-flag value"; standalone flags start with "-" and are followed by another flag.
                val next = quality.args.getOrNull(i + 1)
                if (arg.startsWith("-")) {
                    if (next != null && !next.startsWith("-")) addOption(arg, next) else addOption(arg)
                }
            }
        }

        YoutubeDL.getInstance().execute(request, processId) { progress, etaSec, line ->
            val pct = progress.toInt().coerceIn(0, 100)
            val msg = when {
                line.contains("[Merger]") -> "Video + audio jod rahe hain…"
                line.contains("[ExtractAudio]") -> "MP3 bana rahe hain…"
                etaSec > 0 -> "Downloading… $pct%  (≈${etaSec}s baaki)"
                else -> "Downloading… $pct%"
            }
            _state.postValue(UiState.Working(msg, pct))
        }

        val file = workDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.maxByOrNull { it.length() }
            ?: throw IllegalStateException("Downloaded file nahi mili.")

        return try {
            saveToDownloads(file)
        } finally {
            workDir.deleteRecursively()
        }
    }

    /** Copies the finished file into the phone's public Downloads/YTDownloader folder. */
    private fun saveToDownloads(file: File): String {
        val app = getApplication<App>()
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext == "mp3") "audio/mpeg" else "video/mp4"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/YTDownloader")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = app.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Downloads folder mein save nahi ho paya.")
            try {
                resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            "Download/YTDownloader/${file.name}"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "YTDownloader"
            ).apply { mkdirs() }
            val dest = File(dir, file.name)
            file.copyTo(dest, overwrite = true)
            android.media.MediaScannerConnection.scanFile(app, arrayOf(dest.absolutePath), null, null)
            dest.absolutePath
        }
    }

    fun cancel() {
        YoutubeDL.getInstance().destroyProcessById(processId)
        job?.cancel()
        _state.value = UiState.Error("Download cancel kar diya gaya.")
    }

    fun updateEngine() {
        if (isBusy) return
        job = viewModelScope.launch {
            _state.value = UiState.Working("yt-dlp update ho raha hai…", null)
            try {
                getApplication<App>().engineReady.await().getOrThrow()
                val updated = withContext(Dispatchers.IO) {
                    Updater.update(getApplication(), Updater.channel(getApplication()))
                }
                val version = withContext(Dispatchers.IO) { Updater.version(getApplication()) }
                _state.value = UiState.Done(
                    if (updated) "yt-dlp update ho gaya ($version)" else "yt-dlp pehle se latest hai ($version)"
                )
            } catch (e: Exception) {
                _state.value = UiState.Error("Update fail: ${e.message}")
            }
        }
    }
}

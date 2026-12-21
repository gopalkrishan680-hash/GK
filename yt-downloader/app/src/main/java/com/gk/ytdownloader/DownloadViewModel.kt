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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UiState {
    data object Idle : UiState
    data class Working(val message: String, val percent: Int?) : UiState
    data class Done(val message: String) : UiState
    data class Error(val message: String) : UiState
}

class DownloadViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableLiveData<UiState>(UiState.Idle)
    val state: LiveData<UiState> = _state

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
            _state.value = UiState.Working("Download shuru…", 0)
            try {
                val saved = withContext(Dispatchers.IO) { runDownload(url, quality) }
                _state.value = UiState.Done("Ho gaya ✅\nSaved: $saved")
            } catch (e: YoutubeDL.CanceledException) {
                _state.value = UiState.Error("Download cancel kar diya gaya.")
            } catch (e: Exception) {
                _state.value = UiState.Error(
                    "Download fail hua.\n${e.message?.take(600)}\n\n" +
                        "Tip: “yt-dlp update karein” dabakar phir try karein."
                )
            }
        }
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
                val status = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().updateYoutubeDL(getApplication(), YoutubeDL.UpdateChannel._STABLE)
                }
                val version = withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().version(getApplication())
                }
                _state.value = UiState.Done(
                    if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) "yt-dlp pehle se latest hai ($version)"
                    else "yt-dlp update ho gaya ($version)"
                )
            } catch (e: Exception) {
                _state.value = UiState.Error("Update fail: ${e.message}")
            }
        }
    }
}

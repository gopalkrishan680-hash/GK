package com.gk.voicetwin.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Everything is stored privately inside the app (no cloud, no account). */
class Repository(private val context: Context) {
    private val voicesDir = File(context.filesDir, "voices").apply { mkdirs() }
    private val outputsDir = File(context.filesDir, "outputs").apply { mkdirs() }

    fun newId(): String = UUID.randomUUID().toString().take(8)

    fun voices(): List<VoiceProfile> = voicesDir.listFiles().orEmpty().mapNotNull { d ->
        runCatching { Json.profile(JSONObject(File(d, "profile.json").readText()), d) }.getOrNull()
    }.sortedByDescending { it.createdAt }

    fun newVoice(name: String): VoiceProfile {
        val id = newId()
        val p = VoiceProfile(id, name, System.currentTimeMillis(), File(voicesDir, id).apply { mkdirs() })
        save(p); return p
    }

    fun save(p: VoiceProfile) { File(p.dir, "profile.json").writeText(Json.profile(p).toString()) }

    fun delete(p: VoiceProfile) { p.dir.deleteRecursively() }

    fun outputs(): List<OutputItem> = outputsDir.listFiles().orEmpty().mapNotNull { d ->
        runCatching { Json.output(JSONObject(File(d, "meta.json").readText()), d) }.getOrNull()
    }.filter { it.finalFile.exists() }.sortedByDescending { it.createdAt }

    fun newOutputDir(id: String) = File(outputsDir, id).apply { mkdirs() }

    fun save(o: OutputItem) { File(o.dir, "meta.json").writeText(Json.output(o).toString()) }

    fun delete(o: OutputItem) { o.dir.deleteRecursively() }

    /** Copies a file into Music/VoiceTwin so it shows up in gallery/editor apps. Returns a readable location. */
    fun exportToMusic(src: File, displayName: String): String {
        val name = displayName.replace(Regex("[^A-Za-z0-9 _-]"), "_") + ".wav"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/VoiceTwin")
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Music")
            context.contentResolver.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            "Music/VoiceTwin/$name"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "VoiceTwin").apply { mkdirs() }
            val f = File(dir, name); src.copyTo(f, overwrite = true); f.absolutePath
        }
    }

    /** Saves a subtitle file to Download/VoiceTwin. */
    fun exportToDownloads(src: File, fileName: String, mime: String): String {
        val name = fileName.replace(Regex("[^A-Za-z0-9 ._-]"), "_")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VoiceTwin")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            context.contentResolver.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            "Download/VoiceTwin/$name"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "VoiceTwin").apply { mkdirs() }
            val f = File(dir, name); src.copyTo(f, overwrite = true); f.absolutePath
        }
    }

    fun shareFiles(files: List<Pair<File, String>>, mime: String): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val uris = ArrayList(files.map { (src, name) ->
            val f = File(dir, name.replace(Regex("[^A-Za-z0-9 ._-]"), "_"))
            src.copyTo(f, overwrite = true)
            FileProvider.getUriForFile(context, context.packageName + ".files", f)
        })
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
        send.type = mime
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "Share")
    }

    fun shareIntent(src: File, displayName: String): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, displayName.replace(Regex("[^A-Za-z0-9 _-]"), "_") + ".wav")
        src.copyTo(f, overwrite = true)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "Share audio",
        )
    }
}

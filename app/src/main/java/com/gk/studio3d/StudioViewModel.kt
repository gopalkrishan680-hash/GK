package com.gk.studio3d

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.gk.studio3d.depth.DepthEstimator
import com.gk.studio3d.media.MediaUtils
import com.gk.studio3d.media.MovieExporter
import com.gk.studio3d.media.ParallaxVideoEncoder
import com.gk.studio3d.model.Clip
import com.gk.studio3d.model.ClipType
import com.gk.studio3d.model.MIX_CYCLE
import com.gk.studio3d.model.Project
import com.gk.studio3d.model.StyleTemplate
import com.gk.studio3d.model.TextItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext

enum class DepthStatus { NONE, WORKING, AI, SIMPLE }

data class ExportState(
    val running: Boolean = false,
    val stage: String = "",
    val progress: Float = 0f,
    val resultUris: List<Uri> = emptyList(),
    val message: String? = null,
)

@UnstableApi
class StudioViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val projectFile = File(app.filesDir, "project.json")
    private val imagesDir = File(app.filesDir, "images")
    private val renderDir = File(app.cacheDir, "render")
    private val depth = DepthEstimator(app)
    private val depthMutex = Mutex()

    var project by mutableStateOf(load())
        private set
    val depthStatus = mutableStateMapOf<String, DepthStatus>()
    var modelMessage by mutableStateOf(if (depth.modelReady) "AI depth model ready" else "AI depth model pehli photo par download hoga (~27 MB)")
        private set
    var exportState by mutableStateOf(ExportState())
        private set
    /** Bumped whenever a depth map file changes, so previews reload. */
    var depthVersion by mutableStateOf(0)
        private set
    private var exportJob: Job? = null

    init {
        project.clips.filter { it.type == ClipType.PHOTO }.forEach { c ->
            depthStatus[c.source] = statusOnDisk(c.source)
        }
        prepareMissingDepths()
    }

    // ---------------- persistence ----------------

    private fun load(): Project = runCatching { Project.fromJson(JSONObject(projectFile.readText())) }.getOrDefault(Project())

    private fun update(transform: (Project) -> Project) {
        project = transform(project)
        val json = project.toJson().toString()
        viewModelScope.launch(Dispatchers.IO) { runCatching { projectFile.writeText(json) } }
    }

    fun setProject(transform: (Project) -> Project) = update(transform)

    fun newProject() {
        exportJob?.cancel()
        update { Project(aspect = it.aspect, quality = it.quality, fps = it.fps) }
        exportState = ExportState()
    }

    // ---------------- clips ----------------

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val file = File(imagesDir, "${UUID.randomUUID()}.jpg")
                    if (MediaUtils.importImage(ctx, uri, file)) Clip(type = ClipType.PHOTO, source = file.absolutePath, name = MediaUtils.displayName(ctx, uri)) else null
                }
            }
            update { it.copy(clips = it.clips + added) }
            added.forEach { depthStatus[it.source] = DepthStatus.NONE }
            prepareMissingDepths()
        }
    }

    fun addVideo(uri: Uri) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        viewModelScope.launch {
            val dur = withContext(Dispatchers.IO) { MediaUtils.durationMs(ctx, uri) }
            val name = withContext(Dispatchers.IO) { MediaUtils.displayName(ctx, uri) }
            update { it.copy(clips = it.clips + Clip(type = ClipType.VIDEO, source = uri.toString(), name = name, sourceDurationMs = dur)) }
        }
    }

    fun setMusic(uri: Uri?) {
        if (uri == null) { update { it.copy(musicUri = null, musicName = "") }; return }
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = MediaUtils.displayName(ctx, uri)
        update { it.copy(musicUri = uri.toString(), musicName = name) }
    }

    fun updateClip(id: String, transform: (Clip) -> Clip) =
        update { p -> p.copy(clips = p.clips.map { if (it.id == id) transform(it) else it }) }

    fun moveClip(id: String, delta: Int) = update { p ->
        val list = p.clips.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) p else { list.add(j, list.removeAt(i)); p.copy(clips = list) }
    }

    fun duplicateClip(id: String) = update { p ->
        val i = p.clips.indexOfFirst { it.id == id }
        if (i < 0) p else p.copy(clips = p.clips.toMutableList().apply { add(i + 1, p.clips[i].copy(id = UUID.randomUUID().toString())) })
    }

    fun deleteClip(id: String) = update { p -> p.copy(clips = p.clips.filterNot { it.id == id }) }

    /** Copies 3D settings of one photo clip to every photo clip. */
    fun applyToAllPhotos(from: Clip) = update { p ->
        p.copy(clips = p.clips.map {
            if (it.type == ClipType.PHOTO) it.copy(preset = from.preset, intensity = from.intensity, focus = from.focus, vignette = from.vignette, durationMs = from.durationMs) else it
        })
    }

    fun applyTemplate(t: StyleTemplate) = update { p ->
        var photoIndex = 0
        p.copy(
            aspect = t.aspect ?: p.aspect,
            fade = t.fade,
            brightness = t.brightness, contrast = t.contrast, saturation = t.saturation, grayscale = t.grayscale,
            clips = p.clips.map {
                if (it.type != ClipType.PHOTO) it else it.copy(
                    preset = t.preset ?: MIX_CYCLE[photoIndex++ % MIX_CYCLE.size],
                    intensity = t.intensity, vignette = t.vignette, durationMs = t.durationMs, focus = 0f,
                )
            },
        )
    }

    // ---------------- text ----------------

    fun upsertText(item: TextItem) = update { p ->
        val exists = p.texts.any { it.id == item.id }
        p.copy(texts = if (exists) p.texts.map { if (it.id == item.id) item else it } else p.texts + item)
    }

    fun deleteText(id: String) = update { p -> p.copy(texts = p.texts.filterNot { it.id == id }) }

    /** Splits a script into captions (one per non-empty line), timed by line length over the whole video. */
    fun captionsFromScript(script: String, template: TextItem, replace: Boolean) {
        val lines = script.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return
        val total = project.totalMs.takeIf { it > 0 } ?: (lines.size * 2500L)
        val weights = lines.map { it.length.coerceAtLeast(8).toDouble() }
        val sum = weights.sum()
        var t = 0.0
        val caps = lines.mapIndexed { i, line ->
            val d = total * weights[i] / sum
            val item = template.copy(id = UUID.randomUUID().toString(), text = line, startMs = t.toLong(), endMs = (t + d).toLong())
            t += d
            item
        }
        update { p -> p.copy(texts = (if (replace) emptyList() else p.texts) + caps) }
    }

    // ---------------- depth ----------------

    fun depthFile(source: String) = File(source.removeSuffix(".jpg") + "_depth.png")
    private fun simpleMarker(source: String) = File(source.removeSuffix(".jpg") + "_depth.simple")

    private fun statusOnDisk(source: String): DepthStatus = when {
        !depthFile(source).exists() -> DepthStatus.NONE
        simpleMarker(source).exists() -> DepthStatus.SIMPLE
        else -> DepthStatus.AI
    }

    fun prepareMissingDepths() {
        val sources = project.clips.filter { it.type == ClipType.PHOTO }.map { it.source }.distinct()
        viewModelScope.launch {
            sources.forEach { ensureDepth(it) }
        }
    }

    /** Makes sure a depth map exists for this photo (AI if possible). */
    suspend fun ensureDepth(source: String) = depthMutex.withLock {
        val current = statusOnDisk(source)
        if (current == DepthStatus.AI || (current == DepthStatus.SIMPLE && !depth.modelReady && modelTried)) {
            depthStatus[source] = current
            return@withLock
        }
        depthStatus[source] = DepthStatus.WORKING
        withContext(Dispatchers.IO) {
            if (!depth.modelReady && !modelTried) {
                modelMessage = "AI depth model download ho raha hai..."
                val ok = depth.ensureModel { p -> modelMessage = "AI depth model download: ${(p * 100).toInt()}%" }
                modelTried = true
                modelMessage = if (ok) "AI depth model ready" else "Model download nahi hua (internet check karo). Abhi simple depth use ho raha hai."
            }
            val img = MediaUtils.loadBitmap(source, 1024)
            if (img == null) {
                depthStatus[source] = DepthStatus.NONE
                return@withContext
            }
            val (map, ai) = depth.estimate(img)
            img.recycle()
            depthFile(source).outputStream().use { map.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            map.recycle()
            if (ai) simpleMarker(source).delete() else simpleMarker(source).writeText("1")
            depthStatus[source] = if (ai) DepthStatus.AI else DepthStatus.SIMPLE
        }
        depthVersion++
    }

    private var modelTried = false

    fun retryModel() {
        modelTried = false
        viewModelScope.launch {
            project.clips.filter { it.type == ClipType.PHOTO }.map { it.source }.distinct()
                .filter { statusOnDisk(it) != DepthStatus.AI }
                .forEach { ensureDepth(it) }
        }
    }

    // ---------------- export ----------------

    private suspend fun renderPhoto(clip: Clip, p: Project, onProgress: (Float) -> Unit): File {
        ensureDepth(clip.source)
        val key = listOf(clip.source, clip.durationMs, clip.preset, clip.intensity, clip.focus, clip.vignette, p.outWidth, p.outHeight, p.fps, statusOnDisk(clip.source)).hashCode()
        val out = File(renderDir, "${clip.id}_$key.mp4")
        if (out.exists() && out.length() > 0) { onProgress(1f); return out }
        val job = coroutineContext.job
        withContext(Dispatchers.Default) {
            val img = MediaUtils.loadBitmap(clip.source) ?: error("Photo load nahi hui: ${clip.name}")
            val dmap = DepthEstimator.load(depthFile(clip.source)) ?: error("Depth map nahi mila")
            try {
                val tmp = File(renderDir, "${clip.id}_$key.tmp.mp4")
                ParallaxVideoEncoder.encode(img, dmap, clip, p.outWidth, p.outHeight, p.fps, tmp, onProgress) { job.isCancelled }
                tmp.renameTo(out)
            } finally {
                img.recycle(); dmap.recycle()
            }
        }
        return out
    }

    private fun stamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun exportMovie() {
        val p = project
        if (p.clips.isEmpty() || exportState.running) return
        exportJob = viewModelScope.launch {
            try {
                renderDir.listFiles()?.filter { f -> p.clips.none { f.name.startsWith(it.id) } }?.forEach { it.delete() }
                val photos = p.clips.filter { it.type == ClipType.PHOTO }
                val rendered = mutableMapOf<String, File>()
                photos.forEachIndexed { i, c ->
                    exportState = ExportState(true, "3D photo ${i + 1}/${photos.size} render ho rahi hai", 0f)
                    rendered[c.id] = renderPhoto(c, p) { f ->
                        exportState = exportState.copy(progress = 0.6f * (i + f) / photos.size)
                    }
                }
                exportState = ExportState(true, "Sab clips jod rahe hain (music, text, filters)", 0.6f)
                val out = File(ctx.cacheDir, "export/final.mp4")
                MovieExporter.export(ctx, p, rendered, out) { f -> exportState = exportState.copy(progress = 0.6f + 0.4f * f) }
                exportState = exportState.copy(stage = "Gallery mein save ho raha hai", progress = 1f)
                val uri = withContext(Dispatchers.IO) { MediaUtils.saveToGallery(ctx, out, "GK3D_${stamp()}.mp4").also { out.delete() } }
                exportState = if (uri != null) ExportState(resultUris = listOf(uri), message = "Video ban gayi! Gallery: Movies/GK 3D Studio")
                else ExportState(message = "Video bani par gallery mein save nahi hui")
            } catch (e: kotlinx.coroutines.CancellationException) {
                exportState = ExportState(message = "Export cancel kar diya")
            } catch (e: Throwable) {
                exportState = ExportState(message = "Error: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Every photo becomes its own silent 3D video in the gallery. */
    fun exportBatch() {
        val p = project
        val photos = p.clips.filter { it.type == ClipType.PHOTO }
        if (photos.isEmpty() || exportState.running) return
        exportJob = viewModelScope.launch {
            try {
                val uris = mutableListOf<Uri>()
                val st = stamp()
                photos.forEachIndexed { i, c ->
                    exportState = ExportState(true, "Photo ${i + 1}/${photos.size}", i.toFloat() / photos.size)
                    val f = renderPhoto(c, p) { fr -> exportState = exportState.copy(progress = (i + fr) / photos.size) }
                    withContext(Dispatchers.IO) { MediaUtils.saveToGallery(ctx, f, "GK3D_${st}_${i + 1}.mp4") }?.let { uris += it }
                }
                exportState = ExportState(resultUris = uris, message = "${uris.size} videos gallery mein save ho gayi (Movies/GK 3D Studio)")
            } catch (e: kotlinx.coroutines.CancellationException) {
                exportState = ExportState(message = "Export cancel kar diya")
            } catch (e: Throwable) {
                exportState = ExportState(message = "Error: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
    }

    fun clearExportMessage() {
        if (!exportState.running) exportState = ExportState()
    }
}

package com.gk.sketchreel

import android.app.*
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.concurrent.CancellationException
import kotlin.concurrent.thread

sealed interface RenderState {
    data object Idle : RenderState
    data class Running(val projectId: String, val progress: Float) : RenderState
    data class Done(val projectId: String, val uri: Uri?, val file: String, val draft: Boolean) : RenderState
    data class Failed(val projectId: String, val message: String) : RenderState
}

/** Keeps the export alive while the user is in another app. */
class RenderService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra("id")
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("render", "Video banna", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, note(0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (id == null || busy) { if (!busy) stopSelf(); return START_NOT_STICKY }
        busy = true; cancel = false
        state.value = RenderState.Running(id, 0f)
        val draft = intent.getBooleanExtra("draft", false)
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sketchreel:render").apply { acquire(2 * 3600_000L) }
        thread(name = "render") {
            try {
                val store = Store(this)
                val project = store.load(id)
                val out = File(store.dir(id), if (draft) "draft.mp4" else "final.mp4")
                var shown = -1
                VideoRenderer(project, store.dir(id), out, draft, { p ->
                    state.value = RenderState.Running(id, p)
                    val pct = (p * 100).toInt()
                    if (pct != shown) { shown = pct; manager.notify(1, note(pct)) }
                }, { cancel }).render()
                val uri = if (draft) null else publish(out, project.title)
                state.value = RenderState.Done(id, uri, out.path, draft)
            } catch (e: CancellationException) {
                state.value = RenderState.Idle
            } catch (e: Throwable) {
                android.util.Log.e("SketchReel", "render failed", e)
                state.value = RenderState.Failed(id, (e.cause ?: e).let { it.message ?: it.javaClass.simpleName })
            } finally {
                busy = false
                if (lock.isHeld) lock.release()
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun publish(file: File, title: String): Uri {
        val name = title.ifBlank { "SketchReel" }.replace(Regex("""[\\/:*?"<>|\n]"""), " ").take(60)
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name ${System.currentTimeMillis() / 1000}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SketchReel")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }) ?: error("Gallery mein save nahi ho paya")
        try {
            contentResolver.openOutputStream(uri)!!.use { o -> file.inputStream().use { it.copyTo(o) } }
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) { contentResolver.delete(uri, null, null); throw e }
        return uri
    }

    private fun note(pct: Int): Notification = Notification.Builder(this, "render")
        .setSmallIcon(R.drawable.ic_notif).setContentTitle("Video ban rahi hai… $pct%").setProgress(100, pct, false).setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
        .build()

    companion object {
        val state = MutableStateFlow<RenderState>(RenderState.Idle)
        @Volatile private var busy = false
        @Volatile var cancel = false
        fun start(c: Context, id: String, draft: Boolean) {
            c.startForegroundService(Intent(c, RenderService::class.java).putExtra("id", id).putExtra("draft", draft))
        }
    }
}

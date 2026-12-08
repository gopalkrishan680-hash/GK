package com.gk.drawai.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gk.drawai.draw.AsyncAssets
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.model.Project
import com.gk.drawai.model.formatMs
import com.gk.drawai.timing.Timing
import kotlinx.coroutines.delay

/** Voiceover ke saath chalne wali ghadi. Audio ho to MediaPlayer ka time hi asli time hai. */
class PlaybackClock(private val player: MediaPlayer?, private val durationMs: Long) {
    private var baseMs = 0L
    private var startedAt = 0L
    /** After the voiceover ends (outro), time runs on the system clock. */
    private var tail = false
    private val audioMs: Long get() = player?.duration?.toLong()?.takeIf { it > 0 } ?: 0L
    var playing = false
        private set

    fun now(): Long {
        val t = when {
            !playing -> baseMs
            player != null && !tail -> player.currentPosition.toLong()
            else -> baseMs + (SystemClock.uptimeMillis() - startedAt)
        }
        if (t >= durationMs && playing && (player == null || tail)) { playing = false; baseMs = durationMs }
        return t.coerceIn(0, durationMs)
    }

    fun play() {
        if (now() >= durationMs - 50) seek(0)
        startedAt = SystemClock.uptimeMillis()
        if (!tail) player?.start()
        playing = true
    }

    fun pause() {
        baseMs = now()
        if (!tail) player?.pause()
        playing = false
    }

    fun seek(ms: Long) {
        baseMs = ms.coerceIn(0, durationMs)
        startedAt = SystemClock.uptimeMillis()
        tail = player != null && baseMs >= audioMs - 20
        if (player != null && !tail) {
            player.seekTo(baseMs.toInt())
            if (playing && !player.isPlaying) player.start()
        }
    }

    fun onCompleted() {
        if (player != null && audioMs < durationMs - 100) {
            // keep going: the outro plays after the voiceover
            tail = true; baseMs = audioMs; startedAt = SystemClock.uptimeMillis()
        } else { playing = false; baseMs = durationMs }
    }
}

/** Canvas view jo har frame par FrameComposer se drawing banata hai. */
class DrawPlayerView(context: Context, project: Project, store: com.gk.drawai.data.ProjectStore, val clock: PlaybackClock) : View(context) {
    private val size = project.aspect.previewSize()
    private val composer = FrameComposer(project, size.first, size.second, store.envelope(project))
    val assets = AsyncAssets(store, composer)
    private val frame = Bitmap.createBitmap(size.first, size.second, Bitmap.Config.ARGB_8888)
    private val frameCanvas = Canvas(frame)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = Rect()

    override fun onDraw(canvas: Canvas) {
        composer.render(frameCanvas, clock.now()) { assets.get(it) }
        dst.set(0, 0, width, height)
        canvas.drawBitmap(frame, null, dst, paint)
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        assets.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(vm: MainViewModel) {
    val p = vm.project ?: return
    val ctx = LocalView.current.context
    val player = remember {
        p.audioFile?.let { name ->
            runCatching { MediaPlayer().apply { setDataSource(vm.store.file(p, name).path); prepare() } }.getOrNull()
        }
    }
    val clock = remember { PlaybackClock(player, p.videoDurationMs) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        player?.setOnCompletionListener { clock.onCompleted() }
        onDispose { player?.release() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging) pos = clock.now()
            playing = clock.playing
            delay(100)
        }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Preview") },
            navigationIcon = { IconButton(onClick = { vm.screen = Screen.Editor }) { Icon(Icons.Default.ArrowBack, "Back") } }
        )
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.weight(1f).fillMaxWidth().background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { DrawPlayerView(ctx, p, vm.store, clock) },
                    modifier = Modifier.aspectRatio(p.aspect.widthOverHeight, matchHeightConstraintsFirst = p.aspect != com.gk.drawai.model.Aspect.LANDSCAPE)
                )
            }
            Spacer(Modifier.height(10.dp))
            val sceneIdx = Timing.sceneIndexAt(p.scenes, pos)
            Text(
                if (sceneIdx >= 0) "Scene ${sceneIdx + 1}/${p.scenes.size}" else "No scenes",
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = pos.toFloat(),
                onValueChange = { dragging = true; pos = it.toLong() },
                onValueChangeFinished = { clock.seek(pos); dragging = false },
                valueRange = 0f..p.videoDurationMs.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(pos))
                Row {
                    IconButton(onClick = { clock.seek(0); pos = 0 }) { Icon(Icons.Default.Refresh, "Restart") }
                    FilledIconButton(onClick = { if (clock.playing) clock.pause() else clock.play(); playing = clock.playing }) {
                        if (playing) Text("❚❚") else Icon(Icons.Default.PlayArrow, "Play")
                    }
                }
                Text(formatMs(p.videoDurationMs))
            }
            if (player == null && p.audioFile != null) Text("Could not play the voiceover", color = MaterialTheme.colorScheme.error)
        }
    }
}

package com.gk.studio3d.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.gk.studio3d.DepthStatus
import com.gk.studio3d.StudioViewModel
import com.gk.studio3d.depth.DepthEstimator
import com.gk.studio3d.gl.ParallaxPreviewView
import com.gk.studio3d.media.MediaUtils
import com.gk.studio3d.model.Clip
import com.gk.studio3d.model.MotionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun EditorTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@UnstableApi
@Composable
fun PhotoEditorScreen(vm: StudioViewModel, clip: Clip, onBack: () -> Unit) {
    val status = vm.depthStatus[clip.source] ?: DepthStatus.NONE
    var showDepth by remember { mutableStateOf(false) }

    LaunchedEffect(clip.source) { vm.ensureDepth(clip.source) }
    val bitmaps by produceState<Pair<Bitmap, Bitmap>?>(null, clip.source, vm.depthVersion, status) {
        value = withContext(Dispatchers.IO) {
            val d = DepthEstimator.load(vm.depthFile(clip.source)) ?: return@withContext null
            val i = MediaUtils.loadBitmap(clip.source, 1280) ?: return@withContext null
            i to d
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        EditorTopBar("3D Photo: ${clip.name}", onBack)
        Box(
            Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.aspectRatio(vm.project.aspect.ratio).background(Color.Black), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { ParallaxPreviewView(it) },
                    modifier = Modifier.fillMaxSize(),
                    update = { v ->
                        v.preset = clip.preset
                        v.intensity = clip.intensity
                        v.focus = clip.focus
                        v.vignette = clip.vignette
                        v.durationMs = clip.durationMs
                        v.showDepth = showDepth
                        bitmaps?.let { (i, d) -> v.setBitmaps(i, d) }
                    },
                )
                if (bitmaps == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text("Depth map ban raha hai...", color = Color.White)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
            Text(
                when (status) {
                    DepthStatus.AI -> "AI depth ✓"
                    DepthStatus.SIMPLE -> "Simple depth (AI model nahi mila — Export tab se dobara try karo)"
                    DepthStatus.WORKING -> vm.modelMessage
                    DepthStatus.NONE -> "Depth baaki"
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary,
            )
            SwitchRow("Depth map dikhao (safed = paas)", showDepth) { showDepth = it }
            Section("Camera motion") {
                ChoiceChips(MotionPreset.entries, clip.preset, { it.label }) { p -> vm.updateClip(clip.id) { it.copy(preset = p) } }
            }
            Section("Settings") {
                LabeledSlider("3D strength", clip.intensity, 0f..1f, "${(clip.intensity * 100).toInt()}%", { v -> vm.updateClip(clip.id) { it.copy(intensity = v) } })
                LabeledSlider("Focus (kya sthir rahe: 0 = background)", clip.focus, 0f..1f, "${(clip.focus * 100).toInt()}%", { v -> vm.updateClip(clip.id) { it.copy(focus = v) } })
                LabeledSlider("Duration", clip.durationMs.toFloat(), 1000f..15000f, fmtSec(clip.durationMs), { v -> vm.updateClip(clip.id) { it.copy(durationMs = (v / 100).toLong() * 100) } })
                LabeledSlider("Vignette (kinaare dark)", clip.vignette, 0f..1f, "${(clip.vignette * 100).toInt()}%", { v -> vm.updateClip(clip.id) { it.copy(vignette = v) } })
            }
            Button(onClick = { vm.applyToAllPhotos(clip) }, modifier = Modifier.fillMaxWidth()) { Text("Ye settings sab photos par lagao") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(vm: StudioViewModel, clip: Clip, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE } }
    DisposableEffect(Unit) { onDispose { player.release() } }

    val total = clip.sourceDurationMs.coerceAtLeast(1000)
    var range by remember { mutableStateOf(clip.trimStartMs.toFloat()..(if (clip.trimEndMs > 0) clip.trimEndMs else total).toFloat()) }

    fun loadPreview() {
        val item = MediaItem.Builder().setUri(Uri.parse(clip.source))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(range.start.toLong())
                    .setEndPositionMs(range.endInclusive.toLong())
                    .build(),
            ).build()
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }
    LaunchedEffect(clip.source) { loadPreview() }
    LaunchedEffect(clip.muteOriginal) { player.volume = if (clip.muteOriginal) 0f else 1f }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        EditorTopBar("Video: ${clip.name}", onBack)
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player } },
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).aspectRatio(16f / 9f),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
            Section("Trim (kaatna)") {
                Text("${fmtTime(range.start.toLong())} → ${fmtTime(range.endInclusive.toLong())}  (${fmtSec((range.endInclusive - range.start).toLong())})")
                RangeSlider(
                    value = range,
                    onValueChange = { r -> if (r.endInclusive - r.start >= 300f) range = r },
                    valueRange = 0f..total.toFloat(),
                    onValueChangeFinished = {
                        val end = range.endInclusive.toLong()
                        vm.updateClip(clip.id) { it.copy(trimStartMs = range.start.toLong(), trimEndMs = if (end >= total - 50) 0 else end) }
                        loadPreview()
                    },
                )
            }
            Section("Awaaz") {
                SwitchRow("Is video ki awaaz band (mute)", clip.muteOriginal) { m -> vm.updateClip(clip.id) { it.copy(muteOriginal = m) } }
            }
            Text("Video final export mein ${vm.project.aspect.label} size mein crop ho jayegi.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

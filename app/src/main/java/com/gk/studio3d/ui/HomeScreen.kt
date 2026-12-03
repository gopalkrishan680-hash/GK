package com.gk.studio3d.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.gk.studio3d.DepthStatus
import com.gk.studio3d.StudioViewModel
import com.gk.studio3d.model.Aspect
import com.gk.studio3d.model.ClipType
import com.gk.studio3d.model.MotionPreset
import com.gk.studio3d.model.TEMPLATES
import java.util.Locale

private val TABS = listOf("Clips", "Style", "Audio", "Text", "Export")

@UnstableApi
@Composable
fun HomeScreen(vm: StudioViewModel, onEdit: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val view = LocalView.current
    val running = vm.exportState.running
    SideEffect { view.keepScreenOn = running }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("GK 3D Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${vm.project.clips.size} clips · ${fmtSec(vm.project.totalMs)} · ${vm.project.aspect.label}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            NewProjectButton(vm)
        }
        TabRow(selectedTabIndex = tab) {
            TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> ClipsTab(vm, onEdit)
                1 -> StyleTab(vm)
                2 -> AudioTab(vm)
                3 -> TextTab(vm)
                else -> ExportTab(vm)
            }
        }
        if (vm.exportState.running && tab != 4) {
            LinearProgressIndicator(progress = { vm.exportState.progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@UnstableApi
@Composable
private fun NewProjectButton(vm: StudioViewModel) {
    var ask by remember { mutableStateOf(false) }
    TextButton(onClick = { ask = true }) { Text("Naya") }
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Naya project?") },
            text = { Text("Abhi ke saare clips, text aur music hat jayenge.") },
            confirmButton = { TextButton(onClick = { vm.newProject(); ask = false }) { Text("Haan") } },
            dismissButton = { TextButton(onClick = { ask = false }) { Text("Nahi") } },
        )
    }
}

// ------------------------------------------------------------------ Clips

@UnstableApi
@Composable
private fun ClipsTab(vm: StudioViewModel, onEdit: (String) -> Unit) {
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { vm.addPhotos(it) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::addVideo) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, null); HSpace(4.dp); Text("Photos")
            }
            OutlinedButton(onClick = { pickVideo.launch(arrayOf("video/*")) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, null); HSpace(4.dp); Text("Video")
            }
        }
        Text(vm.modelMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        if (vm.project.clips.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Photos add karo — har photo apne aap 3D video clip ban jayegi.\n\nPhir 'Style' tab se template lagao aur 'Export' karo.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(24.dp),
                )
            }
            return
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(vm.project.clips, key = { _, c -> c.id }) { i, clip ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    onClick = { onEdit(clip.id) },
                ) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClipThumb(clip)
                        HSpace(10.dp)
                        Column(Modifier.weight(1f)) {
                            Text("${i + 1}. ${clip.name.ifBlank { if (clip.type == ClipType.PHOTO) "Photo" else "Video" }}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            val sub = if (clip.type == ClipType.PHOTO) {
                                val d = when (vm.depthStatus[clip.source]) {
                                    DepthStatus.AI -> "AI depth ✓"
                                    DepthStatus.SIMPLE -> "simple depth"
                                    DepthStatus.WORKING -> "depth ban raha..."
                                    else -> "depth baaki"
                                }
                                "${clip.preset.label} · ${fmtSec(clip.durationMs)} · $d"
                            } else {
                                "Video · ${fmtSec(clip.playMs)}" + if (clip.muteOriginal) " · mute" else ""
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall)
                        }
                        Column {
                            Row {
                                IconButton(onClick = { vm.moveClip(clip.id, -1) }, Modifier.size(36.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Upar") }
                                IconButton(onClick = { vm.moveClip(clip.id, 1) }, Modifier.size(36.dp)) { Icon(Icons.Default.KeyboardArrowDown, "Neeche") }
                            }
                            Row {
                                IconButton(onClick = { vm.duplicateClip(clip.id) }, Modifier.size(36.dp)) { Icon(Icons.Default.Add, "Copy") }
                                IconButton(onClick = { vm.deleteClip(clip.id) }, Modifier.size(36.dp)) { Icon(Icons.Default.Delete, "Delete") }
                            }
                        }
                        IconButton(onClick = { onEdit(clip.id) }) { Icon(Icons.Default.Edit, "Edit") }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ------------------------------------------------------------------ Style

@UnstableApi
@Composable
private fun StyleTab(vm: StudioViewModel) {
    val p = vm.project
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Section("Templates (ek tap mein style)") {
            TEMPLATES.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, fontWeight = FontWeight.SemiBold)
                        Text(t.desc, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { vm.applyTemplate(t) }) { Text("Lagao") }
                }
            }
        }
        Section("Video size") {
            ChoiceChips(Aspect.entries, p.aspect, { it.label }) { a -> vm.setProject { it.copy(aspect = a) } }
            Spacer(Modifier.height(6.dp))
            ChoiceChips(listOf(720, 1080), p.quality, { "${it}p" }) { q -> vm.setProject { it.copy(quality = q) } }
            Spacer(Modifier.height(6.dp))
            ChoiceChips(listOf(30, 60), p.fps, { "$it fps" }) { f -> vm.setProject { it.copy(fps = f) } }
            Text("Output: ${p.outWidth} × ${p.outHeight}", style = MaterialTheme.typography.bodySmall)
        }
        Section("Transition") {
            SwitchRow("Fade (clips ke beech)", p.fade) { v -> vm.setProject { it.copy(fade = v) } }
            if (p.fade) {
                LabeledSlider("Fade time", p.fadeMs.toFloat(), 150f..1200f, fmtSec(p.fadeMs), { v -> vm.setProject { it.copy(fadeMs = v.toLong()) } })
            }
        }
        Section("Filters (poori video par)") {
            LabeledSlider("Brightness", p.brightness, -0.5f..0.5f, fmt(p.brightness), { v -> vm.setProject { it.copy(brightness = v) } })
            LabeledSlider("Contrast", p.contrast, -0.5f..0.5f, fmt(p.contrast), { v -> vm.setProject { it.copy(contrast = v) } })
            LabeledSlider("Saturation", p.saturation, -60f..60f, "${p.saturation.toInt()}", { v -> vm.setProject { it.copy(saturation = v) } })
            SwitchRow("Black & White", p.grayscale) { v -> vm.setProject { it.copy(grayscale = v) } }
            TextButton(onClick = { vm.setProject { it.copy(brightness = 0f, contrast = 0f, saturation = 0f, grayscale = false) } }) { Text("Filters reset") }
        }
        BulkPhotoSection(vm)
        Spacer(Modifier.height(24.dp))
    }
}

@UnstableApi
@Composable
private fun BulkPhotoSection(vm: StudioViewModel) {
    val first = vm.project.clips.firstOrNull { it.type == ClipType.PHOTO } ?: return
    var preset by remember { mutableStateOf(first.preset) }
    var intensity by remember { mutableStateOf(first.intensity) }
    var duration by remember { mutableStateOf(first.durationMs.toFloat()) }
    var vignette by remember { mutableStateOf(first.vignette) }
    Section("Sab photos ek saath (3D motion)") {
        ChoiceChips(MotionPreset.entries, preset, { it.label }) { preset = it }
        LabeledSlider("3D strength", intensity, 0f..1f, "${(intensity * 100).toInt()}%", { intensity = it })
        LabeledSlider("Har photo ka time", duration, 1000f..15000f, fmtSec(duration.toLong()), { duration = it })
        LabeledSlider("Vignette", vignette, 0f..1f, "${(vignette * 100).toInt()}%", { vignette = it })
        Button(onClick = {
            vm.applyToAllPhotos(first.copy(preset = preset, intensity = intensity, durationMs = duration.toLong(), vignette = vignette))
        }) { Text("Sab photos par lagao") }
    }
}

private fun fmt(v: Float) = String.format(Locale.US, "%+.2f", v)

// ------------------------------------------------------------------ Audio

@UnstableApi
@Composable
private fun AudioTab(vm: StudioViewModel) {
    val p = vm.project
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::setMusic) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Section("Background music / voiceover") {
            if (p.musicUri == null) {
                Text("Koi music nahi laga.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text(p.musicName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Music video jitna lamba repeat hoga.", style = MaterialTheme.typography.bodySmall)
                LabeledSlider("Music volume", p.musicVolume, 0f..1f, "${(p.musicVolume * 100).toInt()}%", { v -> vm.setProject { it.copy(musicVolume = v) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pickMusic.launch(arrayOf("audio/*")) }) { Text(if (p.musicUri == null) "Music chuno" else "Badlo") }
                if (p.musicUri != null) OutlinedButton(onClick = { vm.setMusic(null) }) { Text("Hatao") }
            }
        }
        Section("Videos ki apni awaaz") {
            LabeledSlider("Original volume", p.originalVolume, 0f..1f, "${(p.originalVolume * 100).toInt()}%", { v -> vm.setProject { it.copy(originalVolume = v) } })
            Text("Kisi ek video ko mute karne ke liye us video ko edit karo.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ------------------------------------------------------------------ Export

@UnstableApi
@Composable
private fun ExportTab(vm: StudioViewModel) {
    val p = vm.project
    val s = vm.exportState
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Section("Summary") {
            Text("${p.clips.size} clips · ${fmtSec(p.totalMs)} · ${p.outWidth}×${p.outHeight} · ${p.fps}fps")
            Text("Music: ${if (p.musicUri != null) p.musicName else "nahi"} · Text: ${p.texts.size}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text(vm.modelMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            if (vm.project.clips.any { it.type == ClipType.PHOTO && vm.depthStatus[it.source] == DepthStatus.SIMPLE }) {
                TextButton(onClick = { vm.retryModel() }) { Text("AI depth dobara try karo") }
            }
        }
        Section("Export") {
            Button(onClick = { vm.exportMovie() }, enabled = !s.running && p.clips.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("Final video banao (sab clips + music + text)")
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { vm.exportBatch() }, enabled = !s.running && p.clips.any { it.type == ClipType.PHOTO }, modifier = Modifier.fillMaxWidth()) {
                Text("Batch: har photo ki alag 3D video")
            }
            if (s.running) {
                Spacer(Modifier.height(12.dp))
                Text(s.stage)
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${(s.progress * 100).toInt()}%", Modifier.weight(1f))
                    TextButton(onClick = { vm.cancelExport() }) { Text("Cancel") }
                }
                Text("Export ke time app khula rakho.", style = MaterialTheme.typography.bodySmall)
            }
            s.message?.let { msg ->
                Spacer(Modifier.height(12.dp))
                Text(msg, fontWeight = FontWeight.SemiBold)
                if (s.resultUris.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.resultUris.size == 1) {
                            Button(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(s.resultUris[0], "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }) { Text("Dekho") }
                        }
                        OutlinedButton(onClick = {
                            val send = if (s.resultUris.size == 1) {
                                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, s.resultUris[0])
                            } else {
                                Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(s.resultUris))
                            }
                            send.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "Share"))
                        }) { Icon(Icons.Default.Share, null); HSpace(4.dp); Text("Share") }
                    }
                }
                TextButton(onClick = { vm.clearExportMessage() }) { Text("OK") }
            }
        }
    }
}

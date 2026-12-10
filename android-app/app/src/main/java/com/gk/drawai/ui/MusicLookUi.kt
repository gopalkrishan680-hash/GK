package com.gk.drawai.ui

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.drawai.audio.AudioMixer
import com.gk.drawai.audio.MusicSynth
import com.gk.drawai.audio.SynthSource
import com.gk.drawai.draw.BoardBackground
import com.gk.drawai.model.BoardTheme
import com.gk.drawai.model.MusicMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun Card2(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
        Slider(value, onValueChange = onChange, valueRange = 0f..1f, modifier = Modifier.weight(1f))
        Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
    }
}

/** Background music, auto-ducking and sound effects. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicSection(vm: MainViewModel, pickMusic: () -> Unit) {
    val p = vm.project ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var listening by remember { mutableStateOf<MusicMood?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    fun stop() { player?.release(); player = null; listening = null }

    Card2("🎵 Music & sound effects") {
        Text("Background music (made by the app — no copyright claims)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MusicMood.entries.forEach { m ->
                FilterChip(p.music == m, {
                    if (m == MusicMood.CUSTOM && p.musicFile == null) pickMusic() else vm.update(true) { it.copy(music = m) }
                }, label = { Text(if (m == MusicMood.CUSTOM && p.musicName.isNotBlank()) "🎧 ${p.musicName.take(18)}" else m.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.music != MusicMood.OFF && p.music != MusicMood.CUSTOM) {
                val mood = p.music
                TextButton(onClick = {
                    if (listening == mood) { stop(); return@TextButton }
                    stop()
                    listening = mood
                    scope.launch {
                        val f = withContext(Dispatchers.Default) {
                            File(ctx.cacheDir, "music_preview.wav").also { out ->
                                AudioMixer.mix(out, 12_000, null, SynthSource(MusicSynth(mood, p.layoutSeed)), null, emptyList(),
                                    AudioMixer.Settings(p.musicVolume.coerceAtLeast(0.4f), false, 0f, 0f))
                            }
                        }
                        if (listening == mood) player = runCatching { MediaPlayer().apply { setDataSource(f.path); prepare(); start() } }.getOrNull()
                    }
                }) { Text(if (listening == mood) "■ Stop" else "▶ Listen to ${mood.label}") }
            }
            TextButton(onClick = pickMusic) { Text(if (p.musicFile == null) "📁 Use my own music" else "📁 Change my music") }
        }
        if (p.music != MusicMood.OFF) {
            LabeledSlider("Music volume", p.musicVolume) { v -> vm.update { it.copy(musicVolume = v) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Music gets quieter while you speak (auto-ducking)", Modifier.weight(1f))
                Switch(p.duck, { v -> vm.update(true) { it.copy(duck = v) } })
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sound effects (pen scribbles, pops, dings, soft whoosh)", Modifier.weight(1f))
            Switch(p.sfx, { v -> vm.update(true) { it.copy(sfx = v) } })
        }
        if (p.sfx) {
            LabeledSlider("Effects", p.sfxVolume) { v -> vm.update { it.copy(sfxVolume = v) } }
            LabeledSlider("Whoosh", p.whooshVolume) { v -> vm.update { it.copy(whooshVolume = v) } }
            Text("Whoosh is kept low on purpose; raise it only if you want it louder.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
        Text("Preview mixes everything once; it is mixed again only after a change.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

/** Board look, vignette, marker marks, hook intro, image sharpening. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookSection(vm: MainViewModel) {
    val p = vm.project ?: return
    Card2("🖼 Board look & extras") {
        Text("Board background", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BoardTheme.entries.forEach { t ->
                val thumb = remember(t) {
                    (BoardBackground.make(t, 160, 90) ?: android.graphics.Bitmap.createBitmap(160, 90, android.graphics.Bitmap.Config.ARGB_8888)
                        .apply { eraseColor(t.paper) }).asImageBitmap()
                }
                val selected = p.boardTheme == t
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.update(true) { it.copy(boardTheme = t) } }) {
                    Image(thumb, t.label, Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(8.dp))
                        .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), RoundedCornerShape(8.dp)))
                    Text(t.label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (p.boardTheme.dark) Text("${p.boardTheme.label}: lines and texts are drawn in light chalk colours.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Soft dark corners (vignette)", Modifier.weight(1f))
            Switch(p.vignette, { v -> vm.update(true) { it.copy(vignette = v) } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Marker circles & arrows on key points (numbers, amounts, CAPS)", Modifier.weight(1f))
            Switch(p.emphasis, { v -> vm.update(true) { it.copy(emphasis = v) } })
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hook intro: big title + zoom in the first 2–3 seconds", Modifier.weight(1f))
            Switch(p.hook, { v -> vm.update(true) { it.copy(hook = v) } })
        }
        if (p.hook) OutlinedTextField(
            p.hookText, { v -> vm.update { it.copy(hookText = v.take(60)) } },
            label = { Text("Hook title") },
            placeholder = { Text("Auto: YouTube title / video name / first line") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sharpen small images (grid panels) when saved", Modifier.weight(1f))
            Switch(p.enhance, { v -> vm.update(true) { it.copy(enhance = v) } })
        }
        OutlinedButton(onClick = { vm.enhanceAllImages() }) { Text("✨ Sharpen the images already made") }
    }
}

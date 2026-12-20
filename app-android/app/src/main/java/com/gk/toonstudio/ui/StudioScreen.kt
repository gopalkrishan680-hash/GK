package com.gk.toonstudio.ui

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.gk.toonstudio.content.Prompts
import com.gk.toonstudio.render.FrameRenderer
import com.gk.toonstudio.render.Timeline
import java.io.File

@Composable
fun StudioScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    val p = vm.project
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("🎥 Studio", fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp))
        if (p == null) {
            Text("Pehle Plan tab mein plan paste karo (ya demo try karo).", Modifier.padding(16.dp), color = Color.Gray)
            return@Column
        }
        Text(p.plan.title.get(vm.settings.onScreenLang).ifBlank { p.topic }, Modifier.padding(horizontal = 16.dp), fontWeight = FontWeight.SemiBold)

        // ----------------------------------------------- voices
        SectionCard("1. Voiceovers (${if (vm.settings.engine == "gemini") "Google AI Studio" else "Phone TTS"})") {
            val frac = if (vm.voiceTotal > 0) vm.voiceDone.toFloat() / vm.voiceTotal else 0f
            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
            Text("${vm.voiceDone} / ${vm.voiceTotal} lines taiyaar", fontSize = 13.sp)
            if (vm.voiceMsg.isNotBlank()) Text(vm.voiceMsg, fontSize = 12.sp, color = Color(0xFF5F3DC4))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (vm.voiceRunning) OutlinedButton(onClick = { vm.stopVoices() }) { Text("Roko") }
                else Button(enabled = vm.voiceDone < vm.voiceTotal, onClick = { vm.generateVoices() }) { Text("Saari awaazein banao") }
            }
            if (vm.settings.engine == "gemini") Text("Har character apni Gemini voice mein bolta hai. Free key par limit hoti hai, isliye app beech mein rukti hai (Settings mein gap badal sakte ho). Bina awaaz ke bhi preview chal jaata hai.",
                fontSize = 11.sp, color = Color.Gray)
        }

        // ----------------------------------------------- options
        SectionCard("2. Captions & screen text") {
            val s = vm.settings
            SwitchRow("Captions dikhao", s.captionsOn) { vm.updateSettings(s.copy(captionsOn = it)) }
            if (s.captionsOn) LangPicker(s.captionLang) { vm.updateSettings(s.copy(captionLang = it)) }
            SwitchRow("On-screen text (numbers, labels, charts)", s.onScreenOn) { vm.updateSettings(s.copy(onScreenOn = it)) }
            if (s.onScreenOn) LangPicker(s.onScreenLang) { vm.updateSettings(s.copy(onScreenLang = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!s.vertical, { vm.updateSettings(s.copy(vertical = false)) }, { Text("16:9 YouTube") })
                FilterChip(s.vertical, { vm.updateSettings(s.copy(vertical = true)) }, { Text("9:16 Shorts") })
                FilterChip(s.hd1080, { vm.updateSettings(s.copy(hd1080 = !s.hd1080)) }, { Text("1080p") })
            }
        }

        // ----------------------------------------------- preview
        SectionCard("3. Preview") { PreviewPlayer(vm) }

        // ----------------------------------------------- export
        SectionCard("4. MP4 banao") {
            val prog = vm.exportProgress
            if (prog != null) {
                LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
                Text("${(prog * 100).toInt()}%  ${vm.exportStatus}", fontSize = 12.sp)
                OutlinedButton(onClick = { vm.cancelExport() }) { Text("Roko") }
            } else {
                Button(onClick = { vm.export() }, modifier = Modifier.fillMaxWidth()) { Text("🎬 Video export karo") }
                if (vm.exportStatus.isNotBlank()) Text(vm.exportStatus, fontSize = 12.sp)
                if (vm.voiceDone < vm.voiceTotal) Text("⚠️ ${vm.voiceTotal - vm.voiceDone} lines ki awaaz abhi nahi bani. Unki jagah khamoshi hogi.", fontSize = 12.sp, color = Color(0xFFE8590C))
            }
            vm.lastVideo?.let { f ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { share(ctx, f, "video/mp4") }) { Text("Share / YouTube") }
                    OutlinedButton(onClick = { open(ctx, f, "video/mp4") }) { Text("Play") }
                }
            }
        }

        // ----------------------------------------------- youtube
        SectionCard("5. YouTube details") {
            val y = p.plan.youtube
            Text(y.title, fontWeight = FontWeight.SemiBold)
            Text(y.description, fontSize = 12.sp, color = Color.DarkGray)
            Text(y.tags.joinToString(", ") { "#$it" }, fontSize = 11.sp, color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copyText(ctx, "yt", "${y.title}\n\n${y.description}\n\n${y.tags.joinToString(" ") { "#" + it.replace(" ", "") }}"); vm.toast = "Copy hua" }) { Text("Copy") }
                OutlinedButton(onClick = { copyText(ctx, "thumb", Prompts.thumbnailPrompt(p.plan)); vm.toast = "Thumbnail prompt copy hua (Gemini / ChatGPT image ke liye)" }) { Text("Thumbnail prompt") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PreviewPlayer(vm: MainViewModel) {
    var tl by remember { mutableStateOf<Timeline?>(null) }
    var renderer by remember { mutableStateOf<FrameRenderer?>(null) }
    var t by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(false) }
    val player = remember { mutableStateOf<MediaPlayer?>(null) }
    val st = vm.settings.render()

    DisposableEffect(Unit) { onDispose { player.value?.release() } }
    // settings badle to preview purana ho gaya
    LaunchedEffect(vm.settings, vm.project, vm.previewMix == null) { if (vm.previewMix == null || tl?.plan != vm.project?.plan) { playing = false; player.value?.pause() } }

    fun buildPreview(): Unit = vm.preparePreview { newTl, mix ->
        player.value?.release(); player.value = null
        tl = newTl; renderer = FrameRenderer(newTl, st); t = 0f
        mix?.let { f -> player.value = MediaPlayer().apply { setDataSource(f.absolutePath); prepare() } }
    }

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val mp = player.value
        mp?.seekTo((t * 1000).toInt()); mp?.start()
        val startT = t; val start = withFrameNanos { it }
        while (playing) {
            withFrameNanos { now ->
                t = if (mp != null && mp.isPlaying) mp.currentPosition / 1000f else startT + (now - start) / 1e9f
            }
            if (t >= (tl?.total ?: 0f)) { playing = false; t = 0f }
        }
        mp?.pause()
    }

    val r = renderer
    if (r == null || tl == null) {
        Button(enabled = !vm.preparing, onClick = { buildPreview() }) { Text(if (vm.preparing) "Taiyaar ho raha hai…" else "▶ Preview banao") }
        Text("Jo awaazein ban chuki hain wo preview mein sunai dengi.", fontSize = 11.sp, color = Color.Gray)
        return
    }
    val aspect = st.width.toFloat() / st.height
    Canvas(if (aspect >= 1f) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxWidth(0.6f).aspectRatio(aspect)) {
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            nc.save(); nc.scale(size.width / st.width, size.height / st.height)
            r.draw(nc, t)
            nc.restore()
        }
    }
    val total = tl!!.total
    Slider(t, { playing = false; t = it }, valueRange = 0f..total)
    Text("%d:%02d / %d:%02d".format((t / 60).toInt(), (t % 60).toInt(), (total / 60).toInt(), (total % 60).toInt()), fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { playing = !playing }) { Text(if (playing) "⏸ Pause" else "▶ Play") }
        OutlinedButton(enabled = !vm.preparing, onClick = { playing = false; buildPreview() }) { Text("Refresh") }
        OutlinedButton(onClick = { vm.exportThumbnail(t) }) { Text("Frame save") }
    }
}

private fun uri(ctx: android.content.Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

private fun share(ctx: android.content.Context, f: File, mime: String) {
    val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri(ctx, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "Share video"))
}

private fun open(ctx: android.content.Context, f: File, mime: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
}


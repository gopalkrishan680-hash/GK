package com.gk.toonstudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    val s = vm.settings
    var showKey by remember { mutableStateOf(false) }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) c.getString(i) else "music"
            } ?: "music"
            vm.setMusic(uri, name)
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("⚙️ Settings", fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp))

        SectionCard("Voice engine") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(s.engine == "gemini", { vm.updateSettings(s.copy(engine = "gemini")) }, { Text("Google AI Studio (best)") })
                FilterChip(s.engine == "device", { vm.updateSettings(s.copy(engine = "device")) }, { Text("Phone TTS (offline)") })
            }
            OutlinedTextField(s.apiKey, { vm.updateSettings(s.copy(apiKey = it.trim())) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Google AI Studio API key") },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") } })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { openUrl(ctx, "https://aistudio.google.com/apikey") }) { Text("Get a key") }
                OutlinedButton(enabled = s.apiKey.isNotBlank(), onClick = { vm.checkKey() }) { Text("Check key") }
            }
            OutlinedTextField(s.ttsModel, { vm.updateSettings(s.copy(ttsModel = it.trim())) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("TTS model") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("gemini-3.8-flash-tts" to "3.8 Flash (best)", "gemini-3.8-flash-lite-tts" to "3.8 Flash-Lite (cheaper)").forEach { (m, l) ->
                    FilterChip(s.ttsModel == m, { vm.updateSettings(s.copy(ttsModel = m)) }, { Text(l, fontSize = 12.sp) })
                }
            }
            if (vm.modelsFound.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
                Column { vm.modelsFound.forEach { m -> TextButton(onClick = { vm.updateSettings(s.copy(ttsModel = m)) }) { Text(m, fontSize = 12.sp) } } }
            }
            Text("Gap between requests: ${s.gapSeconds.toInt()} sec", fontSize = 13.sp)
            Slider(s.gapSeconds, { vm.updateSettings(s.copy(gapSeconds = it)) }, valueRange = 0f..65f)
            Text("Free keys have per-minute and per-day limits (see 'Rate limits' in AI Studio). 21s ≈ 3 lines/minute. Set it to 0 if billing is on. The key is stored only on this phone.",
                fontSize = 11.sp, color = Color.Gray)
        }

        SectionCard("Video") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!s.vertical, { vm.updateSettings(s.copy(vertical = false)) }, { Text("16:9") })
                FilterChip(s.vertical, { vm.updateSettings(s.copy(vertical = true)) }, { Text("9:16") })
                FilterChip(!s.hd1080, { vm.updateSettings(s.copy(hd1080 = false)) }, { Text("720p (fast)") })
                FilterChip(s.hd1080, { vm.updateSettings(s.copy(hd1080 = true)) }, { Text("1080p") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(s.fps == 24, { vm.updateSettings(s.copy(fps = 24)) }, { Text("24 fps") })
                FilterChip(s.fps == 30, { vm.updateSettings(s.copy(fps = 30)) }, { Text("30 fps") })
            }
            SwitchRow("Title card at start", s.titleCard) { vm.updateSettings(s.copy(titleCard = it)) }
            SwitchRow("Like/Subscribe at end", s.outro) { vm.updateSettings(s.copy(outro = it)) }
            SwitchRow("Sound effects (pop, whoosh)", s.sfx) { vm.updateSettings(s.copy(sfx = it)) }
            SwitchRow("Channel name watermark", s.watermark) { vm.updateSettings(s.copy(watermark = it)) }
            OutlinedTextField(s.channelName, { vm.updateSettings(s.copy(channelName = it)) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Channel name") })
        }

        SectionCard("Background music") {
            Text(if (s.musicPath != null) "🎵 ${s.musicName}" else "No music", fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickMusic.launch(arrayOf("audio/*")) }) { Text("Choose music") }
                if (s.musicPath != null) TextButton(onClick = { vm.setMusic(null, "") }) { Text("Remove") }
            }
            Text("Volume ${(s.musicVolume * 100).toInt()}%", fontSize = 13.sp)
            Slider(s.musicVolume, { vm.updateSettings(s.copy(musicVolume = it)) }, valueRange = 0f..0.4f)
            Text("Use only copyright-free music (e.g. YouTube Audio Library). Music gets quieter automatically while characters speak.", fontSize = 11.sp, color = Color.Gray)
        }
        Spacer(Modifier.height(24.dp))
    }
}

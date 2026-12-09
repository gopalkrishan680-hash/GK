package com.gk.voicetwin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.voicetwin.data.OutputItem
import com.gk.voicetwin.dsp.VoiceStyle

@Composable
fun ConvertScreen(vm: AppViewModel) {
    val v = vm.currentVoice
    var title by rememberSaveable { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Convert Voiceover", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Any voiceover → spoken in your voice. Timing stays the same, so it still matches your video.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        StepCard(null, "Target voice") {
            val ready = vm.voices.filter { it.isReady }
            if (ready.isEmpty()) {
                Text("You have no AI voice yet. Create one in the Voice tab first.", color = Warn)
                Button(onClick = { vm.tab = Tab.Voice }) { Text("Go to Voice tab") }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ready.forEach { p -> FilterChip(selected = p.id == v?.id, onClick = { vm.selectVoice(p.id) }, label = { Text(p.name) }) }
                }
                if (v != null && v.isReady) {
                    Text("Style", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (VoiceStyle.PRESETS + listOfNotNull(v.customStyle)).forEach { s ->
                            FilterChip(selected = v.styleId == s.id, onClick = { vm.selectStyle(s.id) }, label = { Text(s.name) })
                        }
                    }
                }
            }
        }

        StepCard("1", "Voiceover", "Record it here or import the audio (or video) file of your voiceover. Up to ~15 minutes.") {
            RecordImportRow(vm, RecordTarget.Voiceover, "Record voiceover")
            if (vm.voPeaks != null) {
                Waveform(vm.voPeaks, playingFile = vm.voiceoverFile)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayButton(vm.voiceoverFile, "Play (${fmtTime(vm.voDuration)})")
                }
            }
        }

        StepCard("2", "Convert to my voice") {
            OutlinedTextField(title, { title = it }, label = { Text("Title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            SwitchRow("Clean the voiceover first (recommended)", vm.cleanVoiceover) { vm.cleanVoiceover = it }
            Button(
                onClick = { vm.convert(title) },
                enabled = v?.isReady == true && vm.voPeaks != null && vm.busy == null && vm.recordingTarget == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.RecordVoiceOver, null); Spacer(Modifier.width(8.dp)); Text("Convert to ${v?.name ?: "my voice"}")
            }
            if (vm.voDuration > 0) Text(
                "Runs on your phone. Usually takes about 1-3x the audio length (${fmtTime(vm.voDuration)}). Keep the app open.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        vm.lastResult?.let { ResultCard(vm, it) }
        Spacer(Modifier.padding(30.dp))
    }
}

@Composable
fun ResultCard(vm: AppViewModel, item: OutputItem) {
    val ctx = LocalContext.current
    val v = vm.currentVoice
    StepCard("✓", "Result: ${item.title}", "Voice: ${item.voiceName} · Style: ${item.styleName} · ${fmtTime(item.durationSec)}" +
        (item.similarity?.let { " · Voice match $it%" } ?: "")) {
        Text("Compare (A/B)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayButton(item.inputFile, "Original")
            PlayButton(item.finalFile, "My voice")
        }
        Text("Try another style instantly (no re-conversion needed):", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (VoiceStyle.PRESETS + listOfNotNull(v?.customStyle)).forEach { s ->
                FilterChip(selected = item.styleName == s.name, onClick = { vm.restyle(item, s) }, label = { Text(s.name) }, enabled = vm.busy == null)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.export(item) }, enabled = vm.busy == null) {
                Icon(Icons.Default.SaveAlt, null); Spacer(Modifier.width(6.dp)); Text("Save to Music")
            }
            OutlinedButton(onClick = { ctx.startActivity(vm.shareIntent(item)) }) {
                Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Share")
            }
        }
        Text("Exported as 44.1 kHz WAV with an inaudible AI watermark. On YouTube, tick \"Altered or synthetic content\" if your video could make viewers believe something real happened that did not.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

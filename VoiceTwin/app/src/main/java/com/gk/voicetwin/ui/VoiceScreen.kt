package com.gk.voicetwin.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gk.voicetwin.dsp.VoiceStyle

const val READING_SCRIPT = "Hi, this is my real voice. I am recording this sample so the app can learn how I sound. " +
    "Sometimes I speak slowly and calmly, and sometimes I get really excited! Can you believe how simple this is? " +
    "Today I will tell you a short story about a small village, a curious child, and a very old banyan tree. " +
    "Numbers like one, two, three, four, five, and words like amazing, technology, and adventure help too. " +
    "Thank you for listening, and don't forget to like, share and subscribe."

@Composable
fun rememberMicLauncher(onGranted: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) onGranted() }
    return {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onGranted()
        else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

@Composable
fun RecordImportRow(vm: AppViewModel, target: RecordTarget, recordLabel: String) {
    val recording = vm.recordingTarget == target
    val level by vm.recorder.level.collectAsState()
    val secs by vm.recorder.seconds.collectAsState()
    val mic = rememberMicLauncher { vm.startRecording(target) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { vm.importAudio(target, it) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (recording) {
                Button(onClick = { vm.stopRecording() }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) {
                    Icon(Icons.Default.Stop, null); Spacer(Modifier.width(6.dp)); Text("Stop  ${fmtTime(secs)}")
                }
            } else {
                Button(onClick = mic, enabled = vm.recordingTarget == null && vm.busy == null) {
                    Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text(recordLabel)
                }
                OutlinedButton(onClick = { picker.launch("audio/*") }, enabled = vm.recordingTarget == null && vm.busy == null) {
                    Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(6.dp)); Text("Import file")
                }
            }
        }
        if (recording) LevelMeter(level)
    }
}

@Composable
fun VoiceScreen(vm: AppViewModel) {
    var showNew by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val v = vm.currentVoice

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Your AI Voice", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Record your voice once. VoiceTwin learns it on your phone - free, offline and private.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // Voice profiles
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.voices.take(4).forEach { p ->
                    FilterChip(selected = p.id == vm.currentVoiceId, onClick = { vm.selectVoice(p.id) },
                        label = { Text(p.name + if (p.isReady) " ✓" else "") })
                }
            }
            IconButton(onClick = { showNew = true }) { Icon(Icons.Default.Add, "New voice") }
            if (v != null) {
                IconButton(onClick = { showRename = true }) { Icon(Icons.Default.Edit, "Rename") }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
            }
        }

        if (v == null) {
            StepCard(null, "Create your first voice") {
                Text("Give it a name, then record a 1-2 minute sample.")
                Button(onClick = { showNew = true }) { Text("Create voice") }
            }
        } else {
            SampleStep(vm)
            CleanStep(vm)
            StylesStep(vm)
            BuildStep(vm)
        }
        Spacer(Modifier.padding(30.dp))
    }

    if (showNew) NameDialog("New voice", "", { showNew = false }) { vm.createVoice(it); showNew = false }
    if (showRename && v != null) NameDialog("Rename voice", v.name, { showRename = false }) { vm.renameVoice(it); showRename = false }
    if (confirmDelete && v != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete \"${v.name}\"?") },
        text = { Text("The sample and the learned voice will be removed from this phone.") },
        confirmButton = { TextButton(onClick = { vm.deleteVoice(); confirmDelete = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = { TextButton(onClick = { onOk(name.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SampleStep(vm: AppViewModel) {
    val v = vm.currentVoice ?: return
    var showScript by remember { mutableStateOf(false) }
    StepCard("1", "Voice sample", "Record 1-2 minutes in a quiet room, or import an existing clip (mp3, m4a, wav...).") {
        RecordImportRow(vm, RecordTarget.Sample, "Record sample")
        TextButton(onClick = { showScript = !showScript }) { Text(if (showScript) "Hide reading script" else "Not sure what to say? Show a reading script") }
        if (showScript) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Text(READING_SCRIPT, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (vm.rawPeaks != null) {
            Waveform(vm.rawPeaks, playingFile = v.rawFile)
            PlayButton(v.rawFile, "Play original")
        }
        vm.rawQuality?.let { QualityView(it, "Sample quality") }
    }
}

@Composable
private fun CleanStep(vm: AppViewModel) {
    val v = vm.currentVoice ?: return
    val o = vm.cleanOptions
    StepCard("2", "Clean to crystal clear", "Removes background noise, hum and long silences, and makes the volume even. Runs on your phone.") {
        LabeledSlider("Noise removal", o.noiseReduction, 0f..1f, { "${(it * 100).toInt()}%" }) { vm.cleanOptions = o.copy(noiseReduction = it) }
        SwitchRow("Remove electrical hum (50/60 Hz)", o.removeHum) { vm.cleanOptions = o.copy(removeHum = it) }
        SwitchRow("Trim silence at start/end", o.trimSilence) { vm.cleanOptions = o.copy(trimSilence = it) }
        SwitchRow("Shorten long pauses", o.shortenPauses) { vm.cleanOptions = o.copy(shortenPauses = it) }
        SwitchRow("Even out volume", o.normalize) { vm.cleanOptions = o.copy(normalize = it) }
        Button(onClick = { vm.cleanSample() }, enabled = v.rawFile.exists() && vm.busy == null) {
            Icon(Icons.Default.CleaningServices, null); Spacer(Modifier.width(6.dp)); Text(if (v.hasClean) "Clean again" else "Clean sample")
        }
        if (vm.cleanPeaks != null) {
            Waveform(vm.cleanPeaks, color = Accent2, playingFile = v.cleanFile)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayButton(v.rawFile, "Before")
                PlayButton(v.cleanFile, "After")
            }
            vm.cleanQuality?.let { QualityView(it, "After cleaning") }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StylesStep(vm: AppViewModel) {
    val v = vm.currentVoice ?: return
    @Suppress("UNUSED_VARIABLE") val version = vm.stylesVersion  // recompose when styles are regenerated
    var showCustom by remember { mutableStateOf(false) }
    val styles = VoiceStyle.PRESETS + listOfNotNull(v.customStyle)
    val generated = v.styleFile(VoiceStyle.NATURAL.id).exists()
    StepCard("3", "Voice styles", "Hear your voice in different moods and pick the one for your video. You can change it later for any output.") {
        Button(onClick = { vm.generateStyles() }, enabled = (v.rawFile.exists() || v.cleanFile.exists()) && vm.busy == null) {
            Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (generated) "Regenerate style samples" else "Generate style samples")
        }
        styles.forEach { s ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (v.styleId == s.id) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.fillMaxWidth().clickable { vm.selectStyle(s.id) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = v.styleId == s.id, onClick = { vm.selectStyle(s.id) })
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (v.styleFile(s.id).exists()) PlayButton(v.styleFile(s.id), "Play")
                }
            }
        }
        TextButton(onClick = { showCustom = !showCustom }) { Text(if (showCustom) "Hide custom mixer" else "Make my own style (custom mixer)") }
        if (showCustom) CustomStyleEditor(vm, v.customStyle ?: v.selectedStyle)
    }
}

@Composable
private fun CustomStyleEditor(vm: AppViewModel, base: VoiceStyle) {
    var pitch by remember { mutableFloatStateOf(base.pitch.toFloat()) }
    var speed by remember { mutableFloatStateOf(base.speed.toFloat()) }
    var bass by remember { mutableFloatStateOf(base.bassDb.toFloat()) }
    var presence by remember { mutableFloatStateOf(base.presenceDb.toFloat()) }
    var treble by remember { mutableFloatStateOf(base.trebleDb.toFloat()) }
    var punch by remember { mutableFloatStateOf(base.punch.toFloat()) }
    var volume by remember { mutableFloatStateOf(base.volumeDb.toFloat()) }
    var variation by remember { mutableFloatStateOf(base.variation.toFloat()) }
    fun st() = VoiceStyle("custom", "Custom", "", pitch.toDouble(), speed.toDouble(), bass.toDouble(), presence.toDouble(),
        treble.toDouble(), punch.toDouble(), volume.toDouble(), variation.toDouble())
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HorizontalDivider()
        LabeledSlider("Pitch (high / low)", pitch, -6f..6f, { "%+.1f st".format(it) }) { pitch = it }
        LabeledSlider("Thickness (bass)", bass, -10f..10f, { "%+.0f dB".format(it) }) { bass = it }
        LabeledSlider("Clarity (presence)", presence, -8f..8f, { "%+.0f dB".format(it) }) { presence = it }
        LabeledSlider("Brightness (treble)", treble, -10f..10f, { "%+.0f dB".format(it) }) { treble = it }
        LabeledSlider("Energy / punch", punch, 0f..1f, { "${(it * 100).toInt()}%" }) { punch = it }
        LabeledSlider("Speed", speed, 0.8f..1.25f, { "%.2fx".format(it) }) { speed = it }
        LabeledSlider("Volume", volume, -12f..6f, { "%+.0f dB".format(it) }) { volume = it }
        LabeledSlider("Expressiveness (AI)", variation, 0.05f..0.9f, { "${(it * 100).toInt()}%" }) { variation = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.saveCustomStyle(st(), preview = true) }, enabled = vm.busy == null) { Text("Preview & use") }
            OutlinedButton(onClick = {
                pitch = 0f; speed = 1f; bass = 0f; presence = 0f; treble = 0f; punch = 0.3f; volume = 0f; variation = 0.3f
            }) { Text("Reset") }
        }
    }
}

@Composable
private fun BuildStep(vm: AppViewModel) {
    val v = vm.currentVoice ?: return
    UpgradeVoiceCard(vm)
    StepCard("4", "Create your AI voice", "VoiceTwin learns a 'voice fingerprint' from your ${if (v.hasClean) "cleaned " else ""}sample. Takes a few seconds, fully offline.") {
        Row(Modifier.clickable { vm.setConsent(!v.consent) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = v.consent, onCheckedChange = { vm.setConsent(it) })
            Text("I confirm this is my own voice (or I have the speaker's clear permission). I will not use it to impersonate or mislead anyone.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (!vm.modelsAvailable) Text("⚠ This build does not include the AI model files. See the README to build with the model.", color = Warn)
        Button(onClick = { vm.buildVoice() }, enabled = v.consent && (v.rawFile.exists() || v.cleanFile.exists()) && vm.busy == null && vm.modelsAvailable) {
            Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (v.embedding != null) "Re-learn my voice" else "Create my AI voice")
        }
        if (v.embedding != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, null, tint = Accent2); Spacer(Modifier.width(6.dp))
            Text("Voice ready! Open the Convert tab.", color = Accent2, fontWeight = FontWeight.SemiBold)
        }
    }
}

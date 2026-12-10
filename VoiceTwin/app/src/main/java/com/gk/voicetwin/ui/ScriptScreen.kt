package com.gk.voicetwin.ui

import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gk.voicetwin.script.BaseVoices
import com.gk.voicetwin.script.Emotion
import com.gk.voicetwin.script.ScriptLanguage
import com.gk.voicetwin.script.ScriptParser

@Composable
fun ScriptScreen(vm: AppViewModel) {
    val v = vm.currentVoice
    var title by rememberSaveable { mutableStateOf("") }
    var showDict by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val segments = remember(vm.script.text, vm.emotionIntensity) { vm.segments() }
    val words = remember(vm.script.text) { ScriptParser.stripTags(vm.script.text).split(Regex("\\s+")).count { it.isNotBlank() } }
    val estSec = segments.sumOf { it.text.split(' ').size / (2.5 * it.emotion.speedAt(vm.emotionIntensity.toDouble()) * vm.scriptSpeed) + it.pauseAfter }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Script → Voiceover", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Paste your script. VoiceTwin adds emotions, acts it out and speaks it in YOUR voice - offline. You also get subtitles (.srt).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (v == null || !v.isReady) StepCard(null, "First create your AI voice") {
            Text("Record and create your voice in the My Voice tab, then come back here.", color = Warn)
            Button(onClick = { vm.tab = Tab.Voice }) { Text("Go to My Voice") }
        } else StepCard(null, "Voice: ${v.name}") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.voices.filter { it.isReady }.forEach { p ->
                    FilterChip(selected = p.id == v.id, onClick = { vm.selectVoice(p.id) }, label = { Text(p.name) })
                }
            }
            v.f0?.let { Text("Your average pitch: %.0f Hz".format(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (v != null && v.isReady) UpgradeVoiceCard(vm)
        if (!vm.ttsAvailable) Text("⚠ This build does not include the text-to-speech model.", color = Warn)

        StepCard("1", "Language & actor") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScriptLanguage.entries.forEach { l ->
                    FilterChip(selected = vm.scriptLanguage == l, onClick = { vm.setLanguage(l) }, label = { Text(l.label) })
                }
            }
            Text(vm.scriptLanguage.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Base actor - its acting is converted into YOUR voice, so pick the style you like, not the voice", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = vm.baseVoiceId == -1, onClick = { vm.setBaseVoice(-1) },
                    label = { Text("Auto (${vm.baseVoiceFor(v).label})") })
            }
            val actors = BaseVoices.forLanguage(vm.scriptLanguage, vm.showAllActors)
            actors.forEach { b ->
                val native = vm.scriptLanguage in b.languages
                Row(Modifier.fillMaxWidth().clickable { vm.setBaseVoice(b.id) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = vm.baseVoiceId == b.id, onClick = { vm.setBaseVoice(b.id) })
                    Column(Modifier.weight(1f)) {
                        Text(b.name, fontWeight = FontWeight.SemiBold)
                        Text(b.vibe + if (!native) " · speaks this language with an accent" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.previewActor(b) }, enabled = vm.busy == null && vm.ttsAvailable) {
                        Icon(Icons.Default.PlayArrow, "Preview ${b.label}")
                    }
                }
            }
            SwitchRow("Show actors from other languages", vm.showAllActors) { vm.toggleAllActors(it) }
        }

        StepCard("2", "Script", "Tip: one idea per sentence. Use ! ? and ... - the emotion director reads them.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.getText()?.text?.let { vm.updateScript(androidx.compose.ui.text.input.TextFieldValue(it)) } }) {
                    Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(6.dp)); Text("Paste")
                }
                Button(onClick = { vm.autoEmotions() }, enabled = vm.script.text.isNotBlank()) {
                    Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Auto emotions")
                }
            }
            OutlinedTextField(
                value = vm.script, onValueChange = vm::updateScript,
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 420.dp),
                placeholder = { Text("[excited] Namaste doston! Aaj ka video bahut special hai...\n[suspense] Lekin ek raaz hai... [pause 1]\n[happy] Toh chaliye shuru karte hain!") },
            )
            Text("$words words · ${segments.size} lines · about ${fmtTime(estSec)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Insert at cursor:", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Emotion.entries.forEach { e -> AssistChip(onClick = { vm.insertTag("[${e.tag}]") }, label = { Text("${e.emoji} ${e.label}") }) }
                AssistChip(onClick = { vm.insertTag("[pause 1]") }, label = { Text("⏸ Pause 1s") })
            }
            Row {
                TextButton(onClick = { showHelp = true }) { Text("How tags work") }
                TextButton(onClick = { showDict = true }) {
                    Icon(Icons.Default.Spellcheck, null); Spacer(Modifier.width(4.dp)); Text("Pronunciation fixes (${vm.pronunciations.size})")
                }
                TextButton(onClick = { vm.clearEmotions() }) { Text("Clear emotions") }
            }
        }

        if (segments.isNotEmpty()) StepCard("3", "Emotion per line", "Tap the emotion to change it. ▶ previews one line in your voice.") {
            segments.forEachIndexed { i, s -> LineRow(vm, i, s.emotion, s.text, s.pauseAfter) }
        }

        StepCard("4", "Performance") {
            LabeledSlider("Emotion strength", vm.emotionIntensity, 0f..1.5f, { "${(it * 100).toInt()}%" }) { vm.setIntensity(it) }
            LabeledSlider("Overall speed", vm.scriptSpeed, 0.75f..1.3f, { "%.2fx".format(it) }) { vm.setSpeed(it) }
            LabeledSlider("Voice pitch (deeper ↔ lighter)", vm.voicePitch, -4f..4f,
                { if (kotlin.math.abs(it) < 0.05f) "Your pitch" else "%+.1f".format(it) }) { vm.changeVoicePitch((it * 2).roundToInt() / 2f) }
            LabeledSlider("Expressiveness (melody)", vm.expressiveness, 0.8f..1.8f,
                { when { it < 1.0f -> "Flat"; it < 1.4f -> "Natural"; else -> "Dramatic" } + " ${(it * 100).toInt()}%" }) { vm.changeExpressiveness(it) }
            Text("Tip: if the voice sounds too thick, raise Voice pitch by +1 or +2. Pitch changes keep your voice's character (formant-safe).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Style (${v?.selectedStyle?.name ?: "Natural"}) from My Voice is applied on top. You can change it after generating.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        StepCard("5", "Generate") {
            OutlinedTextField(title, { title = it }, label = { Text("Title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = { vm.generateFromScript(title) },
                enabled = v?.isReady == true && segments.isNotEmpty() && vm.busy == null && vm.ttsAvailable,
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Default.RecordVoiceOver, null); Spacer(Modifier.width(8.dp)); Text("Generate voiceover in my voice") }
            Text("Runs fully on your phone. Takes roughly 1-4x the voiceover length. Keep the app open.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        vm.lastScriptResult?.let { ResultCard(vm, it) }
        Spacer(Modifier.padding(30.dp))
    }

    if (showDict) PronunciationDialog(vm) { showDict = false }
    if (showHelp) AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text("Emotion tags") },
        text = {
            Text("Put a tag before a sentence: [excited], [happy], [sad], [angry], [calm], [serious], [suspense], [whisper], [curious], [surprised], [neutral].\n\n" +
                "A tag stays active until the next tag.\n\n[pause 1.5] adds 1.5 seconds of silence. A blank line adds a paragraph pause.\n\n" +
                "\"Auto emotions\" tags every sentence for you (English, Hindi & Hinglish keywords, !, ?, ...). Then fine-tune below.")
        },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text("OK") } },
    )
}

@Composable
private fun LineRow(vm: AppViewModel, index: Int, emotion: Emotion, text: String, pause: Double) {
    var menu by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                AssistChip(onClick = { menu = true }, label = { Text("${emotion.emoji} ${emotion.label}") })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Emotion.entries.forEach { e ->
                        DropdownMenuItem(text = { Text("${e.emoji} ${e.label}") }, onClick = { menu = false; vm.setLineEmotion(index, e) })
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text("pause %.1fs".format(pause), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { vm.previewLine(index) }, enabled = vm.busy == null && vm.currentVoice?.isReady == true) {
                Icon(Icons.Default.PlayArrow, "Preview line")
            }
        }
    }
}

@Composable
private fun PronunciationDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val rows = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(vm.pronunciations); add("" to "") } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pronunciation fixes") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("If a word sounds wrong, tell the app how to say it. Example: GK → जी के, YouTube → यूट्यूब, 2k → two thousand.",
                    style = MaterialTheme.typography.bodySmall)
                rows.forEachIndexed { i, (w, s) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(w, { rows[i] = it to s }, Modifier.weight(1f), singleLine = true, label = { Text("Word") })
                        OutlinedTextField(s, { rows[i] = w to it }, Modifier.weight(1f), singleLine = true, label = { Text("Say as") })
                    }
                }
                TextButton(onClick = { rows.add("" to "") }) { Text("+ Add row") }
            }
        },
        confirmButton = { TextButton(onClick = { vm.savePronunciations(rows.toList()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

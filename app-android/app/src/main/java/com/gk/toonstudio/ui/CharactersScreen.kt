package com.gk.toonstudio.ui

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gk.toonstudio.content.PlanParser
import com.gk.toonstudio.content.Prompts
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.render.Emotions
import com.gk.toonstudio.tts.GeminiVoices

@Composable
fun CharactersScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<CharacterSpec?>(null) }
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    LazyVerticalGrid(GridCells.Adaptive(150.dp), modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(6.dp)) {
                Text("🧠 Characters", fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("These characters stay the same in every video. Tap a character to change its name or voice.", fontSize = 13.sp, color = Color.Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Button(onClick = { creating = true }) { Text("+ New character") }
                    OutlinedButton(onClick = { copyText(ctx, "characters", vm.lib.exportAll()); vm.toast = "All characters copied (backup)" }) { Text("Backup") }
                    OutlinedButton(onClick = { importing = true }) { Text("Restore") }
                }
            }
        }
        items(vm.characters, key = { it.id }) { c ->
            Column(Modifier.padding(5.dp).background(Color.White, RoundedCornerShape(16.dp)).clickable { open = c }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (c.invisible) Text("🎙️", fontSize = 60.sp, modifier = Modifier.height(130.dp).padding(top = 30.dp))
                else CharacterPreview(c, Modifier.fillMaxWidth().height(130.dp))
                Text(c.name, fontWeight = FontWeight.Bold)
                Text("🔊 ${c.voice.name}", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }

    open?.let { c -> CharacterDialog(vm, c) { open = null } }
    if (creating) NewCharacterDialog(vm) { creating = false }
    if (importing) {
        var txt by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { importing = false }, confirmButton = {
            Button(onClick = {
                runCatching { vm.lib.importAll(txt) }.onSuccess { vm.saveCharacter(vm.characters.first()); vm.toast = "$it characters restored"; importing = false }
                    .onFailure { vm.toast = "Restore fail: ${it.message}" }
            }) { Text("Restore") }
        }, text = {
            Column {
                OutlinedTextField(txt, { txt = it }, Modifier.heightIn(max = 300.dp), label = { Text("Paste backup JSON") })
                TextButton(onClick = { txt = pasteText(ctx) }) { Text("Paste from clipboard") }
            }
        })
    }
}

@Composable
private fun CharacterDialog(vm: MainViewModel, c0: CharacterSpec, close: () -> Unit) {
    var c by remember { mutableStateOf(c0) }
    var emo by remember { mutableStateOf("happy") }
    var voiceMenu by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close,
        confirmButton = { Button(onClick = { vm.saveCharacter(c); close() }) { Text("Save") } },
        dismissButton = {
            Row {
                if (!c0.builtIn) TextButton(onClick = { vm.deleteCharacter(c0.id); close() }) { Text("Delete", color = Color.Red) }
                TextButton(onClick = close) { Text("Cancel") }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!c.invisible) {
                    CharacterPreview(c, Modifier.fillMaxWidth().height(170.dp), emotion = emo, talking = true)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Emotions.all.forEach { e -> TextButton(onClick = { emo = e }) { Text(e, fontSize = 11.sp) } }
                    }
                }
                Text("id: ${c.id}", fontSize = 11.sp, color = Color.Gray)
                OutlinedTextField(c.name, { c = c.copy(name = it) }, label = { Text("Name") })
                OutlinedTextField(c.personality, { c = c.copy(personality = it) }, label = { Text("Personality (used by the AI script)") })
                OutlinedTextField(c.catchphrase, { c = c.copy(catchphrase = it) }, label = { Text("Catchphrase") })
                Spacer(Modifier.height(8.dp))
                Text("Voice (Gemini)", fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { voiceMenu = true }) { Text("🔊 ${c.voice.name}") }
                    DropdownMenu(voiceMenu, { voiceMenu = false }) {
                        GeminiVoices.all.forEach { (n, d) -> DropdownMenuItem(text = { Text("$n • $d") }, onClick = { c = c.copy(voice = c.voice.copy(name = n)); voiceMenu = false }) }
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(enabled = !vm.testingVoice, onClick = {
                        vm.testVoice(c) { f -> runCatching { MediaPlayer().apply { setDataSource(f.absolutePath); prepare(); start(); setOnCompletionListener { it.release() } } } }
                    }) { Text(if (vm.testingVoice) "…" else "▶ Listen") }
                }
                OutlinedTextField(c.voice.style, { c = c.copy(voice = c.voice.copy(style = it)) }, label = { Text("Voice style") })
                Text("Phone (offline) voice: pitch ${"%.2f".format(c.voice.pitch)}", fontSize = 12.sp)
                Slider(c.voice.pitch, { c = c.copy(voice = c.voice.copy(pitch = it)) }, valueRange = 0.6f..1.6f)
                Text("Speed ${"%.2f".format(c.voice.rate)}", fontSize = 12.sp)
                Slider(c.voice.rate, { c = c.copy(voice = c.voice.copy(rate = it)) }, valueRange = 0.7f..1.4f)
            }
        })
}

@Composable
private fun NewCharacterDialog(vm: MainViewModel, close: () -> Unit) {
    val ctx = LocalContext.current
    var idea by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf<CharacterSpec?>(null) }
    AlertDialog(onDismissRequest = close,
        confirmButton = {
            Button(enabled = parsed != null, onClick = { parsed?.let { vm.saveCharacter(it); vm.toast = "${it.name} added to library" }; close() }) { Text("Add to library") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("1. Describe the character idea", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(idea, { idea = it }, label = { Text("e.g. Samosa villain, hot and oily") })
                Button(enabled = idea.isNotBlank(), onClick = { copyText(ctx, "character prompt", Prompts.characterPrompt(idea, vm.characters)); vm.toast = "Prompt copied. Paste it into Claude (best at SVG shapes)." }) {
                    Text("Copy prompt")
                }
                OutlinedButton(enabled = idea.isNotBlank(), onClick = { shareText(ctx, Prompts.characterPrompt(idea, vm.characters)) }) { Text("Share prompt to AI app") }
                Row { TextButton(onClick = { openUrl(ctx, "https://claude.ai/new") }) { Text("Claude") }; TextButton(onClick = { openUrl(ctx, "https://gemini.google.com/app") }) { Text("Gemini") }; TextButton(onClick = { openUrl(ctx, "https://chatgpt.com/") }) { Text("ChatGPT") } }
                Spacer(Modifier.height(8.dp))
                Text("2. Paste the reply (JSON)", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(raw, { raw = it; parsed = runCatching { PlanParser.parseCharacter(it) }.getOrNull() }, Modifier.heightIn(max = 160.dp), label = { Text("JSON") })
                TextButton(onClick = { raw = pasteText(ctx); parsed = runCatching { PlanParser.parseCharacter(raw) }.getOrNull(); if (parsed == null) vm.toast = "Could not read the JSON" }) { Text("Paste from clipboard") }
                parsed?.let {
                    Text("3. Preview: ${it.name}", fontWeight = FontWeight.SemiBold)
                    CharacterPreview(it, Modifier.fillMaxWidth().height(170.dp), talking = true)
                }
            }
        })
}

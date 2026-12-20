package com.gk.toonstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.gk.toonstudio.content.Formats
import com.gk.toonstudio.content.Topics

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScriptScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("All") }
    var showPicker by remember { mutableStateOf(false) }
    var showPrompt by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("🎬 New Video", fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp))
        Text("Pick a topic + duration → copy the prompt → paste it into Claude / Gemini / ChatGPT → paste the reply in the Plan tab.",
            fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp))

        SectionCard("1. Topic") {
            val t = vm.selectedTopic
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
                .clickable { showPicker = true }.padding(12.dp)) {
                Text(if (vm.customTopic.isNotBlank()) "✍️ ${vm.customTopic}" else t?.let { "${it.emoji} ${it.title}" } ?: "Tap here to pick a topic (${Topics.all.size}+ topics)",
                    fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showPicker = true }) { Icon(Icons.Filled.Search, null); Spacer(Modifier.width(4.dp)); Text("Topics") }
                OutlinedButton(onClick = { vm.surpriseMe() }) { Icon(Icons.Filled.Casino, null); Spacer(Modifier.width(4.dp)); Text("Surprise me") }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(vm.customTopic, { vm.customTopic = it }, Modifier.fillMaxWidth(),
                label = { Text("Or type your own topic (optional)") }, singleLine = true)
        }

        SectionCard("2. Duration") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Topics.durations.forEachIndexed { i, d ->
                    FilterChip(selected = vm.durationIdx == i, onClick = { vm.durationIdx = i }, label = { Text(d.label) })
                }
            }
            val (w, l, s) = com.gk.toonstudio.content.Prompts.budget(Topics.durations[vm.durationIdx].seconds)
            Text("≈ $w words • $l lines • $s scenes" + if (Topics.durations[vm.durationIdx].shorts) " • 9:16 vertical" else " • 16:9",
                fontSize = 12.sp, color = Color.Gray)
        }

        SectionCard("3. Story style (something new every time)") {
            var open by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
                OutlinedTextField(Formats.all[vm.formatIdx].name, {}, readOnly = true, label = { Text("Story format") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                    modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    Formats.all.forEachIndexed { i, f ->
                        DropdownMenuItem(text = { Column { Text(f.name, fontWeight = FontWeight.SemiBold); Text(f.howTo, fontSize = 11.sp, color = Color.Gray) } },
                            onClick = { vm.formatIdx = i; open = false })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("🎲 Twist: ${vm.twist}", fontSize = 13.sp)
            Text("😄 Humour: ${vm.humour}", fontSize = 13.sp)
            TextButton(onClick = { vm.rerollTwist() }) { Text("New twist") }
        }

        SectionCard("4. Voice language") {
            Row {
                listOf("hinglish" to "Hinglish", "hindi" to "Hindi", "english" to "English").forEach { (k, l) ->
                    FilterChip(selected = vm.voiceLang == k, onClick = { vm.voiceLang = k }, label = { Text(l) })
                    Spacer(Modifier.width(6.dp))
                }
            }
            Text("Caption and on-screen text languages are chosen separately in the Studio tab (the plan comes in all three languages).",
                fontSize = 12.sp, color = Color.Gray)
            OutlinedTextField(vm.extraNotes, { vm.extraNotes = it }, Modifier.fillMaxWidth().padding(top = 6.dp),
                label = { Text("Extra notes (optional), e.g. 'Make Cheeni Seth the villain'") })
        }

        SectionCard("5. Copy the prompt") {
            val ready = vm.topicTitle().isNotBlank()
            // topic na ho to button dabane par batao aur list kholo (pehle button bina bataye band rehta tha)
            fun needTopic(): Boolean {
                if (ready) return false
                vm.toast = "Pick a topic first (or type your own)"; showPicker = true; return true
            }
            if (!ready) Text("⬆️ Pick a topic in step 1 first", fontSize = 13.sp, color = Color(0xFFE8590C))
            Button(onClick = {
                if (!needTopic()) vm.toast = if (copyText(ctx, "plan prompt", vm.buildPrompt())) "Prompt copied! Now paste it into the AI." else "Copy failed. Use Share instead."
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Copy prompt") }
            OutlinedButton(onClick = { if (!needTopic()) shareText(ctx, vm.buildPrompt()) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Share prompt to Claude / Gemini / ChatGPT app")
            }
            TextButton(onClick = { if (!needTopic()) showPrompt = true }) { Text("View prompt") }
            Text("After copying, open:", fontSize = 12.sp, color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { openUrl(ctx, "https://claude.ai/new") }) { Text("Claude") }
                OutlinedButton(onClick = { openUrl(ctx, "https://gemini.google.com/app") }) { Text("Gemini") }
                OutlinedButton(onClick = { openUrl(ctx, "https://chatgpt.com/") }) { Text("ChatGPT") }
            }
            Spacer(Modifier.height(6.dp))
            Button(onClick = { vm.tab = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Got the reply → paste plan") }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showPicker) TopicPicker(vm, query, { query = it }, cat, { cat = it }) { showPicker = false }
    if (showPrompt) {
        val prompt = remember { vm.buildPrompt() }
        AlertDialog(onDismissRequest = { showPrompt = false },
            confirmButton = {
                TextButton(onClick = { vm.toast = if (copyText(ctx, "plan prompt", prompt)) "Copied" else "Copy failed. Use Share."; showPrompt = false }) { Text("Copy") }
            },
            dismissButton = { TextButton(onClick = { shareText(ctx, prompt); showPrompt = false }) { Text("Share") } },
            text = {
                // long-press karke khud bhi select/copy kar sakte ho
                SelectionContainer {
                    Text(prompt, fontSize = 11.sp, modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()))
                }
            })
    }
}

@Composable
private fun TopicPicker(vm: MainViewModel, query: String, onQuery: (String) -> Unit, cat: String, onCat: (String) -> Unit, close: () -> Unit) {
    val list = remember(query, cat) {
        Topics.all.filter { (cat == "All" || it.category == cat) && (query.isBlank() || it.title.contains(query, true)) }
    }
    AlertDialog(onDismissRequest = close, confirmButton = { TextButton(onClick = close) { Text("Close") } }, text = {
        Column {
            OutlinedTextField(query, onQuery, Modifier.fillMaxWidth(), label = { Text("Search (e.g. sugar, sleep, samosa)") }, singleLine = true)
            LazyRow(Modifier.padding(vertical = 6.dp)) {
                items(Topics.categories) { c ->
                    FilterChip(selected = cat == c, onClick = { onCat(c) }, label = { Text(c) }, modifier = Modifier.padding(end = 6.dp))
                }
            }
            Text("${list.size} topics • ✅ = already made", fontSize = 12.sp, color = Color.Gray)
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(list, key = { it.id }) { t ->
                    val used = t.id in vm.usedTopics
                    Row(Modifier.fillMaxWidth().clickable { vm.selectedTopic = t; vm.customTopic = ""; close() }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(t.emoji, fontSize = 18.sp); Spacer(Modifier.width(8.dp))
                        Text(t.title, Modifier.weight(1f), color = if (used) Color.Gray else Color.Unspecified)
                        if (used) Text("✅")
                    }
                }
            }
        }
    })
}

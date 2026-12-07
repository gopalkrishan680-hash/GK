package com.gk.drawai.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gk.drawai.data.ImageProviderType
import com.gk.drawai.model.Project
import com.gk.drawai.model.formatMs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    var toDelete by remember { mutableStateOf<Project?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Draw Studio", fontWeight = FontWeight.Bold) },
                actions = { IconButton(onClick = { vm.screen = Screen.Settings }) { Icon(Icons.Default.Settings, "Settings") } }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { vm.newProject() },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New video") }
            )
        }
    ) { pad ->
        if (vm.projects.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🎨", style = MaterialTheme.typography.displayMedium)
                    Spacer(Modifier.height(12.dp))
                    Text("Give a script + voiceover.", style = MaterialTheme.typography.titleMedium)
                    Text("AI makes colour images and draws them", style = MaterialTheme.typography.titleMedium)
                    Text("in sync with your voice — no hand.", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Text("Tap 'New video' to start", color = MaterialTheme.colorScheme.primary)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                items(vm.projects, key = { it.id }) { p ->
                    Card(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { vm.open(p) },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val first = p.scenes.firstOrNull { it.imageFile != null }?.imageFile
                            Box(Modifier.size(96.dp, 54.dp)) {
                                if (first != null) Thumb(vm.store.file(p, first), vm.imageVersion, Modifier.fillMaxSize(), ContentScale.Crop)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, fontWeight = FontWeight.SemiBold)
                                val imgs = p.scenes.count { it.imageFile != null }
                                Text(
                                    "${p.scenes.size} scenes · $imgs images · ${formatMs(p.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(p.updatedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            IconButton(onClick = { vm.duplicate(p) }) { Icon(Icons.Default.Share, "Copy") }
                            IconButton(onClick = { toDelete = p }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete project?") },
            text = { Text("\"${p.name}\" and all its images will be removed.") },
            confirmButton = { TextButton(onClick = { vm.delete(p); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s = vm.settings
    var provider by remember { mutableStateOf(s.provider) }
    var geminiKey by remember { mutableStateOf(s.geminiKey) }
    var geminiText by remember { mutableStateOf(s.geminiTextModel) }
    var geminiImage by remember { mutableStateOf(s.geminiImageModel) }
    var openaiKey by remember { mutableStateOf(s.openaiKey) }
    var openaiBase by remember { mutableStateOf(s.openaiBase) }
    var openaiImage by remember { mutableStateOf(s.openaiImageModel) }
    var openaiText by remember { mutableStateOf(s.openaiTextModel) }
    var polModel by remember { mutableStateOf(s.pollinationsModel) }
    var polToken by remember { mutableStateOf(s.pollinationsToken) }

    fun saveAndBack() {
        s.provider = provider
        s.geminiKey = geminiKey; s.geminiTextModel = geminiText; s.geminiImageModel = geminiImage
        s.openaiKey = openaiKey; s.openaiBase = openaiBase; s.openaiImageModel = openaiImage; s.openaiTextModel = openaiText
        s.pollinationsModel = polModel; s.pollinationsToken = polToken
        vm.message = "Settings saved"
        vm.screen = if (vm.project != null) Screen.Editor else Screen.Home
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = { IconButton(onClick = { saveAndBack() }) { Icon(Icons.Default.ArrowBack, "Back") } },
            actions = { TextButton(onClick = { saveAndBack() }) { Text("Save") } }
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Image generator", style = MaterialTheme.typography.titleMedium)
            Text(
                "No key at all? You can still make images: in the editor tap 'Copy prompt', make the image in the ChatGPT or Gemini app, then 'Paste' it.",
                style = MaterialTheme.typography.bodySmall
            )
            ImageProviderType.entries.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().selectable(provider == t) { provider = t },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = provider == t, onClick = { provider = t })
                    Text(t.label)
                }
            }
            HorizontalDivider()
            Text("Google Gemini", style = MaterialTheme.typography.titleMedium)
            Text(
                "Get a key at aistudio.google.com → Get API key. With a Gemini key, Smart Prompts and AI Sync work best. Image generation may need a paid plan.",
                style = MaterialTheme.typography.bodySmall
            )
            KeyField("Gemini API key", geminiKey) { geminiKey = it }
            OutlinedTextField(geminiImage, { geminiImage = it }, label = { Text("Image model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(geminiText, { geminiText = it }, label = { Text("Text/Audio model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            HorizontalDivider()
            Text("OpenAI (or any OpenAI-compatible API)", style = MaterialTheme.typography.titleMedium)
            KeyField("API key", openaiKey) { openaiKey = it }
            OutlinedTextField(openaiBase, { openaiBase = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(openaiImage, { openaiImage = it }, label = { Text("Image model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(openaiText, { openaiText = it }, label = { Text("Text model (for prompts)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            HorizontalDivider()
            Text("Pollinations", style = MaterialTheme.typography.titleMedium)
            Text("Pollinations now needs a key: sign in free at enter.pollinations.ai and create a secret key (sk_…). Without a key the old free server is tried, but it often fails.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(polModel, { polModel = it }, label = { Text("Model (empty = default)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            KeyField("Pollinations key (sk_…)", polToken) { polToken = it }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun KeyField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
    )
}

package com.gk.drawai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.gk.drawai.model.ART_STYLES
import com.gk.drawai.model.Aspect
import com.gk.drawai.model.RevealStyle
import com.gk.drawai.model.Scene
import com.gk.drawai.model.formatMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun Thumb(file: File, version: Int, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val bmp by produceState<android.graphics.Bitmap?>(null, file.path, version) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(file.path, o)
            }.getOrNull()
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = scale) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: MainViewModel) {
    val p = vm.project ?: return
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }
    // Keep the screen on during long tasks (export)
    val view = LocalView.current
    LaunchedEffect(vm.busy) { view.keepScreenOn = vm.busy != null }

    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(vm::importAudio) }
    val pickSrt = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(vm::importSrt) }
    val pickScript = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(vm::importScript) }
    var pickTarget by remember { mutableStateOf<ImageTarget?>(null) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val t = pickTarget
        if (uri != null && t != null) vm.pickedImage(t, uri)
        pickTarget = null
    }
    val openGallery: (ImageTarget) -> Unit = { t ->
        pickTarget = t
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    var confirmRebuild by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.closeEditor() }) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { vm.flushSave(); vm.screen = Screen.Player }) { Icon(Icons.Default.PlayArrow, "Preview") }
                    IconButton(onClick = { vm.screen = Screen.Settings }) { Icon(Icons.Default.Settings, "Settings") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = { BusyBar(vm) }
    ) { pad ->
      Column(Modifier.fillMaxSize().padding(pad)) {
        ScrollableTabRow(selectedTabIndex = vm.tab, edgePadding = 8.dp) {
            EDITOR_TABS.forEachIndexed { i, t ->
                Tab(selected = vm.tab == i, onClick = { vm.flushSave(); vm.tab = i }, text = { Text(t) })
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          when (vm.tab) {
            0 -> {
            item {
                Section("Script") {
                    OutlinedTextField(p.name, { v -> vm.update { it.copy(name = v) } }, label = { Text("Video name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        p.script, { v -> vm.update { it.copy(script = v) } },
                        label = { Text("Paste your script here (any language)") },
                        minLines = 5, maxLines = 12, modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { pickScript.launch("text/*") }) { Text("📄 Load script from .txt file") }
                }
            }
            nextButton(vm, "Next: Voice")
            }
            1 -> {
            item {
                Section("Voiceover & auto-sync") {
                    Text(
                        if (p.audioFile != null) "🎙️ ${p.audioName} · ${formatMs(p.audioDurationMs)}" else "No voiceover yet",
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { pickAudio.launch("audio/*") }) { Text(if (p.audioFile == null) "Choose voiceover" else "Change") }
                        OutlinedButton(onClick = { pickSrt.launch("*/*") }) { Text("SRT (optional)") }
                        OutlinedButton(onClick = { vm.aiSync() }) { Text("✨ AI Sync") }
                    }
                    val syncText = when {
                        p.syncMode == "srt" && p.hasSrt -> "⏱️ Synced from SRT · ${p.cues.size} lines"
                        p.syncMode == "ai" && p.hasSrt -> "✨ Synced by AI (Gemini) · ${p.cues.size} lines"
                        p.syncMode == "auto" -> "✅ Auto-synced offline · ${p.cues.size} lines matched to voiceover pauses"
                        p.audioFile != null -> "Auto-sync ON — tap 'Create scenes' and it syncs to the voiceover"
                        else -> "Add a voiceover — it will sync automatically (offline)"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(syncText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        if (p.hasSrt) TextButton(onClick = { vm.clearSrt() }) { Text("Back to auto-sync") }
                    }
                    Text(
                        "The app listens to your voiceover on the phone (no internet) and times every line automatically. " +
                            "Changed the script? Tap 'Create scenes' again. SRT / AI Sync are optional extras.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            nextButton(vm, "Next: Style")
            }
            2 -> {
            item { BoardSection(vm) }
            item {
                Section("Look") {
                    Label("Video size")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Aspect.entries.forEach { a ->
                            FilterChip(p.aspect == a, { vm.update(true) { it.copy(aspect = a) } }, label = { Text(a.label) })
                        }
                    }
                    Label("Art style")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ART_STYLES.forEachIndexed { i, st ->
                            FilterChip(p.styleIndex == i, { vm.update(true) { it.copy(styleIndex = i) } }, label = { Text(st.name) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        p.characterNotes, { v -> vm.update { it.copy(characterNotes = v) } },
                        label = { Text("Characters (kept the same in every image)") },
                        placeholder = { Text("Rohan: 12-year-old boy, blue t-shirt, short black hair. Mom: red saree…") },
                        minLines = 2, modifier = Modifier.fillMaxWidth()
                    )
                    Label("Drawing animation")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RevealStyle.entries.forEach { r ->
                            FilterChip(p.reveal == r, { vm.update(true) { it.copy(reveal = r) } }, label = { Text(r.label) })
                        }
                    }
                    Label("Seconds per image: ${p.secondsPerImage}s")
                    Slider(
                        p.secondsPerImage.toFloat(), { v -> vm.update { it.copy(secondsPerImage = v.toInt()) } },
                        valueRange = 3f..15f, steps = 11
                    )
                    Label("Sketch speed: ${(p.sketchPortion * 100).toInt()}% of each scene draws the lines")
                    Slider(p.sketchPortion, { v -> vm.update { it.copy(sketchPortion = v) } }, valueRange = 0.25f..0.75f)
                    SwitchRow("Show subtitles", p.showCaptions) { v -> vm.update(true) { it.copy(showCaptions = v) } }
                    SwitchRow("1080p export (slower than 720p)", p.hd1080) { v -> vm.update(true) { it.copy(hd1080 = v) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("FPS", Modifier.weight(1f))
                        listOf(24, 30).forEach { f ->
                            FilterChip(p.fps == f, { vm.update(true) { it.copy(fps = f) } }, label = { Text("$f") }, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
            nextButton(vm, "Next: Scenes")
            }
            3 -> {
            item {
                Section("Scenes & AI images") {
                    SwitchRow("2x2 grid mode — 4 scenes in one image (faster, same-looking characters)", p.gridMode) { v ->
                        vm.update(true) { it.copy(gridMode = v) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (p.scenes.any { it.imageFile != null }) confirmRebuild = true else vm.buildScenes() }) { Text("🎬 Create scenes") }
                        FilledTonalButton(onClick = { vm.smartPrompts() }) { Text("✨ Smart prompts") }
                        FilledTonalButton(onClick = { vm.generateAll(onlyMissing = true) }) { Text("🎨 Generate images") }
                        OutlinedButton(onClick = { vm.generateAll(onlyMissing = false) }) { Text("Redo all") }
                        if (p.gridMode && p.scenes.isNotEmpty()) OutlinedButton(onClick = { vm.copyToClipboard("All grid prompts", vm.allGridPrompts()) }) { Text("📋 Copy all grid prompts") }
                    }
                    if (p.scenes.isNotEmpty()) {
                        Text(
                            "${p.scenes.size} scenes · ${p.scenes.count { it.imageFile != null }} images ready" +
                                if (p.gridMode) " · ${vm.gridCount(p)} grids" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No API key? Tap 'Copy prompt' → paste it in the ChatGPT or Gemini app → long-press the image they make → Copy " +
                            "(or Share → AI Draw Studio) → come back and tap 'Paste'. Grid images are cut into 4 scenes automatically.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            if (vm.sharedImage != null) item {
                Card(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("📥 Shared image received. Tap 'Use shared image' on a grid or scene below.", Modifier.weight(1f))
                        TextButton(onClick = { vm.dismissShared() }) { Text("Dismiss") }
                    }
                }
            }
            if (p.gridMode) {
                for (g in 0 until vm.gridCount(p)) {
                    item(key = "grid_$g") { GridCard(vm, g, ctx, openGallery) }
                    val scenes = vm.gridScenes(p, g)
                    items(scenes, key = { it.id }) { s ->
                        SceneCard(vm, p.scenes.indexOf(s), s, p.aspect, ctx, compact = true, openGallery)
                    }
                }
            } else {
                items(p.scenes, key = { it.id }) { s ->
                    SceneCard(vm, p.scenes.indexOf(s), s, p.aspect, ctx, compact = false, openGallery)
                }
            }
            nextButton(vm, "Next: Video")
            }
            4 -> {
            item {
                Section("Video") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.flushSave(); vm.screen = Screen.Player }, modifier = Modifier.weight(1f)) { Text("▶ Preview") }
                        Button(onClick = { vm.export() }, modifier = Modifier.weight(1f)) { Text("⬇ Export MP4") }
                    }
                    vm.exportResult?.let { r ->
                        Spacer(Modifier.height(8.dp))
                        Text(r.savedTo?.let { "Saved: $it" } ?: "Video is ready", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = {
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", r.file)
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(i, "Share video"))
                        }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Share (YouTube / WhatsApp…)") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${p.scenes.size} scenes on ${(p.scenes.size + p.perBoard - 1) / p.perBoard} boards · ${formatMs(p.totalDurationMs)} · " +
                            "${p.aspect.videoSize(p.hd1080).let { "${it.first}x${it.second}" }} · ${p.fps} fps",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            nextButton(vm, "Next: YouTube Kit")
            }
            else -> youTubeTab(vm, ctx)
          }
            item { Spacer(Modifier.height(60.dp)) }
        }
      }
    }

    if (confirmRebuild) {
        AlertDialog(
            onDismissRequest = { confirmRebuild = false },
            title = { Text("Re-create scenes?") },
            text = { Text("Scenes whose text stays the same keep their images; the rest are re-created.") },
            confirmButton = { TextButton(onClick = { confirmRebuild = false; vm.buildScenes() }) { Text("Yes") } },
            dismissButton = { TextButton(onClick = { confirmRebuild = false }) { Text("No") } }
        )
    }
}

val EDITOR_TABS = listOf("📝 Script", "🎙 Voice", "🎨 Style", "🖼 Scenes", "🎬 Video", "▶ YouTube Kit")

private fun androidx.compose.foundation.lazy.LazyListScope.nextButton(vm: MainViewModel, label: String) {
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { vm.flushSave(); vm.tab++ }) { Text("$label →") }
        }
    }
}

fun shareFile(ctx: Context, file: java.io.File, mime: String, title: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val i = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(i, title))
}

/** Board settings + a little picture of the board layout. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardSection(vm: MainViewModel) {
    val p = vm.project ?: return
    Section("Board") {
        Text(
            "A board holds several scenes. Each scene is drawn in its own spot exactly when its line is spoken, " +
                "earlier scenes stay on the board, then the next board comes in.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        Label("Scenes per board")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..4).forEach { n ->
                FilterChip(p.perBoard == n, { vm.update(true) { it.copy(scenesPerBoard = n) } }, label = { Text(if (n == 1) "1 (full screen)" else "$n") })
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoardPreview(p, Modifier.fillMaxWidth(if (p.aspect == Aspect.PORTRAIT) 0.4f else 0.8f))
        }
        Text(
            "Images are made in ${p.imageAspect.ratio} shape to fit the board spots.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = 6.dp)
        )
        Label("Next board comes in with")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.gk.drawai.model.BoardTransition.entries.forEach { t ->
                FilterChip(p.boardTransition == t, { vm.update(true) { it.copy(boardTransition = t) } }, label = { Text(t.label) })
            }
        }
        if (p.perBoard > 1) SwitchRow("Draw a frame around each scene", p.panelFrames) { v -> vm.update(true) { it.copy(panelFrames = v) } }
    }
}

@Composable
private fun BoardPreview(p: com.gk.drawai.model.Project, modifier: Modifier) {
    val (w, h) = p.aspect.videoSize(false)
    val slots = com.gk.drawai.model.BoardLayout.slots(p.perBoard, w, h)
    val paper = androidx.compose.ui.graphics.Color(0xFFFDFBF5)
    val box = MaterialTheme.colorScheme.primary
    Box(modifier.aspectRatio(p.aspect.widthOverHeight).clip(RoundedCornerShape(8.dp)).background(paper)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            slots.forEach { sl ->
                drawRoundRect(
                    box.copy(alpha = 0.18f),
                    topLeft = androidx.compose.ui.geometry.Offset(sl.x * size.width, sl.y * size.height),
                    size = androidx.compose.ui.geometry.Size(sl.w * size.width, sl.h * size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                )
            }
        }
        slots.forEachIndexed { i, sl ->
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.BiasAlignment(sl.x * 2 + sl.w - 1, sl.y * 2 + sl.h - 1)
            ) {
                Text("${i + 1}", fontWeight = FontWeight.Bold, color = box)
            }
        }
    }
}

private fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun SwitchRow(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
private fun BusyBar(vm: MainViewModel) {
    val b = vm.busy ?: return
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                TextButton(onClick = { vm.cancel() }) { Text("Cancel") }
            }
            val pr = vm.progress
            if (pr != null) LinearProgressIndicator(progress = { pr }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Label(t: String) {
    Text(t, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun StatusLine(status: String?) {
    if (status == null) return
    Text(
        status, style = MaterialTheme.typography.bodySmall,
        color = if (status.startsWith("Error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    )
}

/** Shared action buttons: copy prompt, open ChatGPT/Gemini, paste, gallery, shared image. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImageActions(
    vm: MainViewModel, ctx: Context, target: ImageTarget, prompt: () -> String,
    openGallery: (ImageTarget) -> Unit, generate: () -> Unit, generating: Boolean, label: String,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(onClick = generate, enabled = !generating) { Text("🎨 Generate") }
        OutlinedButton(onClick = { vm.pasteImage(target) }) { Text("📋 Paste") }
        OutlinedButton(onClick = { openGallery(target) }) { Text("🖼 Gallery") }
        if (vm.sharedImage != null) Button(onClick = { vm.useSharedImage(target) }) { Text("📥 Use shared image") }
        TextButton(onClick = { vm.copyToClipboard(label, prompt()) }) { Text("Copy prompt") }
        TextButton(onClick = { vm.copyToClipboard(label, prompt()); openUrl(ctx, "https://chatgpt.com/") }) { Text("Copy → ChatGPT") }
        TextButton(onClick = { vm.copyToClipboard(label, prompt()); openUrl(ctx, "https://gemini.google.com/app") }) { Text("Copy → Gemini") }
    }
}

@Composable
private fun GridCard(vm: MainViewModel, g: Int, ctx: Context, openGallery: (ImageTarget) -> Unit) {
    val p = vm.project ?: return
    val scenes = vm.gridScenes(p, g)
    val status = vm.sceneStatus[gridKey(g)]
    val generating = status != null && !status.startsWith("Error")
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Grid ${g + 1} · scenes ${g * GRID_SIZE + 1}–${g * GRID_SIZE + scenes.size}",
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth(if (p.aspect == Aspect.PORTRAIT) 0.6f else 1f).align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in 0..1) {
                            val s = scenes.getOrNull(r * 2 + c)
                            Box(
                                Modifier.weight(1f).aspectRatio(p.aspect.widthOverHeight).clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (s?.imageFile != null) Thumb(vm.store.file(p, s.imageFile), vm.imageVersion, Modifier.fillMaxSize())
                                else Text(if (s == null) "—" else "${r * 2 + c + 1}", color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
                if (generating) CircularProgressIndicator()
            }
            StatusLine(status)
            Spacer(Modifier.height(4.dp))
            ImageActions(
                vm, ctx, ImageTarget.GridTarget(g), { vm.gridPrompt(g) }, openGallery,
                generate = { vm.generateGrid(g) }, generating = generating, label = "Grid ${g + 1} prompt"
            )
        }
    }
}

@Composable
private fun SceneCard(
    vm: MainViewModel, index: Int, s: Scene, aspect: Aspect, ctx: Context, compact: Boolean,
    openGallery: (ImageTarget) -> Unit,
) {
    val p = vm.project ?: return
    val status = vm.sceneStatus[s.id]
    val generating = status != null && !status.startsWith("Error")
    var showPrompt by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(!compact) }
    Card(Modifier.fillMaxWidth().padding(start = if (compact) 12.dp else 0.dp), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scene ${index + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${formatMs(s.startMs)} – ${formatMs(s.endMs)}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.width(if (aspect == Aspect.PORTRAIT) 72.dp else 128.dp)
                        .aspectRatio(aspect.widthOverHeight)
                        .clip(RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (s.imageFile != null) Thumb(vm.store.file(p, s.imageFile), vm.imageVersion, Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Text("No image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (generating) CircularProgressIndicator()
                }
                Spacer(Modifier.width(10.dp))
                Text("🗣️ ${s.text}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            StatusLine(status)
            if (showPrompt || s.prompt.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    s.prompt, { v -> vm.updateScene(s.id) { it.copy(prompt = v) } },
                    label = { Text("Image prompt (empty = use the script text)") },
                    minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth()
                )
            }
            if (showActions) ImageActions(
                vm, ctx, ImageTarget.SceneTarget(s.id), { vm.scenePrompt(s.id) }, openGallery,
                generate = { vm.generateScene(s.id) }, generating = generating, label = "Scene ${index + 1} prompt"
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (compact) TextButton(onClick = { showActions = !showActions }) { Text(if (showActions) "Less" else "Image…") }
                TextButton(onClick = { showPrompt = !showPrompt }) { Text("Prompt") }
                TextButton(onClick = { vm.splitScene(s.id) }) { Text("Split") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.deleteScene(s.id) }) { Icon(Icons.Default.Delete, "Delete") }
            }
            if (index > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Move start:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.shiftSceneStart(s.id, -250) }) { Text("◀ 0.25s") }
                TextButton(onClick = { vm.shiftSceneStart(s.id, 250) }) { Text("0.25s ▶") }
            }
        }
    }
}

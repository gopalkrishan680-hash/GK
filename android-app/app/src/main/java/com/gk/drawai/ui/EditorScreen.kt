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
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt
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
import com.gk.drawai.model.Scene
import com.gk.drawai.model.formatMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun Thumb(file: File, version: Int, modifier: Modifier, scale: ContentScale = ContentScale.Crop, cutout: Boolean = false) {
    val bmp by produceState<android.graphics.Bitmap?>(null, file.path, version, cutout) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                val b = BitmapFactory.decodeFile(file.path, o)
                // Show what the board will show: the subject cut out of its background
                if (cutout && b != null) com.gk.drawai.draw.Cutout.process(b).bitmap else b
            }.getOrNull()
        }
    }
    Box(modifier.background(if (cutout) androidx.compose.ui.graphics.Color(0xFFFDFBF5) else MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (cutout) ContentScale.Fit else scale) }
    }
}

/** Board number (1-based) of every scene, as the board planner will place them. */
fun boardNumbers(p: com.gk.drawai.model.Project): IntArray {
    val out = IntArray(p.scenes.size)
    com.gk.drawai.board.BoardPlanner.plan(p, p.aspect.widthOverHeight).forEach { b ->
        b.items.forEach { out[it.scene] = b.index + 1 }
    }
    return out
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
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(vm::importMusic) }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::importLogo) }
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
            if (p.script.isNotBlank()) item { TextPlanCard(vm, ctx) }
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
            item { FillSection(vm) }
            item { TextSection(vm) }
            item { MusicSection(vm) { pickMusic.launch("audio/*") } }
            item { LookSection(vm) }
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
                    Label("Longest time on one visual: ${p.secondsPerImage}s")
                    Text(
                        "Every sentence gets its own visual. Longer lines and lists (a, b and c) are split into " +
                            "several visuals. Tap 'Create scenes' again after changing this.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                    Slider(
                        p.secondsPerImage.toFloat(), { v -> vm.update { it.copy(secondsPerImage = v.toInt()) } },
                        valueRange = 3f..12f, steps = 8
                    )
                    Label("Sketch speed: ${(p.sketchPortion * 100).toInt()}% of each scene draws the lines")
                    Slider(p.sketchPortion, { v -> vm.update { it.copy(sketchPortion = v) } }, valueRange = 0.25f..0.75f)
                    SwitchRow("Show subtitles", p.showCaptions) { v -> vm.update(true) { it.copy(showCaptions = v) } }
                    SwitchRow("End card (title or logo + Like & Subscribe)", p.outro) { v -> vm.update(true) { it.copy(outro = v) } }
                    if (p.outro) {
                        OutlinedTextField(
                            p.outroText, { v -> vm.update { it.copy(outroText = v) } },
                            label = { Text("End card button text") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        LogoRow(vm, p) { pickLogo.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    }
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
                    SwitchRow("Grid mode — several scenes in one image (faster, same-looking characters)", p.gridMode) { v ->
                        vm.update(true) { it.copy(gridMode = v) }
                    }
                    if (p.gridMode) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            com.gk.drawai.model.GridLayout.entries.forEach { gl ->
                                FilterChip(p.gridLayout == gl, { vm.update(true) { it.copy(gridLayout = gl) } }, label = { Text(gl.label) })
                            }
                        }
                        if (p.gridLayout == com.gk.drawai.model.GridLayout.G3x3) Text(
                            "3x3 = 9 small panels per image: fewer images to make, but each picture has less detail.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                        )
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
                            "(or Share → AI Draw Studio) → come back and tap 'Paste'. Grid images are cut into their scenes automatically.",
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
            val boardNo = boardNumbers(p)
            val autoTexts = com.gk.drawai.board.TextPicker.plan(p.copy(scenes = p.scenes.map { it.copy(onText = null) }))
            val fillIds = com.gk.drawai.draw.FillStyles.forProject(p)
            if (p.gridMode) {
                for (g in 0 until vm.gridCount(p)) {
                    item(key = "grid_$g") { GridCard(vm, g, ctx, openGallery) }
                    val scenes = vm.gridScenes(p, g)
                    items(scenes, key = { it.id }) { s ->
                        val i = p.scenes.indexOf(s)
                        SceneCard(vm, i, s, p.imageAspect, ctx, compact = true, openGallery, boardNo.getOrElse(i) { 0 }, autoTexts.getOrNull(i), fillIds.getOrElse(i) { 0 })
                    }
                }
            } else {
                items(p.scenes, key = { it.id }) { s ->
                    val i = p.scenes.indexOf(s)
                    SceneCard(vm, i, s, p.imageAspect, ctx, compact = false, openGallery, boardNo.getOrElse(i) { 0 }, autoTexts.getOrNull(i), fillIds.getOrElse(i) { 0 })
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
                        "${p.scenes.size} scenes on ${boardNumbers(p).maxOrNull() ?: 0} boards · ${formatMs(p.totalDurationMs)} · " +
                            "${p.aspect.videoSize(p.hd1080).let { "${it.first}x${it.second}" }} · ${p.fps} fps",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                    )
                    TextButton(onClick = { vm.srtFile()?.let { shareFile(ctx, it, "application/x-subrip", "Share subtitles") } }) {
                        Text("Download subtitles (SRT)")
                    }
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

/** Board settings + little pictures of how the first boards will look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardSection(vm: MainViewModel) {
    val p = vm.project ?: return
    val free = p.boardMode == com.gk.drawai.model.BoardMode.FREE
    Section("Board") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.gk.drawai.model.BoardMode.entries.forEach { m ->
                FilterChip(p.boardMode == m, { vm.update(true) { it.copy(boardMode = m) } }, label = { Text(m.label) })
            }
        }
        Text(
            if (free) "Like VideoScribe: visuals appear anywhere on the board, each exactly when its line is spoken. " +
                "The number of visuals per board follows your script (a new paragraph starts a new board), " +
                "and every board gets a different layout."
            else "Every scene fills the whole screen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        if (free) {
            Label("Most visuals on one board: ${p.maxPerBoard}")
            Slider(
                p.maxPerBoard.toFloat(), { v -> vm.update(true) { it.copy(maxPerBoard = v.roundToInt()) } },
                valueRange = 1f..6f, steps = 4
            )
            SwitchRow("✂️ Remove image backgrounds (clean doodle look)", p.cutout) { v -> vm.update(true) { it.copy(cutout = v) } }
            SwitchRow("🎥 Camera moves to each new visual", p.cameraMoves) { v -> vm.update(true) { it.copy(cameraMoves = v) } }
        }
        Label("Next board comes in with")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.gk.drawai.model.BoardTransition.entries.forEach { t ->
                FilterChip(p.boardTransition == t, { vm.update(true) { it.copy(boardTransition = t) } }, label = { Text(t.label) })
            }
        }
        if (free) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Layouts", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    vm.update(true) { it.copy(layoutSeed = kotlin.random.Random.nextLong(1, 1_000_000_000_000)) }
                }) { Text("🔀 Shuffle layouts") }
            }
            BoardPreviews(p)
            Text(
                "${com.gk.drawai.board.BoardPlanner.combinationsHint()} different layouts · sizes, spots, tilt, order and " +
                    "animations change on every board. Numbers = order the visuals appear.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** Planned layouts of the first boards (uses sample scenes if none exist yet). */
@Composable
private fun BoardPreviews(p: com.gk.drawai.model.Project) {
    val demo = remember(p) {
        if (p.scenes.isNotEmpty()) p else p.copy(
            script = "",
            scenes = List(14) { i -> Scene(text = "Sample line ${i + 1}", startMs = i * 4000L, endMs = (i + 1) * 4000L) }
        )
    }
    val plans = remember(demo) { com.gk.drawai.board.BoardPlanner.plan(demo, demo.aspect.widthOverHeight).take(4) }
    val paper = androidx.compose.ui.graphics.Color(0xFFFDFBF5)
    val box = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(plans.size) { bi ->
            val b = plans[bi]
            Column {
                Box(
                    Modifier.width(if (p.aspect == Aspect.PORTRAIT) 90.dp else 160.dp)
                        .aspectRatio(p.aspect.widthOverHeight).clip(RoundedCornerShape(8.dp)).background(paper)
                        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(8.dp))
                ) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        b.items.forEachIndexed { k, it ->
                            val r = it.rect
                            rotate(it.rotation, androidx.compose.ui.geometry.Offset(r.cx * size.width, r.cy * size.height)) {
                                drawRoundRect(
                                    box.copy(alpha = 0.22f),
                                    topLeft = androidx.compose.ui.geometry.Offset(r.x * size.width, r.y * size.height),
                                    size = androidx.compose.ui.geometry.Size(r.w * size.width, r.h * size.height),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
                                )
                            }
                            drawContext.canvas.nativeCanvas.drawText(
                                "${k + 1}", r.cx * size.width, r.cy * size.height + 12f,
                                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                    textSize = 30f; textAlign = android.graphics.Paint.Align.CENTER
                                    color = ink.toArgb(); isFakeBoldText = true
                                }
                            )
                        }
                    }
                }
                Text(
                    "Board ${bi + 1} · ${b.items.size} visual${if (b.items.size > 1) "s" else ""}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/** Per scene on a doodle board: how it appears, board breaks, background removal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneBoardOptions(vm: MainViewModel, s: Scene) {
    val p = vm.project ?: return
    Text("Appears with", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        com.gk.drawai.model.VisualAnim.entries.forEach { a ->
            FilterChip(s.anim == a, { vm.updateScene(s.id) { it.copy(anim = a) } }, label = { Text(a.label) })
        }
    }
    Text("Board", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0 to "Auto", 1 to "Start new board", -1 to "Stay on board").forEach { (v, l) ->
            FilterChip(s.boardBreak == v, { vm.updateScene(s.id) { it.copy(boardBreak = v) } }, label = { Text(l) })
        }
    }
    if (p.cutout) SwitchRow("Remove background", s.removeBg) { v -> vm.updateScene(s.id) { it.copy(removeBg = v) } }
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
                "Grid ${g + 1} (${p.gridLayout.cols}x${p.gridLayout.rows}) · scenes ${g * vm.gridSize(p) + 1}–${g * vm.gridSize(p) + scenes.size}",
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth(when (p.imageAspect) { Aspect.PORTRAIT -> 0.6f; Aspect.SQUARE -> 0.75f; else -> 1f }).align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val cols = p.gridLayout.cols
                    for (r in 0 until p.gridLayout.rows) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in 0 until cols) {
                            val s = scenes.getOrNull(r * cols + c)
                            Box(
                                Modifier.weight(1f).aspectRatio(p.imageAspect.widthOverHeight).clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (s?.imageFile != null) Thumb(
                                    vm.store.file(p, s.imageFile), vm.imageVersion, Modifier.fillMaxSize(),
                                    cutout = p.isolatedObjects && s.removeBg
                                )
                                else Text(if (s == null) "—" else "${r * cols + c + 1}", color = MaterialTheme.colorScheme.outline)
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
    boardNo: Int = 0,
    autoText: String? = null,
    fillId: Int = 0,
) {
    val p = vm.project ?: return
    val free = p.boardMode == com.gk.drawai.model.BoardMode.FREE
    val status = vm.sceneStatus[s.id]
    val generating = status != null && !status.startsWith("Error")
    var showPrompt by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(!compact) }
    Card(Modifier.fillMaxWidth().padding(start = if (compact) 12.dp else 0.dp), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scene ${index + 1}", fontWeight = FontWeight.Bold)
                if (free && boardNo > 0) Text(
                    "  · Board $boardNo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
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
                    if (s.imageFile != null) Thumb(
                        vm.store.file(p, s.imageFile), vm.imageVersion, Modifier.fillMaxSize(),
                        cutout = free && p.cutout && s.removeBg
                    )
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
            if (showActions && free) SceneBoardOptions(vm, s)
            SceneTextFill(vm, s, autoText, fillId)
            if (index > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Move start:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.shiftSceneStart(s.id, -250) }) { Text("◀ 0.25s") }
                TextButton(onClick = { vm.shiftSceneStart(s.id, 250) }) { Text("0.25s ▶") }
            }
        }
    }
}

/** Channel logo for the end card: upload once, used on every video. */
@Composable
private fun LogoRow(vm: MainViewModel, p: com.gk.drawai.model.Project, pick: () -> Unit) {
    val version = vm.logoVersion
    val logo = remember(version) {
        if (vm.hasLogo()) runCatching { BitmapFactory.decodeFile(vm.logoPath())?.asImageBitmap() }.getOrNull() else null
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Channel logo", style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (logo != null) {
                Image(
                    logo, "Channel logo",
                    Modifier.size(56.dp).clip(if (p.logoRound) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(Modifier.width(10.dp))
            }
            TextButton(onClick = pick) { Text(if (logo == null) "🖼 Upload my logo" else "🖼 Change logo") }
            if (logo != null) TextButton(onClick = vm::removeLogo) { Text("Remove") }
        }
        if (logo != null) {
            SwitchRow("Show my logo instead of the title", p.outroLogo) { v -> vm.update(true) { it.copy(outroLogo = v) } }
            if (p.outroLogo) SwitchRow("Round logo (circle, like YouTube)", p.logoRound) { v -> vm.update(true) { it.copy(logoRound = v) } }
        } else Text(
            "Upload your channel logo once — the end card of every video shows it with the Like & Subscribe button.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
    }
}

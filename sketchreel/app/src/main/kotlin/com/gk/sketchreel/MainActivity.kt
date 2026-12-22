package com.gk.sketchreel

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gk.sketchreel.core.PromptBuilder
import com.gk.sketchreel.core.PromptScene
import com.gk.sketchreel.core.SceneKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(lightColorScheme(
                primary = Color(0xFFB8480A), onPrimary = Color.White, primaryContainer = Color(0xFFFFDDC8), onPrimaryContainer = Color(0xFF3A1400),
                secondaryContainer = Color(0xFFFFE6D6), background = Color(0xFFFFFBF7), surface = Color(0xFFFFFBF7),
            )) { App() }
        }
    }
}

private fun time(ms: Int) = String.format(Locale.US, "%d:%04.1f", ms / 60000, ms % 60000 / 1000.0)

private fun copy(c: Context, text: String) = c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("prompt", text))

private fun shareText(c: Context, text: String) =
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Prompt bhejein"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(m: AppModel = viewModel()) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(m.message) { m.message?.let { snack.showSnackbar(it); m.message = null } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { m.stopAudio(); m.flush() }
    val p = m.project
    var tab by rememberSaveable(p?.id) { mutableIntStateOf(0) }
    BackHandler(p != null) { m.close() }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(if (p == null) "SketchReel" else p.title.ifBlank { "Naya video" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { if (p != null) TextButton(onClick = { m.close() }) { Text("Wapas") } },
                )
                if (p != null) TabRow(tab) {
                    listOf("1. Script", "2. Images", "3. Video").forEachIndexed { i, t -> Tab(tab == i, onClick = { tab = i }, text = { Text(t) }) }
                }
                m.busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().imePadding()) {
            when {
                p == null -> Home(m)
                tab == 0 -> ScriptTab(m, p) { tab = 1 }
                tab == 1 -> ImagesTab(m, p) { tab = 2 }
                else -> VideoTab(m, p)
            }
        }
    }
}

@Composable
private fun Home(m: AppModel) {
    var doomed by remember { mutableStateOf<Project?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Button(onClick = { m.create() }, Modifier.fillMaxWidth()) { Text("+ Naya video") } }
        if (m.projects.isEmpty()) item { Text("Script aur voiceover daalein, app image prompts degi. Images wapas daalte hi drawing-style video ban jayegi.") }
        items(m.projects, key = { it.id }) { p ->
            Card(onClick = { m.open(p) }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title.ifBlank { p.script.take(40).ifBlank { "Naya video" } }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.scenes.size} scenes, ${p.scenes.count { it.media.isNotEmpty() }} images lagi hain")
                    }
                    TextButton(onClick = { doomed = p }) { Text("Hatayein") }
                }
            }
        }
    }
    doomed?.let { p -> Confirm("Yeh project hatayein?", "Script, voiceover aur images app se hat jayengi. Gallery mein save video rahegi.", "Hatayein", { doomed = null }) { m.delete(p) } }
}

@Composable
private fun Confirm(title: String, text: String, yes: String, close: () -> Unit, action: () -> Unit) = AlertDialog(
    onDismissRequest = close, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onClick = { close(); action() }) { Text(yes) } }, dismissButton = { TextButton(onClick = close) { Text("Rehne dein") } },
)

@Composable
private fun ScriptTab(m: AppModel, p: Project, next: () -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(m::setVoice) }
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedTextField(p.title, { v -> m.edit { it.copy(title = v) } }, Modifier.fillMaxWidth(), label = { Text("Video ka naam") }, singleLine = true)
        OutlinedTextField(p.script, { v -> m.edit { it.copy(script = v) } }, Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 360.dp),
            label = { Text("Script (voiceover ke hi shabd)") })
        OutlinedButton(onClick = { pick.launch("audio/*") }, Modifier.fillMaxWidth(), enabled = m.busy == null) {
            Text(p.voice?.let { "Voiceover: ${time(it.durationMs)} (badlein)" } ?: "Voiceover file chunein")
        }
        OutlinedTextField(p.characters, { v -> m.edit { it.restyled(characters = v) } }, Modifier.fillMaxWidth(), minLines = 2,
            label = { Text("Characters ka look (optional)") }, placeholder = { Text("Yudhishthir: safed baal aur daadhi, safed dhoti, kesariya shawl") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(p.vertical, { m.edit { it.restyled(vertical = true) } }, { Text("9:16 Shorts/Reels") })
            FilterChip(!p.vertical, { m.edit { it.restyled(vertical = false) } }, { Text("16:9 YouTube") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pehla scene movie-style")
                Text("Asli jaisi photo ya video clip, baaki scenes drawing", style = MaterialTheme.typography.bodySmall)
            }
            Switch(p.hook, { v -> m.edit { it.copy(hook = v) } })
        }
        Column {
            Text("Har scene lagbhag ${p.sceneSec} second")
            Slider(p.sceneSec.toFloat(), { v -> m.edit { it.copy(sceneSec = v.toInt()) } }, valueRange = 5f..15f, steps = 9)
        }
        Button(onClick = { if (p.scenes.isEmpty()) { m.buildScenes(); next() } else ask = true }, Modifier.fillMaxWidth(), enabled = p.script.isNotBlank() && m.busy == null) {
            Text(if (p.scenes.isEmpty()) "Scenes aur prompts banayein" else "Scenes dobara banayein")
        }
        if (p.voice == null) Text("Voiceover pehle daal dein to scenes ki timing sahi baithegi.", style = MaterialTheme.typography.bodySmall)
    }
    if (ask) Confirm("Scenes dobara banayein?", "Jin scenes ke shabd badal jayenge unki images aur prompts hat jayenge.", "Banayein", { ask = false }) { m.buildScenes(); next() }
}

@Composable
private fun ImagesTab(m: AppModel, p: Project, next: () -> Unit) {
    val c = LocalContext.current
    if (p.scenes.isEmpty()) { Text("Pehle Script tab mein scenes banayein.", Modifier.padding(16.dp)); return }
    var target by rememberSaveable { mutableIntStateOf(-1) }
    val bulk = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { if (it.isNotEmpty()) m.addMedia(it, null) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { if (it.isNotEmpty() && target >= 0) m.addMedia(it, target) }
    var paste by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    val missing = p.scenes.count { it.media.isEmpty() }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Behtar prompts (free)", fontWeight = FontWeight.Bold)
                Text("Neeche ke prompts seedhe chal jayenge. Zyada detail chahiye to yeh message Gemini ya ChatGPT ko bhejein, phir uska poora jawab yahan paste karein.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { shareText(c, PromptBuilder.master(p.promptScenes, p.characters, p.vertical)) }) { Text("AI ko bhejein") }
                    OutlinedButton(onClick = { paste = true }) { Text("Jawab paste karein") }
                }
            } }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { bulk.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo, 100, true)) }, Modifier.fillMaxWidth(), enabled = missing > 0 && m.busy == null) {
                    Text(if (missing > 0) "Sari images ek saath daalein ($missing baaki)" else "Sab scenes mein image lag gayi")
                }
                if (missing > 0) Text("Scene ke number ke hisaab se, ek-ek karke usi order mein chunein.", style = MaterialTheme.typography.bodySmall)
                else Button(onClick = next, Modifier.fillMaxWidth()) { Text("Video banayein") }
            }
        }
        itemsIndexed(p.scenes) { i, s ->
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Scene ${i + 1}", fontWeight = FontWeight.Bold)
                    Text("  ${time(p.cuts[i])} – ${time(p.cuts[i + 1])}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { m.toggleScene(i) }) { Text(if (m.playingFrom == i) "Rokein" else "Suniye") }
                }
                Text(s.text)
                if (i > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Shuru hone ka time", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { m.moveCut(i, -200) }) { Text("−0.2s") }
                    TextButton(onClick = { m.moveCut(i, 200) }) { Text("+0.2s") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SceneKind.entries.forEach { k ->
                        FilterChip(s.kind == k, { m.edit { q -> q.withScene(i) { old -> changeKind(q, old, k) } } }, { Text(if (k == SceneKind.SKETCH) "Drawing" else "Movie-style") })
                    }
                }
                Text(s.prompt, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.background).clickable { editing = i }.padding(10.dp),
                    maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { copy(c, s.prompt); m.message = "Scene ${i + 1} ka prompt copy ho gaya" }) { Text("Copy") }
                    OutlinedButton(onClick = { shareText(c, s.prompt) }) { Text("Bhejein") }
                    OutlinedButton(onClick = { target = i; one.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo, 6, true)) }, enabled = m.busy == null) { Text("+ Image") }
                }
                s.media.forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Thumb(File(m.store.dir(p.id), name))
                        Spacer(Modifier.weight(1f))
                        if (name == s.media.first()) {
                            TextButton(onClick = { m.swapMedia(i, i - 1) }, enabled = i > 0) { Text("Upar") }
                            TextButton(onClick = { m.swapMedia(i, i + 1) }, enabled = i < p.scenes.lastIndex) { Text("Neeche") }
                        }
                        TextButton(onClick = { m.removeMedia(i, name) }) { Text("Hatayein") }
                    }
                }
            } }
        }
    }
    if (paste) TextDialog("AI ka jawab paste karein", "", "Prompts lagayein", { paste = false }) { m.applyReply(it) }
    if (editing in p.scenes.indices) TextDialog("Scene ${editing + 1} ka prompt", p.scenes[editing].prompt, "Save", { editing = -1 }) { t ->
        val i = editing; m.edit { q -> q.withScene(i) { it.copy(prompt = t) } }
    }
}

/** Switching the look keeps the user's own words and only replaces the style part. */
private fun changeKind(p: Project, s: Scene, k: SceneKind): Scene {
    if (s.kind == k) return s
    val old = PromptBuilder.suffix(s.kind, p.vertical)
    val prompt = if (s.prompt.endsWith(old)) s.prompt.removeSuffix(old) + PromptBuilder.suffix(k, p.vertical)
        else PromptBuilder.simple(PromptScene(s.text, k), p.characters, p.vertical)
    return s.copy(kind = k, prompt = prompt)
}

@Composable
private fun TextDialog(title: String, initial: String, yes: String, close: () -> Unit, action: (String) -> Unit) {
    var t by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close, title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp)) },
        confirmButton = { TextButton(onClick = { action(t); close() }, enabled = t.isNotBlank()) { Text(yes) } },
        dismissButton = { TextButton(onClick = close) { Text("Rehne dein") } },
    )
}

@Composable
private fun Thumb(f: File) {
    val b by produceState<Bitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (isVideoFile(f.name)) MediaMetadataRetriever().run { try { setDataSource(f.path); getScaledFrameAtTime(0, 0, 240, 240) } finally { release() } }
                else ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, i, _ -> d.setTargetSampleSize(maxOf(1, maxOf(i.size.width, i.size.height) / 300)) }
            }.getOrNull()
        }
    }
    Box(Modifier.size(72.dp, 96.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFEEE6DF))) {
        b?.let { Image(it.asImageBitmap(), "Scene ki image", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun VideoTab(m: AppModel, p: Project) {
    val c = LocalContext.current
    val state by RenderService.state.collectAsStateWithLifecycle()
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val missing = p.scenes.indices.filter { p.scenes[it].media.isEmpty() }.map { it + 1 }
    val problem = when {
        p.scenes.isEmpty() -> "Pehle Script tab mein scenes banayein."
        p.voice == null -> "Voiceover daalna baaki hai."
        missing.isNotEmpty() -> "In scenes ki image baaki hai: ${missing.joinToString(", ")}"
        else -> null
    }
    val running = state as? RenderState.Running
    fun go(draft: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        m.render(draft)
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        problem?.let { Text(it) }
        if (running != null) {
            Text(if (running.projectId == p.id) "Video ban rahi hai… ${(running.progress * 100).toInt()}%" else "Doosre project ki video ban rahi hai…")
            LinearProgressIndicator({ running.progress }, Modifier.fillMaxWidth())
            OutlinedButton(onClick = { RenderService.cancel = true }) { Text("Cancel") }
        } else {
            OutlinedButton(onClick = { go(true) }, Modifier.fillMaxWidth(), enabled = problem == null) { Text("Jaldi preview (chhoti quality)") }
            Button(onClick = { go(false) }, Modifier.fillMaxWidth(), enabled = problem == null) { Text("Full HD video banayein") }
        }
        when (val s = state) {
            is RenderState.Failed -> if (s.projectId == p.id) Text("Video nahi bani: ${s.message}", color = MaterialTheme.colorScheme.error)
            is RenderState.Done -> if (s.projectId == p.id) {
                Text(if (s.draft) "Preview taiyar hai" else "Video taiyar hai. Gallery mein Movies/SketchReel mein save hai.")
                key(s) {
                    AndroidView({ ctx ->
                        VideoView(ctx).apply {
                            setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                            setVideoPath(s.file); setOnPreparedListener { start() }
                        }
                    }, Modifier.fillMaxWidth(if (p.vertical) 0.7f else 1f).aspectRatio(if (p.vertical) 9f / 16 else 16f / 9).align(Alignment.CenterHorizontally), onRelease = { it.stopPlayback() })
                }
                s.uri?.let { u -> Button(onClick = { shareVideo(c, u) }, Modifier.fillMaxWidth()) { Text("Share karein") } }
            }
            else -> {}
        }
    }
}

private fun shareVideo(c: Context, u: Uri) = c.startActivity(Intent.createChooser(
    Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Video share karein"))

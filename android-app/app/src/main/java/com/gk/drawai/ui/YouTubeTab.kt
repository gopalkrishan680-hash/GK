package com.gk.drawai.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.drawai.youtube.VoxKit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** "YouTube" tab, the same as in Vox Studio: 3 thumbnail prompts, 5 titles, description with chapters, tags — and the thumbnail maker. */
fun LazyListScope.youTubeTab(vm: MainViewModel, ctx: Context) {
    item { YtHeader(vm) }
    item { MakeCards(vm, ctx) }
    item { YtOutput(vm, ctx) }
    item { ThumbMaker(vm, ctx) }
}

@Composable
private fun YtCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Muted(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A labelled drop-down, like a <select>. */
@Composable
private fun Select(label: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(options.firstOrNull { it.first == value }?.second ?: options.firstOrNull()?.second ?: "—", Modifier.weight(1f), maxLines = 1)
                Text("▾")
            }
            DropdownMenu(open, { open = false }) {
                options.forEach { (k, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { open = false; onPick(k) }) }
            }
        }
    }
}

/** Opens the ChatGPT / Gemini / Claude app (or the website when the app is not installed). */
internal fun openChat(ctx: Context, which: String) {
    val (pkg, url) = when (which) {
        "gemini" -> "com.google.android.apps.bard" to "https://gemini.google.com/app"
        "claude" -> "com.anthropic.claude" to "https://claude.ai/new"
        else -> "com.openai.chatgpt" to "https://chatgpt.com/"
    }
    val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
    try {
        ctx.startActivity(launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatButtons(ctx: Context, which: List<String> = listOf("chatgpt", "gemini", "claude")) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        which.forEach { w ->
            OutlinedButton(onClick = { openChat(ctx, w) }) { Text(when (w) { "gemini" -> "Gemini"; "claude" -> "Claude"; else -> "ChatGPT" }) }
        }
    }
}

@Composable
private fun YtHeader(vm: MainViewModel) {
    val p = vm.project ?: return
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text("YouTube kit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        Text(
            "From your script: 3 thumbnail prompts (make all three, keep the best), 5 titles, a description with chapters and the tags.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(6.dp))
        Select(
            "Language", p.yt.language,
            listOf("Auto" to "Auto (like the script)", "Hinglish" to "Hinglish (Roman)", "Hindi" to "Hindi (देवनागरी)", "English" to "English")
        ) { v -> vm.updateYt { it.copy(language = v) } }
    }
}

@Composable
private fun MakeCards(vm: MainViewModel, ctx: Context) {
    var reply by remember { mutableStateOf("") }
    YtCard("A · Free: ask ChatGPT / Gemini / Claude") {
        Text("1.", fontWeight = FontWeight.Bold)
        Button(onClick = { vm.copyYtRequest() }) { Text("Copy the request") }
        Spacer(Modifier.height(6.dp))
        Text("2. Paste it into a chat:", fontWeight = FontWeight.Bold)
        ChatButtons(ctx)
        Spacer(Modifier.height(6.dp))
        Text("3. Copy the whole answer and paste it here:", fontWeight = FontWeight.Bold)
        OutlinedTextField(
            reply, { reply = it }, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Paste the JSON answer here: {\"titles\": [ … ], \"thumbnails\": [ … ], … }") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { if (vm.applyYtAnswer(reply)) reply = "" }) { Text("Apply") }
            TextButton(onClick = {
                val t = vm.clipboardText()
                if (t.isBlank()) vm.message = "Could not read the clipboard: long-press in the box and Paste" else reply = t
            }) { Text("Paste") }
        }
    }
    YtCard("B · Automatic with your AI key") {
        Muted("Uses the AI key from Settings (Gemini, OpenAI or Pollinations).")
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(onClick = { vm.generateYtKit() }, enabled = vm.busy == null) { Text("Make with AI") }
    }
    YtCard("C · Quick (offline, no AI)") {
        Muted("Keywords, chapters and tags straight from the script. Simple, but instant. Offline it cannot translate: the story lines stay in the script's language — use 🌐 Make it English after.")
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(onClick = { vm.quickYtKit() }) { Text("Make quick kit") }
    }
    if (vm.ytInfo.isNotBlank()) Text(
        vm.ytInfo, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YtOutput(vm: MainViewModel, ctx: Context) {
    val p = vm.project ?: return
    val y = p.yt
    val made = y.titles.isNotEmpty() || y.thumbIdeas.isNotEmpty() || y.description.isNotBlank()
    if (!made) {
        Muted("Nothing made yet. Use A, B or C above.")
        return
    }
    val nonEn = y.description.isNotBlank() && VoxKit.notEnglish(y.description)
    // a description that is not English is made English by itself when there is an AI key
    LaunchedEffect(y.description) {
        if (nonEn && vm.hasAiKey && y.autoEn != y.description && vm.busy == null) { delay(50); vm.ytMakeEnglish() }
    }
    YtCard("🖼 Thumbnail prompts (pick the best one)") {
        Muted("Copy one into Gemini / ChatGPT. If the AI refuses, use 🛡 AI-safe. Make all three and keep the one that looks best.")
        y.thumbIdeas.forEachIndexed { i, t ->
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp)).padding(10.dp)
            ) {
                Text("${i + 1}. ${t.idea.ifBlank { "Thumbnail idea" }}", fontWeight = FontWeight.Bold)
                if (t.text.isNotBlank()) Text(
                    t.text, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 4.dp).background(Color(0xFF171615), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
                )
                OutlinedTextField(
                    t.prompt, { v -> vm.updateYt { k -> k.copy(thumbIdeas = k.thumbIdeas.mapIndexed { j, x -> if (j == i) x.copy(prompt = v) else x }) } },
                    minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodySmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { vm.copyToClipboard("Thumbnail prompt", t.prompt) }) { Text("Copy prompt") }
                    OutlinedButton(onClick = { vm.copySafeThumb(i) }) { Text("🛡 AI-safe") }
                    OutlinedButton(onClick = { openChat(ctx, "gemini") }) { Text("Gemini") }
                    OutlinedButton(onClick = { openChat(ctx, "chatgpt") }) { Text("ChatGPT") }
                }
            }
        }
    }
    YtCard("✏ Titles") {
        y.titles.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                OutlinedTextField(
                    t, { v -> vm.updateYt { k -> val l = k.titles.toMutableList().also { it[i] = v }; k.copy(titles = l, title = l.first()) } },
                    modifier = Modifier.weight(1f), singleLine = false, maxLines = 3
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(start = 6.dp)) {
                    Text("${t.length}/100", style = MaterialTheme.typography.labelSmall, color = if (t.length > 100) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { vm.copyToClipboard("Title", t) }) { Text("Copy") }
                }
            }
        }
    }
    YtCard("📝 Description") {
        if (nonEn) Text(
            "⚠ This description is not in English yet. " + if (vm.hasAiKey) "Making it English with the AI…"
            else "Tap 🌐 Make it English: it copies a request — paste it in ChatGPT / Gemini, then paste the answer here. (Add an AI key in Settings and this happens by itself.)",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
        )
        OutlinedTextField(y.description, { v -> vm.updateYt { it.copy(description = v) } }, minLines = 8, maxLines = 20, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
            OutlinedButton(onClick = { vm.copyToClipboard("Description", y.description) }) { Text("Copy description") }
            Button(onClick = { vm.ytMakeEnglish() }, enabled = vm.busy == null) { Text("🌐 Make it English") }
        }
        Muted("${y.description.length} / 5000 characters")
    }
    YtCard("🏷 Tags") {
        OutlinedTextField(y.tags, { v -> vm.updateYt { it.copy(tags = v) } }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.copyToClipboard("Tags", y.tags) }) { Text("Copy tags") }
            Spacer(Modifier.padding(4.dp))
            Muted("${y.tags.length} / 500 characters")
        }
        Spacer(Modifier.height(10.dp))
        Text("#️⃣ Hashtags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
        OutlinedTextField(y.hashtags, { v -> vm.updateYt { it.copy(hashtags = VoxKit.hashLow(v)) } }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { vm.copyToClipboard("Hashtags", y.hashtags) }) { Text("Copy hashtags") }
    }
}

@Composable
private fun ThumbMaker(vm: MainViewModel, ctx: Context) {
    val p = vm.project ?: return
    val y = p.yt
    val pics = vm.thumbPictures(p)
    val thumb by produceState<Bitmap?>(null, y.thumbText, y.thumbHighlight, y.thumbSceneId, y.thumbSide, y.thumbCol, y.thumbExtra, y.titles, vm.imageVersion, vm.thumbFrame) {
        delay(150)
        value = withContext(Dispatchers.Default) { runCatching { vm.renderThumbnail(p) }.getOrNull() }
    }
    YtCard("Thumbnail maker") {
        Muted("Big text + your picture, the person cut out with a white border, red circle and arrow. 1280×720 PNG.")
        Spacer(Modifier.height(6.dp))
        if (pics.isEmpty()) Muted("Make the scene pictures first, or use a video frame below.")
        else Select("Picture", y.thumbSceneId?.takeIf { id -> pics.any { it.first == id } } ?: pics.first().first, pics) { v -> vm.updateYt { it.copy(thumbSceneId = v) } }
        OutlinedTextField(
            y.thumbText, { v -> vm.updateYt { it.copy(thumbText = v) } }, label = { Text("Text") },
            placeholder = { Text(VoxKit.hookText(p).ifBlank { "Big text, 2–6 words" }) }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            y.thumbHighlight, { v -> vm.updateYt { it.copy(thumbHighlight = v) } }, label = { Text("Highlight word") },
            placeholder = { Text("One word in colour (empty = last word)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Select("Person on", y.thumbSide, listOf("right" to "Right side", "left" to "Left side")) { v -> vm.updateYt { it.copy(thumbSide = v) } }
        Select("Colours", y.thumbCol, listOf("yellow" to "Yellow highlight", "red" to "Red highlight", "accent" to "Accent colour")) { v -> vm.updateYt { it.copy(thumbCol = v) } }
        Select("Extras", y.thumbExtra, listOf("circle" to "Red circle", "arrow" to "Red arrow", "both" to "Circle + arrow", "none" to "None")) { v -> vm.updateYt { it.copy(thumbExtra = v) } }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF222222))) {
            thumb?.let { Image(it.asImageBitmap(), "Thumbnail", Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vm.saveThumbnail() }, enabled = vm.busy == null) { Text("Save thumbnail (PNG)") }
            vm.lastShareFile?.takeIf { it.name.endsWith("thumbnail.png") && it.exists() }?.let { f ->
                OutlinedButton(onClick = { shareFile(ctx, f, "image/png", "Share thumbnail") }) { Text("Share") }
            }
        }
        TextButton(onClick = { vm.useFrameAsPicture() }, enabled = vm.busy == null) { Text("Use a video frame as picture") }
    }
}

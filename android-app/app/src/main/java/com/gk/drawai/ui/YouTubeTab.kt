package com.gk.drawai.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.drawai.model.Aspect
import com.gk.drawai.youtube.YtTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val THUMB_COLORS = listOf(0xFFFFD600, 0xFFFFFFFF, 0xFFFF3D00, 0xFF00E5FF, 0xFF76FF03, 0xFFFF4081).map { it.toInt() }

/** "YouTube Kit" tab: titles, description, tags, chapters, thumbnail and subtitles. */
fun LazyListScope.youTubeTab(vm: MainViewModel, ctx: Context) {
    item { MakeKitSection(vm, ctx) }
    item { KitSection(vm) }
    item { CharacterSection(vm) }
    item { ThumbIdeasSection(vm) }
    item { ChatGptThumbSection(vm, ctx) }
    item { ChaptersSection(vm) }
    item { ThumbnailSection(vm, ctx) }
    item { SubtitlesSection(vm, ctx) }
}

@Composable
private fun YtCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun CopyField(vm: MainViewModel, label: String, value: String, minLines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, minLines = minLines, maxLines = if (minLines > 1) 14 else 2,
        modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text("${value.length} chars", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.weight(1f).padding(top = 12.dp))
        TextButton(onClick = { vm.copyToClipboard(label, value) }, enabled = value.isNotBlank()) { Text("Copy") }
    }
}

private val KIT_LANGS = listOf("Auto" to "Auto (like the script)", "English" to "English", "Hindi" to "Hindi", "Hinglish" to "Hinglish")

private fun openLink(ctx: Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
}

/** Make the kit: A · free with a chat AI, B · automatic with the key, C · quick offline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MakeKitSection(vm: MainViewModel, ctx: Context) {
    val p = vm.project ?: return
    val yt = p.yt
    var answer by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("YouTube kit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "From your script: 3 thumbnail prompts (make all three, keep the best), 5 titles, a description with chapters and the tags.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Language", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KIT_LANGS.forEach { (key, label) ->
                FilterChip(yt.language == key || (key == "Auto" && yt.language !in KIT_LANGS.map { it.first }),
                    { vm.updateYt { it.copy(language = key) } }, label = { Text(label) })
            }
        }

        YtCard("A · Free: ask ChatGPT / Gemini / Claude") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("1. ", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { copied = vm.copyYtRequest() }) { Text(if (copied) "✓ Request copied" else "Copy the request") }
            }
            Spacer(Modifier.height(6.dp))
            Text("2. Paste it into a chat:", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ChatGPT" to "https://chatgpt.com/",
                    "Gemini" to "https://gemini.google.com/app",
                    "Claude" to "https://claude.ai/new",
                ).forEach { (name, url) ->
                    OutlinedButton(onClick = {
                        if (!copied) copied = vm.copyYtRequest()
                        openLink(ctx, url)
                    }) { Text(name) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("3. Copy the whole answer and paste it here:", fontWeight = FontWeight.Bold)
            OutlinedTextField(
                answer, { answer = it },
                placeholder = { Text("Paste the JSON answer here: {\"titles\": [ … ], \"thumbnails\": [ … ], … }") },
                minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (vm.applyYtAnswer(answer)) answer = "" }, enabled = answer.isNotBlank()) { Text("Apply") }
                OutlinedButton(onClick = {
                    val clip = vm.clipboardText()
                    if (clip.isBlank()) vm.message = "Clipboard is empty — copy the answer in the chat first"
                    else { answer = clip; if (clip.contains('{') && vm.applyYtAnswer(clip)) answer = "" }
                }) { Text("Paste") }
            }
        }

        YtCard("B · Automatic with your AI key") {
            Text(
                "Uses the Gemini / OpenAI / Pollinations key from Settings.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { vm.generateYtKit() }) { Text("✨ Make with AI") }
        }

        YtCard("C · Quick (offline, no AI)") {
            Text(
                "Keywords, chapters and tags straight from the script. Simple, but instant. Offline it cannot translate: " +
                    "the story lines stay in the script's language — use 🌐 Make it English after.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.quickYtKit() }) { Text("⚡ Quick kit") }
                OutlinedButton(onClick = { vm.translateYtKit("English") }) { Text("🌐 Make it English") }
            }
        }
    }
}

/** "My character": the channel's own face in every thumbnail. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterSection(vm: MainViewModel) {
    val p = vm.project ?: return
    val version = vm.characterVersion
    val poses = remember(version) { vm.characterPoses() }
    var desc by remember { mutableStateOf("") }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { it?.let(vm::addCharacterPose) }
    YtCard("🧑 My character (in every thumbnail)") {
        Text(
            "Your own face or mascot, the same in every video — like big channels do. Upload a picture of yourself or your mascot " +
                "(plain background works best), or let the AI draw one. Several poses = more variety.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        if (poses.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(poses, key = { it.name }) { f ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF22222A))) {
                            Thumb(f, version, Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Fit)
                        }
                        TextButton(onClick = { vm.removeCharacterPose(f) }) { Text("Remove", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("🖼 Upload a pose") }
            if (poses.isNotEmpty()) OutlinedButton(onClick = { vm.makeCharacterPoses(3) }) { Text("✨ 3 more poses (Gemini)") }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            desc, { desc = it }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth(),
            label = { Text("Or describe a character for the AI") },
            placeholder = { Text("e.g. young Indian man, short black hair, neat beard, glasses, navy blazer over a white t-shirt") }
        )
        TextButton(onClick = { vm.createCharacter(desc) }, enabled = desc.isNotBlank()) { Text("🎨 Create my character") }
        if (poses.isNotEmpty()) SwitchLine("Use my character in this video's thumbnails", p.yt.useCharacter) { v -> vm.updateYt { it.copy(useCharacter = v) } }
    }
}

@Composable
private fun SwitchLine(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        androidx.compose.material3.Switch(value, onChange)
    }
}

/** The 3 thumbnail ideas, each in its own layout: pick the best. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThumbIdeasSection(vm: MainViewModel) {
    val p = vm.project ?: return
    val yt = p.yt
    if (yt.thumbIdeas.isEmpty()) return
    YtCard("Thumbnail ideas — tap the best one") {
        Text(
            "Each idea has its own layout, and every video gets a different mix. Your character, the title and the cards " +
                "are drawn by the app (always sharp). 🎨 Make picture adds an AI topic picture; without it your scene images are used.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.height(6.dp))
        Text("AI picture style", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            YtTools.THUMB_STYLES.forEach { (key, label, _) ->
                FilterChip(yt.thumbStyle == key, { vm.updateYt { it.copy(thumbStyle = key) } }, label = { Text(label) })
            }
        }
        Spacer(Modifier.height(6.dp))
        Button(onClick = { vm.makeThumbIdeas(-1) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (yt.thumbIdeas.all { it.file != null }) "🔁 Make all three pictures again" else "🎨 Make all three pictures")
        }
        val poseCount = remember(vm.characterVersion) { vm.characterPoses().size }
        yt.thumbIdeas.forEachIndexed { i, idea ->
            Spacer(Modifier.height(12.dp))
            val picked = yt.thumbPick == i
            fun edit(t: (com.gk.drawai.model.ThumbIdea) -> com.gk.drawai.model.ThumbIdea) =
                vm.updateYt { it.copy(thumbIdeas = it.thumbIdeas.mapIndexed { j, x -> if (j == i) t(x) else x }) }
            Text("${i + 1}. " + (com.gk.drawai.youtube.ThumbComposer.LAYOUTS.firstOrNull { it.first == idea.layout }?.second ?: idea.layout) +
                if (picked) "  ✅ used" else "", style = MaterialTheme.typography.labelLarge)
            val shown by produceState<Bitmap?>(null, idea, yt.thumbColor, yt.useCharacter, vm.imageVersion, vm.characterVersion) {
                delay(250)
                value = withContext(Dispatchers.Default) { runCatching { vm.renderThumbIdea(p, i) }.getOrNull() }
            }
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.DarkGray)
                    .border(BorderStroke(if (picked) 4.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                    .clickable { vm.pickThumbIdea(i) }
            ) { shown?.let { Image(it.asImageBitmap(), "Thumbnail idea ${i + 1}", Modifier.fillMaxSize()) } }
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.gk.drawai.youtube.ThumbComposer.LAYOUTS.forEach { (key, label, _) ->
                    FilterChip(idea.layout == key, { edit { it.copy(layout = key) } }, label = { Text(label) })
                }
            }
            OutlinedTextField(idea.text, { v -> edit { it.copy(text = v) } }, label = { Text("Big text (2-4 words)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(idea.highlight, { v -> edit { it.copy(highlight = v) } }, label = { Text("Highlight word(s)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (idea.layout == "VERSUS" || idea.layout == "STATS") Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(idea.left, { v -> edit { it.copy(left = v) } }, label = { Text(if (idea.layout == "VERSUS") "Left label" else "Card 1 label") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(idea.right, { v -> edit { it.copy(right = v) } }, label = { Text(if (idea.layout == "VERSUS") "Right label" else "Card 2 label") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (idea.layout == "VERSUS" || idea.layout == "STATS" || idea.layout == "HERO") Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(idea.leftNote, { v -> edit { it.copy(leftNote = v) } }, label = { Text("Left number") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(idea.rightNote, { v -> edit { it.copy(rightNote = v) } }, label = { Text("Right number") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (poseCount > 1 && yt.useCharacter) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                Text("Pose", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp))
                FilterChip(idea.pose < 0, { edit { it.copy(pose = -1) } }, label = { Text("Auto") })
                (0 until poseCount).forEach { k -> FilterChip(idea.pose == k, { edit { it.copy(pose = k) } }, label = { Text("${k + 1}") }) }
            }
            OutlinedTextField(idea.prompt, { v -> edit { it.copy(prompt = v) } }, label = { Text("AI picture prompt") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.makeThumbIdeas(i) }) { Text(if (idea.file == null) "🎨 Make picture" else "🔁 New picture") }
                if (!picked) TextButton(onClick = { vm.pickThumbIdea(i) }) { Text("Use this one") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KitSection(vm: MainViewModel) {
    val p = vm.project ?: return
    val yt = p.yt
    YtCard("Your kit: title, description & tags") {
        if (yt.title.isBlank() && yt.description.isBlank()) Text(
            "Empty — make it above with A, B or C (or write it yourself).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        if (yt.titles.size > 1) {
            Spacer(Modifier.height(8.dp))
            Text("Title ideas — tap to use", style = MaterialTheme.typography.labelLarge)
            yt.titles.forEach { t ->
                Text(
                    (if (t == yt.title) "✅ " else "• ") + t,
                    modifier = Modifier.fillMaxWidth().clickable { vm.updateYt { it.copy(title = t) } }.padding(vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        CopyField(vm, "Title", yt.title) { v -> vm.updateYt { it.copy(title = v) } }
        if (yt.title.length > 100) Text("YouTube titles can be at most 100 characters", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        CopyField(vm, "Description", yt.description, minLines = 5) { v -> vm.updateYt { it.copy(description = v) } }
        CopyField(vm, "Tags (comma separated)", yt.tags, minLines = 2) { v -> vm.updateYt { it.copy(tags = v) } }
        if (yt.tags.length > 500) Text("YouTube allows about 500 characters of tags", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        CopyField(vm, "Hashtags", yt.hashtags) { v -> vm.updateYt { it.copy(hashtags = v) } }
        OutlinedButton(
            onClick = {
                vm.copyToClipboard(
                    "YouTube kit",
                    "${yt.title}\n\n${yt.description}\n\n${yt.hashtags}\n\nTags: ${yt.tags}"
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("📋 Copy everything") }
    }
}

@Composable
private fun ChaptersSection(vm: MainViewModel) {
    val p = vm.project ?: return
    val ch = YtTools.chapters(p)
    YtCard("Chapters (timestamps)") {
        Text(
            "Made automatically from your synced scenes. Paste them in the description — YouTube shows them as chapters.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.height(6.dp))
        if (ch.isEmpty()) {
            Text("Needs at least 3 chapters of 10+ seconds — create scenes on a longer voiceover first.")
        } else {
            Text(ch, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.copyToClipboard("Chapters", ch) }) { Text("Copy") }
                TextButton(onClick = {
                    vm.updateYt { it.copy(description = it.description.trimEnd() + "\n\nChapters:\n" + ch) }
                }) { Text("Add to description") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThumbnailSection(vm: MainViewModel, ctx: Context) {
    val p = vm.project ?: return
    val yt = p.yt
    val withImages = p.scenes.filter { it.imageFile != null }
    val usingIdea = yt.thumbPick in yt.thumbIdeas.indices || yt.thumbPick == com.gk.drawai.model.CUSTOM_THUMB
    // Re-render the preview a moment after the user stops typing
    val thumb by produceState<Bitmap?>(null, yt, vm.imageVersion, vm.characterVersion) {
        delay(250)
        value = withContext(Dispatchers.Default) { runCatching { vm.renderThumbnail(p) }.getOrNull() }
    }
    YtCard("Thumbnail (1280x720)") {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.DarkGray)) {
            thumb?.let { Image(it.asImageBitmap(), "Thumbnail", Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(8.dp))
        if (withImages.isEmpty()) {
            Text("Make some scene images first to use as the background.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(if (usingIdea) "Or a simple thumbnail on a scene picture:" else "Background",
                style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(withImages, key = { it.id }) { s ->
                    val selected = !usingIdea && s.id == (yt.thumbSceneId ?: withImages.first().id)
                    Box(
                        Modifier.width(if (p.imageAspect == Aspect.PORTRAIT) 50.dp else 96.dp)
                            .aspectRatio(p.imageAspect.widthOverHeight)
                            .clip(RoundedCornerShape(6.dp))
                            .border(BorderStroke(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(6.dp))
                            .clickable { vm.updateYt { it.copy(thumbSceneId = s.id, thumbPick = -1) } }
                    ) { Thumb(vm.store.file(p, s.imageFile!!), vm.imageVersion, Modifier.fillMaxSize()) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (usingIdea) Text(
            (if (yt.thumbPick == com.gk.drawai.model.CUSTOM_THUMB) "Using the thumbnail from ChatGPT." else "Using thumbnail idea ${yt.thumbPick + 1} — edit it above.") +
                " Tap a scene picture to make a simple one instead.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        if (!usingIdea) OutlinedTextField(
            yt.thumbText, { v -> vm.updateYt { it.copy(thumbText = v) } },
            label = { Text("Big text (short = better, 2-4 words)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (!usingIdea) {
            OutlinedTextField(
                yt.thumbHighlight, { v -> vm.updateYt { it.copy(thumbHighlight = v) } },
                label = { Text("Highlight word(s) — in the colour box (empty = automatic)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            TextPosChips(vm)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Colour", style = MaterialTheme.typography.labelLarge)
            THUMB_COLORS.forEach { c ->
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                        .border(BorderStroke(if (yt.thumbColor == c) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface), CircleShape)
                        .clickable { vm.updateYt { it.copy(thumbColor = c) } }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { vm.saveThumbnail() }) { Text("💾 Save to gallery") }
            vm.lastShareFile?.takeIf { it.name.startsWith("thumbnail") && it.exists() }?.let { f ->
                OutlinedButton(onClick = { shareFile(ctx, f, "image/jpeg", "Share thumbnail") }) { Text("Share") }
            }
        }
    }
}

@Composable
private fun SubtitlesSection(vm: MainViewModel, ctx: Context) {
    YtCard("Subtitles (.srt)") {
        Text(
            "Upload this file in YouTube Studio → Subtitles so viewers get captions and search can read your video.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { vm.srtFile()?.let { shareFile(ctx, it, "application/x-subrip", "Share subtitles") } }) { Text("Share .srt") }
            OutlinedButton(onClick = { vm.srtFile()?.let { vm.copyToClipboard("Subtitles", it.readText()) } }) { Text("Copy") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextPosChips(vm: MainViewModel) {
    val yt = vm.project?.yt ?: return
    Text("Big text on the", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("LEFT" to "Left", "RIGHT" to "Right", "BOTTOM" to "Bottom").forEach { (key, label) ->
            FilterChip(yt.thumbPos == key, { vm.updateYt { it.copy(thumbPos = key) } }, label = { Text(label) })
        }
    }
}

/**
 * Sends a prompt (and the character picture, if any) straight into ChatGPT — or any app via [pkg] = null.
 * The prompt is also copied, because some apps keep only the picture.
 */
private fun sendToChat(ctx: Context, vm: MainViewModel, prompt: String, image: java.io.File?, pkg: String?) {
    vm.copyToClipboard("Thumbnail prompt", prompt)
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        if (image != null) {
            type = "image/jpeg"
            putExtra(android.content.Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", image))
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, prompt)
    }
    if (pkg != null) {
        val direct = android.content.Intent(i).setPackage(pkg)
        try {
            ctx.startActivity(direct)
            vm.message = "Prompt copied too — if the chat box is empty, long-press it → Paste"
            return
        } catch (e: android.content.ActivityNotFoundException) {
            vm.message = "ChatGPT app not found — pick an app (or open chatgpt.com and paste the prompt)"
        }
    }
    ctx.startActivity(android.content.Intent.createChooser(i, "Send the thumbnail prompt"))
}

/** 🤖 ChatGPT thumbnail maker: ready prompts + your character picture → ChatGPT makes the thumbnail. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatGptThumbSection(vm: MainViewModel, ctx: Context) {
    val p = vm.project ?: return
    val yt = p.yt
    val hasChar = remember(vm.characterVersion) { vm.characterPoses().isNotEmpty() }
    var open by remember { mutableStateOf(-1) }
    val pickBack = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { it?.let(vm::importChatGptThumb) }
    YtCard("🤖 Make the thumbnail in ChatGPT") {
        Text(
            "1. Tap “Send to ChatGPT” on an idea: the full prompt" + (if (hasChar && yt.useCharacter) " and your character picture go" else " goes") +
                " into ChatGPT together.\n2. Press send in ChatGPT — it draws the whole thumbnail" + (if (hasChar && yt.useCharacter) " with your character" else "") +
                ".\n3. Save the picture from ChatGPT, then tap “Use ChatGPT's thumbnail” below.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (!hasChar) Text(
            "Tip: add your character in “My character” above — then ChatGPT puts the same face in every thumbnail.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(6.dp))
        ChannelLookPanel(vm)
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(onClick = { open = -1; vm.refreshThumbIdeas() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (yt.thumbIdeas.isEmpty()) "✨ Make 3 thumbnail ideas" else "🔄 New texts & prompts (all 3)")
        }
        Text(
            if (yt.thumbIdeas.isEmpty()) "Or make the kit (A, B or C at the top) — it gives 3 thumbnail ideas too."
            else "Don't like them? Tap again for other words, another angle and other layouts — or 🔄 on one idea to change only that one.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        val designed = vm.designedIdeas()
        designed.forEachIndexed { i, idea ->
            Spacer(Modifier.height(10.dp))
            val name = com.gk.drawai.youtube.ThumbDesigns.design(idea.design)?.label ?: idea.design
            Text("Idea ${i + 1} · $name · “${idea.text.ifBlank { yt.title }}”", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(com.gk.drawai.youtube.ThumbDesigns.DESIGNS, key = { it.id }) { d ->
                    FilterChip(selected = d.id == idea.design, onClick = { vm.setIdeaDesign(i, d.id) }, label = { Text(d.label) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    vm.chatGptThumbPrompt(i)?.let { sendToChat(ctx, vm, it, vm.characterForChat(i), "com.openai.chatgpt") }
                }) { Text("Send to ChatGPT") }
                OutlinedButton(onClick = {
                    vm.chatGptThumbPrompt(i)?.let { sendToChat(ctx, vm, it, vm.characterForChat(i), null) }
                }) { Text("Share…") }
                TextButton(onClick = { vm.chatGptThumbPrompt(i)?.let { vm.copyToClipboard("Thumbnail prompt", it) } }) { Text("Copy prompt") }
                TextButton(onClick = { open = if (open == i) -1 else i }) { Text(if (open == i) "Hide" else "See prompt") }
                TextButton(onClick = { vm.refreshThumbIdeas(i) }) { Text("🔄 New") }
            }
            if (open == i) Text(
                vm.chatGptThumbPrompt(i) ?: "", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)).padding(8.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        val custom = yt.customThumb?.let { vm.store.file(p, it) }?.takeIf { it.exists() }
        if (custom != null) {
            val used = yt.thumbPick == com.gk.drawai.model.CUSTOM_THUMB
            Text("From ChatGPT" + if (used) "  ✅ used" else "  (tap to use)", style = MaterialTheme.typography.labelLarge)
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
                    .border(BorderStroke(if (used) 4.dp else 1.dp, if (used) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                    .clickable { vm.updateYt { it.copy(thumbPick = com.gk.drawai.model.CUSTOM_THUMB) } }
            ) { Thumb(custom, vm.imageVersion, Modifier.fillMaxSize()) }
            Spacer(Modifier.height(6.dp))
        }
        FilledTonalButton(onClick = {
            pickBack.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, modifier = Modifier.fillMaxWidth()) { Text(if (custom == null) "🖼 Use ChatGPT's thumbnail" else "🖼 Use another ChatGPT thumbnail") }
        Text(
            "It becomes your thumbnail below — save it to the gallery or share it from there.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
    }
}

/** 🎨 My channel look: what stays the same in every ChatGPT thumbnail, so the channel is recognisable. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelLookPanel(vm: MainViewModel) {
    val look = vm.channelLook
    var show by remember { mutableStateOf(false) }
    val d = com.gk.drawai.youtube.ThumbDesigns
    fun label(list: List<com.gk.drawai.youtube.ThumbDesigns.Option>, id: String) = list.firstOrNull { it.id == id }?.label ?: id
    Card(Modifier.fillMaxWidth().clickable { show = !show }) {
        Column(Modifier.padding(10.dp)) {
            Text("🎨 My channel look " + if (show) "▲" else "▼", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
                "${label(d.FAMILIES, look.family)} · ${label(d.ACCENTS, look.accent)} · ${label(d.MARKS, look.mark)} · ${label(d.GRADES, look.grade)} · me: ${label(d.CHAR_STYLES, look.charStyle)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
            if (show) {
                Text(
                    "These stay the same in ALL your thumbnails — that is your channel's own identity. The design changes every video.",
                    style = MaterialTheme.typography.bodySmall
                )
                @Composable
                fun row(title: String, list: List<com.gk.drawai.youtube.ThumbDesigns.Option>, sel: String, set: (String) -> com.gk.drawai.youtube.ThumbDesigns.ChannelLook) {
                    Spacer(Modifier.height(6.dp))
                    Text(title, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        list.forEach { o -> FilterChip(selected = o.id == sel, onClick = { vm.changeChannelLook(set(o.id)) }, label = { Text(o.label) }) }
                    }
                }
                row("Thumbnail type", d.FAMILIES, look.family) { look.copy(family = it) }
                row("My colour", d.ACCENTS, look.accent) { look.copy(accent = it) }
                row("Signature mark", d.MARKS, look.mark) { look.copy(mark = it) }
                if (look.mark == "TAG") OutlinedTextField(
                    look.name, { vm.changeChannelLook(look.copy(name = it.take(24))) },
                    label = { Text("Text on the tag (e.g. your channel name)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                row("Texture", d.GRADES, look.grade) { look.copy(grade = it) }
                row("Letters", d.FONTS, look.font) { look.copy(font = it) }
                row("My character drawn as", d.CHAR_STYLES, look.charStyle) { look.copy(charStyle = it) }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { vm.changeChannelLook(d.surprise((System.currentTimeMillis() % 100_000).toInt(), look)) }) { Text("🎲 Surprise me") }
            }
        }
    }
}

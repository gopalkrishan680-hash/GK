package com.gk.drawai.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.drawai.board.TextPicker
import com.gk.drawai.draw.Cutout
import com.gk.drawai.draw.FillFamily
import com.gk.drawai.draw.FillStyle
import com.gk.drawai.draw.FillStyles
import com.gk.drawai.draw.SceneRenderer
import com.gk.drawai.draw.StrokeExtractor
import com.gk.drawai.model.Scene
import com.gk.drawai.model.TextAnim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** A little doodle used for the fill preview when the project has no images yet. */
private fun sampleDoodle(size: Int): Bitmap {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    c.drawColor(android.graphics.Color.WHITE)
    val f = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val o = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeWidth = size / 60f; color = android.graphics.Color.rgb(30, 30, 34)
    }
    val s = size / 100f
    f.color = android.graphics.Color.rgb(255, 205, 60); c.drawCircle(72 * s, 26 * s, 14 * s, f); c.drawCircle(72 * s, 26 * s, 14 * s, o)
    f.color = android.graphics.Color.rgb(230, 70, 60)
    val roof = android.graphics.Path().apply { moveTo(14 * s, 52 * s); lineTo(42 * s, 28 * s); lineTo(70 * s, 52 * s); close() }
    c.drawPath(roof, f); c.drawPath(roof, o)
    f.color = android.graphics.Color.rgb(250, 220, 150); c.drawRect(20 * s, 52 * s, 64 * s, 86 * s, f); c.drawRect(20 * s, 52 * s, 64 * s, 86 * s, o)
    f.color = android.graphics.Color.rgb(120, 200, 250); c.drawRect(28 * s, 58 * s, 40 * s, 68 * s, f); c.drawRect(28 * s, 58 * s, 40 * s, 68 * s, o)
    f.color = android.graphics.Color.rgb(130, 80, 45); c.drawRect(46 * s, 66 * s, 56 * s, 86 * s, f); c.drawRect(46 * s, 66 * s, 56 * s, 86 * s, o)
    f.color = android.graphics.Color.rgb(80, 180, 80); c.drawCircle(82 * s, 74 * s, 11 * s, f); c.drawCircle(82 * s, 74 * s, 11 * s, o)
    return b
}

/** Live looping preview of one colour-filling style. */
@Composable
fun FillPreview(vm: MainViewModel, style: FillStyle, modifier: Modifier = Modifier) {
    val p = vm.project ?: return
    val px = 240
    val source by produceState<Bitmap?>(null, vm.imageVersion, p.scenes.firstOrNull { it.imageFile != null }?.imageFile) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val f = p.scenes.firstOrNull { it.imageFile != null }?.imageFile?.let { vm.store.file(p, it) }
                val raw = f?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 4 }) }
                val img = raw?.let { if (p.isolatedObjects) Cutout.process(it).bitmap else it } ?: sampleDoodle(px)
                val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val sc = minOf(px / img.width.toFloat(), px / img.height.toFloat())
                val m = android.graphics.Matrix().apply { postScale(sc, sc); postTranslate((px - img.width * sc) / 2, (px - img.height * sc) / 2) }
                android.graphics.Canvas(out).drawBitmap(img, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                out
            }.getOrNull()
        }
    }
    val src = source ?: return
    val state = remember(src) {
        val white = Cutout.onWhite(src)
        object {
            val plan = StrokeExtractor.extract(white, 200)
            val renderer = SceneRenderer(px, px).apply { transparent = true; kenBurns = false; sketchEnd = 0.3f; colorEnd = 0.92f }
            val frame: Bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        }
    }
    LaunchedEffect(style, state) { state.renderer.fill = style; state.renderer.setScene(src, state.plan) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(style, state) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val t = ((now - start) / 1_000_000L) % 3800L
                val pr = (t / 3200f).coerceAtMost(1f)
                state.renderer.render(android.graphics.Canvas(state.frame), pr)
                tick++
            }
        }
    }
    Box(modifier.size(150.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFDFBF5))) {
        Canvas(Modifier.size(150.dp)) {
            tick.let { }
            val s = size.width / px
            drawContext.canvas.nativeCanvas.apply { save(); scale(s, s); drawBitmap(state.frame, 0f, 0f, null); restore() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FillSection(vm: MainViewModel) {
    val p = vm.project ?: return
    SectionCard("Colour filling") {
        Text(
            "${"%,d".format(FillStyles.count)} filling styles: ${FillFamily.entries.size} families × direction / start point × " +
                "brush size × speed × watercolour texture.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(p.fillMix, { vm.update(true) { it.copy(fillMix = true) } }, label = { Text("Different every scene") })
            FilterChip(!p.fillMix, { vm.update(true) { it.copy(fillMix = false) } }, label = { Text("Same style everywhere") })
        }
        val fills = remember(p) { FillStyles.forProject(p) }
        var previewScene by remember { mutableIntStateOf(0) }
        val shown = if (p.fillMix) FillStyles.get(fills.getOrElse(previewScene) { fills.firstOrNull() ?: 0 }) else FillStyles.get(p.fillStyle)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FillPreview(vm, shown)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(shown.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (p.fillMix) {
                    if (fills.isNotEmpty()) {
                        Text("Scene ${previewScene + 1} of ${fills.size}", style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { previewScene = (previewScene - 1).mod(fills.size) }) { Text("◀") }
                            TextButton(onClick = { previewScene = (previewScene + 1) % fills.size }) { Text("▶") }
                        }
                    }
                    TextButton(onClick = { vm.update(true) { it.copy(layoutSeed = Random.nextLong(1, 1_000_000_000_000)) } }) { Text("🔀 New mix") }
                } else {
                    Row {
                        TextButton(onClick = { vm.update(true) { it.copy(fillStyle = (it.fillStyle - 1).mod(FillStyles.count)) } }) { Text("◀") }
                        TextButton(onClick = { vm.update(true) { it.copy(fillStyle = (it.fillStyle + 1) % FillStyles.count) } }) { Text("▶") }
                        TextButton(onClick = { vm.update(true) { it.copy(fillStyle = Random.nextInt(FillStyles.count)) } }) { Text("🎲") }
                    }
                }
            }
        }
        Text(
            if (p.fillMix) "Families used in the mix (none selected = all)" else "Jump to a family",
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FillFamily.entries.forEach { f ->
                val sel = if (p.fillMix) f.name in p.fillFamilies else shown.family == f
                FilterChip(sel, {
                    vm.update(true) {
                        if (it.fillMix) it.copy(fillFamilies = if (f.name in it.fillFamilies) it.fillFamilies - f.name else it.fillFamilies + f.name)
                        else it.copy(fillStyle = FillStyles.byFamily(f).first().id)
                    }
                }, label = { Text(f.label) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextSection(vm: MainViewModel) {
    val p = vm.project ?: return
    SectionCard("On-screen text") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Auto text from the script (numbers, key words, short lines)", Modifier.weight(1f))
            Switch(p.autoText, { v -> vm.update(true) { it.copy(autoText = v) } })
        }
        if (p.autoText) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Only important", 1 to "Normal", 2 to "Lots").forEach { (v, l) ->
                    FilterChip(p.textAmount == v, { vm.update(true) { it.copy(textAmount = v) } }, label = { Text(l) })
                }
            }
        }
        Text("Text language", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            com.gk.drawai.model.TextLang.entries.forEach { l ->
                FilterChip(p.textLang == l, { vm.setTextLang(l) }, label = { Text(l.label) })
            }
        }
        if (p.textLang != com.gk.drawai.model.TextLang.SAME) {
            val pending = remember(p) { TextPicker.untranslated(p).size }
            Text(
                "Script is in ${TextPicker.scriptLang(p).label}. Texts are translated by AI using their full line for " +
                    "the right meaning; you can correct any of them in the Scenes tab. They still appear exactly when " +
                    "their words are spoken." + if (pending > 0) "\n⚠ $pending not translated yet." else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
            Row {
                if (pending > 0) TextButton(onClick = { vm.translateTexts(all = false) }) { Text("🌐 Translate now") }
                TextButton(onClick = { vm.translateTexts(all = true) }) { Text("🔄 Translate all again") }
            }
        }
        Text("Text animation", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextAnim.entries.forEach { a ->
                FilterChip(p.textAnim == a, { vm.update(true) { it.copy(textAnim = a) } }, label = { Text(a.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Subtitles highlight the spoken word (karaoke)", Modifier.weight(1f))
            Switch(p.karaoke, { v -> vm.update(true) { it.copy(karaoke = v) } })
        }
        val texts = remember(p) { TextPicker.plan(p) }
        val list = texts.withIndex().filter { it.value != null }.take(6)
        if (list.isNotEmpty()) {
            Text("On screen (${texts.count { it != null }} of ${texts.size} scenes):", style = MaterialTheme.typography.labelLarge)
            list.forEach { (i, t) ->
                val shown = TextPicker.display(p, i, t!!)
                Text("Scene ${i + 1}: “$shown”" + if (shown != t) "  ← $t" else "", style = MaterialTheme.typography.bodySmall)
            }
            Text("Change or remove any of them in the Scenes tab.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

/** Per-scene: on-screen text, its animation and the colour-filling style. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneTextFill(vm: MainViewModel, s: Scene, autoText: String?, fillId: Int) {
    var open by remember { mutableStateOf(false) }
    val p = vm.project
    val shownAuto = autoText?.let { a ->
        if (p != null && TextPicker.needsTranslation(p, a)) p.textTr[TextPicker.key(p.textLang, a)]?.takeIf { it.isNotBlank() } ?: a else a
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "🔤 " + (if (s.onText == "") "No text" else (s.onText ?: shownAuto)?.let { "“$it”" } ?: "No text") +
                "   🎨 ${FillStyles.get(fillId).family.label}",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { open = !open }) { Text(if (open) "Done" else "Text & fill") }
    }
    if (!open) return
    if (p != null && s.onText == null && autoText != null && TextPicker.needsTranslation(p, autoText)) {
        val k = TextPicker.key(p.textLang, autoText)
        OutlinedTextField(
            p.textTr[k] ?: "", { v -> vm.setTranslation(autoText, v) },
            label = { Text("${p.textLang.label} text on screen") },
            placeholder = { Text("Not translated yet: $autoText") },
            supportingText = { Text("Spoken: “$autoText” — edit to correct the translation") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
    }
    OutlinedTextField(
        s.onText ?: "", { v -> vm.updateScene(s.id) { it.copy(onText = v.ifEmpty { null }) } },
        label = { Text("On-screen text") }, placeholder = { Text(autoText?.let { "Auto: $it" } ?: "Auto: none") },
        singleLine = true, modifier = Modifier.fillMaxWidth()
    )
    Row {
        TextButton(onClick = { vm.updateScene(s.id) { it.copy(onText = null) } }) { Text("Auto") }
        TextButton(onClick = { vm.updateScene(s.id) { it.copy(onText = "") } }) { Text("No text") }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextAnim.entries.forEach { a ->
            FilterChip(s.textAnim == a, { vm.updateScene(s.id) { it.copy(textAnim = a) } }, label = { Text(a.label) })
        }
    }
    Text("Colour filling: ${FillStyles.get(fillId).name}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        FillPreview(vm, FillStyles.get(fillId))
        Column {
            TextButton(onClick = { vm.updateScene(s.id) { it.copy(fillStyle = Random.nextInt(FillStyles.count)) } }) { Text("🎲 Another style") }
            TextButton(onClick = { vm.updateScene(s.id) { it.copy(fillStyle = (fillId + 1) % FillStyles.count) } }) { Text("Next ▶") }
            if (s.fillStyle >= 0) TextButton(onClick = { vm.updateScene(s.id) { it.copy(fillStyle = -1) } }) { Text("Auto") }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    androidx.compose.material3.Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

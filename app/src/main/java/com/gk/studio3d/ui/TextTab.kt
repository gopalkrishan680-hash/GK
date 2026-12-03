package com.gk.studio3d.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.gk.studio3d.StudioViewModel
import com.gk.studio3d.model.TextItem
import com.gk.studio3d.model.TextPos

private val COLORS = listOf(0xFFFFFFFF, 0xFFFFEB3B, 0xFFFFB74D, 0xFFFF5252, 0xFF69F0AE, 0xFF40C4FF, 0xFF000000).map { it.toInt() }
private val SIZES = listOf(0.032f to "Chhota", 0.045f to "Medium", 0.065f to "Bada", 0.09f to "Bahut bada")

@UnstableApi
@Composable
fun TextTab(vm: StudioViewModel) {
    var editing by remember { mutableStateOf<TextItem?>(null) }
    var scriptOpen by remember { mutableStateOf(false) }
    val total = vm.project.totalMs.coerceAtLeast(1000)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { editing = TextItem(text = "", startMs = 0, endMs = minOf(total, 3000)) }) { Text("+ Text") }
            OutlinedButton(onClick = { scriptOpen = true }) { Text("Script se Captions") }
        }
        Spacer(Modifier.height(8.dp))
        if (vm.project.texts.isEmpty()) {
            Text("Title, naam ya captions add karo. 'Script se Captions' mein poori script paste karo — har line ek caption ban jayegi.", style = MaterialTheme.typography.bodySmall)
        }
        vm.project.texts.sortedBy { it.startMs }.forEach { t ->
            Section("${fmtTime(t.startMs)} → ${fmtTime(t.endMs)}") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { editing = t }) { Icon(Icons.Default.Edit, "Edit") }
                    IconButton(onClick = { vm.deleteText(t.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
    }
    editing?.let { item -> TextEditorDialog(item, total, onDismiss = { editing = null }, onSave = { vm.upsertText(it); editing = null }) }
    if (scriptOpen) ScriptDialog(vm, onDismiss = { scriptOpen = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextEditorDialog(item: TextItem, totalMs: Long, onDismiss: () -> Unit, onSave: (TextItem) -> Unit) {
    var t by remember { mutableStateOf(item) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Text") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = t.text, onValueChange = { t = t.copy(text = it) }, label = { Text("Likho") }, modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp))
                Spacer(Modifier.height(8.dp))
                Text("Kab dikhe: ${fmtTime(t.startMs)} → ${fmtTime(t.endMs)}", style = MaterialTheme.typography.bodySmall)
                RangeSlider(
                    value = t.startMs.toFloat().coerceIn(0f, totalMs.toFloat())..t.endMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                    onValueChange = { r -> t = t.copy(startMs = r.start.toLong(), endMs = maxOf(r.endInclusive.toLong(), r.start.toLong() + 200)) },
                    valueRange = 0f..totalMs.toFloat(),
                )
                TextStyleControls(t) { t = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(t) }, enabled = t.text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextStyleControls(t: TextItem, onChange: (TextItem) -> Unit) {
    Text("Jagah", style = MaterialTheme.typography.bodySmall)
    ChoiceChips(TextPos.entries, t.position, { it.label }) { onChange(t.copy(position = it)) }
    Text("Size", style = MaterialTheme.typography.bodySmall)
    ChoiceChips(SIZES.map { it.first }, SIZES.minByOrNull { kotlin.math.abs(it.first - t.size) }?.first, { s -> SIZES.first { it.first == s }.second }) { onChange(t.copy(size = it)) }
    Text("Rang", style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        COLORS.forEach { c ->
            Box(
                Modifier.size(30.dp).background(Color(c), CircleShape)
                    .border(if (c == t.color) 3.dp else 1.dp, if (c == t.color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                    .clickable { onChange(t.copy(color = c)) },
            )
        }
    }
    SwitchRow("Peeche kaala box", t.background) { onChange(t.copy(background = it)) }
}

@UnstableApi
@Composable
private fun ScriptDialog(vm: StudioViewModel, onDismiss: () -> Unit) {
    var script by remember { mutableStateOf("") }
    var style by remember { mutableStateOf(TextItem(text = "", startMs = 0, endMs = 0)) }
    var replace by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Script se Captions") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Har line ek caption banegi. Time poori video (${fmtSec(vm.project.totalMs)}) mein line ki lambai ke hisaab se baant diya jayega. Baad mein kisi bhi caption ka time edit kar sakte ho.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(value = script, onValueChange = { script = it }, label = { Text("Script paste karo") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
                TextStyleControls(style) { style = it }
                SwitchRow("Purane text hatao", replace) { replace = it }
                if (vm.project.totalMs == 0L) Text("Pehle clips add karo.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.captionsFromScript(script, style, replace); onDismiss() }, enabled = script.isNotBlank() && vm.project.totalMs > 0) { Text("Banao") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

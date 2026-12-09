package com.gk.voicetwin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.voicetwin.data.OutputItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var toDelete by remember { mutableStateOf<OutputItem?>(null) }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US) }
    LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Library", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            Text("All your converted voiceovers, stored only on this phone.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (vm.outputs.isEmpty()) item { Text("Nothing here yet. Convert a voiceover first.", Modifier.padding(top = 24.dp)) }
        items(vm.outputs, key = { it.id }) { o ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(o.title, fontWeight = FontWeight.SemiBold)
                    Text("${fmt.format(Date(o.createdAt))} · ${o.voiceName} · ${o.styleName} · ${fmtTime(o.durationSec)}" +
                        (o.similarity?.let { " · match $it%" } ?: "") + (if (o.kind == "script") " · from script" else "") +
                        (if (o.hasMusic) " · music" else "") + (if (o.srtFile.exists()) " · subtitles" else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayButton(o.finalFile, "Play")
                        IconButton(onClick = { vm.export(o) }) { Icon(Icons.Default.SaveAlt, "Save to Music") }
                        IconButton(onClick = { ctx.startActivity(vm.shareAll(o)) }) { Icon(Icons.Default.Share, "Share") }
                        IconButton(onClick = { vm.openResult(o) }) { Icon(Icons.Default.Tune, "Style, music & more") }
                        if (o.scriptFile.exists()) IconButton(onClick = { vm.loadScriptFrom(o) }) { Icon(Icons.Default.EditNote, "Edit script") }
                        IconButton(onClick = { toDelete = o }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                }
            }
        }
        item { Row(Modifier.padding(40.dp)) {} }
    }
    toDelete?.let { o ->
        AlertDialog(
            onDismissRequest = { toDelete = null }, title = { Text("Delete \"${o.title}\"?") },
            confirmButton = { TextButton(onClick = { vm.deleteOutput(o); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

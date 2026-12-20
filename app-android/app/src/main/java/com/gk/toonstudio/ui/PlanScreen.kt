package com.gk.toonstudio.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.gk.toonstudio.model.Line
import com.gk.toonstudio.model.Tri
import com.gk.toonstudio.render.Col
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlanScreen(vm: MainViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    var raw by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showProjects by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("📋 Plan", fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 2.dp))

        SectionCard("AI ka jawab yahan paste karo") {
            OutlinedTextField(raw, { raw = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                label = { Text("Poora JSON jawab") }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { raw = pasteText(ctx) }) { Text("Clipboard se paste") }
                Button(enabled = raw.isNotBlank(), onClick = { if (vm.importPlan(raw)) raw = "" }) { Text("Plan banao ✨") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.loadDemo() }) { Text("Demo plan try karo") }
                TextButton(onClick = { showProjects = true }) { Text("Purane projects") }
            }
        }

        val p = vm.project
        if (p == null) {
            Text("Abhi koi plan nahi. Script tab se prompt copy karo ya demo try karo.", Modifier.padding(16.dp), color = Color.Gray)
            return@Column
        }
        val plan = p.plan
        val chars = vm.charMap()
        SectionCard(plan.title.get(vm.settings.onScreenLang).ifBlank { p.topic }) {
            Text("${plan.scenes.size} scenes • ${plan.scenes.sumOf { it.lines.size }} lines • voice: ${plan.voiceLanguage}", fontSize = 13.sp, color = Color.Gray)
            if (vm.pendingNewChars.isNotEmpty()) Text("🆕 Library mein jude: " + vm.pendingNewChars.joinToString { it.name }, color = Color(0xFF2B8A3E))
            vm.planIssues.take(8).forEach { Text("⚠️ $it", fontSize = 12.sp, color = Color(0xFFE8590C)) }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.tab = 3 }) { Text("Studio mein chalo →") }
                OutlinedButton(onClick = { copyText(ctx, "plan", vm.planJson()); vm.toast = "Plan JSON copy hua" }) { Text("JSON copy") }
            }
        }
        plan.scenes.forEachIndexed { si, sc ->
            SectionCard("Scene ${si + 1} • ${sc.bg}" + (sc.card?.let { " • ${it.get(vm.settings.onScreenLang)}" } ?: "")) {
                if (sc.chart != null) Text("📈 Chart: ${sc.chart.title.en} (${sc.chart.type})", fontSize = 12.sp)
                sc.onScreen.forEach { Text("🔤 ${it.style}: ${it.text.get(vm.settings.onScreenLang)}", fontSize = 12.sp) }
                sc.lines.forEachIndexed { li, ln ->
                    val c = chars[ln.who]
                    Row(Modifier.fillMaxWidth().clickable { editing = si to li }.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(12.dp).padding(top = 4.dp).background(Color(Col.parse(c?.fill, android.graphics.Color.GRAY)), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${c?.name ?: ln.who} • ${ln.emotion} • ${ln.action}" + (ln.fx?.let { " • $it" } ?: ""), fontSize = 11.sp, color = Color.Gray)
                            Text(ln.say, fontSize = 14.sp)
                            Text(ln.cap.get(vm.settings.captionLang), fontSize = 12.sp, color = Color(0xFF5F3DC4))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    editing?.let { (si, li) ->
        val p = vm.project ?: return@let
        val ln = p.plan.scenes.getOrNull(si)?.lines?.getOrNull(li) ?: return@let
        LineEditor(vm, ln, onSave = { nl ->
            val scenes = p.plan.scenes.toMutableList()
            val lines = scenes[si].lines.toMutableList(); lines[li] = nl
            scenes[si] = scenes[si].copy(lines = lines)
            vm.updatePlan(p.plan.copy(scenes = scenes)); editing = null
        }, onClose = { editing = null })
    }

    if (showProjects) AlertDialog(onDismissRequest = { showProjects = false }, confirmButton = { TextButton(onClick = { showProjects = false }) { Text("Band") } },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                val list = vm.projects.list()
                if (list.isEmpty()) Text("Koi project nahi")
                list.forEach { pr ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { vm.openProject(pr); showProjects = false }) {
                            Text(pr.topic, fontWeight = FontWeight.SemiBold); Text(fmt.format(Date(pr.created)), fontSize = 11.sp, color = Color.Gray)
                        }
                        TextButton(onClick = { vm.deleteProject(pr); showProjects = false }) { Text("Delete", color = Color.Red) }
                    }
                }
            }
        })
}

@Composable
private fun LineEditor(vm: MainViewModel, ln: Line, onSave: (Line) -> Unit, onClose: () -> Unit) {
    var say by remember { mutableStateOf(ln.say) }
    var tone by remember { mutableStateOf(ln.tone) }
    var emotion by remember { mutableStateOf(ln.emotion) }
    var action by remember { mutableStateOf(ln.action) }
    var who by remember { mutableStateOf(ln.who) }
    var en by remember { mutableStateOf(ln.cap.en) }
    var hi by remember { mutableStateOf(ln.cap.hi) }
    var hg by remember { mutableStateOf(ln.cap.hinglish) }
    AlertDialog(onDismissRequest = onClose,
        confirmButton = { Button(onClick = { onSave(ln.copy(who = who.trim(), say = say, tone = tone, emotion = emotion.trim(), action = action.trim(), cap = Tri(en, hi, hg))) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(who, { who = it }, label = { Text("Kaun bolega (id): " + vm.characters.joinToString(", ") { it.id }) })
                OutlinedTextField(say, { say = it }, label = { Text("Voice text (say)") })
                OutlinedTextField(tone, { tone = it }, label = { Text("Tone") })
                OutlinedTextField(emotion, { emotion = it }, label = { Text("Emotion: " + com.gk.toonstudio.render.Emotions.all.joinToString(", ")) })
                OutlinedTextField(action, { action = it }, label = { Text("Action: " + com.gk.toonstudio.render.Actions.all.joinToString(", ")) })
                OutlinedTextField(en, { en = it }, label = { Text("Caption English") })
                OutlinedTextField(hi, { hi = it }, label = { Text("Caption Hindi") })
                OutlinedTextField(hg, { hg = it }, label = { Text("Caption Hinglish") })
                Text("Voice text badla to sirf is line ki awaaz dobara banegi.", fontSize = 11.sp, color = Color.Gray)
            }
        })
}

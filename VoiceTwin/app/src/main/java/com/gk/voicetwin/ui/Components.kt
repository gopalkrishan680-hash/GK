package com.gk.voicetwin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gk.voicetwin.audio.Player
import com.gk.voicetwin.dsp.QualityReport
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun StepCard(step: String?, title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step != null) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Accent),
                        contentAlignment = Alignment.Center,
                    ) { Text(step, fontWeight = FontWeight.Bold, color = Color.White) }
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
fun Waveform(peaks: FloatArray?, color: Color = Accent, playingFile: File? = null, modifier: Modifier = Modifier) {
    val playing = playingFile != null && Player.playingPath == playingFile.absolutePath
    var pos by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        pos = 0f
        while (playing) { pos = Player.positionFraction(); delay(50) }
    }
    Canvas(modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val p = peaks ?: return@Canvas
        val bw = size.width / p.size
        val mid = size.height / 2
        p.forEachIndexed { i, v ->
            val h = (v * size.height * 0.9f).coerceAtLeast(2f)
            val c = if (playing && i.toFloat() / p.size <= pos) Accent2 else color
            drawRoundRect(c, Offset(i * bw + bw * 0.15f, mid - h / 2), Size(bw * 0.7f, h), CornerRadius(2f, 2f))
        }
    }
}

@Composable
fun PlayButton(file: File, label: String, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val playing = Player.playingPath == file.absolutePath
    FilledTonalButton(onClick = { Player.toggle(file) }, enabled = enabled && file.exists(), modifier = modifier) {
        Icon(if (playing) Icons.Default.Stop else Icons.Default.PlayArrow, null)
        Spacer(Modifier.width(6.dp))
        Text(if (playing) "Stop" else label)
    }
}

@Composable
fun LevelMeter(level: Float) {
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val c = when { level > 0.95f -> Bad; level > 0.7f -> Warn; else -> Accent2 }
        Box(Modifier.fillMaxWidth(level.coerceIn(0f, 1f)).height(10.dp).background(c))
    }
}

@Composable
fun QualityView(r: QualityReport, title: String) {
    val c = when { r.score >= 85 -> Accent2; r.score >= 70 -> Accent; r.score >= 50 -> Warn; else -> Bad }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$title: ", style = MaterialTheme.typography.bodyMedium)
            Text("${r.score}/100 ${r.label}", color = c, fontWeight = FontWeight.Bold)
        }
        Text(
            "Speech %.0fs of %.0fs · Noise gap %.0f dB · Peak %.1f dB".format(r.speechSec, r.durationSec, r.snrDb, r.peakDb),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        r.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(format(value), style = MaterialTheme.typography.bodyMedium, color = Accent2)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

fun fmtTime(sec: Double): String {
    val s = sec.toInt(); return "%d:%02d".format(s / 60, s % 60)
}


/** Shown for voices learned before v1.3 (old cleaner damaged the voice's harmonics). */
@androidx.compose.runtime.Composable
fun UpgradeVoiceCard(vm: AppViewModel) {
    val v = vm.currentVoice ?: return
    if (v.embedding == null || v.engineVersion >= 2) return
    StepCard(null, "✨ Upgrade your voice (recommended)",
        "VoiceTwin 1.3 has a new, gentler cleaner. Your voice was learned with the old one, which can make voiceovers sound thick or robotic. One tap re-cleans your original sample and re-learns your voice.") {
        androidx.compose.material3.Button(onClick = { vm.upgradeVoice() }, enabled = vm.busy == null && v.consent) {
            androidx.compose.material3.Text("Upgrade my voice")
        }
    }
}

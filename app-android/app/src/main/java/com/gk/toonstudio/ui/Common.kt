package com.gk.toonstudio.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.render.CharacterRig
import com.gk.toonstudio.render.Pose

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.padding(3.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun LangPicker(value: Lang, onPick: (Lang) -> Unit) {
    Row {
        Lang.entries.forEach { l ->
            FilterChip(selected = value == l, onClick = { onPick(l) }, label = { Text(l.label) })
            Spacer(Modifier.width(6.dp))
        }
    }
}

/** Character ko zinda (saans leta, palak jhapakta) dikhata hai. */
@Composable
fun CharacterPreview(spec: CharacterSpec, modifier: Modifier, emotion: String = "happy", action: String = "idle", talking: Boolean = false) {
    val rig = remember { CharacterRig() }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spec.id) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    Canvas(modifier) {
        val s = size.height / (rig.heightUnits(spec) * 1.2f) / spec.scale.coerceAtLeast(0.5f)
        val blinkPh = t % 3.3f
        drawIntoCanvas { c ->
            rig.draw(c.nativeCanvas, spec, Pose(
                x = size.width / 2, groundY = size.height * 0.95f, scale = s, t = t,
                emotion = emotion, action = action, actionT = t % 3f,
                talk = if (talking) (0.5f + 0.5f * kotlin.math.sin(t * 15f)) else 0f, speaking = talking,
                blink = if (blinkPh < 0.14f) kotlin.math.sin(blinkPh / 0.14f * 3.14f) else 0f,
            ))
        }
    }
}

/** Clipboard mein copy karta hai. Fail hone par false (tab Share use karein). */
fun copyText(ctx: Context, label: String, text: String): Boolean = try {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    true
} catch (e: Exception) {
    false
}

/** Text ko seedha kisi app (Claude, Gemini, ChatGPT, WhatsApp...) mein bhejta hai. */
fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, "Send prompt to").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun pasteText(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
}

fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

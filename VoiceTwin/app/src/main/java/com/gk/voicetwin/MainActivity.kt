package com.gk.voicetwin

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gk.voicetwin.ui.AppViewModel
import com.gk.voicetwin.ui.ConvertScreen
import com.gk.voicetwin.ui.LibraryScreen
import com.gk.voicetwin.ui.RecordTarget
import com.gk.voicetwin.ui.ScriptScreen
import com.gk.voicetwin.ui.Tab
import com.gk.voicetwin.ui.ToolsScreen
import com.gk.voicetwin.ui.VoiceScreen
import com.gk.voicetwin.ui.VoiceTwinTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShare(intent)
        setContent {
            VoiceTwinTheme {
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(vm.message) {
                    vm.message?.let { snack.showSnackbar(it); vm.message = null }
                }
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snack) },
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            listOf(
                                Triple(Tab.Voice, "My Voice", Icons.Default.Face),
                                Triple(Tab.Script, "Script", Icons.Default.EditNote),
                                Triple(Tab.Convert, "Convert", Icons.Default.RecordVoiceOver),
                                Triple(Tab.Library, "Library", Icons.Default.LibraryMusic),
                                Triple(Tab.Tools, "Tools", Icons.Default.Build),
                            ).forEach { (t, label, icon) ->
                                NavigationBarItem(selected = vm.tab == t, onClick = { vm.tab = t },
                                    icon = { Icon(icon, label) }, label = { Text(label, maxLines = 1) })
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        when (vm.tab) {
                            Tab.Voice -> VoiceScreen(vm)
                            Tab.Script -> ScriptScreen(vm)
                            Tab.Convert -> ConvertScreen(vm)
                            Tab.Library -> LibraryScreen(vm)
                            Tab.Tools -> ToolsScreen(vm)
                        }
                        vm.busy?.let { BusyOverlay(it, vm.progress) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Audio shared from another app (e.g. a recorder or video editor) becomes the voiceover. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { intent.type?.startsWith("text/") == true }?.let {
            vm.updateScript(androidx.compose.ui.text.input.TextFieldValue(it)); vm.tab = Tab.Script; return
        }
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        uri?.let { vm.tab = Tab.Convert; vm.importAudio(RecordTarget.Voiceover, it) }
    }
}

@androidx.compose.runtime.Composable
private fun BusyOverlay(text: String, progress: Float) {
    Box(
        Modifier.fillMaxSize().background(Color(0xAA000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Card(Modifier.fillMaxWidth().padding(32.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text, style = MaterialTheme.typography.titleMedium)
                if (progress > 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (progress > 0f) Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

package com.gk.drawai

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.gk.drawai.ui.EditorScreen
import com.gk.drawai.ui.HomeScreen
import com.gk.drawai.ui.MainViewModel
import com.gk.drawai.ui.PlayerScreen
import com.gk.drawai.ui.Screen
import com.gk.drawai.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            AppTheme {
                BackHandler(enabled = vm.screen != Screen.Home) {
                    when (vm.screen) {
                        Screen.Editor -> vm.closeEditor()
                        Screen.Player -> vm.screen = Screen.Editor
                        Screen.Settings -> vm.screen = if (vm.project != null) Screen.Editor else Screen.Home
                        Screen.Home -> Unit
                    }
                }
                when (vm.screen) {
                    Screen.Home -> HomeScreen(vm)
                    Screen.Editor -> EditorScreen(vm)
                    Screen.Player -> PlayerScreen(vm)
                    Screen.Settings -> SettingsScreen(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        if (uri != null) vm.receiveShared(uri)
    }

    override fun onPause() {
        super.onPause()
        vm.flushSave()
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFFB9A4FF), secondary = Color(0xFFFFB74D))
        else -> lightColorScheme(primary = Color(0xFF6A3DE8), secondary = Color(0xFFFF8F00))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

package com.gk.studio3d

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.media3.common.util.UnstableApi
import com.gk.studio3d.model.ClipType
import com.gk.studio3d.ui.HomeScreen
import com.gk.studio3d.ui.PhotoEditorScreen
import com.gk.studio3d.ui.VideoEditorScreen

@UnstableApi
class MainActivity : ComponentActivity() {
    private val vm: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFFB74D),
                    onPrimary = Color(0xFF231300),
                    secondary = Color(0xFF7986CB),
                    background = Color(0xFF101014),
                    surface = Color(0xFF101014),
                    surfaceVariant = Color(0xFF22222B),
                    surfaceContainer = Color(0xFF1A1A22),
                ),
            ) {
                Surface {
                    var editing by rememberSaveable { mutableStateOf<String?>(null) }
                    val clip = vm.project.clips.firstOrNull { it.id == editing }
                    if (clip == null) {
                        HomeScreen(vm, onEdit = { editing = it })
                    } else {
                        BackHandler { editing = null }
                        when (clip.type) {
                            ClipType.PHOTO -> PhotoEditorScreen(vm, clip, onBack = { editing = null })
                            ClipType.VIDEO -> VideoEditorScreen(vm, clip, onBack = { editing = null })
                        }
                    }
                }
            }
        }
    }
}

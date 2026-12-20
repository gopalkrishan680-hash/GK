package com.gk.toonstudio

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.gk.toonstudio.ui.CharactersScreen
import com.gk.toonstudio.ui.MainViewModel
import com.gk.toonstudio.ui.PlanScreen
import com.gk.toonstudio.ui.ScriptScreen
import com.gk.toonstudio.ui.SettingsScreen
import com.gk.toonstudio.ui.StudioScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFFD6336C), secondary = Color(0xFF7048E8), tertiary = Color(0xFF1C7ED6),
                    background = Color(0xFFF6EEF7), surface = Color(0xFFFFFBFE), surfaceVariant = Color(0xFFF3E3EE),
                    primaryContainer = Color(0xFFFFD8E6), secondaryContainer = Color(0xFFE5DBFF),
                )
            ) {
                LaunchedEffect(vm.toast) {
                    vm.toast?.let { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show(); vm.toast = null }
                }
                val tabs = listOf(
                    "Script" to Icons.Filled.Description, "Plan" to Icons.Filled.ViewList, "Characters" to Icons.Filled.Face,
                    "Studio" to Icons.Filled.Movie, "Settings" to Icons.Filled.Settings,
                )
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(containerColor = Color.White) {
                            tabs.forEachIndexed { i, (name, icon) ->
                                NavigationBarItem(selected = vm.tab == i, onClick = { vm.tab = i },
                                    icon = { Icon(icon, name) }, label = { Text(name) })
                            }
                        }
                    }
                ) { pad ->
                    val m = Modifier.padding(pad)
                    when (vm.tab) {
                        0 -> ScriptScreen(vm, m)
                        1 -> PlanScreen(vm, m)
                        2 -> CharactersScreen(vm, m)
                        3 -> StudioScreen(vm, m)
                        else -> SettingsScreen(vm, m)
                    }
                }
            }
        }
    }
}

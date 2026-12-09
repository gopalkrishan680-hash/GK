package com.gk.voicetwin.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF8C6BFF)
val Accent2 = Color(0xFF1DE9B6)
val Warn = Color(0xFFFFB74D)
val Bad = Color(0xFFFF6E6E)

private val scheme = darkColorScheme(
    primary = Accent, onPrimary = Color.White,
    secondary = Accent2, onSecondary = Color.Black,
    tertiary = Warn,
    background = Color(0xFF0F0D17), onBackground = Color(0xFFECE9F5),
    surface = Color(0xFF181524), onSurface = Color(0xFFECE9F5),
    surfaceVariant = Color(0xFF231F33), onSurfaceVariant = Color(0xFFB8B2CC),
    surfaceContainer = Color(0xFF1C1829), surfaceContainerHigh = Color(0xFF241F35),
    outline = Color(0xFF3B3552), error = Bad,
)

@Composable
fun VoiceTwinTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

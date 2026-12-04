package com.allarme.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AllarmeColors = darkColorScheme(
    primary = Color(0xFFFF7A45),
    onPrimary = Color(0xFF1A0A00),
    primaryContainer = Color(0xFF5C2A12),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFFFB74D),
    onSecondary = Color(0xFF1F1300),
    secondaryContainer = Color(0xFF3A2E22),
    onSecondaryContainer = Color(0xFFFFE0B2),
    background = Color(0xFF0F0F14),
    onBackground = Color(0xFFEDEDF2),
    surface = Color(0xFF15151C),
    onSurface = Color(0xFFEDEDF2),
    surfaceVariant = Color(0xFF24242F),
    onSurfaceVariant = Color(0xFFC4C4D0),
    error = Color(0xFFFF5C5C),
)

@Composable
fun AllarmeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AllarmeColors, content = content)
}

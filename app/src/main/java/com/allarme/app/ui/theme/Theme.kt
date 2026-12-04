package com.allarme.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.allarme.app.settings.AppSettings
import com.allarme.app.settings.ThemeMode
import com.allarme.app.settings.UiSettings

/** Current UI settings, available to every screen. */
val LocalUiSettings = staticCompositionLocalOf { UiSettings() }

/** True when the resolved theme is dark (after applying the theme-mode setting). */
val LocalIsDarkTheme = staticCompositionLocalOf { true }

private fun darkScheme(accent: Color): ColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = lerp(accent, Color.Black, 0.85f),
    primaryContainer = lerp(accent, Color.Black, 0.65f),
    onPrimaryContainer = lerp(accent, Color.White, 0.8f),
    secondary = lerp(accent, Color.White, 0.35f),
    onSecondary = Color(0xFF1F1300),
    secondaryContainer = lerp(accent, Color(0xFF24242F), 0.8f),
    onSecondaryContainer = lerp(accent, Color.White, 0.75f),
    background = Color(0xFF0F0F14),
    onBackground = Color(0xFFEDEDF2),
    surface = Color(0xFF15151C),
    onSurface = Color(0xFFEDEDF2),
    surfaceVariant = Color(0xFF24242F),
    onSurfaceVariant = Color(0xFFC4C4D0),
    surfaceContainerLow = Color(0xFF18181F),
    surfaceContainer = Color(0xFF1B1B23),
    surfaceContainerHigh = Color(0xFF202029),
    error = Color(0xFFFF5C5C),
)

private fun lightScheme(accent: Color): ColorScheme = lightColorScheme(
    primary = lerp(accent, Color.Black, 0.15f),
    onPrimary = Color.White,
    primaryContainer = lerp(accent, Color.White, 0.75f),
    onPrimaryContainer = lerp(accent, Color.Black, 0.65f),
    secondary = lerp(accent, Color.Black, 0.35f),
    onSecondary = Color.White,
    secondaryContainer = lerp(accent, Color.White, 0.85f),
    onSecondaryContainer = lerp(accent, Color.Black, 0.6f),
    background = Color(0xFFFAF8F6),
    onBackground = Color(0xFF1B1B20),
    surface = Color.White,
    onSurface = Color(0xFF1B1B20),
    surfaceVariant = Color(0xFFF0ECE8),
    onSurfaceVariant = Color(0xFF55505A),
    surfaceContainerLow = Color(0xFFF7F3F0),
    surfaceContainer = Color(0xFFF3EFEB),
    surfaceContainerHigh = Color(0xFFEDE8E4),
    error = Color(0xFFD32F2F),
)

private fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF161616),
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF0C0C0C),
    surfaceContainerHigh = Color(0xFF121212),
)

@Composable
fun AllarmeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings by AppSettings.flow(context).collectAsState()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = Color(settings.accent.argb)
    var scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkScheme(accent)
        else -> lightScheme(accent)
    }
    if (dark && settings.pureBlack) scheme = scheme.pureBlack()

    CompositionLocalProvider(
        LocalUiSettings provides settings,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

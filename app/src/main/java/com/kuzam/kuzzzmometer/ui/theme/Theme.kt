package com.kuzam.kuzzzmometer.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val NeonDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = BgDeep,
    primaryContainer = NeonCyan.copy(alpha = 0.18f),
    onPrimaryContainer = NeonCyan,

    secondary = NeonMagenta,
    onSecondary = BgDeep,
    secondaryContainer = NeonMagenta.copy(alpha = 0.18f),
    onSecondaryContainer = NeonMagenta,

    tertiary = NeonViolet,
    onTertiary = BgDeep,
    tertiaryContainer = NeonViolet.copy(alpha = 0.18f),
    onTertiaryContainer = NeonViolet,

    background = BgDeep,
    onBackground = TextPrimary,

    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgElevated,
    onSurfaceVariant = TextSecondary,

    outline = BorderSubtle,
    outlineVariant = BorderSubtle,

    error = ZoneDanger,
    onError = BgDeep,
    errorContainer = ZoneDanger.copy(alpha = 0.18f),
    onErrorContainer = ZoneDanger,
)

/**
 * Тёмная неоновая тема. Светлая тема не поддерживается по требованию ТЗ.
 * Параметр [darkTheme] игнорируется — приложение всегда в тёмной теме.
 */
@Composable
fun KuzzzmometerTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = NeonDarkColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

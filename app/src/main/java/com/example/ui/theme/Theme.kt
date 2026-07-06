package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val EdgeDarkColorScheme = darkColorScheme(
    primary = EdgeBlue,
    onPrimary = Color.White,
    secondary = EdgeBlueLight,
    onSecondary = Color.White,
    tertiary = InPrivateAccent,
    background = EdgeDarkBg,
    onBackground = EdgeTextPrimary,
    surface = EdgeDarkSurface,
    onSurface = EdgeTextPrimary,
    surfaceVariant = EdgeDarkSurfaceVariant,
    onSurfaceVariant = EdgeTextSecondary,
    outline = EdgeBorder
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force Dark Theme as requested by the user
    content: @Composable () -> Unit
) {
    val colorScheme = EdgeDarkColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            
            val windowInsetsController = WindowCompat.getInsetsController(window, view)
            // Since it's a dark theme, we want light status bar icons
            windowInsetsController.isAppearanceLightStatusBars = false
            windowInsetsController.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

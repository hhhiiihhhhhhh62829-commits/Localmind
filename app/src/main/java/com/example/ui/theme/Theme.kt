package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape

private val LocalMindDarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Color(0xFF042218),
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = Emerald400,
    secondary = Emerald400,
    onSecondary = Color(0xFF052E20),
    secondaryContainer = EmeraldTintSurface,
    onSecondaryContainer = Emerald400,
    tertiary = Amber500,
    onTertiary = Color(0xFF281700),
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = Amber400,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianCard,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianCard,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF282D37),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF222630),
    error = Rose500,
    onError = Color.White,
    errorContainer = RoseContainer,
    onErrorContainer = Rose400
)

val LocalMindShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LocalMindTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = LocalMindDarkColorScheme,
        typography = LocalMindTypography,
        shapes = LocalMindShapes,
        content = content
    )
}

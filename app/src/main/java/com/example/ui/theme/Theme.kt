package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = RedRockVermilion,
    onPrimary = Color.White,
    secondary = RedRockGold,
    onSecondary = RedRockObsidian,
    tertiary = RedRockSlate,
    background = RedRockGreyBg,
    onBackground = RedRockTextPrimary,
    surface = RedRockGreySurface,
    onSurface = RedRockTextPrimary,
    surfaceVariant = RedRockGreyCard,
    onSurfaceVariant = RedRockTextMuted,
    outline = RedRockGreyBorder
)

private val LightColorScheme = lightColorScheme(
    primary = RedRockVermilion,
    onPrimary = Color.White,
    secondary = RedRockSlate,
    onSecondary = Color.White,
    tertiary = RedRockGold,
    background = RedRockCream,
    onBackground = RedRockSlateDark,
    surface = Color.White,
    onSurface = RedRockSlateDark
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

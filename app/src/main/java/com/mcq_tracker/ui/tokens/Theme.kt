package com.mcq_tracker.ui.tokens

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(McqColors.LightPrimary),
    onPrimary = Color(McqColors.LightOnPrimary),
    primaryContainer = Color(McqColors.LightPrimaryContainer),
    onPrimaryContainer = Color(McqColors.LightOnPrimaryContainer),
    surface = Color(McqColors.LightSurface),
    onSurface = Color(McqColors.LightOnSurface),
    surfaceVariant = Color(McqColors.LightSurfaceVariant),
    outline = Color(McqColors.LightOutline),
    error = Color(McqColors.LightError)
)

private val DarkScheme = darkColorScheme(
    primary = Color(McqColors.DarkPrimary),
    onPrimary = Color(McqColors.DarkOnPrimary),
    primaryContainer = Color(McqColors.DarkPrimaryContainer),
    onPrimaryContainer = Color(McqColors.DarkOnPrimaryContainer),
    surface = Color(McqColors.DarkSurface),
    onSurface = Color(McqColors.DarkOnSurface),
    surfaceVariant = Color(McqColors.DarkSurfaceVariant),
    outline = Color(McqColors.DarkOutline),
    error = Color(McqColors.DarkError)
)

@Composable
fun McqTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = McqTypography,
        content = content
    )
}

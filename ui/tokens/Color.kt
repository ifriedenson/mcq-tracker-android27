package com.mcq_tracker.ui.tokens

import androidx.compose.ui.graphics.Color

// M3 Expressive — calm exam-prep: ink/paper + one restrained indigo accent.
// No purple-blue gradient. One accent, high contrast, light/dark pair.
object McqColors {
    // Light
    const val LightPrimary = 0xFF3342CC // restrained indigo, not neon gradient
    const val LightOnPrimary = 0xFFFFFFFF
    const val LightPrimaryContainer = 0xFFDEE0FF
    const val LightOnPrimaryContainer = 0xFF0A0F66
    const val LightSurface = 0xFFFBF8F2 // warm paper
    const val LightOnSurface = 0xFF1A1B21
    const val LightSurfaceVariant = 0xFFE3E1E9
    const val LightOutline = 0xFF767680
    const val LightSuccess = 0xFF1B7A3D
    const val LightError = 0xFFB3261E
    const val LightWarn = 0xFF8A5100

    // Dark
    const val DarkPrimary = 0xFFBEC2FF
    const val DarkOnPrimary = 0xFF0A0F66
    const val DarkPrimaryContainer = 0xFF2E3AAC
    const val DarkOnPrimaryContainer = 0xFFDEE0FF
    const val DarkSurface = 0xFF131318
    const val DarkOnSurface = 0xFFE5E1E9
    const val DarkSurfaceVariant = 0xFF46464F
    const val DarkOutline = 0xFF90909A
    const val DarkSuccess = 0xFF6DD58A
    const val DarkError = 0xFFFFB4AB

    fun primary(dark: Boolean) = Color(if (dark) DarkPrimary else LightPrimary)
    fun surface(dark: Boolean) = Color(if (dark) DarkSurface else LightSurface)
}

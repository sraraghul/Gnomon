package com.example.gnomon.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB74D),          // Warm Sundial Amber
    onPrimary = Color(0xFF2B1700),
    primaryContainer = Color(0xFF4A2800),
    onPrimaryContainer = Color(0xFFFFDDB3),
    secondary = Color(0xFF80CBC4),        // Crisp Teal for Safe/Local badges
    onSecondary = Color(0xFF003733),
    secondaryContainer = Color(0xFF004F4A),
    onSecondaryContainer = Color(0xFFA2F2EA),
    background = Color(0xFF111318),
    surface = Color(0xFF181B22),
    surfaceVariant = Color(0xFF232732),
    onSurface = Color(0xFFE3E6EE),
    onSurfaceVariant = Color(0xFF9BA1B0)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF8B5000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB3),
    onPrimaryContainer = Color(0xFF2B1700),
    secondary = Color(0xFF006A63),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFA2F2EA),
    onSecondaryContainer = Color(0xFF00201D),
    background = Color(0xFFF7F8FC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8ECF4),
    onSurface = Color(0xFF181B22),
    onSurfaceVariant = Color(0xFF4F5666)
)

@Composable
fun GnomonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content
    )
}
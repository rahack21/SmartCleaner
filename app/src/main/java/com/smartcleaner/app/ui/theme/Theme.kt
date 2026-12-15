package com.smartcleaner.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F9D76),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3F5E8),
    onPrimaryContainer = Color(0xFF00382A),
    secondary = Color(0xFF3F6CF0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5FF),
    tertiary = Color(0xFFEE8A1F),
    tertiaryContainer = Color(0xFFFFE4C8),
    error = Color(0xFFD93B3B),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF151A18),
    surface = Color.White,
    onSurface = Color(0xFF151A18),
    surfaceVariant = Color(0xFFEAEFEC),
    onSurfaceVariant = Color(0xFF5B6560),
    outlineVariant = Color(0xFFDCE3DF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CD9A8),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0B4D3B),
    onPrimaryContainer = Color(0xFFD3F5E8),
    secondary = Color(0xFF9DB4FF),
    onSecondary = Color(0xFF0B2A80),
    secondaryContainer = Color(0xFF22377A),
    tertiary = Color(0xFFFFB870),
    tertiaryContainer = Color(0xFF5A3200),
    error = Color(0xFFFF8A80),
    background = Color(0xFF0E1311),
    onBackground = Color(0xFFE3E9E6),
    surface = Color(0xFF161C1A),
    onSurface = Color(0xFFE3E9E6),
    surfaceVariant = Color(0xFF242C29),
    onSurfaceVariant = Color(0xFFA9B4AF),
    outlineVariant = Color(0xFF323B37),
)

@Composable
fun SmartCleanerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}

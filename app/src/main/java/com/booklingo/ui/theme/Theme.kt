package com.booklingo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BookLingoColors {
    val Green700     = Color(0xFF2C5F4A)
    val Green500     = Color(0xFF5A9E82)
    val Green100     = Color(0xFFE8F2ED)
    val Background   = Color(0xFFF7F5F0)
    val Surface      = Color(0xFFFFFFFF)
    val Card         = Color(0xFFFDFCFA)
    val TextPrimary  = Color(0xFF1A1814)
    val TextMuted    = Color(0xFF7A7670)
    val TextHint     = Color(0xFFB5B2AC)
    val Orange       = Color(0xFFD4602A)
    val OrangeLight  = Color(0xFFFDF0E8)
    val Border       = Color(0x14000000)
    val DarkBackground = Color(0xFF1A1814)
    val DarkSurface    = Color(0xFF2A2824)
    val DarkCard       = Color(0xFF242220)
    val DarkText       = Color(0xFFF0EDE8)
    val DarkMuted      = Color(0xFF8A8780)
}

private val LightColors = lightColorScheme(
    primary          = BookLingoColors.Green700,
    onPrimary        = Color.White,
    primaryContainer = BookLingoColors.Green100,
    onPrimaryContainer = BookLingoColors.Green700,
    background       = BookLingoColors.Background,
    onBackground     = BookLingoColors.TextPrimary,
    surface          = BookLingoColors.Surface,
    onSurface        = BookLingoColors.TextPrimary,
    surfaceVariant   = BookLingoColors.Card,
    onSurfaceVariant = BookLingoColors.TextMuted,
    secondary        = BookLingoColors.Orange,
    onSecondary      = Color.White,
    outline          = BookLingoColors.Border,
)

private val DarkColors = darkColorScheme(
    primary          = BookLingoColors.Green500,
    onPrimary        = Color.White,
    primaryContainer = Color(0xFF1A3D2A),
    onPrimaryContainer = BookLingoColors.Green100,
    background       = BookLingoColors.DarkBackground,
    onBackground     = BookLingoColors.DarkText,
    surface          = BookLingoColors.DarkSurface,
    onSurface        = BookLingoColors.DarkText,
    surfaceVariant   = BookLingoColors.DarkCard,
    onSurfaceVariant = BookLingoColors.DarkMuted,
    secondary        = BookLingoColors.Orange,
    onSecondary      = Color.White,
    outline          = Color(0x30FFFFFF),
)

@Composable
fun BookLingoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
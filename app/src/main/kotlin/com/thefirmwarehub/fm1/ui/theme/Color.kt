package com.thefirmwarehub.fm1.ui.theme

import androidx.compose.ui.graphics.Color

// Firmware Hub brand: phosphor violet and signal cyan on a studio-dark ground.
val PhosphorViolet = Color(0xFF7C5CFF)
val PhosphorVioletDark = Color(0xFF9F8BFF)
val SignalCyan = Color(0xFF22D3EE)
val SignalCyanDark = Color(0xFF67E8F9)
val StudioBlack = Color(0xFF12101A)
val StudioSurface = Color(0xFF1B1726)
val StudioSurfaceVariant = Color(0xFF2A2438)
val PaperWhite = Color(0xFFFFFBFE)
val PaperTint = Color(0xFFF4EFFF)

val LightScheme = androidx.compose.material3.lightColorScheme(
    primary = PhosphorViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5DEFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = SignalCyan,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFFCFF5FF),
    onSecondaryContainer = Color(0xFF001F26),
    tertiary = Color(0xFF7D5260),
    background = PaperWhite,
    surface = PaperWhite,
    surfaceVariant = PaperTint,
    onSurface = Color(0xFF1C1B1F),
    onSurfaceVariant = Color(0xFF49454F),
)

val DarkScheme = androidx.compose.material3.darkColorScheme(
    primary = PhosphorVioletDark,
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = SignalCyanDark,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF004E5A),
    onSecondaryContainer = Color(0xFFCFF5FF),
    tertiary = Color(0xFFEFB8C8),
    background = StudioBlack,
    surface = StudioSurface,
    surfaceVariant = StudioSurfaceVariant,
    onSurface = Color(0xFFE6E1E5),
    onSurfaceVariant = Color(0xFFCAC4D0),
)
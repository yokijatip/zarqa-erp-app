package com.yoki.zarqaproduction.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Batik Indigo: sama dengan token `.zq` di web (src/routes/layout.css).
private val Indigo = Color(0xFF1D2B53)
private val IndigoMid = Color(0xFF2D4A9A)
private val Cream = Color(0xFFF6F1E6)
private val Paper = Color(0xFFFFFDF8)
private val WarmLine = Color(0xFFDDD5C2)
private val Ink = Color(0xFF1C2233)
private val InkSoft = Color(0xFF565D70)

private val LightColorScheme = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E9F4),
    onPrimaryContainer = Indigo,
    secondary = IndigoMid,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E9F4),
    onSecondaryContainer = Indigo,
    tertiary = Color(0xFF8A4B2A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBECCB),
    onTertiaryContainer = Color(0xFF5F4206),
    background = Cream,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFECE5D3),
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Paper,
    surfaceContainer = Paper,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = Color(0xFFF1EBDD),
    outline = Color(0xFF857D6A),
    outlineVariant = WarmLine,
    error = Color(0xFFB3382C),
    onError = Color.White,
    errorContainer = Color(0xFFF8DFDB),
    onErrorContainer = Color(0xFF7A231A),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA9B8E8),
    onPrimary = Color(0xFF12204A),
    primaryContainer = Color(0xFF2A3C70),
    onPrimaryContainer = Color(0xFFE9E4D6),
    secondary = Color(0xFF8FA3D9),
    onSecondary = Color(0xFF12204A),
    secondaryContainer = Color(0xFF2A3C70),
    onSecondaryContainer = Color(0xFFE9E4D6),
    tertiary = Color(0xFFD9A184),
    onTertiary = Color(0xFF3F1F0D),
    tertiaryContainer = Color(0xFF4A3A12),
    onTertiaryContainer = Color(0xFFF5DFA6),
    background = Color(0xFF101524),
    onBackground = Color(0xFFECE8DC),
    surface = Color(0xFF181F33),
    onSurface = Color(0xFFECE8DC),
    surfaceVariant = Color(0xFF232B44),
    onSurfaceVariant = Color(0xFFB4B9C9),
    surfaceContainerLowest = Color(0xFF0C101C),
    surfaceContainerLow = Color(0xFF181F33),
    surfaceContainer = Color(0xFF181F33),
    surfaceContainerHigh = Color(0xFF1F2740),
    surfaceContainerHighest = Color(0xFF232B44),
    outline = Color(0xFF7C849E),
    outlineVariant = Color(0xFF333C57),
    error = Color(0xFFF2A097),
    onError = Color(0xFF4A0F09),
    errorContainer = Color(0xFF6B231B),
    onErrorContainer = Color(0xFFF8DFDB),
)

/** Isian kartu indigo (satu per layar). Teks di atasnya selalu putih. */
@Composable
fun zqIndigoCard(): Color = if (isSystemInDarkTheme()) Color(0xFF2A3C70) else Indigo

@Composable
fun ZarqaProductionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}

package com.yoki.zarqaproduction.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary              = Blue800,
    onPrimary            = Color.White,
    primaryContainer     = Blue100,
    onPrimaryContainer   = Blue700,

    secondary            = Teal700,
    onSecondary          = Color.White,
    secondaryContainer   = Teal100,
    onSecondaryContainer = Teal700,

    background           = Slate50,
    onBackground         = Slate800,

    surface              = Color.White,
    onSurface            = Slate800,
    surfaceVariant       = Slate100,
    onSurfaceVariant     = Slate500,

    outline              = Slate200,
    outlineVariant       = Slate200,

    error                = ErrorRed,
    onError              = Color.White,
    errorContainer       = ErrorRedLight,
    onErrorContainer     = ErrorRed,
)

private val DarkColorScheme = darkColorScheme(
    primary              = Color(0xFF60A5FA),
    onPrimary            = Color(0xFF071523),
    primaryContainer     = Color(0xFF1E3A8A),
    onPrimaryContainer   = Color(0xFFDBEAFE),

    secondary            = Color(0xFF2DD4BF),
    onSecondary          = Color(0xFF042F2E),
    secondaryContainer   = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),

    background           = Color(0xFF111827),
    onBackground         = Color(0xFFE5E7EB),

    surface              = Color(0xFF182235),
    onSurface            = Color(0xFFE5E7EB),
    surfaceVariant       = Color(0xFF243047),
    onSurfaceVariant     = Color(0xFFB6C2D1),

    outline              = Color(0xFF475569),
    outlineVariant       = Color(0xFF334155),

    error                = Color(0xFFF87171),
    onError              = Color.White,
    errorContainer       = Color(0xFF7F1D1D),
    onErrorContainer     = Color(0xFFFEE2E2),
)

@Composable
fun ZarqaProductionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = Typography,
        content     = content
    )
}

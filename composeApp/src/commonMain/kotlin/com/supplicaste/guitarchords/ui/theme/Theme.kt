package com.supplicaste.guitarchords.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta: madera cálida, ámbar y verde oliva sobre fondos crema.

private val Amber = Color(0xFFC97B26)
private val AmberDark = Color(0xFFFFB867)
private val Olive = Color(0xFF5E6B3C)
private val OliveLight = Color(0xFFB9C98A)
private val Clay = Color(0xFFB0503A)
private val ClayLight = Color(0xFFFFB4A0)

private val LightColors = lightColorScheme(
    primary = Amber,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB8),
    onPrimaryContainer = Color(0xFF2C1600),
    secondary = Olive,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EBC0),
    onSecondaryContainer = Color(0xFF1A2000),
    tertiary = Clay,
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFDF8F0),
    onBackground = Color(0xFF1F1B16),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF1F1B16),
    surfaceVariant = Color(0xFFF0E4D4),
    onSurfaceVariant = Color(0xFF4F4539),
    outline = Color(0xFF817567),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = AmberDark,
    onPrimary = Color(0xFF462A00),
    primaryContainer = Color(0xFF653E00),
    onPrimaryContainer = Color(0xFFFFDDB8),
    secondary = OliveLight,
    onSecondary = Color(0xFF2C3400),
    secondaryContainer = Color(0xFF444D25),
    onSecondaryContainer = Color(0xFFE1EBC0),
    tertiary = ClayLight,
    onTertiary = Color(0xFF5F1600),
    background = Color(0xFF17140F),
    onBackground = Color(0xFFEBE1D4),
    surface = Color(0xFF1E1A15),
    onSurface = Color(0xFFEBE1D4),
    surfaceVariant = Color(0xFF4F4539),
    onSurfaceVariant = Color(0xFFD3C5B4),
    outline = Color(0xFF9C8F7F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

@Composable
fun GuitarChordsTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}

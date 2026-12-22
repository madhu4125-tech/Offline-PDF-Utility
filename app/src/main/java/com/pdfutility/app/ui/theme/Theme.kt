package com.pdfutility.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = TealOnContainer,
    secondary = SlateNavy,
    onSecondary = Color.White,
    background = PearlBackground,
    onBackground = SlateNavy,
    surface = SurfaceWhite,
    onSurface = SlateNavy,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = SlateMuted,
    outline = BorderLight,
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun OfflinePdfTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class OyaAccentColors(
    val lime: Color = OyaLime,
    val orange: Color = OyaOrange,
    val coral: Color = OyaCoral,
    val gold: Color = OyaGold,
    val purple: Color = OyaPurple,
    val cardElevated: Color = OyaCardElevated,
    val border: Color = OyaBorder,
    val success: Color = OyaSuccess,
    val muted: Color = OyaTextMuted
)

val LocalOyaColors = staticCompositionLocalOf { OyaAccentColors() }

private val OyaDarkColorScheme = darkColorScheme(
    primary = OyaLime,
    onPrimary = OyaOnLime,
    primaryContainer = OyaCardElevated,
    onPrimaryContainer = OyaLime,
    secondary = OyaOrange,
    onSecondary = OyaOnOrange,
    secondaryContainer = Color(0xFF331908),
    onSecondaryContainer = OyaOrange,
    tertiary = OyaPurple,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF251A42),
    onTertiaryContainer = Color(0xFFD8B4FE),
    background = OyaBackground,
    onBackground = OyaTextPrimary,
    surface = OyaCard,
    onSurface = OyaTextPrimary,
    surfaceVariant = OyaCardElevated,
    onSurfaceVariant = OyaTextSecondary,
    outline = OyaBorder,
    outlineVariant = Color(0xFF1F2942),
    error = OyaError,
    onError = Color.White
)

private val OyaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OyaPlayTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalOyaColors provides OyaAccentColors()) {
        MaterialTheme(
            colorScheme = OyaDarkColorScheme,
            typography = OyaTypography,
            shapes = OyaShapes,
            content = content
        )
    }
}

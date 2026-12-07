package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = Color.White,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = OnRoyalBlueContainer,
    secondary = RoyalBlueDark,
    onSecondary = Color.White,
    secondaryContainer = SchoolSurfaceVariant,
    onSecondaryContainer = TextPrimary,
    tertiary = SoftOrange,
    onTertiary = Color.White,
    tertiaryContainer = SoftOrangeContainer,
    onTertiaryContainer = OnSoftOrangeContainer,
    background = SchoolBackground,
    onBackground = TextPrimary,
    surface = SchoolSurface,
    onSurface = TextPrimary,
    surfaceVariant = SchoolSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = SchoolOutline,
    error = StatusAbsent,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = RoyalBlueDeep,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF93B4FF),
    onSecondary = RoyalBlueDeep,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = DarkAccent,
    onTertiary = Color(0xFF471C00),
    tertiaryContainer = Color(0xFF6E3007),
    onTertiaryContainer = Color(0xFFFFDEC7),
    background = DarkBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = DarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

val SchoolShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SchoolConnectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SchoolTypography,
        shapes = SchoolShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class VocaLiveExtendedColors(
    val sourceAccent: Color,
    val sourceContainer: Color,
    val targetAccent: Color,
    val targetContainer: Color,
    val livePulse: Color,
    val livePulseContainer: Color,
    val surfaceElevated: Color,
    val cardBorder: Color,
)

val LocalVocaLiveColors = staticCompositionLocalOf {
    VocaLiveExtendedColors(
        sourceAccent = ElectricCyan,
        sourceContainer = ElectricCyanContainer,
        targetAccent = CoralAmber,
        targetContainer = CoralAmberContainer,
        livePulse = EmeraldPulse,
        livePulseContainer = EmeraldContainer,
        surfaceElevated = MidnightCardElevated,
        cardBorder = MidnightOutline,
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyanSoft,
    secondary = CoralAmber,
    onSecondary = OnCoralAmber,
    secondaryContainer = CoralAmberContainer,
    onSecondaryContainer = CoralAmberSoft,
    tertiary = EmeraldPulse,
    onTertiary = OnElectricCyan,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldPulse,
    background = MidnightObsidian,
    onBackground = TextDarkPrimary,
    surface = MidnightSurface,
    onSurface = TextDarkPrimary,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = TextDarkSecondary,
    outline = MidnightOutline,
    outlineVariant = MidnightCardElevated,
)

private val LightColorScheme = lightColorScheme(
    primary = DeepCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = Color(0xFF001F25),
    secondary = WarmCoralSecondary,
    onSecondary = Color.White,
    secondaryContainer = WarmCoralContainer,
    onSecondaryContainer = Color(0xFF3E0A00),
    tertiary = Color(0xFF007E56),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC0F7DF),
    onTertiaryContainer = Color(0xFF002114),
    background = DaylightCanvas,
    onBackground = TextLightPrimary,
    surface = DaylightSurface,
    onSurface = TextLightPrimary,
    surfaceVariant = DaylightCard,
    onSurfaceVariant = TextLightSecondary,
    outline = DaylightOutline,
    outlineVariant = Color(0xFFDCE7F0),
)

private val VocaLiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VocaLiveTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        VocaLiveExtendedColors(
            sourceAccent = ElectricCyan,
            sourceContainer = ElectricCyanContainer,
            targetAccent = CoralAmber,
            targetContainer = CoralAmberContainer,
            livePulse = EmeraldPulse,
            livePulseContainer = EmeraldContainer,
            surfaceElevated = MidnightCardElevated,
            cardBorder = MidnightOutline,
        )
    } else {
        VocaLiveExtendedColors(
            sourceAccent = DeepCyanPrimary,
            sourceContainer = DeepCyanContainer,
            targetAccent = WarmCoralSecondary,
            targetContainer = WarmCoralContainer,
            livePulse = Color(0xFF007E56),
            livePulseContainer = Color(0xFFC0F7DF),
            surfaceElevated = Color.White,
            cardBorder = DaylightOutline,
        )
    }

    CompositionLocalProvider(LocalVocaLiveColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VocaLiveTypography,
            shapes = VocaLiveShapes,
            content = content
        )
    }
}

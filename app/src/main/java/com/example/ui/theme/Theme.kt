package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class TelemetryColors(
    val excellent: Color,
    val good: Color,
    val fair: Color,
    val poor: Color,
    val upload: Color,
    val download: Color,
    val cardBorder: Color,
    val hairline: Color,
    val hudPanel: Color
)

val LocalTelemetryColors = staticCompositionLocalOf {
    TelemetryColors(
        excellent = SignalEmerald,
        good = ElectricCyan,
        fair = AmberWarning,
        poor = CrimsonAlert,
        upload = ElectricCyan,
        download = SignalEmerald,
        cardBorder = NocOutline,
        hairline = NocHairline,
        hudPanel = NocSurfaceElevated
    )
}

private val NocDarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = Color(0xFF002116),
    primaryContainer = SignalEmeraldDark,
    onPrimaryContainer = Color(0xFFA7FFE0),
    secondary = ElectricCyan,
    onSecondary = Color(0xFF002433),
    secondaryContainer = ElectricCyanDark,
    onSecondaryContainer = Color(0xFFB3EEFF),
    tertiary = AmberWarning,
    onTertiary = Color(0xFF2B1B00),
    tertiaryContainer = AmberWarningContainer,
    onTertiaryContainer = Color(0xFFFFDF9E),
    error = CrimsonAlert,
    onError = Color(0xFF33000B),
    errorContainer = CrimsonAlertContainer,
    onErrorContainer = Color(0xFFFFD9DF),
    background = NocObsidianBg,
    onBackground = TextPrimaryDark,
    surface = NocSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = NocSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = NocSurface,
    surfaceContainer = NocSurfaceElevated,
    surfaceContainerHigh = NocSurfaceHigh,
    surfaceContainerHighest = Color(0xFF1F3552),
    outline = NocOutline,
    outlineVariant = NocHairline
)

private val NocLightColorScheme = lightColorScheme(
    primary = LightEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC4F7E2),
    onPrimaryContainer = Color(0xFF003824),
    secondary = LightCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEEFF),
    onSecondaryContainer = Color(0xFF002B45),
    tertiary = LightAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5B8),
    onTertiaryContainer = Color(0xFF361E00),
    error = LightCrimson,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF41000F),
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD0DCE9),
    outline = LightOutline,
    outlineVariant = LightHairline
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NetControlTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    val colorScheme = if (useDark) NocDarkColorScheme else NocLightColorScheme
    val telemetryColors = if (useDark) {
        TelemetryColors(
            excellent = SignalEmerald,
            good = ElectricCyan,
            fair = AmberWarning,
            poor = CrimsonAlert,
            upload = ElectricCyan,
            download = SignalEmerald,
            cardBorder = NocOutline,
            hairline = NocHairline,
            hudPanel = NocSurfaceElevated
        )
    } else {
        TelemetryColors(
            excellent = LightEmerald,
            good = LightCyan,
            fair = LightAmber,
            poor = LightCrimson,
            upload = LightCyan,
            download = LightEmerald,
            cardBorder = LightOutline,
            hairline = LightHairline,
            hudPanel = LightSurfaceElevated
        )
    }

    CompositionLocalProvider(LocalTelemetryColors provides telemetryColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

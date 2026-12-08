package com.cellzing.networktools.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class TelemetryColors(
    val excellent: Color,
    val good: Color,
    val fair: Color,
    val poor: Color,
    val upload: Color,
    val download: Color,
    val cardBorder: Color,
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
        hudPanel = NocSurfaceElevated
    )
}

val LocalSunlightContrastActive = staticCompositionLocalOf { false }

private val SunlightDarkColorScheme = darkColorScheme(
    primary = SunlightSignalEmerald,
    onPrimary = Color(0xFF002214),
    primaryContainer = Color(0xFF00523A),
    onPrimaryContainer = Color(0xFFB3FFE3),
    secondary = SunlightElectricCyan,
    onSecondary = Color(0xFF002738),
    secondaryContainer = Color(0xFF004561),
    onSecondaryContainer = Color(0xFFD0F6FF),
    tertiary = SunlightAmberWarning,
    onTertiary = Color(0xFF2E1900),
    tertiaryContainer = Color(0xFF5A3800),
    onTertiaryContainer = Color(0xFFFFE6B3),
    error = SunlightCrimsonAlert,
    onError = Color(0xFF3B000C),
    errorContainer = Color(0xFF6B0E20),
    onErrorContainer = Color(0xFFFFD4DC),
    background = SunlightObsidianBg,
    onBackground = SunlightPureWhite,
    surface = SunlightSurface,
    onSurface = SunlightPureWhite,
    surfaceVariant = SunlightSurfaceElevated,
    onSurfaceVariant = SunlightCrispIceText,
    surfaceContainerLow = SunlightObsidianBg,
    surfaceContainer = SunlightSurfaceElevated,
    surfaceContainerHigh = SunlightSurfaceHigh,
    outline = SunlightOutline,
    outlineVariant = SunlightOutlineVariant
)

private val SunlightLightColorScheme = lightColorScheme(
    primary = Color(0xFF006C47),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF90F7CA),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF006399),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCEE5FF),
    onSecondaryContainer = Color(0xFF001D33),
    tertiary = Color(0xFF8A5100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB3),
    onTertiaryContainer = Color(0xFF2C1600),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFEFF3F8),
    onSurfaceVariant = Color(0xFF101C28),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFE5ECF4),
    surfaceContainerHigh = Color(0xFFD6E2EE),
    outline = Color(0xFF284462),
    outlineVariant = Color(0xFF416285)
)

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
    outline = NocOutline,
    outlineVariant = Color(0xFF1B2D42)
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
    tertiary = Color(0xFFB86E00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5B8),
    onTertiaryContainer = Color(0xFF361E00),
    error = Color(0xFFC81E3E),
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
    surfaceContainerHigh = Color(0xFFDCE7F2),
    outline = LightOutline,
    outlineVariant = Color(0xFFD5E1ED)
)

private val AmoledDarkColorScheme = NocDarkColorScheme.copy(
    background = AmoledPureBlack,
    onBackground = AmoledTextPrimary,
    surface = AmoledPureBlack,
    onSurface = AmoledTextPrimary,
    surfaceVariant = AmoledSurfaceElevated,
    onSurfaceVariant = AmoledTextSecondary,
    surfaceContainerLow = AmoledPureBlack,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceHigh,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant
)


val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
private fun animatedColor(targetValue: Color, label: String): Color {
    return animateColorAsState(
        targetValue = targetValue,
        animationSpec = tween(durationMillis = 260),
        label = label
    ).value
}

private fun buildAdaptiveNocDarkScheme(dynamicScheme: ColorScheme): ColorScheme {
    // Adapt accent & interactive tokens from user's wallpaper while keeping deep obsidian NOC surfaces,
    // 1dp precision borders, and semantic alert colors intact.
    return NocDarkColorScheme.copy(
        primary = dynamicScheme.primary,
        onPrimary = dynamicScheme.onPrimary,
        primaryContainer = lerp(NocSurfaceHigh, dynamicScheme.primaryContainer, 0.72f),
        onPrimaryContainer = dynamicScheme.onPrimaryContainer,
        inversePrimary = dynamicScheme.inversePrimary,
        secondary = dynamicScheme.secondary,
        onSecondary = dynamicScheme.onSecondary,
        secondaryContainer = lerp(NocSurfaceElevated, dynamicScheme.secondaryContainer, 0.72f),
        onSecondaryContainer = dynamicScheme.onSecondaryContainer,
        tertiary = dynamicScheme.tertiary,
        onTertiary = dynamicScheme.onTertiary,
        tertiaryContainer = lerp(NocSurfaceElevated, dynamicScheme.tertiaryContainer, 0.65f),
        onTertiaryContainer = dynamicScheme.onTertiaryContainer,
        background = NocObsidianBg,
        surface = NocSurface,
        surfaceVariant = NocSurfaceElevated,
        surfaceContainerLow = NocSurface,
        surfaceContainer = NocSurfaceElevated,
        surfaceContainerHigh = NocSurfaceHigh,
        outline = lerp(NocOutline, dynamicScheme.outline, 0.25f),
        outlineVariant = lerp(Color(0xFF1B2D42), dynamicScheme.outlineVariant, 0.20f)
    )
}

private fun buildAdaptiveAmoledDarkScheme(dynamicScheme: ColorScheme): ColorScheme {
    // Keep pure #000000 OLED surfaces, crisp high-contrast borders, and bright text while adapting accents
    return AmoledDarkColorScheme.copy(
        primary = dynamicScheme.primary,
        onPrimary = dynamicScheme.onPrimary,
        primaryContainer = lerp(AmoledSurfaceHigh, dynamicScheme.primaryContainer, 0.70f),
        onPrimaryContainer = dynamicScheme.onPrimaryContainer,
        inversePrimary = dynamicScheme.inversePrimary,
        secondary = dynamicScheme.secondary,
        onSecondary = dynamicScheme.onSecondary,
        secondaryContainer = lerp(AmoledSurfaceElevated, dynamicScheme.secondaryContainer, 0.70f),
        onSecondaryContainer = dynamicScheme.onSecondaryContainer,
        tertiary = dynamicScheme.tertiary,
        onTertiary = dynamicScheme.onTertiary,
        tertiaryContainer = lerp(AmoledSurfaceElevated, dynamicScheme.tertiaryContainer, 0.65f),
        onTertiaryContainer = dynamicScheme.onTertiaryContainer,
        background = AmoledPureBlack,
        surface = AmoledPureBlack,
        surfaceVariant = AmoledSurfaceElevated,
        surfaceContainerLow = AmoledPureBlack,
        surfaceContainer = AmoledSurfaceContainer,
        surfaceContainerHigh = AmoledSurfaceHigh,
        outline = lerp(AmoledOutline, dynamicScheme.outline, 0.25f),
        outlineVariant = lerp(AmoledOutlineVariant, dynamicScheme.outlineVariant, 0.20f)
    )
}

@Composable
fun NetControlTheme(
    themeMode: String = "dark",
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    sunlightHighContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val useDark = amoledBlack || when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    val useDynamicColor = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val targetColorScheme = remember(useDark, useDynamicColor, amoledBlack, sunlightHighContrast, context) {
        when {
            sunlightHighContrast && useDark -> SunlightDarkColorScheme
            sunlightHighContrast && !useDark -> SunlightLightColorScheme
            amoledBlack && useDynamicColor -> buildAdaptiveAmoledDarkScheme(dynamicDarkColorScheme(context))
            amoledBlack -> AmoledDarkColorScheme
            useDynamicColor && useDark -> buildAdaptiveNocDarkScheme(dynamicDarkColorScheme(context))
            useDynamicColor && !useDark -> dynamicLightColorScheme(context).copy(
                error = NocLightColorScheme.error,
                onError = NocLightColorScheme.onError,
                errorContainer = NocLightColorScheme.errorContainer,
                onErrorContainer = NocLightColorScheme.onErrorContainer
            )
            useDark -> NocDarkColorScheme
            else -> NocLightColorScheme
        }
    }

    val colorScheme = targetColorScheme.copy(
        primary = animatedColor(targetColorScheme.primary, "theme_primary"),
        onPrimary = animatedColor(targetColorScheme.onPrimary, "theme_on_primary"),
        primaryContainer = animatedColor(targetColorScheme.primaryContainer, "theme_primary_container"),
        onPrimaryContainer = animatedColor(targetColorScheme.onPrimaryContainer, "theme_on_primary_container"),
        secondary = animatedColor(targetColorScheme.secondary, "theme_secondary"),
        onSecondary = animatedColor(targetColorScheme.onSecondary, "theme_on_secondary"),
        secondaryContainer = animatedColor(targetColorScheme.secondaryContainer, "theme_secondary_container"),
        onSecondaryContainer = animatedColor(targetColorScheme.onSecondaryContainer, "theme_on_secondary_container"),
        background = animatedColor(targetColorScheme.background, "theme_background"),
        onBackground = animatedColor(targetColorScheme.onBackground, "theme_on_background"),
        surface = animatedColor(targetColorScheme.surface, "theme_surface"),
        onSurface = animatedColor(targetColorScheme.onSurface, "theme_on_surface"),
        surfaceVariant = animatedColor(targetColorScheme.surfaceVariant, "theme_surface_variant"),
        onSurfaceVariant = animatedColor(targetColorScheme.onSurfaceVariant, "theme_on_surface_variant"),
        surfaceContainerLow = animatedColor(targetColorScheme.surfaceContainerLow, "theme_surface_low"),
        surfaceContainer = animatedColor(targetColorScheme.surfaceContainer, "theme_surface_container"),
        surfaceContainerHigh = animatedColor(targetColorScheme.surfaceContainerHigh, "theme_surface_high"),
        outline = animatedColor(targetColorScheme.outline, "theme_outline"),
        outlineVariant = animatedColor(targetColorScheme.outlineVariant, "theme_outline_variant")
    )

    val telemetryColors = remember(sunlightHighContrast, useDark, colorScheme.outline, colorScheme.surfaceVariant) {
        when {
            sunlightHighContrast && useDark -> TelemetryColors(
                excellent = SunlightSignalEmerald,
                good = SunlightElectricCyan,
                fair = SunlightAmberWarning,
                poor = SunlightCrimsonAlert,
                upload = SunlightElectricCyan,
                download = SunlightSignalEmerald,
                cardBorder = SunlightOutline,
                hudPanel = SunlightSurfaceElevated
            )
            sunlightHighContrast && !useDark -> TelemetryColors(
                excellent = Color(0xFF006C47),
                good = Color(0xFF006399),
                fair = Color(0xFF8A5100),
                poor = Color(0xFFBA1A1A),
                upload = Color(0xFF006399),
                download = Color(0xFF006C47),
                cardBorder = Color(0xFF284462),
                hudPanel = Color(0xFFEFF3F8)
            )
            useDark -> TelemetryColors(
                excellent = SignalEmerald,
                good = ElectricCyan,
                fair = AmberWarning,
                poor = CrimsonAlert,
                upload = ElectricCyan,
                download = SignalEmerald,
                cardBorder = colorScheme.outline,
                hudPanel = colorScheme.surfaceVariant
            )
            else -> TelemetryColors(
                excellent = LightEmerald,
                good = LightCyan,
                fair = Color(0xFFB86E00),
                poor = Color(0xFFC81E3E),
                upload = LightCyan,
                download = LightEmerald,
                cardBorder = colorScheme.outline,
                hudPanel = colorScheme.surfaceVariant
            )
        }
    }

    CompositionLocalProvider(
        LocalTelemetryColors provides telemetryColors,
        LocalSunlightContrastActive provides sunlightHighContrast
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}


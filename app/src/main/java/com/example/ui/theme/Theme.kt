package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val FigmaWarmLightColorScheme = lightColorScheme(
    primary = FigmaRed,
    onPrimary = Color.White,
    primaryContainer = RoseContainer,
    onPrimaryContainer = FigmaRed,
    secondary = FigmaOrange,
    onSecondary = Color.White,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = FigmaOrangeText,
    tertiary = FigmaBrown,
    onTertiary = Color.White,
    tertiaryContainer = StatusActiveContainer,
    onTertiaryContainer = FigmaGreenText,
    background = FigmaCanvas,
    onBackground = FigmaBrown,
    surface = FigmaSurface,
    onSurface = FigmaBrown,
    surfaceVariant = FigmaSoft,
    onSurfaceVariant = FigmaMuted,
    surfaceContainerLowest = FigmaSurface,
    surfaceContainerLow = FigmaCanvas,
    surfaceContainer = FigmaSurface,
    surfaceContainerHigh = FigmaSoft,
    surfaceContainerHighest = FigmaSegmentedTrack,
    outline = FigmaLine,
    outlineVariant = FigmaLine,
    error = FigmaRed,
    onError = Color.White,
    errorContainer = ErrorRoseContainer,
    onErrorContainer = FigmaRed
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(13.dp),
    medium = RoundedCornerShape(17.dp),
    large = RoundedCornerShape(22.dp)
)

object AppSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 18.dp
    val xl: Dp = 24.dp
}

@Immutable
data class SemanticStatusColors(
    val success: Color,
    val successAccent: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val border: Color,
    val heroDark: Color,
    val heroGold: Color,
    val heroCream: Color
)

val LocalSemanticColors = staticCompositionLocalOf {
    SemanticStatusColors(
        success = StatusActiveText,
        successAccent = StatusActiveAccent,
        successContainer = StatusActiveContainer,
        warning = StatusGoldText,
        warningContainer = StatusGoldContainer,
        info = FigmaBrown,
        infoContainer = ForestLightTint,
        border = FigmaLine,
        heroDark = FigmaBrown,
        heroGold = FigmaOrange,
        heroCream = FigmaSurface
    )
}

@Immutable
data class LiquidGlassTokens(
    val cardFill: Color = GlassSurfaceLight,
    val cardFillElevated: Color = GlassSurfaceElevated,
    val chromePillFill: Color = GlassChromePill,
    val smokedDarkFill: Color = GlassSurfaceDark,
    val specularTop: Color = GlassSpecularTop,
    val specularBottom: Color = GlassSpecularBottom,
    val darkRim: Color = GlassSurfaceDarkRim,
    val reduceTransparency: Boolean = false
)

val LocalLiquidGlassTokens = staticCompositionLocalOf { LiquidGlassTokens() }

@Composable
fun NoticeCaptureTheme(
    reduceTransparency: Boolean = false,
    content: @Composable () -> Unit
) {
    val semanticColors = SemanticStatusColors(
        success = StatusActiveText,
        successAccent = StatusActiveAccent,
        successContainer = StatusActiveContainer,
        warning = StatusGoldText,
        warningContainer = StatusGoldContainer,
        info = FigmaBrown,
        infoContainer = ForestLightTint,
        border = FigmaLine,
        heroDark = FigmaBrown,
        heroGold = FigmaOrange,
        heroCream = FigmaSurface
    )

    val glassTokens = if (reduceTransparency) {
        LiquidGlassTokens(
            cardFill = FigmaSurface,
            cardFillElevated = FigmaSurface,
            chromePillFill = FigmaSurface,
            smokedDarkFill = FigmaBrown,
            reduceTransparency = true
        )
    } else {
        LiquidGlassTokens()
    }

    CompositionLocalProvider(
        LocalSemanticColors provides semanticColors,
        LocalLiquidGlassTokens provides glassTokens
    ) {
        MaterialTheme(
            colorScheme = FigmaWarmLightColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

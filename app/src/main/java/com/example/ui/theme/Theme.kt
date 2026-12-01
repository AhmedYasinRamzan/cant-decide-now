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

private val AppleBrandLightColorScheme = lightColorScheme(
    primary = BrandRose,
    onPrimary = RoseOnPrimary,
    primaryContainer = RoseContainer,
    onPrimaryContainer = RoseDarkText,
    secondary = BrandGold,
    onSecondary = GoldOnSecondary,
    secondaryContainer = BrandButtercream,
    onSecondaryContainer = BrandForest,
    tertiary = BrandForest,
    onTertiary = Color.White,
    tertiaryContainer = ForestLightTint,
    onTertiaryContainer = BrandForest,
    background = GroupedBackground,
    onBackground = BrandForest,
    surface = SurfaceWhite,
    onSurface = BrandForest,
    surfaceVariant = SurfaceSearchField,
    onSurfaceVariant = ForestMuted,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = GroupedBackground,
    surfaceContainer = SurfaceWhite,
    surfaceContainerHigh = SurfaceSearchField,
    surfaceContainerHighest = Color(0xFFE3E0D3),
    outline = ForestHairline,
    outlineVariant = ForestHairline,
    error = ErrorRose,
    onError = OnErrorWhite,
    errorContainer = ErrorRoseContainer,
    onErrorContainer = OnErrorRoseContainer
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

object AppSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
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
        info = BrandForest,
        infoContainer = ForestLightTint,
        border = ForestHairline,
        heroDark = BrandForest,
        heroGold = BrandGold,
        heroCream = BrandButtercream
    )
}

@Composable
fun NoticeCaptureTheme(
    content: @Composable () -> Unit
) {
    val semanticColors = SemanticStatusColors(
        success = StatusActiveText,
        successAccent = StatusActiveAccent,
        successContainer = StatusActiveContainer,
        warning = StatusGoldText,
        warningContainer = StatusGoldContainer,
        info = BrandForest,
        infoContainer = ForestLightTint,
        border = ForestHairline,
        heroDark = BrandForest,
        heroGold = BrandGold,
        heroCream = BrandButtercream
    )

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = AppleBrandLightColorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

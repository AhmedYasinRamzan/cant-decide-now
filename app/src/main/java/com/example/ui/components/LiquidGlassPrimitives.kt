package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmbientOrbAmber
import com.example.ui.theme.AmbientOrbCoral
import com.example.ui.theme.AmbientOrbIvory
import com.example.ui.theme.AmbientOrbMint
import com.example.ui.theme.AmbientOrbRose
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.GlassCanvasBase
import com.example.ui.theme.GlassChromePill
import com.example.ui.theme.GlassChromePillActive
import com.example.ui.theme.GlassSpecularBottom
import com.example.ui.theme.GlassSpecularMid
import com.example.ui.theme.GlassSpecularTop
import com.example.ui.theme.GlassSurfaceDark
import com.example.ui.theme.GlassSurfaceDarkMid
import com.example.ui.theme.GlassSurfaceDarkRim
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.GlassSurfaceLight
import com.example.ui.theme.GlassSurfaceSubtle
import com.example.ui.theme.LocalLiquidGlassTokens

enum class LiquidGlassVariant {
    /** Lightweight frosted glass card safe for 120fps LazyColumn content items. */
    FROSTED_CARD,

    /** Elevated frosted glass panel for callouts, modals, and detail cards. */
    ELEVATED_GLASS,

    /** Deep smoked espresso liquid glass for hero status cards. */
    SMOKED_DARK,

    /** High-luster floating liquid glass chrome (nav pill, floating toolbars, segmented controls). */
    LIQUID_CHROME,

    /** Subtle tinted glass for inner wells & badges. */
    SUBTLE_TINT
}

/**
 * AGSL RuntimeShader (Android 13+ / API 33+) creating a subtle physical liquid glass
 * Fresnel edge sheen & specular caustic sweep across floating chrome surfaces.
 * Never invoked under Robolectric or Preview; falls back cleanly to a multi-stop specular Brush.
 */
private const val LIQUID_GLASS_SHEEN_AGSL = """
    uniform float2 resolution;
    uniform float4 baseColor;
    uniform float4 rimColor;
    uniform float shimmerPhase;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(resolution, float2(1.0, 1.0));
        // Soft curved lens-like top-left to bottom-right illumination
        float diag = (1.0 - uv.y) * 0.65 + (1.0 - uv.x) * 0.35;
        float topHighlight = smoothstep(0.55, 1.0, 1.0 - uv.y) * 0.22;
        float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
        float fresnel = smoothstep(0.18, 0.0, edgeDist) * 0.28;
        float caustic = sin((uv.x * 3.14159) + shimmerPhase) * 0.035;
        float glow = clamp(topHighlight + fresnel + caustic + diag * 0.08, 0.0, 0.45);
        float3 rgb = mix(baseColor.rgb, rimColor.rgb, glow);
        float alpha = clamp(baseColor.a + fresnel * 0.14, 0.0, 0.96);
        return half4(rgb * alpha, alpha);
    }
"""

private fun canUseAgslShader(isInspectionMode: Boolean): Boolean {
    if (isInspectionMode) return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    // Guard against Robolectric where Build.FINGERPRINT is "robolectric"
    if (Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return false
    return true
}

/**
 * Warm Daylight Liquid Glass ambient backdrop.
 * Renders soft organic radial light orbs (terracotta, warm amber, mint emerald) over warm ivory
 * so frosted glass cards and floating liquid chrome have genuine depth and luminous refraction.
 */
@Composable
fun LiquidAmbientBackdrop(
    modifier: Modifier = Modifier,
    animateOrbs: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val isInspection = LocalInspectionMode.current
    val tokens = LocalLiquidGlassTokens.current
    val shouldAnimate = animateOrbs && !isInspection && !tokens.reduceTransparency &&
        !Build.FINGERPRINT.contains("robolectric", ignoreCase = true)

    val drift = if (shouldAnimate) {
        val infinite = rememberInfiniteTransition(label = "liquid_backdrop_drift")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_drift"
        ).value
    } else {
        0.5f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(AmbientOrbIvory, GlassCanvasBase, Color(0xFFF3ECE2))
                )
            )
            .testTag("liquid_ambient_backdrop")
    ) {
        if (!tokens.reduceTransparency) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val dx = (drift - 0.5f) * w * 0.08f
                val dy = (drift - 0.5f) * h * 0.05f

                // Top-right warm coral-amber orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AmbientOrbCoral, AmbientOrbAmber.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(w * 0.88f + dx, h * 0.10f - dy),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.88f + dx, h * 0.10f - dy)
                )

                // Mid-left emerald-mint subtle orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AmbientOrbMint, Color.Transparent),
                        center = Offset(w * 0.10f - dx, h * 0.44f + dy),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.10f - dx, h * 0.44f + dy)
                )

                // Bottom-right soft terracotta rose orb (sits gracefully behind floating pill nav)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AmbientOrbRose, AmbientOrbAmber.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(w * 0.76f - dx * 0.6f, h * 0.88f + dy * 0.5f),
                        radius = w * 0.70f
                    ),
                    radius = w * 0.70f,
                    center = Offset(w * 0.76f - dx * 0.6f, h * 0.88f + dy * 0.5f)
                )
            }
        }
        content()
    }
}

/**
 * Core Warm Daylight Glassmorphism & Liquid Glass container.
 * Uses directional specular inner rims, layered translucent fills, soft ambient shadow,
 * optional spring press feedback, and AGSL RuntimeShader sheen on API 33+ for LIQUID_CHROME.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    variant: LiquidGlassVariant = LiquidGlassVariant.FROSTED_CARD,
    shape: Shape = RoundedCornerShape(20.dp),
    tintOverride: Color? = null,
    borderOverride: Color? = null,
    shadowElevation: Dp = when (variant) {
        LiquidGlassVariant.LIQUID_CHROME -> 14.dp
        LiquidGlassVariant.SMOKED_DARK -> 10.dp
        LiquidGlassVariant.ELEVATED_GLASS -> 6.dp
        LiquidGlassVariant.FROSTED_CARD -> 2.dp
        LiquidGlassVariant.SUBTLE_TINT -> 0.dp
    },
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalLiquidGlassTokens.current
    val isInspection = LocalInspectionMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && enabled) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_press_scale"
    )

    val baseFill = tintOverride ?: when (variant) {
        LiquidGlassVariant.FROSTED_CARD -> tokens.cardFill
        LiquidGlassVariant.ELEVATED_GLASS -> tokens.cardFillElevated
        LiquidGlassVariant.SMOKED_DARK -> tokens.smokedDarkFill
        LiquidGlassVariant.LIQUID_CHROME -> tokens.chromePillFill
        LiquidGlassVariant.SUBTLE_TINT -> GlassSurfaceSubtle
    }

    val specularBorderBrush = if (borderOverride != null) {
        Brush.linearGradient(listOf(borderOverride, borderOverride.copy(alpha = 0.45f)))
    } else if (variant == LiquidGlassVariant.SMOKED_DARK) {
        Brush.linearGradient(
            colors = listOf(
                GlassSurfaceDarkRim,
                Color(0x22FFFFFF),
                Color(0x14FF9F68)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                GlassSpecularTop,
                GlassSpecularMid,
                GlassSpecularBottom
            )
        )
    }

    val surfaceBackgroundBrush = when (variant) {
        LiquidGlassVariant.SMOKED_DARK -> Brush.verticalGradient(
            colors = listOf(GlassSurfaceDark, GlassSurfaceDarkMid)
        )
        LiquidGlassVariant.LIQUID_CHROME -> Brush.verticalGradient(
            colors = listOf(
                GlassChromePillActive.copy(alpha = 0.88f),
                baseFill
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                baseFill.copy(alpha = (baseFill.alpha + 0.08f).coerceAtMost(0.96f)),
                baseFill
            )
        )
    }

    val useAgsl = variant == LiquidGlassVariant.LIQUID_CHROME &&
        !tokens.reduceTransparency &&
        canUseAgslShader(isInspection)

    val agslModifier = if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.drawWithCache {
            val shader = runCatching { RuntimeShader(LIQUID_GLASS_SHEEN_AGSL) }.getOrNull()
            if (shader != null) {
                shader.setFloatUniform("resolution", size.width, size.height)
                shader.setFloatUniform("baseColor", baseFill.red, baseFill.green, baseFill.blue, baseFill.alpha)
                shader.setFloatUniform("rimColor", 1f, 0.99f, 0.97f, 1f)
                shader.setFloatUniform("shimmerPhase", 0.6f)
                val brush = ShaderBrush(shader)
                onDrawBehind {
                    drawRect(brush = brush)
                }
            } else {
                onDrawBehind {
                    drawRect(brush = surfaceBackgroundBrush)
                }
            }
        }
    } else {
        Modifier.background(surfaceBackgroundBrush)
    }

    val borderWidth = if (variant == LiquidGlassVariant.LIQUID_CHROME) 1.25.dp else 1.dp

    val containerModifier = modifier
        .scale(pressScale)
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    ambientColor = FigmaBrown.copy(alpha = 0.14f),
                    spotColor = FigmaBrown.copy(alpha = 0.18f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .then(agslModifier)
        .border(BorderStroke(borderWidth, specularBorderBrush), shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                )
            } else {
                Modifier
            }
        )

    Box(modifier = containerModifier, content = content)
}

data class LiquidNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating Liquid Glass capsule navigation bar (Apple Liquid Glass inspired).
 * Floats cleanly above edge-to-edge scrolling content with a spring-sliding frosted pill
 * indicator behind the active tab and luminous specular top-left rim highlights.
 */
@Composable
fun FloatingLiquidNavBar(
    items: List<LiquidNavItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            variant = LiquidGlassVariant.LIQUID_CHROME,
            shape = RoundedCornerShape(32.dp),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .testTag("floating_liquid_nav_bar")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                val itemWidth = if (items.isNotEmpty()) maxWidth / items.size else 0.dp
                val indicatorOffset by animateDpAsState(
                    targetValue = itemWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "liquid_nav_pill_offset"
                )

                // Sliding Liquid Glass active pill indicator
                if (items.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xF5FFFFFF),
                                        Color(0x22FF7340)
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(GlassSpecularTop, Color(0x44A32100))
                                ),
                                shape = RoundedCornerShape(26.dp)
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { dest ->
                        val isSelected = dest.route == selectedRoute
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) FigmaRed else FigmaMuted,
                            animationSpec = tween(180),
                            label = "nav_item_tint"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .semantics { selected = isSelected }
                                .clickable(role = Role.Tab) { onSelect(dest.route) }
                                .testTag(dest.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable Liquid Glass top header bar for sub-screens (Detail, Groups, Diagnostics, Simulation Lab).
 */
@Composable
fun LiquidGlassTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    backTestTag: String = "liquid_top_bar_back",
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        variant = LiquidGlassVariant.ELEVATED_GLASS,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag(backTestTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = FigmaBrown
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = FigmaMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = FigmaBrown,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingContent != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = trailingContent
                )
            }
        }
    }
}

/**
 * Reusable frosted glass segmented track container.
 */
@Composable
fun LiquidGlassSegmentedTrack(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlassSurface(
        variant = LiquidGlassVariant.SUBTLE_TINT,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
        content = content
    )
}

/**
 * Liquid glass segment button inside a [LiquidGlassSegmentedTrack].
 */
@Composable
fun LiquidSegmentPill(
    label: String,
    count: Int? = null,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val displayText = if (count != null) "$label  $count" else label
    if (selected) {
        LiquidGlassSurface(
            variant = LiquidGlassVariant.LIQUID_CHROME,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 4.dp,
            onClick = onClick,
            modifier = modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 11.dp)
            ) {
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = FigmaBrown,
                    maxLines = 1
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            modifier = modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 11.dp)
            ) {
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = FigmaMuted,
                    maxLines = 1
                )
            }
        }
    }
}

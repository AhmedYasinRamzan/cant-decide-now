package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Figma Make design tokens (--red, --orange, --brown, --green, --canvas, --surface, --muted, --line, --soft)
val FigmaRed = Color(0xFFA32100)
val FigmaOrange = Color(0xFFFF7340)
val FigmaOrangeText = Color(0xFFC74617)
val FigmaBrown = Color(0xFF362304)
val FigmaGreen = Color(0xFF23C17C)
val FigmaGreenText = Color(0xFF12865A)

val FigmaCanvas = Color(0xFFF7F5F1)
val FigmaSurface = Color(0xFFFFFEFB)
val FigmaMuted = Color(0xFF7C756C)
val FigmaLine = Color(0xFFE9E4DC)
val FigmaSoft = Color(0xFFF0ECE6)
val FigmaSegmentedTrack = Color(0xFFEBE7E1)

// Semantic brand aliases harmonized to the Figma Make palette so all screens share one cohesive system
val BrandRose = FigmaRed
val BrandButtercream = Color(0xFFE8F8F1)
val BrandGold = FigmaOrange
val BrandForest = FigmaBrown

val RoseOnPrimary = Color(0xFFFFFFFF)
val RoseContainer = Color(0x17A32100)
val RoseDarkText = FigmaRed

val GoldOnSecondary = FigmaBrown
val GoldContainer = Color(0x1FFF7340)
val GoldTextOnLight = FigmaOrangeText

val ForestLightTint = Color(0xFFE8F8F1)
val ForestMuted = FigmaMuted
val ForestHairline = FigmaLine

val GroupedBackground = FigmaCanvas
val SurfaceWhite = FigmaSurface
val SurfaceSearchField = FigmaSoft

// Semantic status tokens harmonized strictly with the Figma Make palette
val StatusActiveAccent = FigmaGreen
val StatusActiveText = FigmaGreenText
val StatusActiveContainer = Color(0x1A23C17C)

val StatusGoldAccent = FigmaOrange
val StatusGoldText = FigmaOrangeText
val StatusGoldContainer = Color(0x1FFF7340)

val StatusRoseAccent = FigmaRed
val StatusRoseText = FigmaRed
val StatusRoseContainer = Color(0x17A32100)

val ErrorRose = FigmaRed
val OnErrorWhite = Color(0xFFFFFFFF)
val ErrorRoseContainer = Color(0x17A32100)
val OnErrorRoseContainer = FigmaRed

// Warm Daylight Liquid Glass & Glassmorphism tokens
val GlassCanvasBase = Color(0xFFF6F1EA)
val GlassSurfaceLight = Color(0xBDFFFFFF)
val GlassSurfaceElevated = Color(0xD9FFFEFC)
val GlassSurfaceSubtle = Color(0x8CFFFDF9)
val GlassChromePill = Color(0xCCFFFDFA)
val GlassChromePillActive = Color(0xF5FFFFFF)
val GlassSurfaceDark = Color(0xDE2A1B0E)
val GlassSurfaceDarkMid = Color(0xCC3B2613)
val GlassSurfaceDarkRim = Color(0x4DFFE8D1)

val GlassSpecularTop = Color(0xF0FFFFFF)
val GlassSpecularMid = Color(0x66FFFFFF)
val GlassSpecularBottom = Color(0x3DD5C7B8)
val GlassBorderHairline = Color(0x66E4D8C8)

// Soft organic ambient light orbs behind frosted glass surfaces
val AmbientOrbCoral = Color(0x3DFF7340)
val AmbientOrbAmber = Color(0x33FFB36B)
val AmbientOrbMint = Color(0x2B23C17C)
val AmbientOrbRose = Color(0x24A32100)
val AmbientOrbIvory = Color(0xFFFFFAF2)

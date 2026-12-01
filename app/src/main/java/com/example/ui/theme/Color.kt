package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// User-specified 4-color brand palette
val BrandRose = Color(0xFFE62E73)
val BrandButtercream = Color(0xFFFAED8F)
val BrandGold = Color(0xFFE0B81F)
val BrandForest = Color(0xFF0F261F)

// Derived tint & surface tokens (Apple HIG grouped light aesthetic)
val RoseOnPrimary = Color(0xFFFFFFFF)
val RoseContainer = Color(0xFFFDE8F0)
val RoseDarkText = Color(0xFFA8174E)

val GoldOnSecondary = BrandForest
val GoldContainer = BrandButtercream
val GoldTextOnLight = Color(0xFF6B5500)

val ForestLightTint = Color(0xFFE6ECE9)
val ForestMuted = Color(0xFF4A5E57)
val ForestHairline = Color(0x220F261F)

val GroupedBackground = Color(0xFFF6F5EE)
val SurfaceWhite = Color(0xFFFFFFFF)
val SurfaceSearchField = Color(0xFFECEAE0)

// Semantic status tokens harmonized strictly with the 4-color palette
val StatusActiveAccent = BrandButtercream
val StatusActiveText = BrandForest
val StatusActiveContainer = ForestLightTint

val StatusGoldAccent = BrandGold
val StatusGoldText = Color(0xFF6E5700)
val StatusGoldContainer = BrandButtercream

val StatusRoseAccent = BrandRose
val StatusRoseText = RoseDarkText
val StatusRoseContainer = RoseContainer

val ErrorRose = Color(0xFFC91E5D)
val OnErrorWhite = Color(0xFFFFFFFF)
val ErrorRoseContainer = RoseContainer
val OnErrorRoseContainer = Color(0xFF690D30)

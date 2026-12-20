package ru.sibsiu.passnote.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val BrandOrange = Color(0xFFF7902F)
val BrandPeach = Color(0xFFFEE9D6)
val BrandYellow = Color(0xFFFFCC00)
val BrandLightGray = Color(0xFFECECEC)
val BrandAmber = Color(0xFFFDAF02)
val BrandDeepOrange = Color(0xFFF76502)

private val Ink = Color(0xFF1C1B1F)
private val Night = Color(0xFF141312)

internal val LightColors =
    lightColorScheme(
        primary = BrandOrange,
        onPrimary = Color.White,
        primaryContainer = BrandPeach,
        onPrimaryContainer = Ink,
        secondary = BrandDeepOrange,
        onSecondary = Color.White,
        secondaryContainer = BrandPeach,
        onSecondaryContainer = Ink,
        tertiary = BrandYellow,
        onTertiary = Ink,
        tertiaryContainer = BrandYellow,
        onTertiaryContainer = Ink,
        background = Color.White,
        onBackground = Ink,
        surface = Color.White,
        onSurface = Ink,
        surfaceVariant = BrandLightGray,
        onSurfaceVariant = Color(0xFF6B6B6B),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8F8F8),
        surfaceContainer = Color(0xFFF3F3F3),
        surfaceContainerHigh = BrandLightGray,
        surfaceContainerHighest = Color(0xFFE3E3E3),
        outline = Color(0xFF8E8E8E),
        outlineVariant = Color(0xFFD6D6D6),
    )

internal val DarkColors =
    darkColorScheme(
        primary = BrandOrange,
        onPrimary = Ink,
        primaryContainer = Color(0xFF5A3410),
        onPrimaryContainer = BrandPeach,
        secondary = BrandAmber,
        onSecondary = Ink,
        secondaryContainer = Color(0xFF5A3410),
        onSecondaryContainer = BrandPeach,
        tertiary = BrandYellow,
        onTertiary = Ink,
        tertiaryContainer = BrandYellow,
        onTertiaryContainer = Ink,
        background = Night,
        onBackground = Color(0xFFECE7E2),
        surface = Night,
        onSurface = Color(0xFFECE7E2),
        surfaceVariant = Color(0xFF2B2A29),
        onSurfaceVariant = Color(0xFFB5B0AA),
        surfaceContainerLowest = Color(0xFF0F0E0D),
        surfaceContainerLow = Color(0xFF1C1B1A),
        surfaceContainer = Color(0xFF222120),
        surfaceContainerHigh = Color(0xFF2B2A29),
        surfaceContainerHighest = Color(0xFF363534),
        outline = Color(0xFF8F8A84),
        outlineVariant = Color(0xFF45423F),
    )

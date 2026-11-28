package com.reevan.reevzactz.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Nothing style, made for the Phone (2a): black and white with one red accent. Light and dark
 * follow the phone. Each is a full Material scheme — including the surfaceContainer roles that
 * dialogs, the bottom bar and text fields read — so nothing falls back to Material's default
 * purple-tinted greys. Contrast is pinned by ThemeColorsTest: run it after touching any colour.
 *
 * Red is for accents only (the done dot, the cursor, a focused field's border, selected radio
 * buttons) — never for body text.
 */

/** Nothing red on white. */
private val NothingRed = Color(0xFFD71921)

/** The same red lifted a little so it still stands out on true black. */
private val NothingRedOnBlack = Color(0xFFFF3B3F)

internal val NothingLightScheme: ColorScheme = lightColorScheme(
    primary = NothingRed,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD7),
    onPrimaryContainer = Color(0xFF410003),
    inversePrimary = NothingRedOnBlack,
    secondary = Color(0xFF000000),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFF4D4D4D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6E6E6),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFFF7F7F7),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFF7F7F7),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFEBEBEB),
    onSurfaceVariant = Color(0xFF555555),
    surfaceTint = Color(0xFF000000),
    inverseSurface = Color(0xFF1A1A1A),
    inverseOnSurface = Color(0xFFF2F2F2),
    error = NothingRed,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD7),
    onErrorContainer = Color(0xFF410003),
    outline = Color(0xFF8C8C8C),
    outlineVariant = Color(0xFFDDDDDD),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE0E0E0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEFEFEF),
    surfaceContainerHighest = Color(0xFFE6E6E6),
)

internal val NothingDarkScheme: ColorScheme = darkColorScheme(
    primary = NothingRedOnBlack,
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF3B0A0C),
    onPrimaryContainer = Color(0xFFFFDAD7),
    inversePrimary = NothingRed,
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFBDBDBD),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF262626),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFFA8A8A8),
    surfaceTint = Color(0xFFFFFFFF),
    inverseSurface = Color(0xFFF2F2F2),
    inverseOnSurface = Color(0xFF000000),
    error = NothingRedOnBlack,
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3B0A0C),
    onErrorContainer = Color(0xFFFFDAD7),
    outline = Color(0xFF7A7A7A),
    outlineVariant = Color(0xFF2A2A2A),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF262626),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
)

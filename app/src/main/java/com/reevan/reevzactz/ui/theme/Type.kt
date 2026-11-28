package com.reevan.reevzactz.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.reevan.reevzactz.R

/**
 * Doto (tools/fetch_fonts.py, SIL OFL — docs/THIRD_PARTY.md) drawn with fully round dots, like
 * Nothing OS's dot-matrix lettering. Its weight axis sets the dot size, and at the usual weights
 * the dots are too fine to read at text sizes, so each weight reads further along the axis
 * (Normal → 600 … Bold and up → 900). As in Godfather Reevz's Nothing theme. Reading a variable
 * font's axes is still marked experimental in Compose, hence the opt-in.
 */
@OptIn(ExperimentalTextApi::class)
private fun doto(weight: FontWeight) = Font(
    resId = R.font.doto,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight((weight.weight + 200).coerceAtMost(900)),
        FontVariation.Setting("ROND", 100f),
    ),
)

/** Headings: Doto, a dot-matrix face. Body text stays in the phone's own font. */
val DotMatrixFont: FontFamily = FontFamily(
    doto(FontWeight.Normal),
    doto(FontWeight.Medium),
    doto(FontWeight.SemiBold),
    doto(FontWeight.Bold),
    doto(FontWeight.ExtraBold),
)

/** Material's default type scale in the system font; the dot-matrix font is applied per use. */
val Typography = Typography()

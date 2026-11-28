package com.reevan.reevzactz.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * The app theme: Nothing style, light or dark following the phone (decision D3 — there is no
 * theme setting).
 *
 * **Material You dynamic colour is deliberately off**: a wallpaper-derived scheme would repaint
 * the black, white and red in whatever the phone's background happens to be.
 */
@Composable
fun ReevzActzTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (dark) NothingDarkScheme else NothingLightScheme,
        typography = Typography,
        content = content,
    )
}

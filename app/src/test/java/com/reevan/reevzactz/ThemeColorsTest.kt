package com.reevan.reevzactz

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.reevan.reevzactz.ui.theme.NothingDarkScheme
import com.reevan.reevzactz.ui.theme.NothingLightScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards legibility in both the light and dark Nothing schemes, using WCAG contrast ratios: 4.5
 * for body text, 3.0 for icons, large text and other graphics. Run after touching any colour.
 */
class ThemeColorsTest {

    private val schemes = mapOf("light" to NothingLightScheme, "dark" to NothingDarkScheme)

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun assertContrast(min: Double, a: Color, b: Color, what: String) {
        val ratio = contrast(a, b)
        assertTrue("$what: %.2f < %.1f".format(ratio, min), ratio >= min)
    }

    @Test
    fun textIsReadable() {
        schemes.forEach { (name, s) ->
            assertContrast(4.5, s.onSurface, s.surface, "$name onSurface")
            assertContrast(4.5, s.onBackground, s.background, "$name onBackground")
            // Crossed-out activities, dates and hints.
            assertContrast(4.5, s.onSurfaceVariant, s.surface, "$name onSurfaceVariant")
            // Text typed in Plan's boxes and in dialogs.
            assertContrast(4.5, s.onSurface, s.surfaceContainer, "$name text in a box")
            assertContrast(4.5, s.onSurfaceVariant, s.surfaceContainer, "$name placeholder in a box")
            assertContrast(4.5, s.onSurface, s.surfaceContainerHigh, "$name dialog text")
            assertContrast(4.5, s.onSurface, s.surfaceContainerHighest, "$name selected tab label")
            assertContrast(4.5, s.onPrimary, s.primary, "$name onPrimary")
            assertContrast(4.5, s.inverseOnSurface, s.inverseSurface, "$name snackbar")
        }
    }

    @Test
    fun accentsStandOut() {
        schemes.forEach { (name, s) ->
            // The red dot, the cursor, a focused box's border, the day-start time.
            assertContrast(3.0, s.primary, s.surface, "$name primary on surface")
            assertContrast(3.0, s.primary, s.surfaceContainer, "$name primary in a box")
            assertContrast(3.0, s.primary, s.surfaceContainerHigh, "$name primary in a dialog")
            // An activity's empty ring.
            assertContrast(3.0, s.outline, s.surface, "$name outline")
        }
    }
}

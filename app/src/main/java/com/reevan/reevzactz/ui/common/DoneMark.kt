package com.reevan.reevzactz.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The mark beside an activity: an empty ring, or — once crossed out — Nothing's red dot, which
 * grows out of the ring. Decorative: the row it sits in carries the done state for TalkBack.
 */
@Composable
fun DoneMark(done: Boolean, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    val fill by animateFloatAsState(if (done) 1f else 0f, label = "done")
    val ring = MaterialTheme.colorScheme.outline
    val dot = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(size)) {
        val stroke = 1.5.dp.toPx()
        val radius = this.size.minDimension / 2
        if (fill < 1f) {
            drawCircle(color = ring, radius = radius - stroke / 2, style = Stroke(stroke), alpha = 1f - fill)
        }
        if (fill > 0f) {
            drawCircle(color = dot, radius = radius * fill)
        }
    }
}

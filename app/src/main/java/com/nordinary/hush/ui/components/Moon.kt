package com.nordinary.hush.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/**
 * A moon of which the [lit] share (0 to 1) shows: full at 1, waning to a thin crescent and gone at 0.
 */
@Composable
fun Moon(lit: Float, color: Color, modifier: Modifier = Modifier) {
  Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
    val radius = size.minDimension / 2
    drawCircle(color, radius)
    drawCircle(
      color = Color.Black,
      radius = radius,
      center = Offset(center.x + 2 * radius * lit.coerceIn(0F, 1F), center.y),
      blendMode = BlendMode.Clear,
    )
  }
}

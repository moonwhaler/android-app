package com.nordinary.hush.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.sin

/**
 * A glow around a rounded shape with the corner radius [corner]: it starts in [color] at the shape's edge, fades
 * out over [reach] and swells slowly with [skySeconds]. [lit] scales its strength.
 */
fun DrawScope.drawGlow(color: Color, lit: Float, reach: Float, corner: Float, skySeconds: Float) {
  val breathing = reach * (1F + GLOW_BREATH * sin(skySeconds * GLOW_PACE))
  for (step in GLOW_LAYERS downTo 1) {
    val grow = breathing * step / GLOW_LAYERS
    drawRoundRect(
      color = color.copy(alpha = GLOW_LAYER_ALPHA * lit * (GLOW_LAYERS - step + 1) / GLOW_LAYERS),
      topLeft = Offset(-grow, -grow),
      size = Size(size.width + 2 * grow, size.height + 2 * grow),
      cornerRadius = CornerRadius(corner + grow),
    )
  }
}

private const val GLOW_BREATH = 0.08F
private const val GLOW_PACE = 1.4F
private const val GLOW_LAYERS = 12
private const val GLOW_LAYER_ALPHA = 0.22F

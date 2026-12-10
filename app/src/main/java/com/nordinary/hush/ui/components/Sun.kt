package com.nordinary.hush.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import com.nordinary.hush.ui.theme.hueAndSaturation

/**
 * A sun above a horizon line in [horizon], [set] (0 to 1) of the way down behind it: full above at 0, gone below at
 * 1. Its [color] warms towards amber as it sets. A glow shines from its edge out to [glow] times its radius while that
 * is above 1, read while drawing; it may draw outside the bounds.
 */
@Composable
fun Sun(set: Float, color: Color, horizon: Color, modifier: Modifier = Modifier, glow: () -> Float = { 0F }) {
  Canvas(modifier) {
    val radius = size.minDimension / 2 * SUN_SIZE
    val horizonY = size.height * HORIZON
    val center = Offset(center.x, horizonY - radius * RISE + set.coerceIn(0F, 1F) * radius * (RISE + 1))
    val tone = lerp(color, AMBER.copy(alpha = color.alpha), set.coerceIn(0F, 1F) * WARMING)
    clipRect(left = -size.width, top = -size.height, right = 2 * size.width, bottom = horizonY) {
      val reach = radius * glow()
      if (reach > radius) {
        val brush = Brush.radialGradient(
          radius / reach to tone.copy(alpha = tone.alpha * GLOW_ALPHA),
          1F to tone.copy(alpha = 0F),
          center = center,
          radius = reach,
        )
        drawCircle(brush, reach, center)
      }

      drawCircle(tone, radius, center)
    }

    drawLine(
      color = horizon,
      start = Offset(size.width * (1 - LINE) / 2, horizonY),
      end = Offset(size.width * (1 + LINE) / 2, horizonY),
      strokeWidth = size.minDimension * LINE_WIDTH,
      cap = StrokeCap.Round,
    )
  }
}

/**
 * The disc of a sun whose glow is [glow]: the glow's hue, saturated, light on a [dark] sky and deeper on a light one.
 */
fun sunDisc(glow: Color, dark: Boolean): Color =
  Color.hsl(glow.hueAndSaturation().first, DISC_SATURATION, if (dark) DARK_DISC else LIGHT_DISC)

private const val DISC_SATURATION = 0.85F
private const val DARK_DISC = 0.72F
private const val LIGHT_DISC = 0.6F
private const val SUN_SIZE = 0.62F
private const val HORIZON = 0.82F
private const val RISE = 1.25F
private const val WARMING = 0.6F
private const val GLOW_ALPHA = 0.4F
private const val LINE = 0.9F
private const val LINE_WIDTH = 0.025F
private val AMBER = Color(0xFFFFA45C)

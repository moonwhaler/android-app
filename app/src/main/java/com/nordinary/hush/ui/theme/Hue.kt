package com.nordinary.hush.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * @return the hue in degrees and the saturation of this colour in the HSL model.
 */
internal fun Color.hueAndSaturation(): Pair<Float, Float> {
  val max = maxOf(red, green, blue)
  val min = minOf(red, green, blue)
  val delta = max - min
  if (delta == 0F) return 0F to 0F
  val hue = 60F * when (max) {
    red -> ((green - blue) / delta).mod(6F)
    green -> (blue - red) / delta + 2F
    else -> (red - green) / delta + 4F
  }
  val lightness = (max + min) / 2F
  return hue to delta / (1F - abs(2F * lightness - 1F))
}

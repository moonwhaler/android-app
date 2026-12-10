package com.nordinary.hush.ui.presets

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nordinary.hush.models.SoundGroup
import kotlin.math.abs

/**
 * The colours of a mix's own small sky, from the groups of its sounds and the theme's [accent]: the up to
 * [MAX_COLORS] most frequent groups, the most frequent first and groups of the same count in their order. Each group
 * is a neighbour of the accent's hue, so the skies differ by group and stay within the palette; a pale accent gives
 * quiet skies. The colours run from the deep sky to its horizon glow: brighter towards the last colour on a [dark]
 * sky, deeper on a light one. A mix of one group gets two neighbouring shades of its hue, a mix without sounds no colours, so a
 * sky has none or at least two.
 */
internal fun mixSkyColors(groups: List<SoundGroup>, accent: Color, dark: Boolean): List<Color> {
  val (accentHue, accentSaturation) = accent.hueAndSaturation()
  val hues = groups.groupingBy { it }.eachCount().entries
    .sortedWith(compareByDescending<Map.Entry<SoundGroup, Int>> { it.value }.thenBy { it.key.ordinal })
    .take(MAX_COLORS)
    .map { (accentHue + it.key.hueShift + 360F) % 360F }
    .let { if (it.size == 1) it + (it.single() + SHADE_HUE_SHIFT) % 360F else it }

  val saturation = (if (dark) DARK_SATURATION else LIGHT_SATURATION) * accentSaturation.coerceAtLeast(MIN_ACCENT)
  val (deep, horizon) = if (dark) DARK_DEEP to DARK_HORIZON else LIGHT_DEEP to LIGHT_HORIZON
  return hues.mapIndexed { index, hue ->
    Color.hsl(hue, saturation, deep + (horizon - deep) * index / (hues.size - 1))
  }
}

/**
 * Draws the sky of [colors] from [mixSkyColors] at [strength]: a diagonal gradient that thins out towards the end, so
 * the sky behind the card shows through, and the horizon glow of the last colour rising from the bottom end corner.
 */
internal fun DrawScope.drawMixSky(colors: List<Color>, strength: Float) {
  val stops = colors.mapIndexed { index, color ->
    color.copy(alpha = 1F - (1F - SKY_FADE) * index / (colors.size - 1))
  }

  drawRect(Brush.linearGradient(stops, start = Offset.Zero, end = Offset(size.width, size.height)), alpha = strength)
  drawRect(
    Brush.radialGradient(
      listOf(colors.last().copy(alpha = HORIZON_GLOW), Color.Transparent),
      center = Offset(size.width, size.height),
      radius = size.width * HORIZON_REACH,
    ),
    alpha = strength,
  )
}

private val SoundGroup.hueShift: Float
  get() = when (this) {
    SoundGroup.USER -> -60F
    SoundGroup.WATER -> -30F
    SoundGroup.NOISE -> 0F
    SoundGroup.HOME -> 30F
    SoundGroup.NATURE -> 60F
    SoundGroup.PLACES -> 90F
  }

/**
 * @return the hue in degrees and the saturation of this colour in the HSL model.
 */
private fun Color.hueAndSaturation(): Pair<Float, Float> {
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

private const val MAX_COLORS = 3
private const val DARK_DEEP = 0.15F
private const val DARK_HORIZON = 0.38F
private const val DARK_SATURATION = 0.6F
private const val LIGHT_DEEP = 0.9F
private const val LIGHT_HORIZON = 0.76F
private const val LIGHT_SATURATION = 1F
private const val MIN_ACCENT = 0.35F
private const val SHADE_HUE_SHIFT = 25F
private const val SKY_FADE = 0.35F
private const val HORIZON_GLOW = 0.85F
private const val HORIZON_REACH = 0.7F

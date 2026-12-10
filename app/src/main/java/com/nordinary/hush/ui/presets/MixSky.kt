package com.nordinary.hush.ui.presets

import androidx.compose.ui.graphics.Color
import com.nordinary.hush.models.SoundGroup
import kotlin.math.abs

/**
 * The colours of a mix's own small sky, from the groups of its sounds and the theme's [accent]: the up to
 * [MAX_COLORS] most frequent groups, the most frequent first and groups of the same count in their order. Each group
 * is a neighbour of the accent's hue, so the skies differ by group and stay within the palette; a pale accent gives
 * quiet skies. The colours are deep for a [dark] sky and pale for a light one. A mix of one group gets two shades of
 * its hue, a mix without sounds no colours.
 */
internal fun mixSkyColors(groups: List<SoundGroup>, accent: Color, dark: Boolean): List<Color> {
  val (accentHue, accentSaturation) = accent.hueAndSaturation()
  val hues = groups.groupingBy { it }.eachCount().entries
    .sortedWith(compareByDescending<Map.Entry<SoundGroup, Int>> { it.value }.thenBy { it.key.ordinal })
    .take(MAX_COLORS)
    .map { (accentHue + it.key.hueShift + 360F) % 360F }

  val lightness = if (dark) DARK_LIGHTNESS else LIGHT_LIGHTNESS
  val saturation = (if (dark) DARK_SATURATION else LIGHT_SATURATION) * accentSaturation.coerceAtLeast(MIN_ACCENT)
  return when (hues.size) {
    0 -> emptyList()
    1 -> listOf(-SHADE_STEP, SHADE_STEP).map { Color.hsl(hues.single(), saturation, lightness + it) }
    else -> hues.map { Color.hsl(it, saturation, lightness) }
  }
}

private val SoundGroup.hueShift: Float
  get() = when (this) {
    SoundGroup.USER -> -40F
    SoundGroup.WATER -> -20F
    SoundGroup.NOISE -> 0F
    SoundGroup.HOME -> 20F
    SoundGroup.NATURE -> 40F
    SoundGroup.PLACES -> 60F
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
private const val DARK_LIGHTNESS = 0.22F
private const val DARK_SATURATION = 0.5F
private const val LIGHT_LIGHTNESS = 0.86F
private const val LIGHT_SATURATION = 0.65F
private const val MIN_ACCENT = 0.15F
private const val SHADE_STEP = 0.05F

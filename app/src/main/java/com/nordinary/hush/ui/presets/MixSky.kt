package com.nordinary.hush.ui.presets

import androidx.compose.ui.graphics.Color
import com.nordinary.hush.models.SoundGroup

/**
 * The colours of a mix's own small sky, from the groups of its sounds: the up to [MAX_COLORS] most frequent groups,
 * the most frequent first and groups of the same count in their order, each as its hue; deep for a [dark] sky and
 * pale for a light one. A mix of one group gets two shades of its hue, a mix without sounds no colours.
 */
internal fun mixSkyColors(groups: List<SoundGroup>, dark: Boolean): List<Color> {
  val hues = groups.groupingBy { it }.eachCount().entries
    .sortedWith(compareByDescending<Map.Entry<SoundGroup, Int>> { it.value }.thenBy { it.key.ordinal })
    .take(MAX_COLORS)
    .map { it.key.hue }

  val lightness = if (dark) DARK_LIGHTNESS else LIGHT_LIGHTNESS
  val saturation = if (dark) DARK_SATURATION else LIGHT_SATURATION
  return when (hues.size) {
    0 -> emptyList()
    1 -> listOf(-SHADE_STEP, SHADE_STEP).map { Color.hsl(hues.single(), saturation, lightness + it) }
    else -> hues.map { Color.hsl(it, saturation, lightness) }
  }
}

private val SoundGroup.hue: Float
  get() = when (this) {
    SoundGroup.USER -> 280F
    SoundGroup.NOISE -> 245F
    SoundGroup.WATER -> 205F
    SoundGroup.NATURE -> 150F
    SoundGroup.PLACES -> 35F
    SoundGroup.HOME -> 345F
  }

private const val MAX_COLORS = 3
private const val DARK_LIGHTNESS = 0.22F
private const val DARK_SATURATION = 0.45F
private const val LIGHT_LIGHTNESS = 0.86F
private const val LIGHT_SATURATION = 0.6F
private const val SHADE_STEP = 0.05F

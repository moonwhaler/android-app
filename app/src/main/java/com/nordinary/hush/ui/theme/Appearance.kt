package com.nordinary.hush.ui.theme

import androidx.annotation.StringRes
import com.nordinary.hush.R

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class Contrast(val level: Double, @StringRes val label: Int) {
  STANDARD(0.0, R.string.contrast_standard),
  MEDIUM(0.5, R.string.contrast_medium),
  HIGH(1.0, R.string.contrast_high),
}

enum class HushPalette(val seed: Int, @StringRes val label: Int) {
  MOSS(0xFF236A4B.toInt(), R.string.palette_moss),
  NIGHT(0xFF3F5AA6.toInt(), R.string.palette_night),
  DUSK(0xFF7A5AA6.toInt(), R.string.palette_dusk),
  TIDE(0xFF1F7A80.toInt(), R.string.palette_tide),
  EMBER(0xFFB4532A.toInt(), R.string.palette_ember),
  SAND(0xFF94784A.toInt(), R.string.palette_sand),
}

sealed interface ColorSource {
  data object Wallpaper : ColorSource

  data class Palette(val palette: HushPalette) : ColorSource

  data class Custom(val primary: Int, val secondary: Int) : ColorSource
}

/**
 * Dark mode between [startMinute] and [endMinute] (minutes after midnight). A window whose start is after its end
 * spans midnight.
 */
data class NightWindow(val enabled: Boolean, val startMinute: Int, val endMinute: Int) {
  fun contains(minuteOfDay: Int): Boolean {
    if (!enabled || startMinute == endMinute) return false
    return if (startMinute < endMinute) {
      minuteOfDay in startMinute until endMinute
    } else {
      minuteOfDay >= startMinute || minuteOfDay < endMinute
    }
  }
}

data class Appearance(
  val mode: ThemeMode = ThemeMode.SYSTEM,
  val colorSource: ColorSource = ColorSource.Palette(HushPalette.NIGHT),
  val pureBlack: Boolean = false,
  val contrast: Contrast = Contrast.STANDARD,
  val nightWindow: NightWindow = NightWindow(enabled = false, startMinute = 21 * 60, endMinute = 7 * 60),
  val atmosphere: Boolean = true,
  val skyMotion: Boolean = true,
  val skyFollowsTime: Boolean = true,
) {
  fun isDark(systemDark: Boolean, minuteOfDay: Int): Boolean {
    return when (mode) {
      ThemeMode.DARK -> true
      ThemeMode.LIGHT -> nightWindow.contains(minuteOfDay)
      ThemeMode.SYSTEM -> systemDark || nightWindow.contains(minuteOfDay)
    }
  }
}

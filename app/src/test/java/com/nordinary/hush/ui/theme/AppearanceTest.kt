package com.nordinary.hush.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.materialkolor.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {

  @Test
  fun nightWindow_spanningMidnight() {
    val window = NightWindow(enabled = true, startMinute = 21 * 60, endMinute = 7 * 60)
    assertTrue(window.contains(23 * 60))
    assertTrue(window.contains(0))
    assertTrue(window.contains(6 * 60 + 59))
    assertFalse(window.contains(7 * 60))
    assertFalse(window.contains(12 * 60))
    assertTrue(window.contains(21 * 60))
  }

  @Test
  fun nightWindow_sameDay() {
    val window = NightWindow(enabled = true, startMinute = 13 * 60, endMinute = 15 * 60)
    assertTrue(window.contains(14 * 60))
    assertFalse(window.contains(15 * 60))
    assertFalse(window.contains(12 * 60))
  }

  @Test
  fun nightWindow_disabledOrEmpty() {
    assertFalse(NightWindow(enabled = false, startMinute = 0, endMinute = 1439).contains(600))
    assertFalse(NightWindow(enabled = true, startMinute = 600, endMinute = 600).contains(600))
  }

  @Test
  fun isDark() {
    val night = NightWindow(enabled = true, startMinute = 21 * 60, endMinute = 7 * 60)
    val noon = 12 * 60
    val midnight = 0
    assertEquals(true, Appearance(mode = ThemeMode.DARK).isDark(systemDark = false, minuteOfDay = noon))
    assertEquals(false, Appearance(mode = ThemeMode.LIGHT).isDark(systemDark = true, minuteOfDay = noon))
    assertEquals(true, Appearance(mode = ThemeMode.SYSTEM).isDark(systemDark = true, minuteOfDay = noon))
    assertEquals(false, Appearance(mode = ThemeMode.SYSTEM).isDark(systemDark = false, minuteOfDay = noon))
    assertEquals(true, Appearance(mode = ThemeMode.LIGHT, nightWindow = night).isDark(false, midnight))
    assertEquals(false, Appearance(mode = ThemeMode.LIGHT, nightWindow = night).isDark(false, noon))
  }

  @Test
  fun pureBlack_blackensBackgroundAndDarkensContainers() {
    val scheme = seedColorScheme(HushPalette.MOSS.seed, null, dark = true, Contrast.STANDARD, PaletteStyle.TonalSpot)
    val black = scheme.toPureBlack()
    assertEquals(Color.Black, black.background)
    assertEquals(Color.Black, black.surface)
    assertTrue(black.surfaceContainer.luminance() < scheme.surfaceContainer.luminance())
    assertTrue(black.surfaceContainer.luminance() > 0F)
  }

  @Test
  fun contrast_raisesTextContrast() {
    fun ratio(contrast: Contrast): Float {
      val scheme = seedColorScheme(HushPalette.NIGHT.seed, null, dark = false, contrast, PaletteStyle.TonalSpot)
      return (scheme.surface.luminance() + 0.05F) / (scheme.onSurfaceVariant.luminance() + 0.05F)
    }

    assertTrue(ratio(Contrast.HIGH) > ratio(Contrast.STANDARD))
  }
}

package com.nordinary.hush.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import com.materialkolor.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class SkyTest {

  private fun scheme(palette: HushPalette, dark: Boolean, contrast: Contrast = Contrast.STANDARD) =
    seedColorScheme(palette.seed, null, dark, contrast, PaletteStyle.TonalSpot)

  @Test
  fun lightSky_hasNoStars() {
    val sky = skyColors(scheme(HushPalette.NIGHT, dark = false), dark = false, pureBlack = false, Contrast.STANDARD)
    assertFalse(sky.star.isSpecified)
  }

  @Test
  fun pureBlackSky_isBlackWithStars() {
    val sky = skyColors(scheme(HushPalette.NIGHT, dark = true), dark = true, pureBlack = true, Contrast.STANDARD)
    assertEquals(Color.Black, sky.top)
    assertEquals(Color.Black, sky.bottom)
    assertTrue(sky.star.isSpecified)
  }

  @Test
  fun highContrast_makesSurfacesOpaque() {
    val sky = skyColors(scheme(HushPalette.NIGHT, true, Contrast.HIGH), dark = true, pureBlack = false, Contrast.HIGH)
    assertEquals(1F, sky.glass.alpha)
  }

  @Test
  fun withoutAMomentTheSkyIsTheNightSky() {
    val scheme = scheme(HushPalette.NIGHT, dark = true)
    val sky = skyColors(scheme, dark = true, pureBlack = false, Contrast.STANDARD)
    assertEquals(nightLook(scheme, dark = true, pureBlack = false), sky.look)
    assertEquals(0F, sky.look.haze.alpha)
    assertFalse(sky.daylight)
  }

  @Test
  fun middayHasNoStarsAndNightAllOfThem() {
    val scheme = scheme(HushPalette.NIGHT, dark = true)
    assertEquals(0F, skyColors(scheme, true, false, Contrast.STANDARD, skyMoment(14 * 60)).look.starAlpha)
    assertEquals(1F, skyColors(scheme, true, false, Contrast.STANDARD, skyMoment(23 * 60)).look.starAlpha)
  }

  @Test
  fun pureBlackKeepsItsBlackSkyByDay() {
    val sky =
      skyColors(scheme(HushPalette.NIGHT, dark = true), true, pureBlack = true, Contrast.STANDARD, skyMoment(8 * 60))
    assertEquals(Color.Black, sky.top)
    assertEquals(Color.Black, sky.bottom)
    assertTrue(sky.look.sun.alpha > 0F)
  }

  @Test
  fun textStaysReadableAtEveryTimeOfDay() {
    val minutes = DayPhase.entries.flatMap { listOf(it.startMinute, it.startMinute + 120) }
    val unreadable = mutableListOf<String>()
    for (palette in HushPalette.entries) {
      for (dark in listOf(false, true)) {
        val scheme = scheme(palette, dark)
        for (minute in minutes) {
          val look = skyColors(scheme, dark, pureBlack = false, Contrast.STANDARD, skyMoment(minute)).look
          val glow = look.sun.compositeOver(look.haze)
          val brightest = listOf(
            glow.compositeOver(look.mist.compositeOver(look.bottom)),
            glow.compositeOver(look.top),
          )

          brightest.map { contrastRatio(scheme.onSurface, it) }.filter { it < 4.5F }.forEach {
            unreadable += "$palette dark=$dark minute=$minute: $it"
          }
        }
      }
    }

    assertTrue(unreadable.joinToString("\n"), unreadable.isEmpty())
  }

  @Test
  fun textStaysReadableOnEverySurfaceOfEverySky() {
    for (palette in HushPalette.entries) {
      for (dark in listOf(false, true)) {
        val scheme = scheme(palette, dark)
        val sky = skyColors(scheme, dark, pureBlack = false, Contrast.STANDARD)
        for (backdrop in listOf(sky.top, sky.bottom)) {
          for (surface in listOf(backdrop, sky.glass.compositeOver(backdrop), sky.pill.compositeOver(backdrop))) {
            val ratio = contrastRatio(scheme.onSurface, surface)
            assertTrue("$palette dark=$dark: $ratio", ratio >= 4.5F)
          }
        }
      }
    }
  }

  private fun contrastRatio(a: Color, b: Color): Float {
    val (la, lb) = a.luminance() to b.luminance()
    return (max(la, lb) + 0.05F) / (min(la, lb) + 0.05F)
  }
}

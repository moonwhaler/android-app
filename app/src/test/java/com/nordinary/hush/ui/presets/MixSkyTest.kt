package com.nordinary.hush.ui.presets

import androidx.compose.ui.graphics.Color
import com.nordinary.hush.models.SoundGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixSkyTest {

  @Test
  fun aMixWithoutSoundsHasNoColours() {
    assertEquals(emptyList<Color>(), mixSkyColors(emptyList(), ACCENT, dark = true))
  }

  @Test
  fun aMixOfOneGroupGetsTwoShades() {
    val colors = mixSkyColors(listOf(SoundGroup.WATER, SoundGroup.WATER), ACCENT, dark = true)
    assertEquals(2, colors.size)
    assertNotEquals(colors[0], colors[1])
  }

  @Test
  fun theMostFrequentGroupComesFirstAndTiesGoByGroupOrder() {
    val water = mixSkyColors(listOf(SoundGroup.WATER, SoundGroup.NOISE), ACCENT, dark = true)
    val noiseFirst = mixSkyColors(listOf(SoundGroup.NOISE, SoundGroup.WATER), ACCENT, dark = true)
    assertEquals(noiseFirst, water)

    val mostlyWater = mixSkyColors(listOf(SoundGroup.NOISE, SoundGroup.WATER, SoundGroup.WATER), ACCENT, dark = true)
    assertEquals(mixSkyColors(listOf(SoundGroup.WATER), ACCENT, dark = true).first(), mostlyWater.first())
  }

  @Test
  fun atMostThreeGroupsColourTheSky() {
    assertEquals(3, mixSkyColors(SoundGroup.entries, ACCENT, dark = false).size)
  }

  @Test
  fun aDarkSkyBrightensTowardsItsHorizonAndALightSkyDeepens() {
    val dark = mixSkyColors(listOf(SoundGroup.NOISE), ACCENT, dark = true)
    val light = mixSkyColors(listOf(SoundGroup.NOISE), ACCENT, dark = false)
    assertTrue(dark.last().luminance() > dark.first().luminance())
    assertTrue(light.last().luminance() < light.first().luminance())
  }

  @Test
  fun aDarkSkyIsDeepAndALightSkyPale() {
    val groups = listOf(SoundGroup.NATURE, SoundGroup.HOME)
    assertTrue(mixSkyColors(groups, ACCENT, dark = true).all { it.luminance() < 0.35F })
    assertTrue(mixSkyColors(groups, ACCENT, dark = false).all { it.luminance() > 0.5F })
  }

  @Test
  fun theSkyFollowsTheAccent() {
    val groups = listOf(SoundGroup.NOISE, SoundGroup.WATER)
    assertNotEquals(mixSkyColors(groups, ACCENT, dark = true), mixSkyColors(groups, Color(0xFF8BD6A0), dark = true))
  }

  @Test
  fun aGreyAccentGivesAQuietSky() {
    val vivid = mixSkyColors(listOf(SoundGroup.NOISE), ACCENT, dark = true).first()
    val quiet = mixSkyColors(listOf(SoundGroup.NOISE), Color(0xFF909090), dark = true).first()
    assertTrue(quiet.spread() < vivid.spread())
  }

  private fun Color.spread() = maxOf(red, green, blue) - minOf(red, green, blue)

  private fun Color.luminance() = 0.2126F * red + 0.7152F * green + 0.0722F * blue

  private companion object {
    val ACCENT = Color(0xFFB4C5FF)
  }
}

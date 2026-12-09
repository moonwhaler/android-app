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
    assertEquals(emptyList<Color>(), mixSkyColors(emptyList(), dark = true))
  }

  @Test
  fun aMixOfOneGroupGetsTwoShades() {
    val colors = mixSkyColors(listOf(SoundGroup.WATER, SoundGroup.WATER), dark = true)
    assertEquals(2, colors.size)
    assertNotEquals(colors[0], colors[1])
  }

  @Test
  fun theMostFrequentGroupComesFirstAndTiesGoByGroupOrder() {
    val water = mixSkyColors(listOf(SoundGroup.WATER, SoundGroup.NOISE), dark = true)
    val noiseFirst = mixSkyColors(listOf(SoundGroup.NOISE, SoundGroup.WATER), dark = true)
    assertEquals(noiseFirst, water)

    val mostlyWater = mixSkyColors(listOf(SoundGroup.NOISE, SoundGroup.WATER, SoundGroup.WATER), dark = true)
    assertEquals(noiseFirst.reversed(), mostlyWater)
  }

  @Test
  fun atMostThreeGroupsColourTheSky() {
    assertEquals(3, mixSkyColors(SoundGroup.entries, dark = false).size)
  }

  @Test
  fun aDarkSkyIsDeepAndALightSkyPale() {
    val groups = listOf(SoundGroup.NATURE, SoundGroup.HOME)
    assertTrue(mixSkyColors(groups, dark = true).all { it.luminance() < 0.35F })
    assertTrue(mixSkyColors(groups, dark = false).all { it.luminance() > 0.65F })
  }

  private fun Color.luminance() = 0.2126F * red + 0.7152F * green + 0.0722F * blue
}

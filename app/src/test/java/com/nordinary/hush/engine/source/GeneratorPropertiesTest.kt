package com.nordinary.hush.engine.source

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs

@RunWith(Parameterized::class)
class GeneratorPropertiesTest(
  private val name: String,
  private val factory: (Int, Long) -> SoundSource,
  private val loudnessTolerance: Double,
  private val maxCorrelation: Double,
  private val loudnessOffsetDb: Double,
) {

  @Test
  fun output_isFiniteWithBoundedPeaks() {
    val out = renderFrames(factory(48_000, 1L), 48_000 * 60)
    assertTrue(out.all { it.isFinite() })
    assertTrue("peak of $name", out.maxOf { abs(it) } <= 1.5F)
  }

  @Test
  fun loudness_matchesTarget() {
    for (seed in listOf(1L, 7L)) {
      val out = renderFrames(factory(48_000, seed), 48_000 * 60)
      val level = (kWeightedRmsDb(channel(out, 0)) + kWeightedRmsDb(channel(out, 1))) / 2
      val target = Generator.TARGET_LOUDNESS_DB + loudnessOffsetDb
      assertEquals("loudness of $name, seed $seed", target, level, loudnessTolerance)
    }
  }

  @Test
  fun channels_areDecorrelated() {
    val out = renderFrames(factory(48_000, 1L), 48_000 * 20)
    assertTrue(abs(correlation(channel(out, 0), channel(out, 1))) < maxCorrelation)
  }

  @Test
  fun output_doesNotDependOnBlockSize() {
    val frames = 48_000
    assertArrayEquals(
      renderFrames(factory(48_000, 5L), frames, 1024),
      renderFrames(factory(48_000, 5L), frames, 37),
      0F,
    )
  }

  @Test
  fun output_isDeterministicPerSeed() {
    val frames = 10_000
    assertArrayEquals(renderFrames(factory(48_000, 9L), frames), renderFrames(factory(48_000, 9L), frames), 0F)
    assertFalse(renderFrames(factory(48_000, 9L), frames).contentEquals(renderFrames(factory(48_000, 10L), frames)))
  }

  companion object {
    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun generators(): List<Array<Any>> = listOf(
      arrayOf("white", ::WhiteNoise, 1.0, 0.05, 0.0),
      arrayOf("pink", ::PinkNoise, 1.0, 0.05, 0.0),
      arrayOf("brown", ::BrownNoise, 1.0, 0.05, 0.0),
      arrayOf("grey", ::GreyNoise, 1.0, 0.05, 0.0),
      arrayOf("blue", ::BlueNoise, 1.0, 0.05, 0.0),
      arrayOf("violet", ::VioletNoise, 1.0, 0.05, 0.0),
      arrayOf("wind", ::WindSource, 2.0, 0.2, 0.0),
      arrayOf("rumble", ::RumbleSource, 2.0, 0.9, 0.0),
      arrayOf("surf", ::SurfSource, 2.0, 0.2, 0.0),
      arrayOf("rain", ::RainSource, 2.0, 0.2, RainSource.LOUDNESS_OFFSET_DB),
      arrayOf("clock", ::ClockSource, 2.0, 0.97, ClockSource.LOUDNESS_OFFSET_DB),
    )
  }
}

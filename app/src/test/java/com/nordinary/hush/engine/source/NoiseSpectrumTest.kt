package com.nordinary.hush.engine.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class NoiseSpectrumTest(private val sampleRate: Int) {

  @Test
  fun white_isFlat() = assertSlope(::WhiteNoise, 0.0, 0.7)

  @Test
  fun pink_fallsThreeDbPerOctave() = assertSlope(::PinkNoise, -3.0, 0.7)

  @Test
  fun brown_fallsSixDbPerOctave() = assertSlope(::BrownNoise, -6.0, 1.0)

  @Test
  fun blue_risesThreeDbPerOctave() = assertSlope(::BlueNoise, 3.0, 0.7)

  @Test
  fun violet_risesSixDbPerOctave() = assertSlope(::VioletNoise, 6.0, 0.7)

  @Test
  fun grey_boostsBassAndDipsPresence() {
    val levels = levels(::GreyNoise).toMap()
    val at = { hz: Double -> levels.getValue(kotlin.math.log2(hz)) }
    assertTrue("bass boost", at(125.0) - at(1000.0) > 6)
    assertTrue("presence dip", at(4000.0.coerceAtMost(maxCentre())) < at(1000.0))
  }

  private fun assertSlope(factory: (Int, Long) -> SoundSource, expected: Double, tolerance: Double) {
    val measured = slope(levels(factory))
    assertEquals("slope at $sampleRate Hz", expected, measured, tolerance)
  }

  private fun levels(factory: (Int, Long) -> SoundSource): List<Pair<Double, Double>> {
    val signal = channel(renderFrames(factory(sampleRate, 3L), FFT_SIZE * 60), 0)
    return octaveLevels(powerSpectrum(signal, FFT_SIZE), sampleRate, 44.0, sampleRate / 8.0)
  }

  private fun maxCentre(): Double {
    var centre = 62.5
    while (centre * 2 * kotlin.math.sqrt(2.0) <= sampleRate / 8.0) centre *= 2
    return centre
  }

  companion object {
    private const val FFT_SIZE = 8192

    @JvmStatic
    @Parameterized.Parameters(name = "{0} Hz")
    fun sampleRates() = listOf(44_100, 48_000, 96_000)
  }
}

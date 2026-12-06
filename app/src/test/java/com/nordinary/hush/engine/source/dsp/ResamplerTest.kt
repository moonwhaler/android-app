package com.nordinary.hush.engine.source.dsp

import com.nordinary.hush.engine.source.channel
import com.nordinary.hush.engine.source.powerSpectrum
import com.nordinary.hush.engine.source.rmsDb
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class ResamplerTest {

  @Test
  fun sameRate_returnsInput() {
    val input = sine(1000.0, 48_000, 100)
    assertArrayEquals(input, Resampler.resample(input, 48_000, 48_000, circular = false))
  }

  @Test
  fun length_isRounded() {
    val out = Resampler.resample(ShortArray(2 * 1001), 48_000, 44_100, circular = false)
    assertEquals((1001 * 44_100 / 48_000.0).roundToInt() * 2, out.size)
  }

  @Test
  fun downsampling_keepsFrequencyAndLevel() {
    val out = toFloat(Resampler.resample(sine(1000.0, 48_000, 48_000), 48_000, 44_100, circular = false))
    val left = channel(out, 0).copyOfRange(2000, 42_000)
    val psd = powerSpectrum(left)
    val peak = psd.indices.maxBy { psd[it] }
    assertEquals(1000.0, peak * 44_100.0 / 8192, 44_100.0 / 8192)
    assertEquals(rmsDb(channel(toFloat(sine(1000.0, 48_000, 48_000)), 0)), rmsDb(left), 0.2)
  }

  @Test
  fun downsampling_suppressesFrequenciesAboveNewNyquist() {
    val input = sine(23_000.0, 48_000, 48_000)
    val out = toFloat(Resampler.resample(input, 48_000, 44_100, circular = false))
    val inLevel = rmsDb(channel(toFloat(input), 0))
    val outLevel = rmsDb(channel(out, 0).copyOfRange(2000, 42_000))
    assertTrue("alias at ${outLevel - inLevel} dB", outLevel - inLevel < -60)
  }

  @Test
  fun upsampling_keepsLevel() {
    val out = toFloat(Resampler.resample(sine(1000.0, 44_100, 44_100), 44_100, 48_000, circular = false))
    assertEquals(
      rmsDb(channel(toFloat(sine(1000.0, 44_100, 44_100)), 0)),
      rmsDb(channel(out, 0).copyOfRange(2000, 46_000)),
      0.2,
    )
  }

  @Test
  fun circularInput_loopsWithoutSeam() {
    val input = sine(480.0, 48_000, 48_000)
    val out = Resampler.resample(input, 48_000, 44_100, circular = true)
    val frames = out.size / 2
    val maxStep = (1 until frames).maxOf { abs(out[it * 2] - out[(it - 1) * 2]) }
    val seamStep = abs(out[0] - out[(frames - 1) * 2])
    assertTrue("seam step $seamStep, max step $maxStep", seamStep <= maxStep * 1.05)
  }

  private fun sine(frequency: Double, rate: Int, frames: Int) = ShortArray(frames * 2) {
    (sin(2 * PI * frequency * (it / 2) / rate) * 16_000).roundToInt().toShort()
  }

  private fun toFloat(samples: ShortArray) = FloatArray(samples.size) { samples[it] / 32768F }
}

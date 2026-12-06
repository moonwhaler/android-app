package com.nordinary.hush.engine.source.dsp

import com.nordinary.hush.engine.source.recorded.toPcm16
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Band-limited sample rate conversion of interleaved stereo 16-bit PCM with a Kaiser-windowed
 * sinc kernel.
 */
object Resampler {

  private const val ZERO_CROSSINGS = 24
  private const val PHASES = 256
  private const val KAISER_BETA = 8.0
  private const val ROLLOFF = 0.9

  private val kernel = FloatArray(ZERO_CROSSINGS * PHASES + 2) { i ->
    val x = i.toDouble() / PHASES
    if (x > ZERO_CROSSINGS) return@FloatArray 0F
    val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
    val r = x / ZERO_CROSSINGS
    (sinc * besselI0(KAISER_BETA * sqrt(1 - r * r)) / besselI0(KAISER_BETA)).toFloat()
  }

  /**
   * Converts [input] from [inRate] to [outRate] and returns [input] itself when the rates match.
   * The result has
   * `round(frames * outRate / inRate)` frames. A [circular] input is treated as one period of a
   * loop: the kernel wraps around its ends, and the result loops without a seam.
   */
  fun resample(input: ShortArray, inRate: Int, outRate: Int, circular: Boolean): ShortArray {
    val inFrames = input.size / 2
    if (inRate == outRate || inFrames == 0) return input

    val outFrames = (inFrames.toLong() * outRate / inRate.toDouble()).roundToInt()
    val step = inFrames.toDouble() / outFrames
    val cutoff = minOf(1.0, outRate.toDouble() / inRate) * ROLLOFF
    val reach = ZERO_CROSSINGS / cutoff
    val output = ShortArray(outFrames * 2)
    for (n in 0 until outFrames) {
      val t = n * step
      val first = floor(t - reach).toInt() + 1
      val last = floor(t + reach).toInt()
      var left = 0.0
      var right = 0.0
      for (i in first..last) {
        val index = when {
          circular -> Math.floorMod(i, inFrames)
          i < 0 || i >= inFrames -> continue
          else -> i
        }

        val weight = kernelAt(abs(t - i) * cutoff)
        left += input[index * 2] * weight
        right += input[index * 2 + 1] * weight
      }

      output[n * 2] = toPcm16(left * cutoff)
      output[n * 2 + 1] = toPcm16(right * cutoff)
    }

    return output
  }

  private fun kernelAt(x: Double): Float {
    val position = x * PHASES
    val index = position.toInt()
    if (index >= kernel.size - 1) return 0F
    val fraction = (position - index).toFloat()
    return kernel[index] + (kernel[index + 1] - kernel[index]) * fraction
  }

  private fun besselI0(x: Double): Double {
    var sum = 1.0
    var term = 1.0
    var k = 1
    while (term > 1e-12 * sum) {
      val half = x / (2 * k)
      term *= half * half
      sum += term
      k++
    }

    return sum
  }
}

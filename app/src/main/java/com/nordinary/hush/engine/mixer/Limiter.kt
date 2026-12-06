package com.nordinary.hush.engine.mixer

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp

/**
 * Stereo-linked look-ahead peak limiter. Output is delayed by the look-ahead time, the gain drops
 * instantly when a peak enters the look-ahead window and recovers slowly afterwards.
 */
internal class Limiter(sampleRate: Int) {

  private val lookahead = ceil(LOOKAHEAD_SECONDS * sampleRate).toInt()
  private val delay = FloatArray(lookahead * 2)
  private val release = exp(-1.0 / (RELEASE_SECONDS * sampleRate)).toFloat()
  private var position = 0
  private var gain = 1F
  private var hold = 0

  fun process(buffer: FloatArray, frames: Int) {
    var i = 0
    repeat(frames) {
      val left = buffer[i]
      val right = buffer[i + 1]
      val peak = maxOf(abs(left), abs(right))
      val required = if (peak > THRESHOLD) THRESHOLD / peak else 1F
      if (required <= gain) {
        gain = required
        hold = lookahead
      } else if (hold > 0) {
        hold--
      } else {
        gain = minOf(required, 1F - (1F - gain) * release)
      }

      val d = position * 2
      buffer[i] = (delay[d] * gain).coerceIn(-1F, 1F)
      buffer[i + 1] = (delay[d + 1] * gain).coerceIn(-1F, 1F)
      delay[d] = left
      delay[d + 1] = right
      if (++position == lookahead) position = 0
      i += 2
    }
  }

  companion object {
    const val THRESHOLD = 0.89F
    const val LOOKAHEAD_SECONDS = 0.002
    private const val RELEASE_SECONDS = 0.15
  }
}

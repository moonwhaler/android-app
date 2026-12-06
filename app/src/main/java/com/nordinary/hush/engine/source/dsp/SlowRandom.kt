package com.nordinary.hush.engine.source.dsp

import kotlin.math.PI
import kotlin.math.cos

/**
 * A smooth random walk in [0, 1]. It moves to a new random target every [minPeriod] to
 * [maxPeriod] seconds with cosine interpolation. Call [tick] once per control period.
 */
class SlowRandom(
  private val rng: Rng,
  controlRate: Float,
  minPeriod: Float,
  maxPeriod: Float,
) {

  private val minTicks = (minPeriod * controlRate).toInt().coerceAtLeast(1)
  private val maxTicks = (maxPeriod * controlRate).toInt().coerceAtLeast(minTicks)
  private var from = rng.nextFloat()
  private var to = rng.nextFloat()
  private var length = nextLength()
  private var position = 0

  fun tick(): Float {
    position++
    if (position >= length) {
      from = to
      to = rng.nextFloat()
      length = nextLength()
      position = 0
    }

    val t = position.toFloat() / length
    return from + (to - from) * (1 - cos(PI * t).toFloat()) / 2
  }

  private fun nextLength(): Int = minTicks + (rng.nextFloat() * (maxTicks - minTicks + 1)).toInt()
}

package com.nordinary.hush.engine.source.dsp

/**
 * xorshift128+ pseudo-random generator, seeded through splitmix64.
 */
class Rng(seed: Long) {

  private var s0: Long
  private var s1: Long

  init {
    s0 = splitMix(seed + GOLDEN_GAMMA)
    s1 = splitMix(seed + 2 * GOLDEN_GAMMA)
  }

  fun nextLong(): Long {
    var x = s0
    val y = s1
    s0 = y
    x = x xor (x shl 23)
    s1 = x xor y xor (x ushr 17) xor (y ushr 26)
    return s1 + y
  }

  /**
   * Returns a uniformly distributed value in [0, 1).
   */
  fun nextFloat(): Float = (nextLong() ushr 40).toFloat() * TWO_POW_MINUS_24

  /**
   * Returns a uniformly distributed value in [min, max).
   */
  fun nextFloat(min: Float, max: Float): Float = min + (max - min) * nextFloat()

  /**
   * Returns a uniformly distributed value in [-1, 1).
   */
  fun nextBipolar(): Float = nextFloat() * 2F - 1F

  private companion object {
    val GOLDEN_GAMMA = 0x9E3779B97F4A7C15uL.toLong()
    val MIX_1 = 0xBF58476D1CE4E5B9uL.toLong()
    val MIX_2 = 0x94D049BB133111EBuL.toLong()
    const val TWO_POW_MINUS_24 = 1F / (1 shl 24)

    fun splitMix(seed: Long): Long {
      var z = seed
      z = (z xor (z ushr 30)) * MIX_1
      z = (z xor (z ushr 27)) * MIX_2
      return z xor (z ushr 31)
    }
  }
}

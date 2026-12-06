package com.nordinary.hush.engine.source.dsp

import kotlin.math.PI
import kotlin.math.tan

/**
 * Topology-preserving-transform state-variable filter. It stays stable while its cutoff is
 * modulated, which makes it suitable for sweeping filters.
 */
class Svf {

  private var k = 1F
  private var a1 = 0F
  private var a2 = 0F
  private var a3 = 0F
  private var ic1 = 0F
  private var ic2 = 0F
  private var band = 0F
  private var low = 0F

  fun set(sampleRate: Int, cutoff: Float, q: Float) {
    val g = tan(PI * cutoff / sampleRate).toFloat()
    k = 1F / q
    a1 = 1F / (1F + g * (g + k))
    a2 = g * a1
    a3 = g * a2
  }

  /**
   * Band-pass with 0 dB gain at the cutoff.
   */
  fun bandPass(x: Float): Float {
    tick(x)
    return k * band
  }

  fun lowPass(x: Float): Float {
    tick(x)
    return low
  }

  private fun tick(x: Float) {
    val v3 = x - ic2
    band = a1 * ic1 + a2 * v3
    low = ic2 + a2 * ic1 + a3 * v3
    ic1 = 2 * band - ic1
    ic2 = 2 * low - ic2
  }
}

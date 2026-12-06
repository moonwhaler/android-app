package com.nordinary.hush.engine.source.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Second-order IIR filter in transposed direct form II with coefficients from the RBJ audio EQ
 * cookbook.
 */
class Biquad {

  private var b0 = 1.0
  private var b1 = 0.0
  private var b2 = 0.0
  private var a1 = 0.0
  private var a2 = 0.0
  private var z1 = 0.0
  private var z2 = 0.0

  fun process(x: Float): Float {
    val y = b0 * x + z1
    z1 = b1 * x - a1 * y + z2
    z2 = b2 * x - a2 * y
    return y.toFloat()
  }

  fun setLowPass(sampleRate: Int, frequency: Float, q: Float) {
    val w = omega(sampleRate, frequency)
    val alpha = sin(w) / (2 * q)
    val c = cos(w)
    set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
  }

  fun setHighPass(sampleRate: Int, frequency: Float, q: Float) {
    val w = omega(sampleRate, frequency)
    val alpha = sin(w) / (2 * q)
    val c = cos(w)
    set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
  }

  /**
   * Band-pass with 0 dB gain at [frequency].
   */
  fun setBandPass(sampleRate: Int, frequency: Float, q: Float) {
    val w = omega(sampleRate, frequency)
    val alpha = sin(w) / (2 * q)
    set(alpha, 0.0, -alpha, 1 + alpha, -2 * cos(w), 1 - alpha)
  }

  fun setPeaking(sampleRate: Int, frequency: Float, q: Float, gainDb: Float) {
    val w = omega(sampleRate, frequency)
    val alpha = sin(w) / (2 * q)
    val a = 10.0.pow(gainDb / 40.0)
    val c = cos(w)
    set(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
  }

  fun setLowShelf(sampleRate: Int, frequency: Float, gainDb: Float) {
    val w = omega(sampleRate, frequency)
    val a = 10.0.pow(gainDb / 40.0)
    val c = cos(w)
    val k = 2 * sqrt(a) * sin(w) / SQRT_2
    set(
      a * ((a + 1) - (a - 1) * c + k),
      2 * a * ((a - 1) - (a + 1) * c),
      a * ((a + 1) - (a - 1) * c - k),
      (a + 1) + (a - 1) * c + k,
      -2 * ((a - 1) + (a + 1) * c),
      (a + 1) + (a - 1) * c - k,
    )
  }

  fun setHighShelf(sampleRate: Int, frequency: Float, gainDb: Float) {
    val w = omega(sampleRate, frequency)
    val a = 10.0.pow(gainDb / 40.0)
    val c = cos(w)
    val k = 2 * sqrt(a) * sin(w) / SQRT_2
    set(
      a * ((a + 1) + (a - 1) * c + k),
      -2 * a * ((a - 1) + (a + 1) * c),
      a * ((a + 1) + (a - 1) * c - k),
      (a + 1) - (a - 1) * c + k,
      2 * ((a - 1) - (a + 1) * c),
      (a + 1) - (a - 1) * c - k,
    )
  }

  private fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
    this.b0 = b0 / a0
    this.b1 = b1 / a0
    this.b2 = b2 / a0
    this.a1 = a1 / a0
    this.a2 = a2 / a0
  }

  private fun omega(sampleRate: Int, frequency: Float) = 2 * PI * frequency / sampleRate

  private companion object {
    val SQRT_2 = sqrt(2.0)
  }
}

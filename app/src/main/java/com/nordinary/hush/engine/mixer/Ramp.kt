package com.nordinary.hush.engine.mixer

/**
 * A value that moves linearly to a target over a number of samples.
 */
internal class Ramp(initial: Float) {

  var value = initial
    private set

  private var target = initial
  private var step = 0F
  private var remaining = 0

  val isRunning: Boolean get() = remaining > 0

  fun start(to: Float, frames: Int) {
    target = to
    if (frames <= 0) {
      value = to
      remaining = 0
    } else {
      step = (to - value) / frames
      remaining = frames
    }
  }

  fun next(): Float {
    if (remaining > 0) {
      remaining--
      value = if (remaining == 0) target else value + step
    }

    return value
  }
}

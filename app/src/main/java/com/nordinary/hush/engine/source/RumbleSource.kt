package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.SlowRandom
import kotlin.math.pow

/**
 * Low-passed brown noise whose level drifts by a few decibels, like a distant rumble.
 */
class RumbleSource(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = BrownChannel(Rng(seed), sampleRate)
  private val right = BrownChannel(Rng(seed + RIGHT_CHANNEL_SEED), sampleRate)
  private val leftFilter = Biquad().apply { setLowPass(sampleRate, 150F, 0.707F) }
  private val rightFilter = Biquad().apply { setLowPass(sampleRate, 150F, 0.707F) }
  private val level = SlowRandom(Rng(seed - 1), controlRate, 10F, 30F)
  private var gain = 0F

  override fun control() {
    gain = GAIN * 10F.pow((level.tick() * 6F - 3F) / 20F)
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    val l = leftFilter.process(left.next())
    val r = rightFilter.process(right.next())
    out[index] = gain * (l + WIDTH_MIX * r)
    out[index + 1] = gain * (r + WIDTH_MIX * l)
  }

  private companion object {
    const val GAIN = 13.56F

    // Low frequencies are heard nearly mono, so the channels share half of each other's signal.
    const val WIDTH_MIX = 0.5F
  }
}

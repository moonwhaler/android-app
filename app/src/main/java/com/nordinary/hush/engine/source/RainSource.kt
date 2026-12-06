package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.SlowRandom
import kotlin.math.exp

/**
 * High-passed noise as a steady patter with sparse, randomly timed drops on top.
 */
class RainSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val modulation = Rng(seed - 1)
  private val level = SlowRandom(modulation, controlRate, 5F, 15F)
  private val density = SlowRandom(modulation, controlRate, 3F, 10F)
  private val left = Channel(seed)
  private val right = Channel(seed + RIGHT_CHANNEL_SEED)
  private var bedGain = 0F
  private var dropProbability = 0F

  override fun control() {
    bedGain = BED * (0.7F + 0.3F * level.tick())
    dropProbability = (40F + 110F * density.tick()) / sampleRate
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private inner class Channel(seed: Long) {
    private val rng = Rng(seed)
    private val bed = Biquad().apply { setHighPass(sampleRate, 2500F, 0.707F) }
    private val drop = Biquad().apply { setBandPass(sampleRate, 4000F, 0.8F) }
    private var dropEnvelope = 0F
    private var dropDecay = 0F

    fun next(): Float {
      if (rng.nextFloat() < dropProbability) {
        dropEnvelope += rng.nextFloat(0.3F, 1F)
        dropDecay = exp(-1F / (rng.nextFloat(0.001F, 0.005F) * sampleRate))
      }

      val noise = rng.nextBipolar()
      val drops = drop.process(dropEnvelope * noise)
      dropEnvelope *= dropDecay
      return bedGain * bed.process(noise) + drops
    }
  }

  private companion object {
    const val GAIN = 0.1677F
    const val BED = 0.5F
  }
}

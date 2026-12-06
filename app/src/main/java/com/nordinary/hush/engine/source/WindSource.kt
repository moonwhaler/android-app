package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.SlowRandom
import com.nordinary.hush.engine.source.dsp.Svf

/**
 * Pink noise through a band-pass whose cutoff and resonance drift slowly, with gusts that swell
 * and fade. Each channel drifts on its own.
 */
class WindSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val gust = SlowRandom(Rng(seed - 1), controlRate, 3F, 12F)
  private val left = Channel(seed)
  private val right = Channel(seed + RIGHT_CHANNEL_SEED)
  private var gain = 0F

  override fun control() {
    val g = gust.tick()
    gain = GAIN * (0.3F + 0.7F * g * g)
    left.control()
    right.control()
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = gain * left.next()
    out[index + 1] = gain * right.next()
  }

  private inner class Channel(seed: Long) {
    private val noise = PinkChannel(Rng(seed))
    private val modulation = Rng(seed + 1)
    private val cutoff = SlowRandom(modulation, controlRate, 4F, 20F)
    private val resonance = SlowRandom(modulation, controlRate, 4F, 20F)
    private val filter = Svf()

    fun control() {
      filter.set(sampleRate, 250F + 650F * cutoff.tick(), 1.5F + 1.5F * resonance.tick())
    }

    fun next(): Float = filter.bandPass(noise.next())
  }

  private companion object {
    const val GAIN = 0.2802F
  }
}

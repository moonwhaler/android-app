package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.SlowRandom
import com.nordinary.hush.engine.source.dsp.Svf

/**
 * Wind whose strength moves on three time scales: a slow change of weather, gusts that build and
 * die down within seconds, and a quick flutter. The strength sets the level, opens a low-pass
 * filter on brown noise, raises the pitch of a soft whistle and adds a rush of air at the peaks of
 * gusts. Both channels share the weather and the gusts and flutter on their own.
 */
class WindSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val rng = Rng(seed - 1)
  private val weather = SlowRandom(rng, controlRate, 8F, 20F)
  private val gust = SlowRandom(rng, controlRate, 2F, 6F)
  private val whistle = SlowRandom(rng, controlRate, 8F, 25F)
  private val left = Channel(seed)
  private val right = Channel(seed + RIGHT_CHANNEL_SEED)

  override fun control() {
    val w = weather.tick()
    val g = gust.tick()
    val strength = 0.25F + 0.15F * w + 0.6F * g * g * (0.6F + 0.4F * w)
    val whistleAmount = whistle.tick()
    left.control(strength, whistleAmount)
    right.control(strength, whistleAmount)
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private inner class Channel(seed: Long) {
    private val brown = BrownChannel(Rng(seed + 1), sampleRate)
    private val pink = PinkChannel(Rng(seed + 2))
    private val flutter = SlowRandom(Rng(seed + 3), controlRate, 0.3F, 1.2F)
    private val detune = SlowRandom(Rng(seed + 4), controlRate, 3F, 9F)
    private val body = Svf()
    private val whistleFilter = Svf()
    private val rushFilter = Svf()
    private val rumbleCut = Biquad().apply { setHighPass(sampleRate, 35F, 0.707F) }
    private var bodyLevel = 0F
    private var whistleLevel = 0F
    private var rushLevel = 0F

    fun control(strength: Float, whistleAmount: Float) {
      val s = (strength + 0.08F * (flutter.tick() - 0.5F)).coerceIn(0.05F, 1F)
      body.set(sampleRate, 150F + 1100F * s * s, 0.6F)
      whistleFilter.set(sampleRate, (220F + 650F * s) * (0.94F + 0.12F * detune.tick()), 14F)
      rushFilter.set(sampleRate, 700F + 1100F * s, 0.7F)
      bodyLevel = 0.12F + 0.88F * s * s
      whistleLevel = WHISTLE_MIX * whistleAmount * s * s
      rushLevel = RUSH_MIX * s * s * s
    }

    fun next(): Float {
      val air = pink.next()
      val wind = bodyLevel * body.lowPass(BROWN_MIX * brown.next()) +
        whistleLevel * whistleFilter.bandPass(air) +
        rushLevel * rushFilter.bandPass(air)
      return rumbleCut.process(wind)
    }
  }

  private companion object {
    const val GAIN = 0.733F
    const val BROWN_MIX = 60F
    const val WHISTLE_MIX = 1.2F
    const val RUSH_MIX = 0.06F
  }
}

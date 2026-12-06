package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.PinkFilter
import com.nordinary.hush.engine.source.dsp.Rng
import kotlin.math.PI
import kotlin.math.exp

/**
 * Flat spectrum.
 */
class WhiteNoise(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = Rng(seed)
  private val right = Rng(seed + RIGHT_CHANNEL_SEED)

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.nextBipolar()
    out[index + 1] = GAIN * right.nextBipolar()
  }

  private companion object {
    const val GAIN = 0.07889F
  }
}

/**
 * -3 dB per octave.
 */
class PinkNoise(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = PinkChannel(Rng(seed))
  private val right = PinkChannel(Rng(seed + RIGHT_CHANNEL_SEED))

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private companion object {
    const val GAIN = 0.0387F
  }
}

/**
 * -6 dB per octave above 10 Hz.
 */
class BrownNoise(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = BrownChannel(Rng(seed), sampleRate)
  private val right = BrownChannel(Rng(seed + RIGHT_CHANNEL_SEED), sampleRate)

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private companion object {
    const val GAIN = 13.17F
  }
}

/**
 * White noise shaped by an approximate inverse equal-loudness curve, so that it sounds equally
 * loud across frequencies.
 */
class GreyNoise(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = GreyChannel(Rng(seed))
  private val right = GreyChannel(Rng(seed + RIGHT_CHANNEL_SEED))

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private inner class GreyChannel(private val rng: Rng) {
    private val bass = Biquad().apply { setLowShelf(sampleRate, 150F, 12F) }
    private val presence = Biquad().apply { setPeaking(sampleRate, 3500F, 1F, -8F) }
    private val air = Biquad().apply { setHighShelf(sampleRate, 10_000F, 6F) }

    fun next(): Float = air.process(presence.process(bass.process(rng.nextBipolar())))
  }

  private companion object {
    const val GAIN = 0.05132F
  }
}

/**
 * +3 dB per octave: the first difference of pink noise.
 */
class BlueNoise(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = PinkChannel(Rng(seed))
  private val right = PinkChannel(Rng(seed + RIGHT_CHANNEL_SEED))
  private var previousLeft = 0F
  private var previousRight = 0F

  override fun renderFrame(out: FloatArray, index: Int) {
    val l = left.next()
    val r = right.next()
    out[index] = GAIN * (l - previousLeft)
    out[index + 1] = GAIN * (r - previousRight)
    previousLeft = l
    previousRight = r
  }

  private companion object {
    const val GAIN = 0.04257F
  }
}

/**
 * +6 dB per octave: the first difference of white noise.
 */
class VioletNoise(sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val left = Rng(seed)
  private val right = Rng(seed + RIGHT_CHANNEL_SEED)
  private var previousLeft = 0F
  private var previousRight = 0F

  override fun renderFrame(out: FloatArray, index: Int) {
    val l = left.nextBipolar()
    val r = right.nextBipolar()
    out[index] = GAIN * (l - previousLeft)
    out[index + 1] = GAIN * (r - previousRight)
    previousLeft = l
    previousRight = r
  }

  private companion object {
    const val GAIN = 0.05445F
  }
}

internal class PinkChannel(private val rng: Rng) {
  private val filter = PinkFilter()

  fun next(): Float = filter.process(rng.nextBipolar())
}

internal class BrownChannel(private val rng: Rng, sampleRate: Int) {
  private val leak = exp(-2 * PI * 10 / sampleRate).toFloat()
  private var y = 0F

  fun next(): Float {
    y = leak * y + (1 - leak) * rng.nextBipolar()
    return y
  }
}

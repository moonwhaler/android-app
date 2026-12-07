package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.Svf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

/**
 * Waves that arrive every 6 to 12 seconds, swell and wash out over a quiet bed. Each wave opens a
 * low-pass filter on noise and sits at its own position in the stereo field.
 */
class SurfSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val rng = Rng(seed - 1)
  private val left = Channel(seed)
  private val right = Channel(seed + RIGHT_CHANNEL_SEED)

  private val age = IntArray(MAX_WAVES)
  private val riseTicks = IntArray(MAX_WAVES)
  private val decay = FloatArray(MAX_WAVES)
  private val amplitude = FloatArray(MAX_WAVES)
  private val pan = FloatArray(MAX_WAVES)
  private val active = BooleanArray(MAX_WAVES)
  private var ticksUntilWave = 0

  override fun control() {
    if (--ticksUntilWave <= 0) {
      startWave()
      ticksUntilWave = (rng.nextFloat(6F, 12F) * controlRate).toInt()
    }

    var envelopeLeft = 0F
    var envelopeRight = 0F
    for (i in 0 until MAX_WAVES) {
      if (!active[i]) continue
      val t = age[i]++
      val envelope = if (t < riseTicks[i]) {
        amplitude[i] * (1 - cos(PI * t / riseTicks[i]).toFloat()) / 2
      } else {
        amplitude[i] * exp(-(t - riseTicks[i]) * decay[i])
      }

      if (t >= riseTicks[i] && envelope < 0.001F) {
        active[i] = false
        continue
      }

      envelopeLeft += envelope * (1 - pan[i])
      envelopeRight += envelope * (1 + pan[i])
    }

    left.control(envelopeLeft)
    right.control(envelopeRight)
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    out[index] = GAIN * left.next()
    out[index + 1] = GAIN * right.next()
  }

  private fun startWave() {
    val slot = active.indexOfFirst { !it }
    if (slot < 0) return
    active[slot] = true
    age[slot] = 0
    riseTicks[slot] = (rng.nextFloat(1.5F, 3F) * controlRate).toInt()
    decay[slot] = 1F / (rng.nextFloat(3F, 6F) * controlRate)
    amplitude[slot] = rng.nextFloat(0.6F, 1F)
    pan[slot] = rng.nextFloat(-0.3F, 0.3F)
  }

  private inner class Channel(seed: Long) {
    private val rng = Rng(seed)
    private val pink = PinkChannel(Rng(seed + 1))
    private val filter = Svf()
    private var level = BED

    fun control(envelope: Float) {
      filter.set(sampleRate, 400F + 2400F * envelope.coerceAtMost(1F), 0.707F)
      level = BED + envelope
    }

    fun next(): Float = level * filter.lowPass(PINK_MIX * pink.next() + WHITE_MIX * rng.nextBipolar())
  }

  private companion object {
    const val GAIN = 0.1083F
    const val MAX_WAVES = 4
    const val BED = 0.25F
    const val PINK_MIX = 0.85F
    const val WHITE_MIX = 0.15F
  }
}

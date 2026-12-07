package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.Rng
import com.nordinary.hush.engine.source.dsp.SlowRandom
import com.nordinary.hush.engine.source.dsp.Svf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.tanh

/**
 * Distant thunder: a low bed of brown noise with rolls that swell over a few seconds and fade
 * slowly, every 8 to 25 seconds. A roll flutters while it lasts and opens a low-pass filter, and
 * soft saturation adds overtones of the low end, so the rumble stays audible on small speakers.
 */
class RumbleSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val rng = Rng(seed - 1)
  private val flutter = SlowRandom(Rng(seed - 2), controlRate, 0.25F, 0.9F)
  private val left = Channel(seed)
  private val right = Channel(seed + RIGHT_CHANNEL_SEED)
  private var ticksUntilRoll = 0
  private var rollAge = 0
  private var rollRise = 1
  private var rollDecay = 0F
  private var rollAmplitude = 0F
  private var roll = 0F

  override fun control() {
    if (--ticksUntilRoll <= 0) {
      rollAge = 0
      rollRise = (rng.nextFloat(1.5F, 4F) * controlRate).toInt()
      rollDecay = 1F / (rng.nextFloat(4F, 10F) * controlRate)
      rollAmplitude = rng.nextFloat(0.5F, 1F)
      ticksUntilRoll = (rng.nextFloat(8F, 25F) * controlRate).toInt()
    }

    val t = rollAge++
    roll = if (t < rollRise) {
      rollAmplitude * (1 - cos(PI * t / rollRise).toFloat()) / 2
    } else {
      rollAmplitude * exp(-(t - rollRise) * rollDecay)
    }

    val swell = roll * (0.6F + 0.4F * flutter.tick())
    val cutoff = 300F + 500F * swell
    val level = BED + swell
    left.control(cutoff, level)
    right.control(cutoff, level)
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    val l = left.next()
    val r = right.next()
    out[index] = GAIN * (l + WIDTH_MIX * r)
    out[index + 1] = GAIN * (r + WIDTH_MIX * l)
  }

  private inner class Channel(seed: Long) {
    private val brown = BrownChannel(Rng(seed), sampleRate)
    private val body = Svf()
    private val subCut = Biquad().apply { setHighPass(sampleRate, 55F, 0.707F) }
    private var level = BED

    fun control(cutoff: Float, level: Float) {
      body.set(sampleRate, cutoff, 0.8F)
      this.level = level
    }

    fun next(): Float {
      val x = level * body.lowPass(BROWN_MIX * brown.next())
      return subCut.process(tanh(DRIVE * x) / DRIVE)
    }
  }

  private companion object {
    const val GAIN = 1.328F
    const val BED = 0.3F
    const val BROWN_MIX = 30F
    const val DRIVE = 4F

    // Low frequencies are heard nearly mono, so the channels share half of each other's signal.
    const val WIDTH_MIX = 0.5F
  }
}

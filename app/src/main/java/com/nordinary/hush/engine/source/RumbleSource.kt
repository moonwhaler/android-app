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
 * Distant thunder. A low bed of brown noise carries rolls that swell over a few seconds and fade
 * slowly, every 8 to 25 seconds. Every 10 to 20 seconds a soft thunder strike swells within a
 * second and rolls away over a few seconds, a little brighter at first. Soft saturation adds
 * overtones of the low end, so the rumble stays audible on small speakers.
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

  private val thunder = Thunder(Rng(seed - 3))

  override fun control() {
    if (--ticksUntilRoll <= 0) {
      rollAge = 0
      rollRise = (rng.nextFloat(1.5F, 4F) * controlRate).toInt()
      rollDecay = 1F / (rng.nextFloat(4F, 10F) * controlRate)
      rollAmplitude = rng.nextFloat(0.5F, 1F)
      ticksUntilRoll = (rng.nextFloat(8F, 25F) * controlRate).toInt()
    }

    val t = rollAge++
    val roll = if (t < rollRise) {
      rollAmplitude * (1 - cos(PI * t / rollRise).toFloat()) / 2
    } else {
      rollAmplitude * exp(-(t - rollRise) * rollDecay)
    }

    val swell = roll * (0.6F + 0.4F * flutter.tick())
    val strike = thunder.tick()
    val bodyCutoff = 300F + 500F * swell
    val thunderCutoff = 250F + 800F * thunder.brightness
    left.control(bodyCutoff, BED + swell, thunderCutoff, strike)
    right.control(bodyCutoff, BED + swell, thunderCutoff, strike)
  }

  override fun renderFrame(out: FloatArray, index: Int) {
    val l = left.next()
    val r = right.next()
    out[index] = GAIN * (l + WIDTH_MIX * r)
    out[index + 1] = GAIN * (r + WIDTH_MIX * l)
  }

  /**
   * The envelope of a thunder strike: a single swell with its own attack and decay, and a
   * brightness that fades over the strike.
   */
  private inner class Thunder(private val rng: Rng) {
    private val brightnessDecay = exp(-1F / (BRIGHTNESS_SECONDS * controlRate))
    private var ticksUntilStrike = (rng.nextFloat(5F, 15F) * controlRate).toInt()
    private var age = 0
    private var attack = 1
    private var decay = 0F
    private var amplitude = 0F

    var brightness = 0F
      private set

    fun tick(): Float {
      if (--ticksUntilStrike <= 0) {
        age = 0
        attack = (rng.nextFloat(0.3F, 0.8F) * controlRate).toInt()
        decay = 1F / (rng.nextFloat(1.5F, 3.5F) * controlRate)
        amplitude = rng.nextFloat(0.3F, 0.6F)
        brightness = rng.nextFloat(0.2F, 0.5F)
        ticksUntilStrike = (rng.nextFloat(10F, 20F) * controlRate).toInt()
      }

      brightness *= brightnessDecay
      val t = age++
      return if (t < attack) {
        amplitude * (1 - cos(PI * t / attack).toFloat()) / 2
      } else {
        amplitude * exp(-(t - attack) * decay)
      }
    }
  }

  private inner class Channel(seed: Long) {
    private val brown = BrownChannel(Rng(seed), sampleRate)
    private val pink = PinkChannel(Rng(seed + 1))
    private val body = Svf()
    private val thunderFilter = Svf()
    private val subCut = Biquad().apply { setHighPass(sampleRate, 55F, 0.707F) }
    private var level = BED
    private var thunderLevel = 0F

    fun control(bodyCutoff: Float, level: Float, thunderCutoff: Float, thunderLevel: Float) {
      body.set(sampleRate, bodyCutoff, 0.8F)
      thunderFilter.set(sampleRate, thunderCutoff, 0.7F)
      this.level = level
      this.thunderLevel = thunderLevel
    }

    fun next(): Float {
      val x = level * body.lowPass(BROWN_MIX * brown.next()) +
        thunderLevel * thunderFilter.lowPass(THUNDER_MIX * pink.next())
      return subCut.process(tanh(DRIVE * x) / DRIVE)
    }
  }

  private companion object {
    const val GAIN = 1.028F
    const val BED = 0.3F
    const val BROWN_MIX = 30F
    const val THUNDER_MIX = 0.75F
    const val DRIVE = 4F
    const val BRIGHTNESS_SECONDS = 2.5F

    // Low frequencies are heard nearly mono, so the channels share half of each other's signal.
    const val WIDTH_MIX = 0.5F
  }
}

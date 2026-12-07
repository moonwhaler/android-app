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
 * slowly, every 8 to 25 seconds. Every 30 to 90 seconds thunder strikes: three to six peaks that
 * follow each other within a few seconds, bright at first and darker as they roll away; close
 * strikes open with a crack. Soft saturation adds overtones of the low end, so the rumble stays
 * audible on small speakers.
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
    val thunderCutoff = 250F + 1500F * thunder.brightness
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
   * The envelope of thunder strikes: each strike is a series of peaks with their own attack and
   * decay, and a brightness that fades over the strike.
   */
  private inner class Thunder(private val rng: Rng) {
    private val delay = IntArray(MAX_PEAKS)
    private val age = IntArray(MAX_PEAKS)
    private val attack = IntArray(MAX_PEAKS)
    private val decay = FloatArray(MAX_PEAKS)
    private val amplitude = FloatArray(MAX_PEAKS)
    private val active = BooleanArray(MAX_PEAKS)
    private val brightnessDecay = exp(-1F / (BRIGHTNESS_SECONDS * controlRate))
    private var ticksUntilStrike = (rng.nextFloat(10F, 40F) * controlRate).toInt()

    var brightness = 0F
      private set

    fun tick(): Float {
      if (--ticksUntilStrike <= 0) {
        strike()
        ticksUntilStrike = (rng.nextFloat(30F, 90F) * controlRate).toInt()
      }

      brightness *= brightnessDecay
      var envelope = 0F
      for (i in 0 until MAX_PEAKS) {
        if (!active[i]) continue
        if (delay[i] > 0) {
          delay[i]--
          continue
        }

        val t = age[i]++
        val value = if (t < attack[i]) {
          amplitude[i] * t / attack[i]
        } else {
          amplitude[i] * exp(-(t - attack[i]) * decay[i])
        }

        if (t >= attack[i] && value < 0.001F) active[i] = false
        envelope += value
      }

      return envelope
    }

    private fun strike() {
      val close = rng.nextFloat() < 0.4F
      val loudness = if (close) rng.nextFloat(0.8F, 1F) else rng.nextFloat(0.4F, 0.7F)
      brightness = if (close) 1F else 0.35F
      var start = 0F
      repeat(rng.nextFloat(3F, 7F).toInt()) { peak ->
        val i = active.indexOfFirst { !it }
        if (i < 0) return
        active[i] = true
        age[i] = 0
        delay[i] = (start * controlRate).toInt()
        attack[i] = ((if (close && peak == 0) 0.02F else rng.nextFloat(0.1F, 0.4F)) * controlRate).toInt()
        decay[i] = 1F / (rng.nextFloat(0.6F, 2F) * controlRate)
        amplitude[i] = loudness * (if (peak == 0) 1F else rng.nextFloat(0.4F, 0.9F))
        start += rng.nextFloat(0.3F, 1.5F)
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
    const val GAIN = 0.9905F
    const val BED = 0.3F
    const val BROWN_MIX = 30F
    const val THUNDER_MIX = 0.75F
    const val DRIVE = 4F
    const val MAX_PEAKS = 8
    const val BRIGHTNESS_SECONDS = 2.5F

    // Low frequencies are heard nearly mono, so the channels share half of each other's signal.
    const val WIDTH_MIX = 0.5F
  }
}

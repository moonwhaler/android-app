package com.nordinary.hush.engine.source

import com.nordinary.hush.engine.source.Generator.Companion.RIGHT_CHANNEL_SEED
import com.nordinary.hush.engine.source.dsp.Biquad
import com.nordinary.hush.engine.source.dsp.Rng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

/**
 * A pendulum clock ticking in a small room. The pendulum beats about once a second, tick and tock
 * a little uneven and pitched apart as in a real escapement. Each beat is a cluster of short clicks
 * that ring the low, hollow modes of a wooden case and the faint high modes of the brass movement.
 * A short, warm room reverb and a barely audible room tone surround it. Its sharp attacks make it
 * sound louder than its K-weighted level, so it is calibrated [LOUDNESS_OFFSET_DB] below
 * [Generator.TARGET_LOUDNESS_DB].
 */
class ClockSource(private val sampleRate: Int, seed: Long) : Generator(sampleRate) {

  private val rng = Rng(seed)
  private val beatFrames = rng.nextFloat(0.96F, 1.04F) * sampleRate
  private val clicks = Clicks()
  private val caseModes = CASE_MODES.map { (frequency, decay, gain) -> Mode(frequency, decay, gain) }
  private val movementModes = MOVEMENT_MODES.map { (frequency, decay, gain) -> Mode(frequency, decay, gain) }
  private val warmth = Biquad().apply { setLowPass(sampleRate, 5_500F, 0.707F) }
  private val body = Biquad().apply { setHighPass(sampleRate, 90F, 0.707F) }
  private val left = Room(Rng(seed + 1), COMB_MS)
  private val right = Room(Rng(seed + 1 + RIGHT_CHANNEL_SEED), COMB_MS.map { it * RIGHT_COMB_STRETCH })
  private var framesUntilBeat = (rng.nextFloat(0.2F, 1F) * beatFrames).toInt()
  private var tock = false

  override fun renderFrame(out: FloatArray, index: Int) {
    if (--framesUntilBeat <= 0) beat()

    val excitation = clicks.next()
    var ring = 0F
    for (mode in caseModes) ring += mode.next(excitation)
    var shimmer = 0F
    for (mode in movementModes) shimmer += mode.next(excitation)
    val dry = body.process(warmth.process(ring + shimmer + CLICK_MIX * excitation))

    out[index] = GAIN * (dry + left.next(dry))
    out[index + 1] = GAIN * (dry + right.next(dry))
  }

  private fun beat() {
    tock = !tock
    val swing = if (tock) 1 + ASYMMETRY else 1 - ASYMMETRY
    framesUntilBeat = (beatFrames * swing + rng.nextFloat(-1F, 1F) * JITTER_SECONDS * sampleRate).toInt()

    val pitch = if (tock) TOCK_PITCH else 1F
    for (mode in caseModes) mode.tune(pitch * rng.nextFloat(0.99F, 1.01F))
    for (mode in movementModes) mode.tune(pitch * rng.nextFloat(0.98F, 1.02F))
    clicks.start(if (tock) TOCK_LEVEL else 1F)
  }

  /**
   * The escapement's clicks of one beat: a few short pulses a few milliseconds apart, the first the
   * loudest, each roughened with noise. Their edges excite the resonances, which keeps the clicks
   * bright.
   */
  private inner class Clicks {
    private val starts = IntArray(MAX_CLICKS)
    private val levels = FloatArray(MAX_CLICKS)
    private val decay = exp(-1F / (CLICK_DECAY_SECONDS * sampleRate))
    private var count = 0
    private var age = 0
    private var envelope = 0F
    private var previous = 0F

    fun start(level: Float) {
      count = 2 + (rng.nextFloat() * (MAX_CLICKS - 1)).toInt()
      var at = 0F
      for (i in 0 until count) {
        starts[i] = (at * sampleRate).toInt()
        levels[i] = level * if (i == 0) 1F else rng.nextFloat(0.25F, 0.6F)
        at += rng.nextFloat(0.004F, 0.014F)
      }

      age = 0
    }

    fun next(): Float {
      for (i in 0 until count) if (starts[i] == age) envelope = maxOf(envelope, levels[i])
      age++
      envelope *= decay
      val pulse = envelope * (1 + CLICK_NOISE * rng.nextBipolar())
      val edge = pulse - previous
      previous = pulse
      return edge
    }
  }

  /**
   * A resonance that rings for about [decaySeconds] when excited: a two-pole resonator around
   * [frequency], normalized to about [gain] at its peak.
   */
  private inner class Mode(private val frequency: Float, decaySeconds: Float, private val gain: Float) {
    private val r = exp(-1.0 / (decaySeconds * sampleRate))
    private var c1 = 0.0
    private var c2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0
    private var norm = 0.0

    init {
      tune(1F)
    }

    fun tune(factor: Float) {
      c1 = 2 * r * cos(2 * PI * frequency * factor / sampleRate)
      c2 = -r * r
      norm = gain * (1 - r)
    }

    fun next(x: Float): Float {
      val y = c1 * y1 + c2 * y2 + norm * x
      y2 = y1
      y1 = y
      return y.toFloat()
    }
  }

  /**
   * One channel of a small room: damped feedback combs that fall by 60 dB within [ROOM_SECONDS], an
   * all-pass that smears their echoes, and a faint low room tone.
   */
  private inner class Room(private val rng: Rng, combMs: List<Float>) {
    private val combs = combMs.map { Comb((it * sampleRate / 1000).toInt()) }
    private val diffuser = AllPass((DIFFUSER_MS * sampleRate / 1000).toInt())
    private val tone = BrownChannel(rng, sampleRate)
    private val toneFilter = Biquad().apply { setLowPass(sampleRate, 250F, 0.707F) }

    fun next(x: Float): Float {
      var wet = 0F
      for (comb in combs) wet += comb.next(x)
      return REVERB_MIX * diffuser.next(wet / combs.size) + ROOM_TONE * toneFilter.process(tone.next())
    }
  }

  private inner class Comb(private val length: Int) {
    private val buffer = FloatArray(length)
    private val feedback = exp(-LN_1000 * length / (ROOM_SECONDS * sampleRate))
    private var position = 0
    private var damped = 0F

    fun next(x: Float): Float {
      val y = buffer[position]
      damped += DAMPING * (y - damped)
      buffer[position] = x + feedback * damped
      if (++position == length) position = 0
      return y
    }
  }

  private class AllPass(private val length: Int) {
    private val buffer = FloatArray(length)
    private var position = 0

    fun next(x: Float): Float {
      val delayed = buffer[position]
      val y = delayed - ALL_PASS_GAIN * x
      buffer[position] = x + ALL_PASS_GAIN * y
      if (++position == length) position = 0
      return y
    }
  }

  companion object {
    const val LOUDNESS_OFFSET_DB = -6.0

    private const val GAIN = 35F
    private const val CLICK_MIX = 0.04F
    private const val CLICK_DECAY_SECONDS = 0.0007F
    private const val CLICK_NOISE = 0.6F
    private const val MAX_CLICKS = 4
    private const val ASYMMETRY = 0.015F
    private const val JITTER_SECONDS = 0.002F
    private const val TOCK_PITCH = 0.93F
    private const val TOCK_LEVEL = 0.85F

    /** Frequency in Hz, decay in seconds and gain of the wooden case's modes. */
    private val CASE_MODES = listOf(
      Triple(190F, 0.08F, 0.6F),
      Triple(420F, 0.06F, 0.8F),
      Triple(880F, 0.045F, 0.8F),
      Triple(1_350F, 0.03F, 0.6F),
    )

    /** Frequency in Hz, decay in seconds and gain of the brass movement's modes. */
    private val MOVEMENT_MODES = listOf(
      Triple(2_250F, 0.04F, 0.45F),
      Triple(3_450F, 0.025F, 0.3F),
      Triple(5_100F, 0.015F, 0.2F),
    )

    private val COMB_MS = listOf(29.7F, 37.1F, 41.1F, 43.7F)
    private const val RIGHT_COMB_STRETCH = 1.031F
    private const val DIFFUSER_MS = 5.3F
    private const val ALL_PASS_GAIN = 0.5F
    private const val DAMPING = 0.35F
    private const val ROOM_SECONDS = 0.45F
    private const val LN_1000 = 6.908F
    private const val REVERB_MIX = 0.35F
    private const val ROOM_TONE = 0.004F
  }
}

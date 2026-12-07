package com.nordinary.hush.engine.source.recorded

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interleaved stereo 16-bit PCM.
 */
class PcmClip(val samples: ShortArray) {

  val frames: Int get() = samples.size / 2

  /**
   * Turns a clip that runs [fadeFrames] past its loop length into a seamless loop: the extra tail
   * is crossfaded with equal power into the head, and the result is [frames] - [fadeFrames] long.
   */
  fun loopWithCrossfade(fadeFrames: Int): PcmClip {
    val out = samples.copyOf((frames - fadeFrames) * 2)
    crossfadedHead(fadeFrames).copyInto(out)
    return PcmClip(out)
  }

  /**
   * The first [fadeFrames] of the loop that [loopWithCrossfade] makes: the head crossfaded with the tail.
   */
  fun crossfadedHead(fadeFrames: Int): ShortArray {
    val length = frames - fadeFrames
    require(fadeFrames in 0..length) { "crossfade of $fadeFrames frames does not fit $frames frames" }
    val out = ShortArray(fadeFrames * 2)
    for (i in 0 until fadeFrames) {
      val angle = (i + 0.5) / fadeFrames * PI / 2
      val fadeIn = sin(angle)
      val fadeOut = cos(angle)
      for (c in 0..1) {
        val head = samples[i * 2 + c] * fadeIn
        val tail = samples[(length + i) * 2 + c] * fadeOut
        out[i * 2 + c] = toPcm16(head + tail)
      }
    }

    return out
  }
}

internal const val SHORT_TO_FLOAT = 1F / 32768

/**
 * Rounds [value] to the nearest 16-bit sample, clipping at full scale.
 */
internal fun toPcm16(value: Double): Short = value.roundToInt().coerceIn(-32768, 32767).toShort()

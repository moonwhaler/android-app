package com.nordinary.hush.engine.source.recorded

/**
 * Plays [clip] as an endless loop, starting at [startFrame].
 */
internal class ClipLoop(private val clip: PcmClip, startFrame: Int) {

  init {
    require(startFrame in 0 until clip.frames) { "start frame $startFrame outside the clip" }
  }

  private var position = startFrame * 2

  fun addTo(out: FloatArray, frames: Int) {
    val samples = clip.samples
    var i = 0
    repeat(frames * 2) {
      out[i++] += samples[position] * SHORT_TO_FLOAT
      if (++position == samples.size) position = 0
    }
  }
}
